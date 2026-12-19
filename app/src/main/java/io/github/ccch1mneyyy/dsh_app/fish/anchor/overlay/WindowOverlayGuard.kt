package io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay

import android.animation.ValueAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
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
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.R
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppTierGuardEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BreakBankPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeTaintEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CompanionMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ContextRouterKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayLifecycleEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DeskAnchorConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EmergencyPolicyAndReports
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EmergencyQuotaKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiBridgeParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiDispatchOrder
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GuidedVisionButtonState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HardVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerCategory
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerEntryType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LegalNegotiationOp
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCompanionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveFrameworkState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MicroReportKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MissionTunnelDecision
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NegotiationRequest
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OneBoxVerificationInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanSliceRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PorcelainTokens
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveEscalatorEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RelayQueueAndNegotiator
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardModalKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardWheelAndSlices
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardWheelContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ScoutingPulseEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WorkProfile
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorLiveNotifListener
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorLiveSignalSensor
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.EntertainmentFreezeController
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GeminiLiveProbe
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LifeLedgerExporter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoApiAgent
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.ClaudeTheme
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusLockActivity
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.MainActivity
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.NoPasteEditText
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.QuizGateActivity
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.VerificationSubmitActivity

/**
 * V12 Hardened Dual-Channel Physical Porcelain Overlay Engine:
 * - Channel 1 (`GuardLockChannel`): Intercepts, Utility Gates, Unclassified Triage, Live Pullback.
 *   Focusable Back-key hardened; NEVER dismissed by transient SystemUI/IME events.
 * - Channel 2 (`UserModalChannel`): Harvest Confirm, Next-Step Relay, 6-Phase Lifecycle Modals,
 *   Emergency Receipt, Structured Micro-Reports, Reward Wheel. NEVER dismissed by A11y ALLOW!
 * - Magnetic Liquid-Glass Edge Capsule displaying 12-char Focus Anchor & LiveFrameworkState.
 */
object WindowOverlayGuard {
    private val main = Handler(Looper.getMainLooper())

    // Edge Capsule state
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

    // Channel 1: GuardLockChannel
    private var guardWm: WindowManager? = null
    @Volatile private var guardLockView: View? = null
    private var activeGuardTag: String = ""
    @Volatile private var guardStickyNoAutoDismiss: Boolean = false
    @Volatile private var guardHoldStartMs: Long = 0L
    @Volatile private var lastGuardLockPresentedAtMs: Long = 0L
    private var activeGuardTicker: Runnable? = null
    private var activeHoldTicker: Runnable? = null

    // Channel 2: UserModalChannel (isolated from A11y ALLOW!)
    private var userWm: WindowManager? = null
    @Volatile private var userModalView: View? = null
    private var activeUserTag: String = ""

    fun isGuardLockShowing(): Boolean = guardLockView != null
    fun isWithinGuardDwellWindow(nowMs: Long = System.currentTimeMillis(), dwellMs: Long = 3_200L): Boolean =
        guardLockView != null && (nowMs - lastGuardLockPresentedAtMs) < dwellMs
    fun isGuardLockSticky(): Boolean = guardLockView != null && guardStickyNoAutoDismiss
    fun isStickyGuardActive(): Boolean = isGuardLockSticky()
    fun isInterceptShowing(): Boolean = guardLockView != null || userModalView != null
    fun isNonAutoDismissOverlay(): Boolean = isGuardLockSticky() || userModalView != null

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

    // ==================== 1. Magnetic Edge Capsule (with 12-char Focus Anchor) ====================

    fun showOrUpdateCapsule(context: Context) {
        val app = context.applicationContext ?: context
        main.post {
            val frontPkg = AnchorA11yService.latestFrontPackage
            val inOwnTransitionGrace = System.currentTimeMillis() < AnchorA11yService.ownAppTransitionGraceUntilMs
            if (!YumaoPrefs.floatingCapsuleEnabled(app) ||
                AnchorA11yService.ownUiResumed ||
                AnchorA11yService.sanctuaryResumed ||
                AnchorA11yService.verificationOrQuizShowing ||
                io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.LiveEnforcerGateActivity.isShowing ||
                inOwnTransitionGrace ||
                ProtectedAppPolicy.isCameraQrOrPermissionPackage(frontPkg) ||
                AnchorLiveSignalSensor.isCameraOrQrProtectedSession(frontPkg, blacklistPackages = YumaoPrefs.blacklistPackages(app))
            ) {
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
        val keepScreenBit = lp.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        val base = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            keepScreenBit
        lp.flags = if (focusable) base else (base or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        runCatching { capsuleWm?.updateViewLayout(v, lp) }
    }

    private fun updateCapsuleKeepScreenOn(shouldKeepOn: Boolean) {
        val v = capsuleView ?: return
        val lp = capsuleLp ?: return
        val had = (lp.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0
        if (had == shouldKeepOn) return
        lp.flags = if (shouldKeepOn) {
            lp.flags or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        } else {
            lp.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON.inv()
        }
        runCatching { capsuleWm?.updateViewLayout(v, lp) }
    }

    private fun snapCapsuleToEdge(ctx: Context, root: LinearLayout, wm: WindowManager, lp: WindowManager.LayoutParams, animate: Boolean) {
        val screenW = ctx.resources.displayMetrics.widthPixels
        val edgePad = dp(ctx, 8)
        val w = root.width.takeIf { it > 0 } ?: dp(ctx, 128)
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
            x = (screenW - dp(ctx, 132) - edgePad).coerceAtLeast(edgePad)
            y = capsuleY
        }
        capsuleLp = lp

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            gravity = if (capsuleOnRight) Gravity.END else Gravity.START
        }

        val pill = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(ctx, 12), dp(ctx, 8), dp(ctx, 12), dp(ctx, 8))
            background = ClaudeTheme.porcelainPhysicalDrawable(ctx, tintedMist = false, cornerDp = 999)
            elevation = dp(ctx, 5).toFloat()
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
            clipChildren = false
            clipToPadding = false
            val p = dp(ctx, 14)
            setPadding(p, p, p, p)
            background = ClaudeTheme.porcelainPhysicalDrawable(ctx, tintedMist = false, cornerDp = 24)
            elevation = dp(ctx, 10).toFloat()
        }
        capsuleDrawerCol = drawer
        capsuleSubCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        root.addView(drawer, LinearLayout.LayoutParams(dp(ctx, 306), LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(ctx, 6) })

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
        val liveState = AnchorA11yService.latestLiveFrameworkState
        val passUntil = YumaoPrefs.tempUnfreezeUntilWallMs(app)
        val microEnd = YumaoPrefs.microBlockEndWallMs(app)
        val anchor12 = YumaoPrefs.pinnedFocusAnchor12(app)
        updateCapsuleKeepScreenOn(AnchorA11yService.latestLiveOnline && microEnd > now)

        val inGeminiTextOnly = AnchorA11yService.latestGeminiInTextOnlyMode && !AnchorA11yService.latestLiveOnline
        val textGraceUntil = YumaoPrefs.textBriefGraceUntilWallMs(app)
        val draftBatonCapsule = if (inGeminiTextOnly) {
            LiveCompanionEngine.evaluateDraftToLiveBaton(
                liveOnline = false,
                continuousTextStreakSec = YumaoPrefs.continuousGeminiTextStreakSec(app),
                enabled = YumaoPrefs.geminiTextQuotaGuardEnabled(app),
            )
        } else null
        val textGraceRemSec = if (inGeminiTextOnly && textGraceUntil > now) {
            ((textGraceUntil - now + 999L) / 1000L).toInt().coerceAtLeast(1)
        } else 0
        val effectiveTextRemSec = when {
            !inGeminiTextOnly -> -1
            textGraceRemSec > 0 -> textGraceRemSec
            draftBatonCapsule != null -> draftBatonCapsule.remainingDraftSec
            else -> -1
        }
        val textCountdownUrgent = effectiveTextRemSec in 0..30

        val strictVisionMissing = AnchorA11yService.latestLiveOnline &&
            YumaoPrefs.strictVisionCameraEnabled(app) &&
            !AnchorA11yService.latestCameraOrScreenActive &&
            AnchorA11yService.strictVisionCameraOfflineSec >= 8
        val dotHex = when {
            textCountdownUrgent -> PorcelainTokens.SIGNAL_VERMILION
            strictVisionMissing -> "#C87A14"
            liveState == LiveFrameworkState.LIVE_ONLINE -> PorcelainTokens.SIGNAL_SAGE
            liveState == LiveFrameworkState.MEDIA_MUTUAL_YIELD || liveState == LiveFrameworkState.YIELD_COOLDOWN -> "#0D7D8C"
            liveState == LiveFrameworkState.TEXT_BRAIN_ACTIVE -> PorcelainTokens.ACCENT_SAPPHIRE
            liveState == LiveFrameworkState.NIGHT_OR_BUFFER_STANDBY -> PorcelainTokens.INK_MUTED
            else -> PorcelainTokens.SIGNAL_VERMILION
        }
        (dotView.background as? GradientDrawable)?.setColor(Color.parseColor(dotHex))

        val extraTimer = when {
            passUntil > now -> {
                val remSec = ((passUntil - now) / 1000L).toInt().coerceAtLeast(1)
                if (YumaoPrefs.activePassType(app) == ScoutingPulseEngine.PASS_TYPE_SCOUTING) {
                    " 🔍${remSec}s"
                } else {
                    " 放${remSec}s"
                }
            }
            microEnd > now -> " 专${((microEnd - now) / 60_000L + 1)}m"
            inGeminiTextOnly && effectiveTextRemSec >= 0 -> {
                val mm = effectiveTextRemSec / 60
                val ss = effectiveTextRemSec % 60
                val clock = "%02d:%02d".format(mm, ss)
                when {
                    effectiveTextRemSec <= 30 -> " ⚠${effectiveTextRemSec}s转Live"
                    textGraceRemSec > 0 -> " 等回$clock"
                    else -> " 文转L$clock"
                }
            }
            AnchorA11yService.latestLiveOnline -> {
                val hb = YumaoPrefs.lastLiveHeartbeatWallMs(app)
                val rem90 = if (hb > 0L) (90 - ((now - hb) / 1000L).toInt()).coerceIn(0, 90) else 90
                val muteSuffix = if (io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorLiveNotifListener.liveMuted) " 🔇静音" else ""
                val camSuffix = if (strictVisionMissing) " 📷断${AnchorA11yService.strictVisionCameraOfflineSec}s" else ""
                " L${rem90}s$muteSuffix$camSuffix"
            }
            io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorLiveNotifListener.pausedResumeAvailable -> " ⏸点续"
            else -> ""
        }
        val baseLabel = if (inGeminiTextOnly && effectiveTextRemSec >= 0) {
            anchor12.take(6).ifBlank { "备稿中" }
        } else {
            anchor12.take(10).ifBlank { compMode.label.take(4) }
        }
        labelTv.text = "$baseLabel$extraTimer"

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
        val hCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        hCol.addView(TextView(ctx).apply {
            text = anchor12.ifBlank { "尚未钉入12字焦点" }
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor(PorcelainTokens.INK_PRIMARY))
        })
        hCol.addView(TextView(ctx).apply {
            text = "${liveState.label} · ${AnchorA11yService.latestLiveYieldReason.take(18)}"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTextColor(Color.parseColor(dotHex))
        })
        hRow.addView(hCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        hRow.addView(
            TextView(ctx).apply {
                text = "收起"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor(PorcelainTokens.INK_MUTED))
                setPadding(dp(ctx, 9), dp(ctx, 4), dp(ctx, 9), dp(ctx, 4))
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

        fun collapseDrawer() {
            capsuleExpanded = false
            capsuleSubCol?.removeAllViews()
            setCapsuleFocusable(false)
            refreshCapsuleUi(app)
        }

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

        val sprintBanner = buildPorcelainBtn(
            ctx,
            "⚡ 极简快通 · 连刷 6 题秒核销（0卡顿）",
            PorcelainTokens.ACCENT_SAPPHIRE,
            "#FFFFFF",
        ) {
            collapseDrawer()
            io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.QuizGateActivity.launchVerifySprint(
                app,
                targetCount = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QuizSprintVerificationEngine.DEFAULT_VERIFY_TARGET,
                anchorTitle = anchor12,
            )
        }
        drawer.addView(
            sprintBanner,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(ctx, 8)
            },
        )

        val gvBadge = when {
            AnchorLiveNotifListener.notifScreenShareActive -> "共享中"
            AnchorA11yService.guidedVisionButtonState == GuidedVisionButtonState.ACTIVE_ON -> "Live开"
            AnchorA11yService.guidedVisionButtonState == GuidedVisionButtonState.READY_OFF -> "目前关"
            else -> "随行"
        }
        val canDirectScreenShare = AnchorLiveNotifListener.liveNotificationActive &&
            !AnchorLiveNotifListener.notifScreenShareActive &&
            AnchorLiveNotifListener.hasScreenShareAction()
        val row1 = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        row1.addView(
            if (canDirectScreenShare) {
                makeTile(R.drawable.ic_v10_screen, PorcelainTokens.SIGNAL_SAGE, "一键共享屏幕", "直触", "#EFF8F3") {
                    collapseDrawer()
                    val (_, msg) = AnchorA11yService.triggerScreenShareNow(app)
                    Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
                }
            } else {
                makeTile(R.drawable.ic_v10_live, PorcelainTokens.SIGNAL_SAGE, "直启随行Live", gvBadge, "#EFF8F3") {
                    collapseDrawer()
                    val (_, msg) = AnchorA11yService.triggerGuidedVisionShortcut(app)
                    Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(ctx, 6) },
        )
        row1.addView(
            makeTile(R.drawable.ic_v10_radar, PorcelainTokens.ACCENT_SAPPHIRE, "交图直投 Gemini", "SEND", "#EEF3FC") {
                collapseDrawer()
                val (_, msg) = GeminiLiveProbe.dispatchToGeminiViaRouter(
                    app,
                    ContextRouterKind.VERIFY_15M,
                    attachLatestScreenshot = true,
                    extraNote = "悬浮胶囊直投现场验收",
                )
                Toast.makeText(app, msg, Toast.LENGTH_LONG).show()
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        drawer.addView(row1, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 6) })

        val row2 = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        row2.addView(
            makeTile(R.drawable.ic_v10_verify, "#0D7D8C", "收割 Gemini 决定", "自动抓") {
                collapseDrawer()
                val order = AnchorA11yService.harvestNow(app) ?: run {
                    val clip = runCatching {
                        (app.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)
                            ?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(app)?.toString().orEmpty()
                    }.getOrDefault("")
                    GeminiBridgeParser.parseDispatchOrder(clip)
                }
                if (order != null) {
                    showHarvestConfirmOverlay(app, order)
                } else {
                    Toast.makeText(app, "暂未抓取到新的【语锚调度】，请确保 Gemini 已输出或复制到剪贴板", Toast.LENGTH_SHORT).show()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(ctx, 6) },
        )
        row2.addView(
            makeTile(R.drawable.ic_v10_now, PorcelainTokens.INK_PRIMARY, "下一棒/接力", "0秒接") {
                collapseDrawer()
                showNextStepRelayOverlay(app, completedLabel = anchor12.ifBlank { "此刻切换" }, rewardMin = 0)
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        drawer.addView(row2, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 6) })

        val row3 = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        row3.addView(
            makeTile(R.drawable.ic_v10_fragment, PorcelainTokens.SIGNAL_VERMILION, "4类微报/刷题", "+3~5m") {
                collapseDrawer()
                showMicroReportHubOverlay(app)
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(ctx, 6) },
        )
        row3.addView(
            makeTile(R.drawable.ic_v10_plus, PorcelainTokens.SIGNAL_SAGE, "丢碎碎念", "+1m币", "#EFF8F3") {
                showInlineFragmentEditor(app)
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        drawer.addView(row3, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 6) })

        val usedWaitExt = YumaoPrefs.replyWaitExtUsedInRound(app)
        val rowLiveSafe = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        rowLiveSafe.addView(
            makeTile(
                R.drawable.ic_v10_now,
                "#C96442",
                "等长回复 +2m",
                if (usedWaitExt < LiveCompanionEngine.MAX_REPLY_WAIT_EXT_PER_ROUND) "防打断·限1次" else "本轮已用",
                "#FDF6F2",
            ) {
                val (allowed, addSec) = LiveCompanionEngine.evaluateReplyWaitExtension(YumaoPrefs.replyWaitExtUsedInRound(app))
                collapseDrawer()
                if (allowed) {
                    YumaoPrefs.incrementReplyWaitExtUsedInRound(app)
                    YumaoPrefs.armTextBriefGraceWindow(app, addSec)
                    refreshCapsuleUi(app)
                    Toast.makeText(app, "已续保 +2 分钟（防打断 Gemini 生成，本轮限用 1 次）", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(app, "本轮等待长回复次数已用完，请切入 Gemini Live", Toast.LENGTH_LONG).show()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(ctx, 6) },
        )
        rowLiveSafe.addView(
            makeTile(R.drawable.ic_v10_live, PorcelainTokens.SIGNAL_SAGE, "复制六牌口令进Live", "15s乒乓", "#EFF8F3") {
                collapseDrawer()
                runCatching {
                    (app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                        ?.setPrimaryClip(ClipData.newPlainText("语锚六牌乒乓口令", LiveCompanionEngine.LIVE_SIX_CARD_PINGPONG_PROMPT))
                }
                YumaoPrefs.armConnectingProtectWindow(app, 25)
                val (_, msg) = AnchorA11yService.triggerGuidedVisionShortcut(app)
                Toast.makeText(app, "已复制六牌乒乓口令 · $msg", Toast.LENGTH_LONG).show()
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        drawer.addView(rowLiveSafe)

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
                setColor(Color.parseColor("#F5F6F8"))
                setStroke(dp(ctx, 1), Color.argb(30, 24, 28, 38))
            }
            setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
        }
        sub.addView(et, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 6) })
        sub.addView(
            TextView(ctx).apply {
                text = "写入档案并同步 Obsidian"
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
                        val now = System.currentTimeMillis()
                        val day = YumaoDb.todayKey(now)
                        db.saveMemory("fragment", txt.take(32), txt)
                        db.insertLifeLedgerEntry(LedgerEntryType.FRAGMENT, pickedCat, txt.take(40), doneSlot = txt, nowWallMs = now)
                        val dec = RelayQueueAndNegotiator.evaluateFragmentReward(
                            rawText = txt,
                            todayFragmentRewardMin = YumaoPrefs.todayFragmentRewardMin(app, day),
                            lastFragmentRewardWallMs = YumaoPrefs.lastFragmentRewardWallMs(app),
                            nowWallMs = now,
                        )
                        if (dec.eligible) {
                            YumaoPrefs.addTodayFragmentRewardMin(app, day, dec.rewardMin, now)
                            YumaoPrefs.addTodayEarnedTokenMin(app, day, dec.rewardMin)
                            YumaoPrefs.addBreakBankMinutes(app, dec.rewardMin)
                        }
                        YumaoApiAgent.autoTagInboxFragmentAsync(app, txt) { tag ->
                            if (tag != null && tag.isRisk72h) {
                                db.addRealWorldTask(tag.summary, firstStepOverride = tag.firstStep.ifBlank { txt.take(30) })
                            }
                        }
                        LifeLedgerExporter.autoExportTodayAsync(app)
                        Toast.makeText(app, dec.reason, Toast.LENGTH_LONG).show()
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

    // ==================== 2. Dual-Channel Presenters (GuardLock vs UserModal) ====================

    private fun presentGuardLock(
        app: Context,
        tag: String,
        stickyNoAutoDismiss: Boolean = true,
        consumeBackKey: Boolean = true,
        focusableInput: Boolean = true,
        builder: (ctx: Context, card: LinearLayout) -> Unit,
    ) {
        main.post {
            if (AnchorLiveSignalSensor.isCameraOrQrProtectedSession(
                    AnchorA11yService.latestFrontPackage,
                    blacklistPackages = YumaoPrefs.blacklistPackages(app),
                )
            ) {
                dismissGuardLockInternal()
                return@post
            }
            if (guardLockView != null && activeGuardTag == tag) return@post
            dismissGuardLockInternal()
            val host = resolveHost(app) ?: return@post
            val wm = host.first.getSystemService(WindowManager::class.java) ?: return@post
            val ctx = host.first
            guardWm = wm
            activeGuardTag = tag
            guardStickyNoAutoDismiss = stickyNoAutoDismiss

            val baseFlags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                host.second,
                if (focusableInput || consumeBackKey) baseFlags else (baseFlags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE),
                PixelFormat.TRANSLUCENT,
            ).apply {
                @Suppress("DEPRECATION")
                softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                // V16.0.0 性能手术：已移除全屏窗口背景模糊渲染，彻底消除键盘弹出掉帧
            }

            val backdrop = object : FrameLayout(ctx) {
                override fun dispatchKeyEvent(event: KeyEvent?): Boolean {
                    if (consumeBackKey && event?.keyCode == KeyEvent.KEYCODE_BACK) {
                        return true
                    }
                    return super.dispatchKeyEvent(event)
                }
            }.apply {
                clipChildren = false
                clipToPadding = false
                setBackgroundColor(Color.argb(196, 20, 24, 34))
                setPadding(dp(ctx, 18), dp(ctx, if (focusableInput) 44 else 28), dp(ctx, 18), dp(ctx, 24))
                isFocusableInTouchMode = true
                alpha = 0f
            }

            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                clipChildren = false
                clipToPadding = false
                setPadding(dp(ctx, 20), dp(ctx, 20), dp(ctx, 20), dp(ctx, 20))
                background = ClaudeTheme.porcelainPhysicalDrawable(ctx, tintedMist = false, cornerDp = 26)
                elevation = dp(ctx, 12).toFloat()
                translationY = dp(ctx, 28).toFloat()
                scaleX = 0.96f
                scaleY = 0.96f
            }
            builder(ctx, card)

            val scroller = ScrollView(ctx).apply {
                isVerticalScrollBarEnabled = false
                clipChildren = false
                clipToPadding = false
                addView(card)
            }
            backdrop.addView(
                scroller,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    if (focusableInput) Gravity.TOP else Gravity.CENTER,
                ),
            )

            guardLockView = backdrop
            lastGuardLockPresentedAtMs = System.currentTimeMillis()
            runCatching {
                wm.addView(backdrop, lp)
                backdrop.requestFocus()
                backdrop.animate().alpha(1f).setDuration(220L).start()
                card.animate()
                    .translationY(0f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setInterpolator(android.view.animation.OvershootInterpolator(0.85f))
                    .setDuration(260L)
                    .start()
            }.onFailure {
                guardLockView = null
                guardWm = null
                activeGuardTag = ""
                guardStickyNoAutoDismiss = false
            }
        }
    }

    private fun presentUserModal(
        app: Context,
        tag: String,
        focusableInput: Boolean = true,
        builder: (ctx: Context, card: LinearLayout) -> Unit,
    ) {
        main.post {
            if (!AnchorA11yService.ownUiResumed &&
                AnchorLiveSignalSensor.isCameraOrQrProtectedSession(
                    AnchorA11yService.latestFrontPackage,
                    blacklistPackages = YumaoPrefs.blacklistPackages(app),
                )
            ) {
                return@post
            }
            if (userModalView != null && activeUserTag == tag) return@post
            dismissUserModalInternal()
            val host = resolveHost(app) ?: return@post
            val wm = host.first.getSystemService(WindowManager::class.java) ?: return@post
            val ctx = host.first
            userWm = wm
            activeUserTag = tag

            val baseFlags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                host.second,
                if (focusableInput) baseFlags else (baseFlags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE),
                PixelFormat.TRANSLUCENT,
            ).apply {
                @Suppress("DEPRECATION")
                softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                // V16.0.0 性能手术：已移除全屏窗口背景模糊渲染，保障输入法零掉帧弹出
            }

            val backdrop = FrameLayout(ctx).apply {
                clipChildren = false
                clipToPadding = false
                setBackgroundColor(Color.argb(176, 224, 228, 238))
                setPadding(dp(ctx, 18), dp(ctx, if (focusableInput) 44 else 28), dp(ctx, 18), dp(ctx, 24))
                alpha = 0f
            }
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                clipChildren = false
                clipToPadding = false
                setPadding(dp(ctx, 20), dp(ctx, 20), dp(ctx, 20), dp(ctx, 20))
                background = ClaudeTheme.porcelainPhysicalDrawable(ctx, tintedMist = false, cornerDp = 26)
                elevation = dp(ctx, 12).toFloat()
                translationY = dp(ctx, 28).toFloat()
                scaleX = 0.96f
                scaleY = 0.96f
            }
            builder(ctx, card)

            val scroller = ScrollView(ctx).apply {
                isVerticalScrollBarEnabled = false
                clipChildren = false
                clipToPadding = false
                addView(card)
            }
            backdrop.addView(
                scroller,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    if (focusableInput) Gravity.TOP else Gravity.CENTER,
                ),
            )

            userModalView = backdrop
            runCatching {
                wm.addView(backdrop, lp)
                backdrop.animate().alpha(1f).setDuration(220L).start()
                card.animate()
                    .translationY(0f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setInterpolator(android.view.animation.OvershootInterpolator(0.85f))
                    .setDuration(260L)
                    .start()
            }.onFailure {
                userModalView = null
                userWm = null
                activeUserTag = ""
            }
        }
    }

    /** Called strictly by AnchorA11yService ALLOW branch & MainActivity. NEVER touches UserModalChannel! */
    fun dismissGuardLockOverlays() {
        main.post { dismissGuardLockInternal() }
    }

    /** Backward-compatible alias that safely dismisses only the guard channel unless explicit user close. */
    fun dismissInterceptOverlays() {
        main.post { dismissGuardLockInternal() }
    }

    fun dismissUserModalOverlays() {
        main.post { dismissUserModalInternal() }
    }

    private fun dismissGuardLockInternal() {
        activeGuardTicker?.let { main.removeCallbacks(it) }
        activeGuardTicker = null
        activeHoldTicker?.let { main.removeCallbacks(it) }
        activeHoldTicker = null
        val v = guardLockView ?: return
        guardLockView = null
        activeGuardTag = ""
        guardStickyNoAutoDismiss = false
        runCatching { guardWm?.removeViewImmediate(v) }
        guardWm = null
    }

    private fun dismissUserModalInternal() {
        val v = userModalView ?: return
        userModalView = null
        activeUserTag = ""
        runCatching { userWm?.removeViewImmediate(v) }
        userWm = null
    }

    private fun buildPorcelainBtn(ctx: Context, text: String, fillHex: String, textHex: String, onTap: () -> Unit): TextView =
        TextView(ctx).apply {
            this.text = text
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = ClaudeTheme.thickTitleTypeface()
            setTextColor(Color.parseColor(textHex))
            setPadding(dp(ctx, 14), dp(ctx, 12), dp(ctx, 14), dp(ctx, 12))
            val fillInt = Color.parseColor(fillHex)
            background = ClaudeTheme.buttonBackground(
                ctx,
                fillInt,
                ClaudeTheme.rippleTintColor(false),
                strokeColor = Color.argb(28, 24, 28, 38),
                radiusDp = 14,
            )
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onTap()
            }
        }

    private fun makeHeaderBlock(ctx: Context, iconRes: Int, tintHex: String, badge: String, title: String): LinearLayout {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(ClaudeTheme.makeCeramicIconWell(ctx, iconRes, Color.parseColor(tintHex)))
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(ctx, 10), 0, 0, 0)
        }
        col.addView(TextView(ctx).apply {
            text = badge
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor(tintHex))
        })
        col.addView(TextView(ctx).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor(PorcelainTokens.INK_PRIMARY))
        })
        row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        return row
    }

    // ==================== 2.5 True 1-Function Physics Countdown Ring ====================

    private class CountdownRingView(
        context: Context,
        private val ringColorHex: String = PorcelainTokens.SIGNAL_VERMILION,
    ) : View(context) {
        private var fraction: Float = 1f
        private val trackPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            color = Color.parseColor("#E6EBF3")
        }
        private val arcPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeCap = android.graphics.Paint.Cap.ROUND
            color = Color.parseColor(ringColorHex)
        }
        private val arcRect = android.graphics.RectF()

        fun setFraction(f: Float) {
            fraction = f.coerceIn(0f, 1f)
            invalidate()
        }

        override fun onDraw(canvas: android.graphics.Canvas) {
            super.onDraw(canvas)
            val stroke = resources.displayMetrics.density * 5.5f
            trackPaint.strokeWidth = stroke
            arcPaint.strokeWidth = stroke
            val pad = stroke / 2f + 2f
            arcRect.set(pad, pad, width - pad, height - pad)
            canvas.drawOval(arcRect, trackPaint)
            if (fraction > 0f) {
                canvas.drawArc(arcRect, -90f, 360f * fraction, false, arcPaint)
            }
        }
    }

    // ==================== 3. Hardened GuardLockChannel Overlays ====================

    fun showProgressiveFrictionOverlay(
        context: Context,
        targetPkg: String,
        appLabel: String,
        spec: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FrictionGateSpec,
        isUtility: Boolean,
    ) {
        val app = context.applicationContext ?: context
        presentGuardLock(app, tag = "friction:$targetPkg:${spec.attemptNumber}", stickyNoAutoDismiss = true, consumeBackKey = true, focusableInput = true) { ctx, card ->
            card.addView(makeHeaderBlock(ctx, R.drawable.ic_v10_shield, PorcelainTokens.ACCENT_SAPPHIRE, "渐进多击阻尼 · 15m 内第 ${spec.attemptNumber} 次", spec.headline))

            val ringRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(ctx, 10), 0, dp(ctx, 8))
            }
            val ringView = CountdownRingView(ctx, PorcelainTokens.ACCENT_SAPPHIRE)
            ringRow.addView(ringView, LinearLayout.LayoutParams(dp(ctx, 44), dp(ctx, 44)).apply { marginEnd = dp(ctx, 12) })
            val promptTv = TextView(ctx).apply {
                text = spec.subline
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                setLineSpacing(0f, 1.3f)
            }
            ringRow.addView(promptTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            card.addView(ringRow)

            // Step Progress Dots
            val dotsRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(ctx, 4), 0, dp(ctx, 10))
            }
            val stepViews = ArrayList<View>()
            for (i in 0 until spec.requiredTaps) {
                val bar = View(ctx).apply {
                    background = GradientDrawable().apply {
                        cornerRadius = dp(ctx, 4).toFloat()
                        setColor(Color.parseColor("#E3E8F2"))
                    }
                }
                stepViews.add(bar)
                dotsRow.addView(
                    bar,
                    LinearLayout.LayoutParams(0, dp(ctx, 6), 1f).apply {
                        if (i < spec.requiredTaps - 1) marginEnd = dp(ctx, 4)
                    },
                )
            }
            card.addView(dotsRow)

            var reasonEt: NoPasteEditText? = null
            if (spec.requireReasonInput) {
                reasonEt = ClaudeTheme.makeNoPasteEditText(ctx, false, "写 1 句真实理由（≥4字，防顺手惯性点开）").apply {
                    minLines = 1
                }
                card.addView(
                    reasonEt,
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(ctx, 10)
                    },
                )
            }

            val calFric = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = System.currentTimeMillis() }
            val nowFric = calFric.timeInMillis
            val todayFric = YumaoDb.todayKey(nowFric)
            val curfewStageFric = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.resolveStage(
                calFric.get(java.util.Calendar.HOUR_OF_DAY),
                calFric.get(java.util.Calendar.MINUTE),
                YumaoPrefs.nightCurfewPolicy(app),
                dayOfWeek = calFric.get(java.util.Calendar.DAY_OF_WEEK),
            )
            val quizBudget = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.evaluateTier2PassRequest(
                curfewStage = curfewStageFric,
                isBlacklist = targetPkg in YumaoPrefs.blacklistPackages(app),
                isUtility = isUtility,
                requestKind = "quiz_pass",
                freePassesUsedToday = YumaoPrefs.todayTier2PassCount(app, todayFric),
                windDownPassesUsedToday = YumaoPrefs.todayWindDownErrandCount(app, todayFric),
                sameAppLastPassEndMs = YumaoPrefs.lastTier2AppPassEndMs(app, targetPkg),
                nowMs = nowFric,
            )
            val errandBudget = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.evaluateTier2PassRequest(
                curfewStage = curfewStageFric,
                isBlacklist = targetPkg in YumaoPrefs.blacklistPackages(app),
                isUtility = isUtility,
                requestKind = "friction_errand",
                freePassesUsedToday = YumaoPrefs.todayTier2PassCount(app, todayFric),
                windDownPassesUsedToday = YumaoPrefs.todayWindDownErrandCount(app, todayFric),
                sameAppLastPassEndMs = YumaoPrefs.lastTier2AppPassEndMs(app, targetPkg),
                nowMs = nowFric,
            )

            // Prominent Primary CTA: Return to Wheel of Time Sanctuary!
            card.addView(
                buildPorcelainBtn(ctx, "放弃点开 · 立刻回时之轮圣殿", PorcelainTokens.INK_PRIMARY, "#FFFFFF") {
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox.recordEvent(app, "policy_friction_aborted")
                    dismissGuardLockInternal()
                    goHome(app)
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.launchManual(app)
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(ctx, 8)
                },
            )

            if (!quizBudget.allowed) {
                card.addView(TextView(ctx).apply {
                    text = "🚫 ${quizBudget.reason}"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setTextColor(Color.parseColor(PorcelainTokens.SIGNAL_VERMILION))
                    setPadding(0, dp(ctx, 2), 0, dp(ctx, 6))
                })
            } else {
                // V20: Forced Quiz Unlock (subject to V24 budget & cooldown)
                card.addView(
                    buildPorcelainBtn(ctx, "以练代停 · 答对 2 道题解锁 ${quizBudget.grantMinutes}m (今日余${quizBudget.remainingFreeToday}次)", "#EEF4FF", PorcelainTokens.ACCENT_SAPPHIRE) {
                        dismissGuardLockInternal()
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService.armOwnTransitionGrace(2_000L)
                        val qIntent = android.content.Intent(app, io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.QuizGateActivity::class.java).apply {
                            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            putExtra(io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.QuizGateActivity.EXTRA_TARGET_COUNT, 2)
                            putExtra(io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.QuizGateActivity.EXTRA_PASS_TARGET_PKG, targetPkg)
                            putExtra(io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.QuizGateActivity.EXTRA_PASS_TARGET_LABEL, appLabel)
                            putExtra(io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.QuizGateActivity.EXTRA_PASS_MINUTES, quizBudget.grantMinutes)
                        }
                        runCatching { app.startActivity(qIntent) }
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(ctx, 8)
                    },
                )
            }

            var pauseDone = false
            var tapsDone = 0
            var lastTapMs = 0L

            if (!errandBudget.allowed) {
                card.addView(TextView(ctx).apply {
                    text = errandBudget.reason
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    setTextColor(Color.parseColor(PorcelainTokens.INK_MUTED))
                })
                return@presentGuardLock
            }

            val tapBtn = buildPorcelainBtn(ctx, "仅应急多击确认 (${spec.requiredTaps}次)...", "#F2F5FA", PorcelainTokens.INK_MUTED) {
                val nowTap = System.currentTimeMillis()
                if (!pauseDone) {
                    Toast.makeText(app, "请先等待呼吸停顿倒计时结束", Toast.LENGTH_SHORT).show()
                    return@buildPorcelainBtn
                }
                if (nowTap - lastTapMs < 420L) {
                    Toast.makeText(app, "放慢节奏，请看清当前提示再点击确认", Toast.LENGTH_SHORT).show()
                    return@buildPorcelainBtn
                }
                if (tapsDone == 0 && reasonEt != null && reasonEt.text.toString().trim().length < 4) {
                    Toast.makeText(app, "第 2 次以上点开需先写至少 4 个字的真实用途", Toast.LENGTH_SHORT).show()
                    return@buildPorcelainBtn
                }
                lastTapMs = nowTap
                tapsDone++
                stepViews.getOrNull(tapsDone - 1)?.let { v ->
                    (v.background as? GradientDrawable)?.setColor(Color.parseColor(PorcelainTokens.ACCENT_SAPPHIRE))
                }
                if (tapsDone < spec.requiredTaps) {
                    promptTv.text = spec.stepPrompts.getOrElse(tapsDone) { "继续第 ${tapsDone + 1} 步清醒确认" }
                    return@buildPorcelainBtn
                }
                val grantMin = errandBudget.grantMinutes
                val reasonClean = reasonEt?.text?.toString()?.trim().orEmpty().ifBlank { "多击阻尼确认通过" }
                if (curfewStageFric == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewStage.EVENING_WIND_DOWN) {
                    YumaoPrefs.incrementTodayWindDownErrandCount(app, YumaoDb.todayKey(nowTap))
                } else {
                    YumaoPrefs.incrementTodayTier2PassCount(app, YumaoDb.todayKey(nowTap))
                }
                YumaoPrefs.setWave2ExtensionsUsedForPass(app, 0)
                EntertainmentFreezeController.grantTimedPassForApp(
                    context = app,
                    targetPkg = targetPkg,
                    targetLabel = appLabel,
                    minutes = grantMin,
                    passType = if (isUtility) "utility" else "friction_triage",
                    purpose = reasonClean.take(24),
                )
                YumaoPrefs.setPendingMidSessionCheck(app, targetPkg, nowTap + errandBudget.midSessionRecheckSec * 1000L)
                io.github.ccch1mneyyy.dsh_app.fish.anchor.service.TelemetryBlackbox.recordEvent(app, "policy_friction_passed")
                dismissGuardLockInternal()
                showOrUpdateCapsule(app)
                Toast.makeText(app, "已放行「$appLabel」${grantMin}m（${errandBudget.midSessionRecheckSec}s后复核，最多续1次2m）", Toast.LENGTH_LONG).show()
            }
            card.addView(tapBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

            val startPauseMs = System.currentTimeMillis()
            val totalPauseMs = spec.pauseSeconds * 1000L
            val r = object : Runnable {
                override fun run() {
                    if (guardLockView == null) return
                    val el = System.currentTimeMillis() - startPauseMs
                    if (el < totalPauseMs) {
                        val remSec = ((totalPauseMs - el + 999L) / 1000L).toInt()
                        ringView.setFraction(1f - el.toFloat() / totalPauseMs.toFloat())
                        tapBtn.text = "冷静读取 (${remSec}s)..."
                        main.postDelayed(this, 80L)
                    } else {
                        pauseDone = true
                        ringView.setFraction(1f)
                        promptTv.text = spec.stepPrompts.firstOrNull().orEmpty()
                        tapBtn.setTextColor(Color.parseColor(PorcelainTokens.ACCENT_SAPPHIRE))
                        tapBtn.text = "继续确认 ($tapsDone/${spec.requiredTaps})"
                        main.postDelayed({
                            if (guardLockView != null && pauseDone && tapsDone < spec.requiredTaps) {
                                tapBtn.text = "继续确认 ($tapsDone/${spec.requiredTaps})"
                            }
                        }, 100L)
                    }
                }
            }
            activeGuardTicker = r
            main.post(r)
        }
    }

    fun showMidSessionWaveCheckOverlay(context: Context, targetPkg: String, appLabel: String) {
        val app = context.applicationContext ?: context
        presentGuardLock(app, tag = "wave2:$targetPkg", stickyNoAutoDismiss = true, consumeBackKey = true, focusableInput = false) { ctx, card ->
            card.addView(makeHeaderBlock(ctx, R.drawable.ic_v10_radar, PorcelainTokens.WARN_AMBER, "第 2 波专注核查 · 斩断连刷惯性", "「$appLabel」正事处理完了吗？"))
            card.addView(TextView(ctx).apply {
                text = "多数滑水从“原本只想看一眼，结果多刷了 20 分钟”开始。现在停下来做一次快速切换。"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                setPadding(0, dp(ctx, 8), 0, dp(ctx, 12))
            })
            card.addView(
                buildPorcelainBtn(ctx, "已办完 · 立刻退出并回时之轮", PorcelainTokens.INK_PRIMARY, "#FFFFFF") {
                    YumaoPrefs.setTempUnfreezeUntilWallMs(app, 0L)
                    YumaoPrefs.clearPendingMidSessionCheck(app)
                    dismissGuardLockInternal()
                    goHome(app)
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.launchManual(app)
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 8) },
            )
            val waveExtUsed = YumaoPrefs.wave2ExtensionsUsedForPass(app)
            if (waveExtUsed >= io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.MAX_WAVE2_EXTENSIONS_PER_PASS) {
                card.addView(TextView(ctx).apply {
                    text = "本轮 2 分钟收尾缓冲已用满（限 1 次），请立即退出并回圣殿，防止越看越久。"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setTextColor(Color.parseColor(PorcelainTokens.SIGNAL_VERMILION))
                })
                return@presentGuardLock
            }
            var extraConfirm = 0
            val keepBtn = buildPorcelainBtn(ctx, "最后宽限 2 分钟收尾 (限1次 · 确认 0/2)", "#F5F6F8", PorcelainTokens.INK_SECONDARY) {}
            keepBtn.setOnClickListener {
                keepBtn.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                extraConfirm++
                if (extraConfirm < 2) {
                    keepBtn.text = "确定非消遣且只剩收尾？(确认 $extraConfirm/2)"
                } else {
                    YumaoPrefs.setWave2ExtensionsUsedForPass(app, waveExtUsed + 1)
                    YumaoPrefs.setPendingMidSessionCheck(app, targetPkg, System.currentTimeMillis() + 120_000L)
                    dismissGuardLockInternal()
                    Toast.makeText(app, "最后 2 分钟收尾：到点将强制退回", Toast.LENGTH_SHORT).show()
                }
            }
            card.addView(keepBtn)
        }
    }

    fun showExitCatchBackOverlay(context: Context, awaySec: Int, mode: CompanionMode, reason: String) {
        val app = context.applicationContext ?: context
        presentGuardLock(app, tag = "catchback_${mode.code}", stickyNoAutoDismiss = true, consumeBackKey = true, focusableInput = true) { ctx, card ->
            val gvSt = AnchorA11yService.guidedVisionButtonState
            val badgeText = when (gvSt) {
                GuidedVisionButtonState.READY_OFF -> "随行视界显示「关」 · 待唤起"
                GuidedVisionButtonState.ABSENT -> "底层伴航已离线 · 已离开 ${awaySec}s"
                GuidedVisionButtonState.ACTIVE_ON -> "伴航维持中 · ${awaySec}s"
            }
            card.addView(makeHeaderBlock(ctx, R.drawable.ic_v10_live, PorcelainTokens.SIGNAL_VERMILION, badgeText, "回到 ${mode.label} 或进时之轮圣殿"))
            val ringRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(ctx, 10), 0, dp(ctx, 10))
            }
            val catchRing = CountdownRingView(ctx, PorcelainTokens.SIGNAL_VERMILION)
            ringRow.addView(catchRing, LinearLayout.LayoutParams(dp(ctx, 44), dp(ctx, 44)).apply { marginEnd = dp(ctx, 12) })
            val ringInfoTv = TextView(ctx).apply {
                text = "$reason\n8s 收紧警戒环运转中：回到 Gemini Live 或入圣殿开跑 10m。"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
            }
            ringRow.addView(ringInfoTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            card.addView(ringRow)

            val startWall = System.currentTimeMillis()
            val graceTotalMs = 8_000L
            val tickRing = object : Runnable {
                override fun run() {
                    if (guardLockView == null) return
                    val el = System.currentTimeMillis() - startWall
                    val frac = 1f - (el.toFloat() / graceTotalMs.toFloat())
                    catchRing.setFraction(frac)
                    if (el < graceTotalMs) main.postDelayed(this, 90L)
                }
            }
            activeGuardTicker = tickRing
            main.post(tickRing)

            val canDirectShareFromCatchBack = mode == CompanionMode.SCREEN_SHARE &&
                AnchorLiveNotifListener.liveNotificationActive &&
                AnchorLiveNotifListener.hasScreenShareAction()
            val primaryBtnLabel = if (canDirectShareFromCatchBack) {
                "Live 在线 · 一键直开「共享屏幕」"
            } else {
                "一键直启「随行视界 / Gemini Live」"
            }
            card.addView(
                buildPorcelainBtn(ctx, primaryBtnLabel, PorcelainTokens.INK_PRIMARY, "#FFFFFF") {
                    dismissGuardLockInternal()
                    val (_, msg) = if (canDirectShareFromCatchBack) {
                        AnchorA11yService.triggerScreenShareNow(app)
                    } else {
                        AnchorA11yService.triggerGuidedVisionShortcut(app)
                    }
                    Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 8) },
            )
            card.addView(
                buildPorcelainBtn(ctx, "切入「时之轮圣殿」直接开跑", "#EEF3FC", PorcelainTokens.ACCENT_SAPPHIRE) {
                    dismissGuardLockInternal()
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.launchLivePullback(app, reason, awaySec)
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 8) },
            )
            card.addView(
                buildPorcelainBtn(ctx, "申请网课 / 纸笔静音互斥（须验明原因）", PorcelainTokens.SIGNAL_SAGE_SOFT, PorcelainTokens.SIGNAL_SAGE) {
                    dismissGuardLockInternal()
                    showMutualYieldRequestOverlay(app)
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 8) },
            )
            card.addView(
                buildPorcelainBtn(ctx, "刷 5 道题换 15 分钟免抓回", "#F5F6F8", PorcelainTokens.INK_SECONDARY) {
                    AnchorA11yService.armOwnTransitionGrace(2_000L)
                    dismissGuardLockInternal()
                    runCatching {
                        app.startActivity(
                            Intent(app, QuizGateActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                putExtra(QuizGateActivity.EXTRA_TARGET_COUNT, 5)
                                putExtra(QuizGateActivity.EXTRA_PASS_TARGET_PKG, "com.yumao.companion_pause")
                                putExtra(QuizGateActivity.EXTRA_PASS_TARGET_LABEL, "15m免抓回静音")
                                putExtra(QuizGateActivity.EXTRA_PASS_MINUTES, 15)
                            },
                        )
                    }
                },
            )
        }
    }

    fun showHoppingSniperOverlay(context: Context, hopCount: Int, reason: String) {
        val app = context.applicationContext ?: context
        presentGuardLock(app, tag = "hop_$hopCount", stickyNoAutoDismiss = true, consumeBackKey = true, focusableInput = true) { ctx, card ->
            card.addView(makeHeaderBlock(ctx, R.drawable.ic_v10_radar, PorcelainTokens.SIGNAL_VERMILION, "跨应用空转震荡截停 · ${hopCount} 次切换", "停下来，只抓 1 个最小动作"))
            card.addView(TextView(ctx).apply {
                text = "$reason\n大脑正在靠来回切屏幕逃避启动阻力。选 1 个最小着陆点："
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                setPadding(0, dp(ctx, 10), 0, dp(ctx, 14))
            })
            val anchor = YumaoPrefs.pinnedFocusAnchor12(app).ifBlank { "先做10分钟破冰微步" }
            card.addView(
                buildPorcelainBtn(ctx, "锁进 15m 专注：「$anchor」", PorcelainTokens.INK_PRIMARY, "#FFFFFF") {
                    MicroBlockService.startOrResume(app, 15, anchor)
                    dismissGuardLockInternal()
                    runCatching {
                        app.startActivity(Intent(app, FocusLockActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            putExtra(FocusLockActivity.EXTRA_GOAL_LABEL, anchor)
                            putExtra(FocusLockActivity.EXTRA_START_DURATION_MIN, 15)
                        })
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 8) },
            )
            card.addView(
                buildPorcelainBtn(ctx, "脑子空白 · 带现场找 Gemini 破冰", "#EEF3FC", PorcelainTokens.ACCENT_SAPPHIRE) {
                    dismissGuardLockInternal()
                    GeminiLiveProbe.copyContextAndLaunchGemini(app, "连续切屏 $hopCount 次大脑空白，请求给12字唯一起手动作")
                },
            )
        }
    }

    fun showUnclassifiedTriageOverlay(context: Context, targetPkg: String, appLabel: String) {
        val app = context.applicationContext ?: context
        presentGuardLock(app, tag = "triage:$targetPkg", stickyNoAutoDismiss = true, consumeBackKey = true, focusableInput = true) { ctx, card ->
            val catHint = runCatching {
                val ai = if (Build.VERSION.SDK_INT >= 33) {
                    app.packageManager.getApplicationInfo(targetPkg, PackageManager.ApplicationInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    app.packageManager.getApplicationInfo(targetPkg, 0)
                }
                when {
                    Build.VERSION.SDK_INT >= 26 && ai.category == ApplicationInfo.CATEGORY_GAME -> "系统识别为游戏类"
                    Build.VERSION.SDK_INT >= 26 && ai.category == ApplicationInfo.CATEGORY_PRODUCTIVITY -> "系统识别为效率工具"
                    (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 -> "系统组件"
                    else -> "三方独立应用"
                }
            }.getOrDefault("三方应用")

            card.addView(makeHeaderBlock(ctx, R.drawable.ic_v10_shield, PorcelainTokens.ACCENT_SAPPHIRE, "三方应用防溜号拦截 · $catHint", "「$appLabel」暂未列入可用白名单"))
            card.addView(TextView(ctx).apply {
                text = "包名：$targetPkg\n已禁用弹窗内一键加白名单防冲动逃避。如需放行，请私下进「语锚 → 防线 → 私下分层名单」设置（专注期调整 15 分钟后生效）。"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                setPadding(0, dp(ctx, 8), 0, dp(ctx, 12))
            })

            card.addView(
                buildPorcelainBtn(ctx, "找 Gemini 临时批放行（1 轮有效，不可改永久名单）", PorcelainTokens.INK_PRIMARY, "#FFFFFF") {
                    dismissGuardLockInternal()
                    YumaoPrefs.armTextBriefGraceWindow(app, 90)
                    GeminiLiveProbe.copyContextAndLaunchGemini(app, "申请临时使用未归类应用 $appLabel ($targetPkg)")
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 8) },
            )
            card.addView(
                buildPorcelainBtn(ctx, "先不用了，直接回桌面", "#F5F6F8", PorcelainTokens.INK_SECONDARY) {
                    dismissGuardLockInternal()
                    goHome(app)
                },
            )
        }
    }

    /**
     * Zero free-click Tier 2 Utility Gate:
     * Must earn 3-5m pass via A) Structured Errand Stop-Loss Report OR B) 5 Quiz Questions OR C) Gemini approval.
     */
    fun showUtilityTimedPassOverlay(context: Context, targetPkg: String, appLabel: String) {
        val app = context.applicationContext ?: context
        presentGuardLock(app, tag = "util:$targetPkg", stickyNoAutoDismiss = true, consumeBackKey = true, focusableInput = true) { ctx, card ->
            val usedToday = YumaoPrefs.todayUtilityPassCount(app)
            card.addView(makeHeaderBlock(ctx, R.drawable.ic_v10_shield, PorcelainTokens.ACCENT_SAPPHIRE, "二类生活刚需限时闸 · 今日第 ${usedToday + 1} 次", "使用「$appLabel」前先领筹码"))
            card.addView(TextView(ctx).apply {
                text = "取消零成本白嫖：填完「办事止损契约」（自动把目的钉在边缘胶囊上，到点强制退回）或刷 5 道题换 3–5 分钟限时。"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                setPadding(0, dp(ctx, 8), 0, dp(ctx, 10))
            })

            val reportKind = MicroReportKind.ERRAND_STOP_LOSS
            val et1 = EditText(ctx).apply {
                hint = reportKind.field1Hint
                setTextColor(Color.parseColor(PorcelainTokens.INK_PRIMARY))
                setHintTextColor(Color.parseColor(PorcelainTokens.INK_MUTED))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                background = GradientDrawable().apply {
                    cornerRadius = dp(ctx, 12).toFloat()
                    setColor(Color.parseColor("#F5F6F8"))
                    setStroke(dp(ctx, 1), Color.argb(28, 24, 28, 38))
                }
                setPadding(dp(ctx, 11), dp(ctx, 9), dp(ctx, 11), dp(ctx, 9))
            }
            val et2 = EditText(ctx).apply {
                hint = reportKind.field2Hint
                setTextColor(Color.parseColor(PorcelainTokens.INK_PRIMARY))
                setHintTextColor(Color.parseColor(PorcelainTokens.INK_MUTED))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                background = GradientDrawable().apply {
                    cornerRadius = dp(ctx, 12).toFloat()
                    setColor(Color.parseColor("#F5F6F8"))
                    setStroke(dp(ctx, 1), Color.argb(28, 24, 28, 38))
                }
                setPadding(dp(ctx, 11), dp(ctx, 9), dp(ctx, 11), dp(ctx, 9))
            }
            card.addView(et1, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 6) })
            card.addView(et2, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 10) })

            card.addView(
                buildPorcelainBtn(ctx, "提交契约并放行「$appLabel」4 分钟", PorcelainTokens.INK_PRIMARY, "#FFFFFF") {
                    val res = EmergencyPolicyAndReports.validateStructuredReport(
                        reportKind,
                        et1.text.toString(),
                        et2.text.toString(),
                    )
                    if (!res.passed) {
                        Toast.makeText(app, res.feedback, Toast.LENGTH_LONG).show()
                        return@buildPorcelainBtn
                    }
                    YumaoPrefs.setPinnedFocusAnchor12(app, res.pinnedAnchor12)
                    YumaoDb.get(app).insertLifeLedgerEntry(LedgerEntryType.FRAGMENT, LedgerCategory.REAL_LIFE, res.pinnedAnchor12, doneSlot = res.formattedSummary)
                    LifeLedgerExporter.autoExportTodayAsync(app)
                    EntertainmentFreezeController.grantTimedPassForApp(app, targetPkg, appLabel, 4, "utility", res.pinnedAnchor12)
                    dismissGuardLockInternal()
                    showOrUpdateCapsule(app)
                    Toast.makeText(app, "已钉焦点「${res.pinnedAnchor12}」，放行 4m", Toast.LENGTH_SHORT).show()
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 7) },
            )

            val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(
                buildPorcelainBtn(ctx, "秒刷 5 题换 3m", "#EFF8F3", PorcelainTokens.SIGNAL_SAGE) {
                    AnchorA11yService.armOwnTransitionGrace(2_000L)
                    dismissGuardLockInternal()
                    runCatching {
                        app.startActivity(Intent(app, QuizGateActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            putExtra(QuizGateActivity.EXTRA_TARGET_COUNT, 5)
                            putExtra(QuizGateActivity.EXTRA_PASS_TARGET_PKG, targetPkg)
                            putExtra(QuizGateActivity.EXTRA_PASS_TARGET_LABEL, appLabel)
                            putExtra(QuizGateActivity.EXTRA_PASS_MINUTES, 3)
                        })
                    }
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(ctx, 6) },
            )
            row.addView(
                buildPorcelainBtn(ctx, "找 Gemini 批条", "#EEF3FC", PorcelainTokens.ACCENT_SAPPHIRE) {
                    dismissGuardLockInternal()
                    GeminiLiveProbe.copyContextAndLaunchGemini(app, "申请用「$appLabel」处理生活刚需，请求批 【语锚调度】放行")
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            card.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 7) })

            card.addView(
                buildPorcelainBtn(ctx, "先不用了，直接回桌面", "#F5F6F8", PorcelainTokens.INK_SECONDARY) {
                    dismissGuardLockInternal()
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
            badge = if (forceSilentFlipSec > 0) "连续撞锁 · 3m 原地冷静翻转" else "三类红区强拦截",
            title = "「$appLabel」已被驱离前台",
            detail = reason,
            pkgToPlay = blockedPkg,
            appLabel = appLabel,
            silentFlipSec = forceSilentFlipSec,
        )
    }

    fun showMissionTunnelRedirectOverlay(
        context: Context,
        decision: MissionTunnelDecision,
    ) {
        val app = context.applicationContext ?: context
        presentGuardLock(
            app = app,
            tag = "mission_tunnel:${decision.channelCode}",
            stickyNoAutoDismiss = true,
            consumeBackKey = true,
            focusableInput = true,
        ) { ctx, card ->
            card.addView(
                makeHeaderBlock(
                    ctx,
                    R.drawable.ic_v10_now,
                    "#C96442",
                    "任务定向专道 · ${decision.channelLabel}",
                    "请先回到 ${decision.targetAppName}",
                ),
            )
            card.addView(
                TextView(ctx).apply {
                    text = decision.reason
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                    setPadding(0, dp(ctx, 8), 0, dp(ctx, 14))
                },
            )
            val launchBtn = buildPorcelainBtn(
                ctx,
                "立刻回到【${decision.targetAppName}】",
                "#1C1917",
                "#FFFFFF",
            ) {
                dismissGuardLockInternal()
                val launched = if (decision.targetPackage.isNotBlank()) {
                    val launchIntent = runCatching {
                        app.packageManager.getLaunchIntentForPackage(decision.targetPackage)
                    }.getOrNull()
                    if (launchIntent != null) {
                        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching { app.startActivity(launchIntent) }.isSuccess
                    } else false
                } else false
                if (!launched) {
                    goHome(app)
                    Toast.makeText(app, "未检测到 ${decision.targetAppName}，已回到桌面", Toast.LENGTH_SHORT).show()
                }
            }
            card.addView(
                launchBtn,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(ctx, 8)
                },
            )
            val exitTunnelBtn = buildPorcelainBtn(
                ctx,
                "退出定向专道（恢复默认全学习白名单）",
                "#EFECE4",
                "#57534E",
            ) {
                YumaoPrefs.clearActiveMissionTunnel(app)
                dismissGuardLockInternal()
                Toast.makeText(app, "已退出定向专道，恢复全学习白名单", Toast.LENGTH_SHORT).show()
            }
            card.addView(exitTunnelBtn)
        }
    }

    fun showScoutingReceiptOverlay(
        context: Context,
        appLabel: String,
        keyword: String,
    ) {
        val app = context.applicationContext ?: context
        presentGuardLock(
            app,
            tag = "scouting_receipt:${System.currentTimeMillis() / 1000L}",
            stickyNoAutoDismiss = true,
            consumeBackKey = true,
            focusableInput = true,
        ) { ctx, card ->
            card.addView(
                makeHeaderBlock(
                    ctx,
                    R.drawable.ic_v10_lock,
                    PorcelainTokens.ACCENT_SAPPHIRE,
                    "侦察脉冲到点收回 · 12m 禁连续冷却已启动",
                    "「$appLabel」3m 情报侦察结束",
                ),
            )
            val kwLine = if (keyword.isNotBlank()) "本轮关键词：$keyword\n" else ""
            card.addView(TextView(ctx).apply {
                text = "${kwLine}选 1 项回执即刻回到正轨（防算法接管成连续娱乐）："
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                setPadding(0, dp(ctx, 8), 0, dp(ctx, 8))
            })

            val noteInput = EditText(ctx).apply {
                hint = "可选：记 1 句刚看到的关键收获/职人账号（自动进库）"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_PRIMARY))
                setHintTextColor(Color.parseColor(PorcelainTokens.INK_MUTED))
                setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
                background = GradientDrawable().apply {
                    cornerRadius = dp(ctx, 12).toFloat()
                    setColor(Color.parseColor("#F5F6F9"))
                    setStroke(dp(ctx, 1), Color.parseColor("#E2E6EE"))
                }
            }
            card.addView(
                noteInput,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(ctx, 10)
                },
            )

            card.addView(
                buildPorcelainBtn(ctx, "✓ 收到干货 / 已收藏（12m 后可再开）", PorcelainTokens.SIGNAL_SAGE, "#FFFFFF") {
                    val note = noteInput.text?.toString()?.trim().orEmpty()
                    if (note.isNotBlank()) {
                        val kwPrefix = if (keyword.isNotBlank()) "[$keyword] " else ""
                        YumaoDb.get(app).saveMemory(
                            kind = "fragment",
                            title = "侦察情报($appLabel)",
                            content = "$kwPrefix$note",
                        )
                        LifeLedgerExporter.autoExportTodayAsync(app)
                    }
                    TelemetryBlackbox.recordTrace(app, "scouting", "receipt_useful", appLabel)
                    dismissGuardLockInternal()
                    if (YumaoPrefs.companionEnforced(app)) {
                        AnchorA11yService.triggerGuidedVisionShortcut(app)
                    } else {
                        goHome(app)
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(ctx, 7)
                },
            )

            card.addView(
                buildPorcelainBtn(ctx, "没搜到有用的（回正轨 · 12m 冷却）", "#F5F6F8", PorcelainTokens.INK_SECONDARY) {
                    TelemetryBlackbox.recordTrace(app, "scouting", "receipt_empty", appLabel)
                    dismissGuardLockInternal()
                    if (YumaoPrefs.companionEnforced(app)) {
                        AnchorA11yService.triggerGuidedVisionShortcut(app)
                    } else {
                        goHome(app)
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(ctx, 7)
                },
            )

            card.addView(
                buildPorcelainBtn(ctx, "⚠ 承认刚滑去玩了（拉长冷却 25m + 扣 1 次）", "#FFF7E8", PorcelainTokens.SIGNAL_VERMILION) {
                    val nowTap = System.currentTimeMillis()
                    YumaoPrefs.setScoutingNextAllowedWallMs(
                        app,
                        ScoutingPulseEngine.computeNextCooldownWallMs(nowTap, driftedIntoPlay = true),
                    )
                    YumaoPrefs.incrementScoutingPulsesUsedToday(app, 1)
                    TelemetryBlackbox.recordTrace(app, "scouting", "receipt_drifted", appLabel)
                    dismissGuardLockInternal()
                    Toast.makeText(app, "已诚实登记：冷却延长至 25 分钟并扣 1 次脉冲", Toast.LENGTH_LONG).show()
                    goHome(app)
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT),
            )
        }
    }

    fun forceTakeoverOnExpiry(context: Context, appLabel: String) {
        val app = context.applicationContext ?: context
        showHardBlockInternal(
            app = app,
            tag = "expiry:${System.currentTimeMillis() / 1000L}",
            badge = "放风/票据时限归零 · 强制收回",
            title = "「$appLabel」已到点收回",
            detail = "请立刻选择「下一棒动作」或回到随行视界，切勿在空档期溜去刷屏。",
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
        presentGuardLock(app, tag = tag, stickyNoAutoDismiss = true, consumeBackKey = true, focusableInput = true) { ctx, card ->
            card.addView(makeHeaderBlock(ctx, R.drawable.ic_v10_lock, PorcelainTokens.SIGNAL_VERMILION, badge, title))
            card.addView(TextView(ctx).apply {
                text = detail
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                setPadding(0, dp(ctx, 8), 0, dp(ctx, 10))
            })

            var flipUnlocked = silentFlipSec <= 0
            val returnBtn = buildPorcelainBtn(
                ctx,
                if (silentFlipSec > 0) "冷静计时中 · 暂不可跳过" else "回正轨 · 唤起随行视界 / 桌面",
                "#F5F6F8",
                PorcelainTokens.INK_SECONDARY,
            ) {
                if (flipUnlocked) {
                    dismissGuardLockInternal()
                    if (YumaoPrefs.companionEnforced(app)) {
                        AnchorA11yService.triggerGuidedVisionShortcut(app)
                    } else {
                        goHome(app)
                    }
                } else {
                    Toast.makeText(app, "3 分钟冷静倒计时未归零", Toast.LENGTH_SHORT).show()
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
                        setColor(Color.parseColor("#FFF7E8"))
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
                    text = "连续撞锁触发冷静期 · 归零后才可退出"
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
                card.addView(timerBox, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 10) })

                val ticker = object : Runnable {
                    override fun run() {
                        if (guardLockView == null) return
                        val rem = ((untilMs - System.currentTimeMillis() + 999L) / 1000L).toInt().coerceAtLeast(0)
                        timerTv.text = "%02d:%02d".format(rem / 60, rem % 60)
                        flipProgress.progress = rem.coerceAtMost(flipProgress.max)
                        if (rem <= 0) {
                            flipUnlocked = true
                            YumaoPrefs.setSilentFlipUntilWallMs(app, 0L)
                            YumaoPrefs.resetConsecutiveLockHits(app)
                            timerSub.text = "冷静期已结束 · 可点击退出"
                            timerTv.setTextColor(Color.parseColor(PorcelainTokens.SIGNAL_SAGE))
                            returnBtn.text = "冷静已完成 · 回正轨"
                            returnBtn.setTextColor(Color.WHITE)
                            (returnBtn.background as? GradientDrawable)?.setColor(Color.parseColor(PorcelainTokens.INK_PRIMARY))
                        } else {
                            main.postDelayed(this, 1000L)
                        }
                    }
                }
                activeGuardTicker = ticker
                main.post(ticker)
            } else {
                val nowCurfewChk = System.currentTimeMillis()
                val calCurfewChk = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Shanghai")).apply {
                    timeInMillis = nowCurfewChk
                }
                val pulseCurfewStage = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewAndBudgetEngine.resolveStage(
                    calCurfewChk.get(java.util.Calendar.HOUR_OF_DAY),
                    calCurfewChk.get(java.util.Calendar.MINUTE),
                    YumaoPrefs.nightCurfewPolicy(app),
                    dayOfWeek = calCurfewChk.get(java.util.Calendar.DAY_OF_WEEK),
                )
                if (ScoutingPulseEngine.isScoutingEligiblePackage(pkgToPlay) &&
                    pulseCurfewStage != io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewStage.NIGHT_HARD_CURFEW
                ) {
                    val nowPulse = System.currentTimeMillis()
                    val calPulse = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Shanghai")).apply {
                        timeInMillis = nowPulse
                    }
                    val dec = ScoutingPulseEngine.evaluatePulseRequest(
                        pkg = pkgToPlay,
                        hourOfDay = calPulse.get(java.util.Calendar.HOUR_OF_DAY),
                        minuteOfHour = calPulse.get(java.util.Calendar.MINUTE),
                        nowMs = nowPulse,
                        usedToday = YumaoPrefs.scoutingPulsesUsedToday(app),
                        nextAllowedWallMs = YumaoPrefs.scoutingNextAllowedWallMs(app),
                        focusSliceRunning = YumaoPrefs.microBlockEndWallMs(app) > nowPulse,
                    )
                    val scoutBox = LinearLayout(ctx).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
                        background = GradientDrawable().apply {
                            cornerRadius = dp(ctx, 14).toFloat()
                            setColor(Color.parseColor("#EEF4FF"))
                            setStroke(dp(ctx, 1), Color.parseColor("#C9DCFA"))
                        }
                    }
                    scoutBox.addView(TextView(ctx).apply {
                        text = dec.badgeText
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                        typeface = Typeface.DEFAULT_BOLD
                        setTextColor(Color.parseColor(PorcelainTokens.ACCENT_SAPPHIRE))
                    })
                    scoutBox.addView(TextView(ctx).apply {
                        text = dec.reason
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                        setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                        setPadding(0, dp(ctx, 2), 0, dp(ctx, 8))
                    })
                    if (dec.allowed) {
                        var chosenKw = ScoutingPulseEngine.PRESET_KEYWORDS.first()
                        val kwBtns = ArrayList<TextView>()
                        val kwRow = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                        fun refreshKwStyles() {
                            kwBtns.forEachIndexed { idx, tv ->
                                val selected = ScoutingPulseEngine.PRESET_KEYWORDS[idx] == chosenKw
                                tv.setTextColor(Color.parseColor(if (selected) "#FFFFFF" else PorcelainTokens.INK_PRIMARY))
                                (tv.background as? GradientDrawable)?.setColor(
                                    Color.parseColor(if (selected) PorcelainTokens.ACCENT_SAPPHIRE else "#FFFFFF"),
                                )
                            }
                        }
                        ScoutingPulseEngine.PRESET_KEYWORDS.forEach { kw ->
                            val chip = TextView(ctx).apply {
                                text = "🔎 $kw"
                                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                                setPadding(dp(ctx, 10), dp(ctx, 6), dp(ctx, 10), dp(ctx, 6))
                                background = GradientDrawable().apply {
                                    cornerRadius = dp(ctx, 10).toFloat()
                                    setColor(Color.WHITE)
                                }
                                setOnClickListener {
                                    chosenKw = kw
                                    refreshKwStyles()
                                }
                            }
                            kwBtns.add(chip)
                            kwRow.addView(
                                chip,
                                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                                    bottomMargin = dp(ctx, 4)
                                },
                            )
                        }
                        refreshKwStyles()
                        scoutBox.addView(kwRow)
                        scoutBox.addView(
                            buildPorcelainBtn(ctx, "开启 ${dec.pulseMinutes}m 脉冲（复制词条绕开首页）", PorcelainTokens.ACCENT_SAPPHIRE, "#FFFFFF") {
                                runCatching {
                                    (app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                                        ?.setPrimaryClip(ClipData.newPlainText("职人侦察词条", chosenKw))
                                }
                                YumaoPrefs.setActiveScoutingKeyword(app, chosenKw)
                                YumaoPrefs.incrementScoutingPulsesUsedToday(app, 1)
                                TelemetryBlackbox.recordTrace(app, "scouting", "pulse_start", "$appLabel|$chosenKw")
                                EntertainmentFreezeController.grantTimedPassForApp(
                                    context = app,
                                    targetPkg = pkgToPlay,
                                    targetLabel = appLabel,
                                    minutes = dec.pulseMinutes,
                                    passType = ScoutingPulseEngine.PASS_TYPE_SCOUTING,
                                    purpose = "侦察脉冲:$chosenKw",
                                ) { ok, msg ->
                                    main.post {
                                        if (ok) {
                                            YumaoPrefs.resetConsecutiveLockHits(app)
                                            dismissGuardLockInternal()
                                            showOrUpdateCapsule(app)
                                            Toast.makeText(app, "已复制「$chosenKw」，进App直接点搜索粘贴（${dec.pulseMinutes}m 后收回）", Toast.LENGTH_LONG).show()
                                            val launchIntent = runCatching {
                                                app.packageManager.getLaunchIntentForPackage(pkgToPlay)
                                            }.getOrNull()
                                            if (launchIntent != null) {
                                                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                                                runCatching { app.startActivity(launchIntent) }
                                            }
                                        } else {
                                            Toast.makeText(app, msg, Toast.LENGTH_LONG).show()
                                        }
                                    }
                                }
                            },
                            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                                topMargin = dp(ctx, 4)
                            },
                        )
                    }
                    card.addView(
                        scoutBox,
                        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                            bottomMargin = dp(ctx, 8)
                        },
                    )
                }

                // Exit 1: Ask Gemini to dynamically issue a decision
                card.addView(
                    buildPorcelainBtn(ctx, "1 · 找 Gemini 裁决（申请放行或定下一棒）", PorcelainTokens.INK_PRIMARY, "#FFFFFF") {
                        dismissGuardLockInternal()
                        GeminiLiveProbe.copyContextAndLaunchGemini(app, "被拦截「$appLabel」，请根据今日客观耗时决定放行时长或改派正事")
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 7) },
                )

                // Exit 2: Quiz Gate 5/10 questions for single-app pass
                val rowQ = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
                rowQ.addView(
                    buildPorcelainBtn(ctx, "2 · 刷 5 题换 3m", "#EFF8F3", PorcelainTokens.SIGNAL_SAGE) {
                        AnchorA11yService.armOwnTransitionGrace(2_000L)
                        dismissGuardLockInternal()
                        runCatching {
                            app.startActivity(Intent(app, QuizGateActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                putExtra(QuizGateActivity.EXTRA_TARGET_COUNT, 5)
                                if (pkgToPlay.isNotBlank()) {
                                    putExtra(QuizGateActivity.EXTRA_PASS_TARGET_PKG, pkgToPlay)
                                    putExtra(QuizGateActivity.EXTRA_PASS_TARGET_LABEL, appLabel)
                                    putExtra(QuizGateActivity.EXTRA_PASS_MINUTES, 3)
                                }
                            })
                        }
                    },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(ctx, 6) },
                )
                rowQ.addView(
                    buildPorcelainBtn(ctx, "刷 10 题换 15m", "#EEF3FC", PorcelainTokens.ACCENT_SAPPHIRE) {
                        AnchorA11yService.armOwnTransitionGrace(2_000L)
                        dismissGuardLockInternal()
                        runCatching {
                            app.startActivity(Intent(app, QuizGateActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                putExtra(QuizGateActivity.EXTRA_TARGET_COUNT, 10)
                                if (pkgToPlay.isNotBlank()) {
                                    putExtra(QuizGateActivity.EXTRA_PASS_TARGET_PKG, pkgToPlay)
                                    putExtra(QuizGateActivity.EXTRA_PASS_TARGET_LABEL, appLabel)
                                    putExtra(QuizGateActivity.EXTRA_PASS_MINUTES, 15)
                                }
                            })
                        }
                    },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
                )
                card.addView(rowQ, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 7) })

                val bankBal = YumaoPrefs.breakBankBalanceMin(app)
                if (pkgToPlay.isNotBlank() && bankBal >= BreakBankPolicy.MICRO_WITHDRAW_MIN) {
                    val spend = if (bankBal >= BreakBankPolicy.MIN_WITHDRAW_MIN) minOf(10, bankBal) else bankBal
                    card.addView(
                        buildPorcelainBtn(ctx, "支取 ${spend}m 存款单用「$appLabel」(余 ${bankBal}m)", "#FFFFFF", PorcelainTokens.INK_PRIMARY) {
                            EntertainmentFreezeController.grantTimedPassForApp(app, pkgToPlay, appLabel, spend, "entertainment", "存款放风") { ok, msg ->
                                main.post {
                                    if (ok) {
                                        YumaoPrefs.addBreakBankMinutes(app, -spend)
                                        YumaoPrefs.resetConsecutiveLockHits(app)
                                        dismissGuardLockInternal()
                                        showOrUpdateCapsule(app)
                                        Toast.makeText(app, "已扣 ${spend}m · $msg", Toast.LENGTH_SHORT).show()
                                        val launchIntent = runCatching {
                                            app.packageManager.getLaunchIntentForPackage(pkgToPlay)
                                        }.getOrNull()
                                        if (launchIntent != null) {
                                            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                                            runCatching { app.startActivity(launchIntent) }
                                        }
                                    } else {
                                        Toast.makeText(app, msg, Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        },
                        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 7) },
                    )
                }
                card.addView(
                    buildPorcelainBtn(ctx, "💬 去统筹情报台回 1 句攒 +1m（余 ${bankBal}m）", "#FBF1EC", "#A94F31") {
                        AnchorA11yService.armOwnTransitionGrace(2_500L)
                        dismissGuardLockInternal()
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.PlanningIntelHubActivity.launch(app)
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 7) },
                )
            }

            if (silentFlipSec <= 0) {
                card.addView(
                    buildPorcelainBtn(ctx, "进圣殿开跑 / 去验收", PorcelainTokens.ACCENT_SAPPHIRE, "#FFFFFF") {
                        AnchorA11yService.armOwnTransitionGrace(2_000L)
                        dismissGuardLockInternal()
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity.launchPortalPullback(
                            context = app,
                            blockedPkg = pkgToPlay,
                            reason = detail,
                        )
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 7) },
                )
            }

            card.addView(
                returnBtn,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 10) },
            )

            // Exit 3: Formal Emergency Relaxation Policy (10m x2/day, 30m x1/day, pending receipt lock, 10s hold + reason)
            val logicalDay = DayLifecycleEngine.logicalDayKey(System.currentTimeMillis())
            val uUsed = YumaoPrefs.emergencyUrgent10mUsedToday(app, logicalDay)
            val oUsed = YumaoPrefs.emergencyOuting30mUsedToday(app, logicalDay)
            val pendingReceipt = YumaoPrefs.emergencyPendingReceiptLabel(app)
            var chosenKind = EmergencyQuotaKind.URGENT_10M

            val emgBox = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
                background = GradientDrawable().apply {
                    cornerRadius = dp(ctx, 14).toFloat()
                    setColor(Color.parseColor("#F5F6FA"))
                    setStroke(dp(ctx, 1), Color.argb(24, 24, 28, 38))
                }
            }
            emgBox.addView(TextView(ctx).apply {
                text = if (pendingReceipt.isNotBlank()) {
                    "紧急条例冻结中：上一笔「$pendingReceipt」尚未交回执"
                } else {
                    "3 · 紧急 1 分钟放松条例（今日余 ${2 - uUsed}/2 次 · 到期自动收回）"
                }
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor(if (pendingReceipt.isNotBlank()) PorcelainTokens.SIGNAL_VERMILION else PorcelainTokens.INK_PRIMARY))
            })

            if (pendingReceipt.isNotBlank()) {
                val receiptEt = EditText(ctx).apply {
                    hint = "先用 1 句话交清「$pendingReceipt」的办理结果（≥6字）"
                    setTextColor(Color.parseColor(PorcelainTokens.INK_PRIMARY))
                    setHintTextColor(Color.parseColor(PorcelainTokens.INK_MUTED))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setPadding(dp(ctx, 8), dp(ctx, 6), dp(ctx, 8), dp(ctx, 6))
                }
                emgBox.addView(receiptEt)
                emgBox.addView(buildPorcelainBtn(ctx, "补交回执解锁条例", "#FFFFFF", PorcelainTokens.INK_PRIMARY) {
                    val chk = EmergencyPolicyAndReports.validateReceiptSubmission(receiptEt.text.toString())
                    if (!chk.passed) {
                        Toast.makeText(app, chk.reason, Toast.LENGTH_LONG).show()
                        return@buildPorcelainBtn
                    }
                    YumaoDb.get(app).insertLifeLedgerEntry(LedgerEntryType.FRAGMENT, LedgerCategory.REAL_LIFE, "紧急回执：$pendingReceipt", doneSlot = receiptEt.text.toString().trim())
                    YumaoPrefs.clearEmergencyPendingReceipt(app)
                    dismissGuardLockInternal()
                    showHardInterceptOverlay(app, pkgToPlay, appLabel, detail, silentFlipSec)
                })
            } else {
                val qRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, dp(ctx, 6), 0, dp(ctx, 6))
                }
                val pill1m = TextView(ctx).apply {
                    text = "紧急 1 分钟放松（统一收敛为 1 分钟 · 过期须交回执）"
                    gravity = Gravity.CENTER
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.WHITE)
                    setPadding(dp(ctx, 10), dp(ctx, 6), dp(ctx, 10), dp(ctx, 6))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(ctx, 999).toFloat()
                        setColor(Color.parseColor(PorcelainTokens.INK_PRIMARY))
                    }
                }
                qRow.addView(pill1m, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                emgBox.addView(qRow)

                val reasonEt = EditText(ctx).apply {
                    hint = "写清具体紧急事由（≥6字，过期后必须交回执）"
                    setTextColor(Color.parseColor(PorcelainTokens.INK_PRIMARY))
                    setHintTextColor(Color.parseColor(PorcelainTokens.INK_MUTED))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setPadding(dp(ctx, 8), dp(ctx, 6), dp(ctx, 8), dp(ctx, 6))
                }
                emgBox.addView(reasonEt)

                val holdBtn = TextView(ctx).apply {
                    text = "按住此条 10 秒按紧急条例启用（先写上面事由）"
                    gravity = Gravity.CENTER
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                    setPadding(dp(ctx, 8), dp(ctx, 8), dp(ctx, 8), dp(ctx, 8))
                }
                val holdBar = ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
                    max = 100
                    progress = 0
                    visibility = View.GONE
                }
                emgBox.addView(holdBtn)
                emgBox.addView(holdBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(ctx, 5)))

                val holdRunnable = object : Runnable {
                    override fun run() {
                        if (guardHoldStartMs <= 0L || guardLockView == null) return
                        val elapsedMs = System.currentTimeMillis() - guardHoldStartMs
                        holdBar.progress = (elapsedMs / 100L).toInt().coerceIn(0, 100)
                        val remSec = ((10_000L - elapsedMs + 999L) / 1000L).coerceAtLeast(0)
                        holdBtn.text = if (remSec > 0) "正在核验按住 ${remSec}s…" else "正在核准紧急放行…"
                        if (elapsedMs >= 10_000L) {
                            guardHoldStartMs = 0L
                            val rText = reasonEt.text.toString().trim()
                            val chk = EmergencyPolicyAndReports.checkEmergencyGrant(chosenKind, uUsed, oUsed, pendingReceipt, rText)
                            if (!chk.allowed) {
                                holdBar.visibility = View.GONE
                                holdBar.progress = 0
                                holdBtn.text = "核验未过：请先修改上方事由再按住"
                                Toast.makeText(app, chk.reason, Toast.LENGTH_LONG).show()
                                return
                            }
                            val grantMin = 1
                            val targetPkg = pkgToPlay.ifBlank { ProtectedAppPolicy.GEMINI_PACKAGE }
                            EntertainmentFreezeController.grantTimedPassForApp(app, targetPkg, appLabel, grantMin, "emergency", rText) { ok, msg ->
                                main.post {
                                    if (ok) {
                                        val untilMs = System.currentTimeMillis() + grantMin * 60_000L
                                        YumaoPrefs.incrementEmergencyUrgent10m(app, logicalDay)
                                        YumaoPrefs.setEmergencyPendingReceipt(app, "紧急 1m 放松：$rText", untilMs)
                                        YumaoPrefs.resetConsecutiveLockHits(app)
                                        YumaoPrefs.setSilentFlipUntilWallMs(app, 0L)
                                        YumaoDb.get(app).insertLifeLedgerEntry(LedgerEntryType.FRAGMENT, LedgerCategory.REAL_LIFE, "紧急 1m 放松启用", doneSlot = rText)
                                        LifeLedgerExporter.autoExportTodayAsync(app)
                                        dismissGuardLockInternal()
                                        showOrUpdateCapsule(app)
                                        Toast.makeText(app, "已放行 1 分钟放松（到期必交结果回执）", Toast.LENGTH_LONG).show()
                                    } else {
                                        holdBar.visibility = View.GONE
                                        holdBar.progress = 0
                                        holdBtn.text = "按住此条 10 秒按紧急条例启用（先写上面事由）"
                                        Toast.makeText(app, msg, Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        } else {
                            main.postDelayed(this, 100L)
                        }
                    }
                }
                activeHoldTicker = holdRunnable
                holdBtn.setOnTouchListener { _, ev ->
                    when (ev.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            guardHoldStartMs = System.currentTimeMillis()
                            holdBar.visibility = View.VISIBLE
                            holdBar.progress = 0
                            main.removeCallbacks(holdRunnable)
                            main.post(holdRunnable)
                            true
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            main.removeCallbacks(holdRunnable)
                            if (guardHoldStartMs > 0L) {
                                guardHoldStartMs = 0L
                                holdBar.progress = 0
                                holdBar.visibility = View.GONE
                                holdBtn.text = "按住此条 10 秒按紧急条例启用（先写上面事由）"
                            }
                            true
                        }
                        else -> false
                    }
                }
            }
            card.addView(emgBox)
        }
    }

    // ==================== 4. Isolated UserModalChannel Overlays (NEVER flash-dismissed!) ====================

    /** Option A Auto-Harvester Confirm Sheet: applies harvested Gemini 【语锚调度】 with 1 tap! */
    fun showHarvestConfirmOverlay(context: Context, order: GeminiDispatchOrder) {
        val app = context.applicationContext ?: context
        presentUserModal(app, tag = "harvest_${order.hashSignature()}", focusableInput = true) { ctx, card ->
            card.addView(makeHeaderBlock(ctx, R.drawable.ic_v10_verify, "#0D7D8C", "无障碍已自动捕获 Gemini 决定", "1 键执行动态调度？"))
            val summary = buildString {
                append("• 模式：${order.mode}\n")
                if (order.allowAppQuery.isNotBlank() && order.allowMinutes > 0) {
                    append("• 授权放行：${order.allowAppQuery} (${order.allowMinutes}m)\n")
                }
                if (order.focusAnchor12.isNotBlank()) {
                    append("• 胶囊12字焦点：${order.focusAnchor12}\n")
                }
                if (order.pullbackAfterMin > 0) {
                    append("• 自动拉回：${order.pullbackAfterMin} 分钟后\n")
                }
                if (order.verifyQuestion.isNotBlank()) {
                    append("• 到期追问：${order.verifyQuestion}\n")
                }
                if (order.tomorrowFirstStep.isNotBlank()) {
                    append("• 明日第1步：${order.tomorrowFirstStep}\n")
                }
                if (order.challengeCode.isNotBlank()) {
                    append("• 回传挑战码：${order.challengeCode}\n")
                }
            }.trim()
            card.addView(TextView(ctx).apply {
                text = summary
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_PRIMARY))
                setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
                background = GradientDrawable().apply {
                    cornerRadius = dp(ctx, 14).toFloat()
                    setColor(Color.parseColor("#EFF8F6"))
                }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(ctx, 10); bottomMargin = dp(ctx, 12) })

            card.addView(
                buildPorcelainBtn(ctx, "立即热更新生效并记住焦点", PorcelainTokens.INK_PRIMARY, "#FFFFFF") {
                    applyHarvestedOrder(app, order)
                    dismissUserModalInternal()
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 8) },
            )
            card.addView(
                buildPorcelainBtn(ctx, "提取最近排班文本入今日15m队列（弱API）", "#EEF3FC", PorcelainTokens.ACCENT_SAPPHIRE) {
                    val clip = runCatching {
                        (app.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)
                            ?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(app)?.toString().orEmpty()
                    }.getOrDefault("")
                    val candidate = if (clip.contains("15m") || clip.contains("切片") || clip.length > 30) clip else order.rawLine
                    YumaoApiAgent.parseGeminiReplyToRelaySlicesAsync(app, candidate) { parsed, note ->
                        main.post {
                            if (parsed.isNotEmpty()) {
                                val day = YumaoDb.todayKey()
                                val nowTs = System.currentTimeMillis()
                                val rows = parsed.mapIndexed { idx, p ->
                                    PlanSliceRow(
                                        id = "sl_harv_${nowTs.toString(36)}_$idx",
                                        day = day,
                                        title = p.title,
                                        durationMin = p.durationMin,
                                        workProfileCode = p.profileCode,
                                        orderIndex = idx,
                                        createdAt = nowTs + idx,
                                    )
                                }
                                YumaoDb.get(app).replaceTodaySlices(rows, day)
                            }
                            Toast.makeText(app, note, Toast.LENGTH_LONG).show()
                        }
                    }
                    applyHarvestedOrder(app, order)
                    dismissUserModalInternal()
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 8) },
            )
            card.addView(
                buildPorcelainBtn(ctx, "忽略这条消息（不应用）", "#F5F6F8", PorcelainTokens.INK_SECONDARY) {
                    YumaoPrefs.setLastHarvestedOrderHash(app, order.hashSignature())
                    AnchorA11yService.pendingHarvestedOrder = null
                    dismissUserModalInternal()
                },
            )
        }
    }

    fun applyHarvestedOrder(app: Context, order: GeminiDispatchOrder) {
        val db = YumaoDb.get(app)
        YumaoPrefs.setLastHarvestedOrderHash(app, order.hashSignature())
        AnchorA11yService.pendingHarvestedOrder = null
        YumaoPrefs.setActiveDynamicContractJson(app, GeminiBridgeParser.encodeDispatchOrder(order))
        val activeCh = YumaoPrefs.activeChallengeState(app)
        var challengeVerdictNote = ""
        if (order.challengeCode.isNotBlank() && activeCh != null) {
            val nowMs = System.currentTimeMillis()
            val vRes = ChallengeTaintEngine.validateAndBurnCode(
                state = activeCh,
                submittedCode = order.challengeCode,
                burnedCodes = YumaoPrefs.burnedChallengeCodes(app),
                nowWallMs = nowMs,
            )
            if (vRes.valid && vRes.bonusEligible) {
                YumaoPrefs.markChallengeCodeBurned(app, activeCh.code)
                YumaoPrefs.setActiveChallengeState(app, null)
                YumaoPrefs.addBreakBankMinutes(app, 5)
                YumaoPrefs.addTodayEarnedTokenMin(app, YumaoDb.todayKey(nowMs), 5)
                challengeVerdictNote = "｜✅ 挑战码 ${activeCh.code} 核销 +5m"
            } else {
                YumaoPrefs.setActiveChallengeState(app, null)
                challengeVerdictNote = "｜⚠️ ${vRes.reason}"
            }
        }
        val cleanFocus = GeminiBridgeParser.sanitizeCorruptedAnchor(order.focusAnchor12)
        if (cleanFocus.isNotBlank()) {
            YumaoPrefs.setPinnedFocusAnchor12(app, cleanFocus)
        }
        if (order.tomorrowFirstStep.isNotBlank()) {
            val camp = db.activeCampaign()
            db.upsertCampaign(camp.copy(tomorrowFirstStep = order.tomorrowFirstStep), makeActive = true)
        }
        when {
            order.mode.contains("残血") -> db.updateEnergyMode(EnergyMode.LOW_BATTERY)
            order.mode.contains("外出") -> db.updateEnergyMode(EnergyMode.ERRAND_WORKDAY)
            order.mode.contains("专注") -> db.updateEnergyMode(EnergyMode.NORMAL_SPRINT)
        }
        var appliedNote = "模式=${order.mode}"
        if (order.allowAppQuery.isNotBlank() && order.allowMinutes > 0) {
            val resolved = resolveAppPackageByQuery(app, order.allowAppQuery)
            if (resolved != null) {
                val mins = order.allowMinutes.coerceIn(1, 45)
                if (order.mode.contains("互斥") || resolved.first in YumaoPrefs.studyToolPackages(app)) {
                    YumaoPrefs.setManualYieldUntilWallMs(app, System.currentTimeMillis() + mins * 60_000L)
                }
                EntertainmentFreezeController.grantTimedPassForApp(
                    app,
                    resolved.first,
                    resolved.second,
                    mins,
                    "gemini_dispatch",
                    order.focusAnchor12.ifBlank { order.mode },
                )
                appliedNote = "已放行 ${resolved.second} ${mins}m"
            }
        } else if (order.mode.contains("互斥") && order.pullbackAfterMin > 0) {
            YumaoPrefs.setManualYieldUntilWallMs(app, System.currentTimeMillis() + order.pullbackAfterMin.coerceIn(1, 90) * 60_000L)
        } else if (order.pullbackAfterMin > 0 && order.focusAnchor12.isNotBlank()) {
            MicroBlockService.startOrResume(app, order.pullbackAfterMin.coerceIn(5, 60), order.focusAnchor12)
        }
        YumaoPrefs.pushGeminiDecisionSummary(app, "${order.mode}:${order.focusAnchor12.ifBlank { appliedNote }}")
        db.logDispatchEvent(channel = "gemini_harvest", target = appliedNote, outcome = DispatchOutcome.COMPLETED, verdictText = "${order.rawLine}$challengeVerdictNote")
        LifeLedgerExporter.autoExportTodayAsync(app)
        showOrUpdateCapsule(app)
        Toast.makeText(app, "已执行 Gemini 调度：$appliedNote$challengeVerdictNote", Toast.LENGTH_LONG).show()
    }

    private fun resolveAppPackageByQuery(app: Context, queryRaw: String): Pair<String, String>? {
        val q = queryRaw.trim().lowercase()
        if (q.isEmpty()) return null
        val aliasPkg = when {
            q.contains("b站") || q.contains("bili") -> "tv.danmaku.bili"
            q.contains("抖音") -> "com.ss.android.ugc.aweme"
            q.contains("小红书") -> "com.xingin.xhs"
            q.contains("知乎") -> "com.zhihu.android"
            q.contains("粉笔") -> "com.fenbi.android.servant"
            q.contains("idlefish") || q.contains("闲鱼") -> "com.taobao.idlefish"
            q.contains("美团") -> "com.sankuai.meituan"
            q.contains("淘宝") -> "com.taobao.taobao"
            else -> ""
        }
        val pm = app.packageManager
        if (aliasPkg.isNotEmpty()) {
            val lbl = runCatching {
                val ai = if (Build.VERSION.SDK_INT >= 33) pm.getApplicationInfo(aliasPkg, PackageManager.ApplicationInfoFlags.of(0))
                else @Suppress("DEPRECATION") pm.getApplicationInfo(aliasPkg, 0)
                pm.getApplicationLabel(ai).toString()
            }.getOrNull()
            if (lbl != null) return aliasPkg to lbl
        }
        val installed = runCatching {
            if (Build.VERSION.SDK_INT >= 33) pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
            else @Suppress("DEPRECATION") pm.getInstalledApplications(0)
        }.getOrDefault(emptyList())
        for (ai in installed) {
            val lbl = runCatching { pm.getApplicationLabel(ai).toString() }.getOrDefault("")
            if (ai.packageName.equals(q, ignoreCase = true) || lbl.lowercase().contains(q) || ai.packageName.lowercase().contains(q)) {
                return ai.packageName to lbl.ifBlank { ai.packageName }
            }
        }
        return null
    }

    /** Zero-Vacuum Next-Step Relay Modal after any focus block / break / study video ends! */
    fun showNextStepRelayOverlay(context: Context, completedLabel: String, rewardMin: Int = 0) {
        val app = context.applicationContext ?: context
        presentUserModal(app, tag = "next_relay_${completedLabel.hashCode()}", focusableInput = true) { ctx, card ->
            val bank = YumaoPrefs.breakBankBalanceMin(app)
            val badge = if (rewardMin > 0) "本棒完工入账 +${rewardMin}m（余 ${bank}m）" else "阶段结束 · 零真空下一棒接力"
            card.addView(makeHeaderBlock(ctx, R.drawable.ic_v10_now, PorcelainTokens.SIGNAL_SAGE, badge, completedLabel.ifBlank { "下一步干什么？" }))
            card.addView(TextView(ctx).apply {
                text = "防空白断档：不要空手回桌面。选 1 棒立刻续上，或找 Gemini 定新策略："
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                setPadding(0, dp(ctx, 8), 0, dp(ctx, 12))
            })

            val anchor = YumaoPrefs.pinnedFocusAnchor12(app).ifBlank { "继续当前主线推进" }
            card.addView(
                buildPorcelainBtn(ctx, "续跑 15 分钟：「$anchor」", PorcelainTokens.INK_PRIMARY, "#FFFFFF") {
                    MicroBlockService.startOrResume(app, 15, anchor)
                    dismissUserModalInternal()
                    runCatching {
                        app.startActivity(Intent(app, FocusLockActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            putExtra(FocusLockActivity.EXTRA_GOAL_LABEL, anchor)
                            putExtra(FocusLockActivity.EXTRA_START_DURATION_MIN, 15)
                        })
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 7) },
            )
            card.addView(
                buildPorcelainBtn(ctx, "找 Gemini 定下一棒 / 汇报刚才产出", "#EEF3FC", PorcelainTokens.ACCENT_SAPPHIRE) {
                    dismissUserModalInternal()
                    GeminiLiveProbe.copyContextAndLaunchGemini(app, "刚结束「$completedLabel」，请给下一棒 12字焦点")
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 7) },
            )
            val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(
                buildPorcelainBtn(ctx, "看网课(自动互斥)", "#EFF8F3", PorcelainTokens.SIGNAL_SAGE) {
                    YumaoPrefs.setManualYieldUntilWallMs(app, System.currentTimeMillis() + 35 * 60_000L)
                    dismissUserModalInternal()
                    showOrUpdateCapsule(app)
                    Toast.makeText(app, "已开启 35m 网课音频互斥，可直接看学习视频", Toast.LENGTH_SHORT).show()
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(ctx, 6) },
            )
            row.addView(
                buildPorcelainBtn(ctx, "唤醒随行视界", "#FFFFFF", PorcelainTokens.INK_PRIMARY) {
                    dismissUserModalInternal()
                    AnchorA11yService.triggerGuidedVisionShortcut(app)
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            card.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 7) })

            card.addView(
                buildPorcelainBtn(ctx, "先填 1 张微报/刷 5 题攒时间", "#F5F6F8", PorcelainTokens.INK_SECONDARY) {
                    dismissUserModalInternal()
                    showMicroReportHubOverlay(app)
                },
            )
        }
    }

    /** P1 Morning Ignition Modal: yesterday's locked first step + 3-gear energy switch + Live start! */
    fun showMorningIgnitionOverlay(context: Context) {
        val app = context.applicationContext ?: context
        val logicalDay = DayLifecycleEngine.logicalDayKey(System.currentTimeMillis())
        presentUserModal(app, tag = "morning_$logicalDay", focusableInput = true) { ctx, card ->
            val db = YumaoDb.get(app)
            val camp = db.activeCampaign()
            val seedStep = YumaoPrefs.pinnedFocusAnchor12(app)
                .ifBlank { camp.tomorrowFirstStep }
                .ifBlank { "先开随行视界定今天第1步" }
            card.addView(makeHeaderBlock(ctx, R.drawable.ic_v10_now, PorcelainTokens.ACCENT_SAPPHIRE, "P1 · 晨间点火 ($logicalDay)", "接住昨晚起手，不靠早晨硬想"))
            card.addView(TextView(ctx).apply {
                text = "预设起手：$seedStep\n选一下现在精力电量，语锚立刻调整今日切块难度："
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                setPadding(0, dp(ctx, 8), 0, dp(ctx, 10))
            })

            val eRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            var selectedMode = camp.energyMode
            val btns = ArrayList<Pair<EnergyMode, TextView>>()
            fun syncEnergyPills() {
                btns.forEach { (m, v) ->
                    val act = m == selectedMode
                    v.setTextColor(if (act) Color.WHITE else Color.parseColor(PorcelainTokens.INK_PRIMARY))
                    v.background = GradientDrawable().apply {
                        cornerRadius = dp(ctx, 12).toFloat()
                        setColor(Color.parseColor(if (act) PorcelainTokens.INK_PRIMARY else "#F0F2F7"))
                    }
                }
            }
            EnergyMode.entries.forEachIndexed { i, m ->
                val b = TextView(ctx).apply {
                    text = m.label
                    gravity = Gravity.CENTER
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(dp(ctx, 8), dp(ctx, 9), dp(ctx, 8), dp(ctx, 9))
                    setOnClickListener { selectedMode = m; syncEnergyPills() }
                }
                btns.add(m to b)
                eRow.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (i < EnergyMode.entries.size - 1) marginEnd = dp(ctx, 6)
                })
            }
            syncEnergyPills()
            card.addView(eRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 12) })

            card.addView(
                buildPorcelainBtn(ctx, "确认电量并一键唤起随行视界开工", PorcelainTokens.INK_PRIMARY, "#FFFFFF") {
                    db.updateEnergyMode(selectedMode)
                    val nowMs = System.currentTimeMillis()
                    YumaoPrefs.markMorningIgnitedToday(app, logicalDay)
                    val anchor12 = EmergencyPolicyAndReports.buildShortAnchor12(seedStep)
                    YumaoPrefs.setPinnedFocusAnchor12(app, anchor12)
                    RefreezeAlarmReceiver.scheduleStillWorkingCheckAlarm(app, anchor12, nowMs)
                    dismissUserModalInternal()
                    showOrUpdateCapsule(app)
                    AnchorA11yService.triggerGuidedVisionShortcut(app)
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 7) },
            )
            card.addView(
                buildPorcelainBtn(ctx, "带昨日滚存进 Gemini 排今日策略", "#EEF3FC", PorcelainTokens.ACCENT_SAPPHIRE) {
                    db.updateEnergyMode(selectedMode)
                    YumaoPrefs.markMorningIgnitedToday(app, logicalDay)
                    dismissUserModalInternal()
                    GeminiLiveProbe.copyContextAndLaunchGemini(app, "早安P1点火：现在电量=${selectedMode.label}，请求定今日第1棒【语锚调度】")
                },
            )
        }
    }

    /** P3 Idle Retro-Capture Modal (>=35m off-screen return attribution). */
    fun showIdleRetroCaptureOverlay(context: Context, awayMin: Int) {
        val app = context.applicationContext ?: context
        presentUserModal(app, tag = "idle_${awayMin}_${System.currentTimeMillis() / 60_000L}", focusableInput = true) { ctx, card ->
            card.addView(makeHeaderBlock(ctx, R.drawable.ic_v10_fragment, PorcelainTokens.WARN_AMBER, "P3 · 离屏已达 ${awayMin} 分钟", "刚才这段离线时间怎么归因？"))
            card.addView(TextView(ctx).apply {
                text = "不冤枉线下学习/出门办事，也不放过无感走神。点 1 下记入真实账本："
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                setPadding(0, dp(ctx, 8), 0, dp(ctx, 12))
            })

            card.addView(
                buildPorcelainBtn(ctx, "线下看书 / 刷纸质题 / 办正事（补计 +${minOf(awayMin, 60)}m 正事）", "#EFF8F3", PorcelainTokens.SIGNAL_SAGE) {
                    val credit = awayMin.coerceIn(10, 60)
                    YumaoDb.get(app).insertLifeLedgerEntry(LedgerEntryType.VERIFY_10M, LedgerCategory.STUDY, "线下追认 ${credit}m", durationMin = credit)
                    YumaoPrefs.addBreakBankMinutes(app, 3)
                    LifeLedgerExporter.autoExportTodayAsync(app)
                    dismissUserModalInternal()
                    Toast.makeText(app, "已补录线下正事 ${credit}m（+3m 存款）", Toast.LENGTH_SHORT).show()
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 7) },
            )
            card.addView(
                buildPorcelainBtn(ctx, "只是正常吃饭 / 休息 / 通勤", "#FFFFFF", PorcelainTokens.INK_PRIMARY) {
                    dismissUserModalInternal()
                    showNextStepRelayOverlay(app, "刚休息恢复完毕，准备起手", 0)
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 7) },
            )
            card.addView(
                buildPorcelainBtn(ctx, "发呆/拖延走神了 · 立刻 10m 破冰 + 开随行视界", PorcelainTokens.INK_PRIMARY, "#FFFFFF") {
                    val anchor = YumaoPrefs.pinnedFocusAnchor12(app).ifBlank { "10m破冰启动" }
                    MicroBlockService.startOrResume(app, 10, anchor)
                    dismissUserModalInternal()
                    AnchorA11yService.triggerGuidedVisionShortcut(app)
                },
            )
        }
    }

    /** P4b Midday Recalibration Modal (counters the 50% afternoon decay pattern). */
    fun showMiddayRecalibrateOverlay(context: Context) {
        val app = context.applicationContext ?: context
        val logicalDay = DayLifecycleEngine.logicalDayKey(System.currentTimeMillis())
        presentUserModal(app, tag = "midday_$logicalDay", focusableInput = true) { ctx, card ->
            val db = YumaoDb.get(app)
            val usage = db.summarizeDays(1).firstOrNull()
            card.addView(makeHeaderBlock(ctx, R.drawable.ic_v10_radar, PorcelainTokens.ACCENT_SAPPHIRE, "P4 · 13:45 午后半日重校准", "用上午实测重置下午预期"))
            card.addView(TextView(ctx).apply {
                text = "今日实测：${usage?.toBriefLine() ?: "上午刚开机"}。\n如果上午只完成一半，绝不死扛旧计划——让 Gemini 直接砍出下午能落地的 1 棒："
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                setPadding(0, dp(ctx, 8), 0, dp(ctx, 12))
            })

            card.addView(
                buildPorcelainBtn(ctx, "喂上午账本给 Gemini 重排下午策略", PorcelainTokens.INK_PRIMARY, "#FFFFFF") {
                    YumaoPrefs.markMiddayRecalibratedToday(app, logicalDay)
                    dismissUserModalInternal()
                    GeminiLiveProbe.copyContextAndLaunchGemini(app, "午后P4重校准：请对照上午实测砍掉废计划，给出下午【语锚调度】")
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 7) },
            )
            card.addView(
                buildPorcelainBtn(ctx, "直接切「残血保底」开启 15m 下午微步", "#EFF8F3", PorcelainTokens.SIGNAL_SAGE) {
                    db.updateEnergyMode(EnergyMode.LOW_BATTERY)
                    YumaoPrefs.markMiddayRecalibratedToday(app, logicalDay)
                    val anchor = YumaoPrefs.pinnedFocusAnchor12(app).ifBlank { "下午15m微步" }
                    MicroBlockService.startOrResume(app, 15, anchor)
                    dismissUserModalInternal()
                    showOrUpdateCapsule(app)
                },
            )
        }
    }

    /** P5 Evening Wrap-Up ("Finish Day") Modal locking tomorrow's step & Obsidian backup. */
    fun showEveningWrapUpOverlay(context: Context) {
        val app = context.applicationContext ?: context
        val logicalDay = DayLifecycleEngine.logicalDayKey(System.currentTimeMillis())
        presentUserModal(app, tag = "evening_$logicalDay", focusableInput = true) { ctx, card ->
            val db = YumaoDb.get(app)
            val usage = db.summarizeDays(1).firstOrNull()
            val camp = db.activeCampaign()
            card.addView(makeHeaderBlock(ctx, R.drawable.ic_v10_archive, PorcelainTokens.ACCENT_SAPPHIRE, "P5 · 晚间封账与明日交接", "Finish Day · 为明天 P1 留好钩子"))
            card.addView(TextView(ctx).apply {
                text = "今日实测账本：${usage?.toBriefLine() ?: "今日数据"}\n在下方写 1 句明早睁眼只用 10 分钟就能动手的物理动作（如翻开某页/做某题）："
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                setPadding(0, dp(ctx, 8), 0, dp(ctx, 8))
            })

            val et = EditText(ctx).apply {
                setText(camp.tomorrowFirstStep)
                hint = "例：明早只打开粉笔做资料分析前 5 题"
                setTextColor(Color.parseColor(PorcelainTokens.INK_PRIMARY))
                setHintTextColor(Color.parseColor(PorcelainTokens.INK_MUTED))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                background = GradientDrawable().apply {
                    cornerRadius = dp(ctx, 12).toFloat()
                    setColor(Color.parseColor("#F5F6F8"))
                    setStroke(dp(ctx, 1), Color.argb(26, 24, 28, 38))
                }
                setPadding(dp(ctx, 12), dp(ctx, 9), dp(ctx, 12), dp(ctx, 9))
            }
            card.addView(et, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 10) })

            card.addView(
                buildPorcelainBtn(ctx, "封账归档 Obsidian 并锁死明早第 1 步（+5m）", PorcelainTokens.INK_PRIMARY, "#FFFFFF") {
                    val step = et.text.toString().trim().ifBlank { "明早打开语锚点1键开局" }
                    db.upsertCampaign(camp.copy(tomorrowFirstStep = step), makeActive = true)
                    YumaoPrefs.setPinnedFocusAnchor12(app, EmergencyPolicyAndReports.buildShortAnchor12(step))
                    YumaoPrefs.markEveningWrappedToday(app, logicalDay)
                    YumaoPrefs.markEveningSettlementDoneToday(app)
                    YumaoPrefs.addBreakBankMinutes(app, 5)
                    LifeLedgerExporter.autoExportTodayAsync(app)
                    dismissUserModalInternal()
                    showOrUpdateCapsule(app)
                    Toast.makeText(app, "已封账归档并锁好明早第1步（+5m存款）", Toast.LENGTH_SHORT).show()
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 7) },
            )
            card.addView(
                buildPorcelainBtn(ctx, "带今日总账进 Gemini 压缩记忆并定明早动作", "#EEF3FC", PorcelainTokens.ACCENT_SAPPHIRE) {
                    YumaoPrefs.markEveningWrappedToday(app, logicalDay)
                    dismissUserModalInternal()
                    GeminiLiveProbe.copyContextAndLaunchGemini(app, "晚间P5封账复盘：请帮我压缩今日成果，并用 【语锚调度】 写出明日=字段")
                },
            )
        }
    }

    /** Mandatory Post-Emergency Receipt Modal blocking future emergency quota until closed. */
    fun showEmergencyReceiptOverlay(context: Context, pendingLabel: String) {
        val app = context.applicationContext ?: context
        presentUserModal(app, tag = "receipt_${pendingLabel.hashCode()}", focusableInput = true) { ctx, card ->
            card.addView(makeHeaderBlock(ctx, R.drawable.ic_v10_verify, PorcelainTokens.SIGNAL_VERMILION, "紧急条例到点交账", "交清「$pendingLabel」结果"))
            card.addView(TextView(ctx).apply {
                text = "按条例规定：刚才紧急放行已结束。必须用 1 句话写清实际办成了什么或卡在哪（≥6字），才能恢复下次紧急配额："
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                setPadding(0, dp(ctx, 8), 0, dp(ctx, 10))
            })
            val et = EditText(ctx).apply {
                hint = "例：已联系上社区窗口，周四带身份证去办"
                setTextColor(Color.parseColor(PorcelainTokens.INK_PRIMARY))
                setHintTextColor(Color.parseColor(PorcelainTokens.INK_MUTED))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                minLines = 2
                background = GradientDrawable().apply {
                    cornerRadius = dp(ctx, 12).toFloat()
                    setColor(Color.parseColor("#F5F6F8"))
                    setStroke(dp(ctx, 1), Color.argb(26, 24, 28, 38))
                }
                setPadding(dp(ctx, 12), dp(ctx, 9), dp(ctx, 12), dp(ctx, 9))
            }
            card.addView(et, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 10) })
            card.addView(
                buildPorcelainBtn(ctx, "提交回执并接入下一棒", PorcelainTokens.INK_PRIMARY, "#FFFFFF") {
                    val raw = et.text.toString().trim()
                    val chk = EmergencyPolicyAndReports.validateReceiptSubmission(raw)
                    if (!chk.passed) {
                        Toast.makeText(app, chk.reason, Toast.LENGTH_LONG).show()
                        return@buildPorcelainBtn
                    }
                    YumaoDb.get(app).insertLifeLedgerEntry(LedgerEntryType.FRAGMENT, LedgerCategory.REAL_LIFE, "紧急回执：$pendingLabel", doneSlot = raw)
                    YumaoPrefs.clearEmergencyPendingReceipt(app)
                    LifeLedgerExporter.autoExportTodayAsync(app)
                    dismissUserModalInternal()
                    showNextStepRelayOverlay(app, "刚核销：$pendingLabel", 0)
                },
            )
        }
    }

    /** High-Density 4 Structured Micro-Reports + 5Q Quiz Hub Modal (replaces empty low-value popups). */
    fun showMicroReportHubOverlay(context: Context, selectedKind: MicroReportKind = MicroReportKind.ERRAND_STOP_LOSS) {
        val app = context.applicationContext ?: context
        presentUserModal(app, tag = "micro_report_${selectedKind.code}", focusableInput = true) { ctx, card ->
            var activeKind = selectedKind
            card.addView(makeHeaderBlock(ctx, R.drawable.ic_v10_fragment, PorcelainTokens.SIGNAL_SAGE, "高密度结构化微报 · 奖励 +3~5m", "选一类认真填完，禁止敷衍"))

            val tabRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(ctx, 10), 0, dp(ctx, 8))
            }
            val label1Tv = TextView(ctx).apply { setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor(PorcelainTokens.INK_PRIMARY)) }
            val et1 = EditText(ctx).apply {
                setTextColor(Color.parseColor(PorcelainTokens.INK_PRIMARY))
                setHintTextColor(Color.parseColor(PorcelainTokens.INK_MUTED))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                background = GradientDrawable().apply { cornerRadius = dp(ctx, 11).toFloat(); setColor(Color.parseColor("#F5F6F8")); setStroke(dp(ctx, 1), Color.argb(26, 24, 28, 38)) }
                setPadding(dp(ctx, 11), dp(ctx, 9), dp(ctx, 11), dp(ctx, 9))
            }
            val label2Tv = TextView(ctx).apply { setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor(PorcelainTokens.INK_PRIMARY)) }
            val et2 = EditText(ctx).apply {
                setTextColor(Color.parseColor(PorcelainTokens.INK_PRIMARY))
                setHintTextColor(Color.parseColor(PorcelainTokens.INK_MUTED))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                background = GradientDrawable().apply { cornerRadius = dp(ctx, 11).toFloat(); setColor(Color.parseColor("#F5F6F8")); setStroke(dp(ctx, 1), Color.argb(26, 24, 28, 38)) }
                setPadding(dp(ctx, 11), dp(ctx, 9), dp(ctx, 11), dp(ctx, 9))
            }
            val submitBtn = TextView(ctx)

            val pillViews = ArrayList<Pair<MicroReportKind, TextView>>()
            fun syncKind() {
                pillViews.forEach { (k, v) ->
                    val on = k == activeKind
                    v.setTextColor(if (on) Color.WHITE else Color.parseColor(PorcelainTokens.INK_SECONDARY))
                    v.background = GradientDrawable().apply {
                        cornerRadius = dp(ctx, 999).toFloat()
                        setColor(Color.parseColor(if (on) PorcelainTokens.INK_PRIMARY else "#EEF0F5"))
                    }
                }
                label1Tv.text = activeKind.field1Label
                et1.hint = activeKind.field1Hint
                label2Tv.text = activeKind.field2Label
                et2.hint = activeKind.field2Hint
                submitBtn.text = "核验提交「${activeKind.title}」(+${activeKind.rewardMin}m)"
            }
            MicroReportKind.entries.forEachIndexed { idx, k ->
                val p = TextView(ctx).apply {
                    text = k.title.take(4)
                    gravity = Gravity.CENTER
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(dp(ctx, 6), dp(ctx, 5), dp(ctx, 6), dp(ctx, 5))
                    setOnClickListener { activeKind = k; syncKind() }
                }
                pillViews.add(k to p)
                tabRow.addView(p, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < MicroReportKind.entries.size - 1) marginEnd = dp(ctx, 4)
                })
            }
            card.addView(tabRow)
            card.addView(label1Tv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 4) })
            card.addView(et1, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 8) })
            card.addView(label2Tv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 4) })
            card.addView(et2, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 10) })

            submitBtn.apply {
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                setPadding(dp(ctx, 14), dp(ctx, 12), dp(ctx, 14), dp(ctx, 12))
                background = GradientDrawable().apply { cornerRadius = dp(ctx, 14).toFloat(); setColor(Color.parseColor(PorcelainTokens.INK_PRIMARY)) }
                setOnClickListener {
                    val res = EmergencyPolicyAndReports.validateStructuredReport(activeKind, et1.text.toString(), et2.text.toString())
                    if (!res.passed) {
                        Toast.makeText(app, res.feedback, Toast.LENGTH_LONG).show()
                        return@setOnClickListener
                    }
                    val db = YumaoDb.get(app)
                    YumaoPrefs.setPinnedFocusAnchor12(app, res.pinnedAnchor12)
                    db.insertLifeLedgerEntry(LedgerEntryType.VERIFY_10M, LedgerCategory.STUDY, res.pinnedAnchor12, doneSlot = res.formattedSummary, durationMin = 5)
                    db.saveMemory("mistake_tip", res.pinnedAnchor12, res.formattedSummary)
                    val newBal = YumaoPrefs.addBreakBankMinutes(app, res.rewardMinutes)
                    LifeLedgerExporter.autoExportTodayAsync(app)
                    dismissUserModalInternal()
                    showOrUpdateCapsule(app)
                    Toast.makeText(app, "核验通过 +${res.rewardMinutes}m（存款 ${newBal}m · 焦点已钉）", Toast.LENGTH_LONG).show()
                }
            }
            syncKind()
            card.addView(submitBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 7) })
            val rowB = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            rowB.addView(
                buildPorcelainBtn(ctx, "改去刷 5 道题 (+3m)", "#EFF8F3", PorcelainTokens.SIGNAL_SAGE) {
                    dismissUserModalInternal()
                    runCatching {
                        app.startActivity(Intent(app, QuizGateActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            putExtra(QuizGateActivity.EXTRA_TARGET_COUNT, 5)
                        })
                    }
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(ctx, 6) },
            )
            rowB.addView(
                buildPorcelainBtn(ctx, "关闭", "#F5F6F8", PorcelainTokens.INK_SECONDARY) { dismissUserModalInternal() },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            card.addView(rowB)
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

        presentUserModal(app, tag = tagKey, focusableInput = true) { ctx, card ->
            card.addView(
                makeHeaderBlock(
                    ctx,
                    R.drawable.ic_v10_fragment,
                    PorcelainTokens.SIGNAL_SAGE,
                    badgeOverride.ifBlank { "激励轮盘 · 奖励 +${kind.rewardMin}m 存款" },
                    titleOverride.ifBlank { kind.title },
                ),
            )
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

            val et = ClaudeTheme.makeNoPasteEditText(
                ctx,
                false,
                when (kind) {
                    RewardModalKind.PLAN_SLICE_EDIT -> "例：整理妈妈社保材料核对 10 分钟"
                    RewardModalKind.INFO_RADAR_CAPTURE -> "例：已查明社保局周三下午可办，电话 12333"
                    RewardModalKind.ONE_BOX_VERIFY -> "写一段刚才推进了什么（≥10字）"
                    RewardModalKind.PROACTIVE_QA -> "1 句话直接回答上面的问题"
                    RewardModalKind.FORCE_GEMINI_HANDOFF -> "带去问 Gemini 的一句卡点描述（可留空直跳）"
                },
            ).apply {
                minLines = 2
            }
            card.addView(et, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 10) })

            card.addView(
                buildPorcelainBtn(ctx, "确认提交并领取 +${kind.rewardMin}m 存款", PorcelainTokens.INK_PRIMARY, "#FFFFFF") {
                    val txt = et.text.toString().trim()
                    if (kind == RewardModalKind.FORCE_GEMINI_HANDOFF) {
                        if (txt.isNotEmpty()) {
                            db.insertLifeLedgerEntry(LedgerEntryType.FRAGMENT, LedgerCategory.THOUGHT, txt.take(40), doneSlot = txt)
                        }
                        YumaoPrefs.addBreakBankMinutes(app, kind.rewardMin)
                        dismissUserModalInternal()
                        GeminiLiveProbe.copyContextAndLaunchGemini(app, txt.ifBlank { "轮盘接入外脑对齐" })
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
                            YumaoPrefs.setPinnedFocusAnchor12(app, EmergencyPolicyAndReports.buildShortAnchor12(txt))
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
                        }
                    }
                    val bal = YumaoPrefs.addBreakBankMinutes(app, kind.rewardMin)
                    LifeLedgerExporter.autoExportTodayAsync(app)
                    dismissUserModalInternal()
                    showOrUpdateCapsule(app)
                    Toast.makeText(app, "已入账 +${kind.rewardMin}m（存款余 ${bal}m）", Toast.LENGTH_SHORT).show()
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 7) },
            )
            val rowB = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            rowB.addView(
                buildPorcelainBtn(ctx, "改填结构化微报 / 刷题", "#EEF3FC", PorcelainTokens.ACCENT_SAPPHIRE) {
                    showMicroReportHubOverlay(app)
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(ctx, 6) },
            )
            rowB.addView(
                buildPorcelainBtn(ctx, "先跳过", "#F5F6F8", PorcelainTokens.INK_SECONDARY) { dismissUserModalInternal() },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            card.addView(rowB)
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

    /**
     * V13 Breakthrough 1: 5-Minute Still-Working ("回马枪") Verification Modal after Morning/Break-Ice unlock.
     */
    fun showStillWorkingCheckOverlay(context: Context, anchorTask: String) {
        val app = context.applicationContext ?: context
        presentGuardLock(app, tag = "still_working_5m", stickyNoAutoDismiss = true, consumeBackKey = true, focusableInput = true) { ctx, card ->
            card.addView(makeHeaderBlock(ctx, R.drawable.ic_v10_shield, PorcelainTokens.SIGNAL_VERMILION, "5 分钟回马枪核查", "确认你没有关掉弹窗又发呆"))
            card.addView(TextView(ctx).apply {
                text = "目标起手：「$anchorTask」\n用 10 秒写下你此刻真实推进到了哪一步（禁粘贴，可用语音），或输入书桌视觉码 ${YumaoPrefs.deskAnchorCodeToken(app)} 直接过关。"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                setPadding(0, dp(ctx, 8), 0, dp(ctx, 10))
            })
            val et = ClaudeTheme.makeNoPasteEditText(ctx, false, "写此刻正在做的页码/步骤，或输书桌码 ${YumaoPrefs.deskAnchorCodeToken(app)}").apply {
                minLines = 2
            }
            card.addView(et, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 10) })
            card.addView(
                buildPorcelainBtn(ctx, "确认仍在推进（入账 +5m 起步币）", PorcelainTokens.SIGNAL_SAGE, "#FFFFFF") {
                    val raw = et.text.toString().trim()
                    val cfg = DeskAnchorConfig(YumaoPrefs.deskAnchorNfcUid(app), YumaoPrefs.deskAnchorCodeToken(app))
                    val deskMatch = ProactiveEscalatorEngine.verifyDeskCodeAndPhoto(cfg, raw, hasFreshPhoto = false).unlocked
                    if (!deskMatch && raw.length < 6) {
                        Toast.makeText(app, "请写 ≥6 字具体实推进度，或输入书桌码 ${cfg.deskCodeToken}", Toast.LENGTH_SHORT).show()
                        return@buildPorcelainBtn
                    }
                    val now = System.currentTimeMillis()
                    val day = YumaoDb.todayKey(now)
                    YumaoPrefs.stillWorkingCheckState(app)?.let {
                        YumaoPrefs.setStillWorkingCheckState(app, it.copy(completed = true))
                    }
                    YumaoPrefs.clearEscalationState(app, now)
                    RefreezeAlarmReceiver.cancelEscalationTick(app)
                    YumaoPrefs.addBreakBankMinutes(app, ProactiveEscalatorEngine.DESK_START_BONUS_MIN)
                    YumaoPrefs.addTodayEarnedTokenMin(app, day, ProactiveEscalatorEngine.DESK_START_BONUS_MIN)
                    YumaoDb.get(app).logDispatchEvent("still_working_5m", anchorTask, DispatchOutcome.COMPLETED, bankDeltaMin = 5, verdictText = raw, nowWallMs = now)
                    dismissGuardLockInternal()
                    showOrUpdateCapsule(app)
                    Toast.makeText(app, "✓ 5m回马枪通过！入账 +5m 启动奖", Toast.LENGTH_LONG).show()
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 7) },
            )
            card.addView(
                buildPorcelainBtn(ctx, "还没动手 -> 立刻锁进 15m 切片", PorcelainTokens.INK_PRIMARY, "#FFFFFF") {
                    YumaoPrefs.stillWorkingCheckState(app)?.let {
                        YumaoPrefs.setStillWorkingCheckState(app, it.copy(completed = true))
                    }
                    YumaoPrefs.clearEscalationState(app, System.currentTimeMillis())
                    MicroBlockService.startOrResume(app, 15, anchorTask.take(24))
                    dismissGuardLockInternal()
                    app.startActivity(Intent(app, FocusLockActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        putExtra(FocusLockActivity.EXTRA_START_DURATION_MIN, 15)
                        putExtra(FocusLockActivity.EXTRA_GOAL_LABEL, anchorTask.take(24))
                    })
                },
            )
            et.requestFocus()
        }
    }

    /**
     * V13 Quick Frictionless Inbox Dump (+1m earned token when substantive >=10 chars).
     */
    fun showQuickInboxDumpOverlay(context: Context) {
        val app = context.applicationContext ?: context
        presentUserModal(app, tag = "quick_inbox_dump", focusableInput = true) { ctx, card ->
            card.addView(makeHeaderBlock(ctx, R.drawable.ic_v10_fragment, PorcelainTokens.SIGNAL_SAGE, "信息收集部 · 零阻力入库", "丢 1 条碎碎念 (+1m 休息代币)"))
            card.addView(TextView(ctx).apply {
                text = "任何念头、卡点、72h 待查事项直接语音口述或输入：满 10 个实质字且间隔 ≥2m 自动奖 +1m（日上限 10m），不打断手头主线。"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                setPadding(0, dp(ctx, 8), 0, dp(ctx, 10))
            })
            var cat = LedgerCategory.THOUGHT
            val catRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, dp(ctx, 8)) }
            val pills = ArrayList<Pair<LedgerCategory, TextView>>()
            LedgerCategory.entries.forEachIndexed { i, c ->
                val p = TextView(ctx).apply {
                    text = c.label
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    typeface = ClaudeTheme.thickTitleTypeface()
                    setPadding(dp(ctx, 9), dp(ctx, 5), dp(ctx, 9), dp(ctx, 5))
                    setOnClickListener {
                        cat = c
                        pills.forEach { (cc, tv) ->
                            val sel = cc == cat
                            tv.setTextColor(if (sel) Color.WHITE else Color.parseColor(PorcelainTokens.INK_SECONDARY))
                            tv.background = GradientDrawable().apply {
                                cornerRadius = dp(ctx, 999).toFloat()
                                setColor(Color.parseColor(if (sel) PorcelainTokens.SIGNAL_SAGE else "#EEF0F5"))
                            }
                        }
                    }
                }
                pills.add(c to p)
                catRow.addView(p, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    if (i < LedgerCategory.entries.size - 1) marginEnd = dp(ctx, 5)
                })
            }
            pills.first().second.performClick()
            card.addView(catRow)

            val et = ClaudeTheme.makeNoPasteEditText(ctx, false, "例：明天下午3点前要给妈妈医保局打电话确认缴费年限").apply {
                minLines = 3
            }
            card.addView(et, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 10) })
            val btns = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            btns.addView(
                buildPorcelainBtn(ctx, "存档并领代币", PorcelainTokens.INK_PRIMARY, "#FFFFFF") {
                    val txt = et.text.toString().trim()
                    if (txt.isEmpty()) {
                        Toast.makeText(app, "请先口述或写下内容", Toast.LENGTH_SHORT).show()
                        return@buildPorcelainBtn
                    }
                    val now = System.currentTimeMillis()
                    val day = YumaoDb.todayKey(now)
                    val db = YumaoDb.get(app)
                    db.saveMemory("fragment", txt.take(36), txt)
                    db.insertLifeLedgerEntry(LedgerEntryType.FRAGMENT, cat, txt.take(40), doneSlot = txt, nowWallMs = now)
                    val dec = RelayQueueAndNegotiator.evaluateFragmentReward(
                        rawText = txt,
                        todayFragmentRewardMin = YumaoPrefs.todayFragmentRewardMin(app, day),
                        lastFragmentRewardWallMs = YumaoPrefs.lastFragmentRewardWallMs(app),
                        nowWallMs = now,
                    )
                    if (dec.eligible) {
                        YumaoPrefs.addTodayFragmentRewardMin(app, day, dec.rewardMin, now)
                        YumaoPrefs.addTodayEarnedTokenMin(app, day, dec.rewardMin)
                        YumaoPrefs.addBreakBankMinutes(app, dec.rewardMin)
                    }
                    YumaoApiAgent.autoTagInboxFragmentAsync(app, txt) { tag ->
                        if (tag != null && tag.isRisk72h) {
                            db.addRealWorldTask(tag.summary, firstStepOverride = tag.firstStep.ifBlank { txt.take(28) })
                        }
                    }
                    LifeLedgerExporter.autoExportTodayAsync(app)
                    dismissUserModalInternal()
                    showOrUpdateCapsule(app)
                    Toast.makeText(app, dec.reason, Toast.LENGTH_LONG).show()
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f).apply { marginEnd = dp(ctx, 8) },
            )
            btns.addView(
                buildPorcelainBtn(ctx, "取消", "#F5F6F8", PorcelainTokens.INK_SECONDARY) { dismissUserModalInternal() },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.7f),
            )
            card.addView(btns)
            et.requestFocus()
        }
    }

    /**
     * V13 Breakthrough 4: Bounded Plan Negotiator Modal (strictly 3 legal ops, hard-blocked against 0-core or entertainment).
     */
    fun showBoundedNegotiatorOverlay(context: Context, onUpdated: (() -> Unit)? = null) {
        val app = context.applicationContext ?: context
        val db = YumaoDb.get(app)
        val slices = db.ensureDefaultTodaySlicesIfEmpty()
        val open = slices.filter { it.status != "done" }
        val target = open.firstOrNull()
        presentUserModal(app, tag = "bounded_negotiator", focusableInput = true) { ctx, card ->
            card.addView(makeHeaderBlock(ctx, R.drawable.ic_v10_slice, PorcelainTokens.ACCENT_SAPPHIRE, "有界计划协商器 · 防大模型顺从", "仅限 3 种合法调整，绝不清零主线"))
            if (target == null) {
                card.addView(TextView(ctx).apply {
                    text = "今日队列暂无待调切片，请先点「找 Gemini 统筹排班」补充接力队列。"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                    setPadding(0, dp(ctx, 10), 0, dp(ctx, 12))
                })
                card.addView(buildPorcelainBtn(ctx, "关闭", "#F5F6F8", PorcelainTokens.INK_PRIMARY) { dismissUserModalInternal() })
                return@presentUserModal
            }
            card.addView(TextView(ctx).apply {
                text = "当前第1棒：「${target.title}」(${target.durationMin}m)\n请选择唯一合法改判动作（学习窗禁止改成刷娱乐或设为0m）："
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                setPadding(0, dp(ctx, 8), 0, dp(ctx, 10))
            })
            val noteEt = ClaudeTheme.makeNoPasteEditText(ctx, false, "若选「突发急事替换」，写明：事务名称（例：去医院拿化验单）")
            val ddlEt = ClaudeTheme.makeNoPasteEditText(ctx, false, "急事死线时限（例：16:30前）")
            card.addView(noteEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 6) })
            card.addView(ddlEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 10) })

            val second = open.getOrNull(1)
            card.addView(
                buildPorcelainBtn(
                    ctx,
                    if (second != null) "① 调换顺序：改先做「${second.title.take(12)}」" else "① 调换顺序（需至少2块切片）",
                    "#EEF3FC",
                    PorcelainTokens.ACCENT_SAPPHIRE,
                ) {
                    val v = RelayQueueAndNegotiator.negotiatePlan(
                        slices,
                        NegotiationRequest(LegalNegotiationOp.SWAP_ORDER, target.id, swapWithSliceId = second?.id.orEmpty()),
                    )
                    Toast.makeText(app, v.reason, Toast.LENGTH_LONG).show()
                    if (v.allowed) {
                        db.replaceTodaySlices(v.updatedSlices)
                        dismissUserModalInternal()
                        onUpdated?.invoke()
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 7) },
            )
            card.addView(
                buildPorcelainBtn(ctx, "② 降阶为 10m 最小微步（保留主线防卡死）", "#EFF8F3", PorcelainTokens.SIGNAL_SAGE) {
                    val v = RelayQueueAndNegotiator.negotiatePlan(
                        slices,
                        NegotiationRequest(
                            LegalNegotiationOp.DOWNSCALE_MICRO,
                            target.id,
                            downscaledMin = 10,
                            downscaledTitle = noteEt.text.toString().trim().ifBlank { target.title },
                        ),
                    )
                    Toast.makeText(app, v.reason, Toast.LENGTH_LONG).show()
                    if (v.allowed) {
                        db.replaceTodaySlices(v.updatedSlices)
                        dismissUserModalInternal()
                        onUpdated?.invoke()
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 7) },
            )
            card.addView(
                buildPorcelainBtn(ctx, "③ 突发急事合法替换（强制死线 + 事后回执）", "#FFF3EE", PorcelainTokens.SIGNAL_VERMILION) {
                    val v = RelayQueueAndNegotiator.negotiatePlan(
                        slices,
                        NegotiationRequest(
                            LegalNegotiationOp.SUBSTITUTE_URGENT,
                            target.id,
                            urgentTitle = noteEt.text.toString().trim(),
                            urgentDeadline = ddlEt.text.toString().trim(),
                        ),
                    )
                    Toast.makeText(app, v.reason, Toast.LENGTH_LONG).show()
                    if (v.allowed) {
                        db.replaceTodaySlices(v.updatedSlices)
                        if (v.requiresPostReceipt) {
                            YumaoPrefs.setEmergencyPendingReceipt(app, noteEt.text.toString().trim().take(24))
                        }
                        dismissUserModalInternal()
                        onUpdated?.invoke()
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 7) },
            )
            card.addView(
                buildPorcelainBtn(ctx, "带硬边界简报找 Gemini 联合商讨", PorcelainTokens.INK_PRIMARY, "#FFFFFF") {
                    dismissUserModalInternal()
                    GeminiLiveProbe.dispatchToGeminiViaRouter(
                        app,
                        ContextRouterKind.SCHEDULE_DISPATCH,
                        attachLatestScreenshot = false,
                        extraNote = "我在协商器里想调整「${target.title}」，卡点：${noteEt.text.toString().trim().ifBlank { "启动阻力高" }}",
                    )
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 7) },
            )
            card.addView(
                buildPorcelainBtn(ctx, "返回", "#F5F6F8", PorcelainTokens.INK_SECONDARY) { dismissUserModalInternal() },
            )
        }
    }

    /**
     * V13.1 Audited Mutual-Exclusion Gate (closes zero-cost 1-tap escape hole):
     * Auto-approves ONLY if a Tier 1 study app is genuinely playing media; otherwise requires >=6 chars concrete study declaration (max 25m).
     */
    fun showMutualYieldRequestOverlay(context: Context, onGranted: (() -> Unit)? = null) {
        val app = context.applicationContext ?: context
        val playingPkg = AnchorLiveNotifListener.activeMediaPkg
        val studyTools = YumaoPrefs.studyToolPackages(app)
        val now = System.currentTimeMillis()
        if (playingPkg.isNotBlank() && playingPkg in studyTools) {
            val title = AnchorLiveNotifListener.activeMediaTitle.ifBlank { playingPkg.substringAfterLast('.') }
            YumaoPrefs.setManualYieldUntilWallMs(app, now + 25 * 60_000L)
            YumaoDb.get(app).logDispatchEvent("mutual_yield", title, DispatchOutcome.COMPLETED, durationSec = 1500, verdictText = "系统检测到学习音频自动批 25m", nowWallMs = now)
            showOrUpdateCapsule(app)
            onGranted?.invoke()
            Toast.makeText(app, "✓ 检测到《${title.take(14)}》正在播放，自动批 25m 音频互斥", Toast.LENGTH_LONG).show()
            return
        }
        presentUserModal(app, tag = "mutual_yield_gate", focusableInput = true) { ctx, card ->
            card.addView(makeHeaderBlock(ctx, R.drawable.ic_v10_screen, "#0D7D8C", "互斥休眠核验门禁", "仅限真看网课或离线纸笔学习"))
            card.addView(TextView(ctx).apply {
                text = "取消零成本直接绕过：写清你要看哪一节网课/做哪套纸质题（≥6字，禁粘贴；最多批 25m）："
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                setPadding(0, dp(ctx, 8), 0, dp(ctx, 10))
            })
            val et = ClaudeTheme.makeNoPasteEditText(ctx, false, "例：看B站花生十三资料分析第4讲20分钟").apply { minLines = 2 }
            card.addView(et, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 10) })
            card.addView(
                buildPorcelainBtn(ctx, "登记并开启 25m 互斥休眠", PorcelainTokens.INK_PRIMARY, "#FFFFFF") {
                    val reason = et.text.toString().trim()
                    if (reason.length < 6) {
                        Toast.makeText(app, "请写清具体学习课名或纸笔动作（≥6字）", Toast.LENGTH_SHORT).show()
                        return@buildPorcelainBtn
                    }
                    val tNow = System.currentTimeMillis()
                    YumaoPrefs.setManualYieldUntilWallMs(app, tNow + 25 * 60_000L)
                    YumaoDb.get(app).logDispatchEvent("mutual_yield", reason.take(28), DispatchOutcome.COMPLETED, durationSec = 1500, verdictText = reason, nowWallMs = tNow)
                    LifeLedgerExporter.autoExportTodayAsync(app)
                    dismissUserModalInternal()
                    showOrUpdateCapsule(app)
                    onGranted?.invoke()
                    Toast.makeText(app, "已登记互斥休眠 25m：$reason", Toast.LENGTH_LONG).show()
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 7) },
            )
            card.addView(buildPorcelainBtn(ctx, "取消", "#F5F6F8", PorcelainTokens.INK_SECONDARY) { dismissUserModalInternal() })
            et.requestFocus()
        }
    }

    fun showProactiveRhythmOverlay(
        context: Context,
        title: String,
        subtitle: String,
        primaryLabel: String,
        secondaryLabel: String,
        targetQuizCount: Int = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QuizSprintVerificationEngine.DEFAULT_VERIFY_TARGET,
        isSliceClosure: Boolean = false,
    ) {
        val app = context.applicationContext ?: context
        presentUserModal(app, tag = "proactive_rhythm_nudge", focusableInput = false) { ctx, card ->
            card.addView(
                makeHeaderBlock(
                    ctx,
                    R.drawable.ic_v10_verify,
                    PorcelainTokens.ACCENT_SAPPHIRE,
                    title,
                    if (isSliceClosure) "到点主动收口 · 不留悬空烂尾" else "主动节拍官 · 直接开题唤醒",
                ),
            )
            card.addView(TextView(ctx).apply {
                text = subtitle
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(Color.parseColor(PorcelainTokens.INK_SECONDARY))
                setLineSpacing(dp(ctx, 3).toFloat(), 1.15f)
                setPadding(0, dp(ctx, 8), 0, dp(ctx, 12))
            })
            card.addView(
                buildPorcelainBtn(ctx, primaryLabel, PorcelainTokens.ACCENT_SAPPHIRE, "#FFFFFF") {
                    dismissUserModalInternal()
                    io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.QuizGateActivity.launchVerifySprint(
                        app,
                        targetCount = targetQuizCount,
                        anchorTitle = YumaoPrefs.pinnedFocusAnchor12(app),
                    )
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(ctx, 7)
                },
            )
            card.addView(
                buildPorcelainBtn(ctx, secondaryLabel, PorcelainTokens.INK_PRIMARY, "#FFFFFF") {
                    dismissUserModalInternal()
                    if (isSliceClosure) {
                        AnchorA11yService.armOwnTransitionGrace(2_200L)
                        app.startActivity(
                            Intent(app, io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.VerificationSubmitActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            },
                        )
                    } else {
                        val anchor = YumaoPrefs.pinnedFocusAnchor12(app).ifBlank { "10m破冰起手" }
                        io.github.ccch1mneyyy.dsh_app.fish.anchor.service.MicroBlockService.startOrResume(app, 10, anchor)
                        Toast.makeText(app, "▶ 已开启 10m 切片：$anchor", Toast.LENGTH_SHORT).show()
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(ctx, 7)
                },
            )
            card.addView(
                buildPorcelainBtn(ctx, "稍后处理", "#F4F1EA", PorcelainTokens.INK_SECONDARY) {
                    dismissUserModalInternal()
                },
            )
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
