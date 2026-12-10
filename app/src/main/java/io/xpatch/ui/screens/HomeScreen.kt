package io.xpatch.ui.screens
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.xpatch.data.ModuleGuardStore
import io.xpatch.data.RestartCenter
import io.xpatch.data.UserDirectory
import io.xpatch.data.XpUser
import io.xpatch.model.AppInfo
import io.xpatch.ui.components.DialogAction
import io.xpatch.ui.components.EmptyState
import io.xpatch.ui.components.EntryRow
import io.xpatch.ui.components.GroupHeader
import io.xpatch.ui.components.ModuleGuardHintBanner
import io.xpatch.ui.components.PullRefreshBox
import io.xpatch.ui.components.RestartHintBanner
import io.xpatch.ui.components.RestartListRows
import io.xpatch.ui.components.SettingItem
import io.xpatch.ui.components.UserTabs
import io.xpatch.ui.components.XPatchDialog
import io.xpatch.ui.theme.HitArea
import io.xpatch.ui.theme.xpShape
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
@Composable
internal fun HomeScreen(
    apps: List<AppInfo>,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onAdd: () -> Unit,
    onOpen: (AppInfo) -> Unit,
    onOpenGuardLogs: (String, String) -> Unit,
    users: List<XpUser> = emptyList(),
    viewUser: Int = 0,
    onViewUserChange: (Int) -> Unit = {},
    hidden: List<AppInfo> = emptyList(),
    onInstallHidden: (AppInfo) -> Unit = {},
    moduleCountOf: (String) -> Int = { _ -> 0 },
) {
    val context = LocalContext.current
    val pendingRestarts by RestartCenter.pending.collectAsState()
    val bannerHidden by RestartCenter.bannerHidden.collectAsState()
    var showRestartList by remember { mutableStateOf(false) }
    val guardEvents by ModuleGuardStore.events.collectAsState()
    LaunchedEffect(Unit) { ModuleGuardStore.init(context) }

    Column(Modifier.fillMaxSize()) {
        PullRefreshBox(
            refreshing = refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                state = io.xpatch.ui.util.rememberPageScrollState(),
                contentPadding = PaddingValues(
                    top = 8.dp,
                    bottom = io.xpatch.ui.util.rememberListBottomPadding(true),
                ),
            ) {
                if (pendingRestarts.isNotEmpty() && !bannerHidden) {
                    item {
                        RestartHintBanner(
                            requests = pendingRestarts,
                            onRestart = {
                                if (pendingRestarts.size == 1) {
                                    RestartCenter.restartNow(context, pendingRestarts.first().packageName, pendingRestarts.first().userId)
                                } else {
                                    RestartCenter.restartAll(context)
                                }
                            },
                            onOpenList = { showRestartList = true },
                            onHide = { RestartCenter.hideBanner() },
                        )
                    }
                }
                if (guardEvents.isNotEmpty()) {
                    item {
                        ModuleGuardHintBanner(
                            events = guardEvents,
                            onView = { event -> onOpenGuardLogs(event.appPackage, event.modulePackage) },
                            onHide = { ModuleGuardStore.clear(context) },
                        )
                    }
                }
                if (apps.isEmpty() && hidden.isEmpty()) {
                    item {
                        EmptyState("没有已打包的应用") {
                            HomeAddButton(onAdd)
                        }
                    }
                } else {
                    if (users.size > 1) {
                        item {
                            UserTabs(
                                users = users,
                                selected = viewUser,
                                onSelect = onViewUserChange,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                    item {
                        GroupHeader("已打包 ${apps.size} 个应用 · ${UserDirectory.labelOf(viewUser)}")
                    }
                    if (apps.isNotEmpty()) {
                        item {
                            MiuixCard(
                                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                            ) {
                                apps.forEach { app ->
                                    AppEntry(app, moduleCountOf(app.packageName), onOpen)
                                }
                            }
                        }
                    }
                    if (hidden.isNotEmpty()) {
                        item { GroupHeader("未在此用户安装 ${hidden.size} 个") }
                        item {
                            MiuixCard(
                                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                            ) {
                                hidden.forEach { app ->
                                    HiddenAppEntry(app, onInstallHidden)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showRestartList) {
            XPatchDialog(
                onDismiss = { showRestartList = false },
                title = "待重启的应用",
                actions = listOf(
                    DialogAction("全部重启") {
                        RestartCenter.restartAll(context)
                        showRestartList = false
                    },
                    DialogAction("关闭") { showRestartList = false },
                ),
            ) {
                RestartListRows(pendingRestarts) { request ->
                    RestartCenter.restartNow(context, request.packageName, request.userId)
                }
            }
        }
    }
}

@Composable
private fun HomeAddButton(onClick: () -> Unit) {
    MiuixButton(
        onClick = onClick,
        modifier = Modifier.height(HitArea.minimum),
    ) {
        Text("添加应用")
    }
}

@Composable
private fun HiddenAppEntry(app: AppInfo, onInstall: (AppInfo) -> Unit) {
    EntryRow(
        icon = app.icon,
        title = app.label,
        subtitle = app.packageName,
        trailing = {
            Box(
                modifier = Modifier
                    .heightIn(min = HitArea.minimum)
                    .clip(xpShape(16.dp))
                    .background(MiuixTheme.colorScheme.primaryContainer)
                    .clickable { onInstall(app) }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "安装",
                    style = MiuixTheme.textStyles.button,
                    color = MiuixTheme.colorScheme.onPrimaryContainer,
                )
            }
        },
    )
}

@Composable
internal fun ShellSettingsRows(
    status: io.xpatch.data.ShellStatus,
    onRequest: () -> Unit,
    onRecheck: () -> Unit,
) {
    SettingItem(
        title = "Shizuku 服务",
        value = when (status) {
            io.xpatch.data.ShellStatus.READY -> "可用"
            io.xpatch.data.ShellStatus.NO_PERMISSION -> "未授权"
            io.xpatch.data.ShellStatus.NOT_RUNNING -> "未启动"
            io.xpatch.data.ShellStatus.NOT_INSTALLED -> "不可用"
        },
        arrow = true,
        onClick = when (status) {
            io.xpatch.data.ShellStatus.READY,
            io.xpatch.data.ShellStatus.NO_PERMISSION -> onRecheck
            else -> onRequest
        },
    )
}

@Composable
private fun AppEntry(app: AppInfo, moduleCount: Int, onOpen: (AppInfo) -> Unit) {
    EntryRow(
        icon = app.icon,
        title = "${app.label}(${app.hookCore ?: "未知"},${app.runtimeVersion})",
        subtitle = if (app.versionCode > 0) "${app.versionName}(${app.versionCode})" else app.versionName,
        caption = app.packageName,
        onClick = { onOpen(app) },
        trailing = {
            Text(
                "${moduleCount} 个模块",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
            )
        },
    )
}
