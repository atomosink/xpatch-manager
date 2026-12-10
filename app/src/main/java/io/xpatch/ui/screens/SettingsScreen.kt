package io.xpatch.ui.screens
import io.xpatch.data.ManagerServices
import android.content.Context
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.xpatch.BuildConfig
import io.xpatch.data.BackupArchive
import io.xpatch.data.LiquidGlassLevel
import io.xpatch.data.ManagerSettings
import io.xpatch.data.ModuleApiStore
import io.xpatch.data.PermissionCenter
import io.xpatch.data.SettingsStore
import io.xpatch.data.ShellStatus
import io.xpatch.data.SoftwareSource
import io.xpatch.data.ThemeColor
import io.xpatch.data.XpUser
import io.xpatch.model.ModuleInfo
import io.xpatch.patch.InstallHelper
import io.xpatch.patch.PatchLog
import io.xpatch.ui.components.DialogAction
import io.xpatch.ui.components.SettingGroup
import io.xpatch.ui.components.SettingItem
import io.xpatch.ui.components.SettingSelectRow
import io.xpatch.ui.components.SettingSwitchItem
import io.xpatch.ui.components.UserTargetDialog
import io.xpatch.ui.components.XPatchDialog
import io.xpatch.ui.components.userTargetText
import io.xpatch.ui.format.readableSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.DropdownImpl
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.ColorPicker
import top.yukonga.miuix.kmp.basic.Checkbox as MiuixCheckbox
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import io.xpatch.ui.theme.seedOf
import io.xpatch.ui.theme.xpShape
import io.xpatch.ui.util.rememberListBottomPadding
import io.xpatch.ui.util.rememberPageScrollState
import io.xpatch.ui.util.rememberShowMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowListPopup
@Composable
internal fun SettingsScreen(
    settings: ManagerSettings,
    defaultSignatureName: String,
    exportLabel: String,
    exportLost: Boolean,
    shellStatus: io.xpatch.data.ShellStatus,
    onRequestShell: () -> Unit,
    onRecheckShell: () -> Unit,
    onOpenSignatures: () -> Unit,
    onThemeChange: (Int) -> Unit,
    onCustomSeedChange: (Long) -> Unit,
    onThemeColorChange: (ThemeColor) -> Unit,
    onMonetChange: (Boolean) -> Unit,
    onPaletteStyleChange: (Int) -> Unit,
    onOledDarkChange: (Boolean) -> Unit,
    onShowSystemChange: (Boolean) -> Unit,
    onBottomBarChange: (Int) -> Unit,
    onLiquidGlassLevelChange: (LiquidGlassLevel) -> Unit,
    onLogLevelChange: (Int) -> Unit,
    onSoftwareSourceChange: (SoftwareSource) -> Unit,
    onPickExportDir: () -> Unit,
    onClearExportDir: () -> Unit,
    onBackup: (Set<BackupArchive.Scope>) -> Unit,
    onRestoreBackup: () -> Unit,
    onHistoryLimitChange: (Int) -> Unit,
    onDeleteArtifactChange: (Boolean) -> Unit,
    onSkipDeletePromptChange: (Boolean) -> Unit,
    onFilePickerModeChange: (String) -> Unit,
    onInstallerChange: (String) -> Unit = {},
    installerLabel: String = "系统默认",
    onOpenDisclaimer: () -> Unit,
    onOpenAbout: () -> Unit,
    appearancePage: Boolean = false,
    onOpenAppearance: () -> Unit = {},
    users: List<XpUser> = emptyList(),
    onInstallUsersChange: (Set<Int>) -> Unit = {},
    onOpenUsers: () -> Unit = {},
) {
    var showLimitDialog by remember { mutableStateOf(false) }
    var showPermissionDialog by remember { mutableStateOf(false) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var showThemeColorDialog by remember { mutableStateOf(false) }
    var showInstallUserDialog by remember { mutableStateOf(false) }
    var showInstallerDialog by remember { mutableStateOf(false) }
    val multiUser = users.size > 1
    val effectiveMonet = settings.monet && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val appearanceIsDark = when (settings.themeMode) {
        SettingsStore.THEME_LIGHT -> false
        SettingsStore.THEME_DARK -> true
        else -> isSystemInDarkTheme()
    }
    val defaultInstallUsers = settings.installUsers.ifEmpty { setOf(io.xpatch.data.UserDirectory.currentUserId()) }

    if (showThemeColorDialog) {
        ThemeColorDialog(
            current = settings.themeColor,
            customSeed = settings.customSeed,
            onDismiss = { showThemeColorDialog = false },
            onSelect = { color ->
                showThemeColorDialog = false
                onThemeColorChange(color)
                onCustomSeedChange(0L)
            },
            onCustom = { seed ->
                showThemeColorDialog = false
                onCustomSeedChange(seed)
            },
        )
    }
    if (showPermissionDialog) {
        PermissionCenterDialog(onDismiss = { showPermissionDialog = false })
    }
    if (showLimitDialog) {
        HistoryLimitDialog(
            current = settings.patchHistoryLimit,
            onDismiss = { showLimitDialog = false },
            onConfirm = { limit ->
                showLimitDialog = false
                onHistoryLimitChange(limit)
            },
        )
    }
    if (showBackupDialog) {
        BackupScopeDialog(
            onDismiss = { showBackupDialog = false },
            onConfirm = { scopes ->
                showBackupDialog = false
                onBackup(scopes)
            },
        )
    }
    if (showInstallUserDialog) {
        UserTargetDialog(
            users = users,
            selected = defaultInstallUsers,
            onConfirm = { picked ->
                showInstallUserDialog = false
                onInstallUsersChange(picked)
            },
            onDismiss = { showInstallUserDialog = false },
        )
    }
    if (showInstallerDialog) {
        InstallerDialog(
            current = settings.installerPackage,
            onDismiss = { showInstallerDialog = false },
            onSelect = { packageName ->
                showInstallerDialog = false
                onInstallerChange(packageName)
            },
        )
    }

    LazyColumn(
        state = rememberPageScrollState(),
        contentPadding = PaddingValues(
            top = 12.dp,
            bottom = rememberListBottomPadding(true),
        ),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item { Spacer(Modifier.size(12.dp)) }
        if (appearancePage) {
            item {
                SettingGroup("主题与配色") {
                    SettingSelectRow(
                        title = "主题",
                        options = listOf("跟随系统", "浅色", "深色"),
                        selectedIndex = settings.themeMode,
                        onSelect = onThemeChange,
                    )
                    SettingSelectRow(
                        title = "配色来源",
                        options = listOf("跟随壁纸", "主题色"),
                        selectedIndex = if (effectiveMonet) 0 else 1,
                        onSelect = { index -> onMonetChange(index == 0) },
                    )
                    if (!effectiveMonet) {
                        ThemeColorRow(
                            swatch = if (settings.customSeed != 0L) {
                                Color(settings.customSeed)
                            } else {
                                seedOf(settings.themeColor)
                            },
                            value = if (settings.customSeed != 0L) {
                                "自定义 · #" + (settings.customSeed and 0xFFFFFF)
                                    .toString(16).uppercase().padStart(6, '0')
                            } else {
                                settings.themeColor.label + " · " +
                                    hexOf(seedOf(settings.themeColor))
                            },
                            onClick = { showThemeColorDialog = true },
                        )
                    }
                    SettingSelectRow(
                        title = "配色风格",
                        subtitle = if (effectiveMonet) "切换到主题色后生效" else null,
                        options = SettingsStore.PALETTE_OPTIONS.map { it.second },
                        selectedIndex = SettingsStore.PALETTE_OPTIONS
                            .indexOfFirst { it.first == settings.paletteStyle }
                            .coerceAtLeast(0),
                        enabled = !effectiveMonet,
                        onSelect = { index ->
                            onPaletteStyleChange(SettingsStore.PALETTE_OPTIONS[index].first)
                        },
                    )
                }
            }
            item {
                SettingGroup("界面") {
                    SettingSwitchItem(
                        title = "OLED 优化",
                        subtitle = if (appearanceIsDark) "纯黑背景" else "仅深色模式可用",
                        checked = settings.oledDark,
                        enabled = appearanceIsDark,
                        onCheckedChange = onOledDarkChange,
                    )
                    SettingSelectRow(
                        title = "底栏样式",
                        options = listOf("标准", "液态"),
                        selectedIndex = settings.bottomBarStyle,
                        onSelect = onBottomBarChange,
                    )
                    if (settings.bottomBarStyle == SettingsStore.BOTTOM_BAR_LIQUID) {
                        SettingSelectRow(
                            title = "液态底栏通透度",
                            options = LiquidGlassLevel.entries.map { it.label },
                            selectedIndex = settings.liquidGlassLevel.index,
                            onSelect = { index ->
                                onLiquidGlassLevelChange(LiquidGlassLevel.entries[index])
                            },
                        )
                    }
                }
            }
        } else {
            item {
                SettingGroup("主题与配色") {
                    SettingItem(
                        title = "主题、配色与底栏",
                        subtitle = appearanceSummary(settings),
                        arrow = true,
                        onClick = onOpenAppearance,
                    )
                }
            }
            item {
                SettingGroup("权限") {
                    ShellSettingsRows(
                        status = shellStatus,
                        onRequest = onRequestShell,
                        onRecheck = onRecheckShell,
                    )
                    SettingItem(
                        title = "权限管理",
                        arrow = true,
                        onClick = { showPermissionDialog = true },
                    )
                }
            }
            item {
                SettingGroup {
                    SettingItem(
                        title = "签名管理",
                        value = defaultSignatureName,
                        arrow = true,
                        onClick = onOpenSignatures,
                    )
                }
            }
            item {
                SettingGroup("打包") {
                    SettingSelectRow(
                        title = "打包日志",
                        options = PatchLog.LEVEL_OPTIONS.map { it.second },
                        selectedIndex = settings.patchLogLevel,
                        onSelect = onLogLevelChange,
                    )
                    SettingItem(
                        title = "安装器",
                        value = installerLabel,
                        arrow = true,
                        onClick = { showInstallerDialog = true },
                    )
                    if (multiUser) {
                        SettingItem(
                            title = "默认安装到",
                            value = userTargetText(defaultInstallUsers),
                            arrow = true,
                            onClick = { showInstallUserDialog = true },
                        )
                        SettingItem(
                            title = "用户",
                            subtitle = users.joinToString("、") { it.label },
                            arrow = true,
                            onClick = onOpenUsers,
                        )
                    }
                }
            }
            item {
                SettingGroup {
                    SettingSelectRow(
                        title = "软件源",
                        options = SoftwareSource.entries.map { it.label },
                        selectedIndex = SoftwareSource.entries.indexOf(settings.softwareSource),
                        onSelect = { index -> onSoftwareSourceChange(SoftwareSource.entries[index]) },
                    )
                }
            }
            item {
                SettingGroup("作用域") {
                    SettingSwitchItem(
                        title = "显示系统应用",
                        checked = settings.showSystemApps,
                        onCheckedChange = onShowSystemChange,
                    )
                }
            }
            item {
                SettingGroup("打包历史") {
                    SettingItem(
                        title = "记录上限",
                        value = settings.patchHistoryLimit.toString() + " 条",
                        arrow = true,
                        onClick = { showLimitDialog = true },
                    )
                    SettingSwitchItem(
                        title = "删除记录时同时删除产物",
                        checked = settings.deleteArtifactOnRemove,
                        onCheckedChange = onDeleteArtifactChange,
                    )
                    SettingSwitchItem(
                        title = "删除时不再询问",
                        checked = settings.skipArtifactDeletePrompt,
                        onCheckedChange = onSkipDeletePromptChange,
                    )
                }
            }
            item {
                SettingGroup {
                    SettingSelectRow(
                        title = "文件选择器",
                        options = listOf("系统文件管理器", "内置文件管理器"),
                        selectedIndex = if (settings.filePickerMode ==
                            io.xpatch.data.SettingsStore.PICKER_MODE_BUILTIN
                        ) 1 else 0,
                        onSelect = { index ->
                            onFilePickerModeChange(
                                if (index == 1) io.xpatch.data.SettingsStore.PICKER_MODE_BUILTIN
                                else io.xpatch.data.SettingsStore.PICKER_MODE_SYSTEM,
                            )
                        },
                    )
                }
            }
            item {
                SettingGroup("备份与恢复") {
                    SettingItem(
                        title = "备份数据",
                        arrow = true,
                        onClick = { showBackupDialog = true },
                    )
                    SettingItem(
                        title = "从备份恢复",
                        arrow = true,
                        onClick = onRestoreBackup,
                    )
                    SettingItem(
                        title = "导出目录",
                        subtitle = if (exportLost) "权限已失效，请重新选择" else null,
                        value = if (exportLabel.isBlank()) "未设置" else exportLabel,
                        arrow = true,
                        onClick = onPickExportDir,
                        onLongClick = if (exportLabel.isNotBlank()) onClearExportDir else null,
                    )
                }
            }
            item {
                SettingGroup("其他") {
                    SettingItem(
                        title = "免责声明",
                        arrow = true,
                        onClick = onOpenDisclaimer,
                    )
                    SettingItem(
                        title = "关于",
                        subtitle = "v" + BuildConfig.VERSION_NAME,
                        arrow = true,
                        onClick = onOpenAbout,
                    )
                }
            }
        }
        item { Spacer(Modifier.size(24.dp)) }
    }
}

private fun appearanceSummary(settings: ManagerSettings): String {
    val themeLabel = when (settings.themeMode) {
        SettingsStore.THEME_LIGHT -> "浅色"
        SettingsStore.THEME_DARK -> "深色"
        else -> "跟随系统"
    }
    val sourceLabel = when {
        settings.monet && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> "跟随壁纸"
        settings.customSeed != 0L -> "自定义 · #" + (settings.customSeed and 0xFFFFFF)
            .toString(16).uppercase().padStart(6, '0')
        else -> settings.themeColor.label + " · " + hexOf(seedOf(settings.themeColor))
    }
    return themeLabel + " · " + sourceLabel
}

@Composable
internal fun ApiSelector(module: ModuleInfo, current: Int, onChange: (Int) -> Unit) {
    val levels = ModuleApiStore.supportedLevels(module.availableApiLevels)
    if (levels.isEmpty()) {
        Text(
            "API 未识别",
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
        )
        return
    }
    val selected = ModuleApiStore.resolveApi(current, module.availableApiLevels, module.autoApiLevel)
    var expanded by remember(module.packageName) { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .clip(xpShape(10.dp))
                .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                .clickable { expanded = true }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "API $selected",
                style = MiuixTheme.textStyles.footnote1,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.Rounded.ExpandMore,
                contentDescription = "选择 API",
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.size(16.dp),
            )
        }
        WindowListPopup(
            show = expanded,
            onDismissRequest = { expanded = false },
        ) {
            ListPopupColumn {
                levels.forEachIndexed { index, level ->
                    DropdownImpl(
                        text = if (level == levels.firstOrNull()) {
                            "API $level · 最高"
                        } else {
                            "API $level"
                        },
                        optionSize = levels.size,
                        isSelected = level == selected,
                        index = index,
                        onSelectedIndexChange = {
                            expanded = false
                            onChange(level)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeColorRow(swatch: Color, value: String, onClick: () -> Unit) {
    BasicComponent(
        title = "主题色",
        summary = null,
        enabled = true,
        endActions = {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(xpShape(11.dp))
                    .background(swatch),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                value,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                modifier = Modifier.size(18.dp),
            )
        },
        interactionSource = remember { MutableInteractionSource() },
        modifier = Modifier.clickable { onClick() },
    )
}

private fun hexOf(color: Color): String =
    "#" + (color.toArgb() and 0xFFFFFF).toString(16).uppercase().padStart(6, '0')

private fun onSwatchColor(color: Color): Color {
    val luminance = 0.2126f * color.red + 0.7152f * color.green + 0.0722f * color.blue
    return if (luminance > 0.55f) Color(0xFF212121) else Color.White
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeColorDialog(
    current: ThemeColor,
    customSeed: Long,
    onDismiss: () -> Unit,
    onSelect: (ThemeColor) -> Unit,
    onCustom: (Long) -> Unit,
) {
    var pickerColor by remember {
        mutableStateOf(if (customSeed != 0L) Color(customSeed) else seedOf(current))
    }
    var customExpanded by remember { mutableStateOf(customSeed != 0L) }
    var draftColor by remember { mutableStateOf(current) }
    var draftCustomSeed by remember { mutableStateOf(customSeed) }
    val savedCustomActive = customSeed != 0L
    XPatchDialog(
        onDismiss = onDismiss,
        title = "主题色",
        actions = listOf(
            DialogAction("取消", onClick = onDismiss),
            DialogAction("确定") {
                if (draftCustomSeed != 0L) {
                    onCustom(draftCustomSeed)
                } else {
                    onSelect(draftColor)
                }
            },
        ),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ThemeColor.entries.forEach { color ->
                val selected = draftCustomSeed == 0L && color == draftColor
                val seed = seedOf(color)
                Column(
                    modifier = Modifier
                        .widthIn(min = 64.dp)
                        .heightIn(min = 56.dp)
                        .clip(xpShape(12.dp))
                        .semantics { this.selected = selected }
                        .clickable {
                            draftColor = color
                            draftCustomSeed = 0L
                            pickerColor = seed
                        }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(xpShape(24.dp))
                            .then(
                                if (selected) {
                                    Modifier.border(2.5.dp, MiuixTheme.colorScheme.primary, xpShape(24.dp))
                                } else {
                                    Modifier.border(2.5.dp, Color.Transparent, xpShape(24.dp))
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(xpShape(20.dp))
                                .background(seed),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = onSwatchColor(seed),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        color.label,
                        style = MiuixTheme.textStyles.footnote2,
                        color = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        hexOf(seed),
                        style = MiuixTheme.textStyles.footnote2,
                        color = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(
                "自定义颜色",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurface,
            )
            if (savedCustomActive) {
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(xpShape(8.dp))
                        .background(MiuixTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        "当前",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .size(32.dp)
                    .clip(xpShape(16.dp))
                    .background(pickerColor)
                    .then(
                        if (draftCustomSeed != 0L) {
                            Modifier.border(2.dp, MiuixTheme.colorScheme.primary, xpShape(16.dp))
                        } else {
                            Modifier
                        },
                    ),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                hexOf(pickerColor),
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                if (customExpanded) "收起" else "展开",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.primary,
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .clip(xpShape(10.dp))
                    .clickable { customExpanded = !customExpanded }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
        if (customExpanded) {
            Spacer(Modifier.height(12.dp))
            ColorPicker(
                color = pickerColor,
                onColorChanged = { pickerColor = it },
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                TextButton(
                    text = "应用自定义",
                    onClick = { draftCustomSeed = pickerColor.toArgb().toLong() and 0xFFFFFFFFL },
                    colors = ButtonDefaults.textButtonColors(
                        color = MiuixTheme.colorScheme.primaryContainer,
                        textColor = MiuixTheme.colorScheme.primary,
                    ),
                )
            }
        }
    }
}

@Composable
private fun InstallerDialog(
    current: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val context = LocalContext.current
    val installers = remember { InstallHelper.listInstallers(context) }
    XPatchDialog(
        onDismiss = onDismiss,
        title = "选择安装器",
        actions = listOf(DialogAction("取消", onClick = onDismiss)),
    ) {
        InstallerRow(
            title = "系统默认",
            subtitle = "弹出系统的「打开方式」选择框",
            selected = current.isBlank(),
            onClick = { onSelect("") },
        )
        installers.forEach { option ->
            InstallerRow(
                title = option.label,
                subtitle = if (option.isSystemInstaller) {
                    option.packageName + "（系统安装器）"
                } else {
                    option.packageName
                },
                selected = current == option.packageName,
                onClick = { onSelect(option.packageName) },
            )
        }
        if (installers.isEmpty()) {
            Text(
                "未检测到其他可接收安装包的应用",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun InstallerRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(xpShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MiuixTheme.textStyles.body2,
                color = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                subtitle,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        if (selected) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun HistoryLimitDialog(
    current: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var text by remember { mutableStateOf(current.toString()) }
    val parsed = text.trim().toIntOrNull()
    val valid = parsed != null && parsed in 1..500
    XPatchDialog(
        onDismiss = onDismiss,
        title = "记录上限",
        actions = listOf(
            DialogAction("取消", onClick = onDismiss),
            DialogAction("确定", enabled = valid) { parsed?.let(onConfirm) },
        ),
    ) {
        Text("超出上限时会自动清理最早的打包记录", style = MiuixTheme.textStyles.footnote1)
        Spacer(Modifier.height(8.dp))

            MiuixTextField(
                value = text,
                onValueChange = { text = limitDigits(it) },
                modifier = Modifier.fillMaxWidth(),
                label = "1 - 500",
                useLabelAsPlaceholder = true,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )

        Spacer(Modifier.height(8.dp))
        Text(
            if (valid) {
                "将保留最近 " + parsed + " 条记录"
            } else {
                "请输入 1 - 500 之间的整数"
            },
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

@Composable
private fun BackupScopeDialog(
    onDismiss: () -> Unit,
    onConfirm: (Set<BackupArchive.Scope>) -> Unit,
) {
    val context = LocalContext.current
    val archive = remember { BackupArchive(context) }
    var selected by remember { mutableStateOf(BackupArchive.Scope.default) }
    var usage by remember { mutableStateOf(emptyMap<BackupArchive.Scope, BackupArchive.Usage>()) }
    var scanning by remember { mutableStateOf(true) }
    LaunchedEffect(selected) {
        scanning = true
        usage = withContext(Dispatchers.IO) { archive.usage(selected) }
        scanning = false
    }
    val total = selected.sumOf { usage[it]?.bytes ?: 0L }
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    XPatchDialog(
        onDismiss = onDismiss,
        title = "备份范围",
        actions = listOf(
            DialogAction("取消", onClick = onDismiss),
            DialogAction("开始备份", enabled = selected.isNotEmpty()) { onConfirm(selected) },
        ),
    ) {
        Text(
            "备份会写入一个 ZIP 文件，恢复时覆盖对应的当前数据。",
            style = MiuixTheme.textStyles.footnote1,
            color = secondary,
        )
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                text = "全选",
                onClick = { selected = BackupArchive.Scope.entries.toSet() },
            )
            TextButton(
                text = "全不选",
                onClick = { selected = emptySet() },
            )
            Spacer(Modifier.weight(1f))
            Text(
                if (scanning) "统计中…" else readableSize(total),
                style = MiuixTheme.textStyles.footnote1,
                color = secondary,
            )
        }
        BackupArchive.Scope.entries.forEach { scope ->
            val checked = scope in selected
            val info = usage[scope]
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(xpShape(10.dp))
                    .clickable {
                        selected = toggleBackupScope(selected, scope)
                    }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiuixCheckbox(
                    state = if (checked) ToggleableState.On else ToggleableState.Off,
                    onClick = null,
                )
                Spacer(Modifier.width(4.dp))
                Column(Modifier.weight(1f)) {
                    Text(scope.title, style = MiuixTheme.textStyles.body2)
                    Text(
                        buildString {
                            append(scope.detail)
                            if (info != null && info.files > 0) {
                                append(" · ")
                                append(readableSize(info.bytes))
                                append(" · ")
                                append(info.files)
                                append(" 个文件")
                            }
                        },
                        style = MiuixTheme.textStyles.footnote2,
                        color = secondary,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            if (selected.isEmpty()) {
                "至少选择一项才能备份"
            } else {
                "已选 " + selected.size + " 项 · 预计 " + readableSize(total)
            },
            style = MiuixTheme.textStyles.footnote1,
            color = if (selected.isEmpty()) MiuixTheme.colorScheme.error else MiuixTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun PermissionCenterDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val showMessage = rememberShowMessage()
    val items = remember {
        val channel = ManagerServices.of(context).registry.refresh()
        PermissionCenter.required(
            context,
            shellAvailable = channel.available,
            shellGranted = channel.granted,
            shellStatus = channel.status,
        )
    }
    XPatchDialog(
        onDismiss = onDismiss,
        title = "权限管理",
        actions = listOf(DialogAction("知道了", onClick = onDismiss)),
    ) {
        items.forEach { item ->
            val actionLabel = if (item.granted) {
                "已授权"
            } else {
                when (item.kind) {
                    PermissionCenter.Kind.RUNTIME -> "申请"
                    PermissionCenter.Kind.PRIVILEGED -> "去授权"
                    else -> "去设置"
                }
            }
            val actionColor = if (item.granted) {
                MiuixTheme.colorScheme.primary
            } else {
                MiuixTheme.colorScheme.error
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        item.title,
                        style = MiuixTheme.textStyles.body2,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        item.reason,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                TextButton(
                    text = actionLabel,
                    onClick = { if (!item.granted) openPermission(context, item, showMessage) },
                    enabled = !item.granted,
                    colors = ButtonDefaults.textButtonColors(
                        color = Color.Transparent,
                        textColor = actionColor,
                    ),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "拒绝后如需再次授权，可前往系统设置统一开启，应用内不再逐项弹窗。",
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.height(8.dp))
        TextButton(
            text = "前往系统设置",
            onClick = {
                PermissionCenter.openSettingsPage(context, PermissionCenter.Id.APP_LIST) { message ->
                    if (message != null) {
                        showMessage(message)
                    }
                }
            },
        )
    }
}

private fun openPermission(context: Context, item: PermissionCenter.Item, showMessage: (String) -> Unit) {
    when (item.kind) {
        PermissionCenter.Kind.RUNTIME -> {
            PermissionCenter.openSettingsPage(context, PermissionCenter.Id.STORAGE) { message ->
                if (message != null) {
                    showMessage(message)
                }
            }
        }

        PermissionCenter.Kind.PRIVILEGED -> {
            val registry = ManagerServices.of(context).registry
            registry.requestPermission { granted ->
                if (!granted) {
                    val state = registry.state.value
                    when {
                        state.status == ShellStatus.NOT_INSTALLED -> {
                            if (!PermissionCenter.openShizuku(context)) {
                                showMessage("未找到可安装 Shizuku 的应用商店")
                            }
                        }

                        !registry.managerInstalled -> showMessage(
                            "Shizuku 未安装在当前用户，请先在主用户打开 XPatch",
                        )

                        state.available -> showMessage("Shizuku 未授权")

                        else -> showMessage("请先启动 Shizuku")
                    }
                }
            }
        }

        else -> {
            PermissionCenter.openSettingsPage(context, item.id) { message ->
                if (message != null) {
                    showMessage(message)
                }
            }
        }
    }
}

private fun toggleBackupScope(
    current: Set<BackupArchive.Scope>,
    scope: BackupArchive.Scope,
): Set<BackupArchive.Scope> {
    if (scope in current) {
        val next = current - scope
        return if (scope == BackupArchive.Scope.HISTORY) next - BackupArchive.Scope.ARTIFACTS else next
    }
    return if (scope == BackupArchive.Scope.ARTIFACTS) {
        current + scope + BackupArchive.Scope.HISTORY
    } else {
        current + scope
    }
}

private fun limitDigits(input: String): String = input.filter { it.isDigit() }.take(3)
