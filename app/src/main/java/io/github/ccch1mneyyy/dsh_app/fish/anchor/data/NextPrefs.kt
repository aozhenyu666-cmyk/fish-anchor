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
 * Clean Companion Next preference store (replaces legacy 2,503-line YumaoPrefs).
 * API secrets (`agentRApiKey`, `deepSeekApiKey`) stay local-only and are never written to policy snapshots.
 */
object NextPrefs {
    private const val PREF_NAME = "companion_next_prefs"
    private const val DEFAULT_DS_BASE = "https://api.deepseek.com/v1"
    private const val DEFAULT_DS_MODEL = "deepseek-chat"

    val DEFAULT_HYBRID_BUFFER_PACKAGES: List<String> = listOf(
        "tv.danmaku.bili",
        "tv.danmaku.bilibilihd",
        "com.zhihu.android",
        "com.xingin.xhs",
    )

    val DEFAULT_PURE_ENTERTAINMENT_PACKAGES: List<String> =
        ProtectedAppPolicy.DEFAULT_L4_BLACKLIST.filterNot { it in DEFAULT_HYBRID_BUFFER_PACKAGES }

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
        decodeStringList(sp(ctx).getString("blacklist_pkgs", null))
            ?: DEFAULT_PURE_ENTERTAINMENT_PACKAGES

    fun setBlacklistPackages(ctx: Context, list: Collection<String>) {
        sp(ctx).edit().putString("blacklist_pkgs", AnchorJson.encode(ProtectedAppPolicy.sanitizePackageList(list))).apply()
    }

    fun bufferHybridPackages(ctx: Context): List<String> =
        decodeStringList(sp(ctx).getString("buffer_hybrid_pkgs", null))
            ?: DEFAULT_HYBRID_BUFFER_PACKAGES

    fun setBufferHybridPackages(ctx: Context, list: Collection<String>) {
        sp(ctx).edit().putString("buffer_hybrid_pkgs", AnchorJson.encode(ProtectedAppPolicy.sanitizePackageList(list))).apply()
    }

    fun studyToolPackages(ctx: Context): List<String> =
        decodeStringList(sp(ctx).getString("study_pkgs", null))
            ?: ProtectedAppPolicy.DEFAULT_L1_STUDY_TOOLS

    fun setStudyToolPackages(ctx: Context, list: Collection<String>) {
        sp(ctx).edit().putString("study_pkgs", AnchorJson.encode(ProtectedAppPolicy.sanitizePackageList(list))).apply()
    }

    fun lifeUtilityPackages(ctx: Context): List<String> =
        ProtectedAppPolicy.DEFAULT_CONTROLLED_UTILITIES

    fun extraSafePackages(ctx: Context): List<String> =
        decodeStringList(sp(ctx).getString("extra_safe_pkgs", null)) ?: emptyList()

    fun setExtraSafePackages(ctx: Context, list: Collection<String>) {
        sp(ctx).edit().putString("extra_safe_pkgs", AnchorJson.encode(ProtectedAppPolicy.sanitizePackageList(list))).apply()
    }

    // ── Guard & Shizuku flags ──────────────────────────────────────────────────
    fun shizukuFreezeEnabled(ctx: Context): Boolean = sp(ctx).getBoolean("shizuku_freeze_enabled", true)
    fun setShizukuFreezeEnabled(ctx: Context, on: Boolean) {
        sp(ctx).edit().putBoolean("shizuku_freeze_enabled", on).apply()
    }

    fun a11yGuardEnabled(ctx: Context): Boolean = sp(ctx).getBoolean("a11y_guard_enabled", true)
    fun setA11yGuardEnabled(ctx: Context, on: Boolean) {
        sp(ctx).edit().putBoolean("a11y_guard_enabled", on).apply()
    }

    fun deviceAdminWarnDisabled(ctx: Context): Boolean = sp(ctx).getBoolean("device_admin_warn_off", false)
    fun setDeviceAdminWarnDisabled(ctx: Context, off: Boolean) {
        sp(ctx).edit().putBoolean("device_admin_warn_off", off).apply()
    }

    fun lastA11yHealWallMs(ctx: Context): Long = sp(ctx).getLong("last_a11y_heal_ms", 0L)
    fun setLastA11yHealWallMs(ctx: Context, ms: Long) {
        sp(ctx).edit().putLong("last_a11y_heal_ms", ms).apply()
    }

    // ── Time Bank & Pass / Cooldown state ──────────────────────────────────────
    fun breakBankMin(ctx: Context): Int = sp(ctx).getInt("break_bank_min", 12).coerceIn(0, 180)
    fun setBreakBankMin(ctx: Context, value: Int) {
        sp(ctx).edit().putInt("break_bank_min", value.coerceIn(0, 180)).apply()
    }
    fun addBreakBankMin(ctx: Context, delta: Int): Int {
        val next = (breakBankMin(ctx) + delta).coerceIn(0, 180)
        setBreakBankMin(ctx, next)
        return next
    }

    fun activePassPkg(ctx: Context): String = sp(ctx).getString("active_pass_pkg", "").orEmpty()
    fun activePassUntilMs(ctx: Context): Long = sp(ctx).getLong("active_pass_until_ms", 0L)
    fun setActivePass(ctx: Context, pkg: String, untilMs: Long) {
        sp(ctx).edit()
            .putString("active_pass_pkg", pkg.trim())
            .putLong("active_pass_until_ms", untilMs)
            .apply()
    }
    fun clearActivePass(ctx: Context) {
        sp(ctx).edit().putString("active_pass_pkg", "").putLong("active_pass_until_ms", 0L).apply()
    }

    fun globalRedeemCooldownUntilMs(ctx: Context): Long = sp(ctx).getLong("global_redeem_cd_until_ms", 0L)
    fun setGlobalRedeemCooldownUntilMs(ctx: Context, ms: Long) {
        sp(ctx).edit().putLong("global_redeem_cd_until_ms", ms).apply()
    }

    fun bufferPassesUsedToday(ctx: Context, dayKey: String): Int {
        val p = sp(ctx)
        return if (p.getString("buf_pass_day", "") == dayKey) p.getInt("buf_pass_count", 0) else 0
    }

    fun incrementBufferPassToday(ctx: Context, dayKey: String, pkg: String, endMs: Long) {
        val cur = bufferPassesUsedToday(ctx, dayKey)
        sp(ctx).edit()
            .putString("buf_pass_day", dayKey)
            .putInt("buf_pass_count", cur + 1)
            .putLong("buf_last_end_$pkg", endMs)
            .apply()
    }

    fun sameAppLastPassEndMs(ctx: Context, pkg: String): Long =
        sp(ctx).getLong("buf_last_end_$pkg", 0L)

    // ── DeepSeek & Agent R API credentials (local-only) ────────────────────────
    fun deepSeekBaseUrl(ctx: Context): String =
        sp(ctx).getString("ds_base_url", DEFAULT_DS_BASE).orEmpty().ifBlank { DEFAULT_DS_BASE }

    fun deepSeekApiKey(ctx: Context): String =
        sp(ctx).getString("ds_api_key", "").orEmpty().trim()

    fun deepSeekModel(ctx: Context): String =
        sp(ctx).getString("ds_model", DEFAULT_DS_MODEL).orEmpty().ifBlank { DEFAULT_DS_MODEL }

    fun saveDeepSeekConfig(ctx: Context, baseUrl: String, apiKey: String?, model: String) {
        val ed = sp(ctx).edit()
            .putString("ds_base_url", baseUrl.trim().ifBlank { DEFAULT_DS_BASE })
            .putString("ds_model", model.trim().ifBlank { DEFAULT_DS_MODEL })
        if (apiKey != null) {
            ed.putString("ds_api_key", apiKey.trim())
        }
        ed.apply()
    }

    fun agentRApiKey(ctx: Context): String =
        sp(ctx).getString("agent_r_api_key", "").orEmpty().trim()

    fun setAgentRApiKey(ctx: Context, key: String) {
        sp(ctx).edit().putString("agent_r_api_key", key.trim()).apply()
    }

    fun agentRRateWindowTimestamps(ctx: Context): List<Long> {
        val raw = sp(ctx).getString("agent_r_rate_ts", "[]").orEmpty()
        val arr = runCatching { AnchorJson.parse(raw) as? List<*> }.getOrNull().orEmpty()
        return arr.mapNotNull { (it as? Number)?.toLong() }
    }

    fun recordAgentRRequest(ctx: Context, nowMs: Long) {
        val keep = (agentRRateWindowTimestamps(ctx) + nowMs)
            .filter { nowMs - it <= 3_600_000L }
            .takeLast(300)
        sp(ctx).edit().putString("agent_r_rate_ts", AnchorJson.encode(keep)).apply()
    }

    fun agentRFailureCount(ctx: Context): Int = sp(ctx).getInt("agent_r_fail_cnt", 0)
    fun setAgentRFailureCount(ctx: Context, cnt: Int) {
        sp(ctx).edit().putInt("agent_r_fail_cnt", cnt.coerceAtLeast(0)).apply()
    }

    // ── Gemini Live handoff & receipt state ────────────────────────────────────
    fun pendingGeminiBrief(ctx: Context): String = sp(ctx).getString("pending_gemini_brief", "").orEmpty()
    fun setPendingGeminiBrief(ctx: Context, brief: String) {
        sp(ctx).edit().putString("pending_gemini_brief", brief).apply()
    }

    fun lastGeminiReply(ctx: Context): String = sp(ctx).getString("last_gemini_reply", "").orEmpty()
    fun lastGeminiReplyAtMs(ctx: Context): Long = sp(ctx).getLong("last_gemini_reply_ms", 0L)
    fun setLastGeminiReply(ctx: Context, text: String, nowMs: Long = System.currentTimeMillis()) {
        sp(ctx).edit()
            .putString("last_gemini_reply", text.take(4000))
            .putLong("last_gemini_reply_ms", nowMs)
            .apply()
    }

    fun liveOfflineSinceMs(ctx: Context): Long = sp(ctx).getLong("live_offline_since_ms", 0L)
    fun setLiveOfflineSinceMs(ctx: Context, ms: Long) {
        sp(ctx).edit().putLong("live_offline_since_ms", ms).apply()
    }

    fun lastChoreSlotAlarmDay(ctx: Context): String = sp(ctx).getString("last_chore_slot_day", "").orEmpty()
    fun setLastChoreSlotAlarmDay(ctx: Context, dayKey: String) {
        sp(ctx).edit().putString("last_chore_slot_day", dayKey).apply()
    }

    // ── Verification freshness history ─────────────────────────────────────────
    fun lastVerifyWallMs(ctx: Context): Long = sp(ctx).getLong("last_verify_wall_ms", 0L)
    fun setLastVerifyWallMs(ctx: Context, ms: Long) {
        sp(ctx).edit().putLong("last_verify_wall_ms", ms).apply()
    }

    fun recentSha256s(ctx: Context): List<String> =
        decodeStringList(sp(ctx).getString("recent_sha256s", null)) ?: emptyList()

    fun recentAHashes(ctx: Context): List<String> =
        decodeStringList(sp(ctx).getString("recent_ahashes", null)) ?: emptyList()

    fun appendScreenshotFingerprint(ctx: Context, sha256: String, aHash: String) {
        val shas = (recentSha256s(ctx) + sha256).filter { it.isNotBlank() }.distinct().takeLast(20)
        val hashes = (recentAHashes(ctx) + aHash).filter { it.isNotBlank() }.distinct().takeLast(20)
        sp(ctx).edit()
            .putString("recent_sha256s", AnchorJson.encode(shas))
            .putString("recent_ahashes", AnchorJson.encode(hashes))
            .apply()
    }

    // ── Helper: screen-time / blacklist attempts counters ─────────────────────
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

    private fun decodeStringList(raw: String?): List<String>? {
        if (raw.isNullOrBlank()) return null
        val arr = runCatching { AnchorJson.parse(raw) as? List<*> }.getOrNull() ?: return null
        return arr.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
    }
}
