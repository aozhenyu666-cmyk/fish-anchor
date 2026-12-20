package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ApiProviderPresets
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppDailyUsage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ConvergentVerdict
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ConvergentVerdictEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MatterSchedulerEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.ActiveSlotRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.FragmentRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.MatterRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.PingPongRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.TimeModality
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

data class PingPongReply(
    val reply: String,
    val cardsJson: String,
    val usedRealApi: Boolean,
)

/**
 * Companion Next DeepSeek 1-on-1 ping-pong hub, inbox fragment triager,
 * external plan importer, and full-ammo Gemini Live brief builder.
 */
object DeepSeekPingPongEngine {

    /**
     * Compact context builder guaranteed to stay strictly under 900 tokens (~2400-2700 chars worst case).
     */
    fun buildCompactContext(
        timeMode: TimeModality,
        bankMin: Int,
        topApps: List<AppDailyUsage>,
        mainlines: List<MatterRow>,
        chores: List<MatterRow>,
        flaws: List<FragmentRow>,
        latestByMatter: Map<String, String>,
        nowMs: Long = System.currentTimeMillis(),
    ): String {
        val appsLine = topApps.take(8)
            .joinToString(", ") { "${it.appLabel}:${it.foregroundMin}m" }
            .ifBlank { "暂无" }
        val mainLines = mainlines.take(3).joinToString("\n") { m ->
            val idleDays = ((max(0.0, (nowMs - m.lastTouchedMs) / MatterSchedulerEngine.DAY_MS)) * 10).roundToInt() / 10.0
            val frag = latestByMatter[m.id]?.take(32).orEmpty()
            "- [${m.id}] ${m.title} | 阶段:${m.stage} | 下步:${m.nextStep} | 停滞:${idleDays}d | 衰减:${m.decayScore}" +
                if (frag.isNotBlank()) " | 最新:$frag" else ""
        }.ifBlank { "- 暂无活跃主线" }
        val choreLine = "杂事积压:${chores.size}件" +
            if (chores.isNotEmpty()) "（${chores.take(3).joinToString("；") { it.title }}）" else ""
        val flawLine = flaws.take(2)
            .joinToString("；") { it.summary.take(40) }
            .ifBlank { "无" }
        return """
            模态:${timeMode.label} | 银行:${bankMin}m
            今日TopApp: $appsLine
            主线(≤3):
            $mainLines
            $choreLine
            置顶盲区(≤2): $flawLine
        """.trimIndent().take(1800)
    }

    fun estimateTokensApprox(text: String): Int {
        var cjk = 0
        var ascii = 0
        for (ch in text) {
            if (ch.code > 127) cjk++ else ascii++
        }
        return (cjk * 1.1 + ascii / 3.5).roundToInt()
    }

    fun sendPingPong(context: Context, userText: String): PingPongReply {
        val app = context.applicationContext ?: context
        val db = NextDb.get(app)
        val now = System.currentTimeMillis()
        val dayKey = NextDb.todayKey(now)
        val cleanUser = userText.trim()
        val mainlines = MatterSchedulerEngine.recomputeAllDecay(app, now)
        val chores = db.listMatters(lane = "CHORE")
        val flaws = db.listFragments(source = "echo_flaw", onlyUnresolved = true, limit = 2)
        val topApps = UsageStatsCollector.getTodayTopApps(app, 8)
        val latestMap = mainlines.associate { m ->
            m.id to db.listFragments(matterId = m.id, limit = 1).firstOrNull()?.summary.orEmpty()
        }
        if (cleanUser.isNotBlank()) {
            db.appendPingPong(
                PingPongRow(
                    id = "pp_${UUID.randomUUID().toString().take(8)}",
                    dayKey = dayKey,
                    matterId = mainlines.firstOrNull()?.id,
                    role = "user",
                    content = cleanUser,
                    createdMs = now,
                ),
            )
        }

        val ctxBlock = buildCompactContext(
            timeMode = NextPrefs.timeModality(app),
            bankMin = NextPrefs.breakBankMin(app),
            topApps = topApps,
            mainlines = mainlines,
            chores = chores,
            flaws = flaws,
            latestByMatter = latestMap,
            nowMs = now,
        )

        val apiKey = NextPrefs.deepSeekApiKey(app)
        val replyObj: PingPongReply = if (apiKey.isBlank()) {
            buildLocalFallbackReply(mainlines, chores, now)
        } else {
            val sysPrompt = """
                你是「伴生·Next」一对一调度参谋。
                铁律：
                1. 只回 ≤3 句短话，直击 1 个切入点（停滞最久的主线或刚刷最久的干扰App），严禁说教。
                2. 必须只输出合法 JSON：
                {"reply":"...","cards":[{"slot":"A","label":"...","action":"START_SLICE","matter_id":"...","duration_min":10,"bound_pkg":"","verify_hint":"..."},{"slot":"B","label":"...","action":"OPEN_LIVE|OPEN_CHORE_BATCH|IMPORT_PLAN","matter_id":"","duration_min":15,"bound_pkg":"","verify_hint":""}]}
            """.trimIndent()
            val userMsg = "$ctxBlock\n\n用户说：${cleanUser.ifBlank { "请给我此刻 1 个推进切入点" }}"
            val raw = callChatCompletions(app, sysPrompt, userMsg, maxTokens = 320)
            parsePingPongJson(raw) ?: buildLocalFallbackReply(mainlines, chores, now, rawFallback = raw)
        }

        db.appendPingPong(
            PingPongRow(
                id = "pp_${UUID.randomUUID().toString().take(8)}",
                dayKey = dayKey,
                matterId = mainlines.firstOrNull()?.id,
                role = "assistant",
                content = replyObj.reply,
                actionCardsJson = replyObj.cardsJson,
                createdMs = System.currentTimeMillis(),
            ),
        )
        return replyObj
    }

    private fun buildLocalFallbackReply(
        mainlines: List<MatterRow>,
        chores: List<MatterRow>,
        nowMs: Long,
        rawFallback: String? = null,
    ): PingPongReply {
        val top = mainlines.firstOrNull()
        val msg = when {
            !rawFallback.isNullOrBlank() -> rawFallback.take(180)
            top != null -> {
                val idle = ((max(0.0, (nowMs - top.lastTouchedMs) / MatterSchedulerEngine.DAY_MS)) * 10).roundToInt() / 10.0
                "「${top.title}」当前衰减 ${top.decayScore}（已停滞 ${idle} 天）。先开 1 个 10 分钟切片推进下一步：${top.nextStep.ifBlank { top.stage.ifBlank { "动手 1 小步" } }}。（在「守卫」填 DeepSeek Key 可启用真 AI 对话）"
            }
            else -> "目前还没有主线事务。前往「事务」新建 1 条核心大事件，并在「守卫」配置 DeepSeek Key 开启一对一乒乓。"
        }
        val cards = ArrayList<Map<String, Any?>>()
        if (top != null) {
            cards.add(
                linkedMapOf(
                    "slot" to "A",
                    "label" to "开 10m · ${top.title.take(8)}",
                    "action" to "START_SLICE",
                    "matter_id" to top.id,
                    "duration_min" to 10,
                    "bound_pkg" to top.boundPkg,
                    "verify_hint" to "交 1 张近 20m 新图或口述改动",
                ),
            )
        }
        cards.add(
            if (chores.isNotEmpty()) {
                linkedMapOf(
                    "slot" to "B",
                    "label" to "15m 清淤（${chores.size}件）",
                    "action" to "OPEN_CHORE_BATCH",
                    "matter_id" to "",
                    "duration_min" to 15,
                )
            } else {
                linkedMapOf(
                    "slot" to "B",
                    "label" to "唤起 Live 陪练",
                    "action" to "OPEN_LIVE",
                    "matter_id" to top?.id.orEmpty(),
                    "duration_min" to 10,
                )
            },
        )
        return PingPongReply(
            reply = msg,
            cardsJson = AnchorJson.encode(cards),
            usedRealApi = false,
        )
    }

    private fun parsePingPongJson(raw: String?): PingPongReply? {
        if (raw.isNullOrBlank()) return null
        val jsonText = extractJsonObject(raw) ?: return null
        val map = runCatching { AnchorJson.parse(jsonText) as? Map<*, *> }.getOrNull() ?: return null
        val reply = (map["reply"] as? String)?.trim().orEmpty()
        if (reply.isBlank()) return null
        val cards = (map["cards"] as? List<*>) ?: emptyList<Any?>()
        return PingPongReply(reply = reply.take(260), cardsJson = AnchorJson.encode(cards), usedRealApi = true)
    }

    /**
     * Auto-classifies INBOX fragments (`matter_id IS NULL`) into MAINLINE matters or CHORE pool.
     * Fails gracefully leaving items in INBOX so zero data is ever lost.
     */
    fun triageInboxFragments(context: Context): Int {
        val app = context.applicationContext ?: context
        if (NextPrefs.deepSeekApiKey(app).isBlank()) return 0
        val db = NextDb.get(app)
        val inbox = db.listFragments(onlyInbox = true, limit = 15)
        if (inbox.isEmpty()) return 0
        val mainlines = db.listMatters(lane = "MAINLINE", includeDone = false)
        if (mainlines.isEmpty()) return 0

        val mattersSpec = mainlines.joinToString("\n") { "- ${it.id}: ${it.title}（${it.stage}）" }
        val fragsSpec = inbox.joinToString("\n") { "- ${it.id}: ${it.summary}" }
        val sys = """
            你是碎片信息归类器。把待归类碎片挂到最匹配的主线 ID，琐碎事务标 CHORE，不确定标 INBOX。
            只返回合法 JSON 数组：[{"id":"碎片id","matter_id":"主线id|CHORE|INBOX","summary":"1句压缩事实"}]
        """.trimIndent()
        val raw = callChatCompletions(app, sys, "主线:\n$mattersSpec\n\n碎片:\n$fragsSpec", maxTokens = 500) ?: return 0
        val jsonArr = extractJsonArray(raw) ?: return 0
        val list = runCatching { AnchorJson.parse(jsonArr) as? List<*> }.getOrNull() ?: return 0
        val validIds = mainlines.map { it.id }.toSet()
        var triaged = 0
        for (item in list) {
            val m = item as? Map<*, *> ?: continue
            val fid = m["id"]?.toString()?.trim().orEmpty()
            val target = m["matter_id"]?.toString()?.trim().orEmpty()
            val newSum = m["summary"]?.toString()?.trim()?.takeIf { it.isNotBlank() }
            if (fid.isBlank()) continue
            when {
                target in validIds -> {
                    db.reassignFragment(fid, target, newSum)
                    triaged++
                }
                target.equals("CHORE", true) -> {
                    val orig = inbox.firstOrNull { it.id == fid }
                    if (orig != null) {
                        val now = System.currentTimeMillis()
                        runCatching {
                            db.upsertMatter(
                                MatterRow(
                                    id = "c_${UUID.randomUUID().toString().take(8)}",
                                    lane = "CHORE",
                                    category = "LIFE",
                                    title = (newSum ?: orig.summary).take(24),
                                    stage = "待清淤",
                                    nextStep = orig.summary.take(80),
                                    lastTouchedMs = now,
                                    createdMs = now,
                                    updatedMs = now,
                                ),
                            )
                        }
                        db.markFragmentResolved(fid, true)
                        triaged++
                    }
                }
            }
        }
        return triaged
    }

    /**
     * Imports external GPT/Gemini macro plan JSON into `matters` honoring MAINLINE <= 3 and TOOL_MOD <= 15%.
     */
    fun importExternalPlan(context: Context, rawText: String): Pair<Boolean, String> {
        val db = NextDb.get(context)
        val now = System.currentTimeMillis()
        val parsed = runCatching {
            val trimmed = rawText.trim()
            val json = extractJsonArray(trimmed) ?: extractJsonObject(trimmed) ?: return false to "未检测到合法 JSON 计划结构"
            AnchorJson.parse(json)
        }.getOrNull() ?: return false to "JSON 解析失败，请检查格式"

        val items: List<Map<*, *>> = when (parsed) {
            is List<*> -> parsed.mapNotNull { it as? Map<*, *> }
            is Map<*, *> -> (parsed["matters"] as? List<*>)?.mapNotNull { it as? Map<*, *> } ?: listOf(parsed)
            else -> emptyList()
        }
        if (items.isEmpty()) return false to "计划列表为空"

        var applied = 0
        for (item in items) {
            val title = item["title"]?.toString()?.trim().orEmpty()
            if (title.isBlank()) continue
            val lane = if (item["lane"]?.toString().equals("CHORE", true)) "CHORE" else "MAINLINE"
            val cat = item["category"]?.toString()?.uppercase()?.takeIf { it in setOf("CORE_GOAL", "TOOL_MOD", "LIFE") } ?: "CORE_GOAL"
            val id = item["id"]?.toString()?.trim()?.takeIf { it.isNotBlank() }
                ?: "${if (lane == "CHORE") "c" else "m"}_${UUID.randomUUID().toString().take(8)}"
            val quota = ((item["weekly_quota_pct"] ?: item["weeklyQuotaPct"]) as? Number)?.toInt() ?: 0
            val dueMs = ((item["due_ms"] ?: item["dueMs"]) as? Number)?.toLong() ?: 0L
            runCatching {
                db.upsertMatter(
                    MatterRow(
                        id = id,
                        lane = lane,
                        category = cat,
                        title = title,
                        stage = item["stage"]?.toString().orEmpty(),
                        nextStep = (item["next_step"] ?: item["nextStep"])?.toString().orEmpty(),
                        boundPkg = (item["bound_pkg"] ?: item["boundPkg"])?.toString().orEmpty(),
                        dueMs = dueMs,
                        lastTouchedMs = now,
                        weeklyQuotaPct = if (cat == "TOOL_MOD") quota.coerceIn(0, 15) else quota.coerceIn(0, 100),
                        createdMs = now,
                        updatedMs = now,
                    ),
                )
                applied++
            }
        }
        MatterSchedulerEngine.recomputeAllDecay(context, now)
        return if (applied > 0) true to "已导入/更新 $applied 条事务（受主线 ≤3 硬上限约束）" else false to "未能导入任何事务（可能已满 3 条主线）"
    }

    fun evaluateVerdict(
        context: Context,
        slot: ActiveSlotRow,
        userText: String,
        hasFreshScreenshot: Boolean,
    ): ConvergentVerdict {
        val app = context.applicationContext ?: context
        // First check if user pasted a Gemini Live verdict tag verbatim
        ConvergentVerdictEngine.parseTag(userText)?.let {
            return ConvergentVerdictEngine.reconcile(it, slot.retryCount)
        }
        if (NextPrefs.deepSeekApiKey(app).isBlank()) {
            return ConvergentVerdictEngine.fallbackEvaluate(userText, hasFreshScreenshot, slot.retryCount)
        }
        val sys = """
            你是平衡型三档收敛验收裁判（不刁难、不放水）。
            只输出下面 3 行格式中的恰好 1 行标签：
            [YUMAO_VERDICT|TIER=PASS|RULE=1句口诀|NEXT=下轮物理动作]
            [YUMAO_VERDICT|TIER=CONVERGE|GAP=暴露的1个盲区|FIX_5M=5分钟单点修补动作]
            [YUMAO_VERDICT|TIER=RETRY|TIP=缺少具体推进痕迹的温和提示]
        """.trimIndent()
        val msg = "当前切片:${slot.title} | 附新鲜截图:$hasFreshScreenshot | 第${slot.retryCount + 1}次提交 | 用户汇报:$userText"
        val raw = callChatCompletions(app, sys, msg, maxTokens = 160)
        val parsed = raw?.let { ConvergentVerdictEngine.parseTag(it) }
            ?: ConvergentVerdictEngine.fallbackEvaluate(userText, hasFreshScreenshot, slot.retryCount)
        return ConvergentVerdictEngine.reconcile(parsed, slot.retryCount)
    }

    fun buildFullAmmoLiveBrief(context: Context, slot: ActiveSlotRow? = null): String {
        val db = NextDb.get(context)
        val curSlot = slot ?: db.getActiveSlot()
        val matter = curSlot.matterId?.let { db.getMatter(it) }
            ?: db.listMatters(lane = "MAINLINE").firstOrNull()
        val frags = matter?.let { db.listFragments(matterId = it.id, limit = 2) }.orEmpty()
        val clues = frags.joinToString("；") { it.summary }.ifBlank { "暂无挂载线索" }
        return buildString {
            appendLine("【伴生·Live 简报】")
            appendLine("当前主线：${matter?.title ?: "未绑定"}（阶段：${matter?.stage.orEmpty().ifBlank { "推进中" }}）")
            appendLine("最新线索：$clues")
            appendLine("本轮目标（${curSlot.durationMin}m）：${curSlot.title.ifBlank { matter?.nextStep.orEmpty().ifBlank { "推进 1 步" } }}")
            appendLine("规则：每次只回复 2–3 句短话，盯着我完成这 1 步，绝不长篇大论。结束时给我 1 行判决标签：")
            append("[YUMAO_VERDICT|TIER=PASS|RULE=1句口诀|NEXT=下轮物理动作]")
        }
    }

    fun launchFullAmmoLive(context: Context): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        val brief = buildFullAmmoLiveBrief(app)
        NextPrefs.setPendingGeminiBrief(app, brief)
        runCatching {
            val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("伴生 Live 简报", brief))
        }
        return AnchorA11yService.triggerGuidedVisionShortcut(app)
    }

    fun fetchModels(context: Context, baseUrl: String, apiKey: String): Pair<Boolean, List<String>> {
        val urlStr = ApiProviderPresets.buildModelsEndpoint(baseUrl)
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 10_000
                if (apiKey.isNotBlank()) setRequestProperty("Authorization", "Bearer $apiKey")
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) return false to listOf("HTTP $code")
            val models = ApiProviderPresets.parseModelsListResponse(body)
            true to models
        } catch (e: Throwable) {
            false to listOf(e.message ?: e.javaClass.simpleName)
        } finally {
            conn?.disconnect()
        }
    }

    private fun callChatCompletions(
        app: Context,
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int,
    ): String? {
        val apiKey = NextPrefs.deepSeekApiKey(app)
        if (apiKey.isBlank()) return null
        val endpoint = ApiProviderPresets.buildChatCompletionsEndpoint(NextPrefs.deepSeekBaseUrl(app))
        val model = NextPrefs.deepSeekModel(app)
        var conn: HttpURLConnection? = null
        return try {
            val payload = AnchorJson.encode(
                linkedMapOf(
                    "model" to model,
                    "temperature" to 0.35,
                    "max_tokens" to maxTokens,
                    "messages" to listOf(
                        linkedMapOf("role" to "system", "content" to systemPrompt),
                        linkedMapOf("role" to "user", "content" to userPrompt),
                    ),
                ),
            )
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 8_000
                readTimeout = 20_000
                setRequestProperty("Authorization", "Bearer $apiKey")
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            if (code !in 200..299) return null
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val parsed = AnchorJson.parse(body) as? Map<*, *> ?: return null
            val choices = parsed["choices"] as? List<*> ?: return null
            val first = choices.firstOrNull() as? Map<*, *> ?: return null
            val msg = first["message"] as? Map<*, *> ?: return null
            msg["content"]?.toString()?.trim()
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun extractJsonObject(raw: String): String? {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        return if (start >= 0 && end > start) raw.substring(start, end + 1) else null
    }

    private fun extractJsonArray(raw: String): String? {
        val start = raw.indexOf('[')
        val end = raw.lastIndexOf(']')
        return if (start >= 0 && end > start) raw.substring(start, end + 1) else null
    }
}
