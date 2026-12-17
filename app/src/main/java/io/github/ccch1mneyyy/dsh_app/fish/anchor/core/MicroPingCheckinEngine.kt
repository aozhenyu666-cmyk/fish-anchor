package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import java.util.Calendar
import java.util.TimeZone

/**
 * Pure JVM 10-Minute Proactive Micro-Ping & Check-In Bank Engine:
 * - Pings every 10 minutes ONLY when the user is idle outside an active Focus Slice and outside Gemini Live.
 * - Completely silent during active Focus Slices, active Gemini Live sessions, Break Passes, and Hard Sleep Curfew.
 * - User replies with >= 8 substantive characters + a concrete fact/action anchor -> lightweight local check passes
 *   immediately and awards +1m to Break Bank (rate-limited: >= 8m gap, max 6m per clock hour).
 */
data class MicroPingScheduleInput(
    val enabled: Boolean,
    val curfewStage: NightCurfewStage,
    val activeFocusRunning: Boolean,
    val geminiLiveOnline: Boolean,
    val activeBreakRunning: Boolean,
    val ownUiActive: Boolean,
    val screenInteractive: Boolean,
)

data class MicroPingScheduleDecision(
    val shouldTriggerNow: Boolean,
    val reasonCode: String,
    val nextDelayMin: Int = MicroPingCheckinEngine.PING_INTERVAL_MIN,
)

data class MicroPingVerifyInput(
    val rawReply: String,
    val recentReplies: List<String>,
    val hourlyEarnedCount: Int,
    val lastEarnedWallMs: Long,
    val nowWallMs: Long,
    val fromIntelHandled: Boolean = false,
)

data class MicroPingVerifyVerdict(
    val passed: Boolean,
    val earnedMin: Int,
    val hourlyEarnedAfter: Int,
    val reason: String,
    val normalizedReply: String,
)

object MicroPingCheckinEngine {
    const val PING_INTERVAL_MIN = 10
    const val MIN_EARN_GAP_MS = 8 * 60_000L
    const val MAX_EARNED_MIN_PER_HOUR = 6
    const val MIN_SUBSTANTIVE_CHARS = 8
    const val MAX_DUPLICATE_JACCARD = 0.55

    private val TZ_SHANGHAI: TimeZone = TimeZone.getTimeZone("Asia/Shanghai")
    private val STRIP_RE = Regex("[\\s\\p{Punct}，。！？、；：“”‘’（）【】《》…—·]+")

    private val FLUFF_PHRASES = setOf(
        "好的", "收到", "嗯嗯", "在学", "在学了", "我在学", "刷题", "继续", "加油",
        "知道了", "准备一下", "看看书", "看书", "随便", "还好", "一般", "我在认真学习",
        "认真学习", "我在学习", "准备开始", "刚打开", "马上做", "一会做",
    )

    private val ACTION_OR_FACT_ANCHOR_RE = Regex(
        "(?:[0-9]|第|页|题|道|篇|段|份|个|做|写|改|投|回|看|查|整理|核对|联系|处理|约|推|列|背|复盘|买|洗|发|打|微信|BOSS|boss|简历|资料|言语|判断|数量|申论|面试|HR|社保|医院|P\\d)",
        RegexOption.IGNORE_CASE,
    )

    fun hourBucketKey(nowWallMs: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance(TZ_SHANGHAI).apply { timeInMillis = nowWallMs }
        return "%04d-%02d-%02d-%02d".format(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
            cal.get(Calendar.HOUR_OF_DAY),
        )
    }

    fun evaluateSchedule(input: MicroPingScheduleInput): MicroPingScheduleDecision {
        return when {
            !input.enabled -> MicroPingScheduleDecision(false, "disabled")
            input.curfewStage == NightCurfewStage.NIGHT_HARD_CURFEW -> MicroPingScheduleDecision(false, "night_curfew")
            input.activeFocusRunning -> MicroPingScheduleDecision(false, "focus_running")
            input.geminiLiveOnline -> MicroPingScheduleDecision(false, "gemini_live_online")
            input.activeBreakRunning -> MicroPingScheduleDecision(false, "break_running")
            input.ownUiActive -> MicroPingScheduleDecision(false, "own_ui_active")
            !input.screenInteractive -> MicroPingScheduleDecision(false, "screen_off")
            else -> MicroPingScheduleDecision(true, "idle_ping_due")
        }
    }

    fun verifyAndCredit(input: MicroPingVerifyInput): MicroPingVerifyVerdict {
        val raw = input.rawReply.trim()
        val hourSafe = input.hourlyEarnedCount.coerceIn(0, MAX_EARNED_MIN_PER_HOUR)
        if (raw.isEmpty()) {
            return MicroPingVerifyVerdict(
                passed = false,
                earnedMin = 0,
                hourlyEarnedAfter = hourSafe,
                reason = "请写出 1 句真实进展或刚处理的事（例：刚回复BOSS HR并投了1家 / P14做了3题）。",
                normalizedReply = "",
            )
        }
        val clean = STRIP_RE.replace(raw, "")
        if (clean in FLUFF_PHRASES || clean.lowercase() in FLUFF_PHRASES) {
            return MicroPingVerifyVerdict(
                passed = false,
                earnedMin = 0,
                hourlyEarnedAfter = hourSafe,
                reason = "「$clean」属于空洞套话，请补充具体做了哪件事、哪页或回复了谁。",
                normalizedReply = clean,
            )
        }
        var stripped = clean
        for (fluff in FLUFF_PHRASES) {
            stripped = stripped.replace(fluff, "")
        }
        val minChars = if (input.fromIntelHandled) 6 else MIN_SUBSTANTIVE_CHARS
        if (stripped.length < minChars && clean.length < minChars + 2) {
            return MicroPingVerifyVerdict(
                passed = false,
                earnedMin = 0,
                hourlyEarnedAfter = hourSafe,
                reason = "有效内容偏短（当前 ${stripped.length}/$minChars 字）：写出「对象 + 动作」（如回复了谁/做了几题/改了哪段）。",
                normalizedReply = clean,
            )
        }
        val distinctRatio = clean.toSet().size.toFloat() / clean.length.coerceAtLeast(1)
        if (clean.length >= 8 && distinctRatio < 0.30f) {
            return MicroPingVerifyVerdict(
                passed = false,
                earnedMin = 0,
                hourlyEarnedAfter = hourSafe,
                reason = "检测到重复字符灌水，请简要写出刚推进的实际内容。",
                normalizedReply = clean,
            )
        }
        if (!ACTION_OR_FACT_ANCHOR_RE.containsMatchIn(raw)) {
            return MicroPingVerifyVerdict(
                passed = false,
                earnedMin = 0,
                hourlyEarnedAfter = hourSafe,
                reason = "缺少具体动作或事实锚点（数字/事项/人员/页码）：补充 1 个具体名词或动词即可秒过。",
                normalizedReply = clean,
            )
        }
        val isRepeat = input.recentReplies.takeLast(5).any { prev ->
            val prevClean = STRIP_RE.replace(prev.trim(), "")
            prevClean.isNotEmpty() && VerificationUpgradeEngine.bigramJaccard(clean, prevClean) >= MAX_DUPLICATE_JACCARD
        }
        if (isRepeat) {
            return MicroPingVerifyVerdict(
                passed = false,
                earnedMin = 0,
                hourlyEarnedAfter = hourSafe,
                reason = "与近期打卡表述过于雷同，请写本次新的具体进展。",
                normalizedReply = clean,
            )
        }

        if (hourSafe >= MAX_EARNED_MIN_PER_HOUR) {
            return MicroPingVerifyVerdict(
                passed = true,
                earnedMin = 0,
                hourlyEarnedAfter = MAX_EARNED_MIN_PER_HOUR,
                reason = "本小时已攒满 $MAX_EARNED_MIN_PER_HOUR/$MAX_EARNED_MIN_PER_HOUR m 存款上限（进展已记账，下个整点自动刷新额度）。",
                normalizedReply = raw,
            )
        }
        if (input.lastEarnedWallMs > 0L && input.nowWallMs > input.lastEarnedWallMs &&
            (input.nowWallMs - input.lastEarnedWallMs) < MIN_EARN_GAP_MS
        ) {
            val waitMin = (((MIN_EARN_GAP_MS - (input.nowWallMs - input.lastEarnedWallMs)) + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
            return MicroPingVerifyVerdict(
                passed = true,
                earnedMin = 0,
                hourlyEarnedAfter = hourSafe,
                reason = "进展已留档（距上次领 +1m 冷却中，还差 ${waitMin}m 满 8 分钟间隔）。",
                normalizedReply = raw,
            )
        }
        val nextCount = hourSafe + 1
        return MicroPingVerifyVerdict(
            passed = true,
            earnedMin = 1,
            hourlyEarnedAfter = nextCount,
            reason = "验收通过！已入账 +1m 娱乐存款（本小时 $nextCount/$MAX_EARNED_MIN_PER_HOUR m）。",
            normalizedReply = raw,
        )
    }
}
