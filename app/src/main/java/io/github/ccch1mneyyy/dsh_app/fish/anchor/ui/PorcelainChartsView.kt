package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PorcelainTokens
import kotlin.math.sin

/**
 * 24-hour colored Timeline Ribbon showing actual daily time flow across 4 categories:
 * - Sapphire (#4A6FB5): Gemini companion / text / Live
 * - Sage (#2E7D5B): Focus slices / Study tools
 * - Amber (#B26B16): Life utility apps
 * - Vermilion (#D65A38): Entertainment
 * - Light porcelain grey: Empty / idle
 */
class TimelineRibbonView(context: Context) : View(context) {
    private val buckets = IntArray(24) // 0=idle, 1=study(sage), 2=companion(sapphire), 3=utility(amber), 4=ent(vermilion)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor(PorcelainTokens.INK_MUTED)
        textSize = ClaudeTheme.dp(context, 10).toFloat()
    }
    private val rect = RectF()

    fun setHourlyProfile(hourlyStudyMin: List<Int>, hourlyGreyMin: List<Int>, entTotalMin: Int, liveMin: Int) {
        for (h in 0 until 24) {
            val s = hourlyStudyMin.getOrElse(h) { 0 }
            val g = hourlyGreyMin.getOrElse(h) { 0 }
            buckets[h] = when {
                s >= 8 -> 1
                liveMin > 0 && h in 8..22 && s in 2..7 -> 2
                g >= 8 -> 3
                else -> 0
            }
        }
        if (entTotalMin > 0) {
            for (h in 23 downTo 12) {
                if (buckets[h] == 0) {
                    buckets[h] = 4
                    break
                }
            }
        }
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = ClaudeTheme.dp(context, 46)
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val pad = ClaudeTheme.dp(context, 2).toFloat()
        val gap = ClaudeTheme.dp(context, 3).toFloat()
        val usableW = (width - pad * 2 - gap * 23).coerceAtLeast(24f)
        val cellW = usableW / 24f
        val barTop = ClaudeTheme.dp(context, 4).toFloat()
        val barBot = ClaudeTheme.dp(context, 26).toFloat()
        val r = ClaudeTheme.dp(context, 4).toFloat()

        for (h in 0 until 24) {
            val left = pad + h * (cellW + gap)
            rect.set(left, barTop, left + cellW, barBot)
            paint.color = when (buckets[h]) {
                1 -> Color.parseColor(PorcelainTokens.SIGNAL_SAGE)
                2 -> Color.parseColor(PorcelainTokens.ACCENT_SAPPHIRE)
                3 -> Color.parseColor(PorcelainTokens.WARN_AMBER)
                4 -> Color.parseColor(PorcelainTokens.SIGNAL_VERMILION)
                else -> Color.parseColor("#E3E5EB")
            }
            canvas.drawRoundRect(rect, r, r, paint)
        }
        val yTxt = ClaudeTheme.dp(context, 41).toFloat()
        listOf(0 to "0h", 6 to "6h", 12 to "12h", 18 to "18h", 23 to "24h").forEach { (idx, lbl) ->
            val x = pad + idx * (cellW + gap)
            val drawX = if (idx == 23) (width - labelPaint.measureText(lbl) - pad) else x
            canvas.drawText(lbl, drawX, yTxt, labelPaint)
        }
    }
}

/**
 * 5-bar organic soundwave visual (live vs calm mute line).
 */
class LiveWaveformView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor(PorcelainTokens.SIGNAL_SAGE)
    }
    private val rect = RectF()
    private var active = false
    private var phase = 0f

    private val ticker = object : Runnable {
        override fun run() {
            if (!active) return
            phase += 0.28f
            invalidate()
            postDelayed(this, 60L)
        }
    }

    fun setLiveActive(on: Boolean) {
        if (active == on) return
        active = on
        removeCallbacks(ticker)
        if (on) post(ticker) else invalidate()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(ticker)
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(ClaudeTheme.dp(context, 28), ClaudeTheme.dp(context, 20))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val barW = ClaudeTheme.dp(context, 3).toFloat()
        val gap = ClaudeTheme.dp(context, 3).toFloat()
        val midY = height / 2f
        paint.color = if (active) Color.parseColor(PorcelainTokens.SIGNAL_SAGE) else Color.parseColor(PorcelainTokens.INK_MUTED)
        for (i in 0 until 5) {
            val hFrac = if (active) (0.35f + 0.65f * ((sin((phase + i * 0.9f).toDouble()) + 1.0) / 2.0).toFloat()) else 0.22f
            val halfH = (height * 0.44f) * hFrac
            val x = i * (barW + gap)
            rect.set(x, midY - halfH, x + barW, midY + halfH)
            canvas.drawRoundRect(rect, barW / 2f, barW / 2f, paint)
        }
    }
}

/**
 * 90-second keepalive circular ring gauge.
 */
class KeepaliveRingView(context: Context) : View(context) {
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ClaudeTheme.dp(context, 3).toFloat()
        color = Color.argb(30, 24, 28, 38)
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ClaudeTheme.dp(context, 3).toFloat()
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor(PorcelainTokens.SIGNAL_SAGE)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor(PorcelainTokens.INK_PRIMARY)
        textAlign = Paint.Align.CENTER
        textSize = ClaudeTheme.dp(context, 10).toFloat()
        isFakeBoldText = true
    }
    private val oval = RectF()
    private var remainingSec = 90
    private var online = false

    fun setProgress(secLeft: Int, isOnline: Boolean) {
        remainingSec = secLeft.coerceIn(0, 90)
        online = isOnline
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val s = ClaudeTheme.dp(context, 34)
        setMeasuredDimension(s, s)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val pad = ClaudeTheme.dp(context, 4).toFloat()
        oval.set(pad, pad, width - pad, height - pad)
        canvas.drawOval(oval, trackPaint)
        fillPaint.color = if (online) Color.parseColor(PorcelainTokens.SIGNAL_SAGE) else Color.parseColor(PorcelainTokens.INK_MUTED)
        val sweep = (remainingSec / 90f) * 360f
        canvas.drawArc(oval, -90f, sweep, false, fillPaint)
        val fm = textPaint.fontMetrics
        val baseline = height / 2f - (fm.ascent + fm.descent) / 2f
        canvas.drawText(remainingSec.toString(), width / 2f, baseline, textPaint)
    }
}

/**
 * Physical caliper ruler with movable vermilion pointer corresponding to active Hero ticket index (0, 1, 2).
 */
class CaliperRulerView(context: Context) : View(context) {
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = ClaudeTheme.dp(context, 1).toFloat()
        color = Color.argb(46, 24, 28, 38)
    }
    private val needlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor(PorcelainTokens.SIGNAL_VERMILION)
    }
    private var currentRatio = 0.16f
    private var targetRatio = 0.16f

    private val animator = object : Runnable {
        override fun run() {
            val diff = targetRatio - currentRatio
            if (kotlin.math.abs(diff) < 0.005f) {
                currentRatio = targetRatio
                invalidate()
                return
            }
            currentRatio += diff * 0.28f
            invalidate()
            postDelayed(this, 16L)
        }
    }

    fun setTicketIndex(index: Int) {
        targetRatio = when (index.coerceIn(0, 2)) {
            0 -> 0.17f
            1 -> 0.50f
            else -> 0.83f
        }
        removeCallbacks(animator)
        post(animator)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(animator)
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), ClaudeTheme.dp(context, 18))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat().coerceAtLeast(1f)
        val bot = height.toFloat() - ClaudeTheme.dp(context, 2)
        val total = 16
        for (i in 0..total) {
            val x = (i / total.toFloat()) * (w - ClaudeTheme.dp(context, 8)) + ClaudeTheme.dp(context, 4)
            val isMajor = i % 4 == 0
            val len = if (isMajor) ClaudeTheme.dp(context, 9).toFloat() else ClaudeTheme.dp(context, 5).toFloat()
            tickPaint.color = if (isMajor) Color.argb(80, 24, 28, 38) else Color.argb(40, 24, 28, 38)
            canvas.drawLine(x, bot - len, x, bot, tickPaint)
        }
        val nx = currentRatio * (w - ClaudeTheme.dp(context, 8)) + ClaudeTheme.dp(context, 4)
        val r = ClaudeTheme.dp(context, 2).toFloat()
        canvas.drawRoundRect(nx - r, ClaudeTheme.dp(context, 2).toFloat(), nx + r, bot, r, r, needlePaint)
    }
}

/**
 * Die-cut perforated ticket divider with horizontal dashed seam and left/right half-circle edge notches
 * matching `prototypes/fish-anchor-v9-ui/index.html`.
 */
class TicketPerforationView(context: Context) : View(context) {
    private val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ClaudeTheme.dp(context, 1).coerceAtLeast(1).toFloat()
        color = Color.argb(38, 24, 28, 38)
        pathEffect = DashPathEffect(
            floatArrayOf(ClaudeTheme.dp(context, 4).toFloat(), ClaudeTheme.dp(context, 4).toFloat()),
            0f,
        )
    }
    private val notchFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val notchStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ClaudeTheme.dp(context, 1).coerceAtLeast(1).toFloat()
        color = Color.argb(26, 24, 28, 38)
    }
    private val dashPath = Path()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), ClaudeTheme.dp(context, 16))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat().coerceAtLeast(1f)
        val midY = height / 2f
        val notchR = ClaudeTheme.dp(context, 7).toFloat()

        dashPath.reset()
        dashPath.moveTo(notchR + ClaudeTheme.dp(context, 4), midY)
        dashPath.lineTo((w - notchR - ClaudeTheme.dp(context, 4)).coerceAtLeast(notchR + 6f), midY)
        canvas.drawPath(dashPath, dashPaint)

        notchFillPaint.color = ClaudeTheme.bgColor(false)
        canvas.drawCircle(0f, midY, notchR, notchFillPaint)
        canvas.drawArc(-notchR, midY - notchR, notchR, midY + notchR, -90f, 180f, false, notchStrokePaint)

        canvas.drawCircle(w, midY, notchR, notchFillPaint)
        canvas.drawArc(w - notchR, midY - notchR, w + notchR, midY + notchR, 90f, 180f, false, notchStrokePaint)
    }
}
