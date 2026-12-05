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

    fun buildModelsEndpoint(baseUrl: String): String {
        var clean = baseUrl.trim().trimEnd('/')
        if (clean.isEmpty()) return "https://api.deepseek.com/v1/models"
        if (clean.endsWith("/chat/completions")) {
            clean = clean.removeSuffix("/chat/completions").trimEnd('/')
        }
        return if (clean.endsWith("/models")) clean else "$clean/models"
    }

    fun parseModelsListResponse(rawJson: String): List<String> {
        val m = runCatching { AnchorJson.parse(rawJson) as? Map<*, *> }.getOrNull() ?: return emptyList()
        val data = m["data"] as? List<*> ?: return emptyList()
        return data.asSequence()
            .mapNotNull { elem -> ((elem as? Map<*, *>)?.get("id") as? String)?.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
            .take(150)
            .toList()
    }
}
