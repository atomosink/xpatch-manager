package io.xpatch.ui.screens
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.foundation.LocalIndication
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.xpatch.data.PatchExportRef
import io.xpatch.data.PatchRecord
import io.xpatch.ui.components.DialogAction
import io.xpatch.ui.components.EmptyState
import io.xpatch.ui.components.PullRefreshBox
import io.xpatch.ui.components.SegmentedControl
import io.xpatch.ui.components.XPatchDialog
import io.xpatch.ui.format.formatDateTime
import io.xpatch.ui.format.readableSize
import io.xpatch.ui.theme.HitArea
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import io.xpatch.ui.theme.PagePad
import io.xpatch.ui.theme.Radius
import io.xpatch.ui.theme.Space
import io.xpatch.ui.theme.xpShape
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.theme.MiuixTheme
@Composable
internal fun PatchHistoryScreen(
    records: List<PatchRecord>,
    totalSize: Long,
    limit: Int,
    refreshing: Boolean,
    deletePromptRequired: Boolean,
    defaultDeleteArtifact: Boolean,
    onRefresh: () -> Unit,
    onInstall: (PatchRecord) -> Unit,
    onShare: (PatchRecord) -> Unit,
    onExport: (PatchRecord) -> Unit,
    onDeleteExport: (PatchRecord, PatchExportRef) -> Unit,
    onDelete: (PatchRecord, Boolean, Boolean) -> Unit,
    onClearMissing: () -> Unit,
    onOpenSettings: () -> Unit,
    tabIndex: Int = 0,
    onTabChange: (Int) -> Unit = {},
    originalsBadge: Int = 0,
    originalsContent: (@Composable () -> Unit)? = null,
) {
    val tabs = buildList {
        add("打包历史")
        if (originalsContent != null) add("原包" + if (originalsBadge > 0) " " + originalsBadge else "")
    }
    Column(Modifier.fillMaxSize()) {
        if (originalsContent != null) {
            SegmentedControl(
                options = tabs,
                selectedIndex = tabIndex,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PagePad.horizontal, vertical = Space.s),
                onSelect = onTabChange,
            )
        }
        if (tabIndex == 1 && originalsContent != null) {
            originalsContent()
        } else {
            PatchHistoryPanel(
                records = records,
                totalSize = totalSize,
                limit = limit,
                refreshing = refreshing,
                deletePromptRequired = deletePromptRequired,
                defaultDeleteArtifact = defaultDeleteArtifact,
                onRefresh = onRefresh,
                onInstall = onInstall,
                onShare = onShare,
                onExport = onExport,
                onDeleteExport = onDeleteExport,
                onDelete = onDelete,
                onClearMissing = onClearMissing,
                onOpenSettings = onOpenSettings,
            )
        }
    }
}

@Composable
private fun PatchHistoryPanel(
    records: List<PatchRecord>,
    totalSize: Long,
    limit: Int,
    refreshing: Boolean,
    deletePromptRequired: Boolean,
    defaultDeleteArtifact: Boolean,
    onRefresh: () -> Unit,
    onInstall: (PatchRecord) -> Unit,
    onShare: (PatchRecord) -> Unit,
    onExport: (PatchRecord) -> Unit,
    onDeleteExport: (PatchRecord, PatchExportRef) -> Unit,
    onDelete: (PatchRecord, Boolean, Boolean) -> Unit,
    onClearMissing: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var pending by remember { mutableStateOf<PatchRecord?>(null) }
    val requestDelete: (PatchRecord) -> Unit = { record ->
        if (deletePromptRequired) {
            pending = record
        } else {
            onDelete(record, defaultDeleteArtifact, false)
        }
    }
    pending?.let { record ->
        DeleteRecordDialog(
            record = record,
            defaultDeleteArtifact = defaultDeleteArtifact,
            onDismiss = { pending = null },
            onConfirm = { deleteArtifact, rememberChoice ->
                pending = null
                onDelete(record, deleteArtifact, rememberChoice)
            },
        )
    }
    Column(Modifier.fillMaxSize()) {
        HistoryHeader(
            count = records.size,
            limit = limit,
            totalSize = totalSize,
            canClear = records.any { !it.hasArtifact() },
            onClearMissing = onClearMissing,
        )
        PullRefreshBox(
            refreshing = refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                state = io.xpatch.ui.util.rememberPageScrollState(),
                contentPadding = PaddingValues(bottom = io.xpatch.ui.util.rememberListBottomPadding(false)),
            ) {
                if (records.isEmpty()) {
                    item(key = "history-empty") {
                        EmptyState("还没有打包过的产物\n回到首页添加应用，就能去打包了")
                    }
                } else {
                    items(records, key = { it.id }) { record ->
                        HistoryEntry(
                            record = record,
                            onInstall = onInstall,
                            onShare = onShare,
                            onExport = onExport,
                            onDeleteExport = onDeleteExport,
                            onDelete = requestDelete,
                        )
                    }
                    if (limit > 0 && records.size >= limit) {
                        item(key = "history-settings") {
                            HistorySettingsHint(
                                limit = limit,
                                onOpenSettings = onOpenSettings,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryHeader(
    count: Int,
    limit: Int,
    totalSize: Long,
    canClear: Boolean,
    onClearMissing: () -> Unit,
) {
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary

    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = PagePad.container, end = Space.s, top = Space.m, bottom = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "共 " + count + " 条",
            style = MiuixTheme.textStyles.body2,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier.padding(end = Space.s),
        )
        Text(
            "上限 " + limit + " 条 · 占用 " + readableSize(totalSize),
            style = MiuixTheme.textStyles.footnote1,
            color = secondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        MiuixTextButton(
            text = "清理失效",
            onClick = onClearMissing,
            enabled = canClear,
        )
    }
}

@Composable
private fun HistoryEntry(
    record: PatchRecord,
    onInstall: (PatchRecord) -> Unit,
    onShare: (PatchRecord) -> Unit,
    onExport: (PatchRecord) -> Unit,
    onDeleteExport: (PatchRecord, PatchExportRef) -> Unit,
    onDelete: (PatchRecord) -> Unit,
) {

        MiuixCard(
            modifier = Modifier
                .padding(horizontal = PagePad.container)
                .padding(bottom = Space.m),
        ) {
            HistoryEntryBody(record, onInstall, onShare, onExport, onDeleteExport, onDelete)
        }

}

@Composable
private fun HistoryEntryBody(
    record: PatchRecord,
    onInstall: (PatchRecord) -> Unit,
    onShare: (PatchRecord) -> Unit,
    onExport: (PatchRecord) -> Unit,
    onDeleteExport: (PatchRecord, PatchExportRef) -> Unit,
    onDelete: (PatchRecord) -> Unit,
) {
    val primary = MiuixTheme.colorScheme.primary
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary

    val artifact = record.hasArtifact()
    var exportsOpen by remember(record.id) { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = PagePad.horizontal, vertical = Space.m),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                record.label.ifBlank { record.packageName },
                style = MiuixTheme.textStyles.body1,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            HistoryBadge(
                text = if (artifact) "可复用" else "仅记录",
                color = if (artifact) primary else secondary,
            )
        }
        Spacer(Modifier.height(Space.xs))
        Text(
            historySummary(record),
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = FontWeight.Medium,
            color = secondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (record.optionSummary.isNotBlank()) {
            var infoExpanded by remember(record.id) { mutableStateOf(false) }
            var infoOverflow by remember(record.id) { mutableStateOf(false) }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(xpShape(Radius.control))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = if (infoOverflow) LocalIndication.current else null,
                        enabled = infoOverflow,
                    ) { infoExpanded = !infoExpanded }
                    .heightIn(min = if (infoOverflow) HitArea.minimum else 0.dp)
                    .padding(horizontal = Space.s, vertical = Space.s),
                verticalAlignment = if (infoExpanded) Alignment.Top else Alignment.CenterVertically,
            ) {
                Text(
                    record.optionSummary,
                    style = if (infoExpanded) MiuixTheme.textStyles.footnote1 else MiuixTheme.textStyles.footnote2,
                    color = if (infoExpanded) MiuixTheme.colorScheme.onSurface else secondary,
                    maxLines = if (infoExpanded) Int.MAX_VALUE else 1,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { if (!infoExpanded) infoOverflow = it.hasVisualOverflow },
                    modifier = Modifier.weight(1f),
                )
                if (infoOverflow) {
                    Icon(
                        imageVector = if (infoExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (infoExpanded) "收起信息" else "展开信息",
                        tint = primary,
                        modifier = Modifier
                            .padding(start = Space.xs)
                            .size(HitArea.icon),
                    )
                }
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(top = Space.m),
            color = MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.5f),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = Space.xs),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MiuixButton(
                onClick = { onInstall(record) },
                enabled = artifact,
                modifier = Modifier.heightIn(min = HitArea.minimum),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text("安装")
            }
            HistoryAction("分享", enabled = artifact) { onShare(record) }
            HistoryAction("导出", enabled = artifact) { onExport(record) }
            HistoryAction("删除", destructive = true) { onDelete(record) }
        }
        if (record.exports.isNotEmpty()) {
            Spacer(Modifier.height(Space.xs))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(xpShape(8.dp))
                    .clickable { exportsOpen = !exportsOpen }
                    .padding(horizontal = Space.xs, vertical = Space.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "已导出 " + record.exports.size + " 份",
                    style = MiuixTheme.textStyles.footnote2,
                    fontWeight = FontWeight.Medium,
                    color = primary,
                )
                Icon(
                    imageVector = if (exportsOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (exportsOpen) "收起导出记录" else "展开导出记录",
                    tint = primary,
                    modifier = Modifier
                        .padding(start = 2.dp)
                        .size(16.dp),
                )
            }
            if (exportsOpen) {
                record.exports.forEach { ref ->
                    ExportLine(
                        ref = ref,
                        exists = record.exportExists(ref),
                        secondary = secondary,
                        onRemove = { onDeleteExport(record, ref) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ExportLine(
    ref: PatchExportRef,
    exists: Boolean,
    secondary: Color,
    onRemove: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = Space.m, top = Space.xs, end = Space.xs, bottom = Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                ref.name,
                style = MiuixTheme.textStyles.footnote1,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(Space.xxs))
            Text(
                if (exists) {
                    formatDateTime(ref.time)
                } else {
                    formatDateTime(ref.time) + " · 文件已丢失"
                },
                style = MiuixTheme.textStyles.footnote2,
                color = if (exists) secondary else MiuixTheme.colorScheme.error,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HistoryAction("删除", destructive = true, onClick = onRemove)
    }
}

@Composable
private fun HistoryBadge(text: String, color: Color) {
    Text(
        text,
        style = MiuixTheme.textStyles.footnote1,
        fontWeight = FontWeight.Normal,
        color = color,
        maxLines = 1,
    )
}

@Composable
private fun HistoryAction(
    text: String,
    enabled: Boolean = true,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    MiuixTextButton(
        text = text,
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.textButtonColors(
            color = Color.Transparent,
            textColor = if (destructive) {
                MiuixTheme.colorScheme.error
            } else {
                MiuixTheme.colorScheme.onSurfaceVariantSummary
            },
        ),
    )
}

@Composable
private fun HistorySettingsHint(
    limit: Int,
    onOpenSettings: () -> Unit,
) {
    MiuixCard(
        modifier = Modifier
            .padding(horizontal = PagePad.container)
            .padding(bottom = Space.m),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable { onOpenSettings() }
                .padding(horizontal = PagePad.horizontal, vertical = Space.m),
        ) {
            Text(
                "已达到记录上限 " + limit + " 条，新记录会挤掉最旧的记录 · 前往设置调整",
                style = MiuixTheme.textStyles.footnote1,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun DeleteRecordDialog(
    record: PatchRecord,
    defaultDeleteArtifact: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Boolean, Boolean) -> Unit,
) {
    var deleteArtifact by remember(record.id) { mutableStateOf(defaultDeleteArtifact) }
    var rememberChoice by remember(record.id) { mutableStateOf(false) }
    XPatchDialog(
        onDismiss = onDismiss,
        title = "删除打包记录",
        actions = listOf(
            DialogAction("取消", onClick = onDismiss),
            DialogAction("删除", destructive = true) { onConfirm(deleteArtifact, rememberChoice) },
        ),
    ) {
        Text(
            record.label.ifBlank { record.packageName } + " · " + readableSize(record.apkSize),
            style = MiuixTheme.textStyles.body2,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            if (deleteArtifact) {
                "记录与产物文件将一起删除，删除后无法恢复。"
            } else {
                "只删除记录，产物文件会保留在设备上。"
            },
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.height(10.dp))
        CheckLine("同时删除产物文件", deleteArtifact) { deleteArtifact = it }
        CheckLine("记住我的选择，下次不再询问", rememberChoice) { rememberChoice = it }
    }
}

@Composable
private fun CheckLine(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(xpShape(10.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = Space.xs, vertical = Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            state = if (checked) ToggleableState.On else ToggleableState.Off,
            onClick = { onCheckedChange(!checked) },
        )
        Spacer(Modifier.width(4.dp))
        Text(
            title,
            style = MiuixTheme.textStyles.body2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun historySummary(record: PatchRecord): String {
    val version = record.versionName.ifBlank { "未知版本" } + "（" + record.versionCode + "）"
    return listOf(
        version,
        formatDateTime(record.time),
        readableSize(record.apkSize),
    ).filter { it.isNotBlank() }.joinToString(" · ")
}
