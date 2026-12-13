package com.yuanbao.shortrange

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.sync.SyncWorker
import com.yuanbao.shortrange.ui.AppPickerScreen
import com.yuanbao.shortrange.ui.SystemScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = SyncStore(this)
        SyncWorker.schedule(this)
        SyncWorker.enqueue(this)          // 开屏 catch-up 是权威路径
        setContent {
            var showApps by mutableStateOf(false)
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF64D8CB), background = Color(0xFF0B1016))) {
                if (showApps) AppPickerScreen(onBack = { showApps = false })
                else SystemScreen(store = store, onSync = { SyncWorker.enqueue(this) }, onOpenApps = { showApps = true })
            }
        }
    }
}
