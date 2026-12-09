package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CrashRecord
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DailyOutputMetrics
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TelemetryBlackboxEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TelemetryDaySnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V181TelemetryBlackboxAndMaestroCiTest {

    private fun resolveProjectRoot(): File {
        val candidates = listOf(File("."), File("app/.."), File("D:/code/fish-anchor"))
        return candidates.first { File(it, "app/src/main/assets/cockpit/app.js").exists() }
    }

    @Test
    fun telemetryEngine_roundTripsCountersCrashesGapsAndGithubPayload() {
        assertNull(TelemetryBlackboxEngine.validateRepoSlug(""))
        assertNull(TelemetryBlackboxEngine.validateRepoSlug("bad repo"))
        assertEquals(
            "aozhenyu666-cmyk/fish-anchor-telemetry",
            TelemetryBlackboxEngine.validateRepoSlug("https://github.com/aozhenyu666-cmyk/fish-anchor-telemetry.git"),
        )
        assertEquals("****abcd", TelemetryBlackboxEngine.maskToken("github_pat_123456abcd"))
        assertEquals("", TelemetryBlackboxEngine.maskToken("   "))

        // Corrupt JSON safety
        val safe = TelemetryBlackboxEngine.decodeSnapshot("{corrupt-json", "2026-12-10")
        assertEquals("2026-12-10", safe.day)
        assertTrue(safe.counters.isEmpty())

        val snap = TelemetryDaySnapshot(
            day = "2026-12-10",
            deviceModel = "iQOO 12",
            generatedAtIso = "2026-12-10T22:00:00+08:00",
            dailyOutput = DailyOutputMetrics(
                studyMin = 120,
                aiMin = 30,
                greyMin = 15,
                liveOnlineMin = 90,
                verificationsDone = 8,
                a11yAliveNow = true,
                shizukuAliveNow = true,
            ),
        )
        TelemetryBlackboxEngine.incrementCounter(snap, "app_launch", 2)
        TelemetryBlackboxEngine.incrementCounter(snap, "policy_desktop_reclaim", 3)
        TelemetryBlackboxEngine.appendCrash(
            snap,
            CrashRecord("2026-12-10T10:00:00+08:00", "uncaught_jvm", "main", "NPE", "at Foo.bar(Foo.kt:12)"),
        )
        TelemetryBlackboxEngine.appendA11yGap(snap, 48, "14:20:05")

        val json = TelemetryBlackboxEngine.encodeSnapshot(snap)
        val decoded = TelemetryBlackboxEngine.decodeSnapshot(json, "2026-12-10")
        assertEquals(2, decoded.counters["app_launch"])
        assertEquals(3, decoded.counters["policy_desktop_reclaim"])
        assertEquals(1, decoded.counters["uncaught_crash"])
        assertEquals(1, decoded.counters["a11y_watchdog_gap_30s"])
        assertEquals(1, decoded.recentCrashes.size)
        assertEquals("14:20:05 (+48s)", decoded.a11yGapLog.first())
        assertEquals(120, decoded.dailyOutput.studyMin)
        assertTrue(decoded.dailyOutput.a11yAliveNow)

        val putNoSha = TelemetryBlackboxEngine.buildGitHubContentsPayload(json, "msg", null)
        assertFalse(putNoSha.contains("\"sha\""))
        val putWithSha = TelemetryBlackboxEngine.buildGitHubContentsPayload(json, "msg", "abc123sha")
        assertTrue(putWithSha.contains("\"sha\":\"abc123sha\""))
        assertTrue(putWithSha.contains("\"branch\":\"main\""))
    }

    @Test
    fun staticAudit_maestroFlowsWorkflowAndZeroHttpInAssets() {
        val root = resolveProjectRoot()

        val wf = File(root, ".github/workflows/maestro-e2e.yml")
        assertTrue("Missing .github/workflows/maestro-e2e.yml", wf.exists())
        val wfText = wf.readText()
        assertTrue(wfText.contains("android-emulator-runner"))
        assertTrue(wfText.contains("maestro test .maestro/"))

        val f1 = File(root, ".maestro/01_cockpit_full_walkthrough.yaml")
        val f2 = File(root, ".maestro/02_sanctuary_fullscreen_flow.yaml")
        assertTrue(f1.exists() && f2.exists())
        assertTrue(f1.readText().contains("io.github.ccch1mneyyy.dsh_app.fish.anchor"))

        val appKt = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/YumaoApplication.kt").readText()
        assertTrue(appKt.contains("installGlobalCrashHandler"))

        val cockpitHtml = File(root, "app/src/main/assets/cockpit/index.html").readText()
        assertFalse("cockpit/index.html must stay 100% offline with zero http URLs", cockpitHtml.contains("http://") || cockpitHtml.contains("https://"))

        val cockpitJs = File(root, "app/src/main/assets/cockpit/app.js").readText()
        assertFalse("cockpit/app.js must not embed external CDN script/http URLs", cockpitJs.contains("http://") || cockpitJs.contains("api.github.com"))
        assertTrue(cockpitJs.contains("openTelemetrySheet"))
    }
}
