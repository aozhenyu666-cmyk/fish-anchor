package io.github.ccch1mneyyy.dsh_app.fish.anchor.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.bio.*

data class ThinkingTraitRow(
    val dimension: String,
    val summary: String,
    val evidenceQuotes: List<String>,
    val evidenceCount: Int,
    val promoted: Boolean,
    val updatedMs: Long,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "dimension" to dimension,
        "summary" to summary,
        "evidenceQuotes" to evidenceQuotes,
        "evidenceCount" to evidenceCount,
        "promoted" to promoted,
        "updatedMs" to updatedMs,
    )
}

data class TomUserStateRow(
    val energyLevel: Int = 72,
    val defensiveness: Double = 0.25,
    val avoidanceThreshold: Double = 0.55,
    val topAvoidedThing: String = "",
    val trustReserve: Double = 0.72,
    val agreementStreak: Int = 0,
    val updatedMs: Long = 0L,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "energyLevel" to energyLevel,
        "defensiveness" to defensiveness,
        "avoidanceThreshold" to avoidanceThreshold,
        "topAvoidedThing" to topAvoidedThing,
        "trustReserve" to trustReserve,
        "agreementStreak" to agreementStreak,
        "updatedMs" to updatedMs,
    )
}

data class DmnThoughtRow(
    val id: String,
    val topic: String,
    val hypothesis: String,
    val decision: String, // THINK_ONLY | SILENT_RECLAIM | REACH_OUT
    val reclaimTombstone: String = "",
    val urgency: Double = 0.0,
    val snoozed: Boolean = false,
    val createdMs: Long,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "id" to id, "topic" to topic, "hypothesis" to hypothesis,
        "decision" to decision, "reclaimTombstone" to reclaimTombstone,
        "urgency" to urgency, "snoozed" to snoozed, "createdMs" to createdMs,
    )
}

data class HabituationRow(
    val topicKey: String,
    val lastTriggeredMs: Long,
    val trace: Double,
    val snoozeCount: Int,
    val snoozeUntilMs: Long,
)

data class SensorySlotRow(
    val slotStartMs: Long,
    val activity: Double,
    val frontPkg: String,
    val nonWhitelistChurn: Int,
    val voidSilentMin: Int,
    val screenOnMin: Int,
    val summary: String,
)

data class SparkBeliefRow(
    val id: String,
    val statement: String,
    val predictedValence: Double,
    val confidence: Double,
    val centrality: Double,
    val rigidity: Double,
    val evidenceCount: Int,
    val updatedMs: Long,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "id" to id, "statement" to statement, "predictedValence" to predictedValence,
        "confidence" to confidence, "centrality" to centrality, "rigidity" to rigidity,
        "evidenceCount" to evidenceCount, "updatedMs" to updatedMs,
    )
}

/**
 * v28.3 Bio-Mimetic Hippocampal & Orchestrator Database (`cognitive_core.sqlite`, DB v2).
 * 11 core tables:
 * 1. mem_cells  2. mem_scenes  3. temporal_edges  4. tombstones
 * 5. tom_user_state  6. dmn_thoughts  7. habituation_traces  8. sensory_slots  9. beliefs
 * 10. process_board (universal <=5 orchestrator kernel)
 * 11. thinking_traits (evidence-gated 5D thinking traits, >=2 quotes to promote)
 */
class CognitiveCoreDb private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext ?: context, DB_NAME, null, DB_VERSION) {

    init {
        runCatching { setWriteAheadLoggingEnabled(true) }
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        runCatching { db.setForeignKeyConstraintsEnabled(true) }
    }

    override fun onCreate(db: SQLiteDatabase) {
        ALL_DDL.forEach(db::execSQL)
        db.execSQL(
            "INSERT OR IGNORE INTO tom_user_state (id, energy_level, defensiveness, avoidance_threshold, top_avoided_thing, trust_reserve, agreement_streak, updated_ms) " +
                "VALUES (1, 72, 0.25, 0.55, '', 0.72, 0, 0)",
        )
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        ensureProcessBoardV285Columns(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        ALL_DDL.forEach(db::execSQL)
        ensureProcessBoardV285Columns(db)
    }

    private fun ensureProcessBoardV285Columns(db: SQLiteDatabase) {
        listOf(
            "ALTER TABLE process_board ADD COLUMN window_rule TEXT NOT NULL DEFAULT 'ANYTIME'",
            "ALTER TABLE process_board ADD COLUMN context_tag TEXT NOT NULL DEFAULT 'ANY'",
            "ALTER TABLE process_board ADD COLUMN waiting_for TEXT NOT NULL DEFAULT ''",
            "ALTER TABLE process_board ADD COLUMN follow_up_at_ms INTEGER NOT NULL DEFAULT 0",
            "ALTER TABLE process_board ADD COLUMN dossier_json TEXT NOT NULL DEFAULT '{}'",
        ).forEach { sql -> runCatching { db.execSQL(sql) } }
    }

    // --- 1. mem_cells ---
    fun insertMemCell(
        id: String,
        content: String,
        source: String,
        correction: CorrectionStrength = CorrectionStrength.NONE,
        externalReceiptPtr: String = "",
        consolidated: Boolean = false,
        createdMs: Long = System.currentTimeMillis(),
    ) {
        val cv = ContentValues().apply {
            put("id", id)
            put("content", content.take(4000))
            put("source", source)
            put("content_hash", HippocampusEngramEngine.hashOf(content))
            put("correction_level", correction.name)
            put("external_receipt_ptr", externalReceiptPtr)
            put("consolidated", if (consolidated) 1 else 0)
            put("created_ms", createdMs)
        }
        writableDatabase.insertWithOnConflict("mem_cells", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun listRecentMemCells(limit: Int = 40, onlyUnconsolidated: Boolean = false): List<MemCellDraft> {
        val where = if (onlyUnconsolidated) "WHERE consolidated = 0" else ""
        val out = mutableListOf<MemCellDraft>()
        readableDatabase.rawQuery(
            "SELECT id, content, source, content_hash, correction_level, created_ms FROM mem_cells $where ORDER BY created_ms DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val corr = runCatching { CorrectionStrength.valueOf(c.getString(4)) }.getOrDefault(CorrectionStrength.NONE)
                out.add(MemCellDraft(c.getString(0), c.getString(1), c.getString(2), c.getString(3), corr, c.getLong(5)))
            }
        }
        return out.asReversed()
    }

    fun markCellsConsolidated(ids: List<String>) {
        if (ids.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply { put("consolidated", 1) }
            ids.forEach { id -> db.update("mem_cells", cv, "id = ?", arrayOf(id)) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // --- 2. mem_scenes ---
    fun upsertMemScene(scene: MemSceneModel) {
        val cv = ContentValues().apply {
            put("id", scene.id)
            put("topic", scene.topic.take(64))
            put("summary", scene.summary.take(500))
            put("hit_count", scene.hitCount)
            put("pinned", if (scene.pinned) 1 else 0)
            put("q_value", scene.qValue)
            put("availability", scene.availability)
            put("updated_ms", scene.updatedMs)
        }
        writableDatabase.insertWithOnConflict("mem_scenes", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun setScenePinned(sceneId: String, pinned: Boolean) {
        val cv = ContentValues().apply {
            put("pinned", if (pinned) 1 else 0)
            if (pinned) put("availability", 1.0)
        }
        writableDatabase.update("mem_scenes", cv, "id = ?", arrayOf(sceneId))
    }

    fun updateSceneAvailability(sceneId: String, availability: Double) {
        val cv = ContentValues().apply { put("availability", availability.coerceIn(0.0, 1.0)) }
        writableDatabase.update("mem_scenes", cv, "id = ?", arrayOf(sceneId))
    }

    fun listMemScenes(limit: Int = 80): List<MemSceneModel> {
        val out = mutableListOf<MemSceneModel>()
        readableDatabase.rawQuery(
            "SELECT id, topic, summary, hit_count, pinned, q_value, availability, updated_ms FROM mem_scenes ORDER BY pinned DESC, hit_count DESC, updated_ms DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    MemSceneModel(
                        id = c.getString(0), topic = c.getString(1), summary = c.getString(2),
                        hitCount = c.getInt(3), pinned = c.getInt(4) == 1,
                        qValue = c.getDouble(5), availability = c.getDouble(6), updatedMs = c.getLong(7),
                    ),
                )
            }
        }
        return out
    }

    // --- 3. temporal_edges ---
    fun upsertTemporalEdgeWithInvalidation(
        newId: String,
        subject: String,
        predicate: String,
        objectVal: String,
        sourceCellId: String = "",
        nowMs: Long = System.currentTimeMillis(),
    ): EdgeReconcileResult {
        val active = listActiveTemporalEdges(200)
        val res = HippocampusEngramEngine.reconcileTemporalEdge(active, newId, subject, predicate, objectVal, sourceCellId, nowMs)
        val db = writableDatabase
        db.beginTransaction()
        try {
            res.updatedOldEdge?.let { old ->
                val cvOld = ContentValues().apply { put("invalid_at", old.invalidAt) }
                db.update("temporal_edges", cvOld, "id = ?", arrayOf(old.id))
            }
            val cvNew = ContentValues().apply {
                put("id", res.newActiveEdge.id)
                put("subject", res.newActiveEdge.subject)
                put("predicate", res.newActiveEdge.predicate)
                put("object_val", res.newActiveEdge.objectVal)
                put("valid_at", res.newActiveEdge.validAt)
                if (res.newActiveEdge.invalidAt == null) putNull("invalid_at") else put("invalid_at", res.newActiveEdge.invalidAt)
                put("source_cell_id", res.newActiveEdge.sourceCellId)
            }
            db.insertWithOnConflict("temporal_edges", null, cvNew, SQLiteDatabase.CONFLICT_REPLACE)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return res
    }

    fun listActiveTemporalEdges(limit: Int = 60): List<TemporalEdgeModel> {
        val out = mutableListOf<TemporalEdgeModel>()
        readableDatabase.rawQuery(
            "SELECT id, subject, predicate, object_val, valid_at, invalid_at, source_cell_id FROM temporal_edges WHERE invalid_at IS NULL ORDER BY valid_at DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(TemporalEdgeModel(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4), null, c.getString(6)))
            }
        }
        return out
    }

    fun listInvalidatedContradictions(limit: Int = 30): List<TemporalEdgeModel> {
        val out = mutableListOf<TemporalEdgeModel>()
        readableDatabase.rawQuery(
            "SELECT id, subject, predicate, object_val, valid_at, invalid_at, source_cell_id FROM temporal_edges WHERE invalid_at IS NOT NULL ORDER BY invalid_at DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(TemporalEdgeModel(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4), c.getLong(5), c.getString(6)))
            }
        }
        return out
    }

    // --- 4. tombstones ---
    fun addTombstone(id: String, pattern: String, reason: String, createdMs: Long = System.currentTimeMillis()) {
        val cv = ContentValues().apply {
            put("id", id)
            put("pattern", pattern.trim().take(120))
            put("reason", reason.take(240))
            put("created_ms", createdMs)
        }
        writableDatabase.insertWithOnConflict("tombstones", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun listTombstones(limit: Int = 100): List<TombstoneModel> {
        val out = mutableListOf<TombstoneModel>()
        readableDatabase.rawQuery(
            "SELECT id, pattern, reason, created_ms FROM tombstones ORDER BY created_ms DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(TombstoneModel(c.getString(0), c.getString(1), c.getString(2), c.getLong(3)))
            }
        }
        return out
    }

    // --- 5. tom_user_state ---
    fun getTomState(): TomUserStateRow {
        readableDatabase.rawQuery(
            "SELECT energy_level, defensiveness, avoidance_threshold, top_avoided_thing, trust_reserve, agreement_streak, updated_ms FROM tom_user_state WHERE id = 1",
            null,
        ).use { c ->
            if (c.moveToFirst()) {
                return TomUserStateRow(c.getInt(0), c.getDouble(1), c.getDouble(2), c.getString(3), c.getDouble(4), c.getInt(5), c.getLong(6))
            }
        }
        return TomUserStateRow()
    }

    fun saveTomState(state: TomUserStateRow) {
        val cv = ContentValues().apply {
            put("id", 1)
            put("energy_level", state.energyLevel.coerceIn(0, 100))
            put("defensiveness", state.defensiveness.coerceIn(0.0, 1.0))
            put("avoidance_threshold", state.avoidanceThreshold.coerceIn(0.0, 1.0))
            put("top_avoided_thing", state.topAvoidedThing.take(160))
            put("trust_reserve", state.trustReserve.coerceIn(0.0, 1.0))
            put("agreement_streak", state.agreementStreak.coerceAtLeast(0))
            put("updated_ms", state.updatedMs)
        }
        writableDatabase.insertWithOnConflict("tom_user_state", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // --- 6. dmn_thoughts ---
    fun insertDmnThought(row: DmnThoughtRow) {
        val cv = ContentValues().apply {
            put("id", row.id)
            put("topic", row.topic.take(80))
            put("hypothesis", row.hypothesis.take(320))
            put("decision", row.decision)
            put("reclaim_tombstone", row.reclaimTombstone.take(80))
            put("urgency", row.urgency)
            put("snoozed", if (row.snoozed) 1 else 0)
            put("created_ms", row.createdMs)
        }
        writableDatabase.insertWithOnConflict("dmn_thoughts", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun markDmnSnoozed(topic: String) {
        val cv = ContentValues().apply { put("snoozed", 1) }
        writableDatabase.update("dmn_thoughts", cv, "topic = ?", arrayOf(topic))
    }

    fun countReachOutsSince(sinceMs: Long): Int {
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM dmn_thoughts WHERE decision = 'REACH_OUT' AND created_ms >= ?",
            arrayOf(sinceMs.toString()),
        ).use { c -> return if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    fun listRecentDmnThoughts(limit: Int = 20): List<DmnThoughtRow> {
        val out = mutableListOf<DmnThoughtRow>()
        readableDatabase.rawQuery(
            "SELECT id, topic, hypothesis, decision, reclaim_tombstone, urgency, snoozed, created_ms FROM dmn_thoughts ORDER BY created_ms DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(DmnThoughtRow(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4), c.getDouble(5), c.getInt(6) == 1, c.getLong(7)))
            }
        }
        return out
    }

    // --- 7. habituation_traces ---
    fun getHabituation(topicKey: String): HabituationRow? {
        readableDatabase.rawQuery(
            "SELECT topic_key, last_triggered_ms, trace, snooze_count, snooze_until_ms FROM habituation_traces WHERE topic_key = ?",
            arrayOf(topicKey),
        ).use { c ->
            if (c.moveToFirst()) {
                return HabituationRow(c.getString(0), c.getLong(1), c.getDouble(2), c.getInt(3), c.getLong(4))
            }
        }
        return null
    }

    fun upsertHabituation(row: HabituationRow) {
        val cv = ContentValues().apply {
            put("topic_key", row.topicKey.take(80))
            put("last_triggered_ms", row.lastTriggeredMs)
            put("trace", row.trace.coerceIn(0.0, 1.0))
            put("snooze_count", row.snoozeCount.coerceAtLeast(0))
            put("snooze_until_ms", row.snoozeUntilMs)
        }
        writableDatabase.insertWithOnConflict("habituation_traces", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // --- 8. sensory_slots ---
    fun insertSensorySlot(row: SensorySlotRow) {
        val cv = ContentValues().apply {
            put("slot_start_ms", row.slotStartMs)
            put("activity", row.activity.coerceIn(0.0, 1.0))
            put("front_pkg", row.frontPkg.take(120))
            put("non_whitelist_churn", row.nonWhitelistChurn.coerceAtLeast(0))
            put("void_silent_min", row.voidSilentMin.coerceAtLeast(0))
            put("screen_on_min", row.screenOnMin.coerceAtLeast(0))
            put("summary", row.summary.take(240))
        }
        writableDatabase.insertWithOnConflict("sensory_slots", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun listRecentSensorySlots(limit: Int = 48): List<SensorySlotRow> {
        val out = mutableListOf<SensorySlotRow>()
        readableDatabase.rawQuery(
            "SELECT slot_start_ms, activity, front_pkg, non_whitelist_churn, void_silent_min, screen_on_min, summary FROM sensory_slots ORDER BY slot_start_ms DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(SensorySlotRow(c.getLong(0), c.getDouble(1), c.getString(2), c.getInt(3), c.getInt(4), c.getInt(5), c.getString(6)))
            }
        }
        return out
    }

    // --- 9. beliefs (SPARK) ---
    fun upsertBelief(row: SparkBeliefRow) {
        val cv = ContentValues().apply {
            put("id", row.id)
            put("statement", row.statement.take(240))
            put("predicted_valence", row.predictedValence.coerceIn(-1.0, 1.0))
            put("confidence", row.confidence.coerceIn(0.0, 1.0))
            put("centrality", row.centrality.coerceIn(0.0, 1.0))
            put("rigidity", row.rigidity.coerceIn(0.0, 1.0))
            put("evidence_count", row.evidenceCount.coerceAtLeast(0))
            put("updated_ms", row.updatedMs)
        }
        writableDatabase.insertWithOnConflict("beliefs", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun listBeliefs(limit: Int = 40): List<SparkBeliefRow> {
        val out = mutableListOf<SparkBeliefRow>()
        readableDatabase.rawQuery(
            "SELECT id, statement, predicted_valence, confidence, centrality, rigidity, evidence_count, updated_ms FROM beliefs ORDER BY centrality DESC, updated_ms DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(SparkBeliefRow(c.getString(0), c.getString(1), c.getDouble(2), c.getDouble(3), c.getDouble(4), c.getDouble(5), c.getInt(6), c.getLong(7)))
            }
        }
        return out
    }

    // --- 10. process_board (universal orchestrator kernel + v28.5 dossier & constraints) ---
    fun upsertProcess(node: ProcessNode) {
        val cv = ContentValues().apply {
            put("id", node.id)
            put("title", node.title.take(80))
            put("state", node.state.name)
            put("depends_on_id", node.dependsOnId.trim())
            put("deadline_ms", node.deadlineMs)
            put("energy_cost", node.energyCost.coerceIn(1, 3))
            put("exit_proof_spec", node.exitProofSpec.take(180))
            put("receipt_ptr", node.receiptPtr.take(180))
            put("defer_count", node.deferCount.coerceAtLeast(0))
            put("gemini_ticket_id", node.geminiTicketId.take(40))
            put("updated_ms", node.updatedMs)
            put("window_rule", node.windowRule.name)
            put("context_tag", node.contextTag.name)
            put("waiting_for", node.waitingFor.take(48))
            put("follow_up_at_ms", node.followUpAtMs)
            put("dossier_json", node.dossierJson.ifBlank { "{}" }.take(6000))
        }
        writableDatabase.insertWithOnConflict("process_board", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun updateProcessDossier(
        id: String,
        dossierJson: String,
        waitingFor: String? = null,
        followUpAtMs: Long? = null,
        windowRule: TimeWindowRule? = null,
        contextTag: ContextTag? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val cv = ContentValues().apply {
            put("dossier_json", dossierJson.ifBlank { "{}" }.take(6000))
            if (waitingFor != null) put("waiting_for", waitingFor.take(48))
            if (followUpAtMs != null) put("follow_up_at_ms", followUpAtMs)
            if (windowRule != null) put("window_rule", windowRule.name)
            if (contextTag != null) put("context_tag", contextTag.name)
            put("updated_ms", nowMs)
        }
        return writableDatabase.update("process_board", cv, "id = ?", arrayOf(id)) > 0
    }

    fun getProcess(id: String): ProcessNode? {
        readableDatabase.rawQuery(
            "SELECT id, title, state, depends_on_id, deadline_ms, energy_cost, exit_proof_spec, receipt_ptr, defer_count, gemini_ticket_id, updated_ms, window_rule, context_tag, waiting_for, follow_up_at_ms, dossier_json FROM process_board WHERE id = ?",
            arrayOf(id),
        ).use { c ->
            if (c.moveToFirst()) return readProcessRow(c)
        }
        return null
    }

    fun findProcessByTicketId(ticketId: String): ProcessNode? {
        val clean = ticketId.trim()
        if (clean.isEmpty()) return null
        readableDatabase.rawQuery(
            "SELECT id, title, state, depends_on_id, deadline_ms, energy_cost, exit_proof_spec, receipt_ptr, defer_count, gemini_ticket_id, updated_ms, window_rule, context_tag, waiting_for, follow_up_at_ms, dossier_json FROM process_board WHERE gemini_ticket_id = ? LIMIT 1",
            arrayOf(clean),
        ).use { c ->
            if (c.moveToFirst()) return readProcessRow(c)
        }
        return null
    }

    fun listProcesses(includeClosed: Boolean = false): List<ProcessNode> {
        val where = if (includeClosed) "" else "WHERE state NOT IN ('DONE', 'ABANDONED')"
        val out = mutableListOf<ProcessNode>()
        readableDatabase.rawQuery(
            "SELECT id, title, state, depends_on_id, deadline_ms, energy_cost, exit_proof_spec, receipt_ptr, defer_count, gemini_ticket_id, updated_ms, window_rule, context_tag, waiting_for, follow_up_at_ms, dossier_json FROM process_board $where ORDER BY CASE state WHEN 'RUNNING' THEN 0 WHEN 'WAITING_RECEIPT' THEN 1 WHEN 'BLOCKED_GEMINI' THEN 2 WHEN 'READY' THEN 3 ELSE 4 END, CASE WHEN deadline_ms > 0 THEN 0 ELSE 1 END, deadline_ms ASC, updated_ms DESC LIMIT 40",
            null,
        ).use { c ->
            while (c.moveToNext()) out.add(readProcessRow(c))
        }
        return out
    }

    fun updateProcessState(
        id: String,
        state: ProcessState,
        receiptPtr: String? = null,
        deferCount: Int? = null,
        geminiTicketId: String? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val cv = ContentValues().apply {
            put("state", state.name)
            if (receiptPtr != null) put("receipt_ptr", receiptPtr.take(180))
            if (deferCount != null) put("defer_count", deferCount.coerceAtLeast(0))
            if (geminiTicketId != null) put("gemini_ticket_id", geminiTicketId.take(40))
            put("updated_ms", nowMs)
        }
        return writableDatabase.update("process_board", cv, "id = ?", arrayOf(id)) > 0
    }

    private fun readProcessRow(c: android.database.Cursor): ProcessNode = ProcessNode(
        id = c.getString(0),
        title = c.getString(1),
        state = ProcessState.fromCode(c.getString(2)),
        dependsOnId = c.getString(3),
        deadlineMs = c.getLong(4),
        energyCost = c.getInt(5),
        exitProofSpec = c.getString(6),
        receiptPtr = c.getString(7),
        deferCount = c.getInt(8),
        geminiTicketId = c.getString(9),
        updatedMs = c.getLong(10),
        windowRule = TimeWindowRule.fromCode(if (c.columnCount > 11) c.getString(11) else null),
        contextTag = ContextTag.fromCode(if (c.columnCount > 12) c.getString(12) else null),
        waitingFor = if (c.columnCount > 13) c.getString(13).orEmpty() else "",
        followUpAtMs = if (c.columnCount > 14) c.getLong(14) else 0L,
        dossierJson = if (c.columnCount > 15) c.getString(15).orEmpty().ifBlank { "{}" } else "{}",
    )

    // --- 11. thinking_traits (evidence-gated >=2 quotes) ---
    fun recordTraitEvidence(
        dimension: String,
        summary: String,
        quote: String,
        nowMs: Long = System.currentTimeMillis(),
    ): ThinkingTraitRow? {
        val dim = dimension.trim().take(24)
        val q = quote.trim().take(120)
        if (dim.isEmpty() || q.length < 3) return null
        val existing = getThinkingTraitRaw(dim)
        val quotes = (existing?.evidenceQuotes.orEmpty() + q).map { it.trim() }.filter { it.isNotEmpty() }.distinct().takeLast(6)
        val promoted = quotes.size >= 2
        val cleanSum = summary.trim().take(120).ifBlank { existing?.summary.orEmpty() }
        val cv = ContentValues().apply {
            put("dimension", dim)
            put("summary", cleanSum)
            put("evidence_json", AnchorJson.encode(quotes))
            put("evidence_count", quotes.size)
            put("promoted", if (promoted) 1 else 0)
            put("updated_ms", nowMs)
        }
        writableDatabase.insertWithOnConflict("thinking_traits", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        return ThinkingTraitRow(dim, cleanSum, quotes, quotes.size, promoted, nowMs)
    }

    private fun getThinkingTraitRaw(dimension: String): ThinkingTraitRow? {
        readableDatabase.rawQuery(
            "SELECT dimension, summary, evidence_json, evidence_count, promoted, updated_ms FROM thinking_traits WHERE dimension = ?",
            arrayOf(dimension),
        ).use { c ->
            if (c.moveToFirst()) return readTraitRow(c)
        }
        return null
    }

    fun listThinkingTraits(tombstones: List<TombstoneModel> = emptyList()): List<ThinkingTraitRow> {
        val out = mutableListOf<ThinkingTraitRow>()
        readableDatabase.rawQuery(
            "SELECT dimension, summary, evidence_json, evidence_count, promoted, updated_ms FROM thinking_traits ORDER BY promoted DESC, evidence_count DESC, updated_ms DESC LIMIT 20",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val row = readTraitRow(c)
                if (!HippocampusEngramEngine.matchesTombstone("${row.dimension} ${row.summary}", tombstones)) {
                    out.add(row)
                }
            }
        }
        return out
    }

    private fun readTraitRow(c: android.database.Cursor): ThinkingTraitRow {
        val quotes = (runCatching { AnchorJson.parse(c.getString(2)) as? List<*> }.getOrNull().orEmpty())
            .mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
        return ThinkingTraitRow(
            dimension = c.getString(0),
            summary = c.getString(1),
            evidenceQuotes = quotes,
            evidenceCount = c.getInt(3),
            promoted = c.getInt(4) == 1,
            updatedMs = c.getLong(5),
        )
    }

    fun countRecentRecordsSince(table: String, tsCol: String, sinceMs: Long): Int {
        if (table !in CORE_TABLE_NAMES) return 0
        if (tsCol !in setOf("created_ms", "updated_ms", "valid_at", "slot_start_ms")) return 0
        return runCatching {
            readableDatabase.rawQuery(
                "SELECT COUNT(*) FROM $table WHERE $tsCol >= ?",
                arrayOf(sinceMs.toString()),
            ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        }.getOrDefault(0)
    }

    fun tableCount(): Int {
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name NOT LIKE 'android_%'",
            null,
        ).use { c -> return if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    companion object {
        const val DB_NAME = "cognitive_core.sqlite"
        const val DB_VERSION = 2

        val CORE_TABLE_NAMES = listOf(
            "mem_cells", "mem_scenes", "temporal_edges", "tombstones",
            "tom_user_state", "dmn_thoughts", "habituation_traces",
            "sensory_slots", "beliefs", "process_board", "thinking_traits",
        )

        private val ALL_DDL = listOf(
            """CREATE TABLE IF NOT EXISTS mem_cells (
                id TEXT PRIMARY KEY,
                content TEXT NOT NULL,
                source TEXT NOT NULL,
                content_hash TEXT NOT NULL,
                correction_level TEXT NOT NULL DEFAULT 'NONE',
                external_receipt_ptr TEXT NOT NULL DEFAULT '',
                consolidated INTEGER NOT NULL DEFAULT 0,
                created_ms INTEGER NOT NULL
            )""",
            "CREATE INDEX IF NOT EXISTS idx_mem_cells_time ON mem_cells(created_ms DESC)",
            """CREATE TABLE IF NOT EXISTS mem_scenes (
                id TEXT PRIMARY KEY,
                topic TEXT NOT NULL,
                summary TEXT NOT NULL,
                hit_count INTEGER NOT NULL DEFAULT 1,
                pinned INTEGER NOT NULL DEFAULT 0,
                q_value REAL NOT NULL DEFAULT 0.5,
                availability REAL NOT NULL DEFAULT 1.0,
                updated_ms INTEGER NOT NULL
            )""",
            "CREATE INDEX IF NOT EXISTS idx_mem_scenes_rank ON mem_scenes(pinned DESC, hit_count DESC, updated_ms DESC)",
            """CREATE TABLE IF NOT EXISTS temporal_edges (
                id TEXT PRIMARY KEY,
                subject TEXT NOT NULL,
                predicate TEXT NOT NULL,
                object_val TEXT NOT NULL,
                valid_at INTEGER NOT NULL,
                invalid_at INTEGER,
                source_cell_id TEXT NOT NULL DEFAULT ''
            )""",
            "CREATE INDEX IF NOT EXISTS idx_temporal_active ON temporal_edges(subject, predicate, invalid_at)",
            """CREATE TABLE IF NOT EXISTS tombstones (
                id TEXT PRIMARY KEY,
                pattern TEXT NOT NULL,
                reason TEXT NOT NULL DEFAULT '',
                created_ms INTEGER NOT NULL
            )""",
            """CREATE TABLE IF NOT EXISTS tom_user_state (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                energy_level INTEGER NOT NULL DEFAULT 72,
                defensiveness REAL NOT NULL DEFAULT 0.25,
                avoidance_threshold REAL NOT NULL DEFAULT 0.55,
                top_avoided_thing TEXT NOT NULL DEFAULT '',
                trust_reserve REAL NOT NULL DEFAULT 0.72,
                agreement_streak INTEGER NOT NULL DEFAULT 0,
                updated_ms INTEGER NOT NULL
            )""",
            """CREATE TABLE IF NOT EXISTS dmn_thoughts (
                id TEXT PRIMARY KEY,
                topic TEXT NOT NULL,
                hypothesis TEXT NOT NULL,
                decision TEXT NOT NULL,
                reclaim_tombstone TEXT NOT NULL DEFAULT '',
                urgency REAL NOT NULL DEFAULT 0.0,
                snoozed INTEGER NOT NULL DEFAULT 0,
                created_ms INTEGER NOT NULL
            )""",
            "CREATE INDEX IF NOT EXISTS idx_dmn_created ON dmn_thoughts(created_ms DESC)",
            """CREATE TABLE IF NOT EXISTS habituation_traces (
                topic_key TEXT PRIMARY KEY,
                last_triggered_ms INTEGER NOT NULL,
                trace REAL NOT NULL DEFAULT 0.0,
                snooze_count INTEGER NOT NULL DEFAULT 0,
                snooze_until_ms INTEGER NOT NULL DEFAULT 0
            )""",
            """CREATE TABLE IF NOT EXISTS sensory_slots (
                slot_start_ms INTEGER PRIMARY KEY,
                activity REAL NOT NULL DEFAULT 0.0,
                front_pkg TEXT NOT NULL DEFAULT '',
                non_whitelist_churn INTEGER NOT NULL DEFAULT 0,
                void_silent_min INTEGER NOT NULL DEFAULT 0,
                screen_on_min INTEGER NOT NULL DEFAULT 0,
                summary TEXT NOT NULL DEFAULT ''
            )""",
            """CREATE TABLE IF NOT EXISTS beliefs (
                id TEXT PRIMARY KEY,
                statement TEXT NOT NULL,
                predicted_valence REAL NOT NULL DEFAULT 0.0,
                confidence REAL NOT NULL DEFAULT 0.5,
                centrality REAL NOT NULL DEFAULT 0.3,
                rigidity REAL NOT NULL DEFAULT 0.2,
                evidence_count INTEGER NOT NULL DEFAULT 1,
                updated_ms INTEGER NOT NULL
            )""",
            """CREATE TABLE IF NOT EXISTS process_board (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                state TEXT NOT NULL DEFAULT 'READY',
                depends_on_id TEXT NOT NULL DEFAULT '',
                deadline_ms INTEGER NOT NULL DEFAULT 0,
                energy_cost INTEGER NOT NULL DEFAULT 2,
                exit_proof_spec TEXT NOT NULL DEFAULT '',
                receipt_ptr TEXT NOT NULL DEFAULT '',
                defer_count INTEGER NOT NULL DEFAULT 0,
                gemini_ticket_id TEXT NOT NULL DEFAULT '',
                updated_ms INTEGER NOT NULL,
                window_rule TEXT NOT NULL DEFAULT 'ANYTIME',
                context_tag TEXT NOT NULL DEFAULT 'ANY',
                waiting_for TEXT NOT NULL DEFAULT '',
                follow_up_at_ms INTEGER NOT NULL DEFAULT 0,
                dossier_json TEXT NOT NULL DEFAULT '{}'
            )""",
            "CREATE INDEX IF NOT EXISTS idx_process_state ON process_board(state, deadline_ms)",
            """CREATE TABLE IF NOT EXISTS thinking_traits (
                dimension TEXT PRIMARY KEY,
                summary TEXT NOT NULL DEFAULT '',
                evidence_json TEXT NOT NULL DEFAULT '[]',
                evidence_count INTEGER NOT NULL DEFAULT 0,
                promoted INTEGER NOT NULL DEFAULT 0,
                updated_ms INTEGER NOT NULL
            )""",
        )

        @Volatile private var instance: CognitiveCoreDb? = null

        fun get(context: Context): CognitiveCoreDb =
            instance ?: synchronized(this) {
                instance ?: CognitiveCoreDb(context).also { instance = it }
            }
    }
}
