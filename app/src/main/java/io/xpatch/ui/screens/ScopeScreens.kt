package io.xpatch.ui.screens
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.xpatch.model.AppInfo
import io.xpatch.model.ModuleInfo
import io.xpatch.data.UserDirectory
import io.xpatch.data.XpUser
import io.xpatch.ui.components.EmptyState
import io.xpatch.ui.components.GroupHeader
import io.xpatch.ui.components.SearchField
import io.xpatch.ui.components.SortMenu
import io.xpatch.ui.components.SortOption
import io.xpatch.ui.components.SwitchableEntryRow
import io.xpatch.ui.components.UserTabs
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import io.xpatch.ui.theme.xpShape
import java.text.Collator
import java.util.Locale
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.HorizontalDivider as MiuixDivider
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
@Composable
internal fun ModuleScopeScreen(
    module: ModuleInfo,
    apps: List<AppInfo>,
    scopeOf: () -> Set<String>,
    onToggle: (AppInfo, Boolean) -> Unit,
    users: List<XpUser> = emptyList(),
    viewUser: Int = 0,
    onViewUserChange: (Int) -> Unit = {},
) {
    val scope = scopeOf()
    val selectedCount = apps.count { it.packageName in scope }
    val ordered = remember(apps, module.recommendedApps) {
        apps.sortedWith(
            compareByDescending<AppInfo> { it.packageName in module.recommendedApps }
                .thenBy { it.label },
        )
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            ModuleHeader(
                module = module,
                metaLine = moduleMetaLine(
                    "v" + module.versionName,
                    "API " + module.apiLevel,
                    "已选择 $selectedCount 个应用",
                ),
            )
        }
        item { GroupHeader("应用") }
        if (users.size > 1) {
            item {
                UserTabs(
                    users = users,
                    selected = viewUser,
                    onSelect = onViewUserChange,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )
            }
        }
        if (apps.isEmpty()) {
            item { EmptyState("没有已打包的应用") }
        } else
            item {
                MiuixCard(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    ordered.forEachIndexed { index, app ->
                        ScopeAppRow(
                            app = app,
                            checked = app.packageName in scope,
                            onToggle = onToggle,
                        )
                        if (index != ordered.lastIndex) MiuixDivider()
                    }
                }
            }

        item { ModuleInfoCard(module) }
        if (module.description.isNotBlank()) {
            item { ModuleIntro(module) }
        }
    }
}

@Composable
private fun ScopeAppRow(
    app: AppInfo,
    checked: Boolean,
    onToggle: (AppInfo, Boolean) -> Unit,
) {
    SwitchableEntryRow(
        icon = app.icon,
        title = app.label,
        subtitle = app.packageName,
        checked = checked,
        onCheckedChange = { onToggle(app, it) },
    )
}

internal data class AppScopeMeta(val installTime: String, val apkSize: String)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AppScopeScreen(
    app: AppInfo,
    meta: AppScopeMeta?,
    modules: List<ModuleInfo>,
    apiOf: (ModuleInfo) -> Int,
    onApiChange: (ModuleInfo, Int) -> Unit,
    onLaunch: () -> Unit,
    onForceStop: () -> Unit,
    onRestart: () -> Unit,
    onDexopt: () -> Unit,
    onAppInfo: () -> Unit,
    onViewLogs: () -> Unit,
    onUpdateCore: () -> Unit,
    inScope: (ModuleInfo) -> Boolean,
    onToggle: (ModuleInfo, Boolean) -> Unit,
    onOpenModule: (ModuleInfo) -> Unit,
    listState: LazyListState,
    query: String,
    onQueryChange: (String) -> Unit,
    sort: Int,
    onSortChange: (Int) -> Unit,
    reversed: Boolean,
    onReversedChange: (Boolean) -> Unit,
    users: List<XpUser> = emptyList(),
    viewUser: Int = 0,
    onViewUserChange: (Int) -> Unit = {},
    scopeReady: Boolean = true,
    dexoptBlockReason: String? = null,
) {
    val background = MiuixTheme.colorScheme.background
    val sortOptions = remember {
        listOf(
            SortOption("0", "默认"),
            SortOption("1", "名称"),
            SortOption("2", "首字母"),
        )
    }
    val collator = remember { Collator.getInstance(Locale.CHINA) }
    val enabledFlags = modules.associate { it.packageName to inScope(it) }
    val recommendedFlags = modules.associate { it.packageName to (app.packageName in it.recommendedApps) }

    val modulePackages = remember(modules) { modules.map { it.packageName }.toSet() }
    val settledState = remember(app.packageName, viewUser, modulePackages) { mutableStateOf(enabledFlags) }
    val settlingPackages = remember(app.packageName, modulePackages) { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    var pendingPackage by remember { mutableStateOf<String?>(null) }
    var scopeFilter by remember { mutableIntStateOf(0) }
    val settledEnabled = settledState.value

    val dexoptSubtitle = dexoptBlockReason

    val onModuleToggle: (ModuleInfo, Boolean) -> Unit = { module, enabled ->
        settlingPackages[module.packageName] = enabled
        onToggle(module, enabled)
    }
    val onSwitchSettled: (String) -> Unit = { pkg ->
        pendingPackage = pkg
    }
    LaunchedEffect(enabledFlags) {
        settledState.value = enabledFlags.mapValues { (pkg, enabled) ->
            if (pkg in settlingPackages) settledState.value[pkg] ?: enabled else enabled
        }
    }
    LaunchedEffect(pendingPackage) {
        val pkg = pendingPackage ?: return@LaunchedEffect
        pendingPackage = null
        settlingPackages.remove(pkg)
        if (settledState.value[pkg] == enabledFlags[pkg]) return@LaunchedEffect
        settledState.value = settledState.value + (pkg to (enabledFlags[pkg] == true))
    }

    val listed = modules
        .filter { module ->
            query.isBlank() ||
                module.label.contains(query, ignoreCase = true) ||
                module.packageName.contains(query, ignoreCase = true)
        }
        .filter { module ->
            when (scopeFilter) {
                1 -> settledEnabled[module.packageName] == true
                2 -> recommendedFlags[module.packageName] == true
                else -> true
            }
        }
        .let { source ->
            when (sort) {
                1 -> source.sortedBy { it.label.lowercase() }
                2 -> source.sortedWith(compareBy(collator) { it.label })
                else -> source
            }
        }
        .let { if (reversed) it.asReversed() else it }
        .sortedWith(
            compareByDescending<ModuleInfo> { settledEnabled[it.packageName] == true }
                .thenByDescending { recommendedFlags[it.packageName] == true },
        )

    LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
        item { GroupHeader("应用详情") }
        item {

                MiuixCard(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    DetailRow("版本号", app.versionName.ifBlank { "未设置" } + "(" + app.versionCode + ")", Modifier.padding(horizontal = 16.dp))
                    DetailRow("安装时间", meta?.installTime ?: "未设置", Modifier.padding(horizontal = 16.dp))
                    DetailRow("大小", meta?.apkSize ?: "未设置", Modifier.padding(horizontal = 16.dp))
                    DetailRow("内核", runtimeLabel(app), Modifier.padding(horizontal = 16.dp))
                    DetailRow("模块", "${app.enabledModules} 个生效", Modifier.padding(horizontal = 16.dp))
                    if (users.size > 1) {
                        DetailRow(
                            "用户",
                            UserDirectory.labelOf(viewUser),
                            Modifier.padding(horizontal = 16.dp),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    MiuixDivider()
                    ActionRow("启动应用", onLaunch)
                    MiuixDivider()
                    ActionRow("强制停止", onForceStop)
                    MiuixDivider()
                    ActionRow("重启应用", onRestart, "强制停止后重新拉起")
                    MiuixDivider()
                    ActionRow("优化启动速度", onDexopt, dexoptSubtitle, enabled = dexoptSubtitle == null)
                    MiuixDivider()
                    ActionRow("应用信息", onAppInfo)
                    MiuixDivider()
                    ActionRow("查看日志", onViewLogs)
                    MiuixDivider()
                    ActionRow("更新内核", onUpdateCore, "使用当前安装包重新打包")
                }

        }
        stickyHeader(key = "modules-header") {
            Column(Modifier.fillMaxWidth().background(background)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) {
                        SearchField(query, onQueryChange, "搜索模块 / 包名")
                    }
                    SortMenu(
                        options = sortOptions,
                        selectedId = sort.toString(),
                        reversed = reversed,
                        onSelect = { onSortChange(it.toInt()) },
                        onReverse = { onReversedChange(!reversed) },
                        trigger = { open ->
                            Box(
                                Modifier
                                    .size(42.dp)
                                    .clip(xpShape(14.dp))
                                    .background(
                                        MiuixTheme.colorScheme.surfaceContainerHighest,
                                    )
                                    .clickable { open() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.Sort,
                                    contentDescription = "排序",
                                    modifier = Modifier.size(19.dp),
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                )
                            }
                        },
                    )
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) {
                        GroupHeader(
                            if (query.isNotBlank() || scopeFilter != 0) {
                                "${listed.size} 个匹配模块"
                            } else {
                                "全部模块 ${listed.size} 个"
                            },
                        )
                    }
                    Text(
                        sortOptions[sort].label + if (reversed) " ↓" else " ↑",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                ScopeFilterRow(
                    selected = scopeFilter,
                    total = modules.size,
                    enabled = if (scopeReady) settledEnabled.count { it.value } else 0,
                    recommended = recommendedFlags.count { it.value },
                    onSelect = { scopeFilter = it },
                )
            }
        }
        if (modules.isEmpty()) {
            item { EmptyState("没有已安装的模块") }
        } else if (listed.isEmpty()) {
            item { EmptyState("没有匹配的模块") }
        } else if (sort == 2) {
            val groups = listed.groupBy { letterOf(it.label) }
                .toList()
                .sortedWith(compareBy({ if (it.first == "#") 1 else 0 }, { it.first }))
                .let { if (reversed) it.reversed() else it }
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
                                .padding(horizontal = 12.dp)
                                .padding(bottom = 12.dp),
                        ) {
                            group.forEachIndexed { index, module ->
                                ScopeModuleRow(
                                    module,
                                    inScope(module),
                                    apiOf(module) to { api -> onApiChange(module, api) },
                                    onOpen = { onOpenModule(module) },
                                    onSwitchSettled = { onSwitchSettled(module.packageName) },
                                ) { onModuleToggle(module, it) }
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
                    listed.forEachIndexed { index, module ->
                        ScopeModuleRow(
                            module,
                            inScope(module),
                            apiOf(module) to { api -> onApiChange(module, api) },
                            onOpen = { onOpenModule(module) },
                            onSwitchSettled = { onSwitchSettled(module.packageName) },
                        ) { onModuleToggle(module, it) }
                    }
                }
            }

    }
}

@Composable
private fun ScopeModuleRow(
    module: ModuleInfo,
    checked: Boolean,
    api: Pair<Int, (Int) -> Unit>,
    onOpen: () -> Unit,
    onSwitchSettled: () -> Unit = {},
    onToggle: (Boolean) -> Unit,
) {
    SwitchableEntryRow(
        icon = module.icon,
        title = module.label,
        subtitle = module.packageName,
        checked = checked,
        onCheckedChange = onToggle,
        onClick = onOpen,
        onSwitchSettled = onSwitchSettled,
        minHeight = 64.dp,
        endExtra = {
            ApiSelector(module, api.first) { api.second(it) }
        },
    )
}

private const val LATEST_RUNTIME_VERSION = 43

internal fun runtimeLabel(app: AppInfo): String {
    if (app.runtimeVersion <= 0) return "未打包"
    val core = app.hookCore ?: "未知"
    val version = "v" + app.runtimeVersion
    return if (app.runtimeVersion < LATEST_RUNTIME_VERSION) "$core $version（旧，建议重新打包）" else "$core $version"}

@Composable
internal fun DetailRow(label: String, value: String, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.width(12.dp))
        Text(value, style = MiuixTheme.textStyles.footnote1)
    }
}

@Composable
internal fun ActionRow(
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true,
) {

        ArrowPreference(
            title = title,
            summary = subtitle,
            onClick = if (enabled) onClick else null,
            enabled = enabled,
        )
}

@Composable
private fun ScopeFilterRow(
    selected: Int,
    total: Int,
    enabled: Int,
    recommended: Int,
    onSelect: (Int) -> Unit,
) {
    val labels = listOf("全部 $total", "已启用 $enabled", "推荐 $recommended")
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        labels.forEachIndexed { index, label ->
            val on = index == selected
            val recommendedChip = index == 2
            val container = when {
                on && !recommendedChip -> MiuixTheme.colorScheme.primary
                on -> MiuixTheme.colorScheme.surfaceContainerHighest
                else -> MiuixTheme.colorScheme.surfaceContainerHigh
            }
            val content = when {
                on && !recommendedChip -> MiuixTheme.colorScheme.onPrimary
                on -> MiuixTheme.colorScheme.onSurface
                else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
            }
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(container)
                    .clickable { onSelect(index) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    label,
                    style = MiuixTheme.textStyles.footnote1,
                    color = content,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}
