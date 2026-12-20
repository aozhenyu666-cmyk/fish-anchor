package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppDailyUsage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DailyUsageSummary
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UsageBucket
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UsageModels
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import android.app.usage.UsageStatsManager
import java.util.Calendar
import java.util.TimeZone

/**
 * Companion Next usage collector: merges Android UsageStatsManager with A11yUsageStopwatch
 * taking per-package maximum so OriginOS restrictions never freeze counts at 0m.
 */
object UsageStatsCollector {
    fun hasPermission(context: Context): Boolean = runCatching {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return false
        val end = System.currentTimeMillis()
        val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, end - 3_600_000L, end)
        !stats.isNullOrEmpty()
    }.getOrDefault(false)

    fun collectToday(context: Context, nowMs: Long = System.currentTimeMillis()): DailyUsageSummary {
        val app = context.applicationContext ?: context
        val dayKey = NextDb.todayKey(nowMs)
        val fallback = A11yUsageStopwatch.buildFallbackSummary(app, dayKey)
        val mergedSec = HashMap<String, Long>()
        fallback?.topApps?.forEach { mergedSec[it.pkg] = it.foregroundSec.toLong() }

        runCatching {
            val usm = app.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            if (usm != null) {
                val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply {
                    timeInMillis = nowMs
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, cal.timeInMillis, nowMs)
                stats?.forEach { st ->
                    val pkg = st.packageName?.trim().orEmpty()
                    val sec = (st.totalTimeInForeground / 1000L).coerceAtLeast(0L)
                    if (pkg.isNotEmpty() && sec > 0L) {
                        mergedSec[pkg] = maxOf(mergedSec[pkg] ?: 0L, sec)
                    }
                }
            }
        }

        val blacklist = NextPrefs.blacklistPackages(app).toSet()
        val hybrid = NextPrefs.bufferHybridPackages(app).toSet()
        val studyTools = NextPrefs.studyToolPackages(app).toSet()
        val pm = app.packageManager

        var studySec = 0L
        var aiSec = 0L
        var greySec = 0L
        var entSec = 0L
        val apps = ArrayList<AppDailyUsage>()

        for ((pkg, sec) in mergedSec) {
            if (sec < 10L || pkg == app.packageName) continue
            val bucket = when {
                pkg in blacklist -> UsageBucket.L4_ENTERTAINMENT
                pkg in hybrid -> UsageBucket.L35_GREY_ZONE
                else -> UsageModels.classifyPackage(pkg, blacklist, studyTools, app.packageName)
            }
            when (bucket) {
                UsageBucket.L1_STUDY -> studySec += sec
                UsageBucket.L2_AI -> {
                    studySec += sec
                    aiSec += sec
                }
                UsageBucket.L35_GREY_ZONE -> greySec += sec
                UsageBucket.L4_ENTERTAINMENT -> entSec += sec
                else -> Unit
            }
            val label = resolveLabel(pm, pkg)
            apps.add(
                AppDailyUsage(
                    day = dayKey,
                    pkg = pkg,
                    appLabel = label,
                    bucket = bucket,
                    foregroundMin = ((sec + 29L) / 60L).toInt().coerceAtLeast(1),
                    foregroundSec = sec.toInt().coerceAtLeast(1),
                    launchesOrHits = 0,
                ),
            )
        }
        val sorted = apps.sortedByDescending { it.foregroundSec }.take(16)
        return DailyUsageSummary(
            day = dayKey,
            studyMin = ((studySec + 29L) / 60L).toInt(),
            aiMin = ((aiSec + 29L) / 60L).toInt(),
            rawGreyZoneMin = ((greySec + 29L) / 60L).toInt(),
            exemptedWorkdayGreyMin = 0,
            entertainmentMin = ((entSec + 29L) / 60L).toInt(),
            blacklistAttempts = NextPrefs.blacklistAttemptsToday(app, dayKey),
            topApps = sorted,
            unlockCount = 0,
            appSwitchCount = 0,
            hourlyStudyMin = fallback?.hourlyStudyMin ?: List(24) { 0 },
            hourlyGreyMin = fallback?.hourlyGreyMin ?: List(24) { 0 },
            hourlyTotalMin = fallback?.hourlyTotalMin ?: List(24) { 0 },
            hourlyAiMin = fallback?.hourlyAiMin ?: List(24) { 0 },
            hourlyEntMin = fallback?.hourlyEntMin ?: List(24) { 0 },
        )
    }

    fun resolveLabel(pm: PackageManager, pkg: String): String = runCatching {
        val ai: ApplicationInfo = if (Build.VERSION.SDK_INT >= 33) {
            pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(pkg, 0)
        }
        pm.getApplicationLabel(ai).toString()
    }.getOrDefault(pkg.substringAfterLast('.'))

    fun getTodayTopApps(context: Context, limit: Int = 8): List<AppDailyUsage> =
        collectToday(context).topApps.take(limit.coerceIn(1, 20))

    fun getTodayPkgSeconds(context: Context, pkg: String): Int {
        val a11ySec = A11yUsageStopwatch.getTodaySecondsForPkg(context, pkg)
        val usmSec = collectToday(context).topApps.firstOrNull { it.pkg == pkg }?.foregroundSec ?: 0
        return maxOf(a11ySec, usmSec)
    }

    fun getTodayTotalEntertainmentSec(context: Context): Int {
        val blk = NextPrefs.blacklistPackages(context).toSet()
        val a11y = A11yUsageStopwatch.getTodayTotalEntertainmentSec(context, blk)
        val summary = collectToday(context)
        val usm = summary.topApps.filter { it.pkg in blk }.sumOf { it.foregroundSec }
        return maxOf(a11y, usm)
    }
}
