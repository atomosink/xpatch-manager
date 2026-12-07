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

    override val available: Boolean get() = ShizukuBridge.isAvailable()

    override val granted: Boolean get() = ShizukuBridge.hasPermission()

    override fun requestPermission(onResult: (Boolean) -> Unit) =
        ShizukuBridge.requestPermission(onResult)

    override fun exec(command: String): String? = ShizukuBridge.exec(command)

    override fun readText(path: String, maxBytes: Int): String? =
        ShizukuBridge.readText(path, maxBytes)

    override fun openRead(path: String): ParcelFileDescriptor? = ShizukuBridge.openRead(path)
}
