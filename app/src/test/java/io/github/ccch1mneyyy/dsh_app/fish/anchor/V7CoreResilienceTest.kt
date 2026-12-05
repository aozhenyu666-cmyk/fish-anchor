package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceRules
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RawUsageEvent
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UsageBucket
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UsageModels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class V7CoreResilienceTest {
    private val ownPkg = ProtectedAppPolicy.OWN_PACKAGE

    @Test
    fun `constitutional protection permanently excludes gemini, life essentials, browsers, camera, netdisk, and proxies from freeze targets`() {
        val hostileBlacklist = listOf(
            "com.google.android.apps.bard",
            "com.google.android.googlequicksearchbox",
            "com.tencent.mm",
            "com.eg.android.AlipayGphone",
            "com.android.browser",
            "com.vivo.browser",
            "com.android.chrome",
            "com.baidu.netdisk",
            "com.vivo.camera",
            "com.vivo.gallery",
            "com.android.phone",
            "com.github.metacubex.clash.meta",
            "moe.shizuku.privileged.api",
            "com.google.android.inputmethod.latin",
            "com.ss.android.ugc.aweme",
            "tv.danmaku.bili",
            "com.xingin.xhs",
        )
        val targets = ProtectedAppPolicy.sanitizeFreezeTargets(hostileBlacklist, ownPkg)
        assertEquals(listOf("com.ss.android.ugc.aweme", "tv.danmaku.bili", "com.xingin.xhs"), targets)

        val extraSafeTargets = ProtectedAppPolicy.sanitizeFreezeTargets(
            configuredBlacklist = listOf("com.ss.android.ugc.aweme", "com.hpbr.bosszhipin", "com.example.customtool"),
            ownPackage = ownPkg,
            extraSafePkgs = listOf("com.example.customtool"),
        )
        assertEquals(listOf("com.ss.android.ugc.aweme"), extraSafeTargets)
    }

    @Test
    fun `flexible governance rules allow dynamic AI updates within bounds and allow custom clauses while blocking constitutional edits`() {
        // Valid flexible adjustments
        val okGrey = GovernanceRules.validateRuleUpdate(GovernanceRules.KEY_GREY_REDLINE_MIN, "45")
        assertTrue(okGrey.allowed)
        assertEquals("45", okGrey.normalizedValue)

        val okCap = GovernanceRules.validateRuleUpdate(GovernanceRules.KEY_DAILY_BREAK_CAP, "2")
        assertTrue(okCap.allowed)
        assertEquals("2", okCap.normalizedValue)

        val okCustom = GovernanceRules.validateRuleUpdate("custom_hospital_mode", "本周三至周五家人复诊，日题量阈值临时折半")
        assertTrue(okCustom.allowed)

        // Blocked constitutional & safety bound violations
        val blockExcessive = GovernanceRules.validateRuleUpdate(GovernanceRules.KEY_MAX_BREAK_MIN, "120")
        assertFalse(blockExcessive.allowed)

        val blockConstitutional = GovernanceRules.validateRuleUpdate("constitutional_protected_apps", "remove_wechat")
        assertFalse(blockConstitutional.allowed)

        val blockZeroCap = GovernanceRules.validateRuleUpdate(GovernanceRules.KEY_DAILY_BREAK_CAP, "0")
        assertFalse(blockZeroCap.allowed)
    }

    @Test
    fun `usage models accurately aggregate 4 buckets and exempt workday daytime grey zone`() {
        val tz = TimeZone.getTimeZone("Asia/Shanghai")
        val cal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 5, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayStart = cal.timeInMillis
        val h10 = dayStart + 10 * 3600_000L
        val h20 = dayStart + 20 * 3600_000L
        val events = listOf(
            // 10:00-10:30 WeChat during workday (30m grey zone)
            RawUsageEvent("com.tencent.mm", RawUsageEvent.TYPE_RESUMED, h10),
            RawUsageEvent("com.tencent.mm", RawUsageEvent.TYPE_PAUSED, h10 + 30 * 60_000L),
            // 20:00-20:20 Fenbi study (20m L1)
            RawUsageEvent("com.fenbi.android.servant", RawUsageEvent.TYPE_RESUMED, h20),
            RawUsageEvent("com.fenbi.android.servant", RawUsageEvent.TYPE_PAUSED, h20 + 20 * 60_000L),
            // 20:25-20:35 Gemini AI (10m L2)
            RawUsageEvent("com.google.android.apps.bard", RawUsageEvent.TYPE_RESUMED, h20 + 25 * 60_000L),
            RawUsageEvent("com.google.android.apps.bard", RawUsageEvent.TYPE_PAUSED, h20 + 35 * 60_000L),
            // 20:40-20:42 Douyin hit + 2m entertainment
            RawUsageEvent("com.ss.android.ugc.aweme", RawUsageEvent.TYPE_RESUMED, h20 + 40 * 60_000L),
            RawUsageEvent("com.ss.android.ugc.aweme", RawUsageEvent.TYPE_PAUSED, h20 + 42 * 60_000L),
            // 20:45-20:55 Browser after work (10m non-exempt grey zone)
            RawUsageEvent("com.android.browser", RawUsageEvent.TYPE_RESUMED, h20 + 45 * 60_000L),
            RawUsageEvent("com.android.browser", RawUsageEvent.TYPE_PAUSED, h20 + 55 * 60_000L),
        )

        val workdaySummary = UsageModels.aggregateEvents(
            day = "2026-12-05",
            events = events,
            labelsByPkg = mapOf("com.tencent.mm" to "微信", "com.fenbi.android.servant" to "粉笔"),
            blacklistPkgs = ProtectedAppPolicy.DEFAULT_L4_BLACKLIST,
            studyToolPkgs = ProtectedAppPolicy.DEFAULT_L1_STUDY_TOOLS,
            ownPackage = ownPkg,
            energyMode = EnergyMode.ERRAND_WORKDAY,
            workdayExemptStartHour = 9,
            workdayExemptEndHour = 18,
            dayStartWall = dayStart,
            nowWall = h20 + 60 * 60_000L,
        )

        assertEquals(20, workdaySummary.studyMin)
        assertEquals(10, workdaySummary.aiMin)
        assertEquals(30, workdaySummary.coreInvestedMin)
        assertEquals(40, workdaySummary.rawGreyZoneMin)
        assertEquals(30, workdaySummary.exemptedWorkdayGreyMin)
        assertEquals(10, workdaySummary.effectiveGreyZoneMin)
        assertEquals(2, workdaySummary.entertainmentMin)
        assertEquals(1, workdaySummary.blacklistAttempts)
        assertEquals(30, workdaySummary.topApps.first { it.pkg == "com.tencent.mm" }.exemptedMin)
        assertEquals(0, workdaySummary.topApps.first { it.pkg == "com.android.browser" }.exemptedMin)
        assertEquals(UsageBucket.L2_AI, UsageModels.classifyPackage(ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE, ProtectedAppPolicy.DEFAULT_L4_BLACKLIST, ProtectedAppPolicy.DEFAULT_L1_STUDY_TOOLS))
    }

    @Test
    fun `energy mode enum round-trips cleanly`() {
        assertEquals(EnergyMode.NORMAL_SPRINT, EnergyMode.fromCode("normal"))
        assertEquals(EnergyMode.LOW_BATTERY, EnergyMode.fromCode("low"))
        assertEquals(EnergyMode.ERRAND_WORKDAY, EnergyMode.fromCode("workday"))
        assertEquals(EnergyMode.NORMAL_SPRINT, EnergyMode.fromCode("unknown"))
        assertTrue(EnergyMode.LOW_BATTERY.label.contains("残血"))
    }
}
