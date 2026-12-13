package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.*
import org.junit.Assert.*
import org.junit.Test

class V261ContinuityTest {
    @Test fun syncDuringAnotherCredit() {
        val frozen = WalletBatch.freeze(1, 4)
        assertEquals(66, 64 + frozen.remainder(6, 1))
        assertEquals(6, frozen.remainder(6, 2))
        assertEquals(-2, frozen.remainder(2, 1))
        assertEquals(80, WalletBatch.freeze(4, 200).remainder(200, 4))
    }

    @Test fun sprintEnforcesSixCorrectAndTwoThirdsAccuracy() {
        assertNotNull(StudySettlement.sprintSettleBlockReason(5, 0))
        assertNotNull(StudySettlement.sprintSettleBlockReason(6, 4))
        assertNotNull(StudySettlement.sprintSettleBlockReason(6, 18))
        assertNull(StudySettlement.sprintSettleBlockReason(6, 3))
        assertNull(StudySettlement.sprintSettleBlockReason(9, 0))
    }

    @Test fun remoteMustBindToThisTask() {
        val ch = SliceChallengeState("K-1234", "reading", "read", 1000L)
        assertTrue(StudySettlement.matches(ch.code, ch, "reading"))
        assertFalse(StudySettlement.matches("", ch, "reading"))
        assertFalse(StudySettlement.matches(ch.code, ch, "other"))
        assertFalse(StudySettlement.matches(ch.code, ch.copy(status = ChallengeCodeStatus.TAINTED), "reading"))
        assertTrue(StudySettlement.matches(ch.code, ch.copy(sliceId = "lock_a"), ""))
    }

    @Test fun nightEdge() {
        assertEquals(4, StudySettlement.award(4, 22, 29, NightCurfewPolicy()))
        assertEquals(0, StudySettlement.award(4, 22, 30, NightCurfewPolicy()))
    }

    @Test fun localUncertaintyIsNotARecordedMistake() {
        val q = AdversarialProbe("x","read","原文说了什么",listOf("乘客","因为"),"找主体",listOf("甲","乙"),0)
        val r = ProofOfThoughtVerifierEngine.evaluateStage2ProbeAnswer(q, "因为坐地铁的人改叫了车，所以附近更堵了", 20)
        assertTrue(r.needsEvidence)
        assertFalse(r.passedAll)
        assertEquals(0, r.bonusBankMin)
    }
}
