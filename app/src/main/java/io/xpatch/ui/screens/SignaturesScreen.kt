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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.xpatch.data.SignatureStore
import io.xpatch.ui.components.DialogAction
import io.xpatch.ui.components.EmptyState
import io.xpatch.ui.components.XPatchDialog
import io.xpatch.ui.components.GroupHeader
import io.xpatch.ui.theme.PagePad
import io.xpatch.ui.theme.Radius
import io.xpatch.ui.theme.Space
import io.xpatch.ui.theme.xpShape
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowListPopup
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.DropdownImpl
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import androidx.compose.ui.text.input.PasswordVisualTransformation
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.HorizontalDivider as MiuixDivider
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
private enum class ImportKind { Single, Pair }

private enum class Slot(val label: String) {
    Keystore("密钥库文件"),
    Cert("证书文件"),
    PrivateKey("私钥文件"),
}

private data class StagedFile(val file: java.io.File, val name: String)

private sealed class ImportPhase {
    data class Working(val progress: Int, val logs: List<String>) : ImportPhase()
    data class Done(val name: String, val logs: List<String>) : ImportPhase()
    data class Failed(val reason: String, val logs: List<String>) : ImportPhase()
}

@Composable
internal fun SignaturesScreen(
    profiles: List<SignatureStore.Profile>,
    defaultId: String,
    onSelect: (SignatureStore.Profile) -> Unit,
    onDelete: (SignatureStore.Profile) -> Unit,
    onOpenPicker: () -> Unit,
    onImported: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val builtin = profiles.filter { it.kind == SignatureStore.Kind.BUILTIN }
    val custom = profiles.filter { it.kind == SignatureStore.Kind.CUSTOM }

    val store = remember { SignatureStore(context) }
    val scope = rememberCoroutineScope()
    var kind by remember { mutableStateOf<ImportKind?>(null) }
    var staged by remember { mutableStateOf<Map<Slot, StagedFile>>(emptyMap()) }
    var dialogOpen by remember { mutableStateOf(false) }
    var phase by remember { mutableStateOf<ImportPhase?>(null) }
    var importName by remember { mutableStateOf("") }
    var importPassword by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf<String?>(null) }
    var pickTarget by remember { mutableStateOf<Slot?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<SignatureStore.Profile?>(null) }

    fun tmpCopy(uri: android.net.Uri): StagedFile? = runCatching {
        val out = java.io.File(context.cacheDir, "sig_import_" + System.currentTimeMillis() + "_" + System.nanoTime())
        context.contentResolver.openInputStream(uri)?.use { input ->
            out.outputStream().use { output -> input.copyTo(output) }
        } ?: return null
        var displayName: String? = null
        context.contentResolver.query(
            uri,
            arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) displayName = cursor.getString(0)
        }
        StagedFile(
            file = out,
            name = displayName?.takeIf { it.isNotBlank() }
                ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                ?: "所选文件",
        )
    }.getOrNull()

    fun requiredSlots(): List<Slot> =
        if (kind == ImportKind.Single) listOf(Slot.Keystore) else listOf(Slot.Cert, Slot.PrivateKey)

    fun missingSlot(): Slot? = requiredSlots().firstOrNull { it !in staged }

    fun resetImport() {
        staged.values.forEach { it.file.delete() }
        staged = emptyMap()
        kind = null
        dialogOpen = false
        phase = null
        importName = ""
        importPassword = ""
        importError = null
    }

    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val target = pickTarget
        pickTarget = null
        if (uri == null || target == null) return@rememberLauncherForActivityResult
        scope.launch {
            val copy = withContext(Dispatchers.IO) { tmpCopy(uri) }
            if (copy == null) {
                importError = "读取所选文件失败"
                dialogOpen = true
                return@launch
            }
            kind = if (target == Slot.Keystore) ImportKind.Single else ImportKind.Pair
            staged[target]?.file?.delete()
            staged = staged + (target to copy)
            if (importName.isBlank()) importName = java.io.File(copy.name).nameWithoutExtension
            importError = null
            if (phase is ImportPhase.Failed) phase = null
            dialogOpen = true
        }
    }

    fun launchPick(target: Slot) {
        pickTarget = target
        picker.launch(arrayOf("*/*"))
    }

    fun startImport() {
        if (phase is ImportPhase.Working) return
        val name = importName.trim()
        importError = null
        phase = ImportPhase.Working(0, emptyList())
        val password = importPassword
        val files = staged
        scope.launch {
            var logs = emptyList<String>()
            try {
                val profile = withContext(Dispatchers.IO) {
                    store.importSignature(
                        name = name,
                        password = password,
                        singleFile = files[Slot.Keystore]?.file,
                        certFile = files[Slot.Cert]?.file,
                        keyFile = files[Slot.PrivateKey]?.file,
                    ) { stepProgress, line ->
                        withContext(Dispatchers.Main) {
                            logs = logs + line
                            phase = ImportPhase.Working(stepProgress, logs)
                        }
                    }
                }
                files.values.forEach { it.file.delete() }
                staged = emptyMap()
                phase = ImportPhase.Done(profile.name, logs)
                onImported()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                phase = ImportPhase.Failed(
                    e.message?.takeIf { it.isNotBlank() } ?: "导入失败，请检查文件与密码后重试",
                    logs,
                )
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f),
            state = io.xpatch.ui.util.rememberPageScrollState(),
            contentPadding = PaddingValues(bottom = io.xpatch.ui.util.rememberListBottomPadding(false)),
        ) {
            item { GroupHeader("内置签名") }

                item {
                    SignatureCard(builtin) { profile ->
                        SignatureRow(profile, profile.id == defaultId, onSelect, null)
                    }
                }

            item { GroupHeader("自定义签名") }
            if (custom.isEmpty()) {
                item {
                    MiuixCard(
                        modifier = Modifier
                            .padding(horizontal = PagePad.container)
                            .padding(bottom = Space.m),
                    ) {
                        EmptyState("还没有自定义签名")
                    }
                }
            } else
                item {
                    SignatureCard(custom) { profile ->
                        SignatureRow(profile, profile.id == defaultId, onSelect) { pendingDelete = profile }
                    }
                }

        }
        if (dialogOpen) {
            val currentPhase = phase
            val missing = missingSlot()
            val passwordLabel = if (kind == ImportKind.Single) "文件密码（无密码留空）" else "私钥密码（无密码留空）"
            val title = when (currentPhase) {
                is ImportPhase.Working -> "正在处理密钥"
                is ImportPhase.Done -> "已保存"
                is ImportPhase.Failed -> "导入失败"
                null -> if (missing != null) {
                    "还缺" + missing.label
                } else if (kind == ImportKind.Single) {
                    "导入签名文件"
                } else {
                    "导入证书与私钥"
                }
            }
            val actions = when (currentPhase) {
                is ImportPhase.Working -> emptyList()
                is ImportPhase.Done -> listOf(
                    DialogAction("再导入一个") {
                        resetImport()
                        menuOpen = true
                    },
                    DialogAction("确定") { resetImport() },
                )
                is ImportPhase.Failed -> listOf(
                    DialogAction("取消") { resetImport() },
                    DialogAction("重试") { startImport() },
                )
                null -> if (missing != null) {
                    listOf(
                        DialogAction("取消") { resetImport() },
                        DialogAction("选择" + missing.label) { launchPick(missing) },
                    )
                } else {
                    listOf(
                        DialogAction("取消") { resetImport() },
                        DialogAction("导入", enabled = importName.isNotBlank()) { startImport() },
                    )
                }
            }
            XPatchDialog(
                onDismiss = { resetImport() },
                title = title,
                actions = actions,
                dismissible = currentPhase !is ImportPhase.Working,
            ) {
                when (currentPhase) {
                    is ImportPhase.Working -> {
                        Text(
                            "正在处理密钥与校验",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Spacer(Modifier.height(Space.m))
                        ImportProgress(currentPhase.progress)
                        Spacer(Modifier.height(Space.m))
                        ImportLogList(currentPhase.logs)
                    }
                    is ImportPhase.Done -> {
                        Text(
                            "「" + currentPhase.name + "」已保存",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(Space.m))
                        ImportProgress(100)
                        Spacer(Modifier.height(Space.m))
                        ImportLogList(currentPhase.logs)
                    }
                    is ImportPhase.Failed -> {
                        Text(
                            currentPhase.reason,
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.error,
                        )
                        Spacer(Modifier.height(Space.m))
                        requiredSlots().forEach { slot ->
                            StagedRow(slot.label, staged[slot]) { launchPick(slot) }
                        }
                        Spacer(Modifier.height(Space.s))
                        PasswordField(importPassword, { importPassword = it }, passwordLabel)
                        Spacer(Modifier.height(Space.m))
                        ImportLogList(currentPhase.logs)
                    }
                    null -> {
                        requiredSlots().forEach { slot ->
                            StagedRow(slot.label, staged[slot]) { launchPick(slot) }
                        }
                        if (missing != null) {
                            Spacer(Modifier.height(Space.s))
                            Text(
                                "还缺" + missing.label,
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.primary,
                            )
                        } else {
                            Spacer(Modifier.height(Space.m))
                            MiuixTextField(
                                value = importName,
                                onValueChange = { importName = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = "签名名称",
                                useLabelAsPlaceholder = true,
                                singleLine = true,
                            )
                            Spacer(Modifier.height(Space.s))
                            PasswordField(importPassword, { importPassword = it }, passwordLabel)
                            Spacer(Modifier.height(Space.xs))
                            Text(
                                if (kind == ImportKind.Single) "格式：BKS / PKCS12 / JKS" else "证书 DER / PEM，私钥 PKCS8",
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        val errorText = importError
                        if (errorText != null) {
                            Spacer(Modifier.height(Space.s))
                            Text(
                                errorText,
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
        pendingDelete?.let { profile ->
            XPatchDialog(
                onDismiss = { pendingDelete = null },
                title = "删除签名",
                actions = listOf(
                    DialogAction("取消") { pendingDelete = null },
                    DialogAction("删除", destructive = true) {
                        pendingDelete = null
                        onDelete(profile)
                    },
                ),
            ) {
                Text(
                    profile.name,
                    style = MiuixTheme.textStyles.body2,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(Space.s))
                Text(
                    "删除后无法恢复，可重新导入该签名文件",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
        Box {
            ExtendenAddButton(
                onClick = {
                    if (!dialogOpen) menuOpen = true
                },
            )
            WindowListPopup(
                show = menuOpen,
                onDismissRequest = { menuOpen = false },
            ) {
                ListPopupColumn {
                    val options = listOf(
                        "导入 keystore 文件（key / p12 / jks / bks）",
                        "导入证书 + 私钥（der / pem + pk8）",
                    )
                    options.forEachIndexed { index, label ->
                        DropdownImpl(
                            text = label,
                            optionSize = options.size,
                            isSelected = false,
                            index = index,
                            onSelectedIndexChange = {
                                menuOpen = false
                                resetImport()
                                if (index == 0) {
                                    kind = ImportKind.Single
                                    launchPick(Slot.Keystore)
                                } else {
                                    kind = ImportKind.Pair
                                    launchPick(Slot.Cert)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PasswordField(value: String, onValueChange: (String) -> Unit, label: String) {
    MiuixTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = label,
        useLabelAsPlaceholder = true,
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
    )
}

@Composable
private fun StagedRow(label: String, staged: StagedFile?, onPick: () -> Unit) {
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MiuixTheme.textStyles.footnote2, color = secondary)
            Spacer(Modifier.height(Space.xxs))
            Text(
                staged?.name ?: "未选择",
                style = MiuixTheme.textStyles.body2,
                color = if (staged != null) MiuixTheme.colorScheme.onSurface else secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        MiuixTextButton(text = if (staged == null) "选择" else "重选", onClick = onPick)
    }
}

@Composable
private fun ImportProgress(progress: Int) {
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val value = progress.coerceIn(0, 100)
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LinearProgressIndicator(
            progress = { value / 100f },
            modifier = Modifier
                .weight(1f)
                .height(4.dp)
                .clip(xpShape(2.dp)),
            colors = ProgressIndicatorDefaults.progressIndicatorColors(
                foregroundColor = MiuixTheme.colorScheme.primary,
                backgroundColor = secondary.copy(alpha = 0.2f),
            ),
        )
        Spacer(Modifier.width(Space.m))
        Text(
            value.toString() + "%",
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun ImportLogList(logs: List<String>) {
    if (logs.isEmpty()) return
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    Column(
        Modifier
            .fillMaxWidth()
            .clip(xpShape(10.dp))
            .background(secondary.copy(alpha = 0.08f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        logs.forEachIndexed { index, line ->
            if (index > 0) Spacer(Modifier.height(3.dp))
            Text(line, style = MiuixTheme.textStyles.footnote2, color = secondary)
        }
    }
}

@Composable
private fun SignatureCard(
    profiles: List<SignatureStore.Profile>,
    row: @Composable (SignatureStore.Profile) -> Unit,
) {
    MiuixCard(
        modifier = Modifier
            .padding(horizontal = PagePad.container)
            .padding(bottom = Space.m),
    ) {
        profiles.forEachIndexed { index, profile ->
            row(profile)
            if (index != profiles.lastIndex) MiuixDivider()
        }
    }
}

@Composable
internal fun SignatureRow(
    profile: SignatureStore.Profile,
    selected: Boolean,
    onSelect: (SignatureStore.Profile) -> Unit,
    onDelete: (() -> Unit)?,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onSelect(profile) }
            .padding(horizontal = PagePad.horizontal, vertical = Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(
            Modifier
                .width(4.dp)
                .height(36.dp)
                .clip(xpShape(2.dp))
                .background(if (selected) MiuixTheme.colorScheme.primary else Color.Transparent),
        )
        Spacer(Modifier.width(Space.m))
        Column(Modifier.weight(1f)) {
            Text(
                profile.name,
                style = MiuixTheme.textStyles.body1,
                fontWeight = FontWeight.Normal,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(Space.xxs))
            Text(
                if (profile.kind == SignatureStore.Kind.BUILTIN) "内置" else "自定义",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
            )
        }
        if (onDelete != null) {
            Text(
                "删除",
                style = MiuixTheme.textStyles.footnote1,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.error,
                maxLines = 1,
                modifier = Modifier
                    .clip(xpShape(Radius.chip))
                    .clickable { onDelete() }
                    .padding(horizontal = Space.s, vertical = Space.s),
            )
        }
    }
}

@Composable
internal fun SignaturePicker(
    signatures: List<SignatureStore.Profile>,
    selectedId: String,
    onSelect: (SignatureStore.Profile) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val current = signatures.firstOrNull { it.id == selectedId }
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { expanded = true }
                .padding(horizontal = Space.xs, vertical = Space.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (current == null) "不签名" else "使用「" + current.name + "」重新签名",
                    style = MiuixTheme.textStyles.body2,
                    fontWeight = if (current != null) FontWeight.Medium else FontWeight.Normal,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                if (current != null) {
                    Text(
                        if (current.kind == SignatureStore.Kind.BUILTIN) "内置证书" else "自定义证书",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
            Text(
                "更改",
                style = MiuixTheme.textStyles.footnote1,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.primary,
            )
        }
        WindowListPopup(
            show = expanded,
            onDismissRequest = { expanded = false },
        ) {
            ListPopupColumn {
                val options = listOf("不签名") + signatures.map { it.name }
                options.forEachIndexed { index, label ->
                    DropdownImpl(
                        text = label,
                        optionSize = options.size,
                        isSelected = if (index == 0) {
                            current == null
                        } else {
                            signatures.getOrNull(index - 1)?.id == selectedId
                        },
                        index = index,
                        onSelectedIndexChange = {
                            expanded = false
                            if (index > 0) signatures.getOrNull(index - 1)?.let(onSelect)
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun ExtendenAddButton(onClick: () -> Unit) {

        MiuixButton(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PagePad.container, vertical = Space.m)
                .height(52.dp),
            cornerRadius = 16.dp,
        ) {
            Text("添加自定义签名", style = MiuixTheme.textStyles.button)
        }
        return
}
