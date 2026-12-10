package io.xpatch.ui.screens
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.xpatch.data.ModuleUpdate
import io.xpatch.data.RepoStore
import io.xpatch.ui.components.BottomSheet
import io.xpatch.ui.components.DialogAction
import io.xpatch.ui.components.EmptyState
import io.xpatch.ui.components.GroupHeader
import io.xpatch.ui.components.PullRefreshBox
import io.xpatch.ui.components.SearchField
import io.xpatch.ui.components.SegmentedControl
import io.xpatch.ui.components.SheetHeader
import io.xpatch.ui.components.Spinner
import io.xpatch.ui.components.XPatchDialog
import io.xpatch.ui.components.markdownItems
import io.xpatch.ui.components.rememberMarkdownBlocks
import io.xpatch.ui.format.formatTime
import io.xpatch.ui.format.formatVersion
import io.xpatch.ui.format.readableSize
import io.xpatch.ui.format.tabularNumbers
import io.xpatch.ui.util.rememberListBottomPadding
import io.xpatch.ui.components.Chip
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowListPopup
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.HorizontalDivider as MiuixDivider
import top.yukonga.miuix.kmp.basic.DropdownImpl
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import io.xpatch.ui.theme.xpShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
private const val SCOPE_SYSTEM = "system"
private const val SCOPE_FRAMEWORK = "android"

private val RepoSortLabels = listOf(
    "可更新优先", "更新时间", "安装时间", "应用名", "已下载优先",
    "创建时间", "版本号", "作用域数量", "包名 A-Z",
)

internal data class RepoInstalledApp(
    val versionName: String?,
    val versionCode: Long?,
    val lastUpdateTime: Long,
)

internal data class RepoInstallSnapshot(
    val installed: Map<String, RepoInstalledApp> = emptyMap(),
    val cache: RepoStore.CacheSnapshot = RepoStore.CacheSnapshot.Empty,
    val badge: Int = 0,
) {
    fun versionNameOf(pkg: String): String? = installed[pkg]?.versionName

    fun versionCodeOf(pkg: String): Long? = installed[pkg]?.versionCode

    fun lastUpdateTimeOf(pkg: String): Long = installed[pkg]?.lastUpdateTime ?: 0L

    fun isCached(module: RepoStore.RepoModule): Boolean = cache.isCached(module)

    companion object {
        val Empty = RepoInstallSnapshot()
    }
}

private fun statusOf(module: RepoStore.RepoModule, snapshot: RepoInstallSnapshot): Int {
    val installed = snapshot.versionNameOf(module.packageName) ?: return if (snapshot.isCached(module)) 2 else 3
    val code = snapshot.versionCodeOf(module.packageName)
    return if (ModuleUpdate.isUpdate(module.version, module.versionCode, installed, code)) 1 else 0
}

private data class RepoQuery(
    val modules: List<RepoStore.RepoModule>,
    val query: String,
    val broadSearch: Boolean,
    val sort: Int,
    val descending: Boolean,
    val chip89: Boolean,
    val chip100: Boolean,
    val chipLsp: Boolean,
    val recentDays: Int,
    val statuses: Set<Int>,
    val authorFilter: String?,
    val scopeTarget: String?,
    val snapshot: RepoInstallSnapshot,
)

private class ReadmeTextCache(private val maxSize: Int = 300) {
    private val map = object : LinkedHashMap<String, String>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>): Boolean =
            size > maxSize
    }

    @Synchronized
    fun textOf(pkg: String, load: (String) -> String?): String {
        map[pkg]?.let { return it }
        val text = load(pkg) ?: ""
        map[pkg] = text
        return text
    }
}

private suspend fun computeOrdered(
    input: RepoQuery,
    readmeCache: ReadmeTextCache,
    readmeText: (String) -> String?,
): List<RepoStore.RepoModule> {
    val lowered = input.query.trim().lowercase()
    val cutoff = if (input.recentDays > 0) {
        System.currentTimeMillis() - input.recentDays * 86_400_000L
    } else {
        0L
    }
    val matched = ArrayList<RepoStore.RepoModule>(input.modules.size)
    val readmeCandidates = ArrayList<RepoStore.RepoModule>()

    for (module in input.modules) {
        if (input.chip89 && !module.supports89) continue
        if (input.chip100 && !module.supports100) continue
        if (input.chipLsp && module.lspMax <= 0) continue
        if (cutoff > 0L && module.updateTime < cutoff) continue
        if (input.statuses.isNotEmpty() && statusOf(module, input.snapshot) !in input.statuses) continue
        if (input.authorFilter != null && module.author != input.authorFilter) continue
        if (input.scopeTarget != null &&
            !(module.scope89.contains(input.scopeTarget) || module.scope100.contains(input.scopeTarget))
        ) {
            continue
        }
        if (lowered.isEmpty()) {
            matched.add(module)
            continue
        }
        if (module.name.contains(lowered, true) ||
            module.packageName.contains(lowered, true) ||
            module.author.contains(lowered, true) ||
            module.summary.contains(lowered, true)
        ) {
            matched.add(module)
            continue
        }
        if (!input.broadSearch || lowered.length < 2) continue
        readmeCandidates.add(module)
    }

    if (readmeCandidates.isNotEmpty()) {
        val hits = withContext(Dispatchers.IO) {
            val out = ArrayList<RepoStore.RepoModule>(readmeCandidates.size)
            for (module in readmeCandidates) {
                currentCoroutineContext().ensureActive()
                val text = readmeCache.textOf(module.packageName, readmeText)
                if (text.lowercase().contains(lowered)) out.add(module)
            }
            out
        }
        matched.addAll(hits)
    }

    return sortModules(matched, input)
}

private fun sortModules(
    list: List<RepoStore.RepoModule>,
    input: RepoQuery,
): List<RepoStore.RepoModule> {
    if (list.size < 2) return list
    val lowerNames = HashMap<String, String>(list.size * 2)
    for (module in list) lowerNames[module.packageName] = module.name.lowercase()
    fun nameOf(module: RepoStore.RepoModule): String = lowerNames[module.packageName] ?: module.name

    val ordered = when (input.sort) {
        1 -> list.sortedByDescending { it.updateTime }
        2 -> list.sortedByDescending { input.snapshot.lastUpdateTimeOf(it.packageName) }
        3 -> list.sortedBy { nameOf(it) }
        4 -> list.sortedWith(
            compareByDescending<RepoStore.RepoModule> { input.snapshot.isCached(it) }
                .thenBy { nameOf(it) },
        )
        5 -> list.sortedByDescending { it.createTime }
        6 -> list.sortedByDescending { it.versionCode }
        7 -> list.sortedByDescending { it.scope89.size + it.scope100.size }
        8 -> list.sortedBy { it.packageName }
        else -> list.sortedWith(
            compareByDescending<RepoStore.RepoModule> { statusOf(it, input.snapshot) == 1 }
                .thenBy { nameOf(it) },
        )
    }
    return if (input.descending) ordered.asReversed() else ordered
}

@Composable
internal fun RepoPageScreen(
    modules: List<RepoStore.RepoModule>,
    busy: Boolean,
    snapshot: RepoInstallSnapshot,
    readmeText: (String) -> String?,
    downloadingPkg: String?,
    downloadProgress: () -> Int,
    downloadDoneTick: Int,
    onOpenDownloads: () -> Unit,
    onRefresh: () -> Unit,
    onOpenDetail: (RepoStore.RepoModule) -> Unit,
    onAction: (RepoStore.RepoModule) -> Unit,
) {
    val context = LocalContext.current

    var query by rememberSaveable { mutableStateOf("") }
    var broadSearch by rememberSaveable { mutableStateOf(false) }
    var sort by rememberSaveable { mutableIntStateOf(0) }
    var descending by rememberSaveable { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var chip89 by rememberSaveable { mutableStateOf(false) }
    var chip100 by rememberSaveable { mutableStateOf(false) }
    var chipLsp by rememberSaveable { mutableStateOf(false) }
    var recentDays by rememberSaveable { mutableIntStateOf(0) }
    var statuses by rememberSaveable { mutableStateOf(emptySet<Int>()) }
    var authorFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var scopeTarget by rememberSaveable { mutableStateOf<String?>(null) }
    var filterSheet by remember { mutableStateOf(false) }
    var scopePicker by remember { mutableStateOf(false) }

    val debouncedQuery by produceState(initialValue = query, query) {
        delay(160)
        value = query
    }

    val readmeCache = remember { ReadmeTextCache() }

    val repoQuery = RepoQuery(
        modules = modules,
        query = debouncedQuery,
        broadSearch = broadSearch,
        sort = sort,
        descending = descending,
        chip89 = chip89,
        chip100 = chip100,
        chipLsp = chipLsp,
        recentDays = recentDays,
        statuses = statuses,
        authorFilter = authorFilter,
        scopeTarget = scopeTarget,
        snapshot = snapshot,
    )
    val ordered by produceState(initialValue = modules, repoQuery) {
        value = withContext(Dispatchers.Default) {
            computeOrdered(repoQuery, readmeCache, readmeText)
        }
    }

    val filtersActive = chip89 || chip100 || chipLsp || recentDays > 0 || statuses.isNotEmpty() ||
        authorFilter != null || scopeTarget != null || broadSearch
    val activeFilterCount = listOf(
        chip89,
        chip100,
        chipLsp,
        recentDays > 0,
        statuses.isNotEmpty(),
        authorFilter != null,
        scopeTarget != null,
        broadSearch,
    ).count { it }
    val sortActive = sort != 0 || descending
    val filterTriggerColor = if (filtersActive) {
        MiuixTheme.colorScheme.onPrimaryContainer
    } else {
        MiuixTheme.colorScheme.primary
    }
    val sortTriggerColor = if (sortActive) {
        MiuixTheme.colorScheme.onPrimaryContainer
    } else {
        MiuixTheme.colorScheme.primary
    }

    Column(Modifier.fillMaxSize()) {
        SearchField(query, { query = it }, "搜索 模块 / 包名 / 作者 / 简介")

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                Row(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clip(xpShape(12.dp))
                        .background(
                            if (filtersActive) {
                                MiuixTheme.colorScheme.primaryContainer
                            } else {
                                MiuixTheme.colorScheme.surfaceContainerHigh
                            },
                        )
                        .clickable { filterSheet = true }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.Tune,
                        "筛选",
                        Modifier.size(16.dp),
                        tint = filterTriggerColor,
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        "筛选",
                        style = MiuixTheme.textStyles.footnote1,
                        color = filterTriggerColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                    if (filtersActive) {
                        Spacer(Modifier.width(5.dp))
                        Text(
                            activeFilterCount.toString(),
                            style = MiuixTheme.textStyles.footnote2.tabularNumbers(),
                            color = filterTriggerColor,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
            Box {
                Row(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clip(xpShape(12.dp))
                        .background(
                            if (sortActive) {
                                MiuixTheme.colorScheme.primaryContainer
                            } else {
                                MiuixTheme.colorScheme.surfaceContainerHigh
                            },
                        )
                        .clickable { sortMenu = true }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Sort,
                        "排序",
                        Modifier.size(16.dp),
                        tint = sortTriggerColor,
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        if (descending) RepoSortLabels[sort] + " ↓" else RepoSortLabels[sort],
                        style = MiuixTheme.textStyles.footnote1,
                        color = sortTriggerColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                WindowListPopup(
                    show = sortMenu,
                    onDismissRequest = { sortMenu = false },
                ) {
                    ListPopupColumn {
                        RepoSortLabels.forEachIndexed { index, label ->
                            DropdownImpl(
                                text = label,
                                optionSize = RepoSortLabels.size,
                                isSelected = index == sort,
                                index = index,
                                onSelectedIndexChange = {
                                    sort = index
                                    sortMenu = false
                                },
                            )
                        }
                        MiuixDivider(
                            modifier = Modifier.padding(vertical = 6.dp),
                            color = MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.6f),
                        )
                        DropdownImpl(
                            text = "倒序",
                            optionSize = RepoSortLabels.size,
                            isSelected = descending,
                            index = RepoSortLabels.size,
                            onSelectedIndexChange = { descending = !descending },
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
        }

        if (filterSheet) {
            RepoFilterSheet(
                chip89 = chip89, onChip89 = { chip89 = it },
                chip100 = chip100, onChip100 = { chip100 = it },
                chipLsp = chipLsp, onChipLsp = { chipLsp = it },
                recentDays = recentDays, onRecentDays = { recentDays = it },
                statuses = statuses, onStatuses = { statuses = it },
                authorFilter = authorFilter, onClearAuthor = { authorFilter = null },
                scopeTarget = scopeTarget, onClearScope = { scopeTarget = null }, onPickScope = { scopePicker = true },
                broadSearch = broadSearch, onBroadSearch = { broadSearch = it },
                onDismiss = { filterSheet = false },
                onReset = {
                    chip89 = false; chip100 = false; chipLsp = false
                    recentDays = 0; statuses = emptySet()
                    authorFilter = null; scopeTarget = null; broadSearch = false
                },
            )
        }

        if (scopePicker) {
            ScopePickerDialog(
                onDismiss = { scopePicker = false },
                onPick = { target ->
                    scopeTarget = target
                    scopePicker = false
                },
            )
        }

        PullRefreshBox(
            refreshing = busy,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
            state = io.xpatch.ui.util.rememberPageScrollState(),
            contentPadding = PaddingValues(bottom = rememberListBottomPadding(false)),
        ) {
                item {
                    GroupHeader(
                        if (ordered.size == modules.size) {
                            "仓库 " + ordered.size + " 个模块"
                        } else {
                            "仓库 " + ordered.size + " / " + modules.size + " 个模块"
                        },
                    )
                }
                when {
                    modules.isEmpty() -> item { EmptyState("下拉从仓库获取模块列表") }
                    ordered.isEmpty() -> item { EmptyState("没有符合筛选条件的模块") }
                    else -> items(
                        items = ordered,
                        key = { it.packageName },
                        contentType = { "repoModule" },
                    ) { module ->
                        MiuixCard(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .padding(bottom = 12.dp),
                        ) {
                            RepoModuleRow(
                                module = module,
                                installedVersion = snapshot.versionNameOf(module.packageName),
                                installedVersionCode = snapshot.versionCodeOf(module.packageName),
                                cached = snapshot.isCached(module),
                                downloading = downloadingPkg == module.packageName,
                                downloadProgress = downloadProgress,
                                onOpen = { onOpenDetail(module) },
                                onAction = { onAction(module) },
                                onAuthor = { authorFilter = module.author },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadProgressRing(progress: () -> Int) {
    val track = MiuixTheme.colorScheme.primary.copy(alpha = 0.15f)
    val indicator = MiuixTheme.colorScheme.primary
    Canvas(Modifier.size(34.dp)) {
        val stroke = 2.dp.toPx()
        val inset = stroke / 2f
        val arcSize = Size(size.width - stroke, size.height - stroke)
        val topLeft = Offset(inset, inset)
        drawArc(
            color = track,
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        val value = progress().coerceIn(0, 100)
        if (value > 0) {
            drawArc(
                color = indicator,
                startAngle = -90f,
                sweepAngle = 360f * value / 100f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
private fun ScopePickerDialog(
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    val context = LocalContext.current
    var pick by remember { mutableStateOf("") }
    var options by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

    LaunchedEffect(Unit) {
        options = withContext(Dispatchers.IO) {
            runCatching {
                @Suppress("DEPRECATION")
                context.packageManager.getInstalledPackages(0)
                    .mapNotNull { info ->
                        val label = info.applicationInfo?.loadLabel(context.packageManager)?.toString()
                            ?: return@mapNotNull null
                        label to info.packageName
                    }
                    .sortedBy { it.first.lowercase() }
            }.getOrDefault(emptyList<Pair<String, String>>())
        }
    }

    XPatchDialog(
        onDismiss = onDismiss,
        title = "按作用域筛选",
        actions = listOf(DialogAction("取消", onClick = onDismiss)),
    ) {
        Text("模块作用域包含所选目标时才会显示", style = MiuixTheme.textStyles.footnote1)
        Spacer(Modifier.height(8.dp))
        SearchField(pick, { pick = it }, "搜索应用")
        Spacer(Modifier.height(4.dp))
        LazyColumn(Modifier.fillMaxWidth().height(360.dp)) {
            val fixed = listOf(SCOPE_SYSTEM to "系统框架 (system)", SCOPE_FRAMEWORK to "框架进程 (android)")
                .filter { (pkg, label) -> pkg.contains(pick, true) || label.contains(pick, true) }
            items(fixed, key = { "fixed:" + it.first }) { (pkg, label) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { onPick(pkg) }
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(label)
                }
            }
            val apps = options.filter { (label, pkg) ->
                (label + pkg).contains(pick, true)
            }
            items(apps, key = { it.second }) { (label, pkg) ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { onPick(pkg) }
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                ) {
                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        pkg,
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun scopeLabel(target: String): String = when (target) {
    SCOPE_SYSTEM -> "系统框架"
    SCOPE_FRAMEWORK -> "框架进程"
    else -> target.substringAfterLast('.').ifBlank { target }
}

@Composable
internal fun RepoModuleRow(
    module: RepoStore.RepoModule,
    installedVersion: String?,
    installedVersionCode: Long? = null,
    cached: Boolean,
    downloading: Boolean,
    downloadProgress: (() -> Int)? = null,
    onOpen: () -> Unit,
    onAction: (Offset) -> Unit,
    onAuthor: (() -> Unit)? = null,
) {
    val state = when {
        downloading -> ""
        installedVersion != null && !ModuleUpdate.isUpdate(
            module.version,
            module.versionCode,
            installedVersion,
            installedVersionCode,
        ) -> "已安装"
        cached -> "已下载"
        installedVersion != null -> "可更新"
        else -> ""
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onOpen() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .weight(1f)
                .padding(start = 0.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    module.name,
                    style = MiuixTheme.textStyles.body1,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    formatVersion(module.version),
                    style = MiuixTheme.textStyles.footnote1.tabularNumbers(),
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                module.packageName,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (module.author.isNotBlank()) {
                    Text(
                        module.author,
                        style = MiuixTheme.textStyles.footnote1,
                        color = if (onAuthor != null) {
                            MiuixTheme.colorScheme.primary
                        } else {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(enabled = onAuthor != null) { onAuthor?.invoke() },
                    )
                    Text(
                        " · ",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                if (module.updateTime > 0L) {
                    Text(
                        formatTime(module.updateTime),
                        style = MiuixTheme.textStyles.footnote2.tabularNumbers(),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false,
                    )
                    if (state.isNotBlank()) {
                        Text(
                            " · ",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
                if (state.isNotBlank()) {
                    Text(
                        state,
                        style = MiuixTheme.textStyles.footnote2,
                        fontWeight = if (state == "可更新") FontWeight.Medium else FontWeight.Normal,
                        color = if (state == "可更新") {
                            MiuixTheme.colorScheme.primary
                        } else {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                        },
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        var buttonCenter by remember { mutableStateOf(Offset.Zero) }
        if (downloading) {
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                DownloadProgressRing(downloadProgress ?: { 0 })
            }
        } else {
            val pillContainer = if (cached) {
                MiuixTheme.colorScheme.primaryContainer
            } else {
                MiuixTheme.colorScheme.primary
            }
            val pillContent = if (cached) {
                MiuixTheme.colorScheme.onPrimaryContainer
            } else {
                MiuixTheme.colorScheme.onPrimary
            }
            Box(
                Modifier
                    .onGloballyPositioned { coords ->
                        buttonCenter = Offset(
                            coords.positionInRoot().x + coords.size.width / 2f,
                            coords.positionInRoot().y + coords.size.height / 2f,
                        )
                    }
                    .heightIn(min = 48.dp)
                    .clip(xpShape(16.dp))
                    .background(pillContainer)
                    .clickable { onAction(buttonCenter) }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (cached) "安装" else "下载",
                    style = MiuixTheme.textStyles.button,
                    color = pillContent,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RepoFilterSheet(
    chip89: Boolean,
    onChip89: (Boolean) -> Unit,
    chip100: Boolean,
    onChip100: (Boolean) -> Unit,
    chipLsp: Boolean,
    onChipLsp: (Boolean) -> Unit,
    recentDays: Int,
    onRecentDays: (Int) -> Unit,
    statuses: Set<Int>,
    onStatuses: (Set<Int>) -> Unit,
    authorFilter: String?,
    onClearAuthor: () -> Unit,
    scopeTarget: String?,
    onClearScope: () -> Unit,
    onPickScope: () -> Unit,
    broadSearch: Boolean,
    onBroadSearch: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onReset: () -> Unit,
) {
    BackHandler(enabled = true) { onDismiss() }
    BottomSheet(onDismiss = onDismiss) {
        SheetHeader(title = "筛选", onReset = onReset, onDismiss = onDismiss)
        Spacer(Modifier.height(12.dp))
        PanelRow("框架支持") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("XP89", chip89, { onChip89(!chip89) })
                Chip("XP100", chip100, { onChip100(!chip100) })
                Chip("LSPatch", chipLsp, { onChipLsp(!chipLsp) })
            }
        }
        PanelRow("更新时间") {
            SegmentedControl(
                options = listOf("不限", "近7天", "近30天"),
                selectedIndex = when (recentDays) {
                    7 -> 1
                    30 -> 2
                    else -> 0
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { index -> onRecentDays(listOf(0, 7, 30)[index]) }
        }
        PanelRow("安装状态") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(0 to "已安装", 1 to "可更新", 2 to "已下载", 3 to "未安装").forEach { (code, label) ->
                    Chip(
                        text = label,
                        selected = code in statuses,
                        onClick = {
                            onStatuses(if (code in statuses) statuses - code else statuses + code)
                        },
                    )
                }
            }
        }
        PanelRow("作用域") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    scopeTarget?.let { "作用目标：" + scopeLabel(it) } ?: "未选择",
                    style = MiuixTheme.textStyles.body2,
                    color = if (scopeTarget != null) {
                        MiuixTheme.colorScheme.onSurface
                    } else {
                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (scopeTarget != null) {
                    Box(
                        Modifier
                            .heightIn(min = 48.dp)
                            .clip(xpShape(8.dp))
                            .clickable { onClearScope() }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "清除",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
                Box(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clip(xpShape(8.dp))
                        .clickable { onPickScope() }
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "选择",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.primary,
                    )
                }
            }
        }
        PanelRow("作者") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    authorFilter ?: "未筛选",
                    style = MiuixTheme.textStyles.body2,
                    color = if (authorFilter != null) {
                        MiuixTheme.colorScheme.onSurface
                    } else {
                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (authorFilter != null) {
                    Box(
                        Modifier
                            .heightIn(min = 48.dp)
                            .clip(xpShape(8.dp))
                            .clickable { onClearAuthor() }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "清除",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
        }
        PanelRow("搜索范围") {
            SegmentedControl(
                options = listOf("基本信息", "含 README 全文"),
                selectedIndex = if (broadSearch) 1 else 0,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { index -> onBroadSearch(index == 1) }
        }
    }
}

@Composable
private fun PanelRow(label: String, content: @Composable () -> Unit) {
    Column(Modifier.padding(vertical = 8.dp)) {
        Text(
            label,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        content()
    }
}

@Composable
internal fun DownloadsScreen(
    modules: List<RepoStore.RepoModule>,
    entries: List<RepoStore.DownloadEntry>,
    snapshot: RepoInstallSnapshot,
    busy: Boolean,
    onInstall: (RepoStore.DownloadEntry) -> Unit,
    onDelete: (RepoStore.DownloadEntry) -> Unit,
    onClearAll: () -> Unit,
    onOpenRepo: () -> Unit,
    onOpenDetail: (RepoStore.RepoModule) -> Unit,
) {
    val modulesByPackage = remember(modules) { modules.associateBy { it.packageName } }
    var confirmClear by remember { mutableStateOf(false) }
    if (confirmClear) {
        XPatchDialog(
            onDismiss = { confirmClear = false },
            title = "清空下载",
            actions = listOf(
                DialogAction("取消", onClick = { confirmClear = false }),
                DialogAction("清空", onClick = {
                    confirmClear = false
                    onClearAll()
                }),
            ),
        ) {
            Text(
                "将删除 " + entries.size + " 个已下载的模块安装包（约 " +
                    readableSize(entries.sumOf { it.size }) + "），已安装的模块不受影响。",
                style = MiuixTheme.textStyles.footnote1.tabularNumbers(),
            )
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "共 " + entries.size + " 个 · " + readableSize(entries.sumOf { it.size }),
                style = MiuixTheme.textStyles.footnote1.tabularNumbers(),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.weight(1f),
            )
            MiuixTextButton(
                text = "全部清理",
                onClick = { confirmClear = true },
                enabled = entries.isNotEmpty(),
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
        LazyColumn(
            state = io.xpatch.ui.util.rememberPageScrollState(),
            contentPadding = PaddingValues(bottom = rememberListBottomPadding(false)),
        ) {
            if (entries.isEmpty()) {
                item {
                    EmptyState("还没有下载过模块") {
                        MiuixTextButton(text = "去仓库逛逛", onClick = onOpenRepo, modifier = Modifier.heightIn(min = 48.dp))
                    }
                }
            } else {
                items(
                    items = entries,
                    key = { it.key },
                    contentType = { "downloadEntry" },
                ) { entry ->
                    val module = modulesByPackage[entry.packageName]
                    val installed = snapshot.versionNameOf(entry.packageName)
                    val code = snapshot.versionCodeOf(entry.packageName)
                    val outdated = module != null &&
                        ModuleUpdate.isUpdate(module.version, module.versionCode, installed, code)
                    MiuixCard(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(xpShape(8.dp))
                                    .clickable(enabled = module != null) { module?.let(onOpenDetail) }
                                    .padding(vertical = 2.dp),
                            ) {
                                Text(
                                    module?.name ?: entry.fileName,
                                    style = MiuixTheme.textStyles.body1,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val status = if (!installed.isNullOrBlank()) "已安装(" + formatVersion(installed) + ")" else "未安装"
                                val meta = mutableListOf<String>()
                                meta.add(formatVersion(entry.version))
                                meta.add(readableSize(entry.size))
                                meta.add(formatTime(entry.time))
                                meta.add(status)
                                if (outdated) meta.add("仓库已有 " + formatVersion(module.version))
                                Text(
                                    meta.joinToString(" · "),
                                    style = MiuixTheme.textStyles.footnote2.tabularNumbers(),
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MiuixTextButton(
                                    text = "删除",
                                    onClick = { onDelete(entry) },
                                    enabled = !busy,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                    colors = ButtonDefaults.textButtonColors(
                                        textColor = MiuixTheme.colorScheme.error,
                                    ),
                                )
                                Spacer(Modifier.weight(1f))
                                MiuixButton(
                                    onClick = { onInstall(entry) },
                                    enabled = !busy,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text("安装")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RepoDetailScreen(
    module: RepoStore.RepoModule,
    installed: String?,
    installedVersionCode: Long?,
    cached: Boolean,
    busy: Boolean,
    readme: String?,
    versions: List<RepoStore.RemoteVersion> = emptyList(),
    versionsLoading: Boolean = false,
    onLoadVersions: (() -> Unit)? = null,
    onOpenVersion: ((RepoStore.RemoteVersion) -> Unit)? = null,
    onAction: () -> Unit,
    onOpenStore: () -> Unit,
) {
    val installedMatch = installed != null &&
        !ModuleUpdate.isUpdate(module.version, module.versionCode, installed, installedVersionCode)
    val actionLabel = if (cached) "安装" else "下载"
    val blocks = rememberMarkdownBlocks(readme)
    var showVersions by remember { mutableStateOf(false) }
    if (showVersions) {
        RepoVersionsDialog(
            versions = versions,
            loading = versionsLoading,
            currentVersion = module.version,
            busy = busy,
            onRetry = { onLoadVersions?.invoke() },
            onPick = { version ->
                onOpenVersion?.invoke(version)
            },
            onDismiss = { showVersions = false },
        )
    }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            item(key = "detail:header") {
                MiuixCard(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(top = 12.dp, bottom = 12.dp),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(module.name, style = MiuixTheme.textStyles.headline2)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            module.packageName,
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                formatVersion(module.version),
                                style = MiuixTheme.textStyles.footnote1.tabularNumbers(),
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.primary,
                            )
                            if (module.author.isNotBlank()) {
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    module.author,
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (installed != null) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "已安装 " + formatVersion(installed) + if (installedMatch) " · 已是最新" else " · 可更新",
                                style = MiuixTheme.textStyles.footnote1.tabularNumbers(),
                                fontWeight = if (installedMatch) FontWeight.Normal else FontWeight.Medium,
                                color = if (installedMatch) {
                                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                                } else {
                                    MiuixTheme.colorScheme.primary
                                },
                            )
                        }
                        val times = mutableListOf<String>()
                        if (module.createTime > 0L) times.add("创建 " + formatTime(module.createTime))
                        if (module.updateTime > 0L) times.add("更新 " + formatTime(module.updateTime))
                        if (times.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                times.joinToString(" · "),
                                style = MiuixTheme.textStyles.footnote2.tabularNumbers(),
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                }
            }

            item(key = "detail:compat") {
                CompatibilityCard(module)
            }

            if (onLoadVersions != null) {
                item(key = "detail:versions") {
                    MiuixCard(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(xpShape(16.dp))
                                .clickable {
                                    showVersions = true
                                    if (versions.isEmpty() && !versionsLoading) onLoadVersions()
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "历史版本",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                Icons.Rounded.ChevronRight,
                                null,
                                Modifier.size(20.dp),
                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                }
            }

            if (module.summary.isNotBlank()) {
                item(key = "detail:summary") {
                    GroupHeader("简介")
                    MiuixCard(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        Text(
                            module.summary,
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }

            if (!readme.isNullOrBlank()) {
                item(key = "detail:readme") {
                    GroupHeader("说明")
                }
                markdownItems(blocks)
            }
        }
        MiuixButton(
            onClick = onAction,
            enabled = !busy,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(top = 12.dp, bottom = 8.dp)
                .height(52.dp),
            cornerRadius = 16.dp,
        ) {
            if (busy) Spinner(color = MiuixTheme.colorScheme.onPrimary) else Text(actionLabel)
        }
        MiuixTextButton(
            text = "在仓库中查看",
            onClick = onOpenStore,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 16.dp)
                .height(48.dp),
        )
    }
}

@Composable
private fun RepoVersionsDialog(
    versions: List<RepoStore.RemoteVersion>,
    loading: Boolean,
    currentVersion: String,
    busy: Boolean,
    onRetry: () -> Unit,
    onPick: (RepoStore.RemoteVersion) -> Unit,
    onDismiss: () -> Unit,
) {
    XPatchDialog(
        onDismiss = onDismiss,
        title = "历史版本",
        actions = listOf(DialogAction("关闭", onClick = onDismiss)),
    ) {
        when {
            loading -> {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Spinner()
                }
            }
            versions.isEmpty() -> {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "没有可用的历史版本",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.height(10.dp))
                    MiuixTextButton(text = "重新加载", onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp))
                }
            }
            else -> {
                versions.forEachIndexed { index, version ->
                    if (index > 0) {
                        HorizontalDivider(
                            color = MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.3f),
                        )
                    }
                    val isCurrent = version.version == currentVersion
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(xpShape(8.dp))
                            .clickable(enabled = !busy && !isCurrent) { onPick(version) }
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                formatVersion(version.version),
                                style = MiuixTheme.textStyles.body2.tabularNumbers(),
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isCurrent) {
                                    MiuixTheme.colorScheme.primary
                                } else {
                                    MiuixTheme.colorScheme.onSurface
                                },
                            )
                            val meta = mutableListOf<String>()
                            if (version.updateTime > 0L) meta.add(formatTime(version.updateTime))
                            if (isCurrent) meta.add("当前版本")
                            if (meta.isNotEmpty()) {
                                Text(
                                    meta.joinToString(" · "),
                                    style = MiuixTheme.textStyles.footnote2.tabularNumbers(),
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                        if (!isCurrent) {
                            Text(
                                "下载",
                                style = MiuixTheme.textStyles.footnote1,
                                fontWeight = FontWeight.Medium,
                                color = if (busy) {
                                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                                } else {
                                    MiuixTheme.colorScheme.onPrimaryContainer
                                },
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .clip(xpShape(14.dp))
                                    .background(
                                        if (busy) {
                                            MiuixTheme.colorScheme.surfaceContainerHigh
                                        } else {
                                            MiuixTheme.colorScheme.primaryContainer
                                        },
                                    )
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompatibilityCard(module: RepoStore.RepoModule) {
    val scopes = (module.scope89 + module.scope100).distinct()
    val supports = mutableListOf<String>()
    if (module.supports89) supports.add("XP89")
    if (module.supports100) supports.add("XP100")
    if (module.lspMax > 0) supports.add("LSPatch≤" + module.lspMax)
    if (module.legacyMax > 0) supports.add("Legacy≤" + module.legacyMax)
    GroupHeader("兼容性")
    MiuixCard(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            if (supports.isNotEmpty()) {
                Text(
                    supports.joinToString(" · "),
                    style = MiuixTheme.textStyles.footnote1.tabularNumbers(),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            if (scopes.isNotEmpty()) {
                if (supports.isNotEmpty()) Spacer(Modifier.height(10.dp))
                Text(
                    "作用域 " + scopes.size + " 个：" + scopes.take(8).joinToString("、") +
                        if (scopes.size > 8) " 等" else "",
                    style = MiuixTheme.textStyles.footnote1.tabularNumbers(),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}
