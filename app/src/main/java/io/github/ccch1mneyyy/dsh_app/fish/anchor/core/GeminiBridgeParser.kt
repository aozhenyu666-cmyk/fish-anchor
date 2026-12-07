package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

data class QueuedAiPush(
    val id: String,
    val targetShell: String, // "focus" | "debate" | "radar" | "usage" | "real" | "gemini" | "rhythm"
    val title: String,
    val body: String,
    val createdWallMs: Long,
    val expiresWallMs: Long,
)

data class SchedulePolicyPatch(
    val intensityMode: DispatchIntensityMode? = null,
    val morningRange: Pair<Int, Int>? = null,
    val afternoonRange: Pair<Int, Int>? = null,
    val eveningSettleStart: Int? = null,
    val ebbinghausEnabled: Boolean? = null,
    val boostDeepTutorWhenOnline: Boolean? = null,
) {
    fun applyTo(base: SchedulePolicy): SchedulePolicy = SchedulePolicy(
        intensityMode = intensityMode ?: base.intensityMode,
        morningStart = morningRange?.first ?: base.morningStart,
        morningEnd = morningRange?.second ?: base.morningEnd,
        afternoonStart = afternoonRange?.first ?: base.afternoonStart,
        afternoonEnd = afternoonRange?.second ?: base.afternoonEnd,
        eveningSettleStart = eveningSettleStart ?: base.eveningSettleStart,
        sleepStart = base.sleepStart,
        ebbinghausEnabled = ebbinghausEnabled ?: base.ebbinghausEnabled,
        boostDeepTutorWhenOnline = boostDeepTutorWhenOnline ?: base.boostDeepTutorWhenOnline,
        allowGeminiOverride = base.allowGeminiOverride,
    ).normalized()
}

data class SharedIngestResult(
    val directive: YumaoDirective?,
    val queuedPushes: List<QueuedAiPush>,
    val extractedRealTasks: List<String>,
    val extractedTip: String,
    val rawSummary: String,
    val schedulePatch: SchedulePolicyPatch? = null,
    val customTasks: List<CustomRecurringTask> = emptyList(),
)

/**
 * Pure JVM-testable zero-API official Gemini App / Live bidirectional parser & Gem blueprint:
 * - Parses `【语锚指令】` lines for instant ledger / break / campaign mutations.
 * - Parses `【推面】` / `【下张弹窗】` lines authored by Gemini into live custom popup payloads (`QueuedAiPush`).
 * - Parses `【调度设定】` and `【任务源】` so Gemini can customize time-slot rules and recurring tasks.
 * - Falls back cleanly on plain conversational Gemini replies to capture dated errands or concise tips.
 */
object GeminiBridgeParser {
    private val PUSH_LINE_RE = Regex("【?(?:推面|下张弹窗)】?\\s*[:：]?\\s*(.+)$", RegexOption.MULTILINE)
    private val SCHEDULE_LINE_RE = Regex("【?(?:调度设定|排程设定)】?\\s*[:：]?\\s*(.+)$", RegexOption.MULTILINE)
    private val CUSTOM_TASK_LINE_RE = Regex("【?(?:任务源|固定任务)】?\\s*[:：]?\\s*(.+)$", RegexOption.MULTILINE)
    private val HOUR_RANGE_RE = Regex("(\\d{1,2})\\s*[-~至到]\\s*(\\d{1,2})")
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

        val schedulePatch = parseSchedulePatch(clean)
        val customTasks = parseCustomTaskSources(clean, nowWallMs)

        val realTasks = ArrayList<String>()
        var extractedTip = ""
        if (directive == null && pushes.isEmpty() && schedulePatch == null && customTasks.isEmpty()) {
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
            schedulePatch = schedulePatch,
            customTasks = customTasks,
        )
    }

    private fun parseSchedulePatch(clean: String): SchedulePolicyPatch? {
        val m = SCHEDULE_LINE_RE.find(clean) ?: return null
        val payload = m.groupValues[1].trim()
        if (payload.isEmpty()) return null
        var intensity: DispatchIntensityMode? = null
        var morning: Pair<Int, Int>? = null
        var afternoon: Pair<Int, Int>? = null
        var eveningStart: Int? = null
        var ebbinghaus: Boolean? = null
        var boostDt: Boolean? = null

        for (part in payload.split(Regex("[|｜]"))) {
            val p = part.trim()
            val eq = p.indexOf('=').takeIf { it >= 0 } ?: p.indexOf('＝')
            if (eq <= 0) continue
            val k = p.substring(0, eq).trim()
            val v = p.substring(eq + 1).trim()
            when {
                k.contains("模式") || k.contains("强度") -> intensity = DispatchIntensityMode.fromCode(v)
                k.contains("上午") || k.contains("早") -> {
                    val rm = HOUR_RANGE_RE.find(v)
                    if (rm != null) {
                        val s = rm.groupValues[1].toIntOrNull()
                        val e = rm.groupValues[2].toIntOrNull()
                        if (s != null && e != null && e > s) morning = s to e
                    }
                }
                k.contains("午后") || k.contains("下午") -> {
                    val rm = HOUR_RANGE_RE.find(v)
                    if (rm != null) {
                        val s = rm.groupValues[1].toIntOrNull()
                        val e = rm.groupValues[2].toIntOrNull()
                        if (s != null && e != null && e > s) afternoon = s to e
                    }
                }
                k.contains("晚间") || k.contains("封账") -> {
                    eveningStart = Regex("(\\d{1,2})").find(v)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(19, 22)
                }
                k.contains("艾宾浩斯") || k.contains("复习") -> {
                    ebbinghaus = parseBoolTag(v)
                }
                k.contains("deeptutor", ignoreCase = true) || k.contains("置顶") -> {
                    boostDt = parseBoolTag(v)
                }
            }
        }
        return if (intensity == null && morning == null && afternoon == null && eveningStart == null && ebbinghaus == null && boostDt == null) {
            null
        } else {
            SchedulePolicyPatch(
                intensityMode = intensity,
                morningRange = morning,
                afternoonRange = afternoon,
                eveningSettleStart = eveningStart,
                ebbinghausEnabled = ebbinghaus,
                boostDeepTutorWhenOnline = boostDt,
            )
        }
    }

    private fun parseCustomTaskSources(clean: String, nowWallMs: Long): List<CustomRecurringTask> {
        val out = ArrayList<CustomRecurringTask>()
        CUSTOM_TASK_LINE_RE.findAll(clean).forEachIndexed { idx, m ->
            val payload = m.groupValues[1].trim()
            var title = ""
            var firstStep = ""
            var dur = 15
            var track = TimeSlotTrack.MIXED_REVIEW_REAL
            var appLabel = ""
            for (part in payload.split(Regex("[|｜]"))) {
                val p = part.trim()
                val eq = p.indexOf('=').takeIf { it >= 0 } ?: p.indexOf('＝')
                if (eq > 0) {
                    val k = p.substring(0, eq).trim()
                    val v = p.substring(eq + 1).trim()
                    when {
                        k.contains("标题") || k.contains("名称") -> title = v.take(36)
                        k.contains("起手") || k.contains("动作") -> firstStep = v.take(64)
                        k.contains("时长") || k.contains("分钟") -> dur = Regex("\\d+").find(v)?.value?.toIntOrNull()?.coerceIn(5, 60) ?: 15
                        k.contains("时段") || k.contains("轨道") -> track = TimeSlotTrack.fromCode(v)
                        k.contains("应用") || k.contains("App", ignoreCase = true) -> appLabel = v.take(28)
                    }
                } else if (title.isEmpty() && p.length >= 3) {
                    title = p.take(36)
                }
            }
            if (title.isNotEmpty()) {
                out.add(
                    CustomRecurringTask(
                        id = "gem_${nowWallMs.toString(36)}_$idx",
                        title = title,
                        firstStep = firstStep.ifBlank { title },
                        targetMin = dur,
                        preferredTrack = track,
                        targetAppLabel = appLabel,
                        enabled = true,
                    ),
                )
            }
        }
        return out
    }

    private fun parseBoolTag(raw: String): Boolean? {
        val low = raw.trim().lowercase()
        return when {
            low.contains("关") || low.contains("停") || low == "false" || low == "off" || low == "0" -> false
            low.contains("开") || low.contains("启") || low == "true" || low == "on" || low == "1" -> true
            else -> null
        }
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
（如用户主动要求调整每日时间表或新增固定打卡任务，可追加输出：）
【调度设定】模式=AB(可选A/AB/B) | 上午=8-11 | 午后=14-17 | 晚间=21 | 艾宾浩斯=开 | DeepTutor置顶=开
【任务源】标题=每日15m刷题 | 起手=打开题本第1页 | 时长=15 | 时段=午后 | 应用=粉笔
    """.trim()
}
