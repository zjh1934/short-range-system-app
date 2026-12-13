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
        val container = FrameLayout(context).apply { setBackgroundColor(Color.parseColor("#F20B1016")) }
        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(28), 0, dp(28), 0) }
        column.addView(TextView(context).apply { text = title; setTextColor(Color.WHITE); textSize = 24f; gravity = Gravity.CENTER })
        column.addView(TextView(context).apply {
            text = subtitle; setTextColor(Color.parseColor("#B0FFFFFF")); textSize = 15f; gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, 0)
        })
        if (actionLabel != null && onAction != null) {
            column.addView(TextView(context).apply {
                text = actionLabel; setTextColor(Color.parseColor("#0B1016")); textSize = 16f; gravity = Gravity.CENTER
                setPadding(dp(28), dp(12), dp(28), dp(12))
                background = GradientDrawable().apply { cornerRadius = dp(24).toFloat(); setColor(Color.parseColor("#64D8CB")) }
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
            view = container; handler.removeCallbacks(hideTask); handler.postDelayed(hideTask, durationMs)
        }
    }

    fun remove() { handler.removeCallbacks(hideTask); view?.let { runCatching { wm.removeView(it) } }; view = null }
}
