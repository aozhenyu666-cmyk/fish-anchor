package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThinkingGraphFlowEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V265ThinkingGraphFlowTest {

    @Test
    fun validateStep1DistillRejectsEmptyAndParrotingAndAcceptsStructuredDistill() {
        val tooShort = ThinkingGraphFlowEngine.validateStep1Distill("123")
        assertFalse(tooShort.accepted)

        val repeatSpam = ThinkingGraphFlowEngine.validateStep1Distill("复制复制复制复制复制复制")
        assertFalse(repeatSpam.accepted)

        val ok = ThinkingGraphFlowEngine.validateStep1Distill("完成资料分析基期比重差两题，重点排查分母错用现期")
        assertTrue(ok.accepted)
        assertTrue(ok.cleanSummary.contains("基期比重差"))
    }

    @Test
    fun recommendNextMoveHonorsFsrsAndRotationAcrossM2ToM6() {
        assertEquals(6, ThinkingGraphFlowEngine.MOVES.size)

        // Due FSRS prioritizes M6 recall when M6 < 2 today
        assertEquals(
            "M6",
            ThinkingGraphFlowEngine.recommendNextMove(
                hasDueFsrs = true,
                hasPastMemory = true,
                countsToday = mapOf("M6" to 0),
                seed = 1L,
            ),
        )

        // When M6 >= 2 and past memory exists, picks least-used among M2..M6 (including M3)
        val picked = ThinkingGraphFlowEngine.recommendNextMove(
            hasDueFsrs = false,
            hasPastMemory = true,
            countsToday = mapOf("M2" to 2, "M3" to 0, "M4" to 2, "M5" to 2, "M6" to 2),
            seed = 0L,
        )
        assertEquals("M3", picked)
    }

    @Test
    fun buildOfflineStep2GeneratesDistinctUiForM2ThroughM6() {
        val m2 = ThinkingGraphFlowEngine.buildOfflineStep2(
            targetMove = "M2",
            step1Text = "今天刷完混合增长率例题，分辨两个局部增速",
            trackTitle = "省考行测",
        )
        assertEquals("M2", m2.moveCode)
        assertFalse(m2.isRecallMasked)
        assertTrue(m2.choices.isNotEmpty())

        val m3 = ThinkingGraphFlowEngine.buildOfflineStep2(
            targetMove = "M3",
            step1Text = "今天练习了基准率优先判断",
            pastMemoryTitle = "上次错用局部经验代替统计底数",
            pastMemoryBody = "没有看1000个样本基准率",
        )
        assertEquals("M3", m3.moveCode)
        assertTrue(m3.referenceCardTitle.contains("上次错用") || m3.referenceCardBody.contains("1000"))

        val m4 = ThinkingGraphFlowEngine.buildOfflineStep2(
            targetMove = "M4",
            step1Text = "今天复盘前端求职投递没回复",
        )
        assertEquals("M4", m4.moveCode)
        assertTrue(m4.prompt.isNotBlank())

        val m5 = ThinkingGraphFlowEngine.buildOfflineStep2(
            targetMove = "M5",
            step1Text = "理顺增长率交叉口诀的因果前提",
            starNodes = listOf("资料分析基准率", "混合增长率居中"),
        )
        assertEquals("M5", m5.moveCode)
        assertTrue(m5.choices.any { it.contains("资料分析基准率") })

        val m6 = ThinkingGraphFlowEngine.buildOfflineStep2(
            targetMove = "M6",
            step1Text = "复盘今天基期计算公式",
            dueRecallTopic = "基期比重差公式",
            dueRecallAnswer = "A/B * (a-b)/(1+a)",
        )
        assertEquals("M6", m6.moveCode)
        assertTrue(m6.isRecallMasked)
        assertTrue(m6.referenceCardBody.contains("A/B"))
    }

    @Test
    fun validateStep2ResponseEnforcesSubstanceAndBuildsTakeawayRule() {
        val bad = ThinkingGraphFlowEngine.validateStep2Response("M2", "随便", "")
        assertFalse(bad.accepted)

        val good = ThinkingGraphFlowEngine.validateStep2Response(
            moveCode = "M4",
            userText = "缺少近30天同届生面试邀约率这组样本证据",
            selectedOption = "补最小证据",
        )
        assertTrue(good.accepted)
        assertTrue(good.takeawayRule.isNotBlank())
    }
}
