package io.xpatch.data

import android.content.Context
import android.os.Environment
import java.io.File

class ShellFiles(
    context: Context,
    private val registry: ShellRegistry,
) {

    private val appContext = context.applicationContext

    fun readText(path: String, maxBytes: Int): String? {
        val local = runCatching {
            val file = File(path)
            if (!file.isFile) return@runCatching null
            val bytes = file.readBytes()
            val sliced = if (bytes.size > maxBytes) {
                bytes.copyOfRange(bytes.size - maxBytes, bytes.size)
            } else {
                bytes
            }
            String(sliced, Charsets.UTF_8)
        }.getOrNull()
        if (local != null) return local
        if (!registry.state.value.granted) return null
        return registry.shell.readText(path, maxBytes)?.takeIf { it.isNotEmpty() }
    }

    fun writeText(path: String, content: String): Boolean {
        val file = File(path)
        if (file.isFile && runCatching { file.readText() }.getOrNull() == content) {
            return true
        }
        val local = runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.absolutePath + ".tmp")
            val backup = File(file.absolutePath + ".bak")
            tmp.writeText(content)
            if (file.isFile) {
                backup.delete()
                file.copyTo(backup, overwrite = true)
            }
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
        if (local.isSuccess) return true
        if (!registry.state.value.granted) return false
        return writeViaShell(file, content)
    }

    fun externalRoot(userId: Int): File =
        if (userId == UserDirectory.currentUserId()) {
            Environment.getExternalStorageDirectory()
        } else {
            File("/storage/emulated/$userId")
        }

    private fun writeViaShell(target: File, content: String): Boolean {
        val dir = target.parentFile?.absolutePath ?: return false
        val tmp = target.absolutePath + ".tmp"
        val command = buildString {
            append("mkdir -p ").append(ShellQuote.quote(dir))
            append(" && cat > ").append(ShellQuote.quote(tmp)).append(" <<'XPATCH_EOF'\n")
            append(content).append("\nXPATCH_EOF")
            append(" && mv -f ").append(ShellQuote.quote(tmp)).append(' ').append(ShellQuote.quote(target.absolutePath))
            append(" && echo XPATCH_OK")
        }
        val output = registry.shell.exec(command)
        return output != null && output.contains(XPATCH_OK)
    }

    private companion object {
        const val XPATCH_OK = "XPATCH_OK"
    }
}
