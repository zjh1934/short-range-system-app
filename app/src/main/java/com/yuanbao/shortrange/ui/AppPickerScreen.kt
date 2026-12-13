package com.yuanbao.shortrange.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.yuanbao.shortrange.apps.InstalledApp
import com.yuanbao.shortrange.apps.InstalledApps
import kotlinx.coroutines.launch

/** 回答「怎么知道装了哪些 APP」：queryIntentActivities + QUERY_ALL_PACKAGES 列出可启动应用。M3E 分组列表：无分隔线。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppPickerScreen(onBack: () -> Unit) {
    var apps by remember { mutableStateOf(emptyList<InstalledApp>()) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { scope.launch { apps = InstalledApps.launcherApps(ctx) } }
    Scaffold(
        containerColor = SystemTokens.Page,
        topBar = {
            TopAppBar(title = { Text("已装应用 ${apps.size}", fontWeight = FontWeight.Bold, color = SystemTokens.OnSurface) },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SystemTokens.Page))
        }
    ) { pad ->
        LazyColumn(Modifier.padding(pad).padding(horizontal = SystemTokens.Space4),
            verticalArrangement = Arrangement.spacedBy(SystemTokens.Space05)) {
            if (apps.isEmpty()) {
                item { Text("LOADING · 正在读取应用列表", style = SystemTokens.Eyebrow) }
            }
            items(apps) { a ->
                ListItem(
                    headlineContent = { Text(a.label, color = SystemTokens.OnSurface) },
                    supportingContent = { Text(a.packageName, color = SystemTokens.OnSurfaceVariant) },
                    colors = ListItemDefaults.colors(containerColor = SystemTokens.SurfaceLow),
                    modifier = Modifier.padding(vertical = SystemTokens.Space05)
                )
            }
        }
    }
}
