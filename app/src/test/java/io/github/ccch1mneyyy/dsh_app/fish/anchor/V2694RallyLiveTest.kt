package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.*
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveHandoff.Action.*
import org.junit.Assert.*
import org.junit.Test

class V2694RallyLiveTest {
    private val draft = LiveHandoff.ViewState(7, draft = true)
    private val sent = LiveHandoff.ViewState(7, posted = true, emptyComposer = true, liveButtons = 1)
    private fun armed() = LiveHandoff("语锚abc12345", 1000)

    @Test fun connectionRunwayDoesNotSlideWithGeminiWindows() {
        val entry = GeminiConnectionEntry()
        val helper = setOf("example.helper")
        val gemini = ProtectedAppPolicy.GEMINI_PACKAGE
        assertTrue(entry.enter(gemini, helper, false))
        repeat(50) { assertFalse(entry.enter(gemini, helper, false)) }
        assertFalse(entry.enter("example.helper", helper, false))
        assertFalse(entry.enter(ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE, helper, false))
        assertFalse(entry.enter("example.reader", helper, false))
        assertFalse(entry.enter(gemini, helper, true))
        assertFalse(entry.enter(gemini, helper, false))
        assertFalse(entry.enter("example.reader", helper, false))
        assertTrue(entry.enter(gemini, helper, false))
    }

    @Test fun oneStableTransitionCanAttemptOnlyOnce() {
        val s = armed()
        assertEquals(WAIT, s.decide(1100, null))
        assertEquals(WAIT, s.decide(1500, draft))
        assertEquals(WAIT, s.decide(1850, sent))
        assertEquals(WAIT, s.decide(2199, sent))
        assertEquals(CLICK_ONCE, s.decide(2200, sent))
        assertEquals(STOP, s.decide(3000, sent))
    }

    @Test fun appLaunchAloneOrUnsentDraftCanNeverStartLive() {
        for (v in listOf(draft, sent, sent.copy(posted = false), sent.copy(emptyComposer = false))) {
            val s = armed()
            repeat(40) { assertEquals(WAIT, s.decide(1000L + it * 1000, v)) }
            assertEquals(MANUAL, s.decide(46000, v))
            assertEquals(STOP, s.decide(46100, sent))
        }
    }

    @Test fun wrongWindowExitLiveOrMultipleControlsCancel() {
        for (view in listOf(null, sent.copy(window = 4), sent.copy(liveUi = true))) {
            val s = armed()
            s.decide(1200, draft)
            assertEquals(STOP, s.decide(1600, view))
            assertEquals(STOP, s.decide(2600, sent))
        }
        val s = armed()
        s.decide(1200, draft)
        assertEquals(MANUAL, s.decide(1600, sent.copy(liveButtons = 2)))
        assertEquals(STOP, s.decide(2600, sent))
    }

    @Test fun redraftingOrTransientButtonResetsDwell() {
        for (view in listOf(draft, sent.copy(liveButtons = 0), sent.copy(emptyComposer = false), sent.copy(posted = false))) {
            val s = armed()
            s.decide(1300, draft)
            s.decide(1600, sent)
            assertEquals(WAIT, s.decide(1800, view))
            assertEquals(WAIT, s.decide(2600, sent))
            assertEquals(CLICK_ONCE, s.decide(3100, sent))
        }
    }

    @Test fun noMediaSystemOrEndControls() {
        for (v in listOf("Live", "Gemini Live", "开始 Live", "Talk Live with Gemini"))
            assertTrue(LiveHandoff.isLiveControl(v))
        for (v in listOf("Stop Live", "共享屏幕", "分享至 Live", "结束 Live", "允许", "Send", "Mic", "启用摄像头", ""))
            assertFalse(LiveHandoff.isLiveControl(v))
    }

    @Test fun limitedBriefContainsTheNextQuestionButDoesNotInventClaims() {
        val t = ThinkingTrail("我想确认岗位的经验门槛", seed = 2)
        val a = t.append("M4", t.question("M4"), "我只看了三条岗位原文", "", false, true)
        val b = a.append("M2", a.question("M2"), "被退回的句子", "台阶:虚构结论", true, false)
        val prompt = b.liveBrief("语锚abcdef12")
        assertTrue(prompt.startsWith("语锚abcdef12"))
        assertTrue(prompt.contains("我只看了三条岗位原文"))
        assertTrue(prompt.contains(b.nextQuestion()))
        assertTrue(prompt.contains("开练"))
        assertFalse(prompt.contains("被退回的句子"))
        assertFalse(prompt.contains("虚构结论"))
        assertTrue(prompt.length < 800)
        assertEquals(prompt, ThinkingTrail.decode(b.encode())!!.liveBrief("语锚abcdef12"))
    }

    @Test fun drawsAreStablePerTopicAndLegacyRecordsStillResume() {
        val seeds = (0..80).map { ThinkingTrail("核实岗位要求", seed = it) }
        for (move in listOf("M2", "M3", "M4", "M5", "M6")) {
            val pool = seeds.map { it.question(move) }.toSet()
            assertEquals(3, pool.size)
            assertTrue(pool.all { question -> question.count { it == '？' } <= 1 })
        }
        val t = seeds.first().append("M2", "旧问题", "复核原文与实际投递", "", false, false)
        val decoded = ThinkingTrail.decode(t.encode())!!
        assertEquals(t.nextQuestion(), decoded.nextQuestion())
        val legacy = AnchorJson.parse(t.encode()) as Map<*, *>
        val old = ThinkingTrail.decode(AnchorJson.encode(legacy.filterKeys { it != "seed" }))!!
        assertEquals(t.turns, old.turns)
        assertEquals(old.nextQuestion(), ThinkingTrail.decode(old.encode())!!.nextQuestion())
    }
}
