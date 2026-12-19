package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EyePaletteHex
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EyeThemeMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EyeThemePalette
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PorcelainTokens
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PorcelainVariant
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs

/**
 * V10 Porcelain Thick-Card & Liquid Glass Design System (Zero Dark Glare, Zero Emoji):
 * - Three curated light porcelain variants (`porcelain_cool` / `xuan_warm` / `mist_sage`).
 * - Layered neutral elevation, 1dp crisp rim highlight, mist-tinted anchor cards, single vermilion pointer.
 */
object ClaudeTheme {
    @Volatile
    private var currentVariant: PorcelainVariant = PorcelainVariant.PORCELAIN_COOL

    private fun isSystemNight(context: Context): Boolean = false

    fun syncTheme(context: Context): PorcelainVariant {
        val v = PorcelainVariant.fromCode(YumaoPrefs.porcelainThemeVariant(context))
        currentVariant = v
        return v
    }

    fun activeThemeSignature(context: Context): String =
        PorcelainVariant.fromCode(YumaoPrefs.porcelainThemeVariant(context)).code

    fun isDark(context: Context): Boolean {
        syncTheme(context)
        return false
    }

    fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density + 0.5f).toInt()

    fun statusBarHeightPx(context: Context): Int {
        val resId = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resId > 0) context.resources.getDimensionPixelSize(resId) else dp(context, 24)
    }

    // Porcelain Light Surface Tokens
    fun bgColor(dark: Boolean): Int = Color.parseColor(currentVariant.canvasMid)
    fun canvasGradientDrawable(): Drawable = PorcelainCanvasDrawable(
        topColor = Color.parseColor(currentVariant.canvasTop),
        midColor = Color.parseColor(currentVariant.canvasMid),
        botColor = Color.parseColor(currentVariant.canvasBot),
    )

    /**
     * Multi-stop porcelain wash + top-left alabaster bloom + subtle 3% architectural dot-grid.
     */
    class PorcelainCanvasDrawable(
        private val topColor: Int,
        private val midColor: Int,
        private val botColor: Int,
    ) : Drawable() {
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val bloomPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(11, 24, 28, 38)
        }
        private var w = 1f
        private var h = 1f
        private var density = 3f

        override fun onBoundsChange(bounds: Rect) {
            super.onBoundsChange(bounds)
            w = bounds.width().toFloat().coerceAtLeast(1f)
            h = bounds.height().toFloat().coerceAtLeast(1f)
            density = (w / 360f).coerceIn(1.5f, 4.5f)
            bgPaint.shader = LinearGradient(
                0f, 0f, 0f, h,
                intArrayOf(topColor, midColor, botColor),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
            bloomPaint.shader = RadialGradient(
                w * 0.16f, h * 0.08f, w * 0.72f,
                intArrayOf(Color.argb(115, 255, 255, 255), Color.argb(0, 255, 255, 255)),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
        }

        override fun draw(canvas: Canvas) {
            canvas.drawRect(bounds, bgPaint)
            canvas.drawRect(bounds, bloomPaint)
            val step = 18f * density
            val r = 0.85f * density
            var y = step
            while (y < h) {
                var x = step
                while (x < w) {
                    canvas.drawCircle(x, y, r, dotPaint)
                    x += step
                }
                y += step
            }
        }

        override fun setAlpha(alpha: Int) {
            bgPaint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            bgPaint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.OPAQUE
    }

    fun cardColor(dark: Boolean): Int = Color.parseColor(currentVariant.cardTop)
    fun softPillColor(dark: Boolean): Int = Color.parseColor(currentVariant.softPill)
    fun hairlineColor(dark: Boolean): Int = Color.argb(12, 15, 23, 42)
    fun buttonBorderColor(dark: Boolean): Int = Color.argb(14, 15, 23, 42)
    fun inputFillColor(dark: Boolean): Int = Color.parseColor("#F2F4F7")
    fun rippleTintColor(dark: Boolean): Int = Color.argb(20, 15, 23, 42)
    fun inkPrimary(dark: Boolean): Int = Color.parseColor(PorcelainTokens.INK_PRIMARY)
    fun inkBody(dark: Boolean): Int = Color.parseColor(PorcelainTokens.INK_SECONDARY)
    fun inkMuted(dark: Boolean): Int = Color.parseColor(PorcelainTokens.INK_MUTED)

    fun primaryCtaFill(dark: Boolean): Int = Color.parseColor("#2563EB")
    fun primaryCtaPressed(dark: Boolean): Int = Color.parseColor("#1D4ED8")
    fun primaryCtaInk(dark: Boolean): Int = Color.WHITE

    fun signalAccent(): Int = Color.parseColor(PorcelainTokens.SIGNAL_SAGE)
    fun sapphire(): Int = Color.parseColor(PorcelainTokens.ACCENT_SAPPHIRE)
    fun vermilion(): Int = Color.parseColor(PorcelainTokens.SIGNAL_VERMILION)
    fun terracotta(): Int = signalAccent()
    fun terracottaPressed(): Int = primaryCtaPressed(false)
    fun obsidianInk(): Int = primaryCtaFill(false)
    fun obsidianPressed(): Int = primaryCtaPressed(false)
    fun okGreen(): Int = signalAccent()
    fun warnAmber(): Int = Color.parseColor(PorcelainTokens.WARN_AMBER)
    fun errRed(): Int = vermilion()

    private val cachedSerifDisplay: Typeface by lazy {
        if (Build.VERSION.SDK_INT >= 28) Typeface.create(Typeface.SANS_SERIF, 650, false)
        else Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    private val cachedThickTitle: Typeface by lazy {
        if (Build.VERSION.SDK_INT >= 28) Typeface.create(Typeface.SANS_SERIF, 600, false)
        else Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    private val cachedThickBody: Typeface by lazy {
        if (Build.VERSION.SDK_INT >= 28) Typeface.create(Typeface.SANS_SERIF, 400, false)
        else Typeface.DEFAULT
    }
    private val cachedMonoBold: Typeface by lazy {
        if (Build.VERSION.SDK_INT >= 28) Typeface.create(Typeface.MONOSPACE, 500, false)
        else Typeface.MONOSPACE
    }

    private val cachedClaudeEditorialSerif: Typeface by lazy {
        if (Build.VERSION.SDK_INT >= 28) Typeface.create(Typeface.SERIF, 700, false)
        else Typeface.create(Typeface.SERIF, Typeface.BOLD)
    }
    private val cachedClaudeThickBody: Typeface by lazy {
        if (Build.VERSION.SDK_INT >= 28) Typeface.create(Typeface.SANS_SERIF, 550, false)
        else Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }

    // Thick editorial typefaces (cached once per process)
    fun serifDisplayTypeface(): Typeface = cachedSerifDisplay
    fun thickTitleTypeface(): Typeface = cachedThickTitle
    fun thickBodyTypeface(): Typeface = cachedThickBody
    fun monoBoldTypeface(): Typeface = cachedMonoBold
    fun claudeEditorialSerifTypeface(): Typeface = cachedClaudeEditorialSerif
    fun claudeThickBodyTypeface(): Typeface = cachedClaudeThickBody

    fun claudeParchmentBg(): Int = Color.parseColor("#F5F3EE")
    fun claudeCardSurface(): Int = Color.parseColor("#FCFBF8")
    fun claudeHairline(): Int = Color.parseColor("#E3DDD1")
    fun claudeInk(): Int = Color.parseColor("#1A1916")
    fun claudeBodyInk(): Int = Color.parseColor("#2B2824")
    fun claudeMutedInk(): Int = Color.parseColor("#666159")
    fun claudeTerracotta(): Int = Color.parseColor("#C96442")

    fun makeClaudeEditorialCard(
        context: Context,
        topAccentColor: Int = Color.TRANSPARENT,
    ): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        clipChildren = true
        clipToPadding = true
        background = PorcelainCardDrawable(
            density = context.resources.displayMetrics.density,
            cornerDp = 22,
            topColor = claudeCardSurface(),
            botColor = Color.parseColor("#F9F7F1"),
            hairlineArgb = claudeHairline(),
            ambientTintArgb = Color.argb(14, 26, 25, 22),
            topAccentColor = topAccentColor,
        )
        elevation = dp(context, 2).toFloat()
        if (Build.VERSION.SDK_INT >= 28) {
            outlineAmbientShadowColor = Color.argb(20, 26, 25, 22)
            outlineSpotShadowColor = Color.argb(26, 26, 25, 22)
        }
        setPadding(dp(context, 22), dp(context, 20), dp(context, 22), dp(context, 20))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply {
            bottomMargin = dp(context, 16)
        }
    }

    fun makeClaudeSerifTitle(context: Context, title: String, sizeSp: Float = 22f): TextView = TextView(context).apply {
        text = title
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        typeface = claudeEditorialSerifTypeface()
        setTextColor(claudeInk())
        letterSpacing = -0.015f
        setLineSpacing(dp(context, 5).toFloat(), 1.12f)
    }

    fun makeClaudeBody(context: Context, content: String = "", sizeSp: Float = 15f): TextView = TextView(context).apply {
        text = formatEditorialSpan(content, claudeInk(), claudeTerracotta())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        typeface = claudeThickBodyTypeface()
        setTextColor(claudeBodyInk())
        setLineSpacing(dp(context, 5).toFloat(), 1.2f)
    }

    fun makeClaudeEyebrow(context: Context, label: String): TextView = TextView(context).apply {
        text = label
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        typeface = monoBoldTypeface()
        letterSpacing = 0.08f
        setTextColor(claudeMutedInk())
        setPadding(0, dp(context, 2), 0, dp(context, 8))
    }

    fun applyEdgeBars(window: Window, dark: Boolean) {
        val bg = bgColor(dark)
        @Suppress("DEPRECATION")
        window.statusBarColor = bg
        @Suppress("DEPRECATION")
        window.navigationBarColor = bg
        setSystemBarIconTone(window, darkIcons = !dark)
    }

    fun applyLightStatusBar(activity: Activity, bgHex: String = "#F5F6F8", darkIcons: Boolean = true) {
        if (activity.isFinishing || activity.isDestroyed) return
        runCatching {
            val w = activity.window ?: return
            val bg = runCatching { Color.parseColor(bgHex) }.getOrDefault(Color.parseColor("#F5F6F8"))
            @Suppress("DEPRECATION")
            w.statusBarColor = bg
            @Suppress("DEPRECATION")
            w.navigationBarColor = Color.parseColor("#F5F6F8")
            setSystemBarIconTone(w, darkIcons = darkIcons)
        }
    }

    fun setSystemBarIconTone(window: Window, darkIcons: Boolean) {
        runCatching {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = if (darkIcons) {
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            } else {
                View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            }
        }
        if (Build.VERSION.SDK_INT >= 30) {
            runCatching {
                window.decorView.post {
                    runCatching {
                        window.insetsController?.let { ic ->
                            val mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                                android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                            ic.setSystemBarsAppearance(
                                if (darkIcons) mask else android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                                mask,
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * Physical Glazed Porcelain Card Drawable (strictly bounded inside View bounds -> zero card overlap):
     * 1) Subtle top-to-bottom porcelain glaze gradient
     * 2) Optional crisp 2.5dp top accent rim clipped inside card radius
     * 3) Top 1.5dp pure white inner specular highlight arc & 1dp bottom ceramic bevel
     * 4) Crisp 0.85dp neutral porcelain hairline
     */
    class PorcelainCardDrawable(
        private val density: Float,
        private val cornerDp: Int = 22,
        private val topColor: Int,
        private val botColor: Int,
        private val hairlineArgb: Int = Color.argb(24, 24, 28, 38),
        private val ambientTintArgb: Int = Color.argb(14, 20, 26, 40),
        private val topAccentColor: Int = Color.TRANSPARENT,
    ) : Drawable() {
        private val rPx = cornerDp * density
        private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val topAccentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = topAccentColor
        }
        private val topHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (1.5f * density).coerceAtLeast(1.5f)
            color = Color.argb(238, 255, 255, 255)
        }
        private val botBevelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (1.1f * density).coerceAtLeast(1f)
            color = Color.argb(24, 22, 26, 38)
        }
        private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (0.85f * density).coerceAtLeast(1f)
            color = hairlineArgb
        }
        private val bodyRect = RectF()
        private val topArcRect = RectF()
        private val botArcRect = RectF()
        private val clipPath = Path()

        override fun onBoundsChange(bounds: Rect) {
            super.onBoundsChange(bounds)
            val inset = 0.5f * density
            bodyRect.set(bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.bottom - inset)
            bodyPaint.shader = LinearGradient(
                0f, bodyRect.top, 0f, bodyRect.bottom,
                topColor, botColor, Shader.TileMode.CLAMP,
            )
            clipPath.reset()
            clipPath.addRoundRect(bodyRect, rPx, rPx, Path.Direction.CW)
            topArcRect.set(bodyRect.left + 0.7f * density, bodyRect.top + 0.8f * density, bodyRect.right - 0.7f * density, bodyRect.bottom - 1f * density)
            botArcRect.set(bodyRect.left + 0.7f * density, bodyRect.top + 1f * density, bodyRect.right - 0.7f * density, bodyRect.bottom - 0.6f * density)
        }

        override fun draw(canvas: Canvas) {
            // Glazed ceramic body strictly inside bounds + clipped inner 1.5dp top highlight & 1dp bottom bevel
            canvas.save()
            canvas.clipPath(clipPath)
            canvas.drawRect(bodyRect, bodyPaint)
            if (topAccentColor != Color.TRANSPARENT) {
                canvas.drawRect(bodyRect.left, bodyRect.top, bodyRect.right, bodyRect.top + 2.5f * density, topAccentPaint)
            }
            canvas.save()
            canvas.clipRect(bodyRect.left, bodyRect.top, bodyRect.right, bodyRect.top + rPx + 4f * density)
            canvas.drawRoundRect(topArcRect, rPx, rPx, topHighlightPaint)
            canvas.restore()
            canvas.save()
            canvas.clipRect(bodyRect.left, bodyRect.bottom - rPx - 4f * density, bodyRect.right, bodyRect.bottom)
            canvas.drawRoundRect(botArcRect, rPx, rPx, botBevelPaint)
            canvas.restore()
            canvas.restore()

            // Crisp hairline outer rim inside bounds
            canvas.drawRoundRect(bodyRect, rPx, rPx, rimPaint)
        }

        override fun setAlpha(alpha: Int) {
            bodyPaint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            bodyPaint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    /** Recessed ceramic instrument tray for gauges, timers, and embedded status panels. */
    class CeramicRecessDrawable(
        private val density: Float,
        private val cornerDp: Int = 16,
        private val fillColor: Int = Color.parseColor("#EEF0F5"),
    ) : Drawable() {
        private val rPx = cornerDp * density
        private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val innerTopShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (1.5f * density).coerceAtLeast(1.5f)
            color = Color.argb(26, 20, 26, 40)
        }
        private val outerLip = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (1f * density).coerceAtLeast(1f)
            color = Color.argb(180, 255, 255, 255)
        }
        private val rect = RectF()
        private val clip = Path()

        override fun onBoundsChange(bounds: Rect) {
            super.onBoundsChange(bounds)
            rect.set(bounds.left.toFloat(), bounds.top.toFloat(), bounds.right.toFloat(), bounds.bottom.toFloat())
            val darker = Color.rgb(
                (Color.red(fillColor) - 8).coerceAtLeast(0),
                (Color.green(fillColor) - 8).coerceAtLeast(0),
                (Color.blue(fillColor) - 6).coerceAtLeast(0),
            )
            bodyPaint.shader = LinearGradient(0f, rect.top, 0f, rect.bottom, darker, fillColor, Shader.TileMode.CLAMP)
            clip.reset()
            clip.addRoundRect(rect, rPx, rPx, Path.Direction.CW)
        }

        override fun draw(canvas: Canvas) {
            canvas.save()
            canvas.clipPath(clip)
            canvas.drawRect(rect, bodyPaint)
            canvas.drawRoundRect(
                rect.left + 0.5f * density,
                rect.top + 0.8f * density,
                rect.right - 0.5f * density,
                rect.bottom + 2f * density,
                rPx,
                rPx,
                innerTopShadow,
            )
            canvas.restore()
            canvas.drawRoundRect(rect, rPx, rPx, outerLip)
        }

        override fun setAlpha(alpha: Int) { bodyPaint.alpha = alpha }
        override fun setColorFilter(colorFilter: ColorFilter?) { bodyPaint.colorFilter = colorFilter }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    fun ceramicRecessDrawable(context: Context, cornerDp: Int = 16, fillHex: String = "#F0F2F6"): Drawable =
        CeramicRecessDrawable(
            density = context.resources.displayMetrics.density,
            cornerDp = cornerDp,
            fillColor = Color.parseColor(fillHex),
        )

    fun porcelainPhysicalDrawable(
        context: Context,
        tintedMist: Boolean = false,
        cornerDp: Int = 22,
        topAccentColor: Int = Color.TRANSPARENT,
    ): Drawable =
        PorcelainCardDrawable(
            density = context.resources.displayMetrics.density,
            cornerDp = cornerDp,
            topColor = Color.parseColor(if (tintedMist) PorcelainTokens.MIST_TINTED_TOP else "#FFFFFF"),
            botColor = Color.parseColor(if (tintedMist) PorcelainTokens.MIST_TINTED_BOT else "#FFFFFF"),
            hairlineArgb = if (tintedMist) Color.argb(18, 37, 99, 235) else Color.argb(8, 15, 23, 42),
            ambientTintArgb = if (tintedMist) Color.argb(14, 37, 99, 235) else Color.argb(12, 15, 23, 42),
            topAccentColor = topAccentColor,
        )

    fun makePorcelainCard(
        context: Context,
        tintedMist: Boolean = false,
        topAccentColor: Int = Color.TRANSPARENT,
    ): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        clipChildren = true
        clipToPadding = true
        background = porcelainPhysicalDrawable(context, tintedMist = tintedMist, cornerDp = 22, topAccentColor = topAccentColor)
        elevation = dp(context, 2).toFloat()
        if (Build.VERSION.SDK_INT >= 28) {
            outlineAmbientShadowColor = Color.argb(22, 20, 24, 36)
            outlineSpotShadowColor = Color.argb(28, 20, 24, 36)
        }
        val p = dp(context, 16)
        setPadding(p, p, p, p)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply {
            bottomMargin = dp(context, 16)
        }
    }

    fun cardDrawable(context: Context, dark: Boolean, cornerDp: Int = 22): Drawable =
        porcelainPhysicalDrawable(context, tintedMist = false, cornerDp = cornerDp)

    fun mistTintedDrawable(context: Context, cornerDp: Int = 22): Drawable =
        porcelainPhysicalDrawable(context, tintedMist = true, cornerDp = cornerDp)

    fun liquidGlassDrawable(context: Context, cornerDp: Int = 28): Drawable =
        PorcelainCardDrawable(
            density = context.resources.displayMetrics.density,
            cornerDp = cornerDp,
            topColor = Color.argb(236, 255, 255, 255),
            botColor = Color.argb(214, 245, 247, 252),
            hairlineArgb = Color.argb(190, 255, 255, 255),
            ambientTintArgb = Color.argb(22, 18, 24, 42),
        )

    /** Applies real hardware blur on a dedicated backdrop layer (Android 12+) without blurring sharp foreground text/icons. */
    fun createFrostedBlurBackdropView(context: Context, cornerDp: Int = 28): View = View(context).apply {
        background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.argb(212, 255, 255, 255), Color.argb(192, 244, 246, 252)),
        ).apply {
            cornerRadius = dp(context, cornerDp).toFloat()
            setStroke(dp(context, 1).coerceAtLeast(1), Color.argb(220, 255, 255, 255))
        }
        if (Build.VERSION.SDK_INT >= 31) {
            runCatching {
                setRenderEffect(RenderEffect.createBlurEffect(22f, 22f, Shader.TileMode.CLAMP))
            }
        }
    }

    fun makeCeramicIconWell(context: Context, iconResId: Int, tintColor: Int = Color.parseColor(PorcelainTokens.ACCENT_SAPPHIRE)): LinearLayout {
        val size = dp(context, 34)
        return LinearLayout(context).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.WHITE, Color.parseColor("#EFF1F5")),
            ).apply {
                cornerRadius = dp(context, 11).toFloat()
                setStroke(dp(context, 1).coerceAtLeast(1), Color.argb(20, 24, 28, 38))
            }
            layoutParams = LinearLayout.LayoutParams(size, size)
            addView(
                ImageView(context).apply {
                    setImageResource(iconResId)
                    setColorFilter(tintColor)
                },
                LinearLayout.LayoutParams(dp(context, 19), dp(context, 19)),
            )
        }
    }

    fun makePorcelainCard(context: Context, tintedMist: Boolean = false): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        clipChildren = true
        clipToPadding = true
        background = porcelainPhysicalDrawable(context, tintedMist = tintedMist, cornerDp = 22)
        elevation = dp(context, 2).toFloat()
        if (Build.VERSION.SDK_INT >= 28) {
            outlineAmbientShadowColor = Color.argb(22, 20, 24, 36)
            outlineSpotShadowColor = Color.argb(28, 20, 24, 36)
        }
        val p = dp(context, 16)
        setPadding(p, p, p, p)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply {
            bottomMargin = dp(context, 16)
        }
    }

    fun softCardDrawable(context: Context, dark: Boolean, cornerDp: Int = 14): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, cornerDp).toFloat()
        setColor(softPillColor(dark))
    }

    fun badgeDrawable(context: Context, color: Int, dark: Boolean): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, 999).toFloat()
        val alphaBg = if (dark) 36 else 20
        setColor(Color.argb(alphaBg, Color.red(color), Color.green(color), Color.blue(color)))
        setStroke(dp(context, 1).coerceAtLeast(1), Color.argb(80, Color.red(color), Color.green(color), Color.blue(color)))
    }

    fun inputDrawable(context: Context, dark: Boolean): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, 14).toFloat()
        setColor(inputFillColor(dark))
    }

    fun buttonBackground(
        context: Context,
        fillColor: Int,
        pressedFill: Int,
        strokeColor: Int = Color.TRANSPARENT,
        radiusDp: Int = 14,
    ): RippleDrawable {
        val radius = dp(context, radiusDp).toFloat()
        val topTint = if (fillColor == Color.TRANSPARENT) Color.TRANSPARENT else Color.rgb(
            (Color.red(fillColor) + 12).coerceAtMost(255),
            (Color.green(fillColor) + 12).coerceAtMost(255),
            (Color.blue(fillColor) + 12).coerceAtMost(255),
        )
        val content = if (fillColor == Color.TRANSPARENT) {
            GradientDrawable().apply {
                cornerRadius = radius
                setColor(fillColor)
                if (strokeColor != Color.TRANSPARENT) setStroke(dp(context, 1).coerceAtLeast(1), strokeColor)
            }
        } else {
            GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(topTint, fillColor),
            ).apply {
                cornerRadius = radius
                if (strokeColor != Color.TRANSPARENT) {
                    setStroke(dp(context, 1).coerceAtLeast(1), strokeColor)
                } else {
                    setStroke(dp(context, 1).coerceAtLeast(1), Color.argb(26, 255, 255, 255))
                }
            }
        }
        val mask = GradientDrawable().apply {
            cornerRadius = radius
            setColor(Color.WHITE)
        }
        val rippleColor = ColorStateList.valueOf(pressedFill)
        return RippleDrawable(rippleColor, content, mask)
    }

    fun makeNoPasteEditText(context: Context, dark: Boolean, hint: String): NoPasteEditText =
        NoPasteEditText(context).apply {
            this.hint = hint
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = thickBodyTypeface()
            setTextColor(inkPrimary(dark))
            setHintTextColor(inkMuted(dark))
            background = inputDrawable(context, dark)
            val pv = dp(context, 11)
            val ph = dp(context, 13)
            setPadding(ph, pv, ph, pv)
        }

    fun formatEditorialSpan(raw: String, ink: Int, accent: Int = terracotta()): CharSequence {
        val sb = SpannableStringBuilder()
        val boldMarker = Regex("\\*\\*(.+?)\\*\\*")
        var cursor = 0
        val boldRanges = ArrayList<IntRange>()
        for (m in boldMarker.findAll(raw)) {
            if (m.range.first > cursor) sb.append(raw.substring(cursor, m.range.first))
            val start = sb.length
            sb.append(m.groupValues[1])
            boldRanges.add(start until sb.length)
            cursor = m.range.last + 1
        }
        if (cursor < raw.length) sb.append(raw.substring(cursor))
        for (r in boldRanges) {
            if (r.first <= r.last && r.last < sb.length) {
                sb.setSpan(StyleSpan(Typeface.BOLD), r.first, r.last + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(ForegroundColorSpan(ink), r.first, r.last + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        val textNow = sb.toString()
        for (m in Regex("「[^」]{1,40}」").findAll(textNow)) {
            sb.setSpan(StyleSpan(Typeface.BOLD), m.range.first, m.range.last + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.setSpan(ForegroundColorSpan(ink), m.range.first, m.range.last + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        for (m in Regex("【[^】]{1,22}】").findAll(textNow)) {
            sb.setSpan(StyleSpan(Typeface.BOLD), m.range.first, m.range.last + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.setSpan(ForegroundColorSpan(accent), m.range.first, m.range.last + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        for (m in Regex("(?:\\d+\\s*(?:分钟|分|小时|秒|m|s|题|次)|\\d{1,2}:\\d{2})").findAll(textNow)) {
            sb.setSpan(StyleSpan(Typeface.BOLD), m.range.first, m.range.last + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return sb
    }

    fun makeCard(context: Context, dark: Boolean): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = cardDrawable(context, dark)
        val p = dp(context, 18)
        setPadding(p, p, p, p)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply {
            bottomMargin = dp(context, 14)
        }
    }

    fun makeHairlineDivider(context: Context, dark: Boolean): View = View(context).apply {
        setBackgroundColor(hairlineColor(dark))
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 1).coerceAtLeast(1))
    }

    fun makeEyebrow(context: Context, dark: Boolean, label: String): TextView = TextView(context).apply {
        text = label
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        typeface = thickTitleTypeface()
        letterSpacing = 0.06f
        setTextColor(inkMuted(dark))
        setPadding(dp(context, 4), dp(context, 4), 0, dp(context, 8))
    }

    fun makeActionRowItem(
        context: Context,
        dark: Boolean,
        title: String,
        subtitle: String,
        trailing: String = "›",
        onClick: () -> Unit,
    ): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isClickable = true
        isFocusable = true
        setPadding(dp(context, 4), dp(context, 12), dp(context, 4), dp(context, 12))
        val textCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        textCol.addView(TextView(context).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = thickTitleTypeface()
            setTextColor(inkPrimary(dark))
        })
        if (subtitle.isNotBlank()) {
            textCol.addView(TextView(context).apply {
                text = subtitle
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = thickBodyTypeface()
                setTextColor(inkMuted(dark))
                setPadding(0, dp(context, 2), 0, 0)
            })
        }
        addView(textCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(TextView(context).apply {
            text = trailing
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = thickBodyTypeface()
            setTextColor(inkMuted(dark))
            setPadding(dp(context, 8), 0, dp(context, 2), 0)
        })
        setOnClickListener { onClick() }
    }

    fun makeDisplayTitle(context: Context, dark: Boolean, title: String, sizeSp: Float = 22f): TextView = TextView(context).apply {
        text = title
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        typeface = serifDisplayTypeface()
        setTextColor(inkPrimary(dark))
        letterSpacing = -0.01f
        setLineSpacing(dp(context, 4).toFloat(), 1.04f)
    }

    fun makeSectionTitle(context: Context, dark: Boolean, title: String): TextView = TextView(context).apply {
        text = title
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        typeface = thickTitleTypeface()
        setTextColor(inkPrimary(dark))
        setPadding(0, 0, 0, dp(context, 8))
    }

    fun makeBodyText(context: Context, dark: Boolean, content: String = "", sizeSp: Float = 14f): TextView = TextView(context).apply {
        text = formatEditorialSpan(content, inkPrimary(dark))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        typeface = thickBodyTypeface()
        setTextColor(inkBody(dark))
        setLineSpacing(dp(context, 5).toFloat(), 1.12f)
    }

    fun makeGhostChip(context: Context, dark: Boolean, label: String, onClick: () -> Unit): TextView = TextView(context).apply {
        text = label
        maxLines = 1
        setSingleLine(true)
        ellipsize = android.text.TextUtils.TruncateAt.END
        includeFontPadding = false
        minHeight = dp(context, 34)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = thickTitleTypeface()
        setTextColor(inkPrimary(dark))
        val rippleTint = rippleTintColor(dark)
        background = buttonBackground(context, softPillColor(dark), rippleTint, radiusDp = 999)
        setPadding(dp(context, 10), dp(context, 7), dp(context, 10), dp(context, 7))
        isClickable = true
        isFocusable = true
        gravity = Gravity.CENTER
        MotionKit.attachSpringPress(this, 0.955f)
        setOnClickListener { onClick() }
    }

    fun makeIndexedRowItem(
        context: Context,
        dark: Boolean,
        indexNum: String,
        title: String,
        subtitle: String,
        trailing: String = "›",
        onClick: () -> Unit,
    ): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isClickable = true
        isFocusable = true
        val rippleTint = rippleTintColor(dark)
        background = buttonBackground(context, Color.TRANSPARENT, rippleTint, radiusDp = 12)
        setPadding(dp(context, 4), dp(context, 13), dp(context, 4), dp(context, 13))

        addView(
            TextView(context).apply {
                text = indexNum
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = monoBoldTypeface()
                setTextColor(inkMuted(dark))
                gravity = Gravity.START
            },
            LinearLayout.LayoutParams(dp(context, 28), LinearLayout.LayoutParams.WRAP_CONTENT),
        )

        val textCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        textCol.addView(TextView(context).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = thickTitleTypeface()
            setTextColor(inkPrimary(dark))
        })
        if (subtitle.isNotBlank()) {
            textCol.addView(TextView(context).apply {
                text = subtitle
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = thickBodyTypeface()
                setTextColor(inkMuted(dark))
                setPadding(0, dp(context, 3), 0, 0)
            })
        }
        addView(textCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(TextView(context).apply {
            text = trailing
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = thickBodyTypeface()
            setTextColor(inkMuted(dark))
            setPadding(dp(context, 8), 0, dp(context, 2), 0)
        })
        setOnClickListener { onClick() }
    }

    fun makeBottomSheetDialog(
        context: Context,
        title: String,
        subtitle: String = "",
        buildContent: (LinearLayout, Dialog) -> Unit,
    ): Dialog {
        val dark = isDark(context)
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val sheetRoot = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val r = dp(context, 26).toFloat()
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                setColor(Color.WHITE)
            }
            setPadding(dp(context, 20), dp(context, 10), dp(context, 20), dp(context, 24))
        }

        // Handle pill
        val handle = View(context).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 99).toFloat()
                setColor(hairlineColor(dark))
            }
        }
        sheetRoot.addView(
            handle,
            LinearLayout.LayoutParams(dp(context, 36), dp(context, 4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(context, 14)
            },
        )
        sheetRoot.addView(
            makeDisplayTitle(context, dark, title, 18.5f).apply {
                setPadding(0, 0, 0, if (subtitle.isNotBlank()) dp(context, 4) else dp(context, 14))
            },
        )
        if (subtitle.isNotBlank()) {
            sheetRoot.addView(
                makeMutedText(context, dark, subtitle, 12.5f).apply {
                    setPadding(0, 0, 0, dp(context, 14))
                },
            )
        }
        val bodyCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        buildContent(bodyCol, dialog)
        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            addView(bodyCol)
        }
        sheetRoot.addView(
            scroll,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT),
        )
        dialog.setContentView(sheetRoot)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setGravity(Gravity.BOTTOM)
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
            setDimAmount(0.45f)
            @Suppress("DEPRECATION")
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        dialog.setOnShowListener { MotionKit.animateBottomSheetIn(sheetRoot) }
        return dialog
    }

    fun makeMutedText(context: Context, dark: Boolean, content: String = "", sizeSp: Float = 12.5f): TextView = TextView(context).apply {
        text = content
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        typeface = thickBodyTypeface()
        setTextColor(inkMuted(dark))
        setLineSpacing(dp(context, 3).toFloat(), 1.04f)
    }

    fun makePillBadge(context: Context, dark: Boolean, label: String, color: Int = terracotta()): TextView = TextView(context).apply {
        text = label
        maxLines = 1
        setSingleLine(true)
        ellipsize = android.text.TextUtils.TruncateAt.END
        includeFontPadding = false
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        typeface = thickTitleTypeface()
        setTextColor(color)
        background = badgeDrawable(context, color, dark)
        setPadding(dp(context, 9), dp(context, 4), dp(context, 9), dp(context, 4))
        gravity = Gravity.CENTER
    }

    fun makeEditText(context: Context, dark: Boolean, hint: String): EditText = EditText(context).apply {
        this.hint = hint
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = thickBodyTypeface()
        setTextColor(inkPrimary(dark))
        setHintTextColor(inkMuted(dark))
        background = inputDrawable(context, dark)
        val pv = dp(context, 11)
        val ph = dp(context, 13)
        setPadding(ph, pv, ph, pv)
    }

    fun makeTerracottaButton(context: Context, label: String): Button = Button(context).apply {
        val dark = isDark(context)
        text = label
        isAllCaps = false
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
        gravity = Gravity.CENTER
        minHeight = dp(context, 44)
        minimumHeight = dp(context, 44)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
        typeface = thickTitleTypeface()
        setTextColor(primaryCtaInk(dark))
        stateListAnimator = null
        background = buttonBackground(context, primaryCtaFill(dark), primaryCtaPressed(dark))
        MotionKit.attachSpringPress(this, 0.97f)
        val pv = dp(context, 10)
        val ph = dp(context, 12)
        setPadding(ph, pv, ph, pv)
    }

    fun makeInkButton(context: Context, dark: Boolean, label: String): Button = Button(context).apply {
        text = label
        isAllCaps = false
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
        gravity = Gravity.CENTER
        minHeight = dp(context, 44)
        minimumHeight = dp(context, 44)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
        typeface = thickTitleTypeface()
        setTextColor(primaryCtaInk(dark))
        stateListAnimator = null
        background = buttonBackground(context, primaryCtaFill(dark), primaryCtaPressed(dark))
        MotionKit.attachSpringPress(this, 0.97f)
        val pv = dp(context, 10)
        val ph = dp(context, 12)
        setPadding(ph, pv, ph, pv)
    }

    fun makeStoneButton(context: Context, dark: Boolean, label: String): Button = Button(context).apply {
        text = label
        isAllCaps = false
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
        gravity = Gravity.CENTER
        minHeight = dp(context, 44)
        minimumHeight = dp(context, 44)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
        typeface = thickTitleTypeface()
        setTextColor(inkPrimary(dark))
        stateListAnimator = null
        val fill = Color.parseColor("#EEF1F6")
        val pressed = rippleTintColor(dark)
        background = buttonBackground(context, fill, pressed, Color.TRANSPARENT, radiusDp = 16)
        MotionKit.attachSpringPress(this, 0.97f)
        val pv = dp(context, 10)
        val ph = dp(context, 12)
        setPadding(ph, pv, ph, pv)
    }

    fun showEyeThemeSheet(activity: Activity) {
        val currentVariantCode = PorcelainVariant.fromCode(YumaoPrefs.porcelainThemeVariant(activity)).code
        makeBottomSheetDialog(
            activity,
            title = "浅色瓷感护眼混音",
            subtitle = "三种柔光哑光浅瓷底盘 · 告别刺眼纯白与压抑黑底",
        ) { col, dialog ->
            PorcelainVariant.entries.forEachIndexed { idx, variant ->
                if (idx > 0) col.addView(makeHairlineDivider(activity, false))
                val isSelected = variant.code == currentVariantCode
                val row = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    isClickable = true
                    isFocusable = true
                    background = buttonBackground(activity, Color.TRANSPARENT, rippleTintColor(false), radiusDp = 12)
                    setPadding(dp(activity, 4), dp(activity, 13), dp(activity, 4), dp(activity, 13))
                }
                val swatch = View(activity).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(Color.parseColor(variant.canvasBot))
                        setStroke(dp(activity, 1).coerceAtLeast(1), buttonBorderColor(false))
                    }
                }
                row.addView(
                    swatch,
                    LinearLayout.LayoutParams(dp(activity, 24), dp(activity, 24)).apply {
                        marginEnd = dp(activity, 12)
                    },
                )
                val textCol = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
                textCol.addView(TextView(activity).apply {
                    text = variant.label
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    typeface = thickTitleTypeface()
                    setTextColor(inkPrimary(false))
                })
                textCol.addView(TextView(activity).apply {
                    text = variant.subtitle
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = thickBodyTypeface()
                    setTextColor(inkMuted(false))
                    setPadding(0, dp(activity, 2), 0, 0)
                })
                row.addView(textCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(TextView(activity).apply {
                    text = if (isSelected) "使用中" else "切换"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = monoBoldTypeface()
                    setTextColor(if (isSelected) signalAccent() else inkMuted(false))
                    setPadding(dp(activity, 8), 0, dp(activity, 4), 0)
                })
                row.setOnClickListener {
                    YumaoPrefs.setPorcelainThemeVariant(activity, variant.code)
                    syncTheme(activity)
                    dialog.dismiss()
                    Toast.makeText(activity, "已切换为「${variant.label}」", Toast.LENGTH_SHORT).show()
                    activity.recreate()
                }
                col.addView(row)
            }
        }.show()
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun configurePorcelainWebView(
        webView: WebView,
        dark: Boolean = false,
        allowFileAccess: Boolean = true,
        wideViewport: Boolean = false,
    ) {
        webView.setBackgroundColor(bgColor(dark))
        webView.overScrollMode = View.OVER_SCROLL_NEVER
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = false
            cacheMode = WebSettings.LOAD_NO_CACHE
            this.allowFileAccess = allowFileAccess
            if (!allowFileAccess) {
                allowContentAccess = false
            }
            if (wideViewport) {
                useWideViewPort = true
                loadWithOverviewMode = true
            }
        }
    }
}
