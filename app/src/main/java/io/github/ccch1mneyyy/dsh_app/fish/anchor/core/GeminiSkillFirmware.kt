package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

enum class GeminiSkillKind(
    val code: String,
    val title: String,
    val badge: String,
    val summary: String,
) {
    PLAN_COBUILD(
        "plan_cobuild",
        "强制共建今日 3 块 10m 计划",
        "计划护航",
        "逼我 90 秒内定好第 1/2/3 块最小物理动作并吐出【语锚调度】码",
    ),
    STRICT_VERIFIER(
        "strict_verifier",
        "严苛冷面验收裁判（防复制敷衍）",
        "严苛验收",
        "收到拍照/文字汇报后追问 1 个细节反例，没答对绝不给解锁放风",
    ),
    ANTI_STALL_COACH(
        "anti_stall_coach",
        "脑雾发呆破冰拆弹教练",
        "破冰起手",
        "我不讲宏大计划，只逼问手边哪张纸/哪道题能在 120 秒内写下第一行",
    ),
    SOCIAL_RISK_RADAR(
        "social_risk_radar",
        "72h 社会事务/家事一手信息侦察",
        "现实排雷",
        "围绕办事死线直接给「打给谁 + 问哪 3 个硬参数」，绝不准拖到爆雷",
    ),
    ;

    companion object {
        fun fromCode(raw: String?): GeminiSkillKind =
            entries.firstOrNull { it.code == raw?.trim() } ?: PLAN_COBUILD
    }
}

/**
 * V19.0 Gemini Skill Firmware Packs:
 * Embeds structured prompt-firmware packets directly into external Gemini / Live sessions so Gemini
 * actively enforces strict verification, 3-slice co-building, anti-fluff pushback, and 72h reality checks.
 */
object GeminiSkillFirmware {
    fun buildSkillPrompt(
        kind: GeminiSkillKind,
        focusAnchor12: String,
        studyMinToday: Int,
        openSlicesCount: Int,
        urgentRealTaskTitle: String,
    ): String {
        val anchor = focusAnchor12.trim().ifBlank { "暂未定焦点" }
        val urgent = urgentRealTaskTitle.trim().ifBlank { "暂无挂起急事" }
        return when (kind) {
            GeminiSkillKind.PLAN_COBUILD -> buildString {
                appendLine("【语锚 SKILL 固件：plan_cobuild · 今日强制共建计划】")
                appendLine("我的客观状态：低工作记忆、低电量、拖延倾向；今日已学=${studyMinToday}m，待跑积木=${openSlicesCount}块，当前焦点=「$anchor」。")
                appendLine("你的唯一职责（严禁讲大道理与温情安慰）：")
                appendLine("1. 立刻向我确认「现在手边桌面上有什么材料/题」，只让我用口语回答1句话；")
                appendLine("2. 把未来90分钟拆成严格 3 个最小物理动作（每块 10-15m，必须带页码/题号/动作）；")
                appendLine("3. 最后必须严格附带一行我可收割的指令：")
                appendLine("【语锚调度】模式=专注 | 放行=无(或 唯一白名单名:15m) | 焦点=<=12字动作 | 拉回=15 | 验收=一句话验真点")
            }
            GeminiSkillKind.STRICT_VERIFIER -> buildString {
                appendLine("【语锚 SKILL 固件：strict_verifier · 严苛冷面验收裁判】")
                appendLine("规则红线：我提交解题文字、屏幕或草稿纸照片时，极易复制你的题解凑数过关。")
                appendLine("你的硬验收流程：")
                appendLine("1. 先核对我有没有「真动手写的痕迹/步骤/选项排除理由」，只丢结论或复制原题直接打回重做；")
                appendLine("2. 哪怕看似做完了，必须现场追问 1 个反事实或换数字追问（15秒能答上的关键推导），我答出来才算验收通过；")
                appendLine("3. 严禁随意给我批娱乐/刷手机放风。")
            }
            GeminiSkillKind.ANTI_STALL_COACH -> buildString {
                appendLine("【语锚 SKILL 固件：anti_stall_coach · 发呆卡死10秒起手拆弹】")
                appendLine("当前正卡在「$anchor」前发呆不动（已学=${studyMinToday}m）。")
                appendLine("请不要列出多选清单，也不要鼓励打气：直接发 1 条只占两行的短指令——告诉我现在手指立刻去点哪里/翻开哪一页，并让我 60 秒内报给你「看见了什么」。")
            }
            GeminiSkillKind.SOCIAL_RISK_RADAR -> buildString {
                appendLine("【语锚 SKILL 固件：social_risk_radar · 现实社会事务一手排雷】")
                appendLine("我高度逃避需要打电话、问政策、找多方核实的高后果现实事务（当前雷达重点：$urgent）。")
                appendLine("你的职责：绝不接受我「大概了解/回头问问」的模糊托词！请直接给我：① 今天几点前必须联系谁（一手知情人/官方渠道）；② 开口要问清的 3 个硬指标清单；③ 做完第1通电话后向你交什么截图/记录。")
            }
        }.trim()
    }

    /**
     * V19.1 双向挑战码严审固件：绑定未污染一次性 K-XXXX 挑战码，要求 Gemini 必须先验图/推导细节，
     * 并在末尾按协议输出 `[YUMAO_PASS|CODE=K-XXXX|SCORE=88|NEXT=...]` 或 `[YUMAO_FAIL|REASON=...|ASK=...]`。
     */
    fun buildStrictVerifierWithChallengePrompt(
        challengeCode: String,
        focusAnchor12: String,
        proofSpec: String,
        userDraftNote: String,
    ): String {
        val code = challengeCode.trim().ifBlank { "K-0000" }
        val anchor = focusAnchor12.trim().ifBlank { "当前 10m 推进" }
        val spec = proofSpec.trim().ifBlank { "见草稿/做题实体痕迹或明确步骤" }
        val note = userDraftNote.trim().ifBlank { "（见随附现场拍照/截图）" }
        return buildString {
            appendLine("【语锚 V19.1 双向挑战码严审 · CODE=$code】")
            appendLine("当前切片=「$anchor」｜原定验收标准=「$spec」")
            appendLine("用户提交口述=$note")
            appendLine("严格裁判规则（严禁做老好人）：")
            appendLine("1. 先从我附带的草稿图/题面/口述里，点出至少 1 处具体计算步骤、题号或关键推导痕迹；若是空白/乱拍/套话复读/纯抄结论，直接判不通过！")
            appendLine("2. 若确实真干且达到标准，必须在回复最后一行原样输出机器回执（不要改括号内字段名）：")
            appendLine("[YUMAO_PASS|CODE=$code|SCORE=88|NEXT=<=12字下10m唯一动作]")
            appendLine("3. 若敷衍作弊，最后一行输出：")
            appendLine("[YUMAO_FAIL|REASON=<=20字具体打回点|ASK=1个15秒反例追问]")
        }.trim()
    }
}
