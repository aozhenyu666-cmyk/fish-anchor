package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import java.nio.charset.StandardCharsets
import java.util.Base64

data class CrashRecord(
    val tsIso: String,
    val source: String,
    val thread: String,
    val summary: String,
    val stackTop: String,
)

data class SessionTraceEvent(
    val ts: String,
    val screen: String,
    val action: String,
    val detail: String = "",
    val dwellSec: Int = 0,
)

data class DailyOutputMetrics(
    val studyMin: Int = 0,
    val aiMin: Int = 0,
    val greyMin: Int = 0,
    val liveOnlineMin: Int = 0,
    val verificationsDone: Int = 0,
    val dailyTargetSlots: Int = 16,
    val openSlicesCount: Int = 0,
    val doneSlicesCount: Int = 0,
    val breakBankMin: Int = 0,
    val strikesIn10m: Int = 0,
    val a11yAliveNow: Boolean = false,
    val shizukuAliveNow: Boolean = false,
    val desktopReclaimEnabled: Boolean = true,
    val sanctuaryMode: String = "trial_soft",
)

data class TelemetryDaySnapshot(
    val schemaVersion: String = "v18.1",
    val day: String,
    val appVersion: String = "18.1.0-fish-anchor",
    val deviceModel: String = "",
    val generatedAtIso: String = "",
    val counters: MutableMap<String, Int> = linkedMapOf(),
    val recentCrashes: MutableList<CrashRecord> = mutableListOf(),
    val a11yGapLog: MutableList<String> = mutableListOf(),
    val dailyOutput: DailyOutputMetrics = DailyOutputMetrics(),
    val sessionTrace: MutableList<SessionTraceEvent> = mutableListOf(),
)

/**
 * V18.1 Pure-JVM Private Blackbox Telemetry Engine:
 * - Zero third-party analytics SDK dependencies.
 * - Null-safe & corrupt-JSON-safe snapshot codec backed by AnchorJson.
 * - Encodes GitHub Contents API PUT payloads with Base64 for private repo sync.
 */
object TelemetryBlackboxEngine {
    private val REPO_SLUG_RE = Regex("^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$")

    fun validateRepoSlug(raw: String?): String? {
        val clean = raw.orEmpty()
            .trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removeSuffix(".git")
            .trim('/')
        return if (REPO_SLUG_RE.matches(clean)) clean else null
    }

    fun maskToken(token: String?): String {
        val clean = token.orEmpty().trim()
        if (clean.isEmpty()) return ""
        if (clean.length <= 6) return "****"
        return "****" + clean.takeLast(4)
    }

    fun incrementCounter(snap: TelemetryDaySnapshot, key: String, delta: Int = 1) {
        val clean = key.trim()
        if (clean.isEmpty() || delta == 0) return
        val prev = snap.counters[clean] ?: 0
        snap.counters[clean] = (prev + delta).coerceAtLeast(0)
    }

    fun appendCrash(snap: TelemetryDaySnapshot, record: CrashRecord, maxKeep: Int = 12) {
        val safeRecord = record.copy(
            tsIso = record.tsIso.take(40),
            source = record.source.take(48),
            thread = record.thread.take(48),
            summary = record.summary.take(220),
            stackTop = record.stackTop.take(1_200),
        )
        snap.recentCrashes.add(0, safeRecord)
        while (snap.recentCrashes.size > maxKeep.coerceAtLeast(1)) {
            snap.recentCrashes.removeAt(snap.recentCrashes.lastIndex)
        }
        val counterKey = if (record.source.contains("webview", ignoreCase = true)) "webview_error" else "uncaught_crash"
        incrementCounter(snap, counterKey, 1)
    }

    fun appendA11yGap(snap: TelemetryDaySnapshot, gapSec: Int, hhmmss: String, maxKeep: Int = 24) {
        val entry = "$hhmmss (+${gapSec}s)"
        snap.a11yGapLog.add(0, entry)
        while (snap.a11yGapLog.size > maxKeep.coerceAtLeast(1)) {
            snap.a11yGapLog.removeAt(snap.a11yGapLog.lastIndex)
        }
        incrementCounter(snap, "a11y_watchdog_gap_30s", 1)
    }

    fun appendSessionTrace(snap: TelemetryDaySnapshot, event: SessionTraceEvent, maxKeep: Int = 180) {
        val cleanScreen = event.screen.trim().take(28)
        val cleanAction = event.action.trim().take(36)
        if (cleanScreen.isEmpty() || cleanAction.isEmpty()) return
        val safeEvent = SessionTraceEvent(
            ts = event.ts.trim().take(16),
            screen = cleanScreen,
            action = cleanAction,
            detail = event.detail.trim().replace('\n', ' ').replace('|', '｜').take(90),
            dwellSec = event.dwellSec.coerceIn(0, 86_400),
        )
        snap.sessionTrace.add(safeEvent)
        val cap = maxKeep.coerceAtLeast(1)
        while (snap.sessionTrace.size > cap) {
            snap.sessionTrace.removeAt(0)
        }
    }

    fun buildBehaviorTraceMarkdown(snap: TelemetryDaySnapshot, maxLines: Int = 35): String {
        if (snap.sessionTrace.isEmpty()) return ""
        val cap = maxLines.coerceIn(5, 180)
        val recent = snap.sessionTrace.takeLast(cap)

        val stats = linkedMapOf<String, IntArray>() // [0]=visits, [1]=dwellSecSum, [2]=abandons
        snap.sessionTrace.forEach { ev ->
            val arr = stats.getOrPut(ev.screen) { IntArray(3) }
            if (ev.action == "enter") arr[0] += 1
            if (ev.action.startsWith("exit_")) {
                arr[1] += ev.dwellSec
                if (ev.action == "exit_abandoned") arr[2] += 1
            }
        }

        val sb = StringBuilder()
        sb.append("## 🔎 今日细粒度页面与功能轨迹（最近 ").append(recent.size).append(" 条）\n")
        if (stats.isNotEmpty()) {
            val summaryParts = stats.entries.map { (scr, arr) ->
                val visits = arr[0].coerceAtLeast(1)
                val avgDwell = arr[1] / visits
                if (arr[2] > 0) "$scr:${visits}次/均${avgDwell}s(放弃${arr[2]})" else "$scr:${visits}次/均${avgDwell}s"
            }
            sb.append("- **页面停留与退出汇总**：").append(summaryParts.joinToString(" · ")).append("\n\n")
        }
        sb.append("| 时间 | 页面 | 动作 | 停留 | 细节 |\n")
        sb.append("|---|---|---|---:|---|\n")
        recent.forEach { ev ->
            val dwellLabel = if (ev.dwellSec > 0) "${ev.dwellSec}s" else "-"
            sb.append("| ").append(ev.ts.ifBlank { "-" })
                .append(" | ").append(ev.screen)
                .append(" | ").append(ev.action)
                .append(" | ").append(dwellLabel)
                .append(" | ").append(ev.detail.ifBlank { "-" })
                .append(" |\n")
        }
        return sb.toString().trimEnd()
    }

    fun decodeSnapshot(rawJson: String?, day: String): TelemetryDaySnapshot {
        val fallback = TelemetryDaySnapshot(day = day)
        val trimmed = rawJson?.trim().orEmpty()
        if (trimmed.isEmpty()) return fallback
        val root = runCatching { AnchorJson.parse(trimmed) as? Map<*, *> }.getOrNull() ?: return fallback

        val counters = linkedMapOf<String, Int>()
        val rawCounters = root["counters"] as? Map<*, *>
        rawCounters?.forEach { (k, v) ->
            val key = k?.toString()?.trim().orEmpty()
            val num = (v as? Number)?.toInt()
            if (key.isNotEmpty() && num != null) {
                counters[key] = num.coerceAtLeast(0)
            }
        }

        val crashes = mutableListOf<CrashRecord>()
        val rawCrashes = root["recentCrashes"] as? List<*>
        rawCrashes?.forEach { item ->
            val m = item as? Map<*, *> ?: return@forEach
            crashes.add(
                CrashRecord(
                    tsIso = (m["tsIso"] as? String).orEmpty(),
                    source = (m["source"] as? String).orEmpty(),
                    thread = (m["thread"] as? String).orEmpty(),
                    summary = (m["summary"] as? String).orEmpty(),
                    stackTop = (m["stackTop"] as? String).orEmpty(),
                ),
            )
        }

        val gaps = mutableListOf<String>()
        val rawGaps = root["a11yGapLog"] as? List<*>
        rawGaps?.forEach { item ->
            val line = item?.toString()?.trim().orEmpty()
            if (line.isNotEmpty()) gaps.add(line)
        }

        val outMap = root["dailyOutput"] as? Map<*, *>
        val out = if (outMap != null) {
            DailyOutputMetrics(
                studyMin = (outMap["studyMin"] as? Number)?.toInt() ?: 0,
                aiMin = (outMap["aiMin"] as? Number)?.toInt() ?: 0,
                greyMin = (outMap["greyMin"] as? Number)?.toInt() ?: 0,
                liveOnlineMin = (outMap["liveOnlineMin"] as? Number)?.toInt() ?: 0,
                verificationsDone = (outMap["verificationsDone"] as? Number)?.toInt() ?: 0,
                dailyTargetSlots = (outMap["dailyTargetSlots"] as? Number)?.toInt() ?: 16,
                openSlicesCount = (outMap["openSlicesCount"] as? Number)?.toInt() ?: 0,
                doneSlicesCount = (outMap["doneSlicesCount"] as? Number)?.toInt() ?: 0,
                breakBankMin = (outMap["breakBankMin"] as? Number)?.toInt() ?: 0,
                strikesIn10m = (outMap["strikesIn10m"] as? Number)?.toInt() ?: 0,
                a11yAliveNow = outMap["a11yAliveNow"] as? Boolean ?: false,
                shizukuAliveNow = outMap["shizukuAliveNow"] as? Boolean ?: false,
                desktopReclaimEnabled = outMap["desktopReclaimEnabled"] as? Boolean ?: true,
                sanctuaryMode = (outMap["sanctuaryMode"] as? String).orEmpty().ifBlank { "trial_soft" },
            )
        } else {
            DailyOutputMetrics()
        }

        val traces = mutableListOf<SessionTraceEvent>()
        val rawTraces = root["sessionTrace"] as? List<*>
        rawTraces?.forEach { item ->
            val m = item as? Map<*, *> ?: return@forEach
            val scr = (m["screen"] as? String).orEmpty()
            val act = (m["action"] as? String).orEmpty()
            if (scr.isNotBlank() && act.isNotBlank()) {
                traces.add(
                    SessionTraceEvent(
                        ts = (m["ts"] as? String).orEmpty(),
                        screen = scr,
                        action = act,
                        detail = (m["detail"] as? String).orEmpty(),
                        dwellSec = (m["dwellSec"] as? Number)?.toInt()?.coerceIn(0, 86_400) ?: 0,
                    ),
                )
            }
        }

        return TelemetryDaySnapshot(
            schemaVersion = (root["schemaVersion"] as? String).orEmpty().ifBlank { "v18.1" },
            day = (root["day"] as? String).orEmpty().ifBlank { day },
            appVersion = (root["appVersion"] as? String).orEmpty().ifBlank { "18.1.0-fish-anchor" },
            deviceModel = (root["deviceModel"] as? String).orEmpty(),
            generatedAtIso = (root["generatedAtIso"] as? String).orEmpty(),
            counters = counters,
            recentCrashes = crashes,
            a11yGapLog = gaps,
            dailyOutput = out,
            sessionTrace = traces,
        )
    }

    fun encodeSnapshot(snap: TelemetryDaySnapshot): String {
        val sortedCounters = linkedMapOf<String, Int>()
        snap.counters.keys.sorted().forEach { k ->
            sortedCounters[k] = snap.counters[k] ?: 0
        }
        val payload = linkedMapOf<String, Any?>(
            "schemaVersion" to snap.schemaVersion,
            "day" to snap.day,
            "appVersion" to snap.appVersion,
            "deviceModel" to snap.deviceModel,
            "generatedAtIso" to snap.generatedAtIso,
            "dailyOutput" to linkedMapOf(
                "studyMin" to snap.dailyOutput.studyMin,
                "aiMin" to snap.dailyOutput.aiMin,
                "greyMin" to snap.dailyOutput.greyMin,
                "liveOnlineMin" to snap.dailyOutput.liveOnlineMin,
                "verificationsDone" to snap.dailyOutput.verificationsDone,
                "dailyTargetSlots" to snap.dailyOutput.dailyTargetSlots,
                "openSlicesCount" to snap.dailyOutput.openSlicesCount,
                "doneSlicesCount" to snap.dailyOutput.doneSlicesCount,
                "breakBankMin" to snap.dailyOutput.breakBankMin,
                "strikesIn10m" to snap.dailyOutput.strikesIn10m,
                "a11yAliveNow" to snap.dailyOutput.a11yAliveNow,
                "shizukuAliveNow" to snap.dailyOutput.shizukuAliveNow,
                "desktopReclaimEnabled" to snap.dailyOutput.desktopReclaimEnabled,
                "sanctuaryMode" to snap.dailyOutput.sanctuaryMode,
            ),
            "counters" to sortedCounters,
            "a11yGapLog" to snap.a11yGapLog.toList(),
            "recentCrashes" to snap.recentCrashes.map { c ->
                linkedMapOf(
                    "tsIso" to c.tsIso,
                    "source" to c.source,
                    "thread" to c.thread,
                    "summary" to c.summary,
                    "stackTop" to c.stackTop,
                )
            },
            "sessionTrace" to snap.sessionTrace.map { t ->
                linkedMapOf<String, Any?>(
                    "ts" to t.ts,
                    "screen" to t.screen,
                    "action" to t.action,
                    "detail" to t.detail,
                    "dwellSec" to t.dwellSec,
                )
            },
        )
        return AnchorJson.encode(payload)
    }

    fun buildGitHubContentsPayload(
        jsonContent: String,
        commitMessage: String,
        existingSha: String?,
        branch: String = "main",
    ): String {
        val encoded = Base64.getEncoder().encodeToString(jsonContent.toByteArray(StandardCharsets.UTF_8))
        val map = linkedMapOf<String, Any?>(
            "message" to commitMessage,
            "content" to encoded,
            "branch" to branch,
        )
        val cleanSha = existingSha?.trim().orEmpty()
        if (cleanSha.isNotEmpty()) {
            map["sha"] = cleanSha
        }
        return AnchorJson.encode(map)
    }
}
