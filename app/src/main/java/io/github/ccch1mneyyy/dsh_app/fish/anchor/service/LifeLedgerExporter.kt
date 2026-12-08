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

    fun autoExportTodayAsync(
        context: Context,
        forceSyncPc: Boolean = false,
        onDone: ((String) -> Unit)? = null,
    ) {
        val app = context.applicationContext ?: context
        exec.execute {
            val (day, md) = buildTodayMarkdownSync(app)
            val hhmm = SimpleDateFormat("HH:mm", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("Asia/Shanghai")
            }.format(Date())

            val treeUriStr = YumaoPrefs.obsidianSafTreeUri(app)
            val safMsg = if (treeUriStr.isNotBlank()) {
                writeMarkdownToSafTree(app, Uri.parse(treeUriStr), "Yumao_Ledger", "${day}_语锚日志.md", md)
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
