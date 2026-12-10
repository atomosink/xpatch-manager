package io.xpatch.ui.components
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import top.yukonga.miuix.kmp.basic.DropdownImpl
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowListPopup
data class SortOption(val id: String, val label: String)

@Composable
fun SortMenu(
    options: List<SortOption>,
    selectedId: String,
    reversed: Boolean,
    onSelect: (String) -> Unit,
    onReverse: () -> Unit,
    modifier: Modifier = Modifier,
    extra: (@Composable (dismiss: () -> Unit) -> Unit)? = null,
    trigger: @Composable (open: () -> Unit) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        trigger { expanded = true }
        WindowListPopup(
            show = expanded,
            onDismissRequest = { expanded = false },
        ) {
            ListPopupColumn {
                options.forEachIndexed { index, option ->
                    val active = option.id == selectedId
                    DropdownImpl(
                        text = if (active) {
                            option.label + " " + (if (reversed) "↓" else "↑")
                        } else {
                            option.label
                        },
                        optionSize = options.size,
                        isSelected = active,
                        index = index,
                        onSelectedIndexChange = {
                            expanded = false
                            if (active) onReverse() else onSelect(option.id)
                        },
                    )
                }
                if (extra != null) {
                    extra { expanded = false }
                }
            }
        }
    }
}

@Composable
fun StickySearchBar(
    background: Color,
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    title: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier
            .fillMaxWidth()
            .background(background),
    ) {
        if (title != null) title()
        SearchField(query, onQueryChange, placeholder)
    }
}

@Composable
fun TrailingText(text: String) {

        Text(
            text,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

}
