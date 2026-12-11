package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.OfflineSeedBank
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.QuizDocumentParserEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

/**
 * V20.0 Multi-Format Quiz Bank Importer (PDF via `TomRoush/PdfBox-Android` + TXT/MD/JSON + LLM fallback):
 * Extracts text cleanly from complex civil-service PDFs or plain-text files, runs regex/flashcard parsing,
 * and falls back to LLM chunk extraction when complex PDF tables resist pure regex.
 */
object QuizBankImportHelper {
    private val exec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoQuizImport").apply { isDaemon = true }
    }

    fun importFromDocumentUriAsync(
        context: Context,
        uri: Uri,
        onDone: (importedCount: Int, statusMsg: String) -> Unit,
    ) {
        val app = context.applicationContext ?: context
        exec.execute {
            val outcome = runCatching {
                val (bankTitle, extractedText, isPdf) = readDocumentTextSync(app, uri)
                if (extractedText.isBlank()) {
                    return@runCatching 0 to if (isPdf) {
                        "该 PDF 未提取到可选文字（可能是纯扫描图片版，可用相册截图或交电脑端 DeepTutor OCR）"
                    } else {
                        "文件内容为空或编码不支持"
                    }
                }

                val localParsed = QuizDocumentParserEngine.parseRawText(extractedText, bankTitle)
                if (localParsed.questions.size >= 2) {
                    YumaoDb.get(app).upsertQuizQuestions(localParsed.bankName, localParsed.questions)
                    return@runCatching localParsed.questions.size to
                        "✓ 已本地无损导入 ${localParsed.questions.size} 道题到「${localParsed.bankName}」"
                }

                if (YumaoPrefs.apiKey(app).isNotBlank()) {
                    val chunks = QuizDocumentParserEngine.chunkRawTextForApiCleaning(extractedText, 3000)
                    val apiQuestions = ArrayList<OfflineSeedBank.SeedQuestion>()
                    for (chunk in chunks.take(2)) {
                        val batch = YumaoApiAgent.extractQuizzesFromRawTextSync(app, chunk, bankTitle)
                        apiQuestions.addAll(batch)
                    }
                    if (apiQuestions.isNotEmpty()) {
                        YumaoDb.get(app).upsertQuizQuestions(bankTitle, apiQuestions)
                        return@runCatching apiQuestions.size to
                            "✓ 复杂排版经 API 智能清洗，成功导入 ${apiQuestions.size} 道题到「$bankTitle」"
                    }
                }

                if (localParsed.questions.isNotEmpty()) {
                    YumaoDb.get(app).upsertQuizQuestions(localParsed.bankName, localParsed.questions)
                    return@runCatching localParsed.questions.size to
                        "✓ 已导入 ${localParsed.questions.size} 道题到「${localParsed.bankName}」"
                }
                0 to "未能识别标准题型（${localParsed.diagnostic}；已提取 ${extractedText.length} 字；配置 API Key 可智能清洗）"
            }.getOrElse { t ->
                0 to "导入失败：${t.message?.take(60) ?: t.javaClass.simpleName}"
            }
            onDone(outcome.first, outcome.second)
        }
    }

    fun readDocumentTextSync(context: Context, uri: Uri): Triple<String, String, Boolean> {
        val app = context.applicationContext ?: context
        val fileName = resolveDisplayName(app, uri)
        val mime = app.contentResolver.getType(uri).orEmpty().lowercase()
        val isPdf = mime.contains("pdf") || fileName.endsWith(".pdf", ignoreCase = true)
        val bankTitle = fileName.substringBeforeLast('.').ifBlank { "导入题库" }.take(24)
        val extractedText = if (isPdf) {
            extractPdfText(app, uri)
        } else {
            app.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        }
        return Triple(bankTitle, extractedText, isPdf)
    }

    private fun extractPdfText(app: Context, uri: Uri): String {
        val tmp = File(app.cacheDir, "import_quiz_tmp.pdf")
        app.contentResolver.openInputStream(uri)?.use { ins ->
            FileOutputStream(tmp).use { out -> ins.copyTo(out) }
        } ?: return ""
        return try {
            PDDocument.load(tmp).use { doc ->
                val stripper = PDFTextStripper().apply {
                    sortByPosition = true
                }
                stripper.getText(doc).orEmpty()
            }
        } finally {
            runCatching { tmp.delete() }
        }
    }

    private fun resolveDisplayName(app: Context, uri: Uri): String {
        runCatching {
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) return c.getString(0).orEmpty()
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "导入题库.txt"
    }
}
