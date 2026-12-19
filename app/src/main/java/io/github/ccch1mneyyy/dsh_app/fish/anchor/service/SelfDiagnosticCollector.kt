package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.app.AlarmManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import io.github.ccch1mneyyy.dsh_app.fish.anchor.BuildConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DiagnosticIncidentRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PredictionEvolutionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import java.io.File
import java.util.UUID

/**
 * Real code-level self-diagnostic collector.
 * Records actual background kills, A11y/Shizuku drops, bypass attempts, and UI errors into SQLite
 * and exports a concrete `optimization_brief.md` for external AI coding agents.
 */
object SelfDiagnosticCollector {

    fun record(
        context: Context,
        category: String,
        source: String,
        detail: Map<String, Any?>,
    ) {
        val app = context.applicationContext ?: context
        val row = DiagnosticIncidentRow(
            id = "inc_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}",
            category = category,
            source = source,
            detailJson = AnchorJson.encode(detail),
            appVersion = BuildConfig.VERSION_NAME,
            createdMs = System.currentTimeMillis(),
        )
        YumaoDb.persistAsync {
            runCatching { YumaoDb.get(app).insertDiagnosticIncident(row) }
        }
    }

    fun collectHealthMap(context: Context): LinkedHashMap<String, Any?> {
        val app = context.applicationContext ?: context
        val a11yAlive = AnchorA11yService.instance != null
        val usageOk = UsageStatsCollector.hasUsageStatsAccess(app)
        val overlayOk = runCatching { Settings.canDrawOverlays(app) }.getOrDefault(false)
        val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryIgnored = pm?.isIgnoringBatteryOptimizations(app.packageName) ?: false
        val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val exactAlarmOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am?.canScheduleExactAlarms() ?: false
        } else true
        val (shizukuOk, shizukuCode) = ShizukuProbeClient.checkStatus()
        val offlineSelfHeal = A11ySelfHealer.hasOfflineSecureWritePermission(app)
        val guardianAlive = AnchorGuardianService.isRunning()
        return linkedMapOf(
            "a11yAlive" to a11yAlive,
            "usageStatsOk" to usageOk,
            "overlayOk" to overlayOk,
            "batteryIgnored" to batteryIgnored,
            "exactAlarmOk" to exactAlarmOk,
            "shizukuOk" to shizukuOk,
            "shizukuCode" to shizukuCode,
            "offlineSelfHeal" to offlineSelfHeal,
            "guardianAlive" to guardianAlive,
            "allCoreGreen" to (a11yAlive && usageOk && overlayOk && batteryIgnored && exactAlarmOk),
        )
    }

    fun exportOptimizationBrief(context: Context): Pair<File, String> {
        val app = context.applicationContext ?: context
        val db = YumaoDb.get(app)
        val dayKey = YumaoDb.todayKey()
        val policy = RuntimePolicyStore.load(app)
        val health = collectHealthMap(app)
        val incidents = db.listRecentDiagnosticIncidents(limit = 60)
        val tuningLogs = db.listRecentPredictionTuningLogs(limit = 15)
        val md = PredictionEvolutionEngine.buildOptimizationBriefMarkdown(
            dayKey = dayKey,
            appVersion = BuildConfig.VERSION_NAME,
            policy = policy,
            healthMap = health,
            incidents = incidents,
            tuningLogs = tuningLogs,
        )
        val dir = File(app.filesDir, "diagnostics").apply { mkdirs() }
        val file = File(dir, "optimization_brief.md")
        file.writeText(md, Charsets.UTF_8)
        return file to md
    }
}
