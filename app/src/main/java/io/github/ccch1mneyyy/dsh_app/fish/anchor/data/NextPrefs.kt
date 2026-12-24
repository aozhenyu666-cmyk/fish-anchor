package io.github.ccch1mneyyy.dsh_app.fish.anchor.data

import android.content.Context
import android.content.SharedPreferences
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy

enum class TimeModality(val code: String, val label: String) {
    WORK("WORK", "工作模态"),
    FRAGMENT("FRAGMENT", "碎片模态"),
    LEISURE("LEISURE", "纯娱乐模态"),
    ;

    companion object {
        fun fromCode(raw: String?): TimeModality =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: WORK
    }
}

/**
 * Companion Next v27.1 preference store.
 * Single-wallet time bank strictly locked to MAX 120m (default 10m).
 * Local-only secrets (`agent2ApiKey`, `backupApiKey`, `pcHubToken`) never enter policy snapshots.
 */
object NextPrefs {
    private const val PREF_NAME = "companion_next_prefs"
    const val BANK_MAX_MIN = 240
    const val BANK_DEFAULT_MIN = 20

    val DEFAULT_HYBRID_BUFFER_PACKAGES: List<String> = listOf(
        "tv.danmaku.bili", "tv.danmaku.bilibilihd", "com.zhihu.android", "com.xingin.xhs", "com.baidu.tieba",
    ) + ProtectedAppPolicy.DEFAULT_CONTROLLED_UTILITIES

    val DEFAULT_PURE_ENTERTAINMENT_PACKAGES: List<String> =
        ProtectedAppPolicy.DEFAULT_L4_BLACKLIST.filterNot { it in DEFAULT_HYBRID_BUFFER_PACKAGES }

    val DEFAULT_OUTDOOR_ALLOW_PACKAGES: Set<String> = setOf(
        "com.autonavi.minimap",
        "com.baidu.BaiduMap",
        "com.eg.android.AlipayGphone",
        "com.tencent.mm",
        "com.tencent.mobileqq",
        "com.sankuai.meituan",
        "com.android.phone",
        "com.android.dialer",
        "com.vivo.dialer",
        "com.android.incallui",
        "com.google.android.apps.bard",
        "com.google.android.googlequicksearchbox",
        "com.netease.cloudmusic",
        "com.tencent.qqmusic",
    )

    private fun sp(ctx: Context): SharedPreferences =
        (ctx.applicationContext ?: ctx).getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    // ── Time modality ──────────────────────────────────────────────────────────
    fun timeModality(ctx: Context): TimeModality =
        TimeModality.fromCode(sp(ctx).getString("time_modality", TimeModality.WORK.code))

    fun setTimeModality(ctx: Context, mode: TimeModality) {
        sp(ctx).edit().putString("time_modality", mode.code).apply()
    }

    // ── App tier lists ─────────────────────────────────────────────────────────
    fun blacklistPackages(ctx: Context): List<String> =
        decodeStringList(sp(ctx).getString("blacklist_pkgs", null)) ?: DEFAULT_PURE_ENTERTAINMENT_PACKAGES

    fun setBlacklistPackages(ctx: Context, list: Collection<String>) {
        sp(ctx).edit().putString("blacklist_pkgs", AnchorJson.encode(ProtectedAppPolicy.sanitizePackageList(list))).apply()
    }

    fun bufferHybridPackages(ctx: Context): List<String> =
        decodeStringList(sp(ctx).getString("buffer_hybrid_pkgs", null)) ?: DEFAULT_HYBRID_BUFFER_PACKAGES

    fun setBufferHybridPackages(ctx: Context, list: Collection<String>) {
        sp(ctx).edit().putString("buffer_hybrid_pkgs", AnchorJson.encode(ProtectedAppPolicy.sanitizePackageList(list))).apply()
    }

    fun studyToolPackages(ctx: Context): List<String> =
        decodeStringList(sp(ctx).getString("study_pkgs", null)) ?: ProtectedAppPolicy.DEFAULT_L1_STUDY_TOOLS

    fun setStudyToolPackages(ctx: Context, list: Collection<String>) {
        sp(ctx).edit().putString("study_pkgs", AnchorJson.encode(ProtectedAppPolicy.sanitizePackageList(list))).apply()
    }

    fun lifeUtilityPackages(ctx: Context): List<String> = ProtectedAppPolicy.DEFAULT_CONTROLLED_UTILITIES

    fun extraSafePackages(ctx: Context): List<String> =
        decodeStringList(sp(ctx).getString("extra_safe_pkgs", null)) ?: emptyList()

    fun setExtraSafePackages(ctx: Context, list: Collection<String>) {
        sp(ctx).edit().putString("extra_safe_pkgs", AnchorJson.encode(ProtectedAppPolicy.sanitizePackageList(list))).apply()
    }

    // ── Guard & Shizuku flags ──────────────────────────────────────────────────
    fun shizukuFreezeEnabled(ctx: Context): Boolean = sp(ctx).getBoolean("shizuku_freeze_enabled", true)
    fun setShizukuFreezeEnabled(ctx: Context, on: Boolean) { sp(ctx).edit().putBoolean("shizuku_freeze_enabled", on).apply() }

    fun a11yGuardEnabled(ctx: Context): Boolean = sp(ctx).getBoolean("a11y_guard_enabled", true)
    fun setA11yGuardEnabled(ctx: Context, on: Boolean) { sp(ctx).edit().putBoolean("a11y_guard_enabled", on).apply() }

    fun deviceAdminWarnDisabled(ctx: Context): Boolean = sp(ctx).getBoolean("device_admin_warn_off", false)
    fun setDeviceAdminWarnDisabled(ctx: Context, off: Boolean) { sp(ctx).edit().putBoolean("device_admin_warn_off", off).apply() }

    fun lastA11yHealWallMs(ctx: Context): Long = sp(ctx).getLong("last_a11y_heal_ms", 0L)
    fun setLastA11yHealWallMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("last_a11y_heal_ms", ms).apply() }

    // ── Single-Wallet Time Bank (strictly 0..120m, default 10m) ────────────────
    fun breakBankMin(ctx: Context): Int = sp(ctx).getInt("break_bank_min", BANK_DEFAULT_MIN).coerceIn(0, BANK_MAX_MIN)
    fun setBreakBankMin(ctx: Context, value: Int) { sp(ctx).edit().putInt("break_bank_min", value.coerceIn(0, BANK_MAX_MIN)).apply() }
    fun addBreakBankMin(ctx: Context, delta: Int): Int {
        val next = (breakBankMin(ctx) + delta).coerceIn(0, BANK_MAX_MIN)
        setBreakBankMin(ctx, next)
        return next
    }

    fun activePassPkg(ctx: Context): String = sp(ctx).getString("active_pass_pkg", "").orEmpty()
    fun activePassUntilMs(ctx: Context): Long = sp(ctx).getLong("active_pass_until_ms", 0L)
    fun setActivePass(ctx: Context, pkg: String, untilMs: Long) {
        sp(ctx).edit().putString("active_pass_pkg", pkg.trim()).putLong("active_pass_until_ms", untilMs).apply()
    }
    fun clearActivePass(ctx: Context) { sp(ctx).edit().putString("active_pass_pkg", "").putLong("active_pass_until_ms", 0L).apply() }

    // Hybrid 6m research pass
    fun hybridResearchPkg(ctx: Context): String = sp(ctx).getString("hyb_res_pkg", "").orEmpty()
    fun hybridResearchQuery(ctx: Context): String = sp(ctx).getString("hyb_res_query", "").orEmpty()
    fun hybridResearchUntilMs(ctx: Context): Long = sp(ctx).getLong("hyb_res_until_ms", 0L)
    fun setHybridResearchPass(ctx: Context, pkg: String, query: String, untilMs: Long) {
        sp(ctx).edit()
            .putString("hyb_res_pkg", pkg.trim())
            .putString("hyb_res_query", query.trim().take(120))
            .putLong("hyb_res_until_ms", untilMs)
            .apply()
    }
    fun clearHybridResearchPass(ctx: Context) {
        sp(ctx).edit().putString("hyb_res_pkg", "").putString("hyb_res_query", "").putLong("hyb_res_until_ms", 0L).apply()
    }

    fun globalRedeemCooldownUntilMs(ctx: Context): Long = sp(ctx).getLong("global_redeem_cd_until_ms", 0L)
    fun setGlobalRedeemCooldownUntilMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("global_redeem_cd_until_ms", ms).apply() }

    fun bufferPassesUsedToday(ctx: Context, dayKey: String): Int {
        val p = sp(ctx)
        return if (p.getString("buf_pass_day", "") == dayKey) p.getInt("buf_pass_count", 0) else 0
    }

    fun incrementBufferPassToday(ctx: Context, dayKey: String, pkg: String, endMs: Long) {
        val cur = bufferPassesUsedToday(ctx, dayKey)
        sp(ctx).edit().putString("buf_pass_day", dayKey).putInt("buf_pass_count", cur + 1).putLong("buf_last_end_$pkg", endMs).apply()
    }

    fun sameAppLastPassEndMs(ctx: Context, pkg: String): Long = sp(ctx).getLong("buf_last_end_$pkg", 0L)

    // ── Agent2API, Heterogeneous Backup & Optional PC Hub (local-only secrets) ─
    fun agent2ApiKey(ctx: Context): String = sp(ctx).getString("a2_api_key", "").orEmpty().trim()
    fun setAgent2ApiKey(ctx: Context, key: String) { sp(ctx).edit().putString("a2_api_key", key.trim()).apply() }

    fun backupApiKey(ctx: Context): String = sp(ctx).getString("backup_api_key", "").orEmpty().trim()
    fun setBackupApiKey(ctx: Context, key: String) { sp(ctx).edit().putString("backup_api_key", key.trim()).apply() }

    fun pcHubToken(ctx: Context): String = sp(ctx).getString("pc_hub_token", "").orEmpty().trim()
    fun setPcHubToken(ctx: Context, token: String) { sp(ctx).edit().putString("pc_hub_token", token.trim()).apply() }

    fun agent2ApiChannelStatus(ctx: Context): String = sp(ctx).getString("a2_channel_status", "idle").orEmpty()
    fun agent2ApiLastMsg(ctx: Context): String = sp(ctx).getString("a2_last_msg", "未测通").orEmpty()
    fun setAgent2ApiHealth(ctx: Context, status: String, msg: String) {
        sp(ctx).edit().putString("a2_channel_status", status).putString("a2_last_msg", msg.take(180)).apply()
    }

    // Legacy alias kept solely for YumaoApplication preset hydration compatibility
    fun deepSeekApiKey(ctx: Context): String = backupApiKey(ctx).ifBlank { agent2ApiKey(ctx) }
    fun saveDeepSeekConfig(ctx: Context, baseUrl: String, apiKey: String?, model: String) {
        if (!apiKey.isNullOrBlank()) setBackupApiKey(ctx, apiKey)
        val p = RuntimePolicyStore.load(ctx)
        RuntimePolicyStore.save(
            ctx,
            p.copy(backupApi = p.backupApi.copy(enabled = !apiKey.isNullOrBlank(), baseUrl = baseUrl, model = model)),
            "preset",
            "Preset API hydration",
        )
    }

    // ── Obsidian SAF & UI preferences ──────────────────────────────────────────
    fun obsidianTreeUri(ctx: Context): String = sp(ctx).getString("obsidian_tree_uri", "").orEmpty()
    fun setObsidianTreeUri(ctx: Context, uri: String) { sp(ctx).edit().putString("obsidian_tree_uri", uri.trim()).apply() }

    fun obsidianLastWriteStatus(ctx: Context): String = sp(ctx).getString("obsidian_last_write", "未绑定").orEmpty()
    fun setObsidianLastWriteStatus(ctx: Context, msg: String) { sp(ctx).edit().putString("obsidian_last_write", msg.take(120)).apply() }

    fun ultraCleanHintsEnabled(ctx: Context): Boolean = sp(ctx).getBoolean("ultra_clean_hints", false)
    fun setUltraCleanHintsEnabled(ctx: Context, on: Boolean) { sp(ctx).edit().putBoolean("ultra_clean_hints", on).apply() }

    fun lastActiveSessionId(ctx: Context): String = sp(ctx).getString("last_chat_session_id", "").orEmpty()
    fun setLastActiveSessionId(ctx: Context, sid: String) { sp(ctx).edit().putString("last_chat_session_id", sid.trim()).apply() }

    // ── Outdoor hook, Live tracking, Idle icebreaker, Quiz sync ────────────────
    fun outdoorBookmark(ctx: Context): String = sp(ctx).getString("outdoor_bookmark", "").orEmpty()
    fun setOutdoorBookmark(ctx: Context, text: String) { sp(ctx).edit().putString("outdoor_bookmark", text.trim().take(120)).apply() }

    fun homeHookUntilMs(ctx: Context): Long = sp(ctx).getLong("home_hook_until_ms", 0L)
    fun setHomeHookUntilMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("home_hook_until_ms", ms).apply() }

    fun lastUserActivityMs(ctx: Context): Long = sp(ctx).getLong("last_user_activity_ms", System.currentTimeMillis())
    fun setLastUserActivityMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("last_user_activity_ms", ms).apply() }

    fun lastIcebreakerMs(ctx: Context): Long = sp(ctx).getLong("last_icebreaker_ms", 0L)
    fun setLastIcebreakerMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("last_icebreaker_ms", ms).apply() }

    fun lastNetDropMs(ctx: Context): Long = sp(ctx).getLong("last_net_drop_ms", 0L)
    fun setLastNetDropMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("last_net_drop_ms", ms).apply() }

    fun lastQuizSyncMs(ctx: Context): Long = sp(ctx).getLong("last_quiz_sync_ms", 0L)
    fun setLastQuizSyncMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("last_quiz_sync_ms", ms).apply() }

    fun pendingGeminiBrief(ctx: Context): String = sp(ctx).getString("pending_gemini_brief", "").orEmpty()
    fun setPendingGeminiBrief(ctx: Context, brief: String) { sp(ctx).edit().putString("pending_gemini_brief", brief).apply() }

    fun lastGeminiReply(ctx: Context): String = sp(ctx).getString("last_gemini_reply", "").orEmpty()
    fun lastGeminiReplyAtMs(ctx: Context): Long = sp(ctx).getLong("last_gemini_reply_ms", 0L)
    fun setLastGeminiReply(ctx: Context, text: String, nowMs: Long = System.currentTimeMillis()) {
        sp(ctx).edit().putString("last_gemini_reply", text.take(12_000)).putLong("last_gemini_reply_ms", nowMs).apply()
    }

    fun liveOfflineSinceMs(ctx: Context): Long = sp(ctx).getLong("live_offline_since_ms", 0L)
    fun setLiveOfflineSinceMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("live_offline_since_ms", ms).apply() }

    fun silentFenceSinceMs(ctx: Context): Long = sp(ctx).getLong("silent_fence_since_ms", 0L)
    fun setSilentFenceSinceMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("silent_fence_since_ms", ms).apply() }

    fun lastChoreSlotAlarmDay(ctx: Context): String = sp(ctx).getString("last_chore_slot_day", "").orEmpty()
    fun setLastChoreSlotAlarmDay(ctx: Context, dayKey: String) { sp(ctx).edit().putString("last_chore_slot_day", dayKey).apply() }

    fun lastVerifyWallMs(ctx: Context): Long = sp(ctx).getLong("last_verify_wall_ms", 0L)
    fun setLastVerifyWallMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("last_verify_wall_ms", ms).apply() }

    fun recentSha256s(ctx: Context): List<String> = decodeStringList(sp(ctx).getString("recent_sha256s", null)) ?: emptyList()
    fun recentAHashes(ctx: Context): List<String> = decodeStringList(sp(ctx).getString("recent_ahashes", null)) ?: emptyList()
    fun appendScreenshotFingerprint(ctx: Context, sha256: String, aHash: String) {
        val shas = (recentSha256s(ctx) + sha256).filter { it.isNotBlank() }.distinct().takeLast(20)
        val hashes = (recentAHashes(ctx) + aHash).filter { it.isNotBlank() }.distinct().takeLast(20)
        sp(ctx).edit().putString("recent_sha256s", AnchorJson.encode(shas)).putString("recent_ahashes", AnchorJson.encode(hashes)).apply()
    }

    fun bumpBlacklistAttempt(ctx: Context, dayKey: String): Int {
        val p = sp(ctx)
        val cur = if (p.getString("blk_att_day", "") == dayKey) p.getInt("blk_att_cnt", 0) else 0
        val next = cur + 1
        p.edit().putString("blk_att_day", dayKey).putInt("blk_att_cnt", next).apply()
        return next
    }

    fun blacklistAttemptsToday(ctx: Context, dayKey: String): Int {
        val p = sp(ctx)
        return if (p.getString("blk_att_day", "") == dayKey) p.getInt("blk_att_cnt", 0) else 0
    }

    // ── v27.2: Live vs Text quota, DraftBaton, Diary, MicroPing, Plan & BlindBox ─
    fun todayLiveSec(ctx: Context, dayKey: String): Int {
        val p = sp(ctx)
        return if (p.getString("live_sec_day", "") == dayKey) p.getInt("live_sec_val", 0) else 0
    }

    fun addTodayLiveSec(ctx: Context, dayKey: String, deltaSec: Int) {
        val cur = todayLiveSec(ctx, dayKey)
        sp(ctx).edit().putString("live_sec_day", dayKey).putInt("live_sec_val", (cur + deltaSec).coerceAtLeast(0)).apply()
    }

    fun todayGeminiTextSec(ctx: Context, dayKey: String): Int {
        val p = sp(ctx)
        return if (p.getString("gtxt_sec_day", "") == dayKey) p.getInt("gtxt_sec_val", 0) else 0
    }

    fun addTodayGeminiTextSec(ctx: Context, dayKey: String, deltaSec: Int) {
        val cur = todayGeminiTextSec(ctx, dayKey)
        sp(ctx).edit().putString("gtxt_sec_day", dayKey).putInt("gtxt_sec_val", (cur + deltaSec).coerceAtLeast(0)).apply()
    }

    fun geminiTextStreakSec(ctx: Context): Int = sp(ctx).getInt("gtxt_streak_sec", 0)
    fun setGeminiTextStreakSec(ctx: Context, sec: Int) { sp(ctx).edit().putInt("gtxt_streak_sec", sec.coerceAtLeast(0)).apply() }

    fun todayVerifySha256s(ctx: Context, dayKey: String): List<String> {
        val p = sp(ctx)
        if (p.getString("vsha_day", "") != dayKey) return emptyList()
        return decodeStringList(p.getString("vsha_list", null)) ?: emptyList()
    }

    fun appendTodayVerifySha256(ctx: Context, dayKey: String, sha256: String) {
        val clean = sha256.trim()
        if (clean.isEmpty()) return
        val next = (todayVerifySha256s(ctx, dayKey) + clean).distinct().takeLast(30)
        sp(ctx).edit().putString("vsha_day", dayKey).putString("vsha_list", AnchorJson.encode(next)).apply()
    }

    fun diaryDoneDay(ctx: Context): String = sp(ctx).getString("diary_done_day", "").orEmpty()
    fun setDiaryDoneDay(ctx: Context, dayKey: String) { sp(ctx).edit().putString("diary_done_day", dayKey).apply() }

    fun dailyPlanDoneDay(ctx: Context): String = sp(ctx).getString("daily_plan_done_day", "").orEmpty()
    fun setDailyPlanDoneDay(ctx: Context, dayKey: String) { sp(ctx).edit().putString("daily_plan_done_day", dayKey).apply() }

    fun microPingHourlyEarned(ctx: Context, hourKey: String): Int {
        val p = sp(ctx)
        return if (p.getString("mp_hr_key", "") == hourKey) p.getInt("mp_hr_val", 0) else 0
    }

    fun setMicroPingHourlyEarned(ctx: Context, hourKey: String, value: Int, nowMs: Long = System.currentTimeMillis()) {
        sp(ctx).edit().putString("mp_hr_key", hourKey).putInt("mp_hr_val", value.coerceAtLeast(0)).putLong("mp_last_earn_ms", nowMs).apply()
    }

    fun microPingLastEarnedMs(ctx: Context): Long = sp(ctx).getLong("mp_last_earn_ms", 0L)
    fun microPingLastPromptMs(ctx: Context): Long = sp(ctx).getLong("mp_last_prompt_ms", 0L)
    fun setMicroPingLastPromptMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("mp_last_prompt_ms", ms).apply() }
    fun microPingSlotIndex(ctx: Context): Int = sp(ctx).getInt("mp_slot_idx", 0)
    fun bumpMicroPingSlotIndex(ctx: Context): Int {
        val next = microPingSlotIndex(ctx) + 1
        sp(ctx).edit().putInt("mp_slot_idx", next).apply()
        return next
    }

    fun recentMicroPingReplies(ctx: Context): List<String> = decodeStringList(sp(ctx).getString("mp_recent_replies", null)) ?: emptyList()
    fun appendMicroPingReply(ctx: Context, text: String) {
        val next = (recentMicroPingReplies(ctx) + text.trim()).filter { it.isNotEmpty() }.takeLast(8)
        sp(ctx).edit().putString("mp_recent_replies", AnchorJson.encode(next)).apply()
    }

    fun lastBlindBoxMs(ctx: Context): Long = sp(ctx).getLong("last_blind_box_ms", 0L)
    fun setLastBlindBoxMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("last_blind_box_ms", ms).apply() }

    fun antiUninstallConfirmed(ctx: Context): Boolean = sp(ctx).getBoolean("anti_uninstall_confirmed", false)
    fun setAntiUninstallConfirmed(ctx: Context, on: Boolean) { sp(ctx).edit().putBoolean("anti_uninstall_confirmed", on).apply() }

    fun utilityIdleWarnedAtMs(ctx: Context, pkg: String): Long = sp(ctx).getLong("util_warn_$pkg", 0L)
    fun setUtilityIdleWarnedAtMs(ctx: Context, pkg: String, ms: Long) { sp(ctx).edit().putLong("util_warn_$pkg", ms).apply() }

    fun lastDraftBatonNudgeMs(ctx: Context): Long = sp(ctx).getLong("last_baton_nudge_ms", 0L)
    fun setLastDraftBatonNudgeMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("last_baton_nudge_ms", ms).apply() }

    // ── v27.3: Productive idle timer, auto-freeze throttle, Offscreen Brick & Test Mode ─
    fun lastProductiveWorkMs(ctx: Context): Long = sp(ctx).getLong("last_productive_work_ms", 0L)
    fun setLastProductiveWorkMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("last_productive_work_ms", ms).apply() }

    fun lastAutoFreezeMs(ctx: Context): Long = sp(ctx).getLong("last_auto_freeze_ms", 0L)
    fun setLastAutoFreezeMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("last_auto_freeze_ms", ms).apply() }
    fun lastKnownSuspendedCount(ctx: Context): Int = sp(ctx).getInt("last_suspended_cnt", 0)
    fun setLastKnownSuspendedCount(ctx: Context, count: Int) { sp(ctx).edit().putInt("last_suspended_cnt", count.coerceAtLeast(0)).apply() }

    fun testModeEnabled(ctx: Context): Boolean = sp(ctx).getBoolean("test_mode_enabled", false)
    fun setTestModeEnabled(ctx: Context, on: Boolean) {
        val e = sp(ctx).edit().putBoolean("test_mode_enabled", on)
        if (!on) e.putInt("test_speed_mult", 1).putLong("test_mock_base_ms", 0L).putLong("test_mock_set_wall_ms", 0L)
        e.apply()
    }
    fun testSpeedMultiplier(ctx: Context): Int = sp(ctx).getInt("test_speed_mult", 1)
    fun setTestSpeedMultiplier(ctx: Context, mult: Int) { sp(ctx).edit().putInt("test_speed_mult", if (mult >= 60) 60 else 1).apply() }
    fun testMockBaseMs(ctx: Context): Long = sp(ctx).getLong("test_mock_base_ms", 0L)
    fun testMockSetWallMs(ctx: Context): Long = sp(ctx).getLong("test_mock_set_wall_ms", 0L)
    fun setTestMockClock(ctx: Context, baseMs: Long, setWallMs: Long = System.currentTimeMillis()) {
        sp(ctx).edit().putLong("test_mock_base_ms", baseMs).putLong("test_mock_set_wall_ms", setWallMs).apply()
    }

    fun brickEndsMs(ctx: Context): Long = sp(ctx).getLong("brick_ends_ms", 0L)
    fun brickEmergencyUsed(ctx: Context): Boolean = sp(ctx).getBoolean("brick_em_used", false)
    fun brickEmergencyEndsMs(ctx: Context): Long = sp(ctx).getLong("brick_em_ends_ms", 0L)
    fun brickReason(ctx: Context): String = sp(ctx).getString("brick_reason", "").orEmpty()
    fun continuousScreenOnSec(ctx: Context): Int = sp(ctx).getInt("brick_screen_on_sec", 0)
    fun setContinuousScreenOnSec(ctx: Context, sec: Int) { sp(ctx).edit().putInt("brick_screen_on_sec", sec.coerceAtLeast(0)).apply() }
    fun lastScreenOffAtMs(ctx: Context): Long = sp(ctx).getLong("brick_screen_off_ms", 0L)
    fun setLastScreenOffAtMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("brick_screen_off_ms", ms).apply() }
    fun brickPendingAfterSlice(ctx: Context): Boolean = sp(ctx).getBoolean("brick_pending_after_slice", false)
    fun setBrickPendingAfterSlice(ctx: Context, pending: Boolean) { sp(ctx).edit().putBoolean("brick_pending_after_slice", pending).apply() }
    fun daytimeQuietDoneDay(ctx: Context): String = sp(ctx).getString("brick_quiet_done_day", "").orEmpty()
    fun setDaytimeQuietDoneDay(ctx: Context, dayKey: String) { sp(ctx).edit().putString("brick_quiet_done_day", dayKey).apply() }
    fun brickLastWarnMs(ctx: Context): Long = sp(ctx).getLong("brick_last_warn_ms", 0L)
    fun setBrickLastWarnMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("brick_last_warn_ms", ms).apply() }

    fun saveBrickSnapshot(ctx: Context, endsMs: Long, emergencyUsed: Boolean, emergencyEndsMs: Long, reason: String) {
        sp(ctx).edit().putLong("brick_ends_ms", endsMs).putBoolean("brick_em_used", emergencyUsed).putLong("brick_em_ends_ms", emergencyEndsMs).putString("brick_reason", reason.take(120)).apply()
    }
    fun clearBrick(ctx: Context) {
        sp(ctx).edit().putLong("brick_ends_ms", 0L).putBoolean("brick_em_used", false).putLong("brick_em_ends_ms", 0L).putString("brick_reason", "").putBoolean("brick_pending_after_slice", false).apply()
    }

    fun bumpCompletedScreenSlicesToday(ctx: Context, dayKey: String): Int {
        val p = sp(ctx)
        val cur = if (p.getString("brick_done_day", "") == dayKey) p.getInt("brick_done_cnt", 0) else 0
        val next = cur + 1
        p.edit().putString("brick_done_day", dayKey).putInt("brick_done_cnt", next).apply()
        return next
    }

    // ── v27.4: Core Memory, Self-Healer, Anti-Tamper, Gemini Harvest & Meditation ─
    fun coreMemoryBlock(ctx: Context): io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CoreMemoryBlock =
        io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CoreMemoryBlock.fromRawJson(sp(ctx).getString("core_memory_json", null))

    fun setCoreMemoryBlock(ctx: Context, block: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CoreMemoryBlock) {
        sp(ctx).edit().putString("core_memory_json", io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CoreMemoryBlock.toJson(block)).apply()
    }

    fun settingsAntiTamperEnabled(ctx: Context): Boolean = sp(ctx).getBoolean("anti_tamper_enabled", true)
    fun setSettingsAntiTamperEnabled(ctx: Context, on: Boolean) { sp(ctx).edit().putBoolean("anti_tamper_enabled", on).apply() }

    fun antiTamperMaintenanceUntilMs(ctx: Context): Long = sp(ctx).getLong("anti_tamper_maint_until", 0L)
    fun setAntiTamperMaintenanceUntilMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("anti_tamper_maint_until", ms).apply() }

    fun lastA11ySelfHealStatus(ctx: Context): String = sp(ctx).getString("a11y_heal_status", "待检测").orEmpty()
    fun setLastA11ySelfHealStatus(ctx: Context, msg: String) { sp(ctx).edit().putString("a11y_heal_status", msg.take(120)).apply() }

    fun pendingGeminiHarvestJson(ctx: Context): String = sp(ctx).getString("pending_gemini_harvest", "").orEmpty()
    fun setPendingGeminiHarvestJson(ctx: Context, json: String) { sp(ctx).edit().putString("pending_gemini_harvest", json.take(2400)).apply() }

    fun lastDismissedGeminiHash(ctx: Context): String = sp(ctx).getString("dismissed_gemini_hash", "").orEmpty()
    fun setLastDismissedGeminiHash(ctx: Context, hash: String) { sp(ctx).edit().putString("dismissed_gemini_hash", hash.take(80)).apply() }

    fun brickReceiptLoggedForEndsMs(ctx: Context): Long = sp(ctx).getLong("brick_receipt_logged_ends", 0L)
    fun setBrickReceiptLoggedForEndsMs(ctx: Context, endsMs: Long) { sp(ctx).edit().putLong("brick_receipt_logged_ends", endsMs).apply() }

    fun meditationSoundEnabled(ctx: Context): Boolean = sp(ctx).getBoolean("meditate_sound_on", true)
    fun setMeditationSoundEnabled(ctx: Context, on: Boolean) { sp(ctx).edit().putBoolean("meditate_sound_on", on).apply() }
    fun meditationHapticEnabled(ctx: Context): Boolean = sp(ctx).getBoolean("meditate_haptic_on", true)
    fun setMeditationHapticEnabled(ctx: Context, on: Boolean) { sp(ctx).edit().putBoolean("meditate_haptic_on", on).apply() }

    // ── v27.5: A11y heal logs, vitality/L0, forced meditation, unlock serve, hygiene ─
    fun a11yHealLogsJson(ctx: Context): String = sp(ctx).getString("a11y_heal_logs_json", "[]").orEmpty()
    fun appendA11yHealLog(ctx: Context, source: String, ok: Boolean, detail: String, nowMs: Long = System.currentTimeMillis()) {
        val cur = (runCatching { AnchorJson.parse(a11yHealLogsJson(ctx)) as? List<*> }.getOrNull().orEmpty())
            .mapNotNull { it as? Map<*, *> }.toMutableList()
        cur.add(0, linkedMapOf("ts" to nowMs, "source" to source.take(24), "ok" to ok, "detail" to detail.take(80)))
        sp(ctx).edit().putString("a11y_heal_logs_json", AnchorJson.encode(cur.take(5))).apply()
    }
    fun a11yHealFailStreak(ctx: Context): Int = sp(ctx).getInt("a11y_heal_fail_streak", 0)
    fun setA11yHealFailStreak(ctx: Context, cnt: Int) { sp(ctx).edit().putInt("a11y_heal_fail_streak", cnt.coerceAtLeast(0)).apply() }

    fun voiceSpeakerEnabled(ctx: Context): Boolean = sp(ctx).getBoolean("voice_speaker_on", true)
    fun setVoiceSpeakerEnabled(ctx: Context, on: Boolean) { sp(ctx).edit().putBoolean("voice_speaker_on", on).apply() }

    fun micro3mRewardedToday(ctx: Context, dayKey: String): Int =
        if (sp(ctx).getString("micro3m_rew_day", "") == dayKey) sp(ctx).getInt("micro3m_rew_cnt", 0) else 0
    fun bumpMicro3mRewardedToday(ctx: Context, dayKey: String): Int {
        val n = micro3mRewardedToday(ctx, dayKey) + 1
        sp(ctx).edit().putString("micro3m_rew_day", dayKey).putInt("micro3m_rew_cnt", n).apply(); return n
    }
    fun completedFullBlocksToday(ctx: Context, dayKey: String): Int =
        if (sp(ctx).getString("full_blk_day", "") == dayKey) sp(ctx).getInt("full_blk_cnt", 0) else 0
    fun bumpCompletedFullBlocksToday(ctx: Context, dayKey: String): Int {
        val n = completedFullBlocksToday(ctx, dayKey) + 1
        sp(ctx).edit().putString("full_blk_day", dayKey).putInt("full_blk_cnt", n).apply(); return n
    }

    fun vitalityDay(ctx: Context): String = sp(ctx).getString("vitality_day", "").orEmpty()
    fun mentalEnergy(ctx: Context): Int = sp(ctx).getInt("mental_energy", 90).coerceIn(0, 100)
    fun bodyVitality(ctx: Context): Int = sp(ctx).getInt("body_vitality", 90).coerceIn(0, 100)
    fun setVitality(ctx: Context, dayKey: String, mental: Int, body: Int) {
        sp(ctx).edit().putString("vitality_day", dayKey).putInt("mental_energy", mental.coerceIn(0, 100)).putInt("body_vitality", body.coerceIn(0, 100)).apply()
    }
    fun keptCurfewYesterday(ctx: Context, todayKey: String): Boolean = sp(ctx).getString("curfew_broken_day", "") != todayKey
    fun markCurfewBrokenDay(ctx: Context, dayKey: String) { sp(ctx).edit().putString("curfew_broken_day", dayKey).apply() }

    fun l0RecoveryUntilMs(ctx: Context): Long = sp(ctx).getLong("l0_recovery_until_ms", 0L)
    fun setL0RecoveryUntilMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("l0_recovery_until_ms", ms).apply() }
    fun l0RecoverySettledForMs(ctx: Context): Long = sp(ctx).getLong("l0_settled_for_ms", 0L)
    fun setL0RecoverySettledForMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("l0_settled_for_ms", ms).apply() }

    fun bodyDrainTickSec(ctx: Context): Int = sp(ctx).getInt("body_drain_sec", 0)
    fun setBodyDrainTickSec(ctx: Context, sec: Int) { sp(ctx).edit().putInt("body_drain_sec", sec.coerceAtLeast(0)).apply() }
    fun greySlipTickSec(ctx: Context): Int = sp(ctx).getInt("grey_slip_sec", 0)
    fun setGreySlipTickSec(ctx: Context, sec: Int) { sp(ctx).edit().putInt("grey_slip_sec", sec.coerceAtLeast(0)).apply() }
    fun middayRestDoneDay(ctx: Context): String = sp(ctx).getString("midday_rest_day", "").orEmpty()
    fun setMiddayRestDoneDay(ctx: Context, dayKey: String) { sp(ctx).edit().putString("midday_rest_day", dayKey).apply() }
    fun manualSlotTierDay(ctx: Context): String = sp(ctx).getString("manual_slot_day", "").orEmpty()
    fun setManualSlotTierDay(ctx: Context, dayKey: String) { sp(ctx).edit().putString("manual_slot_day", dayKey).apply() }

    fun meditationEndsMs(ctx: Context): Long = sp(ctx).getLong("med_lock_ends_ms", 0L)
    fun meditationEmergencyUsed(ctx: Context): Boolean = sp(ctx).getBoolean("med_em_used", false)
    fun meditationEmergencyEndsMs(ctx: Context): Long = sp(ctx).getLong("med_em_ends_ms", 0L)
    fun setMeditationLock(ctx: Context, endsMs: Long, emUsed: Boolean = false, emEndsMs: Long = 0L) {
        sp(ctx).edit().putLong("med_lock_ends_ms", endsMs).putBoolean("med_em_used", emUsed).putLong("med_em_ends_ms", emEndsMs).apply()
    }
    fun clearMeditationLock(ctx: Context) { setMeditationLock(ctx, 0L, false, 0L) }
    fun lastForcedMeditationMs(ctx: Context): Long = sp(ctx).getLong("last_forced_med_ms", 0L)
    fun setLastForcedMeditationMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("last_forced_med_ms", ms).apply() }
    fun meditationPendingAfterTwoBlocks(ctx: Context): Boolean = sp(ctx).getBoolean("med_pending_2blk", false)
    fun setMeditationPendingAfterTwoBlocks(ctx: Context, on: Boolean) { sp(ctx).edit().putBoolean("med_pending_2blk", on).apply() }

    fun lastUnlockServeMs(ctx: Context): Long = sp(ctx).getLong("last_unlock_serve_ms", 0L)
    fun setLastUnlockServeMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("last_unlock_serve_ms", ms).apply() }
    fun lastScreenOffWallMs(ctx: Context): Long = sp(ctx).getLong("last_screen_off_wall_ms", 0L)
    fun setLastScreenOffWallMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("last_screen_off_wall_ms", ms).apply() }

    fun dbHygieneV275Done(ctx: Context): Boolean = sp(ctx).getBoolean("db_hygiene_v275_done", false)
    fun setDbHygieneV275Done(ctx: Context, done: Boolean) { sp(ctx).edit().putBoolean("db_hygiene_v275_done", done).apply() }

    fun autoCaptureHourlyPts(ctx: Context, hourKey: String): Int = if (sp(ctx).getString("ac_hr_k", "") == hourKey) sp(ctx).getInt("ac_hr_p", 0) else 0
    fun addAutoCaptureHourlyPts(ctx: Context, hourKey: String, pts: Int) {
        val next = (autoCaptureHourlyPts(ctx, hourKey) + pts).coerceAtMost(15)
        sp(ctx).edit().putString("ac_hr_k", hourKey).putInt("ac_hr_p", next).apply()
    }
    fun lastNonSliceVerifyMs(ctx: Context): Long = sp(ctx).getLong("last_nonslice_verify_ms", 0L)
    fun setLastNonSliceVerifyMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("last_nonslice_verify_ms", ms).apply() }
    fun outdoorPauseUntilMs(ctx: Context): Long = sp(ctx).getLong("outdoor_pause_until_ms", 0L)
    fun setOutdoorPauseUntilMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("outdoor_pause_until_ms", ms).apply() }

    // v27.6.3 Phoenix keepalive heartbeat & FGS diagnostics
    fun lastGuardianHeartbeatMs(ctx: Context): Long = sp(ctx).getLong("guardian_beat_ms", 0L)
    fun setLastGuardianHeartbeatMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("guardian_beat_ms", ms).apply() }
    fun lastGuardianReviveReason(ctx: Context): String = sp(ctx).getString("guardian_revive_reason", "").orEmpty()
    fun setLastGuardianReviveReason(ctx: Context, tag: String) { sp(ctx).edit().putString("guardian_revive_reason", tag.take(40)).apply() }
    fun lastFgsError(ctx: Context): String = sp(ctx).getString("guardian_fgs_err", "").orEmpty()
    fun setLastFgsError(ctx: Context, msg: String) { sp(ctx).edit().putString("guardian_fgs_err", msg.take(80)).apply() }

    // v28.4: Night curfew / brick 30m emergency bypass + pending Gemini return ticket queue
    fun curfewBypassUntilMs(ctx: Context): Long = sp(ctx).getLong("curfew_bypass_until_ms", 0L)
    fun setCurfewBypassUntilMs(ctx: Context, ms: Long) { sp(ctx).edit().putLong("curfew_bypass_until_ms", ms).apply() }
    fun pendingGeminiReturnJson(ctx: Context): String = sp(ctx).getString("pending_gemini_ret_json", "").orEmpty()
    fun setPendingGeminiReturnJson(ctx: Context, json: String) { sp(ctx).edit().putString("pending_gemini_ret_json", json.take(4000)).apply() }

    private fun decodeStringList(raw: String?): List<String>? {
        if (raw.isNullOrBlank()) return null
        val arr = runCatching { AnchorJson.parse(raw) as? List<*> }.getOrNull() ?: return null
        return arr.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
    }
}
