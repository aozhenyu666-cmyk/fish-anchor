package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Random
import java.util.TimeZone

data class NonceEntry(
    val code: String,
    val issuedAtWall: Long,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf("code" to code, "issuedAtWall" to issuedAtWall)

    companion object {
        fun fromMap(m: Map<*, *>): NonceEntry? {
            val c = (m["code"] as? String)?.trim()?.uppercase().orEmpty()
            val t = (m["issuedAtWall"] as? Number)?.toLong() ?: 0L
            return if (c.length == 4 && t > 0L) NonceEntry(c, t) else null
        }
    }
}

data class NoncePoolState(
    val active: List<NonceEntry> = emptyList(),
    val consumed: List<String> = emptyList(),
) {
    fun pruned(nowWall: Long, ttlMs: Long = NONCE_TTL_MS): NoncePoolState {
        val valid = active.filter { nowWall - it.issuedAtWall in 0..ttlMs }.takeLast(2)
        return copy(active = valid, consumed = consumed.takeLast(100))
    }

    fun issueOrReuse(nowWall: Long, random: Random = Random()): Pair<NoncePoolState, String> {
        val clean = pruned(nowWall)
        val reusable = clean.active.lastOrNull { nowWall - it.issuedAtWall <= REUSE_WINDOW_MS }
        if (reusable != null) {
            return clean to reusable.code
        }
        val forbidden = (clean.active.map { it.code } + clean.consumed).toSet()
        var candidate = generateCode(random)
        var guard = 0
        while (candidate in forbidden && guard < 16) {
            candidate = generateCode(random)
            guard++
        }
        val nextActive = (clean.active + NonceEntry(candidate, nowWall)).takeLast(2)
        return clean.copy(active = nextActive) to candidate
    }

    fun consume(code: String): NoncePoolState {
        val norm = code.trim().uppercase()
        return copy(
            active = active.filterNot { it.code == norm },
            consumed = (consumed + norm).distinct().takeLast(100),
        )
    }

    fun toJson(): String = AnchorJson.encode(
        linkedMapOf(
            "active" to active.map { it.toMap() },
            "consumed" to consumed,
        ),
    )

    companion object {
        const val NONCE_TTL_MS = 30 * 60_000L
        const val REUSE_WINDOW_MS = 12 * 60_000L
        private const val ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ"

        fun generateCode(random: Random = Random()): String = buildString(4) {
            repeat(4) {
                append(ALPHABET[random.nextInt(ALPHABET.length)])
            }
        }

        fun fromJson(json: String): NoncePoolState {
            if (json.isBlank()) return NoncePoolState()
            val m = runCatching { AnchorJson.parse(json) as? Map<*, *> }.getOrNull() ?: return NoncePoolState()
            val active = (m["active"] as? List<*>)?.mapNotNull { (it as? Map<*, *>)?.let(NonceEntry::fromMap) } ?: emptyList()
            val consumed = (m["consumed"] as? List<*>)?.mapNotNull { (it as? String)?.trim()?.uppercase() } ?: emptyList()
            return NoncePoolState(active = active.takeLast(2), consumed = consumed.takeLast(100))
        }
    }
}

sealed interface ReceiptVerifyResult {
    data class Verified(
        val code: String,
        val result: String,
        val task: String,
        val grantedRewardMin: Int,
        val requestedRewardMin: Int,
        val liveMinutes: Int,
        val nextTask: String,
        val updatedPool: NoncePoolState,
        val cappedNote: String = "",
    ) : ReceiptVerifyResult

    data class Rejected(
        val reason: String,
        val message: String,
    ) : ReceiptVerifyResult
}

/**
 * Bidirectional clipboard protocol compiler & forgiving verifier:
 * - Outbound: 【DFY_BRIEF】...【/DFY_BRIEF】 with 1-time 4-char CODE and strict referee rules.
 * - Inbound: 【DFY_PASS】...【/DFY_PASS】 (also tolerates [DFY_PASS], full-width colons, bold markdown, extra noise).
 */
object ClipboardProtocol {
    private val BLOCK_RE = Regex(
        """[【\[]\s*DFY_PASS\s*[】\]]([\s\S]*?)[【\[]\s*/\s*DFY_PASS\s*[】\]]""",
        RegexOption.IGNORE_CASE,
    )
    private val KEY_LINE_RE = Regex(
        """^\s*(?:[-*•>\s]+)?(?:\*\*|__)?([A-Za-z_]{2,20})(?:\*\*|__)?\s*[:：]\s*(.+?)\s*$""",
    )

    fun buildBrief(
        nonce: String,
        nowWall: Long,
        day: String,
        ledger: AnchorLedger,
        openFragments: List<FragmentItem>,
        emptyHandedToday: Int,
        emergencyToday: Int,
        currentTarget: String = "",
        tz: TimeZone = TimeZone.getTimeZone("Asia/Shanghai"),
    ): String {
        val timeFmt = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = tz }
        val st = ledger.statsFor(day)
        val recentPassed = ledger.receipts.takeLast(3).reversed()
        val packed = FragmentPacker.pack(openFragments, maxChars = 700, maxCount = 5)
        val target = currentTarget.trim().ifBlank { ledger.currentNextTask.trim() }

        return buildString {
            appendLine("【DFY_BRIEF】")
            appendLine("TIME: $day ${timeFmt.format(Date(nowWall))} | CODE: $nonce")
            appendLine("TODAY_AUDIT: 过关${st.passedCount}次(+${st.rewardGrantedMin}m) | Live ${AnchorLedger.formatDuration(st.liveEffectiveSec)} | 空手而归${emptyHandedToday}次 | 15s救急${emergencyToday}次")
            if (target.isNotBlank()) {
                appendLine("ACTIVE_NEXT: $target")
            }
            if (recentPassed.isNotEmpty()) {
                appendLine("RECENT_DONE:")
                recentPassed.forEach { r ->
                    appendLine("- [${r.day}] ${r.task.take(64)} (+${r.rewardMin}m)")
                }
            }
            if (packed.bulletText.isNotBlank()) {
                appendLine("PENDING_ITEMS:")
                appendLine(packed.bulletText)
            }
            appendLine("REFEREE_RULES:")
            appendLine("1. 你是严厉但公正的验收官。禁止无实质产出直接放行；若我交图/汇报只停留在空话或未达标，直接指出唯一缺口并要求补做，严禁输出 【DFY_PASS】。")
            appendLine("2. 若需要切入实时语音/看屏盯梢，输出 RESULT: LIVE 与 LIVE_MIN: 25。")
            appendLine("3. 仅当我完成真实交付或明确定好下一步且经你验收通过后，在回复末尾原样附带以下回执块（CODE 必须原样保留 $nonce，TASK 写清具体完成内容≥6字，REWARD_MIN 为 0-25 整数）：")
            appendLine("【DFY_PASS】")
            appendLine("CODE: $nonce")
            appendLine("RESULT: PASS")
            appendLine("TASK: 一句话写清具体验收通过的产物")
            appendLine("REWARD_MIN: 15")
            appendLine("NEXT: 下一阶段唯一物理起步动作")
            appendLine("【/DFY_PASS】")
            appendLine("【/DFY_BRIEF】")
        }.trim()
    }

    fun parseAndVerifyReceipt(
        rawClipboard: String?,
        noncePool: NoncePoolState,
        nowWall: Long,
        day: String,
        ledger: AnchorLedger,
        config: AnchorConfig,
        lastGeminiForegroundWallMs: Long,
        requireGeminiSource: Boolean = true,
    ): ReceiptVerifyResult {
        val raw = rawClipboard?.trim().orEmpty()
        if (raw.isEmpty()) {
            return ReceiptVerifyResult.Rejected("empty_clipboard", "剪贴板为空，请先复制 Gemini 的完整回复。")
        }
        val m = BLOCK_RE.findAll(raw).lastOrNull()
            ?: return ReceiptVerifyResult.Rejected("missing_block", "未检测到 【DFY_PASS】...【/DFY_PASS】 回执块。")

        val fields = LinkedHashMap<String, String>()
        for (line in m.groupValues[1].lines()) {
            val km = KEY_LINE_RE.matchEntire(line) ?: continue
            val k = km.groupValues[1].trim().uppercase()
            val v = km.groupValues[2]
                .trim()
                .removePrefix("**")
                .removeSuffix("**")
                .removePrefix("`")
                .removeSuffix("`")
                .trim()
            if (v.isNotEmpty()) fields[k] = v
        }

        val rawCode = fields["CODE"].orEmpty()
            .uppercase()
            .replace(Regex("[\\s\\-`*]"), "")
        if (rawCode.length != 4) {
            val activeHint = noncePool.pruned(nowWall).active.joinToString("/") { it.code }.ifBlank { "暂无" }
            return ReceiptVerifyResult.Rejected("missing_code", "回执缺少 4 位 CODE（当前有效码：$activeHint）。")
        }

        val cleanPool = noncePool.pruned(nowWall)
        if (rawCode in cleanPool.consumed) {
            return ReceiptVerifyResult.Rejected("replay_code", "验证码 $rawCode 已使用过，严禁重放旧回执。")
        }
        val matchedNonce = cleanPool.active.firstOrNull { it.code == rawCode }
            ?: return ReceiptVerifyResult.Rejected(
                "invalid_or_expired_code",
                "验证码 $rawCode 无效或已过 30 分钟有效期（当前有效码：${cleanPool.active.joinToString("/") { it.code }.ifBlank { "无" }}）。",
            )

        if (requireGeminiSource) {
            val ageMs = if (lastGeminiForegroundWallMs > 0L) (nowWall - lastGeminiForegroundWallMs) else Long.MAX_VALUE
            if (ageMs !in 0L..35_000L) {
                return ReceiptVerifyResult.Rejected(
                    "source_not_gemini",
                    "最近 35 秒前台不是 Gemini，拒绝核验外部手打回执；请回到 Gemini 原回复重新复制。",
                )
            }
        }

        val result = (fields["RESULT"] ?: fields["STATUS"] ?: "PASS").trim().uppercase()
        if (result !in setOf("PASS", "PLAN", "LIVE")) {
            return ReceiptVerifyResult.Rejected("invalid_result", "回执 RESULT=$result 无效，只支持 PASS / PLAN / LIVE。")
        }

        val task = (fields["TASK"] ?: fields["SUMMARY"] ?: fields["DONE"] ?: "").trim()
        val nextTask = (fields["NEXT"] ?: fields["NEXT_STEP"] ?: "").trim().take(160)
        if (task.length < 6) {
            return ReceiptVerifyResult.Rejected("task_too_short", "TASK 字段至少需要 6 个字写清具体验收产物。")
        }
        if (task.contains("一句话写清具体验收通过的产物") || task.contains("填写完成内容")) {
            return ReceiptVerifyResult.Rejected("template_placeholder", "检测到未替换的模板占位符，请让 Gemini 填写实际产出。")
        }

        val requestedReward = Regex("\\d+").find(fields["REWARD_MIN"] ?: fields["REWARD"] ?: "0")
            ?.value?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val liveMinutes = Regex("\\d+").find(fields["LIVE_MIN"] ?: "${config.liveWatchDurationMin}")
            ?.value?.toIntOrNull()?.coerceIn(5, 90) ?: config.liveWatchDurationMin

        val grantedReward: Int
        var cappedNote = ""
        if (result == "PASS") {
            val todayGranted = ledger.statsFor(day).rewardGrantedMin
            val remainingCap = (config.dailyRewardCapMin - todayGranted).coerceAtLeast(0)
            val clampedSingle = requestedReward.coerceIn(0, config.maxRewardPerPassMin)
            grantedReward = clampedSingle.coerceAtMost(remainingCap)
            if (requestedReward > config.maxRewardPerPassMin) {
                cappedNote = "（请求 ${requestedReward}m 已按单次上限截断为 ${grantedReward}m）"
            } else if (clampedSingle > remainingCap) {
                cappedNote = "（已达今日 ${config.dailyRewardCapMin}m 娱乐上限，实际发放 ${grantedReward}m）"
            }
        } else {
            grantedReward = 0
        }

        return ReceiptVerifyResult.Verified(
            code = matchedNonce.code,
            result = result,
            task = task.take(240),
            grantedRewardMin = grantedReward,
            requestedRewardMin = requestedReward,
            liveMinutes = liveMinutes,
            nextTask = nextTask,
            updatedPool = cleanPool.consume(matchedNonce.code),
            cappedNote = cappedNote,
        )
    }
}
