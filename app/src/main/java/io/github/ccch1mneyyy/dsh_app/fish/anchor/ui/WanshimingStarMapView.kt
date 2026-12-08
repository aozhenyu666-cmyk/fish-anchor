package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PorcelainTokens
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardWheelAndSlices
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StarNode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StarNodeStatus
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StarScreenPoint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 「万世铭」Xuan-Porcelain Long-Term Constellation Map (Pure Native Android Canvas, 60fps):
 * - Warm Xuan paper backdrop (#F6F4EE -> #EFECE3) with concentric celestial orbit rings & 12 compass ticks.
 * - Subtle breathing halo on IN_PROGRESS nodes, engraved count badges (`xN`), 1-finger pan, 2-finger pinch zoom.
 * - Exposes `resetViewport()` and interactive tap callbacks for creating slices / verifying / engraving nodes.
 */
class WanshimingStarMapView(context: Context) : View(context) {
    private var nodes: List<StarNode> = RewardWheelAndSlices.DEFAULT_STAR_NODES
    private var screenPoints: List<StarScreenPoint> = emptyList()
    private var onNodeTapped: ((StarNode) -> Unit)? = null
    private var selectedNodeId: String = ""

    private var panX = 0f
    private var panY = 0f
    private var scaleFactor = 1f
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var downX = 0f
    private var downY = 0f
    private var movedTooMuch = false
    private var breathPhase = 0f

    private val breathTicker = object : Runnable {
        override fun run() {
            if (!isAttachedToWindow) return
            breathPhase = (breathPhase + 0.14f) % (2f * PI.toFloat())
            invalidate()
            postDelayed(this, 60L)
        }
    }

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val orbitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ClaudeTheme.dp(context, 1).toFloat()
        color = Color.argb(46, 74, 111, 181)
        pathEffect = DashPathEffect(floatArrayOf(8f, 10f), 0f)
    }
    private val compassTickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ClaudeTheme.dp(context, 1).toFloat()
        color = Color.argb(56, 24, 28, 38)
    }
    private val linkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ClaudeTheme.dp(context, 1).toFloat()
        color = Color.argb(60, 74, 111, 181)
    }
    private val nodePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor(PorcelainTokens.GOLD_ENGRAVED)
        textSize = ClaudeTheme.dp(context, 9).toFloat()
        isFakeBoldText = true
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor(PorcelainTokens.INK_PRIMARY)
        textSize = ClaudeTheme.dp(context, 11).toFloat()
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                scaleFactor = (scaleFactor * detector.scaleFactor).coerceIn(0.65f, 2.4f)
                invalidate()
                return true
            }
        },
    )

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        removeCallbacks(breathTicker)
        post(breathTicker)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(breathTicker)
        super.onDetachedFromWindow()
    }

    fun bind(starNodes: List<StarNode>, listener: ((StarNode) -> Unit)?) {
        nodes = starNodes.ifEmpty { RewardWheelAndSlices.DEFAULT_STAR_NODES }
        onNodeTapped = listener
        recomputeLayout()
        invalidate()
    }

    fun resetViewport() {
        panX = 0f
        panY = 0f
        scaleFactor = 1f
        invalidate()
    }

    private fun recomputeLayout() {
        if (width <= 0 || height <= 0) return
        screenPoints = RewardWheelAndSlices.computeConstellationLayout(nodes, width.toFloat(), height.toFloat())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        bgPaint.shader = LinearGradient(
            0f,
            0f,
            0f,
            h.toFloat().coerceAtLeast(1f),
            Color.parseColor(PorcelainTokens.XUAN_STARMAP_TOP),
            Color.parseColor(PorcelainTokens.XUAN_STARMAP_BOT),
            Shader.TileMode.CLAMP,
        )
        recomputeLayout()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        val slop = ClaudeTheme.dp(context, 10).toFloat()
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastTouchX = event.x
                lastTouchY = event.y
                downX = event.x
                downY = event.y
                movedTooMuch = false
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> {
                if (!scaleDetector.isInProgress && event.pointerCount == 1) {
                    val dx = event.x - lastTouchX
                    val dy = event.y - lastTouchY
                    panX = (panX + dx).coerceIn(-width * 0.45f, width * 0.45f)
                    panY = (panY + dy).coerceIn(-height * 0.45f, height * 0.45f)
                    lastTouchX = event.x
                    lastTouchY = event.y
                    if (hypot((event.x - downX).toDouble(), (event.y - downY).toDouble()) > slop) {
                        movedTooMuch = true
                    }
                    invalidate()
                }
            }
            MotionEvent.ACTION_UP -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                if (!movedTooMuch) {
                    handleTap(event.x, event.y)
                }
            }
        }
        return true
    }

    private fun handleTap(tx: Float, ty: Float) {
        val cx = width / 2f
        val cy = height / 2f
        val hitRadius = ClaudeTheme.dp(context, 28).toFloat()
        var best: StarNode? = null
        var bestDist = Float.MAX_VALUE
        for (pt in screenPoints) {
            val sx = (pt.x - cx) * scaleFactor + cx + panX
            val sy = (pt.y - cy) * scaleFactor + cy + panY
            val d = hypot((tx - sx).toDouble(), (ty - sy).toDouble()).toFloat()
            if (d <= hitRadius && d < bestDist) {
                bestDist = d
                best = pt.node
            }
        }
        if (best != null) {
            selectedNodeId = best.id
            invalidate()
            onNodeTapped?.invoke(best)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        if (screenPoints.isEmpty()) recomputeLayout()

        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        canvas.save()
        val cx = width / 2f
        val cy = height / 2f
        canvas.translate(panX, panY)
        canvas.scale(scaleFactor, scaleFactor, cx, cy)

        val baseR = minOf(width, height).toFloat()
        val outerR = baseR * 0.40f
        canvas.drawCircle(cx, cy, baseR * 0.23f, orbitPaint)
        canvas.drawCircle(cx, cy, outerR, orbitPaint)

        // 12-direction compass ticks on outer celestial ring
        val tickLen = ClaudeTheme.dp(context, 5).toFloat()
        for (i in 0 until 12) {
            val rad = (i * 30.0) * (PI / 180.0)
            val x1 = (cx + cos(rad) * (outerR - tickLen)).toFloat()
            val y1 = (cy + sin(rad) * (outerR - tickLen)).toFloat()
            val x2 = (cx + cos(rad) * (outerR + tickLen)).toFloat()
            val y2 = (cy + sin(rad) * (outerR + tickLen)).toFloat()
            canvas.drawLine(x1, y1, x2, y2, compassTickPaint)
        }

        val mapById = screenPoints.associateBy { it.node.id }
        for (pt in screenPoints) {
            val parentPt = mapById[pt.node.parentId] ?: continue
            canvas.drawLine(parentPt.x, parentPt.y, pt.x, pt.y, linkPaint)
        }

        val pulse = ((sin(breathPhase.toDouble()) + 1.0) / 2.0).toFloat()
        val rCenter = ClaudeTheme.dp(context, 10).toFloat()
        val rNode = ClaudeTheme.dp(context, 7).toFloat()
        for (pt in screenPoints) {
            val n = pt.node
            val r = if (n.ringLayer == 0) rCenter else rNode
            val isSelected = n.id == selectedNodeId

            if (isSelected) {
                haloPaint.color = Color.argb(130, 214, 90, 56)
                haloPaint.strokeWidth = ClaudeTheme.dp(context, 2).toFloat()
                canvas.drawCircle(pt.x, pt.y, r + ClaudeTheme.dp(context, 7), haloPaint)
            }

            when (n.status) {
                StarNodeStatus.ENGRAVED -> {
                    haloPaint.color = Color.argb(100, 184, 138, 59)
                    haloPaint.strokeWidth = ClaudeTheme.dp(context, 2).toFloat()
                    canvas.drawCircle(pt.x, pt.y, r + ClaudeTheme.dp(context, 4), haloPaint)
                    nodePaint.style = Paint.Style.FILL
                    nodePaint.color = Color.parseColor(PorcelainTokens.GOLD_ENGRAVED)
                    canvas.drawCircle(pt.x, pt.y, r, nodePaint)
                }
                StarNodeStatus.IN_PROGRESS -> {
                    val extraR = ClaudeTheme.dp(context, 3) + pulse * ClaudeTheme.dp(context, 4)
                    haloPaint.color = Color.argb((45 + pulse * 55).toInt(), 74, 111, 181)
                    haloPaint.strokeWidth = ClaudeTheme.dp(context, 2).toFloat()
                    canvas.drawCircle(pt.x, pt.y, r + extraR, haloPaint)
                    nodePaint.style = Paint.Style.FILL
                    nodePaint.color = Color.parseColor(PorcelainTokens.ACCENT_SAPPHIRE)
                    canvas.drawCircle(pt.x, pt.y, r, nodePaint)
                }
                StarNodeStatus.PENDING -> {
                    nodePaint.style = Paint.Style.FILL
                    nodePaint.color = Color.parseColor("#FFFFFF")
                    canvas.drawCircle(pt.x, pt.y, r, nodePaint)
                    haloPaint.color = Color.parseColor(PorcelainTokens.INK_MUTED)
                    haloPaint.strokeWidth = ClaudeTheme.dp(context, 1).toFloat()
                    canvas.drawCircle(pt.x, pt.y, r, haloPaint)
                }
            }

            if (n.verifiedCount > 0) {
                canvas.drawText(
                    "x${n.verifiedCount}",
                    pt.x + r + ClaudeTheme.dp(context, 4),
                    pt.y - r + ClaudeTheme.dp(context, 2),
                    badgePaint,
                )
            }
            val label = n.title.take(10)
            canvas.drawText(label, pt.x, pt.y + r + ClaudeTheme.dp(context, 14), textPaint)
        }
        canvas.restore()
    }
}
