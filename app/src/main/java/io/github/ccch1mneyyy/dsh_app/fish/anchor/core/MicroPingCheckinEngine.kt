package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

data class MicroPingScheduleInput(
    val enabled: Boolean,
    val hardCurfewActive: Boolean,
    val activeFocusRunning: Boolean,
    val geminiLiveOnline: Boolean,
    val activeBreakRunning: Boolean,
    val ownUiActive: Boolean,
    val screenInteractive: Boolean,
    val inStudyWindow: Boolean = true,
)

data class MicroPingScheduleDecision(
    val shouldTriggerNow: Boolean,
    val reasonCode: String,
    val nextDelayMin: Int = 15,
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
    val earnedPoints: Int,
    val hourlyEarnedAfter: Int,
    val reason: String,
    val normalizedReply: String,
)

/**
 * Pure JVM Proactive Micro-Ping Engine (Information Collector):
 * - Controlled random jitter between 12..22 min during idle study windows.
 * - Rejects fluff ("在学了", "好的", duplicates); rewards +2 points (capped once/hour = 2 pts/hr).
 */
object MicroPingCheckinEngine {
    const val JITTER_MIN = 12
    const val JITTER_MAX = 22
    const val REWARD_POINTS = 2
    const val MAX_EARNED_MIN_PER_HOUR = 2
    const val MIN_EARN_GAP_MS = 45 * 60_000L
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

    /** Deterministic controlled jitter strictly inside [12..22] minutes. */
    fun nextJitterDelayMin(dayKey: String, slotIndex: Int): Int {
        val h = abs("$dayKey#mp#$slotIndex".hashCode())
        return JITTER_MIN + (h % (JITTER_MAX - JITTER_MIN + 1))
    }

    fun evaluateSchedule(input: MicroPingScheduleInput, dayKey: String = "", slotIndex: Int = 0): MicroPingScheduleDecision {
        val next = nextJitterDelayMin(dayKey.ifBlank { "default" }, slotIndex)
        return when {
            !input.enabled -> MicroPingScheduleDecision(false, "disabled", next)
            !input.inStudyWindow -> MicroPingScheduleDecision(false, "outside_study_window", next)
            input.hardCurfewActive -> MicroPingScheduleDecision(false, "night_curfew", next)
            input.activeFocusRunning -> MicroPingScheduleDecision(false, "focus_running", next)
            input.geminiLiveOnline -> MicroPingScheduleDecision(false, "gemini_live_online", next)
            input.activeBreakRunning -> MicroPingScheduleDecision(false, "break_running", next)
            input.ownUiActive -> MicroPingScheduleDecision(false, "own_ui_active", next)
            !input.screenInteractive -> MicroPingScheduleDecision(false, "screen_off", next)
            else -> MicroPingScheduleDecision(true, "idle_ping_due", next)
        }
    }

    fun verifyAndCredit(input: MicroPingVerifyInput): MicroPingVerifyVerdict {
        val raw = input.rawReply.trim()
        val hourSafe = input.hourlyEarnedCount.coerceIn(0, MAX_EARNED_MIN_PER_HOUR)
        if (raw.isEmpty()) {
            return MicroPingVerifyVerdict(false, 0, hourSafe, "写 1 句真实进展（例：改完简历第 2 段 / 回了 HR 消息）", "")
        }
        val clean = STRIP_RE.replace(raw, "")
        if (clean in FLUFF_PHRASES || clean.lowercase() in FLUFF_PHRASES) {
            return MicroPingVerifyVerdict(false, 0, hourSafe, "「$clean」是空话，补上对象和具体动作", clean)
        }
        var stripped = clean
        for (fluff in FLUFF_PHRASES) stripped = stripped.replace(fluff, "")
        val minChars = if (input.fromIntelHandled) 6 else MIN_SUBSTANTIVE_CHARS
        if (stripped.length < minChars && clean.length < minChars + 2) {
            return MicroPingVerifyVerdict(false, 0, hourSafe, "字数偏短（${stripped.length}/$minChars），写出做了哪一步", clean)
        }
        val distinctRatio = clean.toSet().size.toFloat() / clean.length.coerceAtLeast(1)
        if (clean.length >= 8 && distinctRatio < 0.30f) {
            return MicroPingVerifyVerdict(false, 0, hourSafe, "检测到重复字符，请填写真实进展", clean)
        }
        if (!ACTION_OR_FACT_ANCHOR_RE.containsMatchIn(raw)) {
            return MicroPingVerifyVerdict(false, 0, hourSafe, "缺少数字/页码/对象等事实锚点", clean)
        }
        val isRepeat = input.recentReplies.takeLast(5).any { prev ->
            val prevClean = STRIP_RE.replace(prev.trim(), "")
            prevClean.isNotEmpty() && bigramJaccard(clean, prevClean) >= MAX_DUPLICATE_JACCARD
        }
        if (isRepeat) {
            return MicroPingVerifyVerdict(false, 0, hourSafe, "与近期汇报过于雷同，请填新进展", clean)
        }
        if (hourSafe >= MAX_EARNED_MIN_PER_HOUR) {
            return MicroPingVerifyVerdict(true, 0, MAX_EARNED_MIN_PER_HOUR, "已留档（本小时积分已封顶 $MAX_EARNED_MIN_PER_HOUR/$MAX_EARNED_MIN_PER_HOUR）", raw)
        }
        if (input.lastEarnedWallMs > 0L && input.nowWallMs > input.lastEarnedWallMs &&
            (input.nowWallMs - input.lastEarnedWallMs) < MIN_EARN_GAP_MS
        ) {
            return MicroPingVerifyVerdict(true, 0, hourSafe, "已留档（每小时仅发 1 次 +$REWARD_POINTS 积分）", raw)
        }
        return MicroPingVerifyVerdict(
            passed = true,
            earnedPoints = REWARD_POINTS,
            hourlyEarnedAfter = MAX_EARNED_MIN_PER_HOUR,
            reason = "汇报入账 +$REWARD_POINTS 积分（本小时已封顶）",
            normalizedReply = raw,
        )
    }

    internal fun bigramJaccard(a: String, b: String): Double {
        if (a.length < 2 || b.length < 2) return if (a == b) 1.0 else 0.0
        val sa = (0 until a.length - 1).map { a.substring(it, it + 2) }.toSet()
        val sb = (0 until b.length - 1).map { b.substring(it, it + 2) }.toSet()
        val inter = sa.intersect(sb).size.toDouble()
        val union = sa.union(sb).size.toDouble()
        return if (union == 0.0) 0.0 else inter / union
    }
}
