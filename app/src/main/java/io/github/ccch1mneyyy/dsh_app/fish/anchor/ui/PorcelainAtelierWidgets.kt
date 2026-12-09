package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.animation.ValueAnimator
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CampaignHillMeta
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeCodeStatus
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeTaintEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EscalationStage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanSliceRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PorcelainTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * V13 Anti-Fluff 3.0 Input Box:
 * - Blocks `ACTION_PASTE` & clipboard paste insertion (>= 6 chars matching ClipboardManager).
 * - Preserves 100% compatibility with Doubao IME continuous voice dictation (speech text is NOT on clipboard).
 */
class NoPasteEditText(context: Context) : EditText(context) {
    private var suppressWatcher = false
    private var lastClipboardWarnMs = 0L
    private var lastClipboardCheckMs = 0L

    init {
        isLongClickable = true
        addTextChangedListener(object : TextWatcher {
            private var prevText = ""
            private var insertStart = 0
            private var insertLen = 0

            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
                if (!suppressWatcher) {
                    prevText = s?.toString().orEmpty()
                    insertStart = start
                    insertLen = after
                }
            }

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit

            override fun afterTextChanged(s: Editable?) {
                // V16.0.0 零卡顿防打断：正常拼音/豆包语音/短词组(<12字)绝对零 Binder 读取剪贴板，且 1.5s 节流
                if (suppressWatcher || s == null || insertLen < 12) return
                val now = System.currentTimeMillis()
                if (now - lastClipboardCheckMs < 1_500L) return
                lastClipboardCheckMs = now

                val inserted = runCatching {
                    val end = (insertStart + insertLen).coerceAtMost(s.length)
                    if (insertStart in 0..end) s.substring(insertStart, end) else ""
                }.getOrDefault("")
                if (inserted.length < 12) return
                val clipText = runCatching {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                }.getOrNull()
                if (ChallengeTaintEngine.detectClipboardPaste(inserted, clipText)) {
                    suppressWatcher = true
                    setText(prevText)
                    setSelection(prevText.length.coerceAtLeast(0))
                    suppressWatcher = false
                    notifyPasteBlocked()
                }
            }
        })
    }

    override fun onTextContextMenuItem(id: Int): Boolean {
        if (id == android.R.id.paste || id == android.R.id.pasteAsPlainText) {
            notifyPasteBlocked()
            return true
        }
        return super.onTextContextMenuItem(id)
    }

    private fun notifyPasteBlocked() {
        val now = System.currentTimeMillis()
        if (now - lastClipboardWarnMs > 1_200L) {
            lastClipboardWarnMs = now
            MotionKit.shakeError(this)
            Toast.makeText(context, "禁止粘贴整段套话过关（请手打或直接用豆包语音口述）", Toast.LENGTH_SHORT).show()
        }
    }
}

/**
 * V13 Watchmaker Ceramic Chronograph Dial:
 * - 60 radial micro ticks, animated Sage->Sapphire or Vermilion sweep arc, luminous jewel tip,
 *   large tabular monospace MM:SS readout, and embedded Challenge Code shield label.
 */
class ChronoArcDialView(context: Context) : View(context) {
    private val d = context.resources.displayMetrics.density
    private fun dpf(dp: Float): Float = dp * d

    private val wellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#EEF1F6")
    }
    private val wellRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpf(1.2f)
        color = Color.argb(26, 24, 28, 38)
    }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = dpf(1f)
        strokeCap = Paint.Cap.ROUND
    }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpf(7f)
        color = Color.argb(24, 24, 28, 38)
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpf(7.5f)
        strokeCap = Paint.Cap.ROUND
    }
    private val tipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = ClaudeTheme.monoBoldTypeface()
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 26f, context.resources.displayMetrics)
        color = Color.parseColor(PorcelainTokens.INK_PRIMARY)
    }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = ClaudeTheme.monoBoldTypeface()
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10.5f, context.resources.displayMetrics)
    }
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = ClaudeTheme.thickTitleTypeface()
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10.5f, context.resources.displayMetrics)
        color = Color.parseColor(PorcelainTokens.INK_MUTED)
    }

    private val oval = RectF()
    private var progressFraction = 0.0f
    private var targetFraction = 0.0f
    private var timeText = "15:00"
    private var challengeLabel = "待开切片"
    private var challengeStatus = ChallengeCodeStatus.CLEAN
    private var modeCaption = "接力就绪"
    private var anim: ValueAnimator? = null

    fun setState(
        timeDisplay: String,
        fraction: Float,
        codeText: String,
        status: ChallengeCodeStatus,
        caption: String,
        animate: Boolean = true,
    ) {
        timeText = timeDisplay
        challengeLabel = codeText
        challengeStatus = status
        modeCaption = caption
        val next = fraction.coerceIn(0.03f, 1f)
        anim?.cancel()
        if (!animate || !MotionKit.areAnimationsEnabled(context)) {
            progressFraction = next
            targetFraction = next
            invalidate()
            return
        }
        val start = progressFraction
        targetFraction = next
        anim = ValueAnimator.ofFloat(start, next).apply {
            duration = 320L
            interpolator = MotionKit.EASE_OUT_EXPO
            addUpdateListener {
                progressFraction = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = dpf(146f).toInt()
        setMeasuredDimension(resolveSize(size, widthMeasureSpec), resolveSize(size, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val outerR = (minOf(cx, cy) - dpf(4f)).coerceAtLeast(dpf(40f))
        val ringR = outerR - dpf(10f)

        canvas.drawCircle(cx, cy, outerR, wellPaint)
        canvas.drawCircle(cx, cy, outerR, wellRimPaint)

        for (i in 0 until 60) {
            val angle = i * (2.0 * PI / 60.0) - PI / 2.0
            val major = i % 5 == 0
            val tickLen = if (major) dpf(5.5f) else dpf(2.8f)
            tickPaint.color = if (major) Color.argb(72, 24, 28, 38) else Color.argb(28, 24, 28, 38)
            val rIn = outerR - dpf(2f) - tickLen
            val rOut = outerR - dpf(2f)
            canvas.drawLine(
                cx + rIn * cos(angle).toFloat(),
                cy + rIn * sin(angle).toFloat(),
                cx + rOut * cos(angle).toFloat(),
                cy + rOut * sin(angle).toFloat(),
                tickPaint,
            )
        }

        oval.set(cx - ringR, cy - ringR, cx + ringR, cy + ringR)
        canvas.drawArc(oval, 0f, 360f, false, trackPaint)

        val isTainted = challengeStatus == ChallengeCodeStatus.TAINTED
        val cStart = Color.parseColor(if (isTainted) PorcelainTokens.SIGNAL_VERMILION else PorcelainTokens.SIGNAL_SAGE)
        val cEnd = Color.parseColor(if (isTainted) PorcelainTokens.WARN_AMBER else PorcelainTokens.ACCENT_SAPPHIRE)
        arcPaint.shader = LinearGradient(cx - ringR, cy, cx + ringR, cy, cStart, cEnd, Shader.TileMode.CLAMP)
        val sweep = 360f * progressFraction.coerceIn(0.03f, 1f)
        canvas.drawArc(oval, -90f, sweep, false, arcPaint)

        val tipRad = Math.toRadians((-90f + sweep).toDouble())
        val tx = cx + ringR * cos(tipRad).toFloat()
        val ty = cy + ringR * sin(tipRad).toFloat()
        glowPaint.shader = RadialGradient(tx, ty, dpf(9f), Color.argb(110, Color.red(cStart), Color.green(cStart), Color.blue(cStart)), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawCircle(tx, ty, dpf(9f), glowPaint)
        canvas.drawCircle(tx, ty, dpf(3.2f), tipPaint)

        canvas.drawText(modeCaption, cx, cy - dpf(20f), subPaint)
        canvas.drawText(timeText, cx, cy + dpf(8f), timePaint)
        badgePaint.color = cStart
        canvas.drawText(challengeLabel, cx, cy + dpf(26f), badgePaint)
    }

    override fun onDetachedFromWindow() {
        anim?.cancel()
        super.onDetachedFromWindow()
    }
}

/**
 * Interactive Shape Up Hill Chart (Uphill 0-50% 破盲区 | Downhill 51-100% 猛推量, WIP<=2).
 */
class ShapeUpHillChartView(context: Context) : View(context) {
    private val d = context.resources.displayMetrics.density
    private fun dpf(dp: Float): Float = dp * d

    private val hillPath = Path()
    private val fillLeftPath = Path()
    private val fillRightPath = Path()
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpf(2.4f)
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor(PorcelainTokens.INK_PRIMARY)
    }
    private val crestPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpf(1f)
        color = Color.argb(65, 24, 28, 38)
        pathEffect = DashPathEffect(floatArrayOf(dpf(4f), dpf(4f)), 0f)
    }
    private val leftFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(26, 74, 111, 181)
    }
    private val rightFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(26, 46, 125, 91)
    }
    private val beadPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val beadRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpf(2f)
        color = Color.WHITE
    }
    private val tagBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(235, 255, 255, 255)
    }
    private val tagBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpf(1f)
        color = Color.argb(38, 24, 28, 38)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10.5f, context.resources.displayMetrics)
        typeface = ClaudeTheme.thickTitleTypeface()
        color = Color.parseColor(PorcelainTokens.INK_SECONDARY)
    }
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10f, context.resources.displayMetrics)
        typeface = ClaudeTheme.monoBoldTypeface()
        color = Color.parseColor(PorcelainTokens.INK_MUTED)
    }

    private var campaigns: List<CampaignHillMeta> = emptyList()
    private val beadPoints = ArrayList<Triple<CampaignHillMeta, Float, Float>>()
    var onCampaignTap: ((CampaignHillMeta) -> Unit)? = null

    fun setCampaigns(items: List<CampaignHillMeta>) {
        campaigns = items.filter { it.isActiveWip }.take(2)
        invalidate()
    }

    private fun hillY(t: Float, topY: Float, baseY: Float): Float {
        // Raised cosine hill centered at t=0.5: 0 at edges, 1 at crest
        val h = (1.0 - cos(t * 2.0 * PI)) / 2.0
        return baseY - (baseY - topY) * h.toFloat()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            resolveSize(dpf(300f).toInt(), widthMeasureSpec),
            resolveSize(dpf(152f).toInt(), heightMeasureSpec),
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val padL = dpf(16f)
        val padR = dpf(16f)
        val topY = dpf(30f)
        val baseY = height - dpf(32f)
        val chartW = (width - padL - padR).coerceAtLeast(40f)
        val midX = padL + chartW * 0.5f

        hillPath.reset()
        fillLeftPath.reset()
        fillRightPath.reset()
        fillLeftPath.moveTo(padL, baseY)
        fillRightPath.moveTo(midX, baseY)

        val steps = 48
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            val x = padL + chartW * t
            val y = hillY(t, topY, baseY)
            if (i == 0) hillPath.moveTo(x, y) else hillPath.lineTo(x, y)
            if (i <= steps / 2) fillLeftPath.lineTo(x, y)
            if (i >= steps / 2) fillRightPath.lineTo(x, y)
        }
        fillLeftPath.lineTo(midX, baseY)
        fillLeftPath.close()
        fillRightPath.lineTo(padL + chartW, baseY)
        fillRightPath.close()

        canvas.drawPath(fillLeftPath, leftFillPaint)
        canvas.drawPath(fillRightPath, rightFillPaint)
        canvas.drawLine(midX, topY - dpf(12f), midX, baseY + dpf(4f), crestPaint)
        canvas.drawPath(hillPath, strokePaint)

        subPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("▲ 上坡 · 破盲区 (0-50%)", padL, height - dpf(10f), subPaint)
        subPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("下坡 · 猛推量 (51-100%) ▼", padL + chartW, height - dpf(10f), subPaint)

        beadPoints.clear()
        val colors = intArrayOf(
            Color.parseColor(PorcelainTokens.ACCENT_SAPPHIRE),
            Color.parseColor(PorcelainTokens.SIGNAL_SAGE),
        )
        campaigns.forEachIndexed { idx, c ->
            val t = (c.hillPos.coerceIn(4, 96)) / 100f
            val x = padL + chartW * t
            val y = hillY(t, topY, baseY)
            beadPoints.add(Triple(c, x, y))

            beadPaint.color = colors[idx % colors.size]
            canvas.drawCircle(x, y, dpf(8f), beadPaint)
            canvas.drawCircle(x, y, dpf(8f), beadRingPaint)

            val shortName = "${c.name.take(7)} ${c.hillPos}%"
            val tw = labelPaint.measureText(shortName)
            val boxW = tw + dpf(12f)
            val boxH = dpf(20f)
            val bx = (x - boxW / 2f).coerceIn(padL, width - padR - boxW)
            val by = (if (idx == 0) y - dpf(30f) else y - dpf(52f)).coerceAtLeast(dpf(2f))
            val r = RectF(bx, by, bx + boxW, by + boxH)
            canvas.drawRoundRect(r, dpf(8f), dpf(8f), tagBgPaint)
            canvas.drawRoundRect(r, dpf(8f), dpf(8f), tagBorderPaint)
            labelPaint.textAlign = Paint.Align.LEFT
            canvas.drawText(shortName, bx + dpf(6f), by + dpf(14f), labelPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            val hit = beadPoints.minByOrNull { (_, x, y) -> hypot((event.x - x).toDouble(), (event.y - y).toDouble()) }
            if (hit != null && hypot((event.x - hit.second).toDouble(), (event.y - hit.third).toDouble()) < dpf(38f)) {
                onCampaignTap?.invoke(hit.first)
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}

/**
 * 15m Relay Timeline Track showing completed, active, and upcoming nodes.
 */
class RelayQueueStripView(context: Context) : View(context) {
    private val d = context.resources.displayMetrics.density
    private fun dpf(dp: Float): Float = dp * d

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = dpf(2f)
        color = Color.argb(30, 24, 28, 38)
    }
    private val nodePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpf(2f)
        color = Color.parseColor(PorcelainTokens.ACCENT_SAPPHIRE)
    }
    private val lblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = ClaudeTheme.thickTitleTypeface()
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10f, context.resources.displayMetrics)
        color = Color.parseColor(PorcelainTokens.INK_BODY_COLOR_SAFE)
    }

    private var slices: List<PlanSliceRow> = emptyList()
    private var activeId: String = ""

    fun setSlices(items: List<PlanSliceRow>, activeSliceId: String) {
        slices = items.take(5)
        activeId = activeSliceId
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            resolveSize(dpf(280f).toInt(), widthMeasureSpec),
            resolveSize(dpf(48f).toInt(), heightMeasureSpec),
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (slices.isEmpty()) return
        val pad = dpf(26f)
        val cy = dpf(16f)
        val span = (width - pad * 2f).coerceAtLeast(20f)
        val n = slices.size
        val step = if (n > 1) span / (n - 1) else 0f

        if (n > 1) {
            canvas.drawLine(pad, cy, pad + span, cy, linePaint)
        }
        slices.forEachIndexed { idx, s ->
            val x = if (n == 1) width / 2f else pad + idx * step
            val done = s.status == "done"
            val active = !done && (s.id == activeId || (activeId.isBlank() && idx == slices.indexOfFirst { it.status != "done" }))
            when {
                done -> {
                    nodePaint.color = Color.parseColor(PorcelainTokens.SIGNAL_SAGE)
                    canvas.drawCircle(x, cy, dpf(7f), nodePaint)
                }
                active -> {
                    nodePaint.color = Color.parseColor(PorcelainTokens.ACCENT_SAPPHIRE)
                    canvas.drawCircle(x, cy, dpf(8.5f), nodePaint)
                    canvas.drawCircle(x, cy, dpf(11.5f), ringPaint)
                }
                else -> {
                    nodePaint.color = Color.WHITE
                    canvas.drawCircle(x, cy, dpf(6.5f), nodePaint)
                    canvas.drawCircle(x, cy, dpf(6.5f), linePaint)
                }
            }
            lblPaint.color = if (done) Color.parseColor(PorcelainTokens.INK_MUTED) else Color.parseColor(PorcelainTokens.INK_PRIMARY)
            canvas.drawText(s.title.take(5), x, cy + dpf(24f), lblPaint)
        }
    }
}

private val PorcelainTokens.INK_BODY_COLOR_SAFE: String
    get() = INK_SECONDARY

/**
 * Tactile Earn-Time Token Vault Meter showing balance out of 60m cap.
 */
class TokenVaultMeterView(context: Context) : View(context) {
    private val d = context.resources.displayMetrics.density
    private fun dpf(dp: Float): Float = dp * d

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E6EAF2")
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var balanceMin = 0

    fun setBalance(mins: Int) {
        balanceMin = mins.coerceIn(0, 60)
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(resolveSize(dpf(260f).toInt(), widthMeasureSpec), resolveSize(dpf(14f).toInt(), heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val r = height / 2f
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRoundRect(rect, r, r, trackPaint)
        val frac = (balanceMin / 60f).coerceIn(if (balanceMin > 0) 0.06f else 0f, 1f)
        if (frac > 0f) {
            fillPaint.shader = LinearGradient(
                0f, 0f, width * frac, 0f,
                Color.parseColor(PorcelainTokens.SIGNAL_SAGE),
                Color.parseColor(PorcelainTokens.ACCENT_SAPPHIRE),
                Shader.TileMode.CLAMP,
            )
            rect.set(0f, 0f, width * frac, height.toFloat())
            canvas.drawRoundRect(rect, r, r, fillPaint)
        }
    }
}

/**
 * Crisp 3-Stage Escalation Rail for Proactive Takeovers (S1 Takeover -> S2 Voice/Vibrate -> S3 Freeze).
 */
class EscalationStageRailView(context: Context) : View(context) {
    private val d = context.resources.displayMetrics.density
    private fun dpf(dp: Float): Float = dp * d

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = dpf(2f)
        color = Color.argb(36, 24, 28, 38)
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = ClaudeTheme.thickTitleTypeface()
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10.5f, context.resources.displayMetrics)
    }

    private var activeStage = EscalationStage.STAGE_1_TAKEOVER

    fun setStage(stage: EscalationStage) {
        activeStage = stage
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(resolveSize(dpf(260f).toInt(), widthMeasureSpec), resolveSize(dpf(40f).toInt(), heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val pad = dpf(42f)
        val cy = dpf(13f)
        val xs = floatArrayOf(pad, width / 2f, width - pad)
        canvas.drawLine(xs[0], cy, xs[2], cy, linePaint)
        val stages = listOf(
            EscalationStage.STAGE_1_TAKEOVER to "S1 强接管",
            EscalationStage.STAGE_2_AUDIO_VIBRATE to "S2 声震催办",
            EscalationStage.STAGE_3_SHIZUKU_FREEZE to "S3 冻结清场",
        )
        stages.forEachIndexed { idx, (st, lbl) ->
            val reached = activeStage.level >= st.level
            dotPaint.color = if (reached) Color.parseColor(PorcelainTokens.SIGNAL_VERMILION) else Color.parseColor("#D8DCE6")
            canvas.drawCircle(xs[idx], cy, if (activeStage == st) dpf(7f) else dpf(5f), dotPaint)
            txtPaint.color = if (reached) Color.parseColor(PorcelainTokens.SIGNAL_VERMILION) else Color.parseColor(PorcelainTokens.INK_MUTED)
            canvas.drawText(lbl, xs[idx], cy + dpf(21f), txtPaint)
        }
    }
}

/**
 * Deterministic High-Contrast Visual Anchor Code Matrix for Physical Desk Check-In (`DK-XXXX`).
 */
class DeskQrCardView(context: Context) : View(context) {
    private val d = context.resources.displayMetrics.density
    private fun dpf(dp: Float): Float = dp * d

    private val darkPaint = Paint().apply { color = Color.parseColor(PorcelainTokens.INK_PRIMARY) }
    private val lightPaint = Paint().apply { color = Color.WHITE }
    private var token = "DK-YUM0"

    fun setToken(rawToken: String) {
        token = rawToken.trim().ifBlank { "DK-YUM0" }
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val sz = dpf(92f).toInt()
        setMeasuredDimension(resolveSize(sz, widthMeasureSpec), resolveSize(sz, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = minOf(width, height).toFloat()
        canvas.drawRect(0f, 0f, size, size, lightPaint)
        val cells = 11
        val cell = size / cells
        val hash = token.hashCode()

        fun drawFinder(gx: Int, gy: Int) {
            canvas.drawRect(gx * cell, gy * cell, (gx + 3) * cell, (gy + 3) * cell, darkPaint)
            canvas.drawRect((gx + 0.6f) * cell, (gy + 0.6f) * cell, (gx + 2.4f) * cell, (gy + 2.4f) * cell, lightPaint)
            canvas.drawRect((gx + 1.1f) * cell, (gy + 1.1f) * cell, (gx + 1.9f) * cell, (gy + 1.9f) * cell, darkPaint)
        }
        drawFinder(1, 1)
        drawFinder(cells - 4, 1)
        drawFinder(1, cells - 4)

        for (y in 1 until cells - 1) {
            for (x in 1 until cells - 1) {
                val inFinder = (x in 1..3 && y in 1..3) || (x in (cells - 4)..(cells - 2) && y in 1..3) || (x in 1..3 && y in (cells - 4)..(cells - 2))
                if (inFinder) continue
                val bit = ((hash ushr ((x * 7 + y * 13) and 31)) and 1) == 1 || ((x + y) % 3 == 0 && (token.length + x) % 2 == 0)
                if (bit) {
                    canvas.drawRect(x * cell + 0.5f, y * cell + 0.5f, (x + 1) * cell - 0.5f, (y + 1) * cell - 0.5f, darkPaint)
                }
            }
        }
    }
}
