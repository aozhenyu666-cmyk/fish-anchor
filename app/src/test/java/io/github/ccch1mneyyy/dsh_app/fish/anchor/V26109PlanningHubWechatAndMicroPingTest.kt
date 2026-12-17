package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BreakBankPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.IntelPriority
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MicroPingCheckinEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MicroPingScheduleInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MicroPingVerifyInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewStage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WechatNotifAggregatorEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.RefreezeAlarmReceiver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V26109PlanningHubWechatAndMicroPingTest {

    private fun resolveAppDir(): File {
        val candidates = listOf(File("app"), File("."))
        return candidates.firstOrNull { File(it, "src/main/AndroidManifest.xml").isFile }
            ?: error("Could not locate app module dir from ${File(".").absolutePath}")
    }

    @Test
    fun wechatAndBossAggregatorClassifiesHighNormalAndNoiseCorrectly() {
        val now = 1_790_000_000_000L

        val boss = WechatNotifAggregatorEngine.classifyNotification(
            pkg = "com.hpbr.bosszhipin",
            rawTitle = "李HR · 某科技",
            rawText = "方便发一份最新简历吗？",
            nowWallMs = now,
        )
        assertNotNull(boss)
        assertEquals(IntelPriority.HIGH, boss!!.priority)

        val family = WechatNotifAggregatorEngine.classifyNotification(
            pkg = "com.tencent.mm",
            rawTitle = "老妈",
            rawText = "晚上记得把医保缴费截图发我",
            nowWallMs = now,
        )
        assertEquals(IntelPriority.HIGH, family!!.priority)

        val groupMention = WechatNotifAggregatorEngine.classifyNotification(
            pkg = "com.tencent.mm",
            rawTitle = "26考编备考群(48)",
            rawText = "[有人@我] 班长: 明天截止补交材料",
            nowWallMs = now,
        )
        assertEquals(IntelPriority.HIGH, groupMention!!.priority)

        val noisyGroup = WechatNotifAggregatorEngine.classifyNotification(
            pkg = "com.tencent.mm",
            rawTitle = "周末拼车闲聊群(120)",
            rawText = "张三: 哈哈哈晚上去哪吃",
            nowWallMs = now,
        )
        assertEquals(IntelPriority.NOISE, noisyGroup!!.priority)

        val subscription = WechatNotifAggregatorEngine.classifyNotification(
            pkg = "com.tencent.mm",
            rawTitle = "订阅号消息",
            rawText = "今日早报与精选优惠券",
            nowWallMs = now,
        )
        assertEquals(IntelPriority.NOISE, subscription!!.priority)

        val normalChat = WechatNotifAggregatorEngine.classifyNotification(
            pkg = "com.tencent.mm",
            rawTitle = "陈同学",
            rawText = "晚点一起去图书馆吗",
            nowWallMs = now,
        )
        assertEquals(IntelPriority.NORMAL, normalChat!!.priority)

        val customVip = WechatNotifAggregatorEngine.classifyNotification(
            pkg = "com.tencent.mm",
            rawTitle = "王哥",
            rawText = "项目文档好了",
            nowWallMs = now,
            customVipKeywords = listOf("王哥"),
        )
        assertEquals(IntelPriority.HIGH, customVip!!.priority)

        val stub = WechatNotifAggregatorEngine.classifyNotification(
            pkg = "com.tencent.mm",
            rawTitle = "微信",
            rawText = "微信正在运行",
            nowWallMs = now,
        )
        assertNull(stub)

        // Merge same sender within window and round-trip encode/decode
        var inbox = WechatNotifAggregatorEngine.mergeIncoming(emptyList(), normalChat)
        inbox = WechatNotifAggregatorEngine.mergeIncoming(inbox, normalChat.copy(body = "我在3楼等你", receivedWallMs = now + 60_000L))
        assertEquals(1, inbox.size)
        assertEquals(2, inbox.first().count)
        assertEquals("我在3楼等你", inbox.first().body)

        val decoded = WechatNotifAggregatorEngine.decodeList(WechatNotifAggregatorEngine.encodeList(inbox))
        assertEquals(1, decoded.size)
        assertEquals(2, decoded.first().count)
    }

    @Test
    fun microPing10mSilencesDuringFocusOrLiveAndEnforcesHourlyCapWithAntiFluff() {
        val now = 1_790_000_000_000L

        val base = MicroPingScheduleInput(
            enabled = true,
            curfewStage = NightCurfewStage.DAYTIME,
            activeFocusRunning = false,
            geminiLiveOnline = false,
            activeBreakRunning = false,
            ownUiActive = false,
            screenInteractive = true,
        )
        assertTrue(MicroPingCheckinEngine.evaluateSchedule(base).shouldTriggerNow)
        assertFalse(MicroPingCheckinEngine.evaluateSchedule(base.copy(activeFocusRunning = true)).shouldTriggerNow)
        assertFalse(MicroPingCheckinEngine.evaluateSchedule(base.copy(geminiLiveOnline = true)).shouldTriggerNow)
        assertFalse(MicroPingCheckinEngine.evaluateSchedule(base.copy(activeBreakRunning = true)).shouldTriggerNow)
        assertFalse(MicroPingCheckinEngine.evaluateSchedule(base.copy(curfewStage = NightCurfewStage.NIGHT_HARD_CURFEW)).shouldTriggerNow)
        assertFalse(MicroPingCheckinEngine.evaluateSchedule(base.copy(screenInteractive = false)).shouldTriggerNow)

        val fluff = MicroPingCheckinEngine.verifyAndCredit(
            MicroPingVerifyInput(
                rawReply = "我在认真学习",
                recentReplies = emptyList(),
                hourlyEarnedCount = 0,
                lastEarnedWallMs = 0L,
                nowWallMs = now,
            ),
        )
        assertFalse(fluff.passed)
        assertEquals(0, fluff.earnedMin)

        val pass = MicroPingCheckinEngine.verifyAndCredit(
            MicroPingVerifyInput(
                rawReply = "刚做完资料分析 P14 前 3 题并核对了错因",
                recentReplies = emptyList(),
                hourlyEarnedCount = 2,
                lastEarnedWallMs = now - 10 * 60_000L,
                nowWallMs = now,
            ),
        )
        assertTrue(pass.passed)
        assertEquals(1, pass.earnedMin)
        assertEquals(3, pass.hourlyEarnedAfter)

        val repeatReject = MicroPingCheckinEngine.verifyAndCredit(
            MicroPingVerifyInput(
                rawReply = "刚做完资料分析 P14 前 3 题并核对了错因",
                recentReplies = listOf("刚做完资料分析 P14 前 3 题并核对了错因"),
                hourlyEarnedCount = 3,
                lastEarnedWallMs = now - 10 * 60_000L,
                nowWallMs = now,
            ),
        )
        assertFalse(repeatReject.passed)

        val cooldownCap = MicroPingCheckinEngine.verifyAndCredit(
            MicroPingVerifyInput(
                rawReply = "刚回复了BOSS上李HR发的面试时间确认",
                recentReplies = emptyList(),
                hourlyEarnedCount = 3,
                lastEarnedWallMs = now - 4 * 60_000L,
                nowWallMs = now,
            ),
        )
        assertTrue(cooldownCap.passed)
        assertEquals(0, cooldownCap.earnedMin)

        val hourCap = MicroPingCheckinEngine.verifyAndCredit(
            MicroPingVerifyInput(
                rawReply = "刚处理完妈妈微信发的医保缴费截图",
                recentReplies = emptyList(),
                hourlyEarnedCount = 6,
                lastEarnedWallMs = now - 12 * 60_000L,
                nowWallMs = now,
            ),
        )
        assertTrue(hourCap.passed)
        assertEquals(0, hourCap.earnedMin)
        assertEquals(6, hourCap.hourlyEarnedAfter)
    }

    @Test
    fun planningHubManifestListenerAndBreakThresholdContractsHold() {
        assertEquals(5, BreakBankPolicy.MIN_WITHDRAW_MIN)
        assertEquals(3, BreakBankPolicy.MICRO_WITHDRAW_MIN)
        assertEquals(
            "io.github.ccch1mneyyy.dsh_app.fish.anchor.ACTION_MICRO_PING_10M",
            RefreezeAlarmReceiver.ACTION_MICRO_PING_10M,
        )

        val appDir = resolveAppDir()
        val manifest = File(appDir, "src/main/AndroidManifest.xml").readText(Charsets.UTF_8)
        assertTrue(manifest.contains(".ui.PlanningIntelHubActivity"))
        assertTrue(manifest.contains(RefreezeAlarmReceiver.ACTION_MICRO_PING_10M))

        val listener = File(
            appDir,
            "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/service/AnchorLiveNotifListener.kt",
        ).readText(Charsets.UTF_8)
        assertTrue(listener.contains("WechatNotifAggregatorEngine.MONITORED_PACKAGES"))

        val hubHtml = File(appDir, "src/main/assets/planninghub/index.html").readText(Charsets.UTF_8)
        assertFalse(hubHtml.contains("http://") || hubHtml.contains("https://"))
    }
}
