package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AcousticCueKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AcousticGateInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AcousticLiveBridgeEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiSkillFirmware
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiSkillKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RawUsageEvent
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryWheelContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryWheelEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UsageModels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Calendar
import java.util.TimeZone

class V190AcousticQuizRikkaHubAnd24hTest {

    private fun resolveProjectRoot(): File {
        val candidates = listOf(File("."), File("app/.."), File("D:/code/fish-anchor"))
        return candidates.first { File(it, "app/src/main/assets/cockpit/app.js").exists() }
    }

    @Test
    fun acousticBridge_blocksScreenOffHeadsetOfflineAndCooldowns_firesOnlyWhenClear() {
        val now = 1_765_600_000_000L
        val base = AcousticGateInput(
            enabled = true,
            screenInteractive = true,
            keyguardLocked = false,
            liveHardwareOnline = true,
            headsetConnected = false,
            inPhoneCall = false,
            mediaVolumeZero = false,
            nowMs = now,
            lastGlobalSpeakMs = 0L,
            lastSameKindSpeakMs = 0L,
            kind = AcousticCueKind.POPUP_STALL_45S,
            focusAnchor = "资料分析P14前5题",
        )

        assertFalse(AcousticLiveBridgeEngine.evaluate(base.copy(screenInteractive = false)).allowSpeak)
        assertFalse(AcousticLiveBridgeEngine.evaluate(base.copy(keyguardLocked = true)).allowSpeak)
        assertFalse(AcousticLiveBridgeEngine.evaluate(base.copy(liveHardwareOnline = false)).allowSpeak)
        assertFalse(AcousticLiveBridgeEngine.evaluate(base.copy(headsetConnected = true)).allowSpeak)
        assertFalse(AcousticLiveBridgeEngine.evaluate(base.copy(mediaVolumeZero = true)).allowSpeak)
        assertFalse(AcousticLiveBridgeEngine.evaluate(base.copy(lastGlobalSpeakMs = now - 30_000L)).allowSpeak)

        val ok = AcousticLiveBridgeEngine.evaluate(base)
        assertTrue(ok.allowSpeak)
        assertTrue(ok.spokenDirective.contains("小鱼汇报"))
    }

    @Test
    fun usageAggregator_tracksFourSeparateHourlyBucketsWithoutBreakingLegacyStudyTotal() {
        val tz = TimeZone.getTimeZone("Asia/Shanghai")
        val dayStart = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 10, 4, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val events = listOf(
            RawUsageEvent("com.fenbi.android.servant", RawUsageEvent.TYPE_RESUMED, dayStart + 10 * 3600_000L),
            RawUsageEvent("com.fenbi.android.servant", RawUsageEvent.TYPE_PAUSED, dayStart + 10 * 3600_000L + 20 * 60_000L),
            RawUsageEvent("com.google.android.apps.bard", RawUsageEvent.TYPE_RESUMED, dayStart + 10 * 3600_000L + 21 * 60_000L),
            RawUsageEvent("com.google.android.apps.bard", RawUsageEvent.TYPE_PAUSED, dayStart + 10 * 3600_000L + 31 * 60_000L),
            RawUsageEvent("com.ss.android.ugc.aweme", RawUsageEvent.TYPE_RESUMED, dayStart + 11 * 3600_000L),
            RawUsageEvent("com.ss.android.ugc.aweme", RawUsageEvent.TYPE_PAUSED, dayStart + 11 * 3600_000L + 12 * 60_000L),
        )

        val sum = UsageModels.aggregateEvents(
            day = "2026-12-10",
            dayStartWall = dayStart,
            nowWall = dayStart + 12 * 3600_000L,
            events = events,
            labelsByPkg = emptyMap(),
            blacklistPkgs = ProtectedAppPolicy.DEFAULT_L4_BLACKLIST,
            studyToolPkgs = ProtectedAppPolicy.DEFAULT_L1_STUDY_TOOLS,
            energyMode = EnergyMode.NORMAL_SPRINT,
        )
        assertEquals(30, sum.hourlyStudyMin[14])
        assertEquals(10, sum.hourlyAiMin[14])
        assertEquals(12, sum.hourlyEntMin[15])
    }

    @Test
    fun sanctuaryWheel_prioritizesGeminiPlanCobuildOnZeroPlanDayAndSkillFirmwareValid() {
        val ctx = SanctuaryWheelContext(
            focusAnchor12 = "资料分析P14前5题",
            activeTrackTitle = "行测突破",
            currentSliceTitle = "",
            liveConnected = true,
            escalationStage = 0,
            todayCompletedSlices = 0,
            dailyTargetSlots = 16,
            breakBankMin = 5,
            openFragmentCount = 0,
            quizQuestionTitle = "题干",
            quizChoices = listOf("选项A长内容测试", "选项B长内容测试"),
            quizCorrectIndex = 0,
            quizExplain = "解析",
            recentCardCodes = emptyList(),
            seed = 7L,
            openSliceCount = 0,
        )
        val picked = SanctuaryWheelEngine.pickNextSpotlightCard(ctx)
        assertEquals(SanctuaryCardKind.GEMINI_PLAN_COBUILD, picked.kind)

        for (sk in GeminiSkillKind.entries) {
            val prompt = GeminiSkillFirmware.buildSkillPrompt(sk, "资料分析P14", 20, 0, "核对医保档案")
            assertTrue(prompt.contains(sk.code))
            assertTrue(prompt.length >= 60)
        }
    }

    @Test
    fun staticAudit_quizNoTruncation24hRefreshAndRikkaHubOfflineStudio() {
        val root = resolveProjectRoot()

        val quizKt = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui/QuizGateActivity.kt").readText()
        assertTrue("QuizGateActivity must scroll long stems", quizKt.contains("ScrollView(this).apply"))
        assertTrue("QuizGateActivity must wrap multiline options", quizKt.contains("isSingleLine = false"))

        val css = File(root, "app/src/main/assets/cockpit/styles.css").readText()
        assertTrue("cockpit CSS must wrap long quiz options", css.contains(".quiz-option-btn") && css.contains("white-space: normal !important"))

        val sanctuaryCss = File(root, "app/src/main/assets/sanctuary/sanctuary.css").readText()
        assertTrue("sanctuary CSS must wrap long quiz choices", sanctuaryCss.contains("white-space: normal"))

        val mainKt = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui/MainActivity.kt").readText()
        assertTrue("MainActivity onResume must refresh UsageStats", mainKt.contains("UsageStatsCollector.refreshAsyncIfStale"))

        val aiHtml = File(root, "app/src/main/assets/aicoach/index.html").readText()
        assertFalse("RikkaHub studio HTML must stay offline without CDN", aiHtml.contains("http://") || aiHtml.contains("https://"))

        val cockpitJs = File(root, "app/src/main/assets/cockpit/app.js").readText()
        assertTrue("24h strip must link into horizon day view", cockpitJs.contains("drillToday24h"))
    }
}
