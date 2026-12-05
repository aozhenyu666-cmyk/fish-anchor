package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DailyUsageSnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RawUsageEvent
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UsageSessionAggregator
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.AnchorStore
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pure local Android UsageEvents collector using existing `PACKAGE_USAGE_STATS` permission.
 * Aggregates daily per-app foreground sessions off the main thread and persists 3-color Time P&L into `AnchorStore`.
 */
object DailyUsageStatsCollector {
    private val usageExec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "AnchorUsageStats").apply { isDaemon = true }
    }
    private val refreshing = AtomicBoolean(false)
    @Volatile private var lastRefreshWallMs: Long = 0L

    fun refreshIfStale(context: Context, maxAgeMs: Long = 60_000L): DailyUsageSnapshot? {
        val app = context.applicationContext ?: context
        AnchorStore.init(app)
        val nowWall = System.currentTimeMillis()
        val day = AnchorStore.todayKey(nowWall)
        val cached = AnchorStore.usageHistory(app).snapshotFor(day)
        if ((cached == null || nowWall - lastRefreshWallMs >= maxAgeMs || maxAgeMs <= 0L) && refreshing.compareAndSet(false, true)) {
            usageExec.execute {
                try {
                    collectNow(app, System.currentTimeMillis())
                } finally {
                    refreshing.set(false)
                }
            }
        }
        return cached
    }

    fun collectNow(context: Context, nowWall: Long = System.currentTimeMillis()): DailyUsageSnapshot? {
        val app = context.applicationContext ?: context
        if (!LiveSignalEngine.hasUsageStatsAccess(app)) return null
        val usm = app.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val tz = TimeZone.getTimeZone("Asia/Shanghai")
        val cal = Calendar.getInstance(tz).apply {
            timeInMillis = nowWall
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayStartWall = cal.timeInMillis
        val queryStart = (dayStartWall - 30 * 60_000L).coerceAtLeast(0L)
        val eventsObj = runCatching { usm.queryEvents(queryStart, nowWall) }.getOrNull() ?: return null

        val rawList = ArrayList<RawUsageEvent>()
        val ev = UsageEvents.Event()
        while (eventsObj.hasNextEvent()) {
            eventsObj.getNextEvent(ev)
            val pkg = ev.packageName.orEmpty()
            val t = when (ev.eventType) {
                1 -> RawUsageEvent.TYPE_RESUMED
                2 -> RawUsageEvent.TYPE_PAUSED
                16 -> RawUsageEvent.TYPE_SCREEN_NON_INTERACTIVE
                17 -> RawUsageEvent.TYPE_KEYGUARD_SHOWN
                else -> continue
            }
            rawList.add(RawUsageEvent(pkg = pkg, type = t, timestampWall = ev.timeStamp))
        }

        val pm = app.packageManager
        val labelsByPkg = HashMap<String, String>()
        for (e in rawList) {
            if (e.pkg.isNotEmpty() && !labelsByPkg.containsKey(e.pkg)) {
                val label = runCatching {
                    val ai = if (Build.VERSION.SDK_INT >= 33) {
                        pm.getApplicationInfo(e.pkg, PackageManager.ApplicationInfoFlags.of(0))
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getApplicationInfo(e.pkg, 0)
                    }
                    pm.getApplicationLabel(ai).toString()
                }.getOrNull().orEmpty()
                labelsByPkg[e.pkg] = label.ifBlank { e.pkg.substringAfterLast('.') }
            }
        }

        val day = AnchorStore.todayKey(nowWall)
        val cfg = AnchorStore.config(app)
        val snap = UsageSessionAggregator.aggregateEvents(
            day = day,
            events = rawList,
            labelsByPkg = labelsByPkg,
            config = cfg,
            dayStartWall = dayStartWall,
            nowWall = nowWall,
            ownPackage = app.packageName,
        )
        lastRefreshWallMs = nowWall
        AnchorStore.updateUsageHistory(app) { it.recordSnapshot(snap) }
        return AnchorStore.usageHistory(app).snapshotFor(day)
    }
}
