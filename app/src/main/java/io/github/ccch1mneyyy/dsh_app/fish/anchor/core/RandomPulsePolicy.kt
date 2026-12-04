package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import java.util.Random

data class FocusCardTarget(
    val badge: String,
    val title: String,
    val prompt: String,
    val deliverable: String = "",
    val breakpointHint: String = "",
    val unlocksCount: Int = 0,
    val isRealPlanBlock: Boolean = false,
)

/**
 * Pure JVM-testable scheduler target selector & random pulse gate:
 * - Random silence ONLY triggers in `IDLE_STANDBY` within [activeStartMin, activeEndMin].
 * - Target priority: Active PlanBlock (unique single block) > Inbox Fragment #1 > Random Thinking Scalpel fallback.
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
        if (state != AnchorState.IDLE_STANDBY) return false
        if (!screenOn) return false
        if (nextRandomPulseElapsedMs <= 0L || nowElapsedMs < nextRandomPulseElapsedMs) return false
        return isWithinActiveWindow(minuteOfDay, config)
    }

    fun pickFocusTarget(
        planQueue: PlanQueueState,
        openFragments: List<FragmentItem>,
        roll: Int,
    ): FocusCardTarget {
        val curBlock = planQueue.currentBlock()
        if (curBlock != null) {
            val left = planQueue.remainingCount()
            val unlocks = planQueue.currentUnlocksCount()
            val unlockSuffix = if (unlocks > 0) " · 干完解锁 $unlocks 项" else ""
            return FocusCardTarget(
                badge = "当前唯一 Ready 块（队列剩 $left 块$unlockSuffix）",
                title = curBlock.title,
                prompt = "专注 **${curBlock.durationMin} 分钟**，到点点「📋 提交双重验收」，达标最高奖 **${curBlock.rewardMin} 分钟**。",
                deliverable = curBlock.deliverable,
                breakpointHint = planQueue.lastBreakpoint,
                unlocksCount = unlocks,
                isRealPlanBlock = true,
            )
        }

        val sortedFrags = openFragments
            .filter { it.status == FragmentItem.STATUS_OPEN }
            .sortedWith(compareByDescending<FragmentItem> { it.pinned }.thenByDescending { it.createdAt })
        if (sortedFrags.isNotEmpty()) {
            val top = sortedFrags.first()
            return FocusCardTarget(
                badge = "无计划 · 置顶投喂靶子",
                title = "「${top.text}」",
                prompt = "当前任务轨为空。进 Gemini 把这 **1 个靶子** 拆成 1–4 个执行块（`【DFY_PLAN】`）再开干。",
                deliverable = "产出【DFY_PLAN】串联执行块",
                breakpointHint = planQueue.lastBreakpoint,
                isRealPlanBlock = false,
            )
        }

        val r = ((roll % 100) + 100) % 100
        val scalpel = BriefBuilder.SCALPELS[r % BriefBuilder.SCALPELS.size]
        return FocusCardTarget(
            badge = "兜底引子 · ${scalpel.name}",
            title = scalpel.prompt,
            prompt = "当前无计划且靶子仓为空：进 Gemini 口述/打字定出 **未来 2–4 小时第 1 个块**。",
            deliverable = "产出【DFY_PLAN】",
            breakpointHint = planQueue.lastBreakpoint,
            isRealPlanBlock = false,
        )
    }
}
