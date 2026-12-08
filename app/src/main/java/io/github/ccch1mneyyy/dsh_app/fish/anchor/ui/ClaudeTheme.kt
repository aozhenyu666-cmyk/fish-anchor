package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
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

    // Porcelain Light Surface Tokens
    fun bgColor(dark: Boolean): Int = Color.parseColor(currentVariant.canvasMid)
    fun canvasGradientDrawable(): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(
            Color.parseColor(currentVariant.canvasTop),
            Color.parseColor(currentVariant.canvasMid),
            Color.parseColor(currentVariant.canvasBot),
        ),
    )

    fun cardColor(dark: Boolean): Int = Color.parseColor(currentVariant.cardTop)
    fun softPillColor(dark: Boolean): Int = Color.parseColor(currentVariant.softPill)
    fun hairlineColor(dark: Boolean): Int = Color.argb(22, 24, 28, 38)
    fun buttonBorderColor(dark: Boolean): Int = Color.argb(26, 24, 28, 38)
    fun inputFillColor(dark: Boolean): Int = Color.parseColor("#F4F5F8")
    fun rippleTintColor(dark: Boolean): Int = Color.argb(24, 24, 28, 38)
    fun inkPrimary(dark: Boolean): Int = Color.parseColor(PorcelainTokens.INK_PRIMARY)
    fun inkBody(dark: Boolean): Int = Color.parseColor(PorcelainTokens.INK_SECONDARY)
    fun inkMuted(dark: Boolean): Int = Color.parseColor(PorcelainTokens.INK_MUTED)

    fun primaryCtaFill(dark: Boolean): Int = Color.parseColor(PorcelainTokens.INK_PRIMARY)
    fun primaryCtaPressed(dark: Boolean): Int = Color.parseColor("#2D323E")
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

    // Thick editorial typefaces (cached once per process)
    fun serifDisplayTypeface(): Typeface = cachedSerifDisplay
    fun thickTitleTypeface(): Typeface = cachedThickTitle
    fun thickBodyTypeface(): Typeface = cachedThickBody
    fun monoBoldTypeface(): Typeface = cachedMonoBold

    fun applyEdgeBars(window: Window, dark: Boolean) {
        val bg = bgColor(dark)
        @Suppress("DEPRECATION")
        window.statusBarColor = bg
        @Suppress("DEPRECATION")
        window.navigationBarColor = bg
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = if (!dark) {
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        } else {
            0
        }
    }

    fun cardDrawable(context: Context, dark: Boolean, cornerDp: Int = 22): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(
            Color.parseColor(currentVariant.cardTop),
            Color.parseColor(currentVariant.cardBot),
        ),
    ).apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, cornerDp).toFloat()
        setStroke(dp(context, 1).coerceAtLeast(1), Color.argb(18, 24, 28, 38))
    }

    fun mistTintedDrawable(context: Context, cornerDp: Int = 22): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(
            Color.parseColor(PorcelainTokens.MIST_TINTED_TOP),
            Color.parseColor(PorcelainTokens.MIST_TINTED_BOT),
        ),
    ).apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, cornerDp).toFloat()
        setStroke(dp(context, 1).coerceAtLeast(1), Color.argb(36, 64, 102, 178))
    }

    fun liquidGlassDrawable(context: Context, cornerDp: Int = 28): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, cornerDp).toFloat()
        setColor(Color.argb(218, 252, 252, 254))
        setStroke(dp(context, 1).coerceAtLeast(1), Color.argb(245, 255, 255, 255))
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
        background = if (tintedMist) mistTintedDrawable(context, 22) else cardDrawable(context, false, 22)
        elevation = dp(context, 4).toFloat()
        if (Build.VERSION.SDK_INT >= 28) {
            outlineAmbientShadowColor = Color.argb(38, 22, 26, 36)
            outlineSpotShadowColor = Color.argb(46, 22, 26, 36)
        }
        val p = dp(context, 16)
        setPadding(p, p, p, p)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply {
            bottomMargin = dp(context, 12)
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
        setStroke(dp(context, 1).coerceAtLeast(1), buttonBorderColor(dark))
    }

    fun buttonBackground(
        context: Context,
        fillColor: Int,
        pressedFill: Int,
        strokeColor: Int = Color.TRANSPARENT,
        radiusDp: Int = 14,
    ): RippleDrawable {
        val radius = dp(context, radiusDp).toFloat()
        val content = GradientDrawable().apply {
            cornerRadius = radius
            setColor(fillColor)
            if (strokeColor != Color.TRANSPARENT) setStroke(dp(context, 1).coerceAtLeast(1), strokeColor)
        }
        val mask = GradientDrawable().apply {
            cornerRadius = radius
            setColor(Color.WHITE)
        }
        val rippleColor = ColorStateList.valueOf(pressedFill)
        return RippleDrawable(rippleColor, content, mask)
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
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        typeface = thickTitleTypeface()
        setTextColor(inkPrimary(dark))
        val rippleTint = rippleTintColor(dark)
        background = buttonBackground(context, softPillColor(dark), rippleTint, radiusDp = 999)
        setPadding(dp(context, 12), dp(context, 6), dp(context, 12), dp(context, 6))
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
            val r = dp(context, 24).toFloat()
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                setColor(cardColor(dark))
                setStroke(dp(context, 1).coerceAtLeast(1), hairlineColor(dark))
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
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        typeface = thickTitleTypeface()
        setTextColor(color)
        background = badgeDrawable(context, color, dark)
        setPadding(dp(context, 10), dp(context, 4), dp(context, 10), dp(context, 4))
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
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
        typeface = thickTitleTypeface()
        setTextColor(primaryCtaInk(dark))
        stateListAnimator = null
        background = buttonBackground(context, primaryCtaFill(dark), primaryCtaPressed(dark))
        MotionKit.attachSpringPress(this, 0.97f)
        val pv = dp(context, 12)
        val ph = dp(context, 14)
        setPadding(ph, pv, ph, pv)
    }

    fun makeInkButton(context: Context, dark: Boolean, label: String): Button = Button(context).apply {
        text = label
        isAllCaps = false
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
        typeface = thickTitleTypeface()
        setTextColor(primaryCtaInk(dark))
        stateListAnimator = null
        background = buttonBackground(context, primaryCtaFill(dark), primaryCtaPressed(dark))
        MotionKit.attachSpringPress(this, 0.97f)
        val pv = dp(context, 12)
        val ph = dp(context, 14)
        setPadding(ph, pv, ph, pv)
    }

    fun makeStoneButton(context: Context, dark: Boolean, label: String): Button = Button(context).apply {
        text = label
        isAllCaps = false
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
        typeface = thickTitleTypeface()
        setTextColor(inkPrimary(dark))
        stateListAnimator = null
        val fill = softPillColor(dark)
        val pressed = rippleTintColor(dark)
        background = buttonBackground(context, fill, pressed, buttonBorderColor(dark))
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
}
