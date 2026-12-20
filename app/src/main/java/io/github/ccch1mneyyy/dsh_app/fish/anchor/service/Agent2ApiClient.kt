package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ApiProviderPresets
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ConvergentVerdict
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ConvergentVerdictEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MatterSchedulerEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QuizItem
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QuizSprintEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.Stage2RubricNormalizer
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.VerdictTier
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.ActiveSlotRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.FragmentRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.MatterRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.PingPongRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * Unified Agent2API Reverse-Proxy Client (replaces legacy DeepSeekPingPongEngine & misheard AgentRApiClient).
 * - WorkBuddy HTTP 400 channel-block circuit breaker (aborts retries immediately, falls back to backup API/local).
 * - Ordered multi-model failover chain, 4s connect / 8s read timeout, ~16s total cap.
 * - Neutral plain-Chinese prompts, tolerant JSON fence stripping, Wi-Fi coalesced batch queue.
 * - Optional PC Hub (:8765) helpers for quiz bank sync, vault brief, and single-wallet reconcile.
 */
object Agent2ApiClient {
    private const val TOTAL_BUDGET_MS = 16_000L
    private const val QUIZ_CACHE_FILE = "quiz_cache.json"
    private const val PC_BRIEF_FILE = "pc_vault_brief.txt"

    private val BLOCKED_400_MARKERS = listOf("unapproved channel", "11-128", "channel_not_allowed", "unsupported channel")

    fun normalizeProxyBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return ""
        val withScheme = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "http://$trimmed"
        }
        return ApiProviderPresets.normalizeVersionedBaseUrl(withScheme)
    }

    fun isWorkBuddyChannelBlocked(httpCode: Int, errorBody: String): Boolean {
        if (httpCode != 400) return false
        val low = errorBody.lowercase()
        return BLOCKED_400_MARKERS.any { low.contains(it) }
    }

    private fun isOnWifi(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }.getOrDefault(false)

    /** Multi-model failover + WorkBuddy 400 breaker + heterogeneous backup API fallback. */
    private fun callWithFailover(
        app: Context,
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int = 360,
    ): String? {
        val policy = RuntimePolicyStore.load(app)
        val a2 = policy.agent2Api
        val a2Key = NextPrefs.agent2ApiKey(app)
        val startMs = System.currentTimeMillis()
        val connMs = a2.connectTimeoutSec * 1000
        val readMs = a2.readTimeoutSec * 1000

        if (a2.baseUrl.isNotBlank()) {
            val endpoint = ApiProviderPresets.buildChatCompletionsEndpoint(normalizeProxyBaseUrl(a2.baseUrl))
            val ordered = (listOf(a2.activeModel) + a2.modelsChain).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            var channelBroken = false
            for (model in ordered) {
                if (System.currentTimeMillis() - startMs > TOTAL_BUDGET_MS) break
                val (ok, code, text) = postChat(endpoint, a2Key, model, systemPrompt, userPrompt, maxTokens, connMs, readMs)
                if (ok && text.isNotBlank()) {
                    NextPrefs.setAgent2ApiHealth(app, "ok", "正常 · $model")
                    return text
                }
                if (isWorkBuddyChannelBlocked(code, text)) {
                    NextPrefs.setAgent2ApiHealth(app, "blocked_400", "渠道拦截($code)已熔断，切备用或本地")
                    channelBroken = true
                    break
                }
                if (code == 401 || code == 403) {
                    NextPrefs.setAgent2ApiHealth(app, "auth_err", "鉴权失败(HTTP $code)，请检查 Gateway Key")
                    channelBroken = true
                    break
                }
                if (code == 429 || code in 500..599 || code == 0) {
                    NextPrefs.setAgent2ApiHealth(app, "degraded", "HTTP $code，尝试下一模型")
                    continue
                }
            }
            if (!channelBroken && NextPrefs.agent2ApiChannelStatus(app) != "ok") {
                NextPrefs.setAgent2ApiHealth(app, "offline", "反代链暂时不可达")
            }
        }

        // Heterogeneous backup direct API
        val bk = policy.backupApi
        val bkKey = NextPrefs.backupApiKey(app)
        if (bk.enabled && bk.baseUrl.isNotBlank() && bkKey.isNotBlank()) {
            val ep = ApiProviderPresets.buildChatCompletionsEndpoint(normalizeProxyBaseUrl(bk.baseUrl))
            val (ok, _, text) = postChat(ep, bkKey, bk.model, systemPrompt, userPrompt, maxTokens, 4_000, 8_000)
            if (ok && text.isNotBlank()) return text
        }
        return null
    }

    private fun postChat(
        endpoint: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
    ): Triple<Boolean, Int, String> {
        var conn: HttpURLConnection? = null
        return try {
            val payload = AnchorJson.encode(
                linkedMapOf(
                    "model" to model,
                    "temperature" to 0.3,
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
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                if (apiKey.isNotBlank()) setRequestProperty("Authorization", "Bearer $apiKey")
                outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) return Triple(false, code, body.take(240))
            val parsed = AnchorJson.parse(body) as? Map<*, *> ?: return Triple(false, code, "")
            val choices = parsed["choices"] as? List<*> ?: return Triple(false, code, "")
            val msg = (choices.firstOrNull() as? Map<*, *>)?.get("message") as? Map<*, *> ?: return Triple(false, code, "")
            val content = msg["content"]?.toString()?.trim().orEmpty()
            Triple(content.isNotBlank(), code, content)
        } catch (e: Throwable) {
            Triple(false, 0, e.javaClass.simpleName)
        } finally {
            conn?.disconnect()
        }
    }

    fun testAndFetchModels(context: Context, baseUrlOverride: String? = null, apiKeyOverride: String? = null): Triple<Boolean, String, List<String>> {
        val app = context.applicationContext ?: context
        val cfg = RuntimePolicyStore.load(app).agent2Api
        val rawBase = baseUrlOverride?.trim().takeIf { !it.isNullOrBlank() } ?: cfg.baseUrl
        if (rawBase.isBlank()) return Triple(false, "请先粘贴 Agent2API 反代地址", emptyList())
        val key = if (apiKeyOverride == "***KEEP***" || apiKeyOverride == null) NextPrefs.agent2ApiKey(app) else apiKeyOverride.trim()
        val endpoint = ApiProviderPresets.buildModelsEndpoint(normalizeProxyBaseUrl(rawBase))
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4_000
                readTimeout = 8_000
                if (key.isNotBlank()) setRequestProperty("Authorization", "Bearer $key")
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (isWorkBuddyChannelBlocked(code, body)) {
                NextPrefs.setAgent2ApiHealth(app, "blocked_400", "渠道拦截($code)")
                return Triple(false, "渠道拦截(HTTP 400)，请检查网关或改用异构备用", emptyList())
            }
            if (code !in 200..299) {
                NextPrefs.setAgent2ApiHealth(app, if (code == 401 || code == 403) "auth_err" else "degraded", "HTTP $code")
                return Triple(false, "HTTP $code：${body.take(80)}", emptyList())
            }
            val models = ApiProviderPresets.parseModelsListResponse(body)
            val msg = "测通 · ${models.size} 个模型"
            NextPrefs.setAgent2ApiHealth(app, "ok", msg)
            Triple(true, msg, models)
        } catch (e: Throwable) {
            NextPrefs.setAgent2ApiHealth(app, "offline", "连接失败：${e.javaClass.simpleName}")
            Triple(false, "连接失败：${e.message ?: e.javaClass.simpleName}", emptyList())
        } finally {
            conn?.disconnect()
        }
    }

    /** Partitioned conversation: sends ONLY current session's recent 8 messages + compact matter/Obsidian context. */
    fun sendPartitionedPingPong(context: Context, sessionId: String, matterId: String?, userText: String): PingPongRow {
        val app = context.applicationContext ?: context
        val db = NextDb.get(app)
        val now = System.currentTimeMillis()
        val dayKey = NextDb.todayKey(now)
        val clean = userText.trim()
        val matter = matterId?.takeIf { it.isNotBlank() && it != "__GENERAL__" }?.let { db.getMatter(it) }
        val sid = sessionId.ifBlank { "s_${UUID.randomUUID().toString().take(8)}" }
        val sessionTitle = matter?.title ?: clean.take(18).ifBlank { "通用对话" }
        db.collapseOldSessionsExcept(sid)
        NextPrefs.setLastActiveSessionId(app, sid)

        val history = db.listSessionMessages(sid, limit = 8)
            .joinToString("\n") { "${if (it.role == "user") "我" else "参谋"}：${it.content.take(120)}" }
        val notes = ObsidianSafSyncService.findRelatedNotes(app, "${matter?.title.orEmpty()} $clean", 2)
            .joinToString("；") { "${it.title}:${it.summarySnippet.take(50)}" }
        val dueFsrs = db.listDueFsrsFragments(now, 1).firstOrNull()?.summary.orEmpty()

        if (clean.isNotBlank()) {
            db.appendPingPong(
                PingPongRow(
                    id = "pp_${UUID.randomUUID().toString().take(8)}",
                    dayKey = dayKey,
                    sessionId = sid,
                    sessionTitle = sessionTitle,
                    matterId = matter?.id,
                    role = "user",
                    content = clean,
                    isCollapsed = false,
                    createdMs = now,
                ),
            )
        }

        val ctx = buildString {
            if (matter != null) appendLine("当前事务：${matter.title} | 阶段：${matter.stage} | 书签：${matter.nextStep}")
            else appendLine("当前为通用空白对话（无绑定主线）")
            if (notes.isNotBlank()) appendLine("相关笔记：$notes")
            if (dueFsrs.isNotBlank()) appendLine("到期盲区：$dueFsrs")
            if (history.isNotBlank()) appendLine("本会话近期：\n$history")
            append("我说：${clean.ifBlank { "给一个此刻立刻能做的 10 分钟动作" }}")
        }

        val sys = """
            你是简练务实的个人执行参谋。
            只回 ≤3 句短话，直给 1 个具体下一步动作，不说教。
            尽量只输出 JSON：{"reply":"...","cards":[{"label":"按钮短名","action":"START_SLICE|OPEN_LIVE","duration_min":10,"matter_id":"${matter?.id.orEmpty()}"}]}
        """.trimIndent()

        val raw = callWithFailover(app, sys, ctx, maxTokens = 280)
        val parsed = raw?.let { r ->
            val j = Stage2RubricNormalizer.extractFirstJson(r)
            j?.let { runCatching { AnchorJson.parse(it) as? Map<*, *> }.getOrNull() }
        }
        val replyText = (parsed?.get("reply") as? String)?.trim()?.takeIf { it.isNotBlank() }
            ?: raw?.take(220)?.takeIf { it.isNotBlank() }
            ?: if (matter != null) "先按书签推进 10 分钟：${matter.nextStep.ifBlank { matter.title }}（网关离线，本地建议）"
            else "网关暂未连通。先回「此刻」开一个 3 分钟短段留书签，或在「守卫」测通 Agent2API。"
        val cardsJson = parsed?.get("cards")?.let { AnchorJson.encode(it) } ?: AnchorJson.encode(
            listOf(
                linkedMapOf("label" to "开 10m 切片", "action" to "START_SLICE", "duration_min" to 10, "matter_id" to matter?.id.orEmpty()),
                linkedMapOf("label" to "唤起 Live", "action" to "OPEN_LIVE", "duration_min" to 15, "matter_id" to matter?.id.orEmpty()),
            ),
        )

        val assistantRow = PingPongRow(
            id = "pp_${UUID.randomUUID().toString().take(8)}",
            dayKey = dayKey,
            sessionId = sid,
            sessionTitle = sessionTitle,
            matterId = matter?.id,
            role = "assistant",
            content = replyText,
            actionCardsJson = cardsJson,
            isCollapsed = false,
            createdMs = System.currentTimeMillis(),
        )
        db.appendPingPong(assistantRow)
        return assistantRow
    }

    fun evaluateFullVerdict(
        context: Context,
        slot: ActiveSlotRow,
        userText: String,
        hasFreshScreenshot: Boolean,
    ): ConvergentVerdict {
        val app = context.applicationContext ?: context
        val isFull = slot.tierKind == "FULL_10M"
        val dayMode = RuntimePolicyStore.currentDayMode(app)
        val noReward = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchGovernor.isWindDownOrCurfew(dayMode, System.currentTimeMillis())

        ConvergentVerdictEngine.parseTag(userText)?.let {
            return ConvergentVerdictEngine.reconcile(it, slot.retryCount, isFull, noReward)
        }

        val notes = ObsidianSafSyncService.findRelatedNotes(app, slot.title, 2)
            .joinToString("；") { it.title }
        val userPrompt = "本轮目标：${slot.title}\n关联笔记：$notes\n已附新鲜截图：$hasFreshScreenshot\n第 ${slot.retryCount + 1} 次提交\n用户汇报：$userText"
        val raw = callWithFailover(app, Stage2RubricNormalizer.buildColdJudgeSystemPrompt(), userPrompt, maxTokens = 160)
        val parsed = raw?.let { ConvergentVerdictEngine.parseTag(it) }
            ?: ConvergentVerdictEngine.fallbackEvaluate(userText, hasFreshScreenshot, slot.retryCount, slot.title)
        return ConvergentVerdictEngine.reconcile(parsed, slot.retryCount, isFull, noReward)
    }

    /** N06: 3-question unfamiliar matter scout to prevent procrastination on ambiguous real-world tasks. */
    fun generateThreeScoutQuestions(context: Context, matter: MatterRow): List<String> {
        val app = context.applicationContext ?: context
        val sys = "把陌生或复杂事务拆成 3 个可直接核实的关键参数问题（每句≤24字），只返回 JSON 字符串数组：[\"问题1\",\"问题2\",\"问题3\"]。"
        val raw = callWithFailover(app, sys, "事务：${matter.title}（阶段：${matter.stage}）", maxTokens = 180)
        val parsed = raw?.let { Stage2RubricNormalizer.extractFirstJson(it) }?.let {
            runCatching { AnchorJson.parse(it) as? List<*> }.getOrNull()
        }?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }?.take(3)
        return if (!parsed.isNullOrEmpty()) parsed else listOf(
            "「${matter.title}」的硬截止日或办理窗口是什么？",
            "需要提前备齐哪 1~2 份关键材料或数字？",
            "最小第 1 步（打电话/查官网/打开文档）找谁核实？",
        )
    }

    /** N07: 90s zero-typing 2-choice icebreaker warmup case (L0). */
    fun generateWarmupCase(context: Context, matter: MatterRow?): Map<String, Any?> {
        val fallback = linkedMapOf<String, Any?>(
            "prompt" to "如果「${matter?.title ?: "当前任务"}」拖 3 天不动，最先坏掉的是哪一环？",
            "optionA" to "死线压力叠高，导致启动阻力翻倍",
            "optionB" to "只是心情问题，放一放反而会自己好",
            "answer" to "A",
            "nudge" to "立刻打开软件只做 2 分钟最小一步：${matter?.nextStep?.ifBlank { "写出第 1 行" } ?: "写出第 1 行"}",
        )
        val app = context.applicationContext ?: context
        val sys = "出一道 1 句 2 选 1 因果破冰题，只返回 JSON：{\"prompt\":\"...\",\"optionA\":\"...\",\"optionB\":\"...\",\"answer\":\"A\",\"nudge\":\"1句立刻起手动作\"}"
        val raw = callWithFailover(app, sys, "目标：${matter?.title ?: "启动拖延"}", maxTokens = 180) ?: return fallback
        val map = Stage2RubricNormalizer.extractFirstJson(raw)?.let {
            runCatching { AnchorJson.parse(it) as? Map<*, *> }.getOrNull()
        } ?: return fallback
        return linkedMapOf(
            "prompt" to (map["prompt"]?.toString()?.ifBlank { fallback["prompt"] } ?: fallback["prompt"]),
            "optionA" to (map["optionA"]?.toString()?.ifBlank { fallback["optionA"] } ?: fallback["optionA"]),
            "optionB" to (map["optionB"]?.toString()?.ifBlank { fallback["optionB"] } ?: fallback["optionB"]),
            "answer" to (map["answer"]?.toString()?.uppercase()?.takeIf { it == "A" || it == "B" } ?: "A"),
            "nudge" to (map["nudge"]?.toString()?.ifBlank { fallback["nudge"] } ?: fallback["nudge"]),
        )
    }

    /** N09: 5-modality full-ammo Gemini Live brief builder. */
    fun buildFiveModalityLiveBrief(context: Context, modalityCode: String, slot: ActiveSlotRow? = null): String {
        val db = NextDb.get(context)
        val curSlot = slot ?: db.getActiveSlot()
        val matter = curSlot.matterId?.let { db.getMatter(it) } ?: db.listMatters(lane = "MAINLINE").firstOrNull()
        val notes = ObsidianSafSyncService.findRelatedNotes(context, matter?.title ?: curSlot.title, 2)
            .joinToString("；") { "${it.title}（${it.summarySnippet.take(40)}）" }.ifBlank { "无" }
        val flaw = db.listDueFsrsFragments(System.currentTimeMillis(), 1).firstOrNull()?.summary ?: "无"
        val modeHeader = when (modalityCode.uppercase()) {
            "IGNITE" -> "模式：点火破冰。只问我 1 个最容易动手的 2 分钟动作，绝不展开大道理。"
            "DESK_PEN" -> "模式：架远纸笔镜头。不念标题，直接盯我的草图/笔迹追问漏洞，每次 2~3 句短乒乓。"
            "OUTDOOR_VOICE" -> "模式：户外纯语音理线。闭卷抽背 1 条旧盲区，并帮我把口述杂念压成 1 句回屋起手书签。"
            "GREY_SCREEN" -> "模式：灰区读屏查资料。如果我停在推荐流或评论区超过 10 秒，立刻点醒我退出。"
            "WRAP_UP" -> "模式：收尾锁书签。帮我压出 1 句口诀和下次直接开干的 1 句物理书签。"
            else -> "模式：简短陪练，每次回复 2~3 句。"
        }
        return buildString {
            appendLine("【伴生·Live 简报】")
            appendLine(modeHeader)
            appendLine("当前主线：${matter?.title ?: "未绑定"}（停手书签：${matter?.nextStep.orEmpty().ifBlank { "待填" }}）")
            appendLine("相关笔记：$notes")
            appendLine("到期盲区：$flaw")
            append("本轮目标（${curSlot.durationMin}m）：${curSlot.title.ifBlank { matter?.nextStep.orEmpty().ifBlank { "推进 1 步" } }}")
        }
    }

    fun launchLiveWithModality(context: Context, modalityCode: String): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        val brief = buildFiveModalityLiveBrief(app, modalityCode)
        NextPrefs.setPendingGeminiBrief(app, brief)
        runCatching {
            val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("伴生 Live 简报", brief))
        }
        return AnchorA11yService.triggerGuidedVisionShortcut(app)
    }

    // ── Quiz Bank Cache & Sync (N01) ───────────────────────────────────────────
    fun loadQuizDeck(context: Context): List<QuizItem> {
        val f = File((context.applicationContext ?: context).filesDir, QUIZ_CACHE_FILE)
        val cached = if (f.exists()) {
            runCatching { QuizSprintEngine.parseQuizPackJson(f.readText(Charsets.UTF_8)) }.getOrDefault(emptyList())
        } else emptyList()
        return if (cached.size >= 6) cached.shuffled().take(6) else QuizSprintEngine.BUILTIN_FALLBACK_ITEMS
    }

    fun generateAiQuizItems(context: Context, topic: String): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        val sys = "生成 6 道高质量四选一选择题，只输出 JSON 数组：[{\"id\":\"ai_1\",\"track\":\"$topic\",\"stem\":\"题干\",\"options\":[\"A项\",\"B项\",\"C项\",\"D项\"],\"answerIdx\":0,\"explanation\":\"1句解析\"}]"
        val raw = callWithFailover(app, sys, "主题：$topic（覆盖概念坑点与反事实推演）", maxTokens = 900)
            ?: return false to "网关离线，当前使用内置 6 道热身题"
        val items = QuizSprintEngine.parseQuizPackJson(raw)
        if (items.size < 4) return false to "生成题数不足，保留原题库"
        File(app.filesDir, QUIZ_CACHE_FILE).writeText(AnchorJson.encode(items.map { it.toMap() }), Charsets.UTF_8)
        NextPrefs.setLastQuizSyncMs(app, System.currentTimeMillis())
        return true to "已生成 ${items.size} 道新题"
    }

    // ── Optional PC Hub (:8765) helpers (3s timeout, zero blocking) ────────────
    fun pullPcQuizBank(context: Context): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        val base = RuntimePolicyStore.load(app).agent2Api.pcHubBaseUrl.let(::normalizePcHubBase)
        if (base.isBlank()) return false to "请先在「守卫」填 PC 中枢地址（可选）"
        val (ok, code, body) = getPc(base + "/api/quiz/sync?since_id=0&limit=60", NextPrefs.pcHubToken(app))
        if (!ok) return false to "PC 题库拉取失败（HTTP $code）"
        val items = QuizSprintEngine.parseQuizPackJson(body)
        if (items.isEmpty()) return false to "PC 返回题库为空"
        File(app.filesDir, QUIZ_CACHE_FILE).writeText(AnchorJson.encode(items.map { it.toMap() }), Charsets.UTF_8)
        NextPrefs.setLastQuizSyncMs(app, System.currentTimeMillis())
        return true to "已从 PC 缓存 ${items.size} 道真题"
    }

    fun pullPcVaultBrief(context: Context): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        val cfg = RuntimePolicyStore.load(app).agent2Api
        if (!cfg.pcVaultBriefEnabled || cfg.pcHubBaseUrl.isBlank()) return false to "未开启 PC 摘要补强"
        val (ok, _, body) = getPc(normalizePcHubBase(cfg.pcHubBaseUrl) + "/api/vault/brief", NextPrefs.pcHubToken(app))
        if (!ok) return false to "PC 摘要离线"
        File(app.filesDir, PC_BRIEF_FILE).writeText(body.take(4000), Charsets.UTF_8)
        return true to "已更新 PC 知识库摘要"
    }

    fun syncSingleWalletWithPc(context: Context): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        val cfg = RuntimePolicyStore.load(app).agent2Api
        val base = normalizePcHubBase(cfg.pcHubBaseUrl)
        if (base.isBlank()) return false to "未填 PC 中枢地址"
        var conn: HttpURLConnection? = null
        return try {
            val usage = UsageStatsCollector.collectToday(app)
            val payload = AnchorJson.encode(
                linkedMapOf(
                    "day" to NextDb.todayKey(),
                    "mobileBreakBankMin" to NextPrefs.breakBankMin(app),
                    "studyMin" to usage.studyMin,
                    "entertainmentMin" to usage.entertainmentMin,
                ),
            )
            conn = (URL("$base/api/sync").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 3_000
                readTimeout = 3_000
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                val tok = NextPrefs.pcHubToken(app)
                if (tok.isNotBlank()) setRequestProperty("X-Yumao-Token", tok)
                outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) return false to "PC 同步 HTTP $code"
            val m = runCatching { AnchorJson.parse(body) as? Map<*, *> }.getOrNull()
            val bank = ((m?.get("unified_break_bank") as? Map<*, *>)?.get("balance_min") as? Number)?.toInt()
            if (bank != null) NextPrefs.setBreakBankMin(app, bank.coerceIn(0, NextPrefs.BANK_MAX_MIN))
            true to "已对账 PC 单钱包（当前 ${NextPrefs.breakBankMin(app)}m / 120m）"
        } catch (e: Throwable) {
            false to "PC 离线：${e.javaClass.simpleName}"
        } finally {
            conn?.disconnect()
        }
    }

    /** Coalesced low-frequency Wi-Fi batch worker for `sync_state='PENDING_AI'` fragments. */
    fun processPendingAiBatchIfWifi(context: Context): Int {
        val app = context.applicationContext ?: context
        if (!isOnWifi(app)) return 0
        val db = NextDb.get(app)
        val pending = db.listPendingAiFragments(12)
        if (pending.isEmpty()) return 0
        val mainlines = db.listMatters(lane = "MAINLINE")
        if (mainlines.isEmpty()) return 0
        val sys = "把待归类碎片挂到最匹配的主线ID或标INBOX，只输出JSON数组：[{\"id\":\"碎片id\",\"matter_id\":\"主线id|INBOX\",\"summary\":\"1句摘要\"}]"
        val user = "主线：\n" + mainlines.joinToString("\n") { "${it.id}:${it.title}" } +
            "\n碎片：\n" + pending.joinToString("\n") { "${it.id}:${it.summary}" }
        val raw = callWithFailover(app, sys, user, maxTokens = 400) ?: return 0
        val arr = Stage2RubricNormalizer.extractFirstJson(raw)?.let { runCatching { AnchorJson.parse(it) as? List<*> }.getOrNull() } ?: return 0
        val validIds = mainlines.map { it.id }.toSet()
        var done = 0
        arr.forEach { elem ->
            val m = elem as? Map<*, *> ?: return@forEach
            val fid = m["id"]?.toString()?.trim().orEmpty()
            val mid = m["matter_id"]?.toString()?.trim().orEmpty()
            val sum = m["summary"]?.toString()?.trim()
            if (fid.isNotEmpty() && mid in validIds) {
                db.reassignFragment(fid, mid, sum)
                done++
            } else if (fid.isNotEmpty()) {
                db.markFragmentSyncState(fid, "SYNCED")
            }
        }
        MatterSchedulerEngine.recomputeAllDecay(app)
        return done
    }

    private fun normalizePcHubBase(raw: String): String {
        val t = raw.trim().trimEnd('/')
        if (t.isEmpty()) return ""
        return if (t.startsWith("http://", true) || t.startsWith("https://", true)) t else "http://$t"
    }

    private fun getPc(url: String, token: String): Triple<Boolean, Int, String> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3_000
                readTimeout = 3_000
                if (token.isNotBlank()) setRequestProperty("X-Yumao-Token", token)
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            Triple(code in 200..299, code, body)
        } catch (e: Throwable) {
            Triple(false, 0, e.javaClass.simpleName)
        } finally {
            conn?.disconnect()
        }
    }
}
