package io.github.ccch1mneyyy.dsh_app.fish.anchor.data

import android.content.Context
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WalletBatch
import android.content.SharedPreferences
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppTierGuardEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BreakBankPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CoachWidgetCard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CoachWidgetEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CompanionMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DailyKpiAndVaultEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DailyKpiSnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DefensiveLockPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EyeThemeMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiBridgeParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MicroPingCheckinEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QueuedAiPush
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SchedulePolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WorkProfile

/**
 * Lightweight single-source SharedPreferences for V7 runtime clocks, API settings, and app lists.
 */
object YumaoPrefs {
    private const val PREF_NAME = "yumao_v7_prefs"

    private fun prefs(context: Context): SharedPreferences =
        (context.applicationContext ?: context).getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun shizukuFreezeEnabled(context: Context): Boolean =
        prefs(context).getBoolean("shizuku_freeze_enabled", false)

    fun setShizukuFreezeEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("shizuku_freeze_enabled", enabled).apply()
    }

    fun nightReminderEnabled(context: Context): Boolean =
        prefs(context).getBoolean("night_reminder_enabled", true)

    fun setNightReminderEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("night_reminder_enabled", enabled).apply()
    }

    fun blacklistPackages(context: Context): List<String> {
        val raw = prefs(context).getString("blacklist_pkgs", null)
            ?: return ProtectedAppPolicy.DEFAULT_L4_BLACKLIST
        val parsed = (runCatching { AnchorJson.parse(raw) as? List<*> }.getOrNull() ?: emptyList<Any?>())
            .mapNotNull { it as? String }
        return ProtectedAppPolicy.sanitizeFreezeTargets(parsed, context.packageName, extraSafePackages(context))
    }

    fun setBlacklistPackages(context: Context, pkgs: List<String>) {
        val clean = ProtectedAppPolicy.sanitizeFreezeTargets(pkgs, context.packageName, extraSafePackages(context))
        prefs(context).edit().putString("blacklist_pkgs", AnchorJson.encode(clean)).apply()
    }

    fun extraSafePackages(context: Context): List<String> {
        val raw = prefs(context).getString("extra_safe_pkgs", null) ?: return emptyList()
        val parsed = (runCatching { AnchorJson.parse(raw) as? List<*> }.getOrNull() ?: emptyList<Any?>())
            .mapNotNull { it as? String }
        return ProtectedAppPolicy.sanitizePackageList(parsed, 128)
    }

    fun setExtraSafePackages(context: Context, pkgs: List<String>) {
        val clean = ProtectedAppPolicy.sanitizePackageList(pkgs, 128)
        prefs(context).edit().putString("extra_safe_pkgs", AnchorJson.encode(clean)).apply()
    }

    fun studyToolPackages(context: Context): List<String> {
        val raw = prefs(context).getString("study_tool_pkgs", null)
            ?: return AppTierGuardEngine.DEFAULT_STUDY_WORK_PACKAGES
        val parsed = (runCatching { AnchorJson.parse(raw) as? List<*> }.getOrNull() ?: emptyList<Any?>())
            .mapNotNull { it as? String }
        return ProtectedAppPolicy.sanitizePackageList(parsed, 128)
    }

    fun setStudyToolPackages(context: Context, pkgs: List<String>) {
        val clean = ProtectedAppPolicy.sanitizePackageList(pkgs, 128)
        prefs(context).edit().putString("study_tool_pkgs", AnchorJson.encode(clean)).apply()
    }

    // Wall-clock persisted temporary break window (alarm clock refreeze guard)
    fun tempUnfreezeUntilWallMs(context: Context): Long =
        prefs(context).getLong("temp_unfreeze_until_wall_ms", 0L)

    fun setTempUnfreezeUntilWallMs(context: Context, untilWallMs: Long) {
        prefs(context).edit().putLong("temp_unfreeze_until_wall_ms", untilWallMs).apply()
    }

    // Wall-clock persisted micro-block timer (strictly idempotent across Activity switches / kills)
    fun microBlockEndWallMs(context: Context): Long =
        prefs(context).getLong("micro_block_end_wall_ms", 0L)

    fun microBlockLabel(context: Context): String =
        prefs(context).getString("micro_block_label", "").orEmpty()

    fun microBlockDurationMin(context: Context): Int =
        prefs(context).getInt("micro_block_duration_min", 20)

    fun setMicroBlockState(context: Context, endWallMs: Long, label: String, durationMin: Int) {
        prefs(context).edit()
            .putLong("micro_block_end_wall_ms", endWallMs)
            .putString("micro_block_label", label)
            .putInt("micro_block_duration_min", durationMin)
            .apply()
    }

    fun clearMicroBlockState(context: Context) {
        prefs(context).edit()
            .putLong("micro_block_end_wall_ms", 0L)
            .putString("micro_block_label", "")
            .apply()
    }

    // Clipboard anti-duplicate probe hash
    fun lastHandledClipHash(context: Context): String =
        prefs(context).getString("last_handled_clip_hash", "").orEmpty()

    fun setLastHandledClipHash(context: Context, hash: String) {
        prefs(context).edit().putString("last_handled_clip_hash", hash).apply()
    }

    // Randomized forced proactive popup wall-clock target & pause counter
    fun nextProactivePopupWallMs(context: Context): Long =
        prefs(context).getLong("next_proactive_popup_wall_ms", 0L)

    fun setNextProactivePopupWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("next_proactive_popup_wall_ms", wallMs).apply()
    }

    fun pendingProactivePopupWallMs(context: Context): Long =
        prefs(context).getLong("pending_proactive_popup_wall_ms", 0L)

    fun setPendingProactivePopupWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("pending_proactive_popup_wall_ms", wallMs).apply()
    }

    fun guardianEnabled(context: Context): Boolean =
        prefs(context).getBoolean("guardian_enabled", true)

    fun setGuardianEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("guardian_enabled", enabled).apply()
    }

    fun lastGreyLeakPopupWallMs(context: Context): Long =
        prefs(context).getLong("last_grey_leak_popup_wall_ms", 0L)

    fun setLastGreyLeakPopupWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("last_grey_leak_popup_wall_ms", wallMs).apply()
    }

    fun lastScreenOffWallMs(context: Context): Long =
        prefs(context).getLong("last_screen_off_wall_ms", 0L)

    fun setLastScreenOffWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("last_screen_off_wall_ms", wallMs).apply()
    }

    // V26 Single-wallet authoritative cap from PC ledger (while local offline earn keeps BreakBankPolicy.MAX_BANK_CAP_MIN = 120)
    private const val UNIFIED_BANK_MAX_MIN = 360

    // Break-time bank (earned via micro-blocks / 45m sessions / thinking popups; allows debt down to -10m under back-pressure)
    fun breakBankBalanceMin(context: Context): Int =
        prefs(context).getInt("break_bank_balance_min", 0).coerceIn(-10, UNIFIED_BANK_MAX_MIN)

    @Synchronized
    fun setBreakBankBalanceMin(context: Context, mins: Int) {
        saveWalletChange(context, breakBankBalanceMin(context), mins.coerceIn(0, UNIFIED_BANK_MAX_MIN))
    }

    fun pendingBreakBankDeltaMin(context: Context): Int =
        prefs(context).getInt("pending_break_bank_delta_min", 0)

    fun breakBankDeltaSeq(context: Context): Int =
        prefs(context).getInt("break_bank_delta_seq", 0)

    fun unifiedBankSyncedWallMs(context: Context): Long =
        prefs(context).getLong("unified_bank_synced_wall_ms", 0L)

    private fun saveWalletChange(context: Context, before: Int, after: Int) {
        if (after == before) return
        val p = prefs(context)
        p.edit()
            .putInt("break_bank_balance_min", after)
            .putInt("pending_break_bank_delta_min", pendingBreakBankDeltaMin(context) + after - before)
            .putInt("break_bank_delta_seq", breakBankDeltaSeq(context) + 1)
            .apply()
    }

    @Synchronized
    fun freezeWalletBatch(context: Context): WalletBatch {
        val p = prefs(context)
        if (p.contains("wallet_inflight_seq")) {
            return WalletBatch(p.getInt("wallet_inflight_seq", 0), p.getInt("wallet_inflight_amount", 0))
        }
        val batch = WalletBatch.freeze(breakBankDeltaSeq(context), pendingBreakBankDeltaMin(context))
        // Runs on the bridge worker. Persist before sending, even when a response gets lost.
        check(p.edit().putInt("wallet_inflight_seq", batch.seq)
            .putInt("wallet_inflight_amount", batch.minutes).commit())
        return batch
    }

    @Synchronized
    fun applyUnifiedBreakBankFromPc(
        context: Context,
        bank: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UnifiedBreakBankState,
        ackedSeq: Int,
        nowWallMs: Long = System.currentTimeMillis(),
    ): Int {
        val p = prefs(context)
        val seq = p.getInt("wallet_inflight_seq", -1)
        if (seq < 0 || ackedSeq != seq) return breakBankBalanceMin(context)
        val batch = WalletBatch(seq, p.getInt("wallet_inflight_amount", 0))
        val remainder = batch.remainder(pendingBreakBankDeltaMin(context), ackedSeq)
        val effectiveBal = (bank.balanceMin + remainder).coerceIn(-10, UNIFIED_BANK_MAX_MIN)
        val edit = p.edit().remove("wallet_inflight_seq").remove("wallet_inflight_amount")
            .putInt("pending_break_bank_delta_min", remainder)
            .putInt("break_bank_balance_min", effectiveBal)
            .putLong("unified_bank_synced_wall_ms", nowWallMs)
            .putInt("unified_bank_earned_today_min", bank.earnedMin)
            .putInt("unified_bank_spent_today_min", bank.spentMin)
        if (remainder != 0 && seq == breakBankDeltaSeq(context)) edit.putInt("break_bank_delta_seq", seq + 1)
        edit.apply()
        return effectiveBal
    }

    @Synchronized
    fun consumeStudyChallenge(context: Context, code: String, focus: String, now: Long): Boolean {
        val ch = activeChallengeState(context) ?: return false
        if (activeFocusSliceId(context) != focus ||
            !io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StudySettlement.matches(code, ch, focus)) return false
        val check = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeTaintEngine
            .validateAndBurnCode(ch, code, burnedChallengeCodes(context), now)
        if (!check.valid || !check.bonusEligible) return false
        markChallengeCodeBurned(context, code)
        setActiveChallengeState(context, null)
        return true
    }

    @Synchronized
    fun creditStudy(context: Context, requested: Int, now: Long): Pair<Int, Int> {
        val before = breakBankBalanceMin(context)
        val p = prefs(context)
        val last = p.getLong("study_credit_wall", 0L)
        val clock = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = now }
        val allowed = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StudySettlement.award(
            requested,
            clock.get(java.util.Calendar.HOUR_OF_DAY),
            clock.get(java.util.Calendar.MINUTE),
            nightCurfewPolicy(context),
            dayOfWeek = clock.get(java.util.Calendar.DAY_OF_WEEK),
        )
        if (allowed <= 0 || (last > 0 && now - last < 540000L)) return before to 0
        val after = addBreakBankMinutes(context, allowed)
        if (after > before) p.edit().putLong("study_credit_wall", now).apply()
        return after to (after - before).coerceAtLeast(0)
    }

    fun setSyncedRestDayState(
        context: Context,
        state: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RestDaySyncState,
        dayKey: String = YumaoDb.todayKey(),
        nowWallMs: Long = System.currentTimeMillis(),
    ) {
        prefs(context).edit()
            .putString("synced_rest_day_key", dayKey)
            .putBoolean("synced_rest_day_active", state.isRestDayToday)
            .putBoolean("synced_rest_day_paused", state.restDayPausedToday)
            .putLong("synced_rest_day_sync_ms", nowWallMs)
            .apply()
    }

    fun isSyncedRestDayActiveToday(
        context: Context,
        nowWallMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val dayMode = RuntimePolicyStore.currentDayMode(context, nowWallMs)
        if (dayMode.overrideActive) return dayMode.isWeekend
        val p = prefs(context)
        val dayKey = YumaoDb.todayKey(nowWallMs)
        if (p.getString("synced_rest_day_key", "").orEmpty() == dayKey) {
            return p.getBoolean("synced_rest_day_active", false) || dayMode.isWeekend
        }
        return false
    }

    fun isSyncedRestDayPausedToday(
        context: Context,
        nowWallMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val p = prefs(context)
        val dayKey = YumaoDb.todayKey(nowWallMs)
        return p.getString("synced_rest_day_key", "").orEmpty() == dayKey &&
            p.getBoolean("synced_rest_day_paused", false)
    }

    @Synchronized
    fun addBreakBankMinutes(context: Context, deltaMin: Int): Int {
        val cur = breakBankBalanceMin(context)
        val next = if (deltaMin >= 0) {
            if (cur < 0) (cur + deltaMin).coerceAtMost(BreakBankPolicy.MAX_BANK_CAP_MIN)
            else if (cur >= BreakBankPolicy.MAX_BANK_CAP_MIN) (cur + deltaMin).coerceAtMost(UNIFIED_BANK_MAX_MIN)
            else BreakBankPolicy.earnMinutes(cur, deltaMin)
        } else {
            if (cur <= 0) cur else BreakBankPolicy.deductMinutes(cur, -deltaMin)
        }
        saveWalletChange(context, cur, next)
        return next
    }

    @Synchronized
    fun applyBackpressureDebtMinutes(context: Context, deltaMin: Int): Int {
        val cur = breakBankBalanceMin(context)
        val next = (cur + deltaMin).coerceIn(-10, UNIFIED_BANK_MAX_MIN)
        saveWalletChange(context, cur, next)
        return next
    }

    // Single-app declared break tracking (to prevent silent multi-app hopping)
    fun activeBreakPkg(context: Context): String =
        prefs(context).getString("active_break_pkg", "").orEmpty()

    fun activeBreakLabel(context: Context): String =
        prefs(context).getString("active_break_label", "").orEmpty()

    fun activeBreakPurpose(context: Context): String =
        prefs(context).getString("active_break_purpose", "").orEmpty()

    fun activeBreakStartWallMs(context: Context): Long =
        prefs(context).getLong("active_break_start_wall_ms", 0L)

    fun activeBreakPenaltyApplied(context: Context): Boolean =
        prefs(context).getBoolean("active_break_penalty_applied", false)

    fun setActiveBreakDeclaration(
        context: Context,
        pkg: String,
        label: String,
        purpose: String,
        startWallMs: Long,
    ) {
        prefs(context).edit()
            .putString("active_break_pkg", pkg.trim())
            .putString("active_break_label", label.trim())
            .putString("active_break_purpose", purpose.trim())
            .putLong("active_break_start_wall_ms", startWallMs)
            .putBoolean("active_break_penalty_applied", false)
            .apply()
    }

    fun markActiveBreakPenaltyApplied(context: Context) {
        prefs(context).edit().putBoolean("active_break_penalty_applied", true).apply()
    }

    fun clearActiveBreakDeclaration(context: Context) {
        prefs(context).edit()
            .putString("active_break_pkg", "")
            .putString("active_break_label", "")
            .putString("active_break_purpose", "")
            .putLong("active_break_start_wall_ms", 0L)
            .putBoolean("active_break_penalty_applied", false)
            .apply()
    }

    // Structured 45m session with 10m short-term checkpoint state
    fun sessionCheckpointIntervalMin(context: Context): Int =
        prefs(context).getInt("session_checkpoint_interval_min", 0)

    fun sessionNextCheckpointWallMs(context: Context): Long =
        prefs(context).getLong("session_next_checkpoint_wall_ms", 0L)

    fun sessionCheckpointsDone(context: Context): Int =
        prefs(context).getInt("session_checkpoints_done", 0)

    fun setSessionCheckpointState(
        context: Context,
        intervalMin: Int,
        nextWallMs: Long,
        doneCount: Int,
    ) {
        prefs(context).edit()
            .putInt("session_checkpoint_interval_min", intervalMin)
            .putLong("session_next_checkpoint_wall_ms", nextWallMs)
            .putInt("session_checkpoints_done", doneCount)
            .apply()
    }

    fun clearSessionCheckpointState(context: Context) {
        prefs(context).edit()
            .putInt("session_checkpoint_interval_min", 0)
            .putLong("session_next_checkpoint_wall_ms", 0L)
            .putInt("session_checkpoints_done", 0)
            .apply()
    }

    // Lightweight OpenAI-compatible API settings
    fun apiBaseUrl(context: Context): String =
        prefs(context).getString("api_base_url", "https://api.deepseek.com/v1").orEmpty()
            .ifBlank { "https://api.deepseek.com/v1" }

    fun apiKey(context: Context): String =
        prefs(context).getString("api_key", "").orEmpty()

    fun apiModel(context: Context): String =
        prefs(context).getString("api_model", "deepseek-chat").orEmpty()
            .ifBlank { "deepseek-chat" }

    fun apiFallbackModel(context: Context): String =
        prefs(context).getString("api_fallback_model", "").orEmpty().trim()

    fun setApiFallbackModel(context: Context, model: String) {
        prefs(context).edit().putString("api_fallback_model", model.trim()).apply()
    }

    fun saveApiConfig(context: Context, baseUrl: String, apiKey: String, model: String) {
        prefs(context).edit()
            .putString("api_base_url", baseUrl.trim().ifBlank { "https://api.deepseek.com/v1" })
            .putString("api_key", apiKey.trim())
            .putString("api_model", model.trim().ifBlank { "deepseek-chat" })
            .apply()
    }

    fun cachedModelList(context: Context): List<String> {
        val raw = prefs(context).getString("cached_models_json", null) ?: return emptyList()
        return (runCatching { AnchorJson.parse(raw) as? List<*> }.getOrNull() ?: emptyList<Any?>())
            .mapNotNull { it as? String }
    }

    fun setCachedModelList(context: Context, models: List<String>) {
        prefs(context).edit().putString("cached_models_json", AnchorJson.encode(models.take(400))).apply()
    }

    // Eye-care theme preference (`follow_system` | `sage_paper` | `eucalyptus` | `charcoal_dark`)
    fun eyeThemeMode(context: Context): String =
        EyeThemeMode.fromCode(prefs(context).getString("eye_theme_mode", EyeThemeMode.FOLLOW_SYSTEM.code)).code

    fun setEyeThemeMode(context: Context, mode: String) {
        prefs(context).edit().putString("eye_theme_mode", EyeThemeMode.fromCode(mode).code).apply()
    }

    // Anti-ghosting escalation streak, daily snooze counter, and idle-drift anchor
    fun unansweredPopupStreak(context: Context): Int =
        prefs(context).getInt("unanswered_popup_streak", 0).coerceAtLeast(0)

    fun setUnansweredPopupStreak(context: Context, streak: Int) {
        prefs(context).edit().putInt("unanswered_popup_streak", streak.coerceIn(0, 20)).apply()
    }

    fun todaySnoozeCount(context: Context): Int {
        val today = YumaoDb.todayKey()
        val p = prefs(context)
        return if (p.getString("snooze_day", "") == today) p.getInt("snooze_count", 0).coerceAtLeast(0) else 0
    }

    fun incrementTodaySnoozeCount(context: Context): Int {
        val today = YumaoDb.todayKey()
        val next = todaySnoozeCount(context) + 1
        prefs(context).edit().putString("snooze_day", today).putInt("snooze_count", next).apply()
        return next
    }

    fun lastPopupDispatchedWallMs(context: Context): Long =
        prefs(context).getLong("last_popup_dispatched_wall_ms", 0L)

    fun setLastPopupDispatchedWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("last_popup_dispatched_wall_ms", wallMs).apply()
    }

    fun lastDriftAnchorWallMs(context: Context): Long =
        prefs(context).getLong("last_drift_anchor_wall_ms", 0L)

    fun lastDriftCoreMin(context: Context): Int =
        prefs(context).getInt("last_drift_core_min", 0)

    fun lastDriftUnlocks(context: Context): Int =
        prefs(context).getInt("last_drift_unlocks", 0)

    fun updateDriftAnchor(context: Context, wallMs: Long, coreMin: Int, unlocks: Int) {
        prefs(context).edit()
            .putLong("last_drift_anchor_wall_ms", wallMs)
            .putInt("last_drift_core_min", coreMin)
            .putInt("last_drift_unlocks", unlocks)
            .apply()
    }

    // Zero-initiative feature-push deck state (morning/evening markers, anti-repeat history, pending stage)
    fun lastMorningKickoffDay(context: Context): String =
        prefs(context).getString("last_morning_kickoff_day", "").orEmpty()

    fun markMorningKickoffDoneToday(context: Context) {
        prefs(context).edit().putString("last_morning_kickoff_day", YumaoDb.todayKey()).apply()
    }

    fun lastEveningSettlementDay(context: Context): String =
        prefs(context).getString("last_evening_settlement_day", "").orEmpty()

    fun markEveningSettlementDoneToday(context: Context) {
        prefs(context).edit().putString("last_evening_settlement_day", YumaoDb.todayKey()).apply()
    }

    fun recentPushHistory(context: Context): List<String> {
        val raw = prefs(context).getString("recent_push_history_json", null) ?: return emptyList()
        return (runCatching { AnchorJson.parse(raw) as? List<*> }.getOrNull() ?: emptyList<Any?>())
            .mapNotNull { it as? String }
    }

    fun recordPushHistory(context: Context, key: String) {
        val next = (recentPushHistory(context) + key).takeLast(6)
        prefs(context).edit().putString("recent_push_history_json", AnchorJson.encode(next)).apply()
    }

    fun pendingFeatureStage(context: Context): String =
        prefs(context).getString("pending_feature_stage", "").orEmpty()

    fun setPendingFeatureStage(context: Context, stageCode: String) {
        prefs(context).edit().putString("pending_feature_stage", stageCode.trim()).apply()
    }

    // Live AI popup queue (authored by Gemini share or PC Bridge)
    fun queuedAiPushes(context: Context): List<QueuedAiPush> {
        val raw = prefs(context).getString("queued_ai_pushes_json", null)
        val decoded = GeminiBridgeParser.decodeQueuedPushes(raw)
        val filtered = GeminiBridgeParser.filterActiveQueuedPushes(decoded, System.currentTimeMillis())
        if (decoded.size != filtered.size) {
            prefs(context).edit().putString("queued_ai_pushes_json", GeminiBridgeParser.encodeQueuedPushes(filtered)).apply()
        }
        return filtered
    }

    fun clearQueuedAiPushes(context: Context) {
        prefs(context).edit().remove("queued_ai_pushes_json").apply()
    }

    fun enqueueAiPushes(context: Context, items: List<QueuedAiPush>): Int {
        if (items.isEmpty()) return queuedAiPushes(context).size
        val now = System.currentTimeMillis()
        val combined = GeminiBridgeParser.filterActiveQueuedPushes(queuedAiPushes(context) + items, now)
        prefs(context).edit().putString("queued_ai_pushes_json", GeminiBridgeParser.encodeQueuedPushes(combined)).apply()
        return combined.size
    }

    fun popNextAiPush(context: Context): QueuedAiPush? {
        val active = queuedAiPushes(context)
        if (active.isEmpty()) return null
        val first = active.first()
        val rem = active.drop(1)
        prefs(context).edit().putString("queued_ai_pushes_json", GeminiBridgeParser.encodeQueuedPushes(rem)).apply()
        return first
    }

    fun lastGeminiDebriefWallMs(context: Context): Long =
        prefs(context).getLong("last_gemini_debrief_wall_ms", 0L)

    fun setLastGeminiDebriefWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("last_gemini_debrief_wall_ms", wallMs).apply()
    }

    // Tailscale Cross-Device Bridge Config (DeepTutor + Obsidian PC)
    fun tailscaleBridgeConfig(context: Context): TailscaleBridgeConfig {
        val p = prefs(context)
        return TailscaleBridgeConfig(
            host = p.getString("ts_host", "").orEmpty(),
            deepTutorApiPort = p.getInt("ts_deeptutor_api_port", 8001),
            deepTutorWebPort = p.getInt("ts_deeptutor_web_port", 3782),
            obsidianBridgePort = p.getInt("ts_obsidian_port", 8765),
            authToken = p.getString("ts_auth_token", "").orEmpty(),
            autoSyncEnabled = p.getBoolean("ts_auto_sync_enabled", false),
        )
    }

    fun saveTailscaleBridgeConfig(context: Context, cfg: TailscaleBridgeConfig) {
        prefs(context).edit()
            .putString("ts_host", cfg.host.trim())
            .putInt("ts_deeptutor_api_port", cfg.deepTutorApiPort.coerceIn(1, 65535))
            .putInt("ts_deeptutor_web_port", cfg.deepTutorWebPort.coerceIn(1, 65535))
            .putInt("ts_obsidian_port", cfg.obsidianBridgePort.coerceIn(1, 65535))
            .putString("ts_auth_token", cfg.authToken.trim())
            .putBoolean("ts_auto_sync_enabled", cfg.autoSyncEnabled)
            .apply()
    }

    fun lastBridgeSyncWallMs(context: Context): Long =
        prefs(context).getLong("ts_last_sync_wall_ms", 0L)

    fun setLastBridgeSyncWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("ts_last_sync_wall_ms", wallMs).apply()
    }

    fun lastBridgeSyncStatus(context: Context): String =
        prefs(context).getString("ts_last_sync_status", "尚未同步过电脑端").orEmpty()

    fun setLastBridgeSyncStatus(context: Context, msg: String) {
        prefs(context).edit().putString("ts_last_sync_status", msg.take(180)).apply()
    }

    // Active Opening Verdict, TTS Speech & Focus-Lock Scheduling Preferences
    fun voiceBroadcastEnabled(context: Context): Boolean =
        prefs(context).getBoolean("voice_broadcast_enabled", false)

    fun setVoiceBroadcastEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("voice_broadcast_enabled", enabled).apply()
    }

    fun entryVerdictEnabled(context: Context): Boolean =
        prefs(context).getBoolean("entry_verdict_enabled", true)

    fun setEntryVerdictEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("entry_verdict_enabled", enabled).apply()
    }

    fun lastEntryVerdictWallMs(context: Context): Long =
        prefs(context).getLong("last_entry_verdict_wall_ms", 0L)

    fun setLastEntryVerdictWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("last_entry_verdict_wall_ms", wallMs).apply()
    }

    fun lastAllowedLockExitWallMs(context: Context): Long =
        prefs(context).getLong("last_allowed_lock_exit_wall_ms", 0L)

    fun setLastAllowedLockExitWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("last_allowed_lock_exit_wall_ms", wallMs).apply()
    }

    fun pushPausedUntilWallMs(context: Context): Long =
        prefs(context).getLong("push_paused_until_wall_ms", 0L)

    fun setPushPausedUntilWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("push_paused_until_wall_ms", wallMs).apply()
    }

    // Flexible Rule-Driven Schedule Policy (editable by user & Gemini)
    fun schedulePolicy(context: Context): SchedulePolicy =
        SchedulePolicy.decode(prefs(context).getString("schedule_policy_json", null))

    fun saveSchedulePolicy(context: Context, policy: SchedulePolicy) {
        prefs(context).edit().putString("schedule_policy_json", SchedulePolicy.encode(policy)).apply()
    }

    fun lastTailscaleOnlineWallMs(context: Context): Long =
        prefs(context).getLong("last_ts_online_wall_ms", 0L)

    fun setLastTailscaleOnlineWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("last_ts_online_wall_ms", wallMs).apply()
    }

    // V8.1 Defensive Verification Lock & Controlled-Utility Micro-Pass Settings
    fun defensiveLockPolicy(context: Context): DefensiveLockPolicy =
        DefensiveLockPolicy.decode(prefs(context).getString("defensive_lock_policy_json", null))

    fun saveDefensiveLockPolicy(context: Context, policy: DefensiveLockPolicy) {
        prefs(context).edit().putString("defensive_lock_policy_json", DefensiveLockPolicy.encode(policy)).apply()
    }

    fun controlledUtilityPackages(context: Context): List<String> {
        val raw = prefs(context).getString("controlled_utility_pkgs", null)
            ?: return ProtectedAppPolicy.DEFAULT_CONTROLLED_UTILITIES
        val parsed = (runCatching { AnchorJson.parse(raw) as? List<*> }.getOrNull() ?: emptyList<Any?>())
            .mapNotNull { it as? String }
        return ProtectedAppPolicy.sanitizeFreezeTargets(parsed, context.packageName, extraSafePackages(context) + studyToolPackages(context))
    }

    fun setControlledUtilityPackages(context: Context, pkgs: List<String>) {
        val clean = ProtectedAppPolicy.sanitizeFreezeTargets(pkgs, context.packageName, extraSafePackages(context) + studyToolPackages(context))
        prefs(context).edit().putString("controlled_utility_pkgs", AnchorJson.encode(clean)).apply()
    }

    fun todayMicroPassCount(context: Context): Int {
        val day = YumaoDb.todayKey()
        val p = prefs(context)
        return if (p.getString("micro_pass_day", "") == day) p.getInt("micro_pass_count", 0) else 0
    }

    fun incrementTodayMicroPassCount(context: Context): Int {
        val day = YumaoDb.todayKey()
        val next = todayMicroPassCount(context) + 1
        prefs(context).edit()
            .putString("micro_pass_day", day)
            .putInt("micro_pass_count", next)
            .apply()
        return next
    }

    fun emergencyExemptUntilWallMs(context: Context): Long =
        prefs(context).getLong("emergency_exempt_until_wall_ms", 0L)

    fun activateTodayEmergencyExempt(context: Context, minutes: Int = 15): Boolean {
        val day = YumaoDb.todayKey()
        val p = prefs(context)
        if (p.getString("emergency_exempt_used_day", "") == day) {
            return false
        }
        val until = System.currentTimeMillis() + minutes.coerceIn(5, 30) * 60_000L
        p.edit()
            .putString("emergency_exempt_used_day", day)
            .putLong("emergency_exempt_until_wall_ms", until)
            .apply()
        return true
    }

    fun lastDefensiveFreezeEnforceWallMs(context: Context): Long =
        prefs(context).getLong("last_defensive_freeze_enforce_wall_ms", 0L)

    fun setLastDefensiveFreezeEnforceWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("last_defensive_freeze_enforce_wall_ms", wallMs).apply()
    }

    // ==================== V9 Dual-Layer Guard, Three-Tier Apps, Live Quota & Auto Obsidian ====================

    fun lifeUtilityPackages(context: Context): List<String> {
        val raw = prefs(context).getString("life_utility_pkgs_v9", null)
            ?: return (AppTierGuardEngine.DEFAULT_LIFE_UTILITY_PACKAGES + controlledUtilityPackages(context)).distinct()
        val parsed = (runCatching { AnchorJson.parse(raw) as? List<*> }.getOrNull() ?: emptyList<Any?>())
            .mapNotNull { it as? String }
        return ProtectedAppPolicy.sanitizePackageList(parsed, 128)
    }

    fun setLifeUtilityPackages(context: Context, pkgs: List<String>) {
        val clean = ProtectedAppPolicy.sanitizePackageList(pkgs, 128)
        prefs(context).edit().putString("life_utility_pkgs_v9", AnchorJson.encode(clean)).apply()
    }

    fun a11yGuardEnabled(context: Context): Boolean =
        prefs(context).getBoolean("a11y_guard_enabled_v9", true)

    fun setA11yGuardEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("a11y_guard_enabled_v9", enabled).apply()
    }

    fun floatingCapsuleEnabled(context: Context): Boolean =
        prefs(context).getBoolean("floating_capsule_enabled_v14", false)

    fun setFloatingCapsuleEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("floating_capsule_enabled_v14", enabled).apply()
    }

    fun liveCompanionEnabled(context: Context): Boolean =
        prefs(context).getBoolean("live_companion_enabled_v9", true)

    fun setLiveCompanionEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("live_companion_enabled_v9", enabled).apply()
    }

    fun todayLiveOnlineSec(context: Context): Int {
        val day = YumaoDb.todayKey()
        val p = prefs(context)
        return if (p.getString("v9_live_day", "") == day) p.getInt("v9_live_online_sec", 0) else 0
    }

    fun addTodayLiveOnlineSec(context: Context, deltaSec: Int): Int {
        if (deltaSec <= 0) return todayLiveOnlineSec(context)
        val day = YumaoDb.todayKey()
        val next = (todayLiveOnlineSec(context) + deltaSec).coerceAtMost(24 * 3600)
        prefs(context).edit()
            .putString("v9_live_day", day)
            .putInt("v9_live_online_sec", next)
            .apply()
        return next
    }

    fun todayGeminiTextUsedSec(context: Context): Int {
        val day = YumaoDb.todayKey()
        val p = prefs(context)
        return if (p.getString("v9_gemini_text_day", "") == day) p.getInt("v9_gemini_text_sec", 0) else 0
    }

    fun addTodayGeminiTextUsedSec(context: Context, deltaSec: Int): Int {
        if (deltaSec <= 0) return todayGeminiTextUsedSec(context)
        val day = YumaoDb.todayKey()
        val next = (todayGeminiTextUsedSec(context) + deltaSec).coerceAtMost(24 * 3600)
        prefs(context).edit()
            .putString("v9_gemini_text_day", day)
            .putInt("v9_gemini_text_sec", next)
            .apply()
        return next
    }

    fun todayUtilityPassCount(context: Context): Int {
        val day = YumaoDb.todayKey()
        val p = prefs(context)
        return if (p.getString("v9_util_pass_day", "") == day) p.getInt("v9_util_pass_count", 0) else 0
    }

    fun incrementTodayUtilityPassCount(context: Context): Int {
        val day = YumaoDb.todayKey()
        val next = todayUtilityPassCount(context) + 1
        prefs(context).edit()
            .putString("v9_util_pass_day", day)
            .putInt("v9_util_pass_count", next)
            .apply()
        return next
    }

    fun activePassType(context: Context): String =
        prefs(context).getString("active_pass_type_v9", "entertainment").orEmpty()

    fun setActivePassType(context: Context, type: String) {
        prefs(context).edit().putString("active_pass_type_v9", type).apply()
    }

    fun liveCalibratedCoords(context: Context): Pair<Float, Float> {
        val p = prefs(context)
        return p.getFloat("live_tap_x", 0.88f) to p.getFloat("live_tap_y", 0.90f)
    }

    fun setLiveCalibratedCoords(context: Context, xRatio: Float, yRatio: Float) {
        prefs(context).edit()
            .putFloat("live_tap_x", xRatio.coerceIn(0.05f, 0.96f))
            .putFloat("live_tap_y", yRatio.coerceIn(0.05f, 0.96f))
            .apply()
    }

    fun obsidianSafTreeUri(context: Context): String =
        prefs(context).getString("obsidian_saf_tree_uri", "").orEmpty()

    fun setObsidianSafTreeUri(context: Context, uriStr: String) {
        prefs(context).edit().putString("obsidian_saf_tree_uri", uriStr.trim()).apply()
    }

    fun lastObsidianAutoWriteStatus(context: Context): String =
        prefs(context).getString("last_obsidian_auto_write_status", "未绑定手机 Obsidian 目录（可在档案页绑定）").orEmpty()

    fun setLastObsidianAutoWriteStatus(context: Context, msg: String) {
        prefs(context).edit().putString("last_obsidian_auto_write_status", msg.take(180)).apply()
    }

    fun lastVoiceActivityWallMs(context: Context): Long =
        prefs(context).getLong("last_live_voice_activity_ms", 0L)

    fun setLastVoiceActivityWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("last_live_voice_activity_ms", wallMs).apply()
    }

    fun lastHeartbeatSpokenWallMs(context: Context): Long =
        prefs(context).getLong("last_live_heartbeat_spoken_ms", 0L)

    fun setLastHeartbeatSpokenWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("last_live_heartbeat_spoken_ms", wallMs).apply()
    }

    // ==================== V10 Companion Mode, Profile, Catch-Back & Porcelain Theme ====================

    fun companionMode(context: Context): CompanionMode =
        CompanionMode.fromCode(prefs(context).getString("v10_companion_mode", CompanionMode.TEXT_HOME.code))

    fun setCompanionMode(context: Context, mode: CompanionMode) {
        prefs(context).edit().putString("v10_companion_mode", mode.code).apply()
    }

    fun companionEnforced(context: Context): Boolean =
        prefs(context).getBoolean("v10_companion_enforced", true)

    fun setCompanionEnforced(context: Context, enforced: Boolean) {
        prefs(context).edit().putBoolean("v10_companion_enforced", enforced).apply()
    }

    fun activeWorkProfile(context: Context): WorkProfile =
        WorkProfile.fromCode(prefs(context).getString("v10_work_profile", WorkProfile.GENERAL_STUDY.code))

    fun setActiveWorkProfile(context: Context, profile: WorkProfile) {
        prefs(context).edit().putString("v10_work_profile", profile.code).apply()
    }

    fun activeFocusSliceId(context: Context): String =
        prefs(context).getString("v10_active_slice_id", "").orEmpty()

    fun setActiveFocusSliceId(context: Context, id: String) {
        prefs(context).edit().putString("v10_active_slice_id", id.trim()).apply()
    }

    fun catchBack8sEnabled(context: Context): Boolean =
        prefs(context).getBoolean("v10_catch_back_8s", true)

    fun setCatchBack8sEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("v10_catch_back_8s", enabled).apply()
    }

    fun silentFlip3mEnabled(context: Context): Boolean =
        prefs(context).getBoolean("v10_silent_flip_3m", true)

    fun setSilentFlip3mEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("v10_silent_flip_3m", enabled).apply()
    }

    fun consecutiveLockHits(context: Context): Int =
        prefs(context).getInt("v10_consecutive_lock_hits", 0)

    fun incrementConsecutiveLockHits(context: Context): Int {
        val next = consecutiveLockHits(context) + 1
        prefs(context).edit().putInt("v10_consecutive_lock_hits", next).apply()
        return next
    }

    fun resetConsecutiveLockHits(context: Context) {
        prefs(context).edit().putInt("v10_consecutive_lock_hits", 0).apply()
    }

    fun consecutiveTextOnlyVerifyCount(context: Context): Int {
        val day = YumaoDb.todayKey()
        val p = prefs(context)
        return if (p.getString("v10_text_verify_day", "") == day) p.getInt("v10_text_verify_count", 0) else 0
    }

    fun recordVerificationVisualType(context: Context, hasScreenshot: Boolean) {
        val day = YumaoDb.todayKey()
        val next = if (hasScreenshot) 0 else (consecutiveTextOnlyVerifyCount(context) + 1)
        prefs(context).edit()
            .putString("v10_text_verify_day", day)
            .putInt("v10_text_verify_count", next)
            .apply()
    }

    fun porcelainThemeVariant(context: Context): String =
        prefs(context).getString("v10_porcelain_variant", "porcelain_cool").orEmpty()

    fun setPorcelainThemeVariant(context: Context, variant: String) {
        prefs(context).edit().putString("v10_porcelain_variant", variant.trim()).apply()
    }

    fun lastCompanionSeenWallMs(context: Context): Long =
        prefs(context).getLong("v10_last_companion_seen_ms", 0L)

    fun setLastCompanionSeenWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("v10_last_companion_seen_ms", wallMs).apply()
    }

    fun connectingProtectUntilWallMs(context: Context): Long =
        prefs(context).getLong("v10_connecting_protect_until_ms", 0L)

    fun armConnectingProtectWindow(context: Context, sec: Int = 20) {
        val until = System.currentTimeMillis() + sec.coerceIn(5, 45) * 1000L
        prefs(context).edit().putLong("v10_connecting_protect_until_ms", until).apply()
    }

    fun lastBriefNonce(context: Context): String =
        prefs(context).getString("v10_last_brief_nonce", "").orEmpty()

    fun setLastBriefNonce(context: Context, nonce: String) {
        prefs(context).edit().putString("v10_last_brief_nonce", nonce.trim()).apply()
    }

    fun emergency15sEscapeCountMonth(context: Context): Int {
        val ym = YumaoDb.todayKey().take(7)
        val p = prefs(context)
        return if (p.getString("v10_escape_month", "") == ym) p.getInt("v10_escape_month_count", 0) else 0
    }

    fun incrementEmergency15sEscapeCountMonth(context: Context): Int {
        val ym = YumaoDb.todayKey().take(7)
        val next = emergency15sEscapeCountMonth(context) + 1
        prefs(context).edit()
            .putString("v10_escape_month", ym)
            .putInt("v10_escape_month_count", next)
            .apply()
        return next
    }

    // ==================== V11 Persisted Silent Flip & Slice-Star Link ====================

    fun silentFlipUntilWallMs(context: Context): Long =
        prefs(context).getLong("v11_silent_flip_until_ms", 0L)

    fun setSilentFlipUntilWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("v11_silent_flip_until_ms", wallMs.coerceAtLeast(0L)).apply()
    }

    fun activeFocusSliceStarNodeId(context: Context): String =
        prefs(context).getString("v11_active_slice_star_id", "").orEmpty()

    fun setActiveFocusSliceStarNodeId(context: Context, nodeId: String) {
        prefs(context).edit().putString("v11_active_slice_star_id", nodeId.trim()).apply()
    }

    // ==================== V12 24h Day Lifecycle, Gemini Auto-Dispatch & Emergency Quotas ====================

    fun pinnedFocusAnchor12(context: Context): String {
        val raw = prefs(context).getString("v12_pinned_focus_12", "").orEmpty()
        val clean = GeminiBridgeParser.sanitizeCorruptedAnchor(raw)
        if (clean != raw) {
            prefs(context).edit().putString("v12_pinned_focus_12", clean).apply()
        }
        return clean
    }

    fun setPinnedFocusAnchor12(context: Context, anchor: String) {
        val clean = GeminiBridgeParser.sanitizeCorruptedAnchor(anchor)
        prefs(context).edit().putString("v12_pinned_focus_12", clean).apply()
    }

    fun activeDynamicContractJson(context: Context): String {
        val raw = prefs(context).getString("v12_active_dispatch_json", "").orEmpty()
        if (raw.isNotBlank() && GeminiBridgeParser.decodeDispatchOrder(raw) == null) {
            prefs(context).edit().putString("v12_active_dispatch_json", "").apply()
            return ""
        }
        return raw
    }

    fun setActiveDynamicContractJson(context: Context, json: String) {
        prefs(context).edit().putString("v12_active_dispatch_json", json).apply()
    }

    fun manualYieldUntilWallMs(context: Context): Long =
        prefs(context).getLong("v12_manual_yield_until_ms", 0L)

    fun setManualYieldUntilWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("v12_manual_yield_until_ms", wallMs.coerceAtLeast(0L)).apply()
    }

    fun lastMediaYieldMs(context: Context): Long =
        prefs(context).getLong("v12_last_media_yield_ms", 0L)

    fun setLastMediaYieldMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("v12_last_media_yield_ms", wallMs.coerceAtLeast(0L)).apply()
    }

    fun lastHarvestedOrderHash(context: Context): String =
        prefs(context).getString("v12_last_harvest_hash", "").orEmpty()

    fun setLastHarvestedOrderHash(context: Context, hash: String) {
        prefs(context).edit().putString("v12_last_harvest_hash", hash.trim()).apply()
    }

    fun thinkingPractice(context: Context): String =
        prefs(context).getString("thinking_practice_v1", "").orEmpty()

    fun taskThinkingTrail(context: Context, scope: String): String {
        val p = prefs(context)
        return if (scope.isNotEmpty() && p.getString("thinking_task_scope", "") == scope)
            p.getString("thinking_task_trail", "").orEmpty() else ""
    }

    fun saveThinkingPractice(context: Context, pace: String, scope: String, trail: String) {
        val edit = prefs(context).edit().putString("thinking_practice_v1", pace)
        if (scope.isEmpty()) edit.putString("thinking_trail_v1", trail)
        else edit.putString("thinking_task_scope", scope).putString("thinking_task_trail", trail)
        edit.apply()
    }

    fun thinkingTrail(context: Context): String =
        prefs(context).getString("thinking_trail_v1", "").orEmpty()

    fun saveThinkingTrail(context: Context, json: String) {
        prefs(context).edit().putString("thinking_trail_v1", json).apply()
    }

    fun lastPendingGeminiBrief(context: Context): String =
        prefs(context).getString("v12_last_pending_gemini_brief", "").orEmpty()

    fun setLastPendingGeminiBrief(context: Context, text: String) {
        prefs(context).edit().putString("v12_last_pending_gemini_brief", text.take(1600)).apply()
    }

    fun recentGeminiDecisionSummaries(context: Context): List<String> {
        val raw = prefs(context).getString("v12_recent_gemini_decisions", null) ?: return emptyList()
        val parsed = runCatching { AnchorJson.parse(raw) as? List<*> }.getOrNull() ?: return emptyList()
        return parsed.mapNotNull { it as? String }.take(5)
    }

    fun pushGeminiDecisionSummary(context: Context, line: String) {
        val clean = line.trim().take(60)
        if (clean.isEmpty()) return
        val next = (listOf(clean) + recentGeminiDecisionSummaries(context)).distinct().take(3)
        prefs(context).edit().putString("v12_recent_gemini_decisions", AnchorJson.encode(next)).apply()
    }

    fun morningIgnitedLogicalDay(context: Context): String =
        prefs(context).getString("v12_morning_ignited_day", "").orEmpty()

    fun markMorningIgnitedToday(context: Context, logicalDay: String) {
        prefs(context).edit().putString("v12_morning_ignited_day", logicalDay).apply()
    }

    fun middayRecalibratedLogicalDay(context: Context): String =
        prefs(context).getString("v12_midday_recal_day", "").orEmpty()

    fun markMiddayRecalibratedToday(context: Context, logicalDay: String) {
        prefs(context).edit().putString("v12_midday_recal_day", logicalDay).apply()
    }

    fun eveningWrappedLogicalDay(context: Context): String =
        prefs(context).getString("v12_evening_wrapped_day", "").orEmpty()

    fun markEveningWrappedToday(context: Context, logicalDay: String) {
        prefs(context).edit().putString("v12_evening_wrapped_day", logicalDay).apply()
    }

    fun lastLogicalRolloverDay(context: Context): String =
        prefs(context).getString("v12_last_rollover_day", "").orEmpty()

    fun setLastLogicalRolloverDay(context: Context, logicalDay: String) {
        prefs(context).edit().putString("v12_last_rollover_day", logicalDay).apply()
    }

    fun lastIdleRetroPopupWallMs(context: Context): Long =
        prefs(context).getLong("v12_last_idle_retro_ms", 0L)

    fun setLastIdleRetroPopupWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("v12_last_idle_retro_ms", wallMs).apply()
    }

    fun emergencyUrgent10mUsedToday(context: Context, logicalDay: String): Int {
        val p = prefs(context)
        return if (p.getString("v12_emg_urgent_day", "") == logicalDay) p.getInt("v12_emg_urgent_cnt", 0) else 0
    }

    fun incrementEmergencyUrgent10m(context: Context, logicalDay: String): Int {
        val next = emergencyUrgent10mUsedToday(context, logicalDay) + 1
        prefs(context).edit().putString("v12_emg_urgent_day", logicalDay).putInt("v12_emg_urgent_cnt", next).apply()
        return next
    }

    fun emergencyOuting30mUsedToday(context: Context, logicalDay: String): Int {
        val p = prefs(context)
        return if (p.getString("v12_emg_outing_day", "") == logicalDay) p.getInt("v12_emg_outing_cnt", 0) else 0
    }

    fun incrementEmergencyOuting30m(context: Context, logicalDay: String): Int {
        val next = emergencyOuting30mUsedToday(context, logicalDay) + 1
        prefs(context).edit().putString("v12_emg_outing_day", logicalDay).putInt("v12_emg_outing_cnt", next).apply()
        return next
    }

    fun emergencyPendingReceiptLabel(context: Context): String =
        prefs(context).getString("v12_emg_pending_receipt", "").orEmpty()

    fun setEmergencyPendingReceipt(context: Context, label: String, untilMs: Long = 0L) {
        prefs(context).edit()
            .putString("v12_emg_pending_receipt", label.trim())
            .putLong("v12_emg_pending_until_ms", untilMs)
            .apply()
    }

    fun emergencyPendingReceiptUntilMs(context: Context): Long =
        prefs(context).getLong("v12_emg_pending_until_ms", 0L)

    fun clearEmergencyPendingReceipt(context: Context) {
        prefs(context).edit()
            .putString("v12_emg_pending_receipt", "")
            .putLong("v12_emg_pending_until_ms", 0L)
            .apply()
    }

    fun savePcActivitySnapshot(
        context: Context,
        pc: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PcActivitySnapshot,
    ) {
        val json = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson.encode(
            linkedMapOf<String, Any?>(
                "dayKey" to pc.dayKey,
                "workMinutes" to pc.workMinutes,
                "entertainmentMinutes" to pc.entertainmentMinutes,
                "dualMinutes" to pc.dualMinutes,
                "afkMinutes" to pc.afkMinutes,
                "activeApp" to pc.activeApp,
                "activeTitle" to pc.activeTitle,
                "blocksTriggered" to pc.blocksTriggered,
                "updatedAtUtcMs" to pc.updatedAtUtcMs,
            ),
        )
        prefs(context).edit().putString("v12_last_pc_activity_json", json).apply()
    }

    fun lastPcActivitySnapshot(
        context: Context,
    ): io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PcActivitySnapshot? {
        val raw = prefs(context).getString("v12_last_pc_activity_json", "").orEmpty()
        if (raw.isBlank()) return null
        val m = runCatching {
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson.parse(raw) as? Map<*, *>
        }.getOrNull() ?: return null
        return io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PcActivitySnapshot(
            online = true,
            dayKey = (m["dayKey"] as? String).orEmpty(),
            workMinutes = (m["workMinutes"] as? Number)?.toDouble() ?: 0.0,
            entertainmentMinutes = (m["entertainmentMinutes"] as? Number)?.toDouble() ?: 0.0,
            dualMinutes = (m["dualMinutes"] as? Number)?.toDouble() ?: 0.0,
            afkMinutes = (m["afkMinutes"] as? Number)?.toDouble() ?: 0.0,
            activeApp = (m["activeApp"] as? String).orEmpty(),
            activeTitle = (m["activeTitle"] as? String).orEmpty(),
            blocksTriggered = (m["blocksTriggered"] as? Number)?.toInt() ?: 0,
            updatedAtUtcMs = (m["updatedAtUtcMs"] as? Number)?.toLong() ?: 0L,
        )
    }

    // ==================== V13 Three-Layer & 5 Breakthroughs Persistence ====================

    fun activeChallengeState(
        context: Context,
    ): io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SliceChallengeState? {
        val raw = prefs(context).getString("v13_active_challenge_json", "").orEmpty()
        return io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeTaintEngine.decodeState(raw)
    }

    fun setActiveChallengeState(
        context: Context,
        state: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SliceChallengeState?,
    ) {
        val encoded = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeTaintEngine.encodeState(state)
        prefs(context).edit().putString("v13_active_challenge_json", encoded).apply()
    }

    fun burnedChallengeCodes(context: Context): Set<String> {
        val raw = prefs(context).getString("v13_burned_challenge_codes", null) ?: return emptySet()
        val parsed = runCatching { AnchorJson.parse(raw) as? List<*> }.getOrNull() ?: return emptySet()
        return parsed.mapNotNull { it?.toString()?.trim()?.uppercase() }.toSet()
    }

    fun markChallengeCodeBurned(context: Context, code: String) {
        val clean = code.trim().uppercase()
        if (clean.isEmpty()) return
        val next = (listOf(clean) + burnedChallengeCodes(context).toList()).distinct().take(60)
        prefs(context).edit().putString("v13_burned_challenge_codes", AnchorJson.encode(next)).apply()
    }

    fun todayFragmentRewardMin(context: Context, day: String): Int {
        val p = prefs(context)
        return if (p.getString("v13_frag_reward_day", "") == day) {
            p.getInt("v13_frag_reward_min", 0).coerceAtLeast(0)
        } else 0
    }

    fun addTodayFragmentRewardMin(context: Context, day: String, delta: Int, nowMs: Long = System.currentTimeMillis()): Int {
        val next = (todayFragmentRewardMin(context, day) + delta).coerceAtLeast(0)
        prefs(context).edit()
            .putString("v13_frag_reward_day", day)
            .putInt("v13_frag_reward_min", next)
            .putLong("v13_last_frag_reward_ms", nowMs)
            .apply()
        return next
    }

    fun lastFragmentRewardWallMs(context: Context): Long =
        prefs(context).getLong("v13_last_frag_reward_ms", 0L)

    fun todayEarnedTokenMin(context: Context, day: String): Int {
        val p = prefs(context)
        return if (p.getString("v13_earn_tok_day", "") == day) {
            p.getInt("v13_earn_tok_min", 0).coerceAtLeast(0)
        } else 0
    }

    fun addTodayEarnedTokenMin(context: Context, day: String, delta: Int): Int {
        val next = (todayEarnedTokenMin(context, day) + delta).coerceAtLeast(0)
        prefs(context).edit()
            .putString("v13_earn_tok_day", day)
            .putInt("v13_earn_tok_min", next)
            .apply()
        return next
    }

    fun escalationStage(context: Context): Int =
        prefs(context).getInt("v13_esc_stage", 0).coerceIn(0, 3)

    fun escalationStage1WallMs(context: Context): Long =
        prefs(context).getLong("v13_esc_stage1_ms", 0L)

    fun idleAnchorWallMs(context: Context): Long =
        prefs(context).getLong("v13_idle_anchor_ms", 0L)

    fun setIdleAnchorWallMs(context: Context, ms: Long) {
        prefs(context).edit().putLong("v13_idle_anchor_ms", ms).apply()
    }

    fun setEscalationState(context: Context, stage: Int, stage1WallMs: Long) {
        prefs(context).edit()
            .putInt("v13_esc_stage", stage.coerceIn(0, 3))
            .putLong("v13_esc_stage1_ms", stage1WallMs)
            .apply()
    }

    fun clearEscalationState(context: Context, nowMs: Long = System.currentTimeMillis()) {
        prefs(context).edit()
            .putInt("v13_esc_stage", 0)
            .putLong("v13_esc_stage1_ms", 0L)
            .putLong("v13_idle_anchor_ms", nowMs)
            .apply()
    }

    fun stillWorkingCheckState(
        context: Context,
    ): io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StillWorkingCheckState? {
        val raw = prefs(context).getString("v13_still_working_json", "").orEmpty()
        return io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveEscalatorEngine.decodeStillWorkingState(raw)
    }

    fun setStillWorkingCheckState(
        context: Context,
        state: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.StillWorkingCheckState?,
    ) {
        val encoded = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveEscalatorEngine.encodeStillWorkingState(state)
        prefs(context).edit().putString("v13_still_working_json", encoded).apply()
    }

    fun deskAnchorNfcUid(context: Context): String =
        prefs(context).getString("v13_desk_nfc_uid", "").orEmpty()

    fun setDeskAnchorNfcUid(context: Context, uidHex: String) {
        prefs(context).edit().putString("v13_desk_nfc_uid", uidHex.trim().uppercase()).apply()
    }

    fun deskAnchorCodeToken(context: Context): String {
        val existing = prefs(context).getString("v13_desk_code_token", "").orEmpty().trim()
        if (existing.isNotEmpty()) return existing
        val generated = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveEscalatorEngine.generateDeskCodeToken()
        prefs(context).edit().putString("v13_desk_code_token", generated).apply()
        return generated
    }

    fun regenerateDeskAnchorCodeToken(context: Context): String {
        val generated = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactiveEscalatorEngine.generateDeskCodeToken(System.nanoTime())
        prefs(context).edit().putString("v13_desk_code_token", generated).apply()
        return generated
    }

    fun continuousGeminiChatStartWallMs(context: Context): Long =
        prefs(context).getLong("v13_cont_gemini_chat_ms", 0L)

    fun setContinuousGeminiChatStartWallMs(context: Context, ms: Long) {
        prefs(context).edit().putLong("v13_cont_gemini_chat_ms", ms).apply()
    }

    fun campaignHillMetaList(
        context: Context,
    ): List<io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CampaignHillMeta> {
        val raw = prefs(context).getString("v13_campaign_hill_json", null)
        if (raw.isNullOrBlank()) {
            return listOf(
                io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CampaignHillMeta(
                    campaignId = "camp_exam",
                    name = "省考行测 75%+ 攻坚",
                    hillPos = 35,
                    lastBreakpoint10s = "资料分析基期增长率第2组P14",
                    bottleneckAssumption = "乘法估算误差边界与比重差口径",
                    isActiveWip = true,
                ),
                io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CampaignHillMeta(
                    campaignId = "camp_career",
                    name = "软工简历与面试准备",
                    hillPos = 62,
                    lastBreakpoint10s = "压缩Android并发项目到2行量化结果",
                    bottleneckAssumption = "待定投递城市与高响应投递窗口",
                    isActiveWip = true,
                ),
            )
        }
        val list = runCatching { AnchorJson.parse(raw) as? List<*> }.getOrNull() ?: return emptyList()
        return list.mapNotNull { elem ->
            val m = elem as? Map<*, *> ?: return@mapNotNull null
            val cid = m["campaignId"]?.toString()?.trim().orEmpty()
            val name = m["name"]?.toString()?.trim().orEmpty()
            if (cid.isEmpty() || name.isEmpty()) return@mapNotNull null
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CampaignHillMeta(
                campaignId = cid,
                name = name,
                hillPos = (m["hillPos"] as? Number)?.toInt()?.coerceIn(0, 100) ?: 25,
                lastBreakpoint10s = m["lastBreakpoint10s"]?.toString().orEmpty(),
                bottleneckAssumption = m["bottleneckAssumption"]?.toString().orEmpty(),
                isActiveWip = (m["isActiveWip"] as? Boolean) ?: true,
            )
        }
    }

    fun saveCampaignHillMetaList(
        context: Context,
        list: List<io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CampaignHillMeta>,
    ) {
        val capped = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RelayQueueAndNegotiator.enforceWipLimit(list)
        val raw = AnchorJson.encode(
            capped.map {
                linkedMapOf(
                    "campaignId" to it.campaignId,
                    "name" to it.name,
                    "hillPos" to it.hillPos,
                    "lastBreakpoint10s" to it.lastBreakpoint10s,
                    "bottleneckAssumption" to it.bottleneckAssumption,
                    "isActiveWip" to it.isActiveWip,
                )
            },
        )
        prefs(context).edit().putString("v13_campaign_hill_json", raw).apply()
    }

    fun upsertCampaignHillMeta(
        context: Context,
        meta: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CampaignHillMeta,
    ) {
        val cur = campaignHillMetaList(context).toMutableList()
        val idx = cur.indexOfFirst { it.campaignId == meta.campaignId }
        if (idx >= 0) cur[idx] = meta else cur.add(0, meta)
        saveCampaignHillMetaList(context, cur)
    }

    // ==================== V13.1 Wartime Study Override & Fast-Test Escalation ====================

    fun forceStudyOverrideUntilWallMs(context: Context): Long =
        prefs(context).getLong("v131_force_study_until_ms", 0L)

    fun setForceStudyOverrideUntilWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("v131_force_study_until_ms", wallMs.coerceAtLeast(0L)).apply()
    }

    fun isForceStudyOverrideActive(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean =
        forceStudyOverrideUntilWallMs(context) > nowMs

    fun fastTestEscalationEnabled(context: Context): Boolean =
        prefs(context).getBoolean("v131_fast_test_esc", false)

    fun setFastTestEscalationEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("v131_fast_test_esc", enabled).apply()
    }

    // ==================== V14 Hard Live Enforcer, Deep Harvester & Cooldowns ====================

    fun strictLiveGuardEnabled(context: Context): Boolean =
        prefs(context).getBoolean("v14_strict_live_guard", true)

    fun setStrictLiveGuardEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("v14_strict_live_guard", enabled).apply()
    }

    fun liveGateGraceSec(context: Context): Int =
        prefs(context).getInt("v14_live_gate_grace_sec", 12).coerceIn(1, 30)

    fun setLiveGateGraceSec(context: Context, sec: Int) {
        prefs(context).edit().putInt("v14_live_gate_grace_sec", sec.coerceIn(1, 30)).apply()
    }

    fun liveGuardEnforceWeChat(context: Context): Boolean =
        prefs(context).getBoolean("v14_live_enforce_wechat", true)

    fun setLiveGuardEnforceWeChat(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("v14_live_enforce_wechat", enabled).apply()
    }

    fun liveGuardEnforceStudy(context: Context): Boolean =
        prefs(context).getBoolean("v14_live_enforce_study", true)

    fun setLiveGuardEnforceStudy(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("v14_live_enforce_study", enabled).apply()
    }

    fun liveManualCloseTimestamps(context: Context): List<Long> {
        val raw = prefs(context).getString("v14_live_close_ts_json", null) ?: return emptyList()
        val parsed = runCatching { AnchorJson.parse(raw) as? List<*> }.getOrNull() ?: return emptyList()
        return parsed.mapNotNull { (it as? Number)?.toLong() }
    }

    fun setLiveManualCloseTimestamps(context: Context, list: List<Long>) {
        prefs(context).edit().putString("v14_live_close_ts_json", AnchorJson.encode(list.takeLast(20))).apply()
    }

    fun liveCooldownUntilWallMs(context: Context): Long =
        prefs(context).getLong("v14_live_cooldown_until_ms", 0L)

    fun setLiveCooldownUntilWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("v14_live_cooldown_until_ms", wallMs.coerceAtLeast(0L)).apply()
    }

    fun lastLiveAuditBriefNote(context: Context): String =
        prefs(context).getString("v14_live_audit_note", "").orEmpty()

    fun setLastLiveAuditBriefNote(context: Context, note: String) {
        prefs(context).edit().putString("v14_live_audit_note", note.trim().take(160)).apply()
    }

    fun textBriefGraceUntilWallMs(context: Context): Long =
        prefs(context).getLong("v14_text_brief_grace_until_ms", 0L)

    fun armTextBriefGraceWindow(context: Context, seconds: Int = 90) {
        val until = System.currentTimeMillis() + seconds.coerceIn(15, 300) * 1000L
        prefs(context).edit().putLong("v14_text_brief_grace_until_ms", until).apply()
    }

    fun setLastHarvestedSnapshot(
        context: Context,
        rawText: String,
        charCount: Int,
        orderJson: String,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        prefs(context).edit()
            .putString("v14_harvest_raw_text", rawText.take(600))
            .putInt("v14_harvest_char_count", charCount.coerceAtLeast(0))
            .putString("v14_harvest_order_json", orderJson)
            .putLong("v14_harvest_at_ms", nowMs)
            .apply()
    }

    fun lastHarvestedRawText(context: Context): String =
        prefs(context).getString("v14_harvest_raw_text", "").orEmpty()

    fun lastHarvestedCharCount(context: Context): Int =
        prefs(context).getInt("v14_harvest_char_count", 0).coerceAtLeast(0)

    fun lastHarvestedOrderJson(context: Context): String =
        prefs(context).getString("v14_harvest_order_json", "").orEmpty()

    fun lastHarvestedAtWallMs(context: Context): Long =
        prefs(context).getLong("v14_harvest_at_ms", 0L)

    fun clearLastHarvestedSnapshot(context: Context) {
        prefs(context).edit()
            .putString("v14_harvest_raw_text", "")
            .putString("v14_harvest_order_json", "")
            .apply()
    }

    fun lastShizukuKeepaliveAppliedMs(context: Context): Long =
        prefs(context).getLong("v14_shizuku_keepalive_ms", 0L)

    fun setLastShizukuKeepaliveAppliedMs(context: Context, ms: Long) {
        prefs(context).edit().putLong("v14_shizuku_keepalive_ms", ms).apply()
    }

    fun pendingTierCooldownUntilWallMs(context: Context): Long =
        prefs(context).getLong("v14_pending_tier_cd_ms", 0L)

    fun setPendingTierCooldown(context: Context, untilWallMs: Long, summary: String) {
        prefs(context).edit()
            .putLong("v14_pending_tier_cd_ms", untilWallMs.coerceAtLeast(0L))
            .putString("v14_pending_tier_summary", summary.take(120))
            .apply()
    }

    fun pendingTierCooldownSummary(context: Context): String =
        prefs(context).getString("v14_pending_tier_summary", "").orEmpty()

    // ==================== V15 Flexible 15-25 Slots, NextTodo Multi-Horizon & Self-Heal ====================

    fun dailyTargetSlots(context: Context): Int =
        prefs(context).getInt(
            "v15_daily_target_slots",
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LegoBlockSchedulerEngine.DEFAULT_DAILY_TARGET_SLOTS,
        ).coerceIn(8, 28)

    fun setDailyTargetSlots(context: Context, slots: Int) {
        prefs(context).edit().putInt("v15_daily_target_slots", slots.coerceIn(8, 28)).apply()
    }

    fun slotsPerWithdrawPass(context: Context): Int =
        prefs(context).getInt(
            "v15_slots_per_withdraw_pass",
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LegoBlockSchedulerEngine.DEFAULT_SLOTS_PER_WITHDRAW_PASS,
        ).coerceIn(1, 6)

    fun setSlotsPerWithdrawPass(context: Context, slots: Int) {
        prefs(context).edit().putInt("v15_slots_per_withdraw_pass", slots.coerceIn(1, 6)).apply()
    }

    fun todayWithdrawPassesUsed(context: Context, day: String = YumaoDb.todayKey()): Int {
        val p = prefs(context)
        return if (p.getString("v15_withdraw_pass_day", "") == day) {
            p.getInt("v15_withdraw_pass_cnt", 0).coerceAtLeast(0)
        } else 0
    }

    fun incrementTodayWithdrawPassesUsed(context: Context, day: String = YumaoDb.todayKey()): Int {
        val next = todayWithdrawPassesUsed(context, day) + 1
        prefs(context).edit()
            .putString("v15_withdraw_pass_day", day)
            .putInt("v15_withdraw_pass_cnt", next)
            .apply()
        return next
    }

    fun customActionBricks(
        context: Context,
    ): List<io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ActionBrickTemplate> =
        io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LegoBlockSchedulerEngine.decodeCustomBricks(
            prefs(context).getString("v15_custom_bricks_json", null),
        )

    fun saveCustomActionBricks(
        context: Context,
        bricks: List<io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ActionBrickTemplate>,
    ) {
        val raw = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LegoBlockSchedulerEngine.encodeCustomBricks(bricks)
        prefs(context).edit().putString("v15_custom_bricks_json", raw).apply()
    }

    fun yearVisionGoals(
        context: Context,
    ): List<io.github.ccch1mneyyy.dsh_app.fish.anchor.core.YearVisionGoal> =
        io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MultiHorizonDagEngine.decodeYearVisions(
            prefs(context).getString("v15_year_visions_json", null),
            YumaoDb.todayKey().take(4),
        )

    fun saveYearVisionGoals(
        context: Context,
        goals: List<io.github.ccch1mneyyy.dsh_app.fish.anchor.core.YearVisionGoal>,
    ) {
        val raw = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MultiHorizonDagEngine.encodeYearVisions(goals)
        prefs(context).edit().putString("v15_year_visions_json", raw).apply()
    }

    fun longHorizonTracks(
        context: Context,
    ): List<io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HorizonTrackItem> =
        io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MultiHorizonDagEngine.decodeTracks(
            prefs(context).getString("v15_horizon_tracks_json", null),
            YumaoDb.todayKey(),
        )

    fun saveLongHorizonTracks(
        context: Context,
        tracks: List<io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HorizonTrackItem>,
    ) {
        val raw = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MultiHorizonDagEngine.encodeTracks(tracks)
        prefs(context).edit().putString("v15_horizon_tracks_json", raw).apply()
    }

    fun activeHorizonTrackId(context: Context): String {
        val saved = prefs(context).getString("v15_active_horizon_id", "").orEmpty().trim()
        val tracks = longHorizonTracks(context)
        if (saved.isNotEmpty() && tracks.any { it.id == saved }) return saved
        return tracks.firstOrNull { it.active }?.id ?: tracks.firstOrNull()?.id.orEmpty()
    }

    fun setActiveHorizonTrackId(context: Context, trackId: String) {
        prefs(context).edit().putString("v15_active_horizon_id", trackId.trim()).apply()
    }

    fun advanceActiveHorizonSlots(
        context: Context,
        deltaSlots: Int = 1,
        newBreakpoint10s: String = "",
    ) {
        val cur = longHorizonTracks(context)
        val activeId = activeHorizonTrackId(context)
        val updated = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MultiHorizonDagEngine.advanceTrackAndDagSlot(
            tracks = cur,
            activeTrackId = activeId,
            deltaSlots = deltaSlots,
            newBreakpoint10s = newBreakpoint10s,
        )
        saveLongHorizonTracks(context, updated)
    }

    fun lastA11ySelfHealStatus(context: Context): String =
        prefs(context).getString("v15_a11y_heal_status", "待授权离线自愈（连 Shizuku 点 1 次固化永久离线权限）").orEmpty()

    fun setLastA11ySelfHealStatus(context: Context, msg: String, nowMs: Long = System.currentTimeMillis()) {
        prefs(context).edit()
            .putString("v15_a11y_heal_status", msg.take(180))
            .putLong("v15_a11y_heal_ms", nowMs)
            .apply()
    }

    fun lastA11ySelfHealWallMs(context: Context): Long =
        prefs(context).getLong("v15_a11y_heal_ms", 0L)

    fun lastCleanupDoneVersion(context: Context): Int =
        prefs(context).getInt("v15_cleanup_version", 0)

    fun setLastCleanupDoneVersion(context: Context, ver: Int) {
        prefs(context).edit().putInt("v15_cleanup_version", ver).apply()
    }

    // ==================== V16.0.0 时之轮圣殿 + 防划走强接管 + 四层逐级规划 ====================

    fun sanctuaryMode(
        context: Context,
    ): io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode {
        val raw = prefs(context).getString("v16_sanctuary_mode", null)
        return io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode.fromCode(raw)
    }

    fun setSanctuaryMode(
        context: Context,
        mode: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SanctuaryEnforcementMode,
    ) {
        prefs(context).edit().putString("v16_sanctuary_mode", mode.code).apply()
    }

    fun sanctuaryTrialPausedUntilWallMs(context: Context): Long =
        prefs(context).getLong("v16_sanctuary_trial_paused_until_ms", 0L)

    fun setSanctuaryTrialPausedForMinutes(
        context: Context,
        minutes: Int,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val until = if (minutes <= 0) 0L else nowMs + minutes * 60_000L
        prefs(context).edit().putLong("v16_sanctuary_trial_paused_until_ms", until).apply()
    }

    fun isSanctuaryTrialPaused(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean =
        sanctuaryTrialPausedUntilWallMs(context) > nowMs

    fun mandatoryTakeoverPending(context: Context): Boolean =
        prefs(context).getBoolean("v16_mandatory_takeover_pending", false)

    fun setMandatoryTakeoverPending(context: Context, pending: Boolean) {
        prefs(context).edit().putBoolean("v16_mandatory_takeover_pending", pending).apply()
    }

    fun recentSanctuaryCardCodes(context: Context): List<String> {
        val raw = prefs(context).getString("v16_recent_sanctuary_cards", "").orEmpty()
        return raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.takeLast(4)
    }

    fun pushRecentSanctuaryCardCode(context: Context, code: String) {
        val next = (recentSanctuaryCardCodes(context) + code.trim()).filter { it.isNotEmpty() }.takeLast(4)
        prefs(context).edit().putString("v16_recent_sanctuary_cards", next.joinToString(",")).apply()
    }

    fun quarterGoals(
        context: Context,
    ): List<io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QuarterGoalItem> {
        val raw = prefs(context).getString("v16_quarter_goals_json", null)
        return io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine.decodeQuarterGoals(raw)
    }

    fun saveQuarterGoals(
        context: Context,
        list: List<io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QuarterGoalItem>,
    ) {
        val encoded = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine.encodeQuarterGoals(list)
        prefs(context).edit().putString("v16_quarter_goals_json", encoded).apply()
    }

    fun allWeekPlans(
        context: Context,
    ): Map<String, io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WeekPlanRecord> {
        val raw = prefs(context).getString("v16_week_plans_json", null)
        return io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine.decodeWeekPlans(raw)
    }

    fun weekPlanFor(
        context: Context,
        weekKey: String,
    ): io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WeekPlanRecord? = allWeekPlans(context)[weekKey]

    fun saveWeekPlan(
        context: Context,
        record: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WeekPlanRecord,
    ) {
        val map = allWeekPlans(context).toMutableMap()
        map[record.weekKey] = record
        // 最多保留最近 40 周，避免 prefs 膨胀
        val trimmed = if (map.size > 40) {
            map.keys.sorted().takeLast(40).associateWith { map[it]!! }
        } else {
            map
        }
        val encoded = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine.encodeWeekPlans(trimmed)
        prefs(context).edit().putString("v16_week_plans_json", encoded).apply()
    }

    fun allDayJournals(
        context: Context,
    ): Map<String, io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayJournalNote> {
        val raw = prefs(context).getString("v16_day_journals_json", null)
        return io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine.decodeDayJournals(raw)
    }

    fun dayJournalFor(
        context: Context,
        dayKey: String,
    ): io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayJournalNote? = allDayJournals(context)[dayKey]

    fun saveDayJournal(
        context: Context,
        note: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayJournalNote,
    ) {
        val map = allDayJournals(context).toMutableMap()
        map[note.dayKey] = note
        val trimmed = if (map.size > 90) {
            map.keys.sorted().takeLast(90).associateWith { map[it]!! }
        } else {
            map
        }
        val encoded = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine.encodeDayJournals(trimmed)
        prefs(context).edit().putString("v16_day_journals_json", encoded).apply()
    }

    // ==================== V17.0.0 DeepSeek 多模态参谋预算/熔断 + 物理动效心跳 ====================

    fun apiVisionEnabled(context: Context): Boolean =
        prefs(context).getBoolean("v17_api_vision_enabled", true)

    fun setApiVisionEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("v17_api_vision_enabled", enabled).apply()
    }

    fun apiDailyCallCount(context: Context, dayKey: String): Int =
        prefs(context).getInt("v17_api_calls_$dayKey", 0)

    fun apiDailyEstMilliCny(context: Context, dayKey: String): Int =
        prefs(context).getInt("v17_api_milli_cny_$dayKey", 0)

    fun apiLastLatencyMs(context: Context): Int =
        prefs(context).getInt("v17_api_last_latency_ms", 0)

    fun recordApiCallUsage(context: Context, dayKey: String, latencyMs: Int, estMilliCny: Int) {
        val nextCalls = apiDailyCallCount(context, dayKey) + 1
        val nextCost = apiDailyEstMilliCny(context, dayKey) + estMilliCny.coerceAtLeast(1)
        prefs(context).edit()
            .putInt("v17_api_calls_$dayKey", nextCalls)
            .putInt("v17_api_milli_cny_$dayKey", nextCost)
            .putInt("v17_api_last_latency_ms", latencyMs.coerceAtLeast(1))
            .apply()
    }

    fun apiConsecutiveFailCount(context: Context): Int =
        prefs(context).getInt("v17_api_consec_fails", 0)

    fun apiCircuitOpenUntilWallMs(context: Context): Long =
        prefs(context).getLong("v17_api_circuit_open_until_ms", 0L)

    fun recordApiFailure(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val nextFails = apiConsecutiveFailCount(context) + 1
        val ed = prefs(context).edit().putInt("v17_api_consec_fails", nextFails)
        if (nextFails >= io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DeepSeekBudgetGuard.CIRCUIT_BREAKER_FAILS) {
            ed.putLong(
                "v17_api_circuit_open_until_ms",
                nowMs + io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DeepSeekBudgetGuard.CIRCUIT_COOLDOWN_MS,
            )
        }
        ed.apply()
    }

    fun resetApiCircuit(context: Context) {
        prefs(context).edit()
            .putInt("v17_api_consec_fails", 0)
            .putLong("v17_api_circuit_open_until_ms", 0L)
            .apply()
    }

    fun lastCompiledHarvestJson(context: Context): String =
        prefs(context).getString("v17_last_compiled_harvest_json", "").orEmpty()

    fun setLastCompiledHarvestJson(context: Context, json: String) {
        prefs(context).edit().putString("v17_last_compiled_harvest_json", json).apply()
    }

    fun lastDayDigestSummary(context: Context): String =
        prefs(context).getString("v17_last_day_digest_summary", "").orEmpty()

    fun setLastDayDigestSummary(context: Context, summary: String) {
        prefs(context).edit().putString("v17_last_day_digest_summary", summary.take(200)).apply()
    }

    fun lastTomorrowFirst10s(context: Context): String =
        prefs(context).getString("v17_last_tomorrow_first10s", "").orEmpty()

    fun setLastTomorrowFirst10s(context: Context, actionText: String) {
        prefs(context).edit().putString("v17_last_tomorrow_first10s", actionText.take(120)).apply()
    }

    fun lastLiveHeartbeatWallMs(context: Context): Long =
        prefs(context).getLong("v17_last_live_heartbeat_ms", 0L)

    fun setLastLiveHeartbeatWallMs(context: Context, nowMs: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong("v17_last_live_heartbeat_ms", nowMs).apply()
    }

    // ==================== V18.0.0 统一弹窗引擎 + 桌面收拢 + 渐进连击阻尼 ====================

    fun desktopReclaimEnabled(context: Context): Boolean =
        prefs(context).getBoolean("v18_desktop_reclaim_enabled", true)

    fun setDesktopReclaimEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("v18_desktop_reclaim_enabled", enabled).apply()
    }

    fun progressiveFrictionEnabled(context: Context): Boolean =
        prefs(context).getBoolean("v18_progressive_friction_enabled", true)

    fun setProgressiveFrictionEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("v18_progressive_friction_enabled", enabled).apply()
    }

    fun frictionBaseTapCount(context: Context): Int =
        prefs(context).getInt("v18_friction_base_taps", 4).coerceIn(3, 8)

    fun setFrictionBaseTapCount(context: Context, count: Int) {
        prefs(context).edit().putInt("v18_friction_base_taps", count.coerceIn(3, 8)).apply()
    }

    fun frictionAttemptHistoryMap(context: Context): Map<String, List<Long>> =
        io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProgressiveFrictionEngine.decodeAttemptMap(
            prefs(context).getString("v18_friction_attempts_json", null),
        )

    fun saveFrictionAttemptHistoryMap(context: Context, map: Map<String, List<Long>>) {
        val raw = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProgressiveFrictionEngine.encodeAttemptMap(map)
        prefs(context).edit().putString("v18_friction_attempts_json", raw).apply()
    }

    fun pendingMidSessionCheckPkg(context: Context): String =
        prefs(context).getString("v18_mid_session_check_pkg", "").orEmpty()

    fun pendingMidSessionCheckWallMs(context: Context): Long =
        prefs(context).getLong("v18_mid_session_check_ms", 0L)

    fun setPendingMidSessionCheck(context: Context, pkg: String, dueWallMs: Long) {
        prefs(context).edit()
            .putString("v18_mid_session_check_pkg", pkg.trim())
            .putLong("v18_mid_session_check_ms", dueWallMs)
            .apply()
    }

    fun clearPendingMidSessionCheck(context: Context) {
        prefs(context).edit()
            .putString("v18_mid_session_check_pkg", "")
            .putLong("v18_mid_session_check_ms", 0L)
            .apply()
    }

    fun sanctuaryLauncherAliasEnabled(context: Context): Boolean =
        prefs(context).getBoolean("v18_sanctuary_launcher_alias", false)

    fun setSanctuaryLauncherAliasEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("v18_sanctuary_launcher_alias", enabled).apply()
    }

    fun telemetryGithubRepo(context: Context): String =
        prefs(context).getString("v181_telemetry_repo", "aozhenyu666-cmyk/fish-anchor-telemetry")
            .orEmpty()
            .ifBlank { "aozhenyu666-cmyk/fish-anchor-telemetry" }

    fun setTelemetryGithubRepo(context: Context, repo: String) {
        prefs(context).edit().putString("v181_telemetry_repo", repo.trim()).apply()
    }

    fun telemetryGithubToken(context: Context): String =
        prefs(context).getString("v181_telemetry_pat", "").orEmpty()

    fun setTelemetryGithubToken(context: Context, token: String) {
        prefs(context).edit().putString("v181_telemetry_pat", token.trim()).apply()
    }

    fun telemetryAutoPushEnabled(context: Context): Boolean =
        prefs(context).getBoolean("v181_telemetry_auto_push", true)

    fun setTelemetryAutoPushEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("v181_telemetry_auto_push", enabled).apply()
    }

    fun lastTelemetryPushWallMs(context: Context): Long =
        prefs(context).getLong("v181_telemetry_last_push_ms", 0L)

    fun setLastTelemetryPushWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("v181_telemetry_last_push_ms", wallMs).apply()
    }

    fun lastTelemetryPushStatus(context: Context): String =
        prefs(context).getString("v181_telemetry_last_status", "尚未上报（本地持续记录中）").orEmpty()
            .ifBlank { "尚未上报（本地持续记录中）" }

    fun setLastTelemetryPushStatus(context: Context, status: String) {
        prefs(context).edit().putString("v181_telemetry_last_status", status).apply()
    }

    fun acousticBridgeEnabled(context: Context): Boolean =
        prefs(context).getBoolean("v19_acoustic_bridge_enabled", true)

    fun setAcousticBridgeEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("v19_acoustic_bridge_enabled", enabled).apply()
    }

    fun lastAcousticGlobalSpeakWallMs(context: Context): Long =
        prefs(context).getLong("v19_acoustic_last_global_ms", 0L)

    fun lastAcousticKindSpeakWallMs(context: Context, kindCode: String): Long =
        prefs(context).getLong("v19_acoustic_last_kind_${kindCode.trim()}", 0L)

    fun recordAcousticSpeakTimestamp(context: Context, kindCode: String, nowMs: Long = System.currentTimeMillis()) {
        prefs(context).edit()
            .putLong("v19_acoustic_last_global_ms", nowMs)
            .putLong("v19_acoustic_last_kind_${kindCode.trim()}", nowMs)
            .apply()
    }

    // ==================== V19.1 Vision Route & 2h Spaced Recall Queue ====================

    fun apiVisionBaseUrl(context: Context): String =
        prefs(context).getString("v191_vision_base_url", "").orEmpty().trim()

    fun setApiVisionBaseUrl(context: Context, baseUrl: String) {
        prefs(context).edit().putString("v191_vision_base_url", baseUrl.trim().trimEnd('/')).apply()
    }

    fun apiVisionApiKey(context: Context): String =
        prefs(context).getString("v191_vision_api_key", "").orEmpty().trim()

    fun setApiVisionApiKey(context: Context, key: String) {
        prefs(context).edit().putString("v191_vision_api_key", key.trim()).apply()
    }

    fun apiVisionModel(context: Context): String =
        prefs(context).getString("v191_vision_model", "").orEmpty().trim()

    fun setApiVisionModel(context: Context, model: String) {
        prefs(context).edit().putString("v191_vision_model", model.trim()).apply()
    }

    fun spacedRecallQueue(
        context: Context,
    ): List<io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SpacedRecallItem> =
        io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SpacedRecallQueueEngine.decodeQueue(
            prefs(context).getString("v191_spaced_recall_queue_json", ""),
        )

    fun saveSpacedRecallQueue(
        context: Context,
        items: List<io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SpacedRecallItem>,
    ) {
        prefs(context).edit().putString(
            "v191_spaced_recall_queue_json",
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SpacedRecallQueueEngine.encodeQueue(items),
        ).apply()
    }

    // ==================== V20.0 Acoustic Indoor Gate, RikkaHub Params & 4-Dept Schedule ====================

    fun acousticIndoorOnly(context: Context): Boolean =
        prefs(context).getBoolean("v20_acoustic_indoor_only", false)

    fun setAcousticIndoorOnly(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("v20_acoustic_indoor_only", enabled).apply()
    }

    fun apiTemperature(context: Context): Float =
        prefs(context).getFloat("v20_api_temperature", 0.35f).coerceIn(0.0f, 1.5f)

    fun setApiTemperature(context: Context, temp: Float) {
        prefs(context).edit().putFloat("v20_api_temperature", temp.coerceIn(0.0f, 1.5f)).apply()
    }

    fun apiMaxContextMsgs(context: Context): Int =
        prefs(context).getInt("v20_api_max_ctx_msgs", 14).coerceIn(4, 32)

    fun setApiMaxContextMsgs(context: Context, count: Int) {
        prefs(context).edit().putInt("v20_api_max_ctx_msgs", count.coerceIn(4, 32)).apply()
    }

    fun triggeredDeptSlotsForDay(context: Context, dayKey: String): Set<String> {
        val p = prefs(context)
        if (p.getString("v20_dept_day", "") != dayKey) return emptySet()
        val raw = p.getString("v20_dept_slots_json", "").orEmpty()
        val parsed = runCatching { AnchorJson.parse(raw) as? List<*> }.getOrNull() ?: return emptySet()
        return parsed.mapNotNull { it?.toString()?.trim() }.toSet()
    }

    fun markDeptSlotTriggered(context: Context, dayKey: String, slotKey: String) {
        val next = (triggeredDeptSlotsForDay(context, dayKey) + slotKey.trim()).toList()
        prefs(context).edit()
            .putString("v20_dept_day", dayKey)
            .putString("v20_dept_slots_json", AnchorJson.encode(next))
            .apply()
    }

    // ==================== V21.0 Cross-Device Funnel Sync, Simple Flow & Evening Break ====================

    fun lastDeepTutorOnline(context: Context): Boolean =
        prefs(context).getBoolean("v21_last_deeptutor_online", false)

    fun setLastDeepTutorOnline(context: Context, online: Boolean) {
        prefs(context).edit().putBoolean("v21_last_deeptutor_online", online).apply()
    }

    fun simpleFlowModeEnabled(context: Context): Boolean =
        prefs(context).getBoolean("v21_simple_flow_mode", true)

    fun setSimpleFlowModeEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("v21_simple_flow_mode", enabled).apply()
    }

    fun lastPcVaultBrief(context: Context): String =
        prefs(context).getString("v21_pc_vault_brief", "").orEmpty()

    fun setLastPcVaultBrief(context: Context, text: String) {
        prefs(context).edit().putString("v21_pc_vault_brief", text.trim().take(420)).apply()
    }

    fun eveningGuiltFreeClaimedDay(context: Context): String =
        prefs(context).getString("v21_evening_claimed_day", "").orEmpty()

    fun setEveningGuiltFreeClaimedDay(context: Context, dayKey: String) {
        prefs(context).edit().putString("v21_evening_claimed_day", dayKey.trim()).apply()
    }

    fun eveningGuiltFreeTargetSlots(context: Context): Int =
        prefs(context).getInt("v21_evening_target_slots", 6).coerceIn(4, 12)

    fun setEveningGuiltFreeTargetSlots(context: Context, slots: Int) {
        prefs(context).edit().putInt("v21_evening_target_slots", slots.coerceIn(4, 12)).apply()
    }

    // ==================== V22.2 Strict Verification, Escalation Audio & Cognitive Warmup ====================

    fun pendingVerifyRequired(context: Context): Boolean =
        prefs(context).getBoolean("v222_pending_verify_required", false)

    fun setPendingVerifyRequired(context: Context, required: Boolean) {
        prefs(context).edit().putBoolean("v222_pending_verify_required", required).apply()
    }

    fun pendingVerifyRewardMin(context: Context): Int =
        prefs(context).getInt("v222_pending_verify_reward_min", 0).coerceIn(0, 30)

    fun setPendingVerifyRewardMin(context: Context, mins: Int) {
        prefs(context).edit().putInt("v222_pending_verify_reward_min", mins.coerceIn(0, 30)).apply()
    }

    fun consecutiveVerifyFailCount(context: Context): Int =
        prefs(context).getInt("v222_consecutive_verify_fails", 0).coerceAtLeast(0)

    fun setConsecutiveVerifyFailCount(context: Context, count: Int) {
        prefs(context).edit().putInt("v222_consecutive_verify_fails", count.coerceAtLeast(0)).apply()
    }

    fun lastWarmupDoneDay(context: Context): String =
        prefs(context).getString("v222_last_warmup_day", "").orEmpty()

    fun setLastWarmupDoneDay(context: Context, dayKey: String) {
        prefs(context).edit().putString("v222_last_warmup_day", dayKey.trim()).apply()
    }

    fun headsetPrivateCoachEnabled(context: Context): Boolean =
        prefs(context).getBoolean("v222_headset_private_coach", true)

    fun setHeadsetPrivateCoachEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("v222_headset_private_coach", enabled).apply()
    }

    // ==================== V23.0 7-Layer Personal OS, Chief-of-Staff, Rigid-Flex & Anti-Tamper ====================

    fun energyBandCode(context: Context): String =
        prefs(context).getString("v23_energy_band", "mid").orEmpty().ifBlank { "mid" }

    fun setEnergyBandCode(context: Context, code: String) {
        prefs(context).edit().putString("v23_energy_band", code.trim()).apply()
    }

    fun l0RecoveryUntilWallMs(context: Context): Long =
        prefs(context).getLong("v23_l0_recovery_until_ms", 0L)

    fun setL0RecoveryUntilWallMs(context: Context, untilMs: Long) {
        prefs(context).edit().putLong("v23_l0_recovery_until_ms", untilMs).apply()
    }

    fun lastBreakpointJson(context: Context): String =
        prefs(context).getString("v23_last_breakpoint_json", "").orEmpty()

    fun setLastBreakpointJson(context: Context, json: String) {
        prefs(context).edit().putString("v23_last_breakpoint_json", json).apply()
    }

    fun lastProductiveProgressWallMs(context: Context): Long =
        prefs(context).getLong("v23_last_progress_wall_ms", 0L)

    fun setLastProductiveProgressWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("v23_last_progress_wall_ms", wallMs).apply()
    }

    fun currentThinkingTierCode(context: Context): String =
        prefs(context).getString("v23_thinking_tier", "L0_SCAFFOLD").orEmpty().ifBlank { "L0_SCAFFOLD" }

    fun setCurrentThinkingTierCode(context: Context, tierCode: String) {
        prefs(context).edit().putString("v23_thinking_tier", tierCode.trim()).apply()
    }

    fun todayThinkingGymDoneCount(context: Context, dayKey: String = YumaoDb.todayKey()): Int {
        val p = prefs(context)
        return if (p.getString("v23_gym_day", "") == dayKey) p.getInt("v23_gym_cnt", 0) else 0
    }

    fun incrementTodayThinkingGymDoneCount(context: Context, dayKey: String = YumaoDb.todayKey()): Int {
        val next = todayThinkingGymDoneCount(context, dayKey) + 1
        prefs(context).edit().putString("v23_gym_day", dayKey).putInt("v23_gym_cnt", next).apply()
        return next
    }

    fun recentThinkingPassHistory(context: Context): List<Boolean> {
        val raw = prefs(context).getString("v23_recent_pass_hist", "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(",").mapNotNull {
            when (it.trim()) {
                "1" -> true
                "0" -> false
                else -> null
            }
        }.takeLast(8)
    }

    fun appendThinkingPassHistory(context: Context, independentPass: Boolean) {
        val next = (recentThinkingPassHistory(context) + independentPass).takeLast(6)
        val encoded = next.joinToString(",") { if (it) "1" else "0" }
        prefs(context).edit().putString("v23_recent_pass_hist", encoded).apply()
    }

    fun todayHonestStopCount(context: Context, dayKey: String = YumaoDb.todayKey()): Int {
        val p = prefs(context)
        return if (p.getString("v23_honest_day", "") == dayKey) p.getInt("v23_honest_cnt", 0) else 0
    }

    fun incrementTodayHonestStopCount(context: Context, dayKey: String = YumaoDb.todayKey()): Int {
        val next = todayHonestStopCount(context, dayKey) + 1
        prefs(context).edit().putString("v23_honest_day", dayKey).putInt("v23_honest_cnt", next).apply()
        return next
    }

    fun todayFlexUsedCount(context: Context, dayKey: String = YumaoDb.todayKey()): Int {
        val p = prefs(context)
        return if (p.getString("v23_flex_day", "") == dayKey) p.getInt("v23_flex_cnt", 0) else 0
    }

    fun incrementTodayFlexUsedCount(context: Context, dayKey: String = YumaoDb.todayKey()): Int {
        val next = todayFlexUsedCount(context, dayKey) + 1
        prefs(context).edit().putString("v23_flex_day", dayKey).putInt("v23_flex_cnt", next).apply()
        return next
    }

    fun aiUnverifiedStreakSec(context: Context): Int =
        prefs(context).getInt("v23_ai_unverified_sec", 0).coerceAtLeast(0)

    fun setAiUnverifiedStreakSec(context: Context, sec: Int) {
        prefs(context).edit().putInt("v23_ai_unverified_sec", sec.coerceAtLeast(0)).apply()
    }

    fun addAiUnverifiedStreakSec(context: Context, deltaSec: Int): Int {
        val next = (aiUnverifiedStreakSec(context) + deltaSec).coerceAtLeast(0)
        setAiUnverifiedStreakSec(context, next)
        return next
    }

    fun lastAiValveResolvedWallMs(context: Context): Long =
        prefs(context).getLong("v23_ai_valve_resolved_ms", 0L)

    fun setLastAiValveResolvedWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("v23_ai_valve_resolved_ms", wallMs).apply()
    }

    fun aiValveExtensionsUsedToday(context: Context, dayKey: String = YumaoDb.todayKey()): Int {
        val p = prefs(context)
        return if (p.getString("v23_ai_ext_day", "") == dayKey) p.getInt("v23_ai_ext_cnt", 0) else 0
    }

    fun incrementAiValveExtensionsToday(context: Context, dayKey: String = YumaoDb.todayKey()): Int {
        val next = aiValveExtensionsUsedToday(context, dayKey) + 1
        prefs(context).edit().putString("v23_ai_ext_day", dayKey).putInt("v23_ai_ext_cnt", next).apply()
        return next
    }

    fun aiDriftValveEnabled(context: Context): Boolean =
        prefs(context).getBoolean("v23_ai_drift_valve_enabled", true)

    fun setAiDriftValveEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("v23_ai_drift_valve_enabled", enabled).apply()
    }

    fun morningThinkingGateEnabled(context: Context): Boolean =
        prefs(context).getBoolean("v23_morning_thinking_gate", true)

    fun setMorningThinkingGateEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("v23_morning_thinking_gate", enabled).apply()
    }

    fun activeVerificationHandwrittenNonce(context: Context): String =
        prefs(context).getString("v23_verify_nonce", "").orEmpty()

    fun setActiveVerificationHandwrittenNonce(context: Context, nonce: String) {
        prefs(context).edit().putString("v23_verify_nonce", nonce.trim()).apply()
    }

    fun activeSliceProofSpec(context: Context): String =
        prefs(context).getString("v23_slice_proof_spec", "").orEmpty()

    fun setActiveSliceProofSpec(context: Context, spec: String) {
        prefs(context).edit().putString("v23_slice_proof_spec", spec.trim().take(60)).apply()
    }

    fun maintenanceWindowUntilWallMs(context: Context): Long =
        prefs(context).getLong("v23_maintenance_until_ms", 0L)

    fun setMaintenanceWindowUntilWallMs(context: Context, untilMs: Long) {
        prefs(context).edit().putLong("v23_maintenance_until_ms", untilMs).apply()
    }

    fun isMaintenanceWindowActive(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean =
        maintenanceWindowUntilWallMs(context) > nowMs

    fun activeMaintenanceChallenge24(context: Context): String =
        prefs(context).getString("v23_maint_challenge_24", "").orEmpty()

    fun setActiveMaintenanceChallenge24(context: Context, code: String) {
        prefs(context).edit().putString("v23_maint_challenge_24", code.trim()).apply()
    }

    fun pendingDelayedUnlockWallMs(context: Context): Long =
        prefs(context).getLong("v23_pending_delayed_unlock_ms", 0L)

    fun setPendingDelayedUnlockWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("v23_pending_delayed_unlock_ms", wallMs).apply()
    }

    // ==================== V24.0 夜间双段收敛、暂停/刷题限额、防绕过与六大 Skill 掌握度 ====================

    fun nightCurfewPolicy(
        context: Context,
    ): io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewPolicy =
        io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewPolicy.decode(
            prefs(context).getString("v24_night_curfew_policy_json", null),
        )

    fun saveNightCurfewPolicy(
        context: Context,
        policy: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewPolicy,
    ) {
        prefs(context).edit().putString(
            "v24_night_curfew_policy_json",
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NightCurfewPolicy.encode(policy),
        ).apply()
    }

    fun todayTrialPauseCount(context: Context, dayKey: String = YumaoDb.todayKey()): Int {
        val p = prefs(context)
        return if (p.getString("v24_trial_pause_day", "") == dayKey) p.getInt("v24_trial_pause_cnt", 0) else 0
    }

    fun incrementTodayTrialPauseCount(
        context: Context,
        dayKey: String = YumaoDb.todayKey(),
        nowMs: Long = System.currentTimeMillis(),
    ): Int {
        val next = todayTrialPauseCount(context, dayKey) + 1
        prefs(context).edit()
            .putString("v24_trial_pause_day", dayKey)
            .putInt("v24_trial_pause_cnt", next)
            .putLong("v24_last_trial_pause_ms", nowMs)
            .apply()
        return next
    }

    fun lastTrialPauseWallMs(context: Context): Long =
        prefs(context).getLong("v24_last_trial_pause_ms", 0L)

    fun todayTier2PassCount(context: Context, dayKey: String = YumaoDb.todayKey()): Int {
        val p = prefs(context)
        return if (p.getString("v24_t2_pass_day", "") == dayKey) p.getInt("v24_t2_pass_cnt", 0) else 0
    }

    fun incrementTodayTier2PassCount(context: Context, dayKey: String = YumaoDb.todayKey()): Int {
        val next = todayTier2PassCount(context, dayKey) + 1
        prefs(context).edit().putString("v24_t2_pass_day", dayKey).putInt("v24_t2_pass_cnt", next).apply()
        return next
    }

    fun todayWindDownErrandCount(context: Context, dayKey: String = YumaoDb.todayKey()): Int {
        val p = prefs(context)
        return if (p.getString("v24_wd_errand_day", "") == dayKey) p.getInt("v24_wd_errand_cnt", 0) else 0
    }

    fun incrementTodayWindDownErrandCount(context: Context, dayKey: String = YumaoDb.todayKey()): Int {
        val next = todayWindDownErrandCount(context, dayKey) + 1
        prefs(context).edit().putString("v24_wd_errand_day", dayKey).putInt("v24_wd_errand_cnt", next).apply()
        return next
    }

    fun lastTier2AppPassEndMs(context: Context, pkg: String): Long =
        prefs(context).getLong("v24_t2_end_${pkg.trim().hashCode()}", 0L)

    fun setLastTier2AppPassEndMs(context: Context, pkg: String, endWallMs: Long) {
        prefs(context).edit().putLong("v24_t2_end_${pkg.trim().hashCode()}", endWallMs).apply()
    }

    fun wave2ExtensionsUsedForPass(context: Context): Int =
        prefs(context).getInt("v24_wave2_ext_used", 0).coerceAtLeast(0)

    fun setWave2ExtensionsUsedForPass(context: Context, count: Int) {
        prefs(context).edit().putInt("v24_wave2_ext_used", count.coerceAtLeast(0)).apply()
    }

    fun geminiWindDownUsedSec(context: Context, dayKey: String = YumaoDb.todayKey()): Int {
        val p = prefs(context)
        return if (p.getString("v24_gem_wd_day", "") == dayKey) p.getInt("v24_gem_wd_sec", 0) else 0
    }

    fun addGeminiWindDownUsedSec(context: Context, deltaSec: Int, dayKey: String = YumaoDb.todayKey()): Int {
        val next = (geminiWindDownUsedSec(context, dayKey) + deltaSec).coerceAtLeast(0)
        prefs(context).edit().putString("v24_gem_wd_day", dayKey).putInt("v24_gem_wd_sec", next).apply()
        return next
    }

    fun geminiCurfewUsedSec(context: Context, dayKey: String = YumaoDb.todayKey()): Int {
        val p = prefs(context)
        return if (p.getString("v24_gem_cf_day", "") == dayKey) p.getInt("v24_gem_cf_sec", 0) else 0
    }

    fun addGeminiCurfewUsedSec(context: Context, deltaSec: Int, dayKey: String = YumaoDb.todayKey()): Int {
        val next = (geminiCurfewUsedSec(context, dayKey) + deltaSec).coerceAtLeast(0)
        prefs(context).edit().putString("v24_gem_cf_day", dayKey).putInt("v24_gem_cf_sec", next).apply()
        return next
    }

    fun wechatCurfewUsedSec(context: Context, dayKey: String = YumaoDb.todayKey()): Int {
        val p = prefs(context)
        return if (p.getString("v24_wx_cf_day", "") == dayKey) p.getInt("v24_wx_cf_sec", 0) else 0
    }

    fun addWechatCurfewUsedSec(context: Context, deltaSec: Int, dayKey: String = YumaoDb.todayKey()): Int {
        val next = (wechatCurfewUsedSec(context, dayKey) + deltaSec).coerceAtLeast(0)
        prefs(context).edit().putString("v24_wx_cf_day", dayKey).putInt("v24_wx_cf_sec", next).apply()
        return next
    }

    fun geminiRescueGraceUntilMs(context: Context): Long =
        prefs(context).getLong("v24_gem_rescue_grace_until_ms", 0L)

    fun setGeminiRescueGraceUntilMs(context: Context, untilMs: Long) {
        prefs(context).edit().putLong("v24_gem_rescue_grace_until_ms", untilMs).apply()
    }

    fun skillMasteryStatsMap(context: Context): Map<String, Pair<Int, Int>> {
        val raw = prefs(context).getString("v24_skill_mastery_json", null).orEmpty()
        if (raw.isBlank()) return emptyMap()
        val parsed = runCatching {
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson.parse(raw) as? Map<*, *>
        }.getOrNull() ?: return emptyMap()
        val out = LinkedHashMap<String, Pair<Int, Int>>()
        for ((k, v) in parsed) {
            val code = k?.toString()?.trim().orEmpty()
            val m = v as? Map<*, *> ?: continue
            val total = (m["total"] as? Number)?.toInt() ?: 0
            val indep = (m["indep"] as? Number)?.toInt() ?: 0
            if (code.isNotEmpty()) out[code] = total to indep
        }
        return out
    }

    fun recordSkillPractice(context: Context, skillCode: String, independentPass: Boolean) {
        val cur = skillMasteryStatsMap(context).toMutableMap()
        val prev = cur[skillCode] ?: (0 to 0)
        cur[skillCode] = (prev.first + 1) to (prev.second + if (independentPass) 1 else 0)
        val encoded = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson.encode(
            cur.mapValues { (_, pair) -> mapOf("total" to pair.first, "indep" to pair.second) },
        )
        prefs(context).edit().putString("v24_skill_mastery_json", encoded).apply()
    }

    // ==================== V25.0 Proactive Rhythm Tracker ====================

    fun proactiveRhythmEnabled(context: Context): Boolean =
        prefs(context).getBoolean("v25_proactive_rhythm_enabled", true)

    fun setProactiveRhythmEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("v25_proactive_rhythm_enabled", enabled).apply()
    }

    fun lastProactiveRhythmWallMs(context: Context): Long =
        prefs(context).getLong("v25_last_proactive_rhythm_ms", 0L)

    fun setLastProactiveRhythmWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("v25_last_proactive_rhythm_ms", wallMs).apply()
    }

    fun todayProactiveRhythmCount(context: Context, dayKey: String = YumaoDb.todayKey()): Int {
        val p = prefs(context)
        return if (p.getString("v25_proactive_day", "") == dayKey) p.getInt("v25_proactive_cnt", 0) else 0
    }

    fun incrementTodayProactiveRhythmCount(context: Context, dayKey: String = YumaoDb.todayKey(), nowMs: Long = System.currentTimeMillis()): Int {
        val next = todayProactiveRhythmCount(context, dayKey) + 1
        prefs(context).edit()
            .putString("v25_proactive_day", dayKey)
            .putInt("v25_proactive_cnt", next)
            .putLong("v25_last_proactive_rhythm_ms", nowMs)
            .apply()
        return next
    }

    fun lastSyncedPcQuizId(context: Context): Int =
        prefs(context).getInt("pc_quiz_sync_cursor_id", 0)

    fun setLastSyncedPcQuizId(context: Context, sinceId: Int, totalOnPc: Int) {
        prefs(context).edit()
            .putInt("pc_quiz_sync_cursor_id", sinceId.coerceAtLeast(0))
            .putInt("pc_quiz_total_on_pc", totalOnPc.coerceAtLeast(0))
            .apply()
    }

    fun lastKnownPcQuizTotal(context: Context): Int =
        prefs(context).getInt("pc_quiz_total_on_pc", 0)

    fun lastPcWarmupDoneToday(context: Context, dayKey: String = YumaoDb.todayKey()): Boolean {
        val p = prefs(context)
        return p.getString("pc_warmup_done_day", "").orEmpty() == dayKey &&
            p.getBoolean("pc_warmup_done_flag", false)
    }

    fun setLastPcWarmupDoneToday(context: Context, done: Boolean, dayKey: String = YumaoDb.todayKey()) {
        prefs(context).edit()
            .putString("pc_warmup_done_day", dayKey)
            .putBoolean("pc_warmup_done_flag", done)
            .apply()
    }

    fun todayThinkingGraphCounts(context: Context, dayKey: String = YumaoDb.todayKey()): Map<String, Int> {
        val p = prefs(context)
        val storedDay = p.getString("v265_tg_counts_day", "").orEmpty()
        val keys = listOf("M1", "M2", "M3", "M4", "M5", "M6")
        if (storedDay != dayKey) {
            return keys.associateWith { 0 }
        }
        return keys.associateWith { code -> p.getInt("v265_tg_cnt_$code", 0).coerceAtLeast(0) }
    }

    fun incrementThinkingGraphCount(
        context: Context,
        moveCode: String,
        dayKey: String = YumaoDb.todayKey(),
    ): Map<String, Int> {
        val code = moveCode.trim().uppercase().takeIf { it in listOf("M1", "M2", "M3", "M4", "M5", "M6") } ?: "M1"
        val cur = todayThinkingGraphCounts(context, dayKey).toMutableMap()
        cur[code] = (cur[code] ?: 0) + 1
        val ed = prefs(context).edit().putString("v265_tg_counts_day", dayKey)
        cur.forEach { (k, v) -> ed.putInt("v265_tg_cnt_$k", v) }
        ed.apply()
        return cur
    }

    fun lastHeadsetCoachSpokenWallMs(context: Context): Long =
        prefs(context).getLong("v266_last_headset_coach_ms", 0L)

    fun setLastHeadsetCoachSpokenWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("v266_last_headset_coach_ms", wallMs).apply()
    }

    // ==================== V26.9.0 Gemini Live-vs-Text Quota, Global Governor & 4-Track Verify ====================

    fun geminiTextQuotaGuardEnabled(context: Context): Boolean =
        prefs(context).getBoolean("v269_gemini_text_quota_guard_on", true)

    fun setGeminiTextQuotaGuardEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("v269_gemini_text_quota_guard_on", enabled).apply()
    }

    fun geminiLiveToTextRatio(context: Context): Int =
        prefs(context).getInt("v269_gemini_live_to_text_ratio", 5).coerceIn(3, 10)

    fun setGeminiLiveToTextRatio(context: Context, ratio: Int) {
        val safe = when {
            ratio >= 8 -> 10
            ratio >= 4 -> 5
            else -> 3
        }
        prefs(context).edit().putInt("v269_gemini_live_to_text_ratio", safe).apply()
    }

    fun lastGlobalProactiveWallMs(context: Context): Long =
        prefs(context).getLong("v269_last_global_proactive_ms", 0L)

    fun todayGlobalProactiveCount(context: Context, dayKey: String = YumaoDb.todayKey()): Int {
        val p = prefs(context)
        return if (p.getString("v269_global_proactive_day", "") == dayKey) {
            p.getInt("v269_global_proactive_cnt", 0).coerceAtLeast(0)
        } else 0
    }

    fun lastGlobalProactiveSummary(context: Context): String =
        prefs(context).getString("v269_last_global_proactive_summary", "").orEmpty()

    fun lastGlobalProactiveSource(context: Context): String =
        prefs(context).getString("v269_last_global_proactive_source", "").orEmpty()

    fun recordGlobalProactiveFire(
        context: Context,
        dayKey: String = YumaoDb.todayKey(),
        nowWallMs: Long = System.currentTimeMillis(),
        sourceTag: String,
        summary: String,
    ): Int {
        val next = todayGlobalProactiveCount(context, dayKey) + 1
        prefs(context).edit()
            .putString("v269_global_proactive_day", dayKey)
            .putInt("v269_global_proactive_cnt", next)
            .putLong("v269_last_global_proactive_ms", nowWallMs)
            .putString("v269_last_global_proactive_source", sourceTag.take(36))
            .putString("v269_last_global_proactive_summary", summary.take(80))
            .apply()
        return next
    }

    fun globalSchedulerMutedUntilWallMs(context: Context): Long =
        prefs(context).getLong("v269_global_scheduler_muted_until_ms", 0L)

    fun setGlobalSchedulerMutedUntilWallMs(context: Context, untilWallMs: Long) {
        prefs(context).edit().putLong("v269_global_scheduler_muted_until_ms", untilWallMs.coerceAtLeast(0L)).apply()
    }

    fun resetGlobalProactiveCooldown(context: Context) {
        prefs(context).edit()
            .putLong("v269_last_global_proactive_ms", 0L)
            .putLong("v269_global_scheduler_muted_until_ms", 0L)
            .apply()
    }

    fun todayVerificationTrackCounts(context: Context, dayKey: String = YumaoDb.todayKey()): Map<String, Int> {
        val p = prefs(context)
        val keys = listOf("exec", "understand", "independent", "transfer")
        if (p.getString("v269_verify_tracks_day", "") != dayKey) {
            return keys.associateWith { 0 }
        }
        return keys.associateWith { code -> p.getInt("v269_verify_track_$code", 0).coerceAtLeast(0) }
    }

    fun recordVerificationTrackCount(
        context: Context,
        dayKey: String = YumaoDb.todayKey(),
        trackCode: String,
    ): Map<String, Int> {
        val clean = trackCode.trim().lowercase().takeIf {
            it in listOf("exec", "understand", "independent", "transfer")
        } ?: "exec"
        val cur = todayVerificationTrackCounts(context, dayKey).toMutableMap()
        cur[clean] = (cur[clean] ?: 0) + 1
        val ed = prefs(context).edit().putString("v269_verify_tracks_day", dayKey)
        cur.forEach { (k, v) -> ed.putInt("v269_verify_track_$k", v) }
        ed.apply()
        return cur
    }

    // ==================== V26.9.6 Draft-to-Live Baton Helpers ====================

    fun continuousGeminiTextStreakSec(context: Context): Int =
        prefs(context).getInt("v2696_gemini_draft_streak_sec", 0).coerceAtLeast(0)

    fun addContinuousGeminiTextStreakSec(context: Context, deltaSec: Int): Int {
        val next = (continuousGeminiTextStreakSec(context) + deltaSec.coerceAtLeast(0)).coerceAtLeast(0)
        prefs(context).edit().putInt("v2696_gemini_draft_streak_sec", next).apply()
        return next
    }

    fun resetContinuousGeminiTextStreakSec(context: Context) {
        prefs(context).edit().putInt("v2696_gemini_draft_streak_sec", 0).apply()
    }

    fun lastDraftSoftNudgeWallMs(context: Context): Long =
        prefs(context).getLong("v2696_last_draft_soft_nudge_ms", 0L)

    fun setLastDraftSoftNudgeWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("v2696_last_draft_soft_nudge_ms", wallMs.coerceAtLeast(0L)).apply()
    }

    // ==================== V26.9.8 Safety Escapes & Quiz Sprint Persistence ====================

    private const val KEY_ANTI_UNINSTALL_ENABLED = "anti_uninstall_enabled"
    private const val KEY_SYSTEM_TOOLS_ALWAYS_EXEMPT = "system_tools_always_exempt"
    private const val KEY_QUIZ_SPRINT_DRAFT_JSON = "quiz_sprint_draft_json"

    fun antiUninstallEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ANTI_UNINSTALL_ENABLED, false)

    fun setAntiUninstallEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ANTI_UNINSTALL_ENABLED, enabled).apply()
    }

    fun antiUninstallBrakeReadyAtWallMs(context: Context): Long =
        prefs(context).getLong("anti_uninstall_brake_ready_at_ms", 0L)

    fun setAntiUninstallBrakeReadyAtWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("anti_uninstall_brake_ready_at_ms", wallMs.coerceAtLeast(0L)).apply()
    }

    fun pingPongDraftJson(context: Context): String =
        prefs(context).getString("v26106_ping_pong_draft_json", "").orEmpty()

    fun setPingPongDraftJson(context: Context, json: String) {
        prefs(context).edit().putString("v26106_ping_pong_draft_json", json.take(4_000)).apply()
    }

    fun systemToolsAlwaysExempt(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SYSTEM_TOOLS_ALWAYS_EXEMPT, true)

    fun setSystemToolsAlwaysExempt(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SYSTEM_TOOLS_ALWAYS_EXEMPT, enabled).apply()
    }

    fun quizSprintDraftJson(context: Context): String =
        prefs(context).getString(KEY_QUIZ_SPRINT_DRAFT_JSON, "").orEmpty()

    fun setQuizSprintDraftJson(context: Context, json: String) {
        prefs(context).edit().putString(KEY_QUIZ_SPRINT_DRAFT_JSON, json).apply()
    }

    // ==================== V26.9.9 Persistent Proactive, Reply Wait & Mission Tunnel ====================

    private const val KEY_PERSISTENT_PROACTIVE_ON = "v2699_persistent_proactive_on"
    private const val KEY_REPLY_WAIT_EXT_ROUND = "v2699_reply_wait_ext_round"
    private const val KEY_MISSION_CHANNEL_CODE = "v2699_mission_channel_code"
    private const val KEY_MISSION_CUSTOM_PKGS = "v2699_mission_custom_pkgs"
    private const val KEY_MISSION_UNTIL_MS = "v2699_mission_until_ms"

    fun persistentProactiveEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PERSISTENT_PROACTIVE_ON, true)

    fun setPersistentProactiveEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_PERSISTENT_PROACTIVE_ON, enabled).apply()
    }

    fun replyWaitExtUsedInRound(context: Context): Int =
        prefs(context).getInt(KEY_REPLY_WAIT_EXT_ROUND, 0).coerceAtLeast(0)

    fun incrementReplyWaitExtUsedInRound(context: Context): Int {
        val next = replyWaitExtUsedInRound(context) + 1
        prefs(context).edit().putInt(KEY_REPLY_WAIT_EXT_ROUND, next).apply()
        return next
    }

    fun resetReplyWaitExtUsedInRound(context: Context) {
        prefs(context).edit().putInt(KEY_REPLY_WAIT_EXT_ROUND, 0).apply()
    }

    fun activeMissionChannelCode(context: Context): String =
        prefs(context).getString(KEY_MISSION_CHANNEL_CODE, "open_study").orEmpty().ifBlank { "open_study" }

    fun activeMissionCustomPkgs(context: Context): Set<String> =
        prefs(context).getString(KEY_MISSION_CUSTOM_PKGS, "").orEmpty()
            .split(',', ';', '\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

    fun activeMissionUntilWallMs(context: Context): Long =
        prefs(context).getLong(KEY_MISSION_UNTIL_MS, 0L)

    fun setActiveMissionTunnel(
        context: Context,
        channelCode: String,
        customPkgs: Collection<String> = emptyList(),
        untilWallMs: Long,
    ) {
        prefs(context).edit()
            .putString(KEY_MISSION_CHANNEL_CODE, channelCode.trim().ifBlank { "open_study" })
            .putString(KEY_MISSION_CUSTOM_PKGS, customPkgs.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(","))
            .putLong(KEY_MISSION_UNTIL_MS, untilWallMs.coerceAtLeast(0L))
            .apply()
    }

    fun clearActiveMissionTunnel(context: Context) {
        prefs(context).edit()
            .putString(KEY_MISSION_CHANNEL_CODE, "open_study")
            .putString(KEY_MISSION_CUSTOM_PKGS, "")
            .putLong(KEY_MISSION_UNTIL_MS, 0L)
            .apply()
    }

    fun scoutingPulsesUsedToday(context: Context, dayKey: String = YumaoDb.todayKey()): Int {
        val p = prefs(context)
        return if (p.getString("v26106_scouting_day", "") == dayKey) {
            p.getInt("v26106_scouting_used", 0).coerceAtLeast(0)
        } else 0
    }

    fun incrementScoutingPulsesUsedToday(
        context: Context,
        delta: Int = 1,
        dayKey: String = YumaoDb.todayKey(),
    ): Int {
        val safeDelta = delta.coerceAtLeast(1)
        val next = (scoutingPulsesUsedToday(context, dayKey) + safeDelta).coerceAtMost(50)
        prefs(context).edit()
            .putString("v26106_scouting_day", dayKey)
            .putInt("v26106_scouting_used", next)
            .apply()
        return next
    }

    fun scoutingNextAllowedWallMs(context: Context): Long =
        prefs(context).getLong("v26106_scouting_next_wall_ms", 0L)

    fun setScoutingNextAllowedWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("v26106_scouting_next_wall_ms", wallMs.coerceAtLeast(0L)).apply()
    }

    fun activeScoutingKeyword(context: Context): String =
        prefs(context).getString("v26106_scouting_kw", "").orEmpty()

    fun setActiveScoutingKeyword(context: Context, keyword: String) {
        prefs(context).edit().putString("v26106_scouting_kw", keyword.trim().take(60)).apply()
    }

    // ==================== V26.10.7 Morning Metacognition, Anti-Bypass Health & Daily Autostart ====================

    fun morningRitualConfig(
        context: Context,
    ): io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MorningRitualConfig =
        io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MorningRitualConfig.decode(
            prefs(context).getString("v26107_morning_ritual_cfg_json", null),
        )

    fun saveMorningRitualConfig(
        context: Context,
        config: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MorningRitualConfig,
    ) {
        prefs(context).edit().putString(
            "v26107_morning_ritual_cfg_json",
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MorningRitualConfig.encode(config),
        ).apply()
    }

    fun morningRitualDoneLogicalDay(context: Context): String =
        prefs(context).getString("v26107_morning_ritual_done_day", "").orEmpty()

    fun markMorningRitualDoneToday(context: Context, logicalDay: String) {
        prefs(context).edit().putString("v26107_morning_ritual_done_day", logicalDay).apply()
    }

    fun lastMorningRitualPromptWallMs(context: Context): Long =
        prefs(context).getLong("v26107_morning_ritual_prompt_ms", 0L)

    fun setLastMorningRitualPromptWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("v26107_morning_ritual_prompt_ms", wallMs.coerceAtLeast(0L)).apply()
    }

    fun lastMorningPhotoSha256(context: Context): String =
        prefs(context).getString("v26107_morning_photo_sha256", "").orEmpty()

    fun setLastMorningPhotoSha256(context: Context, sha: String) {
        prefs(context).edit().putString("v26107_morning_photo_sha256", sha.trim().take(128)).apply()
    }

    fun antiBypassDisabledSinceWallMs(context: Context): Long =
        prefs(context).getLong("v26107_antibypass_off_since_ms", 0L)

    fun setAntiBypassDisabledSinceWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("v26107_antibypass_off_since_ms", wallMs.coerceAtLeast(0L)).apply()
    }

    fun lastAntiBypassReminderWallMs(context: Context): Long =
        prefs(context).getLong("v26107_antibypass_last_remind_ms", 0L)

    fun setLastAntiBypassReminderWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("v26107_antibypass_last_remind_ms", wallMs.coerceAtLeast(0L)).apply()
    }

    fun lastDailyAutostartRefreshDay(context: Context): String =
        prefs(context).getString("v26107_daily_autostart_day", "").orEmpty()

    fun lastDailyAutostartRefreshWallMs(context: Context): Long =
        prefs(context).getLong("v26107_daily_autostart_ms", 0L)

    fun lastDailyAutostartRefreshSummary(context: Context): String =
        prefs(context).getString("v26107_daily_autostart_summary", "").orEmpty()

    fun recordDailyAutostartRefresh(
        context: Context,
        logicalDay: String,
        wallMs: Long,
        summary: String,
    ) {
        prefs(context).edit()
            .putString("v26107_daily_autostart_day", logicalDay)
            .putLong("v26107_daily_autostart_ms", wallMs.coerceAtLeast(0L))
            .putString("v26107_daily_autostart_summary", summary.take(240))
            .apply()
    }

    // ==================== V26.10.8 Logic Chains & Strict Vision Camera ====================

    fun todayEmergencyRelaxCount(context: Context, dayKey: String = YumaoDb.todayKey()): Int {
        val p = prefs(context)
        return if (p.getString("v26108_relax_day", "") == dayKey) {
            p.getInt("v26108_relax_count", 0).coerceAtLeast(0)
        } else 0
    }

    fun lastEmergencyRelaxWallMs(context: Context): Long =
        prefs(context).getLong("v26108_relax_last_ms", 0L)

    fun recordEmergencyRelaxUsed(
        context: Context,
        dayKey: String = YumaoDb.todayKey(),
        nowWallMs: Long = System.currentTimeMillis(),
    ) {
        val next = todayEmergencyRelaxCount(context, dayKey) + 1
        prefs(context).edit()
            .putString("v26108_relax_day", dayKey)
            .putInt("v26108_relax_count", next)
            .putLong("v26108_relax_last_ms", nowWallMs.coerceAtLeast(0L))
            .apply()
    }

    fun strictVisionCameraEnabled(context: Context): Boolean =
        prefs(context).getBoolean("v26108_strict_vision_cam", false)

    fun setStrictVisionCameraEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("v26108_strict_vision_cam", enabled).apply()
    }

    fun lastStrictVisionAlertWallMs(context: Context): Long =
        prefs(context).getLong("v26108_strict_vision_alert_ms", 0L)

    fun setLastStrictVisionAlertWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("v26108_strict_vision_alert_ms", wallMs.coerceAtLeast(0L)).apply()
    }

    fun lastShizukuOfflineBootAlertWallMs(context: Context): Long =
        prefs(context).getLong("v26108_shizuku_offline_alert_ms", 0L)

    fun setLastShizukuOfflineBootAlertWallMs(context: Context, wallMs: Long) {
        prefs(context).edit().putLong("v26108_shizuku_offline_alert_ms", wallMs.coerceAtLeast(0L)).apply()
    }

    // ==================== V26.10.9 Micro-Ping 10m Bank & WeChat/BOSS Intel Aggregator ====================

    fun microPing10mEnabled(context: Context): Boolean =
        prefs(context).getBoolean("v26109_micro_ping_10m_on", true)

    fun setMicroPing10mEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("v26109_micro_ping_10m_on", enabled).apply()
    }

    fun microPingHourlyEarnedCount(context: Context, hourBucket: String): Int {
        val p = prefs(context)
        return if (p.getString("v26109_mp_hour_bucket", "") == hourBucket) {
            p.getInt("v26109_mp_hour_count", 0).coerceAtLeast(0)
        } else 0
    }

    fun recordMicroPingEarned(
        context: Context,
        hourBucket: String,
        newCount: Int,
        nowWallMs: Long,
    ) {
        prefs(context).edit()
            .putString("v26109_mp_hour_bucket", hourBucket)
            .putInt("v26109_mp_hour_count", newCount.coerceAtLeast(0))
            .putLong("v26109_mp_last_earned_ms", nowWallMs.coerceAtLeast(0L))
            .apply()
    }

    fun lastMicroPingEarnedWallMs(context: Context): Long =
        prefs(context).getLong("v26109_mp_last_earned_ms", 0L)

    fun recentMicroPingReplies(context: Context): List<String> {
        val raw = prefs(context).getString("v26109_mp_recent_replies_json", null) ?: return emptyList()
        val parsed = runCatching { AnchorJson.parse(raw) as? List<*> }.getOrNull() ?: return emptyList()
        return parsed.mapNotNull { it as? String }.filter { it.isNotBlank() }
    }

    fun pushRecentMicroPingReply(context: Context, reply: String) {
        val clean = reply.trim()
        if (clean.isEmpty()) return
        val next = (recentMicroPingReplies(context) + clean).takeLast(6)
        prefs(context).edit().putString("v26109_mp_recent_replies_json", AnchorJson.encode(next)).apply()
    }

    fun aggregatedNotifInboxJson(context: Context): String =
        prefs(context).getString("v26109_notif_inbox_json", "").orEmpty()

    fun setAggregatedNotifInboxJson(context: Context, json: String) {
        prefs(context).edit().putString("v26109_notif_inbox_json", json).apply()
    }

    fun intelVipKeywords(context: Context): List<String> =
        prefs(context).getString("v26109_intel_vip_csv", "").orEmpty()
            .split(',', '，', ';', '；', '\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    fun setIntelVipKeywords(context: Context, rawCsv: String) {
        prefs(context).edit().putString("v26109_intel_vip_csv", rawCsv.trim().take(240)).apply()
    }

    // ==================== V26.10.10 Daily KPIs, Synced Vault Cards & Coach Widgets ====================

    fun dailyResumesSent(context: Context, dayKey: String = YumaoDb.todayKey()): Int {
        val p = prefs(context)
        return if (p.getString("v261010_kpi_day", "") == dayKey) {
            p.getInt("v261010_kpi_resumes", 0).coerceAtLeast(0)
        } else 0
    }

    fun addDailyResumesSent(context: Context, delta: Int, dayKey: String = YumaoDb.todayKey()): Int {
        val next = (dailyResumesSent(context, dayKey) + delta).coerceIn(0, 99)
        prefs(context).edit()
            .putString("v261010_kpi_day", dayKey)
            .putInt("v261010_kpi_resumes", next)
            .apply()
        return next
    }

    fun dailyResumesTarget(context: Context): Int =
        prefs(context).getInt("v261010_kpi_resumes_target", DailyKpiAndVaultEngine.DEFAULT_RESUMES_TARGET).coerceIn(1, 50)

    fun setDailyResumesTarget(context: Context, target: Int) {
        prefs(context).edit().putInt("v261010_kpi_resumes_target", target.coerceIn(1, 50)).apply()
    }

    fun dailyManualStudyMin(context: Context, dayKey: String = YumaoDb.todayKey()): Int {
        val p = prefs(context)
        return if (p.getString("v261010_kpi_day", "") == dayKey) {
            p.getInt("v261010_kpi_study_manual_min", 0).coerceAtLeast(0)
        } else 0
    }

    fun addDailyManualStudyMin(context: Context, deltaMin: Int, dayKey: String = YumaoDb.todayKey()): Int {
        val next = (dailyManualStudyMin(context, dayKey) + deltaMin).coerceIn(0, 600)
        prefs(context).edit()
            .putString("v261010_kpi_day", dayKey)
            .putInt("v261010_kpi_study_manual_min", next)
            .apply()
        return next
    }

    fun dailyStudyTargetMin(context: Context): Int =
        prefs(context).getInt("v261010_kpi_study_target_min", DailyKpiAndVaultEngine.DEFAULT_STUDY_TARGET_MIN).coerceIn(30, 480)

    fun dailyQuestionsSolved(context: Context, dayKey: String = YumaoDb.todayKey()): Int {
        val p = prefs(context)
        return if (p.getString("v261010_kpi_day", "") == dayKey) {
            p.getInt("v261010_kpi_questions", 0).coerceAtLeast(0)
        } else 0
    }

    fun addDailyQuestionsSolved(context: Context, delta: Int, dayKey: String = YumaoDb.todayKey()): Int {
        val next = (dailyQuestionsSolved(context, dayKey) + delta).coerceIn(0, 500)
        prefs(context).edit()
            .putString("v261010_kpi_day", dayKey)
            .putInt("v261010_kpi_questions", next)
            .apply()
        return next
    }

    fun dailyQuestionsTarget(context: Context): Int =
        prefs(context).getInt("v261010_kpi_questions_target", DailyKpiAndVaultEngine.DEFAULT_QUESTIONS_TARGET).coerceIn(5, 200)

    fun buildDailyKpiSnapshot(
        context: Context,
        autoStudyMin: Int,
        liveMin: Int,
        dayKey: String = YumaoDb.todayKey(),
    ): DailyKpiSnapshot {
        val manualMin = dailyManualStudyMin(context, dayKey)
        val todayPings = microPingHourlyEarnedCount(context, MicroPingCheckinEngine.hourBucketKey())
        return DailyKpiSnapshot(
            day = dayKey,
            resumesSent = dailyResumesSent(context, dayKey),
            resumesTarget = dailyResumesTarget(context),
            studyMin = (autoStudyMin.coerceAtLeast(0) + manualMin).coerceAtLeast(0),
            studyTargetMin = dailyStudyTargetMin(context),
            questionsSolved = dailyQuestionsSolved(context, dayKey),
            questionsTarget = dailyQuestionsTarget(context),
            liveMin = liveMin.coerceAtLeast(0),
            liveTargetMin = DailyKpiAndVaultEngine.DEFAULT_LIVE_TARGET_MIN,
            microPingsDone = todayPings,
        )
    }

    fun cachedVaultCardsJson(context: Context): String =
        prefs(context).getString("v261010_vault_cards_json", "").orEmpty()

    fun setCachedVaultCardsJson(context: Context, json: String) {
        prefs(context).edit().putString("v261010_vault_cards_json", json.take(12_000)).apply()
    }

    fun coachWidgetsMap(context: Context): Map<Long, List<CoachWidgetCard>> {
        val raw = prefs(context).getString("v261010_coach_widgets_map", "").orEmpty()
        if (raw.isBlank()) return emptyMap()
        val parsed = runCatching { AnchorJson.parse(raw) as? Map<*, *> }.getOrNull() ?: return emptyMap()
        val out = LinkedHashMap<Long, List<CoachWidgetCard>>()
        for ((k, v) in parsed) {
            val id = k?.toString()?.toLongOrNull() ?: continue
            val list = (v as? List<*>)?.let { CoachWidgetEngine.parseWidgetsFromMapList(it) }.orEmpty()
            if (list.isNotEmpty()) out[id] = list
        }
        return out
    }

    fun coachWidgetsForMessage(context: Context, msgId: Long): List<CoachWidgetCard> =
        coachWidgetsMap(context)[msgId].orEmpty()

    fun saveCoachWidgetsForMessage(context: Context, msgId: Long, widgets: List<CoachWidgetCard>) {
        if (msgId <= 0L || widgets.isEmpty()) return
        val cur = coachWidgetsMap(context).toMutableMap()
        cur[msgId] = widgets.take(CoachWidgetEngine.MAX_WIDGETS_PER_MSG)
        val trimmed = cur.entries
            .sortedBy { it.key }
            .takeLast(40)
            .associate { it.key.toString() to CoachWidgetEngine.toMaps(it.value) }
        prefs(context).edit().putString("v261010_coach_widgets_map", AnchorJson.encode(trimmed)).apply()
    }

    // V26.12.0 Global anti-stacking cooldown after any redemption pass ends
    fun globalRedeemCooldownUntilWallMs(context: Context): Long =
        prefs(context).getLong("v26120_global_redeem_cooldown_until_ms", 0L)

    fun setGlobalRedeemCooldownUntilWallMs(context: Context, untilMs: Long) {
        prefs(context).edit().putLong("v26120_global_redeem_cooldown_until_ms", untilMs.coerceAtLeast(0L)).apply()
    }

    fun lastObsidianIndexScanWallMs(context: Context): Long =
        prefs(context).getLong("v26120_obsidian_scan_ms", 0L)

    fun setLastObsidianIndexScanWallMs(context: Context, ms: Long) {
        prefs(context).edit().putLong("v26120_obsidian_scan_ms", ms.coerceAtLeast(0L)).apply()
    }
}
