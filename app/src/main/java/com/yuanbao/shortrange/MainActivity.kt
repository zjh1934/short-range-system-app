package com.yuanbao.shortrange

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.engine.GuardHealthWorker
import com.yuanbao.shortrange.engine.GuardianService
import com.yuanbao.shortrange.sync.SyncWorker
import com.yuanbao.shortrange.ui.AppPickerScreen
import com.yuanbao.shortrange.ui.PermissionGuideScreen
import com.yuanbao.shortrange.ui.SystemScreen
import com.yuanbao.shortrange.ui.SystemTokens
import com.yuanbao.shortrange.util.Notifications

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = SyncStore(this)
        Notifications.ensureChannels(this)
        SyncWorker.schedule(this)
        SyncWorker.enqueue(this)                 // 开屏 catch-up 是权威路径
        GuardHealthWorker.schedule(this)
        GuardianService.start(this)             // 前台可见时机启动 FGS，避开 Android 15 后台启动限制
        setContent {
            var screen by mutableStateOf(Screen.SYSTEM)
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = SystemTokens.Primary, onPrimary = SystemTokens.OnPrimary,
                    background = SystemTokens.Page, surface = SystemTokens.SurfaceLow,
                    onSurface = SystemTokens.OnSurface, onSurfaceVariant = SystemTokens.OnSurfaceVariant,
                    primaryContainer = SystemTokens.PrimaryContainer, onPrimaryContainer = SystemTokens.OnPrimaryContainer,
                    error = SystemTokens.Error, onError = SystemTokens.OnError
                )
            ) {
                when (screen) {
                    Screen.SYSTEM -> SystemScreen(store = store,
                        onSync = { SyncWorker.enqueue(this) },
                        onOpenApps = { screen = Screen.APPS },
                        onOpenPermissions = { screen = Screen.PERMISSIONS })
                    Screen.APPS -> AppPickerScreen(onBack = { screen = Screen.SYSTEM })
                    Screen.PERMISSIONS -> PermissionGuideScreen(onBack = { screen = Screen.SYSTEM })
                }
            }
        }
    }
    private enum class Screen { SYSTEM, APPS, PERMISSIONS }
}
