package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

data class PlanBlock(
    val id: String,
    val title: String,
    val durationMin: Int,
    val deliverable: String,
    val rewardMin: Int,
    val status: String = STATUS_PENDING,
    val dependsOn: List<String> = emptyList(),
    val dueAtWall: Long = 0L,
    val practiceId: String = "",
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "id" to id,
        "title" to title,
        "durationMin" to durationMin,
        "deliverable" to deliverable,
        "rewardMin" to rewardMin,
        "status" to status,
        "dependsOn" to dependsOn,
        "dueAtWall" to dueAtWall,
        "practiceId" to practiceId,
    )

    companion object {
        const val STATUS_PENDING = "pending"
        const val STATUS_ACTIVE = "active"
        const val STATUS_DONE = "done"
        const val STATUS_DROPPED = "dropped"

        fun fromMap(m: Map<*, *>): PlanBlock? {
            val title = (m["title"] as? String)?.trim().orEmpty()
            if (title.isEmpty()) return null
            val id = (m["id"] as? String)?.trim().orEmpty().ifBlank { "blk_${title.hashCode()}" }
            val rawStatus = (m["status"] as? String)?.trim().orEmpty()
            val st = if (rawStatus in setOf(STATUS_PENDING, STATUS_ACTIVE, STATUS_DONE, STATUS_DROPPED)) rawStatus else STATUS_PENDING
            val deps = (m["dependsOn"] as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                ?.distinct()
                ?: emptyList()
            return PlanBlock(
                id = id,
                title = title.take(100),
                durationMin = ((m["durationMin"] as? Number)?.toInt() ?: 30).coerceIn(5, 180),
                deliverable = (m["deliverable"] as? String)?.trim().orEmpty().ifBlank { "提交完成截图或具体产出结论" }.take(200),
                rewardMin = ((m["rewardMin"] as? Number)?.toInt() ?: 15).coerceIn(0, 25),
                status = st,
                dependsOn = deps,
                dueAtWall = ((m["dueAtWall"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L),
                practiceId = (m["practiceId"] as? String)?.trim().orEmpty(),
            )
        }
    }
}

/**
 * Pure JVM-testable NextTodo-inspired DAG task queue + cross-block breakpoint state.
 */
data class PlanQueueState(
    val blocks: List<PlanBlock> = emptyList(),
    val lastBreakpoint: String = "",
    val updatedAtWall: Long = 0L,
) {
    fun readyBlocks(): List<PlanBlock> = DagScheduler.orderedReadyBlocks(blocks)

    fun waitingBlocks(): List<PlanBlock> = blocks.filter { DagScheduler.isWaiting(it, blocks) }

    fun currentBlock(): PlanBlock? = readyBlocks().firstOrNull()

    fun currentUnlocksCount(): Int {
        val cur = currentBlock() ?: return 0
        return DagScheduler.unlocksCount(cur.id, blocks)
    }

    fun hasActivePlan(): Boolean = currentBlock() != null

    fun remainingCount(): Int = blocks.count { !DagScheduler.isCompletedOrDropped(it.status) }

    fun replaceWithPlan(newBlocks: List<PlanBlock>, nowWall: Long): PlanQueueState {
        val cycleSafe = DagScheduler.sanitizeNoCycles(newBlocks.take(6))
        val firstReadyId = DagScheduler.orderedReadyBlocks(cycleSafe).firstOrNull()?.id
        val normalized = cycleSafe.map { b ->
            if (b.id == firstReadyId) b.copy(status = PlanBlock.STATUS_ACTIVE)
            else b.copy(status = PlanBlock.STATUS_PENDING)
        }
        return copy(blocks = normalized, updatedAtWall = nowWall)
    }

    fun completeCurrentBlock(newBreakpoint: String, nowWall: Long): PlanQueueState {
        val cur = currentBlock()
        val afterDone = if (cur == null) {
            blocks
        } else {
            blocks.map { blk -> if (blk.id == cur.id) blk.copy(status = PlanBlock.STATUS_DONE) else blk }
        }
        val nextReadyId = DagScheduler.orderedReadyBlocks(afterDone).firstOrNull()?.id
        val promoted = afterDone.map { blk ->
            if (blk.id == nextReadyId && blk.status == PlanBlock.STATUS_PENDING) {
                blk.copy(status = PlanBlock.STATUS_ACTIVE)
            } else {
                blk
            }
        }
        val cleanBp = newBreakpoint.trim().take(200).ifBlank { lastBreakpoint }
        return PlanQueueState(
            blocks = promoted,
            lastBreakpoint = cleanBp,
            updatedAtWall = nowWall,
        )
    }

    fun dropBlock(blockId: String, nowWall: Long): PlanQueueState {
        val afterDrop = blocks.map { blk ->
            if (blk.id == blockId) blk.copy(status = PlanBlock.STATUS_DROPPED) else blk
        }
        val nextReadyId = DagScheduler.orderedReadyBlocks(afterDrop).firstOrNull()?.id
        val promoted = afterDrop.map { blk ->
            if (blk.id == nextReadyId && blk.status == PlanBlock.STATUS_PENDING) {
                blk.copy(status = PlanBlock.STATUS_ACTIVE)
            } else {
                blk
            }
        }
        return copy(blocks = promoted, updatedAtWall = nowWall)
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
