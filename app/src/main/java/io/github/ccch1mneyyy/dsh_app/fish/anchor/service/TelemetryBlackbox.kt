package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.os.Build
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.CrashRecord
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DailyOutputMetrics
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.SessionTraceEvent
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TelemetryBlackboxEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TelemetryDaySnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * V18.1 Zero-initiative Runtime Telemetry Blackbox & Private GitHub Sync:
 * - Persists daily JSON counters, crash stacktraces, a11y watchdog gaps & real focus output in filesDir/telemetry/.
 * - Silently syncs to the user's PRIVATE GitHub repository via Contents API when a fine-grained PAT is configured.
 */
object TelemetryBlackbox {
    private val exec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoTelemetry").apply { isDaemon = true }
    }
    private val fileLock = Any()
    private val crashHandlerInstalled = AtomicBoolean(false)
    private val screenEnterWallMs = ConcurrentHashMap<String, Long>()
    @Volatile private var prevWatchdogTickWallMs: Long = 0L
    @Volatile private var resetGapOnNextWake: Boolean = false

    private fun telemetryFile(app: Context, day: String): File {
        val dir = File(app.filesDir, "telemetry")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "$day.json")
    }

    private fun isoNow(wallMs: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss+08:00", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Shanghai")
        }.format(Date(wallMs))

    private fun hhmmssNow(wallMs: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Shanghai")
        }.format(Date(wallMs))

    private fun hhmmNow(wallMs: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("HH:mm", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Shanghai")
        }.format(Date(wallMs))

    private fun readSnapshotLocked(app: Context, day: String): TelemetryDaySnapshot {
        val file = telemetryFile(app, day)
        val raw = if (file.exists()) runCatching { file.readText(Charsets.UTF_8) }.getOrNull() else null
        return TelemetryBlackboxEngine.decodeSnapshot(raw, day)
    }

    private fun writeSnapshotLocked(app: Context, snap: TelemetryDaySnapshot) {
        val file = telemetryFile(app, snap.day)
        val json = TelemetryBlackboxEngine.encodeSnapshot(snap)
        file.writeText(json, Charsets.UTF_8)
    }

    fun installGlobalCrashHandler(context: Context) {
        if (!crashHandlerInstalled.compareAndSet(false, true)) return
        val app = context.applicationContext ?: context
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val now = System.currentTimeMillis()
                val day = YumaoDb.todayKey(now)
                synchronized(fileLock) {
                    val snap = readSnapshotLocked(app, day)
                    TelemetryBlackboxEngine.appendCrash(
                        snap,
                        CrashRecord(
                            tsIso = isoNow(now),
                            source = "uncaught_jvm",
                            thread = thread.name,
                            summary = "${throwable.javaClass.simpleName}: ${throwable.message.orEmpty()}",
                            stackTop = sw.toString(),
                        ),
                    )
                    writeSnapshotLocked(
                        app,
                        snap.copy(
                            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
                            generatedAtIso = isoNow(now),
                        ),
                    )
                }
            }
            prev?.uncaughtException(thread, throwable)
        }
    }

    fun recordEvent(context: Context, key: String, delta: Int = 1) {
        val app = context.applicationContext ?: context
        val clean = key.trim()
        if (clean.isEmpty()) return
        exec.execute {
            runCatching {
                val now = System.currentTimeMillis()
                val day = YumaoDb.todayKey(now)
                synchronized(fileLock) {
                    val snap = readSnapshotLocked(app, day)
                    TelemetryBlackboxEngine.incrementCounter(snap, clean, delta)
                    writeSnapshotLocked(app, snap.copy(generatedAtIso = isoNow(now)))
                }
            }
        }
    }

    fun recordTrace(
        context: Context,
        screen: String,
        action: String,
        detail: String = "",
        dwellSec: Int = 0,
    ) {
        val app = context.applicationContext ?: context
        val cleanScreen = screen.trim()
        val cleanAction = action.trim()
        if (cleanScreen.isEmpty() || cleanAction.isEmpty()) return
        val now = System.currentTimeMillis()
        val hhmmss = hhmmssNow(now)
        exec.execute {
            runCatching {
                val day = YumaoDb.todayKey(now)
                synchronized(fileLock) {
                    val snap = readSnapshotLocked(app, day)
                    TelemetryBlackboxEngine.appendSessionTrace(
                        snap,
                        SessionTraceEvent(
                            ts = hhmmss,
                            screen = cleanScreen,
                            action = cleanAction,
                            detail = detail,
                            dwellSec = dwellSec,
                        ),
                    )
                    writeSnapshotLocked(app, snap.copy(generatedAtIso = isoNow(now)))
                }
            }
        }
    }

    fun markScreenEnter(context: Context, screen: String, detail: String = "") {
        val clean = screen.trim()
        if (clean.isEmpty()) return
        screenEnterWallMs[clean] = System.currentTimeMillis()
        recordTrace(context, clean, "enter", detail, 0)
    }

    fun recordScreenExit(
        context: Context,
        screen: String,
        outcome: String = "leave",
        detail: String = "",
    ) {
        val clean = screen.trim()
        if (clean.isEmpty()) return
        val entered = screenEnterWallMs.remove(clean)
        val dwellSec = if (entered != null && entered > 0L) {
            ((System.currentTimeMillis() - entered) / 1000L).toInt().coerceIn(0, 86_400)
        } else 0
        recordTrace(context, clean, "exit_${outcome.trim().ifEmpty { "leave" }}", detail, dwellSec)
    }

    fun buildTodayTraceSummaryMarkdownSync(context: Context, maxLines: Int = 35): String {
        val app = context.applicationContext ?: context
        return runCatching {
            val day = YumaoDb.todayKey()
            synchronized(fileLock) {
                val snap = readSnapshotLocked(app, day)
                TelemetryBlackboxEngine.buildBehaviorTraceMarkdown(snap, maxLines)
            }
        }.getOrDefault("")
    }

    fun recordWebError(context: Context, source: String, message: String) {
        val app = context.applicationContext ?: context
        exec.execute {
            runCatching {
                val now = System.currentTimeMillis()
                val day = YumaoDb.todayKey(now)
                synchronized(fileLock) {
                    val snap = readSnapshotLocked(app, day)
                    TelemetryBlackboxEngine.appendCrash(
                        snap,
                        CrashRecord(
                            tsIso = isoNow(now),
                            source = source,
                            thread = "WebView",
                            summary = message,
                            stackTop = message,
                        ),
                    )
                    writeSnapshotLocked(app, snap.copy(generatedAtIso = isoNow(now)))
                }
            }
        }
    }

    fun recordScreenOff() {
        prevWatchdogTickWallMs = 0L
        resetGapOnNextWake = true
    }

    fun recordWatchdogTick(context: Context, nowMs: Long = System.currentTimeMillis()) {
        if (resetGapOnNextWake) {
            resetGapOnNextWake = false
            prevWatchdogTickWallMs = nowMs
            return
        }
        val prev = prevWatchdogTickWallMs
        prevWatchdogTickWallMs = nowMs
        if (prev <= 0L) return
        val gapMs = nowMs - prev
        if (gapMs < 35_000L) return
        val app = context.applicationContext ?: context
        val gapSec = (gapMs / 1000L).toInt()
        val hhmmss = hhmmssNow(nowMs)
        exec.execute {
            runCatching {
                val day = YumaoDb.todayKey(nowMs)
                synchronized(fileLock) {
                    val snap = readSnapshotLocked(app, day)
                    TelemetryBlackboxEngine.appendA11yGap(snap, gapSec, hhmmss)
                    writeSnapshotLocked(app, snap.copy(generatedAtIso = isoNow(nowMs)))
                }
            }
        }
    }

    fun getTodayQuickSummarySync(context: Context): Pair<Int, Int> {
        val app = context.applicationContext ?: context
        return runCatching {
            val day = YumaoDb.todayKey()
            synchronized(fileLock) {
                val snap = readSnapshotLocked(app, day)
                val totalEvents = snap.counters.values.sum()
                val crashes = (snap.counters["uncaught_crash"] ?: 0) + (snap.counters["webview_error"] ?: 0)
                totalEvents to crashes
            }
        }.getOrDefault(0 to 0)
    }

    fun buildEnrichedTodayJsonSync(context: Context): Pair<String, String> {
        val app = context.applicationContext ?: context
        val now = System.currentTimeMillis()
        val day = YumaoDb.todayKey(now)
        val db = YumaoDb.get(app)
        val usage = db.summarizeDays(1).firstOrNull()
        val verificationsDone = db.countTodayVerificationUnits(day).first
        val slices = db.listTodaySlices(day)
        val openCount = slices.count { it.status != "done" }
        val doneCount = slices.count { it.status == "done" }
        val (shizukuAlive, _) = runCatching { EntertainmentFreezeController.isShizukuReady() }.getOrDefault(false to "unknown")
        val metrics = DailyOutputMetrics(
            studyMin = usage?.studyMin ?: 0,
            aiMin = usage?.aiMin ?: 0,
            greyMin = usage?.effectiveGreyZoneMin ?: 0,
            liveOnlineMin = YumaoPrefs.todayLiveOnlineSec(app) / 60,
            verificationsDone = verificationsDone,
            dailyTargetSlots = YumaoPrefs.dailyTargetSlots(app),
            openSlicesCount = openCount,
            doneSlicesCount = doneCount,
            breakBankMin = YumaoPrefs.breakBankBalanceMin(app),
            strikesIn10m = YumaoPrefs.liveManualCloseTimestamps(app).count { it >= now - 600_000L },
            a11yAliveNow = AnchorA11yService.instance != null,
            shizukuAliveNow = shizukuAlive,
            desktopReclaimEnabled = YumaoPrefs.desktopReclaimEnabled(app),
            sanctuaryMode = YumaoPrefs.sanctuaryMode(app).code,
        )
        val pkgVer = runCatching {
            @Suppress("DEPRECATION")
            app.packageManager.getPackageInfo(app.packageName, 0).versionName.orEmpty()
        }.getOrDefault("18.1.0-fish-anchor").ifBlank { "18.1.0-fish-anchor" }

        synchronized(fileLock) {
            val cur = readSnapshotLocked(app, day)
            val refreshed = cur.copy(
                appVersion = pkgVer,
                deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
                generatedAtIso = isoNow(now),
                dailyOutput = metrics,
            )
            writeSnapshotLocked(app, refreshed)
            return day to TelemetryBlackboxEngine.encodeSnapshot(refreshed)
        }
    }

    fun pushTodayToGitHubAsync(
        context: Context,
        force: Boolean = false,
        onDone: ((Boolean, String) -> Unit)? = null,
    ) {
        val app = context.applicationContext ?: context
        exec.execute {
            val now = System.currentTimeMillis()
            if (!force && !YumaoPrefs.telemetryAutoPushEnabled(app)) {
                onDone?.invoke(false, "自动上报已关闭")
                return@execute
            }
            val lastPush = YumaoPrefs.lastTelemetryPushWallMs(app)
            if (!force && lastPush > 0L && (now - lastPush) < 3 * 3600_000L) {
                return@execute
            }
            val repo = TelemetryBlackboxEngine.validateRepoSlug(YumaoPrefs.telemetryGithubRepo(app))
            val token = YumaoPrefs.telemetryGithubToken(app).trim()
            if (repo == null) {
                val msg = "私有仓格式无效（应为 用户名/仓库名）"
                YumaoPrefs.setLastTelemetryPushStatus(app, msg)
                onDone?.invoke(false, msg)
                return@execute
            }
            if (token.isEmpty()) {
                val msg = "未填私有仓 Token（数据已本地持续记录）"
                YumaoPrefs.setLastTelemetryPushStatus(app, msg)
                onDone?.invoke(false, msg)
                return@execute
            }

            val result = runCatching {
                val (day, json) = buildEnrichedTodayJsonSync(app)
                val path = "logs/$day.json"
                val apiUrl = "https://api.github.com/repos/$repo/contents/$path"
                var existingSha: String? = null

                val getConn = (URL("$apiUrl?ref=main").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 12_000
                    readTimeout = 12_000
                    setRequestProperty("Authorization", "Bearer $token")
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                    setRequestProperty("User-Agent", "FishAnchor-Telemetry")
                }
                val getCode = getConn.responseCode
                if (getCode == 200) {
                    val body = getConn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val parsed = runCatching { AnchorJson.parse(body) as? Map<*, *> }.getOrNull()
                    existingSha = parsed?.get("sha") as? String
                }
                getConn.disconnect()

                val putBody = TelemetryBlackboxEngine.buildGitHubContentsPayload(
                    jsonContent = json,
                    commitMessage = "telemetry($day): sync FishAnchor runtime blackbox",
                    existingSha = existingSha,
                    branch = "main",
                )
                val putConn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "PUT"
                    doOutput = true
                    connectTimeout = 12_000
                    readTimeout = 12_000
                    setRequestProperty("Authorization", "Bearer $token")
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                    setRequestProperty("User-Agent", "FishAnchor-Telemetry")
                }
                putConn.outputStream.use { it.write(putBody.toByteArray(Charsets.UTF_8)) }
                val putCode = putConn.responseCode
                val errBody = if (putCode in 200..299) {
                    putConn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    ""
                } else {
                    putConn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty().take(120)
                }
                putConn.disconnect()

                if (putCode in 200..299) {
                    val okMsg = "已同步至 $repo/$path (${hhmmNow(now)})"
                    YumaoPrefs.setLastTelemetryPushWallMs(app, now)
                    YumaoPrefs.setLastTelemetryPushStatus(app, okMsg)
                    true to okMsg
                } else {
                    val errMsg = "GitHub 返回 HTTP $putCode ${errBody.replace("\n", " ").take(60)}".trim()
                    YumaoPrefs.setLastTelemetryPushStatus(app, errMsg)
                    false to errMsg
                }
            }.getOrElse { t ->
                val failMsg = "网络同步异常：${t.javaClass.simpleName}"
                YumaoPrefs.setLastTelemetryPushStatus(app, failMsg)
                false to failMsg
            }
            onDone?.invoke(result.first, result.second)
        }
    }
}
