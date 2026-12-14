package com.yuanbao.shortrange

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.engine.GuardHealthWorker
import com.yuanbao.shortrange.engine.GuardianService
import com.yuanbao.shortrange.engine.ShizukuBackend
import com.yuanbao.shortrange.sync.InventoryWorker
import com.yuanbao.shortrange.sync.LogUploadWorker
import com.yuanbao.shortrange.sync.SyncWorker
import com.yuanbao.shortrange.ui.AppShell
import com.yuanbao.shortrange.ui.BackResult
import com.yuanbao.shortrange.ui.NavRouter
import com.yuanbao.shortrange.ui.NavState
import com.yuanbao.shortrange.ui.SystemCopy
import com.yuanbao.shortrange.ui.SystemTokens
import com.yuanbao.shortrange.util.Notifications
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    companion object { const val EXTRA_SUBMIT = "open_submission" }

    /** 拦截遮罩交作业合流（B23）：Activity 已在前台时走 onNewIntent，冷启动走 onCreate 末尾。 */
    private var navState by mutableStateOf(NavState())

    private fun handleIntent(i: Intent?) {
        val tid = i?.getStringExtra(EXTRA_SUBMIT) ?: return
        i.removeExtra(EXTRA_SUBMIT)
        navState = NavRouter.open(navState, com.yuanbao.shortrange.ui.Detail.SUBMISSION, tid)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = SyncStore(this)
        Notifications.ensureChannels(this)
        SyncWorker.schedule(this)
        SyncWorker.enqueue(this)                 // 开屏 catch-up 是权威路径
        GuardHealthWorker.schedule(this)
        GuardianService.start(this)
        LogUploadWorker.enqueue(this)
        LogUploadWorker.schedule(this)
        InventoryWorker.enqueue(this)
        ShizukuBackend.register { com.yuanbao.shortrange.data.RefreshBus.bump() }

        val snackbar = SnackbarHostState()
        // ADR-0032：导航状态由 Activity 持有，Compose 只读；首次启动进引导二级页，
        // 不再切 if/else 分支销毁整棵树。
        navState = if (!store.setupDone() && !store.setupSkipped())
            NavRouter.setup(NavState(), store.setupStep().coerceIn(0, 3))
        else NavState()
        val onMessage: (String) -> Unit = { msg ->
            lifecycleScope.launch { snackbar.showSnackbar(msg) }
        }

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = SystemTokens.Primary, onPrimary = SystemTokens.OnPrimary,
                    background = SystemTokens.Page, surface = SystemTokens.SurfaceLow,
                    onSurface = SystemTokens.OnSurface, onSurfaceVariant = SystemTokens.OnSurfaceVariant,
                    primaryContainer = SystemTokens.PrimaryContainer, onPrimaryContainer = SystemTokens.OnPrimaryContainer,
                    error = SystemTokens.Error, onError = SystemTokens.OnError,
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
                    AppShell(store = store, snackbar = snackbar, nav = navState,
                        onNav = { navState = it }, onMessage = onMessage,
                        onSync = {
                            SyncWorker.enqueue(this@MainActivity)
                            onMessage(SystemCopy.syncRequested())
                        },
                        onUploadLogs = {
                            LogUploadWorker.enqueue(this@MainActivity)
                            onMessage("叮——日志上传请求已提交")
                        },
                        onExit = { finish() })
                }
            }
        }

        handleIntent(intent)

        // 官方兼容入口：OnBackPressedCallback 在「启用/未启用 OnBackInvokedCallback」两种
        // 分发机制下都有效（官方明确它向后兼容）。单一回调 → 没有多 BackHandler 的优先级
        // 不可预测，也不会再出现「返回键直接退出」。
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val (next, result) = NavRouter.back(navState, System.currentTimeMillis())
                navState = next
                when (result) {
                    is BackResult.Toast -> onMessage(result.text)
                    BackResult.Exit -> finish()
                    BackResult.Consumed -> {}
                }
            }
        })
    }
}
