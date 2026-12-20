package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppDailyUsage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DailyUsageSummary
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UsageBucket
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UsageModels
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import java.util.Calendar
import java.util.TimeZone

/**
 * V20.0 Unbreakable Accessibility Foreground Stopwatch:
 * Accumulates real screen-on foreground seconds per package and per hour directly from Accessibility ticks,
 * persisted per logical day in SharedPreferences. Guarantees `studyMin / aiMin / greyMin / entMin` and
 * the 24h strip NEVER freeze at 0m on OriginOS / restricted UsageEvents devices.
 */
object A11yUsageStopwatch {
    private const val PREF_NAME = "yumao_a11y_stopwatch"
    private val lock = Any()
    private var loadedDay = ""
    private val secByPkg = HashMap<String, Long>()
    private val hourlyStudySec = LongArray(24)
    private val hourlyAiSec = LongArray(24)
    private val hourlyGreySec = LongArray(24)
    private val hourlyEntSec = LongArray(24)
    private val hourlyTotalSec = LongArray(24)
    private var lastTickWallMs = 0L
    private var lastFlushWallMs = 0L
    private val recentEntTicks = ArrayDeque<Pair<Long, Int>>() // (wallMs, deltaSec) for 10m anti-hop-bypass

    fun recordForegroundTick(
        context: Context,
        pkg: String,
        nowWallMs: Long = System.currentTimeMillis(),
    ) {
        val cleanPkg = pkg.trim()
        if (cleanPkg.isEmpty()) return
        val app = context.applicationContext ?: context
        val dayKey = NextDb.todayKey(nowWallMs)
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = nowWallMs }
        val hr = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)

        synchronized(lock) {
            ensureLoadedLocked(app, dayKey)
            val rawDeltaSec = if (lastTickWallMs in 1L until nowWallMs) {
                ((nowWallMs - lastTickWallMs) / 1000L).toInt().coerceIn(1, 15)
            } else {
                2
            }
            lastTickWallMs = nowWallMs
            secByPkg[cleanPkg] = (secByPkg[cleanPkg] ?: 0L) + rawDeltaSec
            hourlyTotalSec[hr] += rawDeltaSec
            val bucket = UsageModels.classifyPackage(
                pkg = cleanPkg,
                blacklistPkgs = NextPrefs.blacklistPackages(app) + NextPrefs.bufferHybridPackages(app),
                studyToolPkgs = NextPrefs.studyToolPackages(app),
                ownPackage = app.packageName,
            )
            when (bucket) {
                UsageBucket.L1_STUDY -> hourlyStudySec[hr] += rawDeltaSec
                UsageBucket.L2_AI -> {
                    hourlyStudySec[hr] += rawDeltaSec
                    hourlyAiSec[hr] += rawDeltaSec
                }
                UsageBucket.L35_GREY_ZONE -> hourlyGreySec[hr] += rawDeltaSec
                UsageBucket.L4_ENTERTAINMENT -> {
                    hourlyEntSec[hr] += rawDeltaSec
                    recentEntTicks.addLast(nowWallMs to rawDeltaSec)
                    while (recentEntTicks.isNotEmpty() && nowWallMs - recentEntTicks.first().first > 600_000L) {
                        recentEntTicks.removeFirst()
                    }
                }
                else -> Unit
            }
            if (nowWallMs - lastFlushWallMs >= 15_000L) {
                flushLocked(app, dayKey)
                lastFlushWallMs = nowWallMs
            }
        }
    }

    fun getTodaySecondsForPkg(context: Context, pkg: String, nowWallMs: Long = System.currentTimeMillis()): Int {
        val clean = pkg.trim()
        if (clean.isEmpty()) return 0
        val app = context.applicationContext ?: context
        val dayKey = NextDb.todayKey(nowWallMs)
        synchronized(lock) {
            ensureLoadedLocked(app, dayKey)
            return (secByPkg[clean] ?: 0L).toInt().coerceAtLeast(0)
        }
    }

    fun getTodayTotalEntertainmentSec(
        context: Context,
        blacklistPkgs: Set<String>,
        nowWallMs: Long = System.currentTimeMillis(),
    ): Int {
        if (blacklistPkgs.isEmpty()) return 0
        val app = context.applicationContext ?: context
        val dayKey = NextDb.todayKey(nowWallMs)
        synchronized(lock) {
            ensureLoadedLocked(app, dayKey)
            return blacklistPkgs.sumOf { (secByPkg[it] ?: 0L).toInt() }.coerceAtLeast(0)
        }
    }

    fun getRolling10mEntertainmentHopSec(nowWallMs: Long = System.currentTimeMillis()): Int {
        synchronized(lock) {
            while (recentEntTicks.isNotEmpty() && nowWallMs - recentEntTicks.first().first > 600_000L) {
                recentEntTicks.removeFirst()
            }
            return recentEntTicks.sumOf { it.second }.coerceAtLeast(0)
        }
    }

    fun resetGapOnScreenOff() {
        synchronized(lock) {
            lastTickWallMs = 0L
        }
    }

    fun buildFallbackSummary(context: Context, dayKey: String): DailyUsageSummary? {
        val app = context.applicationContext ?: context
        val snapshotPkg: Map<String, Long>
        val hStudy: IntArray
        val hAi: IntArray
        val hGrey: IntArray
        val hEnt: IntArray
        val hTot: IntArray
        synchronized(lock) {
            ensureLoadedLocked(app, dayKey)
            if (secByPkg.isEmpty()) return null
            snapshotPkg = HashMap(secByPkg)
            hStudy = IntArray(24) { ((hourlyStudySec[it] + 29L) / 60L).toInt() }
            hAi = IntArray(24) { ((hourlyAiSec[it] + 29L) / 60L).toInt() }
            hGrey = IntArray(24) { ((hourlyGreySec[it] + 29L) / 60L).toInt() }
            hEnt = IntArray(24) { ((hourlyEntSec[it] + 29L) / 60L).toInt() }
            hTot = IntArray(24) { ((hourlyTotalSec[it] + 29L) / 60L).toInt() }
        }

        val blacklist = (NextPrefs.blacklistPackages(app) + NextPrefs.bufferHybridPackages(app)).toSet()
        val studyTools = NextPrefs.studyToolPackages(app).toSet()
        val pm = app.packageManager

        var studySec = 0L
        var aiSec = 0L
        var greySec = 0L
        var entSec = 0L
        val appStats = ArrayList<AppDailyUsage>(snapshotPkg.size)

        for ((pkg, sec) in snapshotPkg) {
            if (sec < 10L) continue
            val bucket = UsageModels.classifyPackage(pkg, blacklist, studyTools, app.packageName)
            when (bucket) {
                UsageBucket.L1_STUDY -> studySec += sec
                UsageBucket.L2_AI -> aiSec += sec
                UsageBucket.L35_GREY_ZONE -> greySec += sec
                UsageBucket.L4_ENTERTAINMENT -> entSec += sec
                else -> Unit
            }
            val label = runCatching {
                val ai: ApplicationInfo = if (Build.VERSION.SDK_INT >= 33) {
                    pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getApplicationInfo(pkg, 0)
                }
                pm.getApplicationLabel(ai).toString()
            }.getOrDefault(pkg.substringAfterLast('.'))
            appStats.add(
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
        val sortedApps = appStats.sortedByDescending { it.foregroundMin }.take(25)
        return DailyUsageSummary(
            day = dayKey,
            studyMin = ((studySec + 29L) / 60L).toInt(),
            aiMin = ((aiSec + 29L) / 60L).toInt(),
            rawGreyZoneMin = ((greySec + 29L) / 60L).toInt(),
            exemptedWorkdayGreyMin = 0,
            entertainmentMin = ((entSec + 29L) / 60L).toInt(),
            blacklistAttempts = 0,
            topApps = sortedApps,
            unlockCount = 0,
            appSwitchCount = 0,
            hourlyStudyMin = hStudy.toList(),
            hourlyGreyMin = hGrey.toList(),
            hourlyTotalMin = hTot.toList(),
            hourlyAiMin = hAi.toList(),
            hourlyEntMin = hEnt.toList(),
        )
    }

    private fun ensureLoadedLocked(app: Context, dayKey: String) {
        if (loadedDay == dayKey) return
        loadedDay = dayKey
        secByPkg.clear()
        hourlyStudySec.fill(0L)
        hourlyAiSec.fill(0L)
        hourlyGreySec.fill(0L)
        hourlyEntSec.fill(0L)
        hourlyTotalSec.fill(0L)

        val prefs = app.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        if (prefs.getString("day", "") != dayKey) return
        val pkgJson = prefs.getString("pkgs_json", "").orEmpty()
        val pkgMap = runCatching { AnchorJson.parse(pkgJson) as? Map<*, *> }.getOrNull()
        pkgMap?.forEach { (k, v) ->
            val p = k?.toString()?.trim().orEmpty()
            val s = (v as? Number)?.toLong() ?: 0L
            if (p.isNotEmpty() && s > 0L) secByPkg[p] = s
        }
        fun loadArr(key: String, target: LongArray) {
            val rawArr = prefs.getString(key, "").orEmpty()
            val arr = runCatching { AnchorJson.parse(rawArr) as? List<*> }.getOrNull() ?: return
            for (i in 0 until minOf(24, arr.size)) {
                target[i] = (arr[i] as? Number)?.toLong() ?: 0L
            }
        }
        loadArr("h_study", hourlyStudySec)
        loadArr("h_ai", hourlyAiSec)
        loadArr("h_grey", hourlyGreySec)
        loadArr("h_ent", hourlyEntSec)
        loadArr("h_tot", hourlyTotalSec)
    }

    private fun flushLocked(app: Context, dayKey: String) {
        val prefs = app.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString("day", dayKey)
            .putString("pkgs_json", AnchorJson.encode(secByPkg))
            .putString("h_study", AnchorJson.encode(hourlyStudySec.toList()))
            .putString("h_ai", AnchorJson.encode(hourlyAiSec.toList()))
            .putString("h_grey", AnchorJson.encode(hourlyGreySec.toList()))
            .putString("h_ent", AnchorJson.encode(hourlyEntSec.toList()))
            .putString("h_tot", AnchorJson.encode(hourlyTotalSec.toList()))
            .apply()
    }
}
