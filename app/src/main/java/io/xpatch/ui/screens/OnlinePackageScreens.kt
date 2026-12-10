package io.xpatch.ui.screens
import android.content.Intent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import android.content.ClipData
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.xpatch.data.DownloadCenter
import io.xpatch.data.OnlinePackageStore
import io.xpatch.data.SoftwareSource
import io.xpatch.ui.components.DialogAction
import io.xpatch.ui.components.Spinner
import io.xpatch.ui.components.XPatchDialog
import io.xpatch.ui.format.formatTime
import io.xpatch.ui.format.formatVersion
import io.xpatch.ui.format.readableSize
import io.xpatch.ui.format.tabularNumbers
import io.xpatch.ui.util.rememberShowMessage
import top.yukonga.miuix.kmp.window.WindowListPopup
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider as MiuixDivider
import top.yukonga.miuix.kmp.basic.DropdownImpl
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import io.xpatch.ui.theme.IconSize
import io.xpatch.ui.theme.PagePad
import io.xpatch.ui.theme.Radius
import io.xpatch.ui.theme.Space
import io.xpatch.ui.theme.adaptiveDialogListHeight
import io.xpatch.ui.theme.adaptiveLoadingHeight
import io.xpatch.ui.theme.xpShape
internal data class OnlinePrompt(
    val app: OnlinePackageStore.OnlineApp,
    val versions: List<OnlinePackageStore.OnlineVersion>,
    val loading: Boolean,
    val error: String?,
    val currentVersion: String = "",
    val latestVersion: String = "",
)

internal data class OnlineProgress(
    val app: OnlinePackageStore.OnlineApp,
    val version: OnlinePackageStore.OnlineVersion,
    val taskId: Long,
)

@Composable
internal fun OnlinePromptDialog(
    prompt: OnlinePrompt,
    cached: List<OnlinePackageStore.OnlineEntry>,
    source: SoftwareSource,
    onSourceChange: (SoftwareSource) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onUse: (OnlinePackageStore.OnlineVersion, Boolean) -> Unit,
) {
    var selected by remember(prompt.app.packageName, prompt.versions, prompt.latestVersion) {
        mutableStateOf(
            prompt.versions.firstOrNull { it.version == prompt.latestVersion }
                ?: prompt.versions.firstOrNull(),
        )
    }
    var query by remember(prompt.app.packageName) { mutableStateOf("") }
    var sourceMenu by remember(prompt.app.packageName) { mutableStateOf(false) }
    val filtered = remember(prompt.versions, query) {
        if (query.isBlank()) {
            prompt.versions
        } else {
            val q = query.trim()
            prompt.versions.filter {
                it.version.contains(q, true) || it.versionCode.contains(q) || it.sizeText.contains(q, true)
            }
        }
    }
    val hasList = !prompt.loading && prompt.error == null && prompt.versions.isNotEmpty()
    XPatchDialog(
        onDismiss = onDismiss,
        title = "在线版本",
        fixedContentHeight = if (hasList) adaptiveDialogListHeight() else null,
        scrollableContent = !hasList,
        actions = listOf(
            DialogAction("取消", onClick = onDismiss),
            DialogAction("仅下载", enabled = selected != null, onClick = { selected?.let { onUse(it, true) } }),
            DialogAction("下载并打包", enabled = selected != null, onClick = { selected?.let { onUse(it, false) } }),
        ),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "当前 " + prompt.currentVersion.ifBlank { "—" }.let { if (it == "—") it else formatVersion(it) },
                style = MiuixTheme.textStyles.footnote2.tabularNumbers(),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Text(
                "  ·  最新 ",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Text(
                prompt.latestVersion.ifBlank { "—" }.let { if (it == "—") it else formatVersion(it) },
                style = MiuixTheme.textStyles.footnote2.tabularNumbers(),
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.primary,
            )
            Spacer(Modifier.weight(1f))
            Box {
                Row(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clip(xpShape(Radius.chip))
                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.08f))
                        .clickable { sourceMenu = true }
                        .padding(horizontal = Space.s, vertical = Space.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        prompt.app.source.label,
                        style = MiuixTheme.textStyles.footnote2,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.primary,
                    )
                    Icon(
                        Icons.Rounded.ArrowDropDown,
                        contentDescription = "切换软件源",
                        tint = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                }
                WindowListPopup(
                    show = sourceMenu,
                    onDismissRequest = { sourceMenu = false },
                ) {
                    ListPopupColumn {
                        val sources = SoftwareSource.entries
                        val activeIndex = sources.indexOf(source)
                        sources.forEachIndexed { index, entry ->
                            DropdownImpl(
                                text = entry.label,
                                optionSize = sources.size,
                                isSelected = index == activeIndex,
                                index = index,
                                onSelectedIndexChange = {
                                    sourceMenu = false
                                    onSourceChange(entry)
                                },
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(Space.s))
        when {
            prompt.loading -> {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(adaptiveLoadingHeight()),
                    contentAlignment = Alignment.Center,
                ) {
                    Spinner()
                }
            }

            prompt.error != null -> {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Space.m, vertical = Space.l),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        prompt.error,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(Space.m))
                    MiuixTextButton(text = "重试", onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp))
                }
            }

            prompt.versions.isEmpty() -> {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = Space.xl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "没有找到可用的历史版本",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }

            else -> {
                Column(Modifier.fillMaxSize()) {
                    val queryState = rememberTextFieldState(query)
                    LaunchedEffect(queryState.text) { query = queryState.text.toString() }
                    MiuixTextField(
                        state = queryState,
                        modifier = Modifier.fillMaxWidth(),
                        label = "搜索版本号",
                        useLabelAsPlaceholder = true,
                        textStyle = MiuixTheme.textStyles.footnote1,
                        lineLimits = TextFieldLineLimits.SingleLine,
                    )
                    Spacer(Modifier.height(Space.xs))
                    Text(
                        filtered.size.toString() + " 个版本" +
                            if (query.isNotBlank()) " · 已筛选" else "",
                        style = MiuixTheme.textStyles.footnote2.tabularNumbers(),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.height(Space.xxs))
                    androidx.compose.foundation.lazy.LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                    if (filtered.isEmpty()) {
                        item {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = Space.xxl),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "没有找到可用的历史版本",
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    }
                    items(
                        filtered.size,
                        key = { filtered[it].versionCode },
                    ) { index ->
                        val version = filtered[index]
                        if (index > 0) {
                            MiuixDivider(
                                color = MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.4f),
                            )
                        }
                        val isSelected = selected?.versionCode == version.versionCode
                        val cachedEntry = cached.firstOrNull { it.versionCode == version.versionCode }
                        val isLatest = version.version == prompt.latestVersion
                        val isCurrent = prompt.currentVersion.isNotBlank() && version.version == prompt.currentVersion
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(xpShape(Radius.control))
                                .background(
                                    if (isSelected) {
                                        MiuixTheme.colorScheme.primary.copy(alpha = 0.1f)
                                    } else {
                                        Color.Transparent
                                    },
                                )
                                .clickable { selected = version }
                                .padding(horizontal = Space.m, vertical = Space.m),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        formatVersion(version.version),
                                        style = MiuixTheme.textStyles.body2.tabularNumbers(),
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isSelected) {
                                            MiuixTheme.colorScheme.primary
                                        } else {
                                            MiuixTheme.colorScheme.onSurface
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (isLatest) {
                                        Spacer(Modifier.width(Space.xs))
                                        VersionBadge("最新版", MiuixTheme.colorScheme.primary)
                                    }
                                }
                                val meta = mutableListOf<String>()
                                if (version.releaseText.isNotBlank()) meta.add(version.releaseText)
                                if (version.sizeText.isNotBlank()) meta.add(version.sizeText)
                                if (isCurrent) meta.add("当前版本")
                                if (cachedEntry != null) meta.add("已下载")
                                if (meta.isNotEmpty()) {
                                    Text(
                                        meta.joinToString(" · "),
                                        style = MiuixTheme.textStyles.footnote1.tabularNumbers(),
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (version.summary.isNotBlank()) {
                                    Spacer(Modifier.height(Space.xxs))
                                    Text(
                                        version.summary,
                                        style = MiuixTheme.textStyles.footnote2,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Spacer(Modifier.width(Space.m))
                            Box(
                                Modifier
                                    .size(IconSize.normal)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) {
                                            MiuixTheme.colorScheme.primary
                                        } else {
                                            Color.Transparent
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isSelected) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(IconSize.small),
                                    )
                                }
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
internal fun OriginalsPanel(
    entries: List<OnlinePackageStore.OnlineEntry>,
    totalSize: Long,
    onOpen: (OnlinePackageStore.OnlineEntry) -> Unit,
    onDelete: (OnlinePackageStore.OnlineEntry) -> Unit,
    error: String? = null,
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = PagePad.horizontal, vertical = Space.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                entries.size.toString() + " 个原包 · " + readableSize(totalSize),
                style = MiuixTheme.textStyles.footnote1.tabularNumbers(),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.weight(1f),
            )
        }
        if (error != null) {
            Text(
                "原包读取失败：" + error,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.error,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PagePad.horizontal),
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Space.m),
        ) {
            OnlineDownloadEntries(
                entries = entries,
                onOpen = onOpen,
                onDelete = onDelete,
            )
        }
    }
}

@Composable
private fun VersionBadge(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(
        text,
        style = MiuixTheme.textStyles.footnote2,
        fontWeight = FontWeight.Medium,
        color = color,
        maxLines = 1,
        modifier = Modifier
            .clip(xpShape(Radius.chip))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = Space.xs, vertical = Space.xxs),
    )
}

@Composable
internal fun OnlineNoticeDialog(
    title: String,
    message: String,
    rawError: String,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
) {
    XPatchDialog(
        onDismiss = onDismiss,
        title = title,
        actions = listOf(
            DialogAction("关闭", onClick = onDismiss),
            DialogAction("重试", onClick = onRetry),
        ),
    ) {
        Text(message, style = MiuixTheme.textStyles.body2)
        Spacer(Modifier.height(Space.l))
        Text(
            "原始信息",
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.height(Space.s))
        MiuixTextField(
            value = rawError,
            onValueChange = {},
            readOnly = true,
            modifier = Modifier.fillMaxWidth(),
            textStyle = MiuixTheme.textStyles.footnote2,
            minLines = 3,
            maxLines = 6,
        )
    }
}

@Composable
internal fun OnlineProgressDialog(
    progress: OnlineProgress,
    task: DownloadCenter.Task?,
    onHide: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onFailedLink: (String) -> Unit,
    onDone: () -> Unit,
) {
    val done = task?.done == true
    val failed = task?.failed
    XPatchDialog(
        onDismiss = onHide,
        title = "下载原包",
        dismissible = true,
        actions = buildList {
            if (failed != null) {
                add(DialogAction("复制链接", onClick = { onFailedLink(progress.version.downloadUrl) }))
                add(DialogAction(if (done) "完成" else "隐藏", onClick = if (done) onDone else onHide))
                add(DialogAction("重试", onClick = onRetry))
            } else {
                add(DialogAction(if (done) "完成" else "隐藏", onClick = if (done) onDone else onHide))
            }
        },
    ) {
        Text(
            progress.app.name + " " + formatVersion(progress.version.version),
            style = MiuixTheme.textStyles.body2.tabularNumbers(),
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val progressMeta = listOfNotNull(
            progress.version.releaseText.takeIf { it.isNotBlank() },
            progress.version.sizeText.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        if (progressMeta.isNotBlank()) {
            Spacer(Modifier.height(Space.xxs))
            Text(
                progressMeta,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(Space.m))
        when {
            done -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.size(IconSize.normal),
                    )
                    Spacer(Modifier.width(Space.s))
                    Text(
                        "下载完成",
                        style = MiuixTheme.textStyles.body2,
                    )
                }
            }

            failed != null -> {
                Row {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.error,
                        modifier = Modifier.size(IconSize.normal),
                    )
                    Spacer(Modifier.width(Space.s))
                    Column(Modifier.weight(1f)) {
                        Text(
                            failed,
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.error,
                        )
                        Spacer(Modifier.height(Space.xs))
                        Text(
                            "可以复制原始链接用浏览器下载，或点击重试。",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        if (progress.version.source == SoftwareSource.WANDOUJIA) {
                            Spacer(Modifier.height(Space.xxs))
                            Text(
                                "下载源可能受限，可在设置中更换。",
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                }
            }

            else -> {
                val percent = task?.percent ?: 0
                LinearProgressIndicator(
                    progress = { percent / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(Space.xs))
                Text(
                    if (percent > 0) percent.toString() + "%" else "正在准备下载…",
                    style = MiuixTheme.textStyles.footnote1.tabularNumbers(),
                    fontWeight = if (percent > 0) FontWeight.Medium else FontWeight.Normal,
                    color = if (percent > 0) {
                        MiuixTheme.colorScheme.onSurface
                    } else {
                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                    },
                )
                Spacer(Modifier.height(Space.m))
                MiuixTextButton(text = "取消下载", onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp))
            }
        }
    }
}

@Composable
internal fun OnlineFailedLinkDialog(
    url: String,
    detailUrl: String = "",
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val showMessage = rememberShowMessage()
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }
    val browserUrl = detailUrl
    val usableUrl = url.ifBlank { browserUrl }
    XPatchDialog(
        onDismiss = onDismiss,
        title = "下载链接",
        actions = buildList {
            add(DialogAction("取消", onClick = onDismiss))
            if (browserUrl.isNotBlank()) {
                add(
                    DialogAction(
                        "浏览器打开",
                        onClick = {
                            val opened = runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, android.net.Uri.parse(browserUrl))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }.isSuccess
                            if (!opened) {
                                showMessage("无法打开浏览器，请复制链接手动打开")
                            }
                        },
                    ),
                )
            }
        },
    ) {
        Text(
            when {
                url.isBlank() && browserUrl.isBlank() -> "暂时没有可用的下载链接。"
                url.isBlank() -> "暂时没有可用的下载链接，可打开详情页手动下载。"
                else -> "自动下载失败，可复制链接或打开详情页手动下载。"
            },
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.height(Space.m))
        MiuixTextField(
            value = usableUrl,
            onValueChange = {},
            readOnly = true,
            modifier = Modifier.fillMaxWidth(),
            textStyle = MiuixTheme.textStyles.footnote2,
            minLines = 2,
            maxLines = 5,
        )
        Spacer(Modifier.height(Space.xs))
        MiuixTextButton(
            text = if (copied) "已复制" else "复制链接",
            modifier = Modifier.heightIn(min = 48.dp),
            onClick = {
                scope.launch {
                    clipboard.setClipEntry(
                        ClipEntry(ClipData.newPlainText("XPatch", usableUrl)),
                    )
                }
                copied = true
            },
        )
    }
}

@Composable
internal fun OnlineStatusCapsule(
    percent: Int?,
    state: OnlineCapsuleState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = when (state) {
        OnlineCapsuleState.CHECKING -> MiuixTheme.colorScheme.secondaryContainer
        OnlineCapsuleState.FOUND -> MiuixTheme.colorScheme.primaryContainer
        OnlineCapsuleState.DOWNLOADING -> MiuixTheme.colorScheme.primaryContainer
        OnlineCapsuleState.DONE -> MiuixTheme.colorScheme.tertiaryContainer
        OnlineCapsuleState.HIDDEN -> MiuixTheme.colorScheme.surfaceVariant
    }
    val content = when (state) {
        OnlineCapsuleState.CHECKING -> MiuixTheme.colorScheme.onSecondaryContainer
        OnlineCapsuleState.FOUND -> MiuixTheme.colorScheme.onPrimaryContainer
        OnlineCapsuleState.DOWNLOADING -> MiuixTheme.colorScheme.onPrimaryContainer
        OnlineCapsuleState.DONE -> MiuixTheme.colorScheme.onTertiaryContainer
        OnlineCapsuleState.HIDDEN -> MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    val colorSpec = tween<Color>(durationMillis = 160, easing = EaseOut)
    val animatedContainer by animateColorAsState(targetValue = container, animationSpec = colorSpec, label = "capsuleContainer")
    val animatedContent by animateColorAsState(targetValue = content, animationSpec = colorSpec, label = "capsuleContent")
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .background(animatedContainer)
            .clickable { onClick() }
            .padding(horizontal = Space.m, vertical = Space.s),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (state == OnlineCapsuleState.DOWNLOADING) {
                Spinner(size = IconSize.small, strokeWidth = IconSize.stroke, color = animatedContent)
                Spacer(Modifier.width(Space.s))
            }
            when (state) {
                OnlineCapsuleState.CHECKING -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Spinner(size = IconSize.tiny, strokeWidth = IconSize.stroke, color = animatedContent)
                    Spacer(Modifier.width(Space.xs))
                    Text("查找在线版本…", style = MiuixTheme.textStyles.footnote1, color = animatedContent)
                }

                OnlineCapsuleState.FOUND -> Text(
                    "发现在线版本 · 点此查看",
                    style = MiuixTheme.textStyles.footnote1,
                    color = animatedContent,
                )

                OnlineCapsuleState.DOWNLOADING -> Text(
                    if (percent != null) "下载原包 $percent%" else "下载原包…",
                    style = MiuixTheme.textStyles.footnote1.tabularNumbers(),
                    color = animatedContent,
                )

                OnlineCapsuleState.DONE -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(IconSize.tiny), tint = animatedContent)
                    Spacer(Modifier.width(Space.xs))
                    Text("原包已就绪 · 点此打包", style = MiuixTheme.textStyles.footnote1, color = animatedContent)
                }

                OnlineCapsuleState.HIDDEN -> Text(
                    "在线版本",
                    style = MiuixTheme.textStyles.footnote1,
                    color = animatedContent,
                )
            }
        }
    }
}

internal enum class OnlineCapsuleState {
    CHECKING,
    FOUND,
    DOWNLOADING,
    DONE,
    HIDDEN,
}

@Composable
internal fun OnlineDownloadEntries(
    entries: List<OnlinePackageStore.OnlineEntry>,
    onOpen: (OnlinePackageStore.OnlineEntry) -> Unit,
    onDelete: (OnlinePackageStore.OnlineEntry) -> Unit,
) {
    if (entries.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Space.xl),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "还没有下载的原包\n选中应用后可下载在线版本",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        return
    }
    Column(Modifier.fillMaxWidth()) {
        entries.forEach { entry ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(xpShape(Radius.control))
                    .background(MiuixTheme.colorScheme.surface)
                    .clickable { onOpen(entry) }
                    .padding(horizontal = Space.m, vertical = Space.m),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        entry.name.ifBlank { entry.packageName },
                        style = MiuixTheme.textStyles.body2,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOfNotNull(
                            formatVersion(entry.version),
                            readableSize(entry.size),
                            formatTime(entry.time).takeIf { it.isNotBlank() },
                        ).joinToString(" · "),
                        style = MiuixTheme.textStyles.footnote2.tabularNumbers(),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(Space.s))
                MiuixTextButton(
                    text = "删除",
                    onClick = { onDelete(entry) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.textButtonColors(
                        textColor = MiuixTheme.colorScheme.error,
                    ),
                )
            }
            Spacer(Modifier.height(Space.s))
        }
    }
}
