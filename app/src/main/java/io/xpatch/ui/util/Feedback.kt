package io.xpatch.ui.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.SnackbarHostState

val LocalSnackbarHostState = staticCompositionLocalOf<SnackbarHostState?> { null }

@Composable
fun rememberShowMessage(): (String) -> Unit {
    val host = LocalSnackbarHostState.current
    val scope = rememberCoroutineScope()
    return remember(host, scope) {
        { message: String ->
            host?.let { state ->
                scope.launch { state.showSnackbar(message) }
            }
        }
    }
}
