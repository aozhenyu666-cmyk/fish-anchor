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

    fun ensureSpecificCode(code: String, nowWall: Long): NoncePoolState {
        val norm = code.trim().uppercase()
        val clean = pruned(nowWall)
        if (norm.length != 4 || clean.active.any { it.code == norm }) return clean
        return clean.copy(active = (clean.active + NonceEntry(norm, nowWall)).takeLast(2))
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
            repeat(4) { append(ALPHABET[random.nextInt(ALPHABET.length)]) }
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

sealed interface PlanParseResult {
    data class Parsed(val blocks: List<PlanBlock>) : PlanParseResult
    data class Rejected(val reason: String, val message: String) : PlanParseResult
}

sealed interface PermitParseResult {
    data class Parsed(
        val code: String,
        val pkg: String,
        val minutes: Int,
        val purpose: String,
        val updatedPool: NoncePoolState,
    ) : PermitParseResult

    data class Rejected(val reason: String, val message: String) : PermitParseResult
}

sealed interface ReceiptVerifyResult {
    data class Verified(
        val code: String,
        val result: String, // PASS | PARTIAL | PIVOT | LIVE
        val did: String,
        val score: Int,
        val breakpoint: String,
        val grantedRewardMin: Int,
        val requestedRewardMin: Int,
        val liveMinutes: Int,
        val completesBlock: Boolean,
        val isPivot: Boolean,
        val updatedPool: NoncePoolState,
        val cappedNote: String = "",
    ) : ReceiptVerifyResult

    data class Rejected(
        val reason: String,
        val message: String,
    ) : ReceiptVerifyResult
}

/**
 * V5.3 Anti-Cheat Clipboard Protocol:
 * - Plan Brief -> injects Practice long-term focus + Inbox targets -> 【DFY_PLAN】 (with optional id/depends_on/due_min)
 * - Verify Brief -> requires handwritten/typed CODE watermark + 1 detail blind-test -> 【DFY_PASS】 (supports PASS / PARTIAL 30..59 / PIVOT)
 * - Permit Block -> 【DFY_PERMIT】 for L3 Gray-Zone apps only (relaxes Gemini recency to 5m; code consumed ONLY on Verified).
 */
object ClipboardProtocol {
    const val FIRST_TURN_BAN_RULE =
        "铁律：你收到本条消息的第 1 轮回复，严禁替我作答、严禁输出 【DFY_PASS】 和验证码！要求我交的图片或笔记首行必须出现手写/敲入的当前 CODE；收到证据后你必须先针对图片/结论细节反问 1 道盲测题，第 2 轮我答对并经你严格打分后，才允许输出带当前 CODE 的 【DFY_PASS】。"

    private val PLAN_BLOCK_RE = Regex(
        """[【\[]\s*DFY_PLAN\s*[】\]]([\s\S]*?)[【\[]\s*/\s*DFY_PLAN\s*[】\]]""",
        RegexOption.IGNORE_CASE,
    )
    private val PASS_BLOCK_RE = Regex(
        """[【\[]\s*DFY_PASS\s*[】\]]([\s\S]*?)[【\[]\s*/\s*DFY_PASS\s*[】\]]""",
        RegexOption.IGNORE_CASE,
    )
    private val PERMIT_BLOCK_RE = Regex(
        """[【\[]\s*DFY_PERMIT\s*[】\]]([\s\S]*?)[【\[]\s*/\s*DFY_PERMIT\s*[】\]]""",
        RegexOption.IGNORE_CASE,
    )
    private val KEY_LINE_RE = Regex(
        """^\s*(?:[-*•>\s]+)?(?:\*\*|__)?([A-Za-z_]{2,24})(?:\*\*|__)?\s*[:：]\s*(.+?)\s*$""",
    )

    fun containsPlanBlock(raw: String?): Boolean = !raw.isNullOrBlank() && PLAN_BLOCK_RE.containsMatchIn(raw)
    fun containsPassBlock(raw: String?): Boolean = !raw.isNullOrBlank() && PASS_BLOCK_RE.containsMatchIn(raw)
    fun containsPermitBlock(raw: String?): Boolean = !raw.isNullOrBlank() && PERMIT_BLOCK_RE.containsMatchIn(raw)

    fun buildPlanBrief(
        nowWall: Long,
        day: String,
        ledger: AnchorLedger,
        planQueue: PlanQueueState,
        openFragments: List<FragmentItem>,
        focusTracks: List<PracticeTrack> = emptyList(),
        usageSummary: String = "",
        tz: TimeZone = TimeZone.getTimeZone("Asia/Shanghai"),
    ): String {
        val timeFmt = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = tz }
        val st = ledger.statsFor(day)
        val packed = FragmentPacker.pack(openFragments, maxChars = 600, maxCount = 5)
        val bp = planQueue.lastBreakpoint.trim()

        return buildString {
            appendLine("【DFY_BRIEF · 定计划模式】")
            appendLine("TIME: $day ${timeFmt.format(Date(nowWall))}")
            appendLine("TODAY_AUDIT: 过关${st.passedCount}次(+${st.rewardGrantedMin}m) | 空手${st.emptyHandedCount}次 | 救急${st.emergencyCount}次")
            if (usageSummary.isNotBlank()) {
                appendLine("PHONE_USAGE_TODAY: $usageSummary")
            }
            if (bp.isNotBlank()) {
                appendLine("LAST_BREAKPOINT（上次断点，务必衔接）: $bp")
            }
            if (focusTracks.isNotEmpty()) {
                appendLine("LONG_TERM_PRACTICE（长期主线与今日唤醒，请从中拉取1–2个推进下一步）:")
                focusTracks.forEachIndexed { i, t ->
                    appendLine("${i + 1}. [${t.domain}] ${t.title} (强度${t.strengthScore}% | 累计${t.totalInvestedMin}m) -> 下一步: ${t.nextAction}")
                }
            }
            if (packed.bulletText.isNotBlank()) {
                appendLine("INBOX_TARGETS（投喂仓待办）:")
                appendLine(packed.bulletText)
            }
            appendLine("PLAN_RULES:")
            appendLine("1. 请综合以上长期主线、断点与待办，拆出未来 2–4 小时的 1–6 个有向依赖执行块（支持 depends_on 标识前置 id，每块 15–60 分钟）。")
            appendLine("2. 定计划本身发 0m 娱乐奖励；在回复末尾输出 【DFY_PLAN】...【/DFY_PLAN】 JSON：")
            appendLine("【DFY_PLAN】")
            appendLine("""{"blocks":[{"id":"b1","title":"块标题","duration_min":35,"deliverable":"到点要拍什么图或写什么结论","reward_min":15,"depends_on":[]}]}""")
            appendLine("【/DFY_PLAN】")
            appendLine("【/DFY_BRIEF】")
        }.trim()
    }

    fun buildVerifyBrief(
        nonce: String,
        nowWall: Long,
        day: String,
        ledger: AnchorLedger,
        planQueue: PlanQueueState,
        openFragments: List<FragmentItem>,
        usageSummary: String = "",
        tz: TimeZone = TimeZone.getTimeZone("Asia/Shanghai"),
    ): String {
        val timeFmt = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = tz }
        val st = ledger.statsFor(day)
        val curBlock = planQueue.currentBlock()
        val bp = planQueue.lastBreakpoint.trim()
        val recentPassed = ledger.receipts.takeLast(2).reversed()
        val packed = FragmentPacker.pack(openFragments, maxChars = 400, maxCount = 3)

        return buildString {
            appendLine(FIRST_TURN_BAN_RULE)
            appendLine()
            appendLine("【DFY_BRIEF · 交货验收模式】")
            appendLine("TIME: $day ${timeFmt.format(Date(nowWall))} | CODE: $nonce")
            appendLine("TODAY_AUDIT: 过关${st.passedCount}次(+${st.rewardGrantedMin}m) | Live ${AnchorLedger.formatDuration(st.liveEffectiveSec)} | 空手${st.emptyHandedCount}次 | 救急${st.emergencyCount}次")
            if (usageSummary.isNotBlank()) {
                appendLine("PHONE_USAGE_TODAY: $usageSummary")
            }
            if (curBlock != null) {
                appendLine("CURRENT_BLOCK: ${curBlock.title}（${curBlock.durationMin}m | 建议奖励 ${curBlock.rewardMin}m）")
                appendLine("REQUIRED_DELIVERABLE: ${curBlock.deliverable}")
            }
            if (bp.isNotBlank()) {
                appendLine("LAST_BREAKPOINT: $bp")
            }
            if (recentPassed.isNotEmpty()) {
                appendLine("RECENT_DONE:")
                recentPassed.forEach { r -> appendLine("- [${r.score}分] ${r.did.ifBlank { r.task }.take(64)}") }
            }
            if (curBlock == null && packed.bulletText.isNotBlank()) {
                appendLine("INBOX_TARGETS:")
                appendLine(packed.bulletText)
            }
            appendLine("VERIFY_FORMAT（仅在第2轮及以后审核通过且 SCORE>=60 时输出）:")
            appendLine("【DFY_PASS】")
            appendLine("CODE: $nonce")
            appendLine("SCORE: 78")
            appendLine("DID: 一句话写清实际交图/产出的真实内容（≥6字）")
            appendLine("BREAKPOINT: 写清停在哪一步/哪一题供下一块接续")
            appendLine("REWARD_MIN: ${curBlock?.rewardMin ?: 15}")
            appendLine("【/DFY_PASS】")
            appendLine("【/DFY_BRIEF】")
        }.trim()
    }

    fun parsePlanBlock(rawClipboard: String?): PlanParseResult {
        val raw = rawClipboard?.trim().orEmpty()
        if (raw.isEmpty()) return PlanParseResult.Rejected("empty_clipboard", "剪贴板为空。")
        val m = PLAN_BLOCK_RE.findAll(raw).lastOrNull()
            ?: return PlanParseResult.Rejected("missing_plan_block", "未检测到 【DFY_PLAN】...【/DFY_PLAN】。")
        val inner = m.groupValues[1]
            .trim()
            .replace(Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("```\\s*$"), "")
            .trim()

        // Try JSON format first: {"blocks":[...]} or [...]
        if (inner.startsWith("{") || inner.startsWith("[")) {
            val parsed = runCatching { AnchorJson.parse(inner) }.getOrNull()
            val rawList = when (parsed) {
                is Map<*, *> -> parsed["blocks"] as? List<*>
                is List<*> -> parsed
                else -> null
            }
            if (rawList != null) {
                val baseTs = System.currentTimeMillis().toString(36)
                val blocks = rawList.mapIndexedNotNull { idx, item ->
                    val map = item as? Map<*, *> ?: return@mapIndexedNotNull null
                    val title = (map["title"] ?: map["name"])?.toString()?.trim().orEmpty()
                    if (title.isEmpty()) return@mapIndexedNotNull null
                    val id = (map["id"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: "blk_${baseTs}_$idx"
                    val dur = (map["duration_min"] as? Number)?.toInt()
                        ?: (map["durationMin"] as? Number)?.toInt()
                        ?: 30
                    val deliv = (map["deliverable"] ?: map["pass_criteria"])?.toString()?.trim().orEmpty()
                        .ifBlank { "提交实际产出截图或手写结论" }
                    val rew = (map["reward_min"] as? Number)?.toInt()
                        ?: (map["rewardMin"] as? Number)?.toInt()
                        ?: 15
                    val deps = (map["depends_on"] as? List<*> ?: map["dependsOn"] as? List<*>)
                        ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                        ?.distinct()
                        ?: emptyList()
                    val dueMin = (map["due_min"] as? Number)?.toLong() ?: 0L
                    val dueAt = if (dueMin > 0L) System.currentTimeMillis() + dueMin * 60_000L else ((map["dueAtWall"] as? Number)?.toLong() ?: 0L)
                    PlanBlock(
                        id = id,
                        title = title.take(100),
                        durationMin = dur.coerceIn(5, 180),
                        deliverable = deliv.take(200),
                        rewardMin = rew.coerceIn(0, 25),
                        status = if (idx == 0 && deps.isEmpty()) PlanBlock.STATUS_ACTIVE else PlanBlock.STATUS_PENDING,
                        dependsOn = deps,
                        dueAtWall = dueAt.coerceAtLeast(0L),
                    )
                }.take(6)
                if (blocks.isNotEmpty()) return PlanParseResult.Parsed(DagScheduler.sanitizeNoCycles(blocks))
            }
        }

        // Fallback tolerant line-by-line KEY: VALUE parser (blocks split by blank line / --- / TITLE:)
        val kvBlocks = ArrayList<MutableMap<String, String>>()
        var cur = LinkedHashMap<String, String>()
        for (line in inner.lines()) {
            val t = line.trim()
            if (t.isEmpty() || t == "---") {
                if (cur.containsKey("TITLE")) {
                    kvBlocks.add(cur)
                    cur = LinkedHashMap()
                }
                continue
            }
            val km = KEY_LINE_RE.matchEntire(t) ?: continue
            val k = km.groupValues[1].trim().uppercase()
            val v = km.groupValues[2].trim().removePrefix("**").removeSuffix("**").trim()
            if (k == "TITLE" && cur.containsKey("TITLE")) {
                kvBlocks.add(cur)
                cur = LinkedHashMap()
            }
            if (v.isNotEmpty()) cur[k] = v
        }
        if (cur.containsKey("TITLE")) kvBlocks.add(cur)

        val blocks = kvBlocks.mapIndexedNotNull { idx, map ->
            val title = map["TITLE"].orEmpty().trim()
            if (title.isEmpty()) return@mapIndexedNotNull null
            val dur = Regex("\\d+").find(map["DURATION_MIN"] ?: map["DURATION"] ?: "30")?.value?.toIntOrNull() ?: 30
            val rew = Regex("\\d+").find(map["REWARD_MIN"] ?: map["REWARD"] ?: "15")?.value?.toIntOrNull() ?: 15
            val deliv = (map["DELIVERABLE"] ?: map["EVIDENCE"] ?: "提交实际产出截图或结论").trim()
            PlanBlock(
                id = "blk_${System.currentTimeMillis().toString(36)}_$idx",
                title = title.take(100),
                durationMin = dur.coerceIn(5, 180),
                deliverable = deliv.take(200),
                rewardMin = rew.coerceIn(0, 25),
                status = if (idx == 0) PlanBlock.STATUS_ACTIVE else PlanBlock.STATUS_PENDING,
            )
        }.take(4)

        return if (blocks.isNotEmpty()) {
            PlanParseResult.Parsed(DagScheduler.sanitizeNoCycles(blocks))
        } else {
            PlanParseResult.Rejected("invalid_plan_payload", "【DFY_PLAN】内未解析出有效任务块，请包含 title/duration_min/deliverable/reward_min。")
        }
    }

    fun parsePermitBlock(
        rawClipboard: String?,
        noncePool: NoncePoolState,
        nowWall: Long,
        config: AnchorConfig,
    ): PermitParseResult {
        val raw = rawClipboard?.trim().orEmpty()
        val m = PERMIT_BLOCK_RE.findAll(raw).lastOrNull()
            ?: return PermitParseResult.Rejected("missing_permit", "未检测到 【DFY_PERMIT】...【/DFY_PERMIT】 特批块。")
        val fields = LinkedHashMap<String, String>()
        for (line in m.groupValues[1].lines()) {
            val km = KEY_LINE_RE.matchEntire(line) ?: continue
            fields[km.groupValues[1].trim().uppercase()] = km.groupValues[2].trim().removePrefix("**").removeSuffix("**").trim()
        }
        val code = fields["CODE"].orEmpty().uppercase().replace(Regex("[\\s\\-`*]"), "")
        if (code.length != 4) return PermitParseResult.Rejected("missing_code", "特批块缺少 4 位 CODE。")
        val cleanPool = noncePool.pruned(nowWall)
        if (code in cleanPool.consumed) return PermitParseResult.Rejected("replay_code", "特批码 $code 已作废。")
        if (cleanPool.active.none { it.code == code }) {
            return PermitParseResult.Rejected("invalid_code", "特批码 $code 无效或已过期。")
        }
        val pkg = (fields["PKG"] ?: fields["PACKAGE"] ?: fields["APP"] ?: "").trim()
        if (!PackageFreezePolicy.isPermitEligible(pkg, config)) {
            return PermitParseResult.Rejected("not_permit_eligible", "应用 $pkg 属于 L1 死锁名单或系统保护包，禁止特批。")
        }
        val min = (Regex("\\d+").find(fields["MIN"] ?: fields["MINUTES"] ?: "10")?.value?.toIntOrNull() ?: 10)
            .coerceIn(1, config.permitMaxMin)
        val purpose = (fields["PURPOSE"] ?: fields["REASON"] ?: "").trim()
        if (purpose.length < 6) {
            return PermitParseResult.Rejected("vague_purpose", "PURPOSE 至少写明 6 字以上具体用途与产出物。")
        }
        return PermitParseResult.Parsed(
            code = code,
            pkg = pkg,
            minutes = min,
            purpose = purpose.take(120),
            updatedPool = cleanPool.consume(code),
        )
    }

    fun parseAndVerifyPass(
        rawClipboard: String?,
        noncePool: NoncePoolState,
        activeWindowCode: String,
        windowStartedElapsedMs: Long,
        nowElapsedMs: Long,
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
        val m = PASS_BLOCK_RE.findAll(raw).lastOrNull()
            ?: return ReceiptVerifyResult.Rejected("missing_block", "未检测到 【DFY_PASS】...【/DFY_PASS】 回执块。")

        // Gate 1: Minimum 60s dwell time inside Gemini verify window
        if (windowStartedElapsedMs > 0L && config.minVerifyDwellSec > 0) {
            val dwellMs = (nowElapsedMs - windowStartedElapsedMs).coerceAtLeast(0L)
            val minMs = config.minVerifyDwellSec * 1000L
            if (dwellMs < minMs) {
                val waitSec = ((minMs - dwellMs + 999L) / 1000L).toInt()
                return ReceiptVerifyResult.Rejected(
                    "too_fast_under_60s",
                    "进入验收窗仅 ${dwellMs / 1000} 秒（门禁要求 ≥${config.minVerifyDwellSec} 秒），还需 ${waitSec} 秒再交真实证据核验。",
                )
            }
        }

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

        // Gate 2: Dynamic 4-char CODE matching bound window code & non-replay (only consumed on final success)
        val rawCode = fields["CODE"].orEmpty().uppercase().replace(Regex("[\\s\\-`*]"), "")
        if (rawCode.length != 4) {
            val hint = activeWindowCode.ifBlank { noncePool.pruned(nowWall).active.lastOrNull()?.code.orEmpty() }.ifBlank { "无" }
            return ReceiptVerifyResult.Rejected("missing_code", "回执缺少 4 位 CODE（当前绑定码：$hint）。")
        }
        val cleanPool = noncePool.pruned(nowWall)
        if (rawCode in cleanPool.consumed) {
            return ReceiptVerifyResult.Rejected("replay_code", "验证码 $rawCode 已消费作废，严禁重放旧回执。")
        }
        if (activeWindowCode.isNotBlank() && rawCode != activeWindowCode.trim().uppercase()) {
            return ReceiptVerifyResult.Rejected(
                "code_mismatch",
                "验证码 $rawCode 与当前块绑定码 ${activeWindowCode.trim().uppercase()} 不一致。",
            )
        }
        val matchedNonce = cleanPool.active.firstOrNull { it.code == rawCode }
            ?: return ReceiptVerifyResult.Rejected(
                "invalid_or_expired_code",
                "验证码 $rawCode 无效或已过 30 分钟有效期。",
            )

        // Bug fix: relax Gemini source window from 35s to 5 minutes so detouring never causes false source rejection
        if (requireGeminiSource) {
            val ageMs = if (lastGeminiForegroundWallMs > 0L) (nowWall - lastGeminiForegroundWallMs) else Long.MAX_VALUE
            if (ageMs !in 0L..(5 * 60_000L)) {
                return ReceiptVerifyResult.Rejected(
                    "source_not_gemini",
                    "最近 5 分钟内未打开过 Gemini，建议使用主界面【提交双重验收】或回到 Gemini 重新复制。",
                )
            }
        }

        val rawRes = (fields["RESULT"] ?: fields["STATUS"] ?: "PASS").trim().uppercase()
        if (rawRes !in setOf("PASS", "PARTIAL", "PIVOT", "LIVE")) {
            return ReceiptVerifyResult.Rejected("invalid_result", "【DFY_PASS】RESULT=$rawRes 无效，定计划请用 【DFY_PLAN】。")
        }

        val scoreVal = Regex("\\d+").find(fields["SCORE"] ?: "")?.value?.toIntOrNull() ?: -1
        if (rawRes != "LIVE") {
            if (scoreVal < 0) {
                return ReceiptVerifyResult.Rejected("missing_score", "回执缺少 SCORE 字段。")
            }
            if (scoreVal < 30) {
                return ReceiptVerifyResult.Rejected(
                    "score_below_30",
                    "Gemini 评分仅 $scoreVal 分（<30 分完全未达标），当前 CODE 仍保留可补交。",
                )
            }
        }

        val did = (fields["DID"] ?: fields["TASK"] ?: fields["SUMMARY"] ?: fields["DONE"] ?: "").trim()
        if (did.length < 6) {
            return ReceiptVerifyResult.Rejected("did_too_short", "DID 字段至少需要 6 个字写清真实完成的证据内容。")
        }
        if (did.contains("一句话写清实际交图") || did.contains("一句话写清具体验收通过")) {
            return ReceiptVerifyResult.Rejected("template_placeholder", "检测到未替换的模板占位符，请让 Gemini 按真实证据填写 DID。")
        }

        val breakpoint = (fields["BREAKPOINT"] ?: fields["NEXT"] ?: fields["NEXT_STEP"] ?: "").trim().take(200)
        val requestedReward = Regex("\\d+").find(fields["REWARD_MIN"] ?: fields["REWARD"] ?: "0")
            ?.value?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val liveMinutes = Regex("\\d+").find(fields["LIVE_MIN"] ?: "${config.liveWatchDurationMin}")
            ?.value?.toIntOrNull()?.coerceIn(5, 90) ?: config.liveWatchDurationMin
        val isPivot = rawRes == "PIVOT" || (fields["PIVOT"]?.trim()?.lowercase() in setOf("true", "1", "yes", "是"))

        if (rawRes == "LIVE") {
            return ReceiptVerifyResult.Verified(
                code = matchedNonce.code,
                result = "LIVE",
                did = did.take(240),
                score = if (scoreVal >= 0) scoreVal.coerceIn(0, 100) else 60,
                breakpoint = breakpoint.ifBlank { did.take(80) },
                grantedRewardMin = 0,
                requestedRewardMin = 0,
                liveMinutes = liveMinutes,
                completesBlock = false,
                isPivot = false,
                updatedPool = cleanPool.consume(matchedNonce.code),
                cappedNote = "",
            )
        }

        val todayGranted = ledger.statsFor(day).rewardGrantedMin
        val outcome = JudgePromptBuilder.computeDeterministicVerdict(
            rawVerdict = rawRes,
            score = scoreVal,
            did = did,
            breakpoint = breakpoint.ifBlank { did.take(80) },
            requestedMin = requestedReward,
            isPivotFlag = isPivot,
            reason = "",
            todayGrantedMin = todayGranted,
            config = config,
        )
        val cappedNote = when (outcome.verdict) {
            "PARTIAL" -> "（残血结转：发 ${outcome.grantedRewardMin}m 喘息并继承断点）"
            "PIVOT" -> "（中途换轨：奖励按 50% 折算为 ${outcome.grantedRewardMin}m）"
            else -> if (requestedReward > config.maxRewardPerPassMin) "（已按单次上限截断为 ${outcome.grantedRewardMin}m）" else ""
        }

        return ReceiptVerifyResult.Verified(
            code = matchedNonce.code,
            result = outcome.verdict,
            did = outcome.did,
            score = outcome.score,
            breakpoint = outcome.breakpoint,
            grantedRewardMin = outcome.grantedRewardMin,
            requestedRewardMin = requestedReward,
            liveMinutes = liveMinutes,
            completesBlock = outcome.completesBlock,
            isPivot = outcome.isPivot,
            updatedPool = cleanPool.consume(matchedNonce.code),
            cappedNote = cappedNote,
        )
    }
}
