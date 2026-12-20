package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import android.content.Context
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import java.util.Calendar
import java.util.TimeZone

/**
 * Unified clock abstraction for real execution vs Test Mode time override & 60x speed scaling.
 * Replaces manual phone timezone hacks; auto-resets cleanly when Test Mode is turned off.
 */
object TestClock {
    private val SHANGHAI_TZ: TimeZone = TimeZone.getTimeZone("Asia/Shanghai")

    fun isTestMode(context: Context): Boolean =
        runCatching { NextPrefs.testModeEnabled(context) }.getOrDefault(false)

    fun speedMultiplier(context: Context): Int {
        if (!isTestMode(context)) return 1
        return runCatching { NextPrefs.testSpeedMultiplier(context) }.getOrDefault(1).let {
            if (it >= 60) 60 else 1
        }
    }

    fun nowMs(context: Context, realWallMs: Long = System.currentTimeMillis()): Long {
        if (!isTestMode(context)) return realWallMs
        val base = runCatching { NextPrefs.testMockBaseMs(context) }.getOrDefault(0L)
        val setAt = runCatching { NextPrefs.testMockSetWallMs(context) }.getOrDefault(0L)
        if (base <= 0L || setAt <= 0L) return realWallMs
        val elapsed = (realWallMs - setAt).coerceAtLeast(0L)
        return base + elapsed
    }

    fun scaleDurationMs(context: Context, realDurationMs: Long, minMs: Long = 3_000L): Long {
        val speed = speedMultiplier(context)
        if (speed <= 1) return realDurationMs
        return (realDurationMs / speed).coerceAtLeast(minMs)
    }

    /** Builds a deterministic epoch timestamp for a given ISO day (1=Mon..7=Sun) and HH:mm in Asia/Shanghai. */
    fun buildPresetEpochMs(
        isoDayOfWeek: Int,
        hour: Int,
        minute: Int,
        anchorMs: Long = System.currentTimeMillis(),
    ): Long {
        val cal = Calendar.getInstance(SHANGHAI_TZ).apply {
            timeInMillis = anchorMs
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val curIso = DayModeTruthEngine.calendarDowToIso(cal.get(Calendar.DAY_OF_WEEK))
        val targetIso = isoDayOfWeek.coerceIn(1, 7)
        cal.add(Calendar.DAY_OF_YEAR, targetIso - curIso)
        return cal.timeInMillis
    }

    fun presetToEpochMs(code: String, anchorMs: Long = System.currentTimeMillis()): Long = when (code) {
        "mon_0900" -> buildPresetEpochMs(1, 9, 0, anchorMs)
        "mon_2030" -> buildPresetEpochMs(1, 20, 30, anchorMs)
        "diary_2205" -> {
            val cal = Calendar.getInstance(SHANGHAI_TZ).apply {
                timeInMillis = anchorMs
                set(Calendar.HOUR_OF_DAY, 22); set(Calendar.MINUTE, 5); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            cal.timeInMillis
        }
        "curfew_2335" -> buildPresetEpochMs(1, 23, 35, anchorMs)
        else -> 0L
    }
}
