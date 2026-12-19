package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Echo Queue Engine (`echo_queue`):
 * Automatically bridges corrections, stall points, and main-line conclusions from previous
 * drills/tasks/reflections into today's first screen and AI conversation context.
 */
data class EchoQueueItem(
    val id: String,
    val originType: String, // "cognitive" | "schedule" | "reflection" | "bypass"
    val topicTags: String,
    val correctionRule: String,
    val followUpQuestion: String,
    val priority: Int = 3,
    val digestCount: Int = 0,
    val status: String = "open", // "open" | "injected" | "digested"
    val createdMs: Long = 0L,
    val lastInjectedMs: Long = 0L,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "id" to id,
        "originType" to originType,
        "topicTags" to topicTags,
        "correctionRule" to correctionRule,
        "followUpQuestion" to followUpQuestion,
        "priority" to priority,
        "digestCount" to digestCount,
        "status" to status,
        "createdMs" to createdMs,
        "lastInjectedMs" to lastInjectedMs,
    )
}

object EchoQueueEngine {
    fun rankForContext(
        items: List<EchoQueueItem>,
        contextHint: String = "",
        limit: Int = 3,
    ): List<EchoQueueItem> {
        val openItems = items.filter { it.status != "digested" }
        val tokens = ObsidianIndexEngine.tokenize(contextHint)
        return openItems.sortedWith(
            compareByDescending<EchoQueueItem> { item ->
                val hitCount = if (tokens.isEmpty()) 0 else {
                    val hay = "${item.topicTags} ${item.correctionRule} ${item.followUpQuestion}".lowercase()
                    tokens.count { hay.contains(it) }
                }
                hitCount * 10 + item.priority * 3 - item.digestCount
            }.thenByDescending { it.createdMs },
        ).take(limit.coerceIn(1, 10))
    }

    fun formatPromptContext(items: List<EchoQueueItem>): String {
        if (items.isEmpty()) return "回响队列当前无未消化修正。"
        return buildString {
            appendLine("【回响队列 · 必须优先追问/带入的未消化修正】")
            items.forEachIndexed { idx, it ->
                appendLine("${idx + 1}. [${it.originType}·P${it.priority}] ${it.correctionRule}")
                if (it.followUpQuestion.isNotBlank()) {
                    appendLine("   追问：${it.followUpQuestion}")
                }
            }
        }.trim()
    }
}
