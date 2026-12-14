package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pure-JVM 4-step interactive Plan Builder Engine:
 * Forces concrete countable/photographable deliverables, pre-empts a specific failure trap with IF-THEN,
 * shrinks launch friction into a <=10s physical first step, and emits executable slices + Gemini Trigger Brief.
 */
data class PlanDraftInput(
    val deliverable: String = "",
    val trapCode: String = "morning_scroll",
    val customTrap: String = "",
    val first10sAction: String = "",
    val sliceMinutes: Int = 15,
    val verifyMode: String = "photo_desk", // "photo_desk" | "quiz_6" | "live_verbal"
)

data class PlanValidationResult(
    val ok: Boolean,
    val reason: String,
)

data class CompiledInteractivePlan(
    val deliverable: String,
    val anchor12: String,
    val ifThenRule: String,
    val breakpointLocation: String,
    val first10sAction: String,
    val sliceMinutes: Int,
    val verifyModeLabel: String,
    val slices: List<PlanSliceRow>,
    val geminiTriggerBrief: String,
)

object PlanBuilderEngine {
    private val VAGUE_EXACT = setOf(
        "学习",
        "看书",
        "刷题",
        "加油",
        "努力",
        "复习",
        "写代码",
        "找工作",
        "投简历",
        "完成任务",
        "准备考试",
        "备考",
        "搞定",
        "专注",
    )

    fun validateDeliverable(raw: String): PlanValidationResult {
        val clean = raw.trim().replace(Regex("\\s+"), " ")
        if (clean.length < 6) {
            return PlanValidationResult(false, "太虚了（不足 6 字）：写明可数个数或可拍照物件，例如「资料分析 P14 做 5 题」「改完简历项目第 1 段」。")
        }
        val bare = clean.replace(Regex("[，。！？、,.!?\\s]"), "")
        if (bare in VAGUE_EXACT) {
            return PlanValidationResult(false, "只写「$clean」没法验收！请补上具体页码、题数或要产出的物理成品。")
        }
        val hasConcreteCue = Regex("([0-9]|第|页|题|道|篇|段|份|个|行|页码|简历|岗位|错题|笔记|草稿|代码|接口|P\\d)").containsMatchIn(clean)
        if (!hasConcreteCue && clean.length < 10) {
            return PlanValidationResult(false, "请补 1 个数量、页码或具体物件名称（如 P14、5 题、1 份），方便后续一键核销。")
        }
        return PlanValidationResult(true, "靶心清晰，可拍照/可核销")
    }

    fun resolveIfThenRule(trapCode: String, customTrap: String, first10sAction: String): String {
        val action = first10sAction.trim().ifBlank { "先翻开手头第 1 页做 1 题" }
        return when (trapCode.trim()) {
            "morning_scroll" -> "IF 拿起手机想顺手点开资讯/杂项 -> THEN 立刻放下并直接做「$action」"
            "gemini_text_drift" -> "IF 跟 Gemini 文字连聊超过 4 分钟还没写草稿 -> THEN 切进 Gemini Live 开口直问或停 AI 实干 10 分钟"
            "hard_question_escape" -> "IF 卡在同一道难题超过 90 秒开始走神 -> THEN 只写下卡点名词后先做下一道基础题/变式"
            "late_night_revenge" -> "IF 22:30 后还想补大块计划或继续刷屏 -> THEN 只锁定明早 10 秒第 1 步，立刻停手休息"
            else -> {
                val cue = customTrap.trim().ifBlank { "遇到走神或阻力想逃避" }
                "IF $cue -> THEN 立刻执行最小止损动作「$action」"
            }
        }
    }

    fun resolveVerifyModeLabel(verifyMode: String): String = when (verifyMode.trim()) {
        "quiz_6" -> "连刷 6 题快通核销"
        "live_verbal" -> "Gemini Live 口述反考"
        else -> "桌面直拍成品验真"
    }

    fun compilePlan(
        input: PlanDraftInput,
        todayKey: String,
        nowMs: Long = System.currentTimeMillis(),
    ): CompiledInteractivePlan {
        val deliverable = input.deliverable.trim().ifBlank { "资料分析 P14 做完 5 题并核对草稿" }.take(60)
        val anchor12 = deliverable.take(18)
        val first10s = input.first10sAction.trim().ifBlank { "坐在桌前翻开第 1 页并写出第 1 行公式" }.take(60)
        val mins = input.sliceMinutes.coerceIn(10, 30)
        val verifyLabel = resolveVerifyModeLabel(input.verifyMode)
        val ifThen = resolveIfThenRule(input.trapCode, input.customTrap, first10s)

        val baseId = "pb_${nowMs.toString(36)}"
        val slices = listOf(
            PlanSliceRow(
                id = "${baseId}_1",
                day = todayKey,
                title = "起手：${first10s.take(26)}",
                durationMin = 10,
                workProfileCode = WorkProfile.GENERAL_STUDY.code,
                status = "open",
                orderIndex = 0,
                createdAt = nowMs,
            ),
            PlanSliceRow(
                id = "${baseId}_2",
                day = todayKey,
                title = "主攻：${deliverable.take(28)} [$verifyLabel]",
                durationMin = mins,
                workProfileCode = WorkProfile.GENERAL_STUDY.code,
                status = "open",
                orderIndex = 1,
                createdAt = nowMs + 1L,
            ),
            PlanSliceRow(
                id = "${baseId}_3",
                day = todayKey,
                title = "复核：${anchor12.take(16)} 错点沉淀 1 条规则",
                durationMin = 10,
                workProfileCode = WorkProfile.GENERAL_STUDY.code,
                status = "open",
                orderIndex = 2,
                createdAt = nowMs + 2L,
            ),
        )

        val triggerBrief = buildString {
            append("【语锚单步触发指令｜勿泛聊长篇】\n")
            append("• 今日唯一要交付的真东西：$deliverable\n")
            append("• 10秒内手碰得到的第一步：$first10s\n")
            append("• 提前绑死的防翻车红线：$ifThen\n")
            append("• 验收口径：$verifyLabel（单块 ${mins}m）\n")
            append("请只做 1 件事：先向我确认我手里是否已经打开了对应页面/材料，只抛 1 个必须我口头或手写回答的触发问题；若准备切换实干，提示我点开 Gemini Live 陪练。")
        }

        return CompiledInteractivePlan(
            deliverable = deliverable,
            anchor12 = anchor12,
            ifThenRule = ifThen,
            breakpointLocation = deliverable,
            first10sAction = first10s,
            sliceMinutes = mins,
            verifyModeLabel = verifyLabel,
            slices = slices,
            geminiTriggerBrief = triggerBrief,
        )
    }

    fun decodeDraftInput(rawJson: String?): PlanDraftInput {
        val m = runCatching { AnchorJson.parse(rawJson.orEmpty()) as? Map<*, *> }.getOrNull()
            ?: return PlanDraftInput()
        return PlanDraftInput(
            deliverable = m["deliverable"]?.toString().orEmpty(),
            trapCode = m["trapCode"]?.toString().orEmpty().ifBlank { "morning_scroll" },
            customTrap = m["customTrap"]?.toString().orEmpty(),
            first10sAction = m["first10sAction"]?.toString().orEmpty(),
            sliceMinutes = (m["sliceMinutes"] as? Number)?.toInt() ?: 15,
            verifyMode = m["verifyMode"]?.toString().orEmpty().ifBlank { "photo_desk" },
        )
    }
}
