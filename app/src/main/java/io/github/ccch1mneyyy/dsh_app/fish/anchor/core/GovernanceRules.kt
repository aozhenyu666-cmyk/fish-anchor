package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

enum class EnergyMode(val code: String, val label: String, val hint: String) {
    NORMAL_SPRINT("normal", "正常冲刺", "催命哨默认 20m · 按规则检测投入与错因"),
    LOW_BATTERY("low", "残血保底", "催命哨缩至 15m · 只保不断档，严禁开大计划"),
    ERRAND_WORKDAY("workday", "杂务/上班", "工作日白班免计微信浏览器 · 只审下班微块"),
    ;

    companion object {
        fun fromCode(code: String?): EnergyMode =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: NORMAL_SPRINT
    }
}

data class GovernanceRuleEntry(
    val key: String,
    val valueStr: String,
    val minBound: Int?,
    val maxBound: Int?,
    val description: String,
    val updatedBy: String = "system",
    val updateReason: String = "初始条例",
    val updatedAt: Long = 0L,
)

data class RuleAuditRow(
    val id: Long,
    val ruleKey: String,
    val oldValue: String,
    val newValue: String,
    val actor: String,
    val reason: String,
    val createdAt: Long,
)

data class RuleValidationResult(
    val allowed: Boolean,
    val normalizedValue: String = "",
    val message: String = "",
)

/**
 * Pure JVM-testable flexible governance rule registry (`RULE_01` - `RULE_07`):
 * - Allows high-authority AI agent to tune numeric thresholds AND add/update any `custom_*` rules.
 * - Enforces constitutional safety bounds so AI can never exceed 45m max break or touch protected apps.
 */
object GovernanceRules {
    const val KEY_FIRST_BREAK_STUDY_MIN = "first_break_min_study_min"
    const val KEY_SUBSEQUENT_BREAK_STUDY_MIN = "subsequent_break_min_study_min"
    const val KEY_DEFAULT_BREAK_MIN = "default_break_min"
    const val KEY_MAX_BREAK_MIN = "max_break_min"
    const val KEY_DAILY_BREAK_CAP = "daily_break_cap"
    const val KEY_GREY_WARN_MIN = "grey_zone_warn_min"
    const val KEY_GREY_REDLINE_MIN = "grey_zone_redline_min"
    const val KEY_GREY_LEAK_SNIPER_MIN = "grey_leak_sniper_min"
    const val KEY_WORKDAY_EXEMPT_START = "workday_exempt_start_hour"
    const val KEY_WORKDAY_EXEMPT_END = "workday_exempt_end_hour"
    const val KEY_MICRO_DEFAULT_MIN = "micro_block_default_min"
    const val KEY_QUIZ_TARGET_COUNT = "quiz_gate_target_count"
    const val KEY_QUIZ_COOLDOWN_SEC = "quiz_gate_cooldown_sec"
    const val KEY_DAILY_STUDY_TARGET_MIN = "daily_study_target_min"
    const val KEY_PROACTIVE_ENABLED = "proactive_popup_enabled"
    const val KEY_PROACTIVE_MIN_GAP_MIN = "proactive_min_gap_min"
    const val KEY_PROACTIVE_MAX_GAP_MIN = "proactive_max_gap_min"
    const val KEY_PROACTIVE_START_HOUR = "proactive_active_start_hour"
    const val KEY_PROACTIVE_END_HOUR = "proactive_active_end_hour"
    const val KEY_CUSTOM_NOTES = "custom_notes"

    val DEFAULT_RULES: List<GovernanceRuleEntry> = listOf(
        GovernanceRuleEntry(
            key = KEY_FIRST_BREAK_STUDY_MIN,
            valueStr = "20",
            minBound = 0,
            maxBound = 90,
            description = "RULE_01 每日首轮放风最低正事+AI净投入（分钟）",
        ),
        GovernanceRuleEntry(
            key = KEY_SUBSEQUENT_BREAK_STUDY_MIN,
            valueStr = "25",
            minBound = 0,
            maxBound = 120,
            description = "RULE_01 再次放风需新增的正事净投入（分钟）",
        ),
        GovernanceRuleEntry(
            key = KEY_DEFAULT_BREAK_MIN,
            valueStr = "15",
            minBound = 5,
            maxBound = 45,
            description = "默认单次放风/题库解锁时长（分钟）",
        ),
        GovernanceRuleEntry(
            key = KEY_MAX_BREAK_MIN,
            valueStr = "20",
            minBound = 5,
            maxBound = 45,
            description = "RULE_07 AI 单次放风批准硬上限（宪法极值 45m）",
        ),
        GovernanceRuleEntry(
            key = KEY_DAILY_BREAK_CAP,
            valueStr = "3",
            minBound = 1,
            maxBound = 12,
            description = "每日最多 AI 放风审批次数",
        ),
        GovernanceRuleEntry(
            key = KEY_GREY_WARN_MIN,
            valueStr = "45",
            minBound = 10,
            maxBound = 240,
            description = "RULE_02 微信+浏览器灰区黄灯质询阈值（分钟）",
        ),
        GovernanceRuleEntry(
            key = KEY_GREY_REDLINE_MIN,
            valueStr = "60",
            minBound = 15,
            maxBound = 300,
            description = "RULE_02 灰区每日红线，超时扣减后续放风上限（分钟）",
        ),
        GovernanceRuleEntry(
            key = KEY_WORKDAY_EXEMPT_START,
            valueStr = "9",
            minBound = 0,
            maxBound = 23,
            description = "RULE_03 杂务/上班档豁免微信浏览器办公开始小时 (0-23)",
        ),
        GovernanceRuleEntry(
            key = KEY_WORKDAY_EXEMPT_END,
            valueStr = "18",
            minBound = 0,
            maxBound = 23,
            description = "RULE_03 杂务/上班档豁免微信浏览器办公结束小时 (0-23)",
        ),
        GovernanceRuleEntry(
            key = KEY_MICRO_DEFAULT_MIN,
            valueStr = "20",
            minBound = 5,
            maxBound = 45,
            description = "默认催命哨微块时长（分钟）",
        ),
        GovernanceRuleEntry(
            key = KEY_QUIZ_TARGET_COUNT,
            valueStr = "10",
            minBound = 5,
            maxBound = 20,
            description = "RULE_07 无审批手动题库解锁需连对题数",
        ),
        GovernanceRuleEntry(
            key = KEY_QUIZ_COOLDOWN_SEC,
            valueStr = "3",
            minBound = 2,
            maxBound = 10,
            description = "RULE_07 题库防盲点每题冷却秒数",
        ),
        GovernanceRuleEntry(
            key = KEY_DAILY_STUDY_TARGET_MIN,
            valueStr = "390",
            minBound = 60,
            maxBound = 720,
            description = "每日宽松学习+AI共脑参考总目标（默认390m≈6.5h）",
        ),
        GovernanceRuleEntry(
            key = KEY_PROACTIVE_ENABLED,
            valueStr = "1",
            minBound = 0,
            maxBound = 1,
            description = "随机主动强制思维弹窗总开关（1开 / 0关）",
        ),
        GovernanceRuleEntry(
            key = KEY_PROACTIVE_MIN_GAP_MIN,
            valueStr = "45",
            minBound = 15,
            maxBound = 180,
            description = "随机主动弹窗最短间隔（分钟）",
        ),
        GovernanceRuleEntry(
            key = KEY_PROACTIVE_MAX_GAP_MIN,
            valueStr = "85",
            minBound = 20,
            maxBound = 240,
            description = "随机主动弹窗最长间隔（分钟）",
        ),
        GovernanceRuleEntry(
            key = KEY_PROACTIVE_START_HOUR,
            valueStr = "8",
            minBound = 5,
            maxBound = 12,
            description = "主动弹窗开始小时 (0-23)",
        ),
        GovernanceRuleEntry(
            key = KEY_PROACTIVE_END_HOUR,
            valueStr = "22",
            minBound = 18,
            maxBound = 23,
            description = "主动弹窗截止小时 (0-23)",
        ),
        GovernanceRuleEntry(
            key = KEY_GREY_LEAK_SNIPER_MIN,
            valueStr = "25",
            minBound = 15,
            maxBound = 60,
            description = "近35分钟内非白班灰区连续漏电狙击阈值（分钟）",
        ),
        GovernanceRuleEntry(
            key = KEY_CUSTOM_NOTES,
            valueStr = "RULE_05 骑行买菜挂20m Live哨防飘走；RULE_06 保底题未清禁造轮子折腾工具逃避。",
            minBound = null,
            maxBound = null,
            description = "AI 可补充修订的行为准则备注（支持新增 custom_* 条款）",
        ),
    )

    private val NUMERIC_BOUNDS: Map<String, Pair<Int, Int>> = DEFAULT_RULES
        .filter { it.minBound != null && it.maxBound != null }
        .associate { it.key to (it.minBound!! to it.maxBound!!) }

    fun resolveInt(rules: Map<String, GovernanceRuleEntry>, key: String, fallback: Int): Int =
        rules[key]?.valueStr?.trim()?.toIntOrNull() ?: fallback

    fun validateRuleUpdate(keyRaw: String, newValueRaw: String): RuleValidationResult {
        val key = keyRaw.trim()
        val valClean = newValueRaw.trim()
        if (key.isEmpty()) return RuleValidationResult(false, message = "规则键名不能为空")
        if (key.startsWith("constitutional_", ignoreCase = true) ||
            key.contains("protected_app", ignoreCase = true) ||
            key.contains("whitelist_immutable", ignoreCase = true)
        ) {
            return RuleValidationResult(false, message = "宪法级永久免冻名单受底层硬编码保护，禁止修改")
        }
        val bounds = NUMERIC_BOUNDS[key]
        if (bounds != null) {
            val parsed = valClean.toIntOrNull()
                ?: return RuleValidationResult(false, message = "规则 $key 必须为整数 (${bounds.first}..${bounds.second})")
            if (parsed !in bounds.first..bounds.second) {
                return RuleValidationResult(
                    false,
                    message = "规则 $key 超出宪法安全护栏 [${bounds.first}..${bounds.second}]（请求值=$parsed）",
                )
            }
            return RuleValidationResult(true, normalizedValue = parsed.toString(), message = "ok")
        }
        // Any custom_* or text rule (including custom_notes) is flexibly accepted up to 400 chars
        if (valClean.isEmpty()) return RuleValidationResult(false, message = "规则内容不能为空")
        if (key == KEY_CUSTOM_NOTES || key.startsWith("custom_") || key.startsWith("rule_")) {
            return RuleValidationResult(true, normalizedValue = valClean.take(400), message = "ok")
        }
        return RuleValidationResult(false, message = "未知规则键 $key（若需新增灵活条款请以 custom_ 开头）")
    }
}
