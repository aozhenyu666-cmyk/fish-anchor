package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EyeThemeMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EyeThemePalette
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiLiveDetector
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiLiveHealth
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiUsageSnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PackageProbeInfo
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PopupVisualArchetype
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCardEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveCardKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RawUsageEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V75EyeThemeGeminiAndPopupsTest {

    @Test
    fun `eye theme palettes meet low-glare luminance bounds and WCAG AAA contrast guardrails`() {
        val lightWarm = EyeThemePalette.resolvePalette(EyeThemeMode.WARM_SAGE_LIGHT.code, systemNight = false)
        val lightGreen = EyeThemePalette.resolvePalette(EyeThemeMode.MIST_EUCALYPTUS.code, systemNight = false)
        val darkCharcoal = EyeThemePalette.resolvePalette(EyeThemeMode.SOFT_CHARCOAL_DARK.code, systemNight = false)
        val followDay = EyeThemePalette.resolvePalette(EyeThemeMode.FOLLOW_SYSTEM.code, systemNight = false)
        val followNight = EyeThemePalette.resolvePalette(EyeThemeMode.FOLLOW_SYSTEM.code, systemNight = true)

        assertEquals(EyeThemePalette.WARM_SAGE_LIGHT.id, followDay.id)
        assertEquals(EyeThemePalette.SOFT_CHARCOAL_DARK.id, followNight.id)

        // Ensure low-glare matte light surfaces (< 0.85 relative luminance vs blinding #FAFAFA ~ 0.96)
        assertTrue(EyeThemePalette.relativeLuminance(lightWarm.bg) < 0.85)
        assertTrue(EyeThemePalette.relativeLuminance(lightWarm.card) < 0.89)
        assertTrue(EyeThemePalette.relativeLuminance(lightGreen.bg) < 0.80)

        // Ensure soft charcoal dark is warmer/higher luminance than OLED pure black (#090A0C ~ 0.0028)
        assertTrue(EyeThemePalette.relativeLuminance(darkCharcoal.bg) > 0.01)

        // Primary text contrast >= 7.0 on both bg and card across every eye-care palette
        listOf(lightWarm, lightGreen, darkCharcoal).forEach { pal ->
            val bgRatio = EyeThemePalette.contrastRatio(pal.inkPrimary, pal.bg)
            val cardRatio = EyeThemePalette.contrastRatio(pal.inkPrimary, pal.card)
            assertTrue("Contrast on bg too low for ${pal.id}: $bgRatio", bgRatio >= 7.0)
            assertTrue("Contrast on card too low for ${pal.id}: $cardRatio", cardRatio >= 7.0)
        }
    }

    @Test
    fun `gemini live health matrix covers active, ready, network blocked, suspended, and missing`() {
        val okBard = PackageProbeInfo(ProtectedAppPolicy.GEMINI_PACKAGE, "Gemini", true, true, false, "1.0", true)
        val okGoogle = PackageProbeInfo(ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE, "Google", true, true, false, "15.0", true)
        val okGms = PackageProbeInfo("com.google.android.gms", "GMS", true, true, false, "24.0", true)
        val missing = PackageProbeInfo(ProtectedAppPolicy.GEMINI_PACKAGE, "Gemini", false, false, false, "未安装", true)
        val suspended = okBard.copy(suspended = true)
        val activeUsage = GeminiUsageSnapshot(18, 2, 1_796_600_000_000L, 6, activeWithin5Min = true, recent7dMin = 42)
        val idleUsage = GeminiUsageSnapshot(0, 0, 0L, 0, activeWithin5Min = false, recent7dMin = 12)

        assertEquals(
            GeminiLiveHealth.LIVE_ACTIVE,
            GeminiLiveDetector.evaluateHealth(okBard, okGoogle, okGms, true, true, true, true, activeUsage).first,
        )
        assertEquals(
            GeminiLiveHealth.READY,
            GeminiLiveDetector.evaluateHealth(okBard, okGoogle, okGms, true, true, true, false, idleUsage).first,
        )
        assertEquals(
            GeminiLiveHealth.NETWORK_BLOCKED,
            GeminiLiveDetector.evaluateHealth(okBard, okGoogle, okGms, true, false, false, false, idleUsage).first,
        )
        assertEquals(
            GeminiLiveHealth.SUSPENDED_WARNING,
            GeminiLiveDetector.evaluateHealth(suspended, okGoogle, okGms, true, true, true, false, idleUsage).first,
        )
        assertEquals(
            GeminiLiveHealth.NOT_INSTALLED,
            GeminiLiveDetector.evaluateHealth(missing, missing.copy(pkg = ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE), okGms, true, true, true, false, idleUsage).first,
        )
    }

    @Test
    fun `gemini usage snapshot extracts today minutes, launch count, and 5-minute recency`() {
        val dayStart = 1_796_572_800_000L
        val nowWall = dayStart + 3_600_000L
        val events = listOf(
            RawUsageEvent(ProtectedAppPolicy.GEMINI_PACKAGE, RawUsageEvent.TYPE_RESUMED, dayStart + 600_000L),
            RawUsageEvent(ProtectedAppPolicy.GEMINI_PACKAGE, RawUsageEvent.TYPE_PAUSED, dayStart + 1_200_000L), // 10m
            RawUsageEvent(ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE, RawUsageEvent.TYPE_RESUMED, nowWall - 180_000L),
            RawUsageEvent(ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE, RawUsageEvent.TYPE_PAUSED, nowWall - 60_000L), // 2m
        )
        val snap = GeminiLiveDetector.extractGeminiUsageSnapshot(events, nowWall, dayStart, recent7dMin = 30)
        assertEquals(12, snap.todayMin)
        assertEquals(2, snap.todayLaunches)
        assertEquals(2, snap.lastSessionMin)
        assertTrue(snap.activeWithin5Min)
        assertEquals(30, snap.recent7dMin)

        val staleSnap = GeminiLiveDetector.extractGeminiUsageSnapshot(
            events,
            nowWall = nowWall + 20 * 60_000L,
            dayStartWall = dayStart,
            recent7dMin = 5,
        )
        assertFalse(staleSnap.activeWithin5Min)
        assertEquals(12, staleSnap.recent7dMin)
    }

    @Test
    fun `all proactive card kinds map cleanly to 6 distinct visual archetypes`() {
        val mapped = ProactiveCardKind.entries.map { ProactiveCardEngine.visualArchetypeFor(it) }
        assertEquals(ProactiveCardKind.entries.size, mapped.size)
        assertEquals(PopupVisualArchetype.entries.size, mapped.distinct().size)
        assertEquals(6, mapped.distinct().size)
    }
}
