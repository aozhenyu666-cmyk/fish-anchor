package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * MIT-inspired lightweight Practice track model from YouMingKaMi/SELF_OS_public:
 * Keeps long-term goals/projects lightweight (`ACTIVE` / `PARKED` with wake date / `DONE`)
 * so daily short-term planning automatically pulls the next physical step without bloating Android UI.
 */
data class PracticeTrack(
    val id: String,
    val domain: String,
    val title: String,
    val nextAction: String,
    val status: String = STATUS_ACTIVE,
    val wakeDate: String = "",
    val updatedAtWall: Long = 0L,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "id" to id,
        "domain" to domain,
        "title" to title,
        "nextAction" to nextAction,
        "status" to status,
        "wakeDate" to wakeDate,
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
