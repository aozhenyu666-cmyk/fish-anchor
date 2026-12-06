package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.TypedValue
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Circular Zen focus timer dial with animated sweep arc & crisp outer tick marks.
 */
class FocusDialView(context: Context, dark: Boolean) : View(context) {
    private val density = context.resources.displayMetrics.density
    private fun dpf(dp: Float): Float = dp * density

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpf(6f)
        color = ClaudeTheme.hairlineColor(dark)
    }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpf(1.2f)
        strokeCap = Paint.Cap.ROUND
        color = ClaudeTheme.buttonBorderColor(dark)
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpf(6.5f)
        strokeCap = Paint.Cap.ROUND
        color = ClaudeTheme.signalAccent()
    }
    private val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = ClaudeTheme.monoBoldTypeface()
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 24f, context.resources.displayMetrics)
        color = ClaudeTheme.inkPrimary(dark)
    }
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = ClaudeTheme.thickTitleTypeface()
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11.5f, context.resources.displayMetrics)
        color = ClaudeTheme.inkMuted(dark)
    }

    private val oval = RectF()
    private var targetFraction = 1.0f
    private var sweepFraction = 1.0f
    private var durationMinutes = 45
    private var subCaption = "45m 结构化局"
    private var anim: ValueAnimator? = null

    fun setDurationMinutes(mins: Int, animate: Boolean = true) {
        durationMinutes = mins
        subCaption = when {
            mins >= 40 -> "每 10m 打点防飘"
            mins >= 20 -> "标准催命哨微块"
            else -> "低阻极速起手"
        }
        val nextFrac = when {
            mins >= 45 -> 1.0f
            mins >= 20 -> 0.56f
            else -> 0.40f
        }
        anim?.cancel()
        if (!animate || !MotionKit.areAnimationsEnabled(context)) {
            sweepFraction = nextFrac
            targetFraction = nextFrac
            invalidate()
            return
        }
        val start = sweepFraction
        targetFraction = nextFrac
        anim = ValueAnimator.ofFloat(start, nextFrac).apply {
            duration = 320L
            interpolator = MotionKit.EASE_OUT_EXPO
            addUpdateListener {
                sweepFraction = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = dpf(132f).toInt()
        setMeasuredDimension(resolveSize(size, widthMeasureSpec), resolveSize(size, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val outerR = minOf(cx, cy) - dpf(4f)
        val ringR = outerR - dpf(10f)

        // 24 radial hairline ticks
        for (i in 0 until 24) {
            val angle = i * (2.0 * PI / 24.0)
            val tickLen = if (i % 6 == 0) dpf(5f) else dpf(3f)
            val x1 = cx + (outerR - tickLen) * cos(angle).toFloat()
            val y1 = cy + (outerR - tickLen) * sin(angle).toFloat()
            val x2 = cx + outerR * cos(angle).toFloat()
            val y2 = cy + outerR * sin(angle).toFloat()
            canvas.drawLine(x1, y1, x2, y2, tickPaint)
        }

        oval.set(cx - ringR, cy - ringR, cx + ringR, cy + ringR)
        canvas.drawArc(oval, 0f, 360f, false, trackPaint)
        canvas.drawArc(oval, -90f, 360f * sweepFraction, false, arcPaint)

        val timeText = "%02d:00".format(durationMinutes)
        canvas.drawText(timeText, cx, cy + dpf(3f), timePaint)
        canvas.drawText(subCaption, cx, cy + dpf(21f), subPaint)
    }

    override fun onDetachedFromWindow() {
        anim?.cancel()
        super.onDetachedFromWindow()
    }
}

/**
 * Calm 5-bar organic breathing voice waveform visualizer for Gemini Live invitations.
 */
class VoiceWaveView(context: Context, dark: Boolean) : View(context) {
    private val density = context.resources.displayMetrics.density
    private fun dpf(dp: Float): Float = dp * density

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        val sig = ClaudeTheme.signalAccent()
        color = if (dark) sig else Color.argb(230, Color.red(sig), Color.green(sig), Color.blue(sig))
    }
    private val rect = RectF()
    private var phase = 0f
    private var waveAnim: ValueAnimator? = null

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            resolveSize(dpf(120f).toInt(), widthMeasureSpec),
            resolveSize(dpf(42f).toInt(), heightMeasureSpec),
        )
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!MotionKit.areAnimationsEnabled(context)) return
        waveAnim?.cancel()
        waveAnim = ValueAnimator.ofFloat(0f, (2.0 * PI).toFloat()).apply {
            duration = 2000L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                phase = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        waveAnim?.cancel()
        waveAnim = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val count = 5
        val barW = dpf(5.5f)
        val gap = dpf(7.5f)
        val totalW = count * barW + (count - 1) * gap
        val startX = (width - totalW) / 2f
        val cy = height / 2f
        val maxH = height - dpf(6f)
        val minH = dpf(10f)
        val baseFactors = floatArrayOf(0.45f, 0.78f, 1.0f, 0.74f, 0.48f)

        for (i in 0 until count) {
            val wave = if (MotionKit.areAnimationsEnabled(context)) {
                (0.55f + 0.45f * sin(phase + i * 0.95f))
            } else 0.75f
            val h = (minH + (maxH - minH) * baseFactors[i] * wave).coerceIn(minH, maxH)
            val x = startX + i * (barW + gap)
            rect.set(x, cy - h / 2f, x + barW, cy + h / 2f)
            canvas.drawRoundRect(rect, barW / 2f, barW / 2f, barPaint)
        }
    }
}

/**
 * 15-hour daytime stacked Canvas bar chart (08h..22h) contrasting Study+AI vs Grey-Zone leak minutes.
 */
class HourlyRhythmChartView(context: Context, dark: Boolean) : View(context) {
    private val density = context.resources.displayMetrics.density
    private fun dpf(dp: Float): Float = dp * density

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpf(1f)
        color = ClaudeTheme.hairlineColor(dark)
    }
    private val studyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ClaudeTheme.signalAccent()
    }
    private val greyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        val w = ClaudeTheme.warnAmber()
        color = Color.argb(215, Color.red(w), Color.green(w), Color.blue(w))
    }
    private val emptyTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ClaudeTheme.softPillColor(dark)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = ClaudeTheme.monoBoldTypeface()
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10f, context.resources.displayMetrics)
        color = ClaudeTheme.inkMuted(dark)
    }

    private val rect = RectF()
    private var studyHours = IntArray(24)
    private var greyHours = IntArray(24)
    private var growth = 1f
    private var growAnim: ValueAnimator? = null

    fun setData(hourlyStudyMin: List<Int>, hourlyGreyMin: List<Int>, animate: Boolean = true) {
        studyHours = IntArray(24) { h -> hourlyStudyMin.getOrElse(h) { 0 }.coerceAtLeast(0) }
        greyHours = IntArray(24) { h -> hourlyGreyMin.getOrElse(h) { 0 }.coerceAtLeast(0) }
        growAnim?.cancel()
        if (!animate || !MotionKit.areAnimationsEnabled(context)) {
            growth = 1f
            invalidate()
            return
        }
        growth = 0f
        growAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 420L
            interpolator = MotionKit.EASE_OUT_EXPO
            addUpdateListener {
                growth = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = dpf(116f).toInt()
        setMeasuredDimension(resolveSize(dpf(280f).toInt(), widthMeasureSpec), resolveSize(h, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val startH = 8
        val endH = 22
        val cols = endH - startH + 1 // 15 hours
        val padH = dpf(6f)
        val topY = dpf(8f)
        val bottomY = height - dpf(20f)
        val chartH = (bottomY - topY).coerceAtLeast(dpf(32f))
        val slotW = (width - padH * 2f) / cols.toFloat()
        val barW = (slotW * 0.56f).coerceIn(dpf(6f), dpf(16f))

        // Midline & baseline guides
        canvas.drawLine(padH, topY + chartH * 0.5f, width - padH, topY + chartH * 0.5f, gridPaint)
        canvas.drawLine(padH, bottomY, width - padH, bottomY, gridPaint)

        var maxMin = 30
        for (h in startH..endH) {
            maxMin = maxOf(maxMin, studyHours[h] + greyHours[h])
        }

        for (i in 0 until cols) {
            val hr = startH + i
            val cx = padH + (i + 0.5f) * slotW
            val left = cx - barW / 2f
            val right = cx + barW / 2f

            // Subtle empty background slot
            rect.set(left, topY, right, bottomY)
            canvas.drawRoundRect(rect, barW / 3f, barW / 3f, emptyTrackPaint)

            val st = studyHours[hr]
            val gr = greyHours[hr]
            val stH = (st.toFloat() / maxMin) * chartH * growth
            val grH = (gr.toFloat() / maxMin) * chartH * growth

            if (stH > 0.5f) {
                rect.set(left, (bottomY - stH).coerceAtLeast(topY), right, bottomY)
                canvas.drawRoundRect(rect, barW / 3f, barW / 3f, studyPaint)
            }
            if (grH > 0.5f) {
                val stackBottom = (bottomY - stH).coerceAtLeast(topY)
                val stackTop = (stackBottom - grH).coerceAtLeast(topY)
                rect.set(left, stackTop, right, stackBottom)
                canvas.drawRoundRect(rect, barW / 3f, barW / 3f, greyPaint)
            }

            if (hr == 8 || hr == 12 || hr == 16 || hr == 20 || hr == 22) {
                canvas.drawText("%02d".format(hr), cx, height - dpf(5f), labelPaint)
            }
        }
    }

    override fun onDetachedFromWindow() {
        growAnim?.cancel()
        growAnim = null
        super.onDetachedFromWindow()
    }
}
