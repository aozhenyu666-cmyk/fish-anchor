package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AppDailyUsage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BreakBankPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BreakHopAudit
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DailyUsageSummary
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GovernanceRules
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RawUsageEvent
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UsageBucket
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UsageModels
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pure local Android `UsageEvents` collector storing per-app daily usage into `YumaoDb`.
 */
object UsageStatsCollector {
    private val exec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YumaoUsageCollector").apply { isDaemon = true }
    }
    private val running = AtomicBoolean(false)
    @Volatile private var lastRefreshWallMs: Long = 0L

    fun hasUsageStatsAccess(context: Context): Boolean = runCatching {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    fun openUsageAccessSettings(context: Context) {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun refreshAsyncIfStale(context: Context, maxAgeMs: Long = 45_000L, onDone: (() -> Unit)? = null) {
        val app = context.applicationContext ?: context
        val now = System.currentTimeMillis()
        if ((now - lastRefreshWallMs >= maxAgeMs || maxAgeMs <= 0L) && running.compareAndSet(false, true)) {
            exec.execute {
                try {
                    collectRecentDaysSync(app, daysBack = 2)
                } finally {
                    running.set(false)
                    onDone?.invoke()
                }
            }
        }
    }

    fun collectRecentDaysSync(context: Context, daysBack: Int = 2): DailyUsageSummary? {
        val app = context.applicationContext ?: context
        val db = YumaoDb.get(app)
        val tz = TimeZone.getTimeZone("Asia/Shanghai")
        val nowWall = System.currentTimeMillis()
        val todayKeyNow = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayLifecycleEngine.logicalDayKey(nowWall)
        if (!hasUsageStatsAccess(app)) {
            val a11yFallback = A11yUsageStopwatch.buildFallbackSummary(app, todayKeyNow)
            if (a11yFallback != null) {
                db.replaceDayAppUsage(todayKeyNow, a11yFallback.topApps)
                db.upsertDayMetrics(a11yFallback)
            }
            lastRefreshWallMs = nowWall
            return a11yFallback
        }
        val usm = app.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
        if (usm == null) {
            val a11yFallback = A11yUsageStopwatch.buildFallbackSummary(app, todayKeyNow)
            if (a11yFallback != null) {
                db.replaceDayAppUsage(todayKeyNow, a11yFallback.topApps)
                db.upsertDayMetrics(a11yFallback)
            }
            return a11yFallback
        }
        var todaySummary: DailyUsageSummary? = null

        for (offset in 0..daysBack.coerceIn(0, 6)) {
            val cal = Calendar.getInstance(tz).apply {
                timeInMillis = nowWall - (4 * 3_600_000L)
                add(Calendar.DAY_OF_MONTH, -offset)
                set(Calendar.HOUR_OF_DAY, 4)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val dayStartWall = cal.timeInMillis
            val dayEndWall = if (offset == 0) nowWall else (dayStartWall + 86_400_000L - 1L)
            val dayKey = io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DayLifecycleEngine.logicalDayKey(dayStartWall + 4 * 3_600_000L)
            if (offset > 0 && db.listDayAppUsage(dayKey).isNotEmpty()) continue

            val summary = collectWindow(app, usm, db, dayKey, dayStartWall, dayEndWall, isToday = (offset == 0))
            if (offset == 0) todaySummary = summary
        }
        lastRefreshWallMs = nowWall
        return todaySummary
    }

    fun collectRecentDaysOnDemand(context: Context): DailyUsageSummary? =
        collectRecentDaysSync(context, daysBack = 6)

    fun queryTodayEventsSync(context: Context): List<RawUsageEvent>? {
        val app = context.applicationContext ?: context
        if (!hasUsageStatsAccess(app)) return null
        val usm = app.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val nowWall = System.currentTimeMillis()
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply {
            timeInMillis = nowWall - (4 * 3_600_000L)
            set(Calendar.HOUR_OF_DAY, 4)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val queryStart = (cal.timeInMillis - 30 * 60_000L).coerceAtLeast(0L)
        return queryRawEvents(usm, queryStart, nowWall)
    }

    fun queryTodayUnlockCountSync(context: Context): Int {
        val app = context.applicationContext ?: context
        val events = queryTodayEventsSync(app) ?: return 0
        val nowWall = System.currentTimeMillis()
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply {
            timeInMillis = nowWall - (4 * 3_600_000L)
            set(Calendar.HOUR_OF_DAY, 4)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val logicalStart = cal.timeInMillis
        return events.count { it.type == RawUsageEvent.TYPE_KEYGUARD_HIDDEN && it.timestampWall >= logicalStart }
    }

    /**
     * Cross-verifies foreground package via UsageEvents ACTIVITY_RESUMED over a short rolling window.
     */
    fun queryLatestResumedPackageSync(context: Context, lookbackMs: Long = 5_000L): String? = runCatching {
        val app = context.applicationContext ?: context
        if (!hasUsageStatsAccess(app)) return null
        val usm = app.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val end = System.currentTimeMillis()
        val start = (end - lookbackMs.coerceIn(1_000L, 30_000L)).coerceAtLeast(0L)
        val events = usm.queryEvents(start, end)
        val ev = UsageEvents.Event()
        var latestPkg: String? = null
        var latestTs = 0L
        while (events.hasNextEvent()) {
            events.getNextEvent(ev)
            val isResumed = ev.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                @Suppress("DEPRECATION")
                (ev.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND)
            if (isResumed && ev.timeStamp >= latestTs) {
                val p = ev.packageName?.trim()
                if (!p.isNullOrEmpty()) {
                    latestTs = ev.timeStamp
                    latestPkg = p
                }
            }
        }
        latestPkg
    }.getOrNull()

    private fun queryRawEvents(
        usm: UsageStatsManager,
        queryStart: Long,
        queryEnd: Long,
    ): List<RawUsageEvent>? {
        val eventsObj = runCatching { usm.queryEvents(queryStart, queryEnd) }.getOrNull() ?: return null
        val rawList = ArrayList<RawUsageEvent>()
        val ev = UsageEvents.Event()
        while (eventsObj.hasNextEvent()) {
            eventsObj.getNextEvent(ev)
            val pkg = ev.packageName.orEmpty()
            val t = when (ev.eventType) {
                1 -> RawUsageEvent.TYPE_RESUMED
                2, 23 -> RawUsageEvent.TYPE_PAUSED // V20: include ACTIVITY_STOPPED (23) per AppManager/MinST
                15 -> RawUsageEvent.TYPE_SCREEN_INTERACTIVE
                16 -> RawUsageEvent.TYPE_SCREEN_NON_INTERACTIVE
                17 -> RawUsageEvent.TYPE_KEYGUARD_SHOWN
                18 -> RawUsageEvent.TYPE_KEYGUARD_HIDDEN
                else -> continue
            }
            rawList.add(RawUsageEvent(pkg = pkg, type = t, timestampWall = ev.timeStamp))
        }
        return rawList.sortedBy { it.timestampWall }
    }

    fun queryRecentGreyLeakMinSync(context: Context, windowMin: Int = 35): Int {
        val app = context.applicationContext ?: context
        if (!hasUsageStatsAccess(app)) return 0
        val usm = app.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return 0
        val now = System.currentTimeMillis()
        val lookbackStart = (now - (windowMin.coerceIn(10, 120) + 30) * 60_000L).coerceAtLeast(0L)
        val rawList = queryRawEvents(usm, lookbackStart, now) ?: return 0
        val db = YumaoDb.get(app)
        val rules = db.rulesMap()
        val campaign = db.activeCampaign()
        return UsageModels.detectRecentGreyLeakMin(
            events = rawList,
            nowWall = now,
            windowMin = windowMin,
            blacklistPkgs = YumaoPrefs.blacklistPackages(app).toSet(),
            studyToolPkgs = YumaoPrefs.studyToolPackages(app).toSet(),
            energyMode = campaign.energyMode,
            ownPackage = app.packageName,
            workdayExemptStartHour = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_WORKDAY_EXEMPT_START, 9),
            workdayExemptEndHour = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_WORKDAY_EXEMPT_END, 18),
        )
    }

    fun auditActiveBreakHoppingSync(context: Context): BreakHopAudit? {
        val app = context.applicationContext ?: context
        val declaredPkg = YumaoPrefs.activeBreakPkg(app)
        val startWall = YumaoPrefs.activeBreakStartWallMs(app)
        if (declaredPkg.isBlank() || startWall <= 0L) return null
        if (!hasUsageStatsAccess(app)) return null
        val usm = app.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val now = System.currentTimeMillis()
        if (now <= startWall) return null
        val rawList = queryRawEvents(usm, (startWall - 60_000L).coerceAtLeast(0L), now) ?: return null
        return BreakBankPolicy.auditBreakAppHopping(
            events = rawList,
            breakStartWall = startWall,
            nowWall = now,
            declaredPkg = declaredPkg,
            blacklistPkgs = YumaoPrefs.blacklistPackages(app),
            ownPackage = app.packageName,
        )
    }

    private fun collectWindow(
        app: Context,
        usm: UsageStatsManager,
        db: YumaoDb,
        dayKey: String,
        dayStartWall: Long,
        dayEndWall: Long,
        isToday: Boolean = false,
    ): DailyUsageSummary? {
        val queryStart = (dayStartWall - 30 * 60_000L).coerceAtLeast(0L)
        val rawList = queryRawEvents(usm, queryStart, dayEndWall) ?: emptyList()

        val pm = app.packageManager
        val labelsByPkg = HashMap<String, String>()
        fun resolveAppName(pkg: String): String = labelsByPkg.getOrPut(pkg) {
            runCatching {
                val ai = if (Build.VERSION.SDK_INT >= 33) {
                    pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getApplicationInfo(pkg, 0)
                }
                pm.getApplicationLabel(ai).toString()
            }.getOrNull().orEmpty().ifBlank { pkg.substringAfterLast('.') }
        }
        for (e in rawList) {
            if (e.pkg.isNotEmpty()) resolveAppName(e.pkg)
        }

        val rules = db.rulesMap()
        val campaign = db.activeCampaign()
        val blacklistSet = YumaoPrefs.blacklistPackages(app).toSet()
        val studySet = YumaoPrefs.studyToolPackages(app).toSet()
        var summary = UsageModels.aggregateEvents(
            day = dayKey,
            events = rawList,
            labelsByPkg = labelsByPkg,
            blacklistPkgs = blacklistSet,
            studyToolPkgs = studySet,
            ownPackage = app.packageName,
            energyMode = campaign.energyMode,
            workdayExemptStartHour = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_WORKDAY_EXEMPT_START, 9),
            workdayExemptEndHour = GovernanceRules.resolveInt(rules, GovernanceRules.KEY_WORKDAY_EXEMPT_END, 18),
            dayStartWall = dayStartWall,
            nowWall = dayEndWall,
        )

        // Fallback 1: UsageStatsManager INTERVAL_DAILY if UsageEvents returned zero total screen minutes
        val eventsTotal = summary.studyMin + summary.aiMin + summary.effectiveGreyZoneMin + summary.entertainmentMin
        if (eventsTotal <= 0) {
            val statsFallback = runCatching {
                val list = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, dayStartWall, dayEndWall).orEmpty()
                if (list.isEmpty()) null
                else {
                    val msByPkg = HashMap<String, Long>()
                    for (st in list) {
                        val fg = st.totalTimeInForeground
                        if (fg >= 30_000L && !st.packageName.isNullOrBlank()) {
                            val p = st.packageName.trim()
                            msByPkg[p] = (msByPkg[p] ?: 0L) + fg
                        }
                    }
                    if (msByPkg.isEmpty()) null
                    else {
                        var sMin = 0
                        var aMin = 0
                        var gMin = 0
                        var eMin = 0
                        val appList = ArrayList<AppDailyUsage>()
                        for ((p, fgMs) in msByPkg) {
                            val mins = ((fgMs + 29_999L) / 60_000L).toInt().coerceAtLeast(1)
                            val bucket = UsageModels.classifyPackage(p, blacklistSet, studySet, app.packageName)
                            when (bucket) {
                                UsageBucket.L1_STUDY -> sMin += mins
                                UsageBucket.L2_AI -> aMin += mins
                                UsageBucket.L35_GREY_ZONE -> gMin += mins
                                UsageBucket.L4_ENTERTAINMENT -> eMin += mins
                                else -> Unit
                            }
                            appList.add(AppDailyUsage(dayKey, p, resolveAppName(p), bucket, mins, (fgMs / 1000L).toInt(), 0))
                        }
                        summary.copy(
                            studyMin = sMin,
                            aiMin = aMin,
                            rawGreyZoneMin = gMin,
                            entertainmentMin = eMin,
                            topApps = appList.sortedByDescending { it.foregroundMin }.take(25),
                        )
                    }
                }
            }.getOrNull()
            if (statsFallback != null) {
                summary = statsFallback
            }
        }

        // Fallback 2 (Today): Merge A11yUsageStopwatch if OS telemetry still shows 0 or sparse hours
        if (isToday) {
            val sw = A11yUsageStopwatch.buildFallbackSummary(app, dayKey)
            if (sw != null) {
                val curCore = summary.studyMin + summary.aiMin + summary.effectiveGreyZoneMin + summary.entertainmentMin
                val swCore = sw.studyMin + sw.aiMin + sw.effectiveGreyZoneMin + sw.entertainmentMin
                if (curCore <= 0 && swCore > 0) {
                    summary = sw
                } else if (curCore > 0) {
                    // Enrich empty hourly slots from local stopwatch if UsageEvents omitted some hours
                    val hS = IntArray(24) { summary.hourlyStudyMin.getOrElse(it) { 0 } }
                    val hA = IntArray(24) { summary.hourlyAiMin.getOrElse(it) { 0 } }
                    val hG = IntArray(24) { summary.hourlyGreyMin.getOrElse(it) { 0 } }
                    val hE = IntArray(24) { summary.hourlyEntMin.getOrElse(it) { 0 } }
                    val hT = IntArray(24) { summary.hourlyTotalMin.getOrElse(it) { 0 } }
                    for (hr in 0..23) {
                        val swTot = sw.hourlyTotalMin.getOrElse(hr) { 0 }
                        if (hT[hr] <= 0 && swTot > 0) {
                            hS[hr] = sw.hourlyStudyMin.getOrElse(hr) { 0 }
                            hA[hr] = sw.hourlyAiMin.getOrElse(hr) { 0 }
                            hG[hr] = sw.hourlyGreyMin.getOrElse(hr) { 0 }
                            hE[hr] = sw.hourlyEntMin.getOrElse(hr) { 0 }
                            hT[hr] = swTot
                        }
                    }
                    summary = summary.copy(
                        hourlyStudyMin = hS.toList(),
                        hourlyAiMin = hA.toList(),
                        hourlyGreyMin = hG.toList(),
                        hourlyEntMin = hE.toList(),
                        hourlyTotalMin = hT.toList(),
                    )
                }
            }
        }

        db.replaceDayAppUsage(dayKey, summary.topApps)
        db.upsertDayMetrics(summary)
        return summary
    }

    fun buildDetailedReportForAgent(context: Context, days: Int = 7): String {
        val app = context.applicationContext ?: context
        if (!hasUsageStatsAccess(app)) {
            return "手机未授予【使用情况访问权限(UsageStats)】，暂无法读取精确分 App 用时；请引导用户到功能总库授权。"
        }
        collectRecentDaysSync(app, daysBack = 5)
        val db = YumaoDb.get(app)
        val targetMin = GovernanceRules.resolveInt(db.rulesMap(), GovernanceRules.KEY_DAILY_STUDY_TARGET_MIN, 390)
        val summaries = db.summarizeDays(days.coerceIn(1, 30))
        if (summaries.isEmpty()) return "暂无已采集的屏幕使用时长数据。"

        val sb = StringBuilder()
        val today = summaries.first()
        val span = if (today.firstActiveHhmm.isNotBlank()) " · 活跃窗 ${today.firstActiveHhmm}~${today.lastActiveHhmm}" else ""
        sb.append("【今日 (${today.day}) 4 栏总账】${today.toBriefLine()}\n")
        sb.append("【节律深度】正事+AI ${today.coreInvestedMin}/${targetMin}m · 最长连续专注块 ${today.longestStudyBlockMin}m$span\n")
        if (today.topApps.isNotEmpty()) {
            sb.append("【今日分 App 明细（前 15 项）】\n")
            today.topApps.take(15).forEach { a ->
                val hitNote = if (a.launchesOrHits > 0) " · 打开${a.launchesOrHits}次" else ""
                sb.append("• [${a.bucket.label}] ${a.appLabel} (${a.pkg}): ${a.foregroundMin}m$hitNote\n")
            }
        }
        val hourly = UsageModels.formatHourlyTimeline(today)
        if (!hourly.contains("尚无")) {
            sb.append("【24h 分时段分布】\n$hourly\n")
        }
        sb.append("【长期均值】${db.buildLongTermStatsSummary(30)}\n")
        if (summaries.size > 1) {
            sb.append("【近 ${summaries.size.coerceAtMost(7)} 天对比】\n")
            summaries.drop(1).take(6).forEach { s ->
                sb.append("• ${s.day}: ${s.toBriefLine()} (最长块${s.longestStudyBlockMin}m)\n")
            }
        }
        return sb.toString().trim()
    }
}
