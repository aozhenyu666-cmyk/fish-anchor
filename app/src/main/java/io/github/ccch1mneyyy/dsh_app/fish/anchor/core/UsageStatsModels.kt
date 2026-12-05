package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import kotlin.math.roundToInt

/**
 * Raw UsageEvents session record decoupled from Android SDK types for pure JVM testing.
 */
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

data class AppUsageEntry(
    val pkg: String,
    val label: String,
    val minutes: Int,
    val tier: String, // L1 | L2 | L3 | OTHER
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "pkg" to pkg,
        "label" to label,
        "minutes" to minutes,
        "tier" to tier,
    )

    companion object {
        fun fromMap(m: Map<*, *>): AppUsageEntry? {
            val pkg = (m["pkg"] as? String)?.trim().orEmpty()
            if (pkg.isEmpty()) return null
            return AppUsageEntry(
                pkg = pkg,
                label = (m["label"] as? String)?.trim().orEmpty().ifBlank { pkg.substringAfterLast('.') },
                minutes = ((m["minutes"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                tier = (m["tier"] as? String)?.trim().orEmpty().ifBlank { "OTHER" },
            )
        }
    }
}

data class DailyUsageSnapshot(
    val day: String,
    val collectedAtWall: Long,
    val studyMin: Int = 0,
    val grayMin: Int = 0,
    val entertainmentMin: Int = 0,
    val otherMin: Int = 0,
    val totalScreenMin: Int = 0,
    val topApps: List<AppUsageEntry> = emptyList(),
    val attributionTag: String = "",
    val attributionNote: String = "",
) {
    fun minutesForPkg(pkg: String): Int =
        topApps.firstOrNull { it.pkg == pkg }?.minutes ?: 0

    fun toMap(): Map<String, Any?> = linkedMapOf(
        "day" to day,
        "collectedAtWall" to collectedAtWall,
        "studyMin" to studyMin,
        "grayMin" to grayMin,
        "entertainmentMin" to entertainmentMin,
        "otherMin" to otherMin,
        "totalScreenMin" to totalScreenMin,
        "topApps" to topApps.map { it.toMap() },
        "attributionTag" to attributionTag,
        "attributionNote" to attributionNote,
    )

    companion object {
        fun fromMap(m: Map<*, *>): DailyUsageSnapshot? {
            val day = (m["day"] as? String)?.trim().orEmpty()
            if (day.isEmpty()) return null
            val top = (m["topApps"] as? List<*>)?.mapNotNull { (it as? Map<*, *>)?.let(AppUsageEntry::fromMap) } ?: emptyList()
            return DailyUsageSnapshot(
                day = day,
                collectedAtWall = (m["collectedAtWall"] as? Number)?.toLong() ?: 0L,
                studyMin = ((m["studyMin"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                grayMin = ((m["grayMin"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                entertainmentMin = ((m["entertainmentMin"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                otherMin = ((m["otherMin"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                totalScreenMin = ((m["totalScreenMin"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                topApps = top,
                attributionTag = (m["attributionTag"] as? String).orEmpty(),
                attributionNote = (m["attributionNote"] as? String).orEmpty(),
            )
        }
    }
}

data class UsageHistoryState(
    val days: Map<String, DailyUsageSnapshot> = emptyMap(),
) {
    fun snapshotFor(day: String): DailyUsageSnapshot? = days[day]

    fun minutesForPkg(day: String, pkg: String): Int = days[day]?.minutesForPkg(pkg) ?: 0

    fun recordSnapshot(snap: DailyUsageSnapshot): UsageHistoryState {
        val prev = days[snap.day]
        val merged = if (prev != null && snap.attributionTag.isBlank()) {
            snap.copy(attributionTag = prev.attributionTag, attributionNote = prev.attributionNote)
        } else {
            snap
        }
        val nextMap = prune(days + (snap.day to merged))
        return copy(days = nextMap)
    }

    fun recordAttribution(day: String, tag: String, note: String = "", nowWall: Long = System.currentTimeMillis()): UsageHistoryState {
        val cur = days[day] ?: DailyUsageSnapshot(day = day, collectedAtWall = nowWall)
        val updated = cur.copy(attributionTag = tag.trim().take(32), attributionNote = note.trim().take(120))
        return copy(days = prune(days + (day to updated)))
    }

    fun last7Days(): List<DailyUsageSnapshot> =
        days.values.sortedByDescending { it.day }.take(7)

    fun toBriefSummary(day: String): String {
        val snap = days[day] ?: return ""
        val topStr = snap.topApps.take(4).joinToString(" / ") { "${it.label}(${it.minutes}m)" }
        return buildString {
            append("🟢学习工具 ${snap.studyMin}m · 🟡灰区 ${snap.grayMin}m · 🔴娱乐 ${snap.entertainmentMin}m · 总亮屏 ${snap.totalScreenMin}m")
            if (topStr.isNotBlank()) append(" | Top: $topStr")
            if (snap.attributionTag.isNotBlank()) append(" | 定性: ${snap.attributionTag}")
        }
    }

    fun toObsidianSection(day: String): String {
        val snap = days[day] ?: return ""
        return buildString {
            appendLine("## 手机每日使用时长损益（$day）")
            appendLine("- 三色时长：🟢有效工具 **${snap.studyMin}m** ｜ 🟡灰区消耗 **${snap.grayMin}m** ｜ 🔴娱乐失血 **${snap.entertainmentMin}m** ｜ 总亮屏 **${snap.totalScreenMin}m**")
            if (snap.attributionTag.isNotBlank()) {
                appendLine("- 弹窗对账定性：`${snap.attributionTag}`${if (snap.attributionNote.isNotBlank()) " — ${snap.attributionNote}" else ""}")
            }
            if (snap.topApps.isNotEmpty()) {
                appendLine("- 高耗应用 Top5：${snap.topApps.take(5).joinToString("，") { "${it.label}[${it.tier}] ${it.minutes}m" }}")
            }
        }.trim()
    }

    fun toJson(): String = AnchorJson.encode(
        linkedMapOf("days" to days.mapValues { it.value.toMap() }),
    )

    companion object {
        private fun prune(map: Map<String, DailyUsageSnapshot>): Map<String, DailyUsageSnapshot> {
            if (map.size <= 14) return map
            val keep = map.keys.sorted().takeLast(14)
            return keep.associateWith { map.getValue(it) }
        }

        fun fromJson(json: String): UsageHistoryState {
            if (json.isBlank()) return UsageHistoryState()
            val m = runCatching { AnchorJson.parse(json) as? Map<*, *> }.getOrNull() ?: return UsageHistoryState()
            val rawDays = m["days"] as? Map<*, *> ?: return UsageHistoryState()
            val out = LinkedHashMap<String, DailyUsageSnapshot>()
            for ((k, v) in rawDays) {
                val vm = v as? Map<*, *> ?: continue
                val snap = DailyUsageSnapshot.fromMap(vm) ?: continue
                val key = k?.toString().orEmpty().ifBlank { snap.day }
                out[key] = snap
            }
            return UsageHistoryState(days = prune(out))
        }
    }
}

/**
 * Pure JVM UsageEvents foreground-session aggregator (ActivityWatch / Mindful pattern):
 * - Pairs ACTIVITY_RESUMED with ACTIVITY_PAUSED / SCREEN_NON_INTERACTIVE / KEYGUARD_SHOWN.
 * - Filters systemui/launcher/IME noise and discards anomalous open sessions > 4h.
 */
object UsageSessionAggregator {
    private const val MAX_SINGLE_SESSION_MS = 4 * 60 * 60_000L

    fun classifyTier(
        pkg: String,
        config: AnchorConfig,
        ownPackage: String = SafeForegroundPolicy.OWN_PACKAGES.first(),
    ): String {
        val p = pkg.trim()
        return when {
            p in config.freezeBlacklistPackages -> "L1"
            p in config.toolWhitelistPackages ||
                p in config.customWhitelistPackages ||
                p == ownPackage ||
                GeminiNodeMatcher.isGeminiPackage(p) -> "L2"
            p in config.grayZonePackages -> "L3"
            else -> "OTHER"
        }
    }

    private fun isIgnoredNoise(pkg: String): Boolean =
        pkg.isBlank() ||
            pkg == "com.android.systemui" ||
            pkg == "android" ||
            SafeForegroundPolicy.isLauncherPackage(pkg) ||
            SafeForegroundPolicy.isInputMethodPackage(pkg)

    fun aggregateEvents(
        day: String,
        events: List<RawUsageEvent>,
        labelsByPkg: Map<String, String>,
        config: AnchorConfig,
        dayStartWall: Long,
        nowWall: Long,
        ownPackage: String = SafeForegroundPolicy.OWN_PACKAGES.first(),
    ): DailyUsageSnapshot {
        val sorted = events.asSequence()
            .filter { it.timestampWall in dayStartWall..nowWall }
            .sortedBy { it.timestampWall }
            .toList()

        val activeStarts = HashMap<String, Long>()
        val durationMsByPkg = HashMap<String, Long>()

        fun closePkg(pkg: String, endWall: Long) {
            val start = activeStarts.remove(pkg) ?: return
            val delta = endWall - start
            if (delta in 1L..MAX_SINGLE_SESSION_MS) {
                durationMsByPkg[pkg] = (durationMsByPkg[pkg] ?: 0L) + delta
            }
        }

        fun closeAll(endWall: Long) {
            if (activeStarts.isEmpty()) return
            for (pkg in activeStarts.keys.toList()) {
                closePkg(pkg, endWall)
            }
        }

        for (ev in sorted) {
            when (ev.type) {
                RawUsageEvent.TYPE_RESUMED -> {
                    val pkg = ev.pkg.trim()
                    if (isIgnoredNoise(pkg)) {
                        closeAll(ev.timestampWall)
                    } else {
                        for (other in activeStarts.keys.toList()) {
                            if (other != pkg) closePkg(other, ev.timestampWall)
                        }
                        if (!activeStarts.containsKey(pkg)) {
                            activeStarts[pkg] = ev.timestampWall
                        }
                    }
                }
                RawUsageEvent.TYPE_PAUSED -> {
                    closePkg(ev.pkg.trim(), ev.timestampWall)
                }
                RawUsageEvent.TYPE_SCREEN_NON_INTERACTIVE,
                RawUsageEvent.TYPE_KEYGUARD_SHOWN -> {
                    closeAll(ev.timestampWall)
                }
            }
        }
        closeAll(nowWall)

        var studyMin = 0
        var grayMin = 0
        var entMin = 0
        var otherMin = 0
        val entries = ArrayList<AppUsageEntry>()

        for ((pkg, ms) in durationMsByPkg) {
            if (ms < 30_000L) continue
            val mins = (ms / 60_000.0).roundToInt().coerceAtLeast(1)
            val tier = classifyTier(pkg, config, ownPackage)
            when (tier) {
                "L1" -> entMin += mins
                "L2" -> studyMin += mins
                "L3" -> grayMin += mins
                else -> otherMin += mins
            }
            val label = labelsByPkg[pkg]?.takeIf { it.isNotBlank() } ?: pkg.substringAfterLast('.')
            entries.add(AppUsageEntry(pkg = pkg, label = label, minutes = mins, tier = tier))
        }

        val sortedTop = entries.sortedByDescending { it.minutes }.take(12)
        val totalMin = studyMin + grayMin + entMin + otherMin
        return DailyUsageSnapshot(
            day = day,
            collectedAtWall = nowWall,
            studyMin = studyMin,
            grayMin = grayMin,
            entertainmentMin = entMin,
            otherMin = otherMin,
            totalScreenMin = totalMin,
            topApps = sortedTop,
        )
    }
}
