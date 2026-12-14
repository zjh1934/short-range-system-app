package com.yuanbao.shortrange.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.yuanbao.shortrange.data.SyncStore

/**
 * 应用外壳（ADR-0036 重写）：**所有导航状态来自 Activity 层持有的 `NavState`**；
 * 底栏收成 3 个同一层级的顶层目的地（面板/藏宝箱/设置），默认面板。
 * 状态条全局共享，应用清单与公告日志降为二级页（M3 官方导航列分层）。
 *
 * 不再在 Compose 里注册 BackHandler：官方说明多个 enabled handler 只有「最后组合的那个」生效，
 * 且 manifest 未显式 opt-in 预测式返回时 OnBackInvokedCallback 会被系统忽略 → 用户实测
 * 「导航栏返回键点了直接退出」。现在返回统一由 MainActivity 的 OnBackPressedCallback 驱动
 * NavRouter.back，Compose 只读状态、只发意图。
 *
 * 引导作为二级页 Detail.SETUP 渲染在同一棵组合树里，不再在 Activity 用 if/else 切分支
 * （那样回来时 remember 全部重建，看起来像又压了一层）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppShell(store: SyncStore, snackbar: SnackbarHostState, nav: NavState,
             onNav: (NavState) -> Unit, onMessage: (String) -> Unit,
             onSync: () -> Unit, onUploadLogs: () -> Unit, onExit: () -> Unit) {
    fun go(d: Dest) = onNav(NavRouter.go(nav, d))
    fun open(d: Detail, taskId: String = "", expandLogs: Boolean = false) =
        onNav(NavRouter.open(nav, d, taskId, expandLogs))
    fun close() = onNav(nav.copy(detail = null, lastBackMs = 0L))
    fun setup() = onNav(NavRouter.setup(nav, store.setupStep().coerceIn(0, 3)))

    Scaffold(
        containerColor = SystemTokens.Page,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            // ADR-0036：状态不是页面，是三个目的地共享的一行（底栏可见时才显示）
            if (NavRouter.showBottomBar(nav)) SystemStatusBar(store)
        },
        bottomBar = {
            if (NavRouter.showBottomBar(nav)) {
                NavigationBar(containerColor = SystemTokens.SurfaceLow) {
                    Dest.entries.forEach { d ->
                        NavigationBarItem(
                            selected = nav.dest == d,
                            onClick = { go(d) },
                            icon = { Icon(
                                imageVector = d.icon(nav.dest == d),
                                contentDescription = d.label()) },
                            label = { Text(d.label(), maxLines = 1) },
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
            when (val d = nav.detail) {
                null -> when (nav.dest) {
                    Dest.FEED -> FeedScreen(store = store,
                        onOpenPanel = { open(Detail.PANEL) }, onSync = onSync,
                        onMessage = onMessage)
                    Dest.VAULT -> VaultScreen(store = store,
                        onPaste = { open(Detail.REDEEM_INPUT) }, onMessage = onMessage)
                    Dest.SETTINGS -> SettingsScreen(store = store,
                        onBinding = { open(Detail.BINDING, expandLogs = false) },
                        onLogBinding = { open(Detail.BINDING, expandLogs = true) },
                        onPermissions = { open(Detail.PERMISSIONS) },
                        onSetup = { setup() }, onUploadLogs = onUploadLogs,
                        onOpenPanel = { open(Detail.PANEL) },
                        onApps = { open(Detail.APPS) }, onMore = { open(Detail.MORE) },
                        onSync = onSync, onMessage = onMessage)
                }
                Detail.BINDING -> BindingScreen(store = store,
                    onBack = { close() }, onMessage = onMessage,
                    onOpenPermissions = { open(Detail.PERMISSIONS) },
                    expandLogs = nav.bindingExpandLogs)
                Detail.PERMISSIONS -> PermissionGuideScreen(onBack = { close() })
                Detail.PANEL -> PanelScreen(store = store,
                    onBack = { close() }, onMessage = onMessage,
                    onOpenBinding = { open(Detail.BINDING, expandLogs = false) },
                    onOpenSetup = { setup() },
                    onOpenSubmission = { open(Detail.SUBMISSION, taskId = it) },
                    onSync = onSync)
                Detail.SUBMISSION -> SubmissionScreen(store = store, taskId = nav.submitTaskId,
                    onBack = { close() }, onMessage = onMessage, onSync = onSync)
                Detail.REDEEM_INPUT -> RedeemKeyScreen(store = store,
                    onBack = { close() }, onMessage = onMessage)
                Detail.SETUP -> SetupFlow(store = store, step = nav.setupStep,
                    onStep = { onNav(NavRouter.setupStep(nav, it)) },
                    onFinish = { close() }, onMessage = onMessage)
                Detail.APPS -> AppsScreen(store = store, onMessage = onMessage)
                Detail.MORE -> MoreScreen(store = store, onBack = { close() },
                    onFeed = { go(Dest.FEED) }, onOpenPanel = { open(Detail.PANEL) },
                    onSync = onSync, onMessage = onMessage)
            }
        }
    }
}

// ADR-0032：Dest 枚举定义在纯 Kotlin 的 NavRouter.kt（可被 JVM 单测引用）；
// 图标与文案是 Compose 层关注点，用扩展函数挂上去，避免同包 private enum 重名导致编译错误。
private fun Dest.label(): String = when (this) {
    Dest.FEED -> "面板"; Dest.VAULT -> "藏宝箱"; Dest.SETTINGS -> "设置"
}
private fun Dest.icon(selected: Boolean): ImageVector = when (this) {
    Dest.FEED -> if (selected) Icons.Filled.Article else Icons.Outlined.Article
    Dest.VAULT -> if (selected) Icons.Filled.Inventory2 else Icons.Outlined.Inventory2
    Dest.SETTINGS -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
}
