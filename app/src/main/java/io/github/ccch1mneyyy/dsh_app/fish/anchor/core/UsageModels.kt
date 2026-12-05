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

data class RawUsageEvent(
    val pkg: String,
    val type: Int,
    val timestampWall: Long,
) {
    companion object {
        const val TYPE_RESUMED = 1
        const val TYPE_PAUSED = 2
        const val TYPE_SCREEN_NON_INTERACTIVE = 16
        const val TYPE_KEYGUARD_SHOWN = 17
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
        return "正事${studyMin}m · AI${aiMin}m · $greyNote · $entNote"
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
        val tz = TimeZone.getTimeZone("Asia/Shanghai")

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
                if (durSec > 0L) {
                    secByPkg[activePkg] = (secByPkg[activePkg] ?: 0L) + durSec
                    if (energyMode == EnergyMode.ERRAND_WORKDAY &&
                        classifyPackage(activePkg, blacklistPkgs, studyToolPkgs, ownPackage) == UsageBucket.L35_GREY_ZONE
                    ) {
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
                RawUsageEvent.TYPE_RESUMED -> {
                    if (ev.pkg != activePkg) {
                        closeSession(ev.timestampWall)
                        activePkg = ev.pkg
                        activeStart = ev.timestampWall
                        if (ev.timestampWall >= dayStartWall) {
                            hitsByPkg[ev.pkg] = (hitsByPkg[ev.pkg] ?: 0) + 1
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

        return DailyUsageSummary(
            day = day,
            studyMin = (studySec / 60L).toInt(),
            aiMin = (aiSec / 60L).toInt(),
            rawGreyZoneMin = (greySec / 60L).toInt(),
            exemptedWorkdayGreyMin = (exemptedGreySec / 60L).toInt(),
            entertainmentMin = (entSec / 60L).toInt(),
            blacklistAttempts = blacklistHits,
            topApps = appRows.sortedByDescending { it.foregroundSec }.take(30),
        )
    }
}

private fun ProtectedAppPolicy.isLauncherPackage(pkg: String): Boolean {
    val low = pkg.trim().lowercase()
    return low.contains("launcher") || low.endsWith(".home") || low.contains("trebuchet")
}
