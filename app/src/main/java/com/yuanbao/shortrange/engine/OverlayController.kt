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
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * 系统之手的全屏遮罩（ADR-0031 重写）。
 *
 * 一手借鉴：
 * - KlayPeter/Halt（MIT）`guard/OverlayController.kt` 的 TYPE_APPLICATION_OVERLAY 全屏容器结构；
 * - KlayPeter/Halt（MIT）`ui/PinGate.kt` 的「自绘输入、不弹系统输入法」思路；
 * - zspro/stopscrolling（MIT）`GatekeeperActivity.kt` 的拦截页信息层级与「返回键回桌面」。
 *
 * Android 官方 BAL 限制（Android 10+）与 IME 可见性文档都不支持「后台起 Activity + 悬浮窗里弹输入法」：
 * 所以这里**不调 InputMethodManager**，交互只有「从藏宝箱选一张卡」或「粘贴整串密钥」，两次点击内完成。
 * 全程不使用 VpnService。
 */
class OverlayController(private val context: Context) {
    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var view: View? = null
    private var gateMessage: TextView? = null
    private val hideTask = Runnable { remove() }

    private val bg = Color.parseColor("#F20F131A")
    private val white = Color.WHITE
    private val muted = Color.parseColor("#B0FFFFFF")
    private val accent = Color.parseColor("#A9C7FF")
    private val chip = Color.parseColor("#2C3644")

    private fun dp(v: Int) = (v * context.resources.displayMetrics.density).toInt()

    private fun params() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT
    )

    private fun mount(container: View, durationMs: Long) {
        if (!Settings.canDrawOverlays(context)) return
        remove()
        runCatching { wm.addView(container, params()) }.onSuccess {
            view = container; handler.removeCallbacks(hideTask)
            // durationMs <= 0 表示常驻遮罩，由到期结算/用户动作显式 remove
            if (durationMs > 0) handler.postDelayed(hideTask, durationMs)
        }
    }

    private fun pill(label: String, onClick: () -> Unit): Button = Button(context).apply {
        text = label; setTextColor(Color.parseColor("#0A2347")); textSize = 14f
        background = GradientDrawable().apply { cornerRadius = dp(26).toFloat(); setColor(accent) }
        setPadding(dp(20), dp(10), dp(20), dp(10))
        isAllCaps = false
        setOnClickListener { onClick() }
    }

    private fun ghost(label: String, onClick: () -> Unit): Button = Button(context).apply {
        text = label; setTextColor(muted); textSize = 13f
        background = GradientDrawable().apply { cornerRadius = dp(26).toFloat(); setColor(chip) }
        setPadding(dp(18), dp(8), dp(18), dp(8))
        isAllCaps = false
        setOnClickListener { onClick() }
    }

    /**
     * 拦截闸门：点开受管应用时盖住，宿主在**这一屏**把奖励换成时长。
     * @param cards 藏宝箱可用卡 (id, 卡面名, 明细文案)
     */
    fun showRedeemGate(
        title: String,
        subtitle: String,
        cards: List<Triple<String, String, String>>,
        onUse: (String) -> Unit,
        onPaste: () -> Unit,
        onOpenPanel: () -> Unit,
        onLeave: () -> Unit,
        taskLabel: String? = null,
        onSubmit: (() -> Unit)? = null
    ) {
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(32), dp(24), dp(32))
        }
        column.addView(TextView(context).apply {
            text = "叮——系统封禁"; setTextColor(accent); textSize = 12f
        })
        column.addView(TextView(context).apply {
            text = title; setTextColor(white); textSize = 24f; gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
        })
        column.addView(TextView(context).apply {
            text = subtitle; setTextColor(muted); textSize = 14f; gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
        })
        val msg = TextView(context).apply {
            text = "用一张卡券换一段放行时间"; setTextColor(muted); textSize = 13f
            gravity = Gravity.CENTER; setPadding(0, dp(14), 0, dp(6))
        }
        gateMessage = msg
        column.addView(msg)

        if (cards.isEmpty()) {
            column.addView(TextView(context).apply {
                text = "藏宝箱里还没有可用卡券"; setTextColor(muted); textSize = 14f
                gravity = Gravity.CENTER; setPadding(0, dp(18), 0, dp(18))
            })
        } else {
            cards.take(4).forEach { (id, label, detail) ->
                column.addView(LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(chip) }
                    val text = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(TextView(context).apply {
                            setTextColor(white); textSize = 15f; this.text = label
                        })
                        addView(TextView(context).apply {
                            setTextColor(muted); textSize = 11f; this.text = detail
                        })
                    }
                    addView(text, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    addView(pill("使用") { onUse(id) })
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
            }
        }

        // ADR-0035 / B23：被拦那一刻是唯一有动机的时刻。有主线任务时，把「交这份作业的证据」
        // 合流进同一屏，宿主不用事后再去翻面板找提交入口。条件行为用谓词条件句：无任务时整块不渲染。
        if (taskLabel != null && onSubmit != null) {
            column.addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(chip) }
                addView(TextView(context).apply {
                    text = "当前主线任务"; setTextColor(accent); textSize = 11f
                })
                addView(TextView(context).apply {
                    text = taskLabel; setTextColor(white); textSize = 15f
                    setPadding(0, dp(4), 0, dp(10))
                })
                addView(pill("交这份作业的证据") { onSubmit() })
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(14) })
        }

        val actions = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            setPadding(0, dp(20), 0, 0)
            addView(ghost("粘贴密钥") { onPaste() })
            addView(ghost("系统面板") { onOpenPanel() },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(10) })
        }
        column.addView(actions)
        column.addView(ghost("返回桌面") { remove(); onLeave() },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(10)
            })

        val scroll = ScrollView(context).apply { addView(column) }
        val container = FrameLayout(context).apply {
            setBackgroundColor(bg)
            addView(scroll, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        }
        mount(container, 0L)
    }

    /** 兑换失败/成功就地反馈：遮罩不在 Compose 树里，Snackbar 到不了这一层。 */
    fun setGateMessage(text: String, ok: Boolean = false) {
        handler.post { gateMessage?.let { it.text = text; it.setTextColor(if (ok) accent else Color.parseColor("#FFB4A8")) } }
    }

    /** 到期/拦截用的纯提示遮罩（无卡券交互，例如改表结算）。 */
    fun showBlocking(title: String, subtitle: String) =
        show(title = title, subtitle = subtitle, actionLabel = "返回系统面板",
            onAction = { remove() }, durationMs = 0L)

    /** 兼容旧调用：普通 4 秒提示（Halt block() 的短遮罩）。 */
    fun show(title: String, subtitle: String, actionLabel: String? = null,
             onAction: (() -> Unit)? = null, durationMs: Long = 4_000L) {
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(dp(28), 0, dp(28), 0)
        }
        column.addView(TextView(context).apply {
            text = title; setTextColor(white); textSize = 26f; gravity = Gravity.CENTER
        })
        column.addView(TextView(context).apply {
            text = subtitle; setTextColor(muted); textSize = 15f; gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, 0)
        })
        if (actionLabel != null && onAction != null) {
            column.addView(pill(actionLabel) { remove(); onAction() },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(26); gravity = Gravity.CENTER_HORIZONTAL
                })
        }
        val container = FrameLayout(context).apply {
            setBackgroundColor(bg)
            addView(column, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        }
        mount(container, durationMs)
    }

    fun remove() {
        handler.removeCallbacks(hideTask)
        view?.let { runCatching { wm.removeView(it) } }
        view = null; gateMessage = null
    }
}
