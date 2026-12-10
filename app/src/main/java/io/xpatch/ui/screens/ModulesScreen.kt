package io.xpatch.ui.screens
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.xpatch.model.ModuleInfo
import io.xpatch.data.XpUser
import io.xpatch.ui.components.EmptyState
import io.xpatch.ui.components.EntryRow
import io.xpatch.ui.components.GroupHeader
import io.xpatch.ui.components.PullRefreshBox
import io.xpatch.ui.components.SearchField
import io.xpatch.ui.theme.HitArea
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.HorizontalDivider as MiuixDivider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
@Composable
internal fun ModulesScreen(
    modules: List<ModuleInfo>,
    query: String,
    onQueryChange: (String) -> Unit,
    onOpen: (ModuleInfo) -> Unit,
    onOpenRepo: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    users: List<XpUser> = emptyList(),
    viewUser: Int = 0,
    onViewUserChange: (Int) -> Unit = {},
) {
    val filtered = remember(modules, query) {
        if (query.isBlank()) modules else modules.filter {
            it.label.contains(query, true) || it.packageName.contains(query, true)
        }
    }
    PullRefreshBox(
        refreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = io.xpatch.ui.util.rememberPageScrollState(),
            contentPadding = PaddingValues(bottom = io.xpatch.ui.util.rememberListBottomPadding(true)),
        ) {
            item { SearchField(query, onQueryChange, "搜索模块 / 包名") }
            item {

                    MiuixCard(
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        ArrowPreference(
                            title = "模块仓库",
                            summary = "浏览并下载在线模块",
                            onClick = onOpenRepo,
                        )
                    }

            }
            item {
                GroupHeader(
                    if (query.isBlank()) {
                        "全部模块 ${filtered.size} 个"
                    } else {
                        "${filtered.size} 个匹配模块"
                    },
                )
            }
            if (filtered.isEmpty()) {
                item {
                    if (modules.isEmpty()) {
                        EmptyState("没有已安装的模块") {
                            ModulesRepoButton(onOpenRepo)
                        }
                    } else {
                        EmptyState("没有匹配的模块")
                    }
                }
            }
            if (filtered.isNotEmpty()) {
                item {
                    MiuixCard(
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        filtered.forEachIndexed { index, module ->
                            ModuleRow(module, onOpen)
                            if (index != filtered.lastIndex) MiuixDivider()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModulesRepoButton(onClick: () -> Unit) {
    MiuixButton(
        onClick = onClick,
        modifier = Modifier.height(HitArea.minimum),
    ) {
        Text("模块仓库")
    }
}

@Composable
internal fun ModuleRow(
    module: ModuleInfo,
    onOpen: (ModuleInfo) -> Unit,
    highlighted: Boolean = false,
) {
    EntryRow(
        icon = module.icon,
        title = module.label,
        subtitle = moduleSubtitle(module),
        onClick = { onOpen(module) },
    )
}

internal fun moduleSubtitle(module: ModuleInfo): String {
    val parts = mutableListOf<String>()
    if (module.versionName.isNotBlank()) parts.add(module.versionName)
    parts.add("已启用 ${module.enabledApps} 个应用")
    return parts.joinToString(" · ")
}
