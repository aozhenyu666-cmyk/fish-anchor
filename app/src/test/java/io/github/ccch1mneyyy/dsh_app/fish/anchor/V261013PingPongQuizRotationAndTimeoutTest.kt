package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PingPongSchedulerEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoApiAgent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V261013PingPongQuizRotationAndTimeoutTest {

    @Test
    fun pingPongFullFourBeatDeductionAndSummary() {
        var st = PingPongSchedulerEngine.startFresh()
        assertEquals(PingPongSchedulerEngine.Beat.GOAL_ANCHOR, st.beat)

        val r1 = PingPongSchedulerEngine.advance(st, "周五前定稿 1 页简历并投出 10 家岗位")
        assertTrue(r1.acceptedBeat)
        st = r1.nextState
        assertEquals(PingPongSchedulerEngine.Beat.BOTTLENECK_PROBE, st.beat)

        val r2 = PingPongSchedulerEngine.advance(st, "缺量化项目成果描述")
        assertTrue(r2.acceptedBeat)
        st = r2.nextState
        assertEquals(PingPongSchedulerEngine.Beat.FIRST_SLICE, st.beat)

        val r3 = PingPongSchedulerEngine.advance(st, "20m：打开简历只改写项目 A 的 2 行量化成果")
        assertTrue(r3.acceptedBeat)
        st = r3.nextState
        assertEquals(20, st.suggestedSliceMin)
        assertEquals(PingPongSchedulerEngine.Beat.RISK_FALLBACK, st.beat)

        val r4 = PingPongSchedulerEngine.advance(st, "防刷 B 站：开 20m 锁并在停点留一行坐标")
        assertTrue(r4.acceptedBeat)
        st = r4.nextState
        assertEquals(PingPongSchedulerEngine.Beat.READY, st.beat)
        assertTrue(r4.readySummary.contains("周五前定稿"))
        assertTrue(PingPongSchedulerEngine.buildLiveHandoffBrief(st).contains("短回合推进"))
    }

    @Test
    fun pingPongVagueInputNudgesTwiceThenNeverDeadlocks() {
        var st = PingPongSchedulerEngine.startFresh()
        val n1 = PingPongSchedulerEngine.advance(st, "加油")
        assertFalse(n1.acceptedBeat)
        st = n1.nextState
        assertEquals(1, st.vagueNudgesInBeat)
        assertTrue(n1.quickChoices.isNotEmpty())

        val n2 = PingPongSchedulerEngine.advance(st, "随便")
        assertFalse(n2.acceptedBeat)
        st = n2.nextState
        assertEquals(2, st.vagueNudgesInBeat)

        // 3rd attempt auto-advances via quick choice fallback -> zero infinite deadlock
        val n3 = PingPongSchedulerEngine.advance(st, "随便")
        assertTrue(n3.acceptedBeat)
        assertEquals(PingPongSchedulerEngine.Beat.BOTTLENECK_PROBE, n3.nextState.beat)
    }

    @Test
    fun pingPongStepBackAndSliceMinBounds() {
        var st = PingPongSchedulerEngine.startFresh()
        st = PingPongSchedulerEngine.advance(st, "今晚完成资料分析 15 题并订正").nextState
        assertEquals(PingPongSchedulerEngine.Beat.BOTTLENECK_PROBE, st.beat)
        st = PingPongSchedulerEngine.stepBack(st)
        assertEquals(PingPongSchedulerEngine.Beat.GOAL_ANCHOR, st.beat)
        assertEquals(10, PingPongSchedulerEngine.inferSliceMinutes("5m 热身做题"))
        assertEquals(20, PingPongSchedulerEngine.inferSliceMinutes("45分钟大块学习"))
        assertEquals(15, PingPongSchedulerEngine.inferSliceMinutes("打开书本开始写前五题"))
    }

    @Test
    fun guidedDebateJudgeTimeoutsPreventTwoMinuteFreeze() {
        assertTrue(YumaoApiAgent.DEBATE_JUDGE_CONNECT_TIMEOUT_MS <= 5_000)
        assertTrue(YumaoApiAgent.DEBATE_JUDGE_READ_TIMEOUT_MS <= 10_000)
    }
}
