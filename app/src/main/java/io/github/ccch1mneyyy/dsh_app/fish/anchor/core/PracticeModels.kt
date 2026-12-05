package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Exponential-smoothing habit strength inspired by Loop Habit Tracker (`iSoron/uhabits`):
 * Missed days gently decay score rather than wiping progress to zero, protecting climb-phase morale.
 */
object PracticeStrengthPolicy {
    private const val DECAY = 0.88

    fun nextStrength(prevScore: Int, daysGap: Int, progressedToday: Boolean): Int {
        var score = prevScore.coerceIn(0, 100).toDouble() / 100.0
        val gap = daysGap.coerceIn(0, 30)
        if (gap > 0) {
            score *= DECAY.pow(gap.toDouble())
        }
        if (progressedToday) {
            score = score * DECAY + (1.0 - DECAY)
        }
        return (score * 100.0).roundToInt().coerceIn(0, 100)
    }
}

/**
 * MIT-inspired lightweight Practice track model from YouMingKaMi/SELF_OS_public
 * + exponential strength & invested minutes linked from Task / Usage completion.
 */
data class PracticeTrack(
    val id: String,
    val domain: String,
    val title: String,
    val nextAction: String,
    val status: String = STATUS_ACTIVE,
    val wakeDate: String = "",
    val weeklyTargetMin: Int = 120,
    val totalInvestedMin: Int = 0,
    val lastProgressDay: String = "",
    val strengthScore: Int = 0,
    val updatedAtWall: Long = 0L,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "id" to id,
        "domain" to domain,
        "title" to title,
        "nextAction" to nextAction,
        "status" to status,
        "wakeDate" to wakeDate,
        "weeklyTargetMin" to weeklyTargetMin,
        "totalInvestedMin" to totalInvestedMin,
        "lastProgressDay" to lastProgressDay,
        "strengthScore" to strengthScore,
        "updatedAtWall" to updatedAtWall,
    )

    companion object {
        const val STATUS_ACTIVE = "active"
        const val STATUS_PARKED = "parked"
        const val STATUS_DONE = "done"

        fun fromMap(m: Map<*, *>): PracticeTrack? {
            val title = (m["title"] as? String)?.trim().orEmpty()
            if (title.isEmpty()) return null
            val id = (m["id"] as? String)?.trim().orEmpty().ifBlank { "prac_${title.hashCode()}" }
            val rawSt = (m["status"] as? String)?.trim().orEmpty()
            val st = if (rawSt in setOf(STATUS_ACTIVE, STATUS_PARKED, STATUS_DONE)) rawSt else STATUS_ACTIVE
            return PracticeTrack(
                id = id,
                domain = (m["domain"] as? String)?.trim().orEmpty().ifBlank { "主线" }.take(24),
                title = title.take(80),
                nextAction = (m["nextAction"] as? String)?.trim().orEmpty().ifBlank { title }.take(140),
                status = st,
                wakeDate = (m["wakeDate"] as? String)?.trim().orEmpty().take(16),
                weeklyTargetMin = ((m["weeklyTargetMin"] as? Number)?.toInt() ?: 120).coerceIn(15, 2400),
                totalInvestedMin = ((m["totalInvestedMin"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                lastProgressDay = (m["lastProgressDay"] as? String)?.trim().orEmpty(),
                strengthScore = ((m["strengthScore"] as? Number)?.toInt() ?: 0).coerceIn(0, 100),
                updatedAtWall = (m["updatedAtWall"] as? Number)?.toLong() ?: 0L,
            )
        }
    }
}

data class PracticeState(
    val tracks: List<PracticeTrack> = emptyList(),
) {
    fun visibleFocusTracks(todayKey: String, limit: Int = 3): List<PracticeTrack> =
        tracks.asSequence()
            .filter { t ->
                t.status == PracticeTrack.STATUS_ACTIVE ||
                    (t.status == PracticeTrack.STATUS_PARKED && t.wakeDate.isNotBlank() && t.wakeDate <= todayKey)
            }
            .sortedWith(
                compareByDescending<PracticeTrack> { it.status == PracticeTrack.STATUS_ACTIVE }
                    .thenByDescending { it.updatedAtWall },
            )
            .take(limit.coerceIn(1, 6))
            .toList()

    fun needsPopupPrompt(todayKey: String, nowWall: Long): Boolean {
        val activeOrDue = visibleFocusTracks(todayKey, limit = 1)
        if (activeOrDue.isEmpty()) return true
        val latest = activeOrDue.maxOf { it.updatedAtWall }
        return latest > 0L && (nowWall - latest) >= 3L * 24L * 3600_000L
    }

    fun recordProgress(
        trackId: String,
        addedMin: Int,
        todayKey: String,
        nowWall: Long,
    ): PracticeState {
        val target = tracks.firstOrNull { it.id == trackId }
            ?: visibleFocusTracks(todayKey, limit = 1).firstOrNull()
            ?: return this
        val sameDay = target.lastProgressDay == todayKey
        val nextStrength = if (sameDay && target.strengthScore > 0) {
            target.strengthScore
        } else {
            val gap = if (target.lastProgressDay.isBlank()) 0 else 1
            PracticeStrengthPolicy.nextStrength(target.strengthScore, daysGap = gap, progressedToday = true)
        }
        return copy(
            tracks = tracks.map { t ->
                if (t.id == target.id) {
                    t.copy(
                        totalInvestedMin = t.totalInvestedMin + addedMin.coerceAtLeast(0),
                        lastProgressDay = todayKey,
                        strengthScore = nextStrength,
                        updatedAtWall = nowWall,
                    )
                } else t
            },
        )
    }

    fun upsert(track: PracticeTrack): PracticeState {
        val clean = tracks.filterNot { it.id == track.id }
        return copy(tracks = (listOf(track) + clean).take(40))
    }

    fun setStatus(id: String, status: String, nowWall: Long, wakeDate: String = ""): PracticeState =
        copy(
            tracks = tracks.map { t ->
                if (t.id == id) {
                    t.copy(
                        status = status,
                        wakeDate = if (status == PracticeTrack.STATUS_PARKED) wakeDate else "",
                        updatedAtWall = nowWall,
                    )
                } else t
            },
        )

    fun delete(id: String): PracticeState = copy(tracks = tracks.filterNot { it.id == id })

    fun toJson(): String = AnchorJson.encode(
        linkedMapOf("tracks" to tracks.map { it.toMap() }),
    )

    companion object {
        fun fromJson(json: String): PracticeState {
            if (json.isBlank()) return PracticeState()
            val m = runCatching { AnchorJson.parse(json) as? Map<*, *> }.getOrNull() ?: return PracticeState()
            val raw = m["tracks"] as? List<*> ?: emptyList<Any>()
            return PracticeState(tracks = raw.mapNotNull { (it as? Map<*, *>)?.let(PracticeTrack::fromMap) })
        }
    }
}
