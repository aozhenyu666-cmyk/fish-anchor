package io.github.ccch1mneyyy.dsh_app.fish.anchor.data

import android.content.Context
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayModeOverride
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayModeSnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayModeTruthEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RuntimePolicyConfig
import java.io.File

/**
 * Local file-backed hot config store (`filesDir/config/runtime_policy.json` + `history/vN.json`).
 * Zero app reinstall required to tune thresholds; every update writes a versioned backup for 1-tap rollback.
 */
object RuntimePolicyStore {
    private const val DIR_NAME = "config"
    private const val HISTORY_DIR = "history"
    private const val FILE_NAME = "runtime_policy.json"
    private const val MAX_HISTORY = 20

    @Volatile private var cached: RuntimePolicyConfig? = null

    private fun configFile(ctx: Context): File =
        File(File(ctx.filesDir, DIR_NAME).apply { mkdirs() }, FILE_NAME)

    private fun historyDir(ctx: Context): File =
        File(File(ctx.filesDir, DIR_NAME), HISTORY_DIR).apply { mkdirs() }

    @Synchronized
    fun load(context: Context): RuntimePolicyConfig {
        cached?.let { return it }
        val app = context.applicationContext ?: context
        val f = configFile(app)
        val parsed = if (f.exists()) {
            runCatching { RuntimePolicyConfig.fromJson(f.readText(Charsets.UTF_8)) }.getOrDefault(RuntimePolicyConfig())
        } else {
            val init = RuntimePolicyConfig(updatedAtMs = System.currentTimeMillis())
            persistInternal(app, init, snapshotHistory = true)
            init
        }
        cached = parsed
        return parsed
    }

    @Synchronized
    fun save(
        context: Context,
        next: RuntimePolicyConfig,
        updatedBy: String,
        changeReason: String,
    ): RuntimePolicyConfig {
        val app = context.applicationContext ?: context
        val current = load(app)
        val stamped = next.normalized().copy(
            version = (maxOf(current.version, next.version - 1) + 1),
            updatedAtMs = System.currentTimeMillis(),
            updatedBy = updatedBy.ifBlank { "user" },
            changeReason = changeReason.ifBlank { "手动热更新配置" },
        )
        persistInternal(app, stamped, snapshotHistory = true)
        cached = stamped
        return stamped
    }

    @Synchronized
    fun setDayModeOverride(
        context: Context,
        mode: DayModeOverride,
        durationHours: Int = 24,
    ): RuntimePolicyConfig {
        val app = context.applicationContext ?: context
        val cur = load(app)
        val untilMs = if (mode == DayModeOverride.AUTO_CALENDAR) 0L
        else System.currentTimeMillis() + durationHours.coerceIn(1, 168) * 3_600_000L
        return save(
            app,
            cur.copy(dayModeTruth = cur.dayModeTruth.copy(mode = mode, overrideUntilMs = untilMs)),
            updatedBy = "user",
            changeReason = "切换唯一工作日/周末模式 -> ${mode.label}",
        )
    }

    fun currentDayMode(context: Context, nowMs: Long = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TestClock.nowMs(context)): DayModeSnapshot =
        DayModeTruthEngine.resolve(load(context), nowMs)

    @Synchronized
    fun listHistoryVersions(context: Context): List<Int> {
        val app = context.applicationContext ?: context
        return historyDir(app).listFiles()
            ?.mapNotNull { Regex("^v(\\d+)\\.json$").find(it.name)?.groupValues?.get(1)?.toIntOrNull() }
            ?.sortedDescending()
            .orEmpty()
    }

    @Synchronized
    fun rollbackToVersion(context: Context, targetVersion: Int): RuntimePolicyConfig? {
        val app = context.applicationContext ?: context
        val f = File(historyDir(app), "v$targetVersion.json")
        if (!f.exists()) return null
        val restored = runCatching { RuntimePolicyConfig.fromJson(f.readText(Charsets.UTF_8)) }.getOrNull() ?: return null
        val current = load(app)
        val next = restored.normalized().copy(
            version = current.version + 1,
            updatedAtMs = System.currentTimeMillis(),
            updatedBy = "rollback",
            changeReason = "一键回滚至 v$targetVersion（${restored.changeReason}）",
        )
        persistInternal(app, next, snapshotHistory = true)
        cached = next
        return next
    }

    @Synchronized
    fun rollbackPrevious(context: Context): RuntimePolicyConfig? {
        val app = context.applicationContext ?: context
        val curVer = load(app).version
        val prev = listHistoryVersions(app).firstOrNull { it < curVer } ?: return null
        return rollbackToVersion(app, prev)
    }

    @Synchronized
    fun resetCacheForTests() {
        cached = null
    }

    private fun persistInternal(app: Context, cfg: RuntimePolicyConfig, snapshotHistory: Boolean) {
        runCatching {
            val json = cfg.toJson()
            configFile(app).writeText(json, Charsets.UTF_8)
            if (snapshotHistory) {
                val hDir = historyDir(app)
                File(hDir, "v${cfg.version}.json").writeText(json, Charsets.UTF_8)
                val files = hDir.listFiles()?.sortedByDescending {
                    Regex("^v(\\d+)\\.json$").find(it.name)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                }.orEmpty()
                if (files.size > MAX_HISTORY) {
                    files.drop(MAX_HISTORY).forEach { runCatching { it.delete() } }
                }
            }
        }
    }
}
