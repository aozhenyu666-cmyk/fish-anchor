package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ArbitratedSurfaceKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayJournalNote
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QuarterGoalItem
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryWheelContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryWheelEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SurfaceArbitrationInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SurfaceArbitratorEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WeekPlanRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

class V160SanctuaryWheelArbitratorAndFractalHorizonTest {

    private fun resolveProjectRoot(): File {
        val candidates = listOf(
            File("."),
            File("app/.."),
            File("D:/code/fish-anchor"),
        )
        return candidates.first { File(it, "app/src/main/assets/cockpit/app.js").exists() }
    }

    @Test
    fun surfaceArbitrator_suppressesFloatingOverlaysInsideOwnUiAndSanctuary() {
        val vOwn = SurfaceArbitratorEngine.evaluate(
            SurfaceArbitrationInput(
                frontPackage = "io.github.ccch1mneyyy.dsh_app.fish.anchor",
                ownAppPackage = "io.github.ccch1mneyyy.dsh_app.fish.anchor",
                ownUiResumed = false,
                sanctuaryResumed = true,
                proactivePopupShowing = false,
                liveEnforcerShowing = false,
                overlayGuardShowing = true,
                isImePackage = false,
                isSystemEssential = false,
                isGeminiOrHelper = false,
                isSafeOrWhitelisted = true,
                isBlacklistedOrOutsidePortal = false,
                sanctuaryMode = SanctuaryEnforcementMode.TRIAL_SOFT,
                sanctuaryTrialPaused = false,
                mandatoryTakeoverPending = true,
                escalationStage = 2,
                liveRequiredMissing = true,
            ),
        )
        assertEquals(ArbitratedSurfaceKind.SUPPRESS_OWN_UI, vOwn.surface)
        assertTrue(vOwn.shouldSuppressFloatingOverlays)
        assertFalse(vOwn.shouldPullBackToSanctuary)
    }

    @Test
    fun surfaceArbitrator_blocksSwipeAwayEscapeOnEscalation() {
        val vEscape = SurfaceArbitratorEngine.evaluate(
            SurfaceArbitrationInput(
                frontPackage = "com.miui.home",
                ownAppPackage = "io.github.ccch1mneyyy.dsh_app.fish.anchor",
                ownUiResumed = false,
                sanctuaryResumed = false,
                proactivePopupShowing = false,
                liveEnforcerShowing = false,
                overlayGuardShowing = false,
                isImePackage = false,
                isSystemEssential = false,
                isGeminiOrHelper = false,
                isSafeOrWhitelisted = true,
                isBlacklistedOrOutsidePortal = false,
                sanctuaryMode = SanctuaryEnforcementMode.TRIAL_SOFT,
                sanctuaryTrialPaused = true,
                mandatoryTakeoverPending = true,
                escalationStage = 3,
                liveRequiredMissing = false,
            ),
        )
        assertEquals(ArbitratedSurfaceKind.SANCTUARY_MANDATORY_TAKEOVER, vEscape.surface)
        assertTrue(vEscape.shouldPullBackToSanctuary)
    }

    @Test
    fun sanctuaryWheelEngine_rotatesAntiRepeatAndHandlesQuizCards() {
        val ctx = SanctuaryWheelContext(
            focusAnchor12 = "资料分析第1篇前5题",
            activeTrackTitle = "省考行测突破",
            currentSliceTitle = "2026真题15m",
            liveConnected = false,
            escalationStage = 0,
            todayCompletedSlices = 4,
            dailyTargetSlots = 20,
            breakBankMin = 8,
            openFragmentCount = 2,
            quizQuestionTitle = "增长率计算公式核心分母是？",
            quizChoices = listOf("基期量", "现期量"),
            quizCorrectIndex = 0,
            quizExplain = "增长率 = 增长量 / 基期量",
            recentCardCodes = listOf(SanctuaryCardKind.WHEEL_IGNITE.code, SanctuaryCardKind.NEXT_SLICE_EXECUTE.code),
            seed = 42L,
        )
        val picked = SanctuaryWheelEngine.pickNextSpotlightCard(ctx)
        assertNotEquals(SanctuaryCardKind.WHEEL_IGNITE, picked.kind)
        assertNotEquals(SanctuaryCardKind.NEXT_SLICE_EXECUTE, picked.kind)
    }

    @Test
    fun hierarchicalHorizonEngine_aggregatesYearMonthWeekAndRoundTripsJson() {
        val today = LocalDate.of(2026, 12, 9)
        val wk = HierarchicalHorizonEngine.isoWeekKey(today)
        assertEquals("2026-W50", wk)
        assertEquals("2026-W51", HierarchicalHorizonEngine.shiftWeekKey(wk, 1, today))
        assertEquals("2026-11", HierarchicalHorizonEngine.shiftMonthKey("2026-12", -1, today))

        val counts = mapOf(
            "2026-12-08" to 5,
            "2026-12-09" to 8,
            "2026-11-20" to 10,
        )
        val qGoals = listOf(QuarterGoalItem("q4_1", 4, "行测套卷稳定72+", "连续3套>=72", false))
        val yVm = HierarchicalHorizonEngine.buildYearViewModel(
            year = 2026,
            yearVisionGoals = listOf("2026上岸"),
            quarterGoals = qGoals,
            dailySlotCounts = counts,
            dailyTargetSlots = 20,
            activeTracksCount = 2,
        )
        assertEquals(23, yVm.totalVerifiedSlots)
        assertEquals(13, yVm.months[11].verifiedSlots)

        val wpMap = mapOf(wk to WeekPlanRecord(wk, focusOneThing = "资料分析提速", dayNotes = mapOf("2026-12-09" to "做完P14")))
        val djMap = mapOf("2026-12-09" to DayJournalNote("2026-12-09", focusLine = "上午纸笔起手", energyScore = 4, summaryLine = "未碰手机"))

        val mVm = HierarchicalHorizonEngine.buildMonthViewModel("2026-12", today, counts, 20, wpMap, djMap)
        assertEquals(42, mVm.cells.size)
        assertEquals(13, mVm.monthTotalSlots)

        val wVm = HierarchicalHorizonEngine.buildWeekViewModel(wk, today, counts, 20, wpMap[wk])
        assertEquals(7, wVm.days.size)
        assertEquals(13, wVm.totalVerifiedSlots)
        assertEquals("做完P14", wVm.days.first { it.dayKey == "2026-12-09" }.planNote)

        val qDecoded = HierarchicalHorizonEngine.decodeQuarterGoals(HierarchicalHorizonEngine.encodeQuarterGoals(qGoals))
        assertEquals(qGoals, qDecoded)
        val wpDecoded = HierarchicalHorizonEngine.decodeWeekPlans(HierarchicalHorizonEngine.encodeWeekPlans(wpMap))
        assertEquals("资料分析提速", wpDecoded[wk]?.focusOneThing)
        val djDecoded = HierarchicalHorizonEngine.decodeDayJournals(HierarchicalHorizonEngine.encodeDayJournals(djMap))
        assertEquals(4, djDecoded["2026-12-09"]?.energyScore)
    }

    @Test
    fun staticAudit_zeroBlurLagOfflineSanctuaryAndManifestRegistered() {
        val root = resolveProjectRoot()

        val guardKt = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/overlay/WindowOverlayGuard.kt").readText()
        assertFalse("V16 严禁残留全屏 FLAG_BLUR_BEHIND 拖慢输入法", guardKt.contains("FLAG_BLUR_BEHIND"))

        val sensorKt = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/service/AnchorLiveSignalSensor.kt").readText()
        assertTrue(sensorKt.contains("collectCachedFast"))

        val widgetKt = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui/PorcelainAtelierWidgets.kt").readText()
        assertFalse("NoPasteEditText 严禁在输入期同步读剪贴板拖慢豆包输入法", widgetKt.contains("primaryClip"))
        assertTrue("NoPasteEditText 仍需保留系统粘贴菜单拦截", widgetKt.contains("onTextContextMenuItem"))

        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("FocusSanctuaryActivity"))

        val sanctuaryHtml = File(root, "app/src/main/assets/sanctuary/index.html").readText()
        assertFalse(sanctuaryHtml.contains("http://") || sanctuaryHtml.contains("https://"))
        assertTrue(sanctuaryHtml.contains("wheelCanvas"))
    }
}
