package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ExternalIngestConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MatterSchedulerEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.FragmentRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.UUID

data class SyncResult(
    val ok: Boolean,
    val httpCode: Int = 0,
    val insertedCount: Int = 0,
    val triagedCount: Int = 0,
    val message: String,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "ok" to ok,
        "httpCode" to httpCode,
        "insertedCount" to insertedCount,
        "triagedCount" to triagedCount,
        "message" to message,
    )
}

/**
 * REAL HTTP Direct Client for Agent R API / Agent Reach Bridge / BrainOS / Gmail Forwarding Webhook.
 * Zero risk-control blocking or mock replacement — user retains 100% control over URL, headers, auth, rate limit, and toggle.
 */
object AgentRApiClient {

    fun buildTargetUrl(cfg: ExternalIngestConfig, lastSyncMs: Long): String {
        val ep = cfg.syncEndpoint.trim()
        val full = if (ep.startsWith("http://", true) || ep.startsWith("https://", true)) {
            ep
        } else {
            val base = cfg.baseUrl.trim().trimEnd('/')
            if (base.isEmpty()) return ""
            val path = if (ep.startsWith('/')) ep else "/$ep"
            "$base$path"
        }
        if (cfg.httpMethod.equals("POST", true)) return full
        val sep = if (full.contains('?')) '&' else '?'
        val cursor = URLEncoder.encode(cfg.cursorToken, "UTF-8")
        return "$full${sep}since_ms=$lastSyncMs&cursor=$cursor&limit=30"
    }

    /**
     * Tolerant pure-JVM parser supporting: JSONArray, {items:[]}, {data:[]}, single object, or plain text fallback.
     */
    fun parseIncomingFragments(
        rawBody: String,
        source: String = "agent_r_api",
        nowMs: Long = System.currentTimeMillis(),
    ): Pair<List<FragmentRow>, String> {
        val trimmed = rawBody.trim()
        if (trimmed.isEmpty()) return emptyList<FragmentRow>() to ""
        val parsed = runCatching { AnchorJson.parse(trimmed) }.getOrNull()
        val nextCursor: String
        val rawItems: List<Any?> = when (parsed) {
            is List<*> -> {
                nextCursor = ""
                parsed
            }
            is Map<*, *> -> {
                nextCursor = (parsed["next_cursor"] ?: parsed["cursor"])?.toString()?.trim().orEmpty()
                when {
                    parsed["items"] is List<*> -> parsed["items"] as List<*>
                    parsed["data"] is List<*> -> parsed["data"] as List<*>
                    parsed["results"] is List<*> -> parsed["results"] as List<*>
                    else -> listOf(parsed)
                }
            }
            else -> {
                val uid = sha256Short("$source|$trimmed")
                return listOf(
                    FragmentRow(
                        id = "ar_${UUID.randomUUID().toString().take(8)}",
                        matterId = null,
                        source = source,
                        externalUid = uid,
                        summary = trimmed.lineSequence().firstOrNull().orEmpty().take(80),
                        rawContent = trimmed.take(4000),
                        isResolved = false,
                        createdMs = nowMs,
                    ),
                ) to ""
            }
        }

        val out = ArrayList<FragmentRow>()
        for (elem in rawItems) {
            when (elem) {
                is Map<*, *> -> {
                    val rawStr = AnchorJson.encode(elem)
                    val content = (elem["content"] ?: elem["body"] ?: elem["snippet"] ?: elem["text"] ?: rawStr).toString().trim()
                    val summary = (elem["summary"] ?: elem["title"] ?: elem["subject"] ?: content.take(80)).toString().trim()
                    if (summary.isBlank() && content.isBlank()) continue
                    val uid = (elem["id"] ?: elem["uid"] ?: elem["message_id"] ?: elem["url"])
                        ?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                        ?: sha256Short("$source|$summary|$content")
                    val ts = (elem["created_at_ms"] ?: elem["timestamp"] ?: elem["created_ms"])
                        .let { (it as? Number)?.toLong() ?: 0L }
                        .takeIf { it > 1_000_000_000_000L } ?: nowMs
                    out.add(
                        FragmentRow(
                            id = "ar_${UUID.randomUUID().toString().take(8)}",
                            matterId = null,
                            source = source,
                            externalUid = uid,
                            summary = summary.ifBlank { content }.take(120),
                            rawContent = content.ifBlank { rawStr }.take(6000),
                            isResolved = false,
                            createdMs = ts,
                        ),
                    )
                }
                is String -> {
                    val s = elem.trim()
                    if (s.isNotEmpty()) {
                        out.add(
                            FragmentRow(
                                id = "ar_${UUID.randomUUID().toString().take(8)}",
                                matterId = null,
                                source = source,
                                externalUid = sha256Short("$source|$s"),
                                summary = s.take(100),
                                rawContent = s.take(4000),
                                isResolved = false,
                                createdMs = nowMs,
                            ),
                        )
                    }
                }
            }
        }
        return out to nextCursor
    }

    fun syncNow(context: Context, manual: Boolean = false): SyncResult {
        val app = context.applicationContext ?: context
        val policy = RuntimePolicyStore.load(app)
        val cfg = policy.externalIngest
        if (!manual && !cfg.enabled) {
            return SyncResult(ok = false, message = "自动同步未开启")
        }
        val now = System.currentTimeMillis()
        val urlStr = buildTargetUrl(cfg, cfg.lastSyncMs)
        if (urlStr.isBlank()) {
            val msg = "请先填写 Agent R API 的 Base URL 或完整 Endpoint"
            persistStatus(app, cfg, 0L, msg, cfg.cursorToken)
            return SyncResult(ok = false, message = msg)
        }

        // User-controlled local rate limit check (bypassable only by manual tap? keep honest feedback)
        val recentCnt = NextPrefs.agentRRateWindowTimestamps(app).count { now - it <= 3_600_000L }
        if (!manual && recentCnt >= cfg.rateLimitPerHour) {
            val msg = "已达本地自控限频（${cfg.rateLimitPerHour} 次/小时）"
            persistStatus(app, cfg, cfg.lastSyncMs, msg, cfg.cursorToken)
            return SyncResult(ok = false, message = msg)
        }

        NextPrefs.recordAgentRRequest(app, now)
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = cfg.httpMethod
                connectTimeout = 8_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/json, text/plain, */*")
                val secret = NextPrefs.agentRApiKey(app)
                if (secret.isNotBlank()) {
                    when (cfg.authType) {
                        "BEARER" -> setRequestProperty("Authorization", "Bearer $secret")
                        "API_KEY_HEADER" -> setRequestProperty(cfg.authHeaderName.ifBlank { "X-API-Key" }, secret)
                    }
                }
                val customHeaders = runCatching { AnchorJson.parse(cfg.customHeadersJson) as? Map<*, *> }.getOrNull()
                customHeaders?.forEach { (k, v) ->
                    val hk = k?.toString()?.trim().orEmpty()
                    val hv = v?.toString()?.trim().orEmpty()
                    if (hk.isNotEmpty() && hv.isNotEmpty()) setRequestProperty(hk, hv)
                }
                if (cfg.httpMethod.equals("POST", true)) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    val body = AnchorJson.encode(
                        linkedMapOf(
                            "since_ms" to cfg.lastSyncMs,
                            "cursor" to cfg.cursorToken,
                            "limit" to 30,
                            "gmail_forwarding_enabled" to (cfg.gmailForwardingEnabled || policy.gmailForwardingEnabled),
                        ),
                    )
                    outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val fails = NextPrefs.agentRFailureCount(app) + 1
                NextPrefs.setAgentRFailureCount(app, fails)
                val msg = "HTTP $code：${body.take(120).ifBlank { "接口返回错误" }}"
                persistStatus(app, cfg, cfg.lastSyncMs, msg, cfg.cursorToken)
                return SyncResult(ok = false, httpCode = code, message = msg)
            }

            NextPrefs.setAgentRFailureCount(app, 0)
            val (items, nextCursor) = parseIncomingFragments(body, source = "agent_r_api", nowMs = now)
            val db = NextDb.get(app)
            var inserted = 0
            items.forEach { frag ->
                if (db.insertFragmentIgnoreDup(frag)) inserted++
            }
            val triaged = if (inserted > 0) {
                runCatching { DeepSeekPingPongEngine.triageInboxFragments(app) }.getOrDefault(0)
            } else {
                0
            }
            MatterSchedulerEngine.recomputeAllDecay(app, now)
            val statusMsg = "HTTP $code · 新增 $inserted 条（归类 $triaged 条）"
            persistStatus(app, cfg, now, statusMsg, nextCursor.ifBlank { cfg.cursorToken })
            SyncResult(ok = true, httpCode = code, insertedCount = inserted, triagedCount = triaged, message = statusMsg)
        } catch (e: Throwable) {
            val fails = NextPrefs.agentRFailureCount(app) + 1
            NextPrefs.setAgentRFailureCount(app, fails)
            val msg = "连接失败：${e.javaClass.simpleName} ${e.message.orEmpty().take(90)}"
            persistStatus(app, cfg, cfg.lastSyncMs, msg, cfg.cursorToken)
            SyncResult(ok = false, message = msg)
        } finally {
            conn?.disconnect()
        }
    }

    private fun persistStatus(
        app: Context,
        cfg: ExternalIngestConfig,
        syncMs: Long,
        msg: String,
        cursor: String,
    ) {
        val policy = RuntimePolicyStore.load(app)
        RuntimePolicyStore.save(
            app,
            policy.copy(
                externalIngest = cfg.copy(
                    lastSyncMs = syncMs,
                    lastSyncStatus = msg.take(200),
                    cursorToken = cursor,
                ),
            ),
            updatedBy = "agent_r_sync",
            changeReason = "更新 Agent R 同步状态",
        )
    }

    private fun sha256Short(text: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return bytes.take(12).joinToString("") { "%02x".format(it) }
    }
}
