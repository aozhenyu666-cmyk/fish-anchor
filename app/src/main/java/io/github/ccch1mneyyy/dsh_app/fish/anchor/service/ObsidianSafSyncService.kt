package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ObsidianIndexEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ObsidianIndexRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.FragmentRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.RuntimePolicyStore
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
                    matterId = matterId,
                    source = "obsidian_sync",
                    summary = "待回写笔记：$title".take(120),
                    rawContent = md.take(6000),
                    syncState = "LOCAL",
                    obsidianPath = relPath,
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
            appendLine("- 放风银行余额：${NextPrefs.breakBankMin(app)}m / ${NextPrefs.BANK_MAX_MIN}m")
        }
        return writeToInbox(app, "伴生日报", "$day 伴生日报", listOf("daily-report"), body)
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
