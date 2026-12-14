package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.*
import org.junit.Assert.*
import org.junit.Test

class V2695IntegratedPracticeTest {
    private val topic = "我核对了三份岗位说明，年限要求不同"
    private val ask = "哪条要求写的是硬门槛？"
    private val answer = "第二条写的是优先，不一定是硬门槛"
    private val base = ThinkingGraphFlowEngine.buildOfflineStep2("M4", topic)
    private val start = ThinkingTrail(topic, seed = 13)
    private fun asked(hint: Boolean = false) =
        start.append("M4", start.spec(base).prompt, ask, "", hint, true, "ask")

    @Test fun askIsNotCreditAndRestoresIntoOwnReply() {
        assertEquals("ask", start.roleFor("M4"))
        val t = ThinkingTrail.decode(asked().encode())!!
        assertFalse(t.credited)
        assertEquals("M4", t.next())
        assertEquals("reply", t.roleFor("M4"))
        assertTrue(t.spec(base).prompt.contains(ask))
        assertTrue(t.spec(base).choices.isEmpty())
        assertEquals(ask, t.returnQuestion())
        val r = t.append("M4", t.question("M4"), answer, "", false, true, "reply")
        assertEquals("M2", r.next())
        assertEquals(ask, r.returnQuestion())
        assertTrue(r.handoff().contains("自己暂答"))
        assertTrue(r.liveBrief("marker").contains("我问"))
        assertFalse(r.canCredit(true, true))
    }

    @Test fun oldSavedM4NeverBecomesAnOwnQuestion() {
        val old = start.append("M4", "要查什么", "先看岗位说明原文", "", false, true)
        val restored = ThinkingTrail.decode(old.encode().replace(",\"role\":\"move\"", ""))!!
        assertNull(restored.pendingQuestion())
        assertEquals("M2", restored.next())
        assertEquals("", restored.returnQuestion())
    }

    @Test fun scaffoldingCannotSupplyAnIndependentQuestion() {
        val t = start.append("M4", "你要问什么", "", "台阶:查出处", true, false, "ask")
        assertNull(t.pendingQuestion())
        assertEquals("ask", t.roleFor("M4"))
        assertEquals("", asked(true).returnQuestion())
        assertEquals("", t.returnQuestion())
        assertEquals(4, listOf(1,2,4,6).map { start.spec(base, it).prompt }.distinct().size)
    }

    @Test fun defaultRouteReachesRecallWithoutMoreThanSixTurns() {
        var trail = start
        val moves = mutableListOf<String>()
        repeat(6) { i ->
            val move = trail.next()!!
            moves.add(move)
            val role = trail.roleFor(move)
            val spec = trail.spec(ThinkingGraphFlowEngine.buildOfflineStep2(move,topic),6)
            if (move == "M6") assertTrue(spec.isRecallMasked)
            trail = trail.append(move, spec.prompt, "这是第" + i + "个不同的回答", "", false, false, role)
        }
        assertEquals(listOf("M4","M4","M2","M3","M5","M6"),moves)
        assertNull(trail.next())
    }

    private fun complete(p: ThinkingPractice, day: String, key: String, sec: Int = 6): ThinkingPractice {
        val rally = ThinkingRally()
        val moves = listOf("M4","M4","M2","M3","M5","M6")
        return moves.take(p.capacity).mapIndexed { i, move ->
            val role = listOf("ask","reply").getOrNull(i) ?: "move"
            val out = rally.record(p,p.capacity,day,key,move,role,true,false,sec,i < 5)
            assertEquals(i+1, out.position)
            assertEquals(i+1 < p.capacity, out.keepGoing)
            out.progress
        }.last()
    }

    @Test fun promotionRequiresTwoDaysAndTwoTopicsAtEachLength() {
        val first = complete(ThinkingPractice(),"01","a",3)
        assertEquals(first, complete(first,"01","b"))
        assertEquals(first, complete(first,"02","a"))
        val four = complete(first,"02","b",120)
        assertEquals(4, four.capacity)
        assertEquals(four, complete(four,"02","c"))
        val six = complete(complete(four,"03","c"),"04","d")
        assertEquals(6, six.capacity)
        assertEquals(6, complete(complete(six,"05","e"),"06","f").capacity)
        assertEquals(six,ThinkingPractice.decode(six.encode()))
        assertEquals(ThinkingPractice(),ThinkingPractice.decode("bad"))
        assertEquals(ThinkingPractice(),complete(ThinkingPractice(),"01","x",2))
    }

    @Test fun twoStrainsShortenOnlyFullLengthWork() {
        fun one(p: ThinkingPractice, limit: Int, seconds: Int, helped: Boolean) =
            ThinkingRally().record(p,limit,"01","a","M4","ask",true,helped,seconds,true)
        val six = ThinkingPractice(6)
        val first = one(six,6,121,false)
        assertFalse(first.keepGoing)
        assertEquals(6, first.progress.capacity)
        assertEquals(4, one(first.progress,6,8,true).progress.capacity)
        assertEquals(six, one(six,1,125,true).progress)
        assertEquals(six, one(six,2,5,true).progress)
        assertFalse(ThinkingRally().record(six,6,"01","a","M3","move",false,false,7,true).keepGoing)
    }

    @Test fun tappingThroughOrChangingDirectionCannotPromote() {
        val p = ThinkingPractice(4)
        val r = ThinkingRally()
        repeat(4) { i ->
            val role = listOf("ask","reply","ask","reply")[i]
            assertEquals(p,r.record(p,4,"01","x","M4",role,true,false,10,true).progress)
        }
        val manual = ThinkingRally()
        val two = ThinkingPractice()
        manual.record(two,2,"01","x","M2","move",true,false,7,true)
        assertEquals(two,manual.record(two,2,"01","x","M3","move",true,false,8,true).progress)
    }

    @Test fun limitUsesMostProtectiveContext() {
        val p = ThinkingPractice(6)
        assertEquals(1,p.limit(true,false,false,0,false))
        assertEquals(1,p.limit(false,true,false,0,true))
        assertEquals(1,p.limit(false,false,true,3,false))
        assertEquals(2,p.limit(false,false,false,0,true))
        assertEquals(2,p.limit(false,false,false,2,false))
        assertEquals(6,p.limit(false,false,false,1,false))
    }

    @Test fun scopeAndPracticeOnlyGateAreIndependentOfTextLength() {
        val a = ThinkingPractice.key("verify","A","1234","task")
        assertTrue(ThinkingPractice.canReturn(a,a,false,false))
        assertFalse(ThinkingPractice.canReturn(a,a,true,false))
        assertFalse(ThinkingPractice.canReturn(a,a,false,true))
        assertFalse(ThinkingPractice.canReturn(a,ThinkingPractice.key("verify","A","1235","task"),false,false))
        assertFalse(ThinkingPractice.canReturn("","",false,false))
        for (role in listOf("ask","move","reply")) assertFalse(ThinkingPractice.standaloneAllowed(a,role,false))
        assertFalse(ThinkingPractice.standaloneAllowed("","ask",false))
        assertFalse(ThinkingPractice.standaloneAllowed("","reply",true))
        assertTrue(ThinkingPractice.standaloneAllowed("","reply",false))
    }

    @Test fun transferIsDelayedStableAndNeverATestKey() {
        val c = ThinkingPractice.transferCard(topic,ask,answer,10)
        assertEquals(86400010L,c.nextDueWallMs)
        assertEquals(c.id,ThinkingPractice.transferCard(topic+"。",ask.dropLast(1),"另一个答案",90).id)
        assertTrue(c.expectedAnswer.contains("待核实"))
        assertFalse(c.variantQuestion.contains(answer))
        fun due(now: Long, outlet: FsrsOutlet) = UnifiedFsrsMemoryEngine.pickDueAssets(listOf(c),now,outlet)
        assertTrue(due(86400009,FsrsOutlet.SANCTUARY_RECALL).isEmpty())
        assertEquals(listOf(c),due(86400010,FsrsOutlet.SANCTUARY_RECALL))
        assertTrue(due(100,FsrsOutlet.VERIFY_STAGE2_FALLBACK).isEmpty())
        assertTrue(due(86400010,FsrsOutlet.VERIFY_STAGE2_FALLBACK).isEmpty())
        val old = c.copy(id="normal")
        assertEquals(listOf(old), UnifiedFsrsMemoryEngine.pickDueAssets(listOf(c,old),1,FsrsOutlet.VERIFY_STAGE2_FALLBACK))
    }

    @Test fun repeatedContentIsNotNewAndDecimalsSurvive() {
        assertTrue(ThinkingPractice.duplicate(ask,listOf("哪条要求 写的是硬门槛")))
        assertTrue(ThinkingPractice.duplicate("！ ， ",emptyList()))
        assertFalse(ThinkingPractice.duplicate("除以1.2",listOf("除以12")))
        assertFalse(ThinkingPractice.duplicate("差值-20",listOf("差值20")))
    }
}
