package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LifeLedgerModels
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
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

    fun hasVpnTransport(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        @Suppress("DEPRECATION")
        cm.allNetworks.any { n -> cm.getNetworkCapabilities(n)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true }
    }.getOrDefault(false)

    fun probeNodesAsync(context: Context, onResult: (BridgeProbeResult) -> Unit) {
        val app = context.applicationContext ?: context
        exec.execute {
            val cfg = YumaoPrefs.tailscaleBridgeConfig(app)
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
            val (obsOk, obsMs) = probeHttp(TailscaleBridgeProtocol.obsidianHealthUrl(cfg))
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

    fun syncToObsidianPcAsync(
        context: Context,
        onDone: (ok: Boolean, msg: String) -> Unit,
    ) {
        val app = context.applicationContext ?: context
        exec.execute {
            val cfg = YumaoPrefs.tailscaleBridgeConfig(app)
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

            val payload = AnchorJson.encode(
                linkedMapOf<String, Any?>(
                    "day" to day,
                    "logical_day" to logicalDay,
                    "filename" to "Yumao_Sync_$day.md",
                    "markdown" to md,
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
                    val extras = listOfNotNull(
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
        if (url.isEmpty()) return false to "请先填写电脑 Tailscale IP 或局域网地址"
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

    private fun probeHttp(urlStr: String): Pair<Boolean, Int?> {
        if (urlStr.isEmpty()) return false to null
        val start = System.currentTimeMillis()
        return runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = 3_000
                readTimeout = 3_000
            }
            val code = conn.responseCode
            conn.disconnect()
            val ms = (System.currentTimeMillis() - start).toInt().coerceAtLeast(1)
            (code in 100..499) to ms
        }.getOrDefault(false to null)
    }
}
