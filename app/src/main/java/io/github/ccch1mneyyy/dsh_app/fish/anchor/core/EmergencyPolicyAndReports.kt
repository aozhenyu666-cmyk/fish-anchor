package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

enum class EmergencyQuotaKind(
    val code: String,
    val label: String,
    val minutes: Int,
    val dailyCap: Int,
) {
    URGENT_10M("urgent_10m", "紧急处理 · 10 分钟", 10, 2),
    OUTING_30M("outing_30m", "外出/就医 · 30 分钟", 30, 1),
    ;

    companion object {
        fun fromCode(raw: String?): EmergencyQuotaKind =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: URGENT_10M
    }
}

data class EmergencyGrantCheck(
    val allowed: Boolean,
    val reason: String,
    val remainingForKind: Int,
)

enum class MicroReportKind(
    val code: String,
    val title: String,
    val rewardMin: Int,
    val field1Label: String,
    val field1Hint: String,
    val field2Label: String,
    val field2Hint: String,
) {
    ERRAND_STOP_LOSS(
        code = "errand_stop_loss",
        title = "办事止损契约表",
        rewardMin = 4,
        field1Label = "本次要查/要办的唯一动作（自动钉上胶囊）",
        field1Hint = "例：只核对妈妈社保缴费年限和窗口电话",
        field2Label = "硬止损边界与时间上限",
        field2Hint = "例：拿到明确答复或截图就退回桌面，不点推荐流",
    ),
    REALITY_INTEL(
        code = "reality_intel",
        title = "现实排雷情报报表",
        rewardMin = 4,
        field1Label = "已知确定事实 + 缺的那 1 个关键参数",
        field1Hint = "例：已知要补缴医保，缺具体银行代扣日",
        field2Label = "向谁核实与今日死线",
        field2Hint = "例：今天 17:00 前打社区医保窗口电话核实",
    ),
    MISTAKE_IF_THEN(
        code = "mistake_if_then",
        title = "错因与 IF-THEN 解剖表",
        rewardMin = 5,
        field1Label = "刚才卡壳/失控的前提漏洞",
        field1Hint = "例：没算清基期增长率正负号就直接代入",
        field2Label = "IF-THEN 物理反制规矩",
        field2Hint = "例：IF 看到增长率对比 THEN 先圈出正负号和单位",
    ),
    NEXT_HOUR_SLICE(
        code = "next_hour_slice",
        title = "未来 1h 微排程表",
        rewardMin = 3,
        field1Label = "接下来 15–30 分钟唯一要做的物理动作",
        field1Hint = "例：打开粉笔做资料分析第 2 组 10 题",
        field2Label = "做完后怎么交差收口",
        field2Hint = "例：交 1 条错因口诀或让 Gemini 收割下一棒",
    ),
    ;

    companion object {
        fun fromCode(raw: String?): MicroReportKind =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: ERRAND_STOP_LOSS
    }
}

data class MicroReportValidationResult(
    val passed: Boolean,
    val feedback: String,
    val pinnedAnchor12: String = "",
    val rewardMinutes: Int = 0,
    val formattedSummary: String = "",
)

/**
 * Pure JVM-testable governance for formal Emergency Relaxation Policy (紧急放松条例)
 * and 4 structured multi-slot micro-reports used to earn 3-5m passes.
 */
object EmergencyPolicyAndReports {

    fun checkEmergencyGrant(
        kind: EmergencyQuotaKind,
        urgentUsedToday: Int,
        outingUsedToday: Int,
        pendingReceiptLabel: String,
        rawReason: String,
    ): EmergencyGrantCheck {
        val used = when (kind) {
            EmergencyQuotaKind.URGENT_10M -> urgentUsedToday.coerceAtLeast(0)
            EmergencyQuotaKind.OUTING_30M -> outingUsedToday.coerceAtLeast(0)
        }
        val remaining = (kind.dailyCap - used).coerceAtLeast(0)
        if (pendingReceiptLabel.trim().isNotEmpty()) {
            return EmergencyGrantCheck(
                allowed = false,
                reason = "上一笔紧急放行「$pendingReceiptLabel」尚未提交结果回执：先用 1 句话交清办成结果，才能再申请紧急额度。",
                remainingForKind = remaining,
            )
        }
        if (remaining <= 0) {
            return EmergencyGrantCheck(
                allowed = false,
                reason = "今日「${kind.label}」配额已用尽（$used/${kind.dailyCap}），请通过刷 5–10 题或 Gemini 裁决解决。",
                remainingForKind = 0,
            )
        }
        val cleanReason = rawReason.trim()
        val reasonCheck = AntiFluffValidator.validate(
            rawInput = cleanReason,
            minChars = 6,
            requireConcreteFact = false,
        )
        if (!reasonCheck.passed) {
            return EmergencyGrantCheck(
                allowed = false,
                reason = "紧急事由过短或太敷衍：${reasonCheck.reason}",
                remainingForKind = remaining,
            )
        }
        return EmergencyGrantCheck(
            allowed = true,
            reason = "紧急条例核准：放行 ${kind.minutes}m（到期必交结果回执）",
            remainingForKind = remaining - 1,
        )
    }

    fun validateReceiptSubmission(rawReceipt: String): AntiFluffResult =
        AntiFluffValidator.validate(
            rawInput = rawReceipt,
            minChars = 6,
            requireConcreteFact = false,
        )

    fun validateStructuredReport(
        kind: MicroReportKind,
        slot1Raw: String,
        slot2Raw: String,
    ): MicroReportValidationResult {
        val s1 = slot1Raw.trim()
        val s2 = slot2Raw.trim()
        if (s1.length < 4 || s2.length < 4) {
            return MicroReportValidationResult(
                passed = false,
                feedback = "两栏都必须填写真实内容（每栏至少 4 个有效字符），禁止单字凑数。",
            )
        }
        val combined = "$s1；因为$s2"
        val check = AntiFluffValidator.validate(
            rawInput = combined,
            minChars = 12,
            requireConcreteFact = false,
        )
        if (!check.passed) {
            return MicroReportValidationResult(
                passed = false,
                feedback = check.reason,
            )
        }
        val anchor = buildShortAnchor12(s1)
        val summary = "【${kind.title}】$s1 ｜ 边界：$s2"
        return MicroReportValidationResult(
            passed = true,
            feedback = "通过高密度结构化核验：奖励 +${kind.rewardMin}m，已锁定胶囊焦点「$anchor」",
            pinnedAnchor12 = anchor,
            rewardMinutes = kind.rewardMin,
            formattedSummary = summary,
        )
    }

    fun buildShortAnchor12(raw: String): String {
        val clean = raw.trim()
            .replace(Regex("^(只|先|去|立即|马上)"), "")
            .replace(Regex("[\\s，。！？、：；]+"), "")
        return if (clean.length <= 12) clean.ifBlank { "聚焦当前动作" } else clean.take(12)
    }
}
