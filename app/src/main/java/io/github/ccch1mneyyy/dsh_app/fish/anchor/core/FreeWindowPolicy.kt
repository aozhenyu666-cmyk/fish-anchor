package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pure JVM-testable 3-color daily rhythm policy:
 * - Red Night Hard Lock (default 23:30–07:30): zero free windows allowed, always hard frozen.
 * - Green Free Window ("放风绿洲", default 12:00–13:30 & 21:30–22:30):
 *   unconditional legal relaxation (Shizuku unsuspend, no nag), forcibly refrozen & flipped to 3m silence at end.
 * - Orange Daytime Climb Focus: short sprints + partial-pass carry-over + high-friction gray-zone permits.
 */
data class TimeWindowRange(
    val startMin: Int,
    val endMin: Int,
) {
    fun normalized(): TimeWindowRange = TimeWindowRange(
        startMin = startMin.coerceIn(0, 1439),
        endMin = endMin.coerceIn(0, 1439),
    )

    fun contains(minuteOfDay: Int): Boolean {
        val m = minuteOfDay.coerceIn(0, 1439)
        return if (startMin <= endMin) {
            m in startMin..endMin
        } else {
            m >= startMin || m <= endMin
        }
    }

    fun format(): String = "${AnchorConfig.formatMinutesOfDay(startMin)}-${AnchorConfig.formatMinutesOfDay(endMin)}"

    fun toMap(): Map<String, Any?> = linkedMapOf("startMin" to startMin, "endMin" to endMin)

    companion object {
        fun fromMap(m: Map<*, *>): TimeWindowRange? {
            val s = (m["startMin"] as? Number)?.toInt() ?: return null
            val e = (m["endMin"] as? Number)?.toInt() ?: return null
            return TimeWindowRange(s, e).normalized()
        }

        fun parseList(raw: String): List<TimeWindowRange> {
            val res = ArrayList<TimeWindowRange>()
            for (token in raw.split(',', '，', ';', '\n')) {
                val clean = token.trim()
                if (clean.isEmpty()) continue
                val m = Regex("^(\\d{1,2})[:：](\\d{1,2})\\s*[-~到至]\\s*(\\d{1,2})[:：](\\d{1,2})$")
                    .matchEntire(clean) ?: continue
                val sh = m.groupValues[1].toIntOrNull() ?: continue
                val sm = m.groupValues[2].toIntOrNull() ?: continue
                val eh = m.groupValues[3].toIntOrNull() ?: continue
                val em = m.groupValues[4].toIntOrNull() ?: continue
                if (sh in 0..23 && sm in 0..59 && eh in 0..23 && em in 0..59) {
                    res.add(TimeWindowRange(sh * 60 + sm, eh * 60 + em))
                }
            }
            return res.distinct().take(6)
        }

        fun formatList(list: List<TimeWindowRange>): String = list.joinToString(", ") { it.format() }
    }
}

object FreeWindowPolicy {
    val DEFAULT_FREE_WINDOWS: List<TimeWindowRange> = listOf(
        TimeWindowRange(12 * 60, 13 * 60 + 30),
        TimeWindowRange(21 * 60 + 30, 22 * 60 + 30),
    )

    fun isInNightHardLock(minuteOfDay: Int, config: AnchorConfig): Boolean {
        val m = minuteOfDay.coerceIn(0, 1439)
        val start = config.nightHardLockStartMin.coerceIn(0, 1439)
        val end = config.nightHardLockEndMin.coerceIn(0, 1439)
        if (start == end) return false
        return if (start < end) {
            m in start until end
        } else {
            m >= start || m < end
        }
    }

    fun activeFreeWindow(minuteOfDay: Int, config: AnchorConfig): TimeWindowRange? {
        if (!config.lockEnabled || config.pureBrickMode) return null
        if (isInNightHardLock(minuteOfDay, config)) return null
        val m = minuteOfDay.coerceIn(0, 1439)
        return config.freeWindows.firstOrNull { win ->
            val n = win.normalized()
            if (n.startMin == n.endMin) false
            else if (n.startMin < n.endMin) m in n.startMin until n.endMin
            else m >= n.startMin || m < n.endMin
        }?.normalized()
    }

    fun remainingMinutesInFreeWindow(minuteOfDay: Int, config: AnchorConfig): Int {
        val win = activeFreeWindow(minuteOfDay, config) ?: return 0
        val m = minuteOfDay.coerceIn(0, 1439)
        return if (win.startMin < win.endMin) {
            (win.endMin - m).coerceAtLeast(1)
        } else {
            if (m >= win.startMin) (1440 - m + win.endMin).coerceAtLeast(1)
            else (win.endMin - m).coerceAtLeast(1)
        }
    }

    fun minutesUntilNextFreeWindow(minuteOfDay: Int, config: AnchorConfig): Int {
        if (config.freeWindows.isEmpty()) return -1
        if (activeFreeWindow(minuteOfDay, config) != null) return 0
        val m = minuteOfDay.coerceIn(0, 1439)
        var best = Int.MAX_VALUE
        for (raw in config.freeWindows) {
            val n = raw.normalized()
            if (isInNightHardLock(n.startMin, config)) continue
            val delta = if (n.startMin > m) n.startMin - m else 1440 - m + n.startMin
            if (delta < best) best = delta
        }
        return if (best == Int.MAX_VALUE) -1 else best
    }
}
