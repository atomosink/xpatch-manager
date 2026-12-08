package io.xpatch.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

enum class ShellStatus {
    NOT_INSTALLED,
    NOT_RUNNING,
    NO_PERMISSION,
    READY,
}

data class ShellState(
    val status: ShellStatus = ShellStatus.NOT_INSTALLED,
) {
    val available: Boolean get() = status != ShellStatus.NOT_INSTALLED && status != ShellStatus.NOT_RUNNING
    val granted: Boolean get() = status == ShellStatus.READY
}

class ShellRegistry(context: Context) {

    private val shizuku = ShizukuShell()

    private val local = LocalShell(context)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _state = MutableStateFlow(probe())

    val state: StateFlow<ShellState> = _state

    init {
        shizuku.setOnBinderChanged { refresh() }
    }

    val shell: Shell get() = if (shizuku.granted) shizuku else local

    val canExec: Boolean get() = shizuku.granted

    val managerInstalled: Boolean get() = shizuku.installed

    val managerPackage: String? get() = shizuku.installedPackage()

    fun refresh(): ShellState {
        val next = probe()
        _state.value = next
        return next
    }

    fun requestPermission(onResult: (Boolean) -> Unit) {
        shizuku.requestPermission { granted ->
            refresh()
            if (granted) {
                scope.launch {
                    for (i in 0 until PROBE_RETRIES) {
                        delay(PROBE_INTERVAL_MS)
                        if (refresh().granted) break
                    }
                }
            }
            onResult(granted)
        }
    }

    fun ensureReady(onResult: (Boolean) -> Unit) {
        val first = refresh()
        if (first.granted) {
            onResult(true)
            return
        }
        if (first.available) {
            requestPermission { granted -> onResult(granted && refresh().granted) }
            return
        }
        scope.launch {
            delay(RECHECK_DELAY_MS)
            val again = refresh()
            if (again.granted) {
                onResult(true)
                return@launch
            }
            if (again.available) {
                requestPermission { granted -> onResult(granted && refresh().granted) }
            } else {
                onResult(false)
            }
        }
    }

    private companion object {
        const val PROBE_RETRIES = 4
        const val PROBE_INTERVAL_MS = 250L
        const val RECHECK_DELAY_MS = 600L
    }

    private fun probe(): ShellState {
        val status = when {
            !shizuku.installed && !shizuku.serverRunning -> ShellStatus.NOT_INSTALLED
            !shizuku.serverRunning || !shizuku.available -> ShellStatus.NOT_RUNNING
            !shizuku.granted -> ShellStatus.NO_PERMISSION
            else -> ShellStatus.READY
        }
        return ShellState(status = status)
    }
}
