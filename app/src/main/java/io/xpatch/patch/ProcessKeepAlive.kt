package io.xpatch.patch

import android.content.Context
import android.os.PowerManager
import io.xpatch.data.ManagerServices

class ProcessKeepAlive(
    private val context: Context,
    private val services: ManagerServices = ManagerServices.of(context),
) {

    data class Result(
        val batteryUnrestricted: Boolean,
        val backgroundAppOp: Boolean,
        val deviceIdleWhitelisted: Boolean,
        val skipped: Boolean,
    ) {
        val allApplied: Boolean get() = batteryUnrestricted && backgroundAppOp && deviceIdleWhitelisted
    }

    fun isBatteryUnrestricted(context: Context): Boolean = runCatching {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        pm.isIgnoringBatteryOptimizations(context.packageName)
    }.getOrDefault(false)

    suspend fun apply(packageName: String): Result {
        val unrestricted = isBatteryUnrestricted(context)
        if (!services.registry.state.value.granted) {
            return Result(unrestricted, false, false, skipped = true)
        }
        val appOp = applyAppOp(packageName)
        val idle = applyDeviceIdleWhitelist(packageName)
        return Result(unrestricted, appOp, idle, skipped = false)
    }

    private fun applyAppOp(packageName: String): Boolean {
        val probe = runCatching {
            services.commands.exec("appops get $packageName RUN_IN_BACKGROUND")
        }.getOrNull().orEmpty()
        if (probe.contains("Unknown operation", ignoreCase = true)) {
            return false
        }
        val target = if (probe.contains("RUN_IN_BACKGROUND: allow", ignoreCase = true)) {
            "RUN_ANY_IN_BACKGROUND"
        } else {
            "RUN_IN_BACKGROUND"
        }
        val out = runCatching {
            services.commands.exec("appops set $packageName $target allow")
        }.getOrNull().orEmpty()
        return !out.contains("Error", ignoreCase = true) && !out.contains("Exception", ignoreCase = true)
    }

    private fun applyDeviceIdleWhitelist(packageName: String): Boolean {
        val listed = runCatching {
            services.commands.exec("dumpsys deviceidle whitelist")
        }.getOrNull().orEmpty()
        if (listed.contains(packageName)) {
            return true
        }
        val out = runCatching {
            services.commands.exec("dumpsys deviceidle whitelist +$packageName")
        }.getOrNull().orEmpty()
        return !out.contains("Error", ignoreCase = true) && !out.contains("Exception", ignoreCase = true)
    }

    fun summarize(result: Result): String = when {
        result.skipped -> "未接入提权通道，只保留系统电池白名单"
        result.allApplied -> "已加入电池白名单、后台运行与 Doze 白名单"
        else -> buildString {
            append("部分生效：")
            append(if (result.batteryUnrestricted) "电池白名单 " else "")
            append(if (result.backgroundAppOp) "后台运行 " else "")
            append(if (result.deviceIdleWhitelisted) "Doze 白名单" else "")
        }.trim()
    }
}
