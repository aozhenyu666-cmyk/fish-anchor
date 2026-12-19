package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * V26.13.0 Tiered Anti-Frustration Hard Verification Engine (Pure JVM).
 * - Reject 1: Gentle single-missing-element diagnosis + copyable fill-in sentence template.
 * - Reject >= 2 consecutive: Unlocks structured 3-checkbox + 1 short voice/photo fallback
 *   so users with fragmented attention NEVER get trapped in a 30-attempt rejection loop.
 */
data class TieredVerdictGuidance(
    val consecutiveRejects: Int,
    val missingElementLabel: String,
    val gentleMessage: String,
    val copyableTemplate: String,
    val fallbackUnlocked: Boolean,
    val fallbackChecklist: List<String>,
)

object TieredVerificationEngine {
    val DEFAULT_CHECKLIST = listOf(
        "已定位具体材料 / 页码 / 岗位",
        "已完成或正在执行核心物理动作",
        "已定好 1 条防打断措施（静音/离手）",
    )

    fun evaluateRejection(
        consecutiveRejects: Int,
        rawText: String,
        rawReason: String = "",
    ): TieredVerdictGuidance {
        val count = consecutiveRejects.coerceAtLeast(1)
        val clean = rawText.trim()
        val hasNumberOrPage = Regex("\\d+|第[一二三四五六七八九十]+|P\\d+|页|题|份|篇|集", RegexOption.IGNORE_CASE).containsMatchIn(clean)
        val hasAction = Regex("做|写|订正|投递|背|看|改|刷|复盘|整理|列|读|练").containsMatchIn(clean)
        val hasGuard = Regex("静音|飞行|扣下|放远|锁|防|打断|关掉|专注|闹钟|红笔").containsMatchIn(clean)

        val missingLabel = when {
            !hasNumberOrPage -> "具体页码 / 题量 / 岗位"
            !hasAction -> "具体物理动作（如：用红笔订正）"
            !hasGuard -> "1 条防打断措施"
            else -> "把时间窗口和动作分开写清"
        }

        val template = when {
            !hasNumberOrPage -> "接下来20分钟做资料分析P14前5题并红笔订正；防打断：手机静音扣放桌角。"
            !hasAction -> "接下来20分钟完成${clean.take(10)}，具体用红笔标出错因；防打断：开启20m专注锁。"
            !hasGuard -> "${clean.take(26)}；防打断：通知静音，手机屏幕朝下放远。"
            else -> "【接下来20m】做前5题并用红笔订正；【今晚】复盘错因；【防打断】手机静音扣放。"
        }

        val fallback = count >= 2
        val gentle = if (fallback) {
            "已经卡了 $count 次，不用反复改字了。你可以直接点下方「阶梯快通」，勾选 3 项并补 1 句口述或拍图即可过关。"
        } else {
            val hint = rawReason.takeIf { it.isNotBlank() && it.length <= 42 }
                ?.replace("过于敷衍", "还缺一点细节")
                ?.replace("不准", "建议先不要")
                ?.replace("禁止", "暂时不用")
            buildString {
                append("差这 1 项：")
                append(missingLabel)
                if (!hint.isNullOrBlank()) {
                    append("（")
                    append(hint)
                    append("）")
                }
                append("。点下方按钮可直接套用示例句微调。")
            }
        }

        return TieredVerdictGuidance(
            consecutiveRejects = count,
            missingElementLabel = missingLabel,
            gentleMessage = gentle,
            copyableTemplate = template,
            fallbackUnlocked = fallback,
            fallbackChecklist = DEFAULT_CHECKLIST,
        )
    }

    fun canPassViaTieredFallback(
        fallbackUnlocked: Boolean,
        checkedCount: Int,
        hasShortNoteOrPhoto: Boolean,
    ): Boolean = fallbackUnlocked && checkedCount >= 2 && hasShortNoteOrPhoto
}
