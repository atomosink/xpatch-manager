package io.xpatch.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class ShellState(
    val available: Boolean = false,
    val granted: Boolean = false,
)

class ShellRegistry {

    private val shizuku = ShizukuShell()

    private val _state = MutableStateFlow(probe())

    val state: StateFlow<ShellState> = _state

    val shell: Shell get() = shizuku

    fun refresh(): ShellState {
        val next = probe()
        _state.value = next
        return next
    }

    fun requestPermission(onResult: (Boolean) -> Unit) {
        if (!shizuku.available) {
            onResult(false)
            return
        }
        shizuku.requestPermission { granted ->
            refresh()
            onResult(granted)
        }
    }

    private fun probe(): ShellState = ShellState(
        available = shizuku.available,
        granted = shizuku.granted,
    )
}
