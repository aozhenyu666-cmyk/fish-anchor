package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Prediction -> Verification Self-Evolution Engine (`prediction_tuning_log`)
 * and Code-Level Self-Diagnostic Brief generator (`diagnostic_incidents`).
 */
data class PredictionTuningRow(
    val id: String,
    val dayKey: String,
    val domain: String, // "schedule" | "guard" | "prompt"
    val predictionJson: String,
    val actualJson: String,
    val deltaSummary: String,
    val patchJson: String,
    val configVerBefore: Int,
    val configVerAfter: Int,
    val applied: Boolean,
    val changeReason: String,
    val createdMs: Long,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "id" to id,
        "dayKey" to dayKey,
        "domain" to domain,
        "predictionJson" to predictionJson,
        "actualJson" to actualJson,
        "deltaSummary" to deltaSummary,
        "patchJson" to patchJson,
        "configVerBefore" to configVerBefore,
        "configVerAfter" to configVerAfter,
        "applied" to applied,
        "changeReason" to changeReason,
        "createdMs" to createdMs,
    )
}

data class DiagnosticIncidentRow(
    val id: String,
    val category: String, // "bg_killed" | "a11y_drop" | "shizuku_dead" | "lock_bypass" | "ui_freeze" | "dup_state"
    val source: String,
    val detailJson: String,
    val appVersion: String,
    val createdMs: Long,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "id" to id,
        "category" to category,
        "source" to source,
        "detailJson" to detailJson,
        "appVersion" to appVersion,
        "createdMs" to createdMs,
    )
}

data class EvolutionPatchProposal(
    val shouldApply: Boolean,
    val domain: String,
    val deltaSummary: String,
    val changeReason: String,
    val patchedPolicy: RuntimePolicyConfig,
    val patchJson: String,
)

object PredictionEvolutionEngine {

    /**
     * Generates a concrete, bounded RuntimePolicyConfig adjustment based strictly on real historical outcomes.
     * Never fabricates metrics; if sample size is insufficient, returns shouldApply = false with clear reason.
     */
    fun computeDailyTuningProposal(
        recentBlocks: List<ScheduleBlockRow>,
        bypassIncidentsCount: Int,
        currentPolicy: RuntimePolicyConfig,
    ): EvolutionPatchProposal {
        val settled = recentBlocks.filter {
            it.status == ScheduleBlockStatus.VERIFIED || it.status == ScheduleBlockStatus.MISSED || it.status == ScheduleBlockStatus.RESCHEDULED
        }
        val missedOrResched = settled.count { it.status == ScheduleBlockStatus.MISSED || it.status == ScheduleBlockStatus.RESCHEDULED }
        val timedDone = recentBlocks.filter { it.status == ScheduleBlockStatus.VERIFIED && it.actualMin > 0 && it.expectedMin > 0 }
        val avgRatio = if (timedDone.isNotEmpty()) {
            timedDone.map { it.actualMin.toDouble() / it.expectedMin.toDouble() }.average()
        } else 1.0

        val curBlock = currentPolicy.defaultBlockMin
        val curBufferPass = currentPolicy.threeTier.bufferSinglePassMin
        val curBusyCd = currentPolicy.redemption.busyGlobalCooldownMin

        var nextPolicy = currentPolicy
        val reasons = ArrayList<String>()
        val patchMap = LinkedHashMap<String, Any?>()

        // Rule 1: Frequent misses/reschedules -> shrink default block size by 5m (floor 15m)
        if (settled.size >= 3 && missedOrResched.toDouble() / settled.size >= 0.5 && curBlock > 15) {
            val target = (curBlock - 5).coerceAtLeast(15)
            nextPolicy = nextPolicy.copy(defaultBlockMin = target)
            patchMap["defaultBlockMin"] = target
            reasons.add("近期 ${settled.size} 块中有 $missedOrResched 块延期/未完（≥50%），默认单块 ${curBlock}m → ${target}m 降启动阻力")
        } else if (timedDone.size >= 3 && avgRatio <= 0.85 && curBlock < 35) {
            val target = (curBlock + 5).coerceAtMost(35)
            nextPolicy = nextPolicy.copy(defaultBlockMin = target)
            patchMap["defaultBlockMin"] = target
            reasons.add("连续完成率高且实际耗时偏短（均值比 ${"%.2f".format(avgRatio)}），默认单块 ${curBlock}m → ${target}m")
        }

        // Rule 2: Repeated lock bypass / cap hits -> tighten buffer pass & lengthen busy cooldown
        if (bypassIncidentsCount >= 3) {
            if (curBufferPass > 3) {
                val targetPass = (curBufferPass - 1).coerceAtLeast(3)
                nextPolicy = nextPolicy.copy(threeTier = nextPolicy.threeTier.copy(bufferSinglePassMin = targetPass))
                patchMap["bufferSinglePassMin"] = targetPass
                reasons.add("近期触发绕过/碎切拦截 $bypassIncidentsCount 次，缓冲单次放行 ${curBufferPass}m → ${targetPass}m")
            }
            if (curBusyCd < 35) {
                val targetCd = (curBusyCd + 5).coerceAtMost(35)
                nextPolicy = nextPolicy.copy(redemption = nextPolicy.redemption.copy(busyGlobalCooldownMin = targetCd))
                patchMap["busyGlobalCooldownMin"] = targetCd
                reasons.add("忙时兑后全局停滞期 ${curBusyCd}m → ${targetCd}m 防叠兑")
            }
        }

        val deltaSummary = "样本 ${settled.size} 块（延期/未完 $missedOrResched）· 耗时偏差比 ${"%.2f".format(avgRatio)} · 绕过事件 $bypassIncidentsCount 次"
        return if (reasons.isEmpty()) {
            EvolutionPatchProposal(
                shouldApply = false,
                domain = "schedule",
                deltaSummary = deltaSummary,
                changeReason = if (settled.size < 3 && bypassIncidentsCount < 3) "真实样本不足（<3 块），暂不盲改策略参数" else "当前阈值匹配执行节奏，保持稳定",
                patchedPolicy = currentPolicy,
                patchJson = "{}",
            )
        } else {
            val reasonText = reasons.joinToString("；")
            EvolutionPatchProposal(
                shouldApply = true,
                domain = if (patchMap.containsKey("bufferSinglePassMin") || patchMap.containsKey("busyGlobalCooldownMin")) "guard" else "schedule",
                deltaSummary = deltaSummary,
                changeReason = reasonText,
                patchedPolicy = nextPolicy.copy(
                    version = currentPolicy.version + 1,
                    updatedBy = "auto_tuner",
                    changeReason = reasonText,
                ),
                patchJson = AnchorJson.encode(patchMap),
            )
        }
    }

    fun buildOptimizationBriefMarkdown(
        dayKey: String,
        appVersion: String,
        policy: RuntimePolicyConfig,
        healthMap: Map<String, Any?>,
        incidents: List<DiagnosticIncidentRow>,
        tuningLogs: List<PredictionTuningRow>,
    ): String = buildString {
        val counts = incidents.groupingBy { it.category }.eachCount()
        appendLine("# 伴生 (Fish-Anchor) · 自诊断优化简报 (`optimization_brief.md`)")
        appendLine()
        appendLine("- 生成日期：$dayKey")
        appendLine("- 应用版本：$appVersion")
        appendLine("- 当前热配置：v${policy.version}（${policy.changeReason}）")
        appendLine()
        appendLine("## 1. 权限与后台存活快照")
        healthMap.forEach { (k, v) -> appendLine("- `$k`: $v") }
        appendLine()
        appendLine("## 2. 真实异常统计（共 ${incidents.size} 条）")
        if (counts.isEmpty()) {
            appendLine("- 近期无异常记录")
        } else {
            counts.entries.sortedByDescending { it.value }.forEach { (cat, cnt) ->
                appendLine("- `$cat`: $cnt 次")
            }
        }
        appendLine()
        appendLine("## 3. 最近异常明细（最多 20 条）")
        incidents.take(20).forEach { row ->
            appendLine("- [${row.category}] `${row.source}` · ${row.detailJson.take(180)}")
        }
        appendLine()
        appendLine("## 4. 预测—验证调优记录（最多 10 条）")
        if (tuningLogs.isEmpty()) {
            appendLine("- 暂无调优记录")
        } else {
            tuningLogs.take(10).forEach { t ->
                appendLine("- [${t.dayKey} · ${t.domain}] ${t.deltaSummary} -> ${t.changeReason} (v${t.configVerBefore}->v${t.configVerAfter}, applied=${t.applied})")
            }
        }
        appendLine()
        appendLine("## 5. 给外部 AI 代理的直接修bug指令")
        appendLine("请根据以上真实异常计数与 `runtime_policy.json` 参数定位根因，优先修复出现次数最多的项，并补充回归单测。")
    }
}
