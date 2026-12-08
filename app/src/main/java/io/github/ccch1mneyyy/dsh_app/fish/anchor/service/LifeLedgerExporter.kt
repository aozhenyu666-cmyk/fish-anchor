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
        val md = LifeLedgerModels.buildDailyMarkdown(
            day = day,
            entries = entries,
            usageSummary = todaySum,
            liveMin = liveMin,
            studyPackages = YumaoPrefs.studyToolPackages(app).toSet(),
            utilityPackages = YumaoPrefs.lifeUtilityPackages(app).toSet(),
            entertainmentPackages = YumaoPrefs.blacklistPackages(app).toSet(),
            energyModeLabel = c.energyMode.label,
        )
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

    fun autoExportTodayAsync(
        context: Context,
        forceSyncPc: Boolean = false,
        onDone: ((String) -> Unit)? = null,
    ) {
        val app = context.applicationContext ?: context
        exec.execute {
            val (day, md) = buildTodayMarkdownSync(app)
            val fourVaultFiles = buildFourVaultFilesSync(app)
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
                "$dailyRes +4主档"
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
    ): String = runCatching {
        val resolver = app.contentResolver
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        val subFolderUri = findOrCreateChild(resolver, treeUri, rootDocUri, DocumentsContract.Document.MIME_TYPE_DIR, subFolderName)
            ?: return "目录创建失败"
        val mdUri = findOrCreateChild(resolver, treeUri, subFolderUri, "text/markdown", fileName)
            ?: return "文件创建失败"
        resolver.openOutputStream(mdUri, "wt")?.use { os ->
            OutputStreamWriter(os, Charsets.UTF_8).use { w -> w.write(content) }
        } ?: return "写入流打开失败"
        "已写入 $subFolderName/$fileName"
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
}
