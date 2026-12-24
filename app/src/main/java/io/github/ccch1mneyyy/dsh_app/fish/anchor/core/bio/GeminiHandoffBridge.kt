package io.github.ccch1mneyyy.dsh_app.fish.anchor.core.bio

import android.content.Context
import android.content.Intent

/**
 * Link D · Lossless Native `Intent.ACTION_SEND` Bidirectional Gemini Bridge.
 * Replaces fragile Accessibility UI-tree scraping & 90-char truncation completely.
 * Zero dependency on Gemini app UI hierarchy changes.
 */
object GeminiHandoffBridge {
    const val GEMINI_PKG = "com.google.android.apps.bard"

    /** Build complete lossless handoff packet (<= 25-line active board + 1 focused question + redlines). */
    fun buildOutboundContext(
        activeBoardMd: String,
        focusedQuestion: String,
        redlines: List<String> = listOf(
            "别顺着我说，优先事实和盲区",
            "给我能拿去现实核验的具体动作或口径",
            "少写套话清单，直奔要害",
        ),
    ): String {
        val board = BioContractFormat.enforceActiveBoardLineCap(activeBoardMd.trim())
        val q = focusedQuestion.trim().ifBlank { "帮我针对上面唯一破局锚点查出最容易漏掉的现实黑盒与核问话术。" }
        return buildString {
            appendLine("【语锚 · Gemini 双向交接】")
            if (board.isNotBlank()) {
                appendLine(board)
                appendLine()
            }
            appendLine("【这次只问 1 件事】")
            appendLine(q)
            if (redlines.isNotEmpty()) {
                appendLine()
                appendLine("【沟通红线】")
                redlines.forEach { appendLine("- $it") }
            }
        }.trim()
    }

    /** Launch native Android ACTION_SEND straight to Gemini App (gracefully falls back to chooser). */
    fun launchShareToGemini(context: Context, payload: String): Pair<Boolean, String> {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, payload)
            putExtra(Intent.EXTRA_SUBJECT, "语锚战局交接")
            setPackage(GEMINI_PKG)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val directOk = runCatching {
            context.startActivity(sendIntent)
            true
        }.getOrDefault(false)
        if (directOk) return true to "已通过系统分享直投 Gemini"

        val chooser = Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, payload)
                putExtra(Intent.EXTRA_SUBJECT, "语锚战局交接")
            },
            "交接给 Gemini Live / Deep Research",
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

        return runCatching {
            context.startActivity(chooser)
            true to "已拉起系统分享面板（请选择 Gemini）"
        }.getOrElse { e ->
            false to "系统分享拉起失败：${e.javaClass.simpleName}"
        }
    }

    /** Parse returned Gemini shared text into clean fact summary lines for MemCell & reconciliation. */
    fun extractReturnFacts(sharedText: String): List<String> {
        val lines = sharedText.lines()
            .map { it.trim().trimStart('-', '*', '•', '·', ' ') }
            .filter { it.length >= 8 }
        return lines.take(8)
    }
}
