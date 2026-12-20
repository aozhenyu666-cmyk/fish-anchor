package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Elastic daily slot scheduler & sequential step chain helper (zero civil-service hardcoding).
 * Stores ordered micro-steps inside existing `matters.ladderJson` (0 extra SQLite tables).
 */
enum class JourneySlotTier(val slots: Int, val label: String, val slotsPerPass: Int) {
    RECOVERY(3, "残血", 2),
    NORMAL(6, "常态", 3),
    SPRINT(10, "冲刺", 3),
    ;

    companion object {
        fun fromSlots(slots: Int): JourneySlotTier = when {
            slots <= 4 -> RECOVERY
            slots <= 8 -> NORMAL
            else -> SPRINT
        }

        fun nextTier(currentSlots: Int): JourneySlotTier = when (fromSlots(currentSlots)) {
            RECOVERY -> NORMAL
            NORMAL -> SPRINT
            SPRINT -> RECOVERY
        }
    }
}

data class DailyJourneyQuota(
    val completedSlots: Int,
    val targetSlots: Int,
    val tierLabel: String,
    val slotsPerPass: Int,
    val unlockedPasses: Int,
    val slotsUntilNextPass: Int,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "completedSlots" to completedSlots,
        "targetSlots" to targetSlots,
        "tierLabel" to tierLabel,
        "slotsPerPass" to slotsPerPass,
        "unlockedPasses" to unlockedPasses,
        "slotsUntilNextPass" to slotsUntilNextPass,
    )
}

data class StepNode(
    val id: String,
    val title: String,
    val state: String, // "done" | "ready" | "waiting"
) {
    fun toMap(): Map<String, Any?> = linkedMapOf("id" to id, "title" to title, "state" to state)
}

object LegoBlockScheduler {
    fun computeQuota(completedSlots: Int, targetSlots: Int): DailyJourneyQuota {
        val tier = JourneySlotTier.fromSlots(targetSlots)
        val done = completedSlots.coerceAtLeast(0)
        val per = tier.slotsPerPass.coerceAtLeast(2)
        val unlocked = done / per
        val rem = per - (done % per)
        val untilNext = if (done >= tier.slots) 0 else rem
        return DailyJourneyQuota(
            completedSlots = done,
            targetSlots = tier.slots,
            tierLabel = tier.label,
            slotsPerPass = per,
            unlockedPasses = unlocked,
            slotsUntilNextPass = untilNext,
        )
    }

    fun parseLadder(rawJson: String?, fallbackNextStep: String = ""): List<StepNode> {
        val parsed = if (!rawJson.isNullOrBlank()) {
            runCatching { AnchorJson.parse(rawJson) as? List<*> }.getOrNull().orEmpty()
        } else emptyList()
        val steps = parsed.mapIndexedNotNull { idx, item ->
            val m = item as? Map<*, *> ?: return@mapIndexedNotNull null
            val title = m["title"]?.toString()?.trim().orEmpty()
            if (title.isBlank()) return@mapIndexedNotNull null
            val st = m["state"]?.toString()?.lowercase()?.takeIf { it in setOf("done", "ready", "waiting") } ?: "waiting"
            StepNode(
                id = m["id"]?.toString()?.takeIf { it.isNotBlank() } ?: "s_${idx + 1}",
                title = title.take(40),
                state = st,
            )
        }
        val base = if (steps.isNotEmpty()) steps else {
            val fb = fallbackNextStep.trim()
            if (fb.isNotBlank()) listOf(StepNode("s_1", fb.take(40), "ready")) else emptyList()
        }
        return normalizeSingleReady(base)
    }

    fun encodeLadder(steps: List<StepNode>): String = AnchorJson.encode(normalizeSingleReady(steps).map { it.toMap() })

    fun normalizeSingleReady(steps: List<StepNode>): List<StepNode> {
        if (steps.isEmpty()) return emptyList()
        var readyAssigned = false
        val out = steps.map { s ->
            when {
                s.state == "done" -> s
                s.state == "ready" && !readyAssigned -> { readyAssigned = true; s }
                else -> s.copy(state = "waiting")
            }
        }
        if (readyAssigned) return out
        val firstWaitIdx = out.indexOfFirst { it.state == "waiting" }
        return if (firstWaitIdx >= 0) out.mapIndexed { i, s -> if (i == firstWaitIdx) s.copy(state = "ready") else s } else out
    }

    fun currentReadyStep(steps: List<StepNode>): StepNode? = normalizeSingleReady(steps).firstOrNull { it.state == "ready" }

    fun advanceCurrentStep(steps: List<StepNode>): List<StepNode> {
        val norm = normalizeSingleReady(steps)
        val idx = norm.indexOfFirst { it.state == "ready" }
        if (idx < 0) return norm
        val updated = norm.mapIndexed { i, s -> if (i == idx) s.copy(state = "done") else s }
        return normalizeSingleReady(updated)
    }

    fun prependMicroStep(steps: List<StepNode>, microTitle: String): List<StepNode> {
        val clean = microTitle.trim().take(36)
        if (clean.isBlank()) return normalizeSingleReady(steps)
        val demoted = steps.map { if (it.state == "ready") it.copy(state = "waiting") else it }
        val micro = StepNode(id = "micro_${clean.hashCode() and 0xffff}", title = clean, state = "ready")
        val donePart = demoted.filter { it.state == "done" }
        val restPart = demoted.filterNot { it.state == "done" }
        return normalizeSingleReady(donePart + micro + restPart)
    }
}
