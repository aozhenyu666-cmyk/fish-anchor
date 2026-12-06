package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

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
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Style B — Minimal Monochrome Swiss / Linear / Mindful Design System:
 * - Pure Canvas (#FAFAFA light / #090A0C dark) + Crisp Surface (#FFFFFF / #121418) + Hairline Structure
 * - Single cool emerald signal (#0D9468) + high-contrast monochrome inverted primary CTAs
 * - High weight contrast: 650-weight tight headings paired with airy 400-weight body copy and RippleDrawable feedback
 */
object ClaudeTheme {
    fun isDark(context: Context): Boolean =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density + 0.5f).toInt()

    // Monochrome Canvas & Surface tokens
    fun bgColor(dark: Boolean): Int = Color.parseColor(if (dark) "#090A0C" else "#FAFAFA")
    fun cardColor(dark: Boolean): Int = Color.parseColor(if (dark) "#121418" else "#FFFFFF")
    fun softPillColor(dark: Boolean): Int = Color.parseColor(if (dark) "#1B1E24" else "#F1F3F5")
    fun hairlineColor(dark: Boolean): Int = Color.parseColor(if (dark) "#232730" else "#E6E8EC")
    fun buttonBorderColor(dark: Boolean): Int = Color.parseColor(if (dark) "#2E3340" else "#DCDFE5")
    fun inkPrimary(dark: Boolean): Int = Color.parseColor(if (dark) "#F4F5F7" else "#0B0D10")
    fun inkBody(dark: Boolean): Int = Color.parseColor(if (dark) "#C9CDD6" else "#262A30")
    fun inkMuted(dark: Boolean): Int = Color.parseColor(if (dark) "#7D8492" else "#717782")

    fun signalAccent(): Int = Color.parseColor("#0D9468")
    fun terracotta(): Int = signalAccent()
    fun terracottaPressed(): Int = Color.parseColor("#0A7A55")
    fun obsidianInk(): Int = Color.parseColor("#0B0D10")
    fun obsidianPressed(): Int = Color.parseColor("#22262E")
    fun okGreen(): Int = Color.parseColor("#0D9468")
    fun warnAmber(): Int = Color.parseColor("#B45309")
    fun errRed(): Int = Color.parseColor("#DC2626")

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

    fun cardDrawable(context: Context, dark: Boolean, cornerDp: Int = 18): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, cornerDp).toFloat()
        setColor(cardColor(dark))
        setStroke(dp(context, 1).coerceAtLeast(1), hairlineColor(dark))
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
        setColor(if (dark) Color.parseColor("#13151A") else Color.parseColor("#F5F6F8"))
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
        val rippleTint = if (dark) Color.parseColor("#323742") else Color.parseColor("#DDE1E7")
        background = buttonBackground(context, softPillColor(dark), rippleTint, radiusDp = 999)
        setPadding(dp(context, 12), dp(context, 6), dp(context, 12), dp(context, 6))
        isClickable = true
        isFocusable = true
        gravity = Gravity.CENTER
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
        val rippleTint = if (dark) Color.parseColor("#2A2E38") else Color.parseColor("#EAECEF")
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
        val fill = if (dark) Color.parseColor("#F4F5F7") else obsidianInk()
        val pressed = if (dark) Color.parseColor("#CFD4DC") else obsidianPressed()
        val fg = if (dark) Color.parseColor("#090A0C") else Color.parseColor("#FFFFFF")
        setTextColor(fg)
        stateListAnimator = null
        background = buttonBackground(context, fill, pressed)
        val pv = dp(context, 12)
        val ph = dp(context, 14)
        setPadding(ph, pv, ph, pv)
    }

    fun makeInkButton(context: Context, dark: Boolean, label: String): Button = Button(context).apply {
        text = label
        isAllCaps = false
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
        typeface = thickTitleTypeface()
        val fill = if (dark) Color.parseColor("#F4F5F7") else obsidianInk()
        val pressed = if (dark) Color.parseColor("#CFD4DC") else obsidianPressed()
        val fg = if (dark) Color.parseColor("#090A0C") else Color.parseColor("#FFFFFF")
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
        val pressed = if (dark) Color.parseColor("#2A2E38") else Color.parseColor("#DFE3E8")
        background = buttonBackground(context, fill, pressed, buttonBorderColor(dark))
        val pv = dp(context, 10)
        val ph = dp(context, 12)
        setPadding(ph, pv, ph, pv)
    }
}
