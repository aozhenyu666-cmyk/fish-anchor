package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import java.net.HttpURLConnection
import java.net.URL

/** One request per ordinary submission. A valid neutral decision is final, not a network failure. */
object Stage2RubricProtocol {
    const val DEADLINE_MS = 3950L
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
        if ((attempts >= 2) != (kind == "scaffold")) return null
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

    /** Called only from a worker. The caller bounds the whole operation including queueing and DNS. */
    fun post(cfg: TailscaleBridgeConfig, body: String): String? {
        val sync = TailscaleBridgeProtocol.obsidianSyncUrl(cfg)
        if (sync.isBlank()) return null
        val url = sync.removeSuffix("/api/sync") + "/api/verify/rubric-judge"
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
