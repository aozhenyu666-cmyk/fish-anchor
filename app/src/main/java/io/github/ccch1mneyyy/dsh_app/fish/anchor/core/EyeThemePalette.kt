package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

enum class EyeThemeMode(
    val code: String,
    val shortLabel: String,
    val label: String,
    val subtitle: String,
) {
    FOLLOW_SYSTEM("follow_system", "随系统", "跟随系统护眼", "浅色自动用暖米纸，深色自动用暖炭灰"),
    WARM_SAGE_LIGHT("sage_paper", "暖米纸", "护眼暖米纸", "低眩光哑光米纸底色，长时间看字不刺眼"),
    MIST_EUCALYPTUS("eucalyptus", "豆沙绿", "豆沙护眼绿", "柔和淡豆沙绿纸感，缓解强白屏眼压"),
    SOFT_CHARCOAL_DARK("charcoal_dark", "暖炭灰", "暖炭深灰夜览", "柔灰防 OLED 纯黑散光重影，适合夜间与弱光"),
    ;

    companion object {
        fun fromCode(code: String?): EyeThemeMode =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: FOLLOW_SYSTEM
    }
}

data class EyePaletteHex(
    val id: String,
    val isDark: Boolean,
    val bg: String,
    val card: String,
    val softPill: String,
    val hairline: String,
    val buttonBorder: String,
    val inputFill: String,
    val inkPrimary: String,
    val inkBody: String,
    val inkMuted: String,
    val signalAccent: String,
    val ctaFill: String,
    val ctaPressed: String,
    val ctaInk: String,
    val warnAmber: String,
    val errRed: String,
    val rippleTint: String,
)

/**
 * Pure JVM-testable anti-glare eye-care palette definitions & WCAG luminance/contrast helpers.
 * Replaces blinding #FFFFFF/#FAFAFA whites and OLED-halo #090A0C blacks with low-glare matte paper/charcoal tones.
 */
object EyeThemePalette {
    val WARM_SAGE_LIGHT = EyePaletteHex(
        id = "sage_paper",
        isDark = false,
        bg = "#E8E5DA",
        card = "#F2EFE6",
        softPill = "#DEDAD0",
        hairline = "#CCC8BC",
        buttonBorder = "#BEB9AC",
        inputFill = "#EAE7DD",
        inkPrimary = "#2A2D28",
        inkBody = "#3F443C",
        inkMuted = "#696E65",
        signalAccent = "#2B6E5C",
        ctaFill = "#2F3A35",
        ctaPressed = "#3E4C46",
        ctaInk = "#F2EFE6",
        warnAmber = "#9A611E",
        errRed = "#A6423B",
        rippleTint = "#CFCBC0",
    )

    val MIST_EUCALYPTUS = EyePaletteHex(
        id = "eucalyptus",
        isDark = false,
        bg = "#D7E2D7",
        card = "#E4EDE4",
        softPill = "#CAD8CA",
        hairline = "#B5C6B5",
        buttonBorder = "#A5B8A5",
        inputFill = "#DDE8DD",
        inkPrimary = "#212E24",
        inkBody = "#334236",
        inkMuted = "#586A5C",
        signalAccent = "#246652",
        ctaFill = "#263B2F",
        ctaPressed = "#344E40",
        ctaInk = "#E8F0E8",
        warnAmber = "#8F5A1C",
        errRed = "#9E3F39",
        rippleTint = "#BDD0BD",
    )

    val SOFT_CHARCOAL_DARK = EyePaletteHex(
        id = "charcoal_dark",
        isDark = true,
        bg = "#1D1F1D",
        card = "#262926",
        softPill = "#303430",
        hairline = "#3A3F3A",
        buttonBorder = "#464C46",
        inputFill = "#222522",
        inkPrimary = "#D6D4CA",
        inkBody = "#B8B7AE",
        inkMuted = "#8A8D84",
        signalAccent = "#5BA18B",
        ctaFill = "#CFCDBE",
        ctaPressed = "#B5B3A4",
        ctaInk = "#1D1F1D",
        warnAmber = "#C7924B",
        errRed = "#C76B63",
        rippleTint = "#3B403B",
    )

    fun resolvePalette(modeCode: String?, systemNight: Boolean): EyePaletteHex =
        when (EyeThemeMode.fromCode(modeCode)) {
            EyeThemeMode.WARM_SAGE_LIGHT -> WARM_SAGE_LIGHT
            EyeThemeMode.MIST_EUCALYPTUS -> MIST_EUCALYPTUS
            EyeThemeMode.SOFT_CHARCOAL_DARK -> SOFT_CHARCOAL_DARK
            EyeThemeMode.FOLLOW_SYSTEM -> if (systemNight) SOFT_CHARCOAL_DARK else WARM_SAGE_LIGHT
        }

    fun swatchHexForMode(mode: EyeThemeMode, systemNight: Boolean): String = when (mode) {
        EyeThemeMode.FOLLOW_SYSTEM -> if (systemNight) SOFT_CHARCOAL_DARK.bg else WARM_SAGE_LIGHT.bg
        EyeThemeMode.WARM_SAGE_LIGHT -> WARM_SAGE_LIGHT.bg
        EyeThemeMode.MIST_EUCALYPTUS -> MIST_EUCALYPTUS.bg
        EyeThemeMode.SOFT_CHARCOAL_DARK -> SOFT_CHARCOAL_DARK.bg
    }

    fun relativeLuminance(hex: String): Double {
        val clean = hex.trim().removePrefix("#")
        require(clean.length == 6) { "Expected 6-digit hex color: $hex" }
        val r = clean.substring(0, 2).toInt(16) / 255.0
        val g = clean.substring(2, 4).toInt(16) / 255.0
        val b = clean.substring(4, 6).toInt(16) / 255.0
        fun lin(c: Double): Double = if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        return 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b)
    }

    fun contrastRatio(fgHex: String, bgHex: String): Double {
        val l1 = relativeLuminance(fgHex)
        val l2 = relativeLuminance(bgHex)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }
}
