package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.*
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Base64
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.*
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.*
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
    const val TOTAL_BUDGET_MS = 45_000L
    private const val QUIZ_CACHE_FILE = "quiz_cache.json"
    private const val PC_BRIEF_FILE = "pc_vault_brief.txt"

    data class ApiCallOutcome(
        val ok: Boolean,
        val modelUsed: String = "",
        val content: String = "",
        val reasoningContent: String = "",
        val latencyMs: Long = 0L,
        val httpCode: Int = 0,
        val errorTrace: String = "",
    )

    data class ModelProbeItem(
        val model: String,
        val status: String, // ALIVE | HTTP_502 | EMPTY | AUTH | TIMEOUT | ERR
        val latencyMs: Long,
        val detail: String = "",
    ) {
        fun toMap(): Map<String, Any?> = linkedMapOf(
            "model" to model, "status" to status, "latencyMs" to latencyMs, "detail" to detail,
        )
    }

    private val BLOCKED_400_MARKERS = listOf("unapproved channel", "11-128", "channel_not_allowed", "unsupported channel")

    fun normalizeProxyBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return ""
        val withScheme = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else { "http://$trimmed" }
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
        budgetMs: Long = TOTAL_BUDGET_MS,
    ): String? {
        val policy = RuntimePolicyStore.load(app)
        val a2 = policy.agent2Api
        val a2Key = NextPrefs.agent2ApiKey(app)
        val startMs = System.currentTimeMillis()
        val connMs = a2.connectTimeoutSec * 1000
        val readMs = (a2.readTimeoutSec * 1000).coerceAtMost(budgetMs.toInt().coerceAtLeast(3_000))

        if (a2.baseUrl.isNotBlank()) {
            val endpoint = ApiProviderPresets.buildChatCompletionsEndpoint(normalizeProxyBaseUrl(a2.baseUrl))
            val ordered = (listOf(a2.activeModel) + a2.modelsChain).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            var channelBroken = false
            for (model in ordered) {
                if (System.currentTimeMillis() - startMs > budgetMs) break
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
            if (!channelBroken && NextPrefs.agent2ApiChannelStatus(app) != "ok") { NextPrefs.setAgent2ApiHealth(app, "offline", "反代链暂时不可达") }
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
                    "model" to model, "temperature" to 0.3, "max_tokens" to maxTokens,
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
        } finally { conn?.disconnect() }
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
        } finally { conn?.disconnect() }
    }

    /** Build single source-of-truth WorldStateSnapshot for scheduling, triage, Gemini relay & UI. */
    fun buildWorldStateSnapshot(context: Context, nowMs: Long = System.currentTimeMillis()): WorldStateSnapshot {
        val app = context.applicationContext ?: context
        val policy = RuntimePolicyStore.load(app)
        val dm = RuntimePolicyStore.currentDayMode(app, nowMs)
        val dayKey = NextDb.todayKey(nowMs)
        val db = NextDb.get(app)
        val top = db.listMatters(lane = "MAINLINE").maxByOrNull { it.decayScore }
        val vit = VitalityAndEnergyEngine.snapshot(app, nowMs)
        val fullDone = NextPrefs.completedFullBlocksToday(app, dayKey)
        val effSlots = if (NextPrefs.manualSlotTierDay(app) == dayKey) policy.dailyTargetSlots else vit.targetSlots
        val entUsedMin = runCatching { UsageStatsCollector.getTodayTotalEntertainmentSec(app) / 60 }.getOrDefault(0)
        val hdUsedMin = runCatching { UsageStatsCollector.getTodayHighDopamineSec(app, nowMs) / 60 }.getOrDefault(0)
        val winCapMin = MasterSchedulerEngine.windowCumulativeCapMin(dm, dm.minuteOfDay, fullDone >= effSlots, policy.threeTier.normalized())
        val bi = runCatching { app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
        val bPct = (((bi?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, 100) ?: 100) * 100) / (bi?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1)).coerceIn(0, 100)
        val bSt = bi?.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isChg = bSt == android.os.BatteryManager.BATTERY_STATUS_CHARGING || bSt == android.os.BatteryManager.BATTERY_STATUS_FULL
        val lastVer = NextPrefs.lastVerifyWallMs(app)
        val autoJobs = db.listTodayAutoCaptures(dayKey, 6).map { it.summary.removePrefix("[AUTO_CAPTURE]").trim() }
        return WorldStateSnapshot(
            nowMs = nowMs, dayKey = dayKey, dayMode = dm, batteryPct = bPct, isCharging = isChg,
            isOutdoor = NextPrefs.timeModality(app) == TimeModality.FRAGMENT,
            mentalEnergy = vit.mentalEnergy, bodyVitality = vit.bodyVitality, l0RecoveryActive = vit.l0Active,
            bankMin = NextPrefs.breakBankMin(app), todayEntUsedMin = entUsedMin, windowCapMin = winCapMin,
            windowCapRemainMin = (winCapMin - entUsedMin).coerceAtLeast(0), highDopamineUsedMin = hdUsedMin,
            greySwitchCount45m = AnchorA11yService.recentGreySwitchCount45m(nowMs),
            continuousScreenOnMin = NextPrefs.continuousScreenOnSec(app) / 60,
            minutesSinceLastVerify = if (lastVer > 0L) ((System.currentTimeMillis() - lastVer).coerceAtLeast(0L) / 60_000L).toInt() else 999,
            topMainlineId = top?.id.orEmpty(), topMainlineTitle = top?.title.orEmpty(),
            topMainlineNextStep = top?.nextStep.orEmpty(), topMainlineStage = top?.stage.orEmpty(),
            topMainlineFailStreak = top?.failStreak ?: 0, todayAutoCapturedJobs = autoJobs,
            pendingParkingLotCount = db.listPendingParkingLot(20).size, dailyGoalReached = fullDone >= effSlots,
            coreMemory = NextPrefs.coreMemoryBlock(app),
        )
    }

    /** Partitioned conversation: sends ONLY current session's recent 8 messages + WorldStateSnapshot + intent triage. */
    fun sendPartitionedPingPong(context: Context, sessionId: String, matterId: String?, userText: String): PingPongRow {
        val app = context.applicationContext ?: context
        val db = NextDb.get(app)
        val now = System.currentTimeMillis()
        val dayKey = NextDb.todayKey(now)
        val clean = userText.trim()
        val matter = matterId?.takeIf { it.isNotBlank() && it != "__GENERAL__" }?.let { db.getMatter(it) }
        val sid = sessionId.ifBlank { "s_${UUID.randomUUID().toString().take(8)}" }
        val sessionTitle = matter?.title ?: clean.take(18).ifBlank { "大肥鱼调度" }
        db.collapseOldSessionsExcept(sid)
        NextPrefs.setLastActiveSessionId(app, sid)

        if (clean.isNotBlank()) {
            db.appendPingPong(
                PingPongRow(
                    id = "pp_${UUID.randomUUID().toString().take(8)}",
                    dayKey = dayKey, sessionId = sid, sessionTitle = sessionTitle, matterId = matter?.id, role = "user", content = clean,
                    isCollapsed = false, createdMs = now,
                ),
            )
        }

        val snap = buildWorldStateSnapshot(app, TestClock.nowMs(app, now))
        val triage = MasterSchedulerEngine.triageIntent(clean, snap)
        if (triage.parked) {
            db.insertFragmentIgnoreDup(
                FragmentRow("pk_${UUID.randomUUID().toString().take(8)}", matter?.id, "parking_lot", summary = triage.parkedSummary, rawContent = clean, dueMs = MasterSchedulerEngine.computeEvening2130DueMs(now), createdMs = now),
            )
            val parkCard = AnchorJson.encode(listOf(linkedMapOf("label" to "已存 21:30 · 回正事", "action" to "RETURN_MAINLINE", "value" to "", "matter_id" to matter?.id.orEmpty())))
            val row = PingPongRow("pp_${UUID.randomUUID().toString().take(8)}", dayKey, sid, sessionTitle, matter?.id, "assistant", triage.reply, parkCard, false, createdMs = System.currentTimeMillis())
            db.appendPingPong(row)
            return row
        }

        val history = db.listSessionMessages(sid, limit = 8)
            .joinToString("\n") { "${if (it.role == "user") "我" else "参谋"}：${it.content.take(120)}" }
        val notes = ObsidianSafSyncService.findRelatedNotes(app, "${matter?.title.orEmpty()} $clean", 2)
            .joinToString("；") { "${it.title}:${it.summarySnippet.take(50)}" }
        val dueFsrs = db.listDueFsrsFragments(now, 1).firstOrNull()?.summary.orEmpty()
        val memTxt = snap.coreMemory.toPromptText()
        val dossierRaw = matter?.dossierJson.orEmpty().takeIf { it.length > 4 } ?: ""

        val ctx = buildString {
            appendLine("世界状态：${snap.toCompactPromptText()}")
            if (memTxt.isNotBlank()) appendLine(memTxt)
            if (matter != null) appendLine("当前事务：${matter.title} | 阶段：${matter.stage} | 书签：${matter.nextStep}")
            else appendLine("当前为大肥鱼总调度对话")
            if (dossierRaw.isNotBlank()) appendLine("预设简报：$dossierRaw")
            if (notes.isNotBlank()) appendLine("相关笔记：$notes")
            if (dueFsrs.isNotBlank()) appendLine("到期盲区：$dueFsrs")
            if (history.isNotBlank()) appendLine("本会话近期：\n$history")
            append("我说：${clean.ifBlank { "给一个此刻立刻能做的 10 分钟动作" }}")
        }

        val sys = """
            你是大肥鱼个人总调度参谋。
            只回 ≤3 句短话，直给 1 个具体动作，不说教。若我提到出行/骑车给 ENTER_OUTDOOR_PAUSE(value=分钟数)；若提到临时改排班给 REPLACE_PLAN_BLOCKS(value=JSON块)；若跑偏工具冲动给 PARK_IDEA_2130。
            尽量只输出 JSON：{"reply":"...","cards":[{"label":"按钮短名","action":"START_SLICE|ADD_STEP|REPLACE_PLAN_BLOCKS|ENTER_OUTDOOR_PAUSE|PARK_IDEA_2130|SET_SLOTS|OPEN_LIVE","value":"参数","duration_min":10,"matter_id":"${matter?.id.orEmpty()}"}]}
        """.trimIndent()

        val raw = callWithFailover(app, sys, ctx, maxTokens = 300)
        val parsed = raw?.let { r -> Stage2RubricNormalizer.extractFirstJson(r)?.let { runCatching { AnchorJson.parse(it) as? Map<*, *> }.getOrNull() } }
        val offlineCue = if (parsed == null && raw.isNullOrBlank()) MasterSchedulerEngine.detectMiddayScheduleCue(clean) else null
        val replyText = (parsed?.get("reply") as? String)?.trim()?.takeIf { it.isNotBlank() }
            ?: raw?.take(220)?.takeIf { it.isNotBlank() }
            ?: offlineCue?.reply
            ?: if (matter != null) "先按书签推进 10 分钟：${matter.nextStep.ifBlank { matter.title }}（网关离线，本地建议）"
            else "网关暂未连通。先回「此刻」开一个 3 分钟短段留书签，或在「守卫」测通 AI 网关。"
        val cardsJson = parsed?.get("cards")?.let { AnchorJson.encode(it) }
            ?: offlineCue?.let { c -> AnchorJson.encode(listOf(
                linkedMapOf("label" to c.cardLabel, "action" to c.cardAction, "value" to c.cardValue, "duration_min" to c.minutes, "matter_id" to matter?.id.orEmpty()),
                linkedMapOf("label" to "返回主线", "action" to "RETURN_MAINLINE", "value" to "", "matter_id" to matter?.id.orEmpty()),
            )) }
            ?: AnchorJson.encode(listOf(
                linkedMapOf("label" to "切细 3m", "action" to "START_SLICE", "duration_min" to 3, "matter_id" to matter?.id.orEmpty()),
                linkedMapOf("label" to "带简报进 Gemini", "action" to "OPEN_LIVE", "duration_min" to 15, "matter_id" to matter?.id.orEmpty()),
            ))

        val assistantRow = PingPongRow(
            id = "pp_${UUID.randomUUID().toString().take(8)}",
            dayKey = dayKey, sessionId = sid, sessionTitle = sessionTitle, matterId = matter?.id, role = "assistant", content = replyText,
            actionCardsJson = cardsJson, isCollapsed = false,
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
    ): ConvergentVerdict = evaluateBossFinalVerdict(context, slot, userText, "", "", hasFreshScreenshot)

    /** Stage 2 of Serious Boss Defense: sharp 1-question logic challenge (online or local fallback). */
    fun generateBossFollowUp(
        context: Context,
        slot: ActiveSlotRow,
        userReport: String,
        hasFreshScreenshot: Boolean,
    ): String {
        val app = context.applicationContext ?: context
        val db = NextDb.get(app)
        val due = db.listDueFsrsFragments(System.currentTimeMillis(), 1).firstOrNull()?.summary.orEmpty()
        val prompt = "本轮目标：${slot.title}\n已附新图：$hasFreshScreenshot\n到期盲区：$due\n用户汇报：$userReport"
        val raw = callWithFailover(app, Stage2RubricNormalizer.buildBossChallengePrompt(), prompt, maxTokens = 90, budgetMs = 8_000L)
        return raw?.lines()?.firstOrNull { it.isNotBlank() }?.trim()?.take(80)
            ?.takeIf { it.length >= 6 }
            ?: DualModeStrategistEngine.buildFallbackBossChallenge(slot.title, userReport, due)
    }

    /** Stage 3 of Serious Boss Defense: final verdict paying +15 (10..44m) or +45 (>=45m). */
    fun evaluateBossFinalVerdict(
        context: Context,
        slot: ActiveSlotRow,
        initialReport: String,
        bossQuestion: String,
        defenseAnswer: String,
        hasFreshScreenshot: Boolean,
    ): ConvergentVerdict {
        val app = context.applicationContext ?: context
        val isFull = slot.tierKind == "FULL_10M"
        val dayMode = RuntimePolicyStore.currentDayMode(app)
        val noReward = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchGovernor.isWindDownOrCurfew(dayMode, System.currentTimeMillis())

        val combined = if (defenseAnswer.isNotBlank()) "$initialReport\n【答辩回应】$defenseAnswer" else initialReport
        ConvergentVerdictEngine.parseTag(initialReport)?.let {
            return ConvergentVerdictEngine.reconcile(it, slot.retryCount, isFull, noReward, slot.durationMin)
        }

        val notes = ObsidianSafSyncService.findRelatedNotes(app, slot.title, 2).joinToString("；") { it.title }
        val userPrompt = buildString {
            appendLine("本轮目标：${slot.title}（${slot.durationMin}m）")
            if (notes.isNotBlank()) appendLine("关联笔记：$notes")
            appendLine("已附新鲜截图：$hasFreshScreenshot")
            appendLine("第 ${slot.retryCount + 1} 次提交")
            appendLine("用户交付汇报：$initialReport")
            if (bossQuestion.isNotBlank()) appendLine("Boss追问：$bossQuestion")
            if (defenseAnswer.isNotBlank()) appendLine("用户答辩作答：$defenseAnswer")
        }
        val raw = callWithFailover(app, Stage2RubricNormalizer.buildColdJudgeSystemPrompt(), userPrompt, maxTokens = 160, budgetMs = 10_000L)
        val parsed = raw?.let { ConvergentVerdictEngine.parseTag(it) }
            ?: ConvergentVerdictEngine.fallbackEvaluate(combined, hasFreshScreenshot, slot.retryCount, slot.title, slot.durationMin)
        return ConvergentVerdictEngine.reconcile(parsed, slot.retryCount, isFull, noReward, slot.durationMin)
            .copy(bossQuestion = bossQuestion)
    }

    /** Mode 2: judges whether a slippery grey-zone app (B站/知乎/小红书/贴吧) title is aligned with the active mainline. */
    fun judgeGreyAppRelevance(
        context: Context,
        pkgLabel: String,
        windowTitleSnapshot: String,
        activeMainlineTitle: String,
    ): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        val sys = "判断当前浏览标题是否服务于用户主线。只输出 JSON：{\"relevant\":true/false,\"reason\":\"≤18字\"}"
        val user = "主线：${activeMainlineTitle.ifBlank { "找工作" }}\n应用：$pkgLabel\n标题快照：${windowTitleSnapshot.take(180)}"
        val raw = callWithFailover(app, sys, user, maxTokens = 80, budgetMs = 5_000L)
            ?: return false to "离线默认进入 5 分续 5m 门禁"
        val map = Stage2RubricNormalizer.extractFirstJson(raw)?.let {
            runCatching { AnchorJson.parse(it) as? Map<*, *> }.getOrNull()
        } ?: return false to "标题未判真，请确认是否继续"
        val ok = map["relevant"] == true
        val reason = map["reason"]?.toString()?.trim().orEmpty().ifBlank { if (ok) "与主线相关" else "疑似娱乐刷流" }
        return ok to reason
    }

    /** Mode 2: Daily elastic 3-block scheduling session powered by WorldStateSnapshot. */
    fun runDailyPlanRound(context: Context, userInput: String): Map<String, Any?> {
        val app = context.applicationContext ?: context
        val snap = buildWorldStateSnapshot(app)
        val defaultBlocks = MasterSchedulerEngine.buildDefaultElasticBlocks(snap)
        val lm = ObsidianSafSyncService.buildCurrentLivingMemory(app)
        val sys = """
            你是大肥鱼总调度参谋。按当前世界状态出 3 块弹性任务方块（不排死板 24h 时间表）。
            只输出 JSON：{"reply":"≤50字排兵说明","blocks":[{"title":"短名","next_step":"第1步物理动作","duration_min":15,"posture":"LIVE_DESK|SILENT_SINGLE_APP|OUTDOOR_VOICE","need_gemini":false}]}
        """.trimIndent()
        val user = "世界状态：${snap.toCompactPromptText()}\n活记忆：\n$lm\n用户：${userInput.trim().ifBlank { "按当前状态排今天的 3 块弹性方块" }}"
        val raw = callWithFailover(app, sys, user, maxTokens = 320, budgetMs = 8_000L)
        val map = raw?.let { Stage2RubricNormalizer.extractFirstJson(it) }?.let {
            runCatching { AnchorJson.parse(it) as? Map<*, *> }.getOrNull()
        }
        val reply = map?.get("reply")?.toString()?.trim()?.takeIf { it.isNotBlank() }
            ?: "已按脑力 ${snap.mentalEnergy} 与今日实况排好 3 块弹性方块，点单块即可落盘或交棒 Gemini。"
        val parsedBlocks = MasterSchedulerEngine.parseBlocks(map?.get("blocks") ?: map?.get("slices"))
        val blocks = (if (parsedBlocks.isNotEmpty()) parsedBlocks else defaultBlocks).map { it.toMap() }
        return linkedMapOf("reply" to reply, "draft" to reply, "blocks" to blocks, "slices" to blocks)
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
            "optionA" to "死线压力叠高，导致启动阻力翻倍", "optionB" to "只是心情问题，放一放反而会自己好", "answer" to "A",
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

    /** N09: 5-modality full-ammo Gemini Live brief builder (unified with GeminiTriggerPacketEngine). */
    fun buildFiveModalityLiveBrief(context: Context, modalityCode: String, slot: ActiveSlotRow? = null): String {
        val db = NextDb.get(context)
        val curSlot = slot ?: db.getActiveSlot()
        val matter = curSlot.matterId?.let { db.getMatter(it) } ?: db.listMatters(lane = "MAINLINE").firstOrNull()
        val notes = ObsidianSafSyncService.findRelatedNotes(context, matter?.title ?: curSlot.title, 2)
            .joinToString("；") { "${it.title}（${it.summarySnippet.take(40)}）" }
        val flaw = db.listDueFsrsFragments(System.currentTimeMillis(), 1).firstOrNull()?.summary.orEmpty()
        val usage = UsageStatsCollector.collectToday(context)
        val snap = buildWorldStateSnapshot(context)
        val relayHeader = buildString {
            if (snap.todayAutoCapturedJobs.isNotEmpty()) append("今日战果：${snap.todayAutoCapturedJobs.take(2).joinToString("；")} | ")
            append("停点：${snap.topMainlineNextStep.ifBlank { snap.topMainlineTitle }} | 脑力${snap.mentalEnergy}")
        }.take(180)
        return GeminiTriggerPacketEngine.buildPacket(
            GeminiTriggerScenario.fromCode(modalityCode),
            GeminiTriggerContext(
                dayKey = NextDb.todayKey(),
                mainlineTitle = matter?.title ?: "找工作",
                nextStepBookmark = matter?.nextStep.orEmpty(),
                durationMin = curSlot.durationMin, dueFsrsHint = flaw,
                livingMemorySnippet = ObsidianSafSyncService.buildCurrentLivingMemory(context),
                noteSnippet = notes, todayStudyMin = usage.studyMin, todayEntMin = usage.entertainmentMin,
                breakBankMin = NextPrefs.breakBankMin(context),
                extraDraft = relayHeader,
            ),
        )
    }

    fun launchLiveWithModality(context: Context, modalityCode: String, customExtraBrief: String = "", armHandoff: Boolean = false): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        val baseBrief = buildFiveModalityLiveBrief(app, modalityCode)
        val brief = if (customExtraBrief.isNotBlank()) "$customExtraBrief\n\n$baseBrief" else baseBrief
        val marker = brief.trimStart().take(12).ifBlank { "伴生简报" }
        NextPrefs.setPendingGeminiBrief(app, brief)
        runCatching {
            val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("伴生 Live 简报", brief))
        }
        val (ok, msg) = AnchorA11yService.triggerGuidedVisionShortcut(app)
        if (armHandoff || msg.contains("打开 Gemini") || !ok) { AnchorA11yService.armLiveHandoff(marker) }
        return ok to msg
    }

    /** BUG-06 + BUG-07: Export a mainline + all unresolved fragments directly into Gemini and arm TrailLiveSwitch. */
    fun launchMainlineIntoGemini(context: Context, matter: MatterRow, fragments: List<FragmentRow>): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        val marker = "【主线:${matter.title.take(8)}】"
        val fragLines = fragments.filter { !it.isResolved }.take(8).joinToString("\n") { "- ${it.summary}" }
        val brief = buildString {
            appendLine(marker)
            appendLine("当前阶段：${matter.stage.ifBlank { "推进中" }}")
            appendLine("停手书签：${matter.nextStep.ifBlank { "待锁定首步" }}")
            if (fragLines.isNotBlank()) {
                appendLine("挂载线索：")
                appendLine(fragLines)
            }
            appendLine("请直接按 2-3 句短乒乓帮我挑出唯一卡点与下一步 10m 物理动作。")
        }.trim()
        NextPrefs.setPendingGeminiBrief(app, brief)
        runCatching {
            val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("伴生主线简报", brief))
        }
        val (ok, msg) = AnchorA11yService.triggerGuidedVisionShortcut(app)
        AnchorA11yService.armLiveHandoff(marker)
        return ok to "$msg（已装填 ${fragments.count { !it.isResolved }} 条线索并武装 Live 交棒）"
    }

    // ── Quiz Bank Cache & Sync (N01 + 687 offline bank items restored from v26) ─
    fun loadQuizDeck(context: Context, trackFilter: String = OfflineQuizAssetsLoader.TRACK_ALL): List<QuizItem> {
        val app = context.applicationContext ?: context
        val norm = trackFilter.trim().uppercase().ifBlank { OfflineQuizAssetsLoader.TRACK_ALL }
        val cached = File(app.filesDir, QUIZ_CACHE_FILE).takeIf { it.exists() }?.let {
            runCatching { QuizSprintEngine.parseQuizPackJson(it.readText(Charsets.UTF_8)) }.getOrDefault(emptyList())
        }.orEmpty()
        val offline = OfflineQuizAssetsLoader.loadFromAssets(app, norm)
        val pool = when (norm) {
            OfflineQuizAssetsLoader.TRACK_ALL -> (cached + offline).distinctBy { it.id }
            else -> offline
        }
        return if (pool.size >= 6) pool.shuffled().take(6)
        else (pool + QuizSprintEngine.BUILTIN_FALLBACK_ITEMS).distinctBy { it.id }.take(6)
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
                    "studyMin" to usage.studyMin, "entertainmentMin" to usage.entertainmentMin,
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
            true to "已对账 PC 单钱包（当前 ${NextPrefs.breakBankMin(app)}m / ${NextPrefs.BANK_MAX_MIN}m）"
        } catch (e: Throwable) {
            false to "PC 离线：${e.javaClass.simpleName}"
        } finally { conn?.disconnect() }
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
            } else if (fid.isNotEmpty()) { db.markFragmentSyncState(fid, "SYNCED") }
        }
        MatterSchedulerEngine.recomputeAllDecay(app)
        return done
    }

    fun pushLivingMemoryToPc(context: Context, livingMemoryMd: String): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        val base = RuntimePolicyStore.load(app).agent2Api.pcHubBaseUrl.let(::normalizePcHubBase)
        if (base.isBlank()) return false to "未填 PC 中枢地址"
        return postPcJson(
            "$base/api/obsidian/living_memory",
            NextPrefs.pcHubToken(app),
            AnchorJson.encode(linkedMapOf("day" to NextDb.todayKey(), "markdown" to livingMemoryMd)),
            3_000,
            4_000,
        )
    }

    fun pushDiaryToPcHub(
        context: Context,
        dayKey: String,
        mdFileName: String,
        markdown: String,
        imgFileName: String,
        jpegBytes: ByteArray,
        livingMemoryMd: String,
    ): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        val base = RuntimePolicyStore.load(app).agent2Api.pcHubBaseUrl.let(::normalizePcHubBase)
        if (base.isBlank()) return false to "未填 PC 地址，暂存本地"
        val payload = AnchorJson.encode(
            linkedMapOf(
                "day" to dayKey, "mdFileName" to mdFileName, "markdown" to markdown, "imgFileName" to imgFileName,
                "imgBase64" to Base64.encodeToString(jpegBytes, Base64.NO_WRAP),
                "livingMemory" to livingMemoryMd,
            ),
        )
        return postPcJson("$base/api/obsidian/diary", NextPrefs.pcHubToken(app), payload, 3_000, 6_000)
    }

    fun retryPendingDiarySyncIfWifi(context: Context): Int {
        val app = context.applicationContext ?: context
        if (!isOnWifi(app)) return 0
        val db = NextDb.get(app)
        val pending = db.listPendingDiaryEntries(6)
        if (pending.isEmpty()) return 0
        var synced = 0
        pending.forEach { row ->
            val dayKey = row.externalUid?.removePrefix("diary_").orEmpty().ifBlank { NextDb.todayKey(row.createdMs) }
            val meta = runCatching { AnchorJson.parse(row.rawContent) as? Map<*, *> }.getOrNull()
            val photoName = meta?.get("photoFileName")?.toString().orEmpty()
            val text = meta?.get("text")?.toString().orEmpty().ifBlank { row.summary }
            val bytes = if (photoName.isNotBlank()) ScreenshotHandoffHelper.readPrivateDiaryPhotoBytes(app, photoName) else null
            if (bytes != null) {
                val (state, relPath, _) = ObsidianSafSyncService.syncDiaryEntryDualPath(app, dayKey, "补传", text, bytes, photoName)
                if (state == "SYNCED") {
                    db.markFragmentSyncState(row.id, "SYNCED")
                    synced++
                }
            }
        }
        return synced
    }

    /**
     * Normalize Two-Surface `[system, ...history, system(tail), user]` into proxy-friendly
     * `[system(leading), ...history, user(tail + message)]` (faster & avoids mid-history system drops).
     */
    fun collapseTrailingSystemIntoUser(messages: List<Map<String, String>>): List<Map<String, String>> {
        if (messages.size < 2) return messages
        val last = messages.last()
        val prev = messages[messages.size - 2]
        if (last["role"] == "user" && prev["role"] == "system" && messages.size >= 3) {
            val out = messages.dropLast(2).toMutableList()
            val mergedUser = "[运行态上下文]\n${prev["content"].orEmpty()}\n\n[用户原话]\n${last["content"].orEmpty()}"
            out.add(linkedMapOf("role" to "user", "content" to mergedUser))
            return out
        }
        return messages
    }

    /**
     * v28.4 Dual-System multi-turn message call with lowercase model normalization,
     * single-system collapse, generous role timeouts, and full `errorTrace` exposure.
     */
    fun postMessagesWithOutcome(
        context: Context,
        messages: List<Map<String, String>>,
        useSystem2: Boolean = false,
        role: String = if (useSystem2) "deep" else "fast",
        maxTokens: Int = if (useSystem2) 1200 else 950,
        budgetMs: Long = TOTAL_BUDGET_MS,
    ): ApiCallOutcome {
        val app = context.applicationContext ?: context
        val policy = RuntimePolicyStore.load(app)
        val a2 = policy.agent2Api.normalized()
        val a2Key = NextPrefs.agent2ApiKey(app)
        val startMs = System.currentTimeMillis()
        val connMs = (a2.connectTimeoutSec * 1000).coerceIn(4_000, 12_000)
        val roleReadMs = when (role.lowercase()) {
            "deep" -> maxOf(a2.readTimeoutSec * 1000, 32_000)
            "doc" -> maxOf(a2.readTimeoutSec * 1000, 22_000)
            else -> maxOf(a2.readTimeoutSec * 1000, 22_000)
        }.coerceAtMost(budgetMs.toInt().coerceAtLeast(10_000))
        val safeMsgs = collapseTrailingSystemIntoUser(messages)
        val errs = mutableListOf<String>()

        if (a2.baseUrl.isNotBlank()) {
            val endpoint = ApiProviderPresets.buildChatCompletionsEndpoint(normalizeProxyBaseUrl(a2.baseUrl))
            val preferred = when (role.lowercase()) {
                "deep" -> listOf(a2.system2Model, a2.activeModel)
                "doc" -> listOf(a2.docModel, a2.activeModel)
                else -> listOf(a2.activeModel, a2.system2Model)
            }
            val ordered = (preferred + a2.modelsChain).map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
            for (model in ordered) {
                if (System.currentTimeMillis() - startMs > budgetMs) {
                    errs.add("$model:budget_exceeded")
                    break
                }
                val t0 = System.currentTimeMillis()
                val res = postMessagesDetailed(endpoint, a2Key, model, safeMsgs, maxTokens, connMs, roleReadMs)
                val dt = (System.currentTimeMillis() - t0).coerceAtLeast(0L)
                if (res.ok && res.content.isNotBlank()) {
                    NextPrefs.setAgent2ApiHealth(app, "ok", "正常 · $model (${dt}ms)")
                    return res.copy(modelUsed = model, latencyMs = dt, errorTrace = errs.joinToString("; "))
                }
                val tag = if (res.httpCode > 0) "HTTP_${res.httpCode}" else res.content.ifBlank { "empty" }
                errs.add("$model:$tag(${dt}ms)")
                if (isWorkBuddyChannelBlocked(res.httpCode, res.content)) {
                    NextPrefs.setAgent2ApiHealth(app, "blocked_400", "渠道拦截(${res.httpCode})已熔断")
                    break
                }
                if (res.httpCode == 401 || res.httpCode == 403) {
                    NextPrefs.setAgent2ApiHealth(app, "auth_err", "鉴权失败(HTTP ${res.httpCode})")
                    break
                }
            }
        } else {
            errs.add("baseUrl为空")
        }
        val bk = policy.backupApi
        val bkKey = NextPrefs.backupApiKey(app)
        if (bk.enabled && bk.baseUrl.isNotBlank() && bkKey.isNotBlank()) {
            val ep = ApiProviderPresets.buildChatCompletionsEndpoint(normalizeProxyBaseUrl(bk.baseUrl))
            val t0 = System.currentTimeMillis()
            val res = postMessagesDetailed(ep, bkKey, bk.model.trim().lowercase(), safeMsgs, maxTokens, 6_000, 20_000)
            val dt = (System.currentTimeMillis() - t0).coerceAtLeast(0L)
            if (res.ok && res.content.isNotBlank()) return res.copy(modelUsed = bk.model.lowercase(), latencyMs = dt, errorTrace = errs.joinToString("; "))
            errs.add("backup:${bk.model}:HTTP_${res.httpCode}(${dt}ms)")
        }
        val trace = errs.joinToString(" | ").ifBlank { "未知网关错误" }
        NextPrefs.setAgent2ApiHealth(app, "offline", "调用失败：$trace".take(96))
        return ApiCallOutcome(ok = false, latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(0L), errorTrace = trace)
    }

    fun postMessagesWithFailover(
        context: Context,
        messages: List<Map<String, String>>,
        useSystem2: Boolean = false,
        maxTokens: Int = if (useSystem2) 1200 else 950,
        budgetMs: Long = TOTAL_BUDGET_MS,
    ): String? {
        val out = postMessagesWithOutcome(context, messages, useSystem2, if (useSystem2) "deep" else "fast", maxTokens, budgetMs)
        return if (out.ok && out.content.isNotBlank()) out.content else null
    }

    /** Concurrent live health probe for ALL candidate models from /v1/models (up to 20, lowercase normalized). */
    fun probeModelsHealth(context: Context, models: List<String>): List<ModelProbeItem> {
        val app = context.applicationContext ?: context
        val cfg = RuntimePolicyStore.load(app).agent2Api
        if (cfg.baseUrl.isBlank()) return emptyList()
        val key = NextPrefs.agent2ApiKey(app)
        val endpoint = ApiProviderPresets.buildChatCompletionsEndpoint(normalizeProxyBaseUrl(cfg.baseUrl))
        val targets = models.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct().take(20)
        val pingMsgs = listOf(linkedMapOf("role" to "user", "content" to "只回OK"))
        val pool = java.util.concurrent.Executors.newFixedThreadPool(4)
        return try {
            val futures = targets.map { model ->
                pool.submit<ModelProbeItem> {
                    val t0 = System.currentTimeMillis()
                    val r = postMessagesDetailed(endpoint, key, model, pingMsgs, maxTokens = 16, connectTimeoutMs = 4_000, readTimeoutMs = 8_000)
                    val dt = (System.currentTimeMillis() - t0).coerceAtLeast(0L)
                    when {
                        r.ok && r.content.isNotBlank() -> ModelProbeItem(model, "ALIVE", dt, "可用")
                        r.httpCode == 401 || r.httpCode == 403 -> ModelProbeItem(model, "AUTH", dt, "鉴权失败 ${r.httpCode}")
                        r.httpCode in 500..599 -> ModelProbeItem(model, "HTTP_${r.httpCode}", dt, "网关 ${r.httpCode}")
                        r.httpCode in 200..299 && r.content.isBlank() -> ModelProbeItem(model, "EMPTY", dt, "返回为空")
                        r.httpCode == 0 -> ModelProbeItem(model, "TIMEOUT", dt, r.content.ifBlank { "超时/断连" })
                        else -> ModelProbeItem(model, "ERR", dt, "HTTP ${r.httpCode}")
                    }
                }
            }
            futures.map { f -> runCatching { f.get(14, java.util.concurrent.TimeUnit.SECONDS) }.getOrElse { ModelProbeItem("unknown", "TIMEOUT", 14_000L, "超时") } }
        } finally {
            pool.shutdownNow()
        }
    }

    /** Sleep-time low-frequency active observation query for external black-box facts. */
    fun runActiveObservationQuery(context: Context, query: String): String? {
        val app = context.applicationContext ?: context
        if (!isOnWifi(app)) return null
        val msgs = listOf(
            linkedMapOf("role" to "system", "content" to "你是冷静的信息核查员，只输出已确认事实要点和待核实项，不写客套话。"),
            linkedMapOf("role" to "user", "content" to "针对这个未闭环问题，列出最关键的 2 条外部核验口径：$query"),
        )
        return postMessagesWithFailover(app, msgs, useSystem2 = true, maxTokens = 480, budgetMs = 15_000L)
    }

    /** v28.3 Dedicated doc-role model call (sleep consolidation insights & long Gemini return digest). */
    fun summarizeWithDocModel(
        context: Context,
        title: String,
        rawText: String,
        maxTokens: Int = 480,
    ): String? {
        val app = context.applicationContext ?: context
        val body = rawText.trim().take(2800)
        if (body.length < 24) return null
        val msgs = listOf(
            linkedMapOf("role" to "system", "content" to "你是精炼的文档与记忆摘要器。只输出 2-4 行核心结论、可执行下一步和待核验事实，禁客套话与标题堆砌。"),
            linkedMapOf("role" to "user", "content" to "主题：$title\n素材：\n$body"),
        )
        val out = postMessagesWithOutcome(app, msgs, useSystem2 = false, role = "doc", maxTokens = maxTokens, budgetMs = 15_000L)
        return if (out.ok && out.content.isNotBlank()) out.content.trim() else null
    }

    private fun postMessagesDetailed(
        endpoint: String,
        apiKey: String,
        model: String,
        messages: List<Map<String, String>>,
        maxTokens: Int,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
    ): ApiCallOutcome {
        var conn: HttpURLConnection? = null
        return try {
            val payload = AnchorJson.encode(
                linkedMapOf(
                    "model" to model, "temperature" to 0.35, "max_tokens" to maxTokens,
                    "messages" to messages,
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
            if (code !in 200..299) return ApiCallOutcome(false, model, body.take(240), "", 0L, code)
            val parsed = AnchorJson.parse(body) as? Map<*, *> ?: return ApiCallOutcome(false, model, "", "", 0L, code)
            val choices = parsed["choices"] as? List<*> ?: return ApiCallOutcome(false, model, "", "", 0L, code)
            val msg = (choices.firstOrNull() as? Map<*, *>)?.get("message") as? Map<*, *> ?: return ApiCallOutcome(false, model, "", "", 0L, code)
            val content = msg["content"]?.toString()?.trim().orEmpty()
            val reasoning = msg["reasoning_content"]?.toString()?.trim().orEmpty()
            ApiCallOutcome(content.isNotBlank(), model, content, reasoning, 0L, code)
        } catch (e: Throwable) {
            ApiCallOutcome(false, model, e.javaClass.simpleName, "", 0L, 0)
        } finally { conn?.disconnect() }
    }

    private fun postPcJson(url: String, token: String, payload: String, connMs: Int, readMs: Int): Pair<Boolean, String> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = connMs
                readTimeout = readMs
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                if (token.isNotBlank()) setRequestProperty("X-Yumao-Token", token)
                outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            if (code in 200..299) true to "PC 已接收"
            else false to "PC HTTP $code"
        } catch (e: Throwable) {
            false to "PC 离线(${e.javaClass.simpleName})"
        } finally { conn?.disconnect() }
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
        } finally { conn?.disconnect() }
    }
}
