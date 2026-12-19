package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Calendar
import java.util.TimeZone

class V26131NoFalseKickoutAndSafeInsetsTest {
    private fun appDir(): File =
        listOf(File("app"), File(".")).first { File(it, "src/main/AndroidManifest.xml").exists() }

    private fun weekdayBusyMs(): Long =
        Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply {
            set(2026, Calendar.DECEMBER, 21, 10, 0, 0)
        }.timeInMillis

    @Test
    fun `unclassified general apps like WeChat and browser are never hard-kicked at 25m`() {
        val now = weekdayBusyMs()
        val policy = RuntimePolicyConfig()
        val dayMode = DayModeTruthEngine.resolve(policy, now)

        for (pkg in listOf("com.tencent.mm", "com.android.chrome", "com.github.android")) {
            val dec = ThreeTierLockEngine.evaluate(
                ThreeTierLockInput(
                    frontPackage = pkg,
                    isBufferUtility = false,
                    isEntertainmentBlacklist = false,
                    dayMode = dayMode,
                    policy = policy,
                    pkgUsedTodaySec = 60 * 60, // 60m used today
                    nowMs = now,
                ),
            )
            assertEquals("$pkg must not be classified into BUFFER_TIMED", LockTier.ABSOLUTE_WHITELIST, dec.tier)
            assertEquals("$pkg must be allowed past ThreeTierLockEngine", ThreeTierDecisionKind.ALLOW, dec.kind)
            assertFalse("$pkg must never trigger shouldKickHome", dec.shouldKickHome)
        }
    }

    @Test
    fun `rest day or paused guard bypasses all ThreeTier hard blocks even over cap`() {
        val now = weekdayBusyMs()
        val policy = RuntimePolicyConfig()
        val dayMode = DayModeTruthEngine.resolve(policy, now)

        val dec = ThreeTierLockEngine.evaluate(
            ThreeTierLockInput(
                frontPackage = "com.ss.android.ugc.aweme",
                isEntertainmentBlacklist = true,
                entTotalTodaySec = 9999,
                rolling10mEntHopSec = 500,
                dayMode = dayMode,
                policy = policy,
                isRestOrPaused = true,
                nowMs = now,
            ),
        )
        assertEquals(ThreeTierDecisionKind.ALLOW, dec.kind)
        assertFalse(dec.shouldKickHome)
    }

    @Test
    fun `a11y shortcut guard and weekend flag and safe insets guards hold`() {
        val base = File(appDir(), "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor")
        val a11ySrc = File(base, "service/AnchorA11yService.kt").readText(Charsets.UTF_8)
        assertTrue(a11ySrc.contains("val allowHardKickShortcut = frontInBlacklist &&"))
        assertTrue(a11ySrc.contains("!restDayActive &&"))
        assertTrue(a11ySrc.contains("!sanctuaryPaused &&"))
        assertTrue(a11ySrc.contains("eveningAlwaysGuardBlacklist = !dayModeV2612.isWeekend && !restDayActive"))
        assertFalse(a11ySrc.contains("eveningAlwaysGuardBlacklist = !dayModeV2612.isWeekend || threeTierDec.kind !="))

        val themeSrc = File(base, "ui/ClaudeTheme.kt").readText(Charsets.UTF_8)
        assertTrue(themeSrc.contains("if (activity.isFinishing || activity.isDestroyed) return"))
        assertTrue(themeSrc.contains("window.decorView.post {"))
        assertTrue(themeSrc.contains("window.insetsController?.let"))

        val mainSrc = File(base, "ui/MainActivity.kt").readText(Charsets.UTF_8)
        val setContentIdx = mainSrc.indexOf("setContentView(webView)")
        val applyBarsIdx = mainSrc.indexOf("applyPorcelainSystemBars()", startIndex = setContentIdx.coerceAtLeast(0))
        assertTrue("MainActivity must call applyPorcelainSystemBars() after setContentView(webView)", setContentIdx > 0 && applyBarsIdx > setContentIdx)
        assertTrue(mainSrc.contains("buildCompanionOsSnapshotJsonUnsafe"))
    }

    @Test
    fun `all JavascriptInterface methods in MainActivity live inside inner class YumaoJsBridge`() {
        val base = File(appDir(), "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor")
        val mainSrc = File(base, "ui/MainActivity.kt").readText(Charsets.UTF_8)
        val bridgeStart = mainSrc.indexOf("inner class YumaoJsBridge {")
        val handleStart = mainSrc.indexOf("private fun handleNativeAction(")
        assertTrue("YumaoJsBridge must precede handleNativeAction", bridgeStart > 0 && handleStart > bridgeStart)

        var idx = mainSrc.indexOf("@JavascriptInterface")
        var count = 0
        while (idx >= 0) {
            count++
            assertTrue(
                "@JavascriptInterface at char $idx must live inside YumaoJsBridge ($bridgeStart..$handleStart)",
                idx in bridgeStart until handleStart,
            )
            idx = mainSrc.indexOf("@JavascriptInterface", startIndex = idx + 1)
        }
        assertTrue("Expected at least 110 @JavascriptInterface methods in MainActivity, found $count", count >= 110)

        val bridgeBody = mainSrc.substring(bridgeStart, handleStart)
        for (method in listOf(
            "getCompanionOsSnapshotJson",
            "redeemRewardAppV2612",
            "syncStatusBarToneV2613",
            "openPlanningHubV2613",
            "launchGeminiLiveCoachV2613",
            "listBrainOsTriggersV2613",
        )) {
            assertTrue("Expected $method inside YumaoJsBridge", bridgeBody.contains("fun $method("))
        }
    }
}
