package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Companion Next distilled physical proof verifier:
 * Retains only 20-minute screenshot freshness, SHA-256 uniqueness, and 64-bit aHash Hamming distance (>= 5 bits).
 * Legacy keyword debate traps and random 1-Box audits are intentionally removed.
 */
data class PhysicalProofInput(
    val hasScreenshot: Boolean,
    val screenshotSha256: String = "",
    val screenshotAHash: String = "",
    val screenshotModifiedWallMs: Long = 0L,
    val recentSha256s: List<String> = emptyList(),
    val recentAHashes: List<String> = emptyList(),
    val lastVerifyWallMs: Long = 0L,
    val enforceCooldownWall: Boolean = false,
    val nowWallMs: Long = System.currentTimeMillis(),
)

data class PhysicalProofResult(
    val passed: Boolean,
    val reason: String,
)

object HardVerificationEngine {
    const val MIN_ELAPSED_WALL_MIN = 9
    const val MAX_SCREENSHOT_AGE_MIN = 20
    const val MIN_AHASH_HAMMING_DISTANCE = 5

    fun computeAHash64(pixels64: IntArray): String {
        require(pixels64.size == 64) { "computeAHash64 expects exactly 64 grayscale samples" }
        var sum = 0L
        for (p in pixels64) sum += p.coerceIn(0, 255)
        val avg = sum / 64.0
        var bits = 0L
        for (i in 0 until 64) {
            if (pixels64[i].coerceIn(0, 255) >= avg) {
                bits = bits or (1L shl i)
            }
        }
        return "%016x".format(bits)
    }

    fun aHashHammingDistance(hexA: String, hexB: String): Int? {
        val aClean = hexA.trim()
        val bClean = hexB.trim()
        if (aClean.length != 16 || bClean.length != 16) return null
        val aVal = aClean.toULongOrNull(16) ?: return null
        val bVal = bClean.toULongOrNull(16) ?: return null
        return (aVal xor bVal).countOneBits()
    }

    fun validatePhysicalProof(input: PhysicalProofInput): PhysicalProofResult {
        if (input.enforceCooldownWall && input.lastVerifyWallMs > 0L) {
            val elapsedMs = input.nowWallMs - input.lastVerifyWallMs
            val needMs = MIN_ELAPSED_WALL_MIN * 60_000L
            if (elapsedMs in 0L until needMs) {
                val remSec = ((needMs - elapsedMs) / 1000L).coerceAtLeast(1L)
                return PhysicalProofResult(
                    passed = false,
                    reason = "距上次验收未满 9 分钟，还需 ${remSec / 60}分${remSec % 60}秒。",
                )
            }
        }
        if (!input.hasScreenshot) {
            return PhysicalProofResult(passed = true, reason = "未附截图，按口述/Live 回执交卷")
        }
        val sha = input.screenshotSha256.trim()
        if (sha.isNotEmpty() && input.recentSha256s.any { it.equals(sha, ignoreCase = true) }) {
            return PhysicalProofResult(
                passed = false,
                reason = "这张截图与近期已交凭证完全重复，请换一张新图。",
            )
        }
        if (input.screenshotModifiedWallMs > 0L) {
            val ageMs = input.nowWallMs - input.screenshotModifiedWallMs
            if (ageMs > MAX_SCREENSHOT_AGE_MIN * 60_000L) {
                val ageMin = (ageMs / 60_000L).coerceAtLeast(MAX_SCREENSHOT_AGE_MIN.toLong())
                return PhysicalProofResult(
                    passed = false,
                    reason = "图片修改于 ${ageMin} 分钟前（超过 20 分钟新鲜期），请重新截图。",
                )
            }
        }
        val aHash = input.screenshotAHash.trim()
        if (aHash.length == 16) {
            val tooClose = input.recentAHashes.any { old ->
                val dist = aHashHammingDistance(aHash, old)
                dist != null && dist < MIN_AHASH_HAMMING_DISTANCE
            }
            if (tooClose) {
                return PhysicalProofResult(
                    passed = false,
                    reason = "画面与上一张凭证过于相似（aHash 差距 < $MIN_AHASH_HAMMING_DISTANCE），请展示新进展。",
                )
            }
        }
        return PhysicalProofResult(passed = true, reason = "截图新鲜且唯一（20m 内）")
    }
}
