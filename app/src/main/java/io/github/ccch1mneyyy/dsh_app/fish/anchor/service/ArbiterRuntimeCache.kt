package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.os.Looper
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * V15 Zero-Jank Main-Thread Hot Cache:
 * Keeps today's verification units and daily study/AI usage totals in volatile memory refreshed by a
 * single background daemon thread so `AnchorA11yService` & `EntertainmentFreezeController` perform ZERO
 * synchronous SQLite queries on the Accessibility/UI main thread (eliminating OriginOS ANR/unbind drops).
 */
object ArbiterRuntimeCache {
    private const val CACHE_TTL_MS = 20_000L

    private val bgExec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoRuntimeCache").apply { isDaemon = true }
    }
    private val refreshing = AtomicBoolean(false)

    @Volatile private var lastRefreshWallMs: Long = 0L
    @Volatile private var cachedDayKey: String = ""
    @Volatile private var cachedVerifiedTotal: Int = 0
    @Volatile private var cachedVerifiedAm: Int = 0
    @Volatile private var cachedVerifiedPm: Int = 0
    @Volatile private var cachedStudyMin: Int = 0
    @Volatile private var cachedAiMin: Int = 0

    fun getTodayVerificationTriple(context: Context): Triple<Int, Int, Int> {
        val app = context.applicationContext ?: context
        val now = System.currentTimeMillis()
        val today = YumaoDb.todayKey(now)
        if (cachedDayKey != today || (now - lastRefreshWallMs) >= CACHE_TTL_MS) {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                refreshAsync(app)
            } else {
                refreshSync(app, now)
            }
        }
        return if (cachedDayKey == today || cachedDayKey.isEmpty()) {
            Triple(cachedVerifiedTotal, cachedVerifiedAm, cachedVerifiedPm)
        } else {
            Triple(0, 0, 0)
        }
    }

    fun getTodayStudyAndAiMin(context: Context): Pair<Int, Int> {
        val app = context.applicationContext ?: context
        val now = System.currentTimeMillis()
        val today = YumaoDb.todayKey(now)
        if (cachedDayKey != today || (now - lastRefreshWallMs) >= CACHE_TTL_MS) {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                refreshAsync(app)
            } else {
                refreshSync(app, now)
            }
        }
        return if (cachedDayKey == today || cachedDayKey.isEmpty()) {
            cachedStudyMin to cachedAiMin
        } else {
            0 to 0
        }
    }

    fun invalidateAndRefreshAsync(context: Context) {
        lastRefreshWallMs = 0L
        refreshAsync(context)
    }

    fun refreshIfStaleSync(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val app = context.applicationContext ?: context
        val today = YumaoDb.todayKey(nowMs)
        if (cachedDayKey != today || (nowMs - lastRefreshWallMs) >= CACHE_TTL_MS) {
            refreshSync(app, nowMs)
        }
    }

    fun refreshAsync(context: Context) {
        val app = context.applicationContext ?: context
        if (!refreshing.compareAndSet(false, true)) return
        bgExec.execute {
            try {
                refreshSync(app, System.currentTimeMillis())
            } finally {
                refreshing.set(false)
            }
        }
    }

    private fun refreshSync(app: Context, nowMs: Long) {
        runCatching {
            val db = YumaoDb.get(app)
            val today = YumaoDb.todayKey(nowMs)
            val (t, am, pm) = db.countTodayVerificationUnits(today)
            val usage = db.summarizeDays(1).firstOrNull { it.day == today }
            cachedVerifiedTotal = t
            cachedVerifiedAm = am
            cachedVerifiedPm = pm
            cachedStudyMin = usage?.studyMin ?: 0
            cachedAiMin = usage?.aiMin ?: 0
            cachedDayKey = today
            lastRefreshWallMs = nowMs
        }
    }
}
