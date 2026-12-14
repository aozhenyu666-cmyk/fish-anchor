package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.ClipboardManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiLiveDetector
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiLiveReport
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiTriggerContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiTriggerPacketEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiTriggerScenario
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiUsageSnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PackageProbeInfo
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.Executors

/**
 * Runtime inspector for Gemini App / Google Live Host / VPN & reachability / UsageStats / Audio channel.
 */
object GeminiLiveProbe {
    private val exec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoGeminiProbe").apply { isDaemon = true }
    }

    fun collectSnapshotSync(context: Context): GeminiLiveReport =
        buildReport(context.applicationContext ?: context, reachabilityOk = null, latencyMs = null, reachNote = "未触发网络探测")

    fun probeAsync(
        context: Context,
        testReachability: Boolean = true,
        onResult: (GeminiLiveReport) -> Unit,
    ) {
        val app = context.applicationContext ?: context
        exec.execute {
            val (reachOk, latencyMs, reachNote) = if (testReachability) {
                probeEndpointReachability()
            } else {
                Triple(null, null, "已跳过联网测试")
            }
            onResult(buildReport(app, reachOk, latencyMs, reachNote))
        }
    }

    fun launchGeminiApp(context: Context, copyBriefFirst: Boolean): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        if (copyBriefFirst) {
            return copyContextAndLaunchGemini(app, extraScenario = "常规统筹对齐")
        }
        val pm = app.packageManager
        val intent = pm.getLaunchIntentForPackage(ProtectedAppPolicy.GEMINI_PACKAGE)
            ?: pm.getLaunchIntentForPackage(ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE)
        return if (intent != null) {
            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { app.startActivity(intent) }
            true to "已直接打开 Gemini App"
        } else {
            false to "未检测到已安装的 Gemini / Google 应用"
        }
    }

    fun resolveCurrentDayPhase(app: Context, nowMs: Long = System.currentTimeMillis()): io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayPhase {
        if (YumaoPrefs.isForceStudyOverrideActive(app, nowMs)) {
            return io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayPhase.ACTIVE_FLOW
        }
        val tz = TimeZone.getTimeZone("Asia/Shanghai")
        val cal = Calendar.getInstance(tz).apply { timeInMillis = nowMs }
        val logicalDay = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayLifecycleEngine.logicalDayKey(nowMs)
        return io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayLifecycleEngine.resolveDayPhase(
            hourOfDay = cal.get(Calendar.HOUR_OF_DAY),
            minuteOfHour = cal.get(Calendar.MINUTE),
            morningIgnitedToday = YumaoPrefs.morningIgnitedLogicalDay(app) == logicalDay,
            middayRecalibratedToday = YumaoPrefs.middayRecalibratedLogicalDay(app) == logicalDay,
            eveningWrappedToday = YumaoPrefs.eveningWrappedLogicalDay(app) == logicalDay,
        )
    }

    fun resolveLiveEvaluationSync(
        app: Context,
        frontPackage: String? = AnchorA11yService.latestFrontPackage,
        nowMs: Long = System.currentTimeMillis(),
    ): Pair<HardwareLiveSignals, io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveStateEvaluation> {
        val hw = AnchorLiveSignalSensor.collectCachedFast(app)
        val liveOn = hw.effectiveMicOrVoice || hw.effectiveScreenShare || hw.effectiveCamera ||
            AnchorA11yService.latestGuidedVisionOverlay || AnchorA11yService.latestGeminiFullscreenLiveUi
        val phase = resolveCurrentDayPhase(app, nowMs)
        val eval = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayLifecycleEngine.evaluateLiveFrameworkState(
            liveSignalOnline = liveOn,
            frontPackage = frontPackage,
            dayPhase = phase,
            playingMediaPkg = hw.playingMediaPkg,
            playingMediaTitle = hw.playingMediaTitle,
            audioMediaActive = hw.mediaAudioActive,
            inPhoneCall = hw.inPhoneCall,
            studyWorkPackages = YumaoPrefs.studyToolPackages(app),
            activePassPkg = YumaoPrefs.activeBreakPkg(app),
            activePassUntilMs = YumaoPrefs.tempUnfreezeUntilWallMs(app),
            manualYieldUntilMs = YumaoPrefs.manualYieldUntilWallMs(app),
            lastMediaYieldMs = YumaoPrefs.lastMediaYieldMs(app),
            nowMs = nowMs,
        )
        if (eval.mediaYieldActiveNow) {
            YumaoPrefs.setLastMediaYieldMs(app, nowMs)
        }
        return hw to eval
    }

    fun buildObjectiveDispatchBrief(
        context: Context,
        extraScenario: String = "",
        nowMs: Long = System.currentTimeMillis(),
    ): String {
        val app = context.applicationContext ?: context
        val db = YumaoDb.get(app)
        val logicalDay = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayLifecycleEngine.logicalDayKey(nowMs)
        val phase = resolveCurrentDayPhase(app, nowMs)
        val camp = db.activeCampaign()
        val usage = db.summarizeDays(1).firstOrNull()
        val studyMin = usage?.studyMin ?: 0
        val aiMin = usage?.aiMin ?: 0
        val greyMin = usage?.effectiveGreyZoneMin ?: 0
        val entMin = usage?.entertainmentMin ?: 0
        val liveMin = YumaoPrefs.todayLiveOnlineSec(app) / 60
        val anchor = YumaoPrefs.pinnedFocusAnchor12(app).ifBlank { camp.tomorrowFirstStep.take(12) }.ifBlank { "待定" }
        val recentDecisions = YumaoPrefs.recentGeminiDecisionSummaries(app).joinToString("；").ifBlank { "今日首轮" }
        val liveAudit = YumaoPrefs.lastLiveAuditBriefNote(app).trim()
        val scenarioLine = extraScenario.trim().take(80).ifBlank { "常规调度对齐" }
        val unlockCount = runCatching { UsageStatsCollector.queryTodayUnlockCountSync(app) }.getOrDefault(0)
        val top3 = usage?.topApps?.take(3)?.joinToString(" · ") { "${it.appLabel} ${it.foregroundMin}m" }.orEmpty()
        val telemetryLine = buildString {
            if (unlockCount > 0) append("解锁${unlockCount}次")
            if (top3.isNotBlank()) {
                if (isNotEmpty()) append(" · ")
                append("Top3: $top3")
            }
        }
        val pc = YumaoPrefs.lastPcActivitySnapshot(app)
        val pcLine = if (pc != null && (pc.dayKey == logicalDay || (nowMs - pc.updatedAtUtcMs) in 0L..(6 * 3_600_000L))) {
            "\n• 💻 电脑端实测：正事 ${pc.workMinutes.toInt()}m | 娱乐 ${pc.entertainmentMinutes.toInt()}m | 当前 ${pc.activeApp.ifBlank { "待机" }} | 拦截 ${pc.blocksTriggered}次"
        } else ""
        val extraTelemetryRow = if (telemetryLine.isNotBlank()) "\n• 📱 手机节律：$telemetryLine" else ""
        val liveAuditRow = if (liveAudit.isNotBlank()) "\n• 🛡️ 伴航异动：$liveAudit" else ""
        val handoffPrefix = runCatching {
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ObsidianVaultDatabaseEngine.buildCompactGeminiHandoffPrefix(
                LifeLedgerExporter.buildVaultDatabaseSnapshotSync(app),
            )
        }.getOrDefault("")
        val handoffRow = if (handoffPrefix.isNotBlank()) "\n• 🗂️ $handoffPrefix" else ""
        return """
【语锚 V21 调度现场 ($logicalDay · ${phase.label} · ${camp.energyMode.label})】
• 客观4栏用时：学习${studyMin}m | Gemini共脑${aiMin}m(Live${liveMin}m) | 灰区${greyMin}m | 娱乐${entMin}m | 放风余${YumaoPrefs.breakBankBalanceMin(app)}m$extraTelemetryRow$liveAuditRow$pcLine$handoffRow
• 当前12字焦点：$anchor ｜ 明早默认起手：${camp.tomorrowFirstStep.ifBlank { "待定" }}
• 上几棒决定：$recentDecisions
• 本次诉求场景：$scenarioLine

请直接给结论，并在你回复末尾另起一行输出语锚可收割指令（切勿在示例外原样照抄占位符）：
格式约定：以左中括号「语锚调度」开头，后接 模式=、放行=、焦点=（只填不超过12字的具体动作）、拉回=（分钟数）、验收=（一句追问）、明日=（可选）；如本轮带有挑战码，请加 码=原码（污染码请拒批）。
        """.trim()
    }

    fun copyContextAndLaunchGemini(
        context: Context,
        extraScenario: String = "",
    ): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        val brief = buildObjectiveDispatchBrief(app, extraScenario)
        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(android.content.ClipData.newPlainText("语锚调度现场", brief))
        YumaoPrefs.setLastPendingGeminiBrief(app, brief)
        YumaoPrefs.armConnectingProtectWindow(app, 25)

        val pm = app.packageManager
        val intent = pm.getLaunchIntentForPackage(ProtectedAppPolicy.GEMINI_PACKAGE)
            ?: pm.getLaunchIntentForPackage(ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE)
        return if (intent != null) {
            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { app.startActivity(intent) }
            true to "已打包今日客观用时+焦点进剪贴板，正切 Gemini（聊完切出即自动收割指令）"
        } else {
            false to "已复制调度现场到剪贴板，但未检测到 Gemini App"
        }
    }

    private fun buildReport(
        app: Context,
        reachabilityOk: Boolean?,
        latencyMs: Int?,
        reachNote: String,
    ): GeminiLiveReport {
        val extraSafe = YumaoPrefs.extraSafePackages(app)
        val bard = inspectPackage(app, ProtectedAppPolicy.GEMINI_PACKAGE, "Gemini 主程序", extraSafe)
        val googleHost = inspectPackage(app, ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE, "Google Live 宿主", extraSafe)
        val gms = inspectPackage(app, "com.google.android.gms", "Google Play 服务", extraSafe)

        val (hasNet, vpnActive) = inspectNetwork(app)
        val audioInComm = inspectAudioInComm(app)
        val usageAccess = UsageStatsCollector.hasUsageStatsAccess(app)
        val usageSnap = collectUsageSnapshot(app, usageAccess)

        val clipText = runCatching {
            val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            if (cm != null && cm.hasPrimaryClip()) {
                cm.primaryClip?.getItemAt(0)?.coerceToText(app)?.toString().orEmpty()
            } else ""
        }.getOrDefault("")
        val hasDirective = clipText.contains("语锚指令")
        val hasBrief = !hasDirective && clipText.contains("语锚") && clipText.length > 40

        val (health, hint) = GeminiLiveDetector.evaluateHealth(
            bard = bard,
            googleHost = googleHost,
            gms = gms,
            hasNetwork = hasNet,
            vpnActive = vpnActive,
            reachabilityOk = reachabilityOk,
            audioInComm = audioInComm,
            usage = usageSnap,
        )

        return GeminiLiveReport(
            health = health,
            headline = health.label,
            detailHint = hint,
            bardInfo = bard,
            googleHostInfo = googleHost,
            gmsInfo = gms,
            hasNetwork = hasNet,
            vpnActive = vpnActive,
            reachabilityOk = reachabilityOk,
            reachabilityLatencyMs = latencyMs,
            reachabilityNote = reachNote,
            audioInComm = audioInComm,
            usageAccessGranted = usageAccess,
            usage = usageSnap,
            clipboardHasDirective = hasDirective,
            clipboardHasBrief = hasBrief,
        )
    }

    private fun inspectPackage(
        context: Context,
        pkg: String,
        fallbackLabel: String,
        extraSafe: List<String>,
    ): PackageProbeInfo {
        val pm = context.packageManager
        val isProtected = ProtectedAppPolicy.isConstitutionalProtected(pkg, context.packageName, extraSafe)
        return runCatching {
            val pi = if (Build.VERSION.SDK_INT >= 33) {
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, 0)
            }
            val ai = pi.applicationInfo
            val lbl = ai?.let { runCatching { pm.getApplicationLabel(it).toString() }.getOrNull() }
                ?.takeIf { it.isNotBlank() } ?: fallbackLabel
            val suspended = ai != null && (ai.flags and ApplicationInfo.FLAG_SUSPENDED) != 0
            PackageProbeInfo(
                pkg = pkg,
                label = lbl,
                installed = true,
                enabled = ai?.enabled ?: true,
                suspended = suspended,
                versionName = pi.versionName.orEmpty().ifBlank { "已安装" },
                constitutionallyProtected = isProtected,
            )
        }.getOrElse {
            PackageProbeInfo(
                pkg = pkg,
                label = fallbackLabel,
                installed = false,
                enabled = false,
                suspended = false,
                versionName = "未安装",
                constitutionallyProtected = isProtected,
            )
        }
    }

    private fun inspectNetwork(context: Context): Pair<Boolean, Boolean> = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false to false
        val active = cm.activeNetwork
        val caps = if (active != null) cm.getNetworkCapabilities(active) else null
        val hasNet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        var vpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        if (!vpn) {
            @Suppress("DEPRECATION")
            val allNets = cm.allNetworks
            vpn = allNets.any { n ->
                cm.getNetworkCapabilities(n)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            }
        }
        hasNet to vpn
    }.getOrDefault(false to false)

    private fun inspectAudioInComm(context: Context): Boolean = runCatching {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        am.mode == AudioManager.MODE_IN_COMMUNICATION || am.mode == AudioManager.MODE_IN_CALL
    }.getOrDefault(false)

    private fun collectUsageSnapshot(app: Context, usageAccess: Boolean): GeminiUsageSnapshot {
        val db = YumaoDb.get(app)
        val sum7d = db.summarizeDays(7).sumOf { day ->
            day.topApps.filter { it.pkg in ProtectedAppPolicy.GEMINI_PACKAGES }.sumOf { it.foregroundMin }
        }
        if (!usageAccess) {
            return GeminiUsageSnapshot(0, 0, 0L, 0, false, sum7d)
        }
        val events = UsageStatsCollector.queryTodayEventsSync(app) ?: return GeminiUsageSnapshot(0, 0, 0L, 0, false, sum7d)
        val nowWall = System.currentTimeMillis()
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply {
            timeInMillis = nowWall
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return GeminiLiveDetector.extractGeminiUsageSnapshot(
            events = events,
            nowWall = nowWall,
            dayStartWall = cal.timeInMillis,
            recent7dMin = sum7d,
        )
    }

    fun buildTargetedBriefSync(
        context: Context,
        kind: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ContextRouterKind,
        extraNote: String = "",
        nowMs: Long = System.currentTimeMillis(),
    ): String {
        val app = context.applicationContext ?: context
        val db = YumaoDb.get(app)
        val logicalDay = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayLifecycleEngine.logicalDayKey(nowMs)
        val phase = resolveCurrentDayPhase(app, nowMs)
        val camp = db.activeCampaign()
        val usage = db.summarizeDays(1).firstOrNull()
        val liveMin = YumaoPrefs.todayLiveOnlineSec(app) / 60
        val frags = db.listMemories(kindFilter = "fragment", limit = 12).filterNot { it.resolved }.map { "${it.title}: ${it.content.take(50)}" }
        val urgent72h = db.listOpenRealTasks(8).map { "${it.title} (${it.dueLabel} | 下步:${it.firstStep.take(24)})" }
        val pc = YumaoPrefs.lastPcActivitySnapshot(app)
        val pcLine = if (pc != null && (pc.dayKey == logicalDay || (nowMs - pc.updatedAtUtcMs) in 0L..(6 * 3_600_000L))) {
            "正事${pc.workMinutes.toInt()}m | 娱乐${pc.entertainmentMinutes.toInt()}m | 当前${pc.activeApp}"
        } else ""
        val chatStart = YumaoPrefs.continuousGeminiChatStartWallMs(app)
        val contChatMin = if (chatStart > 0L && nowMs > chatStart) ((nowMs - chatStart) / 60_000L).toInt() else 0
        val aiChatAudit = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeTaintEngine.auditEmptyAiChat(
            aiChatMin = usage?.aiMin ?: 0,
            completedWorkMin = (usage?.studyMin ?: 0) + (db.countTodayVerificationUnits().first * 10),
            continuousGeminiChatMin = contChatMin,
        )
        val handoffPrefix = runCatching {
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ObsidianVaultDatabaseEngine.buildCompactGeminiHandoffPrefix(
                LifeLedgerExporter.buildVaultDatabaseSnapshotSync(app),
            )
        }.getOrDefault("")
        val pcVaultBrief = YumaoPrefs.lastPcVaultBrief(app).take(160)
        val combinedNote = listOf(handoffPrefix, pcVaultBrief, extraNote).filter { it.isNotBlank() }.joinToString("\n")
        return io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RelayQueueAndNegotiator.buildTargetedBrief(
            kind = kind,
            s = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TargetedBriefSnapshot(
                logicalDay = logicalDay,
                dayPhaseLabel = phase.label,
                energyModeLabel = camp.energyMode.label,
                openSlices = db.listTodaySlices().filter { it.status != "done" },
                activeChallenge = YumaoPrefs.activeChallengeState(app),
                hillCampaigns = YumaoPrefs.campaignHillMetaList(app),
                unprocessedFragments = frags,
                urgent72hTasks = urgent72h,
                usageSummary = usage,
                liveMin = liveMin,
                breakBankMin = YumaoPrefs.breakBankBalanceMin(app),
                pcSnapshotLine = pcLine,
                aiChatAudit = aiChatAudit,
                extraNote = combinedNote,
            ),
        )
    }

    fun buildBrainOsTriggerPacketSync(
        context: Context,
        scenario: GeminiTriggerScenario,
        userDraftNote: String = "",
        challengeCode: String = "",
        proofSpec: String = "",
        nowMs: Long = System.currentTimeMillis(),
    ): String {
        val app = context.applicationContext ?: context
        val db = YumaoDb.get(app)
        val logicalDay = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayLifecycleEngine.logicalDayKey(nowMs)
        val phase = resolveCurrentDayPhase(app, nowMs)
        val camp = db.activeCampaign()
        val usage = db.summarizeDays(1).firstOrNull()
        val liveMin = YumaoPrefs.todayLiveOnlineSec(app) / 60
        val verifiedCount = db.countTodayVerificationUnits().first
        val targetSlots = YumaoPrefs.dailyTargetSlots(app)
        val anchor12 = YumaoPrefs.pinnedFocusAnchor12(app).ifBlank { camp.tomorrowFirstStep.take(12) }.ifBlank { "待定" }
        val openSlices = db.listTodaySlices().filter { it.status != "done" }
            .take(3).joinToString(" | ") { "${it.title}(${it.durationMin}m)" }
        val urgent72h = db.listOpenRealTasks(4).joinToString(" | ") { "${it.title}(${it.dueLabel})" }
        val frags = db.listMemories(kindFilter = "fragment", limit = 4)
            .filterNot { it.resolved }.joinToString(" | ") { it.content.take(28) }
        val pc = YumaoPrefs.lastPcActivitySnapshot(app)
        val pcLine = if (pc != null && (pc.dayKey == logicalDay || (nowMs - pc.updatedAtUtcMs) in 0L..(6 * 3_600_000L))) {
            "正事${pc.workMinutes.toInt()}m/娱乐${pc.entertainmentMinutes.toInt()}m (${pc.activeApp.ifBlank { "待机" }})"
        } else ""
        val activeCh = YumaoPrefs.activeChallengeState(app)?.code.orEmpty()
        val finalCode = challengeCode.ifBlank { activeCh }
        val bpLine = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.EnergyAndBreakpointEngine
            .decodeBreakpoint(YumaoPrefs.lastBreakpointJson(app))?.toDisplayLine().orEmpty()
        val tracks = YumaoPrefs.longHorizonTracks(app)
        val recent7dSlots = db.countVerifiedSlotsByDay(7).values.sum()
        val laggingTracks = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MultiHorizonDagEngine
            .findLaggingTracksOverThreshold(tracks, recent7dSlots, logicalDay)
        val maxAvoidTrack = tracks.maxByOrNull { db.countConsecutiveDaysAvoided(it.title) }
        val maxAvoidDays = maxAvoidTrack?.let { db.countConsecutiveDaysAvoided(it.title) } ?: 0
        val avoidSummary = buildString {
            if (maxAvoidDays >= 2 && maxAvoidTrack != null) {
                append("连躲「").append(maxAvoidTrack.title).append("」").append(maxAvoidDays).append("天 ")
            }
            if (laggingTracks.isNotEmpty()) {
                append("落后轨:")
                append(laggingTracks.joinToString(",") { "${it.first.title}(-${it.second}%)" })
            }
        }.trim()
        val gymDoneToday = YumaoPrefs.todayThinkingGymDoneCount(app)
        val floor = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AvoidanceFlexAndChiefOfStaffEngine
            .evaluateDailyFloor(gymDoneToday, verifiedCount)
        val fsrsSum = db.countFsrsAssetsSummary()
        val gymStats = db.getThinkingStatsSummary(7)
        val flexRem = (io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AvoidanceFlexAndChiefOfStaffEngine.MAX_FREE_FLEX_PER_DAY - YumaoPrefs.todayFlexUsedCount(app)).coerceAtLeast(0)
        val flywheelLine = "地板=${if (floor.floorKept) "已亮" else "未亮"} | 阶梯=${YumaoPrefs.currentThinkingTierCode(app)}(独立${gymStats.second}/${gymStats.first}) | IF-THEN=${fsrsSum.third} | FSRS=${fsrsSum.first}(待温${fsrsSum.second}) | 泄压余${flexRem}次"
        return GeminiTriggerPacketEngine.buildPacket(
            scenario = scenario,
            ctx = GeminiTriggerContext(
                logicalDay = logicalDay,
                phaseLabel = phase.label,
                energyLabel = camp.energyMode.label,
                studyMin = usage?.studyMin ?: 0,
                aiMin = usage?.aiMin ?: 0,
                liveMin = liveMin,
                greyMin = usage?.effectiveGreyZoneMin ?: 0,
                entMin = usage?.entertainmentMin ?: 0,
                verifiedSlots = verifiedCount,
                targetSlots = targetSlots,
                breakBankMin = YumaoPrefs.breakBankBalanceMin(app),
                anchor12 = anchor12,
                openSlicesSummary = openSlices,
                urgent72hSummary = urgent72h,
                fragmentSummary = frags,
                pcUsageSummary = pcLine,
                pcVaultBrief = YumaoPrefs.lastPcVaultBrief(app),
                challengeCode = finalCode,
                userDraftNote = userDraftNote,
                proofSpec = proofSpec,
                lastBreakpointLine = bpLine,
                avoidanceOrLagSummary = avoidSummary,
                flywheelSummary = flywheelLine,
            ),
        )
    }

    fun launchBrainOsTrigger(
        context: Context,
        scenarioCode: String,
        extraNote: String = "",
        attachLatestPhoto: Boolean = false,
    ): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        val sc = GeminiTriggerScenario.fromCode(scenarioCode)
        val packet = buildBrainOsTriggerPacketSync(app, sc, userDraftNote = extraNote)
        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(android.content.ClipData.newPlainText("语锚@BrainOS触发包", packet))
        YumaoPrefs.setLastPendingGeminiBrief(app, packet)
        YumaoPrefs.armTextBriefGraceWindow(app, 90)
        YumaoPrefs.armConnectingProtectWindow(app, 30)

        if (attachLatestPhoto) {
            val imageUri = ScreenshotHandoffHelper.queryLatestFreshImage(app)?.uri
            return ScreenshotHandoffHelper.sendToGeminiMultimodal(app, packet, imageUri)
        }
        val pm = app.packageManager
        val intent = pm.getLaunchIntentForPackage(ProtectedAppPolicy.GEMINI_PACKAGE)
            ?: pm.getLaunchIntentForPackage(ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE)
        return if (intent != null) {
            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { app.startActivity(intent) }
            true to "已注入 @BrainOS「${sc.label}」信息包到剪贴板，请在 Gemini 直接粘贴发送"
        } else {
            false to "已复制 @BrainOS「${sc.label}」信息包到剪贴板，但未检测到 Gemini App"
        }
    }

    fun dispatchToGeminiViaRouter(
        context: Context,
        kind: io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ContextRouterKind,
        attachLatestScreenshot: Boolean = false,
        extraNote: String = "",
    ): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        val brief = buildTargetedBriefSync(app, kind, extraNote)
        val imageUri = if (attachLatestScreenshot) {
            ScreenshotHandoffHelper.queryLatestFreshImage(app)?.uri
        } else null
        return ScreenshotHandoffHelper.sendToGeminiMultimodal(app, brief, imageUri)
    }

    private fun probeEndpointReachability(): Triple<Boolean, Int?, String> {
        val targets = listOf(
            "https://generativelanguage.googleapis.com",
            "https://gemini.google.com",
        )
        var lastErr = "连接超时"
        for (urlStr in targets) {
            val start = System.currentTimeMillis()
            val res = runCatching {
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = "HEAD"
                    instanceFollowRedirects = false
                    connectTimeout = 4_000
                    readTimeout = 4_000
                }
                val code = conn.responseCode
                conn.disconnect()
                val elapsed = (System.currentTimeMillis() - start).toInt().coerceAtLeast(1)
                if (code in 100..599) {
                    return Triple(true, elapsed, "HTTPS $code · ${elapsed}ms")
                }
                "HTTP $code"
            }.getOrElse { t ->
                "${t.javaClass.simpleName}: ${t.message?.take(42).orEmpty()}"
            }
            lastErr = res
        }
        return Triple(false, null, lastErr)
    }
}
