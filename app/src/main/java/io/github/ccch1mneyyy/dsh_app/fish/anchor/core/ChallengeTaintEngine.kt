package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

enum class ChallengeCodeStatus(val code: String, val label: String) {
    CLEAN("clean", "干净有效"),
    TAINTED("tainted", "已污染作废"),
    BURNED("burned", "已核销"),
    EXPIRED("expired", "已过期"),
    ;

    companion object {
        fun fromCode(raw: String?): ChallengeCodeStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: CLEAN
    }
}

data class SliceChallengeState(
    val code: String,
    val sliceId: String,
    val sliceTitle: String,
    val issuedAtWallMs: Long,
    val unauthorizedSec: Int = 0,
    val taintOffenderPkg: String = "",
    val status: ChallengeCodeStatus = ChallengeCodeStatus.CLEAN,
)

data class ChallengeVerifyResult(
    val valid: Boolean,
    val bonusEligible: Boolean,
    val reason: String,
    val nextState: SliceChallengeState?,
)

data class AiChatAuditResult(
    val redLight: Boolean,
    val ratioText: String,
    val nudgeMessage: String,
)

/**
 * Pure JVM-testable V13 Challenge-Code Taint Engine, Anti-Empty-AI-Chat Audit & Clipboard-Paste Detector:
 * - Issues one-time challenge codes (`K-XXXX`) per focus slice.
 * - Accumulates unauthorized app foreground time; >= 20s marks the code TAINTED (zero reward, explicit proof stain).
 * - Blocks single-use replay or expired codes (>45m).
 * - Detects anti-paste cheating ONLY against real clipboard content so Doubao voice dictation never gets blocked.
 */
object ChallengeTaintEngine {
    const val TAINT_THRESHOLD_SEC = 20
    const val CODE_EXPIRY_MIN = 45
    private const val CODE_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"

    fun issueChallengeCode(
        sliceId: String,
        sliceTitle: String,
        nowWallMs: Long = System.currentTimeMillis(),
        seed: Int = (nowWallMs % 1_000_000L).toInt(),
    ): SliceChallengeState {
        var acc = kotlin.math.abs(seed.toLong() * 1103515245L + nowWallMs + sliceId.hashCode().toLong())
        val chars = CharArray(4) { idx ->
            val pos = ((acc ushr (idx * 5)) % CODE_ALPHABET.length).toInt().let { if (it < 0) -it else it }
            acc = acc * 6364136223846793005L + 1442695040888963407L
            CODE_ALPHABET[pos]
        }
        return SliceChallengeState(
            code = "K-${String(chars)}",
            sliceId = sliceId.trim(),
            sliceTitle = sliceTitle.trim(),
            issuedAtWallMs = nowWallMs,
            unauthorizedSec = 0,
            taintOffenderPkg = "",
            status = ChallengeCodeStatus.CLEAN,
        )
    }

    fun accumulateUnauthorizedUsage(
        state: SliceChallengeState,
        pkg: String,
        deltaSec: Int,
        isAuthorizedForSlice: Boolean,
    ): SliceChallengeState {
        if (isAuthorizedForSlice || deltaSec <= 0) return state
        if (state.status == ChallengeCodeStatus.BURNED || state.status == ChallengeCodeStatus.EXPIRED) return state
        val nextSec = state.unauthorizedSec + deltaSec
        return if (nextSec >= TAINT_THRESHOLD_SEC) {
            state.copy(
                unauthorizedSec = nextSec,
                taintOffenderPkg = state.taintOffenderPkg.ifBlank { pkg.trim() },
                status = ChallengeCodeStatus.TAINTED,
            )
        } else {
            state.copy(unauthorizedSec = nextSec)
        }
    }

    fun validateAndBurnCode(
        state: SliceChallengeState?,
        submittedCode: String,
        burnedCodes: Set<String> = emptySet(),
        nowWallMs: Long = System.currentTimeMillis(),
    ): ChallengeVerifyResult {
        if (state == null) {
            return ChallengeVerifyResult(
                valid = false,
                bonusEligible = false,
                reason = "未签发有效挑战码，请先开启本轮切片。",
                nextState = null,
            )
        }
        val cleanInput = submittedCode.trim().uppercase()
        if (cleanInput != state.code.uppercase()) {
            return ChallengeVerifyResult(
                valid = false,
                bonusEligible = false,
                reason = "挑战码不匹配（当前码 ${state.code}），禁止错用或伪造。",
                nextState = state,
            )
        }
        if (state.status == ChallengeCodeStatus.BURNED || cleanInput in burnedCodes.map { it.trim().uppercase() }) {
            return ChallengeVerifyResult(
                valid = false,
                bonusEligible = false,
                reason = "挑战码 ${state.code} 已核销作废，禁止重复使用同一凭证。",
                nextState = state.copy(status = ChallengeCodeStatus.BURNED),
            )
        }
        val ageMin = ((nowWallMs - state.issuedAtWallMs).coerceAtLeast(0L) / 60_000L).toInt()
        if (ageMin > CODE_EXPIRY_MIN || state.status == ChallengeCodeStatus.EXPIRED) {
            return ChallengeVerifyResult(
                valid = false,
                bonusEligible = false,
                reason = "挑战码 ${state.code} 已超过 ${CODE_EXPIRY_MIN}m 有效期（${ageMin}m），请重开切片。",
                nextState = state.copy(status = ChallengeCodeStatus.EXPIRED),
            )
        }
        if (state.status == ChallengeCodeStatus.TAINTED || state.unauthorizedSec >= TAINT_THRESHOLD_SEC) {
            val offender = state.taintOffenderPkg.ifBlank { "非白名单应用" }
            return ChallengeVerifyResult(
                valid = false,
                bonusEligible = false,
                reason = "挑战码 ${state.code} 已被污染（TAINTED）：期间越界停留「$offender」累计 ${state.unauthorizedSec}s（≥${TAINT_THRESHOLD_SEC}s），本次核销零奖励。",
                nextState = state.copy(status = ChallengeCodeStatus.TAINTED),
            )
        }
        val burned = state.copy(status = ChallengeCodeStatus.BURNED)
        return ChallengeVerifyResult(
            valid = true,
            bonusEligible = true,
            reason = "挑战码 ${state.code} 干净核销通过（越界 ${state.unauthorizedSec}s < ${TAINT_THRESHOLD_SEC}s）",
            nextState = burned,
        )
    }

    fun encodeState(state: SliceChallengeState?): String {
        if (state == null) return ""
        return AnchorJson.encode(
            linkedMapOf(
                "code" to state.code,
                "sliceId" to state.sliceId,
                "sliceTitle" to state.sliceTitle,
                "issuedAtWallMs" to state.issuedAtWallMs,
                "unauthorizedSec" to state.unauthorizedSec,
                "taintOffenderPkg" to state.taintOffenderPkg,
                "status" to state.status.code,
            ),
        )
    }

    fun decodeState(json: String): SliceChallengeState? {
        if (json.isBlank()) return null
        val map = runCatching { AnchorJson.parse(json) as? Map<*, *> }.getOrNull() ?: return null
        val code = map["code"]?.toString()?.trim().orEmpty()
        if (code.isEmpty()) return null
        return SliceChallengeState(
            code = code,
            sliceId = map["sliceId"]?.toString().orEmpty(),
            sliceTitle = map["sliceTitle"]?.toString().orEmpty(),
            issuedAtWallMs = (map["issuedAtWallMs"] as? Number)?.toLong() ?: 0L,
            unauthorizedSec = (map["unauthorizedSec"] as? Number)?.toInt() ?: 0,
            taintOffenderPkg = map["taintOffenderPkg"]?.toString().orEmpty(),
            status = ChallengeCodeStatus.fromCode(map["status"]?.toString()),
        )
    }

    fun auditEmptyAiChat(
        aiChatMin: Int,
        completedWorkMin: Int,
        continuousGeminiChatMin: Int,
    ): AiChatAuditResult {
        val safeAi = aiChatMin.coerceAtLeast(0)
        val safeWork = completedWorkMin.coerceAtLeast(0)
        val safeCont = continuousGeminiChatMin.coerceAtLeast(0)
        val ratioText = "AI ${safeAi}m / 实干 ${safeWork}m（连聊 ${safeCont}m）"
        val continuousEmpty = safeCont >= 15 && safeWork == 0
        val inflatedChat = safeAi >= 25 && safeAi > safeWork * 2 + 10
        return if (continuousEmpty || inflatedChat) {
            val msg = if (continuousEmpty) {
                "防 AI 空聊红灯：已在 Gemini 连续聊满 ${safeCont}m 且 0 有效切片。请立刻收口为 1 句行动，点「开 15m 切片」！"
            } else {
                "防 AI 空聊红灯：今日 AI 对话(${safeAi}m) 远超实干(${safeWork}m)。停止空转筹划，先做完 1 块 15m 再回来！"
            }
            AiChatAuditResult(redLight = true, ratioText = ratioText, nudgeMessage = msg)
        } else {
            AiChatAuditResult(redLight = false, ratioText = ratioText, nudgeMessage = "AI 协同比例健康：$ratioText")
        }
    }

    /**
     * Only flags a text insertion as clipboard paste cheating when it matches the user's clipboard
     * (>= 6 chars). Multi-character bursts from Doubao voice dictation will NOT match clipboard -> always allowed.
     */
    fun detectClipboardPaste(insertedChunk: String, clipboardText: String?): Boolean {
        val chunk = insertedChunk.trim()
        val clip = clipboardText?.trim().orEmpty()
        if (chunk.length < 6 || clip.isEmpty()) return false
        return clip.contains(chunk) || chunk.contains(clip)
    }
}
