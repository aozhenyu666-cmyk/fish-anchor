package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pure-JVM Generative UI Widget Engine ("方框能力") for 1-on-1 AI Coach & Smart Dispatcher:
 * - Structures interactive widgets embedded inside chat bubbles (KPI tracker, Obsidian vault interrogation,
 *   one-tap 10m slice ignition, choice gates, WeChat/BOSS triage, and Gemini Live handoff).
 * - Guarantees intelligent deterministic responses & widgets even when cloud API is offline or 401.
 */
enum class CoachWidgetKind(val code: String) {
    KPI_TRACKER("kpi_tracker"),
    VAULT_INTERROGATION("vault_interrogation"),
    ACTION_SLICE("action_slice"),
    CHOICE_GATE("choice_gate"),
    INTEL_TRIAGE("intel_triage"),
    LIVE_HANDOFF("live_handoff"),
    ;

    companion object {
        fun fromCode(raw: String?): CoachWidgetKind? =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) }
    }
}

data class CoachWidgetCard(
    val kind: CoachWidgetKind,
    val id: String,
    val title: String,
    val subtitle: String = "",
    val badge: String = "",
    val source: String = "",
    val prompt: String = "",
    val options: List<String> = emptyList(),
    val sliceTitle: String = "",
    val durationMin: Int = 10,
    val channelCode: String = "open_study",
    val itemId: String = "",
    val kpiJson: Map<String, Any?> = emptyMap(),
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "kind" to kind.code,
        "id" to id,
        "title" to title,
        "subtitle" to subtitle,
        "badge" to badge,
        "source" to source,
        "prompt" to prompt,
        "options" to options,
        "sliceTitle" to sliceTitle,
        "durationMin" to durationMin,
        "channelCode" to channelCode,
        "itemId" to itemId,
        "kpiJson" to kpiJson,
    )
}

object CoachWidgetEngine {
    const val MAX_WIDGETS_PER_MSG = 3

    fun toMaps(cards: List<CoachWidgetCard>): List<Map<String, Any?>> =
        cards.take(MAX_WIDGETS_PER_MSG).map { it.toMap() }

    fun encodeWidgets(cards: List<CoachWidgetCard>): String =
        AnchorJson.encode(toMaps(cards))

    fun decodeWidgets(rawJson: String): List<CoachWidgetCard> {
        if (rawJson.isBlank()) return emptyList()
        val raw = runCatching { AnchorJson.parse(rawJson) as? List<*> }.getOrNull() ?: return emptyList()
        return parseWidgetsFromMapList(raw)
    }

    fun parseWidgetsFromMapList(rawList: List<*>): List<CoachWidgetCard> {
        val out = ArrayList<CoachWidgetCard>()
        for (item in rawList) {
            val m = item as? Map<*, *> ?: continue
            val kind = CoachWidgetKind.fromCode(m["kind"] as? String) ?: continue
            val title = (m["title"] as? String)?.trim().orEmpty()
            if (title.isBlank()) continue
            val opts = (m["options"] as? List<*>)
                ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                ?.take(4)
                .orEmpty()
            val rawKpi = (m["kpiJson"] as? Map<*, *>)
                ?.entries
                ?.associate { (k, v) -> k.toString() to v }
                .orEmpty()
            out.add(
                CoachWidgetCard(
                    kind = kind,
                    id = (m["id"] as? String)?.trim().orEmpty().ifBlank { "w_${kind.code}_${out.size}" },
                    title = title.take(72),
                    subtitle = (m["subtitle"] as? String)?.trim().orEmpty().take(180),
                    badge = (m["badge"] as? String)?.trim().orEmpty().take(28),
                    source = (m["source"] as? String)?.trim().orEmpty().take(60),
                    prompt = (m["prompt"] as? String)?.trim().orEmpty().take(220),
                    options = opts,
                    sliceTitle = (m["sliceTitle"] as? String)?.trim().orEmpty().take(48),
                    durationMin = ((m["durationMin"] as? Number)?.toInt() ?: 10).coerceIn(5, 60),
                    channelCode = (m["channelCode"] as? String)?.trim().orEmpty().ifBlank { "open_study" },
                    itemId = (m["itemId"] as? String)?.trim().orEmpty(),
                    kpiJson = rawKpi,
                ),
            )
            if (out.size >= MAX_WIDGETS_PER_MSG) break
        }
        return out
    }

    fun vaultCardToWidget(
        card: VaultInterrogationCard,
        quickOptions: List<String> = emptyList(),
    ): CoachWidgetCard = CoachWidgetCard(
        kind = CoachWidgetKind.VAULT_INTERROGATION,
        id = "vw_${card.id}",
        title = card.title,
        subtitle = card.excerpt,
        badge = "知识库反问",
        source = card.source,
        prompt = card.question,
        options = quickOptions,
    )

    fun kpiWidget(kpi: DailyKpiSnapshot, hourOfDay: Int): CoachWidgetCard = CoachWidgetCard(
        kind = CoachWidgetKind.KPI_TRACKER,
        id = "kpi_${kpi.day}",
        title = "今日硬指标仪表 · ${kpi.completionScorePct()}%",
        subtitle = "当前短板：${kpi.weakestGapLabel(hourOfDay)}（点下方按钮直接记账）",
        badge = "实时底数",
        kpiJson = kpi.toMap(),
    )

    fun buildProactiveOpeningTurn(
        kpi: DailyKpiSnapshot,
        vaultCard: VaultInterrogationCard,
        topIntel: AggregatedNotifItem?,
        topSliceTitle: String,
        hourOfDay: Int,
    ): Pair<String, List<CoachWidgetCard>> {
        val gap = kpi.weakestGapLabel(hourOfDay)
        val header = buildString {
            append("先看今天客观底数：投递 ").append(kpi.resumesSent).append("/").append(kpi.resumesTarget)
            append("，学习 ").append(kpi.studyMin).append("m，刷题 ").append(kpi.questionsSolved)
            append("，Live ").append(kpi.liveMin).append("m。短板在「").append(gap).append("」。\n")
            append("别用抽象口号敷衍我，直接把下面【知识库质询方框】里的这一问实打实回出来。")
        }

        val widgets = ArrayList<CoachWidgetCard>()
        val quickChoices = if (kpi.resumesSent == 0 && hourOfDay >= 14) {
            listOf("现在去 BOSS 投 2 家", "先改完简历第1段 10m", "先刷 10 题资料分析破冰")
        } else {
            listOf("卡在起步太沉，给我切 10m", "刚做完一段，帮我冷验收", "先处理未读高优消息")
        }
        widgets.add(vaultCardToWidget(vaultCard, quickChoices))
        widgets.add(kpiWidget(kpi, hourOfDay))

        if (topIntel != null && !topIntel.handled) {
            widgets.add(
                CoachWidgetCard(
                    kind = CoachWidgetKind.INTEL_TRIAGE,
                    id = "intel_${topIntel.id}",
                    title = "${topIntel.appLabel} · ${topIntel.sender}",
                    subtitle = topIntel.body.take(120),
                    badge = topIntel.matchReason,
                    itemId = topIntel.id,
                    sliceTitle = "处理${topIntel.appLabel}(${topIntel.sender.take(6)})",
                    durationMin = 10,
                ),
            )
        } else if (topSliceTitle.isNotBlank()) {
            widgets.add(
                CoachWidgetCard(
                    kind = CoachWidgetKind.ACTION_SLICE,
                    id = "slice_open",
                    title = "当前第一待办切片",
                    subtitle = "10m 物理起手优于空想规划，点左键直接锁机开跑。",
                    badge = "10m 切片",
                    sliceTitle = topSliceTitle.take(40),
                    durationMin = 10,
                    channelCode = if (topSliceTitle.contains("BOSS") || topSliceTitle.contains("简历") || topSliceTitle.contains("求职")) {
                        "job_hunt"
                    } else {
                        "open_study"
                    },
                ),
            )
        }
        return header to widgets.take(MAX_WIDGETS_PER_MSG)
    }

    fun buildOfflineSmartReply(
        userText: String,
        kpi: DailyKpiSnapshot,
        vaultCard: VaultInterrogationCard,
        topIntel: AggregatedNotifItem?,
        topSliceTitle: String,
        apiErrorHint: String,
        hourOfDay: Int = 15,
    ): Pair<String, List<CoachWidgetCard>> {
        val low = userText.lowercase()
        val isJob = listOf("简历", "boss", "求职", "投递", "面试", "工作", "hr").any { low.contains(it) }
        val isStuck = listOf("累", "不想", "没动力", "主动", "走神", "闲逛", "崩", "挺不住", "卡", "拖").any { low.contains(it) }
        val isDone = listOf("做完", "投了", "刷完", "完成", "回了", "改完").any { low.contains(it) }

        val widgets = ArrayList<CoachWidgetCard>()
        val coreMsg = when {
            isDone -> {
                widgets.add(kpiWidget(kpi, hourOfDay))
                widgets.add(
                    CoachWidgetCard(
                        kind = CoachWidgetKind.CHOICE_GATE,
                        id = "done_next",
                        title = "交付已落袋，选下一步闭环动作",
                        subtitle = "避免做完一件事后顺手滑进手机闲逛。",
                        badge = "闭环收口",
                        options = listOf("直接记录 +1 指标并开启下一块 10m", "转 Gemini Live 语音复盘刚做的错因", "去统筹台看看高优微信消息"),
                    ),
                )
                "收到你的实际推进，已把当前硬指标表附在下方给你点选记账。别停在口头确认，点下面的按钮把刚做的结果写入指标并立刻接下一块 10m。"
            }
            isJob -> {
                widgets.add(
                    CoachWidgetCard(
                        kind = CoachWidgetKind.ACTION_SLICE,
                        id = "boss_tunnel_15",
                        title = "BOSS 求职定向专道 · 15m",
                        subtitle = "仅放行 BOSS直聘 与简历工具，要求：15m 内至少有效沟通/投递 2 家。",
                        badge = "定向专道",
                        sliceTitle = "BOSS 定向沟通并投递 2 家岗位",
                        durationMin = 15,
                        channelCode = "job_hunt",
                    ),
                )
                widgets.add(kpiWidget(kpi, hourOfDay))
                "别停留在“准备找工作”的想象里，今天投递 ${kpi.resumesSent}/${kpi.resumesTarget} 份。点下方【BOSS 求职定向专道】直接开跑 15 分钟，只投或沟通，回来点 +1 投递记账。"
            }
            isStuck -> {
                widgets.add(vaultCardToWidget(vaultCard, listOf("行，先切 10m 最小动作", "我想直接开 Gemini Live 说话", "先把这件家事/求职回电做掉")))
                widgets.add(
                    CoachWidgetCard(
                        kind = CoachWidgetKind.ACTION_SLICE,
                        id = "icebreak_10m",
                        title = "低阻 10m 强制重启切片",
                        subtitle = topSliceTitle.ifBlank { "翻开手头资料第 1 页做前 3 题 / 或 BOSS 看 3 个岗位" },
                        badge = "降阻破冰",
                        sliceTitle = topSliceTitle.ifBlank { "10m 最小物理重启" },
                        durationMin = 10,
                        channelCode = "open_study",
                    ),
                )
                widgets.add(
                    CoachWidgetCard(
                        kind = CoachWidgetKind.LIVE_HANDOFF,
                        id = "live_rescue",
                        title = "大脑发木？语音保活比硬写文字快",
                        subtitle = "把当前状态带入 Gemini Live 开口说 3 句话拉回注意力。",
                        badge = "Live 救援",
                    ),
                )
                "靠意志力硬扛只会越拖越崩，这是你历史样本里的典型「低电量静止摩擦」。别做大计划，先回下面知识库方框里的那 1 问，或直接点 10m 切片 / Live 救援。"
            }
            else -> {
                widgets.add(vaultCardToWidget(vaultCard))
                if (topIntel != null && !topIntel.handled) {
                    widgets.add(
                        CoachWidgetCard(
                            kind = CoachWidgetKind.INTEL_TRIAGE,
                            id = "intel_fb_${topIntel.id}",
                            title = "${topIntel.appLabel} · ${topIntel.sender}",
                            subtitle = topIntel.body.take(120),
                            badge = topIntel.matchReason,
                            itemId = topIntel.id,
                            sliceTitle = "回复${topIntel.sender.take(8)}",
                            durationMin = 10,
                        ),
                    )
                } else {
                    widgets.add(kpiWidget(kpi, hourOfDay))
                }
                "当前底数：${kpi.toAgentBrief()}。先用下方知识库质询方框回清这 1 个卡点，或直接切入 10m 切片。"
            }
        }

        val fullReply = if (apiErrorHint.isNotBlank()) {
            "$coreMsg\n\n（$apiErrorHint）"
        } else {
            coreMsg
        }
        return fullReply to widgets.take(MAX_WIDGETS_PER_MSG)
    }

    fun buildDeterministicSmartSlices(
        kpi: DailyKpiSnapshot,
        highIntel: List<AggregatedNotifItem>,
        openRealTasks: List<String>,
        existingOpenTitles: List<String>,
        hourOfDay: Int,
    ): List<Pair<String, Int>> {
        val out = ArrayList<Pair<String, Int>>()
        val unreadHigh = highIntel.firstOrNull { !it.handled }
        if (unreadHigh != null) {
            out.add("回高优${unreadHigh.appLabel}(${unreadHigh.sender.take(6)})：${unreadHigh.body.take(16)}" to 10)
        }
        if (kpi.resumesSent < kpi.resumesTarget) {
            val need = (kpi.resumesTarget - kpi.resumesSent).coerceAtMost(2)
            out.add("BOSS 筛岗沟通并实投 ${need} 家（填简历指标）" to 15)
        }
        val firstReal = openRealTasks.firstOrNull()?.take(22)
        if (!firstReal.isNullOrBlank()) {
            out.add("72h排雷：$firstReal" to 10)
        }
        if (out.size < 3 && kpi.questionsSolved < kpi.questionsTarget) {
            out.add("闭卷连刷 6 题（错因归纳 1 句）" to 15)
        }
        for (t in existingOpenTitles) {
            if (out.size >= 3) break
            if (out.none { it.first == t }) {
                out.add(t to 10)
            }
        }
        if (out.isEmpty()) {
            if (hourOfDay >= 21) {
                out.add("核对明日第 1 个 10s 起手动作与死线" to 10)
            } else {
                out.add("翻开资料第 1 页做 5 题 + 对账 1 句" to 10)
            }
        }
        return out.take(3)
    }
}
