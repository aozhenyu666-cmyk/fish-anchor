package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.*
import org.junit.Assert.*
import org.junit.Test

class V2691EvidenceAndPracticeTest {
    private val probe = AdversarialProbe("test", "why", "比重变化？", listOf("比重", "基期"),
        "核对分母", listOf("基期", "现期"), 0, skillCode = "S1")
    private val answer = "  我看的是基期，比重变动 -1.4%，所以要先核对分母。\n"
    private val ok = mapOf<String, Any>(
        "pass" to true, "verdict" to "pass", "quote" to "基期，比重变动−１.４％",
        "matched_skill" to "S1", "defect_codes" to emptyList<String>(),
        "reason" to "比较基准一致", "next_probe" to "改成现期呢？",
        "downshift_choices" to emptyList<String>(),
    )
    private fun phone(data: Map<String, Any>, attempts: Int = 0, assisted: Boolean = false) =
        Stage2RubricProtocol.parsePhoneApiRubricVerdict(AnchorJson.encode(data), probe, answer, attempts, assisted)

    @Test fun ordinarySpeechMustKeepNumericBoundaries() {
        assertTrue(Stage2RubricProtocol.grounded("我看的是基期。 比重变动－1.4％", answer))
        assertFalse(Stage2RubricProtocol.grounded("400元", "1,400元"))
        for (quote in listOf("1.4%", "-14%", "4%", "-1", "1.4", "比重变动 1.4%", "，。", "%", "不存在")) {
            assertFalse(quote, Stage2RubricProtocol.grounded(quote, answer))
            assertNull(quote, phone(ok + ("quote" to quote)))
        }
    }

    @Test fun phoneRefusesIncompleteAndInconsistentGrades() {
        assertNull(phone(mapOf("pass" to true)))
        for (key in ok.keys) assertNull(key, phone(ok - key))
        assertNull(phone(ok + ("verdict" to "maybe")))
        assertNull(phone(ok + ("matched_skill" to "S4")))
        assertNull(phone(ok + ("defect_codes" to listOf("R3_LOGIC_GAP"))))
        assertNull(phone(ok + ("pass" to false)))
        assertNull(phone(ok + ("downshift_choices" to listOf("A", "B"))))
        assertTrue(phone(ok)!!.passedAll)
        assertEquals(HardVerificationEngine.BONUS_BANK_PER_10M_MIN, phone(ok)!!.bonusBankMin)
        assertEquals(2, phone(ok, assisted = true)!!.bonusBankMin)
        assertEquals(2, phone(ok, attempts = 1)!!.bonusBankMin)
    }

    @Test fun realRetryAndNeutralVerdictsRemainDistinct() {
        val negative = ok + ("pass" to false)
        val retry = negative + mapOf("verdict" to "retry", "defect_codes" to listOf("R3_LOGIC_GAP"))
        assertEquals(1, phone(retry)!!.retryCount)
        assertEquals(VerifyStage.SCAFFOLD_RECOVERY, phone(retry, 1)!!.nextStage)
        assertNull(phone(retry, 2))
        val scaffold = negative + mapOf("verdict" to "scaffold", "downshift_choices" to listOf("甲", "乙"))
        assertEquals(2, phone(scaffold, 2)!!.downshiftChoices.size)
        assertNull(phone(scaffold, 0))
        val neutral = phone(negative - "quote" + ("verdict" to "needs_evidence"), 1)!!
        assertTrue(neutral.needsEvidence)
        assertEquals(answer, neutral.retainedAnswer)
        assertEquals(1, neutral.retryCount)
        assertEquals(0, neutral.bonusBankMin)
    }

    @Test fun offlineCannotInferCorrectnessFromAnchorStuffingOrFluency() {
        val q = "因为基期比重是 1.4%，所以变了 28%，不用看分母。"
        for (strict in listOf(true, false)) {
            for (text in listOf(q, "去年少卖了一半。", answer)) {
                val local = ProofOfThoughtVerifierEngine.evaluateStage2ProbeAnswer(probe, text, 30, strictMode = strict)
                assertTrue(local.needsEvidence)
                assertEquals(text, local.retainedAnswer)
                assertTrue(local.defectCodes.isEmpty())
                assertFalse(local.passedAll)
            }
        }
        assertEquals(GymAttemptCategory.BLUFF_OR_RUSH,
            ProofOfThoughtVerifierEngine.evaluateStage2ProbeAnswer(probe, q, 30, pastedSuspected = true).category)
    }

    @Test fun graphIdentityMatchesBrainOsIncludingEscapedInput() {
        val flow = ThinkingGraphFlowEngine
        val data = flow.capture("M2", "核对\"增长\"", "先看分母\n再推")
        assertEquals("capture_44ff471d04a2f9a5480f717e3ce514c53c8b22be8adc993233c28a4737e13579", flow.captureId(data))
        assertNotEquals(flow.captureId(data), flow.captureId(data + ("raw_text" to "不同练习")))
    }

    @Test fun revealedRecallRevisionIsPractice() {
        val answerText = "先把现期除以增长倍数求出基期"
        val flow = ThinkingGraphFlowEngine
        val revised = flow.validateStep2Response("M6", answerText, recallAssisted = true)
        assertTrue(revised.accepted)
        assertFalse(revised.creditEligible)
        assertTrue(flow.validateStep2Response("M6", answerText).creditEligible)
    }

    @Test fun standaloneGraphCannotClearPendingOrTaintedWork() {
        val flow = ThinkingGraphFlowEngine
        val summary = "事业单位考试中需要核对基期与现期"
        val own = flow.validateStep2Response("M2", "换成基期后，比较结果会改变")
        for (pending in listOf(false, true)) for (tainted in listOf(false, true)) {
            assertEquals(!pending && !tainted, flow.allowsStandaloneCredit(own, summary, pending, tainted))
        }
        assertFalse(flow.allowsStandaloneCredit(own, "", false, false))
        val scaffold = flow.validateStep2Response("M2", "", "台阶:先对齐口径", 2)
        assertFalse(flow.allowsStandaloneCredit(scaffold, summary, false, false))
    }

    @Test fun secondFailureOffersScaffoldButPracticeIsNotProof() {
        val flow = ThinkingGraphFlowEngine
        val good = "换用去年的总量作分母以后，比重会变小"
        for (move in listOf("M2", "M3", "M4", "M5", "M6")) {
            assertFalse(flow.validateStep2Response(move, "", attemptCount = 0).scaffoldDowngraded)
            val second = flow.validateStep2Response(move, "", attemptCount = 1)
            assertTrue(second.scaffoldDowngraded)
            assertFalse(second.creditEligible)
            assertEquals(2, second.scaffoldOptions.distinct().size)
            for (opt in second.scaffoldOptions) {
                val choice = flow.validateStep2Response(move, "", opt, 2)
                assertTrue(choice.accepted)
                assertFalse(choice.creditEligible)
                assertFalse(flow.validateStep2Response(move, good, opt, 0).creditEligible)
            }
            assertFalse(flow.validateStep2Response(move, good, attemptCount = 2).creditEligible)
            assertTrue(flow.validateStep2Response(move, good).creditEligible)
        }
        assertEquals(6, flow.MOVES.map { flow.transferPrompt(it.code) }.distinct().size)
    }
}
