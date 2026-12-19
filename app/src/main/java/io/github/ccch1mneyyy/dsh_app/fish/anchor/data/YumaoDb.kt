package io.github.ccch1mneyyy.dsh_app.fish.anchor.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DiagnosticIncidentRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EchoQueueItem
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.InputQueueRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ObsidianIndexRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PredictionTuningRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ScheduleBlockRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ScheduleBlockStatus
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppDailyUsage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CustomRecurringTask
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DailyUsageSummary
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchLedgerAnalytics
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchLogRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchStatsSummary
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DueReviewItem
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceRuleEntry
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceRules
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerCategory
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerEntryType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LifeLedgerEntry
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OfflineSeedBank
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PeriodLedgerSummary
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanSliceRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveQuestionRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RewardWheelAndSlices
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StarNode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StarNodeStatus
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RealWorldTaskEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RealWorldTaskRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RuleAuditRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StaleFragmentItem
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TaskOrchestratorEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TimeSlotTrack
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FsrsCognitiveAsset
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MemoryAssetKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThinkingDrillItem
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThinkingGymEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ThinkingTier
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UsageBucket
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerificationUnitRow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil

data class CampaignRow(
    val id: String,
    val parentGoal: String,
    val name: String,
    val deadlineDate: String,
    val unitLabel: String,
    val energyMode: EnergyMode,
    val task3dTitle: String,
    val targetUnits: Int,
    val doneUnits: Int,
    val nearestDeadline: String,
    val tomorrowFirstStep: String,
    val lastPlanDay: String,
    val lastReviewDay: String,
    val isActive: Boolean,
    val updatedAt: Long,
) {
    fun daysRemaining(nowWall: Long = System.currentTimeMillis()): Int? {
        if (deadlineDate.isBlank()) return null
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Shanghai")
        }
        val target = runCatching { fmt.parse(deadlineDate)?.time }.getOrNull() ?: return null
        val diff = target - nowWall
        return ceil(diff.toDouble() / 86_400_000.0).toInt().coerceAtLeast(0)
    }
}

data class ChatMessageRow(
    val id: Long,
    val day: String,
    val role: String, // "user" | "assistant" | "system"
    val content: String,
    val toolBadges: List<String>,
    val moodTag: String,
    val createdAt: Long,
)

data class MemoryEntryRow(
    val id: String,
    val day: String,
    val campaignId: String,
    val kind: String, // "fragment" | "review" | "risk_72h" | "mistake_tip" | "unlock_gemini" | "unlock_quiz" | "micro_block"
    val title: String,
    val content: String,
    val dueDate: String,
    val deltaUnits: Int,
    val resolved: Boolean,
    val createdAt: Long,
)

/**
 * Single Source of Truth 6-table SQLite database (`yumao_v7.db`) + `rule_audit_log`.
 * Consolidates per-app usage, multi-campaigns, flexible dynamic rules, chat/tool logs,
 * long-term memories/fragments, and pure-local quiz bank questions.
 */
class YumaoDb private constructor(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {
    private val appCtx: Context = context.applicationContext ?: context

    init {
        runCatching { setWriteAheadLoggingEnabled(true) }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS usage_daily_apps (
                day TEXT NOT NULL,
                pkg TEXT NOT NULL,
                app_label TEXT NOT NULL,
                bucket TEXT NOT NULL,
                foreground_min INTEGER NOT NULL,
                foreground_sec INTEGER NOT NULL DEFAULT 0,
                launches_or_hits INTEGER NOT NULL DEFAULT 0,
                exempted_min INTEGER NOT NULL DEFAULT 0,
                last_updated_at INTEGER NOT NULL,
                PRIMARY KEY (day, pkg)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS usage_daily_metrics (
                day TEXT PRIMARY KEY,
                study_min INTEGER NOT NULL DEFAULT 0,
                ai_min INTEGER NOT NULL DEFAULT 0,
                grey_raw_min INTEGER NOT NULL DEFAULT 0,
                grey_exempt_min INTEGER NOT NULL DEFAULT 0,
                ent_min INTEGER NOT NULL DEFAULT 0,
                ent_opens INTEGER NOT NULL DEFAULT 0,
                unlock_count INTEGER NOT NULL DEFAULT 0,
                switch_count INTEGER NOT NULL DEFAULT 0,
                longest_study_min INTEGER NOT NULL DEFAULT 0,
                first_active TEXT NOT NULL DEFAULT '',
                last_active TEXT NOT NULL DEFAULT '',
                hourly_json TEXT NOT NULL DEFAULT '{}',
                updated_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS campaigns_and_plans (
                id TEXT PRIMARY KEY,
                parent_goal TEXT NOT NULL DEFAULT '',
                name TEXT NOT NULL,
                deadline_date TEXT NOT NULL DEFAULT '',
                unit_label TEXT NOT NULL DEFAULT '题',
                energy_mode TEXT NOT NULL DEFAULT 'normal',
                task_3d_title TEXT NOT NULL DEFAULT '',
                target_units INTEGER NOT NULL DEFAULT 60,
                done_units INTEGER NOT NULL DEFAULT 0,
                nearest_deadline TEXT NOT NULL DEFAULT '',
                tomorrow_first_step TEXT NOT NULL DEFAULT '',
                last_plan_day TEXT NOT NULL DEFAULT '',
                last_review_day TEXT NOT NULL DEFAULT '',
                is_active INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS governance_rules (
                rule_key TEXT PRIMARY KEY,
                value_str TEXT NOT NULL,
                min_bound INTEGER,
                max_bound INTEGER,
                description TEXT NOT NULL,
                updated_by TEXT NOT NULL DEFAULT 'system',
                update_reason TEXT NOT NULL DEFAULT '',
                updated_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS rule_audit_log (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                rule_key TEXT NOT NULL,
                old_value TEXT NOT NULL,
                new_value TEXT NOT NULL,
                actor TEXT NOT NULL,
                reason TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS chat_and_tool_logs (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                day TEXT NOT NULL,
                role TEXT NOT NULL,
                content TEXT NOT NULL,
                tool_calls_json TEXT NOT NULL DEFAULT '[]',
                mood_tag TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS memory_and_fragments (
                id TEXT PRIMARY KEY,
                day TEXT NOT NULL,
                campaign_id TEXT NOT NULL DEFAULT '',
                kind TEXT NOT NULL,
                title TEXT NOT NULL,
                content TEXT NOT NULL,
                due_date TEXT NOT NULL DEFAULT '',
                delta_units INTEGER NOT NULL DEFAULT 0,
                resolved INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS quiz_questions (
                id TEXT PRIMARY KEY,
                bank_name TEXT NOT NULL,
                topic TEXT NOT NULL,
                stem TEXT NOT NULL,
                options_json TEXT NOT NULL,
                answer TEXT NOT NULL,
                analysis TEXT NOT NULL,
                wrong_count INTEGER NOT NULL DEFAULT 0,
                last_seen_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS real_world_tasks (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                first_step TEXT NOT NULL,
                due_wall_ms INTEGER NOT NULL,
                due_label TEXT NOT NULL,
                status TEXT NOT NULL DEFAULT 'open',
                defer_count INTEGER NOT NULL DEFAULT 0,
                category TEXT NOT NULL DEFAULT 'life',
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS dispatch_schedule_logs (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                day TEXT NOT NULL,
                channel TEXT NOT NULL,
                target TEXT NOT NULL,
                outcome TEXT NOT NULL,
                duration_sec INTEGER NOT NULL DEFAULT 0,
                bank_delta_min INTEGER NOT NULL DEFAULT 0,
                verdict_text TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_dispatch_logs_day_created ON dispatch_schedule_logs(day, created_at DESC)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS custom_task_sources (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                first_step TEXT NOT NULL,
                target_min INTEGER NOT NULL DEFAULT 15,
                preferred_track TEXT NOT NULL DEFAULT 'mixed',
                target_app_pkg TEXT NOT NULL DEFAULT '',
                target_app_label TEXT NOT NULL DEFAULT '',
                enabled INTEGER NOT NULL DEFAULT 1,
                last_completed_day TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS verification_units (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                day TEXT NOT NULL,
                period TEXT NOT NULL,
                note_text TEXT NOT NULL,
                screenshot_uri TEXT NOT NULL DEFAULT '',
                screenshot_hash TEXT NOT NULL DEFAULT '',
                unit_minutes INTEGER NOT NULL DEFAULT 10,
                bank_award_min INTEGER NOT NULL DEFAULT 5,
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_verif_day_created ON verification_units(day, created_at DESC)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS life_ledger_entries (
                id TEXT PRIMARY KEY,
                day TEXT NOT NULL,
                year_month TEXT NOT NULL,
                year TEXT NOT NULL,
                entry_type TEXT NOT NULL,
                category TEXT NOT NULL,
                title TEXT NOT NULL,
                done_slot TEXT NOT NULL DEFAULT '',
                thought_slot TEXT NOT NULL DEFAULT '',
                next_slot TEXT NOT NULL DEFAULT '',
                screenshot_uri TEXT NOT NULL DEFAULT '',
                screenshot_ahash TEXT NOT NULL DEFAULT '',
                duration_min INTEGER NOT NULL DEFAULT 0,
                processed_by_ai INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_life_day_created ON life_ledger_entries(day, created_at DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_life_ym_cat ON life_ledger_entries(year_month, category)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS gemini_proactive_questions (
                id TEXT PRIMARY KEY,
                question_text TEXT NOT NULL,
                source TEXT NOT NULL DEFAULT 'gemini',
                answered_text TEXT NOT NULL DEFAULT '',
                status TEXT NOT NULL DEFAULT 'open',
                created_at INTEGER NOT NULL,
                answered_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS plan_slices (
                id TEXT PRIMARY KEY,
                day TEXT NOT NULL,
                title TEXT NOT NULL,
                duration_min INTEGER NOT NULL DEFAULT 10,
                work_profile_code TEXT NOT NULL DEFAULT 'general_study',
                status TEXT NOT NULL DEFAULT 'open',
                order_index INTEGER NOT NULL DEFAULT 0,
                linked_star_node_id TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_slices_day_order ON plan_slices(day, order_index ASC, created_at ASC)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS starmap_nodes (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                ring_layer INTEGER NOT NULL DEFAULT 2,
                angle_deg REAL NOT NULL DEFAULT 0,
                radius_ratio REAL NOT NULL DEFAULT 0.35,
                status TEXT NOT NULL DEFAULT 'pending',
                verified_count INTEGER NOT NULL DEFAULT 0,
                live_minutes INTEGER NOT NULL DEFAULT 0,
                obsidian_path TEXT NOT NULL DEFAULT '',
                parent_id TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS thinking_drill_pool (
                id TEXT PRIMARY KEY,
                tier TEXT NOT NULL,
                dimension TEXT NOT NULL,
                domain TEXT NOT NULL,
                short_material TEXT NOT NULL,
                step1_fact_prompt TEXT NOT NULL,
                step2_choices_json TEXT NOT NULL,
                step2_correct_idx INTEGER NOT NULL DEFAULT 0,
                step3_whatif_prompt TEXT NOT NULL,
                expected_anchors_json TEXT NOT NULL,
                scaffold_hint TEXT NOT NULL,
                scaffold_choices_json TEXT NOT NULL,
                scaffold_correct_idx INTEGER NOT NULL DEFAULT 0,
                default_ifthen TEXT NOT NULL,
                standard_breakdown TEXT NOT NULL,
                source_tag TEXT NOT NULL DEFAULT 'seed',
                used_count INTEGER NOT NULL DEFAULT 0,
                created_at_ms INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_thinking_drill_tier ON thinking_drill_pool(tier, used_count ASC, created_at_ms ASC)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS fsrs_cognitive_assets (
                id TEXT PRIMARY KEY,
                kind TEXT NOT NULL,
                topic TEXT NOT NULL,
                prompt_stem TEXT NOT NULL,
                variant_question TEXT NOT NULL,
                expected_answer TEXT NOT NULL,
                ifthen_rule TEXT NOT NULL,
                stability_hours REAL NOT NULL DEFAULT 2.0,
                difficulty REAL NOT NULL DEFAULT 5.0,
                reps INTEGER NOT NULL DEFAULT 0,
                lapses INTEGER NOT NULL DEFAULT 0,
                next_due_wall_ms INTEGER NOT NULL,
                created_at_ms INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_fsrs_due ON fsrs_cognitive_assets(next_due_wall_ms ASC)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS thinking_session_log (
                id TEXT PRIMARY KEY,
                day_key TEXT NOT NULL,
                mode TEXT NOT NULL,
                tier TEXT NOT NULL,
                elapsed_sec INTEGER NOT NULL DEFAULT 0,
                timing_verdict TEXT NOT NULL,
                scaffold_used INTEGER NOT NULL DEFAULT 0,
                independent_pass INTEGER NOT NULL DEFAULT 0,
                created_at_ms INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS avoidance_flex_log (
                id TEXT PRIMARY KEY,
                day_key TEXT NOT NULL,
                track_or_title TEXT NOT NULL,
                op_kind TEXT NOT NULL,
                target_code TEXT NOT NULL DEFAULT '',
                created_at_ms INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS schedule_blocks (
                id TEXT PRIMARY KEY,
                day_key TEXT NOT NULL,
                start_min INTEGER NOT NULL,
                end_min INTEGER NOT NULL,
                title TEXT NOT NULL,
                project_tag TEXT NOT NULL DEFAULT '主线',
                target_pkg TEXT NOT NULL DEFAULT '',
                expected_min INTEGER NOT NULL DEFAULT 25,
                expected_outcome TEXT NOT NULL DEFAULT '',
                assumed_risk TEXT NOT NULL DEFAULT '',
                acceptance_criteria TEXT NOT NULL DEFAULT '',
                status TEXT NOT NULL DEFAULT 'planned',
                actual_min INTEGER NOT NULL DEFAULT 0,
                actual_outcome TEXT NOT NULL DEFAULT '',
                miss_reason TEXT NOT NULL DEFAULT '',
                source_queue_id TEXT NOT NULL DEFAULT '',
                updated_ms INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_schedule_blocks_day ON schedule_blocks(day_key, start_min ASC)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS input_queue (
                id TEXT PRIMARY KEY,
                source_type TEXT NOT NULL,
                raw_content TEXT NOT NULL,
                extracted_json TEXT NOT NULL DEFAULT '',
                target_day_key TEXT NOT NULL DEFAULT '',
                status TEXT NOT NULL DEFAULT 'pending',
                created_ms INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS echo_queue (
                id TEXT PRIMARY KEY,
                origin_type TEXT NOT NULL,
                topic_tags TEXT NOT NULL DEFAULT '',
                correction_rule TEXT NOT NULL,
                follow_up_question TEXT NOT NULL DEFAULT '',
                priority INTEGER NOT NULL DEFAULT 3,
                digest_count INTEGER NOT NULL DEFAULT 0,
                status TEXT NOT NULL DEFAULT 'open',
                created_ms INTEGER NOT NULL,
                last_injected_ms INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS prediction_tuning_log (
                id TEXT PRIMARY KEY,
                day_key TEXT NOT NULL,
                domain TEXT NOT NULL,
                prediction_json TEXT NOT NULL,
                actual_json TEXT NOT NULL,
                delta_summary TEXT NOT NULL,
                patch_json TEXT NOT NULL DEFAULT '{}',
                config_ver_before INTEGER NOT NULL DEFAULT 1,
                config_ver_after INTEGER NOT NULL DEFAULT 1,
                applied INTEGER NOT NULL DEFAULT 0,
                change_reason TEXT NOT NULL,
                created_ms INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS obsidian_local_index (
                doc_uri TEXT PRIMARY KEY,
                rel_path TEXT NOT NULL,
                title TEXT NOT NULL,
                tags_csv TEXT NOT NULL DEFAULT '',
                project_tag TEXT NOT NULL DEFAULT '',
                keywords_text TEXT NOT NULL DEFAULT '',
                summary_snippet TEXT NOT NULL DEFAULT '',
                updated_ms INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS diagnostic_incidents (
                id TEXT PRIMARY KEY,
                category TEXT NOT NULL,
                source TEXT NOT NULL,
                detail_json TEXT NOT NULL,
                app_version TEXT NOT NULL,
                created_ms INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        seedInitialData(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            runCatching { db.execSQL("ALTER TABLE usage_daily_apps ADD COLUMN exempted_min INTEGER NOT NULL DEFAULT 0") }
        }
        onCreate(db)
    }

    private fun seedInitialData(db: SQLiteDatabase) {
        val now = System.currentTimeMillis()
        val today = todayKey(now)
        // Seed default campaign if none exists
        val activeCount = db.rawQuery("SELECT COUNT(*) FROM campaigns_and_plans", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        if (activeCount == 0) {
            val cv = ContentValues().apply {
                put("id", "camp_exam_default")
                put("parent_goal", "资料分析+言语稳75%+ & 产出软件工程/测试实战简历")
                put("name", "省考/事业编 + 求职")
                put("deadline_date", "2026-03-15")
                put("unit_label", "题")
                put("energy_mode", EnergyMode.NORMAL_SPRINT.code)
                put("task_3d_title", "资料分析基期/乘积辨析 + 言语成语 + 1页简历定稿")
                put("target_units", 60)
                put("done_units", 0)
                put("nearest_deadline", "周四17:00核对省内岗位公告，每日问清次日家里做饭/陪诊安排")
                put("tomorrow_first_step", "坐桌前翻开资料分析P14第1篇，直接开15m催命哨圈时间主体做前5题")
                put("last_plan_day", today)
                put("last_review_day", "")
                put("is_active", 1)
                put("updated_at", now)
            }
            db.insertWithOnConflict("campaigns_and_plans", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        }
        // Seed flexible governance rules
        for (r in GovernanceRules.DEFAULT_RULES) {
            val cv = ContentValues().apply {
                put("rule_key", r.key)
                put("value_str", r.valueStr)
                if (r.minBound != null) put("min_bound", r.minBound) else putNull("min_bound")
                if (r.maxBound != null) put("max_bound", r.maxBound) else putNull("max_bound")
                put("description", r.description)
                put("updated_by", r.updatedBy)
                put("update_reason", r.updateReason)
                put("updated_at", now)
            }
            db.insertWithOnConflict("governance_rules", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        }
        // Seed 18 built-in quiz questions
        for (q in OfflineSeedBank.QUESTIONS) {
            val cv = ContentValues().apply {
                put("id", q.id)
                put("bank_name", OfflineSeedBank.BANK_NAME)
                put("topic", q.topic)
                put("stem", q.stem)
                put("options_json", AnchorJson.encode(q.options))
                put("answer", q.answer)
                put("analysis", q.analysis)
                put("wrong_count", 0)
                put("last_seen_at", 0L)
            }
            db.insertWithOnConflict("quiz_questions", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        }
        // Seed default Wanshiming constellation nodes if empty
        val starCount = db.rawQuery("SELECT COUNT(*) FROM starmap_nodes", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        if (starCount == 0) {
            for (s in RewardWheelAndSlices.DEFAULT_STAR_NODES) {
                val cv = ContentValues().apply {
                    put("id", s.id)
                    put("title", s.title)
                    put("ring_layer", s.ringLayer)
                    put("angle_deg", s.angleDeg)
                    put("radius_ratio", s.radiusRatio)
                    put("status", s.status.code)
                    put("verified_count", s.verifiedCount)
                    put("live_minutes", s.liveMinutes)
                    put("obsidian_path", s.obsidianPath)
                    put("parent_id", s.parentId)
                }
                db.insertWithOnConflict("starmap_nodes", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }
        }
        seedThinkingDrillsIfEmpty(db, now)
        seedV26OfflineAssetsIfNeeded(db, now)
    }

    private fun seedV26OfflineAssetsIfNeeded(db: SQLiteDatabase, now: Long) {
        val quizJson = runCatching {
            appCtx.assets.open("quiz/offline_bank_v26.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrDefault("")
        val v26Questions = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.V26OfflineAssetLoader.parseQuizBankJson(quizJson)

        val drillJson = runCatching {
            appCtx.assets.open("quiz/thinking_drills_v26.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrDefault("")
        val v26Drills = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.V26OfflineAssetLoader.parseThinkingDrillsJson(drillJson)

        if (v26Questions.isEmpty() && v26Drills.isEmpty()) return
        db.beginTransaction()
        try {
            for (q in v26Questions) {
                val cv = ContentValues().apply {
                    put("id", q.id)
                    put("bank_name", "V26 行测全科离线大题库")
                    put("topic", q.topic)
                    put("stem", q.stem)
                    put("options_json", AnchorJson.encode(q.options))
                    put("answer", q.answer)
                    put("analysis", q.analysis)
                    put("wrong_count", 0)
                    put("last_seen_at", 0L)
                }
                db.insertWithOnConflict("quiz_questions", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }
            for (d in v26Drills) {
                val cv = ContentValues().apply {
                    put("id", d.id)
                    put("tier", d.tier.code)
                    put("dimension", d.dimension)
                    put("domain", d.domain)
                    put("short_material", d.shortMaterial)
                    put("step1_fact_prompt", d.step1FactPrompt)
                    put("step2_choices_json", AnchorJson.encode(d.step2Choices))
                    put("step2_correct_idx", d.step2CorrectIndex)
                    put("step3_whatif_prompt", d.step3WhatIfPrompt)
                    put("expected_anchors_json", AnchorJson.encode(d.expectedAnchors))
                    put("scaffold_hint", d.scaffoldStepAHint)
                    put("scaffold_choices_json", AnchorJson.encode(d.scaffoldStepBChoices))
                    put("scaffold_correct_idx", d.scaffoldStepBCorrectIndex)
                    put("default_ifthen", d.defaultIfThenRule)
                    put("standard_breakdown", d.standardBreakdown)
                    put("source_tag", d.sourceTag)
                    put("used_count", 0)
                    put("created_at_ms", now)
                }
                db.insertWithOnConflict("thinking_drill_pool", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun seedThinkingDrillsIfEmpty(db: SQLiteDatabase, now: Long = System.currentTimeMillis()) {
        for (d in ThinkingGymEngine.SEED_DRILLS) {
            val cv = ContentValues().apply {
                put("id", d.id)
                put("tier", d.tier.code)
                put("dimension", d.dimension)
                put("domain", d.domain)
                put("short_material", d.shortMaterial)
                put("step1_fact_prompt", d.step1FactPrompt)
                put("step2_choices_json", AnchorJson.encode(d.step2Choices))
                put("step2_correct_idx", d.step2CorrectIndex)
                put("step3_whatif_prompt", d.step3WhatIfPrompt)
                put("expected_anchors_json", AnchorJson.encode(d.expectedAnchors))
                put("scaffold_hint", d.scaffoldStepAHint)
                put("scaffold_choices_json", AnchorJson.encode(d.scaffoldStepBChoices))
                put("scaffold_correct_idx", d.scaffoldStepBCorrectIndex)
                put("default_ifthen", d.defaultIfThenRule)
                put("standard_breakdown", d.standardBreakdown)
                put("source_tag", d.sourceTag)
                put("used_count", 0)
                put("created_at_ms", now)
            }
            db.insertWithOnConflict("thinking_drill_pool", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        }
    }

    // ==================== Usage Telemetry ====================

    fun replaceDayAppUsage(day: String, apps: List<AppDailyUsage>) {
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            db.delete("usage_daily_apps", "day = ?", arrayOf(day))
            for (a in apps) {
                val cv = ContentValues().apply {
                    put("day", day)
                    put("pkg", a.pkg)
                    put("app_label", a.appLabel)
                    put("bucket", a.bucket.name)
                    put("foreground_min", a.foregroundMin)
                    put("foreground_sec", a.foregroundSec)
                    put("launches_or_hits", a.launchesOrHits)
                    put("exempted_min", a.exemptedMin)
                    put("last_updated_at", now)
                }
                db.insertWithOnConflict("usage_daily_apps", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun listDayAppUsage(day: String): List<AppDailyUsage> {
        val out = ArrayList<AppDailyUsage>()
        readableDatabase.rawQuery(
            "SELECT day, pkg, app_label, bucket, foreground_min, foreground_sec, launches_or_hits, exempted_min FROM usage_daily_apps WHERE day = ? ORDER BY foreground_sec DESC",
            arrayOf(day),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    AppDailyUsage(
                        day = c.getString(0),
                        pkg = c.getString(1),
                        appLabel = c.getString(2),
                        bucket = UsageBucket.fromName(c.getString(3)),
                        foregroundMin = c.getInt(4),
                        foregroundSec = c.getInt(5),
                        launchesOrHits = c.getInt(6),
                        exemptedMin = c.getInt(7),
                    ),
                )
            }
        }
        return out
    }

    fun upsertDayMetrics(summary: DailyUsageSummary) {
        val hourlyJson = AnchorJson.encode(
            linkedMapOf(
                "study" to summary.hourlyStudyMin,
                "ai" to summary.hourlyAiMin,
                "grey" to summary.hourlyGreyMin,
                "ent" to summary.hourlyEntMin,
                "total" to summary.hourlyTotalMin,
            ),
        )
        val cv = ContentValues().apply {
            put("day", summary.day)
            put("study_min", summary.studyMin)
            put("ai_min", summary.aiMin)
            put("grey_raw_min", summary.rawGreyZoneMin)
            put("grey_exempt_min", summary.exemptedWorkdayGreyMin)
            put("ent_min", summary.entertainmentMin)
            put("ent_opens", summary.blacklistAttempts)
            put("unlock_count", summary.unlockCount)
            put("switch_count", summary.appSwitchCount)
            put("longest_study_min", summary.longestStudyBlockMin)
            put("first_active", summary.firstActiveHhmm)
            put("last_active", summary.lastActiveHhmm)
            put("hourly_json", hourlyJson)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("usage_daily_metrics", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun summarizeDays(days: Int = 30): List<DailyUsageSummary> {
        val dayKeys = ArrayList<String>()
        readableDatabase.rawQuery(
            """
            SELECT day FROM (
                SELECT DISTINCT day FROM usage_daily_metrics
                UNION
                SELECT DISTINCT day FROM usage_daily_apps
            ) ORDER BY day DESC LIMIT ?
            """.trimIndent(),
            arrayOf(days.toString()),
        ).use { c ->
            while (c.moveToNext()) dayKeys.add(c.getString(0))
        }
        return dayKeys.map { d ->
            val apps = listDayAppUsage(d)
            var study = 0; var ai = 0; var grey = 0; var exemptedGrey = 0; var ent = 0; var hits = 0
            for (a in apps) {
                when (a.bucket) {
                    UsageBucket.L1_STUDY -> study += a.foregroundMin
                    UsageBucket.L2_AI -> ai += a.foregroundMin
                    UsageBucket.L35_GREY_ZONE -> {
                        grey += a.foregroundMin
                        exemptedGrey += a.exemptedMin
                    }
                    UsageBucket.L4_ENTERTAINMENT -> {
                        ent += a.foregroundMin
                        hits += a.launchesOrHits
                    }
                    UsageBucket.OTHER -> Unit
                }
            }
            var unlocks = 0; var switches = 0; var longest = 0
            var firstAct = ""; var lastAct = ""
            var hStudy = List(24) { 0 }; var hAi = List(24) { 0 }
            var hGrey = List(24) { 0 }; var hEnt = List(24) { 0 }; var hTotal = List(24) { 0 }

            readableDatabase.rawQuery(
                "SELECT study_min, ai_min, grey_raw_min, grey_exempt_min, ent_min, ent_opens, unlock_count, switch_count, longest_study_min, first_active, last_active, hourly_json FROM usage_daily_metrics WHERE day = ?",
                arrayOf(d),
            ).use { c ->
                if (c.moveToFirst()) {
                    if (apps.isEmpty()) {
                        study = c.getInt(0); ai = c.getInt(1); grey = c.getInt(2)
                        exemptedGrey = c.getInt(3); ent = c.getInt(4); hits = c.getInt(5)
                    }
                    unlocks = c.getInt(6)
                    switches = c.getInt(7)
                    longest = c.getInt(8)
                    firstAct = c.getString(9).orEmpty()
                    lastAct = c.getString(10).orEmpty()
                    val hm = runCatching { AnchorJson.parse(c.getString(11)) as? Map<*, *> }.getOrNull()
                    if (hm != null) {
                        fun parse24(k: String): List<Int> {
                            val raw = (hm[k] as? List<*>)?.map { (it as? Number)?.toInt() ?: 0 } ?: return List(24) { 0 }
                            return if (raw.size == 24) raw else List(24) { i -> raw.getOrElse(i) { 0 } }
                        }
                        hStudy = parse24("study")
                        hAi = parse24("ai")
                        hGrey = parse24("grey")
                        hEnt = parse24("ent")
                        hTotal = parse24("total")
                    }
                }
            }
            DailyUsageSummary(
                day = d,
                studyMin = study,
                aiMin = ai,
                rawGreyZoneMin = grey,
                exemptedWorkdayGreyMin = exemptedGrey,
                entertainmentMin = ent,
                blacklistAttempts = hits,
                topApps = apps,
                unlockCount = unlocks,
                appSwitchCount = switches,
                longestStudyBlockMin = longest,
                firstActiveHhmm = firstAct,
                lastActiveHhmm = lastAct,
                hourlyStudyMin = hStudy,
                hourlyGreyMin = hGrey,
                hourlyTotalMin = hTotal,
                hourlyAiMin = hAi,
                hourlyEntMin = hEnt,
            )
        }
    }

    fun buildLongTermStatsSummary(days: Int = 30): String {
        val list = summarizeDays(days)
        if (list.isEmpty()) return "暂无多日历史统计"
        val last7 = list.take(7)
        val n7 = last7.size.coerceAtLeast(1)
        val avgCore7 = last7.sumOf { it.coreInvestedMin } / n7
        val avgGrey7 = last7.sumOf { it.effectiveGreyZoneMin } / n7
        val avgUnlocks7 = last7.sumOf { it.unlockCount } / n7
        val nAll = list.size.coerceAtLeast(1)
        val avgCoreAll = list.sumOf { it.coreInvestedMin } / nAll
        val avgGreyAll = list.sumOf { it.effectiveGreyZoneMin } / nAll
        return "近${last7.size}天日均：正事+AI ${avgCore7}m · 有效灰区 ${avgGrey7}m · 解锁 ${avgUnlocks7}次｜累计${list.size}天均值：正事+AI ${avgCoreAll}m · 有效灰区 ${avgGreyAll}m"
    }

    // ==================== Campaigns & Plans ====================

    fun listCampaigns(): List<CampaignRow> {
        val out = ArrayList<CampaignRow>()
        readableDatabase.rawQuery(
            "SELECT id, parent_goal, name, deadline_date, unit_label, energy_mode, task_3d_title, target_units, done_units, nearest_deadline, tomorrow_first_step, last_plan_day, last_review_day, is_active, updated_at FROM campaigns_and_plans ORDER BY is_active DESC, updated_at DESC",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    CampaignRow(
                        id = c.getString(0),
                        parentGoal = c.getString(1),
                        name = c.getString(2),
                        deadlineDate = c.getString(3),
                        unitLabel = c.getString(4),
                        energyMode = EnergyMode.fromCode(c.getString(5)),
                        task3dTitle = c.getString(6),
                        targetUnits = c.getInt(7),
                        doneUnits = c.getInt(8),
                        nearestDeadline = c.getString(9),
                        tomorrowFirstStep = c.getString(10),
                        lastPlanDay = c.getString(11),
                        lastReviewDay = c.getString(12),
                        isActive = c.getInt(13) == 1,
                        updatedAt = c.getLong(14),
                    ),
                )
            }
        }
        return out
    }

    fun activeCampaign(): CampaignRow {
        val list = listCampaigns()
        return list.firstOrNull { it.isActive } ?: list.first()
    }

    fun upsertCampaign(row: CampaignRow, makeActive: Boolean = row.isActive) {
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            if (makeActive) {
                db.execSQL("UPDATE campaigns_and_plans SET is_active = 0")
            }
            val cv = ContentValues().apply {
                put("id", row.id)
                put("parent_goal", row.parentGoal.take(300))
                put("name", row.name.take(80))
                put("deadline_date", row.deadlineDate.take(16))
                put("unit_label", row.unitLabel.ifBlank { "题" }.take(12))
                put("energy_mode", row.energyMode.code)
                put("task_3d_title", row.task3dTitle.take(200))
                put("target_units", row.targetUnits.coerceIn(1, 5000))
                put("done_units", row.doneUnits.coerceAtLeast(0))
                put("nearest_deadline", row.nearestDeadline.take(240))
                put("tomorrow_first_step", row.tomorrowFirstStep.take(240))
                put("last_plan_day", row.lastPlanDay)
                put("last_review_day", row.lastReviewDay)
                put("is_active", if (makeActive) 1 else 0)
                put("updated_at", now)
            }
            db.insertWithOnConflict("campaigns_and_plans", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun setActiveCampaign(id: String) {
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            db.execSQL("UPDATE campaigns_and_plans SET is_active = 0")
            db.execSQL("UPDATE campaigns_and_plans SET is_active = 1, updated_at = ? WHERE id = ?", arrayOf<Any>(now, id))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun updateEnergyMode(mode: EnergyMode) {
        val cur = activeCampaign()
        upsertCampaign(cur.copy(energyMode = mode), makeActive = true)
    }

    // ==================== Flexible Governance Rules + Audit ====================

    fun listRules(): List<GovernanceRuleEntry> {
        val out = ArrayList<GovernanceRuleEntry>()
        readableDatabase.rawQuery(
            "SELECT rule_key, value_str, min_bound, max_bound, description, updated_by, update_reason, updated_at FROM governance_rules ORDER BY rule_key ASC",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    GovernanceRuleEntry(
                        key = c.getString(0),
                        valueStr = c.getString(1),
                        minBound = if (c.isNull(2)) null else c.getInt(2),
                        maxBound = if (c.isNull(3)) null else c.getInt(3),
                        description = c.getString(4),
                        updatedBy = c.getString(5),
                        updateReason = c.getString(6),
                        updatedAt = c.getLong(7),
                    ),
                )
            }
        }
        return out
    }

    fun rulesMap(): Map<String, GovernanceRuleEntry> = listRules().associateBy { it.key }

    fun updateRuleWithAudit(
        ruleKey: String,
        newValue: String,
        actor: String,
        reason: String,
        description: String? = null,
    ): Pair<Boolean, String> {
        val validation = GovernanceRules.validateRuleUpdate(ruleKey, newValue)
        if (!validation.allowed) return false to validation.message

        val db = writableDatabase
        val now = System.currentTimeMillis()
        val existing = rulesMap()[ruleKey.trim()]
        val oldVal = existing?.valueStr ?: "(新建)"
        val desc = description?.takeIf { it.isNotBlank() } ?: existing?.description ?: "动态扩展治理条例"

        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("rule_key", ruleKey.trim())
                put("value_str", validation.normalizedValue)
                if (existing?.minBound != null) put("min_bound", existing.minBound) else putNull("min_bound")
                if (existing?.maxBound != null) put("max_bound", existing.maxBound) else putNull("max_bound")
                put("description", desc)
                put("updated_by", actor.take(32))
                put("update_reason", reason.take(200))
                put("updated_at", now)
            }
            db.insertWithOnConflict("governance_rules", null, cv, SQLiteDatabase.CONFLICT_REPLACE)

            val audit = ContentValues().apply {
                put("rule_key", ruleKey.trim())
                put("old_value", oldVal)
                put("new_value", validation.normalizedValue)
                put("actor", actor.take(32))
                put("reason", reason.take(240))
                put("created_at", now)
            }
            db.insert("rule_audit_log", null, audit)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return true to "已将 $ruleKey 调整为 ${validation.normalizedValue}"
    }

    fun listRuleAuditLogs(limit: Int = 30): List<RuleAuditRow> {
        val out = ArrayList<RuleAuditRow>()
        readableDatabase.rawQuery(
            "SELECT id, rule_key, old_value, new_value, actor, reason, created_at FROM rule_audit_log ORDER BY id DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    RuleAuditRow(
                        id = c.getLong(0),
                        ruleKey = c.getString(1),
                        oldValue = c.getString(2),
                        newValue = c.getString(3),
                        actor = c.getString(4),
                        reason = c.getString(5),
                        createdAt = c.getLong(6),
                    ),
                )
            }
        }
        return out
    }

    // ==================== Chat & Tool Execution Logs ====================

    fun appendChatMessage(
        role: String,
        content: String,
        toolBadges: List<String> = emptyList(),
        moodTag: String = "",
        day: String = todayKey(),
        createdAt: Long = System.currentTimeMillis(),
    ): Long {
        val cv = ContentValues().apply {
            put("day", day)
            put("role", role.take(16))
            put("content", content.take(3000))
            put("tool_calls_json", AnchorJson.encode(toolBadges))
            put("mood_tag", moodTag.take(24))
            put("created_at", createdAt)
        }
        return writableDatabase.insert("chat_and_tool_logs", null, cv)
    }

    fun recentChatMessages(limit: Int = 60): List<ChatMessageRow> {
        val desc = ArrayList<ChatMessageRow>()
        readableDatabase.rawQuery(
            "SELECT id, day, role, content, tool_calls_json, mood_tag, created_at FROM chat_and_tool_logs ORDER BY id DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val badges = (runCatching { AnchorJson.parse(c.getString(4)) as? List<*> }.getOrNull() ?: emptyList<Any?>())
                    .mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                desc.add(
                    ChatMessageRow(
                        id = c.getLong(0),
                        day = c.getString(1),
                        role = c.getString(2),
                        content = c.getString(3),
                        toolBadges = badges,
                        moodTag = c.getString(5),
                        createdAt = c.getLong(6),
                    ),
                )
            }
        }
        return desc.reversed()
    }

    // ==================== Memory & Fragments ====================

    fun saveMemory(
        kind: String,
        title: String,
        content: String,
        dueDate: String = "",
        deltaUnits: Int = 0,
        campaignId: String = "",
        day: String = todayKey(),
    ) {
        val now = System.currentTimeMillis()
        val id = "${kind}_${now.toString(36)}_${(title.hashCode() and 0xfff).toString(16)}"
        val cv = ContentValues().apply {
            put("id", id)
            put("day", day)
            put("campaign_id", campaignId.ifBlank { activeCampaign().id })
            put("kind", kind.take(24))
            put("title", title.take(120))
            put("content", content.take(1500))
            put("due_date", dueDate.take(24))
            put("delta_units", deltaUnits)
            put("resolved", 0)
            put("created_at", now)
        }
        writableDatabase.insertWithOnConflict("memory_and_fragments", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun listMemories(kindFilter: String? = null, limit: Int = 50): List<MemoryEntryRow> {
        val out = ArrayList<MemoryEntryRow>()
        val sql = if (kindFilter.isNullOrBlank()) {
            "SELECT id, day, campaign_id, kind, title, content, due_date, delta_units, resolved, created_at FROM memory_and_fragments ORDER BY resolved ASC, created_at DESC LIMIT ?"
        } else {
            "SELECT id, day, campaign_id, kind, title, content, due_date, delta_units, resolved, created_at FROM memory_and_fragments WHERE kind = ? ORDER BY resolved ASC, created_at DESC LIMIT ?"
        }
        val args = if (kindFilter.isNullOrBlank()) arrayOf(limit.toString()) else arrayOf(kindFilter, limit.toString())
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                out.add(
                    MemoryEntryRow(
                        id = c.getString(0),
                        day = c.getString(1),
                        campaignId = c.getString(2),
                        kind = c.getString(3),
                        title = c.getString(4),
                        content = c.getString(5),
                        dueDate = c.getString(6),
                        deltaUnits = c.getInt(7),
                        resolved = c.getInt(8) == 1,
                        createdAt = c.getLong(9),
                    ),
                )
            }
        }
        return out
    }

    fun resolveMemory(id: String) {
        writableDatabase.execSQL("UPDATE memory_and_fragments SET resolved = 1 WHERE id = ?", arrayOf(id))
    }

    fun countTodayBreaks(day: String = todayKey()): Int {
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM memory_and_fragments WHERE day = ? AND kind IN ('unlock_gemini', 'unlock_quiz')",
            arrayOf(day),
        ).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    // ==================== Quiz Bank ====================

    fun quizBankCount(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM quiz_questions", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun upsertQuizQuestions(bankName: String, list: List<OfflineSeedBank.SeedQuestion>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (q in list) {
                val cv = ContentValues().apply {
                    put("id", q.id)
                    put("bank_name", bankName.take(80))
                    put("topic", q.topic.take(32))
                    put("stem", q.stem.take(1200))
                    put("options_json", AnchorJson.encode(q.options))
                    put("answer", q.answer)
                    put("analysis", q.analysis.take(800))
                    put("wrong_count", 0)
                    put("last_seen_at", 0L)
                }
                db.insertWithOnConflict("quiz_questions", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun pickNextQuizQuestion(
        excludeIds: Set<String>,
        topicFilter: String = "",
        mistakesOnly: Boolean = false,
    ): OfflineSeedBank.SeedQuestion {
        val cleanTopic = topicFilter.trim()
        val now = System.currentTimeMillis()
        val cooldown24h = now - 24L * 3600_000L
        val cooldown2h = now - 2L * 3600_000L

        fun queryPool(extraWhere: String, extraArgs: Array<String>, orderBy: String, limit: Int): List<OfflineSeedBank.SeedQuestion> {
            val whereParts = ArrayList<String>()
            val args = ArrayList<String>()
            if (cleanTopic.isNotEmpty() && cleanTopic != "全部") {
                whereParts.add("topic = ?")
                args.add(cleanTopic)
            }
            if (extraWhere.isNotBlank()) {
                whereParts.add(extraWhere)
                args.addAll(extraArgs)
            }
            val whereSql = if (whereParts.isEmpty()) "" else "WHERE ${whereParts.joinToString(" AND ")} "
            val out = ArrayList<OfflineSeedBank.SeedQuestion>()
            readableDatabase.rawQuery(
                "SELECT id, topic, stem, options_json, answer, analysis FROM quiz_questions ${whereSql}ORDER BY $orderBy LIMIT $limit",
                args.toTypedArray(),
            ).use { c ->
                while (c.moveToNext()) {
                    val opts = (runCatching { AnchorJson.parse(c.getString(3)) as? List<*> }.getOrNull() ?: emptyList<Any?>())
                        .mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                    if (opts.size >= 2) {
                        out.add(
                            OfflineSeedBank.SeedQuestion(
                                id = c.getString(0),
                                topic = c.getString(1),
                                stem = c.getString(2),
                                options = opts,
                                answer = c.getString(4),
                                analysis = c.getString(5),
                            ),
                        )
                    }
                }
            }
            return out
        }

        if (mistakesOnly) {
            val mistakePool = queryPool("wrong_count > 0", emptyArray(), "last_seen_at ASC", 240)
            val unseenMistake = mistakePool.filterNot { it.id in excludeIds }
            if (unseenMistake.isNotEmpty()) return unseenMistake.random()
            if (mistakePool.isNotEmpty()) return mistakePool.random()
            return pickNextQuizQuestion(excludeIds, topicFilter = "", mistakesOnly = false)
        }

        val fresh24h = queryPool(
            "(last_seen_at = 0 OR last_seen_at < ?)",
            arrayOf(cooldown24h.toString()),
            "last_seen_at ASC",
            600,
        ).filterNot { it.id in excludeIds }
        if (fresh24h.isNotEmpty()) {
            return if (cleanTopic.isEmpty() || cleanTopic == "全部") {
                val byTopic = fresh24h.groupBy { it.topic.ifBlank { "综合" } }
                val pickedTopic = byTopic.keys.random()
                byTopic[pickedTopic].orEmpty().random()
            } else {
                fresh24h.random()
            }
        }

        val fresh2h = queryPool(
            "last_seen_at < ?",
            arrayOf(cooldown2h.toString()),
            "last_seen_at ASC",
            600,
        ).filterNot { it.id in excludeIds }
        if (fresh2h.isNotEmpty()) return fresh2h.random()

        val allPool = queryPool("", emptyArray(), "last_seen_at ASC", 600)
        val allUnseen = allPool.filterNot { it.id in excludeIds }
        if (allUnseen.isNotEmpty()) return allUnseen.random()
        if (allPool.isNotEmpty()) return allPool.random()

        if (cleanTopic.isNotEmpty() && cleanTopic != "全部") {
            return pickNextQuizQuestion(excludeIds, topicFilter = "", mistakesOnly = false)
        }
        val seedUnseen = OfflineSeedBank.QUESTIONS.filterNot { it.id in excludeIds }
        return (if (seedUnseen.isNotEmpty()) seedUnseen else OfflineSeedBank.QUESTIONS).random()
    }

    fun findQuizQuestionById(id: String): OfflineSeedBank.SeedQuestion? {
        val clean = id.trim()
        if (clean.isEmpty()) return null
        readableDatabase.rawQuery(
            "SELECT id, topic, stem, options_json, answer, analysis FROM quiz_questions WHERE id = ? LIMIT 1",
            arrayOf(clean),
        ).use { c ->
            if (c.moveToFirst()) {
                val opts = (runCatching { AnchorJson.parse(c.getString(3)) as? List<*> }.getOrNull() ?: emptyList<Any?>())
                    .mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                if (opts.size >= 2) {
                    return OfflineSeedBank.SeedQuestion(
                        id = c.getString(0),
                        topic = c.getString(1),
                        stem = c.getString(2),
                        options = opts,
                        answer = c.getString(4),
                        analysis = c.getString(5),
                    )
                }
            }
        }
        return OfflineSeedBank.QUESTIONS.firstOrNull { it.id == clean }
    }

    fun countQuizTopicsSummary(): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        readableDatabase.rawQuery("SELECT topic, COUNT(*) FROM quiz_questions GROUP BY topic ORDER BY COUNT(*) DESC", null).use { c ->
            while (c.moveToNext()) {
                out[c.getString(0)] = c.getInt(1)
            }
        }
        return out
    }

    fun recordQuizAttempt(id: String, correct: Boolean) {
        val now = System.currentTimeMillis()
        if (correct) {
            writableDatabase.execSQL("UPDATE quiz_questions SET wrong_count = 0, last_seen_at = ? WHERE id = ?", arrayOf<Any>(now, id))
        } else {
            writableDatabase.execSQL("UPDATE quiz_questions SET wrong_count = wrong_count + 1, last_seen_at = ? WHERE id = ?", arrayOf<Any>(now, id))
        }
    }

    data class QuizBankSummary(
        val bankName: String,
        val totalCount: Int,
        val mistakeCount: Int,
    )

    data class QuizManageRow(
        val id: String,
        val bankName: String,
        val topic: String,
        val stem: String,
        val options: List<String>,
        val answer: String,
        val analysis: String,
        val wrongCount: Int,
    )

    fun listQuizBanksSummary(): List<QuizBankSummary> {
        val out = ArrayList<QuizBankSummary>()
        readableDatabase.rawQuery(
            "SELECT bank_name, COUNT(*), SUM(CASE WHEN wrong_count > 0 THEN 1 ELSE 0 END) FROM quiz_questions GROUP BY bank_name ORDER BY COUNT(*) DESC",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    QuizBankSummary(
                        bankName = c.getString(0).orEmpty(),
                        totalCount = c.getInt(1),
                        mistakeCount = c.getInt(2),
                    ),
                )
            }
        }
        return out
    }

    fun listQuizQuestionsPaged(
        bankFilter: String = "",
        mistakesOnly: Boolean = false,
        query: String = "",
        offset: Int = 0,
        limit: Int = 10,
    ): Pair<List<QuizManageRow>, Int> {
        val whereParts = ArrayList<String>()
        val args = ArrayList<String>()
        if (bankFilter.isNotBlank()) {
            whereParts.add("bank_name = ?")
            args.add(bankFilter.trim())
        }
        if (mistakesOnly) {
            whereParts.add("wrong_count > 0")
        }
        val cleanQ = query.trim()
        if (cleanQ.isNotEmpty()) {
            whereParts.add("(stem LIKE ? OR topic LIKE ? OR analysis LIKE ?)")
            args.add("%$cleanQ%")
            args.add("%$cleanQ%")
            args.add("%$cleanQ%")
        }
        val whereClause = if (whereParts.isEmpty()) "" else "WHERE ${whereParts.joinToString(" AND ")}"
        val total = readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM quiz_questions $whereClause",
            args.toTypedArray(),
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }

        val out = ArrayList<QuizManageRow>()
        val listArgs = ArrayList(args).apply {
            add(limit.coerceIn(1, 40).toString())
            add(offset.coerceAtLeast(0).toString())
        }
        readableDatabase.rawQuery(
            "SELECT id, bank_name, topic, stem, options_json, answer, analysis, wrong_count FROM quiz_questions $whereClause ORDER BY wrong_count DESC, last_seen_at DESC LIMIT ? OFFSET ?",
            listArgs.toTypedArray(),
        ).use { c ->
            while (c.moveToNext()) {
                val opts = (runCatching { AnchorJson.parse(c.getString(4)) as? List<*> }.getOrNull() ?: emptyList<Any?>())
                    .mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                out.add(
                    QuizManageRow(
                        id = c.getString(0),
                        bankName = c.getString(1).orEmpty(),
                        topic = c.getString(2).orEmpty(),
                        stem = c.getString(3).orEmpty(),
                        options = opts,
                        answer = c.getString(5).orEmpty(),
                        analysis = c.getString(6).orEmpty(),
                        wrongCount = c.getInt(7),
                    ),
                )
            }
        }
        return out to total
    }

    fun resetQuizWrongCount(id: String) {
        writableDatabase.execSQL(
            "UPDATE quiz_questions SET wrong_count = 0, last_seen_at = ? WHERE id = ?",
            arrayOf<Any>(System.currentTimeMillis(), id),
        )
    }

    fun deleteQuizQuestion(id: String) {
        writableDatabase.delete("quiz_questions", "id = ?", arrayOf(id))
    }

    fun deleteQuizBank(bankName: String) {
        writableDatabase.delete("quiz_questions", "bank_name = ?", arrayOf(bankName))
    }

    fun exportObsidianMarkdown(day: String = todayKey()): String {
        val c = activeCampaign()
        val apps = listDayAppUsage(day)
        val mems = listMemories(limit = 30)
        val audits = listRuleAuditLogs(10)
        val sb = StringBuilder()
        sb.append("# 语锚日报 ($day)\n\n")
        sb.append("- **当前战役**：${c.name}（死线 ${c.deadlineDate}｜3日死任务：${c.task3dTitle}｜进度 ${c.doneUnits}/${c.targetUnits}${c.unitLabel}）\n")
        sb.append("- **72h 最近死线**：${c.nearestDeadline}\n")
        sb.append("- **明日第 1 个 15m 起步动作**：${c.tomorrowFirstStep}\n\n")
        if (apps.isNotEmpty()) {
            sb.append("## 今日分 App 用时明细\n")
            apps.take(20).forEach { a ->
                sb.append("- [${a.bucket.label}] **${a.appLabel}** (`${a.pkg}`): ${a.foregroundMin}m (启动/触发 ${a.launchesOrHits}次)\n")
            }
            sb.append("\n")
        }
        if (mems.isNotEmpty()) {
            sb.append("## 碎片、避坑口诀与审批记录\n")
            mems.take(20).forEach { m ->
                sb.append("- [${m.kind}] (${m.day}) **${m.title}**：${m.content}\n")
            }
            sb.append("\n")
        }
        if (audits.isNotEmpty()) {
            sb.append("## 动态治理条例变更日志\n")
            audits.forEach { a ->
                sb.append("- `${a.ruleKey}`: `${a.oldValue}` → `${a.newValue}` (${a.actor}: ${a.reason})\n")
            }
        }
        return sb.toString().trimEnd()
    }

    fun addRealWorldTask(
        rawInput: String,
        firstStepOverride: String = "",
        dueWallOverride: Long = 0L,
        dueLabelOverride: String = "",
        categoryOverride: String = "",
    ): RealWorldTaskRow {
        val now = System.currentTimeMillis()
        val parsed = RealWorldTaskEngine.parseNaturalInput(rawInput, now)
        val id = "rt_${now.toString(36)}_${(now % 997).toString(36)}"
        val row = RealWorldTaskRow(
            id = id,
            title = parsed.title,
            firstStep = firstStepOverride.trim().ifBlank { parsed.firstStep },
            dueWallMs = if (dueWallOverride > 0L) dueWallOverride else parsed.dueWallMs,
            dueLabel = dueLabelOverride.trim().ifBlank { parsed.dueLabel },
            status = "open",
            deferCount = 0,
            category = categoryOverride.trim().ifBlank { parsed.category },
            createdAt = now,
            updatedAt = now,
        )
        val cv = ContentValues().apply {
            put("id", row.id)
            put("title", row.title)
            put("first_step", row.firstStep)
            put("due_wall_ms", row.dueWallMs)
            put("due_label", row.dueLabel)
            put("status", row.status)
            put("defer_count", row.deferCount)
            put("category", row.category)
            put("created_at", row.createdAt)
            put("updated_at", row.updatedAt)
        }
        writableDatabase.insertWithOnConflict("real_world_tasks", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        return row
    }

    fun listOpenRealTasks(limit: Int = 20): List<RealWorldTaskRow> {
        val out = ArrayList<RealWorldTaskRow>()
        readableDatabase.rawQuery(
            "SELECT id, title, first_step, due_wall_ms, due_label, status, defer_count, category, created_at, updated_at FROM real_world_tasks WHERE status = 'open' ORDER BY due_wall_ms ASC, defer_count DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    RealWorldTaskRow(
                        id = c.getString(0),
                        title = c.getString(1),
                        firstStep = c.getString(2),
                        dueWallMs = c.getLong(3),
                        dueLabel = c.getString(4),
                        status = c.getString(5),
                        deferCount = c.getInt(6),
                        category = c.getString(7),
                        createdAt = c.getLong(8),
                        updatedAt = c.getLong(9),
                    ),
                )
            }
        }
        return out
    }

    fun completeRealWorldTask(taskId: String, proofNote: String = ""): Boolean {
        val now = System.currentTimeMillis()
        val taskTitle = findRealTaskTitle(taskId) ?: return false
        writableDatabase.execSQL(
            "UPDATE real_world_tasks SET status = 'done', updated_at = ? WHERE id = ?",
            arrayOf<Any>(now, taskId),
        )
        saveMemory(
            kind = "fragment",
            title = "✅ 现实事销账：$taskTitle",
            content = proofNote.trim().ifBlank { "已完成现实事务并核销。" },
        )
        return true
    }

    fun deferRealWorldTask(taskId: String, newDueWallMs: Long, newDueLabel: String, reason: String = ""): Boolean {
        val now = System.currentTimeMillis()
        val taskTitle = findRealTaskTitle(taskId) ?: return false
        writableDatabase.execSQL(
            "UPDATE real_world_tasks SET due_wall_ms = ?, due_label = ?, defer_count = defer_count + 1, updated_at = ? WHERE id = ?",
            arrayOf<Any>(newDueWallMs, newDueLabel, now, taskId),
        )
        if (reason.isNotBlank()) {
            saveMemory(
                kind = "fragment",
                title = "📅 现实事改期：$taskTitle",
                content = "顺延至 $newDueLabel（$reason）",
            )
        }
        return true
    }

    fun dropRealWorldTask(taskId: String, reason: String = ""): Boolean {
        val now = System.currentTimeMillis()
        val taskTitle = findRealTaskTitle(taskId) ?: return false
        writableDatabase.execSQL(
            "UPDATE real_world_tasks SET status = 'dropped', updated_at = ? WHERE id = ?",
            arrayOf<Any>(now, taskId),
        )
        saveMemory(
            kind = "fragment",
            title = "🗑️ 现实事止损放弃：$taskTitle",
            content = reason.trim().ifBlank { "战略放弃以释放大脑工作记忆" },
        )
        return true
    }

    private fun findRealTaskTitle(taskId: String): String? =
        readableDatabase.rawQuery("SELECT title FROM real_world_tasks WHERE id = ?", arrayOf(taskId)).use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }

    fun buildRealTasksBriefForAgent(nowWallMs: Long = System.currentTimeMillis()): String {
        val list = listOpenRealTasks(5)
        if (list.isEmpty()) return "暂无未结现实事务"
        return list.joinToString("\n") { t ->
            val tag = RealWorldTaskEngine.formatUrgencyTag(t, nowWallMs)
            val deferNote = if (t.deferCount > 0) " · 已拖${t.deferCount}次" else ""
            "• [${t.id}] ($tag$deferNote | ${t.dueLabel}) ${t.title} → 2分钟起手：${t.firstStep}"
        }
    }

    fun logDispatchEvent(
        channel: String,
        target: String,
        outcome: DispatchOutcome,
        durationSec: Int = 0,
        bankDeltaMin: Int = 0,
        verdictText: String = "",
        nowWallMs: Long = System.currentTimeMillis(),
    ): Long {
        val cv = ContentValues().apply {
            put("day", todayKey(nowWallMs))
            put("channel", channel.trim().take(48))
            put("target", target.trim().take(120))
            put("outcome", outcome.code)
            put("duration_sec", durationSec.coerceAtLeast(0))
            put("bank_delta_min", bankDeltaMin)
            put("verdict_text", verdictText.trim().take(240))
            put("created_at", nowWallMs)
        }
        return runCatching { writableDatabase.insert("dispatch_schedule_logs", null, cv) }.getOrDefault(-1L)
    }

    fun listDispatchLogs(limit: Int = 80, days: Int = 7): List<DispatchLogRow> {
        val sinceMs = System.currentTimeMillis() - days.coerceIn(1, 90) * 86_400_000L
        val out = ArrayList<DispatchLogRow>()
        readableDatabase.rawQuery(
            "SELECT id, day, channel, target, outcome, duration_sec, bank_delta_min, verdict_text, created_at " +
                "FROM dispatch_schedule_logs WHERE created_at >= ? ORDER BY created_at DESC LIMIT ?",
            arrayOf(sinceMs.toString(), limit.coerceIn(1, 300).toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    DispatchLogRow(
                        id = c.getLong(0),
                        day = c.getString(1),
                        channel = c.getString(2),
                        target = c.getString(3),
                        outcome = DispatchOutcome.fromCode(c.getString(4)),
                        durationSec = c.getInt(5),
                        bankDeltaMin = c.getInt(6),
                        verdictText = c.getString(7),
                        createdAt = c.getLong(8),
                    ),
                )
            }
        }
        return out
    }

    fun summarizeDispatchLogs(days: Int = 1): DispatchStatsSummary {
        val cleanDays = days.coerceIn(1, 90)
        val rows = if (cleanDays == 1) {
            val today = todayKey()
            listDispatchLogs(limit = 300, days = 2).filter { it.day == today }
        } else {
            listDispatchLogs(limit = 300, days = cleanDays)
        }
        return DispatchLedgerAnalytics.summarize(rows, dayCount = cleanDays)
    }

    fun pruneOldDispatchLogs(keepDays: Int = 30): Int {
        val cutoff = System.currentTimeMillis() - keepDays.coerceIn(7, 365) * 86_400_000L
        return runCatching {
            writableDatabase.delete("dispatch_schedule_logs", "created_at < ?", arrayOf(cutoff.toString()))
        }.getOrDefault(0)
    }

    // ==================== V8.0 Custom Task Sources, Ebbinghaus & Fragment Cleanup ====================

    fun listCustomTaskSources(onlyEnabled: Boolean = false): List<CustomRecurringTask> {
        val out = ArrayList<CustomRecurringTask>()
        val sql = if (onlyEnabled) {
            "SELECT id, title, first_step, target_min, preferred_track, target_app_pkg, target_app_label, enabled, last_completed_day FROM custom_task_sources WHERE enabled = 1 ORDER BY created_at DESC"
        } else {
            "SELECT id, title, first_step, target_min, preferred_track, target_app_pkg, target_app_label, enabled, last_completed_day FROM custom_task_sources ORDER BY created_at DESC"
        }
        readableDatabase.rawQuery(sql, null).use { c ->
            while (c.moveToNext()) {
                out.add(
                    CustomRecurringTask(
                        id = c.getString(0),
                        title = c.getString(1),
                        firstStep = c.getString(2),
                        targetMin = c.getInt(3),
                        preferredTrack = TimeSlotTrack.fromCode(c.getString(4)),
                        targetAppPkg = c.getString(5),
                        targetAppLabel = c.getString(6),
                        enabled = c.getInt(7) == 1,
                        lastCompletedDay = c.getString(8),
                    ),
                )
            }
        }
        return out
    }

    fun upsertCustomTaskSource(task: CustomRecurringTask) {
        val cv = ContentValues().apply {
            put("id", task.id)
            put("title", task.title.trim().take(60))
            put("first_step", task.firstStep.trim().take(120))
            put("target_min", task.targetMin.coerceIn(5, 60))
            put("preferred_track", task.preferredTrack.code)
            put("target_app_pkg", task.targetAppPkg.trim().take(120))
            put("target_app_label", task.targetAppLabel.trim().take(48))
            put("enabled", if (task.enabled) 1 else 0)
            put("last_completed_day", task.lastCompletedDay.trim())
            put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("custom_task_sources", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun markCustomTaskCompletedToday(id: String, day: String = todayKey()) {
        writableDatabase.execSQL(
            "UPDATE custom_task_sources SET last_completed_day = ? WHERE id = ?",
            arrayOf<Any>(day, id),
        )
    }

    fun deleteCustomTaskSource(id: String) {
        writableDatabase.delete("custom_task_sources", "id = ?", arrayOf(id))
    }

    fun pickDueReviewCandidates(nowWallMs: Long = System.currentTimeMillis(), limit: Int = 5): List<DueReviewItem> {
        val out = ArrayList<DueReviewItem>()
        readableDatabase.rawQuery(
            "SELECT id, bank_name, topic, stem, wrong_count, last_seen_at FROM quiz_questions ORDER BY wrong_count DESC, last_seen_at ASC LIMIT 60",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val bank = c.getString(1)
                val topic = c.getString(2)
                val stem = c.getString(3)
                val wrongs = c.getInt(4)
                val lastSeen = c.getLong(5)
                val (due, elapsed) = TaskOrchestratorEngine.isDueForEbbinghaus(wrongs, lastSeen, nowWallMs)
                val isDt = bank == "cross_device_sync" || topic.contains("DeepTutor", ignoreCase = true)
                if (due || (isDt && lastSeen <= 0L)) {
                    out.add(
                        DueReviewItem(
                            id = id,
                            bankName = bank,
                            topic = topic,
                            stemPreview = stem.take(56),
                            wrongCount = wrongs,
                            lastSeenAt = lastSeen,
                            overdueDays = elapsed,
                            isDeepTutorSync = isDt,
                        ),
                    )
                }
            }
        }
        return out.take(limit)
    }

    fun listStaleUnresolvedFragments(olderThanHours: Int = 48, limit: Int = 5): List<StaleFragmentItem> {
        val now = System.currentTimeMillis()
        val cutoff = now - olderThanHours.coerceIn(12, 240) * 3600_000L
        val out = ArrayList<StaleFragmentItem>()
        readableDatabase.rawQuery(
            "SELECT id, title, created_at FROM memory_and_fragments WHERE kind = 'fragment' AND resolved = 0 AND created_at <= ? ORDER BY created_at ASC LIMIT ?",
            arrayOf(cutoff.toString(), limit.coerceIn(1, 20).toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val created = c.getLong(2)
                val ageH = ((now - created) / 3600_000L).toInt().coerceAtLeast(olderThanHours)
                out.add(StaleFragmentItem(id = c.getString(0), title = c.getString(1), ageHours = ageH))
            }
        }
        return out
    }

    // ==================== V8.1 Defensive 10m Verification Units ====================

    fun recordVerificationUnit(
        period: String,
        noteText: String,
        screenshotUri: String = "",
        screenshotHash: String = "",
        unitMinutes: Int = 10,
        bankAwardMin: Int = 5,
        nowWallMs: Long = System.currentTimeMillis(),
    ): Long {
        val cv = ContentValues().apply {
            put("day", todayKey(nowWallMs))
            put("period", period.trim().ifBlank { "am" })
            put("note_text", noteText.trim().take(240))
            put("screenshot_uri", screenshotUri.trim().take(260))
            put("screenshot_hash", screenshotHash.trim().take(80))
            put("unit_minutes", unitMinutes.coerceIn(5, 60))
            put("bank_award_min", bankAwardMin.coerceIn(0, 15))
            put("created_at", nowWallMs)
        }
        return runCatching { writableDatabase.insert("verification_units", null, cv) }.getOrDefault(-1L)
    }

    fun countRecentVerifiedSlots(days: Int = 7): Int {
        val since = System.currentTimeMillis() - days.coerceIn(1, 30) * 86_400_000L
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM verification_units WHERE created_at >= ?",
            arrayOf(since.toString()),
        ).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun countVerifiedSlotsByDay(days: Int = 365): Map<String, Int> {
        val since = System.currentTimeMillis() - days.coerceIn(7, 730) * 86_400_000L
        val out = LinkedHashMap<String, Int>()
        readableDatabase.rawQuery(
            "SELECT day, COUNT(*) FROM verification_units WHERE created_at >= ? GROUP BY day",
            arrayOf(since.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val d = c.getString(0).orEmpty()
                val cnt = c.getInt(1)
                if (d.isNotEmpty()) out[d] = cnt
            }
        }
        return out
    }

    fun cleanupLegacyPollutedFragmentsAndColdLogs(keepDays: Int = 30): Triple<Int, Int, Int> {
        val db = writableDatabase
        val cutoff = System.currentTimeMillis() - keepDays.coerceIn(7, 365) * 86_400_000L
        var movedFragments = 0
        var prunedDispatch = 0
        var prunedAudits = 0
        db.beginTransaction()
        try {
            val idsToMove = ArrayList<String>()
            db.rawQuery(
                "SELECT id, title FROM memory_and_fragments WHERE kind = 'fragment'",
                null,
            ).use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0)
                    val title = c.getString(1).orEmpty()
                    if (!io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ArchiveLogFormatter.isPureUserFragment(title, "fragment")) {
                        idsToMove.add(id)
                    }
                }
            }
            for (id in idsToMove) {
                db.execSQL("UPDATE memory_and_fragments SET kind = 'system_audit', resolved = 1 WHERE id = ?", arrayOf<Any>(id))
                movedFragments++
            }
            prunedDispatch = db.delete("dispatch_schedule_logs", "created_at < ?", arrayOf(cutoff.toString()))
            prunedAudits = db.delete(
                "memory_and_fragments",
                "kind = 'system_audit' AND created_at < ?",
                arrayOf(cutoff.toString()),
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return Triple(movedFragments, prunedDispatch, prunedAudits)
    }

    fun archiveExpiredOpenSlices(todayDay: String = todayKey()): Int {
        return runCatching {
            val cv = ContentValues().apply { put("status", "archived") }
            writableDatabase.update(
                "plan_slices",
                cv,
                "status = 'open' AND day < ?",
                arrayOf(todayDay),
            )
        }.getOrDefault(0)
    }

    /** Returns Triple(totalToday, amToday, pmToday). */
    fun countTodayVerificationUnits(day: String = todayKey()): Triple<Int, Int, Int> {
        var total = 0
        var am = 0
        var pm = 0
        readableDatabase.rawQuery(
            "SELECT period, COUNT(*) FROM verification_units WHERE day = ? GROUP BY period",
            arrayOf(day),
        ).use { c ->
            while (c.moveToNext()) {
                val p = c.getString(0)
                val cnt = c.getInt(1)
                total += cnt
                if (p.equals("am", ignoreCase = true)) am += cnt else pm += cnt
            }
        }
        return Triple(total, am, pm)
    }

    fun listRecentScreenshotHashes(limit: Int = 12): List<String> {
        val out = ArrayList<String>()
        readableDatabase.rawQuery(
            "SELECT screenshot_hash FROM verification_units WHERE screenshot_hash != '' ORDER BY created_at DESC LIMIT ?",
            arrayOf(limit.coerceIn(1, 40).toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(c.getString(0))
            }
        }
        return out
    }

    fun listVerificationUnits(days: Int = 7, limit: Int = 40): List<VerificationUnitRow> {
        val since = System.currentTimeMillis() - days.coerceIn(1, 90) * 86_400_000L
        val out = ArrayList<VerificationUnitRow>()
        readableDatabase.rawQuery(
            "SELECT id, day, period, note_text, screenshot_uri, screenshot_hash, unit_minutes, bank_award_min, created_at " +
                "FROM verification_units WHERE created_at >= ? ORDER BY created_at DESC LIMIT ?",
            arrayOf(since.toString(), limit.coerceIn(1, 100).toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    VerificationUnitRow(
                        id = c.getLong(0),
                        day = c.getString(1),
                        period = c.getString(2),
                        noteText = c.getString(3),
                        screenshotUri = c.getString(4),
                        screenshotHash = c.getString(5),
                        unitMinutes = c.getInt(6),
                        bankAwardMin = c.getInt(7),
                        createdAt = c.getLong(8),
                    ),
                )
            }
        }
        return out
    }

    fun summarizeVerificationAbility(nowWallMs: Long = System.currentTimeMillis()): io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerificationAbilityReport {
        val since30 = nowWallMs - 30L * 86_400_000L
        val units = ArrayList<VerificationUnitRow>()
        readableDatabase.rawQuery(
            "SELECT id, day, period, note_text, screenshot_uri, screenshot_hash, unit_minutes, bank_award_min, created_at " +
                "FROM verification_units WHERE created_at >= ? ORDER BY created_at DESC LIMIT 500",
            arrayOf(since30.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                units.add(
                    VerificationUnitRow(
                        id = c.getLong(0),
                        day = c.getString(1),
                        period = c.getString(2),
                        noteText = c.getString(3),
                        screenshotUri = c.getString(4),
                        screenshotHash = c.getString(5),
                        unitMinutes = c.getInt(6),
                        bankAwardMin = c.getInt(7),
                        createdAt = c.getLong(8),
                    ),
                )
            }
        }
        var attempts = 0
        var wrong = 0
        readableDatabase.rawQuery(
            "SELECT COUNT(CASE WHEN last_seen_at > 0 THEN 1 END), COALESCE(SUM(CASE WHEN wrong_count > 0 THEN 1 ELSE 0 END), 0) FROM quiz_questions",
            emptyArray(),
        ).use { c ->
            if (c.moveToFirst()) {
                attempts = c.getInt(0)
                wrong = c.getInt(1)
            }
        }
        return io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerificationAbilityStatsEngine.evaluate(
            unitsLast30d = units,
            quizAttempts = attempts,
            quizWrong = wrong,
            nowWallMs = nowWallMs,
        )
    }

    // ==================== V9 Long-Term Execution Collector & Proactive Questions ====================

    fun insertLifeLedgerEntry(
        entryType: LedgerEntryType,
        category: LedgerCategory,
        title: String,
        doneSlot: String = "",
        thoughtSlot: String = "",
        nextSlot: String = "",
        screenshotUri: String = "",
        screenshotAHash: String = "",
        durationMin: Int = 0,
        nowWallMs: Long = System.currentTimeMillis(),
    ): String {
        val day = todayKey(nowWallMs)
        val ym = day.take(7)
        val yr = day.take(4)
        val id = "ll_${nowWallMs.toString(36)}_${(Math.random() * 9999).toInt()}"
        val cv = ContentValues().apply {
            put("id", id)
            put("day", day)
            put("year_month", ym)
            put("year", yr)
            put("entry_type", entryType.code)
            put("category", category.code)
            put("title", title.trim().take(80))
            put("done_slot", doneSlot.trim().take(400))
            put("thought_slot", thoughtSlot.trim().take(400))
            put("next_slot", nextSlot.trim().take(240))
            put("screenshot_uri", screenshotUri.trim().take(260))
            put("screenshot_ahash", screenshotAHash.trim().take(32))
            put("duration_min", durationMin.coerceIn(0, 240))
            put("processed_by_ai", 0)
            put("created_at", nowWallMs)
        }
        writableDatabase.insertWithOnConflict("life_ledger_entries", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        return id
    }

    private fun cursorToLifeEntry(c: android.database.Cursor): LifeLedgerEntry = LifeLedgerEntry(
        id = c.getString(0),
        day = c.getString(1),
        yearMonth = c.getString(2),
        year = c.getString(3),
        entryType = LedgerEntryType.fromCode(c.getString(4)),
        category = LedgerCategory.fromCode(c.getString(5)),
        title = c.getString(6),
        doneSlot = c.getString(7),
        thoughtSlot = c.getString(8),
        nextSlot = c.getString(9),
        screenshotUri = c.getString(10),
        screenshotAHash = c.getString(11),
        durationMin = c.getInt(12),
        processedByAi = c.getInt(13) == 1,
        createdAt = c.getLong(14),
    )

    fun listLifeLedgerByPrefix(
        prefix: String,
        categoryFilter: LedgerCategory? = null,
        limit: Int = 120,
    ): List<LifeLedgerEntry> {
        val out = ArrayList<LifeLedgerEntry>()
        val likeArg = "${prefix.trim()}%"
        val sql = if (categoryFilter == null) {
            "SELECT id, day, year_month, year, entry_type, category, title, done_slot, thought_slot, next_slot, screenshot_uri, screenshot_ahash, duration_min, processed_by_ai, created_at FROM life_ledger_entries WHERE day LIKE ? ORDER BY created_at DESC LIMIT ?"
        } else {
            "SELECT id, day, year_month, year, entry_type, category, title, done_slot, thought_slot, next_slot, screenshot_uri, screenshot_ahash, duration_min, processed_by_ai, created_at FROM life_ledger_entries WHERE day LIKE ? AND category = ? ORDER BY created_at DESC LIMIT ?"
        }
        val args = if (categoryFilter == null) {
            arrayOf(likeArg, limit.coerceIn(1, 300).toString())
        } else {
            arrayOf(likeArg, categoryFilter.code, limit.coerceIn(1, 300).toString())
        }
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) out.add(cursorToLifeEntry(c))
        }
        return out
    }

    fun listUnprocessedLedgerEntries(limit: Int = 35): List<LifeLedgerEntry> {
        val out = ArrayList<LifeLedgerEntry>()
        readableDatabase.rawQuery(
            "SELECT id, day, year_month, year, entry_type, category, title, done_slot, thought_slot, next_slot, screenshot_uri, screenshot_ahash, duration_min, processed_by_ai, created_at FROM life_ledger_entries WHERE processed_by_ai = 0 ORDER BY created_at DESC LIMIT ?",
            arrayOf(limit.coerceIn(1, 100).toString()),
        ).use { c ->
            while (c.moveToNext()) out.add(cursorToLifeEntry(c))
        }
        return out
    }

    fun markLedgerEntriesProcessed(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (id in ids) {
                db.execSQL("UPDATE life_ledger_entries SET processed_by_ai = 1 WHERE id = ?", arrayOf<Any>(id))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun summarizeLedgerPeriod(prefix: String): PeriodLedgerSummary {
        val clean = prefix.trim()
        val entries = listLifeLedgerByPrefix(clean, categoryFilter = null, limit = 300)
        val daySet = LinkedHashSet<String>()
        var verifyUnits = 0
        var totalMin = 0
        var fragCount = 0
        var qaCount = 0
        val catCounts = HashMap<LedgerCategory, Int>()
        entries.forEach { e ->
            daySet.add(e.day)
            catCounts[e.category] = (catCounts[e.category] ?: 0) + 1
            when (e.entryType) {
                LedgerEntryType.VERIFY_10M -> {
                    verifyUnits++
                    totalMin += e.durationMin.coerceAtLeast(10)
                    if (e.thoughtSlot.isNotBlank() && e.thoughtSlot != "无新卡点") fragCount++
                }
                LedgerEntryType.FRAGMENT -> fragCount++
                LedgerEntryType.QUESTION_ANSWER -> qaCount++
                else -> {}
            }
        }
        return PeriodLedgerSummary(
            prefix = clean,
            activeDays = daySet.size,
            totalVerifyUnits = verifyUnits,
            totalFocusMin = totalMin,
            totalFragments = fragCount,
            totalQuestionAnswers = qaCount,
            countByCategory = catCounts,
        )
    }

    fun listRecentVerificationAHashes(limit: Int = 12): List<String> {
        val out = ArrayList<String>()
        readableDatabase.rawQuery(
            "SELECT screenshot_ahash FROM life_ledger_entries WHERE entry_type = 'verify_10m' AND screenshot_ahash != '' ORDER BY created_at DESC LIMIT ?",
            arrayOf(limit.coerceIn(1, 30).toString()),
        ).use { c ->
            while (c.moveToNext()) out.add(c.getString(0))
        }
        return out
    }

    fun lastVerificationWallMs(): Long {
        readableDatabase.rawQuery(
            "SELECT MAX(created_at) FROM verification_units WHERE day = ?",
            arrayOf(todayKey()),
        ).use { c ->
            return if (c.moveToFirst()) c.getLong(0) else 0L
        }
    }

    fun addProactiveQuestion(questionText: String, source: String = "gemini"): String {
        val clean = questionText.trim().take(180)
        if (clean.length < 4) return ""
        val now = System.currentTimeMillis()
        val id = "pq_${now.toString(36)}_${(Math.random() * 9999).toInt()}"
        val cv = ContentValues().apply {
            put("id", id)
            put("question_text", clean)
            put("source", source.trim().take(32))
            put("answered_text", "")
            put("status", "open")
            put("created_at", now)
            put("answered_at", 0L)
        }
        writableDatabase.insertWithOnConflict("gemini_proactive_questions", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        return id
    }

    fun listOpenProactiveQuestions(limit: Int = 8): List<ProactiveQuestionRow> {
        val out = ArrayList<ProactiveQuestionRow>()
        readableDatabase.rawQuery(
            "SELECT id, question_text, source, answered_text, status, created_at, answered_at FROM gemini_proactive_questions WHERE status = 'open' ORDER BY created_at DESC LIMIT ?",
            arrayOf(limit.coerceIn(1, 30).toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    ProactiveQuestionRow(
                        id = c.getString(0),
                        questionText = c.getString(1),
                        source = c.getString(2),
                        answeredText = c.getString(3),
                        status = c.getString(4),
                        createdAt = c.getLong(5),
                        answeredAt = c.getLong(6),
                    ),
                )
            }
        }
        return out
    }

    fun answerProactiveQuestion(id: String, answer: String, questionPrompt: String) {
        val now = System.currentTimeMillis()
        val cleanAns = answer.trim().take(400)
        if (cleanAns.isEmpty()) return
        writableDatabase.execSQL(
            "UPDATE gemini_proactive_questions SET answered_text = ?, status = 'answered', answered_at = ? WHERE id = ?",
            arrayOf<Any>(cleanAns, now, id),
        )
        insertLifeLedgerEntry(
            entryType = LedgerEntryType.QUESTION_ANSWER,
            category = LedgerCategory.REVIEW,
            title = questionPrompt.take(70),
            doneSlot = cleanAns,
            nowWallMs = now,
        )
    }

    // ==================== V10 Editable Plan Slices & Wanshiming StarMap ====================

    fun listPlanSlices(day: String = todayKey()): List<PlanSliceRow> {
        val out = ArrayList<PlanSliceRow>()
        readableDatabase.rawQuery(
            "SELECT id, day, title, duration_min, work_profile_code, status, order_index, linked_star_node_id, created_at FROM plan_slices WHERE day = ? ORDER BY CASE WHEN status = 'open' THEN 0 ELSE 1 END, order_index ASC, created_at ASC",
            arrayOf(day),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    PlanSliceRow(
                        id = c.getString(0),
                        day = c.getString(1),
                        title = c.getString(2),
                        durationMin = c.getInt(3),
                        workProfileCode = c.getString(4),
                        status = c.getString(5),
                        orderIndex = c.getInt(6),
                        linkedStarNodeId = c.getString(7),
                        createdAt = c.getLong(8),
                    ),
                )
            }
        }
        return out
    }

    fun ensureDefaultTodaySlicesIfEmpty(day: String = todayKey()): List<PlanSliceRow> {
        val existing = listPlanSlices(day)
        if (existing.isNotEmpty()) return existing
        val c = activeCampaign()
        val urgent = listOpenRealTasks(2).firstOrNull()
        val now = System.currentTimeMillis()
        val seeds = buildList {
            add(
                PlanSliceRow(
                    id = "sl_seed_1_$day",
                    day = day,
                    title = c.tomorrowFirstStep.ifBlank { c.task3dTitle }.ifBlank { "核心专题推进 10m" }.take(38),
                    durationMin = 10,
                    workProfileCode = "drill_exam",
                    orderIndex = 0,
                    linkedStarNodeId = "star_data_analysis",
                    createdAt = now,
                ),
            )
            if (urgent != null) {
                add(
                    PlanSliceRow(
                        id = "sl_seed_2_$day",
                        day = day,
                        title = urgent.firstStep.ifBlank { urgent.title }.take(38),
                        durationMin = 10,
                        workProfileCode = "writing_research",
                        orderIndex = 1,
                        linkedStarNodeId = "star_mom_social",
                        createdAt = now + 1,
                    ),
                )
            }
            add(
                PlanSliceRow(
                    id = "sl_seed_3_$day",
                    day = day,
                    title = "整理 1 个错因或简历微修改",
                    durationMin = 10,
                    workProfileCode = "writing_research",
                    orderIndex = 2,
                    linkedStarNodeId = "star_resume_v1",
                    createdAt = now + 2,
                ),
            )
        }
        seeds.forEach { upsertPlanSlice(it) }
        return seeds
    }

    fun upsertPlanSlice(slice: PlanSliceRow) {
        val cv = ContentValues().apply {
            put("id", slice.id)
            put("day", slice.day)
            put("title", slice.title.trim().take(64))
            put("duration_min", slice.durationMin.coerceIn(5, 60))
            put("work_profile_code", slice.workProfileCode)
            put("status", slice.status)
            put("order_index", slice.orderIndex)
            put("linked_star_node_id", slice.linkedStarNodeId)
            put("created_at", slice.createdAt)
        }
        writableDatabase.insertWithOnConflict("plan_slices", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun markPlanSliceDone(id: String, done: Boolean = true) {
        writableDatabase.execSQL(
            "UPDATE plan_slices SET status = ? WHERE id = ?",
            arrayOf<Any>(if (done) "done" else "open", id),
        )
    }

    fun deletePlanSlice(id: String) {
        writableDatabase.delete("plan_slices", "id = ?", arrayOf(id))
    }

    fun listTodaySlices(day: String = todayKey()): List<PlanSliceRow> = listPlanSlices(day)

    fun replaceTodaySlices(slices: List<PlanSliceRow>, day: String = todayKey()) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("plan_slices", "day = ?", arrayOf(day))
            slices.forEachIndexed { idx, s ->
                upsertPlanSlice(s.copy(day = day, orderIndex = idx))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun listStarNodes(): List<StarNode> {
        val out = ArrayList<StarNode>()
        readableDatabase.rawQuery(
            "SELECT id, title, ring_layer, angle_deg, radius_ratio, status, verified_count, live_minutes, obsidian_path, parent_id FROM starmap_nodes ORDER BY ring_layer ASC, angle_deg ASC",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    StarNode(
                        id = c.getString(0),
                        title = c.getString(1),
                        ringLayer = c.getInt(2),
                        angleDeg = c.getFloat(3),
                        radiusRatio = c.getFloat(4),
                        status = StarNodeStatus.fromCode(c.getString(5)),
                        verifiedCount = c.getInt(6),
                        liveMinutes = c.getInt(7),
                        obsidianPath = c.getString(8),
                        parentId = c.getString(9),
                    ),
                )
            }
        }
        return out
    }

    fun upsertStarNode(node: StarNode) {
        val cv = ContentValues().apply {
            put("id", node.id)
            put("title", node.title.trim().take(40))
            put("ring_layer", node.ringLayer)
            put("angle_deg", node.angleDeg)
            put("radius_ratio", node.radiusRatio)
            put("status", node.status.code)
            put("verified_count", node.verifiedCount)
            put("live_minutes", node.liveMinutes)
            put("obsidian_path", node.obsidianPath)
            put("parent_id", node.parentId)
        }
        writableDatabase.insertWithOnConflict("starmap_nodes", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun incrementStarNodeOnVerification(nodeId: String = "", addLiveMin: Int = 0) {
        val targetId = nodeId.ifBlank {
            listStarNodes().firstOrNull { it.status == StarNodeStatus.IN_PROGRESS && it.ringLayer >= 1 }?.id ?: "star_polaris"
        }
        val nodes = listStarNodes()
        val cur = nodes.firstOrNull { it.id == targetId } ?: return
        val nextCount = cur.verifiedCount + 1
        val nextStatus = if (nextCount >= 3) StarNodeStatus.ENGRAVED else StarNodeStatus.IN_PROGRESS
        upsertStarNode(
            cur.copy(
                verifiedCount = nextCount,
                liveMinutes = cur.liveMinutes + addLiveMin.coerceAtLeast(0),
                status = nextStatus,
            ),
        )
    }

    // ==================== V23.0 Thinking Gym, FSRS Bloodstream & Avoidance Flex DAOs ====================

    fun countUnusedThinkingDrills(tier: ThinkingTier): Int {
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM thinking_drill_pool WHERE tier = ? AND used_count = 0",
            arrayOf(tier.code),
        ).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun countAllUnusedThinkingDrills(): Int {
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM thinking_drill_pool WHERE used_count = 0",
            null,
        ).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun insertThinkingDrills(drills: List<ThinkingDrillItem>) {
        if (drills.isEmpty()) return
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            for (d in drills) {
                val cv = ContentValues().apply {
                    put("id", d.id)
                    put("tier", d.tier.code)
                    put("dimension", d.dimension)
                    put("domain", d.domain)
                    put("short_material", d.shortMaterial)
                    put("step1_fact_prompt", d.step1FactPrompt)
                    put("step2_choices_json", AnchorJson.encode(d.step2Choices))
                    put("step2_correct_idx", d.step2CorrectIndex)
                    put("step3_whatif_prompt", d.step3WhatIfPrompt)
                    put("expected_anchors_json", AnchorJson.encode(d.expectedAnchors))
                    put("scaffold_hint", d.scaffoldStepAHint)
                    put("scaffold_choices_json", AnchorJson.encode(d.scaffoldStepBChoices))
                    put("scaffold_correct_idx", d.scaffoldStepBCorrectIndex)
                    put("default_ifthen", d.defaultIfThenRule)
                    put("standard_breakdown", d.standardBreakdown)
                    put("source_tag", d.sourceTag)
                    put("used_count", 0)
                    put("created_at_ms", now)
                }
                db.insertWithOnConflict("thinking_drill_pool", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun pickNextThinkingDrill(tier: ThinkingTier, excludeId: String = ""): ThinkingDrillItem =
        pickNextThinkingDrillExcluding(tier, if (excludeId.isBlank()) emptySet() else setOf(excludeId))

    fun pickNextThinkingDrillExcluding(tier: ThinkingTier, excludeIds: Set<String>): ThinkingDrillItem {
        val db = readableDatabase
        fun queryRow(sql: String, args: Array<String>): ThinkingDrillItem? {
            db.rawQuery(sql, args).use { c ->
                if (!c.moveToFirst()) return null
                val step2Choices = (runCatching { AnchorJson.parse(c.getString(6)) as? List<*> }.getOrNull() ?: emptyList<Any?>())
                    .mapNotNull { it as? String }
                val anchors = (runCatching { AnchorJson.parse(c.getString(9)) as? List<*> }.getOrNull() ?: emptyList<Any?>())
                    .mapNotNull { it as? String }
                val scChoices = (runCatching { AnchorJson.parse(c.getString(11)) as? List<*> }.getOrNull() ?: emptyList<Any?>())
                    .mapNotNull { it as? String }
                return ThinkingDrillItem(
                    id = c.getString(0),
                    tier = ThinkingTier.fromCode(c.getString(1)),
                    dimension = c.getString(2),
                    domain = c.getString(3),
                    shortMaterial = c.getString(4),
                    step1FactPrompt = c.getString(5),
                    step2Choices = step2Choices,
                    step2CorrectIndex = c.getInt(7),
                    step3WhatIfPrompt = c.getString(8),
                    expectedAnchors = anchors,
                    scaffoldStepAHint = c.getString(10),
                    scaffoldStepBChoices = scChoices,
                    scaffoldStepBCorrectIndex = c.getInt(12),
                    defaultIfThenRule = c.getString(13),
                    standardBreakdown = c.getString(14),
                    sourceTag = c.getString(15),
                )
            }
        }
        val cols = "id, tier, dimension, domain, short_material, step1_fact_prompt, step2_choices_json, step2_correct_idx, step3_whatif_prompt, expected_anchors_json, scaffold_hint, scaffold_choices_json, scaffold_correct_idx, default_ifthen, standard_breakdown, source_tag"
        val cleanEx = excludeIds.filter { it.isNotBlank() }.take(30)
        val picked = if (cleanEx.isNotEmpty()) {
            val ph = cleanEx.joinToString(",") { "?" }
            queryRow(
                "SELECT $cols FROM thinking_drill_pool WHERE tier = ? AND id NOT IN ($ph) ORDER BY used_count ASC, RANDOM() LIMIT 1",
                arrayOf(tier.code) + cleanEx.toTypedArray(),
            ) ?: queryRow(
                "SELECT $cols FROM thinking_drill_pool WHERE id NOT IN ($ph) ORDER BY used_count ASC, RANDOM() LIMIT 1",
                cleanEx.toTypedArray(),
            )
        } else {
            null
        }
        return picked ?: queryRow(
            "SELECT $cols FROM thinking_drill_pool WHERE tier = ? ORDER BY used_count ASC, RANDOM() LIMIT 1",
            arrayOf(tier.code),
        ) ?: queryRow(
            "SELECT $cols FROM thinking_drill_pool ORDER BY used_count ASC, RANDOM() LIMIT 1",
            emptyArray(),
        ) ?: ThinkingGymEngine.SEED_DRILLS.shuffled().firstOrNull { it.tier == tier }
            ?: ThinkingGymEngine.SEED_DRILLS.first()
    }

    fun touchThinkingDrillShown(id: String) {
        if (id.isBlank()) return
        runCatching {
            writableDatabase.execSQL(
                "UPDATE thinking_drill_pool SET used_count = used_count + 1 WHERE id = ?",
                arrayOf(id),
            )
        }
    }

    fun listThinkingDrillsForTier(tier: ThinkingTier, limit: Int = 8): List<ThinkingDrillItem> {
        val out = ArrayList<ThinkingDrillItem>()
        val cols = "id, tier, dimension, domain, short_material, step1_fact_prompt, step2_choices_json, step2_correct_idx, step3_whatif_prompt, expected_anchors_json, scaffold_hint, scaffold_choices_json, scaffold_correct_idx, default_ifthen, standard_breakdown, source_tag"
        readableDatabase.rawQuery(
            "SELECT $cols FROM thinking_drill_pool WHERE tier = ? ORDER BY used_count ASC, created_at_ms DESC LIMIT ?",
            arrayOf(tier.code, limit.coerceIn(1, 30).toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val step2Choices = (runCatching { AnchorJson.parse(c.getString(6)) as? List<*> }.getOrNull() ?: emptyList<Any?>())
                    .mapNotNull { it as? String }
                val anchors = (runCatching { AnchorJson.parse(c.getString(9)) as? List<*> }.getOrNull() ?: emptyList<Any?>())
                    .mapNotNull { it as? String }
                val scChoices = (runCatching { AnchorJson.parse(c.getString(11)) as? List<*> }.getOrNull() ?: emptyList<Any?>())
                    .mapNotNull { it as? String }
                out.add(
                    ThinkingDrillItem(
                        id = c.getString(0),
                        tier = ThinkingTier.fromCode(c.getString(1)),
                        dimension = c.getString(2),
                        domain = c.getString(3),
                        shortMaterial = c.getString(4),
                        step1FactPrompt = c.getString(5),
                        step2Choices = step2Choices,
                        step2CorrectIndex = c.getInt(7),
                        step3WhatIfPrompt = c.getString(8),
                        expectedAnchors = anchors,
                        scaffoldStepAHint = c.getString(10),
                        scaffoldStepBChoices = scChoices,
                        scaffoldStepBCorrectIndex = c.getInt(12),
                        defaultIfThenRule = c.getString(13),
                        standardBreakdown = c.getString(14),
                        sourceTag = c.getString(15),
                    ),
                )
            }
        }
        return out.ifEmpty { ThinkingGymEngine.SEED_DRILLS.filter { it.tier == tier } }
    }

    fun markThinkingDrillUsed(id: String) {
        if (id.isBlank()) return
        writableDatabase.execSQL("UPDATE thinking_drill_pool SET used_count = used_count + 1 WHERE id = ?", arrayOf(id))
    }

    fun upsertFsrsAsset(asset: FsrsCognitiveAsset) {
        storeFsrsAsset(asset, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // Lost HTTP responses can cause redelivery. Never overwrite learned stability or due time.
    fun importCaptureCards(cards: List<FsrsCognitiveAsset>): Set<String> {
        if (cards.isEmpty()) return emptySet()
        val db = writableDatabase
        db.beginTransaction()
        try {
            val stored = cards.mapNotNull { card ->
                storeFsrsAsset(card, SQLiteDatabase.CONFLICT_IGNORE)
                db.rawQuery("SELECT 1 FROM fsrs_cognitive_assets WHERE id = ?", arrayOf(card.id)).use {
                    if (it.moveToFirst()) card.id else null
                }
            }.toSet()
            db.setTransactionSuccessful()
            return stored
        } finally {
            db.endTransaction()
        }
    }

    /** Replay of a graph capture must not restart learning or issue a second credit. */
    fun insertGraphCardOnce(asset: FsrsCognitiveAsset): Boolean =
        storeFsrsAsset(asset, SQLiteDatabase.CONFLICT_IGNORE) != -1L

    private fun storeFsrsAsset(asset: FsrsCognitiveAsset, conflict: Int): Long {
        val cv = ContentValues().apply {
            put("id", asset.id)
            put("kind", asset.kind.code)
            put("topic", asset.topic.take(32))
            put("prompt_stem", asset.promptStem.take(220))
            put("variant_question", asset.variantQuestion.take(220))
            put("expected_answer", asset.expectedAnswer.take(80))
            put("ifthen_rule", asset.ifThenRule.take(160))
            put("stability_hours", asset.stabilityHours)
            put("difficulty", asset.difficulty)
            put("reps", asset.reps)
            put("lapses", asset.lapses)
            put("next_due_wall_ms", asset.nextDueWallMs)
            put("created_at_ms", asset.createdAtWallMs)
        }
        return writableDatabase.insertWithOnConflict("fsrs_cognitive_assets", null, cv, conflict)
    }

    // Ordinary cards remain browsable in advance. Keep unseen transfer prompts out of
    // the studio, review action and audio fallback until their own review time.
    fun listAllFsrsAssets(limit: Int = 60): List<FsrsCognitiveAsset> {
        val out = ArrayList<FsrsCognitiveAsset>()
        readableDatabase.rawQuery(
            "SELECT id, kind, topic, prompt_stem, variant_question, expected_answer, ifthen_rule, stability_hours, difficulty, reps, lapses, next_due_wall_ms, created_at_ms FROM fsrs_cognitive_assets WHERE id NOT GLOB 'transfer_*' OR next_due_wall_ms <= ? ORDER BY next_due_wall_ms ASC LIMIT ?",
            arrayOf(System.currentTimeMillis().toString(), limit.coerceIn(1, 200).toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    FsrsCognitiveAsset(
                        id = c.getString(0),
                        kind = MemoryAssetKind.fromCode(c.getString(1)),
                        topic = c.getString(2),
                        promptStem = c.getString(3),
                        variantQuestion = c.getString(4),
                        expectedAnswer = c.getString(5),
                        ifThenRule = c.getString(6),
                        stabilityHours = c.getDouble(7),
                        difficulty = c.getDouble(8),
                        reps = c.getInt(9),
                        lapses = c.getInt(10),
                        nextDueWallMs = c.getLong(11),
                        createdAtWallMs = c.getLong(12),
                    ),
                )
            }
        }
        return out
    }

    fun listDueFsrsAssets(nowMs: Long = System.currentTimeMillis(), limit: Int = 10): List<FsrsCognitiveAsset> {
        val out = ArrayList<FsrsCognitiveAsset>()
        readableDatabase.rawQuery(
            "SELECT id, kind, topic, prompt_stem, variant_question, expected_answer, ifthen_rule, stability_hours, difficulty, reps, lapses, next_due_wall_ms, created_at_ms FROM fsrs_cognitive_assets WHERE next_due_wall_ms <= ? ORDER BY next_due_wall_ms ASC LIMIT ?",
            arrayOf(nowMs.toString(), limit.coerceIn(1, 50).toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    FsrsCognitiveAsset(
                        id = c.getString(0),
                        kind = MemoryAssetKind.fromCode(c.getString(1)),
                        topic = c.getString(2),
                        promptStem = c.getString(3),
                        variantQuestion = c.getString(4),
                        expectedAnswer = c.getString(5),
                        ifThenRule = c.getString(6),
                        stabilityHours = c.getDouble(7),
                        difficulty = c.getDouble(8),
                        reps = c.getInt(9),
                        lapses = c.getInt(10),
                        nextDueWallMs = c.getLong(11),
                        createdAtWallMs = c.getLong(12),
                    ),
                )
            }
        }
        return out
    }

    fun countFsrsAssetsSummary(): Triple<Int, Int, Int> {
        val now = System.currentTimeMillis()
        var total = 0
        var due = 0
        var ifThenCount = 0
        readableDatabase.rawQuery("SELECT COUNT(*), SUM(CASE WHEN next_due_wall_ms <= ? THEN 1 ELSE 0 END), SUM(CASE WHEN length(ifthen_rule) > 4 THEN 1 ELSE 0 END) FROM fsrs_cognitive_assets", arrayOf(now.toString())).use { c ->
            if (c.moveToFirst()) {
                total = c.getInt(0)
                due = c.getInt(1)
                ifThenCount = c.getInt(2)
            }
        }
        return Triple(total, due, ifThenCount)
    }

    fun logThinkingSession(
        dayKey: String,
        mode: String,
        tier: String,
        elapsedSec: Int,
        timingVerdict: String,
        scaffoldUsed: Boolean,
        independentPass: Boolean,
    ) {
        val now = System.currentTimeMillis()
        val cv = ContentValues().apply {
            put("id", "ts_${now}_${(Math.random() * 9999).toInt()}")
            put("day_key", dayKey)
            put("mode", mode)
            put("tier", tier)
            put("elapsed_sec", elapsedSec.coerceAtLeast(0))
            put("timing_verdict", timingVerdict)
            put("scaffold_used", if (scaffoldUsed) 1 else 0)
            put("independent_pass", if (independentPass) 1 else 0)
            put("created_at_ms", now)
        }
        writableDatabase.insert("thinking_session_log", null, cv)
    }

    fun getThinkingStatsSummary(daysBack: Int = 7): Pair<Int, Int> {
        val cutoff = System.currentTimeMillis() - daysBack.coerceIn(1, 30) * 86_400_000L
        readableDatabase.rawQuery(
            "SELECT COUNT(*), SUM(CASE WHEN independent_pass = 1 THEN 1 ELSE 0 END) FROM thinking_session_log WHERE created_at_ms >= ?",
            arrayOf(cutoff.toString()),
        ).use { c ->
            if (c.moveToFirst()) {
                return c.getInt(0) to c.getInt(1)
            }
        }
        return 0 to 0
    }

    fun listThinkingGymDoneDays(days: Int = 90): Set<String> {
        val out = LinkedHashSet<String>()
        val cutoff = System.currentTimeMillis() - days.coerceIn(7, 180) * 86_400_000L
        readableDatabase.rawQuery(
            "SELECT DISTINCT day_key FROM thinking_session_log WHERE created_at_ms >= ? AND (independent_pass = 1 OR scaffold_used = 1)",
            arrayOf(cutoff.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val dk = c.getString(0).orEmpty().trim()
                if (dk.isNotEmpty()) out.add(dk)
            }
        }
        return out
    }

    fun logAvoidanceFlex(dayKey: String, trackOrTitle: String, opKind: String, targetCode: String = "") {
        val now = System.currentTimeMillis()
        val cv = ContentValues().apply {
            put("id", "af_${now}_${(Math.random() * 9999).toInt()}")
            put("day_key", dayKey)
            put("track_or_title", trackOrTitle.trim().take(60))
            put("op_kind", opKind)
            put("target_code", targetCode)
            put("created_at_ms", now)
        }
        writableDatabase.insert("avoidance_flex_log", null, cv)
    }

    fun countConsecutiveDaysAvoided(trackOrTitle: String, todayKeyStr: String = todayKey()): Int {
        val clean = trackOrTitle.trim()
        if (clean.isEmpty()) return 0
        val days = LinkedHashSet<String>()
        readableDatabase.rawQuery(
            "SELECT DISTINCT day_key FROM avoidance_flex_log WHERE track_or_title = ? ORDER BY day_key DESC LIMIT 7",
            arrayOf(clean),
        ).use { c ->
            while (c.moveToNext()) {
                c.getString(0)?.takeIf { it.isNotBlank() }?.let { days.add(it) }
            }
        }
        if (days.isEmpty()) return 0
        var streak = 0
        var d = runCatching { java.time.LocalDate.parse(todayKeyStr) }.getOrNull() ?: return days.size
        for (i in 0 until 7) {
            if (d.toString() in days) {
                streak++
                d = d.minusDays(1)
            } else if (i == 0) {
                // check starting yesterday
                d = d.minusDays(1)
                continue
            } else {
                break
            }
        }
        return streak
    }

    fun listFloorKeptDays(days: Int = 90): Set<String> {
        val verifiedMap = countVerifiedSlotsByDay(days)
        val gymDays = listThinkingGymDoneDays(days)
        return gymDays.filter { (verifiedMap[it] ?: 0) >= 1 }.toSet()
    }

    fun countConsecutiveZeroFloorDays(todayKeyStr: String = todayKey()): Int {
        val floorDays = listFloorKeptDays(14)
        val verifiedMap = countVerifiedSlotsByDay(14)
        if (verifiedMap.isEmpty() && floorDays.isEmpty()) return 0
        val today = runCatching { java.time.LocalDate.parse(todayKeyStr) }.getOrNull() ?: return 0
        var zeros = 0
        for (offset in 1..7) {
            val dk = today.minusDays(offset.toLong()).toString()
            if (dk in floorDays) break
            zeros++
        }
        return zeros
    }

    // ==================== V26.12.0 Evolution Tables CRUD ====================

    fun upsertScheduleBlock(row: ScheduleBlockRow) {
        val cv = ContentValues().apply {
            put("id", row.id)
            put("day_key", row.dayKey)
            put("start_min", row.startMin)
            put("end_min", row.endMin)
            put("title", row.title)
            put("project_tag", row.projectTag)
            put("target_pkg", row.targetPkg)
            put("expected_min", row.expectedMin)
            put("expected_outcome", row.expectedOutcome)
            put("assumed_risk", row.assumedRisk)
            put("acceptance_criteria", row.acceptanceCriteria)
            put("status", row.status.code)
            put("actual_min", row.actualMin)
            put("actual_outcome", row.actualOutcome)
            put("miss_reason", row.missReason)
            put("source_queue_id", row.sourceQueueId)
            put("updated_ms", if (row.updatedMs > 0L) row.updatedMs else System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("schedule_blocks", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun listScheduleBlocksForDay(dayKey: String): List<ScheduleBlockRow> {
        val out = ArrayList<ScheduleBlockRow>()
        readableDatabase.rawQuery(
            "SELECT id, day_key, start_min, end_min, title, project_tag, target_pkg, expected_min, expected_outcome, assumed_risk, acceptance_criteria, status, actual_min, actual_outcome, miss_reason, source_queue_id, updated_ms FROM schedule_blocks WHERE day_key = ? ORDER BY start_min ASC",
            arrayOf(dayKey),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(readScheduleBlockRow(c))
            }
        }
        return out
    }

    fun listRecentScheduleBlocks(daysBack: Int = 7, nowMs: Long = System.currentTimeMillis()): List<ScheduleBlockRow> {
        val cutoff = todayKey(nowMs - daysBack.coerceIn(1, 60) * 86_400_000L)
        val out = ArrayList<ScheduleBlockRow>()
        readableDatabase.rawQuery(
            "SELECT id, day_key, start_min, end_min, title, project_tag, target_pkg, expected_min, expected_outcome, assumed_risk, acceptance_criteria, status, actual_min, actual_outcome, miss_reason, source_queue_id, updated_ms FROM schedule_blocks WHERE day_key >= ? ORDER BY day_key DESC, start_min ASC",
            arrayOf(cutoff),
        ).use { c ->
            while (c.moveToNext()) out.add(readScheduleBlockRow(c))
        }
        return out
    }

    private fun readScheduleBlockRow(c: android.database.Cursor): ScheduleBlockRow = ScheduleBlockRow(
        id = c.getString(0),
        dayKey = c.getString(1),
        startMin = c.getInt(2),
        endMin = c.getInt(3),
        title = c.getString(4),
        projectTag = c.getString(5),
        targetPkg = c.getString(6),
        expectedMin = c.getInt(7),
        expectedOutcome = c.getString(8),
        assumedRisk = c.getString(9),
        acceptanceCriteria = c.getString(10),
        status = ScheduleBlockStatus.fromCode(c.getString(11)),
        actualMin = c.getInt(12),
        actualOutcome = c.getString(13),
        missReason = c.getString(14),
        sourceQueueId = c.getString(15),
        updatedMs = c.getLong(16),
    )

    fun upsertInputQueueItem(row: InputQueueRow) {
        val cv = ContentValues().apply {
            put("id", row.id)
            put("source_type", row.sourceType)
            put("raw_content", row.rawContent)
            put("extracted_json", row.extractedJson)
            put("target_day_key", row.targetDayKey)
            put("status", row.status)
            put("created_ms", if (row.createdMs > 0L) row.createdMs else System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("input_queue", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun listInputQueue(statusFilter: String = "", limit: Int = 40): List<InputQueueRow> {
        val out = ArrayList<InputQueueRow>()
        val sql = if (statusFilter.isNotBlank()) {
            "SELECT id, source_type, raw_content, extracted_json, target_day_key, status, created_ms FROM input_queue WHERE status = ? ORDER BY created_ms DESC LIMIT ?"
        } else {
            "SELECT id, source_type, raw_content, extracted_json, target_day_key, status, created_ms FROM input_queue ORDER BY created_ms DESC LIMIT ?"
        }
        val args = if (statusFilter.isNotBlank()) arrayOf(statusFilter, limit.coerceIn(1, 100).toString())
        else arrayOf(limit.coerceIn(1, 100).toString())
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                out.add(
                    InputQueueRow(
                        id = c.getString(0),
                        sourceType = c.getString(1),
                        rawContent = c.getString(2),
                        extractedJson = c.getString(3),
                        targetDayKey = c.getString(4),
                        status = c.getString(5),
                        createdMs = c.getLong(6),
                    ),
                )
            }
        }
        return out
    }

    fun upsertEchoItem(item: EchoQueueItem) {
        val cv = ContentValues().apply {
            put("id", item.id)
            put("origin_type", item.originType)
            put("topic_tags", item.topicTags)
            put("correction_rule", item.correctionRule)
            put("follow_up_question", item.followUpQuestion)
            put("priority", item.priority)
            put("digest_count", item.digestCount)
            put("status", item.status)
            put("created_ms", if (item.createdMs > 0L) item.createdMs else System.currentTimeMillis())
            put("last_injected_ms", item.lastInjectedMs)
        }
        writableDatabase.insertWithOnConflict("echo_queue", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun listOpenEchoItems(limit: Int = 20): List<EchoQueueItem> {
        val out = ArrayList<EchoQueueItem>()
        readableDatabase.rawQuery(
            "SELECT id, origin_type, topic_tags, correction_rule, follow_up_question, priority, digest_count, status, created_ms, last_injected_ms FROM echo_queue WHERE status != 'digested' ORDER BY priority DESC, created_ms DESC LIMIT ?",
            arrayOf(limit.coerceIn(1, 60).toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    EchoQueueItem(
                        id = c.getString(0),
                        originType = c.getString(1),
                        topicTags = c.getString(2),
                        correctionRule = c.getString(3),
                        followUpQuestion = c.getString(4),
                        priority = c.getInt(5),
                        digestCount = c.getInt(6),
                        status = c.getString(7),
                        createdMs = c.getLong(8),
                        lastInjectedMs = c.getLong(9),
                    ),
                )
            }
        }
        return out
    }

    fun markEchoDigested(id: String) {
        writableDatabase.execSQL(
            "UPDATE echo_queue SET status = 'digested', digest_count = digest_count + 1 WHERE id = ?",
            arrayOf(id),
        )
    }

    fun insertPredictionTuningLog(row: PredictionTuningRow) {
        val cv = ContentValues().apply {
            put("id", row.id)
            put("day_key", row.dayKey)
            put("domain", row.domain)
            put("prediction_json", row.predictionJson)
            put("actual_json", row.actualJson)
            put("delta_summary", row.deltaSummary)
            put("patch_json", row.patchJson)
            put("config_ver_before", row.configVerBefore)
            put("config_ver_after", row.configVerAfter)
            put("applied", if (row.applied) 1 else 0)
            put("change_reason", row.changeReason)
            put("created_ms", if (row.createdMs > 0L) row.createdMs else System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("prediction_tuning_log", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun listRecentPredictionTuningLogs(limit: Int = 20): List<PredictionTuningRow> {
        val out = ArrayList<PredictionTuningRow>()
        readableDatabase.rawQuery(
            "SELECT id, day_key, domain, prediction_json, actual_json, delta_summary, patch_json, config_ver_before, config_ver_after, applied, change_reason, created_ms FROM prediction_tuning_log ORDER BY created_ms DESC LIMIT ?",
            arrayOf(limit.coerceIn(1, 50).toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    PredictionTuningRow(
                        id = c.getString(0),
                        dayKey = c.getString(1),
                        domain = c.getString(2),
                        predictionJson = c.getString(3),
                        actualJson = c.getString(4),
                        deltaSummary = c.getString(5),
                        patchJson = c.getString(6),
                        configVerBefore = c.getInt(7),
                        configVerAfter = c.getInt(8),
                        applied = c.getInt(9) != 0,
                        changeReason = c.getString(10),
                        createdMs = c.getLong(11),
                    ),
                )
            }
        }
        return out
    }

    fun upsertObsidianIndexRow(row: ObsidianIndexRow) {
        val cv = ContentValues().apply {
            put("doc_uri", row.docUri)
            put("rel_path", row.relPath)
            put("title", row.title)
            put("tags_csv", row.tagsCsv)
            put("project_tag", row.projectTag)
            put("keywords_text", row.keywordsText)
            put("summary_snippet", row.summarySnippet)
            put("updated_ms", if (row.updatedMs > 0L) row.updatedMs else System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("obsidian_local_index", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun listObsidianIndexRows(limit: Int = 200): List<ObsidianIndexRow> {
        val out = ArrayList<ObsidianIndexRow>()
        readableDatabase.rawQuery(
            "SELECT doc_uri, rel_path, title, tags_csv, project_tag, keywords_text, summary_snippet, updated_ms FROM obsidian_local_index ORDER BY updated_ms DESC LIMIT ?",
            arrayOf(limit.coerceIn(1, 500).toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    ObsidianIndexRow(
                        docUri = c.getString(0),
                        relPath = c.getString(1),
                        title = c.getString(2),
                        tagsCsv = c.getString(3),
                        projectTag = c.getString(4),
                        keywordsText = c.getString(5),
                        summarySnippet = c.getString(6),
                        updatedMs = c.getLong(7),
                    ),
                )
            }
        }
        return out
    }

    fun insertDiagnosticIncident(row: DiagnosticIncidentRow) {
        val cv = ContentValues().apply {
            put("id", row.id)
            put("category", row.category)
            put("source", row.source)
            put("detail_json", row.detailJson)
            put("app_version", row.appVersion)
            put("created_ms", if (row.createdMs > 0L) row.createdMs else System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("diagnostic_incidents", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun listRecentDiagnosticIncidents(limit: Int = 60): List<DiagnosticIncidentRow> {
        val out = ArrayList<DiagnosticIncidentRow>()
        readableDatabase.rawQuery(
            "SELECT id, category, source, detail_json, app_version, created_ms FROM diagnostic_incidents ORDER BY created_ms DESC LIMIT ?",
            arrayOf(limit.coerceIn(1, 200).toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    DiagnosticIncidentRow(
                        id = c.getString(0),
                        category = c.getString(1),
                        source = c.getString(2),
                        detailJson = c.getString(3),
                        appVersion = c.getString(4),
                        createdMs = c.getLong(5),
                    ),
                )
            }
        }
        return out
    }

    companion object {
        private const val DB_NAME = "yumao_v7.db"
        private const val DB_VERSION = 13

        @Volatile private var instance: YumaoDb? = null

        private val persistExec: java.util.concurrent.ExecutorService by lazy {
            java.util.concurrent.Executors.newSingleThreadExecutor { r ->
                Thread(r, "YumaoDbPersist").apply { isDaemon = false }
            }
        }

        fun persistAsync(task: () -> Unit) {
            runCatching {
                persistExec.execute { runCatching(task) }
            }
        }

        @Volatile
        private var v2610Synced = false

        fun get(context: Context): YumaoDb {
            val db = instance ?: synchronized(this) {
                instance ?: YumaoDb(context.applicationContext ?: context).also { instance = it }
            }
            if (!v2610Synced) {
                v2610Synced = true
                persistAsync {
                    runCatching {
                        if (db.quizBankCount() < 500) {
                            db.seedV26OfflineAssetsIfNeeded(db.writableDatabase, System.currentTimeMillis())
                        }
                    }
                }
            }
            return db
        }

        fun todayKey(wallMs: Long = System.currentTimeMillis()): String =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("Asia/Shanghai")
            }.format(Date(wallMs))
    }
}
