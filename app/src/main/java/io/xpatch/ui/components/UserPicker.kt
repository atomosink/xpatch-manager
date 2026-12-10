package io.xpatch.ui.components
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.xpatch.data.UserDirectory
import io.xpatch.data.XpUser
import io.xpatch.ui.theme.xpShape
import top.yukonga.miuix.kmp.basic.DropdownImpl
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowListPopup
internal fun userTargetText(selected: Set<Int>): String {
    if (selected.isEmpty()) return UserDirectory.labelOf(UserDirectory.currentUserId())
    return selected.sorted().joinToString("、") { UserDirectory.labelOf(it) }
}

@Composable
internal fun UserTabs(
    users: List<XpUser>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (users.size <= 1) return
    val index = users.indexOfFirst { it.id == selected }.coerceAtLeast(0)
    SegmentedControl(
        options = users.map { "${it.label}（${it.id}）" },
        selectedIndex = index,
        modifier = modifier.fillMaxWidth(),
        onSelect = { users.getOrNull(it)?.let { user -> onSelect(user.id) } },
    )
}

@Composable
internal fun UserChip(
    users: List<XpUser>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    if (users.size <= 1) return
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .clip(xpShape(18.dp))
                .background(MiuixTheme.colorScheme.secondaryContainer)
                .clickable { expanded = true }
                .padding(start = 14.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                UserDirectory.labelOf(selected),
                style = MiuixTheme.textStyles.button,
                color = MiuixTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
            )
            MiuixIcon(
                Icons.Rounded.ArrowDropDown,
                contentDescription = null,
                modifier = Modifier.padding(start = 2.dp),
                tint = MiuixTheme.colorScheme.onSecondaryContainer,
            )
        }
        WindowListPopup(
            show = expanded,
            onDismissRequest = { expanded = false },
        ) {
            ListPopupColumn {
                users.forEachIndexed { index, user ->
                    DropdownImpl(
                        item = DropdownItem(
                            text = user.label,
                            summary = user.subtitle,
                        ),
                        optionSize = users.size,
                        isSelected = user.id == selected,
                        index = index,
                        onSelectedIndexChange = {
                            expanded = false
                            onSelect(user.id)
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun UserTargetRows(
    users: List<XpUser>,
    selected: Set<Int>,
    onToggle: (Int) -> Unit,
) {
    val current = UserDirectory.currentUserId()
    users.forEach { user ->
        val checked = user.id in selected
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { onToggle(user.id) }
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    user.label,
                    style = MiuixTheme.textStyles.body2,
                    fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                )
                Text(
                    user.subtitle,
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            if (user.id == current) {
                Text(
                    "当前",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            } else if (checked) {
                Text(
                    "✓",
                    style = MiuixTheme.textStyles.headline2,
                    color = MiuixTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
internal fun UserTargetDialog(
    users: List<XpUser>,
    selected: Set<Int>,
    onConfirm: (Set<Int>) -> Unit,
    onDismiss: () -> Unit,
) {
    var working by remember(selected) { mutableStateOf(selected) }
    val current = UserDirectory.currentUserId()
    val needsManager = working.any { it != current }
    XPatchDialog(
        onDismiss = onDismiss,
        title = "安装到",
        actions = listOf(
            DialogAction("取消") { onDismiss() },
            DialogAction("完成") { onConfirm(working) },
        ),
    ) {
        Column {
            UserTargetRows(users, working) { id ->
                working = if (id in working && working.size > 1) working - id else working + id
            }
            if (needsManager) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "将同时把管理器安装到目标用户，用于该用户的模块通信能力。" +
                        "你仍可在主管理器里完成全部管理操作。",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}