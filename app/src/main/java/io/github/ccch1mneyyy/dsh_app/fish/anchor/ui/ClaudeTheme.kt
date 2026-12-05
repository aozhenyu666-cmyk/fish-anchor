package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.Window
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Claude-inspired warm editorial design system:
 * - Warm Parchment (#FAF9F5) light mode & Warm Obsidian (#141413) dark/brick mode
 * - Thick weighted typography: 700-weight serif display, 680-weight sans titles/buttons,
 *   and 540-weight medium-thick body text for solid ink presence.
 */
object ClaudeTheme {
    fun isDark(context: Context): Boolean =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density + 0.5f).toInt()

    // Light (Warm Parchment) & Dark (Warm Obsidian) tokens
    fun bgColor(dark: Boolean): Int = Color.parseColor(if (dark) "#141413" else "#FAF9F5")
    fun cardColor(dark: Boolean): Int = Color.parseColor(if (dark) "#1F1E1C" else "#FFFFFF")
    fun softPillColor(dark: Boolean): Int = Color.parseColor(if (dark) "#2B2926" else "#F2EFE8")
    fun hairlineColor(dark: Boolean): Int = Color.parseColor(if (dark) "#2E2B27" else "#EBE6DC")
    fun buttonBorderColor(dark: Boolean): Int = Color.parseColor(if (dark) "#3F3B35" else "#E2DDD3")
    fun inkPrimary(dark: Boolean): Int = Color.parseColor(if (dark) "#F3F0E8" else "#1C1917")
    fun inkBody(dark: Boolean): Int = Color.parseColor(if (dark) "#DCD6CA" else "#292524")
    fun inkMuted(dark: Boolean): Int = Color.parseColor(if (dark) "#A0998E" else "#6E6A63")

    fun terracotta(): Int = Color.parseColor("#D97757")
    fun terracottaPressed(): Int = Color.parseColor("#C26142")
    fun obsidianInk(): Int = Color.parseColor("#1C1917")
    fun obsidianPressed(): Int = Color.parseColor("#312D2A")
    fun okGreen(): Int = Color.parseColor("#2B6A4A")
    fun warnAmber(): Int = Color.parseColor("#C27803")
    fun errRed(): Int = Color.parseColor("#B83227")

    private val cachedSerifDisplay: Typeface by lazy {
        if (Build.VERSION.SDK_INT >= 28) Typeface.create(Typeface.SERIF, 700, false)
        else Typeface.create(Typeface.SERIF, Typeface.BOLD)
    }
    private val cachedThickTitle: Typeface by lazy {
        if (Build.VERSION.SDK_INT >= 28) Typeface.create(Typeface.SANS_SERIF, 680, false)
        else Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    private val cachedThickBody: Typeface by lazy {
        if (Build.VERSION.SDK_INT >= 28) Typeface.create(Typeface.SANS_SERIF, 540, false)
        else Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val cachedMonoBold: Typeface by lazy {
        if (Build.VERSION.SDK_INT >= 28) Typeface.create(Typeface.MONOSPACE, 700, false)
        else Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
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
        if (!dark) {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = 0
        }
    }

    fun cardDrawable(context: Context, dark: Boolean, cornerDp: Int = 20): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, cornerDp).toFloat()
        setColor(cardColor(dark))
        setStroke(dp(context, 1).coerceAtLeast(1), hairlineColor(dark))
    }

    fun softCardDrawable(context: Context, dark: Boolean, cornerDp: Int = 16): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, cornerDp).toFloat()
        setColor(softPillColor(dark))
        setStroke(dp(context, 1).coerceAtLeast(1), hairlineColor(dark))
    }

    fun badgeDrawable(context: Context, color: Int, dark: Boolean): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, 999).toFloat()
        val alphaBg = if (dark) 52 else 24
        setColor(Color.argb(alphaBg, Color.red(color), Color.green(color), Color.blue(color)))
        setStroke(dp(context, 1).coerceAtLeast(1), Color.argb(120, Color.red(color), Color.green(color), Color.blue(color)))
    }

    fun inputDrawable(context: Context, dark: Boolean): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, 14).toFloat()
        setColor(if (dark) Color.parseColor("#181715") else Color.parseColor("#FAF9F5"))
        setStroke(dp(context, 1).coerceAtLeast(1), buttonBorderColor(dark))
    }

    fun buttonBackground(
        context: Context,
        fillColor: Int,
        pressedFill: Int,
        strokeColor: Int = Color.TRANSPARENT,
        radiusDp: Int = 14,
    ): StateListDrawable {
        val radius = dp(context, radiusDp).toFloat()
        val normal = GradientDrawable().apply {
            cornerRadius = radius
            setColor(fillColor)
            if (strokeColor != Color.TRANSPARENT) setStroke(dp(context, 1).coerceAtLeast(1), strokeColor)
        }
        val pressed = GradientDrawable().apply {
            cornerRadius = radius
            setColor(pressedFill)
            if (strokeColor != Color.TRANSPARENT) setStroke(dp(context, 1).coerceAtLeast(1), strokeColor)
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressed)
            addState(intArrayOf(), normal)
        }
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
        setLineSpacing(dp(context, 4).toFloat(), 1.06f)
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
        text = label
        isAllCaps = false
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
        typeface = thickTitleTypeface()
        setTextColor(Color.parseColor("#FAF9F5"))
        stateListAnimator = null
        background = buttonBackground(context, terracotta(), terracottaPressed())
        val pv = dp(context, 12)
        val ph = dp(context, 14)
        setPadding(ph, pv, ph, pv)
    }

    fun makeInkButton(context: Context, dark: Boolean, label: String): Button = Button(context).apply {
        text = label
        isAllCaps = false
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
        typeface = thickTitleTypeface()
        val fill = if (dark) Color.parseColor("#F3F0E8") else obsidianInk()
        val pressed = if (dark) Color.parseColor("#DCD6CA") else obsidianPressed()
        val fg = if (dark) Color.parseColor("#141413") else Color.parseColor("#FAF9F5")
        setTextColor(fg)
        stateListAnimator = null
        background = buttonBackground(context, fill, pressed)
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
        val pressed = if (dark) Color.parseColor("#383530") else Color.parseColor("#E3DED4")
        background = buttonBackground(context, fill, pressed, buttonBorderColor(dark))
        val pv = dp(context, 10)
        val ph = dp(context, 12)
        setPadding(ph, pv, ph, pv)
    }
}
