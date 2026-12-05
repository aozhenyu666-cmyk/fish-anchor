package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class DepartmentId(
    val id: String,
    val displayName: String,
    val roleBrief: String,
) {
    INFO_GATHER("info_gather", "信息收集", "查证关键事实、外部数据与现实盲区，拒绝靠猜"),
    MODULE_THINK("module_think", "模块思考", "提炼第一性原理、反事实拆解与规律纠偏"),
    PLANNING("planning", "统筹规划", "梳理长期主线与短期 DAG 排期，明确优先级取舍"),
    BEHAVIOR_MGMT("behavior_mgmt", "行为管理", "复盘时间损益、锁机执行、失控归因与防线调校"),
    ;

    companion object {
        fun fromId(raw: String?): DepartmentId {
            val clean = raw?.trim().orEmpty()
            return entries.firstOrNull { it.id == clean } ?: INFO_GATHER
        }
    }
}

data class DeptAuditRecord(
    val id: String,
    val deptId: String,
    val atWall: Long,
    val day: String,
    val geminiSummary: String,
    val challengeQ: String,
    val userAnswer: String,
    val verdict: String, // PASS | PARTIAL | LOCAL_AUDIT
    val score: Int,
    val keyTakeaway: String,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "id" to id,
        "deptId" to deptId,
        "atWall" to atWall,
        "day" to day,
        "geminiSummary" to geminiSummary,
        "challengeQ" to challengeQ,
        "userAnswer" to userAnswer,
        "verdict" to verdict,
        "score" to score,
        "keyTakeaway" to keyTakeaway,
    )

    companion object {
        fun fromMap(m: Map<*, *>): DeptAuditRecord? {
            val deptId = (m["deptId"] as? String)?.trim().orEmpty()
            val summary = (m["geminiSummary"] as? String)?.trim().orEmpty()
            if (deptId.isEmpty() || summary.isEmpty()) return null
            return DeptAuditRecord(
                id = (m["id"] as? String)?.trim().orEmpty().ifBlank { "d_${summary.hashCode()}" },
                deptId = deptId,
                atWall = (m["atWall"] as? Number)?.toLong() ?: 0L,
                day = (m["day"] as? String).orEmpty(),
                geminiSummary = summary,
                challengeQ = (m["challengeQ"] as? String).orEmpty(),
                userAnswer = (m["userAnswer"] as? String).orEmpty(),
                verdict = (m["verdict"] as? String)?.ifBlank { "PASS" } ?: "PASS",
                score = ((m["score"] as? Number)?.toInt() ?: 60).coerceIn(0, 100),
                keyTakeaway = (m["keyTakeaway"] as? String).orEmpty(),
            )
        }
    }
}

/**
 * Quiet Four-Department Supervision Library:
 * Tracks user's external Gemini consultations across Info Gathering, Module Thinking,
 * Strategic Planning, and Behavior Management — verified strictly by stateless Judge API.
 */
data class DeptSupervisionState(
    val records: List<DeptAuditRecord> = emptyList(),
) {
    fun recordsFor(dept: DepartmentId): List<DeptAuditRecord> =
        records.filter { it.deptId == dept.id }

    fun latestFor(dept: DepartmentId): DeptAuditRecord? =
        records.lastOrNull { it.deptId == dept.id }

    fun passedCountFor(dept: DepartmentId): Int =
        records.count { it.deptId == dept.id && it.score >= 60 }

    fun staleDepartment(todayKey: String, nowWall: Long): DepartmentId? {
        for (dept in DepartmentId.entries) {
            val latest = latestFor(dept) ?: return dept
            if (latest.day != todayKey && latest.atWall > 0L && (nowWall - latest.atWall) >= 2L * 24L * 3600_000L) {
                return dept
            }
        }
        return null
    }

    fun rotationForRoll(roll: Int): DepartmentId {
        val entries = DepartmentId.entries
        val idx = ((roll % entries.size) + entries.size) % entries.size
        return entries[idx]
    }

    fun recordAudit(rec: DeptAuditRecord): DeptSupervisionState =
        copy(records = (records + rec).takeLast(120))

    fun buildGeminiDeptBrief(
        dept: DepartmentId,
        day: String,
        usageSummary: String,
        activeBlockTitle: String,
    ): String = buildString {
        appendLine("【语锚四部门协同 · ${dept.displayName}】($day)")
        appendLine("部门定位：${dept.roleBrief}")
        if (activeBlockTitle.isNotBlank()) appendLine("当前任务块：$activeBlockTitle")
        if (usageSummary.isNotBlank()) appendLine("今日手机时长实况：$usageSummary")
        val prev = latestFor(dept)
        if (prev != null && prev.keyTakeaway.isNotBlank()) {
            appendLine("上次沉淀结论（请衔接深挖）：${prev.keyTakeaway}")
        }
        appendLine()
        appendLine("要求：不要讲空洞鸡汤，只帮我基于上述实况产出具体事实、判断口径或可执行结论；聊完后我会回「语锚」提交过程盲测验收。")
    }.trim()

    fun toObsidianSection(
        day: String,
        tz: TimeZone = TimeZone.getTimeZone("Asia/Shanghai"),
    ): String {
        val todayRecs = records.filter { it.day == day }
        val fmt = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = tz }
        return buildString {
            appendLine("## 四部门监督库（过程验收）")
            if (todayRecs.isEmpty()) {
                appendLine("- 今日尚未提交四部门过程验收。")
            } else {
                todayRecs.forEach { r ->
                    val name = DepartmentId.fromId(r.deptId).displayName
                    val t = if (r.atWall > 0L) fmt.format(Date(r.atWall)) else "--:--"
                    appendLine("- `$t` **$name** [${r.verdict} · ${r.score}分]：${r.keyTakeaway.ifBlank { r.geminiSummary.take(60) }}")
                }
            }
        }.trim()
    }

    fun toJson(): String = AnchorJson.encode(
        linkedMapOf("records" to records.map { it.toMap() }),
    )

    companion object {
        fun fromJson(json: String): DeptSupervisionState {
            if (json.isBlank()) return DeptSupervisionState()
            val m = runCatching { AnchorJson.parse(json) as? Map<*, *> }.getOrNull() ?: return DeptSupervisionState()
            val list = (m["records"] as? List<*>)?.mapNotNull { (it as? Map<*, *>)?.let(DeptAuditRecord::fromMap) } ?: emptyList()
            return DeptSupervisionState(records = list.takeLast(120))
        }
    }
}
