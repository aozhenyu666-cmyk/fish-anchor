package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import java.net.HttpURLConnection
import java.net.URL

/** One request per ordinary submission. A valid neutral decision is final, not a network failure. */
object Stage2RubricProtocol {
    const val DEADLINE_MS = 3950L
    const val PHONE_SEMANTIC_CASCADE_DEADLINE_MS = 8500L
    private val codes = setOf("R1_DRIFT", "R2_BUZZWORD", "R3_LOGIC_GAP", "R4_UNVERIFIED")
    private val keys = setOf("pass", "verdict", "matched_skill", "defect_codes", "reason", "next_probe", "downshift_choices")

    fun request(probe: AdversarialProbe, answer: String, attempts: Int): String =
        AnchorJson.encode(mapOf("question" to probe.question, "answer" to answer,
            "skill" to probe.skillCode, "attempts" to attempts.coerceIn(0, 2)))

    fun parse(
        raw: String, probe: AdversarialProbe, answer: String, attempts: Int, assisted: Boolean,
    ): Stage2Verdict? {
        val obj = runCatching { AnchorJson.parse(raw) as? Map<*, *> }.getOrNull() ?: return null
        if (obj.keys != keys || obj["matched_skill"] != probe.skillCode) return null
        val kind = obj["verdict"] as? String ?: return null
        if (obj["pass"] != (kind == "pass")) return null
        if (kind == "scaffold" && attempts < 2) return null
        if (kind == "retry" && attempts >= 2) return null
        val reason = (obj["reason"] as? String)?.takeIf { it.isNotBlank() && it.length <= 1000 } ?: return null
        val next = (obj["next_probe"] as? String)?.takeIf { it.isNotBlank() && it.length <= 600 } ?: return null
        fun strings(key: String): List<String>? {
            val values = obj[key] as? List<*> ?: return null
            return values.map { (it as? String)?.trim()?.takeIf(String::isNotEmpty) ?: return null }
                .takeIf { it.distinct().size == it.size }
        }
        val defects = strings("defect_codes") ?: return null
        val choices = strings("downshift_choices") ?: return null
        if (defects.any { it !in codes } || defects.isNotEmpty() != (kind == "retry")) return null
        if (choices.size != (if (kind == "scaffold") 2 else 0)) return null
        val feedback = listOf(reason, next).plus(choices).joinToString("\n")
        return when (kind) {
            "pass" -> Stage2Verdict(
                GymAttemptCategory.INDEPENDENT_PASS, true,
                if (assisted) 2 else HardVerificationEngine.BONUS_BANK_PER_10M_MIN,
                VerifyStage.VERIFIED, reason, ThinkingGymEngine.normalizeIfThenRule(
                    answer, "IF 遇到同类反考 THEN 回到原题检查推导依据"),
            )
            "needs_evidence" -> Stage2Verdict(
                GymAttemptCategory.GENUINE_MISCONCEPTION, false, 0, VerifyStage.STAGE2_ADVERSARIAL_PROBE,
                feedback, "", needsEvidence = true, retryCount = attempts, retainedAnswer = answer,
            )
            "retry", "scaffold" -> {
                val count = (attempts + 1).coerceAtMost(2)
                Stage2Verdict(
                    GymAttemptCategory.GENUINE_MISCONCEPTION, false, 0,
                    if (count == 2) VerifyStage.SCAFFOLD_RECOVERY else VerifyStage.STAGE2_ADVERSARIAL_PROBE,
                    feedback, "", retryCount = count, defectCodes = defects, downshiftChoices = choices,
                    retainedAnswer = answer,
                )
            }
            else -> null
        }
    }

    fun parsePhoneApiRubricVerdict(
        raw: String,
        probe: AdversarialProbe,
        answer: String,
        attempts: Int,
        assisted: Boolean,
    ): Stage2Verdict? {
        val trimmed = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val obj = runCatching { AnchorJson.parse(trimmed) as? Map<*, *> }.getOrNull() ?: return null
        val kindRaw = (obj["verdict"] as? String)?.trim()?.lowercase()
            ?: if (obj["pass"] == true) "pass" else "retry"
        val kind = when (kindRaw) {
            "pass", "needs_evidence", "retry", "scaffold" -> kindRaw
            else -> if (obj["pass"] == true) "pass" else "retry"
        }
        val effectiveKind = if (kind == "retry" && attempts >= 2) "scaffold" else kind
        val reason = (obj["reason"] as? String)?.trim().orEmpty()
            .ifBlank { if (effectiveKind == "pass") "语义校验因果成立，放行结算。" else "请补足关键前提与因果链。" }
        val next = (obj["next_probe"] as? String)?.trim().orEmpty()
            .ifBlank { probe.scaffoldHint.ifBlank { "请写明谁导致了什么变化。" } }
        val defects = ((obj["defect_codes"] as? List<*>) ?: emptyList<Any?>())
            .mapNotNull { (it as? String)?.trim()?.takeIf { s -> s in codes } }
            .distinct()
        var choices = ((obj["downshift_choices"] as? List<*>) ?: emptyList<Any?>())
            .mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
            .distinct()
            .take(2)
        if (effectiveKind == "scaffold" && choices.size < 2) {
            choices = probe.scaffoldChoices.take(2)
        }
        val extractedRule = (obj["if_then_rule"] as? String)?.trim().orEmpty()
        val feedback = if (effectiveKind == "pass") reason else listOf(reason, next).joinToString("\n")
        return when (effectiveKind) {
            "pass" -> Stage2Verdict(
                GymAttemptCategory.INDEPENDENT_PASS,
                true,
                if (assisted) 2 else HardVerificationEngine.BONUS_BANK_PER_10M_MIN,
                VerifyStage.VERIFIED,
                reason,
                ThinkingGymEngine.normalizeIfThenRule(
                    extractedRule.ifBlank { answer },
                    "IF 遇到同类反考 THEN 回到原题检查推导依据",
                ),
            )
            "needs_evidence" -> Stage2Verdict(
                GymAttemptCategory.GENUINE_MISCONCEPTION,
                false,
                0,
                VerifyStage.STAGE2_ADVERSARIAL_PROBE,
                feedback,
                "",
                needsEvidence = true,
                retryCount = attempts,
                retainedAnswer = answer,
            )
            else -> {
                val count = (attempts + 1).coerceAtMost(2)
                Stage2Verdict(
                    GymAttemptCategory.GENUINE_MISCONCEPTION,
                    false,
                    0,
                    if (count >= 2 || effectiveKind == "scaffold") VerifyStage.SCAFFOLD_RECOVERY else VerifyStage.STAGE2_ADVERSARIAL_PROBE,
                    feedback,
                    "",
                    retryCount = count,
                    defectCodes = defects,
                    downshiftChoices = if (count >= 2 || effectiveKind == "scaffold") choices else emptyList(),
                    retainedAnswer = answer,
                )
            }
        }
    }

    /** Called only from a worker. The caller bounds the whole operation including queueing and DNS. */
    fun post(cfg: TailscaleBridgeConfig, body: String): String? {
        val url = TailscaleBridgeProtocol.bridgeEndpointUrl(cfg, "/api/verify/rubric-judge")
        if (url.isBlank()) return null
        val conn = URL(url).openConnection() as HttpURLConnection
        return try {
            conn.instanceFollowRedirects = false
            conn.requestMethod = "POST"
            conn.connectTimeout = 900
            conn.readTimeout = 3600
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            if (cfg.authToken.isNotBlank()) conn.setRequestProperty("X-Yumao-Token", cfg.authToken.trim())
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode != 200) return null
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val chunk = CharArray(2048)
                val result = StringBuilder()
                while (true) {
                    val n = reader.read(chunk)
                    if (n < 0) break
                    if (result.length + n > 16384) return null
                    result.append(chunk, 0, n)
                }
                result.toString()
            }
        } finally {
            conn.disconnect()
        }
    }
}
