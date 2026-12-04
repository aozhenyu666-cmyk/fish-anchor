package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

data class PlanBlock(
    val id: String,
    val title: String,
    val durationMin: Int,
    val deliverable: String,
    val rewardMin: Int,
    val status: String = STATUS_PENDING,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "id" to id,
        "title" to title,
        "durationMin" to durationMin,
        "deliverable" to deliverable,
        "rewardMin" to rewardMin,
        "status" to status,
    )

    companion object {
        const val STATUS_PENDING = "pending"
        const val STATUS_ACTIVE = "active"
        const val STATUS_DONE = "done"

        fun fromMap(m: Map<*, *>): PlanBlock? {
            val title = (m["title"] as? String)?.trim().orEmpty()
            if (title.isEmpty()) return null
            val id = (m["id"] as? String)?.trim().orEmpty().ifBlank { "blk_${title.hashCode()}" }
            val rawStatus = (m["status"] as? String)?.trim().orEmpty()
            val st = if (rawStatus in setOf(STATUS_PENDING, STATUS_ACTIVE, STATUS_DONE)) rawStatus else STATUS_PENDING
            return PlanBlock(
                id = id,
                title = title.take(100),
                durationMin = ((m["durationMin"] as? Number)?.toInt() ?: 30).coerceIn(5, 180),
                deliverable = (m["deliverable"] as? String)?.trim().orEmpty().ifBlank { "提交完成截图或具体产出结论" }.take(200),
                rewardMin = ((m["rewardMin"] as? Number)?.toInt() ?: 15).coerceIn(0, 25),
                status = st,
            )
        }
    }
}

/**
 * Pure JVM-testable sequential task block queue + cross-block breakpoint state.
 */
data class PlanQueueState(
    val blocks: List<PlanBlock> = emptyList(),
    val lastBreakpoint: String = "",
    val updatedAtWall: Long = 0L,
) {
    fun currentBlock(): PlanBlock? =
        blocks.firstOrNull { it.status == PlanBlock.STATUS_ACTIVE }
            ?: blocks.firstOrNull { it.status == PlanBlock.STATUS_PENDING }

    fun hasActivePlan(): Boolean = currentBlock() != null

    fun remainingCount(): Int = blocks.count { it.status != PlanBlock.STATUS_DONE }

    fun replaceWithPlan(newBlocks: List<PlanBlock>, nowWall: Long): PlanQueueState {
        val clean = newBlocks.take(4).mapIndexed { idx, b ->
            b.copy(status = if (idx == 0) PlanBlock.STATUS_ACTIVE else PlanBlock.STATUS_PENDING)
        }
        return copy(blocks = clean, updatedAtWall = nowWall)
    }

    fun completeCurrentBlock(newBreakpoint: String, nowWall: Long): PlanQueueState {
        val cur = currentBlock()
        var promotedNext = false
        val updated = if (cur == null) {
            blocks
        } else {
            blocks.map { blk ->
                when {
                    blk.id == cur.id -> blk.copy(status = PlanBlock.STATUS_DONE)
                    !promotedNext && blk.status == PlanBlock.STATUS_PENDING -> {
                        promotedNext = true
                        blk.copy(status = PlanBlock.STATUS_ACTIVE)
                    }
                    else -> blk
                }
            }
        }
        val cleanBp = newBreakpoint.trim().take(200).ifBlank { lastBreakpoint }
        return PlanQueueState(
            blocks = updated,
            lastBreakpoint = cleanBp,
            updatedAtWall = nowWall,
        )
    }

    fun updateBreakpoint(newBreakpoint: String, nowWall: Long): PlanQueueState {
        val cleanBp = newBreakpoint.trim().take(200)
        return if (cleanBp.isEmpty()) this else copy(lastBreakpoint = cleanBp, updatedAtWall = nowWall)
    }

    fun toJson(): String = AnchorJson.encode(
        linkedMapOf(
            "blocks" to blocks.map { it.toMap() },
            "lastBreakpoint" to lastBreakpoint,
            "updatedAtWall" to updatedAtWall,
        ),
    )

    companion object {
        fun fromJson(json: String): PlanQueueState {
            if (json.isBlank()) return PlanQueueState()
            val m = runCatching { AnchorJson.parse(json) as? Map<*, *> }.getOrNull() ?: return PlanQueueState()
            val blks = (m["blocks"] as? List<*>)?.mapNotNull { (it as? Map<*, *>)?.let(PlanBlock::fromMap) } ?: emptyList()
            return PlanQueueState(
                blocks = blks,
                lastBreakpoint = (m["lastBreakpoint"] as? String).orEmpty(),
                updatedAtWall = (m["updatedAtWall"] as? Number)?.toLong() ?: 0L,
            )
        }
    }
}
