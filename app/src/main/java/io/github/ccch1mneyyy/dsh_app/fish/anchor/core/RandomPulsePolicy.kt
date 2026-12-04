package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import java.util.Random

data class FlipCardTarget(
    val badge: String,
    val title: String,
    val prompt: String,
    val isBreather: Boolean = false,
)

/**
 * Pure JVM-testable controlled randomness engine:
 * 1. Schedules random forced-silence flips inside [activeStartMin, activeEndMin] with bounded [minGap, maxGap].
 * 2. Never fires during active Gemini, Live, Fallback, Reward, or Emergency windows (only in DEFAULT_LOCK).
 * 3. Picks a controlled-random flip card target from inbox fragments, active next task, or 7 thinking scalpels.
 */
object RandomPulsePolicy {
    fun isWithinActiveWindow(minuteOfDay: Int, config: AnchorConfig): Boolean {
        val m = minuteOfDay.coerceIn(0, 1439)
        val start = config.activeStartMin.coerceIn(0, 1439)
        val end = config.activeEndMin.coerceIn(0, 1439)
        return if (start <= end) {
            m in start..end
        } else {
            m >= start || m <= end
        }
    }

    fun computeNextPulseElapsedMs(
        nowElapsedMs: Long,
        config: AnchorConfig,
        random: Random = Random(),
    ): Long {
        val norm = config.normalized()
        val minMs = norm.randomMinGapMin * 60_000L
        val maxMs = norm.randomMaxGapMin * 60_000L
        val span = (maxMs - minMs).coerceAtLeast(0L)
        val offset = if (span == 0L) 0L else (random.nextDouble() * span).toLong()
        return nowElapsedMs + minMs + offset
    }

    fun shouldTriggerRandomSilence(
        state: AnchorState,
        minuteOfDay: Int,
        nowElapsedMs: Long,
        nextRandomPulseElapsedMs: Long,
        config: AnchorConfig,
        screenOn: Boolean,
    ): Boolean {
        if (!config.lockEnabled || !config.randomSilenceEnabled) return false
        if (state != AnchorState.DEFAULT_LOCK) return false
        if (!screenOn) return false
        if (nextRandomPulseElapsedMs <= 0L || nowElapsedMs < nextRandomPulseElapsedMs) return false
        return isWithinActiveWindow(minuteOfDay, config)
    }

    fun pickFlipTarget(
        openFragments: List<FragmentItem>,
        currentNextTask: String,
        passedToday: Int,
        roll: Int,
    ): FlipCardTarget {
        val r = ((roll % 100) + 100) % 100
        val cleanNext = currentNextTask.trim()
        val topFrag = openFragments
            .filter { it.status == FragmentItem.STATUS_OPEN }
            .sortedWith(compareByDescending<FragmentItem> { it.pinned }.thenByDescending { it.createdAt })

        if (passedToday >= 1 && r >= 92) {
            return FlipCardTarget(
                badge = "随机彩蛋 · 合法喘息",
                title = "今天已真过关 $passedToday 次，先深呼吸 2 分钟",
                prompt = "清脑完成后直接选 **「进 Gemini」** 收口下一块，或做保底题巩固。",
                isBreather = true,
            )
        }

        if (r < 45 && (cleanNext.isNotEmpty() || topFrag.isNotEmpty())) {
            val targetText = if (cleanNext.isNotEmpty() && (topFrag.isEmpty() || r < 25)) {
                cleanNext
            } else {
                topFrag[r % topFrag.size].text
            }
            return FlipCardTarget(
                badge = "随机抽签 · 唯一靶子",
                title = "「$targetText」",
                prompt = "只做这 **1 件事** 的最小起步：进 Gemini 定 **10 分钟** 块，或直接开干。",
            )
        }

        if (r < 75) {
            val scalpel = BriefBuilder.SCALPELS[r % BriefBuilder.SCALPELS.size]
            val anchor = cleanNext.ifBlank { topFrag.firstOrNull()?.text.orEmpty() }
            val extra = if (anchor.isNotEmpty()) "\n锚定对象：「$anchor」" else ""
            return FlipCardTarget(
                badge = "随机思维刀 · ${scalpel.name}",
                title = scalpel.prompt,
                prompt = "用这把刀把问题切开，进 Gemini **文字/Live** 交出 1 句明确结论$extra",
            )
        }

        return FlipCardTarget(
            badge = "2 分钟破冰启动",
            title = "不要想完整计划，只写下此刻卡住的 **1 个具体动作**",
            prompt = "打开纸笔 / 题目 / Gemini，先推进 **2 分钟** 物理动作再看全局。",
        )
    }
}
