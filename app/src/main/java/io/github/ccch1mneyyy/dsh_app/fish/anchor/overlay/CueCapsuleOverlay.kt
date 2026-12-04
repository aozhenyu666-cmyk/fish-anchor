package io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y.GeminiLauncher
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorStateMachine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BriefBuilder
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.AnchorStore

/**
 * Claude-styled floating cue capsule shown during active Gemini Live watch:
 * Lets user cycle inbox fragments, 7 thinking scalpels, or switch into 3m text harvest buffer to get 【DFY_PASS】.
 */
object CueCapsuleOverlay {
    private var wm: WindowManager? = null
    private var rootView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var expanded = false
    private var pillY = 260
    private var lastPillTapMs: Long = 0L

    private var fragTextView: TextView? = null
    private var scalpelTextView: TextView? = null

    fun isShowing(): Boolean = rootView != null

    fun showOrUpdate(context: Context, keepScreenOn: Boolean = false) {
        val host = resolveHost(context) ?: return
        val existing = rootView
        val lp = layoutParams
        if (existing != null) {
            if (lp != null) {
                val wantFlags = if (keepScreenOn) {
                    lp.flags or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                } else {
                    lp.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON.inv()
                }
                if (wantFlags != lp.flags) {
                    lp.flags = wantFlags
                    runCatching { wm?.updateViewLayout(existing, lp) }
                }
            }
            if (expanded) refreshExpandedContent(context)
            return
        }
        buildAndAttach(host.first, host.second, context.applicationContext, keepScreenOn)
    }

    fun dismiss() {
        val v = rootView ?: return
        rootView = null
        layoutParams = null
        expanded = false
        runCatching { wm?.removeViewImmediate(v) }
        wm = null
    }

    private fun resolveHost(context: Context): Pair<Context, Int>? {
        val app = context.applicationContext ?: context
        if (Settings.canDrawOverlays(app)) {
            val ctx = if (Build.VERSION.SDK_INT >= 30) {
                app.createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
            } else app
            return ctx to WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }
        val a11y = AnchorA11yService.instance ?: return null
        return a11y to WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
    }

    private fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density + 0.5f).toInt()

    private fun buildAndAttach(ctx: Context, windowType: Int, app: Context, keepScreenOn: Boolean) {
        val manager = ctx.getSystemService(WindowManager::class.java) ?: return
        wm = manager
        val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            if (keepScreenOn) baseFlags or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON else baseFlags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(ctx, 8)
            y = pillY
        }
        layoutParams = lp

        val container = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val pill = TextView(ctx).apply {
            text = "✦ 语锚提词"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#FAF9F5"))
            setPadding(dp(ctx, 12), dp(ctx, 7), dp(ctx, 12), dp(ctx, 7))
            background = GradientDrawable().apply {
                cornerRadius = dp(ctx, 999).toFloat()
                setColor(Color.parseColor("#D97757"))
                setStroke(dp(ctx, 1), Color.argb(140, 250, 249, 245))
            }
        }

        val panel = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            val pad = dp(ctx, 14)
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                cornerRadius = dp(ctx, 18).toFloat()
                setColor(Color.parseColor("#F51C1917"))
                setStroke(dp(ctx, 1), Color.parseColor("#55D97757"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(ctx, 276), LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val fragView = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#FAF9F5"))
            maxLines = 4
            ellipsize = TextUtils.TruncateAt.END
        }
        fragTextView = fragView
        panel.addView(fragView)

        val scalpelView = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(Color.parseColor("#F3B49E"))
            setPadding(0, dp(ctx, 8), 0, dp(ctx, 10))
        }
        scalpelTextView = scalpelView
        panel.addView(scalpelView)

        fun smallBtn(label: String, bg: Int, onClick: () -> Unit): TextView = TextView(ctx).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#FAF9F5"))
            setPadding(dp(ctx, 9), dp(ctx, 6), dp(ctx, 9), dp(ctx, 6))
            background = GradientDrawable().apply {
                cornerRadius = dp(ctx, 10).toFloat()
                setColor(bg)
            }
            setOnClickListener { onClick() }
        }

        val row1 = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        row1.addView(
            smallBtn("下一条", Color.parseColor("#2E2B27")) {
                AnchorStore.activeCueFragIndex++
                refreshExpandedContent(app)
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(ctx, 6) },
        )
        row1.addView(
            smallBtn("✓ 已解决", Color.parseColor("#2B6A4A")) {
                val list = AnchorStore.openFragmentsSorted(app)
                if (list.isNotEmpty()) {
                    val idx = AnchorStore.activeCueFragIndex.mod(list.size)
                    AnchorStore.markFragmentDone(app, list[idx].id, true)
                    refreshExpandedContent(app)
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(ctx, 6) },
        )
        row1.addView(
            smallBtn("换刀", Color.parseColor("#D97757")) {
                AnchorStore.activeScalpelIndex = (AnchorStore.activeScalpelIndex + 1) % BriefBuilder.SCALPELS.size
                refreshExpandedContent(app)
            },
        )
        panel.addView(row1)

        val row2 = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(ctx, 8), 0, 0)
        }
        row2.addView(
            smallBtn("切文字拿回执", Color.parseColor("#44403C")) {
                val cfg = AnchorStore.config(app)
                val nowWall = System.currentTimeMillis()
                val nowElapsed = SystemClock.elapsedRealtime()
                val (code, brief) = AnchorStore.buildVerifyBrief(app, nowWall)
                GeminiLauncher.copyToClipboard(app, brief, "语锚·静默【DFY_BRIEF】")
                AnchorStore.updateRuntime(app) { rt ->
                    AnchorStateMachine.finishLiveToVerifyWindow(rt, nowElapsed, cfg, code)
                }
                Toast.makeText(app, "已切验收窗（CODE:$code），【DFY_BRIEF】已复制", Toast.LENGTH_LONG).show()
                dismiss()
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(ctx, 6) },
        )
        row2.addView(
            smallBtn("收起", Color.parseColor("#292524")) {
                expanded = false
                panel.visibility = View.GONE
                pill.visibility = View.VISIBLE
            },
        )
        panel.addView(row2)

        var downY = 0f
        var startLpY = 0
        var moved = false
        pill.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downY = ev.rawY
                    startLpY = lp.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = (ev.rawY - downY).toInt()
                    if (kotlin.math.abs(dy) > dp(ctx, 6)) moved = true
                    lp.y = (startLpY + dy).coerceIn(dp(ctx, 40), ctx.resources.displayMetrics.heightPixels - dp(ctx, 120))
                    pillY = lp.y
                    runCatching { manager.updateViewLayout(container, lp) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val now = System.currentTimeMillis()
                        if (now - lastPillTapMs <= 350L) {
                            lastPillTapMs = 0L
                            expanded = true
                            pill.visibility = View.GONE
                            panel.visibility = View.VISIBLE
                            refreshExpandedContent(app)
                        } else {
                            lastPillTapMs = now
                        }
                    }
                    true
                }
                else -> false
            }
        }

        container.addView(pill)
        container.addView(panel)
        runCatching {
            manager.addView(container, lp)
            rootView = container
        }
    }

    private fun refreshExpandedContent(app: Context) {
        val openList = AnchorStore.openFragmentsSorted(app)
        val curBlockTitle = AnchorStore.queue(app).currentBlock()?.title.orEmpty()
        val fragLine = when {
            curBlockTitle.isNotBlank() -> "🎯 当前执行块：$curBlockTitle"
            openList.isNotEmpty() -> {
                val idx = AnchorStore.activeCueFragIndex.mod(openList.size)
                "📌 靶子 (${idx + 1}/${openList.size})：${openList[idx].text}"
            }
            else -> "📌 投喂仓暂无碎片（可直接跟 Live 口头收口）"
        }
        fragTextView?.text = fragLine
        val scalpel = BriefBuilder.SCALPELS[AnchorStore.activeScalpelIndex.mod(BriefBuilder.SCALPELS.size)]
        scalpelTextView?.text = "✦ ${scalpel.name}：${scalpel.prompt}"
    }
}
