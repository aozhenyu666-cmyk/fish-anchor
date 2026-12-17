package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

data class TailscaleBridgeConfig(
    val host: String,
    val deepTutorApiPort: Int = 8001,
    val deepTutorWebPort: Int = 3782,
    val obsidianBridgePort: Int = 8765,
    val authToken: String = "",
    val autoSyncEnabled: Boolean = false,
)

data class PcActivitySnapshot(
    val online: Boolean,
    val dayKey: String,
    val workMinutes: Double,
    val entertainmentMinutes: Double,
    val dualMinutes: Double,
    val afkMinutes: Double,
    val activeApp: String,
    val activeTitle: String,
    val blocksTriggered: Int,
    val updatedAtUtcMs: Long,
)

data class InboundPlanSlice(
    val title: String,
    val durationMin: Int,
    val replaceToday: Boolean = false,
    val focusAnchor12: String = "",
)

data class InboundBreakPass(
    val appQuery: String,
    val minutes: Int,
    val reason: String,
)

data class InboundVerdictAck(
    val passed: Boolean,
    val reason: String,
    val awardVerifySlot: Boolean,
    val bonusBankMin: Int,
    val nextAnchor12: String = "",
    val challengeCode: String = "",
)

data class InboundForceTakeover(
    val reason: String,
    val anchor12: String = "",
)

data class UnifiedBreakBankState(
    val dayKey: String = "",
    val balanceMin: Int = 0,
    val carryoverMin: Int = 0,
    val baseGrantMin: Int = 0,
    val earnedMin: Int = 0,
    val spentMin: Int = 0,
    val maxCarryoverMin: Int = 180,
    val inCurfew: Boolean = false,
    val serverVersionMs: Long = 0L,
    val reconciledApplied: Boolean = false,
    val appliedDeltaMin: Int = 0,
)

data class RestDaySyncState(
    val isRestDayToday: Boolean = false,
    val restDayPausedToday: Boolean = false,
    val restDays: List<Int> = listOf(5),
    val source: String = "schedule",
)

data class QuizSyncBatch(
    val ok: Boolean,
    val items: List<OfflineSeedBank.SeedQuestion>,
    val count: Int,
    val total: Int,
    val maxId: Int,
    val nextSinceId: Int,
    val hasMore: Boolean,
    val message: String = "",
)

data class InboundSyncPayload(
    val queuedPushes: List<QueuedAiPush>,
    val quizItems: List<OfflineSeedBank.SeedQuestion>,
    val serverMessage: String,
    val pcActivity: PcActivitySnapshot? = null,
    val planSlices: List<InboundPlanSlice> = emptyList(),
    val breakPass: InboundBreakPass? = null,
    val deepTutorOnline: Boolean = false,
    val vaultBriefLine: String = "",
    val verdictAcks: List<InboundVerdictAck> = emptyList(),
    val forceTakeover: InboundForceTakeover? = null,
    val unifiedBreakBank: UnifiedBreakBankState? = null,
    val restDayState: RestDaySyncState? = null,
    val ackedDeltaSeq: Int = 0,
    val pcQuizTotal: Int = 0,
    val pcQuizMaxId: Int = 0,
    val warmupDoneToday: Boolean = false,
    val fsrsCards: List<FsrsCognitiveAsset> = emptyList(),
    val vaultInterrogationCardsJson: String = "",
)

data class ParsedPairingConfig(
    val host: String,
    val port: Int,
    val token: String,
    val matchedTriadOrUrl: Boolean,
)

/**
 * Pure JVM-testable Tailscale cross-device protocol for linking Android 语锚 to PC DeepTutor & Obsidian Vault:
 * - Normalizes Tailscale / LAN hostnames & validates CGNAT 100.64.0.0/10 / MagicDNS `*.ts.net`.
 * - Generates Obsidian YAML-frontmatter Markdown safely targeting `01_Inbox_Raw/Yumao_Sync_<day>.md`.
 * - Parses inbound PC push cards + DeepTutor quiz items returned from `/api/sync`.
 */
object TailscaleBridgeProtocol {
    private val VALID_HOST_RE = Regex("^[a-zA-Z0-9.-]{2,120}$")
    private val IPV4_RE = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")
    private val FULL_URL_PAIR_RE = Regex("https?://([a-zA-Z0-9.-]+)(?::(\\d{1,5}))?/(?:ui|mcp)/([A-Za-z0-9._~-]{12,})")
    private val YUMAO_DEEPLINK_RE = Regex("yumao://pair\\?([^\\s]+)", RegexOption.IGNORE_CASE)
    private val TRIAD_HOST_RE = Regex("(?:主机|host)\\s*[:：]\\s*([^\\s\\n,;]+)", RegexOption.IGNORE_CASE)
    private val TRIAD_PORT_RE = Regex("(?:端口|port)\\s*[:：]\\s*(\\d{1,5})", RegexOption.IGNORE_CASE)
    private val TRIAD_TOKEN_RE = Regex("(?:Token|令牌|密钥)\\s*[:：]\\s*([A-Za-z0-9._~-]{12,})", RegexOption.IGNORE_CASE)

    fun parseQuickPairingInput(
        raw: String,
        fallbackHost: String = "laptop-hanac4q6.tailc51dda.ts.net",
        fallbackPort: Int = 443,
    ): ParsedPairingConfig {
        val text = raw.trim()
        val defHost = normalizeHost(fallbackHost).ifBlank { "laptop-hanac4q6.tailc51dda.ts.net" }
        val defPort = fallbackPort.coerceIn(1, 65535)
        if (text.isEmpty()) {
            return ParsedPairingConfig(defHost, defPort, "", false)
        }
        YUMAO_DEEPLINK_RE.find(text)?.let { dm ->
            val qMap = dm.groupValues[1].split('&').mapNotNull { kv ->
                val idx = kv.indexOf('=')
                if (idx <= 0) null
                else kv.substring(0, idx).lowercase() to java.net.URLDecoder.decode(kv.substring(idx + 1), "UTF-8").trim()
            }.toMap()
            val h = qMap["host"]?.let { normalizeHost(it) }?.takeIf { it.isNotEmpty() } ?: defHost
            val p = qMap["port"]?.toIntOrNull()?.coerceIn(1, 65535) ?: defPort
            val tok = qMap["token"].orEmpty().trim()
            if (tok.isNotEmpty() || qMap["host"] != null) {
                return ParsedPairingConfig(h, p, tok, true)
            }
        }
        FULL_URL_PAIR_RE.find(text)?.let { m ->
            val h = normalizeHost(m.groupValues[1]).ifBlank { defHost }
            val p = m.groupValues[2].toIntOrNull()?.coerceIn(1, 65535) ?: 443
            val tok = m.groupValues[3].trim()
            return ParsedPairingConfig(h, p, tok, true)
        }
        val th = TRIAD_HOST_RE.find(text)?.groupValues?.getOrNull(1)
        val tp = TRIAD_PORT_RE.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val tt = TRIAD_TOKEN_RE.find(text)?.groupValues?.getOrNull(1)
        if (!th.isNullOrBlank() || !tt.isNullOrBlank()) {
            val h = th?.let { normalizeHost(it) }?.takeIf { it.isNotEmpty() } ?: defHost
            val p = (tp ?: defPort).coerceIn(1, 65535)
            val tok = tt?.trim().orEmpty()
            return ParsedPairingConfig(h, p, tok, true)
        }
        return ParsedPairingConfig(defHost, defPort, text, false)
    }

    fun normalizeHost(raw: String): String {
        var s = raw.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .substringBefore('/')
            .substringBefore(':')
            .trim()
        if (s.isEmpty() || !VALID_HOST_RE.matches(s)) return ""
        return s
    }

    fun isLikelyTailscaleIp(host: String): Boolean {
        val clean = normalizeHost(host)
        if (clean.isEmpty()) return false
        if (clean.endsWith(".ts.net", ignoreCase = true)) return true
        val m = IPV4_RE.matchEntire(clean) ?: return false
        val o1 = m.groupValues[1].toIntOrNull() ?: return false
        val o2 = m.groupValues[2].toIntOrNull() ?: return false
        return o1 == 100 && o2 in 64..127
    }

    fun bridgeBaseUrl(cfg: TailscaleBridgeConfig, preferHttpsForTsNet: Boolean = true): String {
        val h = normalizeHost(cfg.host)
        if (h.isEmpty()) return ""
        val useHttps = cfg.obsidianBridgePort == 443 ||
            (preferHttpsForTsNet && h.endsWith(".ts.net", ignoreCase = true))
        return if (useHttps) {
            "https://$h"
        } else {
            "http://$h:${cfg.obsidianBridgePort.coerceIn(1, 65535)}"
        }
    }

    fun bridgeEndpointUrl(
        cfg: TailscaleBridgeConfig,
        path: String,
        preferHttpsForTsNet: Boolean = true,
    ): String {
        val base = bridgeBaseUrl(cfg, preferHttpsForTsNet = preferHttpsForTsNet)
        if (base.isEmpty()) return ""
        val cleanPath = if (path.startsWith("/")) path else "/$path"
        return "$base$cleanPath"
    }

    fun aiRelayBaseUrl(cfg: TailscaleBridgeConfig): String =
        bridgeEndpointUrl(cfg, "/api/ai", preferHttpsForTsNet = true)

    fun deepTutorApiHealthUrl(cfg: TailscaleBridgeConfig): String {
        val h = normalizeHost(cfg.host)
        if (h.isEmpty()) return ""
        return if (h.endsWith(".ts.net", ignoreCase = true) && cfg.obsidianBridgePort == 443) {
            "https://$h/dt-proxy/api/knowledge-bases"
        } else {
            "http://$h:${cfg.deepTutorApiPort.coerceIn(1, 65535)}/docs"
        }
    }

    fun deepTutorWebUrl(cfg: TailscaleBridgeConfig): String {
        val h = normalizeHost(cfg.host)
        if (h.isEmpty()) return ""
        return if (h.endsWith(".ts.net", ignoreCase = true) && cfg.obsidianBridgePort == 443) {
            val tok = cfg.authToken.trim()
            if (tok.isNotEmpty()) {
                val enc = java.net.URLEncoder.encode(tok, "UTF-8")
                "https://$h/dt-web/?token=$enc"
            } else {
                "https://$h/dt-web/"
            }
        } else {
            val port = cfg.deepTutorWebPort.coerceIn(1, 65535)
            "http://$h:$port/"
        }
    }

    fun quizSyncUrl(cfg: TailscaleBridgeConfig, sinceId: Int = 0, limit: Int = 300): String {
        val sid = sinceId.coerceAtLeast(0)
        val lim = limit.coerceIn(1, 500)
        return bridgeEndpointUrl(cfg, "/api/quiz/sync?since_id=$sid&limit=$lim", preferHttpsForTsNet = false)
    }

    fun obsidianHealthUrl(cfg: TailscaleBridgeConfig): String =
        bridgeEndpointUrl(cfg, "/health", preferHttpsForTsNet = false)

    fun obsidianSyncUrl(cfg: TailscaleBridgeConfig): String =
        bridgeEndpointUrl(cfg, "/api/sync", preferHttpsForTsNet = false)

    fun obsidianStreamUrl(cfg: TailscaleBridgeConfig): String =
        bridgeEndpointUrl(cfg, "/api/stream", preferHttpsForTsNet = false)

    fun pcDashboardUrl(cfg: TailscaleBridgeConfig): String {
        val base = bridgeBaseUrl(cfg, preferHttpsForTsNet = false)
        if (base.isEmpty()) return ""
        return if (cfg.obsidianBridgePort == 443) {
            val tok = cfg.authToken.trim()
            if (tok.isNotEmpty()) "$base/ui/$tok" else "$base/ui"
        } else {
            "$base/ui"
        }
    }

    fun buildObsidianDailyNoteMarkdown(
        day: String,
        campaignName: String,
        task3d: String,
        usageLine: String,
        breakBankMin: Int,
        openRealTasks: List<String>,
        recentMemories: List<String>,
        updatedIso: String,
        dispatchSummaryLine: String = "",
    ): String {
        val safeCamp = campaignName.replace("\"", "'")
        val realBlock = if (openRealTasks.isEmpty()) "- 无积压现实待办" else openRealTasks.joinToString("\n") { "- [ ] $it" }
        val memBlock = if (recentMemories.isEmpty()) "- 暂无新增记忆碎片" else recentMemories.joinToString("\n") { "- $it" }
        val dispatchRow = if (dispatchSummaryLine.isNotBlank()) "\n- **调度与锁机统计**：$dispatchSummaryLine" else ""
        return """
---
title: "语锚每日同步 $day"
category: inbox_sync
status: raw_mobile_sync
created: "$day"
updated: "$updatedIso"
tags: [yumao, mobile-sync, tailscale]
sources: [fish-anchor-android]
summary: "$safeCamp | $usageLine | 放风存款 ${breakBankMin}m"
---

# 语锚移动端同步日志 · $day

- **主战役**：$campaignName
- **当前 3 日死任务**：${task3d.ifBlank { "待定" }}
- **今日 4 栏实测用时**：$usageLine
- **放风存款余额**：${breakBankMin}m$dispatchRow

## 未结现实事务
$realBlock

## 今日卡片验收与碎片沉淀
$memBlock
        """.trim() + "\n"
    }

    private fun captureCards(items: Any?, now: Long): List<FsrsCognitiveAsset> {
        return (items as? List<*>)?.take(32)?.mapNotNull { item ->
            val fields = item as? Map<*, *> ?: return@mapNotNull null
            fun text(key: String, limit: Int) = (fields[key] as? String)?.trim()?.take(limit).orEmpty()
            val id = fields["id"] as? String ?: return@mapNotNull null
            val digest = id.removePrefix("capture_")
            if (id == digest || digest.length != 64 || digest.any { it !in "0123456789abcdef" }) return@mapNotNull null
            val topic = text("topic", 32)
            val stem = text("promptStem", 220)
            val variant = text("variantQuestion", 220)
            val answer = text("expectedAnswer", 80)
            val rule = text("ifThenRule", 160)
            if (listOf(topic, stem, variant, answer, rule).any { it.isBlank() }) return@mapNotNull null
            val delay = (fields["delayMinutes"] as? Number)?.toInt()?.coerceIn(20, 1440) ?: 20
            FsrsCognitiveAsset(
                id, MemoryAssetKind.THINKING_IF_THEN, topic, stem, variant, answer, rule,
                nextDueWallMs = now + delay * 60_000L, createdAtWallMs = now,
            )
        }?.distinctBy { it.id }.orEmpty()
    }

    fun parseInboundSyncResponse(
        rawJson: String,
        nowWallMs: Long = System.currentTimeMillis(),
    ): InboundSyncPayload {
        val root = runCatching { AnchorJson.parse(rawJson) as? Map<*, *> }.getOrNull()
            ?: return InboundSyncPayload(emptyList(), emptyList(), "响应格式非 JSON")
        val serverMsg = (root["message"] as? String).orEmpty().ifBlank { "同步成功" }
        val pushes = ArrayList<QueuedAiPush>()
        (root["pending_pushes"] as? List<*>)?.forEachIndexed { idx, item ->
            val m = item as? Map<*, *> ?: return@forEachIndexed
            val title = (m["title"] as? String).orEmpty().trim()
            val body = (m["body"] as? String).orEmpty().trim()
            val createdMs = (m["created_at_ms"] as? Number)?.toLong()?.takeIf { it > 0L } ?: nowWallMs
            val ageMs = nowWallMs - createdMs
            if ((title.isNotEmpty() || body.isNotEmpty()) && ageMs <= GeminiBridgeParser.MAX_QUEUED_PUSH_AGE_MS && !body.contains("今日(12-11)")) {
                pushes.add(
                    QueuedAiPush(
                        id = "pc_${nowWallMs.toString(36)}_$idx",
                        targetShell = GeminiBridgeParser.normalizeShell(m["shell"] as? String),
                        title = title.ifBlank { "电脑端协同追问" },
                        body = body.ifBlank { title },
                        createdWallMs = createdMs,
                        expiresWallMs = createdMs + GeminiBridgeParser.MAX_QUEUED_PUSH_AGE_MS,
                    ),
                )
            }
        }
        val quizzes = ArrayList<OfflineSeedBank.SeedQuestion>()
        (root["quiz_items"] as? List<*>)?.forEachIndexed { idx, item ->
            val m = item as? Map<*, *> ?: return@forEachIndexed
            val stem = (m["stem"] as? String).orEmpty().trim()
            val answer = (m["answer"] as? String).orEmpty().trim()
            val opts = (m["options"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
            if (stem.isNotEmpty() && answer.isNotEmpty() && opts.size >= 2) {
                quizzes.add(
                    OfflineSeedBank.SeedQuestion(
                        id = (m["id"] as? String)?.takeIf { it.isNotBlank() } ?: "pc_quiz_${nowWallMs}_$idx",
                        topic = (m["topic"] as? String).orEmpty().ifBlank { "DeepTutor 同步题" },
                        stem = stem,
                        options = opts,
                        answer = answer.take(1).uppercase(),
                        analysis = (m["analysis"] as? String).orEmpty().ifBlank { "来自电脑端题库联动" },
                    ),
                )
            }
        }
        val pcMap = root["pc_activity"] as? Map<*, *>
        val pcActivity = if (pcMap != null) {
            PcActivitySnapshot(
                online = true,
                dayKey = (pcMap["dayKey"] as? String).orEmpty(),
                workMinutes = (pcMap["workMinutes"] as? Number)?.toDouble() ?: 0.0,
                entertainmentMinutes = (pcMap["entertainmentMinutes"] as? Number)?.toDouble() ?: 0.0,
                dualMinutes = (pcMap["dualMinutes"] as? Number)?.toDouble() ?: 0.0,
                afkMinutes = (pcMap["afkMinutes"] as? Number)?.toDouble() ?: 0.0,
                activeApp = (pcMap["activeApp"] as? String).orEmpty(),
                activeTitle = (pcMap["activeTitle"] as? String).orEmpty(),
                blocksTriggered = (pcMap["blocksTriggered"] as? Number)?.toInt() ?: 0,
                updatedAtUtcMs = (pcMap["updatedAtUtcMs"] as? Number)?.toLong() ?: nowWallMs,
            )
        } else null
        val planSlices = ArrayList<InboundPlanSlice>()
        (root["plan_slices"] as? List<*>)?.forEach { item ->
            val m = item as? Map<*, *> ?: return@forEach
            val title = (m["title"] as? String).orEmpty().trim().take(60)
            if (title.isNotEmpty()) {
                val mins = ((m["durationMin"] as? Number)?.toInt() ?: 15).coerceIn(5, 60)
                val rep = (m["replaceToday"] as? Boolean) ?: false
                val anchor = (m["focusAnchor12"] as? String).orEmpty().trim().take(12)
                planSlices.add(InboundPlanSlice(title, mins, rep, anchor))
            }
        }
        val bpMap = root["break_pass"] as? Map<*, *>
        val breakPass = if (bpMap != null) {
            val mins = ((bpMap["minutes"] as? Number)?.toInt() ?: 45).coerceIn(10, 60)
            val appQ = (bpMap["appQuery"] as? String).orEmpty().ifBlank { "ALL_EVENING" }
            val rsn = (bpMap["reason"] as? String).orEmpty().ifBlank { "Gemini 对账批准 · 晚间整块无罪放风窗" }
            InboundBreakPass(appQuery = appQ, minutes = mins, reason = rsn)
        } else null
        val dtOnline = (root["deeptutor_online"] as? Boolean) ?: false
        val vbMap = root["vault_brief"] as? Map<*, *>
        val vaultBriefLine = (vbMap?.get("brief_line") as? String).orEmpty().trim().take(260)
        val rawVaultCards = vbMap?.get("interrogation_cards") as? List<*>
        val vaultInterrogationCardsJson = if (!rawVaultCards.isNullOrEmpty()) AnchorJson.encode(rawVaultCards) else ""
        val verdictAcks = ArrayList<InboundVerdictAck>()
        (root["verdict_acks"] as? List<*>)?.forEach { item ->
            val m = item as? Map<*, *> ?: return@forEach
            val passed = (m["passed"] as? Boolean) ?: false
            val rsn = (m["reason"] as? String).orEmpty().trim().ifBlank {
                if (passed) "Gemini @BrainOS 远程硬验收通过" else "Gemini @BrainOS 审核未通过"
            }
            val award = (m["awardVerifySlot"] as? Boolean) ?: passed
            val bonus = ((m["bonusBankMin"] as? Number)?.toInt() ?: (if (passed && award) 4 else 0)).coerceIn(0, 15)
            val next12 = (m["nextAnchor12"] as? String).orEmpty().trim().take(12)
            verdictAcks.add(
                InboundVerdictAck(
                    passed = passed,
                    reason = rsn.take(120),
                    awardVerifySlot = award,
                    challengeCode = (m["challengeCode"] as? String).orEmpty().trim().uppercase(),
                    bonusBankMin = bonus,
                    nextAnchor12 = next12,
                ),
            )
        }
        val ftMap = root["force_takeover"] as? Map<*, *>
        val forceTakeover = if (ftMap != null) {
            val rsn = (ftMap["reason"] as? String).orEmpty().trim().ifBlank { "Gemini @BrainOS 远程拉回桌前" }
            val a12 = (ftMap["anchor12"] as? String).orEmpty().trim().take(12)
            InboundForceTakeover(reason = rsn.take(80), anchor12 = a12)
        } else null
        val ubMap = root["unified_break_bank"] as? Map<*, *>
        val unifiedBreakBank = if (ubMap != null) {
            UnifiedBreakBankState(
                dayKey = (ubMap["day_key"] as? String).orEmpty(),
                balanceMin = (ubMap["balance_min"] as? Number)?.toInt() ?: 0,
                carryoverMin = (ubMap["carryover_min"] as? Number)?.toInt() ?: 0,
                baseGrantMin = (ubMap["base_grant_min"] as? Number)?.toInt() ?: 0,
                earnedMin = (ubMap["earned_min"] as? Number)?.toInt() ?: 0,
                spentMin = (ubMap["spent_min"] as? Number)?.toInt() ?: 0,
                maxCarryoverMin = (ubMap["max_carryover_min"] as? Number)?.toInt() ?: 180,
                inCurfew = (ubMap["in_curfew"] as? Boolean) ?: false,
                serverVersionMs = (ubMap["server_version_ms"] as? Number)?.toLong() ?: nowWallMs,
                reconciledApplied = (ubMap["reconciled_applied"] as? Boolean) ?: false,
                appliedDeltaMin = (ubMap["applied_delta_min"] as? Number)?.toInt() ?: 0,
            )
        } else null
        val rdMap = root["rest_day_state"] as? Map<*, *>
        val restDayState = if (rdMap != null) {
            RestDaySyncState(
                isRestDayToday = (rdMap["is_rest_day_today"] as? Boolean) ?: false,
                restDayPausedToday = (rdMap["rest_day_paused_today"] as? Boolean) ?: false,
                restDays = (rdMap["rest_days"] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() } ?: listOf(5),
                source = (rdMap["source"] as? String).orEmpty().ifBlank { "schedule" },
            )
        } else null
        val ackedSeq = (root["acked_delta_seq"] as? Number)?.toInt() ?: 0
        val pcQuizTotal = (root["pc_quiz_total"] as? Number)?.toInt() ?: 0
        val pcQuizMaxId = (root["pc_quiz_max_id"] as? Number)?.toInt() ?: 0
        val warmupDoneToday = (root["warmup_done_today"] as? Boolean) ?: false
        return InboundSyncPayload(
            queuedPushes = pushes.take(GeminiBridgeParser.MAX_QUEUED_PUSHES),
            quizItems = quizzes.take(20),
            serverMessage = serverMsg,
            pcActivity = pcActivity,
            planSlices = planSlices.take(12),
            breakPass = breakPass,
            deepTutorOnline = dtOnline,
            vaultBriefLine = vaultBriefLine,
            verdictAcks = verdictAcks.take(8),
            forceTakeover = forceTakeover,
            unifiedBreakBank = unifiedBreakBank,
            restDayState = restDayState,
            ackedDeltaSeq = ackedSeq,
            pcQuizTotal = pcQuizTotal,
            pcQuizMaxId = pcQuizMaxId,
            warmupDoneToday = warmupDoneToday,
            fsrsCards = captureCards(root["fsrs_cards"], nowWallMs),
            vaultInterrogationCardsJson = vaultInterrogationCardsJson,
        )
    }

    fun parseQuizSyncBatch(rawJson: String): QuizSyncBatch {
        val root = runCatching { AnchorJson.parse(rawJson) as? Map<*, *> }.getOrNull()
            ?: return QuizSyncBatch(false, emptyList(), 0, 0, 0, 0, false, "响应格式非 JSON")
        val ok = (root["ok"] as? Boolean) ?: false
        val items = ArrayList<OfflineSeedBank.SeedQuestion>()
        (root["items"] as? List<*>)?.forEachIndexed { idx, row ->
            val m = row as? Map<*, *> ?: return@forEachIndexed
            val stem = (m["stem"] as? String).orEmpty().trim()
            val ans = (m["answer"] as? String).orEmpty().trim()
            val opts = (m["options"] as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                ?: emptyList()
            if (stem.isNotEmpty() && ans.isNotEmpty() && opts.size >= 2) {
                val pcId = (m["pc_id"] as? Number)?.toInt()
                val rawId = (m["id"] as? String).orEmpty().trim()
                val resolvedId = rawId.ifBlank { if (pcId != null && pcId > 0) "pc_$pcId" else "pc_sync_$idx" }
                items.add(
                    OfflineSeedBank.SeedQuestion(
                        id = resolvedId,
                        topic = (m["topic"] as? String).orEmpty().ifBlank {
                            (m["bank_name"] as? String).orEmpty().ifBlank { "电脑千题库" }
                        },
                        stem = stem,
                        options = opts,
                        answer = ans.take(1).uppercase(),
                        analysis = (m["analysis"] as? String).orEmpty().ifBlank { "电脑端题库直同步" },
                    ),
                )
            }
        }
        return QuizSyncBatch(
            ok = ok,
            items = items,
            count = (root["count"] as? Number)?.toInt() ?: items.size,
            total = (root["total"] as? Number)?.toInt() ?: items.size,
            maxId = (root["max_id"] as? Number)?.toInt() ?: 0,
            nextSinceId = (root["next_since_id"] as? Number)?.toInt() ?: 0,
            hasMore = (root["has_more"] as? Boolean) ?: false,
            message = (root["error"] as? String ?: root["message"] as? String).orEmpty(),
        )
    }

    fun generatePcBridgePythonScript(): String = """
#!/usr/bin/env python3
\"\"\"
语锚 (Fish Anchor V12) <-> Obsidian Vault / Windows PC 统一双端中枢桥 (:8765)
启动方式：python yumao_hub_bridge.py --vault "C:\\Users\\你的用户名\\Documents\\antigravity\\mysterious-galileo" --port 8765
配合 Tailscale 使用：手机端填写电脑的 Tailscale IP (100.x.y.z) 即可在 4G/Wi-Fi 下双向自动同步！
\"\"\"
import argparse, json, os, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

def make_handler(vault_dir, token):
    inbox_dir = os.path.join(vault_dir, "01_Inbox_Raw")
    outbound_file = os.path.join(vault_dir, "02_Staging_Review", "yumao_outbound_pushes.json")
    os.makedirs(inbox_dir, exist_ok=True)
    state = {"phone": None, "pc": None, "pushes": []}

    class Handler(BaseHTTPRequestHandler):
        def _send(self, code, obj):
            body = json.dumps(obj, ensure_ascii=False).encode("utf-8")
            self.send_response(code)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)

        def do_GET(self):
            path = self.path.split("?", 1)[0]
            if path == "/health":
                self._send(200, {"ok": True, "hubVersion": "v12.1-hub", "vault": vault_dir})
            elif path in ("/api/pc/state", "/bridge/local/today"):
                self._send(200, {
                    "ok": True,
                    "sourceHub": "yumao_v12_8765",
                    "phoneOnline": state["phone"] is not None,
                    "syncedAt": (state["phone"] or {}).get("syncedAt", 0),
                    "pcActivity": state["pc"],
                    "yumaoV12": state["phone"] or {},
                })
            else:
                self._send(404, {"ok": False, "error": "not found"})

        def do_POST(self):
            path = self.path.split("?", 1)[0]
            if token and self.headers.get("X-Yumao-Token", "") != token and self.headers.get("Authorization", "") != f"Bearer {token}":
                return self._send(403, {"ok": False, "error": "invalid token"})
            length = int(self.headers.get("Content-Length", "0"))
            raw = self.rfile.read(length).decode("utf-8", errors="replace")
            data = json.loads(raw or "{}")
            if path in ("/api/pc/activity", "/bridge/local/pc-activity"):
                data["updatedAtUtcMs"] = int(time.time() * 1000)
                state["pc"] = data
                return self._send(200, {"ok": True})
            if path in ("/api/pc/outbound", "/bridge/local/v6-op"):
                state["pushes"].append(data)
                return self._send(200, {"ok": True, "text": "已入队"})
            if path != "/api/sync":
                return self._send(404, {"ok": False, "error": "not found"})
            now_ms = int(time.time() * 1000)
            state["phone"] = {**data, "syncedAt": now_ms}
            name = os.path.basename(data.get("filename") or f"Yumao_Sync_{data.get('day', 'today')}.md")
            target = os.path.join(inbox_dir, name)
            with open(target, "w", encoding="utf-8") as f:
                f.write(data.get("markdown", ""))
            outbound = {}
            if os.path.exists(outbound_file):
                try:
                    with open(outbound_file, "r", encoding="utf-8") as f:
                        outbound = json.load(f)
                    os.remove(outbound_file)
                except Exception:
                    outbound = {}
            queued = list(state["pushes"]) + list(outbound.get("pending_pushes", []))
            state["pushes"].clear()
            self._send(200, {
                "ok": True,
                "message": f"已写入 {name}",
                "pending_pushes": queued,
                "quiz_items": outbound.get("quiz_items", []),
                "pc_activity": state["pc"],
            })

    return Handler

if __name__ == "__main__":
    p = argparse.ArgumentParser()
    p.add_argument("--vault", required=True, help="Obsidian Vault 根目录路径")
    p.add_argument("--port", type=int, default=8765)
    p.add_argument("--token", default="")
    args = p.parse_args()
    srv = ThreadingHTTPServer(("0.0.0.0", args.port), make_handler(args.vault, args.token))
    print(f"Yumao V12 Dual-End Hub listening on 0.0.0.0:{args.port} -> {args.vault}/01_Inbox_Raw")
    srv.serve_forever()
    """.trim()
}
