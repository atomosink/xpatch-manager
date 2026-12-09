package io.xpatch.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

class ScopeFileWriter(
    private val context: Context,
    private val services: ManagerServices = ManagerServices.of(context),
) {

    private val files: ShellFiles = services.files

    data class Result(
        val appPackage: String,
        val userId: Int,
        val hasScope: Boolean,
        val mediaReady: Boolean,
        val errors: List<String>,
    ) {
        val ok: Boolean get() = mediaReady

        val failureText: String?
            get() {
                if (ok) return null
                return buildString {
                    append(appPackage).append("（").append(UserDirectory.labelOf(userId)).append("）：")
                    if (!mediaReady) {
                        append(if (hasScope) "作用域写入失败" else "作用域清空失败")
                    }
                    if (errors.isNotEmpty()) {
                        if (!mediaReady) append("；")
                        append(errors.joinToString("；"))
                    }
                }
            }
    }

    fun syncAll(
        targets: Collection<String> = emptyList(),
        userIds: Collection<Int> = listOf(UserDirectory.currentUserId()),
        onEvent: (String) -> Unit = {},
    ): Int {
        val all = LinkedHashSet(targets)
        val stores = userIds.distinct().map { ScopeStore(context, it) }
        stores.forEach { store -> all.addAll(store.exportAll().values.flatten()) }
        val pairs = stores.flatMap { store ->
            all.map { target -> target to store.userId }
        }
        val results = IoPool.map(pairs) { (target, userId) -> sync(target, userId) }
        val failed = results.filter { !it.ok }
        failed.forEach { result ->
            val text = result.value?.failureText
                ?: "作用域同步异常：${result.error?.message ?: "未知错误"}"
            runCatching { onEvent(text) }
        }
        return failed.size
    }

    fun sync(appPackage: String, userId: Int = UserDirectory.currentUserId()): Result =
        sync(appPackage, userId, ScopeStore(context, userId))

    private fun sync(appPackage: String, userId: Int, scopeStore: ScopeStore): Result {
        val lock = synchronized(SYNC_LOCKS) { SYNC_LOCKS.getOrPut("$userId|$appPackage") { Any() } }
        return synchronized(lock) { syncLocked(appPackage, userId, scopeStore) }
    }

    private fun syncLocked(appPackage: String, userId: Int, scopeStore: ScopeStore): Result {
        val modules = scopeStore.modulesOf(appPackage)
        val mediaFile = mediaScopeFile(appPackage, userId)
        val errors = mutableListOf<String>()

        if (modules.isEmpty()) {
            val cleared = try {
                files.writeText(mediaFile.absolutePath, emptyPayload())
            } catch (e: java.io.IOException) {
                errors.add("media 清空: 写入失败 - ${e.message}")
                false
            }
            if (!cleared) {
                errors.add("media 清空: 未写入")
            }
            return Result(appPackage, userId, false, cleared, errors)
        }

        val payload = payloadOf(appPackage, modules, userId)
        val written = try {
            files.writeText(mediaFile.absolutePath, payload)
        } catch (e: java.io.IOException) {
            errors.add("media: 写入失败 - ${e.message}")
            false
        }
        if (!written) {
            errors.add("media: 未写入")
        }
        return Result(appPackage, userId, true, written, errors)
    }

    private fun emptyPayload(): String = JSONObject().put("scopes", JSONArray()).toString()

    private fun payloadOf(appPackage: String, modules: Set<String>, userId: Int): String {
        val apiStore = ModuleApiStore(context, userId)
        val inspector = ModuleApiInspector(context)
        val scopes = JSONArray()
        modules.sorted().forEach { modulePackage ->
            val chosen = apiStore.apiOf(appPackage, modulePackage)
            val info = inspector.inspect(modulePackage)
            val level = ModuleApiStore.resolveApi(
                chosen,
                info?.availableLevels.orEmpty(),
                info?.resolvedLevel ?: ModuleApiInspector.API_100,
            )
            scopes.put(
                JSONObject()
                    .put("packageName", modulePackage)
                    .put("path", apkPathOf(modulePackage))
                    .put("globalEnable", true)
                    .put("useApiLevel", level),
            )
        }
        return JSONObject().put("scopes", scopes).toString()
    }

    private fun apkPathOf(modulePackage: String): String = runCatching {
        context.packageManager.getApplicationInfo(modulePackage, 0).sourceDir.orEmpty()
    }.getOrDefault("")

    private fun mediaScopeFile(appPackage: String, userId: Int): File {
        val dir = File(
            File(files.externalRoot(userId), "Android/media/$appPackage"),
            CONFIG_DIR,
        )
        return File(dir, sha1("$appPackage.scope"))
    }

    private fun sha1(value: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(value.toByteArray())
        return digest.joinToString("") { "%02X".format(it) }
    }

    private companion object {
        const val CONFIG_DIR = "XPatch"
        const val MAX_READ_BYTES = 1 shl 20
        val SYNC_LOCKS = HashMap<String, Any>()
    }
}
