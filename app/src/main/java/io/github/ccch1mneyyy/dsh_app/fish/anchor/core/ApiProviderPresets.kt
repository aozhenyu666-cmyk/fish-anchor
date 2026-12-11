package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

data class ApiProviderPreset(
    val id: String,
    val name: String,
    val baseUrl: String,
    val defaultModel: String,
    val suggestedModels: List<String>,
)

/**
 * Pure JVM-testable OpenAI-compatible API provider presets and `/models` parser
 * (Cherry-Studio / ChatBox style quick-switch + live model list extraction).
 */
object ApiProviderPresets {
    val PRESETS: List<ApiProviderPreset> = listOf(
        ApiProviderPreset(
            id = "deepseek",
            name = "DeepSeek",
            baseUrl = "https://api.deepseek.com/v1",
            defaultModel = "deepseek-chat",
            suggestedModels = listOf("deepseek-chat", "deepseek-reasoner"),
        ),
        ApiProviderPreset(
            id = "gemini",
            name = "Gemini 兼容",
            baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
            defaultModel = "gemini-2.5-flash",
            suggestedModels = listOf("gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.0-flash"),
        ),
        ApiProviderPreset(
            id = "openrouter",
            name = "OpenRouter",
            baseUrl = "https://openrouter.ai/api/v1",
            defaultModel = "google/gemini-2.5-flash",
            suggestedModels = listOf("google/gemini-2.5-flash", "deepseek/deepseek-chat-v3-0324", "openai/gpt-4o-mini"),
        ),
        ApiProviderPreset(
            id = "siliconflow",
            name = "硅基流动",
            baseUrl = "https://api.siliconflow.cn/v1",
            defaultModel = "deepseek-ai/DeepSeek-V3",
            suggestedModels = listOf("deepseek-ai/DeepSeek-V3", "deepseek-ai/DeepSeek-R1", "Qwen/Qwen2.5-72B-Instruct"),
        ),
        ApiProviderPreset(
            id = "openai",
            name = "OpenAI",
            baseUrl = "https://api.openai.com/v1",
            defaultModel = "gpt-4o-mini",
            suggestedModels = listOf("gpt-4o-mini", "gpt-4.1-mini", "gpt-4o"),
        ),
    )

    fun findByBaseUrl(baseUrl: String): ApiProviderPreset? {
        val norm = baseUrl.trim().trimEnd('/').lowercase()
        return PRESETS.firstOrNull { norm.startsWith(it.baseUrl.lowercase()) }
    }

    fun suggestedModelsFor(baseUrl: String): List<String> =
        findByBaseUrl(baseUrl)?.suggestedModels
            ?: PRESETS.flatMap { it.suggestedModels }.distinct()

    fun normalizeVersionedBaseUrl(baseUrl: String): String {
        var clean = baseUrl.trim().trimEnd('/')
        if (clean.isEmpty()) return "https://api.deepseek.com/v1"
        if (clean.endsWith("/chat/completions")) {
            clean = clean.removeSuffix("/chat/completions").trimEnd('/')
        }
        if (clean.endsWith("/models")) {
            clean = clean.removeSuffix("/models").trimEnd('/')
        }
        val low = clean.lowercase()
        val hasVersionSegment = Regex("/v\\d+(beta)?(/|$)|/openai(/|$)|/paas/|/compatible-mode/").containsMatchIn(low)
        return if (hasVersionSegment) clean else "$clean/v1"
    }

    fun buildChatCompletionsEndpoint(baseUrl: String): String {
        val clean = baseUrl.trim().trimEnd('/')
        if (clean.endsWith("/chat/completions")) return clean
        return "${normalizeVersionedBaseUrl(clean)}/chat/completions"
    }

    fun buildModelsEndpoint(baseUrl: String): String {
        val clean = baseUrl.trim().trimEnd('/')
        if (clean.endsWith("/models")) return clean
        return "${normalizeVersionedBaseUrl(clean)}/models"
    }

    fun parseModelsListResponse(rawJson: String): List<String> {
        val parsed = runCatching { AnchorJson.parse(rawJson) }.getOrNull() ?: return emptyList()
        val extracted = ArrayList<String>()
        when (parsed) {
            is Map<*, *> -> {
                (parsed["data"] as? List<*>)?.forEach { elem ->
                    ((elem as? Map<*, *>)?.get("id") ?: (elem as? Map<*, *>)?.get("name") ?: elem as? String)
                        ?.toString()?.trim()?.removePrefix("models/")?.takeIf { it.isNotEmpty() }?.let(extracted::add)
                }
                (parsed["models"] as? List<*>)?.forEach { elem ->
                    val rawName = when (elem) {
                        is Map<*, *> -> (elem["id"] ?: elem["name"])?.toString()
                        else -> elem?.toString()
                    }
                    rawName?.trim()?.removePrefix("models/")?.takeIf { it.isNotEmpty() }?.let(extracted::add)
                }
            }
            is List<*> -> {
                parsed.forEach { elem ->
                    val rawName = when (elem) {
                        is Map<*, *> -> (elem["id"] ?: elem["name"])?.toString()
                        else -> elem?.toString()
                    }
                    rawName?.trim()?.removePrefix("models/")?.takeIf { it.isNotEmpty() }?.let(extracted::add)
                }
            }
        }
        return extracted.distinct()
            .sortedWith(compareBy<String>({ modelPriorityRank(it) }, { it.lowercase() }))
            .take(400)
    }

    private fun modelPriorityRank(id: String): Int {
        val low = id.lowercase()
        if (low.contains("embed") || low.contains("whisper") || low.contains("tts") ||
            low.contains("dall-e") || low.contains("moderation") || low.contains("rerank") ||
            low.contains("audio") || low.contains("realtime") || low.contains("imagen")
        ) {
            return 2
        }
        if (low.contains("gemini") || low.contains("deepseek") || low.contains("claude") ||
            low.contains("gpt-4") || low.contains("gpt-5") || low.contains("qwen") ||
            low.contains("glm") || low.startsWith("o1") || low.startsWith("o3") || low.startsWith("o4")
        ) {
            return 0
        }
        return 1
    }
}
