package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

data class QueuedAiPush(
    val id: String,
    val targetShell: String, // "focus" | "debate" | "radar" | "usage" | "real" | "gemini" | "rhythm"
    val title: String,
    val body: String,
    val createdWallMs: Long,
    val expiresWallMs: Long,
)

data class SharedIngestResult(
    val directive: YumaoDirective?,
    val queuedPushes: List<QueuedAiPush>,
    val extractedRealTasks: List<String>,
    val extractedTip: String,
    val rawSummary: String,
)

/**
 * Pure JVM-testable zero-API official Gemini App / Live bidirectional parser & Gem blueprint:
 * - Parses `【语锚指令】` lines for instant ledger / break / campaign mutations.
 * - Parses `【推面】` / `【下张弹窗】` lines authored by Gemini into live custom popup payloads (`QueuedAiPush`).
 * - Falls back cleanly on plain conversational Gemini replies to capture dated errands or concise tips.
 */
object GeminiBridgeParser {
    private val PUSH_LINE_RE = Regex("【?(?:推面|下张弹窗)】?\\s*[:：]?\\s*(.+)$", RegexOption.MULTILINE)
    private val DATED_ACTION_RE = Regex("(?:今天|明早|明天|后天|周[一二三四五六日天]|\\d{1,2}月\\d{1,2}日|\\d{1,2}[:：]\\d{2}|\\d{1,2}点)")
    private val TIP_LINE_RE = Regex("(?:口诀|核心|记住|结论|关键在于|避坑)[:：]?\\s*(.{6,80})")
    const val MAX_QUEUED_PUSHES = 8
    private const val DEFAULT_PUSH_TTL_MS = 18 * 3600_000L

    fun normalizeShell(rawShell: String?): String {
        val low = rawShell?.trim()?.lowercase().orEmpty()
        return when {
            low.contains("focus") || low.contains("专注") -> "focus"
            low.contains("gemini") || low.contains("语音") -> "gemini"
            low.contains("rhythm") || low.contains("节律") || low.contains("柱") -> "rhythm"
            low.contains("usage") || low.contains("照妖镜") || low.contains("用时") -> "usage"
            low.contains("radar") || low.contains("72") || low.contains("排雷") || low.contains("雷达") -> "radar"
            low.contains("real") || low.contains("现实") || low.contains("杂事") -> "real"
            else -> "debate"
        }
    }

    fun parseSharedText(
        rawText: String,
        nowWallMs: Long = System.currentTimeMillis(),
    ): SharedIngestResult {
        val clean = rawText.trim()
        if (clean.isEmpty()) {
            return SharedIngestResult(null, emptyList(), emptyList(), "", "")
        }
        val directive = AgentProtocol.parseYumaoDirective(clean)
        val pushes = ArrayList<QueuedAiPush>()
        PUSH_LINE_RE.findAll(clean).forEachIndexed { idx, m ->
            val payload = m.groupValues[1].trim()
            val parts = payload.split(Regex("[|｜]"))
            var shell = "debate"
            var title = ""
            var body = ""
            for (part in parts) {
                val p = part.trim()
                val eq = p.indexOf('=').takeIf { it >= 0 } ?: p.indexOf('＝')
                if (eq > 0) {
                    val k = p.substring(0, eq).trim()
                    val v = p.substring(eq + 1).trim()
                    when {
                        k.contains("外壳") || k.contains("类型") || k.equals("shell", ignoreCase = true) -> shell = normalizeShell(v)
                        k.contains("标题") || k.equals("title", ignoreCase = true) -> title = v.take(40)
                        k.contains("内容") || k.contains("正文") || k.equals("body", ignoreCase = true) -> body = v.take(260)
                    }
                } else if (body.isEmpty() && p.length >= 6) {
                    body = p.take(260)
                }
            }
            if (title.isNotEmpty() || body.isNotEmpty()) {
                pushes.add(
                    QueuedAiPush(
                        id = "ai_${nowWallMs.toString(36)}_$idx",
                        targetShell = shell,
                        title = title.ifBlank { "Gemini 定制追问" },
                        body = body.ifBlank { title },
                        createdWallMs = nowWallMs,
                        expiresWallMs = nowWallMs + DEFAULT_PUSH_TTL_MS,
                    ),
                )
            }
        }

        val realTasks = ArrayList<String>()
        var extractedTip = ""
        if (directive == null && pushes.isEmpty()) {
            clean.lines()
                .map { it.trim().trimStart('-', '•', '*', '1', '2', '3', '.', '、') }
                .filter { it.length in 6..60 && DATED_ACTION_RE.containsMatchIn(it) }
                .take(2)
                .forEach { realTasks.add(it) }

            val tipMatch = TIP_LINE_RE.find(clean)
            if (tipMatch != null) {
                extractedTip = tipMatch.groupValues[1].trim().take(72)
            }
        }

        val rawSummary = clean.lines().firstOrNull { it.isNotBlank() }?.take(64).orEmpty()
        return SharedIngestResult(
            directive = directive,
            queuedPushes = pushes,
            extractedRealTasks = realTasks,
            extractedTip = extractedTip,
            rawSummary = rawSummary,
        )
    }

    fun filterActiveQueuedPushes(
        list: List<QueuedAiPush>,
        nowWallMs: Long = System.currentTimeMillis(),
    ): List<QueuedAiPush> = list
        .filter { it.expiresWallMs > nowWallMs && (it.title.isNotBlank() || it.body.isNotBlank()) }
        .take(MAX_QUEUED_PUSHES)

    fun encodeQueuedPushes(list: List<QueuedAiPush>): String {
        val maps = list.take(MAX_QUEUED_PUSHES).map { p ->
            linkedMapOf<String, Any?>(
                "id" to p.id,
                "targetShell" to p.targetShell,
                "title" to p.title,
                "body" to p.body,
                "createdWallMs" to p.createdWallMs,
                "expiresWallMs" to p.expiresWallMs,
            )
        }
        return AnchorJson.encode(maps)
    }

    fun decodeQueuedPushes(json: String?): List<QueuedAiPush> {
        if (json.isNullOrBlank()) return emptyList()
        val parsed = runCatching { AnchorJson.parse(json) as? List<*> }.getOrNull() ?: return emptyList()
        return parsed.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val id = m["id"] as? String ?: return@mapNotNull null
            val shell = (m["targetShell"] as? String)?.let(::normalizeShell) ?: "debate"
            val title = (m["title"] as? String).orEmpty()
            val body = (m["body"] as? String).orEmpty()
            val created = (m["createdWallMs"] as? Number)?.toLong() ?: 0L
            val expires = (m["expiresWallMs"] as? Number)?.toLong() ?: 0L
            QueuedAiPush(id, shell, title, body, created, expires)
        }
    }

    fun buildGeminiGemBlueprint(): String = """
你是「语锚参谋」，服务于 23 岁软件工程背景用户（备考行测/申论 + 求职 + 家人杂务切换）。
用户特性：50% 计划衰减规律、单线程低电量、容易用“调工具/看微信浏览器”拖延、依赖小步视觉/语音起手。

【对话原则】
1. 零废话零鸡汤：直接用用户粘贴过来的「4栏用时 + 3日死任务 + 72h死线」对账。
2. 反谄媚：用户做题或复盘卡壳时，先用 1~2 个反问逼他自己说出前提漏洞，再帮他压缩成 1 句口诀。
3. **每次核心讨论收尾时，请单独输出 1 行【语锚指令】+ 1~2 行【推面】（供语锚弹窗接力执行）**：

【语锚指令】动作=记账(或微块=20/解冻=15) | 题数=+0 | 口诀=一行避坑结论 | 死线=72h关键节点 | 明日起点=精确到页码或物理动作
【推面】外壳=辩论(可选:专注/雷达/用时/现实/节律) | 标题=12字以内锐利标题 | 内容=40字以内针对刚才薄弱点的具体追问或起手指令
    """.trim()
}
