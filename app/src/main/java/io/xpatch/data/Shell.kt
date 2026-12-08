package io.xpatch.data

import android.content.Context
import android.os.ParcelFileDescriptor
import io.xpatch.patch.ShizukuBridge
import java.io.File

interface Shell {
    val available: Boolean

    val granted: Boolean

    fun requestPermission(onResult: (Boolean) -> Unit)

    fun exec(command: String): String?

    fun readText(path: String, maxBytes: Int): String?

    fun openRead(path: String): ParcelFileDescriptor?
}

object ShellQuote {

    fun quote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
}

class ShizukuShell : Shell {

    fun setOnBinderChanged(callback: (() -> Unit)?) =
        ShizukuBridge.setOnBinderChanged(callback)

    val installed: Boolean get() = ShizukuBridge.isInstalled()

    fun installedPackage(): String? = ShizukuBridge.installedPackage()

    val serverRunning: Boolean get() = ShizukuBridge.isServerRunning()

    override val available: Boolean get() = ShizukuBridge.isAvailable()

    override val granted: Boolean get() = ShizukuBridge.hasPermission()

    override fun requestPermission(onResult: (Boolean) -> Unit) =
        ShizukuBridge.requestPermission(onResult)

    override fun exec(command: String): String? = ShizukuBridge.exec(command)

    override fun readText(path: String, maxBytes: Int): String? =
        ShizukuBridge.readText(path, maxBytes)

    override fun openRead(path: String): ParcelFileDescriptor? = ShizukuBridge.openRead(path)
}

class LocalShell(context: Context) : Shell {

    private val appContext = context.applicationContext

    override val available: Boolean = true

    override val granted: Boolean = true

    override fun requestPermission(onResult: (Boolean) -> Unit) = onResult(true)

    override fun exec(command: String): String? = null

    override fun readText(path: String, maxBytes: Int): String? {
        val file = File(path)
        if (!file.isFile) return null
        val bytes = file.readBytes()
        return if (bytes.size > maxBytes) {
            String(bytes.copyOfRange(bytes.size - maxBytes, bytes.size), Charsets.UTF_8)
        } else {
            String(bytes, Charsets.UTF_8)
        }
    }

    override fun openRead(path: String): ParcelFileDescriptor? {
        val file = File(path)
        if (!file.isFile) return null
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }
}
