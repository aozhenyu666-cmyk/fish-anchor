package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class VerifyTaskTemplate(
    val code: String,
    val badge: String,
    val guidance: String,
    val photoPreferred: Boolean,
) {
    FIRST_SLOT_ICEBREAKER(
        code = "first_slot",
        badge = "今日第1槽破冰特赦",
        guidance = "今日首槽零阻破冰：直接点击「页内直拍书桌」拍下翻开的书/题面 + 写 2 字起手动作即可破 0→1",
        photoPreferred = true,
    ),
    QUIZ_PAPER(
        code = "quiz_paper",
        badge = "刷题/纸笔草稿",
        guidance = "用「页内直拍书桌」拍草稿纸或题面（本地自动验字迹纹理）+ 写出1个错因或直接投给 Gemini 严审",
        photoPreferred = true,
    ),
    COURSE_STUDY(
        code = "course_study",
        badge = "网课/精学输出",
        guidance = "核对本切片学习 App 时长 + 用语音/1句话写出刚掌握的 1 个反例或避坑口诀",
        photoPreferred = false,
    ),
    REAL_WORLD_RECEIPT(
        code = "real_receipt",
        badge = "现实办事/投递回执",
        guidance = "直接交「已投递/已预约/已缴费」回执截图 + 一句话结果关键词即可秒审过关",
        photoPreferred = true,
    ),
    ;

    companion object {
        fun fromCode(raw: String?): VerifyTaskTemplate =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: QUIZ_PAPER
    }
}

data class VisualProofQualityResult(
    val usable: Boolean,
    val qualityLabel: String,
    val meanLuma: Int,
    val lumaStdDev: Int,
    val edgeDensityPct: Int,
    val rowActivityPct: Int,
    val rejectReason: String,
)

data class GeminiReceiptValidationResult(
    val valid: Boolean,
    val code: String,
    val score: Int,
    val nextAnchor12: String,
    val rawTag: String,
    val reason: String,
)

data class SpacedRecallItem(
    val id: String,
    val topic: String,
    val stem: String,
    val options: List<String>,
    val correctIndex: Int,
    val analysis: String,
    val sourceSliceTitle: String,
    val createdAtMs: Long,
    val dueAtMs: Long,
    val attempts: Int = 0,
    val failCount: Int = 0,
    val status: String = "pending", // "pending" | "mastered" | "fake_mastery"
)

/**
 * Pure JVM-testable V19.1 Verifier Overhaul Engine:
 * - Task-aware low-friction verification templates (First-Slot Icebreaker / Quiz Paper / Course / Real Receipt).
 * - Local grayscale stroke & contrast detector rejecting black/wall/blank bluff photos before spending tokens.
 * - Bigram Jaccard anti-parrot history guard & anti-free-pass follow-up revision detector.
 * - Gemini bidirectional `[YUMAO_PASS|CODE=K-XXXX|SCORE=88|NEXT=...]` verification receipt validator.
 * - 2-hour Spaced Verification Callback ("跨时回马枪抽考") scheduler & fake-mastery detector.
 */
object VerificationUpgradeEngine {
    private val CLEAN_RE = Regex("[\\s\\p{Punct}。，、！？；：“”‘’（）【】《》—…·]+")
    private val REAL_LIFE_RE = Regex("投递|简历|报名|挂号|缴费|医院|电话|核实|办理|预约|医保|邮寄|寄出|盖章|社保")
    private val COURSE_RE = Regex("网课|视频|听课|讲义|精讲|复盘|看课|课程|录播")
    private val PASS_TAG_RE = Regex("\\[YUMAO_PASS\\|([^\\]]+)\\]|【YUMAO_PASS\\|([^】]+)】", RegexOption.IGNORE_CASE)
    private val FAIL_TAG_RE = Regex("\\[YUMAO_FAIL\\|([^\\]]+)\\]|【YUMAO_FAIL\\|([^】]+)】", RegexOption.IGNORE_CASE)

    fun inferTemplate(
        anchorTitle: String,
        category: LedgerCategory,
        verifiedToday: Int,
    ): VerifyTaskTemplate {
        if (verifiedToday <= 0) return VerifyTaskTemplate.FIRST_SLOT_ICEBREAKER
        val clean = anchorTitle.trim()
        if (category == LedgerCategory.REAL_LIFE || REAL_LIFE_RE.containsMatchIn(clean)) {
            return VerifyTaskTemplate.REAL_WORLD_RECEIPT
        }
        if (COURSE_RE.containsMatchIn(clean)) {
            return VerifyTaskTemplate.COURSE_STUDY
        }
        return VerifyTaskTemplate.QUIZ_PAPER
    }

    fun evaluateVisualProofGrayscale(
        pixels: IntArray,
        width: Int,
        height: Int,
    ): VisualProofQualityResult {
        if (width < 8 || height < 8 || pixels.size < width * height) {
            return VisualProofQualityResult(
                usable = false,
                qualityLabel = "分辨率过小",
                meanLuma = 0,
                lumaStdDev = 0,
                edgeDensityPct = 0,
                rowActivityPct = 0,
                rejectReason = "图片尺寸过小，无法核验画面内容。",
            )
        }
        val n = width * height
        var sum = 0L
        for (i in 0 until n) {
            sum += pixels[i].coerceIn(0, 255)
        }
        val mean = sum.toDouble() / n
        var varSum = 0.0
        for (i in 0 until n) {
            val d = pixels[i].coerceIn(0, 255) - mean
            varSum += d * d
        }
        val stdDev = sqrt(varSum / n).roundToInt()
        val meanInt = mean.roundToInt()

        var edgeHits = 0
        var interiorCount = 0
        for (y in 1 until height - 1) {
            val rowOff = y * width
            for (x in 1 until width - 1) {
                val gx = abs(pixels[rowOff + x + 1] - pixels[rowOff + x - 1])
                val gy = abs(pixels[rowOff + width + x] - pixels[rowOff - width + x])
                if (gx + gy >= 28) edgeHits++
                interiorCount++
            }
        }
        val edgePct = if (interiorCount > 0) ((edgeHits * 100.0) / interiorCount).roundToInt() else 0

        var activeRows = 0
        for (y in 0 until height) {
            val rowOff = y * width
            var rMin = 255
            var rMax = 0
            var steps = 0
            for (x in 0 until width) {
                val v = pixels[rowOff + x].coerceIn(0, 255)
                if (v < rMin) rMin = v
                if (v > rMax) rMax = v
                if (x > 0 && abs(v - pixels[rowOff + x - 1].coerceIn(0, 255)) >= 14) {
                    steps++
                }
            }
            if ((rMax - rMin) >= 36 && steps >= 3) {
                activeRows++
            }
        }
        val rowActPct = ((activeRows * 100.0) / height).roundToInt()

        return when {
            meanInt < 18 -> VisualProofQualityResult(
                usable = false,
                qualityLabel = "过暗($meanInt)",
                meanLuma = meanInt,
                lumaStdDev = stdDev,
                edgeDensityPct = edgePct,
                rowActivityPct = rowActPct,
                rejectReason = "拦截黑屏/遮挡镜头（平均亮度=$meanInt），请对准草稿纸或题面重拍",
            )
            stdDev < 12 -> VisualProofQualityResult(
                usable = false,
                qualityLabel = "空白对比低($stdDev)",
                meanLuma = meanInt,
                lumaStdDev = stdDev,
                edgeDensityPct = edgePct,
                rowActivityPct = rowActPct,
                rejectReason = "拦截纯色空白/墙壁/天花板（对比度=$stdDev），请拍摄真实学习或做题画面",
            )
            edgePct < 5 || rowActPct < 15 -> VisualProofQualityResult(
                usable = false,
                qualityLabel = "缺字迹纹理(${edgePct}%/${rowActPct}%)",
                meanLuma = meanInt,
                lumaStdDev = stdDev,
                edgeDensityPct = edgePct,
                rowActivityPct = rowActPct,
                rejectReason = "画面缺乏文字/笔记/界面线条纹理（边缘密度=${edgePct}%），请对焦题干或手写草稿重拍",
            )
            else -> VisualProofQualityResult(
                usable = true,
                qualityLabel = "纹理清晰(${edgePct}%/${rowActPct}%)",
                meanLuma = meanInt,
                lumaStdDev = stdDev,
                edgeDensityPct = edgePct,
                rowActivityPct = rowActPct,
                rejectReason = "",
            )
        }
    }

    fun cleanText(raw: String): String = CLEAN_RE.replace(raw.trim(), "")

    fun bigramJaccard(a: String, b: String): Double {
        val ca = cleanText(a).lowercase()
        val cb = cleanText(b).lowercase()
        if (ca.isEmpty() || cb.isEmpty()) return 0.0
        if (ca == cb) return 1.0
        if (ca.length < 2 || cb.length < 2) {
            return if (ca.contains(cb) || cb.contains(ca)) 1.0 else 0.0
        }
        val sa = HashSet<String>(ca.length)
        for (i in 0 until ca.length - 1) sa.add(ca.substring(i, i + 2))
        val sb = HashSet<String>(cb.length)
        for (i in 0 until cb.length - 1) sb.add(cb.substring(i, i + 2))
        val inter = sa.count { it in sb }
        val union = sa.size + sb.size - inter
        return if (union <= 0) 0.0 else inter.toDouble() / union.toDouble()
    }

    fun isDuplicateOfRecentNote(
        candidate: String,
        recentNotes: List<String>,
        threshold: Double = 0.72,
    ): Boolean {
        val cleanCand = cleanText(candidate)
        if (cleanCand.length < 6) return false
        for (old in recentNotes) {
            val cleanOld = cleanText(old)
            if (cleanOld.length < 6) continue
            if (cleanCand.equals(cleanOld, ignoreCase = true)) return true
            if (bigramJaccard(cleanCand, cleanOld) >= threshold) return true
        }
        return false
    }

    fun isSubstantiveFollowUpRevision(
        prevRejected: String,
        nextCandidate: String,
    ): Boolean {
        val prev = cleanText(prevRejected)
        val next = cleanText(nextCandidate)
        if (next.length < 4 || next.equals(prev, ignoreCase = true)) return false
        if (prev.isEmpty()) return next.length >= 6
        val prevChars = prev.toSet()
        val addedDistinctChars = next.filter { it !in prevChars }.toSet().size
        if (next.length >= prev.length + 6 && addedDistinctChars >= 4) return true
        if (next.length >= 10 && bigramJaccard(prev, next) <= 0.75) return true
        return false
    }

    fun parseAndVerifyGeminiReceipt(
        rawText: String,
        activeChallenge: SliceChallengeState?,
        burnedCodes: Set<String> = emptySet(),
        nowWallMs: Long = System.currentTimeMillis(),
    ): GeminiReceiptValidationResult {
        val cleanRaw = rawText.trim()
        val passMatch = PASS_TAG_RE.find(cleanRaw)
        if (passMatch == null) {
            val failMatch = FAIL_TAG_RE.find(cleanRaw)
            if (failMatch != null) {
                val failBody = failMatch.groupValues.drop(1).firstOrNull { it.isNotEmpty() }.orEmpty()
                return GeminiReceiptValidationResult(
                    valid = false,
                    code = "",
                    score = 0,
                    nextAnchor12 = "",
                    rawTag = failMatch.value,
                    reason = "Gemini 裁判打回：${failBody.take(80)}",
                )
            }
            return GeminiReceiptValidationResult(
                valid = false,
                code = "",
                score = 0,
                nextAnchor12 = "",
                rawTag = "",
                reason = "未检测到 [YUMAO_PASS|CODE=K-XXXX|...] 回执标签，请复制 Gemini 完整回复后重试",
            )
        }

        val body = passMatch.groupValues.drop(1).firstOrNull { it.isNotEmpty() }.orEmpty()
        var code = ""
        var score = 88
        var nextAnchor = ""
        body.split('|').forEach { part ->
            val seg = part.trim()
            val eqIdx = seg.indexOf('=')
            if (eqIdx > 0) {
                val k = seg.substring(0, eqIdx).trim().uppercase()
                val v = seg.substring(eqIdx + 1).trim()
                when (k) {
                    "CODE", "K" -> code = v.uppercase()
                    "SCORE", "S" -> score = (v.toIntOrNull() ?: 88).coerceIn(60, 100)
                    "NEXT", "N" -> nextAnchor = v.take(14)
                }
            }
        }
        if (code.isEmpty()) {
            return GeminiReceiptValidationResult(
                valid = false,
                code = "",
                score = 0,
                nextAnchor12 = "",
                rawTag = passMatch.value,
                reason = "回执标签缺少 CODE=K-XXXX，无法核验挑战码",
            )
        }
        val chRes = ChallengeTaintEngine.validateAndBurnCode(
            state = activeChallenge,
            submittedCode = code,
            burnedCodes = burnedCodes,
            nowWallMs = nowWallMs,
        )
        return GeminiReceiptValidationResult(
            valid = chRes.valid && chRes.bonusEligible,
            code = code,
            score = if (chRes.valid && chRes.bonusEligible) score else 0,
            nextAnchor12 = nextAnchor,
            rawTag = passMatch.value,
            reason = chRes.reason,
        )
    }
}

object SpacedRecallQueueEngine {
    const val DEFAULT_DELAY_MS = 2 * 3_600_000L
    const val RETRY_DELAY_MS = 30 * 60_000L
    private const val MAX_ITEMS = 16

    fun enqueueFromSparkQuiz(
        existing: List<SpacedRecallItem>,
        quiz: OfflineSeedBank.SeedQuestion,
        sourceSliceTitle: String,
        nowMs: Long = System.currentTimeMillis(),
        delayMs: Long = DEFAULT_DELAY_MS,
    ): List<SpacedRecallItem> {
        val cleanStem = quiz.stem.trim()
        if (cleanStem.isEmpty() || quiz.options.size < 2) return existing
        val stemKey = cleanStem.take(24)
        val filtered = existing.filterNot { it.status == "pending" && it.stem.take(24) == stemKey }
        val corrIdx = ((quiz.answer.trim().uppercase().firstOrNull() ?: 'A') - 'A')
            .coerceIn(0, (quiz.options.size - 1).coerceAtLeast(0))
        val newItem = SpacedRecallItem(
            id = "sr_${nowMs.toString(36)}_${(cleanStem.hashCode() and 0xFFFF).toString(36)}",
            topic = quiz.topic.trim().ifBlank { sourceSliceTitle.take(12).ifBlank { "核心复核" } },
            stem = cleanStem,
            options = quiz.options.take(4),
            correctIndex = corrIdx,
            analysis = quiz.analysis.trim(),
            sourceSliceTitle = sourceSliceTitle.trim().take(24),
            createdAtMs = nowMs,
            dueAtMs = nowMs + delayMs.coerceAtLeast(60_000L),
            attempts = 0,
            failCount = 0,
            status = "pending",
        )
        return (listOf(newItem) + filtered).take(MAX_ITEMS)
    }

    fun pickDueItem(
        items: List<SpacedRecallItem>,
        nowMs: Long = System.currentTimeMillis(),
    ): SpacedRecallItem? =
        items.filter { it.status == "pending" && it.dueAtMs <= nowMs }
            .minByOrNull { it.dueAtMs }

    fun recordAttempt(
        items: List<SpacedRecallItem>,
        itemId: String,
        correct: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ): Pair<List<SpacedRecallItem>, SpacedRecallItem?> {
        var updatedItem: SpacedRecallItem? = null
        val nextList = items.map { item ->
            if (item.id != itemId) {
                item
            } else {
                val nextAttempts = item.attempts + 1
                val nextItem = if (correct) {
                    item.copy(attempts = nextAttempts, status = "mastered")
                } else {
                    val nextFail = item.failCount + 1
                    if (nextFail >= 2) {
                        item.copy(attempts = nextAttempts, failCount = nextFail, status = "fake_mastery")
                    } else {
                        item.copy(
                            attempts = nextAttempts,
                            failCount = nextFail,
                            dueAtMs = nowMs + RETRY_DELAY_MS,
                            status = "pending",
                        )
                    }
                }
                updatedItem = nextItem
                nextItem
            }
        }
        return nextList to updatedItem
    }

    fun encodeQueue(items: List<SpacedRecallItem>): String {
        val list = items.take(MAX_ITEMS).map { it ->
            linkedMapOf<String, Any?>(
                "id" to it.id,
                "topic" to it.topic,
                "stem" to it.stem,
                "options" to it.options,
                "correctIndex" to it.correctIndex,
                "analysis" to it.analysis,
                "sourceSliceTitle" to it.sourceSliceTitle,
                "createdAtMs" to it.createdAtMs,
                "dueAtMs" to it.dueAtMs,
                "attempts" to it.attempts,
                "failCount" to it.failCount,
                "status" to it.status,
            )
        }
        return AnchorJson.encode(list)
    }

    fun decodeQueue(raw: String?): List<SpacedRecallItem> {
        if (raw.isNullOrBlank()) return emptyList()
        val arr = runCatching { AnchorJson.parse(raw) as? List<*> }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { entry ->
            val m = entry as? Map<*, *> ?: return@mapNotNull null
            val id = (m["id"] as? String).orEmpty().trim()
            val stem = (m["stem"] as? String).orEmpty().trim()
            val opts = (m["options"] as? List<*>)?.mapNotNull { it?.toString()?.trim() }?.filter { it.isNotEmpty() }.orEmpty()
            if (id.isEmpty() || stem.isEmpty() || opts.size < 2) return@mapNotNull null
            SpacedRecallItem(
                id = id,
                topic = (m["topic"] as? String).orEmpty().ifBlank { "核心复核" },
                stem = stem,
                options = opts.take(4),
                correctIndex = ((m["correctIndex"] as? Number)?.toInt() ?: 0).coerceIn(0, opts.size - 1),
                analysis = (m["analysis"] as? String).orEmpty(),
                sourceSliceTitle = (m["sourceSliceTitle"] as? String).orEmpty(),
                createdAtMs = (m["createdAtMs"] as? Number)?.toLong() ?: 0L,
                dueAtMs = (m["dueAtMs"] as? Number)?.toLong() ?: 0L,
                attempts = (m["attempts"] as? Number)?.toInt() ?: 0,
                failCount = (m["failCount"] as? Number)?.toInt() ?: 0,
                status = (m["status"] as? String).orEmpty().ifBlank { "pending" },
            )
        }
    }
}
