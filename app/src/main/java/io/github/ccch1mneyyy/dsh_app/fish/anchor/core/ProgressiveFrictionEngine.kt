package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * V18.0.0 渐进多击与多波次反冲动阻尼引擎 (Progressive Anti-Impulse Friction Engine) —— 纯 JVM。
 *
 * 参考 GitHub 开源防沉迷架构：
 * - `ScreenZen` / `Friction Launcher`：逐次延长的生理呼吸停顿 + 多步意图确认点击；
 * - `DetoxDroid` / `Mindful`：15 分钟短窗累计频次递增惩罚、强制意图输入与高次冲动自动升级至正向圣殿；
 * - 放行中途（`midSessionRecheckSec`）二次轻量波次弹窗回查，斩断“点开 1 次无限连刷”。
 */
data class FrictionGateSpec(
    val attemptNumber: Int,
    val pauseSeconds: Int,
    val requiredTaps: Int,
    val escalateToSanctuary: Boolean,
    val requireReasonInput: Boolean,
    val midSessionRecheckSec: Int,
    val stepPrompts: List<String>,
    val headline: String,
    val subline: String,
)

object ProgressiveFrictionEngine {

    private val DEFAULT_STEP_PROMPTS = listOf(
        "第 1 步：停顿确认这次不是顺手惯性点开",
        "第 2 步：核对今日已完成槽数是否允许此刻分心",
        "第 3 步：明确退出时间边界，办完事立刻回圣殿",
        "第 4 步：确认只打开 3 分钟处理单一目标，绝不连刷",
        "第 5 步：注意多击阻尼已启用，中途会发起第 2 波回查",
        "第 6 步：再确认一次此刻真正需要推进的 12 字焦点",
        "第 7 步：高频点开已被记入账本，确定不回时之轮吗",
        "第 8 步：最后防线确认，放行后务必守住退出底线",
        "第 9 步：若实属消遣，建议直接放弃并用 10m 起手替代",
        "第 10 步：最终确认后仅给予超短时临时通行",
    )

    fun evaluateAppAttempt(
        pkg: String,
        appLabel: String,
        recentAttemptTimestamps: List<Long>,
        nowMs: Long,
        baseTapCount: Int = 4,
        windowMs: Long = 15 * 60_000L,
        isBlacklist: Boolean = false,
    ): Pair<FrictionGateSpec, List<Long>> {
        val cleanBase = baseTapCount.coerceIn(3, 8)
        val cutoff = nowMs - windowMs.coerceAtLeast(60_000L)
        val updated = (recentAttemptTimestamps.filter { it in cutoff..nowMs } + nowMs).takeLast(12)
        val attempt = updated.size

        val pauseSec: Int
        val taps: Int
        val escalate: Boolean
        val needReason: Boolean
        val recheckSec: Int

        when {
            (isBlacklist && attempt >= 2) || attempt >= 4 -> {
                pauseSec = 15
                taps = 10
                escalate = true
                needReason = true
                recheckSec = 30
            }
            attempt == 3 -> {
                pauseSec = 12
                taps = (cleanBase + 5).coerceIn(8, 12)
                escalate = false
                needReason = true
                recheckSec = 30
            }
            attempt == 2 -> {
                pauseSec = 8
                taps = (cleanBase + 2).coerceIn(5, 10)
                escalate = false
                needReason = true
                recheckSec = 45
            }
            else -> {
                pauseSec = 5
                taps = cleanBase
                escalate = false
                needReason = false
                recheckSec = 60
            }
        }

        val prompts = (0 until taps).map { idx ->
            DEFAULT_STEP_PROMPTS.getOrElse(idx) { "第 ${idx + 1} 步：清醒确认本次使用「$appLabel」的目的与边界" }
        }
        val cleanLabel = appLabel.ifBlank { pkg.substringAfterLast('.').ifBlank { "目标应用" } }
        val headline = if (escalate) {
            "连续第 $attempt 次冲动触发 · 收回时之轮圣殿"
        } else {
            "打开「$cleanLabel」需完成 $taps 步渐进阻尼确认（15m内第 $attempt 次）"
        }
        val subline = if (escalate) {
            "短窗内多次反复点开，已关闭原地临时放行口，必须回到正向入口完成 10m 起手或降阶。"
        } else {
            "先静待 ${pauseSec}s 呼吸缓冲，再逐次点击 ${taps} 下意图确认；中途 ${recheckSec}s 将触发第 2 波核查。"
        }

        return FrictionGateSpec(
            attemptNumber = attempt,
            pauseSeconds = pauseSec,
            requiredTaps = taps,
            escalateToSanctuary = escalate,
            requireReasonInput = needReason,
            midSessionRecheckSec = recheckSec,
            stepPrompts = prompts,
            headline = headline,
            subline = subline,
        ) to updated
    }

    fun evaluateDismissResistance(
        actionKind: String,
        baseTaps: Int = 5,
    ): FrictionGateSpec {
        val taps = baseTaps.coerceIn(3, 8)
        val targetName = when (actionKind.trim()) {
            "pause_trial" -> "暂停柔和试做圣殿 15 分钟"
            "disable_desktop_reclaim" -> "暂停专注期桌面自动收拢"
            "disable_strict_live" -> "暂停 Gemini Live 全局守门"
            else -> "弱化当前防线阻尼"
        }
        val prompts = (0 until taps).map { idx ->
            when (idx) {
                0 -> "第 1 步：确认不是因为一时烦躁或逃避当前 10m 切片"
                1 -> "第 2 步：若只卡在启动难，更推荐用「降 1 阶」而非关闭防线"
                taps - 1 -> "第 $taps 步：最终确认 $targetName（建议设好回正闹钟）"
                else -> "第 ${idx + 1} 步：继续连续确认后才会生效"
            }
        }
        return FrictionGateSpec(
            attemptNumber = 1,
            pauseSeconds = 4,
            requiredTaps = taps,
            escalateToSanctuary = false,
            requireReasonInput = false,
            midSessionRecheckSec = 0,
            stepPrompts = prompts,
            headline = "防冲动高阻尼确认 · $targetName",
            subline = "完成 4s 停顿并连续按步骤确认 $taps 次，防止单手误触顺手逃避。",
        )
    }

    fun encodeAttemptMap(map: Map<String, List<Long>>): String {
        if (map.isEmpty()) return "{}"
        val cleaned = map.entries
            .filter { it.key.isNotBlank() && it.value.isNotEmpty() }
            .associate { it.key to it.value.takeLast(12) }
        return AnchorJson.encode(cleaned)
    }

    fun decodeAttemptMap(json: String?): Map<String, List<Long>> {
        if (json.isNullOrBlank()) return emptyMap()
        val parsed = runCatching { AnchorJson.parse(json) as? Map<*, *> }.getOrNull() ?: return emptyMap()
        val out = LinkedHashMap<String, List<Long>>()
        for ((k, v) in parsed) {
            val pkg = k?.toString()?.trim().orEmpty()
            if (pkg.isEmpty()) continue
            val ts = (v as? List<*>)?.mapNotNull { (it as? Number)?.toLong() }?.takeLast(12).orEmpty()
            if (ts.isNotEmpty()) out[pkg] = ts
        }
        return out
    }
}
