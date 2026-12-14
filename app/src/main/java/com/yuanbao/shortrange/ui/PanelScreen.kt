package com.yuanbao.shortrange.ui

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Article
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
    val busRefresh = rememberAppRefresh()

    LaunchedEffect(refresh, busRefresh) {
        status = "正在读取系统面板…"
        val r = withContext(Dispatchers.IO) { PanelRepository.load(ctx, store, force = refresh > 0) }
        html = r.html; status = r.message
    }

    Scaffold(
        containerColor = SystemTokens.Page,
        topBar = {
            TopAppBar(title = { Text("系统面板", fontWeight = FontWeight.Bold, color = SystemTokens.OnSurface) },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
                actions = { TextButton(onClick = { refresh++ }) { Text("刷新") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SystemTokens.Page))
        }
    ) { pad ->
        Column(Modifier.padding(pad)) {
            if (html == null) {
                // ADR-0027：M3 空态骨架 = 弱图标 + 12字主文案 + 一行辅助 + 唯一主按钮；
                // 不再把 status/HTML/校验术语堆在一级界面，也不再常驻一行状态文字。
                Column(Modifier.fillMaxSize().padding(horizontal = SystemTokens.Space4),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                    Icon(Icons.AutoMirrored.Filled.Article, null, tint = SystemTokens.OnSurfaceVariant,
                        modifier = Modifier.size(64.dp))
                    Spacer(Modifier.height(SystemTokens.Space4))
                    Text("面板还没送到", style = MaterialTheme.typography.titleMedium,
                        color = SystemTokens.OnSurface)
                    Spacer(Modifier.height(SystemTokens.Space2))
                    Text(if (status.contains("正在")) "正在读取系统面板…" else "先完成绑定，再接收一次系统指令",
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                    Spacer(Modifier.height(SystemTokens.Space6))
                    Button(onClick = onOpenSetup, shape = SystemTokens.ShapeFull,
                        colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary,
                            contentColor = SystemTokens.OnPrimary),
                        modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("去完成设置") }
                    Spacer(Modifier.height(SystemTokens.Space2))
                    FilledTonalButton(onClick = onSync, shape = SystemTokens.ShapeFull,
                        modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("接收系统指令") }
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
    // ADR-0027：AndroidView.update 每次重组都会跑，之前无条件 loadDataWithBaseURL
    // 导致 WebView 反复重载、丢滚动位置。只有 HTML 内容变化才重新 load。
    var lastLoaded by remember { mutableStateOf("") }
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
            if (html != lastLoaded) {
                wv.loadDataWithBaseURL("https://system.local/", html, "text/html", "UTF-8", null)
                lastLoaded = html
            }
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

private fun jsonString(s: String): String {
    val escaped = StringBuilder()
    for (ch in s) when (ch) {
        '\\' -> escaped.append("\\\\")
        '"' -> escaped.append("\\\"")
        '\n' -> escaped.append("\\n")
        '\r' -> escaped.append("\\r")
        '\t' -> escaped.append("\\t")
        else -> if (ch < ' ') escaped.append(String.format("\\u%04x", ch.code))
                else escaped.append(ch)
    }
    return "\"" + escaped + "\""
}
