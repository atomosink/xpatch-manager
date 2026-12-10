package io.xpatch.ui.components
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.xpatch.ui.theme.DialogMetrics
import io.xpatch.ui.theme.Space
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.window.WindowDialog
internal data class DialogAction(
    val label: String,
    val destructive: Boolean = false,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

@Composable
internal fun XPatchDialog(
    onDismiss: () -> Unit,
    title: String,
    actions: List<DialogAction>,
    dismissible: Boolean = true,
    fixedContentHeight: Dp? = null,
    scrollableContent: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val configuration = LocalConfiguration.current
    val maxContentHeight = (configuration.screenHeightDp * DialogMetrics.MIUIX_FRACTION)
        .roundToInt().coerceAtLeast(DialogMetrics.MIUIX_MIN)
    val contentHeightModifier = if (fixedContentHeight != null) {
        Modifier.height(fixedContentHeight.coerceAtMost(maxContentHeight.dp))
    } else {
        Modifier.heightIn(max = maxContentHeight.dp)
    }
    val scrollModifier = if (scrollableContent) {
        Modifier.verticalScroll(rememberScrollState())
    } else {
        Modifier
    }
    WindowDialog(
        show = true,
        onDismissRequest = { if (dismissible) onDismiss() },
        title = title,
    ) {
        Column {
            Column(contentHeightModifier.then(scrollModifier)) {
                content()
            }
            if (actions.isNotEmpty()) {
                Spacer(Modifier.height(Space.l))
                val confirmIndex = actions.indexOfLast { !it.destructive }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = if (actions.size == 2) {
                        Arrangement.spacedBy(20.dp)
                    } else {
                        Arrangement.spacedBy(Space.s, Alignment.End)
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    actions.forEachIndexed { index, action ->
                        val colors = when {
                            action.destructive -> ButtonDefaults.textButtonColors(
                                textColor = MiuixTheme.colorScheme.error,
                            )

                            index == confirmIndex && index == actions.lastIndex ->
                                ButtonDefaults.textButtonColorsPrimary()

                            else -> ButtonDefaults.textButtonColors()
                        }
                        TextButton(
                            text = action.label,
                            onClick = action.onClick,
                            enabled = action.enabled,
                            colors = colors,
                            modifier = if (actions.size == 2) Modifier.weight(1f) else Modifier,
                        )
                    }
                }
            }
        }
    }
}
