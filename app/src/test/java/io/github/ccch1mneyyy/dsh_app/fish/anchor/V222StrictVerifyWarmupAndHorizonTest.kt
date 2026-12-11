package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CognitiveWarmupEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HorizonMilestoneNode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HorizonTrackItem
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MultiHorizonDagEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryCardKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryWheelContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryWheelEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StrictEnforcementEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V222StrictVerifyWarmupAndHorizonTest {

    private fun readWorkspaceFile(relPath: String): String {
        val candidates = listOf(
            File(relPath),
            File("app/$relPath"),
            File("D:/code/fish-anchor/$relPath"),
        )
        val f = candidates.firstOrNull { it.isFile }
            ?: error("Could not find file for contract check: $relPath")
        return f.readText(Charsets.UTF_8)
    }

    @Test
    fun strictEnforcement_escalatesAudioVibrateAndLocksPlainTextAfter2Fails() {
        val f1 = StrictEnforcementEngine.evaluateVerifyFailure(1, strictMode = true)
        assertEquals(1, f1.toneLevel)
        assertFalse(f1.requirePhotoOrGemini)
        assertEquals(0, f1.bankPenaltyMin)

        val f2 = StrictEnforcementEngine.evaluateVerifyFailure(2, strictMode = true)
        assertEquals(2, f2.toneLevel)
        assertTrue(f2.requirePhotoOrGemini)
        assertTrue(f2.allowHonestStop)
        assertEquals(0, f2.bankPenaltyMin)

        val f3 = StrictEnforcementEngine.evaluateVerifyFailure(3, strictMode = true)
        assertEquals(3, f3.toneLevel)
        assertTrue(f3.requirePhotoOrGemini)
        assertEquals(3, f3.bankPenaltyMin)
        assertTrue(f3.vibratePatternMs.size >= 5)
    }

    @Test
    fun strictEnforcement_blocksVaguePlaceholderAnchorsAndAllowsConcretePlans() {
        val bad1 = StrictEnforcementEngine.validateConcretePlanAnchor("此刻焦点", emptyList())
        assertFalse(bad1.valid)

        val bad2 = StrictEnforcementEngine.validateConcretePlanAnchor("学习", listOf("刷题"))
        assertFalse(bad2.valid)

        val goodDirect = StrictEnforcementEngine.validateConcretePlanAnchor("资料分析P14前5题", emptyList())
        assertTrue(goodDirect.valid)

        val goodFromSlice = StrictEnforcementEngine.validateConcretePlanAnchor("此刻焦点", listOf("言语成语辨析第12页"))
        assertTrue(goodFromSlice.valid)

        assertEquals(0, StrictEnforcementEngine.evaluateStallTier(15, true))
        assertEquals(1, StrictEnforcementEngine.evaluateStallTier(35, true))
        assertEquals(2, StrictEnforcementEngine.evaluateStallTier(65, true))
        assertEquals(3, StrictEnforcementEngine.evaluateStallTier(125, true))
        assertEquals(2, StrictEnforcementEngine.evaluateStallTier(125, false))
    }

    @Test
    fun cognitiveWarmup_validatesCausalReasoningAndGeneratesHeadsetScript() {
        val item = CognitiveWarmupEngine.pickDailyWarmup("2026-12-11")
        assertTrue(item.choices.size >= 3)

        val noChoice = CognitiveWarmupEngine.evaluateWarmupSubmission(item, -1, "因为信息优先")
        assertFalse(noChoice.accepted)

        val cliché = CognitiveWarmupEngine.evaluateWarmupSubmission(item, item.correctIndex, "随便猜的")
        assertFalse(cliché.accepted)

        val ok = CognitiveWarmupEngine.evaluateWarmupSubmission(
            item,
            item.correctIndex,
            "因为先控制河蟹视野和兵线时间差，再反蹲成功率最高",
        )
        assertTrue(ok.accepted)
        assertEquals(2, ok.bonusBankMin)
        assertTrue(ok.geminiFollowUpBrief.contains("@BrainOS"))

        val segs = CognitiveWarmupEngine.buildHeadsetAudioBriefingScript(
            studyMin = 42,
            aiMin = 20,
            greyMin = 15,
            entMin = 0,
            verifiedSlots = 4,
            targetSlots = 12,
            openRealTasks = listOf("[明17:00] 核对省内岗位"),
            recentMistakes = listOf(
                io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HeadsetMistakeSnippet(
                    topic = "资料分析",
                    stem = "基期比重增长率谁在分子谁在分母？",
                    answer = "A",
                    analysis = "分子乘(1+b)，分母乘(1+a)。",
                ),
            ),
            tomorrowFirst10s = "翻开资料P18第1题",
        )
        assertTrue(segs.any { it == "__PAUSE_4500__" })
        assertTrue(segs.last().contains("翻开资料P18第1题"))
    }

    @Test
    fun multiHorizonDag_builds12WeekGitHubGridAndSupportsMilestoneCrud() {
        val grid = MultiHorizonDagEngine.buildGitHubContributionGrid(
            dailySlotCounts = mapOf("2026-12-11" to 6, "2026-12-10" to 10),
            todayDateStr = "2026-12-11",
            weeks = 12,
        )
        assertEquals(84, grid.size)
        assertEquals(3, grid.first { it.dayKey == "2026-12-11" }.level)
        assertEquals(4, grid.first { it.dayKey == "2026-12-10" }.level)

        val tracks = listOf(
            HorizonTrackItem(
                id = "t1",
                title = "行测专项",
                totalTargetSlots = 20,
                completedSlots = 0,
                deadlineDate = "2026-12-30",
                milestones = MultiHorizonDagEngine.recomputeDagStatuses(
                    listOf(HorizonMilestoneNode("m1", "第1阶段", 20, 0)),
                ),
            ),
        )
        val added = MultiHorizonDagEngine.addMilestoneToTrack(tracks, "t1", "第2阶段套刷", 15, newId = "m2")
        assertEquals(2, added[0].milestones.size)
        assertEquals(35, added[0].totalTargetSlots)

        val updated = MultiHorizonDagEngine.updateMilestoneInTrack(added, "t1", "m1", newTitle = "资料P1-20", deltaDoneSlots = 5)
        assertEquals("资料P1-20", updated[0].milestones[0].title)
        assertEquals(5, updated[0].completedSlots)

        val moved = MultiHorizonDagEngine.moveMilestoneInTrack(updated, "t1", "m2", -1)
        assertEquals("m2", moved[0].milestones[0].id)
        assertEquals("ready", moved[0].milestones[0].status)

        val deleted = MultiHorizonDagEngine.deleteMilestoneFromTrack(moved, "t1", "m2")
        assertEquals(1, deleted[0].milestones.size)
    }

    @Test
    fun sanctuaryEngine_includesCognitiveWarmupAndGroupedCards() {
        val ctx = SanctuaryWheelContext(
            focusAnchor12 = "资料P14前5题",
            activeTrackTitle = "行测",
            currentSliceTitle = "资料P14前5题",
            liveConnected = true,
            escalationStage = 0,
            todayCompletedSlices = 1,
            dailyTargetSlots = 12,
            breakBankMin = 4,
            openFragmentCount = 0,
            quizQuestionTitle = "题干",
            quizChoices = listOf("A", "B"),
            quizCorrectIndex = 0,
            quizExplain = "解析",
            recentCardCodes = emptyList(),
            seed = 123L,
            forceKindCode = SanctuaryCardKind.COGNITIVE_WARMUP.code,
        )
        val card = SanctuaryWheelEngine.pickNextSpotlightCard(ctx)
        assertEquals(SanctuaryCardKind.COGNITIVE_WARMUP, card.kind)
        assertTrue(card.quizChoices.size >= 3)
        assertEquals("mind", SanctuaryCardKind.COGNITIVE_WARMUP.groupCode)
    }

    @Test
    fun v222SourceContracts_a11yZeroFreezeStrictAlarmAndAntiJitterPresent() {
        val a11y = readWorkspaceFile("app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/service/AnchorA11yService.kt")
        assertTrue(a11y.contains("verificationOrQuizShowing: Boolean = false"))
        assertTrue(a11y.contains("if (ownUiResumed || sanctuaryResumed || verificationOrQuizShowing || pkg == app.packageName)"))
        assertTrue(a11y.contains("verificationOrQuizShowing = verificationOrQuizShowing"))

        val alarm = readWorkspaceFile("app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/service/RefreezeAlarmReceiver.kt")
        assertTrue(alarm.contains("YumaoPrefs.setPendingVerifyRequired(app, true)"))
        assertTrue(alarm.contains("YumaoPrefs.setPendingVerifyRewardMin(app, reward)"))

        val cockpitJs = readWorkspaceFile("app/src/main/assets/cockpit/app.js")
        assertTrue(cockpitJs.contains("function buildStructuralDigest(obj)"))
        assertTrue(cockpitJs.contains("fetchCockpitApiModels"))
        assertTrue(cockpitJs.contains("pasteAndPairPcFromClipboard"))
        assertTrue(cockpitJs.contains("renderGitHubHeatmap12wHtml"))
        assertTrue(cockpitJs.contains("case \"openQuizStudio\":"))

        val sanctuaryJs = readWorkspaceFile("app/src/main/assets/sanctuary/sanctuary.js")
        assertTrue(sanctuaryJs.contains("function renderToolDrawer"))
        assertTrue(sanctuaryJs.contains("lastRenderedCardSig"))
        assertTrue(sanctuaryJs.contains("submitWarmupCase"))
    }
}
