package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pure JVM Morning Metacognition & Handwriting Plan Verification Engine (<08:00 / 09:00):
 * Combines 3-cycle physiological breath regulation, honest metacognitive scanning of pending tasks
 * and avoidance patterns, and paper-pen handwriting photo verification (with fallback typed plan)
 * so morning initiation builds executive agency without multi-turn AI chat drift.
 */
data class MorningRitualConfig(
    val enabled: Boolean = true,
    val deadlineMinuteOfDay: Int = 8 * 60 + 30, // default 08:30 (configurable 07:30..09:30)
    val breathCyclesRequired: Int = 3,
) {
    fun normalized(): MorningRitualConfig = copy(
        deadlineMinuteOfDay = deadlineMinuteOfDay.coerceIn(7 * 60 + 30, 9 * 60 + 30),
        breathCyclesRequired = breathCyclesRequired.coerceIn(1, 5),
    )

    fun formatDeadline(): String {
        val norm = normalized().deadlineMinuteOfDay
        return "%02d:%02d".format(norm / 60, norm % 60)
    }

    companion object {
        fun encode(config: MorningRitualConfig): String {
            val n = config.normalized()
            return AnchorJson.encode(
                linkedMapOf<String, Any?>(
                    "enabled" to n.enabled,
                    "deadlineMinuteOfDay" to n.deadlineMinuteOfDay,
                    "breathCyclesRequired" to n.breathCyclesRequired,
                ),
            )
        }

        fun decode(json: String?): MorningRitualConfig {
            if (json.isNullOrBlank()) return MorningRitualConfig()
            val m = runCatching { AnchorJson.parse(json) as? Map<*, *> }.getOrNull() ?: return MorningRitualConfig()
            return MorningRitualConfig(
                enabled = (m["enabled"] as? Boolean) ?: true,
                deadlineMinuteOfDay = (m["deadlineMinuteOfDay"] as? Number)?.toInt() ?: (8 * 60 + 30),
                breathCyclesRequired = (m["breathCyclesRequired"] as? Number)?.toInt() ?: 3,
            ).normalized()
        }
    }
}

data class MorningRitualDueDecision(
    val dueNow: Boolean,
    val overdue: Boolean,
    val shouldPromptNow: Boolean,
    val headline: String,
    val subtitle: String,
)

data class MorningRitualSubmission(
    val sleepStatus: String,
    val clarityScore: Int,
    val avoidedTopic: String,
    val trapCode: String,
    val verifyMode: String, // "handwriting_photo" | "typed_plan"
    val deliverable: String,
    val first10sAction: String,
    val antiDriftRule: String = "",
    val photoQualityPassed: Boolean = false,
    val photoQualityReason: String = "",
    val photoSha256: String = "",
    val photoDuplicate: Boolean = false,
    val breathCompletedSec: Int = 0,
)

data class MorningRitualVerdict(
    val passed: Boolean,
    val reason: String,
    val anchor12: String,
    val obsidianMarkdown: String,
    val geminiLiveBrief: String,
    val rewardMin: Int,
)

object MorningMetacognitionEngine {
    const val WINDOW_START_MIN_OF_DAY = 6 * 60 + 30  // 06:30
    const val WINDOW_END_MIN_OF_DAY = 10 * 60 + 30   // 10:30
    const val PROMPT_COOLDOWN_MS = 35 * 60_000L
    const val VERIFIED_REWARD_MIN = 5

    fun evaluateDue(
        hourOfDay: Int,
        minuteOfHour: Int,
        doneToday: Boolean,
        lastPromptWallMs: Long,
        nowWallMs: Long,
        config: MorningRitualConfig = MorningRitualConfig(),
    ): MorningRitualDueDecision {
        val cfg = config.normalized()
        if (!cfg.enabled || doneToday) {
            return MorningRitualDueDecision(
                dueNow = false,
                overdue = false,
                shouldPromptNow = false,
                headline = if (doneToday) "今日晨间元认知已完成" else "晨间元认知仪式未启用",
                subtitle = "",
            )
        }
        val totalMin = hourOfDay.coerceIn(0, 23) * 60 + minuteOfHour.coerceIn(0, 59)
        if (totalMin !in WINDOW_START_MIN_OF_DAY..WINDOW_END_MIN_OF_DAY) {
            return MorningRitualDueDecision(
                dueNow = false,
                overdue = false,
                shouldPromptNow = false,
                headline = "不在晨间窗口 (06:30~10:30)",
                subtitle = "",
            )
        }
        val overdue = totalMin > cfg.deadlineMinuteOfDay
        val cooldownReady = lastPromptWallMs <= 0L || (nowWallMs - lastPromptWallMs) >= PROMPT_COOLDOWN_MS
        val deadlineStr = cfg.formatDeadline()
        val headline = if (overdue) {
            "已过 $deadlineStr 晨间截点 · 先花 3 分钟呼吸并手写定锚"
        } else {
            "晨间元认知（$deadlineStr 前）：呼吸收拢 + 纸笔写定今日第 1 步"
        }
        val subtitle = if (overdue) {
            "别补大计划，先做 3 轮呼吸把散乱注意力拉回桌前，拍一张今日手写计划即可核销 +${VERIFIED_REWARD_MIN}m。"
        } else {
            "先把昨晚残留与最想躲的事摆上桌面，用纸笔或端内写死今天唯一第 1 步（过关 +${VERIFIED_REWARD_MIN}m 余额）。"
        }
        return MorningRitualDueDecision(
            dueNow = true,
            overdue = overdue,
            shouldPromptNow = cooldownReady,
            headline = headline,
            subtitle = subtitle,
        )
    }

    fun validateSubmission(sub: MorningRitualSubmission): MorningRitualVerdict {
        val clarity = sub.clarityScore
        if (clarity !in 1..5) {
            return MorningRitualVerdict(
                passed = false,
                reason = "请先给此刻清醒度打分（1~5 分）。",
                anchor12 = "",
                obsidianMarkdown = "",
                geminiLiveBrief = "",
                rewardMin = 0,
            )
        }
        val avoided = sub.avoidedTopic.trim()
        if (avoided.length < 2) {
            return MorningRitualVerdict(
                passed = false,
                reason = "请至少写出或选出 1 件今天最容易躲避的事（不少于 2 字）。",
                anchor12 = "",
                obsidianMarkdown = "",
                geminiLiveBrief = "",
                rewardMin = 0,
            )
        }

        val deliverableClean = sub.deliverable.trim()
        val mode = sub.verifyMode.trim().lowercase()
        val verifiedModeLabel: String

        if (mode == "handwriting_photo") {
            if (sub.photoSha256.isBlank()) {
                return MorningRitualVerdict(
                    passed = false,
                    reason = "请先现拍或选取今日纸笔手写计划照片，再提交验收。",
                    anchor12 = "",
                    obsidianMarkdown = "",
                    geminiLiveBrief = "",
                    rewardMin = 0,
                )
            }
            if (sub.photoDuplicate) {
                return MorningRitualVerdict(
                    passed = false,
                    reason = "检测到重复使用同一张手写照片，请重新现拍今日纸笔计划。",
                    anchor12 = "",
                    obsidianMarkdown = "",
                    geminiLiveBrief = "",
                    rewardMin = 0,
                )
            }
            if (!sub.photoQualityPassed) {
                return MorningRitualVerdict(
                    passed = false,
                    reason = sub.photoQualityReason.ifBlank { "照片过暗/过糊或无有效笔迹，请对准纸面重新拍摄。" },
                    anchor12 = "",
                    obsidianMarkdown = "",
                    geminiLiveBrief = "",
                    rewardMin = 0,
                )
            }
            if (deliverableClean.replace(" ", "").length < 4) {
                return MorningRitualVerdict(
                    passed = false,
                    reason = "照片已验真！请再写 4~20 字提炼你纸上写的今日第 1 个实干动作（供桌面悬浮胶囊锁定）。",
                    anchor12 = "",
                    obsidianMarkdown = "",
                    geminiLiveBrief = "",
                    rewardMin = 0,
                )
            }
            verifiedModeLabel = "纸笔手写直拍验收"
        } else {
            val anchorCheck = StrictEnforcementEngine.validateConcretePlanAnchor(deliverableClean)
            if (!anchorCheck.valid) {
                return MorningRitualVerdict(
                    passed = false,
                    reason = anchorCheck.reason,
                    anchor12 = "",
                    obsidianMarkdown = "",
                    geminiLiveBrief = "",
                    rewardMin = 0,
                )
            }
            if (sub.first10sAction.trim().replace(" ", "").length < 4) {
                return MorningRitualVerdict(
                    passed = false,
                    reason = "请补全 10 秒内手就能碰到的物理起步动作（至少 4 字）。",
                    anchor12 = "",
                    obsidianMarkdown = "",
                    geminiLiveBrief = "",
                    rewardMin = 0,
                )
            }
            verifiedModeLabel = "端内结构化手写压实"
        }

        val anchor12 = EmergencyPolicyAndReports.buildShortAnchor12(deliverableClean)
        val first10s = sub.first10sAction.trim().ifBlank { "把手机侧放，按纸上第 1 行立刻做 10 分钟" }
        val trapLabel = when (sub.trapCode.trim()) {
            "morning_scroll" -> "起床顺手刷手机/资讯"
            "gemini_text_drift" -> "和 Gemini 文字空聊逃避"
            "perfection_delay" -> "想列完美大计划不敢动笔"
            "sleep_debt" -> "睡眠不足发木走神"
            else -> sub.trapCode.trim().ifBlank { "临时分心" }
        }
        val antiDrift = sub.antiDriftRule.trim().ifBlank {
            "IF 出现「$trapLabel」念头 -> THEN 放下手机先做「${first10s.take(24)}」"
        }
        val sleepClean = sub.sleepStatus.trim().ifBlank { "未填写" }

        val md = buildString {
            appendLine("## 晨间元认知锚定（$verifiedModeLabel）")
            appendLine("- 昨晚睡眠状态：$sleepClean")
            appendLine("- 清醒度评分：$clarity / 5")
            appendLine("- 深呼吸定心：${sub.breathCompletedSec.coerceAtLeast(0)}s")
            appendLine("- 今日最易躲避目标：$avoided")
            appendLine("- 预判翻车陷阱：$trapLabel")
            appendLine("- 今日第 1 实干靶心：$deliverableClean")
            appendLine("- 10 秒物理起手：$first10s")
            appendLine("- 反漂移红线：$antiDrift")
            if (sub.photoSha256.isNotBlank()) {
                appendLine("- 手写实拍指纹：`sha256:${sub.photoSha256.take(12)}`")
            }
        }.trim()

        val liveBrief = "【晨间元认知已落地·Live直接带练】清醒度${clarity}/5，今天最防躲避「${avoided}」，第1实干动作：「${deliverableClean}」，10秒起步：「${first10s}」。请只问我第1步怎么动手，别长篇聊。"

        return MorningRitualVerdict(
            passed = true,
            reason = "晨间元认知验收通过（$verifiedModeLabel）：已锁定「$anchor12」，发放 +${VERIFIED_REWARD_MIN}m。",
            anchor12 = anchor12,
            obsidianMarkdown = md,
            geminiLiveBrief = liveBrief,
            rewardMin = VERIFIED_REWARD_MIN,
        )
    }
}
