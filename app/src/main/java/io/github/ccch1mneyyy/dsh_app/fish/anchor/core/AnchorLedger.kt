package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class ReceiptRecord(
    val atWall: Long,
    val day: String,
    val code: String,
    val result: String,
    val task: String,
    val rewardMin: Int,
    val nextTask: String = "",
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "atWall" to atWall,
        "day" to day,
        "code" to code,
        "result" to result,
        "task" to task,
        "rewardMin" to rewardMin,
        "nextTask" to nextTask,
    )

    companion object {
        fun fromMap(m: Map<*, *>): ReceiptRecord? {
            val task = (m["task"] as? String)?.trim().orEmpty()
            val code = (m["code"] as? String)?.trim().orEmpty()
            if (task.isEmpty() || code.isEmpty()) return null
            return ReceiptRecord(
                atWall = (m["atWall"] as? Number)?.toLong() ?: 0L,
                day = (m["day"] as? String).orEmpty(),
                code = code,
                result = (m["result"] as? String)?.ifBlank { "PASS" } ?: "PASS",
                task = task,
                rewardMin = ((m["rewardMin"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                nextTask = (m["nextTask"] as? String).orEmpty(),
            )
        }
    }
}

data class EmergencyRecord(
    val atWall: Long,
    val day: String,
    val durationMin: Int,
    val reason: String,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "atWall" to atWall,
        "day" to day,
        "durationMin" to durationMin,
        "reason" to reason,
    )

    companion object {
        fun fromMap(m: Map<*, *>): EmergencyRecord? {
            val atWall = (m["atWall"] as? Number)?.toLong() ?: 0L
            if (atWall <= 0L) return null
            return EmergencyRecord(
                atWall = atWall,
                day = (m["day"] as? String).orEmpty(),
                durationMin = ((m["durationMin"] as? Number)?.toInt() ?: 3).coerceAtLeast(1),
                reason = (m["reason"] as? String).orEmpty().ifBlank { "长按15秒紧急救急" },
            )
        }
    }
}

data class DailyAnchorStats(
    val day: String,
    val passedCount: Int = 0,
    val rewardGrantedMin: Int = 0,
    val liveEffectiveSec: Int = 0,
    val emptyHandedCount: Int = 0,
    val emergencyCount: Int = 0,
    val lockInterceptCount: Int = 0,
    val fallbackCompletedCount: Int = 0,
    val silenceFlipCount: Int = 0,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "day" to day,
        "passedCount" to passedCount,
        "rewardGrantedMin" to rewardGrantedMin,
        "liveEffectiveSec" to liveEffectiveSec,
        "emptyHandedCount" to emptyHandedCount,
        "emergencyCount" to emergencyCount,
        "lockInterceptCount" to lockInterceptCount,
        "fallbackCompletedCount" to fallbackCompletedCount,
        "silenceFlipCount" to silenceFlipCount,
    )

    companion object {
        fun fromMap(day: String, m: Map<*, *>): DailyAnchorStats = DailyAnchorStats(
            day = day,
            passedCount = ((m["passedCount"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            rewardGrantedMin = ((m["rewardGrantedMin"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            liveEffectiveSec = ((m["liveEffectiveSec"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            emptyHandedCount = ((m["emptyHandedCount"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            emergencyCount = ((m["emergencyCount"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            lockInterceptCount = ((m["lockInterceptCount"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            fallbackCompletedCount = ((m["fallbackCompletedCount"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            silenceFlipCount = ((m["silenceFlipCount"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
        )
    }
}

/**
 * Immutable-append local ledger for passed Gemini receipts, 15s emergencies, Live duration, and active target.
 */
data class AnchorLedger(
    val receipts: List<ReceiptRecord> = emptyList(),
    val emergencies: List<EmergencyRecord> = emptyList(),
    val dailyStats: Map<String, DailyAnchorStats> = emptyMap(),
    val currentNextTask: String = "",
) {
    fun statsFor(day: String): DailyAnchorStats = dailyStats[day] ?: DailyAnchorStats(day = day)

    fun recordReceipt(record: ReceiptRecord, day: String): AnchorLedger {
        val cur = statsFor(day)
        val updated = cur.copy(
            passedCount = cur.passedCount + if (record.result == "PASS") 1 else 0,
            rewardGrantedMin = cur.rewardGrantedMin + record.rewardMin.coerceAtLeast(0),
        )
        val nextTask = record.nextTask.trim().ifBlank { currentNextTask }
        return copy(
            receipts = (receipts + record).takeLast(200),
            dailyStats = pruneDays(dailyStats + (day to updated)),
            currentNextTask = nextTask,
        )
    }

    fun recordEmergency(atWall: Long, day: String, durationMin: Int, reason: String): AnchorLedger {
        val cur = statsFor(day)
        val updated = cur.copy(emergencyCount = cur.emergencyCount + 1)
        val rec = EmergencyRecord(atWall = atWall, day = day, durationMin = durationMin, reason = reason)
        return copy(
            emergencies = (emergencies + rec).takeLast(100),
            dailyStats = pruneDays(dailyStats + (day to updated)),
        )
    }

    fun recordEmptyHanded(day: String): AnchorLedger {
        val cur = statsFor(day)
        return copy(dailyStats = pruneDays(dailyStats + (day to cur.copy(emptyHandedCount = cur.emptyHandedCount + 1))))
    }

    fun recordIntercept(day: String): AnchorLedger {
        val cur = statsFor(day)
        return copy(dailyStats = pruneDays(dailyStats + (day to cur.copy(lockInterceptCount = cur.lockInterceptCount + 1))))
    }

    fun recordSilenceFlip(day: String): AnchorLedger {
        val cur = statsFor(day)
        return copy(dailyStats = pruneDays(dailyStats + (day to cur.copy(silenceFlipCount = cur.silenceFlipCount + 1))))
    }

    fun recordFallbackCompleted(day: String, rewardMin: Int): AnchorLedger {
        val cur = statsFor(day)
        val updated = cur.copy(
            fallbackCompletedCount = cur.fallbackCompletedCount + 1,
            rewardGrantedMin = cur.rewardGrantedMin + rewardMin.coerceAtLeast(0),
        )
        return copy(dailyStats = pruneDays(dailyStats + (day to updated)))
    }

    fun addLiveEffectiveSec(day: String, addSec: Int): AnchorLedger {
        if (addSec <= 0) return this
        val cur = statsFor(day)
        return copy(dailyStats = pruneDays(dailyStats + (day to cur.copy(liveEffectiveSec = cur.liveEffectiveSec + addSec))))
    }

    fun setNextTask(next: String): AnchorLedger = copy(currentNextTask = next.trim().take(160))

    fun toObsidianMarkdown(day: String, tz: TimeZone = TimeZone.getTimeZone("Asia/Shanghai")): String {
        val st = statsFor(day)
        val todayReceipts = receipts.filter { it.day == day }
        val todayEmergencies = emergencies.filter { it.day == day }
        val fmt = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = tz }
        return buildString {
            appendLine("# 语锚·静默 日报（$day）")
            appendLine()
            appendLine("- 过关回执：**${st.passedCount} 次**（发放娱乐 **${st.rewardGrantedMin} 分钟**）")
            appendLine("- Live 盯梢有效时长：**${formatDuration(st.liveEffectiveSec)}**")
            appendLine("- 保底任务过关：**${st.fallbackCompletedCount} 次** ｜ 3 分钟静默翻转：**${st.silenceFlipCount} 次**")
            appendLine("- 空手而归：**${st.emptyHandedCount} 次** ｜ 15 秒应急救急：**${st.emergencyCount} 次** ｜ 撞锁拦截：**${st.lockInterceptCount} 次**")
            if (currentNextTask.isNotBlank()) {
                appendLine("- 当前锁定下一手：`「$currentNextTask」`")
            }
            if (todayReceipts.isNotEmpty()) {
                appendLine()
                appendLine("## 过关回执明细")
                todayReceipts.forEach { r ->
                    val t = if (r.atWall > 0L) fmt.format(Date(r.atWall)) else "--:--"
                    appendLine("- `$t` [${r.code}/${r.result}] ${r.task}（+${r.rewardMin}m）")
                }
            }
            if (todayEmergencies.isNotEmpty()) {
                appendLine()
                appendLine("## 15 秒应急救急审计")
                todayEmergencies.forEach { e ->
                    val t = fmt.format(Date(e.atWall))
                    appendLine("- `$t` 临时放行 ${e.durationMin}m — ${e.reason}")
                }
            }
        }.trim()
    }

    fun toJson(): String = AnchorJson.encode(
        linkedMapOf(
            "receipts" to receipts.map { it.toMap() },
            "emergencies" to emergencies.map { it.toMap() },
            "dailyStats" to dailyStats.mapValues { it.value.toMap() },
            "currentNextTask" to currentNextTask,
        ),
    )

    companion object {
        fun formatDuration(totalSec: Int): String {
            val s = totalSec.coerceAtLeast(0)
            val h = s / 3600
            val m = (s % 3600) / 60
            val r = s % 60
            return when {
                h > 0 -> "${h}h${m}m"
                m > 0 -> "${m}m${r}s"
                else -> "${r}s"
            }
        }

        private fun pruneDays(map: Map<String, DailyAnchorStats>): Map<String, DailyAnchorStats> {
            if (map.size <= 45) return map
            val keep = map.keys.sorted().takeLast(45)
            return keep.associateWith { map.getValue(it) }
        }

        fun fromJson(json: String): AnchorLedger {
            if (json.isBlank()) return AnchorLedger()
            val m = runCatching { AnchorJson.parse(json) as? Map<*, *> }.getOrNull() ?: return AnchorLedger()
            val recs = (m["receipts"] as? List<*>)?.mapNotNull { (it as? Map<*, *>)?.let(ReceiptRecord::fromMap) } ?: emptyList()
            val ems = (m["emergencies"] as? List<*>)?.mapNotNull { (it as? Map<*, *>)?.let(EmergencyRecord::fromMap) } ?: emptyList()
            val statsRaw = m["dailyStats"] as? Map<*, *>
            val stats = LinkedHashMap<String, DailyAnchorStats>()
            if (statsRaw != null) {
                for ((k, v) in statsRaw) {
                    val day = k?.toString().orEmpty()
                    val vm = v as? Map<*, *> ?: continue
                    if (day.isNotEmpty()) stats[day] = DailyAnchorStats.fromMap(day, vm)
                }
            }
            val nextTask = (m["currentNextTask"] as? String).orEmpty()
            return AnchorLedger(
                receipts = recs,
                emergencies = ems,
                dailyStats = stats,
                currentNextTask = nextTask,
            )
        }
    }
}
