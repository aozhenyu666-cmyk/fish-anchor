package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import android.content.Context

/**
 * Pure-Kotlin + Asset loader for the 3 curated offline quiz banks restored from v26 (687 items total):
 * - `assets/quiz/offline_bank_v26.json` (525 xingce questions)
 * - `assets/quiz/thinking_drills_v26.json` (120 counterfactual thinking drills)
 * - `assets/quiz/street_smart_cases_v268.json` (42 real-world game-theory cases)
 */
object OfflineQuizAssetsLoader {
    const val TRACK_ALL = "ALL"
    const val TRACK_XINGCE = "XINGCE"
    const val TRACK_THINKING = "THINKING"
    const val TRACK_STREET = "STREET"

    private const val FILE_XINGCE = "quiz/offline_bank_v26.json"
    private const val FILE_THINKING = "quiz/thinking_drills_v26.json"
    private const val FILE_STREET = "quiz/street_smart_cases_v268.json"

    @Volatile private var cachedXingce: List<QuizItem>? = null
    @Volatile private var cachedThinking: List<QuizItem>? = null
    @Volatile private var cachedStreet: List<QuizItem>? = null

    fun parseOfflineBankJson(raw: String): List<QuizItem> {
        val root = runCatching { AnchorJson.parse(raw) }.getOrNull() ?: return emptyList()
        val arr = (root as? Map<*, *>)?.get("questions") as? List<*> ?: (root as? List<*>) ?: return emptyList()
        return arr.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val stem = m["stem"]?.toString()?.trim().orEmpty()
            val opts = (m["options"] as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }.orEmpty()
            if (stem.isBlank() || opts.size < 2) return@mapNotNull null
            val ansIdx = decodeAnswerIndex(m["answer"] ?: m["answerIdx"], opts.lastIndex)
            val id = m["id"]?.toString()?.trim()?.ifBlank { "xc_${stem.hashCode()}" } ?: "xc_${stem.hashCode()}"
            val topic = m["topic"]?.toString()?.trim()?.ifBlank { "行测" } ?: "行测"
            val exp = m["analysis"]?.toString()?.trim().orEmpty()
            QuizItem(id, "行测·$topic", stem, opts, ansIdx, exp)
        }.distinctBy { it.id }
    }

    fun parseThinkingDrillsJson(raw: String): List<QuizItem> {
        val root = runCatching { AnchorJson.parse(raw) }.getOrNull() ?: return emptyList()
        val arr = (root as? Map<*, *>)?.get("drills") as? List<*> ?: return emptyList()
        return arr.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val mat = m["shortMaterial"]?.toString()?.trim().orEmpty()
            val prompt = m["step1FactPrompt"]?.toString()?.trim().orEmpty()
            val opts = (m["step2Choices"] as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }.orEmpty()
            if (opts.size < 2 || (mat.isBlank() && prompt.isBlank())) return@mapNotNull null
            val ansIdx = decodeAnswerIndex(m["step2CorrectIndex"], opts.lastIndex)
            val id = m["id"]?.toString()?.trim()?.ifBlank { "td_${mat.hashCode()}" } ?: "td_${mat.hashCode()}"
            val domain = m["domain"]?.toString()?.trim()?.ifBlank { "思维演练" } ?: "思维演练"
            val rule = m["defaultIfThenRule"]?.toString()?.trim().orEmpty()
            val whatIf = m["step3WhatIfPrompt"]?.toString()?.trim().orEmpty()
            val stem = buildString {
                if (mat.isNotBlank()) append(mat)
                if (prompt.isNotBlank()) {
                    if (isNotEmpty()) append("\n")
                    append(prompt)
                }
            }
            val exp = listOf(rule, whatIf).filter { it.isNotBlank() }.joinToString(" · ").take(260)
            QuizItem(id, "思维·$domain", stem, opts, ansIdx, exp)
        }.distinctBy { it.id }
    }

    fun parseStreetSmartJson(raw: String): List<QuizItem> {
        val root = runCatching { AnchorJson.parse(raw) }.getOrNull() ?: return emptyList()
        val arr = (root as? Map<*, *>)?.get("cases") as? List<*> ?: return emptyList()
        return arr.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val scene = m["scene"]?.toString()?.trim().orEmpty()
            val q = m["beat1Question"]?.toString()?.trim().orEmpty()
            val opts = (m["beat1Options"] as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }.orEmpty()
            if (opts.size < 2 || (scene.isBlank() && q.isBlank())) return@mapNotNull null
            val ansIdx = decodeAnswerIndex(m["beat1CorrectIndex"], opts.lastIndex)
            val id = m["id"]?.toString()?.trim()?.ifBlank { "ss_${scene.hashCode()}" } ?: "ss_${scene.hashCode()}"
            val domain = m["domain"]?.toString()?.trim()?.ifBlank { "人性局" } ?: "人性局"
            val exp = m["coachPushbackOnRight"]?.toString()?.trim().orEmpty()
            val stem = buildString {
                if (scene.isNotBlank()) append(scene)
                if (q.isNotBlank()) {
                    if (isNotEmpty()) append("\n")
                    append(q)
                }
            }
            QuizItem(id, "局势·$domain", stem, opts, ansIdx, exp)
        }.distinctBy { it.id }
    }

    fun loadFromAssets(context: Context, trackFilter: String = TRACK_ALL): List<QuizItem> {
        val app = context.applicationContext ?: context
        val norm = trackFilter.trim().uppercase().ifBlank { TRACK_ALL }
        fun readAsset(path: String): String = runCatching {
            app.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrDefault("")

        val xingce by lazy { cachedXingce ?: parseOfflineBankJson(readAsset(FILE_XINGCE)).also { if (it.isNotEmpty()) cachedXingce = it } }
        val thinking by lazy { cachedThinking ?: parseThinkingDrillsJson(readAsset(FILE_THINKING)).also { if (it.isNotEmpty()) cachedThinking = it } }
        val street by lazy { cachedStreet ?: parseStreetSmartJson(readAsset(FILE_STREET)).also { if (it.isNotEmpty()) cachedStreet = it } }

        return when (norm) {
            TRACK_XINGCE -> xingce
            TRACK_THINKING -> thinking
            TRACK_STREET -> street
            else -> xingce + thinking + street
        }
    }

    fun totalOfflineCount(context: Context): Int = loadFromAssets(context, TRACK_ALL).size

    private fun decodeAnswerIndex(raw: Any?, maxIdx: Int): Int {
        if (maxIdx <= 0) return 0
        return when (raw) {
            is Number -> raw.toInt().coerceIn(0, maxIdx)
            is String -> when (raw.trim().uppercase()) {
                "A" -> 0; "B" -> 1; "C" -> 2; "D" -> 3
                else -> raw.trim().toIntOrNull()?.coerceIn(0, maxIdx) ?: 0
            }
            else -> 0
        }
    }
}
