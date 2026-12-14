package com.yuanbao.shortrange

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.engine.GuardHealthWorker
import com.yuanbao.shortrange.engine.GuardianService
import com.yuanbao.shortrange.sync.SyncWorker
import com.yuanbao.shortrange.sync.LogUploadWorker
import com.yuanbao.shortrange.ui.AppPickerScreen
import com.yuanbao.shortrange.ui.BindingScreen
import com.yuanbao.shortrange.ui.PanelScreen
import com.yuanbao.shortrange.ui.PermissionGuideScreen
import com.yuanbao.shortrange.ui.SystemCopy
import com.yuanbao.shortrange.ui.SystemScreen
import com.yuanbao.shortrange.ui.SetupFlow
import com.yuanbao.shortrange.ui.SystemTokens
import com.yuanbao.shortrange.ui.SubmissionScreen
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
        setContent {
            var screen by remember {
                mutableStateOf(if (store.setupDone()) Screen.SYSTEM else Screen.SETUP)
            }
            var submitTaskId by remember { mutableStateOf("") }
            val snackbar = remember { SnackbarHostState() }
            val scope = rememberCoroutineScope()
            val onMessage: (String) -> Unit = { msg -> scope.launch { snackbar.showSnackbar(msg) } }
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = SystemTokens.Primary, onPrimary = SystemTokens.OnPrimary,
                    background = SystemTokens.Page, surface = SystemTokens.SurfaceLow,
                    onSurface = SystemTokens.OnSurface, onSurfaceVariant = SystemTokens.OnSurfaceVariant,
                    primaryContainer = SystemTokens.PrimaryContainer, onPrimaryContainer = SystemTokens.OnPrimaryContainer,
                    error = SystemTokens.Error, onError = SystemTokens.OnError
                )
            ) {
                Box(Modifier.fillMaxSize()) {
                    when (screen) {
                        Screen.SETUP -> SetupFlow(store = store,
                            onFinish = { screen = Screen.SYSTEM }, onMessage = onMessage)
                        Screen.SYSTEM -> SystemScreen(store = store,
                            onSync = {
                                SyncWorker.enqueue(this@MainActivity)
                                onMessage(SystemCopy.syncRequested())
                            },
                            onOpenApps = { screen = Screen.APPS },
                            onOpenPermissions = { screen = Screen.PERMISSIONS },
                            onBind = { screen = Screen.BINDING },
                            onOpenPanel = { screen = Screen.PANEL },
                            onUploadLogs = { LogUploadWorker.enqueue(this@MainActivity); onMessage("叮——日志上传请求已提交") },
                            onSetup = { screen = Screen.SETUP },
                            onSubmit = { submitTaskId = ""; screen = Screen.SUBMISSION },
                            onMessage = onMessage)
                        Screen.PANEL -> PanelScreen(store = store,
                            onBack = { screen = Screen.SYSTEM }, onMessage = onMessage,
                            onOpenBinding = { screen = Screen.BINDING },
                            onOpenSetup = { screen = Screen.SETUP },
                            onOpenSubmission = { submitTaskId = it; screen = Screen.SUBMISSION },
                            onSync = { SyncWorker.enqueue(this@MainActivity); onMessage(SystemCopy.syncRequested()) })
                        Screen.BINDING -> BindingScreen(store = store,
                            onBack = { screen = Screen.SYSTEM },
                            onMessage = onMessage,
                            onOpenPermissions = { screen = Screen.PERMISSIONS })
                        Screen.SUBMISSION -> SubmissionScreen(store = store, taskId = submitTaskId,
                            onBack = { screen = Screen.SYSTEM }, onMessage = onMessage,
                            onSync = { SyncWorker.enqueue(this@MainActivity); onMessage(SystemCopy.syncRequested()) })
                        Screen.APPS -> AppPickerScreen(onBack = { screen = Screen.SYSTEM })
                        Screen.PERMISSIONS -> PermissionGuideScreen(onBack = { screen = Screen.SYSTEM })
                    }
                    SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter))
                }
            }
        }
    }
    private enum class Screen { SETUP, SYSTEM, PANEL, BINDING, SUBMISSION, APPS, PERMISSIONS }
}
