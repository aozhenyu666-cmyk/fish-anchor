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
            return YumaoApiAgent.copyExternalBriefAndLaunchGemini(app)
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
