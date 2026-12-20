package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import java.util.Calendar
import java.util.TimeZone

enum class UsageBucket(val label: String) {
    L1_STUDY("正事工具"),
    L2_AI("AI共脑"),
    L35_GREY_ZONE("微信与浏览器灰区"),
    L4_ENTERTAINMENT("纯娱乐黑名单"),
    OTHER("其他生活与系统"),
    ;

    companion object {
        fun fromName(name: String?): UsageBucket =
            entries.firstOrNull { it.name.equals(name?.trim(), ignoreCase = true) } ?: OTHER
    }
}

enum class EnergyMode {
    NORMAL_SPRINT,
    ERRAND_WORKDAY,
}

data class RawUsageEvent(
    val pkg: String,
    val type: Int,
    val timestampWall: Long,
) {
    companion object {
        const val TYPE_RESUMED = 1
        const val TYPE_PAUSED = 2
        const val TYPE_SCREEN_INTERACTIVE = 15
        const val TYPE_SCREEN_NON_INTERACTIVE = 16
        const val TYPE_KEYGUARD_SHOWN = 17
        const val TYPE_KEYGUARD_HIDDEN = 18
    }
}

data class AppDailyUsage(
    val day: String,
    val pkg: String,
    val appLabel: String,
    val bucket: UsageBucket,
    val foregroundMin: Int,
    val foregroundSec: Int = foregroundMin * 60,
    val launchesOrHits: Int = 0,
    val exemptedMin: Int = 0,
)

data class DailyUsageSummary(
    val day: String,
    val studyMin: Int,
    val aiMin: Int,
    val rawGreyZoneMin: Int,
    val exemptedWorkdayGreyMin: Int,
    val entertainmentMin: Int,
    val blacklistAttempts: Int,
    val topApps: List<AppDailyUsage>,
    val unlockCount: Int = 0,
    val appSwitchCount: Int = 0,
    val longestStudyBlockMin: Int = 0,
    val firstActiveHhmm: String = "",
    val lastActiveHhmm: String = "",
    val hourlyStudyMin: List<Int> = List(24) { 0 },
    val hourlyGreyMin: List<Int> = List(24) { 0 },
    val hourlyTotalMin: List<Int> = List(24) { 0 },
    val hourlyAiMin: List<Int> = List(24) { 0 },
    val hourlyEntMin: List<Int> = List(24) { 0 },
) {
    val effectiveGreyZoneMin: Int
        get() = (rawGreyZoneMin - exemptedWorkdayGreyMin).coerceAtLeast(0)

    val coreInvestedMin: Int
        get() = studyMin + aiMin

    fun toBriefLine(): String {
        val greyNote = if (exemptedWorkdayGreyMin > 0) {
            "灰区${effectiveGreyZoneMin}m(已豁免白班${exemptedWorkdayGreyMin}m)"
        } else {
            "微信浏览器${rawGreyZoneMin}m"
        }
        val entNote = if (entertainmentMin > 0 || blacklistAttempts > 0) {
            "纯娱乐${entertainmentMin}m(打开${blacklistAttempts}次)"
        } else {
            "纯娱乐0m"
        }
        val pulseNote = if (unlockCount > 0 || appSwitchCount > 0) {
            " · 解锁${unlockCount}次/切屏${appSwitchCount}次"
        } else ""
        return "正事${studyMin}m · AI${aiMin}m · $greyNote · $entNote$pulseNote"
    }
}

/**
 * Pure JVM-testable 4-column telemetry aggregator (`正事 / AI / 微信浏览器灰区 / 纯娱乐黑名单`)
 * with workday daytime exemption (`09:00-18:00` etc.) for office/errand flexibility.
 */
object UsageModels {
    fun classifyPackage(
        pkg: String,
        blacklistPkgs: Collection<String>,
        studyToolPkgs: Collection<String>,
        ownPackage: String = ProtectedAppPolicy.OWN_PACKAGE,
    ): UsageBucket {
        val clean = pkg.trim()
        return when {
            clean == ownPackage || clean in ProtectedAppPolicy.GEMINI_PACKAGES -> UsageBucket.L2_AI
            clean in blacklistPkgs -> UsageBucket.L4_ENTERTAINMENT
            clean in studyToolPkgs -> UsageBucket.L1_STUDY
            clean in ProtectedAppPolicy.DEFAULT_L35_GREY_ZONE -> UsageBucket.L35_GREY_ZONE
            else -> UsageBucket.OTHER
        }
    }

    fun aggregateEvents(
        day: String,
        events: List<RawUsageEvent>,
        labelsByPkg: Map<String, String>,
        blacklistPkgs: Collection<String>,
        studyToolPkgs: Collection<String>,
        ownPackage: String = ProtectedAppPolicy.OWN_PACKAGE,
        energyMode: EnergyMode = EnergyMode.NORMAL_SPRINT,
        workdayExemptStartHour: Int = 9,
        workdayExemptEndHour: Int = 18,
        dayStartWall: Long,
        nowWall: Long,
    ): DailyUsageSummary {
        val sorted = events.filter { it.timestampWall in 1L..nowWall }.sortedBy { it.timestampWall }
        var activePkg = ""
        var activeStart = 0L
        val secByPkg = HashMap<String, Long>()
        val hitsByPkg = HashMap<String, Int>()
        val exemptedSecByPkg = HashMap<String, Long>()
        var exemptedGreySec = 0L
        var keyguardHiddenCount = 0
        var screenInteractiveCount = 0
        var appSwitchCount = 0
        var firstActiveMs = Long.MAX_VALUE
        var lastActiveMs = 0L
        var studyChainStart = 0L
        var studyChainEnd = 0L
        var longestStudyChainMs = 0L
        val hourlyStudySec = LongArray(24)
        val hourlyAiSec = LongArray(24)
        val hourlyGreySec = LongArray(24)
        val hourlyEntSec = LongArray(24)
        val hourlyTotalSec = LongArray(24)
        val tz = TimeZone.getTimeZone("Asia/Shanghai")

        fun recordHourly(s: Long, e: Long, bucket: UsageBucket) {
            var cursor = s
            while (cursor < e) {
                val cal = Calendar.getInstance(tz).apply { timeInMillis = cursor }
                val hr = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val nextHourStart = cal.timeInMillis + 3_600_000L
                val segEnd = minOf(e, nextHourStart)
                val segSec = ((segEnd - cursor) / 1000L).coerceAtLeast(0L)
                hourlyTotalSec[hr] += segSec
                when (bucket) {
                    UsageBucket.L1_STUDY -> hourlyStudySec[hr] += segSec
                    UsageBucket.L2_AI -> {
                        hourlyStudySec[hr] += segSec
                        hourlyAiSec[hr] += segSec
                    }
                    UsageBucket.L35_GREY_ZONE -> hourlyGreySec[hr] += segSec
                    UsageBucket.L4_ENTERTAINMENT -> hourlyEntSec[hr] += segSec
                    UsageBucket.OTHER -> Unit
                }
                cursor = segEnd.coerceAtLeast(cursor + 1_000L)
            }
        }

        fun closeSession(endWall: Long) {
            if (activePkg.isEmpty() || activeStart <= 0L) {
                activePkg = ""
                activeStart = 0L
                return
            }
            val s = maxOf(activeStart, dayStartWall)
            val e = minOf(endWall, nowWall)
            if (e > s) {
                val durSec = ((e - s) / 1000L).coerceAtMost(6 * 3600L)
                val clampedEnd = s + durSec * 1000L
                if (durSec > 0L) {
                    secByPkg[activePkg] = (secByPkg[activePkg] ?: 0L) + durSec
                    val bucket = classifyPackage(activePkg, blacklistPkgs, studyToolPkgs, ownPackage)
                    if (!ProtectedAppPolicy.isLauncherPackage(activePkg)) {
                        firstActiveMs = minOf(firstActiveMs, s)
                        lastActiveMs = maxOf(lastActiveMs, clampedEnd)
                        recordHourly(s, clampedEnd, bucket)
                    }
                    if (bucket == UsageBucket.L1_STUDY || bucket == UsageBucket.L2_AI) {
                        if (studyChainStart <= 0L || (s - studyChainEnd) > 90_000L) {
                            studyChainStart = s
                            studyChainEnd = clampedEnd
                        } else {
                            studyChainEnd = maxOf(studyChainEnd, clampedEnd)
                        }
                        longestStudyChainMs = maxOf(longestStudyChainMs, studyChainEnd - studyChainStart)
                    }
                    if (energyMode == EnergyMode.ERRAND_WORKDAY && bucket == UsageBucket.L35_GREY_ZONE) {
                        val cal = Calendar.getInstance(tz).apply { timeInMillis = s }
                        val startHr = cal.get(Calendar.HOUR_OF_DAY)
                        if (workdayExemptStartHour < workdayExemptEndHour &&
                            startHr in workdayExemptStartHour until workdayExemptEndHour
                        ) {
                            exemptedGreySec += durSec
                            exemptedSecByPkg[activePkg] = (exemptedSecByPkg[activePkg] ?: 0L) + durSec
                        }
                    }
                }
            }
            activePkg = ""
            activeStart = 0L
        }

        for (ev in sorted) {
            when (ev.type) {
                RawUsageEvent.TYPE_KEYGUARD_HIDDEN -> {
                    if (ev.timestampWall >= dayStartWall) keyguardHiddenCount++
                }
                RawUsageEvent.TYPE_SCREEN_INTERACTIVE -> {
                    if (ev.timestampWall >= dayStartWall) screenInteractiveCount++
                }
                RawUsageEvent.TYPE_RESUMED -> {
                    if (ev.pkg != activePkg) {
                        closeSession(ev.timestampWall)
                        activePkg = ev.pkg
                        activeStart = ev.timestampWall
                        if (ev.timestampWall >= dayStartWall) {
                            hitsByPkg[ev.pkg] = (hitsByPkg[ev.pkg] ?: 0) + 1
                            if (!ProtectedAppPolicy.isLauncherPackage(ev.pkg)) {
                                appSwitchCount++
                            }
                        }
                    }
                }
                RawUsageEvent.TYPE_PAUSED -> {
                    if (ev.pkg == activePkg) {
                        closeSession(ev.timestampWall)
                    }
                }
                RawUsageEvent.TYPE_SCREEN_NON_INTERACTIVE,
                RawUsageEvent.TYPE_KEYGUARD_SHOWN -> closeSession(ev.timestampWall)
            }
        }
        closeSession(nowWall)

        var studySec = 0L
        var aiSec = 0L
        var greySec = 0L
        var entSec = 0L
        var blacklistHits = 0
        val appRows = ArrayList<AppDailyUsage>()

        for ((pkg, sec) in secByPkg) {
            if (ProtectedAppPolicy.isLauncherPackage(pkg)) continue
            val bucket = classifyPackage(pkg, blacklistPkgs, studyToolPkgs, ownPackage)
            val min = (sec / 60L).toInt()
            val hits = hitsByPkg[pkg] ?: 0
            when (bucket) {
                UsageBucket.L1_STUDY -> studySec += sec
                UsageBucket.L2_AI -> aiSec += sec
                UsageBucket.L35_GREY_ZONE -> greySec += sec
                UsageBucket.L4_ENTERTAINMENT -> {
                    entSec += sec
                    blacklistHits += hits
                }
                UsageBucket.OTHER -> Unit
            }
            if (min > 0 || bucket == UsageBucket.L4_ENTERTAINMENT) {
                appRows.add(
                    AppDailyUsage(
                        day = day,
                        pkg = pkg,
                        appLabel = labelsByPkg[pkg]?.takeIf { it.isNotBlank() } ?: pkg.substringAfterLast('.'),
                        bucket = bucket,
                        foregroundMin = min,
                        foregroundSec = sec.toInt(),
                        launchesOrHits = hits,
                        exemptedMin = ((exemptedSecByPkg[pkg] ?: 0L) / 60L).toInt(),
                    ),
                )
            }
        }

        fun fmtHhmm(ms: Long): String {
            if (ms <= 0L || ms == Long.MAX_VALUE) return ""
            val cal = Calendar.getInstance(tz).apply { timeInMillis = ms }
            return "%02d:%02d".format(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        }

        return DailyUsageSummary(
            day = day,
            studyMin = (studySec / 60L).toInt(),
            aiMin = (aiSec / 60L).toInt(),
            rawGreyZoneMin = (greySec / 60L).toInt(),
            exemptedWorkdayGreyMin = (exemptedGreySec / 60L).toInt(),
            entertainmentMin = (entSec / 60L).toInt(),
            blacklistAttempts = blacklistHits,
            topApps = appRows.sortedByDescending { it.foregroundSec }.take(30),
            unlockCount = if (keyguardHiddenCount > 0) keyguardHiddenCount else screenInteractiveCount,
            appSwitchCount = appSwitchCount,
            longestStudyBlockMin = (longestStudyChainMs / 60_000L).toInt(),
            firstActiveHhmm = fmtHhmm(firstActiveMs),
            lastActiveHhmm = fmtHhmm(lastActiveMs),
            hourlyStudyMin = hourlyStudySec.map { (it / 60L).toInt() },
            hourlyGreyMin = hourlyGreySec.map { (it / 60L).toInt() },
            hourlyTotalMin = hourlyTotalSec.map { (it / 60L).toInt() },
            hourlyAiMin = hourlyAiSec.map { (it / 60L).toInt() },
            hourlyEntMin = hourlyEntSec.map { (it / 60L).toInt() },
        )
    }

    fun formatHourlyTimeline(summary: DailyUsageSummary): String {
        val lines = ArrayList<String>()
        for (h in 0..23) {
            val tot = summary.hourlyTotalMin.getOrElse(h) { 0 }
            val st = summary.hourlyStudyMin.getOrElse(h) { 0 }
            val gr = summary.hourlyGreyMin.getOrElse(h) { 0 }
            if (tot <= 0 && st <= 0 && gr <= 0) continue
            val stBars = "█".repeat((st / 5).coerceIn(if (st > 0) 1 else 0, 12))
            val grBars = "▓".repeat((gr / 5).coerceIn(if (gr > 0) 1 else 0, 12))
            val parts = ArrayList<String>()
            if (st > 0) parts.add("正事${st}m")
            if (gr > 0) parts.add("灰区${gr}m")
            if (parts.isEmpty()) parts.add("总亮屏${tot}m")
            lines.add("%02dh %s%s (%s)".format(h, stBars, grBars, parts.joinToString("/")))
        }
        return if (lines.isEmpty()) "今日尚无分时段活动记录" else lines.joinToString("\n")
    }

    /**
     * Detects continuous grey-zone (WeChat/Browser) leaking over the recent `windowMin` window
     * for lightweight guardian sniping, respecting `ERRAND_WORKDAY` daytime exemption.
     */
    fun detectRecentGreyLeakMin(
        events: List<RawUsageEvent>,
        nowWall: Long,
        windowMin: Int = 35,
        blacklistPkgs: Set<String>,
        studyToolPkgs: Set<String>,
        energyMode: EnergyMode,
        ownPackage: String = ProtectedAppPolicy.OWN_PACKAGE,
        workdayExemptStartHour: Int = 9,
        workdayExemptEndHour: Int = 18,
    ): Int {
        if (events.isEmpty() || nowWall <= 0L) return 0
        val winStart = nowWall - windowMin.coerceIn(10, 120) * 60_000L
        val tz = TimeZone.getTimeZone("Asia/Shanghai")
        val sorted = events.sortedBy { it.timestampWall }
        var activePkg = ""
        var activeStart = 0L
        var greySec = 0L

        fun closeInterval(endWall: Long) {
            if (activePkg.isNotEmpty() && activeStart > 0L) {
                val s = maxOf(activeStart, winStart)
                val e = minOf(endWall, nowWall)
                if (e > s && !ProtectedAppPolicy.isLauncherPackage(activePkg)) {
                    val bucket = classifyPackage(activePkg, blacklistPkgs, studyToolPkgs, ownPackage)
                    if (bucket == UsageBucket.L35_GREY_ZONE) {
                        var exempt = false
                        if (energyMode == EnergyMode.ERRAND_WORKDAY && workdayExemptStartHour < workdayExemptEndHour) {
                            val cal = Calendar.getInstance(tz).apply { timeInMillis = s }
                            val hr = cal.get(Calendar.HOUR_OF_DAY)
                            val dow = cal.get(Calendar.DAY_OF_WEEK)
                            val isWeekday = dow != Calendar.SATURDAY && dow != Calendar.SUNDAY
                            if (isWeekday && hr in workdayExemptStartHour until workdayExemptEndHour) {
                                exempt = true
                            }
                        }
                        if (!exempt) {
                            greySec += (e - s) / 1000L
                        }
                    }
                }
            }
            activePkg = ""
            activeStart = 0L
        }

        for (ev in sorted) {
            when (ev.type) {
                RawUsageEvent.TYPE_RESUMED -> {
                    if (ev.pkg != activePkg) {
                        closeInterval(ev.timestampWall)
                        activePkg = ev.pkg
                        activeStart = ev.timestampWall
                    }
                }
                RawUsageEvent.TYPE_PAUSED -> if (ev.pkg == activePkg) closeInterval(ev.timestampWall)
                RawUsageEvent.TYPE_SCREEN_NON_INTERACTIVE,
                RawUsageEvent.TYPE_KEYGUARD_SHOWN -> closeInterval(ev.timestampWall)
            }
        }
        closeInterval(nowWall)
        return (greySec / 60L).toInt()
    }
}

private fun ProtectedAppPolicy.isLauncherPackage(pkg: String): Boolean {
    val low = pkg.trim().lowercase()
    return low.contains("launcher") || low.endsWith(".home") || low.contains("trebuchet")
}
