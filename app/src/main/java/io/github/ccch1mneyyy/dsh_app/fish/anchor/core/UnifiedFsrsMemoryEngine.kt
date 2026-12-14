package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Layer 6 Pure-JVM Unified FSRS Cognitive Memory Bloodstream:
 * Unifies 5 disparate memory sources (`PHOTO_MISTAKE`, `QUIZ_WRONG`, `VERIFY_WEAKNESS`,
 * `THINKING_IF_THEN`, `PC_DEEPTUTOR_SYNC`) into one FSRS-lite spaced repetition schedule
 * (`2h -> 48h -> 5d -> 14d -> 30d`), automatically feeding:
 * 1) Sanctuary due recall spotlight cards
 * 2) Stage 2 offline/fallback adversarial verification probes
 * 3) Evening/walking private headset audio briefings
 */
enum class MemoryAssetKind(val code: String, val label: String) {
    PHOTO_MISTAKE("photo_mistake", "拍照错题"),
    QUIZ_WRONG("quiz_wrong", "题库错题"),
    VERIFY_WEAKNESS("verify_weakness", "验收错因"),
    THINKING_IF_THEN("thinking_if_then", "思维IF-THEN"),
    PC_DEEPTUTOR_SYNC("pc_deeptutor", "DeepTutor切片"),
    ;

    companion object {
        fun fromCode(raw: String?): MemoryAssetKind =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: THINKING_IF_THEN
    }
}

enum class FsrsRating(val grade: Int) {
    AGAIN(1),
    HARD(2),
    GOOD(3),
    EASY(4),
}

enum class FsrsOutlet {
    SANCTUARY_RECALL,
    VERIFY_STAGE2_FALLBACK,
    HEADSET_BRIEFING,
}

data class FsrsCognitiveAsset(
    val id: String,
    val kind: MemoryAssetKind,
    val topic: String,
    val promptStem: String,
    val variantQuestion: String,
    val expectedAnswer: String,
    val ifThenRule: String,
    val stabilityHours: Double = 2.0,
    val difficulty: Double = 5.0,
    val reps: Int = 0,
    val lapses: Int = 0,
    val nextDueWallMs: Long = 0L,
    val createdAtWallMs: Long = 0L,
)

object UnifiedFsrsMemoryEngine {
    const val HOUR_MS = 3_600_000L

    fun scheduleNext(
        asset: FsrsCognitiveAsset,
        rating: FsrsRating,
        nowWallMs: Long = System.currentTimeMillis(),
    ): FsrsCognitiveAsset {
        val curS = asset.stabilityHours.coerceAtLeast(1.0)
        val curD = asset.difficulty.coerceIn(1.0, 10.0)
        return when (rating) {
            FsrsRating.AGAIN -> {
                val nextS = 2.0
                val nextD = (curD + 0.8).coerceAtMost(10.0)
                asset.copy(
                    stabilityHours = nextS,
                    difficulty = nextD,
                    reps = 0,
                    lapses = asset.lapses + 1,
                    nextDueWallMs = nowWallMs + (nextS * HOUR_MS).toLong(),
                )
            }
            FsrsRating.HARD -> {
                val nextS = (curS * 1.4).coerceIn(4.0, 720.0)
                val nextD = (curD + 0.2).coerceAtMost(10.0)
                asset.copy(
                    stabilityHours = nextS,
                    difficulty = nextD,
                    reps = asset.reps + 1,
                    nextDueWallMs = nowWallMs + (nextS * HOUR_MS).toLong(),
                )
            }
            FsrsRating.GOOD -> {
                val nextReps = asset.reps + 1
                val easeFactor = ((11.0 - curD) / 5.0).coerceIn(0.75, 1.45)
                val baseHours = when (nextReps) {
                    1 -> 48.0
                    2 -> 120.0 // 5 days
                    3 -> 336.0 // 14 days
                    else -> (curS * 2.15).coerceIn(336.0, 720.0)
                }
                val nextS = if (nextReps <= 3) baseHours else (baseHours * easeFactor).coerceIn(336.0, 720.0)
                val nextD = (curD - 0.15).coerceAtLeast(1.0)
                asset.copy(
                    stabilityHours = nextS,
                    difficulty = nextD,
                    reps = nextReps,
                    nextDueWallMs = nowWallMs + (nextS * HOUR_MS).toLong(),
                )
            }
            FsrsRating.EASY -> {
                val nextReps = asset.reps + 1
                val nextS = (curS * 3.0).coerceIn(48.0, 1440.0)
                val nextD = (curD - 0.4).coerceAtLeast(1.0)
                asset.copy(
                    stabilityHours = nextS,
                    difficulty = nextD,
                    reps = nextReps,
                    nextDueWallMs = nowWallMs + (nextS * HOUR_MS).toLong(),
                )
            }
        }
    }

    fun pickDueAssets(
        all: List<FsrsCognitiveAsset>,
        nowWallMs: Long,
        outlet: FsrsOutlet,
        limit: Int = 5,
    ): List<FsrsCognitiveAsset> {
        // Self-authored hypotheses are for transfer practice, never a grading key.
        val candidates = if (outlet == FsrsOutlet.VERIFY_STAGE2_FALLBACK)
            all.filterNot { it.id.startsWith("transfer_") } else all
        val due = candidates.filter { it.nextDueWallMs <= nowWallMs }
        val pool = due.ifEmpty { if (outlet == FsrsOutlet.VERIFY_STAGE2_FALLBACK) candidates else emptyList() }
        return pool.sortedWith(
            compareByDescending<FsrsCognitiveAsset> { kindPriority(it.kind, outlet) }
                .thenBy { it.nextDueWallMs }
                .thenByDescending { it.lapses },
        ).take(limit.coerceAtLeast(1))
    }

    private fun kindPriority(kind: MemoryAssetKind, outlet: FsrsOutlet): Int = when (outlet) {
        FsrsOutlet.VERIFY_STAGE2_FALLBACK -> when (kind) {
            MemoryAssetKind.PHOTO_MISTAKE -> 5
            MemoryAssetKind.VERIFY_WEAKNESS -> 4
            MemoryAssetKind.QUIZ_WRONG -> 3
            MemoryAssetKind.THINKING_IF_THEN -> 2
            MemoryAssetKind.PC_DEEPTUTOR_SYNC -> 1
        }
        FsrsOutlet.HEADSET_BRIEFING -> when (kind) {
            MemoryAssetKind.THINKING_IF_THEN -> 5
            MemoryAssetKind.PHOTO_MISTAKE -> 4
            MemoryAssetKind.VERIFY_WEAKNESS -> 3
            MemoryAssetKind.QUIZ_WRONG -> 2
            MemoryAssetKind.PC_DEEPTUTOR_SYNC -> 1
        }
        FsrsOutlet.SANCTUARY_RECALL -> when (kind) {
            MemoryAssetKind.PHOTO_MISTAKE -> 5
            MemoryAssetKind.THINKING_IF_THEN -> 4
            MemoryAssetKind.QUIZ_WRONG -> 3
            MemoryAssetKind.VERIFY_WEAKNESS -> 2
            MemoryAssetKind.PC_DEEPTUTOR_SYNC -> 1
        }
    }
}
