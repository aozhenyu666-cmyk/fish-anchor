package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.*
import org.junit.Assert.*
import org.junit.Test

class V2693ThinkingTrailTest {
    private val topic = "我投了十份简历没回，可能是项目写得不具体"
    private val answer = "把项目写具体会影响面试邀请吗"
    private val start = ThinkingTrail(topic)
    private val flow = ThinkingGraphFlowEngine
    private fun ThinkingTrail.add(move: String, text: String, choice: String = "", help: Boolean = false) =
        append(move, question(move), text, choice, help, false)

    @Test fun handoffKeepsTheQuestionAndTheSpeakersSeparate() {
        val q = start.add("M4", answer, ThinkingTrail.CHECK)
        assertEquals("M2", q.next())
        assertTrue(q.nextQuestion().contains(answer))
        val h = q.handoff()
        assertTrue(h.contains(topic))
        assertTrue(h.contains("我的原话「$answer」"))
        assertTrue(h.contains(q.nextQuestion()))
        assertTrue(h.contains("只问这一问"))
        assertTrue(h.contains("选项或节点（非原答）"))
        assertEquals("M3", start.add("M4", answer, ThinkingTrail.EXPLAIN).next())
    }

    @Test fun routeAdaptsToTheStartingMoveAndStops() {
        assertEquals("M4", start.next())
        assertEquals("M4", start.add("M2", "我会先预测回信率").next())
        for (first in listOf("M2", "M3", "M4", "M5", "M6")) {
            var t = start.add(first, answer)
            repeat(4) { t = t.add(t.next()!!, "补充第 $it 条材料") }
            assertNull(t.next())
            assertEquals(5, t.turns.map { it.move }.distinct().size)
            assertTrue(t.nextQuestion().contains("查证"))
        }
    }

    @Test fun scaffoldsCannotBecomeUserClaimsOrInfiniteRetries() {
        val a = start.append("M4", "哪一步？", "上次被打回的初稿", "台阶:需要原始记录", true, true)
        assertFalse(a.credited)
        assertEquals("M4", a.next())
        assertFalse(a.handoff().contains("我的原话"))
        assertFalse(a.handoff().contains("上次被打回"))
        assertTrue(a.handoff().contains("需要原始记录"))
        val b = a.add("M4", "", "台阶:需要原始记录", true)
        assertNotEquals("M4", b.next())
        assertFalse(b.nextQuestion().contains("需要原始记录"))
    }

    @Test fun closedRecallNeverLeaksEarlierAnswerInPromptOrHint() {
        val t = start.add("M2", "预期至少收到两封邮件")
        val spec = t.spec(flow.buildOfflineStep2("M6", topic))
        assertTrue(spec.isRecallMasked)
        assertTrue(spec.referenceCardBody.contains("两封邮件"))
        for (field in spec.choices + listOf(spec.referenceCardTitle, spec.prompt, spec.hint)) {
            assertFalse(field.contains("两封邮件"))
            assertFalse(field.contains(topic))
        }
        val nodes = listOf("面试反馈", "简历实验")
        assertEquals(nodes, t.spec(flow.buildOfflineStep2("M5", topic, starNodes = nodes)).choices)
    }

    @Test fun exactVisibleRecordRoundTripsAndBadSnapshotsFailClosed() {
        val t = start.add("M4", "我会说\n\"收到了吗\"？", ThinkingTrail.FALSIFY)
        assertEquals(t, ThinkingTrail.decode(t.encode()))
        assertEquals(t.handoff(), ThinkingTrail.decode(t.encode())!!.handoff())
        for (bad in listOf("", "{}", "bad", t.encode().replace("M4", "Q9"), "x".repeat(32001))) {
            assertNull(ThinkingTrail.decode(bad))
        }
        var bounded = start
        repeat(35) { bounded = bounded.add("M3", "第 $it 个例子" + "文".repeat(600)) }
        assertEquals(10, bounded.turns.size)
        assertEquals(bounded, ThinkingTrail.decode(bounded.encode()))
    }

    @Test fun oneChainCannotIssueAnotherSlotAfterResume() {
        assertTrue(start.canCredit(true, true))
        assertFalse(start.canCredit(false, true))
        assertFalse(start.canCredit(true, false))
        val t = start.append("M2", start.question("M2"), "预计回信率发生变化", "", false, true)
        val resumed = ThinkingTrail.decode(t.encode())!!
        assertFalse(resumed.canCredit(true, true))
        assertFalse(resumed.add("M5", "补充项目实测证据").canCredit(true, true))
    }

    @Test fun generatedProbeMustStayWithTheLatestAnswer() {
        val materials = mapOf("step1_distill" to topic, "previous_answer" to "应该看入职率", "current_reply" to "回信率是1.4%")
        fun check(quote: String, prompt: String) =
            ThinkingTrail.checkProbe(mapOf("prompt" to prompt, "quote" to quote), materials)
        assertNotNull(check("回信率", "回信率的分母是什么？"))
        assertNull(check("回信率", "你为什么这么想？"))
        assertNull(check("入职率", "入职率的时间窗口是什么？"))
        assertNull(check("14%", "14%怎么得出的？"))
        assertNull(check("4%", "4%从哪里来？"))
        assertNull(check("回信率", "回信率是多少？为什么？"))
        assertNull(check("回信率", "回信率已经确定。"))
    }

    @Test fun starterChipsAloneAreNotAnObservation() {
        assertFalse(flow.validateStep1Distill("我看到的是\n我猜\n还不知道").accepted)
        assertTrue(flow.validateStep1Distill("我猜还不知道具体原因，先去查投递记录").accepted)
    }
}
