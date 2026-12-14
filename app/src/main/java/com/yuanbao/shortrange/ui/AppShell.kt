package com.yuanbao.shortrange.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuanbao.shortrange.data.SyncStore

/**
 * 应用外壳（ADR-0023）：M3 NavigationBar 4 个平级目的地，不再一屏翻到底。
 * 规范要点：3–5 个目的地、图标+文字标签永远显示、激活项用 filled 图标与 indicator、
 * 导航项位置固定不滚动；二级页（绑定/提交/HTML/权限/引导）从目的地进入且不显示底栏。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppShell(store: SyncStore, onMessage: (String) -> Unit,
             onSync: () -> Unit, onUploadLogs: () -> Unit, onOpenSetup: () -> Unit,
             onExit: () -> Unit) {
    var dest by remember { mutableStateOf(Dest.TODAY) }
    var detail by remember { mutableStateOf<Detail?>(null) }
    var submitTaskId by remember { mutableStateOf("") }
    var lastBack by remember { mutableStateOf(0L) }

    // ADR-0025：系统返回键走导航栈，二级页→目的地→今日→双击才退出；不再一按就退出应用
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
        bottomBar = {
            if (detail == null) {
                NavigationBar(containerColor = SystemTokens.SurfaceLow) {
                    Dest.entries.forEach { d ->
                        NavigationBarItem(
                            selected = dest == d,
                            onClick = { dest = d },
                            icon = { Text(if (dest == d) d.activeGlyph else d.glyph,
                                style = MaterialTheme.typography.titleMedium) },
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
                        onSubmit = { submitTaskId = ""; detail = Detail.SUBMISSION },
                        onFeed = { dest = Dest.FEED }, onMessage = onMessage)
                    Dest.APPS -> AppsScreen(store = store, onMessage = onMessage)
                    Dest.FEED -> FeedScreen(store = store,
                        onOpenPanel = { detail = Detail.PANEL }, onSync = onSync,
                        onMessage = onMessage)
                    Dest.SETTINGS -> SettingsScreen(store = store,
                        onBinding = { detail = Detail.BINDING },
                        onPermissions = { detail = Detail.PERMISSIONS },
                        onSetup = onOpenSetup, onUploadLogs = onUploadLogs,
                        onSync = onSync, onMessage = onMessage)
                }
                Detail.BINDING -> BindingScreen(store = store,
                    onBack = { detail = null }, onMessage = onMessage,
                    onOpenPermissions = { detail = Detail.PERMISSIONS })
                Detail.PERMISSIONS -> PermissionGuideScreen(onBack = { detail = null })
                Detail.PANEL -> PanelScreen(store = store,
                    onBack = { detail = null }, onMessage = onMessage,
                    onOpenBinding = { detail = Detail.BINDING },
                    onOpenSetup = onOpenSetup,
                    onOpenSubmission = { submitTaskId = it; detail = Detail.SUBMISSION },
                    onSync = onSync)
                Detail.SUBMISSION -> SubmissionScreen(store = store, taskId = submitTaskId,
                    onBack = { detail = null }, onMessage = onMessage, onSync = onSync)
            }
        }
    }
}

private enum class Dest(val label: String, val glyph: String, val activeGlyph: String) {
    TODAY("今日", "⌂", "⌂"), APPS("应用", "▦", "▦"),
    FEED("动态", "◈", "◈"), SETTINGS("设置", "⚙", "⚙")
}

private enum class Detail { BINDING, PERMISSIONS, PANEL, SUBMISSION }
