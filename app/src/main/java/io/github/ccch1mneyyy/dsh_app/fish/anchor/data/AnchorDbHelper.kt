package io.github.ccch1mneyyy.dsh_app.fish.anchor.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanBlock
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlaybookPreset

data class DbBrainMessageRow(
    val id: Long,
    val day: String,
    val role: String, // "user" | "assistant" | "proactive"
    val content: String,
    val badges: List<String>,
    val quickActions: List<String>,
    val createdAt: Long,
)

data class DbExamSessionRow(
    val id: String,
    val day: String,
    val title: String,
    val mode: String,
    val targetMin: Int,
    val status: String,
    val score: Int,
    val defenseSummary: String,
    val startedAt: Long,
    val endedAt: Long,
)

data class DbMemoryRow(
    val id: String,
    val category: String,
    val title: String,
    val content: String,
    val dueDate: String,
    val importance: Int,
    val updatedAt: Long,
)

/**
 * Native 5-table SQLite personal database (`fish_anchor_v6.db`) operated directly
 * by the Governance Brain and exported cleanly to Obsidian Markdown.
 */
class AnchorDbHelper(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS playbooks (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                mode TEXT NOT NULL,
                duration_min INTEGER NOT NULL,
                blocks_json TEXT NOT NULL,
                checkpoints_json TEXT NOT NULL,
                start_time TEXT NOT NULL DEFAULT '',
                wake_action TEXT NOT NULL DEFAULT '',
                is_default INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS exam_sessions (
                id TEXT PRIMARY KEY,
                day TEXT NOT NULL,
                title TEXT NOT NULL,
                mode TEXT NOT NULL,
                target_min INTEGER NOT NULL,
                allowed_pkgs TEXT NOT NULL,
                checkpoints TEXT NOT NULL,
                status TEXT NOT NULL,
                score INTEGER NOT NULL DEFAULT 0,
                defense_summary TEXT NOT NULL DEFAULT '',
                started_at INTEGER NOT NULL,
                ended_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS usage_telemetry (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                day TEXT NOT NULL,
                event_type TEXT NOT NULL,
                pkg TEXT NOT NULL DEFAULT '',
                detail TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS dept_audits (
                id TEXT PRIMARY KEY,
                day TEXT NOT NULL,
                dept_id TEXT NOT NULL,
                summary TEXT NOT NULL,
                challenge_q TEXT NOT NULL,
                user_answer TEXT NOT NULL,
                score INTEGER NOT NULL,
                passed INTEGER NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS agent_memory (
                id TEXT PRIMARY KEY,
                category TEXT NOT NULL,
                title TEXT NOT NULL,
                content TEXT NOT NULL,
                due_date TEXT NOT NULL DEFAULT '',
                importance INTEGER NOT NULL DEFAULT 3,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS brain_messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                day TEXT NOT NULL,
                role TEXT NOT NULL,
                content TEXT NOT NULL,
                badges_json TEXT NOT NULL DEFAULT '[]',
                quick_actions_json TEXT NOT NULL DEFAULT '[]',
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )

        val now = System.currentTimeMillis()
        for (preset in GovernanceProtocol.DEFAULT_PLAYBOOKS) {
            insertOrReplacePlaybook(db, preset, isDefault = true, now = now)
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 3) {
            runCatching { db.execSQL("ALTER TABLE playbooks ADD COLUMN start_time TEXT NOT NULL DEFAULT ''") }
            runCatching { db.execSQL("ALTER TABLE playbooks ADD COLUMN wake_action TEXT NOT NULL DEFAULT ''") }
        }
        onCreate(db)
    }

    private fun insertOrReplacePlaybook(db: SQLiteDatabase, preset: PlaybookPreset, isDefault: Boolean, now: Long) {
        val cv = ContentValues().apply {
            put("id", preset.id)
            put("name", preset.name)
            put("mode", preset.mode)
            put("duration_min", preset.defaultMin)
            put("blocks_json", preset.blocksJson())
            put("checkpoints_json", preset.checkpointsJson())
            put("start_time", preset.startTime)
            put("wake_action", preset.wakeAction)
            put("is_default", if (isDefault) 1 else 0)
            put("updated_at", now)
        }
        db.insertWithOnConflict("playbooks", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun listPlaybooks(): List<PlaybookPreset> {
        val out = ArrayList<PlaybookPreset>()
        val db = readableDatabase
        db.rawQuery(
            "SELECT id, name, mode, duration_min, blocks_json, checkpoints_json, start_time, wake_action FROM playbooks ORDER BY is_default DESC, updated_at DESC",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val name = c.getString(1)
                val mode = c.getString(2)
                val dur = c.getInt(3)
                val blocks = PlaybookPreset.decodeBlocks(c.getString(4))
                    .ifEmpty { listOf(PlanBlock("${id}_b1", name, dur.coerceIn(10, 180), "提交产出与盲点答辩", 10)) }
                val cps = PlaybookPreset.decodeCheckpoints(c.getString(5))
                val startTime = c.getString(6).orEmpty()
                val wakeAction = c.getString(7).orEmpty()
                out.add(
                    PlaybookPreset(
                        id = id,
                        name = name,
                        mode = mode,
                        defaultMin = dur,
                        blocks = blocks,
                        checkpoints = cps,
                        startTime = startTime,
                        wakeAction = wakeAction,
                    ),
                )
            }
        }
        return if (out.isEmpty()) GovernanceProtocol.DEFAULT_PLAYBOOKS else out
    }

    fun upsertPlaybook(preset: PlaybookPreset, isDefault: Boolean = false) {
        insertOrReplacePlaybook(writableDatabase, preset, isDefault, System.currentTimeMillis())
    }

    fun insertExamSession(
        id: String,
        day: String,
        title: String,
        mode: String,
        targetMin: Int,
        allowedPkgs: List<String>,
        checkpoints: List<String>,
        startedAt: Long = System.currentTimeMillis(),
    ) {
        val cv = ContentValues().apply {
            put("id", id)
            put("day", day)
            put("title", title)
            put("mode", mode)
            put("target_min", targetMin)
            put("allowed_pkgs", allowedPkgs.joinToString(","))
            put("checkpoints", checkpoints.joinToString(" | "))
            put("status", "RUNNING")
            put("score", 0)
            put("defense_summary", "")
            put("started_at", startedAt)
            put("ended_at", 0L)
        }
        writableDatabase.insertWithOnConflict("exam_sessions", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun finishLatestRunningExam(
        day: String,
        status: String,
        score: Int,
        defenseSummary: String,
        endedAt: Long = System.currentTimeMillis(),
    ) {
        val db = writableDatabase
        var latestId: String? = null
        db.rawQuery(
            "SELECT id FROM exam_sessions WHERE day = ? AND status = 'RUNNING' ORDER BY started_at DESC LIMIT 1",
            arrayOf(day),
        ).use { c ->
            if (c.moveToFirst()) latestId = c.getString(0)
        }
        val targetId = latestId ?: return
        val cv = ContentValues().apply {
            put("status", status)
            put("score", score)
            put("defense_summary", defenseSummary.take(400))
            put("ended_at", endedAt)
        }
        db.update("exam_sessions", cv, "id = ?", arrayOf(targetId))
    }

    fun recentExamSessions(day: String, limit: Int = 8): List<DbExamSessionRow> {
        val out = ArrayList<DbExamSessionRow>()
        readableDatabase.rawQuery(
            "SELECT id, day, title, mode, target_min, status, score, defense_summary, started_at, ended_at FROM exam_sessions WHERE day = ? ORDER BY started_at DESC LIMIT ?",
            arrayOf(day, limit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    DbExamSessionRow(
                        id = c.getString(0),
                        day = c.getString(1),
                        title = c.getString(2),
                        mode = c.getString(3),
                        targetMin = c.getInt(4),
                        status = c.getString(5),
                        score = c.getInt(6),
                        defenseSummary = c.getString(7),
                        startedAt = c.getLong(8),
                        endedAt = c.getLong(9),
                    ),
                )
            }
        }
        return out
    }

    fun logTelemetry(day: String, eventType: String, pkg: String = "", detail: String = "") {
        val cv = ContentValues().apply {
            put("day", day)
            put("event_type", eventType.take(48))
            put("pkg", pkg.take(120))
            put("detail", detail.take(240))
            put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insert("usage_telemetry", null, cv)
    }

    fun countTelemetry(day: String, eventType: String): Int {
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM usage_telemetry WHERE day = ? AND event_type = ?",
            arrayOf(day, eventType),
        ).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun insertDeptAudit(
        id: String,
        day: String,
        deptId: String,
        summary: String,
        challengeQ: String,
        userAnswer: String,
        score: Int,
        passed: Boolean,
    ) {
        val cv = ContentValues().apply {
            put("id", id)
            put("day", day)
            put("dept_id", deptId)
            put("summary", summary.take(400))
            put("challenge_q", challengeQ.take(240))
            put("user_answer", userAnswer.take(300))
            put("score", score)
            put("passed", if (passed) 1 else 0)
            put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("dept_audits", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun upsertMemory(
        id: String,
        category: String,
        title: String,
        content: String,
        dueDate: String = "",
        importance: Int = 3,
    ) {
        val cv = ContentValues().apply {
            put("id", id)
            put("category", category.ifBlank { "note" }.take(32))
            put("title", title.take(80))
            put("content", content.take(400))
            put("due_date", dueDate.take(24))
            put("importance", importance.coerceIn(1, 5))
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("agent_memory", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun listMemories(limit: Int = 20): List<DbMemoryRow> {
        val out = ArrayList<DbMemoryRow>()
        readableDatabase.rawQuery(
            "SELECT id, category, title, content, due_date, importance, updated_at FROM agent_memory ORDER BY importance DESC, updated_at DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    DbMemoryRow(
                        id = c.getString(0),
                        category = c.getString(1),
                        title = c.getString(2),
                        content = c.getString(3),
                        dueDate = c.getString(4),
                        importance = c.getInt(5),
                        updatedAt = c.getLong(6),
                    ),
                )
            }
        }
        return out
    }

    fun appendBrainMessage(
        day: String,
        role: String,
        content: String,
        badges: List<String> = emptyList(),
        quickActions: List<String> = emptyList(),
        createdAt: Long = System.currentTimeMillis(),
    ): Long {
        val cv = ContentValues().apply {
            put("day", day)
            put("role", role.take(24))
            put("content", content.take(2000))
            put("badges_json", AnchorJson.encode(badges))
            put("quick_actions_json", AnchorJson.encode(quickActions))
            put("created_at", createdAt)
        }
        return writableDatabase.insert("brain_messages", null, cv)
    }

    fun recentBrainMessages(limit: Int = 50): List<DbBrainMessageRow> {
        val desc = ArrayList<DbBrainMessageRow>()
        readableDatabase.rawQuery(
            "SELECT id, day, role, content, badges_json, quick_actions_json, created_at FROM brain_messages ORDER BY id DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val badges = (runCatching { AnchorJson.parse(c.getString(4)) as? List<*> }.getOrNull() ?: emptyList<Any?>())
                    .mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                val actions = (runCatching { AnchorJson.parse(c.getString(5)) as? List<*> }.getOrNull() ?: emptyList<Any?>())
                    .mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                desc.add(
                    DbBrainMessageRow(
                        id = c.getLong(0),
                        day = c.getString(1),
                        role = c.getString(2),
                        content = c.getString(3),
                        badges = badges,
                        quickActions = actions,
                        createdAt = c.getLong(6),
                    ),
                )
            }
        }
        return desc.reversed()
    }

    fun latestBrainMessageWallMs(): Long {
        readableDatabase.rawQuery(
            "SELECT created_at FROM brain_messages ORDER BY id DESC LIMIT 1",
            null,
        ).use { c ->
            return if (c.moveToFirst()) c.getLong(0) else 0L
        }
    }

    fun clearTodayBrainMessages(day: String) {
        writableDatabase.delete("brain_messages", "day = ?", arrayOf(day))
    }

    fun tableCounts(): Map<String, Int> {
        val tables = listOf("playbooks", "brain_messages", "exam_sessions", "usage_telemetry", "dept_audits", "agent_memory")
        val db = readableDatabase
        val out = LinkedHashMap<String, Int>()
        for (t in tables) {
            db.rawQuery("SELECT COUNT(*) FROM $t", null).use { c ->
                out[t] = if (c.moveToFirst()) c.getInt(0) else 0
            }
        }
        return out
    }

    fun buildBrainContextSnapshot(day: String): String {
        val sb = StringBuilder()
        val sessions = recentExamSessions(day, 5)
        sb.append("- 今日考场记录(${sessions.size}): ")
        if (sessions.isEmpty()) {
            sb.append("暂无")
        } else {
            sb.append(sessions.joinToString("; ") { "${it.title}[${it.status}/${it.score}分]" })
        }
        sb.append('\n')
        val intercepts = countTelemetry(day, "intercept")
        val reinstallFrozen = countTelemetry(day, "reinstall_frozen")
        val skips = countTelemetry(day, "modal_skip")
        sb.append("- 今日拦截=$intercepts | 重装/新装秒冻=$reinstallFrozen | 浮窗跳过=$skips\n")
        val mems = listMemories(6)
        if (mems.isNotEmpty()) {
            sb.append("- 记忆与高危截止日:\n")
            for (m in mems) {
                val due = if (m.dueDate.isNotBlank()) " [截止:${m.dueDate}]" else ""
                sb.append("  * (${m.category}) ${m.title}$due: ${m.content.take(90)}\n")
            }
        }
        return sb.toString().trim()
    }

    fun exportObsidianSection(day: String): String {
        val counts = tableCounts()
        val sessions = recentExamSessions(day, 10)
        val mems = listMemories(10)
        val sb = StringBuilder()
        sb.append("## 语锚中枢 SQLite 档案 ($day)\n")
        sb.append("- 6 表计数（含累计对话与预设模板）: ${counts.entries.joinToString(" / ") { "${it.key}=${it.value}" }}\n")
        if (sessions.isNotEmpty()) {
            sb.append("### 今日考场与答辩\n")
            for (s in sessions) {
                sb.append("- **${s.title}** (${s.targetMin}m · ${s.status} · ${s.score}分) ${s.defenseSummary}\n")
            }
        }
        if (mems.isNotEmpty()) {
            sb.append("### 记忆与风险预警\n")
            for (m in mems) {
                sb.append("- [${m.category}] ${m.title} (${m.dueDate.ifBlank { "常驻" }}): ${m.content}\n")
            }
        }
        return sb.toString().trimEnd()
    }

    companion object {
        private const val DB_NAME = "fish_anchor_v6.db"
        private const val DB_VERSION = 3
    }
}
