package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.*
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.bio.ObsidianWriteGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.*
import java.io.File
import java.util.UUID

/**
 * SAF-backed local Obsidian vault bi-directional indexer & safe writer.
 * Writes exclusively into `<vault>/Yumao_Inbox/` so hand-written notes are never overwritten.
 */
object ObsidianSafSyncService {
    private const val INDEX_FILE = "obsidian_index.json"
    private const val MAX_FILES = 240
    @Volatile private var cachedRows: List<ObsidianIndexRow>? = null

    private fun indexFile(ctx: Context): File = File((ctx.applicationContext ?: ctx).filesDir, INDEX_FILE)

    fun bindTreeUri(context: Context, uri: Uri, flags: Int): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        runCatching {
            val takeFlags = flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            app.contentResolver.takePersistableUriPermission(uri, takeFlags)
        }
        NextPrefs.setObsidianTreeUri(app, uri.toString())
        val (count, msg) = reindexVault(app)
        return (count >= 0) to msg
    }

    fun loadIndex(context: Context): List<ObsidianIndexRow> {
        cachedRows?.let { return it }
        val app = context.applicationContext ?: context
        val f = indexFile(app)
        val rows = if (f.exists()) {
            runCatching {
                val arr = AnchorJson.parse(f.readText(Charsets.UTF_8)) as? List<*>
                arr?.mapNotNull { (it as? Map<*, *>)?.let(ObsidianIndexRow::fromMap) }.orEmpty()
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        cachedRows = rows
        return rows
    }

    fun indexCount(context: Context): Int = loadIndex(context).size

    fun reindexVault(context: Context): Pair<Int, String> {
        val app = context.applicationContext ?: context
        val rawUri = NextPrefs.obsidianTreeUri(app)
        if (rawUri.isBlank()) return -1 to "尚未绑定 Obsidian 目录"
        val treeUri = runCatching { Uri.parse(rawUri) }.getOrNull() ?: return -1 to "目录 URI 无效"
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return -1 to "无法解析 SAF 目录 ID"

        val collected = ArrayList<ObsidianIndexRow>()
        val cr = app.contentResolver

        fun walk(docId: String, prefix: String, depth: Int) {
            if (depth > 4 || collected.size >= MAX_FILES) return
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            val proj = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            )
            runCatching {
                cr.query(childrenUri, proj, null, null, null)?.use { c ->
                    while (c.moveToNext() && collected.size < MAX_FILES) {
                        val id = c.getString(0) ?: continue
                        val name = c.getString(1) ?: continue
                        val mime = c.getString(2).orEmpty()
                        val mod = c.getLong(3)
                        if (name.startsWith(".") || name == ".obsidian" || name == ".trash") continue
                        val rel = if (prefix.isEmpty()) name else "$prefix/$name"
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            walk(id, rel, depth + 1)
                        } else if (name.endsWith(".md", ignoreCase = true)) {
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                            val content = runCatching {
                                cr.openInputStream(docUri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText().take(4000) }.orEmpty()
                            }.getOrDefault("")
                            if (content.isNotBlank()) {
                                collected.add(ObsidianIndexEngine.indexMarkdown(docUri.toString(), rel, content, mod))
                            }
                        }
                    }
                }
            }
        }

        walk(rootDocId, "", 0)
        cachedRows = collected
        runCatching { indexFile(app).writeText(AnchorJson.encode(collected.map { it.toMap() }), Charsets.UTF_8) }
        val msg = "已索引 ${collected.size} 篇笔记"
        NextPrefs.setObsidianLastWriteStatus(app, msg)
        return collected.size to msg
    }

    fun findRelatedNotes(context: Context, query: String, limit: Int = 2): List<ObsidianIndexRow> =
        ObsidianIndexEngine.findTopRelated(loadIndex(context), query, limit)

    fun writeToInbox(
        context: Context,
        fileNamePrefix: String,
        title: String,
        tags: List<String>,
        body: String,
        matterId: String? = null,
    ): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        val day = NextDb.todayKey()
        val cfg = RuntimePolicyStore.load(app).obsidianSync
        val md = ObsidianIndexEngine.buildInboxNoteMarkdown(title, "staging_review", tags, body, day)
        val fileName = "${fileNamePrefix}_${day}.md".replace(Regex("[\\\\/:*?\"<>|]"), "_")
        val relPath = "${cfg.inboxFolder}/$fileName"

        val rawUri = NextPrefs.obsidianTreeUri(app)
        if (rawUri.isBlank()) {
            NextDb.get(app).insertFragmentIgnoreDup(
                FragmentRow(
                    id = "ob_${UUID.randomUUID().toString().take(8)}",
                    matterId = matterId, source = "obsidian_sync",
                    summary = "待回写笔记：$title".take(120),
                    rawContent = md.take(6000),
                    syncState = "LOCAL", obsidianPath = relPath,
                    createdMs = System.currentTimeMillis(),
                ),
            )
            NextPrefs.setObsidianLastWriteStatus(app, "未绑目录，已暂存本地待回写")
            return false to "未绑定 Obsidian 目录，已暂存本地"
        }

        return runCatching {
            val treeUri = Uri.parse(rawUri)
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
            val cr = app.contentResolver

            val inboxDocId = findChildId(cr, treeUri, rootDocId, cfg.inboxFolder)
                ?: DocumentsContract.createDocument(cr, rootDocUri, DocumentsContract.Document.MIME_TYPE_DIR, cfg.inboxFolder)
                    ?.let { DocumentsContract.getDocumentId(it) }
                ?: error("无法创建 ${cfg.inboxFolder}")

            val existingId = findChildId(cr, treeUri, inboxDocId, fileName)
            val targetUri = if (existingId != null) {
                DocumentsContract.buildDocumentUriUsingTree(treeUri, existingId)
            } else {
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, inboxDocId)
                DocumentsContract.createDocument(cr, parentUri, "text/markdown", fileName)
                    ?: error("无法创建笔记 $fileName")
            }

            if (existingId != null) {
                cr.openOutputStream(targetUri, "wa")?.bufferedWriter(Charsets.UTF_8)?.use { w ->
                    w.write("\n\n---\n### 追加记录 · $title\n\n$body\n")
                }
            } else {
                cr.openOutputStream(targetUri, "w")?.bufferedWriter(Charsets.UTF_8)?.use { w ->
                    w.write(md)
                }
            }

            val updatedRow = ObsidianIndexEngine.indexMarkdown(targetUri.toString(), relPath, md, System.currentTimeMillis())
            val nextList = (loadIndex(app).filterNot { it.relPath == relPath } + updatedRow).take(MAX_FILES)
            cachedRows = nextList
            runCatching { indexFile(app).writeText(AnchorJson.encode(nextList.map { it.toMap() }), Charsets.UTF_8) }
            NextPrefs.setObsidianLastWriteStatus(app, "已写入 $relPath")
            true to "已安全写入 $relPath"
        }.getOrElse { e ->
            NextPrefs.setObsidianLastWriteStatus(app, "写入失败：${e.javaClass.simpleName}")
            false to "SAF 写入失败：${e.message}"
        }
    }

    fun exportTodayReport(context: Context): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        val day = NextDb.todayKey()
        val receipts = NextDb.get(app).listTodayAchievements(day)
        val usage = UsageStatsCollector.collectToday(app)
        val body = buildString {
            appendLine("## 今日实绩账单（$day）")
            if (receipts.isEmpty()) {
                appendLine("- 暂无完成切片")
            } else {
                receipts.forEach { appendLine("- ${it.summary}") }
            }
            appendLine()
            appendLine("## 今日真实用时拆桶")
            appendLine("- 正事学习：${usage.studyMin}m")
            appendLine("- 造工具（meta_tool）：${usage.topApps.filter { UsageStatsCollector.isMetaTool(it.pkg, app.packageName) }.sumOf { it.foregroundMin }}m")
            appendLine("- 聊 AI（ai_chat）：${usage.aiMin}m")
            appendLine("- 娱乐黑名单：${usage.entertainmentMin}m")
            appendLine("- 积分余额：${NextPrefs.breakBankMin(app)} / ${NextPrefs.BANK_MAX_MIN}")
        }
        return writeToInbox(app, "伴生日报", "$day 伴生日报", listOf("daily-report"), body)
    }

    fun buildCurrentLivingMemory(context: Context): String {
        val app = context.applicationContext ?: context
        val db = NextDb.get(app)
        val now = System.currentTimeMillis()
        val mainlines = db.listMatters(lane = "MAINLINE").map { "${it.title}｜${it.stage}｜书签：${it.nextStep}" }
        val due = db.listDueFsrsFragments(now, 5).map { it.summary }
        val flaws = db.listFragments(limit = 20).filter { it.source == "echo_flaw" }.take(3).map { it.summary }
        return ObsidianIndexEngine.buildLivingMemoryMarkdown(NextDb.todayKey(now), mainlines, due, flaws)
    }

    fun writeRawFileInInbox(context: Context, subFolder: String?, fileName: String, mimeType: String, bytes: ByteArray): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        val rawUri = NextPrefs.obsidianTreeUri(app)
        if (rawUri.isBlank()) return false to "未绑定 SAF"
        val cfg = RuntimePolicyStore.load(app).obsidianSync
        return runCatching {
            val treeUri = Uri.parse(rawUri)
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
            val cr = app.contentResolver
            val inboxId = findChildId(cr, treeUri, rootDocId, cfg.inboxFolder)
                ?: DocumentsContract.createDocument(cr, rootDocUri, DocumentsContract.Document.MIME_TYPE_DIR, cfg.inboxFolder)
                    ?.let { DocumentsContract.getDocumentId(it) }
                ?: error("无法创建 ${cfg.inboxFolder}")
            val targetParentId = if (!subFolder.isNullOrBlank()) {
                val inboxUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, inboxId)
                findChildId(cr, treeUri, inboxId, subFolder)
                    ?: DocumentsContract.createDocument(cr, inboxUri, DocumentsContract.Document.MIME_TYPE_DIR, subFolder)
                        ?.let { DocumentsContract.getDocumentId(it) }
                    ?: error("无法创建 $subFolder")
            } else {
                inboxId
            }
            val safeName = fileName.replace(Regex("[\\\\/:*?\"<>|]"), "_")
            val existingId = findChildId(cr, treeUri, targetParentId, safeName)
            val targetUri = if (existingId != null) {
                DocumentsContract.buildDocumentUriUsingTree(treeUri, existingId)
            } else {
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, targetParentId)
                DocumentsContract.createDocument(cr, parentUri, mimeType, safeName) ?: error("无法创建 $safeName")
            }
            cr.openOutputStream(targetUri, "wt")?.use { it.write(bytes) }
            val rel = if (!subFolder.isNullOrBlank()) "${cfg.inboxFolder}/$subFolder/$safeName" else "${cfg.inboxFolder}/$safeName"
            true to rel
        }.getOrElse { e -> false to "SAF 失败：${e.javaClass.simpleName}" }
    }

    fun syncLivingMemoryMirror(context: Context): Pair<Boolean, String> {
        val app = context.applicationContext ?: context
        val md = buildCurrentLivingMemory(app)
        val (safOk, safMsg) = writeRawFileInInbox(app, null, "living_memory.md", "text/markdown", md.toByteArray(Charsets.UTF_8))
        if (RuntimePolicyStore.load(app).agent2Api.pcSyncEnabled) {
            Agent2ApiClient.pushLivingMemoryToPc(app, md)
        }
        return safOk to safMsg
    }

    /**
     * Dual-path diary sync:
     * 1) Always saves compressed JPEG to `filesDir/diary_photos/`.
     * 2) Primary: SAF direct write to `Yumao_Inbox/assets/` + `Yumao_Inbox/YYYY-MM-DD_今朝日记.md` + `living_memory.md`.
     * 3) Backup: Tailscale PC Hub push when SAF unbound or `pcSyncEnabled` is on; returns syncState (`SYNCED` | `PENDING_AI`).
     */
    fun syncDiaryEntryDualPath(
        context: Context,
        dayKey: String,
        timeLabel: String,
        diaryText: String,
        jpegBytes: ByteArray,
        photoFileName: String,
    ): Triple<String, String, String> {
        val app = context.applicationContext ?: context
        val cfg = RuntimePolicyStore.load(app)
        ScreenshotHandoffHelper.savePrivateDiaryPhoto(app, photoFileName, jpegBytes)
        val assetRel = "${cfg.obsidianSync.inboxFolder}/assets/$photoFileName"
        val receipts = NextDb.get(app).listTodayAchievements(dayKey).map { it.summary }
        val usage = UsageStatsCollector.collectToday(app)
        val usageLine = "用时：学习 ${usage.studyMin}m · AI ${usage.aiMin}m · 娱乐 ${usage.entertainmentMin}m · 积分 ${NextPrefs.breakBankMin(app)}/${NextPrefs.BANK_MAX_MIN}"
        val mdName = "${dayKey}_今朝日记.md"
        val md = ObsidianIndexEngine.buildDiaryNoteMarkdown(dayKey, timeLabel, diaryText, assetRel, receipts, usageLine)
        val lm = buildCurrentLivingMemory(app)

        var safSynced = false
        var msg = ""
        if (NextPrefs.obsidianTreeUri(app).isNotBlank()) {
            val (imgOk, imgMsg) = writeRawFileInInbox(app, "assets", photoFileName, "image/jpeg", jpegBytes)
            val (mdOk, mdMsg) = writeRawFileInInbox(app, null, mdName, "text/markdown", md.toByteArray(Charsets.UTF_8))
            writeRawFileInInbox(app, null, "living_memory.md", "text/markdown", lm.toByteArray(Charsets.UTF_8))
            safSynced = imgOk && mdOk
            msg = if (safSynced) "SAF 已写 $mdMsg" else "SAF 部分失败($imgMsg/$mdMsg)"
        }

        var pcSynced = false
        if (!safSynced || cfg.agent2Api.pcSyncEnabled) {
            val (ok, pcMsg) = Agent2ApiClient.pushDiaryToPcHub(app, dayKey, mdName, md, photoFileName, jpegBytes, lm)
            pcSynced = ok
            msg = if (msg.isBlank()) pcMsg else "$msg · $pcMsg"
        }

        val state = if (safSynced || pcSynced) "SYNCED" else "PENDING_AI"
        NextPrefs.setObsidianLastWriteStatus(app, if (state == "SYNCED") "日记已双路同步" else "已存本地，连 Wi-Fi 自动补推")
        return Triple(state, "${cfg.obsidianSync.inboxFolder}/$mdName", msg.ifBlank { "已存本地待同步" })
    }

    /** Hard-locked writer strictly for `02_Staging_Review/` contract mirrors (blocks `03_Thinking_Models/`). */
    fun writeContractFileInStaging(context: Context, fileName: String, content: String): Pair<Boolean, String> {
        val relPath = "02_Staging_Review/$fileName"
        if (!ObsidianWriteGuard.isSafeWritePath(relPath)) {
            return false to "写锁硬拦截：禁止写入 $relPath"
        }
        val safeName = fileName.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        return writeRawFileInInbox(context, "staging_contracts", safeName, "text/markdown", content.toByteArray(Charsets.UTF_8))
    }

    private fun findChildId(
        cr: android.content.ContentResolver,
        treeUri: Uri,
        parentDocId: String,
        targetName: String,
    ): String? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val proj = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        return runCatching {
            cr.query(childrenUri, proj, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    if (c.getString(1) == targetName) return@use c.getString(0)
                }
                null
            }
        }.getOrNull()
    }
}
