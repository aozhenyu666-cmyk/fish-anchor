package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.*
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextPrefs
import java.util.Calendar
import java.util.TimeZone

/**
 * Dual-source foreground usage collector with explicit `meta_tool` & `ai_chat` split buckets (N04)
 * so modifying tools or chatting with AI never masquerades as real study/output time.
 */
object UsageStatsCollector {
    private val META_TOOL_PACKAGES = setOf(
        "com.termux",
        "com.github.android",
        "moe.shizuku.privileged.api",
        "com.fooview.android.fooview",
        "com.rhmsoft.code",
    )

    private val AI_CHAT_PACKAGES = setOf(
        "com.openai.chatgpt",
        "com.deepseek.chat",
        "com.anthropic.claude",
        "com.larus.nova",
        "com.google.android.apps.bard",
        "com.moonshot.kimichat",
    )

    fun isMetaTool(pkg: String, ownPkg: String): Boolean =
        pkg == ownPkg || pkg in META_TOOL_PACKAGES || pkg.contains("vscode", true) || pkg.contains("cursor", true)

    fun isAiChat(pkg: String): Boolean =
        pkg in AI_CHAT_PACKAGES

    fun hasPermission(context: Context): Boolean = runCatching {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return false
        val end = System.currentTimeMillis()
        val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, end - 3_600_000L, end)
        !stats.isNullOrEmpty()
    }.getOrDefault(false)

    fun collectToday(context: Context, nowMs: Long = System.currentTimeMillis()): DailyUsageSummary {
        val app = context.applicationContext ?: context
        val dayKey = NextDb.todayKey(nowMs)
        val fallback = A11yUsageStopwatch.buildFallbackSummary(app, dayKey)
        val mergedSec = HashMap<String, Long>()
        fallback?.topApps?.forEach { mergedSec[it.pkg] = it.foregroundSec.toLong() }

        runCatching {
            val usm = app.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            if (usm != null) {
                val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply {
                    timeInMillis = nowMs
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }
                val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, cal.timeInMillis, nowMs)
                stats?.forEach { st ->
                    val pkg = st.packageName?.trim().orEmpty()
                    val sec = (st.totalTimeInForeground / 1000L).coerceAtLeast(0L)
                    if (pkg.isNotEmpty() && sec > 0L) mergedSec[pkg] = maxOf(mergedSec[pkg] ?: 0L, sec)
                }
            }
        }

        val blacklist = NextPrefs.blacklistPackages(app).toSet()
        val hybrid = NextPrefs.bufferHybridPackages(app).toSet()
        val studyTools = NextPrefs.studyToolPackages(app).toSet()
        val pm = app.packageManager

        var studySec = 0L
        var aiSec = 0L
        var greySec = 0L
        var entSec = 0L
        val apps = ArrayList<AppDailyUsage>()

        for ((pkg, sec) in mergedSec) {
            if (sec < 10L || pkg == app.packageName) continue
            val bucket = when {
                pkg in blacklist -> UsageBucket.L4_ENTERTAINMENT
                pkg in hybrid -> UsageBucket.L35_GREY_ZONE
                isAiChat(pkg) -> UsageBucket.L2_AI
                isMetaTool(pkg, app.packageName) -> UsageBucket.OTHER
                else -> UsageModels.classifyPackage(pkg, blacklist, studyTools, app.packageName)
            }
            when (bucket) {
                UsageBucket.L1_STUDY -> studySec += sec
                UsageBucket.L2_AI -> aiSec += sec
                UsageBucket.L35_GREY_ZONE -> greySec += sec
                UsageBucket.L4_ENTERTAINMENT -> entSec += sec
                else -> Unit
            }
            apps.add(
                AppDailyUsage(
                    day = dayKey, pkg = pkg,
                    appLabel = resolveLabel(pm, pkg),
                    bucket = bucket,
                    foregroundMin = ((sec + 29L) / 60L).toInt().coerceAtLeast(1),
                    foregroundSec = sec.toInt().coerceAtLeast(1),
                ),
            )
        }
        return DailyUsageSummary(
            day = dayKey,
            studyMin = ((studySec + 29L) / 60L).toInt(),
            aiMin = ((aiSec + 29L) / 60L).toInt(),
            rawGreyZoneMin = ((greySec + 29L) / 60L).toInt(),
            exemptedWorkdayGreyMin = 0,
            entertainmentMin = ((entSec + 29L) / 60L).toInt(),
            blacklistAttempts = NextPrefs.blacklistAttemptsToday(app, dayKey),
            topApps = apps.sortedByDescending { it.foregroundSec }.take(16),
            hourlyStudyMin = fallback?.hourlyStudyMin ?: List(24) { 0 },
            hourlyGreyMin = fallback?.hourlyGreyMin ?: List(24) { 0 },
            hourlyTotalMin = fallback?.hourlyTotalMin ?: List(24) { 0 },
            hourlyAiMin = fallback?.hourlyAiMin ?: List(24) { 0 },
            hourlyEntMin = fallback?.hourlyEntMin ?: List(24) { 0 },
        )
    }

    fun resolveSplitUsageMap(context: Context, nowMs: Long = System.currentTimeMillis()): Map<String, Any?> {
        val summary = collectToday(context, nowMs)
        val own = context.packageName
        val metaMin = summary.topApps.filter { isMetaTool(it.pkg, own) }.sumOf { it.foregroundMin }
        val commMin = summary.topApps.filter { it.pkg in setOf("com.tencent.mm", "com.tencent.mobileqq") }.sumOf { it.foregroundMin }
        val hybridMin = summary.topApps.filter { it.bucket == UsageBucket.L35_GREY_ZONE && it.pkg !in setOf("com.tencent.mm", "com.tencent.mobileqq") }.sumOf { it.foregroundMin }
        val realStudy = summary.studyMin
        val aiChat = summary.aiMin
        val ent = summary.entertainmentMin
        val totalSum = (realStudy + metaMin + aiChat + commMin + hybridMin + ent).coerceAtLeast(1)
        val focusPct = ((realStudy * 100) / totalSum).coerceIn(0, 100)
        val avoidancePct = (((metaMin + aiChat + ent) * 100) / totalSum).coerceIn(0, 100)

        return linkedMapOf(
            "studyMin" to realStudy, "metaToolMin" to metaMin, "aiChatMin" to aiChat, "commMin" to commMin,
            "hybridMin" to hybridMin, "entMin" to ent, "avoidancePct" to avoidancePct, "focusPct" to focusPct,
            "totalMin" to (realStudy + metaMin + aiChat + commMin + hybridMin + ent),
            "topApps" to summary.topApps.take(8).map {
                val tag = when {
                    isMetaTool(it.pkg, own) -> "造工具"
                    isAiChat(it.pkg) -> "聊AI"
                    it.bucket == UsageBucket.L1_STUDY -> "学习"
                    it.bucket == UsageBucket.L4_ENTERTAINMENT -> "娱乐"
                    it.bucket == UsageBucket.L35_GREY_ZONE -> "混合/通讯"
                    else -> "其他"
                }
                linkedMapOf("pkg" to it.pkg, "label" to it.appLabel, "min" to it.foregroundMin, "tag" to tag)
            },
        )
    }

    fun resolveLabel(pm: PackageManager, pkg: String): String = runCatching {
        val ai: ApplicationInfo = if (Build.VERSION.SDK_INT >= 33) {
            pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(pkg, 0)
        }
        pm.getApplicationLabel(ai).toString()
    }.getOrDefault(pkg.substringAfterLast('.'))

    fun getTodayPkgSeconds(context: Context, pkg: String): Int {
        val a11ySec = A11yUsageStopwatch.getTodaySecondsForPkg(context, pkg)
        val usmSec = collectToday(context).topApps.firstOrNull { it.pkg == pkg }?.foregroundSec ?: 0
        return maxOf(a11ySec, usmSec)
    }

    fun getTodayTotalEntertainmentSec(context: Context): Int {
        val blk = NextPrefs.blacklistPackages(context).toSet()
        val a11y = A11yUsageStopwatch.getTodayTotalEntertainmentSec(context, blk)
        val summary = collectToday(context)
        val usm = summary.topApps.filter { it.pkg in blk }.sumOf { it.foregroundSec }
        return maxOf(a11y, usm)
    }

    fun getTodayHighDopamineSec(context: Context, nowMs: Long = System.currentTimeMillis()): Int {
        val hd = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy.HIGH_DOPAMINE_PACKAGES
        val a11y = A11yUsageStopwatch.getTodayTotalEntertainmentSec(context, hd)
        val usm = collectToday(context, nowMs).topApps.filter { it.pkg in hd }.sumOf { it.foregroundSec }
        return maxOf(a11y, usm)
    }
}
