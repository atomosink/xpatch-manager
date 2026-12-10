package io.xpatch.ui.screens
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.xpatch.model.ModuleInfo
import io.xpatch.ui.components.GroupHeader
import io.xpatch.ui.components.SwitchableEntryRow
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.HorizontalDivider as MiuixDivider
@Composable
internal fun ModuleDetailScreen(
    module: ModuleInfo,
    appLabel: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    scopeCount: Int,
) {
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item { ModuleHeader(module) }
        item { GroupHeader("对本应用") }
        item {

                MiuixCard(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    SwitchableEntryRow(
                        icon = module.icon,
                        title = "启用模块",
                        subtitle = "作用于 $appLabel",
                        checked = checked,
                        onCheckedChange = onToggle,
                    )
                    MiuixDivider()
                    DetailRow("已作用应用数", "$scopeCount 个", Modifier.padding(horizontal = 16.dp))
                }

        }
        item { ModuleInfoCard(module) }
        if (module.description.isNotBlank()) {
            item { ModuleIntro(module) }
        }
    }
}
