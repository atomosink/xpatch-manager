package io.xpatch.patch

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import io.xpatch.BuildConfig
import io.xpatch.IXPatchService
import io.xpatch.data.PermissionCenter
import rikka.shizuku.Shizuku
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

object ShizukuBridge {

    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private const val REQUEST_CODE = 1001
    private const val BIND_TIMEOUT_SECONDS = 6L
    private const val PERMISSION_TIMEOUT_MS = 10_000L
    private val timeoutHandler = Handler(Looper.getMainLooper())

    private val serviceRef = AtomicReference<IXPatchService?>(null)
    private var bound = false
    private val binding = AtomicBoolean(false)
    private val listenersInstalled = AtomicBoolean(false)

    private var onBinderChanged: (() -> Unit)? = null

    fun setOnBinderChanged(callback: (() -> Unit)?) {
        onBinderChanged = callback
        if (callback != null) installListeners()
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        serviceRef.set(null)
        binding.set(false)
        onBinderChanged?.invoke()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        serviceRef.set(null)
        binding.set(false)
        onBinderChanged?.invoke()
    }

    fun installListeners() {
        if (listenersInstalled.compareAndSet(false, true)) {
            runCatching {
                Shizuku.addBinderDeadListener(binderDeadListener)
                Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            }
        }
    }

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
        Shizuku.pingBinder() && !Shizuku.isPreV11()
    }.getOrDefault(false)

    fun isInstalled(): Boolean = installedPackage() != null

    fun installedPackage(): String? {
        val pm = appContext?.packageManager ?: return null
        return PermissionCenter.SHIZUKU_PACKAGES.firstOrNull { pkg ->
            runCatching { pm.getPackageInfo(pkg, 0) != null }.getOrDefault(false)
        }
    }

    fun isServerRunning(): Boolean = Shizuku.getBinder() != null

    fun hasPermission(): Boolean = runCatching {
        if (!Shizuku.pingBinder()) return false
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun requestPermission(onResult: (Boolean) -> Unit) {
        installListeners()
        if (!isAvailable()) {
            onResult(false)
            return
        }
        if (hasPermission()) {
            onResult(true)
            return
        }

        var completed = false
        val listener = object : Shizuku.OnRequestPermissionResultListener {
            override fun onRequestPermissionResult(code: Int, grantResult: Int) {
                if (completed) return
                completed = true
                Shizuku.removeRequestPermissionResultListener(this)
                timeoutHandler.removeCallbacksAndMessages(null)
                onResult(grantResult == PackageManager.PERMISSION_GRANTED)
            }
        }
        Shizuku.addRequestPermissionResultListener(listener)
        timeoutHandler.postDelayed({
            if (completed) return@postDelayed
            completed = true
            Shizuku.removeRequestPermissionResultListener(listener)
            onResult(hasPermission())
        }, PERMISSION_TIMEOUT_MS)
        runCatching { Shizuku.requestPermission(REQUEST_CODE) }
            .onFailure {
                if (completed) return@onFailure
                completed = true
                Shizuku.removeRequestPermissionResultListener(listener)
                timeoutHandler.removeCallbacksAndMessages(null)
                onResult(false)
            }
    }

    private fun service(): IXPatchService? {
        installListeners()
        serviceRef.get()?.let { existing ->
            if (existing.asBinder().pingBinder()) return existing
            serviceRef.set(null)
        }
        if (!isAvailable() || !hasPermission()) return null
        if (!binding.compareAndSet(false, true)) {
            val waiter = serviceRef.get()
            return waiter?.takeIf { it.asBinder().pingBinder() }
        }
        val latch = CountDownLatch(1)
        val bound = runCatching {
            Shizuku.bindUserService(args(), object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                    serviceRef.set(
                        if (binder != null && binder.pingBinder()) {
                            IXPatchService.Stub.asInterface(binder)
                        } else {
                            null
                        },
                    )
                    binding.set(false)
                    latch.countDown()
                }

                override fun onServiceDisconnected(name: ComponentName?) {
                    serviceRef.set(null)
                    binding.set(false)
                    latch.countDown()
                }

                override fun onBindingDied(name: ComponentName?) {
                    serviceRef.set(null)
                    binding.set(false)
                    latch.countDown()
                }

                override fun onNullBinding(name: ComponentName?) {
                    serviceRef.set(null)
                    binding.set(false)
                    latch.countDown()
                }
            })
        }
        if (bound.isFailure) {
            binding.set(false)
            return null
        }
        runCatching { latch.await(BIND_TIMEOUT_SECONDS, TimeUnit.SECONDS) }
        binding.set(false)
        return serviceRef.get()?.takeIf { it.asBinder().pingBinder() }
    }

    fun exec(command: String): String? =
        runCatching { service()?.exec(command) }.getOrNull()?.takeIf { it.isNotEmpty() }

    fun readText(path: String, maxBytes: Int): String? =
        runCatching { service()?.readText(path, maxBytes) }.getOrNull()?.takeIf { it.isNotEmpty() }

    fun openRead(path: String): ParcelFileDescriptor? =
        runCatching { service()?.openRead(path) }.getOrNull()

    fun unbind() {
        if (listenersInstalled.compareAndSet(true, false)) {
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
        }
        timeoutHandler.removeCallbacksAndMessages(null)
        runCatching { Shizuku.unbindUserService(args(), connection, true) }
        bound = false
        binding.set(false)
        serviceRef.set(null)
    }
}
