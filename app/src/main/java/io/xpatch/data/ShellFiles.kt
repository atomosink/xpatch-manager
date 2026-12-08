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
        val file = File(path)
        if (file.isFile) {
            return try {
                val bytes = file.readBytes()
                if (bytes.size > maxBytes) {
                    String(bytes.copyOfRange(bytes.size - maxBytes, bytes.size), Charsets.UTF_8)
                } else {
                    String(bytes, Charsets.UTF_8)
                }
            } catch (e: java.io.IOException) {
                throw java.io.IOException("读取文件失败: $path", e)
            }
        }
        if (!registry.canExec) return null
        return registry.shell.readText(path, maxBytes)?.takeIf { it.isNotEmpty() }
    }

    fun writeText(path: String, content: String): Boolean {
        val file = File(path)
        if (file.isFile && runCatching { file.readText() }.getOrNull() == content) {
            return true
        }
        return try {
            writeAtomic(file, content)
            true
        } catch (e: java.io.IOException) {
            if (!registry.canExec) throw e
            writeViaShell(file, content)
        }
    }

    private fun writeAtomic(file: File, content: String) {
        file.parentFile?.mkdirs()
        val tmp = File(file.absolutePath + ".tmp")
        try {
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
        } finally {
            if (tmp.isFile) tmp.delete()
        }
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
