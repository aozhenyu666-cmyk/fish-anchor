package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LifeLedgerModels
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors

/**
 * Dual-channel zero-initiative Obsidian auto-persister:
 * 1) Writes/updates today's YAML Markdown directly into the user's bound local SAF Obsidian folder (`Yumao_Ledger/YYYY-MM-DD_语锚日志.md`).
 * 2) When Tailscale host is configured & auto-sync enabled, silently pushes the same daily ledger to PC Vault `01_Inbox_Raw/`.
 */
object LifeLedgerExporter {
    private val exec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoLedgerExport").apply { isDaemon = true }
    }

    fun buildTodayMarkdownSync(context: Context): Pair<String, String> {
        val app = context.applicationContext ?: context
        val db = YumaoDb.get(app)
        val now = System.currentTimeMillis()
        val day = YumaoDb.todayKey(now)
        val c = db.activeCampaign()
        val entries = db.listLifeLedgerByPrefix(day, limit = 120)
        val todaySum = db.summarizeDays(1).firstOrNull()
        val liveMin = YumaoPrefs.todayLiveOnlineSec(app) / 60
        val baseMd = LifeLedgerModels.buildDailyMarkdown(
            day = day,
            entries = entries,
            usageSummary = todaySum,
            liveMin = liveMin,
            studyPackages = YumaoPrefs.studyToolPackages(app).toSet(),
            utilityPackages = YumaoPrefs.lifeUtilityPackages(app).toSet(),
            entertainmentPackages = YumaoPrefs.blacklistPackages(app).toSet(),
            energyModeLabel = c.energyMode.label,
        )
        val traceMd = TelemetryBlackbox.buildTodayTraceSummaryMarkdownSync(app, maxLines = 35)
        val md = if (traceMd.isNotBlank()) "$baseMd\n\n$traceMd\n" else baseMd
        return day to md
    }

    fun buildFourVaultFilesSync(context: Context): Map<String, String> {
        val app = context.applicationContext ?: context
        val db = YumaoDb.get(app)
        val now = System.currentTimeMillis()
        val day = YumaoDb.todayKey(now)
        val todaySum = db.summarizeDays(1).firstOrNull()
        val liveMin = YumaoPrefs.todayLiveOnlineSec(app) / 60
        val chatStart = YumaoPrefs.continuousGeminiChatStartWallMs(app)
        val contChatMin = if (chatStart > 0L && now > chatStart) ((now - chatStart) / 60_000L).toInt() else 0
        val aiAudit = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ChallengeTaintEngine.auditEmptyAiChat(
            aiChatMin = todaySum?.aiMin ?: 0,
            completedWorkMin = (todaySum?.studyMin ?: 0) + (db.countTodayVerificationUnits().first * 10),
            continuousGeminiChatMin = contChatMin,
        )
        val frags = db.listMemories(kindFilter = "fragment", limit = 25).filterNot { it.resolved }.map { "${it.day} · ${it.title}：${it.content}" }
        val urgent = db.listOpenRealTasks(12).map { "${it.title} [${it.dueLabel}] -> ${it.firstStep}" }
        return linkedMapOf(
            "LongTerm_Campaigns.md" to io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RelayQueueAndNegotiator.buildLongTermCampaignsMarkdown(
                YumaoPrefs.campaignHillMetaList(app),
                day,
            ),
            "Inbox_Fragments.md" to io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RelayQueueAndNegotiator.buildInboxFragmentsMarkdown(
                frags,
                urgent,
                day,
            ),
            "Today_Relay_Queue.md" to io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RelayQueueAndNegotiator.buildTodayRelayQueueMarkdown(
                db.listTodaySlices(),
                YumaoPrefs.activeChallengeState(app),
                day,
            ),
            "Behavior_Audit_Log.md" to io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RelayQueueAndNegotiator.buildBehaviorAuditLogMarkdown(
                day = day,
                usage = todaySum,
                liveMin = liveMin,
                aiAudit = aiAudit,
                earnTodayMin = YumaoPrefs.todayEarnedTokenMin(app, day),
                breakBankMin = YumaoPrefs.breakBankBalanceMin(app),
            ),
        )
    }

    fun buildVaultDatabaseSnapshotSync(context: Context): io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ObsidianDatabaseSnapshot {
        val app = context.applicationContext ?: context
        val db = YumaoDb.get(app)
        val now = System.currentTimeMillis()
        val day = YumaoDb.todayKey(now)
        val iso = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Shanghai")
        }.format(Date(now))
        val c = db.activeCampaign()
        val todaySum = db.summarizeDays(1).firstOrNull()
        val stars = db.listStarNodes().filter { it.ringLayer >= 1 }.map {
            "${it.title} (${it.status.label} · 实证 ${it.verifiedCount} 次)"
        }
        val slices = db.listTodaySlices(day).filter { it.status != "done" }.map { "${it.title} (${it.durationMin}m)" }
        val urgent = db.listOpenRealTasks(10).map { "[${it.dueLabel}] ${it.title}｜首步:${it.firstStep}" }
        val frags = db.listMemories(kindFilter = "fragment", limit = 15).filterNot { it.resolved }.map { "${it.day} · ${it.title}：${it.content.take(100)}" }
        val decs = YumaoPrefs.recentGeminiDecisionSummaries(app)
        val strategyNotes = db.listMemories(limit = 10).filter { it.kind == "ai_studio_note" || it.kind == "review" }
            .map { "${it.day} · [${it.title}] ${it.content.take(120)}" }
        val (mistakes, _) = db.listQuizQuestionsPaged(mistakesOnly = true, offset = 0, limit = 20)
        val mistakeLines = mistakes.map { "[${it.bankName}·错${it.wrongCount}次] ${it.stem.take(60)}｜答案:${it.answer}｜${it.analysis.take(80)}" }
        val pc = YumaoPrefs.lastPcActivitySnapshot(app)
        val pcLine = if (pc != null && (pc.dayKey == day || (now - pc.updatedAtUtcMs) in 0L..(6 * 3_600_000L))) {
            "正事 ${pc.workMinutes.toInt()}m / 娱乐 ${pc.entertainmentMinutes.toInt()}m / 拦截 ${pc.blocksTriggered} 次"
        } else ""
        val todayLocal = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine.parseDayOrToday(day)
        val wkKey = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HierarchicalHorizonEngine.isoWeekKey(todayLocal)
        val weekOneThing = YumaoPrefs.weekPlanFor(app, wkKey)?.focusOneThing.orEmpty()
        return io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ObsidianDatabaseSnapshot(
            day = day,
            updatedIso = iso,
            campaignName = c.name,
            parentGoal = c.parentGoal,
            deadlineDate = c.deadlineDate,
            task3dTitle = c.task3dTitle,
            tomorrowFirstStep = c.tomorrowFirstStep,
            energyModeLabel = c.energyMode.label,
            weekOneThing = weekOneThing,
            focusAnchor12 = YumaoPrefs.pinnedFocusAnchor12(app),
            studyMin = todaySum?.studyMin ?: 0,
            aiMin = todaySum?.aiMin ?: 0,
            greyMin = todaySum?.effectiveGreyZoneMin ?: 0,
            entMin = todaySum?.entertainmentMin ?: 0,
            liveMin = YumaoPrefs.todayLiveOnlineSec(app) / 60,
            verifiedSlots = db.countTodayVerificationUnits(day).first,
            targetSlots = YumaoPrefs.dailyTargetSlots(app),
            breakBankMin = YumaoPrefs.breakBankBalanceMin(app),
            starSummaries = stars,
            openSlices = slices,
            urgentRealTasks = urgent,
            fragments = frags,
            recentDecisions = decs,
            strategyNotes = strategyNotes,
            mistakeItems = mistakeLines,
            pcSummaryLine = pcLine,
        )
    }

    fun autoExportTodayAsync(
        context: Context,
        forceSyncPc: Boolean = false,
        onDone: ((String) -> Unit)? = null,
    ) {
        val app = context.applicationContext ?: context
        exec.execute {
            val (day, md) = buildTodayMarkdownSync(app)
            val fourVaultFiles = buildFourVaultFilesSync(app)
            val structuredFiles = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ObsidianVaultDatabaseEngine
                .buildVaultDatabaseFiles(buildVaultDatabaseSnapshotSync(app))
            val hhmm = SimpleDateFormat("HH:mm", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("Asia/Shanghai")
            }.format(Date())

            val treeUriStr = YumaoPrefs.obsidianSafTreeUri(app)
            val safMsg = if (treeUriStr.isNotBlank()) {
                val tree = Uri.parse(treeUriStr)
                val dailyRes = writeMarkdownToSafTree(app, tree, "Yumao_Ledger", "${day}_语锚日志.md", md)
                fourVaultFiles.forEach { (fname, body) ->
                    writeMarkdownToSafTree(app, tree, "Yumao_Ledger", fname, body)
                }
                writeMarkdownToSafPath(app, tree, listOf("语锚数据库", "每日报告"), "${day}_每日报告.md", md)
                structuredFiles.forEach { sf ->
                    writeMarkdownToSafPath(app, tree, sf.subDirs, sf.fileName, sf.markdown)
                }
                "$dailyRes +4主档+中文4部门交接库"
            } else {
                "本地目录未绑定"
            }

            val tsCfg = YumaoPrefs.tailscaleBridgeConfig(app)
            val hasHost = TailscaleBridgeProtocol.normalizeHost(tsCfg.host).isNotEmpty()
            if (hasHost && (forceSyncPc || tsCfg.autoSyncEnabled)) {
                TailscaleBridgeClient.syncToObsidianPcAsync(app) { _, pcMsg ->
                    val status = "$hhmm · 本地[$safMsg] · PC[$pcMsg]"
                    YumaoPrefs.setLastObsidianAutoWriteStatus(app, status)
                    onDone?.invoke(status)
                }
            } else {
                val status = "$hhmm · 本地[$safMsg]"
                YumaoPrefs.setLastObsidianAutoWriteStatus(app, status)
                onDone?.invoke(status)
            }
        }
    }

    private fun writeMarkdownToSafTree(
        app: Context,
        treeUri: Uri,
        subFolderName: String,
        fileName: String,
        content: String,
    ): String = writeMarkdownToSafPath(app, treeUri, listOf(subFolderName), fileName, content)

    private fun writeMarkdownToSafPath(
        app: Context,
        treeUri: Uri,
        subDirs: List<String>,
        fileName: String,
        content: String,
    ): String = runCatching {
        val resolver = app.contentResolver
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        var curDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        for (dir in subDirs) {
            curDocUri = findOrCreateChild(resolver, treeUri, curDocUri, DocumentsContract.Document.MIME_TYPE_DIR, dir)
                ?: return "目录创建失败($dir)"
        }
        val mdUri = findOrCreateChild(resolver, treeUri, curDocUri, "text/markdown", fileName)
            ?: return "文件创建失败($fileName)"
        resolver.openOutputStream(mdUri, "wt")?.use { os ->
            OutputStreamWriter(os, Charsets.UTF_8).use { w -> w.write(content) }
        } ?: return "写入流打开失败"
        "已写入 ${subDirs.joinToString("/")}/$fileName"
    }.getOrElse { t ->
        "写入异常: ${t.message?.take(36) ?: t.javaClass.simpleName}"
    }

    private fun findOrCreateChild(
        resolver: android.content.ContentResolver,
        treeUri: Uri,
        parentDocUri: Uri,
        mimeType: String,
        displayName: String,
    ): Uri? {
        val parentDocId = DocumentsContract.getDocumentId(parentDocUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        resolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            ),
            null,
            null,
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val name = c.getString(1)
                if (name == displayName) {
                    return DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                }
            }
        }
        return DocumentsContract.createDocument(resolver, parentDocUri, mimeType, displayName)
    }

    /**
     * V26.12.0 Distills execution logs, prediction delta, reflection & Echo Queue into a standardized
     * YAML Markdown note in SAF Obsidian folder (or local `obsidian_outbox` fallback) and updates
     * `obsidian_local_index` for instant related-knowledge lookup.
     */
    fun distillAndIndexNoteSync(
        context: Context,
        title: String,
        projectTag: String,
        tags: List<String>,
        blocksSummary: List<String>,
        predictionDeltaNote: String,
        reflectionText: String,
    ): String {
        val app = context.applicationContext ?: context
        val db = YumaoDb.get(app)
        val now = System.currentTimeMillis()
        val day = YumaoDb.todayKey(now)
        val echoes = db.listOpenEchoItems(limit = 6)
        val md = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ObsidianIndexEngine.buildDistilledNoteMarkdown(
            dayKey = day,
            title = title,
            projectTag = projectTag,
            tags = tags,
            blocksSummary = blocksSummary,
            echoes = echoes,
            predictionDeltaNote = predictionDeltaNote,
            reflectionText = reflectionText,
        )
        val safeName = "${day}_${title.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").take(32)}.md"
        val relPath = "Companion_Distill/$safeName"
        val safRaw = YumaoPrefs.obsidianSafTreeUri(app).trim()
        val writeNote = if (safRaw.isNotBlank()) {
            val res = writeMarkdownToSafPath(app, Uri.parse(safRaw), listOf("02_Staging_Review", "Companion_Distill"), safeName, md)
            if (res.startsWith("已写入")) res else writeLocalOutboxFallback(app, safeName, md) + "（SAF回退：$res）"
        } else {
            writeLocalOutboxFallback(app, safeName, md)
        }
        val kw = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ObsidianIndexEngine.tokenize("$title $projectTag ${tags.joinToString(" ")} $predictionDeltaNote $reflectionText")
            .joinToString(" ")
        db.upsertObsidianIndexRow(
            io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ObsidianIndexRow(
                docUri = if (safRaw.isNotBlank()) "$safRaw#$relPath" else "local://obsidian_outbox/$safeName",
                relPath = relPath,
                title = title,
                tagsCsv = tags.distinct().joinToString(","),
                projectTag = projectTag.ifBlank { "主线" },
                keywordsText = kw,
                summarySnippet = (predictionDeltaNote.ifBlank { reflectionText }).take(160),
                updatedMs = now,
            ),
        )
        return writeNote
    }

    private fun writeLocalOutboxFallback(app: Context, safeName: String, content: String): String {
        val dir = java.io.File(app.filesDir, "obsidian_outbox").apply { mkdirs() }
        val f = java.io.File(dir, safeName)
        f.writeText(content, Charsets.UTF_8)
        return "已落盘私有目录 obsidian_outbox/$safeName（授权 SAF 后自动同步）"
    }
}
