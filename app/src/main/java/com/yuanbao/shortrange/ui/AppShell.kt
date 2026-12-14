package com.yuanbao.shortrange.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.yuanbao.shortrange.data.SyncStore

/**
 * 应用外壳：M3 NavigationBar 4 个平级目的地，不再一屏翻到底。
 * 规范：3–5 个目的地、图标+文字标签常显、激活项用 filled 图标与 indicator、位置固定不滚动。
 * ADR-0029：新增「密钥」一级目的地（5 项，仍在 M3 的 3–5 项内）；
 * 任务发布与验收回到对话窗口，APP 只管放行时长与密钥兑换。
 * ADR-0026：换真 Material 图标（不再用 Unicode 符号），Snackbar 归 Scaffold 管理（不再盖住底栏），
 * 返回键走导航栈（ADR-0025）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppShell(store: SyncStore, snackbar: SnackbarHostState, onMessage: (String) -> Unit,
             onSync: () -> Unit, onUploadLogs: () -> Unit, onOpenSetup: () -> Unit,
             onExit: () -> Unit) {
    var dest by remember { mutableStateOf(Dest.TODAY) }
    var detail by remember { mutableStateOf<Detail?>(null) }
    var submitTaskId by remember { mutableStateOf("") }
    var bindingExpandLogs by remember { mutableStateOf(false) }
    var lastBack by remember { mutableStateOf(0L) }

    BackHandler(enabled = true) {
        when {
            detail != null -> detail = null
            dest != Dest.TODAY -> dest = Dest.TODAY
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBack < 2000L) onExit()
                else { lastBack = now; onMessage("再按一次返回键退出") }
            }
        }
    }

    Scaffold(
        containerColor = SystemTokens.Page,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (detail == null) {
                NavigationBar(containerColor = SystemTokens.SurfaceLow) {
                    Dest.entries.forEach { d ->
                        NavigationBarItem(
                            selected = dest == d,
                            onClick = { dest = d },
                            icon = { Icon(
                                imageVector = if (dest == d) d.filled else d.outlined,
                                contentDescription = d.label) },
                            label = { Text(d.label, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = SystemTokens.OnPrimary,
                                selectedTextColor = SystemTokens.Primary,
                                indicatorColor = SystemTokens.Primary,
                                unselectedIconColor = SystemTokens.OnSurfaceVariant,
                                unselectedTextColor = SystemTokens.OnSurfaceVariant)
                        )
                    }
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad)) {
            when (val d = detail) {
                null -> when (dest) {
                    Dest.TODAY -> TodayScreen(store = store,
                        onRedeem = { dest = Dest.VAULT },
                        onFeed = { dest = Dest.FEED }, onMessage = onMessage)
                    Dest.VAULT -> VaultScreen(store = store,
                        onPaste = { detail = Detail.REDEEM_INPUT }, onMessage = onMessage)
                    Dest.APPS -> AppsScreen(store = store, onMessage = onMessage)
                    Dest.FEED -> FeedScreen(store = store,
                        onOpenPanel = { detail = Detail.PANEL }, onSync = onSync,
                        onMessage = onMessage)
                    Dest.SETTINGS -> SettingsScreen(store = store,
                        onBinding = { bindingExpandLogs = false; detail = Detail.BINDING },
                        onLogBinding = { bindingExpandLogs = true; detail = Detail.BINDING },
                        onPermissions = { detail = Detail.PERMISSIONS },
                        onSetup = onOpenSetup, onUploadLogs = onUploadLogs,
                        onSync = onSync, onMessage = onMessage)
                }
                Detail.BINDING -> BindingScreen(store = store,
                    onBack = { detail = null }, onMessage = onMessage,
                    onOpenPermissions = { detail = Detail.PERMISSIONS },
                    expandLogs = bindingExpandLogs)
                Detail.PERMISSIONS -> PermissionGuideScreen(onBack = { detail = null })
                Detail.PANEL -> PanelScreen(store = store,
                    onBack = { detail = null }, onMessage = onMessage,
                    onOpenBinding = { bindingExpandLogs = false; detail = Detail.BINDING },
                    onOpenSetup = onOpenSetup,
                    onOpenSubmission = { submitTaskId = it; detail = Detail.SUBMISSION },
                    onSync = onSync)
                Detail.SUBMISSION -> SubmissionScreen(store = store, taskId = submitTaskId,
                    onBack = { detail = null }, onMessage = onMessage, onSync = onSync)
                Detail.REDEEM_INPUT -> RedeemKeyScreen(store = store,
                    onBack = { detail = null }, onMessage = onMessage)
            }
        }
    }
}

private enum class Dest(val label: String, val filled: ImageVector, val outlined: ImageVector) {
    TODAY("今日", Icons.Filled.Home, Icons.Outlined.Home),
    VAULT("藏宝箱", Icons.Filled.Inventory2, Icons.Outlined.Inventory2),
    APPS("应用", Icons.Filled.Apps, Icons.Outlined.Apps),
    FEED("动态", Icons.Filled.Article, Icons.Outlined.Article),
    SETTINGS("设置", Icons.Filled.Settings, Icons.Outlined.Settings)
}

private enum class Detail { BINDING, PERMISSIONS, PANEL, SUBMISSION, REDEEM_INPUT }
