package io.github.ccch1mneyyy.dsh_app.fish.anchor.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ConvergentVerdictEngine
import java.text.SimpleDateFormat
import java.util.*

data class MatterRow(
    val id: String,
    val lane: String, // MAINLINE | CHORE
    val category: String = "CORE_GOAL", // CORE_GOAL | TOOL_MOD | LIFE
    val title: String, val stage: String = "", val nextStep: String = "", val boundPkg: String = "", val dueMs: Long = 0L,
    val lastTouchedMs: Long, val decayScore: Double = 0.0, val progressSlots: Int = 0, val weeklyQuotaPct: Int = 0,
    val failStreak: Int = 0, val dossierJson: String = "{}", val ladderJson: String = "{}",
    val status: String = "ACTIVE", // ACTIVE | BLOCKED | DONE
    val createdMs: Long, val updatedMs: Long,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "id" to id, "lane" to lane, "category" to category, "title" to title, "stage" to stage, "nextStep" to nextStep,
        "boundPkg" to boundPkg, "dueMs" to dueMs, "lastTouchedMs" to lastTouchedMs, "decayScore" to decayScore,
        "progressSlots" to progressSlots, "weeklyQuotaPct" to weeklyQuotaPct, "failStreak" to failStreak,
        "dossierJson" to dossierJson, "ladderJson" to ladderJson, "status" to status, "createdMs" to createdMs,
        "updatedMs" to updatedMs,
    )
}

data class FragmentRow(
    val id: String,
    val matterId: String?, // NULL == INBOX
    val source: String, // voice | notif | echo_flaw | user_note | slot_receipt | quiz_wrong | obsidian_sync
    val externalUid: String? = null, val summary: String, val rawContent: String = "", val isResolved: Boolean = false,
    val dueMs: Long = 0L, val intervalDays: Int = 1, val reps: Int = 0,
    val syncState: String = "LOCAL", // LOCAL | PENDING_AI | SYNCED
    val obsidianPath: String = "", val createdMs: Long,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "id" to id, "matterId" to matterId, "source" to source, "externalUid" to externalUid, "summary" to summary,
        "rawContent" to rawContent, "isResolved" to isResolved, "dueMs" to dueMs, "intervalDays" to intervalDays, "reps" to reps,
        "syncState" to syncState, "obsidianPath" to obsidianPath, "createdMs" to createdMs,
    )
}

data class ActiveSlotRow(
    val id: Int = 1, val matterId: String? = null,
    val slotMode: String = "MAINLINE_SLICE", // MAINLINE_SLICE | CHORE_BATCH | FIX_5M
    val postureMode: String = "LIVE_DESK", // LIVE_DESK | OUTDOOR_VOICE | SILENT_SINGLE_APP | CHORE_BATCH
    val tierKind: String = "FULL_10M", // MICRO_3M | FULL_10M | CONVERGE_5M
    val title: String = "", val boundPkg: String = "", val durationMin: Int = 15, val verifyHint: String = "",
    val endBookmark: String = "",
    val status: String = "IDLE", // IDLE | RUNNING | VERIFYING | DONE
    val retryCount: Int = 0,
    val verdictTier: String = "", // "" | PASS | CONVERGE | RETRY | CHAT_ONLY | MICRO_SAVED
    val startedMs: Long = 0L, val endsMs: Long = 0L,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "id" to id, "matterId" to matterId, "slotMode" to slotMode, "postureMode" to postureMode, "tierKind" to tierKind,
        "title" to title, "boundPkg" to boundPkg, "durationMin" to durationMin, "verifyHint" to verifyHint,
        "endBookmark" to endBookmark, "status" to status, "retryCount" to retryCount, "verdictTier" to verdictTier,
        "startedMs" to startedMs, "endsMs" to endsMs,
    )
}

data class PingPongRow(
    val id: String, val dayKey: String, val sessionId: String = "default", val sessionTitle: String = "", val matterId: String? = null,
    val role: String, // user | assistant | system
    val content: String, val actionCardsJson: String = "[]", val isCollapsed: Boolean = false, val syncState: String = "LOCAL",
    val createdMs: Long,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "id" to id, "dayKey" to dayKey, "sessionId" to sessionId, "sessionTitle" to sessionTitle, "matterId" to matterId,
        "role" to role, "content" to content, "actionCardsJson" to actionCardsJson, "isCollapsed" to isCollapsed,
        "syncState" to syncState, "createdMs" to createdMs,
    )
}

data class ChatSessionSummary(
    val sessionId: String, val sessionTitle: String, val matterId: String?, val isCollapsed: Boolean, val msgCount: Int,
    val lastMs: Long,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "sessionId" to sessionId, "sessionTitle" to sessionTitle, "matterId" to matterId, "isCollapsed" to isCollapsed,
        "msgCount" to msgCount, "lastMs" to lastMs,
    )
}

/**
 * Companion Next v27.1 Single Data Spine: strictly 4 SQLite tables (`DB_VERSION = 2`).
 * Supports partitioned conversations, 3-field FSRS, achievement receipts, dossier JSON, and offline sync queue.
 */
class NextDb private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext ?: context, DB_NAME, null, DB_VERSION) {

    init {
        runCatching { setWriteAheadLoggingEnabled(true) }
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        runCatching { db.setForeignKeyConstraintsEnabled(true) }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(SQL_CREATE_MATTERS)
        db.execSQL(SQL_IDX_MATTERS)
        db.execSQL(SQL_TRG_MAINLINE_INSERT)
        db.execSQL(SQL_TRG_MAINLINE_UPDATE)

        db.execSQL(SQL_CREATE_FRAGMENTS)
        db.execSQL(SQL_IDX_FRAGMENTS)
        db.execSQL(SQL_IDX_FRAGMENTS_DEDUP)
        db.execSQL(SQL_IDX_FRAGMENTS_FSRS)
        db.execSQL(SQL_IDX_FRAGMENTS_SYNC)

        db.execSQL(SQL_CREATE_ACTIVE_SLOT)

        db.execSQL(SQL_CREATE_PINGPONG)
        db.execSQL(SQL_IDX_PINGPONG)
        db.execSQL(SQL_IDX_PINGPONG_SESSION)

        db.execSQL(
            "INSERT OR IGNORE INTO active_slot (id, slot_mode, posture_mode, tier_kind, title, duration_min, status, retry_count, started_ms, ends_ms) VALUES (1, 'MAINLINE_SLICE', 'LIVE_DESK', 'FULL_10M', '', 15, 'IDLE', 0, 0, 0)",
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) migrateV1ToV2(db)
        if (oldVersion < 3) migrateV2ToV3(db)
        if (oldVersion < 4) migrateV3ToV4(db)
    }

    private fun migrateV3ToV4(db: SQLiteDatabase) {
        db.execSQL("PRAGMA foreign_keys = OFF")
        db.beginTransaction()
        try {
            db.execSQL("DROP TABLE IF EXISTS matter_fragments_v4")
            db.execSQL(SQL_CREATE_FRAGMENTS.replace("IF NOT EXISTS matter_fragments", "matter_fragments_v4"))
            db.execSQL(
                """INSERT INTO matter_fragments_v4 (id,matter_id,source,external_uid,summary,raw_content,is_resolved,due_ms,interval_days,reps,sync_state,obsidian_path,created_ms)
                   SELECT id,matter_id,CASE WHEN source IN ('voice','notif','echo_flaw','user_note','slot_receipt','quiz_wrong','obsidian_sync','diary_entry','micro_ping','auto_capture','parking_lot','schedule_log') THEN source ELSE 'user_note' END,
                   external_uid,summary,raw_content,is_resolved,due_ms,interval_days,reps,sync_state,obsidian_path,created_ms FROM matter_fragments""",
            )
            db.execSQL("DROP TABLE matter_fragments")
            db.execSQL("ALTER TABLE matter_fragments_v4 RENAME TO matter_fragments")
            db.execSQL(SQL_IDX_FRAGMENTS); db.execSQL(SQL_IDX_FRAGMENTS_DEDUP); db.execSQL(SQL_IDX_FRAGMENTS_FSRS); db.execSQL(SQL_IDX_FRAGMENTS_SYNC)
            db.setTransactionSuccessful()
        } finally { db.endTransaction(); db.execSQL("PRAGMA foreign_keys = ON") }
    }

    private fun migrateV2ToV3(db: SQLiteDatabase) {
        db.execSQL("PRAGMA foreign_keys = OFF")
        db.beginTransaction()
        try {
            db.execSQL("DROP TABLE IF EXISTS matter_fragments_v3")
            db.execSQL(SQL_CREATE_FRAGMENTS.replace("IF NOT EXISTS matter_fragments", "matter_fragments_v3"))
            db.execSQL(
                """
                INSERT INTO matter_fragments_v3
                    (id, matter_id, source, external_uid, summary, raw_content, is_resolved, due_ms, interval_days, reps, sync_state, obsidian_path, created_ms)
                SELECT
                    id, matter_id,
                    CASE WHEN source IN ('voice','notif','echo_flaw','user_note','slot_receipt','quiz_wrong','obsidian_sync','diary_entry','micro_ping') THEN source ELSE 'user_note' END,
                    external_uid, summary, raw_content, is_resolved, due_ms, interval_days, reps, sync_state, obsidian_path, created_ms
                FROM matter_fragments
                """.trimIndent(),
            )
            db.execSQL("DROP TABLE matter_fragments")
            db.execSQL("ALTER TABLE matter_fragments_v3 RENAME TO matter_fragments")
            db.execSQL(SQL_IDX_FRAGMENTS)
            db.execSQL(SQL_IDX_FRAGMENTS_DEDUP)
            db.execSQL(SQL_IDX_FRAGMENTS_FSRS)
            db.execSQL(SQL_IDX_FRAGMENTS_SYNC)

            db.execSQL("DROP TABLE IF EXISTS active_slot_v3")
            db.execSQL(SQL_CREATE_ACTIVE_SLOT.replace("IF NOT EXISTS active_slot", "active_slot_v3"))
            db.execSQL(
                """
                INSERT INTO active_slot_v3
                    (id, matter_id, slot_mode, posture_mode, tier_kind, title, bound_pkg, duration_min, verify_hint, end_bookmark, status, retry_count, verdict_tier, started_ms, ends_ms)
                SELECT
                    id, matter_id, slot_mode, posture_mode, tier_kind, title, bound_pkg,
                    CASE WHEN duration_min < 2 THEN 2 WHEN duration_min > 60 THEN 60 ELSE duration_min END,
                    verify_hint, end_bookmark, status, retry_count, verdict_tier, started_ms, ends_ms
                FROM active_slot WHERE id = 1
                """.trimIndent(),
            )
            db.execSQL("DROP TABLE active_slot")
            db.execSQL("ALTER TABLE active_slot_v3 RENAME TO active_slot")
            db.execSQL(
                "INSERT OR IGNORE INTO active_slot (id, slot_mode, posture_mode, tier_kind, title, duration_min, status, retry_count, started_ms, ends_ms) VALUES (1, 'MAINLINE_SLICE', 'LIVE_DESK', 'FULL_10M', '', 15, 'IDLE', 0, 0, 0)",
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
            db.execSQL("PRAGMA foreign_keys = ON")
        }
    }

    /** Seeds the single #1 mainline campaign 【找工作】 only when the matters table is completely empty. */
    fun seedDefaultMainlineIfEmpty(nowMs: Long = System.currentTimeMillis()) {
        val count = readableDatabase.rawQuery("SELECT COUNT(*) FROM matters", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        if (count > 0) return
        upsertMatter(
            MatterRow(
                id = "m_job_hunt", lane = "MAINLINE", category = "CORE_GOAL", title = "找工作", stage = "拆解JD与简历证据",
                nextStep = "挑 1 个目标岗位 JD 标出 3 条硬要求", boundPkg = "com.hpbr.bosszhipin", lastTouchedMs = nowMs, decayScore = 55.0,
                weeklyQuotaPct = 70, status = "ACTIVE", createdMs = nowMs, updatedMs = nowMs,
            ),
        )
    }

    fun getDiaryEntry(dayKey: String): FragmentRow? {
        readableDatabase.rawQuery(
            "SELECT * FROM matter_fragments WHERE source = 'diary_entry' AND external_uid = ? LIMIT 1",
            arrayOf("diary_$dayKey"),
        ).use { c -> return if (c.moveToFirst()) readFragment(c) else null }
    }

    fun listDiaryEntriesForMonth(yearMonthPrefix: String): List<FragmentRow> {
        val out = ArrayList<FragmentRow>()
        readableDatabase.rawQuery(
            "SELECT * FROM matter_fragments WHERE source = 'diary_entry' AND external_uid LIKE ? ORDER BY created_ms DESC",
            arrayOf("diary_${yearMonthPrefix}%"),
        ).use { c -> while (c.moveToNext()) out.add(readFragment(c)) }
        return out
    }

    fun listPendingDiaryEntries(limit: Int = 10): List<FragmentRow> {
        val out = ArrayList<FragmentRow>()
        readableDatabase.rawQuery(
            "SELECT * FROM matter_fragments WHERE source = 'diary_entry' AND sync_state = 'PENDING_AI' ORDER BY created_ms ASC LIMIT ?",
            arrayOf(limit.coerceIn(1, 30).toString()),
        ).use { c -> while (c.moveToNext()) out.add(readFragment(c)) }
        return out
    }

    fun listAchievementCountsByDay(yearMonthPrefix: String): Map<String, Int> {
        val startMs = dayStartMs("${yearMonthPrefix}-01")
        val endMs = startMs + 32L * 86_400_000L
        val counts = LinkedHashMap<String, Int>()
        readableDatabase.rawQuery(
            "SELECT created_ms FROM matter_fragments WHERE source IN ('slot_receipt', 'micro_ping') AND created_ms >= ? AND created_ms < ?",
            arrayOf(startMs.toString(), endMs.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val k = todayKey(c.getLong(0))
                if (k.startsWith(yearMonthPrefix)) counts[k] = (counts[k] ?: 0) + 1
            }
        }
        return counts
    }

    fun listDayTimeline(dayKey: String): List<FragmentRow> {
        val start = dayStartMs(dayKey)
        val end = start + 86_400_000L
        val out = ArrayList<FragmentRow>()
        readableDatabase.rawQuery(
            "SELECT * FROM matter_fragments WHERE source IN ('slot_receipt', 'micro_ping', 'diary_entry') AND created_ms >= ? AND created_ms < ? ORDER BY created_ms DESC LIMIT 40",
            arrayOf(start.toString(), end.toString()),
        ).use { c -> while (c.moveToNext()) out.add(readFragment(c)) }
        return out
    }

    private fun existingColumns(db: SQLiteDatabase, table: String): Set<String> {
        val cols = HashSet<String>()
        db.rawQuery("PRAGMA table_info($table)", null).use { c ->
            val idx = c.getColumnIndex("name")
            while (c.moveToNext()) if (idx >= 0) cols.add(c.getString(idx))
        }
        return cols
    }

    private fun migrateV1ToV2(db: SQLiteDatabase) {
        db.execSQL("PRAGMA foreign_keys = OFF")
        db.beginTransaction()
        try {
            // 1. matters: additive columns
            val mCols = existingColumns(db, "matters")
            if ("fail_streak" !in mCols) db.execSQL("ALTER TABLE matters ADD COLUMN fail_streak INTEGER NOT NULL DEFAULT 0")
            if ("dossier_json" !in mCols) db.execSQL("ALTER TABLE matters ADD COLUMN dossier_json TEXT NOT NULL DEFAULT '{}'")
            if ("ladder_json" !in mCols) db.execSQL("ALTER TABLE matters ADD COLUMN ladder_json TEXT NOT NULL DEFAULT '{}'")

            // 2. matter_fragments: rebuild for expanded CHECK constraints (maps legacy agent_r_api -> user_note)
            db.execSQL("DROP TABLE IF EXISTS matter_fragments_v2")
            db.execSQL(SQL_CREATE_FRAGMENTS.replace("IF NOT EXISTS matter_fragments", "matter_fragments_v2"))
            db.execSQL(
                """
                INSERT INTO matter_fragments_v2
                    (id, matter_id, source, external_uid, summary, raw_content, is_resolved, due_ms, interval_days, reps, sync_state, obsidian_path, created_ms)
                SELECT
                    id, matter_id,
                    CASE WHEN source = 'agent_r_api' THEN 'user_note' WHEN source IN ('voice','notif','echo_flaw','user_note','slot_receipt','quiz_wrong','obsidian_sync') THEN source ELSE 'user_note' END,
                    external_uid, summary, raw_content, is_resolved, 0, 1, 0, 'LOCAL', '', created_ms
                FROM matter_fragments
                """.trimIndent(),
            )
            db.execSQL("DROP TABLE matter_fragments")
            db.execSQL("ALTER TABLE matter_fragments_v2 RENAME TO matter_fragments")
            db.execSQL(SQL_IDX_FRAGMENTS)
            db.execSQL(SQL_IDX_FRAGMENTS_DEDUP)
            db.execSQL(SQL_IDX_FRAGMENTS_FSRS)
            db.execSQL(SQL_IDX_FRAGMENTS_SYNC)

            // 3. active_slot: rebuild for posture_mode / tier_kind / end_bookmark / verdict tiers
            db.execSQL("DROP TABLE IF EXISTS active_slot_v2")
            db.execSQL(SQL_CREATE_ACTIVE_SLOT.replace("IF NOT EXISTS active_slot", "active_slot_v2"))
            db.execSQL(
                """
                INSERT INTO active_slot_v2
                    (id, matter_id, slot_mode, posture_mode, tier_kind, title, bound_pkg, duration_min, verify_hint, end_bookmark, status, retry_count, verdict_tier, started_ms, ends_ms)
                SELECT
                    1, matter_id,
                    CASE WHEN slot_mode IN ('MAINLINE_SLICE','CHORE_BATCH','FIX_5M') THEN slot_mode ELSE 'MAINLINE_SLICE' END,
                    'LIVE_DESK',
                    CASE WHEN duration_min < 10 THEN 'MICRO_3M' ELSE 'FULL_10M' END,
                    title, bound_pkg,
                    CASE WHEN duration_min < 2 THEN 2 WHEN duration_min > 30 THEN 30 ELSE duration_min END,
                    verify_hint, '', status,
                    CASE WHEN retry_count > 1 THEN 1 ELSE 0 END,
                    verdict_tier, started_ms, ends_ms
                FROM active_slot WHERE id = 1
                """.trimIndent(),
            )
            db.execSQL("DROP TABLE active_slot")
            db.execSQL("ALTER TABLE active_slot_v2 RENAME TO active_slot")
            db.execSQL(
                "INSERT OR IGNORE INTO active_slot (id, slot_mode, posture_mode, tier_kind, title, duration_min, status, retry_count, started_ms, ends_ms) VALUES (1, 'MAINLINE_SLICE', 'LIVE_DESK', 'FULL_10M', '', 15, 'IDLE', 0, 0, 0)",
            )

            // 4. pingpong_threads: additive session columns, collapse legacy threads
            val pCols = existingColumns(db, "pingpong_threads")
            if ("session_id" !in pCols) db.execSQL("ALTER TABLE pingpong_threads ADD COLUMN session_id TEXT NOT NULL DEFAULT 'default'")
            if ("session_title" !in pCols) db.execSQL("ALTER TABLE pingpong_threads ADD COLUMN session_title TEXT NOT NULL DEFAULT ''")
            if ("is_collapsed" !in pCols) db.execSQL("ALTER TABLE pingpong_threads ADD COLUMN is_collapsed INTEGER NOT NULL DEFAULT 0")
            if ("sync_state" !in pCols) db.execSQL("ALTER TABLE pingpong_threads ADD COLUMN sync_state TEXT NOT NULL DEFAULT 'LOCAL'")
            db.execSQL("UPDATE pingpong_threads SET session_id = 'legacy_' || day_key, is_collapsed = 1 WHERE session_id = 'default'")
            db.execSQL(SQL_IDX_PINGPONG)
            db.execSQL(SQL_IDX_PINGPONG_SESSION)

            db.execSQL(SQL_TRG_MAINLINE_INSERT)
            db.execSQL(SQL_TRG_MAINLINE_UPDATE)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
            db.execSQL("PRAGMA foreign_keys = ON")
        }
    }

    // ── Matters CRUD ───────────────────────────────────────────────────────────
    fun listMatters(lane: String? = null, includeDone: Boolean = false): List<MatterRow> {
        val whereParts = ArrayList<String>()
        val args = ArrayList<String>()
        if (!lane.isNullOrBlank()) {
            whereParts.add("lane = ?")
            args.add(lane)
        }
        if (!includeDone) whereParts.add("status != 'DONE'")
        val whereSql = if (whereParts.isEmpty()) "" else "WHERE ${whereParts.joinToString(" AND ")}"
        val out = ArrayList<MatterRow>()
        readableDatabase.rawQuery(
            "SELECT * FROM matters $whereSql ORDER BY CASE lane WHEN 'MAINLINE' THEN 0 ELSE 1 END, decay_score DESC, due_ms ASC, last_touched_ms ASC",
            args.toTypedArray(),
        ).use { c -> while (c.moveToNext()) out.add(readMatter(c)) }
        return out
    }

    fun getMatter(id: String): MatterRow? {
        readableDatabase.rawQuery("SELECT * FROM matters WHERE id = ?", arrayOf(id)).use { c ->
            return if (c.moveToFirst()) readMatter(c) else null
        }
    }

    fun upsertMatter(row: MatterRow) {
        val safeQuota = if (row.category == "TOOL_MOD") row.weeklyQuotaPct.coerceIn(0, 15) else row.weeklyQuotaPct.coerceIn(0, 100)
        val cv = ContentValues().apply {
            put("id", row.id); put("lane", row.lane); put("category", row.category)
            put("title", row.title.trim().take(28))
            put("stage", row.stage.trim().take(40))
            put("next_step", row.nextStep.trim().take(120))
            put("bound_pkg", row.boundPkg.trim())
            put("due_ms", row.dueMs); put("last_touched_ms", row.lastTouchedMs)
            put("decay_score", row.decayScore.coerceIn(0.0, 100.0))
            put("progress_slots", row.progressSlots.coerceAtLeast(0))
            put("weekly_quota_pct", safeQuota)
            put("fail_streak", row.failStreak.coerceAtLeast(0))
            put("dossier_json", row.dossierJson.ifBlank { "{}" })
            put("ladder_json", row.ladderJson.ifBlank { "{}" })
            put("status", row.status); put("created_ms", row.createdMs); put("updated_ms", row.updatedMs)
        }
        val existing = getMatter(row.id)
        if (existing == null) writableDatabase.insertOrThrow("matters", null, cv)
        else writableDatabase.update("matters", cv, "id = ?", arrayOf(row.id))
    }

    fun updateMatterDecay(id: String, decayScore: Double, nowMs: Long = System.currentTimeMillis()) {
        writableDatabase.update(
            "matters",
            ContentValues().apply { put("decay_score", decayScore.coerceIn(0.0, 100.0)); put("updated_ms", nowMs) },
            "id = ?",
            arrayOf(id),
        )
    }

    fun touchMatterProgress(id: String, nextStepOverride: String? = null, addSlot: Int = 1, nowMs: Long = System.currentTimeMillis()) {
        val cur = getMatter(id) ?: return
        val cv = ContentValues().apply {
            put("last_touched_ms", nowMs)
            put("progress_slots", (cur.progressSlots + addSlot).coerceAtLeast(0))
            if (!nextStepOverride.isNullOrBlank()) put("next_step", nextStepOverride.trim().take(120))
            put("updated_ms", nowMs)
        }
        writableDatabase.update("matters", cv, "id = ?", arrayOf(id))
    }

    fun bumpMatterFailStreak(id: String, nowMs: Long = System.currentTimeMillis()): Int {
        val cur = getMatter(id) ?: return 0
        val next = cur.failStreak + 1
        val cv = ContentValues().apply {
            put("fail_streak", next)
            if (next >= 2 && cur.lane == "MAINLINE") put("status", "BLOCKED")
            put("updated_ms", nowMs)
        }
        writableDatabase.update("matters", cv, "id = ?", arrayOf(id))
        return next
    }

    fun resetMatterFailStreak(id: String, nowMs: Long = System.currentTimeMillis()) {
        val cur = getMatter(id) ?: return
        val cv = ContentValues().apply {
            put("fail_streak", 0)
            if (cur.status == "BLOCKED") put("status", "ACTIVE")
            put("updated_ms", nowMs)
        }
        writableDatabase.update("matters", cv, "id = ?", arrayOf(id))
    }

    fun updateMatterMetaJson(id: String, dossierJson: String? = null, ladderJson: String? = null) {
        val cv = ContentValues().apply {
            if (dossierJson != null) put("dossier_json", dossierJson.ifBlank { "{}" })
            if (ladderJson != null) put("ladder_json", ladderJson.ifBlank { "{}" })
            put("updated_ms", System.currentTimeMillis())
        }
        writableDatabase.update("matters", cv, "id = ?", arrayOf(id))
    }

    fun setMatterStatus(id: String, status: String, nowMs: Long = System.currentTimeMillis()) {
        writableDatabase.update("matters", ContentValues().apply { put("status", status); put("updated_ms", nowMs) }, "id = ?", arrayOf(id))
    }

    fun countWeeklyToolModSharePct(): Int {
        val all = listMatters(lane = "MAINLINE", includeDone = true)
        val total = all.sumOf { it.progressSlots }
        if (total <= 0) return 0
        val tool = all.filter { it.category == "TOOL_MOD" }.sumOf { it.progressSlots }
        return ((tool * 100.0) / total).toInt().coerceIn(0, 100)
    }

    // ── Matter Fragments, Receipts, FSRS & Offline Queue ──────────────────────
    fun insertFragmentIgnoreDup(row: FragmentRow): Boolean {
        val safeSrc = if (row.source in VALID_FRAGMENT_SOURCES) row.source else "user_note"
        val cv = ContentValues().apply {
            put("id", row.id.ifBlank { "f_${UUID.randomUUID().toString().take(10)}" })
            if (row.matterId.isNullOrBlank()) putNull("matter_id") else put("matter_id", row.matterId)
            put("source", safeSrc)
            if (row.externalUid.isNullOrBlank()) putNull("external_uid") else put("external_uid", row.externalUid.trim())
            put("summary", row.summary.trim().take(180))
            put("raw_content", row.rawContent.take(8000))
            put("is_resolved", if (row.isResolved) 1 else 0)
            put("due_ms", row.dueMs)
            put("interval_days", row.intervalDays.coerceAtLeast(1))
            put("reps", row.reps.coerceAtLeast(0))
            put("sync_state", row.syncState.takeIf { it in setOf("LOCAL", "PENDING_AI", "SYNCED") } ?: "LOCAL")
            put("obsidian_path", row.obsidianPath); put("created_ms", row.createdMs)
        }
        return writableDatabase.insertWithOnConflict("matter_fragments", null, cv, SQLiteDatabase.CONFLICT_IGNORE) != -1L
    }

    fun listFragments(
        matterId: String? = null,
        onlyInbox: Boolean = false,
        source: String? = null,
        onlyUnresolved: Boolean = false,
        limit: Int = 50,
    ): List<FragmentRow> {
        val where = ArrayList<String>()
        val args = ArrayList<String>()
        if (onlyInbox) where.add("matter_id IS NULL AND source != 'slot_receipt'")
        else if (!matterId.isNullOrBlank()) { where.add("matter_id = ?"); args.add(matterId) }
        if (!source.isNullOrBlank()) { where.add("source = ?"); args.add(source) }
        if (onlyUnresolved) where.add("is_resolved = 0")
        val whereSql = if (where.isEmpty()) "" else "WHERE ${where.joinToString(" AND ")}"
        val out = ArrayList<FragmentRow>()
        readableDatabase.rawQuery(
            "SELECT * FROM matter_fragments $whereSql ORDER BY created_ms DESC LIMIT ?",
            (args + limit.coerceIn(1, 200).toString()).toTypedArray(),
        ).use { c -> while (c.moveToNext()) out.add(readFragment(c)) }
        return out
    }

    fun listTodayAchievements(dayKey: String = todayKey()): List<FragmentRow> {
        val start = dayStartMs(dayKey)
        val end = start + 86_400_000L
        val out = ArrayList<FragmentRow>()
        readableDatabase.rawQuery(
            "SELECT * FROM matter_fragments WHERE source IN ('slot_receipt', 'auto_capture') AND created_ms >= ? AND created_ms < ? ORDER BY created_ms DESC LIMIT 40",
            arrayOf(start.toString(), end.toString()),
        ).use { c -> while (c.moveToNext()) out.add(readFragment(c)) }
        return out
    }

    fun listTodayAutoCaptures(dayKey: String = todayKey(), limit: Int = 10): List<FragmentRow> {
        val start = dayStartMs(dayKey); val end = start + 86_400_000L
        val out = ArrayList<FragmentRow>()
        readableDatabase.rawQuery(
            "SELECT * FROM matter_fragments WHERE source = 'auto_capture' AND created_ms >= ? AND created_ms < ? ORDER BY created_ms DESC LIMIT ?",
            arrayOf(start.toString(), end.toString(), limit.coerceIn(1, 30).toString()),
        ).use { c -> while (c.moveToNext()) out.add(readFragment(c)) }
        return out
    }

    fun listPendingParkingLot(limit: Int = 20): List<FragmentRow> =
        listFragments(source = "parking_lot", onlyUnresolved = true, limit = limit)

    fun listBookmarkHistory(matterId: String, limit: Int = 8): List<FragmentRow> =
        listFragments(matterId = matterId, source = "slot_receipt", limit = limit)

    fun listDueFsrsFragments(nowMs: Long = System.currentTimeMillis(), limit: Int = 10): List<FragmentRow> {
        val out = ArrayList<FragmentRow>()
        readableDatabase.rawQuery(
            "SELECT * FROM matter_fragments WHERE source IN ('echo_flaw', 'quiz_wrong') AND (due_ms <= ? OR due_ms = 0) AND is_resolved = 0 ORDER BY due_ms ASC, created_ms DESC LIMIT ?",
            arrayOf(nowMs.toString(), limit.coerceIn(1, 30).toString()),
        ).use { c -> while (c.moveToNext()) out.add(readFragment(c)) }
        return out
    }

    fun recordFsrsReview(fragmentId: String, rating: String, nowMs: Long = System.currentTimeMillis()) {
        val cur = readableDatabase.rawQuery("SELECT * FROM matter_fragments WHERE id = ?", arrayOf(fragmentId))
            .use { c -> if (c.moveToFirst()) readFragment(c) else null } ?: return
        val (due, interval, reps) = ConvergentVerdictEngine.nextFsrsSchedule(cur.intervalDays, cur.reps, rating, nowMs)
        val cv = ContentValues().apply {
            put("due_ms", due); put("interval_days", interval); put("reps", reps)
            if (rating.equals("EASY", true) && reps >= 2) put("is_resolved", 1)
        }
        writableDatabase.update("matter_fragments", cv, "id = ?", arrayOf(fragmentId))
    }

    fun listPendingAiFragments(limit: Int = 15): List<FragmentRow> {
        val out = ArrayList<FragmentRow>()
        readableDatabase.rawQuery(
            "SELECT * FROM matter_fragments WHERE sync_state = 'PENDING_AI' ORDER BY created_ms ASC LIMIT ?",
            arrayOf(limit.coerceIn(1, 50).toString()),
        ).use { c -> while (c.moveToNext()) out.add(readFragment(c)) }
        return out
    }

    fun markFragmentSyncState(id: String, state: String, obsidianPath: String? = null) {
        val cv = ContentValues().apply {
            put("sync_state", state)
            if (obsidianPath != null) put("obsidian_path", obsidianPath)
        }
        writableDatabase.update("matter_fragments", cv, "id = ?", arrayOf(id))
    }

    fun reassignFragment(fragmentId: String, matterId: String?, summaryOverride: String? = null) {
        val cv = ContentValues().apply {
            if (matterId.isNullOrBlank()) putNull("matter_id") else put("matter_id", matterId)
            if (!summaryOverride.isNullOrBlank()) put("summary", summaryOverride.trim().take(180))
            put("sync_state", "SYNCED")
        }
        writableDatabase.update("matter_fragments", cv, "id = ?", arrayOf(fragmentId))
    }

    fun deleteFragment(fragmentId: String): Boolean =
        writableDatabase.delete("matter_fragments", "id = ?", arrayOf(fragmentId)) > 0

    fun hasFragmentSummary(matterId: String, summary: String): Boolean = hasNormalizedFragmentSummary(matterId, summary)

    fun hasNormalizedFragmentSummary(matterId: String, summary: String): Boolean {
        val target = normalizeScoutKey(summary)
        if (target.isEmpty()) return false
        readableDatabase.rawQuery(
            "SELECT summary FROM matter_fragments WHERE matter_id = ?",
            arrayOf(matterId),
        ).use { c ->
            while (c.moveToNext()) { if (normalizeScoutKey(c.getString(0).orEmpty()) == target) return true }
        }
        return false
    }

    fun sanitizePollutedFragments(db: SQLiteDatabase = writableDatabase): Int {
        var removed = 0
        val clauses = POLLUTION_MARKERS.joinToString(" OR ") { "summary LIKE ? OR raw_content LIKE ?" }
        val args = POLLUTION_MARKERS.flatMap { listOf("%$it%", "%$it%") }.toTypedArray()
        removed += db.delete("matter_fragments", clauses, args)
        val seen = HashSet<String>()
        val dupIds = ArrayList<String>()
        db.rawQuery(
            "SELECT id, matter_id, summary FROM matter_fragments WHERE summary LIKE '待查%' ORDER BY created_ms ASC",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val mid = if (c.isNull(1)) "" else c.getString(1).orEmpty()
                val key = "$mid|${normalizeScoutKey(c.getString(2).orEmpty())}"
                if (!seen.add(key)) dupIds.add(id)
            }
        }
        dupIds.forEach { removed += db.delete("matter_fragments", "id = ?", arrayOf(it)) }
        return removed
    }

    fun countValidationErrorPollution(): Int {
        val clauses = POLLUTION_MARKERS.joinToString(" OR ") { "summary LIKE ?" }
        val args = POLLUTION_MARKERS.map { "%$it%" }.toTypedArray()
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM matter_fragments WHERE source IN ('echo_flaw', 'quiz_wrong', 'user_note') AND ($clauses)",
            args,
        ).use { c -> return if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    fun purgeValidationErrorPollution(): Int {
        val clauses = POLLUTION_MARKERS.joinToString(" OR ") { "summary LIKE ?" }
        val args = POLLUTION_MARKERS.map { "%$it%" }.toTypedArray()
        return writableDatabase.delete(
            "matter_fragments",
            "source IN ('echo_flaw', 'quiz_wrong', 'user_note') AND ($clauses)",
            args,
        )
    }

    /** Real focus minutes per day parsed from `slot_receipt` raw_content (never fake counts * 15). */
    fun listMonthRealFocusMinutesByDay(yearMonthPrefix: String): Map<String, Int> {
        val startMs = dayStartMs("${yearMonthPrefix}-01")
        val endMs = startMs + 32L * 86_400_000L
        val totals = LinkedHashMap<String, Int>()
        readableDatabase.rawQuery(
            "SELECT created_ms, summary, raw_content FROM matter_fragments WHERE source = 'slot_receipt' AND created_ms >= ? AND created_ms < ?",
            arrayOf(startMs.toString(), endMs.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val k = todayKey(c.getLong(0))
                if (!k.startsWith(yearMonthPrefix)) continue
                val sum = c.getString(1).orEmpty()
                val raw = c.getString(2).orEmpty()
                val mins = parseReceiptMinutes(sum, raw)
                if (mins > 0) totals[k] = (totals[k] ?: 0) + mins
            }
        }
        return totals
    }

    fun markFragmentResolved(fragmentId: String, resolved: Boolean = true) {
        writableDatabase.update(
            "matter_fragments",
            ContentValues().apply { put("is_resolved", if (resolved) 1 else 0) },
            "id = ?",
            arrayOf(fragmentId),
        )
    }

    fun countRecentIntelForMatter(matterId: String, sinceMs: Long): Int {
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM matter_fragments WHERE matter_id = ? AND is_resolved = 0 AND created_ms >= ? AND source IN ('echo_flaw', 'quiz_wrong', 'notif')",
            arrayOf(matterId, sinceMs.toString()),
        ).use { c -> return if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    // ── Active Slot (Singleton Row id=1) ───────────────────────────────────────
    fun getActiveSlot(): ActiveSlotRow {
        readableDatabase.rawQuery("SELECT * FROM active_slot WHERE id = 1", null).use { c ->
            if (c.moveToFirst()) return readActiveSlot(c)
        }
        val empty = ActiveSlotRow()
        upsertActiveSlot(empty)
        return empty
    }

    fun upsertActiveSlot(row: ActiveSlotRow) {
        val cv = ContentValues().apply {
            put("id", 1)
            if (row.matterId.isNullOrBlank()) putNull("matter_id") else put("matter_id", row.matterId)
            put("slot_mode", row.slotMode); put("posture_mode", row.postureMode); put("tier_kind", row.tierKind)
            put("title", row.title.trim().take(80))
            put("bound_pkg", row.boundPkg.trim())
            put("duration_min", row.durationMin.coerceIn(2, 60))
            put("verify_hint", row.verifyHint.trim().take(160))
            put("end_bookmark", row.endBookmark.trim().take(120))
            put("status", row.status)
            put("retry_count", row.retryCount.coerceIn(0, 1))
            put("verdict_tier", row.verdictTier); put("started_ms", row.startedMs); put("ends_ms", row.endsMs)
        }
        writableDatabase.insertWithOnConflict("active_slot", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // ── Partitioned Ping-Pong Threads ──────────────────────────────────────────
    fun appendPingPong(row: PingPongRow) {
        val cv = ContentValues().apply {
            put("id", row.id.ifBlank { "pp_${UUID.randomUUID().toString().take(10)}" })
            put("day_key", row.dayKey)
            put("session_id", row.sessionId.ifBlank { "default" })
            put("session_title", row.sessionTitle.trim().take(48))
            if (row.matterId.isNullOrBlank()) putNull("matter_id") else put("matter_id", row.matterId)
            put("role", row.role)
            put("content", row.content.take(2000))
            put("action_cards_json", row.actionCardsJson.ifBlank { "[]" })
            put("is_collapsed", if (row.isCollapsed) 1 else 0)
            put("sync_state", row.syncState); put("created_ms", row.createdMs)
        }
        writableDatabase.insertWithOnConflict("pingpong_threads", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun collapseOldSessionsExcept(activeSessionId: String) {
        writableDatabase.execSQL(
            "UPDATE pingpong_threads SET is_collapsed = CASE WHEN session_id = ? THEN 0 ELSE 1 END",
            arrayOf(activeSessionId),
        )
    }

    fun listChatSessions(matterIdFilter: String? = null, limit: Int = 20): List<ChatSessionSummary> {
        val where = when {
            matterIdFilter == "__GENERAL__" -> "WHERE matter_id IS NULL"
            !matterIdFilter.isNullOrBlank() -> "WHERE matter_id = ?"
            else -> ""
        }
        val args = if (!matterIdFilter.isNullOrBlank() && matterIdFilter != "__GENERAL__") {
            arrayOf(matterIdFilter, limit.coerceIn(1, 50).toString())
        } else { arrayOf(limit.coerceIn(1, 50).toString()) }
        val out = ArrayList<ChatSessionSummary>()
        readableDatabase.rawQuery(
            "SELECT session_id, MAX(session_title), MAX(matter_id), MIN(is_collapsed), COUNT(*), MAX(created_ms) FROM pingpong_threads $where GROUP BY session_id ORDER BY MAX(created_ms) DESC LIMIT ?",
            args,
        ).use { c ->
            while (c.moveToNext()) {
                val sid = c.getString(0)
                val title = c.getString(1).orEmpty().ifBlank { "对话 ${sid.takeLast(4)}" }
                val mid = if (c.isNull(2)) null else c.getString(2)
                out.add(ChatSessionSummary(sid, title, mid, c.getInt(3) == 1, c.getInt(4), c.getLong(5)))
            }
        }
        return out
    }

    fun listSessionMessages(sessionId: String, limit: Int = 24): List<PingPongRow> {
        val out = ArrayList<PingPongRow>()
        readableDatabase.rawQuery(
            "SELECT * FROM (SELECT * FROM pingpong_threads WHERE session_id = ? ORDER BY created_ms DESC LIMIT ?) ORDER BY created_ms ASC",
            arrayOf(sessionId, limit.coerceIn(1, 100).toString()),
        ).use { c -> while (c.moveToNext()) out.add(readPingPong(c)) }
        return out
    }

    fun listTodayPingPong(dayKey: String = todayKey(), limit: Int = 30): List<PingPongRow> {
        val out = ArrayList<PingPongRow>()
        readableDatabase.rawQuery(
            "SELECT * FROM (SELECT * FROM pingpong_threads WHERE day_key = ? ORDER BY created_ms DESC LIMIT ?) ORDER BY created_ms ASC",
            arrayOf(dayKey, limit.coerceIn(1, 100).toString()),
        ).use { c -> while (c.moveToNext()) out.add(readPingPong(c)) }
        return out
    }

    private fun readMatter(c: Cursor) = MatterRow(
        id = c.getString(c.getColumnIndexOrThrow("id")),
        lane = c.getString(c.getColumnIndexOrThrow("lane")),
        category = c.getString(c.getColumnIndexOrThrow("category")),
        title = c.getString(c.getColumnIndexOrThrow("title")),
        stage = c.getString(c.getColumnIndexOrThrow("stage")),
        nextStep = c.getString(c.getColumnIndexOrThrow("next_step")),
        boundPkg = c.getString(c.getColumnIndexOrThrow("bound_pkg")) ?: "",
        dueMs = c.getLong(c.getColumnIndexOrThrow("due_ms")),
        lastTouchedMs = c.getLong(c.getColumnIndexOrThrow("last_touched_ms")),
        decayScore = c.getDouble(c.getColumnIndexOrThrow("decay_score")),
        progressSlots = c.getInt(c.getColumnIndexOrThrow("progress_slots")),
        weeklyQuotaPct = c.getInt(c.getColumnIndexOrThrow("weekly_quota_pct")),
        failStreak = c.getColumnIndex("fail_streak").let { if (it >= 0) c.getInt(it) else 0 },
        dossierJson = c.getColumnIndex("dossier_json").let { if (it >= 0 && !c.isNull(it)) c.getString(it) else "{}" },
        ladderJson = c.getColumnIndex("ladder_json").let { if (it >= 0 && !c.isNull(it)) c.getString(it) else "{}" },
        status = c.getString(c.getColumnIndexOrThrow("status")),
        createdMs = c.getLong(c.getColumnIndexOrThrow("created_ms")),
        updatedMs = c.getLong(c.getColumnIndexOrThrow("updated_ms")),
    )

    private fun readFragment(c: Cursor): FragmentRow {
        val midIdx = c.getColumnIndexOrThrow("matter_id")
        val extIdx = c.getColumnIndexOrThrow("external_uid")
        return FragmentRow(
            id = c.getString(c.getColumnIndexOrThrow("id")),
            matterId = if (c.isNull(midIdx)) null else c.getString(midIdx),
            source = c.getString(c.getColumnIndexOrThrow("source")),
            externalUid = if (c.isNull(extIdx)) null else c.getString(extIdx),
            summary = c.getString(c.getColumnIndexOrThrow("summary")),
            rawContent = c.getString(c.getColumnIndexOrThrow("raw_content")),
            isResolved = c.getInt(c.getColumnIndexOrThrow("is_resolved")) == 1,
            dueMs = c.getColumnIndex("due_ms").let { if (it >= 0) c.getLong(it) else 0L },
            intervalDays = c.getColumnIndex("interval_days").let { if (it >= 0) c.getInt(it) else 1 },
            reps = c.getColumnIndex("reps").let { if (it >= 0) c.getInt(it) else 0 },
            syncState = c.getColumnIndex("sync_state").let { if (it >= 0 && !c.isNull(it)) c.getString(it) else "LOCAL" },
            obsidianPath = c.getColumnIndex("obsidian_path").let { if (it >= 0 && !c.isNull(it)) c.getString(it) else "" },
            createdMs = c.getLong(c.getColumnIndexOrThrow("created_ms")),
        )
    }

    private fun readActiveSlot(c: Cursor): ActiveSlotRow {
        val midIdx = c.getColumnIndexOrThrow("matter_id")
        return ActiveSlotRow(
            id = c.getInt(c.getColumnIndexOrThrow("id")),
            matterId = if (c.isNull(midIdx)) null else c.getString(midIdx),
            slotMode = c.getString(c.getColumnIndexOrThrow("slot_mode")),
            postureMode = c.getColumnIndex("posture_mode").let { if (it >= 0 && !c.isNull(it)) c.getString(it) else "LIVE_DESK" },
            tierKind = c.getColumnIndex("tier_kind").let { if (it >= 0 && !c.isNull(it)) c.getString(it) else "FULL_10M" },
            title = c.getString(c.getColumnIndexOrThrow("title")),
            boundPkg = c.getString(c.getColumnIndexOrThrow("bound_pkg")),
            durationMin = c.getInt(c.getColumnIndexOrThrow("duration_min")),
            verifyHint = c.getString(c.getColumnIndexOrThrow("verify_hint")),
            endBookmark = c.getColumnIndex("end_bookmark").let { if (it >= 0 && !c.isNull(it)) c.getString(it) else "" },
            status = c.getString(c.getColumnIndexOrThrow("status")),
            retryCount = c.getInt(c.getColumnIndexOrThrow("retry_count")),
            verdictTier = c.getString(c.getColumnIndexOrThrow("verdict_tier")),
            startedMs = c.getLong(c.getColumnIndexOrThrow("started_ms")),
            endsMs = c.getLong(c.getColumnIndexOrThrow("ends_ms")),
        )
    }

    private fun readPingPong(c: Cursor): PingPongRow {
        val midIdx = c.getColumnIndexOrThrow("matter_id")
        return PingPongRow(
            id = c.getString(c.getColumnIndexOrThrow("id")),
            dayKey = c.getString(c.getColumnIndexOrThrow("day_key")),
            sessionId = c.getColumnIndex("session_id").let { if (it >= 0 && !c.isNull(it)) c.getString(it) else "default" },
            sessionTitle = c.getColumnIndex("session_title").let { if (it >= 0 && !c.isNull(it)) c.getString(it) else "" },
            matterId = if (c.isNull(midIdx)) null else c.getString(midIdx),
            role = c.getString(c.getColumnIndexOrThrow("role")),
            content = c.getString(c.getColumnIndexOrThrow("content")),
            actionCardsJson = c.getString(c.getColumnIndexOrThrow("action_cards_json")),
            isCollapsed = c.getColumnIndex("is_collapsed").let { if (it >= 0) c.getInt(it) == 1 else false },
            syncState = c.getColumnIndex("sync_state").let { if (it >= 0 && !c.isNull(it)) c.getString(it) else "LOCAL" },
            createdMs = c.getLong(c.getColumnIndexOrThrow("created_ms")),
        )
    }

    companion object {
        const val DB_NAME = "companion_next.db"
        const val DB_VERSION = 4

        private val VALID_FRAGMENT_SOURCES = setOf(
            "voice", "notif", "echo_flaw", "user_note", "slot_receipt", "quiz_wrong", "obsidian_sync",
            "diary_entry", "micro_ping", "auto_capture", "parking_lot", "schedule_log",
        )

        @Volatile private var instance: NextDb? = null

        fun get(context: Context): NextDb =
            instance ?: synchronized(this) {
                instance ?: NextDb(context.applicationContext ?: context).also { db ->
                    instance = db
                    val app = context.applicationContext ?: context
                    runCatching {
                        if (!NextPrefs.dbHygieneV275Done(app)) {
                            db.sanitizePollutedFragments(db.writableDatabase)
                            NextPrefs.setDbHygieneV275Done(app, true)
                        }
                    }
                }
            }

        private val SCOUT_STRIP_RE = Regex("[\\s\\p{Punct}，。！？、；：“”‘’（）【】《》…—·]+")

        fun normalizeScoutKey(raw: String): String =
            SCOUT_STRIP_RE.replace(raw.trim().removePrefix("待查：").removePrefix("待查:"), "").lowercase()

        private val POLLUTION_MARKERS = listOf("离线验收需新鲜截图", "去掉标题后至少", "冷却墙", "请先留 1 句", "未满 3 分钟")

        private val DURATION_MIN_RE = Regex("""DURATION_MIN:(\d+)""")

        fun parseReceiptMinutes(summary: String, rawContent: String): Int {
            DURATION_MIN_RE.find(rawContent)?.groupValues?.get(1)?.toIntOrNull()?.let { return it.coerceIn(0, 180) }
            return when {
                summary.contains("[CHAT_ONLY]") -> 0
                summary.contains("[MICRO_3M]") -> 3
                summary.contains("[CONVERGE_5M]") -> 5
                summary.contains("[6题快通]") -> 5
                summary.contains("[OFFSCREEN_BRICK]") -> 12
                summary.contains("[MEDITATION]") -> 2
                summary.contains("[AUTO_CAPTURE]") -> 5
                summary.contains("[FULL_10M") -> 15
                else -> 0
            }
        }

        fun todayKeyFor(context: Context): String =
            todayKey(io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TestClock.nowMs(context))

        fun todayKey(nowMs: Long = System.currentTimeMillis()): String {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            fmt.timeZone = TimeZone.getTimeZone("Asia/Shanghai")
            return fmt.format(Date(nowMs))
        }

        fun dayStartMs(dayKey: String): Long = runCatching {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("Asia/Shanghai") }
            fmt.parse(dayKey)?.time ?: 0L
        }.getOrElse {
            val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai"))
            cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
            cal.timeInMillis
        }

        const val SQL_CREATE_MATTERS = """
            CREATE TABLE IF NOT EXISTS matters (
                id TEXT PRIMARY KEY,
                lane TEXT NOT NULL CHECK (lane IN ('MAINLINE', 'CHORE')),
                category TEXT NOT NULL DEFAULT 'CORE_GOAL' CHECK (category IN ('CORE_GOAL', 'TOOL_MOD', 'LIFE')),
                title TEXT NOT NULL,
                stage TEXT NOT NULL DEFAULT '',
                next_step TEXT NOT NULL DEFAULT '',
                bound_pkg TEXT DEFAULT '',
                due_ms INTEGER NOT NULL DEFAULT 0,
                last_touched_ms INTEGER NOT NULL,
                decay_score REAL NOT NULL DEFAULT 0.0 CHECK (decay_score >= 0.0 AND decay_score <= 100.0),
                progress_slots INTEGER NOT NULL DEFAULT 0,
                weekly_quota_pct INTEGER NOT NULL DEFAULT 0 CHECK (weekly_quota_pct >= 0 AND weekly_quota_pct <= 100),
                fail_streak INTEGER NOT NULL DEFAULT 0,
                dossier_json TEXT NOT NULL DEFAULT '{}',
                ladder_json TEXT NOT NULL DEFAULT '{}',
                status TEXT NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'BLOCKED', 'DONE')),
                created_ms INTEGER NOT NULL,
                updated_ms INTEGER NOT NULL,
                CHECK (category != 'TOOL_MOD' OR weekly_quota_pct <= 15)
            )
        """

        const val SQL_IDX_MATTERS =
            "CREATE INDEX IF NOT EXISTS idx_matters_lane_status_decay ON matters (lane, status, decay_score DESC, due_ms ASC)"

        const val SQL_TRG_MAINLINE_INSERT = """
            CREATE TRIGGER IF NOT EXISTS trg_matters_mainline_cap_insert
            BEFORE INSERT ON matters
            WHEN NEW.lane = 'MAINLINE' AND NEW.status IN ('ACTIVE', 'BLOCKED')
            BEGIN
                SELECT RAISE(ABORT, 'MAINLINE_CAP_EXCEEDED: 活跃主线事务最多 3 条')
                WHERE (SELECT COUNT(*) FROM matters WHERE lane = 'MAINLINE' AND status IN ('ACTIVE', 'BLOCKED')) >= 3;
            END
        """

        const val SQL_TRG_MAINLINE_UPDATE = """
            CREATE TRIGGER IF NOT EXISTS trg_matters_mainline_cap_update
            BEFORE UPDATE OF lane, status ON matters
            WHEN NEW.lane = 'MAINLINE' AND NEW.status IN ('ACTIVE', 'BLOCKED')
                 AND NOT (OLD.lane = 'MAINLINE' AND OLD.status IN ('ACTIVE', 'BLOCKED'))
            BEGIN
                SELECT RAISE(ABORT, 'MAINLINE_CAP_EXCEEDED: 活跃主线事务最多 3 条')
                WHERE (SELECT COUNT(*) FROM matters WHERE lane = 'MAINLINE' AND status IN ('ACTIVE', 'BLOCKED')) >= 3;
            END
        """

        const val SQL_CREATE_FRAGMENTS = """
            CREATE TABLE IF NOT EXISTS matter_fragments (
                id TEXT PRIMARY KEY,
                matter_id TEXT DEFAULT NULL REFERENCES matters(id) ON DELETE SET NULL,
                source TEXT NOT NULL CHECK (source IN ('voice', 'notif', 'echo_flaw', 'user_note', 'slot_receipt', 'quiz_wrong', 'obsidian_sync', 'diary_entry', 'micro_ping', 'auto_capture', 'parking_lot', 'schedule_log')),
                external_uid TEXT DEFAULT NULL,
                summary TEXT NOT NULL,
                raw_content TEXT NOT NULL DEFAULT '',
                is_resolved INTEGER NOT NULL DEFAULT 0 CHECK (is_resolved IN (0, 1)),
                due_ms INTEGER NOT NULL DEFAULT 0,
                interval_days INTEGER NOT NULL DEFAULT 1,
                reps INTEGER NOT NULL DEFAULT 0,
                sync_state TEXT NOT NULL DEFAULT 'LOCAL' CHECK (sync_state IN ('LOCAL', 'PENDING_AI', 'SYNCED')),
                obsidian_path TEXT NOT NULL DEFAULT '',
                created_ms INTEGER NOT NULL
            )
        """

        const val SQL_IDX_FRAGMENTS =
            "CREATE INDEX IF NOT EXISTS idx_fragments_matter_unresolved ON matter_fragments (matter_id, is_resolved, created_ms DESC)"

        const val SQL_IDX_FRAGMENTS_DEDUP =
            "CREATE UNIQUE INDEX IF NOT EXISTS idx_fragments_dedup ON matter_fragments (source, external_uid) WHERE external_uid IS NOT NULL AND external_uid != ''"

        const val SQL_IDX_FRAGMENTS_FSRS =
            "CREATE INDEX IF NOT EXISTS idx_fragments_fsrs_due ON matter_fragments (source, is_resolved, due_ms ASC)"

        const val SQL_IDX_FRAGMENTS_SYNC =
            "CREATE INDEX IF NOT EXISTS idx_fragments_sync_state ON matter_fragments (sync_state, created_ms ASC)"

        const val SQL_CREATE_ACTIVE_SLOT = """
            CREATE TABLE IF NOT EXISTS active_slot (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                matter_id TEXT DEFAULT NULL REFERENCES matters(id) ON DELETE SET NULL,
                slot_mode TEXT NOT NULL DEFAULT 'MAINLINE_SLICE' CHECK (slot_mode IN ('MAINLINE_SLICE', 'CHORE_BATCH', 'FIX_5M')),
                posture_mode TEXT NOT NULL DEFAULT 'LIVE_DESK' CHECK (posture_mode IN ('LIVE_DESK', 'OUTDOOR_VOICE', 'SILENT_SINGLE_APP', 'CHORE_BATCH')),
                tier_kind TEXT NOT NULL DEFAULT 'FULL_10M' CHECK (tier_kind IN ('MICRO_3M', 'FULL_10M', 'CONVERGE_5M')),
                title TEXT NOT NULL DEFAULT '',
                bound_pkg TEXT NOT NULL DEFAULT '',
                duration_min INTEGER NOT NULL DEFAULT 15 CHECK (duration_min BETWEEN 2 AND 60),
                verify_hint TEXT NOT NULL DEFAULT '',
                end_bookmark TEXT NOT NULL DEFAULT '',
                status TEXT NOT NULL DEFAULT 'IDLE' CHECK (status IN ('IDLE', 'RUNNING', 'VERIFYING', 'DONE')),
                retry_count INTEGER NOT NULL DEFAULT 0 CHECK (retry_count BETWEEN 0 AND 1),
                verdict_tier TEXT NOT NULL DEFAULT '' CHECK (verdict_tier IN ('', 'PASS', 'CONVERGE', 'RETRY', 'CHAT_ONLY', 'MICRO_SAVED')),
                started_ms INTEGER NOT NULL DEFAULT 0,
                ends_ms INTEGER NOT NULL DEFAULT 0
            )
        """

        const val SQL_CREATE_PINGPONG = """
            CREATE TABLE IF NOT EXISTS pingpong_threads (
                id TEXT PRIMARY KEY,
                day_key TEXT NOT NULL,
                session_id TEXT NOT NULL DEFAULT 'default',
                session_title TEXT NOT NULL DEFAULT '',
                matter_id TEXT DEFAULT NULL REFERENCES matters(id) ON DELETE SET NULL,
                role TEXT NOT NULL CHECK (role IN ('user', 'assistant', 'system')),
                content TEXT NOT NULL,
                action_cards_json TEXT NOT NULL DEFAULT '[]',
                is_collapsed INTEGER NOT NULL DEFAULT 0 CHECK (is_collapsed IN (0, 1)),
                sync_state TEXT NOT NULL DEFAULT 'LOCAL' CHECK (sync_state IN ('LOCAL', 'PENDING_AI', 'SYNCED')),
                created_ms INTEGER NOT NULL
            )
        """

        const val SQL_IDX_PINGPONG =
            "CREATE INDEX IF NOT EXISTS idx_pingpong_day_created ON pingpong_threads (day_key, created_ms ASC)"

        const val SQL_IDX_PINGPONG_SESSION =
            "CREATE INDEX IF NOT EXISTS idx_pingpong_session ON pingpong_threads (session_id, created_ms ASC)"
    }
}
