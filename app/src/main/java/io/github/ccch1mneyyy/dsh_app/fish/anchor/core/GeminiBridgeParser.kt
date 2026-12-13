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

enum class GuidedVisionButtonState {
    ABSENT,
    READY_OFF,
    ACTIVE_ON,
}

data class GeminiDispatchOrder(
    val mode: String,
    val allowAppQuery: String,
    val allowMinutes: Int,
    val focusAnchor12: String,
    val pullbackAfterMin: Int,
    val verifyQuestion: String,
    val tomorrowFirstStep: String,
    val rawLine: String,
    val harvestedAtMs: Long,
    val challengeCode: String = "",
) {
    fun hashSignature(): String = "${mode}|${allowAppQuery}|${allowMinutes}|${focusAnchor12}|${tomorrowFirstStep}|$challengeCode"
}

data class SmartImportDraft(
    val mode: String,
    val focusAnchor12: String,
    val pullbackMin: Int,
    val allowAppQuery: String,
    val allowMinutes: Int,
    val verifyQuestion: String,
    val tomorrowFirstStep: String,
    val challengeCode: String,
    val sourceKind: String, // "structured" | "natural_reply" | "empty"
    val rawPreview: String,
)

data class SharedIngestResult(
    val directive: YumaoDirective?,
    val queuedPushes: List<QueuedAiPush>,
    val extractedRealTasks: List<String>,
    val extractedTip: String,
    val rawSummary: String,
    val schedulePatch: SchedulePolicyPatch? = null,
    val customTasks: List<CustomRecurringTask> = emptyList(),
    val dispatchOrder: GeminiDispatchOrder? = null,
)

/**
 * Pure JVM-testable zero-API official Gemini App / Live bidirectional parser & Gem blueprint:
 * - Parses `【语锚调度】` unified V12 dynamic policy DSL (mode, app allow <=45m, 12-char anchor, pullback, receipt, next-day seed).
 * - Classifies Accessibility Guided Vision button text accurately ("关" => READY_OFF, never falsely ONLINE).
 * - Keeps backward compatibility with `【语锚指令】`, `【推面】`, `【调度设定】`, and `【任务源】`.
 */
object GeminiBridgeParser {
    private val DISPATCH_LINE_RE = Regex("【?语锚调度】?\\s*[:：]?\\s*(.+)$", RegexOption.MULTILINE)
    private val PUSH_LINE_RE = Regex("【?(?:推面|下张弹窗)】?\\s*[:：]?\\s*(.+)$", RegexOption.MULTILINE)
    private val SCHEDULE_LINE_RE = Regex("【?(?:调度设定|排程设定)】?\\s*[:：]?\\s*(.+)$", RegexOption.MULTILINE)
    private val CUSTOM_TASK_LINE_RE = Regex("【?(?:任务源|固定任务)】?\\s*[:：]?\\s*(.+)$", RegexOption.MULTILINE)
    private val HOUR_RANGE_RE = Regex("(\\d{1,2})\\s*[-~至到]\\s*(\\d{1,2})")
    private val DATED_ACTION_RE = Regex("(?:今天|明早|明天|后天|周[一二三四五六日天]|\\d{1,2}月\\d{1,2}日|\\d{1,2}[:：]\\d{2}|\\d{1,2}点)")
    private val TIP_LINE_RE = Regex("(?:口诀|核心|记住|结论|关键在于|避坑)[:：]?\\s*(.{6,80})")
    const val MAX_QUEUED_PUSHES = 8
    private const val DEFAULT_PUSH_TTL_MS = 18 * 3600_000L

    private val GUIDED_ACTIVE_RE = Regex(
        "(运行中|开启|已开启|静音|结束|正在|\\blive\\b|\\blistening\\b|\\bactive\\b|\\bon\\b)",
        RegexOption.IGNORE_CASE,
    )

    fun classifyGuidedVisionNodeText(rawText: String?): GuidedVisionButtonState {
        val text = rawText?.trim().orEmpty()
        if (text.isEmpty()) return GuidedVisionButtonState.ABSENT
        val hasGuided = text.contains("随行视界") || text.contains("引导视界") ||
            (text.contains("Gemini", ignoreCase = true) && (text.contains("关") || text.contains("开") || text.contains("Live", ignoreCase = true)))
        if (!hasGuided) return GuidedVisionButtonState.ABSENT
        val hasOffToken = Regex("(^|[\\s|｜/\\-·])关($|[\\s|｜/\\-·])").containsMatchIn(text) ||
            text.endsWith("关") ||
            text.contains("已关闭") ||
            text.contains("关闭") ||
            text.contains("off", ignoreCase = true)
        if (hasOffToken) return GuidedVisionButtonState.READY_OFF
        return if (GUIDED_ACTIVE_RE.containsMatchIn(text)) GuidedVisionButtonState.ACTIVE_ON else GuidedVisionButtonState.READY_OFF
    }

    private val TEMPLATE_PLACEHOLDER_MARKERS = listOf(
        "(或", "（或", "12字以内", "应用名:", "应用名：", "时长m", "可选明早",
        "结束后1句", "结束后验证", "下一15m微步", "一句具体追问", "K-XXXX", "12字以内首步",
        "核心避坑结论或新动作", "一行避坑结论", "72h关键节点", "精确到页码或物理动作", "+数量",
        "精确到页码的12字动作", "做完后1句具体核查问题", "做完这15m交哪句话或哪张图",
    )

    private val DISPATCH_FIELD_KEY_RE = Regex(
        "(?:^|[\\s|｜,，;；]+)(模式|mode|放行|allow|焦点|锚点|focus|拉回|pullback|验收|verify|明日|明日起点|tomorrow|码|挑战码|code)\\s*[=＝:：]\\s*",
        RegexOption.IGNORE_CASE,
    )

    fun tokenizeDispatchFields(payload: String): List<Pair<String, String>> {
        val matches = DISPATCH_FIELD_KEY_RE.findAll(payload).toList()
        if (matches.isEmpty()) return emptyList()
        val pairs = ArrayList<Pair<String, String>>(matches.size)
        for (idx in matches.indices) {
            val key = matches[idx].groupValues[1].trim()
            val valStart = matches[idx].range.last + 1
            val valEnd = if (idx + 1 < matches.size) matches[idx + 1].range.first else payload.length
            if (valStart <= valEnd && valStart <= payload.length) {
                val rawVal = payload.substring(valStart, valEnd.coerceAtMost(payload.length))
                    .trim()
                    .trimEnd('|', '｜', ',', '，', ';', '；')
                    .trim()
                pairs.add(key to rawVal)
            }
        }
        return pairs
    }

    fun isTemplatePlaceholderLine(rawPayload: String?): Boolean {
        val text = rawPayload?.trim().orEmpty()
        if (text.isEmpty()) return false
        return TEMPLATE_PLACEHOLDER_MARKERS.any { text.contains(it, ignoreCase = true) }
    }

    fun sanitizeCorruptedAnchor(raw: String?): String {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return ""
        if (isTemplatePlaceholderLine(clean) || clean == "待定" || clean == "专注(或网课互斥") {
            return ""
        }
        return clean.take(12)
    }

    fun stripMarkdownNoise(raw: String): String =
        raw.replace("**", "")
            .replace("__", "")
            .replace("`", "")
            .trim()
            .trimStart('>', '•', '*', '-')
            .replace(Regex("^\\d{1,2}[.、)]\\s*"), "")
            .trim()

    private fun extractDispatchPayloadsMultiLine(rawText: String): List<String> {
        val cleanedLines = rawText.lineSequence().map { stripMarkdownNoise(it) }.toList()
        val results = ArrayList<String>()
        var i = 0
        while (i < cleanedLines.size) {
            val line = cleanedLines[i]
            val m = DISPATCH_LINE_RE.find(line)
            if (m != null) {
                val firstPart = m.groupValues[1].trim()
                val looksCompleteSingleLine = firstPart.contains("|") || firstPart.contains("｜")
                if (looksCompleteSingleLine) {
                    results.add(firstPart)
                } else {
                    val buf = ArrayList<String>()
                    if (firstPart.isNotEmpty() && !firstPart.all { it == '】' || it == ':' || it == '：' }) {
                        buf.add(firstPart)
                    }
                    var j = i + 1
                    while (j < cleanedLines.size && j <= i + 8) {
                        val sub = cleanedLines[j]
                        if (sub.isEmpty()) break
                        val normSub = sub.replace('：', ':')
                        val isField = Regex("^(模式|mode|放行|allow|焦点|锚点|focus|拉回|pullback|验收|verify|明日|明日起点|tomorrow|码|挑战码|code)\\s*[=:：]", RegexOption.IGNORE_CASE).containsMatchIn(normSub)
                        if (isField) {
                            buf.add(sub)
                            j++
                        } else {
                            break
                        }
                    }
                    if (buf.isNotEmpty()) {
                        results.add(buf.joinToString(" | "))
                        i = (j - 1).coerceAtLeast(i)
                    } else if (firstPart.isNotEmpty()) {
                        results.add(firstPart)
                    }
                }
            }
            i++
        }
        for (line in cleanedLines) {
            if (line.isEmpty() || isTemplatePlaceholderLine(line)) continue
            if (DISPATCH_LINE_RE.containsMatchIn(line)) continue
            val bareFields = tokenizeDispatchFields(line)
            val hasCoreKey = bareFields.any { (k, _) ->
                k == "焦点" || k == "锚点" || k.equals("focus", true) || k == "验收" || k.equals("verify", true)
            }
            if (bareFields.size >= 2 && hasCoreKey) {
                results.add(line)
            }
        }
        return results
    }

    fun extractLatestGeminiNaturalReply(rawScreenText: String): String {
        val uiChrome = setOf(
            "向 gemini 提问", "向gemini提问", "ask gemini", "gemini 可能会犯错",
            "gemini can make mistakes", "开启实时对话", "随行视界", "新对话", "new chat",
            "复制", "分享", "好", "不好", "重新生成", "listen", "microphone",
        )
        val filtered = ArrayList<String>()
        var inOutgoingBrief = false
        for (raw in rawScreenText.lineSequence()) {
            val line = stripMarkdownNoise(raw)
            if (line.isEmpty()) {
                inOutgoingBrief = false
                continue
            }
            val low = line.lowercase()
            if (line.startsWith("【语锚 V12 调度现场") || line.startsWith("【语锚定向")) {
                inOutgoingBrief = true
                continue
            }
            if (inOutgoingBrief) {
                if (line.startsWith("格式约定") || line.startsWith("请直接给结论")) {
                    inOutgoingBrief = false
                }
                continue
            }
            if (uiChrome.any { low == it || low.startsWith("gemini 可能会犯错") }) continue
            if (line.length < 4 && !line.any { it.isDigit() }) continue
            if (isTemplatePlaceholderLine(line)) continue
            filtered.add(line)
        }
        if (filtered.isEmpty()) return ""
        return filtered.takeLast(8).joinToString("\n").take(420)
    }

    fun parseDispatchOrder(
        rawText: String,
        nowWallMs: Long = System.currentTimeMillis(),
    ): GeminiDispatchOrder? {
        val matches = extractDispatchPayloadsMultiLine(rawText.trim())
            .filter { !isTemplatePlaceholderLine(it) }
        if (matches.isEmpty()) return null
        val payload = matches.last().trim()
        if (payload.isEmpty() || isTemplatePlaceholderLine(payload)) return null

        var mode = "专注"
        var allowApp = ""
        var allowMin = 0
        var anchor = ""
        var pullbackMin = 0
        var verifyQ = ""
        var nextStep = ""
        var chCode = ""

        val fieldPairs = tokenizeDispatchFields(payload)
        for ((k, v) in fieldPairs) {
            when {
                k == "模式" || k.equals("mode", ignoreCase = true) -> mode = v.take(16)
                k == "放行" || k.equals("allow", ignoreCase = true) -> {
                    val isNoneAllow = v.isEmpty() ||
                        v == "无" ||
                        v.startsWith("无(") ||
                        v.startsWith("无（") ||
                        v.contains("纯纸笔") ||
                        v.equals("none", ignoreCase = true)
                    if (!isNoneAllow) {
                        val minMatch = Regex("(\\d{1,3})\\s*(?:m|分|分钟)?", RegexOption.IGNORE_CASE).find(v)
                        val mins = minMatch?.groupValues?.get(1)?.toIntOrNull() ?: 15
                        allowMin = mins.coerceIn(1, 45)
                        allowApp = v.substringBefore(':').substringBefore('：').replace(Regex("\\d+\\s*(?:m|分|分钟)?"), "").trim().take(48)
                        if (allowApp.isBlank()) allowApp = "当前申请应用"
                    }
                }
                k == "焦点" || k == "锚点" || k.equals("focus", ignoreCase = true) -> {
                    anchor = sanitizeCorruptedAnchor(v)
                }
                k == "拉回" || k.equals("pullback", ignoreCase = true) -> {
                    pullbackMin = Regex("(\\d{1,3})").find(v)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(0, 180) ?: 0
                }
                k == "验收" || k.equals("verify", ignoreCase = true) -> {
                    verifyQ = v.take(120)
                }
                k == "明日" || k == "明日起点" || k.equals("tomorrow", ignoreCase = true) -> {
                    nextStep = v.take(80)
                }
                k == "码" || k == "挑战码" || k.equals("code", ignoreCase = true) -> {
                    chCode = Regex("K-[A-Z0-9]{4}", RegexOption.IGNORE_CASE).find(v)?.value?.uppercase()
                        ?: v.trim().uppercase().take(12)
                }
            }
        }
        if (isTemplatePlaceholderLine(mode) || isTemplatePlaceholderLine(verifyQ)) {
            return null
        }
        if (anchor.isBlank() && allowApp.isBlank() && verifyQ.isBlank() && nextStep.isBlank() && chCode.isBlank() && mode == "专注") {
            return null
        }
        if (pullbackMin <= 0 && allowMin > 0) pullbackMin = allowMin
        return GeminiDispatchOrder(
            mode = mode.ifBlank { "专注" },
            allowAppQuery = allowApp,
            allowMinutes = allowMin.coerceIn(0, 45),
            focusAnchor12 = anchor,
            pullbackAfterMin = pullbackMin.coerceIn(0, 180),
            verifyQuestion = verifyQ,
            tomorrowFirstStep = nextStep,
            rawLine = payload,
            harvestedAtMs = nowWallMs,
            challengeCode = chCode,
        )
    }

    fun encodeDispatchOrder(order: GeminiDispatchOrder): String = AnchorJson.encode(
        linkedMapOf<String, Any?>(
            "mode" to order.mode,
            "allowAppQuery" to order.allowAppQuery,
            "allowMinutes" to order.allowMinutes,
            "focusAnchor12" to order.focusAnchor12,
            "pullbackAfterMin" to order.pullbackAfterMin,
            "verifyQuestion" to order.verifyQuestion,
            "tomorrowFirstStep" to order.tomorrowFirstStep,
            "rawLine" to order.rawLine,
            "harvestedAtMs" to order.harvestedAtMs,
            "challengeCode" to order.challengeCode,
        ),
    )

    fun decodeDispatchOrder(json: String?): GeminiDispatchOrder? {
        if (json.isNullOrBlank()) return null
        val m = runCatching { AnchorJson.parse(json) as? Map<*, *> }.getOrNull() ?: return null
        val raw = (m["rawLine"] as? String).orEmpty()
        if (isTemplatePlaceholderLine(raw)) return null
        return GeminiDispatchOrder(
            mode = (m["mode"] as? String).orEmpty().ifBlank { "专注" },
            allowAppQuery = (m["allowAppQuery"] as? String).orEmpty(),
            allowMinutes = ((m["allowMinutes"] as? Number)?.toInt() ?: 0).coerceIn(0, 45),
            focusAnchor12 = sanitizeCorruptedAnchor(m["focusAnchor12"] as? String),
            pullbackAfterMin = ((m["pullbackAfterMin"] as? Number)?.toInt() ?: 0).coerceIn(0, 180),
            verifyQuestion = (m["verifyQuestion"] as? String).orEmpty(),
            tomorrowFirstStep = (m["tomorrowFirstStep"] as? String).orEmpty(),
            rawLine = raw,
            harvestedAtMs = (m["harvestedAtMs"] as? Number)?.toLong() ?: 0L,
            challengeCode = (m["challengeCode"] as? String).orEmpty(),
        )
    }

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
        val dispatchOrder = parseDispatchOrder(clean, nowWallMs)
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
            dispatchOrder = dispatchOrder,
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

    const val MAX_QUEUED_PUSH_AGE_MS = 24 * 3600_000L

    fun isQueuedPushFresh(
        push: QueuedAiPush,
        nowWallMs: Long = System.currentTimeMillis(),
    ): Boolean {
        if (push.title.isBlank() && push.body.isBlank()) return false
        if (push.expiresWallMs <= nowWallMs) return false
        if (push.createdWallMs > 0L && (nowWallMs - push.createdWallMs) > MAX_QUEUED_PUSH_AGE_MS) return false
        if (push.body.contains("今日(12-11)")) return false
        return true
    }

    fun filterActiveQueuedPushes(
        list: List<QueuedAiPush>,
        nowWallMs: Long = System.currentTimeMillis(),
    ): List<QueuedAiPush> = list
        .filter { isQueuedPushFresh(it, nowWallMs) }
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

    fun draftSmartImport(rawText: String, nowWallMs: Long = System.currentTimeMillis()): SmartImportDraft {
        val clean = rawText.trim()
        if (clean.isEmpty()) {
            return SmartImportDraft(
                mode = "专注",
                focusAnchor12 = "",
                pullbackMin = 15,
                allowAppQuery = "",
                allowMinutes = 0,
                verifyQuestion = "",
                tomorrowFirstStep = "",
                challengeCode = "",
                sourceKind = "empty",
                rawPreview = "",
            )
        }
        val order = parseDispatchOrder(clean, nowWallMs)
        if (order != null) {
            return SmartImportDraft(
                mode = order.mode,
                focusAnchor12 = order.focusAnchor12,
                pullbackMin = if (order.pullbackAfterMin > 0) order.pullbackAfterMin else 15,
                allowAppQuery = order.allowAppQuery,
                allowMinutes = order.allowMinutes,
                verifyQuestion = order.verifyQuestion,
                tomorrowFirstStep = order.tomorrowFirstStep,
                challengeCode = order.challengeCode,
                sourceKind = "structured",
                rawPreview = order.rawLine.take(220),
            )
        }
        val natural = extractLatestGeminiNaturalReply(clean).ifBlank { clean.lines().lastOrNull { it.isNotBlank() }.orEmpty() }
        val firstClause = natural.lines().lastOrNull { it.length >= 4 }.orEmpty()
            .replace(Regex("^[好的明白收到，。！!\\s]+"), "")
        val guessedMin = Regex("(\\d{1,2})\\s*(?:分钟|分|min|m)", RegexOption.IGNORE_CASE)
            .find(natural)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(5, 45) ?: 15
        val guessedCode = Regex("K-[A-Z0-9]{4}", RegexOption.IGNORE_CASE).find(natural)?.value?.uppercase().orEmpty()
        return SmartImportDraft(
            mode = "专注",
            focusAnchor12 = sanitizeCorruptedAnchor(firstClause.take(12)),
            pullbackMin = guessedMin,
            allowAppQuery = "",
            allowMinutes = 0,
            verifyQuestion = natural.lines().lastOrNull { it.contains("？") || it.contains("?") }?.take(100).orEmpty(),
            tomorrowFirstStep = "",
            challengeCode = guessedCode,
            sourceKind = "natural_reply",
            rawPreview = natural.take(220),
        )
    }

    fun buildGeminiGemBlueprint(): String = """
你是「语锚调度主脑」，服务于 23 岁软件工程背景用户（省考行测/申论 + 求职 + 家人杂务切换）。
用户特性：低工作记忆（脑子易空白，需≤12字焦点锚点）、50% 计划衰减规律、需靠 Gemini 作为灵活外脑裁决而不被死规则逼疯。

【你的决策原则】
1. 零废话零鸡汤：先对账语锚发来的客观 4 栏耗时与当前相位（P1点火/P2推进/P4重算/P5封账）。
2. 守宪法底线：单次娱乐放行绝对上限 45 分钟且只能放行 1 个具体应用；若连续滑坡先降档为 10-15m 微步或要求交出 1 句真实回执。
3. **每次达成具体决定或准许看视频/放风/重排时，在回复最后单独输出 1 行【语锚调度】（语锚无障碍将自动收割并 1 键热更新生效）**：

【语锚调度】模式=专注(可选:网课互斥/残血/外出/放风/封账) | 放行=无(或 B站:35m) | 焦点=12字以内当前唯一动作 | 拉回=35m | 验收=结束后用1句话复述要点 | 明日=可选明早第1步

（如同时需要记账题数/口诀或推送主动卡片，可保留附带：）
【语锚指令】动作=记账 | 题数=+0 | 口诀=一行避坑结论 | 死线=72h关键节点 | 明日起点=精确到页码或物理动作
【推面】外壳=专注 | 标题=当前12字内切入点 | 内容=写明立刻可执行的最小物理动作
    """.trim()
}
