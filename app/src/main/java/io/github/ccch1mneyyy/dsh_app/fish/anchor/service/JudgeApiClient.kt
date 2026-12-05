package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.os.Handler
import android.os.Looper
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ApiProviderPresets
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BrainDecision
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DepartmentId
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.JudgeChallengeResult
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.JudgePermitResult
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.JudgePromptBuilder
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.JudgeVerdictResult
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Pure JDK `HttpURLConnection` client for stateless OpenAI-Compatible Judge API (`/chat/completions`):
 * - Zero external heavy HTTP libraries.
 * - Supports optional compressed JPEG Base64 image input when `judgeSupportsVision = true`.
 * - Hard 18s timeouts; offline failures never crash UI and always degrade gracefully.
 */
object JudgeApiClient {
    private val main = Handler(Looper.getMainLooper())
    private val netExec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "AnchorJudgeApi").apply { isDaemon = true }
    }

    fun buildChatEndpoint(baseUrl: String): String {
        val clean = baseUrl.trim().trimEnd('/')
        if (clean.isEmpty()) return "https://api.deepseek.com/v1/chat/completions"
        return if (clean.endsWith("/chat/completions")) clean else "$clean/chat/completions"
    }

    fun testConnection(config: AnchorConfig, onResult: (ok: Boolean, message: String) -> Unit) {
        if (config.judgeApiKey.isBlank()) {
            onResult(false, "请先填写 API Key")
            return
        }
        val messages = listOf(
            linkedMapOf("role" to "system", "content" to "You are a healthcheck probe. Reply with exact JSON: {\"ok\":true}"),
            linkedMapOf("role" to "user", "content" to "ping"),
        )
        callChatAsync(config, messages) { ok, text, err ->
            if (!ok) {
                onResult(false, err)
            } else {
                onResult(true, "连通成功（模型 ${config.judgeApiModel} 响应 ${text.take(60)}）")
            }
        }
    }

    fun requestChallenge(
        config: AnchorConfig,
        blockTitle: String,
        deliverable: String,
        code: String,
        evidenceText: String,
        photoBase64: String?,
        photoFreshAgeSec: Int,
        isPivot: Boolean,
        onResult: (ok: Boolean, result: JudgeChallengeResult?, errorMsg: String) -> Unit,
    ) {
        val userPrompt = JudgePromptBuilder.buildChallengeUserPrompt(
            blockTitle = blockTitle,
            deliverable = deliverable,
            code = code,
            evidenceText = evidenceText,
            hasFreshPhoto = !photoBase64.isNullOrBlank(),
            photoFreshAgeSec = photoFreshAgeSec,
            isPivot = isPivot,
        )
        val userContent: Any = if (!photoBase64.isNullOrBlank() && config.judgeSupportsVision) {
            listOf(
                linkedMapOf("type" to "text", "text" to userPrompt),
                linkedMapOf(
                    "type" to "image_url",
                    "image_url" to linkedMapOf("url" to "data:image/jpeg;base64,$photoBase64"),
                ),
            )
        } else {
            userPrompt
        }
        val messages = listOf(
            linkedMapOf("role" to "system", "content" to JudgePromptBuilder.CHALLENGE_SYSTEM_PROMPT),
            linkedMapOf("role" to "user", "content" to userContent),
        )
        callChatAsync(config, messages) { ok, text, err ->
            if (!ok) {
                onResult(false, null, err)
            } else {
                onResult(true, JudgePromptBuilder.parseChallengeResponse(text), "")
            }
        }
    }

    fun evaluateChallenge(
        config: AnchorConfig,
        blockTitle: String,
        deliverable: String,
        evidenceText: String,
        challengeQuestion: String,
        userAnswer: String,
        isPivot: Boolean,
        todayGrantedMin: Int,
        onResult: (ok: Boolean, result: JudgeVerdictResult?, errorMsg: String) -> Unit,
    ) {
        val userPrompt = JudgePromptBuilder.buildVerdictUserPrompt(
            blockTitle = blockTitle,
            deliverable = deliverable,
            evidenceText = evidenceText,
            challengeQuestion = challengeQuestion,
            userAnswer = userAnswer,
            isPivot = isPivot,
        )
        val messages = listOf(
            linkedMapOf("role" to "system", "content" to JudgePromptBuilder.VERDICT_SYSTEM_PROMPT),
            linkedMapOf("role" to "user", "content" to userPrompt),
        )
        callChatAsync(config, messages) { ok, text, err ->
            if (!ok) {
                onResult(false, null, err)
            } else {
                onResult(true, JudgePromptBuilder.parseVerdictResponse(text, isPivot, todayGrantedMin, config), "")
            }
        }
    }

    fun requestPermitApproval(
        config: AnchorConfig,
        appLabel: String,
        pkg: String,
        requestedMin: Int,
        purpose: String,
        currentBlockTitle: String,
        todayPkgUsedMin: Int = 0,
        todayGrayAndEntMin: Int = 0,
        onResult: (ok: Boolean, result: JudgePermitResult?, errorMsg: String) -> Unit,
    ) {
        val userPrompt = JudgePromptBuilder.buildPermitUserPrompt(
            appLabel = appLabel,
            pkg = pkg,
            requestedMin = requestedMin,
            purpose = purpose,
            currentBlockTitle = currentBlockTitle,
            todayPkgUsedMin = todayPkgUsedMin,
            todayGrayAndEntMin = todayGrayAndEntMin,
        )
        val messages = listOf(
            linkedMapOf("role" to "system", "content" to JudgePromptBuilder.PERMIT_SYSTEM_PROMPT),
            linkedMapOf("role" to "user", "content" to userPrompt),
        )
        callChatAsync(config, messages) { ok, text, err ->
            if (!ok) {
                onResult(false, null, err)
            } else {
                onResult(true, JudgePromptBuilder.parsePermitResponse(text, config.permitMaxMin), "")
            }
        }
    }

    fun requestDeptChallenge(
        config: AnchorConfig,
        dept: DepartmentId,
        geminiSummary: String,
        photoBase64: String?,
        onResult: (ok: Boolean, result: JudgeChallengeResult?, errorMsg: String) -> Unit,
    ) {
        val userPrompt = JudgePromptBuilder.buildDeptChallengeUserPrompt(
            dept = dept,
            geminiSummary = geminiSummary,
            hasFreshPhoto = !photoBase64.isNullOrBlank(),
        )
        val userContent: Any = if (!photoBase64.isNullOrBlank() && config.judgeSupportsVision) {
            listOf(
                linkedMapOf("type" to "text", "text" to userPrompt),
                linkedMapOf("type" to "image_url", "image_url" to linkedMapOf("url" to "data:image/jpeg;base64,$photoBase64")),
            )
        } else {
            userPrompt
        }
        val messages = listOf(
            linkedMapOf("role" to "system", "content" to JudgePromptBuilder.DEPT_CHALLENGE_SYSTEM_PROMPT),
            linkedMapOf("role" to "user", "content" to userContent),
        )
        callChatAsync(config, messages) { ok, text, err ->
            if (!ok) onResult(false, null, err)
            else onResult(true, JudgePromptBuilder.parseChallengeResponse(text), "")
        }
    }

    fun evaluateDeptChallenge(
        config: AnchorConfig,
        dept: DepartmentId,
        geminiSummary: String,
        challengeQuestion: String,
        userAnswer: String,
        onResult: (ok: Boolean, result: JudgeVerdictResult?, errorMsg: String) -> Unit,
    ) {
        val userPrompt = JudgePromptBuilder.buildDeptVerdictUserPrompt(
            dept = dept,
            geminiSummary = geminiSummary,
            challengeQuestion = challengeQuestion,
            userAnswer = userAnswer,
        )
        val messages = listOf(
            linkedMapOf("role" to "system", "content" to JudgePromptBuilder.DEPT_VERDICT_SYSTEM_PROMPT),
            linkedMapOf("role" to "user", "content" to userPrompt),
        )
        callChatAsync(config, messages) { ok, text, err ->
            if (!ok) onResult(false, null, err)
            else onResult(true, JudgePromptBuilder.parseVerdictResponse(text, isPivotFlag = false, todayGrantedMin = 0, config = config), "")
        }
    }

    fun callGovernanceBrain(
        config: AnchorConfig,
        systemPrompt: String,
        userPrompt: String,
        photoBase64: String? = null,
        onResult: (ok: Boolean, decision: BrainDecision?, rawText: String, errorMsg: String) -> Unit,
    ) {
        val userContent: Any = if (!photoBase64.isNullOrBlank() && config.judgeSupportsVision) {
            listOf(
                linkedMapOf("type" to "text", "text" to userPrompt),
                linkedMapOf("type" to "image_url", "image_url" to linkedMapOf("url" to "data:image/jpeg;base64,$photoBase64")),
            )
        } else {
            userPrompt
        }
        val messages = listOf(
            linkedMapOf("role" to "system", "content" to systemPrompt),
            linkedMapOf("role" to "user", "content" to userContent),
        )
        callChatCustomAsync(
            baseUrl = config.judgeApiBaseUrl,
            apiKey = config.judgeApiKey,
            model = config.judgeApiModel,
            messages = messages,
        ) { ok, text, err ->
            if (!ok) {
                onResult(false, null, "", err)
            } else {
                val parsed = GovernanceProtocol.parseBrainDecision(text, config)
                if (parsed == null) {
                    onResult(false, null, text, "中枢返回格式未命中 JSON")
                } else {
                    onResult(true, parsed, text, "")
                }
            }
        }
    }

    /**
     * C-Route API Escalation Reasoner: uses dedicated `escalationApi*` when configured,
     * falling back cleanly to `judgeApi*`.
     */
    fun callEscalationReasoner(
        config: AnchorConfig,
        contextBrief: String,
        question: String,
        onResult: (ok: Boolean, analysisSummary: String, extractedTasks: List<String>, errorMsg: String) -> Unit,
    ) {
        val baseUrl = config.escalationApiBaseUrl.ifBlank { config.judgeApiBaseUrl }
        val apiKey = config.escalationApiKey.ifBlank { config.judgeApiKey }
        val model = config.escalationApiModel.ifBlank { config.judgeApiModel }
        val sys = """
你是用户的外置强推理参谋（代表 Gemini 深度脑），兼任「人 × AI 交互防火墙」。用户意志力偏低且不愿看长报告，必须严格执行 4 道交互夹具：
1. 前端边界：先用 1 句话把问题钉死在具体条件内；
2. 过程抗退化：不给喂饭长文，核心判断 ≤120字，并指出 1 个用户先盲猜的验证角度；
3. 后端排雷：直接点破最容易被 AI 顺从话术掩盖的 1 个隐藏前提/雷区；
4. 全局蒸馏：只输出可执行 15 分钟物理微动作 + 1 条 IF-THEN 规避规则。
严格输出 JSON：
{"summary":"局势定性+关键排雷盲点+反问（120字内）","tasks":["15分钟物理微动作1","微动作2","IF 触发条件 -> THEN 动作规则"]}
        """.trim()
        val userMsg = "【当前系统快照】\n$contextBrief\n\n【待拆解复杂难题】\n$question"
        callChatCustomAsync(
            baseUrl = baseUrl,
            apiKey = apiKey,
            model = model,
            messages = listOf(
                linkedMapOf("role" to "system", "content" to sys),
                linkedMapOf("role" to "user", "content" to userMsg),
            ),
        ) { ok, text, err ->
            if (!ok) {
                onResult(false, "", emptyList(), err)
                return@callChatCustomAsync
            }
            val clean = GovernanceProtocol.extractJsonObject(text)
            val m = runCatching { AnchorJson.parse(clean) as? Map<*, *> }.getOrNull()
            if (m == null) {
                onResult(true, text.take(220), listOf(question.take(40)), "")
            } else {
                val summary = (m["summary"] as? String)?.trim().orEmpty().ifBlank { text.take(200) }
                val tasks = (m["tasks"] as? List<*>)
                    ?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                    ?.take(5)
                    ?: emptyList()
                onResult(true, summary, tasks, "")
            }
        }
    }

    fun fetchModels(
        baseUrl: String,
        apiKey: String,
        onResult: (ok: Boolean, models: List<String>, errorMsg: String) -> Unit,
    ) {
        if (apiKey.isBlank()) {
            main.post { onResult(false, ApiProviderPresets.suggestedModelsFor(baseUrl), "请先填写 API Key") }
            return
        }
        val endpoint = ApiProviderPresets.buildModelsEndpoint(baseUrl)
        netExec.execute {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 12_000
                    setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.use { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() }.orEmpty()
                if (code !in 200..299) {
                    main.post {
                        onResult(false, ApiProviderPresets.suggestedModelsFor(baseUrl), "HTTP $code: ${body.take(100)}")
                    }
                    return@execute
                }
                val parsed = ApiProviderPresets.parseModelsListResponse(body)
                if (parsed.isEmpty()) {
                    main.post { onResult(false, ApiProviderPresets.suggestedModelsFor(baseUrl), "接口未返回可用模型，已附常用推荐列表") }
                } else {
                    main.post { onResult(true, parsed, "") }
                }
            } catch (t: Throwable) {
                main.post {
                    onResult(false, ApiProviderPresets.suggestedModelsFor(baseUrl), "${t.javaClass.simpleName}，已附推荐列表")
                }
            } finally {
                runCatching { conn?.disconnect() }
            }
        }
    }

    private fun callChatAsync(
        config: AnchorConfig,
        messages: List<Map<String, Any?>>,
        cb: (ok: Boolean, assistantText: String, errorMsg: String) -> Unit,
    ) = callChatCustomAsync(config.judgeApiBaseUrl, config.judgeApiKey, config.judgeApiModel, messages, cb)

    private fun callChatCustomAsync(
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: List<Map<String, Any?>>,
        cb: (ok: Boolean, assistantText: String, errorMsg: String) -> Unit,
    ) {
        if (apiKey.isBlank()) {
            main.post { cb(false, "", "未配置 Judge / Escalation API Key，请前往「控制中心 → 双重验收 API」填写。") }
            return
        }
        val endpoint = buildChatEndpoint(baseUrl)
        val payload = AnchorJson.encode(
            linkedMapOf(
                "model" to model,
                "temperature" to 0.15,
                "messages" to messages,
            ),
        )
        netExec.execute {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15_000
                    readTimeout = 25_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
                }
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { w ->
                    w.write(payload)
                    w.flush()
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.use { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() }.orEmpty()
                if (code !in 200..299) {
                    val snippet = body.take(180).replace("\n", " ")
                    main.post { cb(false, "", "API HTTP $code：$snippet") }
                    return@execute
                }
                val parsed = AnchorJson.parse(body) as? Map<*, *>
                val choices = parsed?.get("choices") as? List<*>
                val first = choices?.firstOrNull() as? Map<*, *>
                val msg = first?.get("message") as? Map<*, *>
                val content = msg?.get("content")?.toString()?.trim().orEmpty()
                if (content.isEmpty()) {
                    main.post { cb(false, "", "API 返回空内容：${body.take(140)}") }
                } else {
                    main.post { cb(true, content, "") }
                }
            } catch (t: Throwable) {
                val msg = "网络/请求失败：${t.javaClass.simpleName} (${t.message?.take(80).orEmpty()})"
                main.post { cb(false, "", msg) }
            } finally {
                runCatching { conn?.disconnect() }
            }
        }
    }
}
