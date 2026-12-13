package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Layer 5 Pure-JVM Two-Stage "Proof-of-Thought" Hard Verifier Engine:
 * Closes all 4 verification loopholes identified in V22.2:
 * 1) Stage 1 (artifact / handwritten-nonce photo / concrete text) NEVER grants bank minutes alone.
 * 2) Even when `hasScreenshot == true`, user must still write >=8 substantive chars (never skips anti-bluff).
 * 3) Stage 2 forces an in-place adversarial probe (What-if / counterexample / why not B) with
 *    physical anti-paste + >=12s anti-rush timer.
 * 4) When offline or no API is configured, NEVER silently passes — deterministically pulls a due
 *    FSRS cognitive asset or local hard ThinkingDrill probe instead!
 * 5) Honest stop is strictly capped at 2 uses per logical day.
 */
enum class VerifyStage {
    STAGE1_ARTIFACT,
    STAGE2_ADVERSARIAL_PROBE,
    SCAFFOLD_RECOVERY,
    FRESH_VARIANT_RETEST,
    VERIFIED,
}

data class AdversarialProbe(
    val probeId: String,
    val probeType: String, // "what_if" | "counterexample" | "fsrs_recall" | "offline_hard_drill"
    val question: String,
    val expectedAnchors: List<String>,
    val scaffoldHint: String,
    val scaffoldChoices: List<String>,
    val scaffoldCorrectIndex: Int,
    val minThinkSec: Int = 12,
    val isOfflineFallback: Boolean = false,
    val sourceTopic: String = "",
    val linkedFsrsAssetId: String = "",
    // Untagged custom and FSRS questions use first-principles reasoning.
    val skillCode: String = CognitiveSkillCode.S4_FIRST_PRINCIPLES.code,
)

data class Stage1EntryInput(
    val oneBoxInput: OneBoxVerificationInput,
    val sliceProofSpec: String = "",
    val pastedSuspected: Boolean = false,
    val expectedHandwrittenNonce: String = "",
)

data class Stage1EntryVerdict(
    val proceedToStage2: Boolean,
    val rejectReason: String,
    val handwrittenNonceUsed: String,
)

data class Stage2Verdict(
    val category: GymAttemptCategory,
    val passedAll: Boolean,
    val bonusBankMin: Int,
    val nextStage: VerifyStage,
    val feedback: String,
    val extractedIfThenRule: String,
    val needsEvidence: Boolean = false,
    val retryCount: Int = 0,
    val defectCodes: List<String> = emptyList(),
    val downshiftChoices: List<String> = emptyList(),
    val retainedAnswer: String? = null,
)

object ProofOfThoughtVerifierEngine {
    const val NONCE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    const val MIN_STAGE2_THINK_SEC = 12
    const val MAX_HONEST_STOPS_PER_DAY = 2

    private val VAGUE_STAGE2_RE = Regex("^(不知道|随便|感觉|猜的|大概|没错|完成了|挺好的|没问题|学习了)[。！!.]*$")
    private val REASONING_ANCHOR_RE = Regex(
        "(?:因为|所以|如果|否则|但是|前提|条件|基期|现期|时间|成本|收益|风险|变量|排除|错|对|增|减|先|再|[0-9])",
    )

    fun generateLiveHandwrittenNonce(seedMs: Long = System.currentTimeMillis()): String {
        var v = kotlin.math.abs(seedMs xor (seedMs ushr 17) xor 0x5A3C9L)
        val chars = CharArray(4)
        for (i in 0 until 4) {
            chars[i] = NONCE_ALPHABET[(v % NONCE_ALPHABET.length).toInt()]
            v = (v / NONCE_ALPHABET.length) + (i + 7L) * 131L
        }
        return "${chars[0]}${chars[1]}-${chars[2]}${chars[3]}"
    }

    fun generateMaintenanceChallenge24(seedMs: Long = System.currentTimeMillis()): String {
        var state = seedMs xor 0x9E3779B97F4A7C15UL.toLong()
        val sb = StringBuilder(24)
        for (i in 0 until 24) {
            state = state * 6364136223846793005L + 1442695040888963407L
            val idx = ((state ushr 32) and 0x7FFFFFFFL).toInt() % NONCE_ALPHABET.length
            sb.append(NONCE_ALPHABET[idx])
        }
        return sb.toString()
    }

    fun validateStage1Entry(input: Stage1EntryInput): Stage1EntryVerdict {
        if (input.pastedSuspected) {
            return Stage1EntryVerdict(
                proceedToStage2 = false,
                rejectReason = "拦截疑似复制粘贴：严禁把 AI 或他人题解直接贴入验收框，请手动写出你的真实产出。",
                handwrittenNonceUsed = input.expectedHandwrittenNonce,
            )
        }
        val base = HardVerificationEngine.validateOneBox(input.oneBoxInput)
        if (!base.passed) {
            return Stage1EntryVerdict(
                proceedToStage2 = false,
                rejectReason = base.reason,
                handwrittenNonceUsed = input.expectedHandwrittenNonce,
            )
        }
        val cleanText = input.oneBoxInput.bodyText.trim()
        val substantive = cleanText.replace(Regex("[\\s\\p{Punct}，。！？、；：“”‘’（）【】《》…—·]+"), "")
        // Even with a photo, enforce >=8 substantive chars + concrete fact anchor so blind 4-char photo pass is dead!
        if (input.oneBoxInput.hasScreenshot && substantive.length < 8) {
            return Stage1EntryVerdict(
                proceedToStage2 = false,
                rejectReason = "附照还需手写 ≥8 个有效字说明「做了哪几题/卡在哪个错因」（禁止拍书配 4 个水字过关）。",
                handwrittenNonceUsed = input.expectedHandwrittenNonce,
            )
        }
        if (input.oneBoxInput.hasScreenshot) {
            val bluff = AntiFluffValidator.detectVerificationBluff(cleanText)
            if (bluff != null) {
                return Stage1EntryVerdict(
                    proceedToStage2 = false,
                    rejectReason = "附图说明仍太泛：$bluff",
                    handwrittenNonceUsed = input.expectedHandwrittenNonce,
                )
            }
        }
        return Stage1EntryVerdict(
            proceedToStage2 = true,
            rejectReason = "",
            handwrittenNonceUsed = input.expectedHandwrittenNonce,
        )
    }

    fun buildOfflineFallbackProbe(
        topic: String,
        dueFsrsAssets: List<FsrsCognitiveAsset>,
        localDrills: List<ThinkingDrillItem>,
        seed: Int,
    ): AdversarialProbe {
        val cleanTopic = topic.trim()
        val fsrsPick = dueFsrsAssets.firstOrNull {
            cleanTopic.isBlank() || it.topic.contains(cleanTopic, ignoreCase = true) ||
                it.promptStem.contains(cleanTopic, ignoreCase = true)
        } ?: dueFsrsAssets.firstOrNull()

        if (fsrsPick != null) {
            val q = fsrsPick.variantQuestion.ifBlank {
                "【FSRS 回马枪反考 · ${fsrsPick.topic}】请复述该知识点/错因：『${fsrsPick.promptStem.take(80)}』的触发条件与避坑解法是什么？"
            }
            val anchors = buildList {
                fsrsPick.expectedAnswer.split(',', '，', ' ', '/').map { it.trim() }.filter { it.length >= 2 }.forEach { add(it) }
                if (fsrsPick.ifThenRule.isNotBlank()) add("IF")
            }.ifEmpty { listOf("因为", "所以", "如果", "先", "条件") }
            return AdversarialProbe(
                probeId = "fsrs_${fsrsPick.id}",
                probeType = "fsrs_recall",
                question = q,
                expectedAnchors = anchors,
                scaffoldHint = fsrsPick.ifThenRule.ifBlank { "提示：回忆这道题当年最容易看反或漏掉的前提条件。" },
                scaffoldChoices = listOf(
                    fsrsPick.ifThenRule.ifBlank { "先圈死核心前提与触发特征，再套公式/行动" },
                    "凭第一眼模糊感觉直接选最顺眼的",
                ),
                scaffoldCorrectIndex = 0,
                minThinkSec = MIN_STAGE2_THINK_SEC,
                isOfflineFallback = true,
                sourceTopic = fsrsPick.topic,
                linkedFsrsAssetId = fsrsPick.id,
            )
        }

        val pool = (localDrills + ThinkingGymEngine.SEED_DRILLS).distinctBy { it.id }
        val matched = pool.filter {
            cleanTopic.isNotBlank() && (it.domain.contains(cleanTopic, true) || it.shortMaterial.contains(cleanTopic, true))
        }.ifEmpty { pool }
        val idx = kotlin.math.abs(seed) % matched.size
        val drill = matched[idx]
        return AdversarialProbe(
            probeId = "offline_${drill.id}",
            probeType = "offline_hard_drill",
            question = "【离线硬核反考 · ${drill.domain}】${drill.shortMaterial}\n追问：${drill.step3WhatIfPrompt}",
            expectedAnchors = drill.expectedAnchors,
            scaffoldHint = drill.scaffoldStepAHint,
            scaffoldChoices = drill.scaffoldStepBChoices,
            scaffoldCorrectIndex = drill.scaffoldStepBCorrectIndex,
            minThinkSec = MIN_STAGE2_THINK_SEC,
            isOfflineFallback = true,
            sourceTopic = drill.domain,
            skillCode = ThinkingGymEngine.resolveSkillForDrill(drill).code,
        )
    }

    fun evaluateStage2ProbeAnswer(
        probe: AdversarialProbe,
        userAnswer: String,
        elapsedSec: Int,
        pastedSuspected: Boolean = false,
        usedScaffoldPreviously: Boolean = false,
        strictMode: Boolean = true,
    ): Stage2Verdict {
        val clean = userAnswer.trim()
        val substantive = clean.replace(Regex("[\\s\\p{Punct}，。！？、；：“”‘’（）【】《》…—·]+"), "")

        if (pastedSuspected) {
            return Stage2Verdict(
                category = GymAttemptCategory.BLUFF_OR_RUSH,
                passedAll = false,
                bonusBankMin = 0,
                nextStage = VerifyStage.STAGE2_ADVERSARIAL_PROBE,
                feedback = "反考拦截粘贴：Stage 2 必须手工/语音口述自己的推导过程，禁止复制答案！",
                extractedIfThenRule = "",
            )
        }
        val minThink = probe.minThinkSec.coerceAtLeast(MIN_STAGE2_THINK_SEC)
        if (elapsedSec < minThink) {
            return Stage2Verdict(
                category = GymAttemptCategory.BLUFF_OR_RUSH,
                passedAll = false,
                bonusBankMin = 0,
                nextStage = VerifyStage.STAGE2_ADVERSARIAL_PROBE,
                feedback = "秒答抢答驳回（${elapsedSec}s < 下限 ${minThink}s）：请认真读题推演满 ${minThink} 秒再交卷。",
                extractedIfThenRule = "",
            )
        }
        if (substantive.length < 6 || VAGUE_STAGE2_RE.matches(clean)) {
            return Stage2Verdict(
                category = GymAttemptCategory.BLUFF_OR_RUSH,
                passedAll = false,
                bonusBankMin = 0,
                nextStage = VerifyStage.STAGE2_ADVERSARIAL_PROBE,
                feedback = "Stage 2 拒绝水字或空话（需 ≥6 字真实因果/变量变化）。",
                extractedIfThenRule = "",
            )
        }

        val hitExpected = probe.expectedAnchors.any { a ->
            a.isNotBlank() && a.trim().lowercase() !in setOf("if", "因为", "所以", "如果", "先", "条件") &&
                clean.contains(a, ignoreCase = true)
        }
        val hasReasoning = REASONING_ANCHOR_RE.containsMatchIn(clean) && substantive.length >= 10

        if (!hitExpected || (strictMode && !hasReasoning && substantive.length < 12)) {
            return Stage2Verdict(
                category = GymAttemptCategory.GENUINE_MISCONCEPTION, passedAll = false, bonusBankMin = 0,
                nextStage = VerifyStage.SCAFFOLD_RECOVERY, needsEvidence = true, retainedAnswer = userAnswer,
                feedback = "本机暂时无法核实。保留你的回答，不记错、不扣时。可补充依据或做下面的变式。",
                extractedIfThenRule = "",
            )
        }
        val rule = ThinkingGymEngine.normalizeIfThenRule(
            clean,
            "IF 遇到「${probe.sourceTopic.ifBlank { "同类验收难点" }}」 -> THEN 先核查 ${probe.expectedAnchors.take(2).joinToString("+")}",
        )
        val bonus = if (usedScaffoldPreviously) 2 else HardVerificationEngine.BONUS_BANK_PER_10M_MIN
        return Stage2Verdict(
            category = GymAttemptCategory.INDEPENDENT_PASS,
            passedAll = true,
            bonusBankMin = bonus,
            nextStage = VerifyStage.VERIFIED,
            feedback = if (usedScaffoldPreviously) "变式回答通过，等待结算。" else "回答通过，等待结算。",
            extractedIfThenRule = rule,
        )
    }

    fun canUseHonestStop(todayUsedCount: Int, maxPerDay: Int = MAX_HONEST_STOPS_PER_DAY): Boolean =
        todayUsedCount.coerceAtLeast(0) < maxPerDay.coerceAtLeast(1)
}
