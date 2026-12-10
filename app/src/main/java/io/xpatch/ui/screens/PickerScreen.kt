package io.xpatch.ui.screens
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.xpatch.data.SettingsStore
import io.xpatch.model.AppInfo
import io.xpatch.ui.components.EmptyState
import io.xpatch.ui.components.EntryRow
import io.xpatch.ui.components.GroupHeader
import io.xpatch.ui.components.JellySwitch
import io.xpatch.ui.components.SortMenu
import io.xpatch.ui.components.SortOption
import io.xpatch.ui.components.StickySearchBar
import io.xpatch.ui.components.TrailingText
import io.xpatch.ui.format.readableSize
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import io.xpatch.ui.theme.xpShape
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.HorizontalDivider as MiuixDivider
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PickerScreen(
    apps: List<AppInfo>,
    query: String,
    onQueryChange: (String) -> Unit,
    onPick: (AppInfo) -> Unit,
    includeSystem: Boolean,
    onToggleSystem: (Boolean) -> Unit,
) {
    val background = MiuixTheme.colorScheme.background
    val context = LocalContext.current
    val settingsStore = remember(context) { SettingsStore(context) }
    var sortId by remember { mutableStateOf(settingsStore.pickerSort()) }
    var reversed by remember { mutableStateOf(settingsStore.pickerSortReversed()) }
    val selectSort: (String) -> Unit = { id ->
        sortId = id
        settingsStore.setPickerSort(id)
    }
    val toggleReversed: () -> Unit = {
        val next = !reversed
        reversed = next
        settingsStore.setPickerSortReversed(next)
    }
    val options = remember {
        listOf(
            SortOption("recent", "最近安装"),
            SortOption("letter", "首字母"),
            SortOption("size", "大小"),
        )
    }

    val ordered = remember(apps, includeSystem, query, sortId, reversed) {
        apps
            .filter { includeSystem || !it.isSystem }
            .filter {
                query.isBlank() ||
                    it.label.contains(query, true) ||
                    it.packageName.contains(query, true)
            }
            .let { filtered ->
                when (sortId) {
                    "recent" -> filtered.sortedByDescending { it.installTime }
                    "letter" -> filtered.sortedBy { io.xpatch.ui.util.PinyinIndex.sortKey(it.label) }
                    "size" -> filtered.sortedBy { it.size }
                    else -> filtered
                }
            }
            .let { if (reversed) it.reversed() else it }
    }
    val groups: List<Pair<String, List<AppInfo>>> = remember(ordered, sortId, reversed) {
        if (sortId == "letter") {
            ordered.groupBy { letterOf(it.label) }
                .toList()
                .sortedWith(compareBy({ if (it.first == "#") 1 else 0 }, { it.first }))
                .let { if (reversed) it.reversed() else it }
        } else {
            emptyList()
        }
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val letterHeaders = remember(groups) {
        var idx = 0
        groups.map { (letter, group) ->
            val header = idx
            idx += 2
            letter to header
        }
    }

    val sortLabel = remember(sortId, reversed, options) {
        when {
            reversed -> (options.firstOrNull { it.id == sortId }?.label ?: "排序") + " ↓"
            else -> (options.firstOrNull { it.id == sortId }?.label ?: "排序") + " ↑"
        }
    }

    Column(Modifier.fillMaxSize()) {
        StickySearchBar(background, query, onQueryChange, "搜索应用")
        Row(
            Modifier
                .fillMaxWidth()
                .padding(
                    start = 16.dp,
                    end = 12.dp,
                    top = 2.dp,
                    bottom = 4.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {

                MiuixText(
                    "共 ${ordered.size} 个应用",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )

            Spacer(Modifier.weight(1f))
            SortMenu(
                options = options,
                selectedId = sortId,
                reversed = reversed,
                onSelect = { selectSort(it) },
                onReverse = { toggleReversed() },
                extra = {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "显示系统应用",
                            modifier = Modifier.weight(1f),
                            style = MiuixTheme.textStyles.body2,
                        )
                        JellySwitch(checked = includeSystem, onCheckedChange = onToggleSystem)
                    }
                },
                trigger = { open ->
                    val chip = MiuixTheme.colorScheme.surfaceContainerHigh
                    val tint = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    Row(
                        Modifier
                            .clip(xpShape(10.dp))
                            .background(chip)
                            .clickable { open() }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = "排序",
                            modifier = Modifier.size(16.dp),
                            tint = tint,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            sortLabel,
                            style = MiuixTheme.textStyles.footnote1,
                            color = tint,
                            maxLines = 1,
                        )
                    }
                },
            )
        }
        Box(Modifier.weight(1f)) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    bottom = 24.dp,
                    end = if (letterHeaders.isNotEmpty()) 30.dp else 0.dp,
                ),
            ) {
                if (ordered.isEmpty()) {
                    item { EmptyState("没有找到应用") }
                } else if (sortId == "letter") {
                    groups.forEach { (letter, group) ->
                        stickyHeader(key = "letter-$letter") {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .background(background),
                            ) {
                                GroupHeader(letter)
                            }
                        }

                            item(key = "card-$letter") {
                                MiuixCard(
                                    modifier = Modifier
                                        .padding(start = 12.dp)
                                        .padding(bottom = 12.dp),
                                ) {
                                    group.forEachIndexed { index, app ->
                                        PickerRow(app, sortId) { onPick(app) }
                                        if (index != group.lastIndex) MiuixDivider()
                                    }
                                }
                            }

                    }
                } else
                    item {
                        MiuixCard(
                            modifier = Modifier
                                .padding(horizontal = 12.dp)
                                .padding(bottom = 12.dp),
                        ) {
                            ordered.forEachIndexed { index, app ->
                                PickerRow(app, sortId) { onPick(app) }
                                if (index != ordered.lastIndex) MiuixDivider()
                            }
                        }
                    }

            }
            if (letterHeaders.isNotEmpty()) {
                val activeLetter by remember(letterHeaders) {
                    derivedStateOf {
                        letterHeaders.lastOrNull { it.second <= listState.firstVisibleItemIndex }?.first
                    }
                }
                Column(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 3.dp)
                        .clip(xpShape(14.dp))
                        .background(
                            MiuixTheme.colorScheme.surfaceContainerHighest,
                        )
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    letterHeaders.forEach { (letter, header) ->
                        val active = letter == activeLetter
                        Text(
                            letter,
                            style = MiuixTheme.textStyles.footnote2,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (active) MiuixTheme.colorScheme.primary
                            else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier
                                .clip(xpShape(10.dp))
                                .clickable { scope.launch { listState.scrollToItem(header) } }
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerRow(app: AppInfo, sortId: String, onPick: () -> Unit) {
    val patched = app.runtimeVersion > 0 || app.hookCore != null
    EntryRow(
        icon = app.icon,
        title = app.label,
        subtitle = app.packageName,
        caption = buildList {
            if (patched) add("已打包")
            if (sortId == "recent" && app.installTime > 0L) {
                add("安装于 " + io.xpatch.ui.format.formatTime(app.installTime))
            }
        }.joinToString(" · ").takeIf { it.isNotEmpty() },
        onClick = onPick,
        trailing = if (sortId == "size") {
            { TrailingText(readableSize(app.size)) }
        } else {
            null
        },
    )
}

internal fun letterOf(label: String): String = io.xpatch.ui.util.PinyinIndex.key(label)
