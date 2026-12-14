package com.yuanbao.shortrange

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.engine.GuardHealthWorker
import com.yuanbao.shortrange.engine.ShizukuBackend
import com.yuanbao.shortrange.engine.GuardianService
import com.yuanbao.shortrange.sync.SyncWorker
import com.yuanbao.shortrange.sync.LogUploadWorker
import com.yuanbao.shortrange.sync.InventoryWorker
import com.yuanbao.shortrange.ui.SystemCopy
import com.yuanbao.shortrange.ui.SetupFlow
import com.yuanbao.shortrange.ui.AppShell
import com.yuanbao.shortrange.ui.SystemTokens
import com.yuanbao.shortrange.util.Notifications
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = SyncStore(this)
        Notifications.ensureChannels(this)
        SyncWorker.schedule(this)
        SyncWorker.enqueue(this)                 // 开屏 catch-up 是权威路径
        GuardHealthWorker.schedule(this)
        GuardianService.start(this)
        LogUploadWorker.enqueue(this)
        InventoryWorker.enqueue(this)
        ShizukuBackend.register { com.yuanbao.shortrange.data.RefreshBus.bump() }
        setContent {
            var setup by remember { mutableStateOf(!store.setupDone()) }
            val snackbar = remember { SnackbarHostState() }
            val scope = rememberCoroutineScope()
            val onMessage: (String) -> Unit = { msg -> scope.launch { snackbar.showSnackbar(msg) } }
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = SystemTokens.Primary, onPrimary = SystemTokens.OnPrimary,
                    background = SystemTokens.Page, surface = SystemTokens.SurfaceLow,
                    onSurface = SystemTokens.OnSurface, onSurfaceVariant = SystemTokens.OnSurfaceVariant,
                    primaryContainer = SystemTokens.PrimaryContainer, onPrimaryContainer = SystemTokens.OnPrimaryContainer,
                    error = SystemTokens.Error, onError = SystemTokens.OnError,
                    // ADR-0027：补齐 M3 表面色阶角色，让 Card/ListItem/Chip 默认走角色而非手写色值
                    surfaceContainerLowest = SystemTokens.SurfaceLowest,
                    surfaceContainerLow = SystemTokens.SurfaceLow,
                    surfaceContainer = SystemTokens.SurfaceContainer,
                    surfaceContainerHigh = SystemTokens.SurfaceHigh,
                    surfaceContainerHighest = SystemTokens.SurfaceHighest,
                    outline = SystemTokens.Outline,
                    outlineVariant = SystemTokens.OutlineVariant,
                    tertiary = SystemTokens.Tertiary,
                    onTertiary = SystemTokens.OnTertiary,
                    tertiaryContainer = SystemTokens.TertiaryContainer,
                    onTertiaryContainer = SystemTokens.OnTertiaryContainer,
                    inverseSurface = SystemTokens.OnSurface,
                    scrim = SystemTokens.Page
                )
            ) {
                Box(Modifier.fillMaxSize()) {
                    if (setup) {
                        SetupFlow(store = store, onFinish = { setup = false }, onMessage = onMessage)
                    } else {
                        AppShell(store = store, snackbar = snackbar, onMessage = onMessage,
                            onSync = {
                                SyncWorker.enqueue(this@MainActivity)
                                onMessage(SystemCopy.syncRequested())
                            },
                            onUploadLogs = {
                                LogUploadWorker.enqueue(this@MainActivity)
                                onMessage("叮——日志上传请求已提交")
                            },
                            onOpenSetup = { setup = true },
                            onExit = { finish() })
                    }
                }
            }
        }
    }
}
