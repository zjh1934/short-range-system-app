package com.yuanbao.shortrange.engine

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/** 借鉴 Halt 的 OverlayController.kt（MIT）：TYPE_APPLICATION_OVERLAY 全屏遮罩，微调为系统终端配色。 */
class OverlayController(private val context: Context) {
    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var view: View? = null
    private val hideTask = Runnable { remove() }

    fun show(title: String, subtitle: String, actionLabel: String? = null, onAction: (() -> Unit)? = null, durationMs: Long = 4_000L) {
        if (!Settings.canDrawOverlays(context)) return
        remove()
        val d = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val container = FrameLayout(context).apply { setBackgroundColor(Color.parseColor("#F20F131A")) }
        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(28), 0, dp(28), 0) }
        column.addView(TextView(context).apply { text = title; setTextColor(Color.WHITE); textSize = 26f; gravity = Gravity.CENTER })
        column.addView(TextView(context).apply {
            text = subtitle; setTextColor(Color.parseColor("#B0FFFFFF")); textSize = 15f; gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, 0)
        })
        if (actionLabel != null && onAction != null) {
            column.addView(TextView(context).apply {
                text = actionLabel; setTextColor(Color.parseColor("#0A2347")); textSize = 16f; gravity = Gravity.CENTER
                setPadding(dp(32), dp(14), dp(32), dp(14))
                background = GradientDrawable().apply { cornerRadius = dp(26).toFloat(); setColor(Color.parseColor("#A9C7FF")) }
                setOnClickListener { remove(); onAction() }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(26); gravity = Gravity.CENTER_HORIZONTAL
            })
        }
        container.addView(column, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        runCatching { wm.addView(container, params) }.onSuccess {
            view = container; handler.removeCallbacks(hideTask)
            // ADR-0030：durationMs <= 0 表示常驻遮罩，由到期结算/用户动作显式 remove
            if (durationMs > 0) handler.postDelayed(hideTask, durationMs)
        }
    }

    /** 到期/拦截用的全屏常驻遮罩：不给「多任务划一下就回去」留洞（Halt block() 执行序第一步）。 */
    fun showBlocking(title: String, subtitle: String) =
        show(title = title, subtitle = subtitle, actionLabel = "返回系统面板",
            onAction = { remove() }, durationMs = 0L)

    fun remove() { handler.removeCallbacks(hideTask); view?.let { runCatching { wm.removeView(it) } }; view = null }
}
