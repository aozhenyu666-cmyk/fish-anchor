package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pure JVM-testable Proactive Context-Triage & Gemini Escalation Engine:
 * - Reads real multi-source state FIRST (never emits empty generic pep talks).
 * - Explicitly distinguishes KNOWN facts vs MISSING info gaps (`缺数据待采数`).
 * - Surfaces 1–2 zero-typing quick-probe questions + 2–3 concrete A/B/C proposals.
 * - Escalates automatically to Gemini Live 6D Coach or Gemini Deep Chat when local
 *   confidence is low, gaps >= 3, API is offline/unhealthy, or user is stalling/drifting.
 */
object ProactiveContextTriageEngine {

    data class ContextDossierInput(
        val hourOfDay: Int = 10,
        val todayCoreMin: Int = 0,
        val todayGreyMin: Int = 0,
        val todayEntMin: Int = 0,
        val todayAiMin: Int = 0,
        val todayLiveMin: Int = 0,
        val verifiedSlotsToday: Int = 0,
        val targetSlotsToday: Int = 8,
        val breakBankMin: Int = 0,
        val doneSliceTitles: List<String> = emptyList(),
        val openSliceTitles: List<String> = emptyList(),
        val urgentRealTasks: List<String> = emptyList(),
        val unreadHighIntel: List<String> = emptyList(),
        val vaultCardsCount: Int = 0,
        val topVaultTitle: String = "",
        val pcActivitySummary: String = "",
        val minutesSinceLastOutput: Int = 0,
        val unansweredStreak: Int = 0,
        val energyScore: Int = 3,
        val apiConfigured: Boolean = false,
        val apiHealthy: Boolean = false,
        val liveOnline: Boolean = false,
        val userContextNote: String = "",
    )

    data class QuickProbeOption(
        val label: String,
        val injectNote: String,
    ) {
        fun toMap(): Map<String, Any?> = linkedMapOf(
            "label" to label,
            "injectNote" to injectNote,
        )
    }

    data class QuickProbeQuestion(
        val id: String,
        val prompt: String,
        val options: List<QuickProbeOption>,
    ) {
        fun toMap(): Map<String, Any?> = linkedMapOf(
            "id" to id,
            "prompt" to prompt,
            "options" to options.map { it.toMap() },
        )
    }

    data class ActionProposal(
        val id: String,
        val badge: String,
        val title: String,
        val detail: String,
        val actionCode: String,
    ) {
        fun toMap(): Map<String, Any?> = linkedMapOf(
            "id" to id,
            "badge" to badge,
            "title" to title,
            "detail" to detail,
            "actionCode" to actionCode,
        )
    }

    data class ContextTriageVerdict(
        val knownFacts: List<String>,
        val missingGaps: List<String>,
        val confidenceScore: Int,
        val headline: String,
        val sharpQuestions: List<QuickProbeQuestion>,
        val proposals: List<ActionProposal>,
        val shouldEscalateToGemini: Boolean,
        val escalationMode: String,
        val escalationReason: String,
        val geminiHandoffDossier: String,
    ) {
        fun toMap(): Map<String, Any?> = linkedMapOf(
            "knownFacts" to knownFacts,
            "missingGaps" to missingGaps,
            "confidenceScore" to confidenceScore,
            "headline" to headline,
            "sharpQuestions" to sharpQuestions.map { it.toMap() },
            "proposals" to proposals.map { it.toMap() },
            "shouldEscalateToGemini" to shouldEscalateToGemini,
            "escalationMode" to escalationMode,
            "escalationReason" to escalationReason,
            "geminiHandoffDossier" to geminiHandoffDossier,
        )
    }

    fun evaluate(input: ContextDossierInput): ContextTriageVerdict {
        val note = input.userContextNote.trim()
        val driftMin = input.todayGreyMin + input.todayEntMin

        val knownFacts = ArrayList<String>()
        knownFacts.add("实干 ${input.todayCoreMin}m · 硬验 ${input.verifiedSlotsToday}/${input.targetSlotsToday} 槽 · 余额 ${input.breakBankMin}m")
        if (input.openSliceTitles.isNotEmpty()) {
            knownFacts.add("首槽待办：「${input.openSliceTitles.first().take(20)}」（共 ${input.openSliceTitles.size} 块）")
        }
        if (input.doneSliceTitles.isNotEmpty()) {
            knownFacts.add("已完成 ${input.doneSliceTitles.size} 块：${input.doneSliceTitles.take(2).joinToString(" / ") { it.take(12) }}")
        }
        if (driftMin > 0 || input.todayAiMin > 0 || input.todayLiveMin > 0) {
            knownFacts.add("灰/娱乐 ${driftMin}m · AI文字 ${input.todayAiMin}m · Live ${input.todayLiveMin}m")
        }
        if (input.unreadHighIntel.isNotEmpty()) {
            knownFacts.add("未处理高优情报 ${input.unreadHighIntel.size} 条：${input.unreadHighIntel.first().take(20)}")
        }
        if (input.urgentRealTasks.isNotEmpty()) {
            knownFacts.add("72h急办 ${input.urgentRealTasks.size} 件：${input.urgentRealTasks.first().take(20)}")
        }
        if (input.pcActivitySummary.isNotBlank()) {
            knownFacts.add("PC端：${input.pcActivitySummary.take(28)}")
        }
        if (note.isNotBlank()) {
            knownFacts.add("当前现场补充：${note.take(36)}")
        }

        val missingGaps = ArrayList<String>()
        if (input.openSliceTitles.isEmpty()) {
            missingGaps.add("今日队列为空，缺精确到页码/岗位的首步物理动作")
        }
        if (input.minutesSinceLastOutput >= 35 && note.isBlank()) {
            missingGaps.add("已连续 ${input.minutesSinceLastOutput}m 无新产出，缺真实卡点/场景")
        }
        if (input.unreadHighIntel.isNotEmpty()) {
            missingGaps.add("有 ${input.unreadHighIntel.size} 条高优微信/求职消息待决策（立即回或转切片）")
        }
        if (input.pcActivitySummary.isBlank()) {
            missingGaps.add("PC BrainOS 活动未同步，电脑侧实情盲区")
        }
        if (!input.apiConfigured || !input.apiHealthy) {
            missingGaps.add("本地 AI 中转/密钥离线，复杂推演宜交接 Gemini")
        }
        if (input.energyScore <= 2 && note.isBlank()) {
            missingGaps.add("精力偏低(${input.energyScore}/5)，缺此刻体感与物理环境")
        }
        if (input.vaultCardsCount == 0 && input.urgentRealTasks.isEmpty() && note.isBlank()) {
            missingGaps.add("未挂载 Obsidian 知识卡与死线，缺乏长期脉络锚点")
        }

        var confidence = 86 - (missingGaps.size * 14)
        if (note.length >= 6) confidence += 18
        if (input.openSliceTitles.isNotEmpty()) confidence += 6
        if (input.apiConfigured && input.apiHealthy) confidence += 6
        if (input.pcActivitySummary.isNotBlank()) confidence += 4
        if (driftMin >= 30 && input.verifiedSlotsToday == 0) confidence -= 10
        confidence = confidence.coerceIn(10, 98)

        val liveStallTrigger = !input.liveOnline && (
            input.minutesSinceLastOutput >= 45 ||
                input.unansweredStreak >= 2 ||
                (driftMin >= 30 && input.verifiedSlotsToday == 0)
            )
        val deepChatTrigger = !input.apiConfigured ||
            !input.apiHealthy ||
            confidence < 45 ||
            missingGaps.size >= 3

        val escalationMode: String
        val escalationReason: String
        val shouldEscalate: Boolean
        when {
            liveStallTrigger -> {
                shouldEscalate = true
                escalationMode = "gemini_live_6d"
                escalationReason = when {
                    input.minutesSinceLastOutput >= 45 -> "已空转 ${input.minutesSinceLastOutput}m 且 Live 离线，直接拉起 Gemini Live 六维读屏陪练破冰最稳。"
                    input.unansweredStreak >= 2 -> "连续 ${input.unansweredStreak} 次未响应本地弹窗，切换 Gemini Live 语音一问一答接管。"
                    else -> "灰区/娱乐已用 ${driftMin}m 且 0 槽核验，交给 Gemini Live 语音立刻截停回正。"
                }
            }
            deepChatTrigger -> {
                shouldEscalate = true
                escalationMode = "gemini_deep_chat"
                escalationReason = when {
                    !input.apiConfigured || !input.apiHealthy -> "本地 AI 通道暂未就绪，已打包完整态势，直接交由 Gemini 深度推演。"
                    missingGaps.size >= 3 -> "当前存在 ${missingGaps.size} 项关键信息盲区（置信度 $confidence%），建议直接交给 Gemini 协同拆解。"
                    else -> "局部信息置信度仅 $confidence%，交接 Gemini 可结合长上下文给出更准方案。"
                }
            }
            else -> {
                shouldEscalate = false
                escalationMode = "local_sufficient"
                escalationReason = "本地态势清晰（置信度 $confidence%），可直接执行首槽或让本地 AI 精炼一步。"
            }
        }

        val headline = when (escalationMode) {
            "gemini_live_6d" -> "主动监测到停滞/偏航，建议立刻交接 Gemini Live 破冰"
            "gemini_deep_chat" -> "发现 ${missingGaps.size} 项信息盲区，建议补 1 句现场或直交 Gemini"
            else -> "当前上下文较充分（${confidence}%），立刻推进首槽最快见数"
        }

        val sharpQuestions = ArrayList<QuickProbeQuestion>(2)
        if (input.minutesSinceLastOutput >= 30 || input.openSliceTitles.isEmpty() || note.isBlank()) {
            sharpQuestions.add(
                QuickProbeQuestion(
                    id = "q_blocker",
                    prompt = "你此刻最真实的卡点是什么？（点一下秒补上下文）",
                    options = listOf(
                        QuickProbeOption("卡在不会起步", "我此刻坐在设备前但脑子发散，起不了步，请压成 1 个 5 分钟零阻力物理首步。"),
                        QuickProbeOption("在电脑前摸鱼", "我刚才在电脑前滑屏/查无关内容，请结合真实用时截停并帮我拉回主线。"),
                        QuickProbeOption("等消息/有杂事", "我在处理外部微信/求职/生活杂事，请帮我判断哪条立刻处理、哪条延后。"),
                        QuickProbeOption("确实困/电量低", "我目前精力电量低、犯困，请给 1 个 10m 休息边界和醒来后的唯一动作。"),
                    ),
                ),
            )
        }
        if (input.unreadHighIntel.isNotEmpty() || input.urgentRealTasks.isNotEmpty()) {
            sharpQuestions.add(
                QuickProbeQuestion(
                    id = "q_priority",
                    prompt = "未来 2 小时你想把主筹码押在哪条线？",
                    options = listOf(
                        QuickProbeOption("先清求职/消息", "未来 2 小时优先清高优微信/BOSS 消息与简历投递，帮我切成 2 个 15m 块。"),
                        QuickProbeOption("硬啃考编/刷题", "未来 2 小时优先硬啃刷题与错题复盘，请帮我屏蔽杂念并定验收标准。"),
                        QuickProbeOption("交 Gemini 排盘", "这两条线我拿不准权重，请打包全部实据直接交给 Gemini 帮我裁决。"),
                    ),
                ),
            )
        } else if (sharpQuestions.size < 2 && input.energyScore <= 3) {
            sharpQuestions.add(
                QuickProbeQuestion(
                    id = "q_mode",
                    prompt = "这轮推进你希望系统用哪种配合方式？",
                    options = listOf(
                        QuickProbeOption("10m 短冲刺", "我现在只能承受 10m 短冲刺，给我一个做到立刻算赢的硬动作。"),
                        QuickProbeOption("先深推再动", "我需要先把这件复杂事理顺，请用一问一答方式和我过一遍。"),
                        QuickProbeOption("Live 读屏陪练", "我文字打不动了，帮我直接切到 Gemini Live 读屏六维陪练。"),
                    ),
                ),
            )
        }

        val proposals = ArrayList<ActionProposal>(3)
        if (input.openSliceTitles.isNotEmpty()) {
            proposals.add(
                ActionProposal(
                    id = "p_first_slice",
                    badge = "立即可做",
                    title = "直接启动首槽：${input.openSliceTitles.first().take(18)}",
                    detail = "不再空想计划，先锁 10–15m 跑出客观数字。",
                    actionCode = "start_first_slice",
                ),
            )
        } else {
            proposals.add(
                ActionProposal(
                    id = "p_replan",
                    badge = "补齐队列",
                    title = "立刻生成前 3 个 10m 物理切片",
                    detail = "把模糊念头压缩成今天能立刻打勾的 3 小块。",
                    actionCode = "ai_sharpen",
                ),
            )
        }
        if (input.unreadHighIntel.isNotEmpty()) {
            proposals.add(
                ActionProposal(
                    id = "p_intel",
                    badge = "情报清淤",
                    title = "先处理 ${input.unreadHighIntel.size} 条高优消息",
                    detail = input.unreadHighIntel.first().take(30),
                    actionCode = "open_intel",
                ),
            )
        }
        if (escalationMode == "gemini_live_6d") {
            proposals.add(
                ActionProposal(
                    id = "p_gemini_live",
                    badge = "推荐接管",
                    title = "打包实据交 Gemini Live（六维读屏陪练）",
                    detail = "先发态势与规则，再开 Live 语音/屏幕共享一问一答拉回主线。",
                    actionCode = "handoff_gemini_live",
                ),
            )
        } else {
            proposals.add(
                ActionProposal(
                    id = "p_gemini_chat",
                    badge = if (shouldEscalate) "推荐交接" else "进阶协同",
                    title = "打包完整态势交 Gemini 深度裁决",
                    detail = "带齐今日存根、盲区清单与 PC 端数据，让 Gemini 接手推演。",
                    actionCode = "handoff_gemini_chat",
                ),
            )
        }

        val dossier = buildString {
            append("【语锚·主动态势分诊交接档案】(").append(input.hourOfDay).append(":00)\n")
            append("■ 客观实据（本地实测，勿编造）：\n")
            knownFacts.forEach { append("- ").append(it).append('\n') }
            if (missingGaps.isNotEmpty()) {
                append("■ 当前信息盲区（请先追问核实，勿硬编方案）：\n")
                missingGaps.forEach { append("- ").append(it).append('\n') }
            }
            if (input.urgentRealTasks.isNotEmpty()) {
                append("■ 72h 急办：").append(input.urgentRealTasks.take(3).joinToString(" | ")).append('\n')
            }
            if (input.unreadHighIntel.isNotEmpty()) {
                append("■ 高优情报：").append(input.unreadHighIntel.take(3).joinToString(" | ")).append('\n')
            }
            if (input.topVaultTitle.isNotBlank()) {
                append("■ 知识库旧账锚点：").append(input.topVaultTitle.take(40)).append('\n')
            }
            if (note.isNotBlank()) {
                append("■ 用户现场补充：").append(note).append('\n')
            }
            append("■ 交接指令：")
            if (escalationMode == "gemini_live_6d") {
                append("先用 1 句话接住上面事实与盲区，问清我接下来 15 分钟的唯一主线；我开 Live 后按极简乒乓节奏（每次2–3句）带我破冰并截停跑偏。")
            } else {
                append("请直接指出 1 个决定成败的卡脖子变量，给出 2 个可立刻执行的 10–15m 物理首步；如有缺失参数先向我追问最多 2 个问题。")
            }
        }.trim()

        return ContextTriageVerdict(
            knownFacts = knownFacts,
            missingGaps = missingGaps,
            confidenceScore = confidence,
            headline = headline,
            sharpQuestions = sharpQuestions.take(2),
            proposals = proposals.take(3),
            shouldEscalateToGemini = shouldEscalate,
            escalationMode = escalationMode,
            escalationReason = escalationReason,
            geminiHandoffDossier = dossier,
        )
    }
}
