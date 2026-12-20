package io.github.ccch1mneyyy.dsh_app.fish.anchor.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

data class MatterRow(
    val id: String,
    val lane: String, // MAINLINE | CHORE
    val category: String = "CORE_GOAL", // CORE_GOAL | TOOL_MOD | LIFE
    val title: String,
    val stage: String = "",
    val nextStep: String = "",
    val boundPkg: String = "",
    val dueMs: Long = 0L,
    val lastTouchedMs: Long,
    val decayScore: Double = 0.0,
    val progressSlots: Int = 0,
    val weeklyQuotaPct: Int = 0,
    val status: String = "ACTIVE", // ACTIVE | BLOCKED | DONE
    val createdMs: Long,
    val updatedMs: Long,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "id" to id,
        "lane" to lane,
        "category" to category,
        "title" to title,
        "stage" to stage,
        "nextStep" to nextStep,
        "boundPkg" to boundPkg,
        "dueMs" to dueMs,
        "lastTouchedMs" to lastTouchedMs,
        "decayScore" to decayScore,
        "progressSlots" to progressSlots,
        "weeklyQuotaPct" to weeklyQuotaPct,
        "status" to status,
        "createdMs" to createdMs,
        "updatedMs" to updatedMs,
    )
}

data class FragmentRow(
    val id: String,
    val matterId: String?, // NULL == INBOX
    val source: String, // voice | agent_r_api | notif | echo_flaw | user_note
    val externalUid: String? = null,
    val summary: String,
    val rawContent: String = "",
    val isResolved: Boolean = false,
    val createdMs: Long,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "id" to id,
        "matterId" to matterId,
        "source" to source,
        "externalUid" to externalUid,
        "summary" to summary,
        "rawContent" to rawContent,
        "isResolved" to isResolved,
        "createdMs" to createdMs,
    )
}

data class ActiveSlotRow(
    val id: Int = 1,
    val matterId: String? = null,
    val slotMode: String = "MAINLINE_SLICE", // MAINLINE_SLICE | CHORE_BATCH | FIX_5M
    val title: String = "",
    val boundPkg: String = "",
    val durationMin: Int = 15,
    val verifyHint: String = "",
    val status: String = "IDLE", // IDLE | RUNNING | VERIFYING | DONE
    val retryCount: Int = 0,
    val verdictTier: String = "",
    val startedMs: Long = 0L,
    val endsMs: Long = 0L,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "id" to id,
        "matterId" to matterId,
        "slotMode" to slotMode,
        "title" to title,
        "boundPkg" to boundPkg,
        "durationMin" to durationMin,
        "verifyHint" to verifyHint,
        "status" to status,
        "retryCount" to retryCount,
        "verdictTier" to verdictTier,
        "startedMs" to startedMs,
        "endsMs" to endsMs,
    )
}

data class PingPongRow(
    val id: String,
    val dayKey: String,
    val matterId: String? = null,
    val role: String, // user | assistant | system
    val content: String,
    val actionCardsJson: String = "[]",
    val createdMs: Long,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "id" to id,
        "dayKey" to dayKey,
        "matterId" to matterId,
        "role" to role,
        "content" to content,
        "actionCardsJson" to actionCardsJson,
        "createdMs" to createdMs,
    )
}

/**
 * Companion Next Single Data Spine: strictly 4 SQLite tables.
 * Replaces legacy 26-table YumaoDb.kt.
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

        db.execSQL(SQL_CREATE_ACTIVE_SLOT)

        db.execSQL(SQL_CREATE_PINGPONG)
        db.execSQL(SQL_IDX_PINGPONG)

        db.execSQL(
            "INSERT OR IGNORE INTO active_slot (id, slot_mode, title, duration_min, status, retry_count, started_ms, ends_ms) VALUES (1, 'MAINLINE_SLICE', '', 15, 'IDLE', 0, 0, 0)",
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
    }

    // ── Matters CRUD ───────────────────────────────────────────────────────────
    fun listMatters(lane: String? = null, includeDone: Boolean = false): List<MatterRow> {
        val whereParts = ArrayList<String>()
        val args = ArrayList<String>()
        if (!lane.isNullOrBlank()) {
            whereParts.add("lane = ?")
            args.add(lane)
        }
        if (!includeDone) {
            whereParts.add("status != 'DONE'")
        }
        val whereSql = if (whereParts.isEmpty()) "" else "WHERE ${whereParts.joinToString(" AND ")}"
        val out = ArrayList<MatterRow>()
        readableDatabase.rawQuery(
            "SELECT * FROM matters $whereSql ORDER BY CASE lane WHEN 'MAINLINE' THEN 0 ELSE 1 END, decay_score DESC, due_ms ASC, last_touched_ms ASC",
            args.toTypedArray(),
        ).use { c ->
            while (c.moveToNext()) out.add(readMatter(c))
        }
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
            put("id", row.id)
            put("lane", row.lane)
            put("category", row.category)
            put("title", row.title.trim().take(28))
            put("stage", row.stage.trim().take(40))
            put("next_step", row.nextStep.trim().take(120))
            put("bound_pkg", row.boundPkg.trim())
            put("due_ms", row.dueMs)
            put("last_touched_ms", row.lastTouchedMs)
            put("decay_score", row.decayScore.coerceIn(0.0, 100.0))
            put("progress_slots", row.progressSlots.coerceAtLeast(0))
            put("weekly_quota_pct", safeQuota)
            put("status", row.status)
            put("created_ms", row.createdMs)
            put("updated_ms", row.updatedMs)
        }
        val existing = getMatter(row.id)
        if (existing == null) {
            writableDatabase.insertOrThrow("matters", null, cv)
        } else {
            writableDatabase.update("matters", cv, "id = ?", arrayOf(row.id))
        }
    }

    fun updateMatterDecay(id: String, decayScore: Double, nowMs: Long = System.currentTimeMillis()) {
        val cv = ContentValues().apply {
            put("decay_score", decayScore.coerceIn(0.0, 100.0))
            put("updated_ms", nowMs)
        }
        writableDatabase.update("matters", cv, "id = ?", arrayOf(id))
    }

    fun touchMatterProgress(
        id: String,
        nextStepOverride: String? = null,
        addSlot: Int = 1,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val cur = getMatter(id) ?: return
        val cv = ContentValues().apply {
            put("last_touched_ms", nowMs)
            put("progress_slots", (cur.progressSlots + addSlot).coerceAtLeast(0))
            if (!nextStepOverride.isNullOrBlank()) {
                put("next_step", nextStepOverride.trim().take(120))
            }
            put("updated_ms", nowMs)
        }
        writableDatabase.update("matters", cv, "id = ?", arrayOf(id))
    }

    fun setMatterStatus(id: String, status: String, nowMs: Long = System.currentTimeMillis()) {
        val cv = ContentValues().apply {
            put("status", status)
            put("updated_ms", nowMs)
        }
        writableDatabase.update("matters", cv, "id = ?", arrayOf(id))
    }

    fun deleteMatter(id: String) {
        writableDatabase.delete("matters", "id = ?", arrayOf(id))
    }

    /** Approximates current weekly TOOL_MOD share from progress slots across active & done mainlines. */
    fun countWeeklyToolModSharePct(): Int {
        val all = listMatters(lane = "MAINLINE", includeDone = true)
        val total = all.sumOf { it.progressSlots }
        if (total <= 0) return 0
        val tool = all.filter { it.category == "TOOL_MOD" }.sumOf { it.progressSlots }
        return ((tool * 100.0) / total).toInt().coerceIn(0, 100)
    }

    // ── Matter Fragments CRUD ──────────────────────────────────────────────────
    fun insertFragmentIgnoreDup(row: FragmentRow): Boolean {
        val cv = ContentValues().apply {
            put("id", row.id.ifBlank { "f_${UUID.randomUUID().toString().take(10)}" })
            if (row.matterId.isNullOrBlank()) putNull("matter_id") else put("matter_id", row.matterId)
            put("source", row.source)
            if (row.externalUid.isNullOrBlank()) putNull("external_uid") else put("external_uid", row.externalUid.trim())
            put("summary", row.summary.trim().take(180))
            put("raw_content", row.rawContent.take(8000))
            put("is_resolved", if (row.isResolved) 1 else 0)
            put("created_ms", row.createdMs)
        }
        val rowId = writableDatabase.insertWithOnConflict("matter_fragments", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        return rowId != -1L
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
        if (onlyInbox) {
            where.add("matter_id IS NULL")
        } else if (!matterId.isNullOrBlank()) {
            where.add("matter_id = ?")
            args.add(matterId)
        }
        if (!source.isNullOrBlank()) {
            where.add("source = ?")
            args.add(source)
        }
        if (onlyUnresolved) {
            where.add("is_resolved = 0")
        }
        val whereSql = if (where.isEmpty()) "" else "WHERE ${where.joinToString(" AND ")}"
        val out = ArrayList<FragmentRow>()
        readableDatabase.rawQuery(
            "SELECT * FROM matter_fragments $whereSql ORDER BY created_ms DESC LIMIT ?",
            (args + limit.coerceIn(1, 200).toString()).toTypedArray(),
        ).use { c ->
            while (c.moveToNext()) out.add(readFragment(c))
        }
        return out
    }

    fun reassignFragment(fragmentId: String, matterId: String?, summaryOverride: String? = null) {
        val cv = ContentValues().apply {
            if (matterId.isNullOrBlank()) putNull("matter_id") else put("matter_id", matterId)
            if (!summaryOverride.isNullOrBlank()) put("summary", summaryOverride.trim().take(180))
        }
        writableDatabase.update("matter_fragments", cv, "id = ?", arrayOf(fragmentId))
    }

    fun markFragmentResolved(fragmentId: String, resolved: Boolean = true) {
        val cv = ContentValues().apply { put("is_resolved", if (resolved) 1 else 0) }
        writableDatabase.update("matter_fragments", cv, "id = ?", arrayOf(fragmentId))
    }

    fun countRecentIntelForMatter(matterId: String, sinceMs: Long): Int {
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM matter_fragments WHERE matter_id = ? AND is_resolved = 0 AND created_ms >= ? AND source IN ('agent_r_api', 'echo_flaw', 'notif')",
            arrayOf(matterId, sinceMs.toString()),
        ).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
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
            put("slot_mode", row.slotMode)
            put("title", row.title.trim().take(80))
            put("bound_pkg", row.boundPkg.trim())
            put("duration_min", row.durationMin.coerceIn(2, 25))
            put("verify_hint", row.verifyHint.trim().take(160))
            put("status", row.status)
            put("retry_count", row.retryCount.coerceIn(0, 1))
            put("verdict_tier", row.verdictTier)
            put("started_ms", row.startedMs)
            put("ends_ms", row.endsMs)
        }
        writableDatabase.insertWithOnConflict("active_slot", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // ── Ping-Pong Threads ──────────────────────────────────────────────────────
    fun appendPingPong(row: PingPongRow) {
        val cv = ContentValues().apply {
            put("id", row.id.ifBlank { "pp_${UUID.randomUUID().toString().take(10)}" })
            put("day_key", row.dayKey)
            if (row.matterId.isNullOrBlank()) putNull("matter_id") else put("matter_id", row.matterId)
            put("role", row.role)
            put("content", row.content.take(2000))
            put("action_cards_json", row.actionCardsJson.ifBlank { "[]" })
            put("created_ms", row.createdMs)
        }
        writableDatabase.insertWithOnConflict("pingpong_threads", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun listTodayPingPong(dayKey: String = todayKey(), limit: Int = 60): List<PingPongRow> {
        val out = ArrayList<PingPongRow>()
        readableDatabase.rawQuery(
            "SELECT * FROM (SELECT * FROM pingpong_threads WHERE day_key = ? ORDER BY created_ms DESC LIMIT ?) ORDER BY created_ms ASC",
            arrayOf(dayKey, limit.coerceIn(1, 200).toString()),
        ).use { c ->
            while (c.moveToNext()) out.add(readPingPong(c))
        }
        return out
    }

    private fun readMatter(c: android.database.Cursor) = MatterRow(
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
        status = c.getString(c.getColumnIndexOrThrow("status")),
        createdMs = c.getLong(c.getColumnIndexOrThrow("created_ms")),
        updatedMs = c.getLong(c.getColumnIndexOrThrow("updated_ms")),
    )

    private fun readFragment(c: android.database.Cursor): FragmentRow {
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
            createdMs = c.getLong(c.getColumnIndexOrThrow("created_ms")),
        )
    }

    private fun readActiveSlot(c: android.database.Cursor): ActiveSlotRow {
        val midIdx = c.getColumnIndexOrThrow("matter_id")
        return ActiveSlotRow(
            id = c.getInt(c.getColumnIndexOrThrow("id")),
            matterId = if (c.isNull(midIdx)) null else c.getString(midIdx),
            slotMode = c.getString(c.getColumnIndexOrThrow("slot_mode")),
            title = c.getString(c.getColumnIndexOrThrow("title")),
            boundPkg = c.getString(c.getColumnIndexOrThrow("bound_pkg")),
            durationMin = c.getInt(c.getColumnIndexOrThrow("duration_min")),
            verifyHint = c.getString(c.getColumnIndexOrThrow("verify_hint")),
            status = c.getString(c.getColumnIndexOrThrow("status")),
            retryCount = c.getInt(c.getColumnIndexOrThrow("retry_count")),
            verdictTier = c.getString(c.getColumnIndexOrThrow("verdict_tier")),
            startedMs = c.getLong(c.getColumnIndexOrThrow("started_ms")),
            endsMs = c.getLong(c.getColumnIndexOrThrow("ends_ms")),
        )
    }

    private fun readPingPong(c: android.database.Cursor): PingPongRow {
        val midIdx = c.getColumnIndexOrThrow("matter_id")
        return PingPongRow(
            id = c.getString(c.getColumnIndexOrThrow("id")),
            dayKey = c.getString(c.getColumnIndexOrThrow("day_key")),
            matterId = if (c.isNull(midIdx)) null else c.getString(midIdx),
            role = c.getString(c.getColumnIndexOrThrow("role")),
            content = c.getString(c.getColumnIndexOrThrow("content")),
            actionCardsJson = c.getString(c.getColumnIndexOrThrow("action_cards_json")),
            createdMs = c.getLong(c.getColumnIndexOrThrow("created_ms")),
        )
    }

    companion object {
        const val DB_NAME = "companion_next.db"
        const val DB_VERSION = 1

        @Volatile private var instance: NextDb? = null

        fun get(context: Context): NextDb =
            instance ?: synchronized(this) {
                instance ?: NextDb(context.applicationContext ?: context).also { instance = it }
            }

        fun todayKey(nowMs: Long = System.currentTimeMillis()): String {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            fmt.timeZone = TimeZone.getTimeZone("Asia/Shanghai")
            return fmt.format(Date(nowMs))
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
                source TEXT NOT NULL CHECK (source IN ('voice', 'agent_r_api', 'notif', 'echo_flaw', 'user_note')),
                external_uid TEXT DEFAULT NULL,
                summary TEXT NOT NULL,
                raw_content TEXT NOT NULL DEFAULT '',
                is_resolved INTEGER NOT NULL DEFAULT 0 CHECK (is_resolved IN (0, 1)),
                created_ms INTEGER NOT NULL
            )
        """

        const val SQL_IDX_FRAGMENTS =
            "CREATE INDEX IF NOT EXISTS idx_fragments_matter_unresolved ON matter_fragments (matter_id, is_resolved, created_ms DESC)"

        const val SQL_IDX_FRAGMENTS_DEDUP =
            "CREATE UNIQUE INDEX IF NOT EXISTS idx_fragments_dedup ON matter_fragments (source, external_uid) WHERE external_uid IS NOT NULL AND external_uid != ''"

        const val SQL_CREATE_ACTIVE_SLOT = """
            CREATE TABLE IF NOT EXISTS active_slot (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                matter_id TEXT DEFAULT NULL REFERENCES matters(id) ON DELETE SET NULL,
                slot_mode TEXT NOT NULL DEFAULT 'MAINLINE_SLICE' CHECK (slot_mode IN ('MAINLINE_SLICE', 'CHORE_BATCH', 'FIX_5M')),
                title TEXT NOT NULL DEFAULT '',
                bound_pkg TEXT NOT NULL DEFAULT '',
                duration_min INTEGER NOT NULL DEFAULT 15 CHECK (duration_min BETWEEN 2 AND 25),
                verify_hint TEXT NOT NULL DEFAULT '',
                status TEXT NOT NULL DEFAULT 'IDLE' CHECK (status IN ('IDLE', 'RUNNING', 'VERIFYING', 'DONE')),
                retry_count INTEGER NOT NULL DEFAULT 0 CHECK (retry_count BETWEEN 0 AND 1),
                verdict_tier TEXT NOT NULL DEFAULT '' CHECK (verdict_tier IN ('', 'PASS', 'CONVERGE', 'RETRY')),
                started_ms INTEGER NOT NULL DEFAULT 0,
                ends_ms INTEGER NOT NULL DEFAULT 0
            )
        """

        const val SQL_CREATE_PINGPONG = """
            CREATE TABLE IF NOT EXISTS pingpong_threads (
                id TEXT PRIMARY KEY,
                day_key TEXT NOT NULL,
                matter_id TEXT DEFAULT NULL REFERENCES matters(id) ON DELETE SET NULL,
                role TEXT NOT NULL CHECK (role IN ('user', 'assistant', 'system')),
                content TEXT NOT NULL,
                action_cards_json TEXT NOT NULL DEFAULT '[]',
                created_ms INTEGER NOT NULL
            )
        """

        const val SQL_IDX_PINGPONG =
            "CREATE INDEX IF NOT EXISTS idx_pingpong_day_created ON pingpong_threads (day_key, created_ms ASC)"
    }
}
