package io.xpatch.ui.screens
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import io.xpatch.data.HookCore
import io.xpatch.data.PatchRecord
import io.xpatch.data.SettingsStore
import io.xpatch.data.SignatureStore
import io.xpatch.data.XpUser
import io.xpatch.patch.PatchOptions
import io.xpatch.ui.components.AppIcon
import io.xpatch.ui.components.DialogAction
import io.xpatch.ui.components.SettingGroup
import io.xpatch.ui.components.UserTargetDialog
import io.xpatch.ui.components.XPatchDialog
import io.xpatch.ui.components.userTargetText
import io.xpatch.ui.format.formatDateTime
import io.xpatch.ui.format.readableSize
import top.yukonga.miuix.kmp.window.WindowListPopup
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.DropdownImpl
import top.yukonga.miuix.kmp.basic.Text
import io.xpatch.ui.theme.xpShape
import java.io.File
import io.xpatch.ui.theme.Space
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
internal const val NO_SIGN_ID = "__no_sign__"

private val NO_SIGN_PROFILE = SignatureStore.Profile(id = NO_SIGN_ID, name = "不签名", kind = SignatureStore.Kind.BUILTIN)

private data class BypassMode(
    val key: String,
    val name: String,
    val desc: String,
    val sigMode: String,
    val bypassLevel: Int,
)

private val BYPASS_MODES = listOf(
    BypassMode(
        key = "none",
        name = "None（关闭）",
        desc = "关闭签名伪装：不安装任何签名 hook，也不接管文件读写。应用只要校验签名就会失败。",
        sigMode = SettingsStore.SIG_MODE_OFF,
        bypassLevel = 3,
    ),
    BypassMode(
        key = "nosource",
        name = "无 source（Java 过签）",
        desc = "仅覆盖 Java 签名查询。",
        sigMode = SettingsStore.SIG_MODE_JAVA,
        bypassLevel = 0,
    ),
    BypassMode(
        key = "basic",
        name = "Basic（Java 层）",
        desc = "Java 层签名伪装：Signature 比较、PackageInfo、checkSignatures 都返回原证书，覆盖大多数应用（默认档）。",
        sigMode = SettingsStore.SIG_MODE_JAVA,
        bypassLevel = 3,
    ),
    BypassMode(
        key = "strict",
        name = "Strict（+ 严格校验）",
        desc = "在 Basic 之上打开 hasSigningCertificate 严格校验（Android 11+ 自校验常用 API），应对更严格的签名查询。",
        sigMode = SettingsStore.SIG_MODE_JAVA,
        bypassLevel = 2,
    ),
    BypassMode(
        key = "plt",
        name = "PLT（GOT 重定向，实验性）",
        desc = "实验性档位：在 Java 层之外改写已加载库的 open/openat/fopen GOT 槽，" +
            "把按路径读取签名指回原包。覆盖率随宿主实现浮动，部分宿主 patched=0 后仅剩 Java 层，" +
            "排障请先看 _framework 日志里的「扫描 N 个库 / 改写 M 个槽」",
        sigMode = SettingsStore.SIG_MODE_JAVA,
        bypassLevel = 4,
    ),
    BypassMode(
        key = "file",
        name = "File（+ 文件层）",
        desc = "在 Strict 之上接管文件读写：按 APK 路径读到的字节与文件大小都是原包，处理按文件读取签名的校验；路径本身保持真实，不影响宿主用路径构建资源表",
        sigMode = SettingsStore.SIG_MODE_JAVA_FILE,
        bypassLevel = 2,
    ),
    BypassMode(
        key = "seccomp",
        name = "Seccomp（native 重定向）",
        desc = "在 Java 层之上用 native 层 openat 重定向替换签名块读取，并同时接管文件读写；不含 hasSigningCertificate 严格校验",
        sigMode = SettingsStore.SIG_MODE_JAVA,
        bypassLevel = 1,
    ),
    BypassMode(
        key = "extreme",
        name = "Extreme（最高档）",
        desc = "最高档：严格签名校验（hasSigningCertificate）+ 文件读写接管（open/openat/fopen/openat2/stat）+ dobby/inline 混合 native 重定向三层叠加",
        sigMode = SettingsStore.SIG_MODE_DEEP,
        bypassLevel = 3,
    ),
)

private fun bypassModeKey(sigMode: String, bypassLevel: Int): String? =
    BYPASS_MODES.firstOrNull { it.sigMode == sigMode && it.bypassLevel == bypassLevel }?.key

private fun hookCoreDesc(core: HookCore): String = when (core) {
    HookCore.XPLANT -> "默认注入引擎，兼容性最好。"
    HookCore.NOINLINE -> "内联优化更保守，适合个别异常应用。"
    HookCore.PINE -> "备选引擎，适合特殊加固与兼容场景。"
}

@Composable
internal fun ConfigScreen(
    target: PatchTarget,
    defaults: io.xpatch.data.ManagerSettings,
    signatures: List<SignatureStore.Profile>,
    defaultSignatureId: String,
    busy: Boolean,
    onStart: (PatchOptions) -> Unit,
    onPickSignature: (SignatureStore.Profile) -> Unit,
    onForceOverwriteChange: (Boolean) -> Unit,
    onSignatureModeChange: (sigMode: String, bypassLevel: Int) -> Unit,
    onObfuscateChange: (obfuscate: Boolean, keepCrash: Boolean) -> Unit,
    forceOverwriteReady: Boolean,
    forceOverwriteBlockReason: String,
    findReusable: (PatchOptions) -> PatchRecord?,
    onReuse: (PatchRecord) -> Unit,
    onlineCapsule: OnlineCapsuleState? = null,
    onlineCapsulePercent: Int? = null,
    onOnlineCapsuleClick: () -> Unit = {},
    users: List<XpUser> = emptyList(),
) {
    var hookCore by remember { mutableStateOf(defaults.hookCore) }
    var bypass by remember { mutableStateOf(defaults.signatureBypassLevel) }
    var injectSignature by remember { mutableStateOf(defaults.injectSignature) }
    var fileProvider by remember { mutableStateOf(defaults.fileProvider) }
    var forceOverwrite by remember { mutableStateOf(defaults.forceOverwrite) }
    var sigMode by remember { mutableStateOf(defaults.sigMode) }
    var injectObfuscate by remember { mutableStateOf(defaults.injectObfuscate) }
    var injectKeepCrashPermission by remember { mutableStateOf(defaults.injectKeepCrashPermission) }
    var forceOverwriteError by remember { mutableStateOf<String?>(null) }
    var showHookDialog by remember { mutableStateOf(false) }
    var showBypassDialog by remember { mutableStateOf(false) }
    var showUserDialog by remember { mutableStateOf(false) }
    var moreExpanded by remember { mutableStateOf(false) }
    var targetUsers by remember(defaults.installUsers) {
        mutableStateOf(
            defaults.installUsers.ifEmpty { setOf(io.xpatch.data.UserDirectory.currentUserId()) }
                .filter { id -> users.isEmpty() || users.any { it.id == id } }
                .toSet()
                .ifEmpty { setOf(io.xpatch.data.UserDirectory.currentUserId()) },
        )
    }
    val bypassKey = bypassModeKey(sigMode, bypass)
    val bypassMode = BYPASS_MODES.firstOrNull { it.key == bypassKey }
    val bypassTitle = bypassMode?.name ?: "自定义"
    val installedName = when (target) {
        is PatchTarget.Installed -> target.app.versionName
        is PatchTarget.FromFile -> target.versionName
    }.orEmpty()
    val installedCode = when (target) {
        is PatchTarget.Installed -> target.app.versionCode
        is PatchTarget.FromFile -> target.versionCode
    } ?: 0
    var versionName by remember { mutableStateOf("") }
    var versionCode by remember { mutableStateOf("") }

    val name = when (target) {
        is PatchTarget.Installed -> target.app.label
        is PatchTarget.FromFile -> target.label
    }
    val packageName = when (target) {
        is PatchTarget.Installed -> target.app.packageName
        is PatchTarget.FromFile -> target.packageName ?: target.file.name
    }
    val icon = when (target) {
        is PatchTarget.Installed -> target.app.icon
        is PatchTarget.FromFile -> target.icon
    }

    val sourceSize = when (target) {
        is PatchTarget.Installed -> runCatching { File(target.app.apkPath).length() }.getOrDefault(0L)
        is PatchTarget.FromFile -> runCatching { target.file.length() }.getOrDefault(0L)
    }
    val context = LocalContext.current
    val estimatedSize = remember(context, sourceSize) {
        estimateApkSize(context, sourceSize)
    }
    val selectedProfile = when {
        injectSignature -> signatures.firstOrNull { it.id == defaultSignatureId }
            ?: signatures.firstOrNull()
        else -> null
    }
    val options = PatchOptions(
        hookCore = hookCore,
        bypassLevel = bypass,
        injectSignature = if (forceOverwrite) true else injectSignature,
        fileProvider = fileProvider,
        signatureProfile = selectedProfile,
        forceOverwrite = forceOverwrite,
        versionName = versionName.trim().ifBlank { null },
        versionCode = versionCode.trim().toIntOrNull(),
        sigMode = sigMode,
        obfuscate = injectObfuscate,
        obfuscateKeepCrashPermission = injectKeepCrashPermission,
        installUsers = targetUsers,
    )
    val reusable = findReusable(options)
    var reuseConfirm by remember { mutableStateOf<PatchRecord?>(null) }

    Column(Modifier.fillMaxSize()) {
        if (onlineCapsule != null && onlineCapsule != OnlineCapsuleState.HIDDEN) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                OnlineStatusCapsule(
                    percent = onlineCapsulePercent,
                    state = onlineCapsule,
                    onClick = onOnlineCapsuleClick,
                )
            }
        }
        AppHeaderCard(icon, name, packageName)
        if (showUserDialog) {
            UserTargetDialog(
                users = users,
                selected = targetUsers,
                onConfirm = { picked ->
                    showUserDialog = false
                    targetUsers = picked
                },
                onDismiss = { showUserDialog = false },
            )
        }
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 12.dp),
        ) {
            if (users.size > 1) {
                item {
                    SettingGroup("安装到") {
                        ChoiceRow(userTargetText(targetUsers)) { showUserDialog = true }
                    }
                }
            }
            item {
                SettingGroup("Hook 核心") {
                    ChoiceRow(hookCore.label) { showHookDialog = true }
                }
            }
            item {
                SettingGroup("过签方案") {
                    ChoiceRow(bypassTitle) { showBypassDialog = true }
                    if (bypassMode == null) {
                        NoteText("预设档位见「过签方案」列表，重新选择任意档位会把它改回预设组合。", inset = 16.dp)
                    }
                }
            }
            item {
                SettingGroup("签名") {
                    SignatureRow(
                        signatures = signatures,
                        selectedId = if (injectSignature) defaultSignatureId else NO_SIGN_ID,
                        enabled = true,
                        onSelect = { profile ->
                            if (profile.id == NO_SIGN_ID) {
                                injectSignature = false
                            } else {
                                injectSignature = true
                                onPickSignature(profile)
                            }
                        },
                    )
                }
            }
            item {
                MoreHeader(moreExpanded) { moreExpanded = !moreExpanded }
            }
            if (moreExpanded) {
                item {
                    SettingGroup("版本信息") {
                        VersionRow(
                            title = "版本名",
                            placeholder = if (installedName.isBlank()) "保持原值" else installedName,
                            value = versionName,
                            onValueChange = { versionName = it },
                        )
                        VersionRow(
                            title = "版本号",
                            placeholder = if (installedCode > 0) installedCode.toString() else "保持原值",
                            value = versionCode,
                            onValueChange = { versionCode = it.filter { ch -> ch.isDigit() } },
                        )
                        NoteText("留空则沿用当前应用的真实版本信息", inset = 16.dp)
                    }
                }
                item {
                    SettingGroup("打包选项") {
                        SwitchLine(
                            title = "文件提供器",
                            subtitle = "提供给系统的文件访问组件，可在无 Root 权限时管理 data 目录文件（来自 MT 管理器）",
                            checked = fileProvider,
                            onChange = { fileProvider = it },
                        )
                    }
                }
                item {
                    SettingGroup("实验性") {
                        SwitchLine(
                            title = "注入路径混淆",
                            subtitle = "抹掉产物里的 xp/* 条目名与清单类名，静态检查看不出修补痕迹；重新打包后生效",
                            checked = injectObfuscate,
                            onChange = { on ->
                                injectObfuscate = on
                                onObfuscateChange(on, injectKeepCrashPermission)
                            },
                        )
                        if (injectObfuscate) {
                            SwitchLine(
                                title = "保留模块崩溃通知权限",
                                subtitle = "恢复模块崩溃通知，但清单里会留下 io.xpatch.permission.MODULE_CRASH 痕迹",
                                checked = injectKeepCrashPermission,
                                onChange = { on ->
                                    injectKeepCrashPermission = on
                                    onObfuscateChange(injectObfuscate, on)
                                },
                            )
                        }
                        SwitchLine(
                            title = "强行覆盖安装",
                            subtitle = "签名不一致时保留数据卸载再安装，需要 Shizuku；开启后固定使用 XPatch 签名",
                            checked = forceOverwrite,
                            onChange = { on ->
                                if (on && !forceOverwriteReady) {
                                    forceOverwriteError = forceOverwriteBlockReason.ifBlank {
                                        "当前环境不支持强行覆盖安装"
                                    }
                                } else {
                                    forceOverwrite = on
                                    onForceOverwriteChange(on)
                                }
                            },
                        )
                        if (forceOverwrite && !forceOverwriteReady) {
                            NoteText(forceOverwriteBlockReason, inset = 16.dp)
                        }
                    }
                }
            }
        }
        if (reusable != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .clip(xpShape(16.dp))
                    .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "已打包过相同配置",
                        style = MiuixTheme.textStyles.body2,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(Space.xxs))
                    Text(
                        formatDateTime(reusable.time) + " · " + readableSize(reusable.apkSize) + " · " + reusable.optionSummary,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                MiuixTextButton(
                    text = "直接复用",
                    onClick = { onReuse(reusable) },
                )
            }
        }
        if (estimatedSize > 0L) {
            NoteText("预计安装包大小：" + readableSize(estimatedSize) + "+")
        }
        StartButton(busy) {
            if (reusable != null) {
                reuseConfirm = reusable
            } else {
                onStart(options)
            }
        }
    }

    if (showHookDialog) {
        ChoiceDialog(
            title = "Hook 核心",
            options = HookCore.entries.map { Triple(it, it.label, hookCoreDesc(it)) },
            selected = hookCore,
            onSelect = { hookCore = it },
            onDismiss = { showHookDialog = false },
        )
    }
    if (showBypassDialog) {
        ChoiceDialog(
            title = "过签方案",
            options = BYPASS_MODES.map { Triple(it.key, it.name, it.desc) },
            selected = bypassKey ?: "",
            fixedHeight = 360.dp,
            onSelect = { key ->
                BYPASS_MODES.firstOrNull { it.key == key }?.let { mode ->
                    sigMode = mode.sigMode
                    bypass = mode.bypassLevel
                    onSignatureModeChange(mode.sigMode, mode.bypassLevel)
                }
            },
            onDismiss = { showBypassDialog = false },
        )
    }

    forceOverwriteError?.let { reason ->
        XPatchDialog(
            onDismiss = { forceOverwriteError = null },
            title = "无法开启强行覆盖安装",
            actions = listOf(
                DialogAction("知道了") { forceOverwriteError = null },
            ),
        ) {
            Column {
                Text(reason, style = MiuixTheme.textStyles.footnote1)
                Spacer(Modifier.height(8.dp))
                Text(
                    "该功能依赖 Shizuku 完成保留数据的卸载与重装，请先安装并授权 Shizuku 后再开启",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }

    reuseConfirm?.let { record ->
        XPatchDialog(
            onDismiss = { reuseConfirm = null },
            title = "已打包过相同配置",
            actions = listOf(
                DialogAction("取消") { reuseConfirm = null },
                DialogAction("重新打包") {
                    reuseConfirm = null
                    onStart(options)
                },
                DialogAction("复用产物") {
                    reuseConfirm = null
                    onReuse(record)
                },
            ),
        ) {
            Column {
                Text(
                    "检测到同配置的打包产物，可直接复用，省去重新打包的时间",
                    style = MiuixTheme.textStyles.footnote1,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    formatDateTime(record.time) + " · " + readableSize(record.apkSize) + " · " + record.optionSummary,
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    record.apkPath,
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun AppHeaderCard(icon: android.graphics.drawable.Drawable?, name: String, packageName: String) {

        MiuixCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(top = 12.dp, bottom = 8.dp),
        ) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(icon, size = 48)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    MiuixText(
                        name,
                        style = MiuixTheme.textStyles.title3,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    MiuixText(
                        "包名：$packageName",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
}

@Composable
private fun SignatureRow(
    signatures: List<SignatureStore.Profile>,
    selectedId: String,
    enabled: Boolean,
    onSelect: (SignatureStore.Profile) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedIsNone = selectedId == NO_SIGN_ID
    val current = signatures.firstOrNull { it.id == selectedId }
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled) { expanded = true }
                .padding(horizontal = 16.dp, vertical = Space.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {            Column(Modifier.weight(1f)) {

                    MiuixText(
                        when {
                            selectedIsNone -> "不签名"
                            current != null -> "使用「${current.name}」重新签名"
                            else -> "不签名"
                        },
                        style = MiuixTheme.textStyles.body1,
                        color = MiuixTheme.colorScheme.onSurface,
                        fontWeight = if (selectedIsNone) FontWeight.Normal else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(Space.xxs))
                    MiuixText(
                        when {
                            selectedIsNone || current == null -> "产物保持原签名"
                            current.kind == SignatureStore.Kind.BUILTIN -> "内置证书"
                            else -> "自定义证书"
                        },
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )

            }
            Spacer(Modifier.width(8.dp))
            Box {
                Text(
                    "更改",
                    style = MiuixTheme.textStyles.body2,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .clip(xpShape(16.dp))
                        .background(MiuixTheme.colorScheme.primaryContainer)
                        .clickable { expanded = true }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
                val options = remember(signatures) {
                    listOf("不签名") + signatures.map { it.name }
                }
                WindowListPopup(
                    show = expanded,
                    onDismissRequest = { expanded = false },
                ) {
                    ListPopupColumn {
                        options.forEachIndexed { index, label ->
                            DropdownImpl(
                                text = label,
                                optionSize = options.size,
                                isSelected = if (index == 0) {
                                    selectedIsNone
                                } else {
                                    signatures.getOrNull(index - 1)?.id == selectedId
                                },
                                index = index,
                                onSelectedIndexChange = {
                                    expanded = false
                                    if (index == 0) {
                                        onSelect(NO_SIGN_PROFILE)
                                    } else {
                                        signatures.getOrNull(index - 1)?.let(onSelect)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwitchLine(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MiuixTheme.textStyles.body1, color = MiuixTheme.colorScheme.onSurface)
            if (subtitle != null) {
                Spacer(Modifier.height(Space.xxs))
                Text(
                    subtitle,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        io.xpatch.ui.components.JellySwitch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun VersionRow(
    title: String,
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = Space.m),
    ) {
        MiuixText(
            title,
            style = MiuixTheme.textStyles.body1,
            color = MiuixTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(Space.xxs))
        MiuixTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = placeholder,
            useLabelAsPlaceholder = true,
        )
    }
}

@Composable
private fun MoreHeader(expanded: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 28.dp, end = 28.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "更多",
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.primary,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Text(
            if (expanded) "收起" else "展开",
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

@Composable
private fun ChoiceRow(value: String, subtitle: String = "", onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                value,
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        MiuixIcon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun <T> ChoiceDialog(
    title: String,
    options: List<Triple<T, String, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    fixedHeight: Dp? = null,
) {
    XPatchDialog(
        onDismiss = onDismiss,
        title = title,
        actions = listOf(DialogAction("取消") { onDismiss() }),
        fixedContentHeight = fixedHeight,
    ) {
        Column {
            options.forEach { (value, name, desc) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(value); onDismiss() }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            name,
                            style = MiuixTheme.textStyles.body2,
                            fontWeight = if (value == selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (value == selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            desc,
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    if (value == selected) {
                        Text(
                            "✓",
                            style = MiuixTheme.textStyles.headline2,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteText(text: String, inset: Dp = 28.dp) {

        MiuixText(
            text,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(start = inset, end = inset, top = Space.xxs, bottom = 8.dp),
        )

}

@Composable
private fun StartButton(busy: Boolean, onClick: () -> Unit) {

        val dark = MiuixTheme.colorScheme.background.luminance() < 0.5f
        val container = if (dark) {
            MiuixTheme.colorScheme.surfaceContainerHigh
        } else {
            MiuixTheme.colorScheme.primary
        }
        val content = if (dark) {
            MiuixTheme.colorScheme.onSurface
        } else {
            MiuixTheme.colorScheme.onPrimary
        }
        MiuixButton(
            onClick = onClick,
            enabled = !busy,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp)
                .height(52.dp),
            cornerRadius = 16.dp,
            colors = ButtonDefaults.buttonColors(
                color = container,
                contentColor = content,
                disabledColor = container,
                disabledContentColor = content.copy(alpha = 0.55f),
            ),
        ) {
            MiuixText(
                "打包",
                style = MiuixTheme.textStyles.button,
            )
        }
        return
}

private fun estimateApkSize(
    context: android.content.Context,
    sourceSize: Long,
): Long {
    if (sourceSize <= 0L) {
        return 0L
    }
    return sourceSize + injectedAssetBytes(context)
}

private fun injectedAssetBytes(context: android.content.Context): Long {
    val names = listOf(
        "xp/runtime.dex",
        "xp/hook_core.dex",
        "xp/hook_core.so",
        "xp/hook_core_x86_64.so",
        "xp/stub.dex",
        "xp/xp89.dex",
        "xp/xp100.dex",
        "xp/xp101.dex",
        "xp/xp102.dex",
        "xp/file_provider.dex",
    )
    return names.sumOf { name ->
        runCatching { context.assets.open(name).use { it.available().toLong() } }.getOrDefault(0L)
    }
}
