package io.xpatch.patch

import android.content.ComponentName
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.ParcelFileDescriptor
import io.xpatch.BuildConfig
import io.xpatch.IXPatchService
import rikka.shizuku.Shizuku
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

object ShizukuBridge {

    private const val REQUEST_CODE = 1001
    private const val BIND_TIMEOUT_SECONDS = 6L

    private val serviceRef = AtomicReference<IXPatchService?>(null)
    private var bound = false

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            serviceRef.set(
                if (binder != null && binder.pingBinder()) {
                    IXPatchService.Stub.asInterface(binder)
                } else {
                    null
                },
            )
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            serviceRef.set(null)
        }
    }

    private fun args(): Shizuku.UserServiceArgs =
        Shizuku.UserServiceArgs(ComponentName(BuildConfig.APPLICATION_ID, XPatchUserService::class.java.name))
            .daemon(false)
            .processNameSuffix("service")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)

    fun isAvailable(): Boolean = runCatching {
        Shizuku.pingBinder() && Shizuku.getVersion() >= 11
    }.getOrDefault(false)

    fun hasPermission(): Boolean = runCatching {
        if (!Shizuku.pingBinder()) return false
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun requestPermission(onResult: (Boolean) -> Unit) {
        if (!isAvailable()) {
            onResult(false)
            return
        }
        if (hasPermission()) {
            onResult(true)
            return
        }

        val listener = object : Shizuku.OnRequestPermissionResultListener {
            override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                runCatching { Shizuku.removeRequestPermissionResultListener(this) }
                onResult(grantResult == PackageManager.PERMISSION_GRANTED)
            }
        }
        Shizuku.addRequestPermissionResultListener(listener)
        runCatching { Shizuku.requestPermission(REQUEST_CODE) }
            .onFailure {
                runCatching { Shizuku.removeRequestPermissionResultListener(listener) }
                onResult(false)
            }
    }

    private fun service(): IXPatchService? {
        serviceRef.get()?.let { if (it.asBinder().pingBinder()) return it }
        if (!isAvailable() || !hasPermission()) return null
        val latch = CountDownLatch(1)
        runCatching {
            Shizuku.bindUserService(args(), object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                    serviceRef.set(
                        if (binder != null && binder.pingBinder()) {
                            IXPatchService.Stub.asInterface(binder)
                        } else {
                            null
                        },
                    )
                    latch.countDown()
                }

                override fun onServiceDisconnected(name: ComponentName?) {
                    latch.countDown()
                }
            })
        }.onFailure { return null }
        runCatching { latch.await(BIND_TIMEOUT_SECONDS, TimeUnit.SECONDS) }
        return serviceRef.get()
    }

    fun exec(command: String): String? =
        runCatching { service()?.exec(command) }.getOrNull()?.takeIf { it.isNotEmpty() }

    fun readText(path: String, maxBytes: Int): String? =
        runCatching { service()?.readText(path, maxBytes) }.getOrNull()?.takeIf { it.isNotEmpty() }

    fun openRead(path: String): ParcelFileDescriptor? =
        runCatching { service()?.openRead(path) }.getOrNull()

    fun unbind() {
        if (!bound) return
        runCatching { Shizuku.unbindUserService(args(), connection, true) }
        bound = false
        serviceRef.set(null)
    }
}
