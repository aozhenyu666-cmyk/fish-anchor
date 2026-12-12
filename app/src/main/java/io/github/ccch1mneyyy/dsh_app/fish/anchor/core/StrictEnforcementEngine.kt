package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

data class VerifyFailureVerdict(
    val consecutiveFails: Int,
    val vibratePatternMs: LongArray,
    val toneLevel: Int, // 1=soft alert, 2=double warn, 3=triple alarm
    val requirePhotoOrGemini: Boolean,
    val bankPenaltyMin: Int,
    val allowHonestStop: Boolean,
    val bannerMessage: String,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VerifyFailureVerdict) return false
        return consecutiveFails == other.consecutiveFails &&
            vibratePatternMs.contentEquals(other.vibratePatternMs) &&
            toneLevel == other.toneLevel &&
            requirePhotoOrGemini == other.requirePhotoOrGemini &&
            bankPenaltyMin == other.bankPenaltyMin &&
            allowHonestStop == other.allowHonestStop &&
            bannerMessage == other.bannerMessage
    }

    override fun hashCode(): Int {
        var result = consecutiveFails
        result = 31 * result + vibratePatternMs.contentHashCode()
        result = 31 * result + toneLevel
        result = 31 * result + requirePhotoOrGemini.hashCode()
        result = 31 * result + bankPenaltyMin
        result = 31 * result + allowHonestStop.hashCode()
        result = 31 * result + bannerMessage.hashCode()
        return result
    }
}

data class PlanAnchorValidationResult(
    val valid: Boolean,
    val normalizedAnchor: String,
    val reason: String,
)

/**
 * Pure JVM-testable V22.2 Strict Enforcement Engine:
 * - Escalates verification failures with deterministic haptic + tone levels + photo/Gemini lock + penalty.
 * - Rejects vague placeholder plan anchors when attempting to clear mandatory Sanctuary takeover.
 * - Quantizes popup stall duration into discrete tiers (0..3) to prevent 1.5s UI full-DOM jitter.
 */
object StrictEnforcementEngine {
    const val MAX_HONEST_STOPS_PER_DAY = 2

    private val PLACEHOLDER_ANCHORS = setOf(
        "",
        "此刻焦点",
        "12字以内动作",
        "定好今日第1个12字动作",
        "时之轮启动专注",
        "先翻开手头第1页做10分钟",
        "先翻开手头第 1 页做 10 分钟",
        "10m最小起手",
        "10m 最小起手",
        "当前10m推进",
        "当前 10m 推进",
        "此刻专心攻克眼下1小步",
        "此刻专心攻克眼下 1 小步",
        "专注切片",
        "推进主线",
        "学习",
        "刷题",
        "复习",
        "工作",
        "看看书",
        "努力",
        "看书",
        "做题",
    )

    private val CONCRETE_ANCHOR_RE = Regex(
        "(?:[0-9]|第[一二三四五六七八九十百]|P[0-9]+|资料|言语|判断|数量|申论|常识|简历|面试|投递|代码|算法|错题|笔记|草稿|医院|社保|缴费|医保|真题|模考|视频|复盘|热身|推演|背诵|整理|梳理|对账|P\\d)",
        RegexOption.IGNORE_CASE,
    )

    fun evaluateVerifyFailure(
        consecutiveFails: Int,
        strictMode: Boolean,
    ): VerifyFailureVerdict {
        val fails = consecutiveFails.coerceAtLeast(1)
        return when {
            fails == 1 -> VerifyFailureVerdict(
                consecutiveFails = 1,
                vibratePatternMs = longArrayOf(0L, 120L, 80L, 120L),
                toneLevel = 1,
                requirePhotoOrGemini = false,
                bankPenaltyMin = 0,
                allowHonestStop = false,
                bannerMessage = "第 1 次验收驳回：请补全具体页码、题号、公式或直接页内直拍（连续失败将锁纯文字通道）。",
            )
            fails == 2 -> VerifyFailureVerdict(
                consecutiveFails = 2,
                vibratePatternMs = longArrayOf(0L, 240L, 90L, 240L, 90L, 240L),
                toneLevel = 2,
                requirePhotoOrGemini = true,
                bankPenaltyMin = 0,
                allowHonestStop = true,
                bannerMessage = if (strictMode) {
                    "连续 2 次验收未过（声震升级）：纯文字已锁定！请页内直拍草稿纸或核销 @BrainOS 严审回执（实在没学请点「诚实止损归档」）。"
                } else {
                    "连续 2 次未通过：建议直接页内拍草稿图或点「诚实止损归档」降阶重开。"
                },
            )
            else -> VerifyFailureVerdict(
                consecutiveFails = fails,
                vibratePatternMs = longArrayOf(0L, 360L, 100L, 360L, 100L, 360L),
                toneLevel = 3,
                requirePhotoOrGemini = true,
                bankPenaltyMin = if (strictMode) 3 else 1,
                allowHonestStop = true,
                bannerMessage = "连续 $fails 次糊弄驳回（强警报 · 扣 ${if (strictMode) 3 else 1}m 存款）：禁止继续纯字冲关，请提交真图 / Gemini 回执或诚实止损重开 10m！",
            )
        }
    }

    fun validateConcretePlanAnchor(
        rawAnchor: String,
        openSliceTitles: List<String> = emptyList(),
    ): PlanAnchorValidationResult {
        val concreteSliceFallback = openSliceTitles
            .map { it.trim() }
            .firstOrNull { s ->
                val sc = s.replace(" ", "")
                s.isNotBlank() && s !in PLACEHOLDER_ANCHORS && sc !in PLACEHOLDER_ANCHORS &&
                    sc.length >= 4 && CONCRETE_ANCHOR_RE.containsMatchIn(s)
            }
        val rawClean = rawAnchor.trim()
        val rawCompact = rawClean.replace(" ", "")
        val rawIsPlaceholder = rawClean in PLACEHOLDER_ANCHORS || rawCompact in PLACEHOLDER_ANCHORS
        val candidate = if (rawIsPlaceholder && !concreteSliceFallback.isNullOrBlank()) {
            concreteSliceFallback
        } else {
            rawClean.ifBlank { openSliceTitles.firstOrNull { it.isNotBlank() }.orEmpty().trim() }
        }
        val compact = candidate.replace(" ", "")
        if (candidate in PLACEHOLDER_ANCHORS || compact in PLACEHOLDER_ANCHORS) {
            return PlanAnchorValidationResult(
                valid = false,
                normalizedAnchor = "",
                reason = "当前焦点仍是占位空话（$candidate）：请先点击 1 块具体积木、手写具体页码/动作，或先做 1 题思维热身！",
            )
        }
        val cleanLen = compact.length
        val hasConcrete = CONCRETE_ANCHOR_RE.containsMatchIn(candidate) || !concreteSliceFallback.isNullOrBlank()
        if (cleanLen < 4 || !hasConcrete) {
            return PlanAnchorValidationResult(
                valid = false,
                normalizedAnchor = candidate,
                reason = "计划不明确被拦截（「${candidate.take(12)}」缺具体对象/数字/页码）：请至少写清干哪页、哪科或哪个具体动作。",
            )
        }
        return PlanAnchorValidationResult(
            valid = true,
            normalizedAnchor = candidate.take(24),
            reason = "具体动作已锚定：${candidate.take(16)}",
        )
    }

    fun evaluateStallTier(
        stallSec: Int,
        mandatoryOrStrict: Boolean,
    ): Int {
        val sec = stallSec.coerceAtLeast(0)
        return when {
            sec >= 120 && mandatoryOrStrict -> 3
            sec >= 60 -> 2
            sec >= 30 -> 1
            else -> 0
        }
    }

    fun validateSliceProofSpec(
        rawSpec: String,
        titleAnchor: String = "",
    ): PlanAnchorValidationResult {
        val spec = rawSpec.trim()
        val compact = spec.replace(" ", "")
        if (compact.length < 6 || spec in PLACEHOLDER_ANCHORS || compact in PLACEHOLDER_ANCHORS) {
            return PlanAnchorValidationResult(
                valid = false,
                normalizedAnchor = "",
                reason = "切片验收标准（proofSpec）过空：起手须先写明「完槽交什么可检查实物」（如：拍P14前5题草稿图/错因写进3句），至少 6 字。",
            )
        }
        val combined = "$titleAnchor $spec"
        val hasConcrete = CONCRETE_ANCHOR_RE.containsMatchIn(combined) ||
            spec.contains("图") || spec.contains("草稿") || spec.contains("题") ||
            spec.contains("行") || spec.contains("字") || spec.contains("页") || spec.contains("电话")
        if (!hasConcrete) {
            return PlanAnchorValidationResult(
                valid = false,
                normalizedAnchor = spec,
                reason = "验收标准缺硬交付物：请写清「页码/题数/草稿图/通话结论」之一，避免到期糊弄。",
            )
        }
        return PlanAnchorValidationResult(
            valid = true,
            normalizedAnchor = spec.take(36),
            reason = "验收靶子已锁定：${spec.take(24)}",
        )
    }
}
