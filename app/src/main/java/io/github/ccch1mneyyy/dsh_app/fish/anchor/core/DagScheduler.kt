package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * MIT-inspired lightweight DAG scheduler ported cleanly from JunieXD/NextTodo (`dag.rs`):
 * - Cycle detection (`wouldCreateCycle`)
 * - 4-state semantics (`ready` / `waiting` / `done` / `dropped`)
 * - Downstream deadline bubbling (`effectiveDueAt`)
 * - Unlocks count (`unlocksCount`: how many blocked items become ready when `blockId` completes)
 */
object DagScheduler {
    fun isCompletedOrDropped(status: String): Boolean =
        status == PlanBlock.STATUS_DONE || status == PlanBlock.STATUS_DROPPED

    fun isReady(block: PlanBlock, allBlocks: List<PlanBlock>): Boolean {
        if (isCompletedOrDropped(block.status)) return false
        if (block.dependsOn.isEmpty()) return true
        val byId = allBlocks.associateBy { it.id }
        return block.dependsOn.all { depId ->
            val dep = byId[depId]
            dep == null || isCompletedOrDropped(dep.status)
        }
    }

    fun isWaiting(block: PlanBlock, allBlocks: List<PlanBlock>): Boolean =
        !isCompletedOrDropped(block.status) && !isReady(block, allBlocks)

    /**
     * Returns true if adding dependency `blockId` -> `depId` (`blockId` depends on `depId`)
     * would create a cycle in the DAG.
     */
    fun wouldCreateCycle(allBlocks: List<PlanBlock>, blockId: String, depId: String): Boolean {
        if (blockId == depId) return true
        val depsById = allBlocks.associate { it.id to it.dependsOn }
        val visited = HashSet<String>()
        val stack = ArrayDeque<String>()
        stack.addLast(depId)
        while (stack.isNotEmpty()) {
            val cur = stack.removeLast()
            if (cur == blockId) return true
            if (!visited.add(cur)) continue
            depsById[cur]?.forEach { nextDep ->
                if (nextDep !in visited) stack.addLast(nextDep)
            }
        }
        return false
    }

    /**
     * Deadline bubbling: returns the earliest positive deadline among `block` and all
     * transitive downstream blocks waiting on it (or 0L if none set).
     */
    fun effectiveDueAt(block: PlanBlock, allBlocks: List<PlanBlock>): Long {
        val children = HashMap<String, MutableList<PlanBlock>>()
        for (b in allBlocks) {
            if (isCompletedOrDropped(b.status)) continue
            for (d in b.dependsOn) {
                children.getOrPut(d) { ArrayList() }.add(b)
            }
        }
        val visited = HashSet<String>()
        val queue = ArrayDeque<PlanBlock>()
        queue.addLast(block)
        var minDue = if (block.dueAtWall > 0L) block.dueAtWall else Long.MAX_VALUE
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            if (!visited.add(cur.id)) continue
            if (cur.dueAtWall in 1L until minDue) {
                minDue = cur.dueAtWall
            }
            children[cur.id]?.forEach { child ->
                if (child.id !in visited) queue.addLast(child)
            }
        }
        return if (minDue == Long.MAX_VALUE) 0L else minDue
    }

    /**
     * Counts how many currently waiting blocks will become immediately `ready`
     * once `blockId` is marked `done`.
     */
    fun unlocksCount(blockId: String, allBlocks: List<PlanBlock>): Int {
        val simulated = allBlocks.map { b ->
            if (b.id == blockId) b.copy(status = PlanBlock.STATUS_DONE) else b
        }
        var unlocked = 0
        for (b in allBlocks) {
            if (!isCompletedOrDropped(b.status) && b.id != blockId && !isReady(b, allBlocks)) {
                val simBlock = simulated.first { it.id == b.id }
                if (isReady(simBlock, simulated)) unlocked++
            }
        }
        return unlocked
    }

    fun orderedReadyBlocks(allBlocks: List<PlanBlock>): List<PlanBlock> {
        val ready = allBlocks.filter { isReady(it, allBlocks) }
        val indexMap = allBlocks.mapIndexed { idx, b -> b.id to idx }.toMap()
        return ready.sortedWith(
            compareBy<PlanBlock> { it.status != PlanBlock.STATUS_ACTIVE }
                .thenBy { val d = effectiveDueAt(it, allBlocks); if (d > 0L) d else Long.MAX_VALUE }
                .thenByDescending { unlocksCount(it.id, allBlocks) }
                .thenBy { indexMap[it.id] ?: Int.MAX_VALUE },
        )
    }

    fun sanitizeNoCycles(blocks: List<PlanBlock>): List<PlanBlock> {
        val accepted = ArrayList<PlanBlock>(blocks.size)
        for (raw in blocks) {
            val validDeps = raw.dependsOn.filter { depId ->
                depId != raw.id && !wouldCreateCycle(accepted + raw.copy(dependsOn = emptyList()), raw.id, depId)
            }.distinct()
            accepted.add(raw.copy(dependsOn = validDeps))
        }
        return accepted
    }
}
