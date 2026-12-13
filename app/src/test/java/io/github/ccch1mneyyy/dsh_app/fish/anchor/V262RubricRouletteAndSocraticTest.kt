package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.*
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DualJudgeRouletteEngine.Route
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThinkingGymEngine.Beat
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThinkingGymEngine.Review
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class V262RubricRouletteAndSocraticTest {
    private val base = DualJudgeRouletteEngine.Context(
        pcOnline = true, geminiOnline = true, stage = NightCurfewStage.DAYTIME, seed = 123L)

    @Test fun weightsRotateButReplayIsStable() {
        val engine = DualJudgeRouletteEngine
        val initial = engine.recommend(base)
        assertEquals(initial, engine.recommend(base))
        assertEquals(listOf(50, 30, 20), Route.entries.map { initial.weights[it] })
        assertEquals(Route.entries.toSet(), (1L..250).map { engine.recommend(base.copy(seed = it)).route }.toSet())
        for (route in Route.entries) {
            val over = engine.recommend(base.copy(completedToday = mapOf(route to 8)))
            assertTrue(over.weights.getValue(route) < initial.weights.getValue(route))
            assertEquals(Route.QUIZ_SPRINT, over.switchToSprint().route)
        }
        val six = List(6) { Route.QUIZ_SPRINT }
        val repeated = engine.recommend(base.copy(recent = six))
        assertTrue(repeated.weights.getValue(Route.QUIZ_SPRINT) < repeated.weights.getValue(Route.LOCAL_THINKING_PROBE))
        assertEquals(repeated, engine.recommend(base.copy(recent = six + Route.GEMINI_REMOTE_AUDIT)))
        assertEquals(Route.QUIZ_SPRINT, engine.fromLog("verify_quiz_sprint"))
        assertEquals(Route.LOCAL_THINKING_PROBE, engine.fromLog("one_box_verify_10m"))
        assertEquals(Route.GEMINI_REMOTE_AUDIT, engine.fromLog("gemini_mcp_remote_verify"))
        assertNull(engine.fromLog("unrelated"))
    }

    @Test fun localRecommendationRotatesAll24ProbeCombinations() {
        val probes = (1L..2000L).mapNotNull { seed ->
            val rec = DualJudgeRouletteEngine.recommend(base.copy(seed = seed))
            assertEquals(rec.route == Route.LOCAL_THINKING_PROBE, rec.probe != null)
            assertNull(rec.switchToSprint().probe)
            rec.probe?.also {
                assertTrue(rec.badge.contains(it.tag))
                assertTrue(it.prompt.contains(it.axis.question) && it.prompt.contains(it.skill.coreRule))
            }
        }
        assertEquals(24, probes.toSet().size)
    }

    @Test fun allConnectivityAndCurfewCombinations() {
        for (pc in listOf(true, false)) for (gem in listOf(true, false)) for (stage in NightCurfewStage.entries) {
            val remote = pc && gem && stage == NightCurfewStage.DAYTIME
            for (seed in 0L..60) {
                val x = DualJudgeRouletteEngine.recommend(base.copy(
                    seed = seed, pcOnline = pc, geminiOnline = gem, stage = stage))
                assertEquals(remote, x.weights.getValue(Route.GEMINI_REMOTE_AUDIT) > 0)
                if (!remote) assertNotEquals(Route.GEMINI_REMOTE_AUDIT, x.route)
                assertTrue(x.weights.getValue(Route.QUIZ_SPRINT) > 0)
                assertTrue(x.badge.contains(x.route.label))
            }
        }
        assertEquals(NightCurfewStage.DAYTIME, NightCurfewAndBudgetEngine.resolveStage(22, 29))
        assertNotEquals(NightCurfewStage.DAYTIME, NightCurfewAndBudgetEngine.resolveStage(22, 30))
        assertNull(StudySettlement.sprintSettleBlockReason(6, 3))
        assertNotNull(StudySettlement.sprintSettleBlockReason(6, 4))
    }

    @Test fun threeBeatsAcrossActualBankAndAllTiers() {
        val file = listOf("src/main", "app/src/main").map {
            File(it, "assets/quiz/thinking_drills_v26.json")
        }.first { it.exists() }
        val drills = V26OfflineAssetLoader.parseThinkingDrillsJson(file.readText())
        assertEquals(120, drills.size)
        assertEquals(CognitiveSkillCode.entries.toSet(), drills.map { ThinkingGymEngine.resolveSkillForDrill(it) }.toSet())
        for (item in drills) for (tier in ThinkingTier.entries) {
            val q = ThinkingGymEngine.Dialogue(item.copy(tier = tier))
            assertEquals(item.step1FactPrompt, q.prompt)
            assertEquals(tier, q.tier)
            assertEquals(q, ThinkingGymEngine.advance(q, Beat.LOCK_IF_THEN, Review.ACCEPT, "x","y"))
            assertEquals(q, ThinkingGymEngine.advance(q, q.beat, Review.ACCEPT, "  "))
            val second = ThinkingGymEngine.advance(q, q.beat, Review.ACCEPT, "前提")
            assertEquals(Beat.PROBE_COUNTERFACTUAL, second.beat)
            assertEquals(item.step3WhatIfPrompt, second.prompt)
            assertEquals(second, ThinkingGymEngine.advance(second, q.beat, Review.ACCEPT, "重复消息"))
            val third = ThinkingGymEngine.advance(second, second.beat, Review.ACCEPT, "反事实")
            assertEquals(Beat.LOCK_IF_THEN, third.beat)
            assertTrue(third.prompt.contains(q.skill.shortLabel))
            assertEquals(third, ThinkingGymEngine.advance(third, third.beat, Review.ACCEPT, "只有条件"))
            val end = ThinkingGymEngine.advance(third, third.beat, Review.ACCEPT, "触发", "行动")
            assertEquals("IF 触发 -> THEN 行动", end.rule)
            assertEquals(tier != ThinkingTier.L0_SCAFFOLD, end.independent)
            assertTrue(end.complete)
            assertEquals(end, ThinkingGymEngine.advance(end, end.beat, Review.RETRY, ""))
        }
    }

    @Test fun evidencePauseAndTwoStrikeScaffoldDoNotPolluteIndependentScores() {
        val q = ThinkingGymEngine.Dialogue(ThinkingGymEngine.SEED_DRILLS.first().copy(tier = ThinkingTier.L3_ADVERSARIAL))
        val first = ThinkingGymEngine.advance(q,q.beat,Review.RETRY,"")
        assertTrue(first.choices.isEmpty())
        assertEquals(first, ThinkingGymEngine.advance(first,q.beat,Review.NEEDS_EVIDENCE,""))
        val helped = ThinkingGymEngine.advance(first,q.beat,Review.RETRY,"")
        assertTrue(helped.choices.isNotEmpty())
        assertEquals(helped, ThinkingGymEngine.advance(helped,q.beat,Review.RETRY,""))
        val next = ThinkingGymEngine.advance(helped,q.beat,Review.ACCEPT,"条件")
        assertEquals(0, next.failures)
        val lock = ThinkingGymEngine.advance(next,next.beat,Review.ACCEPT,"改变")
        assertFalse(ThinkingGymEngine.advance(lock,lock.beat,Review.ACCEPT,"条件","动作").independent)
    }

    @Test fun captureProtocolDeduplicatesAndRejectsMalformedCards() {
        val id = "capture_" + "a".repeat(64)
        val card = mapOf("id" to id, "topic" to "决策", "promptStem" to "复述", "variantQuestion" to "反例",
            "expectedAnswer" to "核对原始公告", "ifThenRule" to "IF 只有转述 THEN 查原件", "delayMinutes" to 0)
        val payload = AnchorJson.encode(mapOf("fsrs_cards" to listOf(card,card,card + ("id" to "old"),card + ("topic" to ""))))
        val parsed = TailscaleBridgeProtocol.parseInboundSyncResponse(payload,1000L).fsrsCards.single()
        assertEquals(id, parsed.id)
        assertEquals(1201000L, parsed.nextDueWallMs)
        assertEquals(0, parsed.lapses)
        assertEquals(MemoryAssetKind.THINKING_IF_THEN, parsed.kind)
        assertTrue(TailscaleBridgeProtocol.parseInboundSyncResponse("{}",1000L).fsrsCards.isEmpty())
    }
    private val verifyProbe = AdversarialProbe("q", "why", "增长了多少？", listOf("整体比重"),
        "先确定口径", listOf("基期", "现期"), 0, isOfflineFallback = true, skillCode = "S1")
    private val original = "  是一百，分母是去年。\n"

    private fun response(kind: String, defects: List<String> = emptyList(), choices: List<String> = emptyList()) =
        AnchorJson.encode(mapOf("verdict" to kind, "pass" to (kind == "pass"), "matched_skill" to "S1",
            "reason" to "核对依据", "next_probe" to "分母是谁？",
            "defect_codes" to defects, "downshift_choices" to choices))

    @Test fun pcStage2A2RetryAndTwoStrikeBoundary() {
        val payload = AnchorJson.parse(Stage2RubricProtocol.request(verifyProbe, original, 1)) as Map<*, *>
        assertEquals(original, payload["answer"])
        assertEquals("S1", payload["skill"])
        assertEquals(1, (payload["attempts"] as Number).toInt())
        val json = response("retry", listOf("R3_LOGIC_GAP"))
        val first = Stage2RubricProtocol.parse(json, verifyProbe, original, 0, false)!!
        assertEquals(listOf("R3_LOGIC_GAP"), first.defectCodes)
        assertFalse(first.passedAll)
        assertEquals(0, first.bonusBankMin)
        assertEquals(1, first.retryCount)
        assertEquals(VerifyStage.STAGE2_ADVERSARIAL_PROBE, first.nextStage)
        val second = Stage2RubricProtocol.parse(json, verifyProbe, original, first.retryCount, false)!!
        assertEquals(2, second.retryCount)
        assertEquals(VerifyStage.SCAFFOLD_RECOVERY, second.nextStage)
        val options = listOf("取原始记录", "再听转述")
        val helped = Stage2RubricProtocol.parse(response("scaffold", choices = options),
            verifyProbe, original, second.retryCount, false)!!
        assertEquals(options, helped.downshiftChoices)
        assertEquals(0, helped.bonusBankMin)
        assertEquals(VerifyStage.SCAFFOLD_RECOVERY, helped.nextStage)
        assertNull(Stage2RubricProtocol.parse(json, verifyProbe, original, 2, false))
    }

    @Test fun pcStage2EvidenceIsNeutralAndKeepsVerbatimSpeech() {
        val neutral = Stage2RubricProtocol.parse(response("needs_evidence"), verifyProbe, original, 1, false)!!
        assertTrue(neutral.needsEvidence)
        assertFalse(neutral.passedAll)
        assertEquals(original, neutral.retainedAnswer)
        assertTrue(neutral.defectCodes.isEmpty())
        assertEquals(1, neutral.retryCount)
        assertEquals(0, neutral.bonusBankMin)
        assertEquals("", neutral.extractedIfThenRule)
        assertEquals(VerifyStage.STAGE2_ADVERSARIAL_PROBE, neutral.nextStage)
        val local = ProofOfThoughtVerifierEngine.evaluateStage2ProbeAnswer(verifyProbe, original, 30)
        assertTrue(local.needsEvidence)
        assertEquals(original, local.retainedAnswer)
    }

    @Test fun pcStage2StrictProtocolAndTimeBudget() {
        assertTrue(Stage2RubricProtocol.DEADLINE_MS in 1L..4000L)
        val good = response("pass")
        val accepted = Stage2RubricProtocol.parse(good, verifyProbe, original, 0, false)!!
        assertTrue(accepted.passedAll)
        assertEquals(HardVerificationEngine.BONUS_BANK_PER_10M_MIN, accepted.bonusBankMin)
        assertEquals(2, Stage2RubricProtocol.parse(good, verifyProbe, original, 0, true)!!.bonusBankMin)
        for (bad in listOf("{}", "not json", good.replace("S1", "S6"), good.replace("true", "false"),
            response("retry"), response("pass", listOf("R3_LOGIC_GAP")), response("retry", listOf("FAKE")),
            response("scaffold", choices = listOf("A", "A")))) {
            assertNull(Stage2RubricProtocol.parse(bad, verifyProbe, original, if ("scaffold" in bad) 2 else 0, false))
        }
    }
}
