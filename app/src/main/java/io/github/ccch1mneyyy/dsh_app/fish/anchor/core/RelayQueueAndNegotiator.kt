package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

enum class LegalNegotiationOp(val code: String, val label: String, val hint: String) {
    SWAP_ORDER("swap", "调换先后顺序", "先把卡住的切片往后放，先干排在后面的顺手任务"),
    DOWNSCALE_MICRO("downscale", "降阶为 10m 微步", "保留核心目标，只压缩到 10–15 分钟极小起手（绝不归零）"),
    SUBSTITUTE_URGENT("substitute", "突发急事合法替换", "填明确截止时间并挂事后回执，临时顶替当前切片"),
}

data class NegotiationRequest(
    val op: LegalNegotiationOp,
    val targetSliceId: String,
    val swapWithSliceId: String = "",
    val downscaledMin: Int = 10,
    val downscaledTitle: String = "",
    val urgentTitle: String = "",
    val urgentDeadline: String = "",
    val inStudyWindow: Boolean = true,
)

data class NegotiationVerdict(
    val allowed: Boolean,
    val reason: String,
    val updatedSlices: List<PlanSliceRow>,
    val requiresPostReceipt: Boolean = false,
)

enum class ContextRouterKind(val code: String, val title: String, val subtitle: String) {
    SCHEDULE_DISPATCH("schedule", "统筹排班单", "2–3h 接力排班"),
    VERIFY_15M("verify_15m", "15m 验收单", "交图+挑战码验收"),
    CAMPAIGN_HILL("campaign_hill", "谋划攻坚单", "山丘破盲区与10s断点"),
    INBOX_CLEAR("inbox_clear", "信息清淤单", "碎碎念+72h排雷"),
    BEHAVIOR_AUDIT("behavior_audit", "行为汇报单", "4栏实测+空聊红灯"),
    ;

    companion object {
        fun fromCode(raw: String?): ContextRouterKind =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: SCHEDULE_DISPATCH
    }
}

data class CampaignHillMeta(
    val campaignId: String,
    val name: String,
    val hillPos: Int, // 0..50 uphill ("破盲区"), 51..100 downhill ("猛推量")
    val lastBreakpoint10s: String = "",
    val bottleneckAssumption: String = "",
    val isActiveWip: Boolean = true,
) {
    fun zoneLabel(): String = if (hillPos <= 50) "上坡破盲区 ($hillPos%)" else "下坡猛推量 ($hillPos%)"
}

data class TargetedBriefSnapshot(
    val logicalDay: String,
    val dayPhaseLabel: String,
    val energyModeLabel: String,
    val openSlices: List<PlanSliceRow> = emptyList(),
    val activeChallenge: SliceChallengeState? = null,
    val hillCampaigns: List<CampaignHillMeta> = emptyList(),
    val unprocessedFragments: List<String> = emptyList(),
    val urgent72hTasks: List<String> = emptyList(),
    val usageSummary: DailyUsageSummary? = null,
    val liveMin: Int = 0,
    val breakBankMin: Int = 0,
    val pcSnapshotLine: String = "",
    val aiChatAudit: AiChatAuditResult = AiChatAuditResult(false, "AI 0m / 实干 0m", ""),
    val extraNote: String = "",
)

enum class EarnTokenChannel(val code: String, val label: String, val rewardMin: Int) {
    CLEAN_SLICE_15M("clean_slice", "干净15m切片", 5),
    QUIZ_VARIANT_3("quiz_3", "变式/错题3题", 3),
    INBOX_FRAGMENT("inbox_frag", "实质碎碎念1条", 1),
    DESK_ANCHOR_START("desk_start", "书桌NFC/5m核查", 5),
}

data class FragmentRewardDecision(
    val eligible: Boolean,
    val rewardMin: Int,
    val reason: String,
)

data class TokenSpendDecision(
    val allowed: Boolean,
    val grantedMin: Int,
    val reason: String,
)

data class ParsedRelaySlice(
    val title: String,
    val durationMin: Int,
    val profileCode: String,
    val proofSpec: String,
)

data class ParsedInboxTag(
    val categoryCode: String,
    val summary: String,
    val isRisk72h: Boolean,
    val firstStep: String,
)

data class ParsedVariantCloze(
    val question: String,
    val expectedAnswer: String,
    val hint: String,
    val explanation: String,
)

/**
 * Pure JVM-testable V13 Breakthrough 4 & 5 & 4-File Vault Engine:
 * - Bounded Plan Negotiator: strictly 3 legal adjustments; rejects sycophantic 0-core or entertainment overrides.
 * - Plan-Incomplete Gate (open slices < 2) + 5 Targeted Context Brief Routers.
 * - Unified 4-Channel Earn-Time Token Economy (+1m fragment capped at 10m/day, >=2m spacing).
 * - Shape Up WIP<=2 Hill Chart enforcer + Weak-API resilient JSON extractors.
 * - 4 Durable Obsidian Vault Markdown builders.
 */
object RelayQueueAndNegotiator {
    const val MIN_OPEN_SLICES_FOR_COMPLETE_PLAN = 2
    const val MAX_FRAGMENT_REWARD_PER_DAY_MIN = 10
    const val MIN_FRAGMENT_SPACING_MS = 2 * 60_000L
    const val MIN_FRAGMENT_SUBSTANTIVE_CHARS = 10

    private val FORBIDDEN_RELAX_RE = Regex("(刷抖音|打游戏|看B站|小红书|刷视频|放假一天|今天不算|归零|清零|不学了|娱乐一下)")
    private val PUNCT_WS_RE = Regex("[\\s\\p{Punct}，。！？、；：“”‘’（）【】《》…—·]+")

    fun isPlanIncomplete(slices: List<PlanSliceRow>): Boolean =
        slices.count { it.status != "done" } < MIN_OPEN_SLICES_FOR_COMPLETE_PLAN

    fun negotiatePlan(
        currentSlices: List<PlanSliceRow>,
        req: NegotiationRequest,
    ): NegotiationVerdict {
        val openList = currentSlices.filter { it.status != "done" }
        val targetIdx = currentSlices.indexOfFirst { it.id == req.targetSliceId && it.status != "done" }
        if (targetIdx < 0) {
            return NegotiationVerdict(false, "未找到可调整的未完成切片。", currentSlices)
        }
        val target = currentSlices[targetIdx]

        return when (req.op) {
            LegalNegotiationOp.SWAP_ORDER -> {
                val otherIdx = currentSlices.indexOfFirst { it.id == req.swapWithSliceId && it.status != "done" }
                if (otherIdx < 0 || otherIdx == targetIdx) {
                    return NegotiationVerdict(false, "请指定排在后面的另一块未完成切片进行互换。", currentSlices)
                }
                val mutable = currentSlices.toMutableList()
                val tmp = mutable[targetIdx]
                mutable[targetIdx] = mutable[otherIdx].copy(orderIndex = targetIdx)
                mutable[otherIdx] = tmp.copy(orderIndex = otherIdx)
                val normalized = mutable.mapIndexed { idx, row -> row.copy(orderIndex = idx) }
                NegotiationVerdict(true, "已合法互换顺序，优先先做「${mutable[targetIdx].title}」以保持连续。", normalized)
            }
            LegalNegotiationOp.DOWNSCALE_MICRO -> {
                val cleanTitle = req.downscaledTitle.trim().ifBlank { target.title }
                if (req.inStudyWindow && FORBIDDEN_RELAX_RE.containsMatchIn(cleanTitle)) {
                    return NegotiationVerdict(false, "防顺从护栏拦截：学习时段禁止将核心切片降阶为娱乐或休眠，请保持在 10m 最小学习动作！", currentSlices)
                }
                if (req.downscaledMin < 10) {
                    return NegotiationVerdict(false, "护栏拦截：只允许降阶为 10–15m 最小起手，禁止将学习量压降到 0 或低于 10m。", currentSlices)
                }
                val safeMin = req.downscaledMin.coerceIn(10, 15)
                val updated = currentSlices.toMutableList()
                val microTitle = if (cleanTitle.startsWith("[微步")) cleanTitle else "[微步${safeMin}m] $cleanTitle"
                updated[targetIdx] = target.copy(title = microTitle, durationMin = safeMin)
                NegotiationVerdict(true, "已合法降阶为 ${safeMin}m 最小起手（保留核心主线，拒绝清零）。", updated)
            }
            LegalNegotiationOp.SUBSTITUTE_URGENT -> {
                val uTitle = req.urgentTitle.trim()
                val uDeadline = req.urgentDeadline.trim()
                if (uTitle.length < 4 || uDeadline.length < 2) {
                    return NegotiationVerdict(false, "突发急事替换必须写明具体事务（≥4字）与明确截止时限（如 16:30 前）。", currentSlices)
                }
                if (req.inStudyWindow && FORBIDDEN_RELAX_RE.containsMatchIn(uTitle)) {
                    return NegotiationVerdict(false, "防顺从护栏拦截：禁止借急事名义将学习切片替换为娱乐活动。", currentSlices)
                }
                if (openList.isEmpty()) {
                    return NegotiationVerdict(false, "当前无在列核心切片可替换。", currentSlices)
                }
                val updated = currentSlices.toMutableList()
                updated[targetIdx] = target.copy(
                    title = "[急事|$uDeadline] $uTitle",
                    durationMin = 15,
                )
                NegotiationVerdict(
                    allowed = true,
                    reason = "已替换为突发急事「$uTitle」（时限 $uDeadline），完成后必须回交物理回执。",
                    updatedSlices = updated,
                    requiresPostReceipt = true,
                )
            }
        }
    }

    fun buildTargetedBrief(kind: ContextRouterKind, s: TargetedBriefSnapshot): String {
        val u = s.usageSummary
        val studyM = u?.studyMin ?: 0
        val aiM = u?.aiMin ?: 0
        val greyM = u?.effectiveGreyZoneMin ?: 0
        val entM = u?.entertainmentMin ?: 0
        val pcExtra = if (s.pcSnapshotLine.isNotBlank()) "\n• 电脑侧：${s.pcSnapshotLine}" else ""
        val extra = if (s.extraNote.isNotBlank()) "\n• 补充现场：${s.extraNote.trim()}" else ""

        return when (kind) {
            ContextRouterKind.SCHEDULE_DISPATCH -> {
                val queueLines = s.openSlices.take(5).mapIndexed { i, row ->
                    "${i + 1}. ${row.title} (${row.durationMin}m | ${WorkProfile.fromCode(row.workProfileCode).label})"
                }.ifEmpty { listOf("当前队列为空（计划不完整闸亮起）") }
                """
【语锚 V13 · ① 统筹排班单 (${s.logicalDay} · ${s.dayPhaseLabel} · ${s.energyModeLabel})】
• 硬边界：学习时段禁止娱乐，绝不把今日核心降为0；每块仅10–15m单步，给出 2–3 小时接力队列。
• 现存未完切片（${s.openSlices.size}块）：
${queueLines.joinToString("\n")}
• 客观底座：学习${studyM}m | AI${aiM}m(Live${s.liveMin}m) | 灰区${greyM}m | 放风余${s.breakBankMin}m$extra

请输出「接下来 2~3 小时可执行的 15m 接力切片清单（含名称/时长/允许App/交付标准）」，并在文末附 1 行：
【语锚调度】模式=专注 | 放行=无 | 焦点=12字以内首步 | 拉回=15m | 验收=结束后验证问题
                """.trim()
            }
            ContextRouterKind.VERIFY_15M -> {
                val ch = s.activeChallenge
                val challengeLine = when {
                    ch == null -> "• 挑战码：未签发（仅作口头复核）"
                    ch.status == ChallengeCodeStatus.TAINTED || ch.unauthorizedSec >= ChallengeTaintEngine.TAINT_THRESHOLD_SEC ->
                        "• ⚠️ 挑战码：${ch.code} 【已污染 TAINTED · 越界 ${ch.unauthorizedSec}s (${ch.taintOffenderPkg}) —— 请勿给予鼓励与放风，直接指出分心问题！】"
                    else ->
                        "• ✅ 挑战码：${ch.code} 【干净 CLEAN · 越界 ${ch.unauthorizedSec}s | 绑定切片：${ch.sliceTitle}】"
                }
                """
【语锚 V13 · ② 15m 验收单 (${s.logicalDay} · ${s.dayPhaseLabel})】
$challengeLine
• 当日实测：学习${studyM}m | 娱乐${entM}m | 放风余${s.breakBankMin}m$extra

我已随本单附带（或贴入）刚才的现场截图/实做记录。请直接验收：1) 是否真推进而非假动作；2) 只给下个 15m 的唯一微步；若挑战码为 TAINTED 请当场拒绝放水。
【语锚调度】模式=专注 | 放行=无 | 焦点=下一15m微步 | 拉回=15m | 验收=一句具体追问
                """.trim()
            }
            ContextRouterKind.CAMPAIGN_HILL -> {
                val wipList = enforceWipLimit(s.hillCampaigns).filter { it.isActiveWip }
                val campLines = wipList.mapIndexed { i, c ->
                    "${i + 1}. 《${c.name}》 ${c.zoneLabel()} | 核心假设/盲区=${c.bottleneckAssumption.ifBlank { "待定位" }} | 上次10s断点=${c.lastBreakpoint10s.ifBlank { "无" }}"
                }.ifEmpty { listOf("暂无激活长线战役（上限 WIP<=2）") }
                """
【语锚 V13 · ③ 谋划攻坚单（山丘上坡破盲区 · WIP<=2）】
${campLines.joinToString("\n")}$extra

请用《实证基准率》刺穿盲区：不要讲空道理，只帮我回答：1) 当前最可能卡死的1个具体未知前提（日期/门槛/真题分母/流程节点）；2) 立刻能做的 10 分钟最小采数或拆解动作，并更新「10s 恢复断点」。
                """.trim()
            }
            ContextRouterKind.INBOX_CLEAR -> {
                val fragLines = s.unprocessedFragments.take(10).mapIndexed { i, f -> "${i + 1}. $f" }
                    .ifEmpty { listOf("近期无积压碎碎念") }
                val riskLines = s.urgent72hTasks.take(6).mapIndexed { i, r -> "${i + 1}. $r" }
                    .ifEmpty { listOf("无 72h 挂起现实雷区") }
                """
【语锚 V13 · ④ 信息清淤与 72h 排雷单】
• 未归类碎碎念（${s.unprocessedFragments.size}条）：
${fragLines.joinToString("\n")}
• 72h 现实硬死线：
${riskLines.joinToString("\n")}$extra

请把以上杂念归并进长期战役或 72h 现实待办，直接删掉无价值焦虑，并只吐出 1 个今天就能打掉的 2 分钟物理排雷动作。
                """.trim()
            }
            ContextRouterKind.BEHAVIOR_AUDIT -> {
                """
【语锚 V13 · ⑤ 行为审计与防空聊汇报单 (${s.logicalDay})】
• 四栏硬账本：学习${studyM}m | AI共脑${aiM}m(Live${s.liveMin}m) | 灰区${greyM}m | 纯娱乐${entM}m | 放风余${s.breakBankMin}m$pcExtra
• 防空聊检测：${if (s.aiChatAudit.redLight) "🔴 红灯（${s.aiChatAudit.nudgeMessage}）" else "🟢 正常（${s.aiChatAudit.ratioText}）"}$extra

禁止任何安慰或鸡汤，请基于以上客观时长：1) 点破今天唯一的时间漏斗；2) 判断是否需要调严明日锁机策略，并附 1 行【语锚调度】收口指令。
                """.trim()
            }
        }
    }

    fun evaluateFragmentReward(
        rawText: String,
        todayFragmentRewardMin: Int,
        lastFragmentRewardWallMs: Long,
        nowWallMs: Long = System.currentTimeMillis(),
    ): FragmentRewardDecision {
        val clean = PUNCT_WS_RE.replace(rawText.trim(), "")
        if (clean.length < MIN_FRAGMENT_SUBSTANTIVE_CHARS) {
            return FragmentRewardDecision(false, 0, "碎片需 ≥$MIN_FRAGMENT_SUBSTANTIVE_CHARS 个实质字才计入（当前 ${clean.length} 字），只存档不加时长。")
        }
        val distinctRatio = clean.toSet().size.toFloat() / clean.length.coerceAtLeast(1)
        if (distinctRatio < 0.30f) {
            return FragmentRewardDecision(false, 0, "检测到重复字符灌水，碎片仅记录不奖代币。")
        }
        if (todayFragmentRewardMin >= MAX_FRAGMENT_REWARD_PER_DAY_MIN) {
            return FragmentRewardDecision(false, 0, "碎片已安全入库！今日碎片奖励已达 ${MAX_FRAGMENT_REWARD_PER_DAY_MIN}m 上限（防刷分）。")
        }
        if (lastFragmentRewardWallMs > 0L && (nowWallMs - lastFragmentRewardWallMs) < MIN_FRAGMENT_SPACING_MS) {
            val waitSec = ((MIN_FRAGMENT_SPACING_MS - (nowWallMs - lastFragmentRewardWallMs)) / 1000L).coerceAtLeast(1L)
            return FragmentRewardDecision(false, 0, "碎片已存入！距上次碎片加分不足 2 分钟（还差 ${waitSec}s），防连刷暂不加分。")
        }
        return FragmentRewardDecision(true, EarnTokenChannel.INBOX_FRAGMENT.rewardMin, "碎片已入库，奖励 +1m 可支配休息代币！")
    }

    fun evaluateTokenSpend(
        balanceMin: Int,
        requestedMin: Int,
        inStudyWindow: Boolean,
        targetPkg: String,
    ): TokenSpendDecision {
        if (inStudyWindow) {
            return TokenSpendDecision(false, 0, "硬边界拦截：当前处于学习时段内，即使有放风代币也严禁支取娱乐，须等到休息窗！")
        }
        if (targetPkg.isBlank()) {
            return TokenSpendDecision(false, 0, "单 App 支取必须明确指定 1 个具体应用，禁止整包解封。")
        }
        if (balanceMin < 5) {
            return TokenSpendDecision(false, 0, "可用代币仅 ${balanceMin}m（至少攒满 5m 方可兑换 1 次单应用放风）。")
        }
        val granted = requestedMin.coerceIn(5, minOf(balanceMin, 30))
        return TokenSpendDecision(true, granted, "支取 ${granted}m 单 App 放风（余额将剩 ${balanceMin - granted}m）。")
    }

    fun enforceWipLimit(campaigns: List<CampaignHillMeta>, maxWip: Int = 2): List<CampaignHillMeta> {
        var activeCount = 0
        return campaigns.map { c ->
            if (c.isActiveWip && activeCount < maxWip) {
                activeCount++
                c
            } else {
                c.copy(isActiveWip = false)
            }
        }
    }

    fun extractJsonBlock(rawText: String): String {
        val trimmed = rawText.trim()
        val fenceMatch = Regex("```(?:json)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE).find(trimmed)
        if (fenceMatch != null) return fenceMatch.groupValues[1].trim()
        val objStart = trimmed.indexOf('{')
        val arrStart = trimmed.indexOf('[')
        val start = when {
            objStart >= 0 && arrStart >= 0 -> minOf(objStart, arrStart)
            objStart >= 0 -> objStart
            arrStart >= 0 -> arrStart
            else -> return trimmed
        }
        val endChar = if (trimmed[start] == '[') ']' else '}'
        val end = trimmed.lastIndexOf(endChar)
        return if (end > start) trimmed.substring(start, end + 1).trim() else trimmed
    }

    fun parseWeakApiSlices(rawJson: String): List<ParsedRelaySlice> {
        val candidate = extractJsonBlock(rawJson)
        val parsed = runCatching { AnchorJson.parse(candidate) }.getOrNull() ?: return emptyList()
        val list = when (parsed) {
            is List<*> -> parsed
            is Map<*, *> -> (parsed["slices"] as? List<*>) ?: (parsed["queue"] as? List<*>) ?: emptyList<Any?>()
            else -> emptyList<Any?>()
        }
        return list.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val title = (m["title"] ?: m["task"] ?: m["name"])?.toString()?.trim().orEmpty()
            if (title.isEmpty()) return@mapNotNull null
            val dur = ((m["durationMin"] ?: m["minutes"] ?: m["duration"]) as? Number)?.toInt()?.coerceIn(10, 45) ?: 15
            val prof = (m["profileCode"] ?: m["profile"])?.toString()?.trim().orEmpty().ifBlank { WorkProfile.GENERAL_STUDY.code }
            val proof = (m["proofSpec"] ?: m["proof"])?.toString()?.trim().orEmpty()
            ParsedRelaySlice(title = title.take(40), durationMin = dur, profileCode = prof, proofSpec = proof.take(60))
        }.take(8)
    }

    fun parseWeakApiInboxTag(rawJson: String): ParsedInboxTag? {
        val candidate = extractJsonBlock(rawJson)
        val m = runCatching { AnchorJson.parse(candidate) as? Map<*, *> }.getOrNull() ?: return null
        val summary = (m["summary"] ?: m["title"])?.toString()?.trim().orEmpty()
        if (summary.isEmpty()) return null
        val cat = (m["categoryCode"] ?: m["category"])?.toString()?.trim().orEmpty().ifBlank { "thought" }
        val isRisk = (m["isRisk72h"] as? Boolean) ?: false
        val firstStep = (m["firstStep"] ?: m["nextStep"])?.toString()?.trim().orEmpty()
        return ParsedInboxTag(categoryCode = cat, summary = summary.take(80), isRisk72h = isRisk, firstStep = firstStep.take(80))
    }

    fun parseWeakApiVariantCloze(rawJson: String): ParsedVariantCloze? {
        val candidate = extractJsonBlock(rawJson)
        val m = runCatching { AnchorJson.parse(candidate) as? Map<*, *> }.getOrNull() ?: return null
        val q = (m["question"] ?: m["prompt"])?.toString()?.trim().orEmpty()
        val ans = (m["expectedAnswer"] ?: m["answer"])?.toString()?.trim().orEmpty()
        if (q.isEmpty() || ans.isEmpty()) return null
        return ParsedVariantCloze(
            question = q,
            expectedAnswer = ans,
            hint = (m["hint"])?.toString()?.trim().orEmpty(),
            explanation = (m["explanation"])?.toString()?.trim().orEmpty(),
        )
    }

    // ==================== 4 Durable Obsidian Sovereign Vault Files ====================

    fun buildLongTermCampaignsMarkdown(campaigns: List<CampaignHillMeta>, day: String): String {
        val normalized = enforceWipLimit(campaigns)
        return buildString {
            appendLine("---")
            appendLine("title: \"LongTerm_Campaigns · 山丘作战大盘\"")
            appendLine("updated: $day")
            appendLine("wip_limit: 2")
            appendLine("---")
            appendLine("# LongTerm_Campaigns（Shape Up WIP≤2）")
            appendLine()
            if (normalized.isEmpty()) {
                appendLine("- 暂无长期战役。")
            } else {
                normalized.forEach { c ->
                    val tag = if (c.isActiveWip) "激活WIP" else "冻结排队"
                    appendLine("- **[$tag] ${c.name}** — ${c.zoneLabel()}")
                    appendLine("  - 卡脖子盲区：${c.bottleneckAssumption.ifBlank { "待定位" }}")
                    appendLine("  - 10s 恢复断点：${c.lastBreakpoint10s.ifBlank { "待记录" }}")
                }
            }
        }.trim() + "\n"
    }

    fun buildInboxFragmentsMarkdown(
        fragments: List<String>,
        urgent72hTasks: List<String>,
        day: String,
    ): String = buildString {
        appendLine("---")
        appendLine("title: \"Inbox_Fragments · 信息收集与72h雷达\"")
        appendLine("updated: $day")
        appendLine("---")
        appendLine("# Inbox_Fragments")
        appendLine()
        appendLine("## 72h 现实硬死线")
        if (urgent72hTasks.isEmpty()) appendLine("- 无紧迫现实事项。")
        else urgent72hTasks.forEach { appendLine("- [ ] $it") }
        appendLine()
        appendLine("## 碎碎念收集箱")
        if (fragments.isEmpty()) appendLine("- 今日暂无未整理碎片。")
        else fragments.forEach { appendLine("- $it") }
    }.trim() + "\n"

    fun buildTodayRelayQueueMarkdown(
        slices: List<PlanSliceRow>,
        challenge: SliceChallengeState?,
        day: String,
    ): String = buildString {
        appendLine("---")
        appendLine("title: \"Today_Relay_Queue · 今日15m接力队列\"")
        appendLine("updated: $day")
        appendLine("plan_incomplete: ${isPlanIncomplete(slices)}")
        appendLine("---")
        appendLine("# Today_Relay_Queue ($day)")
        appendLine()
        if (challenge != null) {
            appendLine("- 当前挑战码：**${challenge.code}** (${challenge.status.label} · 越界 ${challenge.unauthorizedSec}s)")
            appendLine()
        }
        if (slices.isEmpty()) {
            appendLine("- 队列为空（等待排班）。")
        } else {
            slices.forEach { s ->
                val mark = if (s.status == "done") "x" else " "
                appendLine("- [$mark] ${s.title} (`${s.durationMin}m` · ${WorkProfile.fromCode(s.workProfileCode).label})")
            }
        }
    }.trim() + "\n"

    fun buildBehaviorAuditLogMarkdown(
        day: String,
        usage: DailyUsageSummary?,
        liveMin: Int,
        aiAudit: AiChatAuditResult,
        earnTodayMin: Int,
        breakBankMin: Int,
    ): String = buildString {
        appendLine("---")
        appendLine("title: \"Behavior_Audit_Log · 行为与代币审计\"")
        appendLine("updated: $day")
        appendLine("ai_red_light: ${aiAudit.redLight}")
        appendLine("---")
        appendLine("# Behavior_Audit_Log ($day)")
        appendLine()
        appendLine("| 指标 | 数值 |")
        appendLine("| :--- | :--- |")
        appendLine("| 一类学习工具 | ${usage?.studyMin ?: 0}m |")
        appendLine("| AI 共脑 (含 Live) | ${usage?.aiMin ?: 0}m (Live ${liveMin}m) |")
        appendLine("| 灰区 / 纯娱乐 | ${usage?.effectiveGreyZoneMin ?: 0}m / ${usage?.entertainmentMin ?: 0}m |")
        appendLine("| 今日挣得代币 / 余额 | +${earnTodayMin}m / ${breakBankMin}m |")
        appendLine("| 防空聊状态 | ${if (aiAudit.redLight) "🔴 ${aiAudit.nudgeMessage}" else "🟢 ${aiAudit.ratioText}"} |")
    }.trim() + "\n"
}
