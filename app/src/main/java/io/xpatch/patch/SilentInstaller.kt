package io.xpatch.patch

import android.content.Context
import io.xpatch.data.ManagerServices
import io.xpatch.data.ShellQuote
import io.xpatch.data.UserDirectory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

class SilentInstaller(
    private val context: Context,
    private val services: ManagerServices = ManagerServices.of(context),
) {

    sealed interface Result {
        data class Success(val message: String) : Result
        data class Failure(val message: String) : Result
        data object Unavailable : Result
    }

    suspend fun install(
        apk: File,
        packageName: String,
        users: Collection<Int> = emptyList(),
    ): Result = withContext(Dispatchers.IO) {
        services.registry.refresh()
        if (!services.registry.state.value.available) return@withContext Result.Unavailable
        if (!services.registry.canExec) {
            val granted = requestPermission()
            if (!granted) return@withContext Result.Failure("Shizuku 未授权，将使用系统安装器")
        }
        val targets = resolveTargets(users)
        val source = readableByShell(apk)
            ?: return@withContext Result.Failure("Shizuku 无法读取安装包，将使用系统安装器")
        val failures = ArrayList<String>()
        val installed = ArrayList<Int>()
        targets.forEach { userId ->
            val output = services.commands.exec(
                "pm install -r -t -d --user $userId " + ShellQuote.quote(source.absolutePath),
            )
            if (output != null && output.contains("Success")) {
                installed += userId
            } else {
                failures += describeUser(userId) + "：" + failureDetail(output)
            }
        }
        cleanupStaged(source)
        when {
            failures.isEmpty() -> Result.Success(successMessage(packageName, installed))
            installed.isEmpty() -> Result.Failure(failures.joinToString("\n"))
            else -> Result.Success(
                successMessage(packageName, installed) + "\n未安装：" + failures.joinToString("\n"),
            )
        }
    }

    suspend fun installForceOverwrite(
        apk: File,
        packageName: String,
    ): Result = withContext(Dispatchers.IO) {
        services.registry.refresh()
        if (!services.registry.state.value.available) return@withContext Result.Unavailable
        if (!services.registry.canExec) {
            val granted = requestPermission()
            if (!granted) return@withContext Result.Failure("Shizuku 未授权，无法强行覆盖安装")
        }
        val source = readableByShell(apk)
            ?: return@withContext Result.Failure("Shizuku 无法读取安装包")

        try {
            val wasInstalled = installedForCurrentUser(packageName)
            if (wasInstalled == null) {
                return@withContext Result.Failure(
                    "无法确认 $packageName 是否已安装，强行覆盖安装已中止",
                )
            }
            if (wasInstalled) {
                val uninstallOutput = services.commands.exec(
                    "pm uninstall -k --user " + UserDirectory.currentUserId() + " " + ShellQuote.quote(packageName),
                )
                if (installedForCurrentUser(packageName) == true) {
                    return@withContext Result.Failure(
                        "无法卸载 $packageName，强行覆盖安装已中止：" + failureDetail(uninstallOutput),
                    )
                }
            }

            val output = services.commands.exec(
                "pm install -r -t -d --user " + UserDirectory.currentUserId() + " " +
                    ShellQuote.quote(source.absolutePath),
            )
            when {
                output == null -> Result.Failure("强行覆盖安装无响应")
                output.contains("Success") ->
                    Result.Success("已强行覆盖安装 $packageName，应用数据已保留")

                else -> Result.Failure(
                    if (wasInstalled) {
                        "原应用已卸载（数据保留），但重装失败：" + failureDetail(output)
                    } else {
                        "强行覆盖安装失败：" + failureDetail(output)
                    },
                )
            }
        } finally {
            cleanupStaged(source)
        }
    }

    fun installExisting(packageName: String, userId: Int): Boolean = runCatching {
        val output = services.commands.exec(
            "pm install-existing --user $userId " + ShellQuote.quote(packageName),
        )
        output != null && (output.contains("installed for user") || output.contains("Success"))
    }.getOrDefault(false)

    fun blockReason(): String {
        val state = services.registry.state.value
        return when {
            !state.available -> "未检测到 Shizuku，请先安装并启动 Shizuku"
            !state.granted -> "Shizuku 未授权，请先在权限管理中授权"
            else -> ""
        }
    }

    private suspend fun requestPermission(): Boolean = suspendCancellableCoroutine { cont ->
        services.registry.requestPermission { granted -> cont.resume(granted) }
    }

    private fun resolveTargets(users: Collection<Int>): List<Int> {
        val requested = users.filter { it >= 0 }.toSortedSet()
        return if (requested.isEmpty()) listOf(UserDirectory.currentUserId()) else requested.toList()
    }

    private fun describeUser(userId: Int): String = UserDirectory.labelOf(userId)

    private fun successMessage(packageName: String, users: List<Int>): String =
        if (users.size == 1 && users.first() == UserDirectory.currentUserId()) {
            "已通过 Shizuku 静默安装 $packageName"
        } else {
            "已通过 Shizuku 静默安装 $packageName 到 " + users.joinToString("、") { describeUser(it) }
        }

    private fun readableByShell(apk: File): File? {
        if (!apk.isFile) return null
        val dir = File(context.getExternalFilesDir(null), "install-staging").apply { mkdirs() }
        val staged = File(dir, PREFIX + System.currentTimeMillis() + ".apk")
        runCatching { apk.copyTo(staged, overwrite = true) }.getOrNull() ?: return null

        val tmpPath = "/data/local/tmp/" + staged.name
        services.commands.exec("cp " + ShellQuote.quote(staged.absolutePath) + " " + ShellQuote.quote(tmpPath))
        val verified = services.commands.exec("test -f " + ShellQuote.quote(tmpPath) + " && echo OK")
        staged.delete()
        return if (verified?.contains("OK") == true) File(tmpPath) else null
    }

    private fun cleanupStaged(source: File) {
        val path = source.absolutePath
        if (!path.startsWith("/data/local/tmp/")) return
        services.commands.exec("rm -f " + ShellQuote.quote(path))
    }

    private fun installedForCurrentUser(packageName: String): Boolean? {
        val listed = services.commands.exec(
            "pm list packages --user " + UserDirectory.currentUserId() + " " + ShellQuote.quote(packageName),
        )
            ?: return null
        return listed.lineSequence()
            .map { it.trim().removePrefix("package:").trim() }
            .any { it == packageName }
    }

    private fun failureDetail(output: String?): String {
        val lines = output.orEmpty()
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        return lines.firstOrNull { it.startsWith("Failure") }
            ?: lines.firstOrNull { it.contains("Exception", true) || it.contains("Error", true) }
            ?: lines.firstOrNull()
            ?: "未知错误"
    }

    private companion object {
        const val PREFIX = "xpinstall-"
    }
}
