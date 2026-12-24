package io.github.ccch1mneyyy.dsh_app.fish.anchor.core.bio

/**
 * Module 1 · Universal Process Scheduler Kernel (pure JVM, zero Android dependency).
 * Business-agnostic orchestration primitives + anti-explosion guardrails:
 * 1. Active process hard cap (<= 5).
 * 2. Single dependency graph with cycle detection & block-until-DONE guard.
 * 3. Finite daily energy budget (3..5) auto-deferring excess low-priority items.
 * 4. Reconcile Loop with 90m anti-thrashing cooldown (bypassed only when deadline < 60m)
 *    + in-place slice downsizing on cooldown + defer_count >= 2 binary decision gate.
 * 5. Hard anti-bullshit closeout: DONE requires non-blank external receiptPtr (>= 3 chars).
 */
enum class ProcessState(val labelZh: String) {
    READY("待启动"),
    RUNNING("推进中"),
    BLOCKED_GEMINI("等Gemini"),
    WAITING_RECEIPT("等外部回执"),
    DONE("已核销"),
    ABANDONED("已放弃"),
    ;

    val isActive: Boolean get() = this != DONE && this != ABANDONED

    companion object {
        fun fromCode(raw: String?): ProcessState =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: READY
    }
}

data class ProcessNode(
    val id: String,
    val title: String,
    val state: ProcessState = ProcessState.READY,
    val dependsOnId: String = "",
    val deadlineMs: Long = 0L,
    val energyCost: Int = 2,
    val exitProofSpec: String = "",
    val receiptPtr: String = "",
    val deferCount: Int = 0,
    val geminiTicketId: String = "",
    val updatedMs: Long = 0L,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "id" to id,
        "title" to title,
        "state" to state.name,
        "stateLabel" to state.labelZh,
        "dependsOnId" to dependsOnId,
        "deadlineMs" to deadlineMs,
        "energyCost" to energyCost,
        "exitProofSpec" to exitProofSpec,
        "receiptPtr" to receiptPtr,
        "deferCount" to deferCount,
        "geminiTicketId" to geminiTicketId,
        "updatedMs" to updatedMs,
    )
}

data class ScheduleValidationResult(
    val ok: Boolean,
    val reason: String,
    val updatedNode: ProcessNode? = null,
)

data class EnergyScheduleResult(
    val dailyBudget: Int,
    val usedEnergy: Int,
    val todayIds: List<String>,
    val deferredIds: List<String>,
)

enum class ReconcileActionKind {
    NONE,
    DOWNSIZE_IN_PLACE,
    FULL_RECONCILE,
    REQUIRE_BINARY_DECISION,
}

data class ReconcileAction(
    val kind: ReconcileActionKind,
    val targetId: String,
    val summary: String,
    val options: List<String> = emptyList(),
)

data class ReconcilePlan(
    val triggered: Boolean,
    val cooldownBlocked: Boolean,
    val urgentDeadlineBypass: Boolean,
    val reason: String,
    val actions: List<ReconcileAction>,
)

object ProcessSchedulerEngine {
    const val MAX_ACTIVE_PROCESSES = 5
    const val MIN_ENERGY_BUDGET = 3
    const val MAX_ENERGY_BUDGET = 5
    const val RECONCILE_COOLDOWN_MS = 90 * 60_000L
    const val URGENT_DEADLINE_BYPASS_MS = 60 * 60_000L
    const val MIN_RECEIPT_LEN = 6

    private val FILLER_BLACKLIST = setOf(
        "好了", "好了嘛", "行了", "知道了", "搞定", "搞定了", "完成", "完成了",
        "ok", "okay", "done", "123", "test", "测试", "差不多", "嗯嗯", "可以了",
        "做完了", "没事了", "弄完了", "推进了", "好啦", "算了", "已处理",
    )

    private val EVIDENCE_MARKERS = listOf(
        "截图", "邮件", "回信", "回复", "通话", "电话", "提交", "链接", "单号", "工单",
        "分数", "题", "页", "元", "点", "hr", "12333", "确认", "拒绝", "通过", "录音",
        "合同", "报名", "投递", "约面", "文档", "记录", "回执", "通知", "结果", "发了",
    )

    fun activeCount(nodes: List<ProcessNode>): Int = nodes.count { it.state.isActive }

    /** Primitive 1: hard cap active processes at 5. */
    fun canAddActiveProcess(nodes: List<ProcessNode>): ScheduleValidationResult {
        val cnt = activeCount(nodes)
        if (cnt >= MAX_ACTIVE_PROCESSES) {
            return ScheduleValidationResult(
                ok = false,
                reason = "活跃进程已满 $cnt/$MAX_ACTIVE_PROCESSES 个，必须先核销或放弃 1 个再新增。",
            )
        }
        return ScheduleValidationResult(ok = true, reason = "ok ($cnt/$MAX_ACTIVE_PROCESSES)")
    }

    /** Primitive 2: max 1 depends_on_id + self-loop & multi-hop cycle detection. */
    fun validateDependency(
        nodes: List<ProcessNode>,
        targetId: String,
        dependsOnId: String,
    ): ScheduleValidationResult {
        val dep = dependsOnId.trim()
        if (dep.isEmpty()) return ScheduleValidationResult(true, "no_dependency")
        if (dep == targetId) return ScheduleValidationResult(false, "依赖禁止指向自身（自环）")

        val byId = nodes.associateBy { it.id }
        if (dep !in byId) {
            return ScheduleValidationResult(false, "前置依赖进程不存在：$dep")
        }

        val visited = mutableSetOf(targetId)
        var cursor: String? = dep
        while (!cursor.isNullOrBlank()) {
            if (!visited.add(cursor)) {
                return ScheduleValidationResult(false, "检测到循环依赖环路（$targetId -> $dep），已拦截。")
            }
            cursor = byId[cursor]?.dependsOnId?.trim()?.ifBlank { null }
        }
        return ScheduleValidationResult(true, "dependency_valid")
    }

    /** Primitive 2b: block RUNNING if dependency is not DONE. */
    fun canStartRunning(nodes: List<ProcessNode>, targetId: String): ScheduleValidationResult {
        val byId = nodes.associateBy { it.id }
        val target = byId[targetId] ?: return ScheduleValidationResult(false, "未找到进程：$targetId")
        val depId = target.dependsOnId.trim()
        if (depId.isNotEmpty()) {
            val dep = byId[depId]
            if (dep == null) return ScheduleValidationResult(false, "前置依赖缺失：$depId")
            if (dep.state != ProcessState.DONE) {
                return ScheduleValidationResult(
                    ok = false,
                    reason = "前置进程「${dep.title}」尚未核销完成（当前：${dep.state.labelZh}），禁止强行推进。",
                )
            }
        }
        return ScheduleValidationResult(true, "ready_to_run", target.copy(state = ProcessState.RUNNING))
    }

    /** Primitive 3: Finite daily energy budget (3..5), auto-defer excess low-priority items. */
    fun scheduleWithinEnergyBudget(
        nodes: List<ProcessNode>,
        dailyBudget: Int = 4,
        nowMs: Long = System.currentTimeMillis(),
    ): EnergyScheduleResult {
        val budget = dailyBudget.coerceIn(MIN_ENERGY_BUDGET, MAX_ENERGY_BUDGET)
        val candidates = nodes.filter { it.state.isActive && it.state != ProcessState.BLOCKED_GEMINI }
            .sortedWith(
                compareBy<ProcessNode> {
                    if (it.deadlineMs > 0L) 0 else 1
                }.thenBy {
                    if (it.deadlineMs > 0L) it.deadlineMs else Long.MAX_VALUE
                }.thenBy {
                    when (it.state) {
                        ProcessState.RUNNING -> 0
                        ProcessState.WAITING_RECEIPT -> 1
                        else -> 2
                    }
                }.thenBy { it.energyCost.coerceIn(1, 3) }
                    .thenBy { if (it.updatedMs > 0L) it.updatedMs else nowMs },
            )

        var used = 0
        val today = mutableListOf<String>()
        val deferred = mutableListOf<String>()
        for (n in candidates) {
            val cost = n.energyCost.coerceIn(1, 3)
            if (used + cost <= budget) {
                used += cost
                today.add(n.id)
            } else {
                deferred.add(n.id)
            }
        }
        return EnergyScheduleResult(budget, used, today, deferred)
    }

    /** Primitive 4: Reconcile Loop with 90m anti-thrashing cooldown & urgent <60m deadline bypass. */
    fun evaluateReconcile(
        nodes: List<ProcessNode>,
        lastReconcileMs: Long,
        nowMs: Long,
        driftLevel: Int = 1,
    ): ReconcilePlan {
        val active = nodes.filter { it.state.isActive }
        val binaryActions = active.filter { it.deferCount >= 2 }.map { n ->
            ReconcileAction(
                kind = ReconcileActionKind.REQUIRE_BINARY_DECISION,
                targetId = n.id,
                summary = "「${n.title}」已推迟 ${n.deferCount} 次，必须二选一：缩成 10 分钟子步，或正式放弃。",
                options = listOf("缩成10分钟子步", "正式放弃"),
            )
        }

        val urgentHit = active.firstOrNull {
            it.deadlineMs > 0L && (it.deadlineMs - nowMs) < URGENT_DEADLINE_BYPASS_MS
        }
        val elapsedSinceLast = if (lastReconcileMs <= 0L) Long.MAX_VALUE else (nowMs - lastReconcileMs).coerceAtLeast(0L)
        val inCooldown = elapsedSinceLast < RECONCILE_COOLDOWN_MS

        if (urgentHit != null) {
            val acts = buildList {
                addAll(binaryActions)
                add(
                    ReconcileAction(
                        kind = ReconcileActionKind.FULL_RECONCILE,
                        targetId = urgentHit.id,
                        summary = "死线不足 60 分钟，绕过冷却重排并优先聚焦「${urgentHit.title}」。",
                    ),
                )
            }
            return ReconcilePlan(
                triggered = true,
                cooldownBlocked = false,
                urgentDeadlineBypass = true,
                reason = "urgent_deadline_bypass",
                actions = acts,
            )
        }

        if (inCooldown) {
            val running = active.firstOrNull { it.state == ProcessState.RUNNING } ?: active.firstOrNull()
            val remainMin = ((RECONCILE_COOLDOWN_MS - elapsedSinceLast) / 60_000L).coerceAtLeast(1L)
            val acts = buildList {
                addAll(binaryActions)
                if (running != null && driftLevel > 0) {
                    add(
                        ReconcileAction(
                            kind = ReconcileActionKind.DOWNSIZE_IN_PLACE,
                            targetId = running.id,
                            summary = "重排冷却剩余 ${remainMin}m，禁全盘换表；原地将「${running.title}」缩为 5–10m 最小切片。",
                        ),
                    )
                }
            }
            return ReconcilePlan(
                triggered = false,
                cooldownBlocked = true,
                urgentDeadlineBypass = false,
                reason = "cooldown_${remainMin}m_remaining",
                actions = acts,
            )
        }

        val acts = buildList {
            addAll(binaryActions)
            if (driftLevel > 0 || active.isNotEmpty()) {
                val head = active.firstOrNull()
                add(
                    ReconcileAction(
                        kind = ReconcileActionKind.FULL_RECONCILE,
                        targetId = head?.id.orEmpty(),
                        summary = if (head != null) "已过冷却窗口，执行全盘重排并重新确认电量预算与唯一锚点「${head.title}」。"
                        else "当前无活跃进程，可从泊位或新目标立项。",
                    ),
                )
            }
        }
        return ReconcilePlan(
            triggered = true,
            cooldownBlocked = false,
            urgentDeadlineBypass = false,
            reason = "reconcile_allowed",
            actions = acts,
        )
    }

    /** Anti-bullshit patch: DONE is HARD REJECTED unless receiptPtr passes filler-blacklist + substantive >=6 chars + evidence hint. */
    fun markProcessDone(node: ProcessNode, receiptPtr: String, nowMs: Long = System.currentTimeMillis()): ScheduleValidationResult {
        val clean = receiptPtr.trim()
        val low = clean.lowercase()
        val stripped = low.replace(Regex("[\\s\\p{Punct}，。？！、；：“”‘’（）【】《》—…嘛吧啊呢哦呀啦了的]+"), "")
        val isFiller = low in FILLER_BLACKLIST || stripped in FILLER_BLACKLIST || stripped.length < MIN_RECEIPT_LEN
        val hasSubstance = EVIDENCE_MARKERS.any { low.contains(it) } || Regex("""\d+""").containsMatchIn(low) || stripped.length >= 12
        if (isFiller || !hasSubstance) {
            return ScheduleValidationResult(
                ok = false,
                reason = "回执无效（拦截敷衍词/过短）。请写清「对象 / 渠道 / 结果」，例如：12333通话确认不得转嫁。",
                updatedNode = node,
            )
        }
        return ScheduleValidationResult(
            ok = true,
            reason = "已核销外部回执：$clean",
            updatedNode = node.copy(
                state = ProcessState.DONE,
                receiptPtr = clean.take(180),
                updatedMs = nowMs,
            ),
        )
    }
}
