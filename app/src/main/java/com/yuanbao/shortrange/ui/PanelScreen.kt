package com.yuanbao.shortrange.ui

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView
import com.yuanbao.shortrange.data.LogBook
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.sync.LogUploadWorker
import com.yuanbao.shortrange.sync.PanelRepository
import com.yuanbao.shortrange.sync.SyncWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 系统面板（ADR-0017）：加载我下发的 HTML，改前端不发版。
 * WebView 安全配置遵循官方「WebView - 不安全的文件包含」：只加载经 seal+sha256 校验的可信 HTML，
 * 关闭文件访问与混合内容，拦截外跳，JS 桥只暴露 4 个最小方法且不传凭据。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PanelScreen(store: SyncStore, onBack: () -> Unit, onMessage: (String) -> Unit,
                onOpenBinding: () -> Unit, onOpenSetup: () -> Unit, onSync: () -> Unit,
                onOpenSubmission: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var html by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("正在读取系统面板…") }
    var refresh by remember { mutableStateOf(0) }

    LaunchedEffect(refresh) {
        status = "正在读取系统面板…"
        val r = withContext(Dispatchers.IO) { PanelRepository.load(ctx, store, force = refresh > 0) }
        html = r.html; status = r.message
    }

    Scaffold(
        containerColor = SystemTokens.Page,
        topBar = {
            TopAppBar(title = { Text("系统面板 · HTML", fontWeight = FontWeight.Bold, color = SystemTokens.OnSurface) },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
                actions = { TextButton(onClick = { refresh++ }) { Text("刷新") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SystemTokens.Page))
        }
    ) { pad ->
        Column(Modifier.padding(pad)) {
            Text(status, style = MaterialTheme.typography.bodySmall,
                color = SystemTokens.OnSurfaceVariant, modifier = Modifier.padding(horizontal = SystemTokens.Space4))
            if (html == null) {
                StateCard(eyebrow = "PANEL", title = "面板还没送到",
                    body = status + " 先完成绑定、再接收一次系统指令。HTML 面板由系统下发，校验不过一律不渲染。",
                    containerColor = SystemTokens.SurfaceHigh, onColor = SystemTokens.OnSurface)
                Spacer(Modifier.height(SystemTokens.Space3))
                Row(Modifier.fillMaxWidth().padding(horizontal = SystemTokens.Space4),
                    horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                    Button(onClick = onOpenSetup, shape = SystemTokens.ShapeFull,
                        colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary,
                            contentColor = SystemTokens.OnPrimary),
                        modifier = Modifier.weight(1f).height(48.dp)) { Text("去完成设置", maxLines = 1) }
                    FilledTonalButton(onClick = onSync, shape = SystemTokens.ShapeFull,
                        modifier = Modifier.weight(1f).height(48.dp)) { Text("接收系统指令", maxLines = 1) }
                }
            } else {
                SystemWebView(html = html!!, store = store, onMessage = onMessage,
                    onOpenBinding = onOpenBinding, onOpenSubmission = onOpenSubmission,
                    onRefresh = { refresh++ })
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SystemWebView(html: String, store: SyncStore, onMessage: (String) -> Unit,
                          onOpenBinding: () -> Unit, onOpenSubmission: (String) -> Unit,
                          onRefresh: () -> Unit) {
    val ctx = LocalContext.current
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { c ->
            WebView(c).apply {
                settings.javaScriptEnabled = true          // 只对我发布的、已校验的 HTML 开启
                settings.allowFileAccess = false
                settings.allowFileAccessFromFileURLs = false
                settings.allowUniversalAccessFromFileURLs = false
                settings.allowContentAccess = false
                settings.domStorageEnabled = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true
                }
                addJavascriptInterface(object {
                    @JavascriptInterface fun sync() {
                        SyncWorker.enqueue(c); LogBook.append(c, "panel_bridge", detail = "面板触发接收系统指令")
                    }
                    @JavascriptInterface fun openBinding() {
                        LogBook.append(c, "panel_bridge", detail = "面板触发终端绑定")
                        onOpenBinding()
                    }
                    @JavascriptInterface fun log(msg: String?) {
                        LogBook.append(c, "panel_bridge", detail = "面板记录：" + (msg ?: "").take(200))
                    }
                    @JavascriptInterface fun status(): String = store.lastSyncDetail()
                    /** HTML 内容页调它拉起原生 Compose 提交页；JS 线程切回主线程再动导航状态。 */
                    @JavascriptInterface fun submit(taskId: String?) {
                        LogBook.append(c, "panel_bridge", detail = "面板触发验收提交：" + (taskId ?: ""))
                        android.os.Handler(c.mainLooper).post { onOpenSubmission(taskId.orEmpty()) }
                    }
                }, "SystemBridge")
            }
        },
        update = { wv ->
            wv.loadDataWithBaseURL("https://system.local/", html, "text/html", "UTF-8", null)
            val snap = store.snapshot()
            val hand = snap?.hand
            val rulesJson = hand?.rules.orEmpty().joinToString(",") { r ->
                "{\"id\":\"" + r.id + "\",\"packages\":[" + r.packages.joinToString(",") { "\"" + it + "\"" } +
                    "],\"from\":\"" + r.from + "\",\"until\":\"" + r.until + "\",\"reason\":\"" + r.reason + "\"}"
            }
            val handJson = "{\"default\":\"" + (hand?.default ?: "allow") + "\",\"rules\":[" + rulesJson + "]}"
            wv.evaluateJavascript("if(window.onHand) onHand(" + jsonString(handJson) + ")", null)
            wv.evaluateJavascript("if(window.onStatus) onStatus(" + jsonString(store.lastSyncDetail()) + ")", null)
            wv.evaluateJavascript("if(window.onLog) onLog(" + jsonString(LogBook.tail(ctx)) + ")", null)
        }
    )
}

private fun jsonString(s: String): String =
    "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""
