package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import io.github.ccch1mneyyy.dsh_app.fish.anchor.BuildConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ActionBrickTemplate
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AutoProvisionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DispatchOutcome
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LifeLedgerModels
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanSliceRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.WorkProfile
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.FocusSanctuaryActivity
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors

data class BridgeProbeResult(
    val tailscaleVpnActive: Boolean,
    val hostConfigured: Boolean,
    val deepTutorApiOk: Boolean,
    val deepTutorApiMs: Int?,
    val deepTutorWebOk: Boolean,
    val obsidianBridgeOk: Boolean,
    val obsidianBridgeMs: Int?,
    val summary: String,
)

/**
 * Android runtime Tailscale / LAN cross-device bridge for PC DeepTutor (:8001/:3782) & Obsidian Vault (:8765).
 */
object TailscaleBridgeClient {
    private val exec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoTailscaleBridge").apply { isDaemon = true }
    }

    @Volatile private var cachedReachableHostPort: String = ""
    @Volatile private var cachedReachableWallMs: Long = 0L
    @Volatile private var bootstrapPulledOnce: Boolean = false
    @Volatile private var lastAutoQuizSyncWallMs: Long = 0L

    private fun maybeAutoSyncQuizBankIfNeeded(app: Context) {
        val now = System.currentTimeMillis()
        val pcTotal = YumaoPrefs.lastKnownPcQuizTotal(app)
        val localTotal = runCatching { YumaoDb.get(app).quizBankCount() }.getOrDefault(0)
        val needsCatchup = pcTotal > localTotal
        val stale = (now - lastAutoQuizSyncWallMs) >= 6L * 3600_000L
        if (!needsCatchup && !stale) return
        lastAutoQuizSyncWallMs = now
        syncFullQuizBankFromPcAsync(app, resetCursor = false, onProgress = { _, _ -> }, onDone = { _, _ -> })
    }

    private fun buildFixedPresetProfile(): AutoProvisionEngine.FixedPresetProfile =
        AutoProvisionEngine.FixedPresetProfile(
            primaryHost = BuildConfig.PRESET_PC_PRIMARY_HOST,
            primaryPort = BuildConfig.PRESET_PC_PRIMARY_PORT.toIntOrNull() ?: 443,
            lanFallbackHosts = AutoProvisionEngine.parseHostPortList(BuildConfig.PRESET_PC_LAN_HOSTS),
            pcToken = BuildConfig.PRESET_PC_TOKEN,
            apiBaseUrl = BuildConfig.PRESET_API_BASE_URL,
            apiKey = BuildConfig.PRESET_API_KEY,
            apiModel = BuildConfig.PRESET_API_MODEL,
        )

    fun resolveReachableBridgeConfigSync(
        context: Context,
        rawCfg: TailscaleBridgeConfig = YumaoPrefs.tailscaleBridgeConfig(context),
        forceRefresh: Boolean = false,
    ): TailscaleBridgeConfig {
        val app = context.applicationContext ?: context
        val now = System.currentTimeMillis()
        val normHost = TailscaleBridgeProtocol.normalizeHost(rawCfg.host)
        val curHostPort = if (normHost.isNotEmpty()) "$normHost:${rawCfg.obsidianBridgePort}" else ""
        if (!forceRefresh && curHostPort.isNotEmpty() && curHostPort == cachedReachableHostPort && (now - cachedReachableWallMs) < 45_000L) {
            return rawCfg
        }
        val preset = buildFixedPresetProfile()
        val candidates = AutoProvisionEngine.buildOrderedCandidates(rawCfg, preset)
        for (cand in candidates) {
            val candCfg = rawCfg.copy(
                host = cand.host,
                obsidianBridgePort = cand.port,
                authToken = rawCfg.authToken.ifBlank { preset.pcToken.trim() },
                autoSyncEnabled = rawCfg.autoSyncEnabled || preset.pcToken.isNotBlank(),
            )
            val healthUrl = TailscaleBridgeProtocol.obsidianHealthUrl(candCfg)
            val (ok, _) = probeHttp(healthUrl, timeoutMs = 1_800, authToken = candCfg.authToken)
            if (ok) {
                cachedReachableHostPort = "${cand.host}:${cand.port}"
                cachedReachableWallMs = now
                val hostChanged = cand.host != normHost || cand.port != rawCfg.obsidianBridgePort
                if (hostChanged || (rawCfg.authToken.isBlank() && candCfg.authToken.isNotBlank())) {
                    YumaoPrefs.saveTailscaleBridgeConfig(app, candCfg)
                }
                if (hostChanged) {
                    val savedAiBase = YumaoPrefs.apiBaseUrl(app)
                    if (AutoProvisionEngine.isPcRelayAiUrl(savedAiBase)) {
                        val rewritten = AutoProvisionEngine.rewritePcRelayAiUrl(savedAiBase, candCfg)
                        if (rewritten != savedAiBase) {
                            YumaoPrefs.saveApiConfig(
                                app,
                                baseUrl = rewritten,
                                apiKey = YumaoPrefs.apiKey(app).ifBlank { candCfg.authToken },
                                model = YumaoPrefs.apiModel(app),
                            )
                        }
                    }
                    if (candCfg.authToken.isNotBlank()) {
                        ensureSseStreamRunning(app)
                    }
                }
                pullPcBootstrapConfigIfNeeded(app, candCfg)
                return candCfg
            }
        }
        return rawCfg
    }

    private fun pullPcBootstrapConfigIfNeeded(app: Context, cfg: TailscaleBridgeConfig) {
        if (bootstrapPulledOnce || cfg.authToken.isBlank()) return
        if (YumaoPrefs.apiKey(app).isNotBlank()) {
            bootstrapPulledOnce = true
            return
        }
        val urlStr = TailscaleBridgeProtocol.bridgeEndpointUrl(cfg, "/api/client/bootstrap-config", preferHttpsForTsNet = true)
        if (urlStr.isEmpty()) return
        runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 2_000
                readTimeout = 2_500
                setRequestProperty("X-Yumao-Token", cfg.authToken.trim())
            }
            val code = conn.responseCode
            val raw = if (code in 200..299) {
                conn.inputStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            } else {
                ""
            }
            conn.disconnect()
            if (raw.isNotBlank()) {
                val obj = AnchorJson.parse(raw) as? Map<*, *> ?: return
                val hasA2Key = obj["has_agent2api_key"] as? Boolean ?: false
                if (hasA2Key) {
                    val model = (obj["agent2api_model"] as? String)?.trim().orEmpty().ifBlank { "gemini-3-flash" }
                    val relayBase = TailscaleBridgeProtocol.aiRelayBaseUrl(cfg)
                    if (relayBase.isNotBlank()) {
                        YumaoPrefs.saveApiConfig(app, relayBase, cfg.authToken.trim(), model)
                    }
                }
                bootstrapPulledOnce = true
            }
        }
    }

    fun hasVpnTransport(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        @Suppress("DEPRECATION")
        cm.allNetworks.any { n -> cm.getNetworkCapabilities(n)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true }
    }.getOrDefault(false)

    fun probeNodesAsync(context: Context, onResult: (BridgeProbeResult) -> Unit) {
        val app = context.applicationContext ?: context
        exec.execute {
            val cfg = resolveReachableBridgeConfigSync(app)
            val vpn = hasVpnTransport(app)
            val host = TailscaleBridgeProtocol.normalizeHost(cfg.host)
            if (host.isEmpty()) {
                onResult(
                    BridgeProbeResult(
                        tailscaleVpnActive = vpn,
                        hostConfigured = false,
                        deepTutorApiOk = false,
                        deepTutorApiMs = null,
                        deepTutorWebOk = false,
                        obsidianBridgeOk = false,
                        obsidianBridgeMs = null,
                        summary = "尚未填写电脑 Tailscale IP（如 100.x.y.z）或局域网 IP",
                    ),
                )
                return@execute
            }

            val (apiOk, apiMs) = probeHttp(TailscaleBridgeProtocol.deepTutorApiHealthUrl(cfg))
            val (webOk, _) = probeHttp(TailscaleBridgeProtocol.deepTutorWebUrl(cfg))
            val (obsOk, obsMs) = probeHttp(TailscaleBridgeProtocol.obsidianHealthUrl(cfg), authToken = cfg.authToken)
            if (apiOk || webOk || obsOk) {
                YumaoPrefs.setLastTailscaleOnlineWallMs(app, System.currentTimeMillis())
            }
            val parts = ArrayList<String>()
            if (apiOk) parts.add("DeepTutor API (${apiMs}ms)")
            if (obsOk) parts.add("Obsidian 桥 (${obsMs}ms)")
            val msg = if (parts.isEmpty()) {
                "节点未连上：请确认电脑端已开启 Tailscale 与对应端口服务"
            } else {
                "已打通：" + parts.joinToString(" + ")
            }
            onResult(
                BridgeProbeResult(
                    tailscaleVpnActive = vpn,
                    hostConfigured = true,
                    deepTutorApiOk = apiOk,
                    deepTutorApiMs = apiMs,
                    deepTutorWebOk = webOk,
                    obsidianBridgeOk = obsOk,
                    obsidianBridgeMs = obsMs,
                    summary = msg,
                ),
            )
        }
    }

    fun autoSyncIfEnabled(context: Context) {
        val app = context.applicationContext ?: context
        val cfg = YumaoPrefs.tailscaleBridgeConfig(app)
        if (!cfg.autoSyncEnabled || TailscaleBridgeProtocol.normalizeHost(cfg.host).isEmpty()) return
        syncToObsidianPcAsync(app) { _, _ -> }
    }

    @Volatile private var lastResumeSyncAttemptMs: Long = 0L

    fun syncIfStaleOnResume(
        context: Context,
        minGapMs: Long = 25_000L,
        onSynced: (() -> Unit)? = null,
    ) {
        val app = context.applicationContext ?: context
        val cfg = YumaoPrefs.tailscaleBridgeConfig(app)
        if (!cfg.autoSyncEnabled || TailscaleBridgeProtocol.normalizeHost(cfg.host).isEmpty()) return
        val now = System.currentTimeMillis()
        if ((now - lastResumeSyncAttemptMs) < minGapMs) return
        lastResumeSyncAttemptMs = now
        syncToObsidianPcAsync(app) { ok, _ ->
            if (ok) onSynced?.invoke()
        }
    }

    fun syncToObsidianPcAsync(
        context: Context,
        onDone: (ok: Boolean, msg: String) -> Unit,
    ) {
        val app = context.applicationContext ?: context
        exec.execute {
            val cfg = resolveReachableBridgeConfigSync(app)
            val syncUrl = TailscaleBridgeProtocol.obsidianSyncUrl(cfg)
            if (syncUrl.isEmpty()) {
                val m = "未配置有效主机地址，无法同步到电脑端"
                YumaoPrefs.setLastBridgeSyncStatus(app, m)
                onDone(false, m)
                return@execute
            }

            val db = YumaoDb.get(app)
            val now = System.currentTimeMillis()
            val day = YumaoDb.todayKey(now)
            val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("Asia/Shanghai")
            }.format(Date(now))
            val c = db.activeCampaign()
            val todaySum = db.summarizeDays(1).firstOrNull()
            val usageLine = todaySum?.toBriefLine() ?: "今日尚无使用统计"
            val bankMin = YumaoPrefs.breakBankBalanceMin(app)
            val realLines = db.listOpenRealTasks(10).map { "[${it.dueLabel}] ${it.title} (起手: ${it.firstStep})" }
            val memLines = db.listMemories(limit = 8).filter { it.day == day || !it.resolved }
                .map { "[${it.kind}] ${it.title}：${it.content.take(80)}" }

            val dStats = db.summarizeDispatchLogs(days = 1)
            val dispatchSummaryLine = "触发${dStats.totalDispatched}次 · 履约${dStats.fulfillmentRatePct}% · 锁机${dStats.totalFocusMin}m"

            val md = run {
                val entries = db.listLifeLedgerByPrefix(day, limit = 80)
                if (entries.isNotEmpty()) {
                    LifeLedgerModels.buildDailyMarkdown(
                        day = day,
                        entries = entries,
                        usageSummary = todaySum,
                        liveMin = YumaoPrefs.todayLiveOnlineSec(app) / 60,
                        studyPackages = YumaoPrefs.studyToolPackages(app).toSet(),
                        utilityPackages = YumaoPrefs.lifeUtilityPackages(app).toSet(),
                        entertainmentPackages = YumaoPrefs.blacklistPackages(app).toSet(),
                        energyModeLabel = c.energyMode.label,
                    )
                } else {
                    TailscaleBridgeProtocol.buildObsidianDailyNoteMarkdown(
                        day = day,
                        campaignName = c.name,
                        task3d = c.task3dTitle,
                        usageLine = usageLine,
                        breakBankMin = bankMin,
                        openRealTasks = realLines,
                        recentMemories = memLines,
                        updatedIso = iso,
                        dispatchSummaryLine = dispatchSummaryLine,
                    )
                }
            }

            val logicalDay = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayLifecycleEngine.logicalDayKey(now)
            val phase = GeminiLiveProbe.resolveCurrentDayPhase(app, now)
            val nightShield = phase == io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayPhase.BEDTIME_SHIELD
            val focusRunning = YumaoPrefs.microBlockEndWallMs(app) > now

            val handoffMd = runCatching {
                val snap = LifeLedgerExporter.buildVaultDatabaseSnapshotSync(app)
                io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ObsidianVaultDatabaseEngine
                    .buildVaultDatabaseFiles(snap)
                    .firstOrNull { it.fileName == "最新交接卡.md" }
                    ?.markdown.orEmpty()
            }.getOrDefault("")

            val batch = runCatching { YumaoPrefs.freezeWalletBatch(app) }.getOrElse {
                onDone(false, "本地账本暂未保存，稍后重试")
                return@execute
            }
            val sentDeltaMin = batch.minutes
            val sentDeltaSeq = batch.seq
            val wrongSyncItems = runCatching {
                db.listQuizQuestionsPaged(mistakesOnly = true, limit = 20).first.map {
                    linkedMapOf<String, Any?>(
                        "id" to it.id,
                        "bankName" to it.bankName,
                        "topic" to it.topic,
                        "stem" to it.stem.take(500),
                        "options" to it.options,
                        "answer" to it.answer,
                        "analysis" to it.analysis.take(400),
                        "wrongCount" to it.wrongCount,
                    )
                }
            }.getOrDefault(emptyList<Any>())

            val capturePrefs = app.getSharedPreferences("yumao_capture_sync", Context.MODE_PRIVATE)
            val payload = AnchorJson.encode(
                linkedMapOf<String, Any?>(
                    "fsrs_ack_ids" to capturePrefs.getStringSet("stored_ids", emptySet()).orEmpty().toList(),
                    "day" to day,
                    "logical_day" to logicalDay,
                    "device_id" to (android.os.Build.MODEL ?: "android"),
                    "break_bank_delta_min" to sentDeltaMin,
                    "break_bank_delta_seq" to sentDeltaSeq,
                    "filename" to "Yumao_Sync_$day.md",
                    "markdown" to md,
                    "session_handoff_md" to handoffMd,
                    "break_bank_min" to bankMin,
                    "core_invested_min" to (todaySum?.coreInvestedMin ?: 0),
                    "day_phase" to phase.label,
                    "pinned_anchor_12" to YumaoPrefs.pinnedFocusAnchor12(app),
                    "live_online" to AnchorA11yService.latestLiveOnline,
                    "companion_enforced" to YumaoPrefs.companionEnforced(app),
                    "night_shield_active" to nightShield,
                    "focus_running" to focusRunning,
                    "active_pass_pkg" to YumaoPrefs.activeBreakPkg(app),
                    "active_pass_until_ms" to YumaoPrefs.tempUnfreezeUntilWallMs(app),
                    "phone_study_min" to (todaySum?.studyMin ?: 0),
                    "phone_ent_min" to (todaySum?.entertainmentMin ?: 0),
                    "phone_live_min" to (YumaoPrefs.todayLiveOnlineSec(app) / 60),
                    "quiz_bank_count" to runCatching { db.quizBankCount() }.getOrDefault(0),
                    "wrong_sync_items" to wrongSyncItems,
                    "recent_mistakes" to runCatching {
                        db.listQuizQuestionsPaged(mistakesOnly = true, limit = 12).first.map {
                            mapOf("id" to it.id, "topic" to it.topic, "stem" to it.stem.take(90), "wrongCount" to it.wrongCount)
                        }
                    }.getOrDefault(emptyList<Any>()),
                ),
            )

            val res = runCatching {
                val conn = (URL(syncUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 4_000
                    readTimeout = 6_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    if (cfg.authToken.isNotBlank()) {
                        setRequestProperty("X-Yumao-Token", cfg.authToken.trim())
                    }
                }
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val raw = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() }.orEmpty()
                conn.disconnect()
                if (code !in 200..299) {
                    false to "同步失败 HTTP $code: ${raw.take(100)}"
                } else {
                    val inbound = TailscaleBridgeProtocol.parseInboundSyncResponse(raw, now)
                    val storedIds = db.importCaptureCards(inbound.fsrsCards)
                    // Only acknowledge after a successful Android transaction, on the next sync.
                    capturePrefs.edit().putStringSet("stored_ids", storedIds).apply()
                    var bankSyncedNote: String? = null
                    val unifiedBank = inbound.unifiedBreakBank
                    if (unifiedBank != null) {
                        val ackSeq = if (inbound.ackedDeltaSeq > 0) inbound.ackedDeltaSeq else sentDeltaSeq
                        val mergedBal = YumaoPrefs.applyUnifiedBreakBankFromPc(app, unifiedBank, ackSeq, now)
                        bankSyncedNote = "单钱包 ${mergedBal}m"
                    }
                    val restState = inbound.restDayState
                    if (restState != null) {
                        YumaoPrefs.setSyncedRestDayState(app, restState, day, now)
                        if (restState.isRestDayToday) {
                            bankSyncedNote = listOfNotNull(bankSyncedNote, "周六休整日免锁").joinToString("·")
                        }
                    }
                    if (inbound.pcQuizTotal > 0) {
                        YumaoPrefs.setLastSyncedPcQuizId(app, YumaoPrefs.lastSyncedPcQuizId(app), inbound.pcQuizTotal)
                    }
                    YumaoPrefs.setLastPcWarmupDoneToday(app, inbound.warmupDoneToday, day)

                    var pushAdded = 0
                    if (inbound.queuedPushes.isNotEmpty()) {
                        YumaoPrefs.enqueueAiPushes(app, inbound.queuedPushes)
                        pushAdded = inbound.queuedPushes.size
                    }
                    var quizAdded = 0
                    if (inbound.quizItems.isNotEmpty()) {
                        db.upsertQuizQuestions("cross_device_sync", inbound.quizItems)
                        quizAdded = inbound.quizItems.size
                    }
                    var pcNote: String? = null
                    val pc = inbound.pcActivity
                    if (pc != null) {
                        YumaoPrefs.savePcActivitySnapshot(app, pc)
                        pcNote = "PC 正事 ${pc.workMinutes.toInt()}m/娱乐 ${pc.entertainmentMinutes.toInt()}m"
                    }
                    YumaoPrefs.setLastDeepTutorOnline(app, inbound.deepTutorOnline)
                    if (inbound.vaultBriefLine.isNotBlank()) {
                        YumaoPrefs.setLastPcVaultBrief(app, inbound.vaultBriefLine)
                    }
                    if (inbound.vaultInterrogationCardsJson.isNotBlank()) {
                        YumaoPrefs.setCachedVaultCardsJson(app, inbound.vaultInterrogationCardsJson)
                    }

                    var sliceAdded = 0
                    if (inbound.planSlices.isNotEmpty()) {
                        val existing = db.listPlanSlices(day)
                        val replaceAll = inbound.planSlices.any { it.replaceToday }
                        val baseList = if (replaceAll) emptyList() else existing
                        val baseOrder = (baseList.maxOfOrNull { it.orderIndex } ?: -1) + 1
                        val newRows = inbound.planSlices.mapIndexed { idx, sl ->
                            PlanSliceRow(
                                id = "sl_pc_${now.toString(36)}_$idx",
                                day = day,
                                title = sl.title,
                                durationMin = sl.durationMin,
                                workProfileCode = WorkProfile.GENERAL_STUDY.code,
                                status = "open",
                                orderIndex = baseOrder + idx,
                                createdAt = now + idx,
                            )
                        }
                        db.replaceTodaySlices((baseList + newRows).mapIndexed { i, r -> r.copy(orderIndex = i) }, day)
                        val newAnchor = inbound.planSlices.firstOrNull { it.focusAnchor12.isNotBlank() }?.focusAnchor12
                            ?: inbound.planSlices.first().title.take(12)
                        YumaoPrefs.setPinnedFocusAnchor12(app, newAnchor)
                        sliceAdded = newRows.size
                    }

                    var passNote: String? = null
                    val bp = inbound.breakPass
                    if (bp != null) {
                        YumaoPrefs.setMandatoryTakeoverPending(app, false)
                        YumaoPrefs.clearEscalationState(app, now)
                        MicroBlockService.stop(app)
                        if (bp.appQuery.equals("ALL_EVENING", ignoreCase = true) || bp.appQuery == "*") {
                            val until = now + bp.minutes * 60_000L
                            YumaoPrefs.setTempUnfreezeUntilWallMs(app, until)
                            YumaoPrefs.setActiveBreakDeclaration(app, "*", "晚间整块无罪放风", bp.reason, now)
                            YumaoPrefs.setActivePassType(app, "entertainment")
                            RefreezeAlarmReceiver.scheduleRefreezeAlarm(app, until)
                            EntertainmentFreezeController.tempUnfreezeForMinutes(app, bp.minutes, bp.reason)
                            passNote = "已全放行 ${bp.minutes}m"
                        } else {
                            val matchedPkg = matchBlacklistPkg(app, bp.appQuery)
                            if (matchedPkg.isNotEmpty()) {
                                EntertainmentFreezeController.grantTimedPassForApp(
                                    app, matchedPkg, bp.appQuery, bp.minutes, "entertainment", bp.reason,
                                )
                                passNote = "已单放行 ${bp.appQuery} ${bp.minutes}m"
                            } else {
                                val until = now + bp.minutes * 60_000L
                                YumaoPrefs.setTempUnfreezeUntilWallMs(app, until)
                                YumaoPrefs.setActiveBreakDeclaration(app, "*", bp.appQuery, bp.reason, now)
                                RefreezeAlarmReceiver.scheduleRefreezeAlarm(app, until)
                                EntertainmentFreezeController.tempUnfreezeForMinutes(app, bp.minutes, bp.reason)
                                passNote = "已全放行 ${bp.minutes}m"
                            }
                        }
                    }

                    var verdictNote: String? = null
                    if (inbound.verdictAcks.isNotEmpty()) {
                        val shanghaiCal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply {
                            timeInMillis = now
                        }
                        val period = if (shanghaiCal.get(Calendar.HOUR_OF_DAY) < 14) "am" else "pm"
                        var passedSlots = 0
                        inbound.verdictAcks.forEach { ack ->
                            if (ack.passed && ack.awardVerifySlot) {
                                val activeSliceId = YumaoPrefs.activeFocusSliceId(app)
                                val settledAt = System.currentTimeMillis()
                                if (!YumaoPrefs.consumeStudyChallenge(app, ack.challengeCode, activeSliceId, settledAt)) {
                                    RefreezeAlarmReceiver.postNotification(app, 9221,
                                        "审核意见已收到 · 无法匹配当前任务，未结算", ack.reason)
                                    return@forEach
                                }
                                val credited = YumaoPrefs.creditStudy(app, ack.bonusBankMin, settledAt).second
                                passedSlots += 1
                                db.recordVerificationUnit(
                                    period = period,
                                    noteText = "[@BrainOS 远程硬验收] ${ack.reason}",
                                    screenshotUri = "",
                                    screenshotHash = "mcp_${now.toString(36)}_$passedSlots",
                                    unitMinutes = 10,
                                    bankAwardMin = credited, nowWallMs = settledAt,
                                )
                                if (credited > 0) YumaoPrefs.addTodayEarnedTokenMin(app, YumaoDb.todayKey(settledAt), credited)
                                if (activeSliceId.isNotBlank()) db.markPlanSliceDone(activeSliceId, true)
                                if (YumaoPrefs.activeFocusSliceId(app) == activeSliceId) {
                                    YumaoPrefs.advanceActiveHorizonSlots(app, deltaSlots = 1, newBreakpoint10s = ack.reason.take(48))
                                    YumaoPrefs.setActiveFocusSliceId(app, "")
                                    YumaoPrefs.setActiveFocusSliceStarNodeId(app, "")
                                    YumaoPrefs.setActiveSliceProofSpec(app, "")
                                    YumaoPrefs.setPendingVerifyRequired(app, false)
                                    YumaoPrefs.setPendingVerifyRewardMin(app, 0)
                                    MicroBlockService.stop(app)
                                    if (ack.nextAnchor12.isNotBlank()) YumaoPrefs.setPinnedFocusAnchor12(app, ack.nextAnchor12)
                                    YumaoPrefs.setMandatoryTakeoverPending(app, false)
                                    YumaoPrefs.clearEscalationState(app, now)
                                }
                                RefreezeAlarmReceiver.cancelEscalationTick(app)
                                ArbiterRuntimeCache.invalidateAndRefreshAsync(app)
                                db.logDispatchEvent(
                                    channel = "gemini_mcp_remote_verify",
                                    target = ack.reason.take(36),
                                    outcome = DispatchOutcome.COMPLETED,
                                    durationSec = 600,
                                    bankDeltaMin = credited,
                                    verdictText = ack.reason,
                                    nowWallMs = now,
                                )
                                WindowOverlayGuard.showOrUpdateCapsule(app)
                                RefreezeAlarmReceiver.postNotification(
                                    app,
                                    9220,
                                    "✅ Gemini @BrainOS 远程硬验收通关！",
                                    "+1 验收槽 +${credited}m 放风存款 · ${ack.reason}",
                                )
                            } else if (!ack.passed) {
                                db.logDispatchEvent(
                                    channel = "gemini_mcp_remote_verify",
                                    target = ack.reason.take(36),
                                    outcome = DispatchOutcome.PENALIZED,
                                    durationSec = 0,
                                    bankDeltaMin = 0,
                                    verdictText = ack.reason,
                                    nowWallMs = now,
                                )
                                RefreezeAlarmReceiver.postNotification(
                                    app,
                                    9221,
                                    "❌ Gemini @BrainOS 验收打回",
                                    ack.reason,
                                )
                            }
                        }
                        if (passedSlots > 0) {
                            verdictNote = "远程过关 $passedSlots 槽"
                        }
                    }

                    val ft = inbound.forceTakeover
                    var takeoverNote: String? = null
                    if (ft != null) {
                        if (ft.anchor12.isNotBlank()) {
                            YumaoPrefs.setPinnedFocusAnchor12(app, ft.anchor12)
                        }
                        YumaoPrefs.setMandatoryTakeoverPending(app, true)
                        db.logDispatchEvent(
                            channel = "gemini_mcp_force_takeover",
                            target = ft.reason.take(36),
                            outcome = DispatchOutcome.LOCKED_IN,
                            durationSec = 0,
                            bankDeltaMin = 0,
                            verdictText = ft.reason,
                            nowWallMs = now,
                        )
                        FocusSanctuaryActivity.launchMandatoryTakeover(
                            app,
                            stageLevel = 2,
                            reason = "Gemini @BrainOS 远程拉回：${ft.reason}",
                        )
                        takeoverNote = "已远程拉回圣殿"
                    }

                    val extras = listOfNotNull(
                        bankSyncedNote,
                        if (sliceAdded > 0) "收到 $sliceAdded 条切片" else null,
                        passNote,
                        verdictNote,
                        takeoverNote,
                        if (pushAdded > 0) "带回 $pushAdded 张活弹窗" else null,
                        if (quizAdded > 0) "导入 $quizAdded 道同步题" else null,
                        pcNote,
                    ).joinToString(" · ")
                    val summary = if (extras.isNotEmpty()) "${inbound.serverMessage}（$extras）" else inbound.serverMessage
                    YumaoPrefs.setLastBridgeSyncWallMs(app, now)
                    YumaoPrefs.setLastTailscaleOnlineWallMs(app, now)
                    true to summary
                }
            }.getOrElse { t ->
                false to "连接失败：${t.message?.take(80) ?: t.javaClass.simpleName}"
            }

            YumaoPrefs.setLastBridgeSyncStatus(app, res.second)
            onDone(res.first, res.second)
        }
    }

    fun openDeepTutorInBrowser(context: Context): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        val cfg = YumaoPrefs.tailscaleBridgeConfig(app)
        val url = TailscaleBridgeProtocol.deepTutorWebUrl(cfg)
        if (url.isEmpty()) return false to "请先填写电脑 Funnel 域名、Tailscale IP 或局域网地址"
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            app.startActivity(intent)
            true to "正在浏览器打开电脑 DeepTutor：$url"
        }.getOrElse { t ->
            false to "打开失败：${t.message}"
        }
    }

    fun openPcDashboardInBrowser(context: Context): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        val cfg = YumaoPrefs.tailscaleBridgeConfig(app)
        val url = TailscaleBridgeProtocol.pcDashboardUrl(cfg)
        if (url.isEmpty()) return false to "请先配置电脑 Funnel 域名或 IP"
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            app.startActivity(intent)
            true to "正在打开 PC 瓷釉协同驾驶舱"
        }.getOrElse { t ->
            false to "打开失败：${t.message}"
        }
    }

    private fun matchBlacklistPkg(app: Context, query: String): String {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return ""
        val bl = YumaoPrefs.blacklistPackages(app)
        bl.firstOrNull { it.equals(q, ignoreCase = true) }?.let { return it }
        if (q.contains("b站") || q.contains("哔哩") || q.contains("bili")) {
            bl.firstOrNull { it.contains("bili", ignoreCase = true) }?.let { return it }
            return "tv.danmaku.bili"
        }
        if (q.contains("抖音") || q.contains("douyin")) {
            bl.firstOrNull { it.contains("aweme", ignoreCase = true) }?.let { return it }
            return "com.ss.android.ugc.aweme"
        }
        val pm = app.packageManager
        for (pkg in bl) {
            val lbl = runCatching {
                @Suppress("DEPRECATION")
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString().lowercase()
            }.getOrDefault("")
            if (lbl.contains(q) || pkg.lowercase().contains(q)) return pkg
        }
        return ""
    }

    private fun probeHttp(urlStr: String, timeoutMs: Int = 3_000, authToken: String = ""): Pair<Boolean, Int?> {
        if (urlStr.isEmpty()) return false to null
        val start = System.currentTimeMillis()
        return runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                val tok = authToken.trim()
                if (tok.isNotEmpty()) {
                    setRequestProperty("X-Yumao-Token", tok)
                    setRequestProperty("Authorization", "Bearer $tok")
                }
            }
            val code = conn.responseCode
            conn.disconnect()
            val ms = (System.currentTimeMillis() - start).toInt().coerceAtLeast(1)
            (code in 200..299) to ms
        }.getOrDefault(false to null)
    }

    @Volatile private var sseRunning = false
    @Volatile private var sseEndpointKey = ""
    @Volatile private var sseThread: Thread? = null
    @Volatile private var sseConnected = false
    @Volatile private var sseLastConnectedWallMs = 0L

    fun isSseConnected(): Boolean = sseConnected

    fun lastSseConnectedWallMs(): Long = sseLastConnectedWallMs

    /**
     * Immediately interrupts any SSE reconnect backoff sleep (without killing the loop)
     * and triggers a fast PC sync when network connectivity returns or user resumes.
     */
    fun wakeSseAndSync(context: Context) {
        val app = context.applicationContext ?: context
        if (!sseRunning) {
            ensureSseStreamRunning(app)
        } else if (!sseConnected) {
            runCatching { sseThread?.interrupt() }
        }
        syncIfStaleOnResume(app, minGapMs = 8_000L)
    }

    /**
     * ntfy-style lightweight SSE listener so PC pushes/slices/drills wake phone within ~1s.
     */
    fun ensureSseStreamRunning(context: Context) {
        val app = context.applicationContext ?: context
        val cfg = YumaoPrefs.tailscaleBridgeConfig(app)
        val url = TailscaleBridgeProtocol.obsidianStreamUrl(cfg)
        val tok = cfg.authToken.trim()
        if (url.isEmpty() || tok.isEmpty()) return
        val key = "$url|$tok"
        if (sseRunning && sseEndpointKey == key && sseThread?.isAlive == true) return
        sseEndpointKey = key
        if (sseRunning && sseThread?.isAlive == true) return
        sseRunning = true
        val th = Thread({
            var backoffMs = 5_000L
            while (sseRunning) {
                val curCfg = YumaoPrefs.tailscaleBridgeConfig(app)
                val curUrl = TailscaleBridgeProtocol.obsidianStreamUrl(curCfg)
                val curTok = curCfg.authToken.trim()
                if (curUrl.isEmpty() || curTok.isEmpty()) {
                    sseConnected = false
                    sseRunning = false
                    break
                }
                sseEndpointKey = "$curUrl|$curTok"
                var conn: HttpURLConnection? = null
                try {
                    conn = (URL(curUrl).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 5_000
                        readTimeout = 35_000
                        setRequestProperty("Accept", "text/event-stream")
                        setRequestProperty("X-Yumao-Token", curTok)
                    }
                    val code = conn.responseCode
                    if (code in 200..299) {
                        backoffMs = 5_000L
                        sseConnected = true
                        sseLastConnectedWallMs = System.currentTimeMillis()
                        BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { br ->
                            var eventType = ""
                            while (sseRunning) {
                                val line = br.readLine() ?: break
                                if (line.startsWith("event:")) {
                                    eventType = line.removePrefix("event:").trim()
                                } else if (line.startsWith("data:") && (eventType == "outbound_ready" || eventType == "vault_updated" || eventType == "bank_updated")) {
                                    syncToObsidianPcAsync(app) { _, _ -> }
                                } else if (line.isEmpty()) {
                                    eventType = ""
                                }
                            }
                        }
                    }
                } catch (_: Throwable) {
                    // Reconnect silently with capped backoff
                } finally {
                    sseConnected = false
                    runCatching { conn?.disconnect() }
                }
                if (!sseRunning) break
                try {
                    Thread.sleep(backoffMs)
                    backoffMs = (backoffMs * 2L).coerceAtMost(60_000L)
                } catch (_: InterruptedException) {
                    // Interrupted while still running means wakeSseAndSync() requested immediate reconnect
                    Thread.interrupted()
                    if (!sseRunning) break
                    backoffMs = 3_000L
                }
            }
            sseConnected = false
        }, "YumaoSseListener").apply {
            isDaemon = true
            start()
        }
        sseThread = th
    }

    /**
     * V23.0 Zero-friction 1-tap pairing & full-stack linkup:
     * 1) Parses clipboard triad OR probes saved Funnel/Tailscale `:8765`
     * 2) On HTTP 200, automatically starts SSE listener, applies PC Agent2API preset if key is blank,
     *    prefetches 15 thinking drills in background, and runs immediate sync.
     */
    fun autoDiscoverAndPairPcAsync(
        context: Context,
        clipboardRaw: String = "",
        onResult: (Boolean, String) -> Unit,
    ) {
        val app = context.applicationContext ?: context
        exec.execute {
            val curCfg = YumaoPrefs.tailscaleBridgeConfig(app)
            val parsed = if (clipboardRaw.isNotBlank()) {
                TailscaleBridgeProtocol.parseQuickPairingInput(clipboardRaw, curCfg.host, curCfg.obsidianBridgePort)
            } else null

            val candidateCfg = if (parsed != null && (parsed.matchedTriadOrUrl || parsed.token.isNotBlank())) {
                curCfg.copy(
                    host = parsed.host,
                    obsidianBridgePort = parsed.port,
                    authToken = parsed.token.ifBlank { curCfg.authToken },
                )
            } else {
                curCfg
            }
            val healthUrl = TailscaleBridgeProtocol.obsidianHealthUrl(candidateCfg)
            if (healthUrl.isEmpty()) {
                onResult(false, "请先在电脑中枢点「复制配对三元组」或填入电脑 Funnel/Tailscale 地址")
                return@execute
            }
            val (ok, ms) = probeHttp(healthUrl, authToken = candidateCfg.authToken)
            if (!ok) {
                onResult(false, "PC 中枢未连上 ($healthUrl)，请确认电脑已启动 BrainOS :8765 与 Funnel")
                return@execute
            }
            val finalCfg = candidateCfg.copy(autoSyncEnabled = true)
            YumaoPrefs.saveTailscaleBridgeConfig(app, finalCfg)
            YumaoPrefs.setLastTailscaleOnlineWallMs(app, System.currentTimeMillis())

            // Chain 1: Activate SSE stream
            ensureSseStreamRunning(app)

            // Chain 2: Auto-apply PC Agent2API relay (/api/ai matches brain-mcp server.py)
            var apiMsg = ""
            if (YumaoPrefs.apiKey(app).isBlank() || YumaoPrefs.apiBaseUrl(app).contains("/api/a2a")) {
                val baseRelay = if (finalCfg.obsidianBridgePort == 443 || finalCfg.host.endsWith(".ts.net", true)) {
                    "https://${TailscaleBridgeProtocol.normalizeHost(finalCfg.host)}/api/ai"
                } else {
                    "http://${TailscaleBridgeProtocol.normalizeHost(finalCfg.host)}:${finalCfg.obsidianBridgePort}/api/ai"
                }
                YumaoPrefs.saveApiConfig(
                    app,
                    baseRelay,
                    finalCfg.authToken.ifBlank { "brainos-relay" },
                    YumaoPrefs.apiModel(app).ifBlank { "gemini-3-flash" },
                )
                YumaoPrefs.setApiFallbackModel(app, "DeepSeek-V4-Pro")
                apiMsg = " + 自动接通 PC Agent2API (/api/ai)"
            }

            // Chain 3: Background prefetch 15 thinking drills + auto-sync PC curated quiz bank (1,072+)
            YumaoApiAgent.prefetchThinkingDrillsIfNeededAsync(app)
            maybeAutoSyncQuizBankIfNeeded(app)

            // Chain 4: Immediate sync
            syncToObsidianPcAsync(app) { syncOk, syncMsg ->
                val msg = if (syncOk) {
                    "全链路配对成功 (${ms}ms) · SSE 已连$apiMsg + 题池后台补齐中"
                } else {
                    "健康探针通 (${ms}ms) 但同步提示：$syncMsg"
                }
                onResult(true, msg)
            }
        }
    }

    /**
     * V24.0.0 4-Light Cross-Device Diagnostics:
     * Tests 1) /health reachability, 2) /api/sync Token auth (200 vs 401), 3) SSE stream status, 4) /api/ai/models relay.
     * Falls back automatically across Funnel HTTPS (:443) and Tailscale IP (:8765) to diagnose VPN vs Server issues clearly.
     */
    fun probeFullStackDiagnosticsAsync(
        context: Context,
        onResult: (Map<String, Any?>) -> Unit,
    ) {
        val app = context.applicationContext ?: context
        exec.execute {
            val savedCfg = YumaoPrefs.tailscaleBridgeConfig(app)
            val candidates = buildList {
                if (TailscaleBridgeProtocol.normalizeHost(savedCfg.host).isNotEmpty()) add(savedCfg)
                val funnelDefault = savedCfg.copy(host = "laptop-hanac4q6.tailc51dda.ts.net", obsidianBridgePort = 443)
                if (funnelDefault != savedCfg) add(funnelDefault)
                val vpnDirect = savedCfg.copy(host = "100.77.226.124", obsidianBridgePort = 8765)
                if (vpnDirect != savedCfg) add(vpnDirect)
            }
            var activeCfg = savedCfg
            var bridgeOk = false
            var bridgeMs: Int? = null
            var bridgeNote = "未找到可达 PC 中枢（请确认电脑 BrainOS 与 Funnel 在线）"
            for (cand in candidates) {
                val (ok, ms) = probeHttp(TailscaleBridgeProtocol.obsidianHealthUrl(cand), authToken = cand.authToken)
                if (ok) {
                    activeCfg = cand
                    bridgeOk = true
                    bridgeMs = ms
                    bridgeNote = "${cand.host}:${cand.obsidianBridgePort} 可达 (${ms}ms)"
                    if (cand.host != savedCfg.host || cand.obsidianBridgePort != savedCfg.obsidianBridgePort) {
                        YumaoPrefs.saveTailscaleBridgeConfig(app, cand)
                    }
                    break
                }
            }

            val tok = activeCfg.authToken.trim()
            var authOk = false
            var authNote = if (tok.isEmpty()) "缺少 X-Yumao-Token（请从电脑 复制/粘贴密钥）" else "待验签"
            if (bridgeOk && tok.isNotEmpty()) {
                val syncUrl = TailscaleBridgeProtocol.obsidianSyncUrl(activeCfg)
                val testBody = AnchorJson.encode(mapOf("day" to YumaoDb.todayKey(), "dry_ping" to true))
                runCatching {
                    val conn = (URL(syncUrl).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 4_000
                        readTimeout = 4_000
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                        setRequestProperty("X-Yumao-Token", tok)
                    }
                    OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(testBody) }
                    val code = conn.responseCode
                    conn.disconnect()
                    when (code) {
                        in 200..299 -> {
                            authOk = true
                            authNote = "密钥验签通过 (HTTP $code)"
                            ensureSseStreamRunning(app)
                        }
                        401, 403 -> authNote = "密钥不匹配 (HTTP $code)：请核对电脑 secret.key"
                        else -> authNote = "同步返回 HTTP $code"
                    }
                }.onFailure { authNote = "同步异常：${it.message?.take(48)}" }
            }

            val sseOk = isSseConnected()
            val sseNote = when {
                sseOk -> "SSE 长连接实时在线"
                authOk -> "SSE 重连中（1~3 秒内就绪）"
                else -> "待 Token 验证后自动拉起"
            }

            var aiRelayOk = false
            var aiRelayNote = "待测试 /api/ai/models"
            if (bridgeOk && tok.isNotEmpty()) {
                val modelsUrl = if (activeCfg.obsidianBridgePort == 443 || activeCfg.host.endsWith(".ts.net", true)) {
                    "https://${TailscaleBridgeProtocol.normalizeHost(activeCfg.host)}/api/ai/models"
                } else {
                    "http://${TailscaleBridgeProtocol.normalizeHost(activeCfg.host)}:${activeCfg.obsidianBridgePort}/api/ai/models"
                }
                runCatching {
                    val conn = (URL(modelsUrl).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 4_000
                        readTimeout = 5_000
                        setRequestProperty("Authorization", "Bearer $tok")
                    }
                    val code = conn.responseCode
                    val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)
                        ?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() }.orEmpty()
                    conn.disconnect()
                    if (code in 200..299) {
                        val parsed = AnchorJson.parse(raw) as? Map<*, *>
                        val cnt = (parsed?.get("data") as? List<*>)?.size ?: 0
                        aiRelayOk = true
                        aiRelayNote = "Agent2API /api/ai 通 ($cnt 模型)"
                    } else {
                        aiRelayNote = "Agent2API 返回 HTTP $code"
                    }
                }.onFailure { aiRelayNote = "Agent2API 请求失败：${it.message?.take(42)}" }
            }

            onResult(
                linkedMapOf(
                    "bridgeOk" to bridgeOk,
                    "bridgeNote" to bridgeNote,
                    "bridgeMs" to (bridgeMs ?: 0),
                    "authOk" to authOk,
                    "authNote" to authNote,
                    "sseOk" to sseOk,
                    "sseNote" to sseNote,
                    "aiRelayOk" to aiRelayOk,
                    "aiRelayNote" to aiRelayNote,
                    "activeHost" to activeCfg.host,
                    "activePort" to activeCfg.obsidianBridgePort,
                    "vpnActive" to hasVpnTransport(app),
                ),
            )
        }
    }

    fun syncFullQuizBankFromPcAsync(
        context: Context,
        resetCursor: Boolean = false,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
        onDone: (Boolean, String) -> Unit,
    ) {
        val app = context.applicationContext ?: context
        exec.execute {
            val cfg = YumaoPrefs.tailscaleBridgeConfig(app)
            if (cfg.host.isBlank()) {
                onDone(false, "请先配好 PC Tailscale/Funnel 地址与 Token")
                return@execute
            }
            val db = YumaoDb.get(app)
            var sinceId = if (resetCursor) 0 else YumaoPrefs.lastSyncedPcQuizId(app)
            var totalImported = 0
            var totalOnPc = YumaoPrefs.lastKnownPcQuizTotal(app)
            var pages = 0
            var errMsg = ""

            while (pages < 12) {
                val url = TailscaleBridgeProtocol.quizSyncUrl(cfg, sinceId, 300)
                if (url.isEmpty()) {
                    errMsg = "PC 地址无效"
                    break
                }
                val batchRes = runCatching {
                    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 5_000
                        readTimeout = 10_000
                        if (cfg.authToken.isNotBlank()) {
                            setRequestProperty("X-Yumao-Token", cfg.authToken.trim())
                            setRequestProperty("Authorization", "Bearer ${cfg.authToken.trim()}")
                        }
                    }
                    val code = conn.responseCode
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val raw = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() }.orEmpty()
                    conn.disconnect()
                    if (code !in 200..299) {
                        errMsg = "拉取题库失败 HTTP $code"
                        null
                    } else {
                        TailscaleBridgeProtocol.parseQuizSyncBatch(raw)
                    }
                }.getOrElse { t ->
                    errMsg = "连接失败：${t.message?.take(60)}"
                    null
                } ?: break

                if (!batchRes.ok) {
                    errMsg = batchRes.message.ifBlank { "PC 返回 ok=false" }
                    break
                }
                if (batchRes.total > 0) totalOnPc = batchRes.total
                if (batchRes.items.isNotEmpty()) {
                    db.upsertQuizQuestions("pc_curated_v26", batchRes.items)
                    totalImported += batchRes.items.size
                }
                if (batchRes.nextSinceId > sinceId) {
                    sinceId = batchRes.nextSinceId
                    YumaoPrefs.setLastSyncedPcQuizId(app, sinceId, totalOnPc)
                }
                onProgress(totalImported, totalOnPc.coerceAtLeast(db.quizBankCount()))
                pages += 1
                if (!batchRes.hasMore || batchRes.items.isEmpty()) break
            }

            if (errMsg.isNotEmpty()) {
                onDone(false, errMsg)
            } else if (totalImported == 0 && totalOnPc > db.quizBankCount() && !resetCursor) {
                syncFullQuizBankFromPcAsync(app, resetCursor = true, onProgress = onProgress, onDone = onDone)
            } else {
                val localTotal = db.quizBankCount()
                val msg = if (totalImported > 0) {
                    "✓ 已从电脑同步 $totalImported 道真题（本地共 $localTotal 题 / PC $totalOnPc 题）"
                } else {
                    "✓ 本地题库已与电脑 $totalOnPc 题保持最新（共 $localTotal 题）"
                }
                onDone(true, msg)
            }
        }
    }

    /**
     * Unified authenticated JSON POST helper for PC BrainOS / YumaoBridge endpoints.
     * Returns `(httpStatusCode, responseBodyOrError)` (`0` when unconfigured or network failure).
     */
    fun postBridgeJsonSync(
        context: Context,
        path: String,
        payload: Map<String, Any?>,
        connectTimeoutMs: Int = 5_000,
        readTimeoutMs: Int = 7_000,
    ): Pair<Int, String> {
        val app = context.applicationContext ?: context
        val cfg = resolveReachableBridgeConfigSync(app)
        val tok = cfg.authToken.trim()
        val endpoint = TailscaleBridgeProtocol.bridgeEndpointUrl(cfg, path, preferHttpsForTsNet = true)
        if (endpoint.isEmpty() || tok.isEmpty()) {
            return 0 to "未配置电脑中枢配对信息"
        }
        return runCatching {
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("X-Yumao-Token", tok)
            }
            val raw = AnchorJson.encode(payload)
            conn.outputStream.use { it.write(raw.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            code to text
        }.getOrElse { t -> 0 to (t.message ?: "network error") }
    }
}
