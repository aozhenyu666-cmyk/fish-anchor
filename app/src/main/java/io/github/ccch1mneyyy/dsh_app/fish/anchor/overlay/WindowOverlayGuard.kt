package io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.R
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BreakBankPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CompanionMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HardVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerCategory
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerEntryType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OneBoxVerificationInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanSliceRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PorcelainTokens
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardModalKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardWheelAndSlices
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardWheelContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WorkProfile
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.EntertainmentFreezeController
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GeminiLiveProbe
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LifeLedgerExporter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.ClaudeTheme
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.MainActivity
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.QuizGateActivity
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.VerificationSubmitActivity

/**
 * V11 Unified Single-Slot Native Porcelain Overlay Engine (Zero Emoji, Zero Flicker, Magnetic Snap):
 * - Enforces strictly 1 interactive modal slot (`modalView`) so overlays never stack or fight.
 * - Maintains 1 draggable magnetic left/right-snapping liquid-glass edge capsule (`capsuleView`)
 *   opening a 2x3 ceramic-well quick control sheet + inline categorized fragment composer.
 * - Drives live 3-minute silent flip countdowns & 15-second emergency hold progress bars cleanly.
 */
object WindowOverlayGuard {
    private val main = Handler(Looper.getMainLooper())

    private var capsuleWm: WindowManager? = null
    private var capsuleView: LinearLayout? = null
    private var capsuleLp: WindowManager.LayoutParams? = null
    private var capsuleExpanded = false
    private var capsuleOnRight = true
    private var capsuleY = 260
    private var capsuleLabelTv: TextView? = null
    private var capsuleDotView: View? = null
    private var capsuleDrawerCol: LinearLayout? = null
    private var capsuleSubCol: LinearLayout? = null
    private var capsuleSnapAnim: ValueAnimator? = null

    private var modalWm: WindowManager? = null
    @Volatile private var modalView: View? = null
    private var activeModalTag: String = ""
    @Volatile private var modalStickyNoAutoDismiss: Boolean = false
    @Volatile private var escapeHoldStartMs: Long = 0L
    private var activeModalTicker: Runnable? = null
    private var activeHoldTicker: Runnable? = null

    fun isInterceptShowing(): Boolean = modalView != null

    fun isNonAutoDismissOverlay(): Boolean = modalView != null && modalStickyNoAutoDismiss

    fun canRenderOverlay(context: Context): Boolean {
        val app = context.applicationContext ?: context
        return Settings.canDrawOverlays(app) || AnchorA11yService.instance != null
    }

    private fun resolveHost(context: Context): Pair<Context, Int>? {
        val app = context.applicationContext ?: context
        if (Settings.canDrawOverlays(app)) {
            val ctx = if (Build.VERSION.SDK_INT >= 30) {
                runCatching { app.createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null) }.getOrDefault(app)
            } else app
            return ctx to WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }
        val a11y = AnchorA11yService.instance ?: return null
        return a11y to WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
    }

    private fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density + 0.5f).toInt()

    // ==================== 1. Magnetic Liquid-Glass Edge Capsule ====================

    fun showOrUpdateCapsule(context: Context) {
        val app = context.applicationContext ?: context
        main.post {
            if (!YumaoPrefs.floatingCapsuleEnabled(app)) {
                dismissCapsuleInternal()
                return@post
            }
            val host = resolveHost(app) ?: return@post
            if (capsuleView == null) {
                buildCapsule(host.first, host.second, app)
            } else {
                refreshCapsuleUi(app)
            }
        }
    }

    fun dismissCapsule() {
        main.post { dismissCapsuleInternal() }
    }

    private fun dismissCapsuleInternal() {
        capsuleSnapAnim?.cancel()
        capsuleSnapAnim = null
        val v = capsuleView ?: return
        capsuleView = null
        capsuleLp = null
        capsuleExpanded = false
        capsuleLabelTv = null
        capsuleDotView = null
        capsuleDrawerCol = null
        capsuleSubCol = null
        runCatching { capsuleWm?.removeViewImmediate(v) }
        capsuleWm = null
    }

    private fun setCapsuleFocusable(focusable: Boolean) {
        val v = capsuleView ?: return
        val lp = capsuleLp ?: return
        val base = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        lp.flags = if (focusable) base else (base or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        runCatching { capsuleWm?.updateViewLayout(v, lp) }
    }

    private fun snapCapsuleToEdge(ctx: Context, root: LinearLayout, wm: WindowManager, lp: WindowManager.LayoutParams, animate: Boolean) {
        val screenW = ctx.resources.displayMetrics.widthPixels
        val edgePad = dp(ctx, 8)
        val w = root.width.takeIf { it > 0 } ?: dp(ctx, 118)
        val targetX = if (capsuleOnRight) (screenW - w - edgePad).coerceAtLeast(edgePad) else edgePad
        root.gravity = if (capsuleOnRight) Gravity.END else Gravity.START
        if (!animate) {
            lp.x = targetX
            runCatching { wm.updateViewLayout(root, lp) }
            return
        }
        capsuleSnapAnim?.cancel()
        val startX = lp.x
        capsuleSnapAnim = ValueAnimator.ofInt(startX, targetX).apply {
            duration = 200L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                if (capsuleView !== root) {
                    anim.cancel()
                    return@addUpdateListener
                }
                lp.x = anim.animatedValue as Int
                runCatching { wm.updateViewLayout(root, lp) }
            }
            start()
        }
    }

    private fun buildCapsule(ctx: Context, windowType: Int, app: Context) {
        val wm = ctx.getSystemService(WindowManager::class.java) ?: return
        capsuleWm = wm
        val screenW = ctx.resources.displayMetrics.widthPixels
        val edgePad = dp(ctx, 8)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (screenW - dp(ctx, 118) - edgePad).coerceAtLeast(edgePad)
            y = capsuleY
        }
        capsuleLp = lp

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = if (capsuleOnRight) Gravity.END else Gravity.START
        }

        val pill = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(ctx, 12), dp(ctx, 8), dp(ctx, 12), dp(ctx, 8))
            background = GradientDrawable().apply {
                cornerRadius = dp(ctx, 999).toFloat()
                setColor(Color.argb(236, 252, 252, 254))
                setStroke(dp(ctx, 1), Color.argb(46, 24, 28, 38))
            }
            elevation = dp(ctx, 6).toFloat()
        }
        val dot = View(ctx).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor(PorcelainTokens.SIGNAL_SAGE))
            }
        }
        capsuleDotView = dot
        pill.addView(dot, LinearLayout.LayoutParams(dp(ctx, 8), dp(ctx, 8)).apply { marginEnd = dp(ctx, 7) })

        val labelTv = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setTextColor(Color.parseColor(PorcelainTokens.INK_PRIMARY))
        }
        capsuleLabelTv = labelTv
        pill.addView(labelTv)

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var dragged = false
        pill.setOnTouchListener { _, ev ->
            val maxY = (ctx.resources.displayMetrics.heightPixels - dp(ctx, 120)).coerceAtLeast(dp(ctx, 200))
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    capsuleSnapAnim?.cancel()
                    downX = ev.rawX
                    downY = ev.rawY
                    startX = lp.x
                    startY = lp.y
                    dragged = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - downX).toInt()
                    val dy = (ev.rawY - downY).toInt()
                    if (kotlin.math.abs(dx) > dp(ctx, 6) || kotlin.math.abs(dy) > dp(ctx, 6)) {
                        dragged = true
                    }
                    if (dragged) {
                        val maxX = (screenW - root.width.coerceAtLeast(dp(ctx, 96)) - edgePad).coerceAtLeast(edgePad)
                        lp.x = (startX + dx).coerceIn(edgePad, maxX)
                        lp.y = (startY + dy).coerceIn(dp(ctx, 42), maxY)
                        capsuleY = lp.y
                        runCatching { wm.updateViewLayout(root, lp) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (dragged) {
                        val centerX = lp.x + (root.width / 2)
                        capsuleOnRight = centerX >= screenW / 2
                        snapCapsuleToEdge(ctx, root, wm, lp, animate = true)
                    } else {
                        capsuleExpanded = !capsuleExpanded
                        if (!capsuleExpanded) {
                            setCapsuleFocusable(false)
                            capsuleSubCol?.removeAllViews()
                        }
                        refreshCapsuleUi(app)
                        root.post {
                            if (capsuleView === root) snapCapsuleToEdge(ctx, root, wm, lp, animate = false)
                        }
                    }
                    true
                }
                else -> false
            }
        }
        root.addView(pill)

        val drawer = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            val p = dp(ctx, 14)
            setPadding(p, p, p, p)
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.argb(248, 255, 255, 255), Color.argb(246, 247, 248, 251)),
            ).apply {
                cornerRadius = dp(ctx, 22).toFloat()
                setStroke(dp(ctx, 1), Color.argb(38, 24, 28, 38))
            }
            elevation = dp(ctx, 10).toFloat()
        }
        capsuleDrawerCol = drawer
        capsuleSubCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        root.addView(drawer, LinearLayout.LayoutParams(dp(ctx, 298), LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(ctx, 6) })

        capsuleView = root
        runCatching { wm.addView(root, lp) }.onFailure {
            capsuleView = null
            capsuleWm = null
        }
        refreshCapsuleUi(app)
        root.post {
            if (capsuleView === root) snapCapsuleToEdge(ctx, root, wm, lp, animate = false)
        }
    }

    private fun refreshCapsuleUi(app: Context) {
        val labelTv = capsuleLabelTv ?: return
        val dotView = capsuleDotView ?: return
        val drawer = capsuleDrawerCol ?: return
        val now = System.currentTimeMillis()
        val compMode = YumaoPrefs.companionMode(app)
        val enforced = YumaoPrefs.companionEnforced(app)
        val liveOn = AnchorA11yService.latestLiveOnline
        val passUntil = YumaoPrefs.tempUnfreezeUntilWallMs(app)
        val microEnd = YumaoPrefs.microBlockEndWallMs(app)
        val (units, _, _) = YumaoDb.get(app).countTodayVerificationUnits()
        val defDec = EntertainmentFreezeController.evaluateCurrentDefensiveLock(app)

        (dotView.background as? GradientDrawable)?.setColor(
            Color.parseColor(
                when {
                    liveOn -> PorcelainTokens.SIGNAL_SAGE
                    enforced -> PorcelainTokens.SIGNAL_VERMILION
                    else -> PorcelainTokens.ACCENT_SAPPHIRE
                },
            ),
        )
        val shortMode = when (compMode) {
            CompanionMode.TEXT_HOME -> "主页"
            CompanionMode.SCREEN_SHARE -> "投屏"
            CompanionMode.GUIDED_VISION -> "视界"
        }
        val extraTimer = when {
            passUntil > now -> " 放${((passUntil - now) / 1000L)}s"
            microEnd > now -> " 专${((microEnd - now) / 60_000L + 1)}m"
            else -> ""
        }
        labelTv.text = "$shortMode $units/${defDec.targetUnits}$extraTimer"

        if (!capsuleExpanded) {
            drawer.visibility = View.GONE
            return
        }
        drawer.visibility = View.VISIBLE
        drawer.removeAllViews()
        val ctx = drawer.context

        // Top Header + Close
        val hRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(ctx, 10))
        }
        hRow.addView(
            TextView(ctx).apply {
                text = "语锚随行 · ${compMode.label}"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor(PorcelainTokens.INK_PRIMARY))
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        hRow.addView(
            TextView(ctx).apply {
                text = "收起"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor(PorcelainTokens.INK_MUTED))
                setPadding(dp(ctx, 8), dp(ctx, 4), dp(ctx, 8), dp(ctx, 4))
                background = GradientDrawable().apply {
                    cornerRadius = dp(ctx, 999).toFloat()
                    setColor(Color.parseColor("#EEF0F4"))
                }
                setOnClickListener {
                    capsuleExpanded = false
                    capsuleSubCol?.removeAllViews()
                    setCapsuleFocusable(false)
                    refreshCapsuleUi(app)
                    capsuleView?.let { r -> capsuleWm?.let { w -> capsuleLp?.let { l -> r.post { snapCapsuleToEdge(ctx, r, w, l, animate = false) } } } }
                }
            },
        )
        drawer.addView(hRow)

        fun makeTile(iconRes: Int, tintHex: String, title: String, badge: String, bgHex: String = "#FFFFFF", onTap: () -> Unit): LinearLayout {
            return LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(ctx, 10), dp(ctx, 9), dp(ctx, 10), dp(ctx, 9))
                background = GradientDrawable().apply {
                    cornerRadius = dp(ctx, 14).toFloat()
                    setColor(Color.parseColor(bgHex))
                    setStroke(dp(ctx, 1), Color.argb(22, 24, 28, 38))
                }
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onTap()
                }
                val top = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                top.addView(
                    ClaudeTheme.makeCeramicIconWell(ctx, iconRes, Color.parseColor(tintHex)),
                    LinearLayout.LayoutParams(dp(ctx, 26), dp(ctx, 26)).apply { marginEnd = dp(ctx, 6) },
                )
                top.addView(
                    TextView(ctx).apply {
                        text = badge
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                        typeface = Typeface.MONOSPACE
                        setTextColor(Color.parseColor(tintHex))
                    },
                )
                addView(top, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 5) })
                addView(
                    TextView(ctx).apply {
                        text = title
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        typeface = Typeface.DEFAULT_BOLD
                        setTextColor(Color.parseColor(PorcelainTokens.INK_PRIMARY))
                    },
                )
            }
        }

        val gridRow1 = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        gridRow1.addView(
            makeTile(
                iconRes = R.drawable.ic_v10_radar,
                tintHex = if (enforced) PorcelainTokens.SIGNAL_VERMILION else PorcelainTokens.SIGNAL_SAGE,
                title = if (enforced) "伴航维持中" else "开启伴航锁",
                badge = if (enforced) "8s抓" else "待命",
                bgHex = if (enforced) "#FBF2EE" else "#FFFFFF",
            ) {
                val next = !enforced
                YumaoPrefs.setCompanionEnforced(app, next)
                if (next) YumaoPrefs.setLastCompanionSeenWallMs(app, System.currentTimeMillis())
                Toast.makeText(app, if (next) "已开启 8s 离开抓回维持" else "已关闭伴航强制维持", Toast.LENGTH_SHORT).show()
                refreshCapsuleUi(app)
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(ctx, 6) },
        )
        gridRow1.addView(
            makeTile(
                iconRes = R.drawable.ic_v10_screen,
                tintHex = PorcelainTokens.ACCENT_SAPPHIRE,
                title = "切伴航模式",
                badge = shortMode,
                bgHex = "#EEF3FC",
            ) {
                val all = CompanionMode.entries
                val next = all[(all.indexOf(compMode) + 1) % all.size]
                YumaoPrefs.setCompanionMode(app, next)
                Toast.makeText(app, "伴航模式：${next.label}", Toast.LENGTH_SHORT).show()
                refreshCapsuleUi(app)
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        drawer.addView(gridRow1, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 6) })

        val gridRow2 = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        gridRow2.addView(
            makeTile(
                iconRes = R.drawable.ic_v10_live,
                tintHex = PorcelainTokens.ACCENT_SAPPHIRE,
                title = "直连 Gemini",
                badge = "25s护",
            ) {
                capsuleExpanded = false
                capsuleSubCol?.removeAllViews()
                setCapsuleFocusable(false)
                refreshCapsuleUi(app)
                val nonce = HardVerificationEngine.generateBriefNonce(System.currentTimeMillis())
                YumaoPrefs.setLastBriefNonce(app, nonce)
                YumaoPrefs.armConnectingProtectWindow(app, 25)
                GeminiLiveProbe.launchGeminiApp(app, copyBriefFirst = true)
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(ctx, 6) },
        )
        gridRow2.addView(
            makeTile(
                iconRes = R.drawable.ic_v10_fragment,
                tintHex = PorcelainTokens.SIGNAL_VERMILION,
                title = "抽奖励卡片",
                badge = "+3~4m",
            ) {
                capsuleExpanded = false
                capsuleSubCol?.removeAllViews()
                setCapsuleFocusable(false)
                refreshCapsuleUi(app)
                showRewardWheelOverlay(app)
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        drawer.addView(gridRow2, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 6) })

        val gridRow3 = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        gridRow3.addView(
            makeTile(
                iconRes = R.drawable.ic_v10_verify,
                tintHex = PorcelainTokens.SIGNAL_SAGE,
                title = "10m 硬验收",
                badge = "+4m",
            ) {
                capsuleExpanded = false
                capsuleSubCol?.removeAllViews()
                setCapsuleFocusable(false)
                refreshCapsuleUi(app)
                runCatching {
                    app.startActivity(Intent(app, VerificationSubmitActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(ctx, 6) },
        )
        gridRow3.addView(
            makeTile(
                iconRes = R.drawable.ic_v10_plus,
                tintHex = PorcelainTokens.INK_PRIMARY,
                title = "随手记碎片",
                badge = "归档",
            ) {
                showInlineFragmentEditor(app)
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        drawer.addView(gridRow3)

        capsuleSubCol?.let { sub ->
            (sub.parent as? LinearLayout)?.removeView(sub)
            drawer.addView(sub)
        }
    }

    private fun showInlineFragmentEditor(app: Context) {
        val sub = capsuleSubCol ?: return
        val ctx = sub.context
        sub.removeAllViews()
        setCapsuleFocusable(true)
        var pickedCat = LedgerCategory.THOUGHT

        val catRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(ctx, 8), 0, dp(ctx, 6))
        }
        val pills = ArrayList<Pair<LedgerCategory, TextView>>()
        LedgerCategory.entries.forEachIndexed { idx, cat ->
            val tv = TextView(ctx).apply {
                text = cat.label.take(2)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(ctx, 7), dp(ctx, 4), dp(ctx, 7), dp(ctx, 4))
                setOnClickListener {
                    pickedCat = cat
                    pills.forEach { (c, v) ->
                        val active = c == pickedCat
                        v.setTextColor(if (active) Color.WHITE else Color.parseColor(PorcelainTokens.INK_SECONDARY))
                        v.background = GradientDrawable().apply {
                            cornerRadius = dp(ctx, 999).toFloat()
                            setColor(Color.parseColor(if (active) PorcelainTokens.SIGNAL_SAGE else "#EEF0F4"))
                        }
                    }
                }
            }
            pills.add(cat to tv)
            catRow.addView(tv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                if (idx < LedgerCategory.entries.size - 1) marginEnd = dp(ctx, 4)
            })
        }
        pills.first().second.performClick()
        sub.addView(catRow)

        val et = EditText(ctx).apply {
            hint = "记一句卡点 / 灵感 / 待查信息…"
            setTextColor(Color.parseColor(PorcelainTokens.INK_PRIMARY))
            setHintTextColor(Color.parseColor(PorcelainTokens.INK_MUTED))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            minLines = 2
            background = GradientDrawable().apply {
                cornerRadius = dp(ctx, 10).toFloat()
                setColor(Color.parseColor("#F4F5F8"))
                setStroke(dp(ctx, 1), Color.argb(30, 24, 28, 38))
            }
            setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
        }
        sub.addView(et, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 6) })
        sub.addView(
            TextView(ctx).apply {
                text = "写入「${pickedCat.label}」并同步 Obsidian"
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(ctx, 10), dp(ctx, 9), dp(ctx, 10), dp(ctx, 9))
                background = GradientDrawable().apply {
                    cornerRadius = dp(ctx, 10).toFloat()
                    setColor(Color.parseColor(PorcelainTokens.SIGNAL_SAGE))
                }
                setOnClickListener {
                    val txt = et.text.toString().trim()
                    if (txt.isNotEmpty()) {
                        val db = YumaoDb.get(app)
                        db.insertLifeLedgerEntry(LedgerEntryType.FRAGMENT, pickedCat, txt.take(40), doneSlot = txt)
                        db.saveMemory("fragment", txt.take(32), txt)
                        LifeLedgerExporter.autoExportTodayAsync(app)
                        Toast.makeText(app, "已按「${pickedCat.label}」写入档案", Toast.LENGTH_SHORT).show()
                    }
                    sub.removeAllViews()
                    setCapsuleFocusable(false)
                    capsuleExpanded = false
                    refreshCapsuleUi(app)
                }
            },
        )
        et.requestFocus()
    }

    // ==================== 2. Single-Slot Modal Presenter ====================

    private fun presentModal(
        app: Context,
        tag: String,
        stickyNoAutoDismiss: Boolean = false,
        focusableInput: Boolean = false,
        builder: (ctx: Context, card: LinearLayout) -> Unit,
    ) {
        main.post {
            if (modalView != null && activeModalTag == tag) return@post
            dismissModalInternal()
            val host = resolveHost(app) ?: return@post
            val wm = host.first.getSystemService(WindowManager::class.java) ?: return@post
            val ctx = host.first
            modalWm = wm
            activeModalTag = tag
            modalStickyNoAutoDismiss = stickyNoAutoDismiss

            val baseFlags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                host.second,
                if (focusableInput) baseFlags else (baseFlags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE),
                PixelFormat.TRANSLUCENT,
            )

            val backdrop = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setBackgroundColor(Color.argb(180, 226, 228, 236))
                setPadding(dp(ctx, 20), dp(ctx, 28), dp(ctx, 20), dp(ctx, 28))
                alpha = 0f
            }
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(ctx, 20), dp(ctx, 20), dp(ctx, 20), dp(ctx, 20))
                background = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(Color.WHITE, Color.parseColor("#F8F8FA")),
                ).apply {
                    cornerRadius = dp(ctx, 26).toFloat()
                    setStroke(dp(ctx, 1), Color.argb(24, 24, 28, 38))
                }
                elevation = dp(ctx, 12).toFloat()
                scaleX = 0.94f
                scaleY = 0.94f
            }
            builder(ctx, card)
            backdrop.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

            modalView = backdrop
            runCatching {
                wm.addView(backdrop, lp)
                backdrop.animate().alpha(1f).setDuration(180L).start()
                card.animate().scaleX(1f).scaleY(1f).setDuration(180L).start()
            }.onFailure {
                modalView = null
                modalWm = null
                activeModalTag = ""
                modalStickyNoAutoDismiss = false
            }
        }
    }

    fun dismissInterceptOverlays() {
        main.post { dismissModalInternal() }
    }

    private fun dismissModalInternal() {
        activeModalTicker?.let { main.removeCallbacks(it) }
        activeModalTicker = null
        activeHoldTicker?.let { main.removeCallbacks(it) }
        activeHoldTicker = null
        val v = modalView ?: return
        modalView = null
        activeModalTag = ""
        modalStickyNoAutoDismiss = false
        runCatching { modalWm?.removeViewImmediate(v) }
        modalWm = null
    }

    private fun buildPorcelainBtn(ctx: Context, text: String, fillHex: String, textHex: String, onTap: () -> Unit): TextView =
        TextView(ctx).apply {
            this.text = text
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor(textHex))
            setPadding(dp(ctx, 14), dp(ctx, 12), dp(ctx, 14), dp(ctx, 12))
            background = GradientDrawable().apply {
                cornerRadius = dp(ctx, 14).toFloat()
                setColor(Color.parseColor(fillHex))
                setStroke(dp(ctx, 1), Color.argb(24, 24, 28, 38))
            }
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onTap()
            }
        }

    // ==================== 3. Four Unified Modal Overlays ====================

    fun showExitCatchBackOverlay(context: Context, awaySec: Int, mode: CompanionMode, reason: String) {
        val app = context.applicationContext ?: context
        presentModal(app, tag = "catchback_${mode.code}", stickyNoAutoDismiss = true) { ctx, card ->
            val topRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            topRow.addView(ClaudeTheme.makeCeramicIconWell(ctx, R.drawable.ic_v10_radar, Color.parseColor(PorcelainTokens.SIGNAL_VERMILION)))
            val headCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(ctx, 10), 0, 0, 0)
            }
            headCol.addView(TextView(ctx).apply {
                text = "伴航退出抓回 · 已离开 ${awaySec} 秒"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor(PorcelainTokens.SIGNAL_VERMILION))
            })
            headCol.addView(TextView(ctx).apply {
                text = "回到 ${mode.label}"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor(PorcelainTokens.INK_PRIMARY))
            })
            topRow.addView(headCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            card.addView(topRow)

            card.addView(TextView(ctx).apply {
                text = reason
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                setPadding(0, dp(ctx, 10), 0, dp(ctx, 14))
            })

            card.addView(
                buildPorcelainBtn(ctx, "立即返回 Gemini 续连（保持 2:1 配额）", PorcelainTokens.INK_PRIMARY, "#FFFFFF") {
                    YumaoPrefs.armConnectingProtectWindow(app, 25)
                    dismissModalInternal()
                    GeminiLiveProbe.launchGeminiApp(app, copyBriefFirst = false)
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 8) },
            )
            card.addView(
                buildPorcelainBtn(ctx, "抽 1 张奖励卡挣存款 / 先交 10m 验收", PorcelainTokens.SIGNAL_SAGE_SOFT, PorcelainTokens.SIGNAL_SAGE) {
                    showRewardWheelOverlay(app)
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 8) },
            )
            card.addView(
                buildPorcelainBtn(ctx, "退出伴航防线（暂歇模式 · 去刷 10 道题）", "#FFFFFF", PorcelainTokens.INK_SECONDARY) {
                    YumaoPrefs.setCompanionEnforced(app, false)
                    dismissModalInternal()
                    runCatching {
                        app.startActivity(Intent(app, QuizGateActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
                    }
                },
            )
        }
    }

    fun showHoppingSniperOverlay(context: Context, hopCount: Int, reason: String) {
        val app = context.applicationContext ?: context
        presentModal(app, tag = "hop_$hopCount", stickyNoAutoDismiss = true) { ctx, card ->
            val topRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            topRow.addView(ClaudeTheme.makeCeramicIconWell(ctx, R.drawable.ic_v10_radar, Color.parseColor(PorcelainTokens.SIGNAL_VERMILION)))
            topRow.addView(
                TextView(ctx).apply {
                    text = "切屏震荡反逃逸截停"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.parseColor(PorcelainTokens.SIGNAL_VERMILION))
                    setPadding(dp(ctx, 10), 0, 0, 0)
                },
            )
            card.addView(topRow)
            card.addView(TextView(ctx).apply {
                text = "$reason\n在可用应用之间来回切屏是在逃避启动阻力。选 1 个最小动作落定下来："
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                setPadding(0, dp(ctx, 10), 0, dp(ctx, 14))
            })
            card.addView(
                buildPorcelainBtn(ctx, "停下来 · 开启「刷题台」10m 窄白名单切片", PorcelainTokens.INK_PRIMARY, "#FFFFFF") {
                    YumaoPrefs.setActiveWorkProfile(app, WorkProfile.DRILL_EXAM)
                    dismissModalInternal()
                    runCatching { app.startActivity(Intent(app, MainActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }) }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 8) },
            )
            card.addView(
                buildPorcelainBtn(ctx, "抽 1 张奖励卡稳住节奏", PorcelainTokens.SIGNAL_SAGE_SOFT, PorcelainTokens.SIGNAL_SAGE) {
                    showRewardWheelOverlay(app)
                },
            )
        }
    }

    fun showUtilityTimedPassOverlay(context: Context, targetPkg: String, appLabel: String) {
        val app = context.applicationContext ?: context
        presentModal(app, tag = "util:$targetPkg", stickyNoAutoDismiss = false) { ctx, card ->
            val usedToday = YumaoPrefs.todayUtilityPassCount(app)
            val quotaMax = YumaoPrefs.defensiveLockPolicy(app).microPassDailyQuota.coerceAtLeast(5)
            val exhausted = usedToday >= quotaMax
            card.addView(TextView(ctx).apply {
                text = "二类刚需限时放行 · 今日 $usedToday/$quotaMax 次"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor(PorcelainTokens.ACCENT_SAPPHIRE))
            })
            card.addView(TextView(ctx).apply {
                text = "准备使用「$appLabel」"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor(PorcelainTokens.INK_PRIMARY))
                setPadding(0, dp(ctx, 4), 0, dp(ctx, 6))
            })
            card.addView(TextView(ctx).apply {
                text = if (exhausted) {
                    "今日刚需免费次数已满，请先过 1 格 10m 验收或抽奖卡解锁。"
                } else {
                    "选定 3m 或 5m 后立即放行当前这一款应用，倒计时归零立刻强制盖屏收回。"
                }
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                setPadding(0, 0, 0, dp(ctx, 14))
            })
            if (!exhausted) {
                val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
                row.addView(
                    buildPorcelainBtn(ctx, "放行 3 分钟", PorcelainTokens.INK_PRIMARY, "#FFFFFF") {
                        EntertainmentFreezeController.grantTimedPassForApp(app, targetPkg, appLabel, 3, "utility", "刚需3m")
                        dismissModalInternal()
                        showOrUpdateCapsule(app)
                    },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(ctx, 8) },
                )
                row.addView(
                    buildPorcelainBtn(ctx, "放行 5 分钟", "#FFFFFF", PorcelainTokens.INK_PRIMARY) {
                        EntertainmentFreezeController.grantTimedPassForApp(app, targetPkg, appLabel, 5, "utility", "刚需5m")
                        dismissModalInternal()
                        showOrUpdateCapsule(app)
                    },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
                )
                card.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 8) })
            }
            card.addView(
                buildPorcelainBtn(ctx, "先不用，回桌面干正事", "#F4F5F8", PorcelainTokens.INK_SECONDARY) {
                    dismissModalInternal()
                    goHome(app)
                },
            )
        }
    }

    fun showHardInterceptOverlay(
        context: Context,
        blockedPkg: String,
        appLabel: String,
        reason: String,
        forceSilentFlipSec: Int = 0,
    ) {
        val app = context.applicationContext ?: context
        showHardBlockInternal(
            app = app,
            tag = "block:$blockedPkg",
            badge = if (forceSilentFlipSec > 0) "连续撞锁 · 3m 静默原地翻转" else "防线拦截",
            title = "「$appLabel」当前受控",
            detail = reason,
            pkgToPlay = blockedPkg,
            appLabel = appLabel,
            silentFlipSec = forceSilentFlipSec,
        )
    }

    fun forceTakeoverOnExpiry(context: Context, appLabel: String) {
        val app = context.applicationContext ?: context
        showHardBlockInternal(
            app = app,
            tag = "expiry:${System.currentTimeMillis() / 1000L}",
            badge = "定时放行已到点 · 强制收回",
            title = "「$appLabel」时限归零",
            detail = "双层防线已接管前台并自动恢复冻结。请回到 10m 切片或 Gemini 伴航。",
            pkgToPlay = "",
            appLabel = appLabel,
            silentFlipSec = 0,
        )
    }

    private fun showHardBlockInternal(
        app: Context,
        tag: String,
        badge: String,
        title: String,
        detail: String,
        pkgToPlay: String,
        appLabel: String,
        silentFlipSec: Int,
    ) {
        presentModal(app, tag = tag, stickyNoAutoDismiss = true) { ctx, card ->
            val topRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            topRow.addView(ClaudeTheme.makeCeramicIconWell(ctx, R.drawable.ic_v10_lock, Color.parseColor(PorcelainTokens.SIGNAL_VERMILION)))
            val headCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(ctx, 10), 0, 0, 0)
            }
            headCol.addView(TextView(ctx).apply {
                text = badge
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor(PorcelainTokens.SIGNAL_VERMILION))
            })
            headCol.addView(TextView(ctx).apply {
                text = title
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18.5f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor(PorcelainTokens.INK_PRIMARY))
            })
            topRow.addView(headCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            card.addView(topRow)

            card.addView(TextView(ctx).apply {
                text = detail
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                setPadding(0, dp(ctx, 8), 0, dp(ctx, 12))
            })

            var flipUnlocked = silentFlipSec <= 0
            val returnBtn = buildPorcelainBtn(
                ctx,
                if (silentFlipSec > 0) "冷静计时中 · 暂不可跳过" else "返回桌面 / 恢复冷静",
                "#F4F5F8",
                PorcelainTokens.INK_SECONDARY,
            ) {
                if (flipUnlocked) {
                    dismissModalInternal()
                    goHome(app)
                } else {
                    Toast.makeText(app, "冷静窗口内不提供直接跳过，请等待归零", Toast.LENGTH_SHORT).show()
                }
            }

            if (silentFlipSec > 0) {
                val untilMs = YumaoPrefs.silentFlipUntilWallMs(app).let { stored ->
                    if (stored > System.currentTimeMillis()) stored else (System.currentTimeMillis() + silentFlipSec * 1000L).also {
                        YumaoPrefs.setSilentFlipUntilWallMs(app, it)
                    }
                }
                val timerBox = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(ctx, 14).toFloat()
                        setColor(Color.parseColor("#FDF1EC"))
                        setStroke(dp(ctx, 1), Color.argb(46, 214, 90, 56))
                    }
                }
                val timerTv = TextView(ctx).apply {
                    text = "%02d:%02d".format(silentFlipSec / 60, silentFlipSec % 60)
                    gravity = Gravity.CENTER
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    setTextColor(Color.parseColor(PorcelainTokens.SIGNAL_VERMILION))
                }
                val timerSub = TextView(ctx).apply {
                    text = "连续撞锁触发冷静倒计时 · 归零后自动解除拦截"
                    gravity = Gravity.CENTER
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                    setPadding(0, dp(ctx, 2), 0, dp(ctx, 8))
                }
                val flipProgress = ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
                    max = silentFlipSec.coerceAtLeast(1)
                    progress = silentFlipSec
                }
                timerBox.addView(timerTv)
                timerBox.addView(timerSub)
                timerBox.addView(flipProgress, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(ctx, 6)))
                card.addView(timerBox, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 12) })

                val ticker = object : Runnable {
                    override fun run() {
                        if (modalView == null) return
                        val rem = ((untilMs - System.currentTimeMillis() + 999L) / 1000L).toInt().coerceAtLeast(0)
                        timerTv.text = "%02d:%02d".format(rem / 60, rem % 60)
                        flipProgress.progress = rem.coerceAtMost(flipProgress.max)
                        if (rem <= 0) {
                            flipUnlocked = true
                            YumaoPrefs.setSilentFlipUntilWallMs(app, 0L)
                            YumaoPrefs.resetConsecutiveLockHits(app)
                            timerSub.text = "冷静期已结束 · 可安全退出"
                            timerTv.setTextColor(Color.parseColor(PorcelainTokens.SIGNAL_SAGE))
                            returnBtn.text = "3 分钟冷静已完成 · 立即退出"
                            returnBtn.setTextColor(Color.WHITE)
                            (returnBtn.background as? GradientDrawable)?.setColor(Color.parseColor(PorcelainTokens.INK_PRIMARY))
                            Toast.makeText(app, "3 分钟冷静已完成，已解除拦截", Toast.LENGTH_SHORT).show()
                        } else {
                            main.postDelayed(this, 1000L)
                        }
                    }
                }
                activeModalTicker = ticker
                main.post(ticker)
            } else {
                card.addView(
                    buildPorcelainBtn(ctx, "去做 1 段极简硬验收 / 抽奖励卡", PorcelainTokens.INK_PRIMARY, "#FFFFFF") {
                        dismissModalInternal()
                        runCatching {
                            app.startActivity(Intent(app, VerificationSubmitActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
                        }
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 8) },
                )
                val bankBal = YumaoPrefs.breakBankBalanceMin(app)
                if (pkgToPlay.isNotBlank() && pkgToPlay in YumaoPrefs.blacklistPackages(app) && bankBal >= BreakBankPolicy.MIN_WITHDRAW_MIN) {
                    val spend = minOf(10, bankBal)
                    card.addView(
                        buildPorcelainBtn(ctx, "支取 ${spend}m 存款单用「$appLabel」(余 ${bankBal}m)", "#FFFFFF", PorcelainTokens.INK_PRIMARY) {
                            YumaoPrefs.addBreakBankMinutes(app, -spend)
                            YumaoPrefs.resetConsecutiveLockHits(app)
                            EntertainmentFreezeController.grantTimedPassForApp(app, pkgToPlay, appLabel, spend, "entertainment", "存款放风")
                            dismissModalInternal()
                            showOrUpdateCapsule(app)
                        },
                        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 8) },
                    )
                }
            }

            card.addView(
                returnBtn,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 10) },
            )

            // High-friction 15-second live progress-bar emergency audit escape
            val escapeWrap = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                background = GradientDrawable().apply {
                    cornerRadius = dp(ctx, 12).toFloat()
                    setColor(Color.parseColor("#F4F5F8"))
                }
            }
            val escapeTv = TextView(ctx).apply {
                text = "按住此条 15 秒记录审计账本并暂放（本月已用 ${YumaoPrefs.emergency15sEscapeCountMonth(app)} 次）"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_MUTED))
                gravity = Gravity.CENTER
            }
            val holdBar = ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 150
                progress = 0
                visibility = View.GONE
            }
            escapeWrap.addView(escapeTv)
            escapeWrap.addView(holdBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(ctx, 5)).apply { topMargin = dp(ctx, 5) })

            val holdRunnable = object : Runnable {
                override fun run() {
                    if (escapeHoldStartMs <= 0L || modalView == null) return
                    val elapsedMs = System.currentTimeMillis() - escapeHoldStartMs
                    val steps = (elapsedMs / 100L).toInt().coerceIn(0, 150)
                    holdBar.progress = steps
                    val remSec = ((15_000L - elapsedMs + 999L) / 1000L).coerceAtLeast(0)
                    escapeTv.text = if (remSec > 0) "正在按住应急审计 · 还剩 ${remSec}s…" else "已达 15 秒，正在写入不可删减审计…"
                    if (elapsedMs >= 15_000L) {
                        escapeHoldStartMs = 0L
                        escapeWrap.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        val cnt = YumaoPrefs.incrementEmergency15sEscapeCountMonth(app)
                        YumaoPrefs.resetConsecutiveLockHits(app)
                        YumaoPrefs.setSilentFlipUntilWallMs(app, 0L)
                        YumaoPrefs.activateTodayEmergencyExempt(app, 10)
                        YumaoDb.get(app).insertLifeLedgerEntry(
                            LedgerEntryType.FRAGMENT,
                            LedgerCategory.REVIEW,
                            "15s 应急强退审计（本月第 $cnt 次）",
                            doneSlot = "触发于 $appLabel",
                        )
                        LifeLedgerExporter.autoExportTodayAsync(app)
                        dismissModalInternal()
                        Toast.makeText(app, "已记录不可删减审计（本月第 $cnt 次），放行 10 分钟", Toast.LENGTH_LONG).show()
                    } else {
                        main.postDelayed(this, 100L)
                    }
                }
            }
            activeHoldTicker = holdRunnable

            escapeWrap.setOnTouchListener { _, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        escapeHoldStartMs = System.currentTimeMillis()
                        holdBar.visibility = View.VISIBLE
                        holdBar.progress = 0
                        main.removeCallbacks(holdRunnable)
                        main.post(holdRunnable)
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        main.removeCallbacks(holdRunnable)
                        if (escapeHoldStartMs > 0L) {
                            val heldSec = ((System.currentTimeMillis() - escapeHoldStartMs) / 1000L).toInt()
                            escapeHoldStartMs = 0L
                            holdBar.progress = 0
                            holdBar.visibility = View.GONE
                            escapeTv.text = "按住此条 15 秒记录审计账本并暂放（刚才仅按住 ${heldSec}s）"
                        }
                        true
                    }
                    else -> false
                }
            }
            card.addView(escapeWrap)
        }
    }

    fun showRewardWheelOverlay(context: Context, forceKind: RewardModalKind? = null) {
        val app = context.applicationContext ?: context
        val db = YumaoDb.get(app)
        val openSlices = db.listPlanSlices().count { it.status == "open" }
        val openQs = db.listOpenProactiveQuestions(3)
        val lastVer = db.lastVerificationWallMs()
        val minsSinceVer = if (lastVer > 0L) ((System.currentTimeMillis() - lastVer) / 60_000L).toInt() else 99
        val kind = forceKind ?: RewardWheelAndSlices.pickNextRewardModal(
            RewardWheelContext(
                openSliceCount = openSlices,
                openProactiveQuestionsCount = openQs.size,
                minutesSinceLastVerify = minsSinceVer,
                minutesSinceLastGemini = 45,
                rollSeed = (System.currentTimeMillis() / 1000L).toInt(),
            ),
        )
        showContextualRewardModal(app, kind)
    }

    /**
     * Unified Contextual Reward Modal (called by both Reward Wheel & ProactivePushRouter so pushes carry exact context).
     */
    fun showContextualRewardModal(
        context: Context,
        kind: RewardModalKind,
        badgeOverride: String = "",
        titleOverride: String = "",
        bodyOverride: String = "",
        promptOverride: String = "",
    ) {
        val app = context.applicationContext ?: context
        val db = YumaoDb.get(app)
        val openQs = db.listOpenProactiveQuestions(3)
        val tagKey = if (titleOverride.isNotBlank()) "push_${titleOverride.hashCode()}" else "reward_${kind.code}"

        presentModal(app, tag = tagKey, stickyNoAutoDismiss = true, focusableInput = true) { ctx, card ->
            val topRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            topRow.addView(ClaudeTheme.makeCeramicIconWell(ctx, R.drawable.ic_v10_fragment, Color.parseColor(PorcelainTokens.SIGNAL_SAGE)))
            val headCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(ctx, 10), 0, 0, 0)
            }
            headCol.addView(TextView(ctx).apply {
                text = badgeOverride.ifBlank { "主动激励轮盘 · 奖励 +${kind.rewardMin}m 存款" }
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor(PorcelainTokens.SIGNAL_SAGE))
            })
            headCol.addView(TextView(ctx).apply {
                text = titleOverride.ifBlank { kind.title }
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17.5f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor(PorcelainTokens.INK_PRIMARY))
            })
            topRow.addView(headCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            card.addView(topRow)

            card.addView(TextView(ctx).apply {
                text = bodyOverride.ifBlank { kind.subtitle }
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                setPadding(0, dp(ctx, 8), 0, dp(ctx, 10))
            })

            val promptText = promptOverride.ifBlank {
                if (kind == RewardModalKind.PROACTIVE_QA && openQs.isNotEmpty()) {
                    "追问：${openQs.first().questionText}"
                } else {
                    HardVerificationEngine.pickPromptQuestion((System.currentTimeMillis() / 1000L).toInt(), openQs.map { it.questionText })
                }
            }
            card.addView(TextView(ctx).apply {
                text = promptText
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor(PorcelainTokens.TINTED_INK))
                setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                background = GradientDrawable().apply {
                    cornerRadius = dp(ctx, 12).toFloat()
                    setColor(Color.parseColor("#EEF3FC"))
                }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 10) })

            val et = EditText(ctx).apply {
                hint = when (kind) {
                    RewardModalKind.PLAN_SLICE_EDIT -> "例：整理妈妈社保材料核对 10 分钟"
                    RewardModalKind.INFO_RADAR_CAPTURE -> "例：已查明社保局周三下午可办，电话 12333"
                    RewardModalKind.ONE_BOX_VERIFY -> "写一段刚才 10 分钟推进了什么（≥10字）"
                    RewardModalKind.PROACTIVE_QA -> "1 句话直接回答上面的问题"
                    RewardModalKind.FORCE_GEMINI_HANDOFF -> "带去问 Gemini 的一句卡点描述（可留空直跳）"
                }
                setTextColor(Color.parseColor(PorcelainTokens.INK_PRIMARY))
                setHintTextColor(Color.parseColor(PorcelainTokens.INK_MUTED))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                minLines = 2
                background = GradientDrawable().apply {
                    cornerRadius = dp(ctx, 12).toFloat()
                    setColor(Color.parseColor("#F4F5F8"))
                    setStroke(dp(ctx, 1), Color.argb(30, 24, 28, 38))
                }
                setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
            }
            card.addView(et, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 12) })

            card.addView(
                buildPorcelainBtn(ctx, "确认提交并领取 +${kind.rewardMin}m 存款", PorcelainTokens.INK_PRIMARY, "#FFFFFF") {
                    val txt = et.text.toString().trim()
                    if (kind == RewardModalKind.FORCE_GEMINI_HANDOFF) {
                        if (txt.isNotEmpty()) {
                            db.insertLifeLedgerEntry(LedgerEntryType.FRAGMENT, LedgerCategory.THOUGHT, txt.take(40), doneSlot = txt)
                        }
                        YumaoPrefs.addBreakBankMinutes(app, kind.rewardMin)
                        YumaoPrefs.armConnectingProtectWindow(app, 25)
                        dismissModalInternal()
                        GeminiLiveProbe.launchGeminiApp(app, copyBriefFirst = true)
                        return@buildPorcelainBtn
                    }
                    if (txt.length < 4) {
                        Toast.makeText(app, "至少写 4 个真实字再领奖", Toast.LENGTH_SHORT).show()
                        return@buildPorcelainBtn
                    }
                    when (kind) {
                        RewardModalKind.PLAN_SLICE_EDIT -> {
                            db.upsertPlanSlice(
                                PlanSliceRow(
                                    id = "sl_rw_${System.currentTimeMillis().toString(36)}",
                                    day = YumaoDb.todayKey(),
                                    title = txt.take(40),
                                    durationMin = 10,
                                ),
                            )
                            db.insertLifeLedgerEntry(LedgerEntryType.FRAGMENT, LedgerCategory.STUDY, "新增切片：${txt.take(30)}", doneSlot = txt)
                        }
                        RewardModalKind.INFO_RADAR_CAPTURE -> {
                            db.addRealWorldTask(txt)
                            db.insertLifeLedgerEntry(LedgerEntryType.REAL_TASK, LedgerCategory.REAL_LIFE, txt.take(36), doneSlot = txt)
                        }
                        RewardModalKind.PROACTIVE_QA -> {
                            if (openQs.isNotEmpty()) {
                                db.answerProactiveQuestion(openQs.first().id, txt, openQs.first().questionText)
                            } else {
                                db.insertLifeLedgerEntry(LedgerEntryType.QUESTION_ANSWER, LedgerCategory.REVIEW, promptText.take(36), doneSlot = txt)
                            }
                        }
                        RewardModalKind.ONE_BOX_VERIFY -> {
                            val check = HardVerificationEngine.validateOneBox(
                                OneBoxVerificationInput(
                                    bodyText = txt,
                                    lastVerifyWallMs = db.lastVerificationWallMs(),
                                    consecutiveTextOnlyCount = YumaoPrefs.consecutiveTextOnlyVerifyCount(app),
                                ),
                            )
                            if (!check.passed) {
                                Toast.makeText(app, check.reason, Toast.LENGTH_LONG).show()
                                return@buildPorcelainBtn
                            }
                            YumaoPrefs.recordVerificationVisualType(app, hasScreenshot = false)
                            db.insertLifeLedgerEntry(LedgerEntryType.VERIFY_10M, LedgerCategory.STUDY, txt.take(38), doneSlot = txt, durationMin = 10)
                            db.recordVerificationUnit("am", txt, unitMinutes = 10, bankAwardMin = kind.rewardMin)
                            db.incrementStarNodeOnVerification()
                        }
                        else -> {}
                    }
                    val bal = YumaoPrefs.addBreakBankMinutes(app, kind.rewardMin)
                    LifeLedgerExporter.autoExportTodayAsync(app)
                    dismissModalInternal()
                    showOrUpdateCapsule(app)
                    Toast.makeText(app, "已入账 +${kind.rewardMin}m（存款余 ${bal}m）", Toast.LENGTH_SHORT).show()
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 8) },
            )
            card.addView(
                buildPorcelainBtn(ctx, "先跳过这张卡片", "#F4F5F8", PorcelainTokens.INK_SECONDARY) {
                    dismissModalInternal()
                },
            )
            et.requestFocus()
        }
    }

    fun showProactivePromptOverlay(context: Context, title: String, body: String, actionLabel: String = "立即处理") {
        val app = context.applicationContext ?: context
        if (title.contains("配额") || title.contains("Live")) {
            showContextualRewardModal(app, RewardModalKind.FORCE_GEMINI_HANDOFF, titleOverride = title, bodyOverride = body)
        } else {
            showRewardWheelOverlay(app)
        }
    }

    private fun goHome(app: Context) {
        runCatching {
            app.startActivity(Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }
    }
}
