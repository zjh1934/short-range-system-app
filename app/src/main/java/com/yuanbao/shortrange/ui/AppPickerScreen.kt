package com.yuanbao.shortrange.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.yuanbao.shortrange.apps.InstalledApp
import com.yuanbao.shortrange.apps.InstalledApps
import kotlinx.coroutines.launch

/** 回答「怎么知道装了哪些 APP」：queryIntentActivities + QUERY_ALL_PACKAGES 列出可启动应用。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppPickerScreen(onBack: () -> Unit) {
    var apps by remember { mutableStateOf(emptyList<InstalledApp>()) }
    val scope = rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { scope.launch { apps = InstalledApps.launcherApps(ctx) } }
    Scaffold(topBar = { TopAppBar(title = { Text("已装应用 ${apps.size}") },
        navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF0B1016), titleContentColor = Color(0xFF64D8CB))) },
        containerColor = Color(0xFF0B1016)) { pad ->
        LazyColumn(Modifier.padding(pad)) {
            items(apps) { a ->
                ListItem(headlineContent = { Text(a.label, color = Color(0xFFD6E2EA)) },
                    supportingContent = { Text(a.packageName, color = Color(0xFF7A8A99)) })
                HorizontalDivider(color = Color(0xFF1E2A36))
            }
        }
    }
}
