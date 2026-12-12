package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Layer 5 Pure-JVM Engine: Anti-AI-Escape Valve.
 * Breaks the `aiMin=202m vs studyMin=6m` failure mode where entertainment blocking redirects
 * the user into endless unproductive meta-chat with Gemini/AI without producing tangible output.
 */
data class AiValveDecision(
    val shouldTrigger: Boolean,
    val streakMin: Int,
    val reason: String,
    val freeExtensionAvailable: Boolean,
)

data class AiLandingCompressionResult(
    val accepted: Boolean,
    val mode: String, // "if_then_rule" | "action_slice_10m"
    val normalizedOutput: String,
    val reason: String,
)

object AiDriftValveEngine {
    const val AI_CONTINUOUS_VALVE_THRESHOLD_SEC = 20 * 60
    const val VALVE_COOLDOWN_AFTER_RESOLVE_MS = 5 * 60_000L
    const val MAX_FREE_EXTENSIONS_PER_DAY = 1

    fun evaluate(
        aiUnverifiedStreakSec: Int,
        enabled: Boolean,
        inBreakPass: Boolean,
        inBedtimeOrMidday: Boolean,
        inL0Recovery: Boolean,
        lastResolvedWallMs: Long,
        nowWallMs: Long,
        extensionsUsedToday: Int,
        rescueGraceActive: Boolean = false,
    ): AiValveDecision {
        if (!enabled || inBreakPass || inBedtimeOrMidday || inL0Recovery || rescueGraceActive) {
            return AiValveDecision(false, aiUnverifiedStreakSec / 60, "", extensionsUsedToday < MAX_FREE_EXTENSIONS_PER_DAY)
        }
        if (lastResolvedWallMs > 0L && (nowWallMs - lastResolvedWallMs) in 0L until VALVE_COOLDOWN_AFTER_RESOLVE_MS) {
            return AiValveDecision(false, aiUnverifiedStreakSec / 60, "", extensionsUsedToday < MAX_FREE_EXTENSIONS_PER_DAY)
        }
        if (aiUnverifiedStreakSec < AI_CONTINUOUS_VALVE_THRESHOLD_SEC) {
            return AiValveDecision(false, aiUnverifiedStreakSec / 60, "", extensionsUsedToday < MAX_FREE_EXTENSIONS_PER_DAY)
        }
        val min = aiUnverifiedStreakSec / 60
        return AiValveDecision(
            shouldTrigger = true,
            streakMin = min,
            reason = "已连续在 AI/Gemini 停留 ${min}m 且零真产出核销：请花 30 秒压出 1 条 IF-THEN 规则或切回 10m 实操切片。",
            freeExtensionAvailable = extensionsUsedToday < MAX_FREE_EXTENSIONS_PER_DAY,
        )
    }

    fun validateLandingCompression(rawInput: String): AiLandingCompressionResult {
        val clean = rawInput.trim()
        if (clean.isEmpty()) {
            return AiLandingCompressionResult(false, "", "", "禁止交空卡：写明 1 条「如果…就…」规律或「翻开第几页做几题」10m 动作。")
        }
        val looksLikeIfThen = clean.contains("->") ||
            clean.contains("→") ||
            (clean.contains("如果") && (clean.contains("就") || clean.contains("先"))) ||
            (clean.startsWith("IF", ignoreCase = true) && clean.contains("THEN", ignoreCase = true))

        if (looksLikeIfThen) {
            val anti = AntiFluffValidator.validate(
                rawInput = clean,
                minChars = 12,
                requireConcreteFact = false,
            )
            if (!anti.passed) {
                return AiLandingCompressionResult(false, "if_then_rule", "", anti.reason)
            }
            return AiLandingCompressionResult(
                accepted = true,
                mode = "if_then_rule",
                normalizedOutput = clean.take(120),
                reason = "AI 共脑已压缩为可调用 IF-THEN 资产并排入 FSRS！建议随即跑 1 块 10m 实操。",
            )
        }

        val anchorCheck = StrictEnforcementEngine.validateConcretePlanAnchor(clean)
        if (!anchorCheck.valid) {
            return AiLandingCompressionResult(
                false,
                "action_slice_10m",
                "",
                "未检测到 IF-THEN 结构，且动作不够具体：${anchorCheck.reason}",
            )
        }
        return AiLandingCompressionResult(
            accepted = true,
            mode = "action_slice_10m",
            normalizedOutput = anchorCheck.normalizedAnchor,
            reason = "已锁定具体 10m 实操切片「${anchorCheck.normalizedAnchor}」，AI 计时已清零！",
        )
    }
}
