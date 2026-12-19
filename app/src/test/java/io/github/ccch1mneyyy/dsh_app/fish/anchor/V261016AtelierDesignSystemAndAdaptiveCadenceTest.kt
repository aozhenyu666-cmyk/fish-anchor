package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AdaptiveNudgeCadenceEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V261016AtelierDesignSystemAndAdaptiveCadenceTest {

    private fun resolveAppDir(): File {
        val candidates = listOf(File("."), File("app"), File("D:/code/fish-anchor/app"))
        return candidates.first { File(it, "src/main/assets/shared/porcelain_tokens.css").isFile }
    }

    @Test
    fun adaptiveCadenceCoversAllFourTiersAndLegitBreakValve() {
        val curfew = AdaptiveNudgeCadenceEngine.evaluate(
            AdaptiveNudgeCadenceEngine.CadenceInput(
                unansweredStreak = 4,
                daysSinceLastVerified = 3,
                energyScore = 1,
                breakBankMin = 30,
                hourOfDay = 23,
                liveOnline = false,
                activeFocusRunning = false,
                curfewHardActive = true,
            ),
        )
        assertEquals(AdaptiveNudgeCadenceEngine.InterventionTier.CURFEW_PROTECT, curfew.tier)
        assertFalse(curfew.offerLegitBreakValve)

        val flow = AdaptiveNudgeCadenceEngine.evaluate(
            AdaptiveNudgeCadenceEngine.CadenceInput(
                unansweredStreak = 3,
                daysSinceLastVerified = 2,
                energyScore = 3,
                breakBankMin = 20,
                hourOfDay = 14,
                liveOnline = true,
                activeFocusRunning = false,
                curfewHardActive = false,
            ),
        )
        assertEquals(AdaptiveNudgeCadenceEngine.InterventionTier.FLOW, flow.tier)
        assertFalse(flow.offerLegitBreakValve)

        val frictionWithBank = AdaptiveNudgeCadenceEngine.evaluate(
            AdaptiveNudgeCadenceEngine.CadenceInput(
                unansweredStreak = 2,
                daysSinceLastVerified = 0,
                energyScore = 2,
                breakBankMin = 10,
                hourOfDay = 15,
                liveOnline = false,
                activeFocusRunning = false,
                curfewHardActive = false,
            ),
        )
        assertEquals(AdaptiveNudgeCadenceEngine.InterventionTier.FRICTION_CHOICE, frictionWithBank.tier)
        assertTrue(frictionWithBank.offerLegitBreakValve)
        assertTrue(frictionWithBank.secondaryActionLabel.contains("10m 正当放风"))

        val frictionNoBank = AdaptiveNudgeCadenceEngine.evaluate(
            AdaptiveNudgeCadenceEngine.CadenceInput(
                unansweredStreak = 0,
                daysSinceLastVerified = 2,
                energyScore = 2,
                breakBankMin = 2,
                hourOfDay = 16,
                liveOnline = false,
                activeFocusRunning = false,
                curfewHardActive = false,
            ),
        )
        assertEquals(AdaptiveNudgeCadenceEngine.InterventionTier.FRICTION_CHOICE, frictionNoBank.tier)
        assertFalse(frictionNoBank.offerLegitBreakValve)

        val gentleLow = AdaptiveNudgeCadenceEngine.evaluate(
            AdaptiveNudgeCadenceEngine.CadenceInput(
                unansweredStreak = 0,
                daysSinceLastVerified = 0,
                energyScore = 2,
                breakBankMin = 0,
                hourOfDay = 9,
                liveOnline = false,
                activeFocusRunning = false,
                curfewHardActive = false,
            ),
        )
        assertEquals(AdaptiveNudgeCadenceEngine.InterventionTier.GENTLE_BATON, gentleLow.tier)
        assertEquals(10, gentleLow.suggestedMinutes)
    }

    @Test
    fun sharedPorcelainTokensOfflineAndLinkedAcrossCoreWebViews() {
        val appDir = resolveAppDir()
        val tokensCss = File(appDir, "src/main/assets/shared/porcelain_tokens.css").readText(Charsets.UTF_8)
        assertFalse(tokensCss.contains("http://"))
        assertFalse(tokensCss.contains("https://"))
        assertTrue(tokensCss.contains("prefers-reduced-motion"))
        assertTrue(tokensCss.contains("--ym-terracotta: #C96442"))

        for (rel in listOf(
            "src/main/assets/cockpit/index.html",
            "src/main/assets/sanctuary/index.html",
            "src/main/assets/planninghub/index.html",
            "src/main/assets/aicoach/index.html",
        )) {
            val html = File(appDir, rel).readText(Charsets.UTF_8)
            assertTrue("$rel must link shared porcelain_tokens.css", html.contains("../shared/porcelain_tokens.css"))
            assertFalse("$rel must remain offline", html.contains("http://") || html.contains("https://"))
        }
    }

    @Test
    fun aiCoachCockpitDecksAndContractsVerified() {
        val appDir = resolveAppDir()
        val coachHtml = File(appDir, "src/main/assets/aicoach/index.html").readText(Charsets.UTF_8)
        val coachJs = File(appDir, "src/main/assets/aicoach/aicoach.js").readText(Charsets.UTF_8)
        val coachCss = File(appDir, "src/main/assets/aicoach/aicoach.css").readText(Charsets.UTF_8)
        val coachKt = File(appDir, "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui/ApiCoachActivity.kt").readText(Charsets.UTF_8)

        assertTrue(coachHtml.contains("onLaunchLive6DScreenCoach()"))
        assertTrue(coachJs.contains("copyMsgAsMdCard"))
        assertTrue(coachKt.contains("fun launchLive6DScreenCoachFromCoach()"))
        assertTrue(coachKt.contains("fun copyMarkdownCard("))
        assertTrue(coachKt.contains("\"deepseek-v4.1-flash\""))

        // Preserve aicoach.css design contracts
        assertTrue(coachCss.contains("#F5F3EE"))
        assertTrue(coachCss.contains("#C96442"))
        assertTrue(coachCss.contains("Noto Serif CJK SC"))
        assertTrue(coachCss.contains("min-height: 44px"))
        assertTrue(coachCss.contains("prefers-reduced-motion: reduce"))
        assertFalse(coachCss.contains("#131824"))

        // Preserve cockpit/app.js contracts & new stacked decks
        val cockpitJs = File(appDir, "src/main/assets/cockpit/app.js").readText(Charsets.UTF_8)
        assertTrue(cockpitJs.contains("nowDeckOpen"))
        assertTrue(cockpitJs.contains("archiveDeckOpen"))
        assertTrue(cockpitJs.contains("openBrainOsTriggersSheet"))
        assertTrue(cockpitJs.contains("fireBrainOsTrigger"))
        assertTrue(cockpitJs.contains("1. @BrainOS 6 大超级触发器"))
        assertTrue(cockpitJs.contains("2. 长期规划、积木与快速开机总闸"))
        assertTrue(cockpitJs.contains("3. 四大部门、Obsidian 与历史账"))
        assertTrue(cockpitJs.contains("4. DeepSeek 引擎、实景演练与防线自检"))
        assertFalse(cockpitJs.contains("http://"))
        assertFalse(cockpitJs.contains("api.github.com"))
        assertFalse(cockpitJs.contains("硬件验收"))
        assertFalse(cockpitJs.contains("文本额 "))
    }
}
