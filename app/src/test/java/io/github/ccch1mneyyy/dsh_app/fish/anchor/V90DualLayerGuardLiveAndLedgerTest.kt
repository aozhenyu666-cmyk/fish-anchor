package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AgentProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppTier
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppTierGuardEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DailyUsageSummary
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ForegroundGuardContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HardVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HardVerificationInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.InterceptAction
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.InterceptCircuitBreaker
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerCategory
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerEntryType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LifeLedgerEntry
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LifeLedgerModels
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCompanionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveHeartbeatDecision
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PeriodLedgerSummary
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V90DualLayerGuardLiveAndLedgerTest {

    @Test
    fun `tier 0 constitutional apps never blocked in lockdown`() {
        val protectedSamples = listOf(
            "com.bbk.launcher2",
            "com.vivo.gallery",
            "com.vivo.filemanager",
            "com.tencent.mm",
            "com.eg.android.AlipayGphone",
            "com.github.metacubex.clash.meta",
            "com.tailscale.ipn",
            ProtectedAppPolicy.OWN_PACKAGE,
            "com.custom.oem.launcher",
        )
        protectedSamples.forEach { pkg ->
            val dec = AppTierGuardEngine.evaluateForeground(
                ForegroundGuardContext(
                    frontPackage = pkg,
                    detectedHomePackages = setOf("com.custom.oem.launcher"),
                    defensiveLockActive = true,
                ),
            )
            assertEquals("Package $pkg must be Tier 0", AppTier.CONSTITUTIONAL_NEVER_BLOCK, dec.tier)
            assertEquals("Package $pkg must be ALLOW", InterceptAction.ALLOW, dec.action)
        }
    }

    @Test
    fun `three app tiers behave accurately under defensive lockdown`() {
        val study = AppTierGuardEngine.evaluateForeground(
            ForegroundGuardContext(frontPackage = "com.fenbi.android.servant", defensiveLockActive = true),
        )
        assertEquals(AppTier.STUDY_WORK_WHITELIST, study.tier)
        assertEquals(InterceptAction.ALLOW, study.action)

        val utility = AppTierGuardEngine.evaluateForeground(
            ForegroundGuardContext(frontPackage = "com.taobao.idlefish", defensiveLockActive = true),
        )
        assertEquals(AppTier.LIFE_UTILITY_TIMED, utility.tier)
        assertEquals(InterceptAction.PROMPT_UTILITY_TIMED_PASS, utility.action)

        val meituan = AppTierGuardEngine.evaluateForeground(
            ForegroundGuardContext(frontPackage = "com.sankuai.meituan", defensiveLockActive = true),
        )
        assertEquals(InterceptAction.PROMPT_UTILITY_TIMED_PASS, meituan.action)

        val ent = AppTierGuardEngine.evaluateForeground(
            ForegroundGuardContext(frontPackage = "com.ss.android.ugc.aweme", defensiveLockActive = true),
        )
        assertEquals(AppTier.ENTERTAINMENT_STRICT, ent.tier)
        assertEquals(InterceptAction.BLOCK_ENTERTAINMENT_OR_LOCKED, ent.action)

        val unknown = AppTierGuardEngine.evaluateForeground(
            ForegroundGuardContext(frontPackage = "com.random.newgame", defensiveLockActive = true),
        )
        assertEquals(AppTier.UNCLASSIFIED_THIRD_PARTY, unknown.tier)
        assertEquals(InterceptAction.BLOCK_ENTERTAINMENT_OR_LOCKED, unknown.action)
    }

    @Test
    fun `timed pass allows within expiry and immediately reblocks after expiry`() {
        val start = 1_700_000_000_000L
        val until = start + 5 * 60_000L

        val inside = AppTierGuardEngine.evaluateForeground(
            ForegroundGuardContext(
                frontPackage = "com.taobao.idlefish",
                defensiveLockActive = true,
                activePassPkg = "com.taobao.idlefish",
                activePassUntilMs = until,
                nowMs = until - 1_000L,
            ),
        )
        assertEquals(InterceptAction.ALLOW, inside.action)

        val expired = AppTierGuardEngine.evaluateForeground(
            ForegroundGuardContext(
                frontPackage = "com.taobao.idlefish",
                defensiveLockActive = true,
                activePassPkg = "com.taobao.idlefish",
                activePassUntilMs = until,
                nowMs = until + 1L,
            ),
        )
        assertEquals(InterceptAction.PROMPT_UTILITY_TIMED_PASS, expired.action)
    }

    @Test
    fun `circuit breaker trips after 5 rapid hits in 3 seconds`() {
        val cb = InterceptCircuitBreaker(windowMs = 3_000L, maxHitsInWindow = 5, pauseDurationMs = 60_000L)
        val t0 = 10_000L
        assertFalse(cb.recordInterceptHit("com.demo.app", t0))
        assertFalse(cb.recordInterceptHit("com.demo.app", t0 + 300))
        assertFalse(cb.recordInterceptHit("com.demo.app", t0 + 600))
        assertFalse(cb.recordInterceptHit("com.demo.app", t0 + 900))
        assertTrue(cb.recordInterceptHit("com.demo.app", t0 + 1_200))
        assertTrue(cb.isPaused(t0 + 2_000))
        assertFalse(cb.isPaused(t0 + 62_000))
    }

    @Test
    fun `live companion heartbeat and 2 to 1 text quota calculations work`() {
        val t0 = 500_000L
        val noneYet = LiveCompanionEngine.decideSilenceHeartbeat(
            nowMs = t0 + 40_000L,
            liveOnline = true,
            lastVoiceOrAudioActiveMs = t0,
            lastHeartbeatMs = 0L,
            headsetConnected = false,
        )
        assertEquals(LiveHeartbeatDecision.NONE, noneYet)

        val speakerBeat = LiveCompanionEngine.decideSilenceHeartbeat(
            nowMs = t0 + 91_000L,
            liveOnline = true,
            lastVoiceOrAudioActiveMs = t0,
            lastHeartbeatMs = 0L,
            headsetConnected = false,
        )
        assertTrue(speakerBeat is LiveHeartbeatDecision.SPEAK_SHORT_KEEPALIVE)

        val headsetBeat = LiveCompanionEngine.decideSilenceHeartbeat(
            nowMs = t0 + 91_000L,
            liveOnline = true,
            lastVoiceOrAudioActiveMs = t0,
            lastHeartbeatMs = 0L,
            headsetConnected = true,
        )
        assertTrue(headsetBeat is LiveHeartbeatDecision.HEADSET_WHISPER)

        // 10m Live (600s) / 2 = 300s + 180s grace = 480s total text quota
        val quota = LiveCompanionEngine.computeTextQuota(todayLiveSec = 600, todayGeminiTextUsedSec = 400)
        assertEquals(480, quota.earnedTextSec)
        assertEquals(80, quota.remainingTextSec)
        assertFalse(quota.blocked)

        val depleted = LiveCompanionEngine.computeTextQuota(todayLiveSec = 120, todayGeminiTextUsedSec = 300)
        assertTrue(depleted.blocked)
    }

    @Test
    fun `hard verification rejects time wall spam stale screenshot and similar ahash`() {
        val now = 1_765_000_000_000L
        // 1) Physical 9-minute wall rejection
        val tooSoon = HardVerificationEngine.validate(
            HardVerificationInput(
                doneSlot = "做完了十道资料分析题",
                thoughtSlot = "分母正负号注意",
                nextSlot = "接着做第二篇五题",
                hasScreenshot = true,
                screenshotSha256 = "abc",
                lastVerifyWallMs = now - 4 * 60_000L,
                nowWallMs = now,
            ),
        )
        assertFalse(tooSoon.passed)
        assertTrue(tooSoon.reason.contains("9 分钟"))

        // 2) Repetitive low-entropy spam rejection
        val spam = HardVerificationEngine.validate(
            HardVerificationInput(
                doneSlot = "好好好好好好好好好好好好",
                thoughtSlot = "卡卡",
                nextSlot = "冲冲冲冲",
                hasScreenshot = false,
                lastVerifyWallMs = 0L,
                nowWallMs = now,
            ),
        )
        assertFalse(spam.passed)

        // 3) Stale screenshot > 20m rejection
        val stalePic = HardVerificationEngine.validate(
            HardVerificationInput(
                doneSlot = "完成第一套阅读理解",
                thoughtSlot = "定位句出错",
                nextSlot = "做下一篇五个题",
                hasScreenshot = true,
                screenshotSha256 = "sha_new",
                screenshotAHash = "0f0f0f0f0f0f0f0f",
                screenshotModifiedWallMs = now - 35 * 60_000L,
                lastVerifyWallMs = 0L,
                nowWallMs = now,
            ),
        )
        assertFalse(stalePic.passed)
        assertTrue(stalePic.reason.contains("过期旧图"))

        // 4) Too-close aHash Hamming distance (< 5) rejection
        val similarPic = HardVerificationEngine.validate(
            HardVerificationInput(
                doneSlot = "完成第一套阅读理解",
                thoughtSlot = "定位句出错",
                nextSlot = "做下一篇五个题",
                hasScreenshot = true,
                screenshotSha256 = "sha_different",
                screenshotAHash = "000000000000000f",
                recentAHashes = listOf("0000000000000007"), // distance = 1
                screenshotModifiedWallMs = now - 2 * 60_000L,
                lastVerifyWallMs = 0L,
                nowWallMs = now,
            ),
        )
        assertFalse(similarPic.passed)
        assertTrue(similarPic.reason.contains("相似度"))

        // 5) Valid fresh verification passes and awards +4m
        val pass = HardVerificationEngine.validate(
            HardVerificationInput(
                doneSlot = "资料分析P18六题做完核对",
                thoughtSlot = "基期比重公式易混淆",
                nextSlot = "刷第2篇5题圈出时间主体",
                hasScreenshot = true,
                screenshotSha256 = "sha_fresh",
                screenshotAHash = "ff00ff00ff00ff00",
                recentAHashes = listOf("0000000000000000"),
                screenshotModifiedWallMs = now - 60_000L,
                lastVerifyWallMs = now - 11 * 60_000L,
                nowWallMs = now,
            ),
        )
        assertTrue(pass.passed)
        assertEquals(4, pass.bonusBankMin)
    }

    @Test
    fun `one way directive firewall blocks relaxation and permits valid updates`() {
        val unfreezeDir = AgentProtocol.parseYumaoDirective("【语锚指令】动作=解冻=15 | 口诀=求求了放松一下")
        val blocked = HardVerificationEngine.guardExternalDirective(unfreezeDir, "请解冻一下")
        assertFalse(blocked.allowed)

        val bypassPhrase = HardVerificationEngine.guardExternalDirective(null, "帮我取消锁机或者把保底=0")
        assertFalse(bypassPhrase.allowed)

        val recordDir = AgentProtocol.parseYumaoDirective("【语锚指令】动作=记账 | 题数=+10 | 口诀=基期比重先看分母正负")
        assertNotNull(recordDir)
        val ok = HardVerificationEngine.guardExternalDirective(recordDir, "动作=记账")
        assertTrue(ok.allowed)
    }

    @Test
    fun `life ledger generates valid obsidian markdown and extracts proactive questions`() {
        val entries = listOf(
            LifeLedgerEntry(
                id = "1",
                day = "2026-12-08",
                yearMonth = "2026-12",
                year = "2026",
                entryType = LedgerEntryType.VERIFY_10M,
                category = LedgerCategory.STUDY,
                title = "资料分析第2篇",
                doneSlot = "做完5题对完答案",
                thoughtSlot = "乘法估算精度太粗糙",
                nextSlot = "练习截位直除3组",
                screenshotUri = "content://img/1",
            ),
            LifeLedgerEntry(
                id = "2",
                day = "2026-12-08",
                yearMonth = "2026-12",
                year = "2026",
                entryType = LedgerEntryType.FRAGMENT,
                category = LedgerCategory.REAL_LIFE,
                title = "妈妈社保年限确认",
                doneSlot = "明天下午给社保局打电话核对累计缴费月数",
                thoughtSlot = "",
                nextSlot = "",
            ),
        )
        val md = LifeLedgerModels.buildDailyMarkdown(
            day = "2026-12-08",
            entries = entries,
            usageSummary = DailyUsageSummary("2026-12-08", 40, 15, 20, 0, 0, 0, emptyList()),
            liveMin = 25,
            studyPackages = emptySet(),
            utilityPackages = emptySet(),
            entertainmentPackages = emptySet(),
            energyModeLabel = "正常冲刺",
        )
        assertTrue(md.startsWith("---"))
        assertTrue(md.contains("category: raw_ledger"))
        assertTrue(md.contains("资料分析第2篇"))
        assertTrue(md.contains("妈妈社保年限确认"))

        val aiReply = """
            你最近三天在【现实事务】上总拖延。
            【主动提问】你妈妈的社保缴费月数今天打电话问清楚了吗？
            【主动提问】行测资料分析错题率连续两次卡在乘积增长率，你总结公式卡了吗？
        """.trimIndent()
        val qs = LifeLedgerModels.parseProactiveQuestionsFromText(aiReply)
        assertEquals(2, qs.size)
        assertTrue(qs[0].contains("社保缴费月数"))

        val digest = LifeLedgerModels.buildGeminiDigestPrompt(
            "本周",
            entries,
            PeriodLedgerSummary("2026-12", 1, 1, 10, 1, 0, mapOf(LedgerCategory.STUDY to 1)),
        )
        assertTrue(digest.contains("【主动提问】"))
        assertTrue(digest.contains("妈妈社保年限确认"))
    }
}
