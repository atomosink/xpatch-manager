package io.xpatch.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

class ShellCommands(
    context: Context,
    private val registry: ShellRegistry,
) {

    private val appContext = context.applicationContext

    fun exec(command: String): String? {
        if (!registry.state.value.granted) return null
        return registry.shell.exec(command)
    }

    fun reader(): ((String) -> String?)? =
        if (!registry.state.value.granted) null else { command -> registry.shell.exec(command) }

    fun fileReader(): ((String, Int) -> String?)? =
        if (!registry.state.value.granted) {
            null
        } else {
            { path, maxBytes -> registry.shell.readText(path, maxBytes) }
        }

    fun installedPackages(userId: Int): Set<String>? {
        val output = exec("pm list packages --user $userId") ?: return null
        return output.lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("package:") }
            .map { it.removePrefix("package:").trim() }
            .filter { it.isNotEmpty() }
            .toSet()
            .takeIf { it.isNotEmpty() }
    }

    fun forceStop(packageName: String, userId: Int): Boolean {
        val output = exec("am force-stop --user $userId " + ShellQuote.quote(packageName))
        return output == null || !output.contains("Error")
    }

    fun launch(packageName: String, userId: Int): Boolean {
        if (userId == UserDirectory.currentUserId()) {
            val intent = appContext.packageManager.getLaunchIntentForPackage(packageName)
                ?: return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            return runCatching { appContext.startActivity(intent) }.isSuccess
        }
        val output = exec(
            "monkey -p " + ShellQuote.quote(packageName) +
                " --user $userId -c android.intent.category.LAUNCHER 1",
        )
        return output != null && !output.contains("No activities found")
    }

    fun restart(packageName: String, userId: Int): Boolean {
        val stopped = forceStop(packageName, userId)
        launch(packageName, userId)
        return stopped
    }

    fun dexopt(packageName: String): Boolean {
        if (!registry.state.value.granted) return false
        val output = exec("cmd package compile -m speed -f " + ShellQuote.quote(packageName))
        return output == null || !output.contains("Error")
    }

    fun dexoptBlockReason(userId: Int): String? =
        if (userId == UserDirectory.currentUserId()) {
            null
        } else {
            "Dexopt 只能作用于全部用户，分身视图下不可用"
        }

    fun openAppDetails(packageName: String): Boolean {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:$packageName"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { appContext.startActivity(intent) }.isSuccess
    }
}
