package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

enum class GeminiTriggerScenario(
    val code: String,
    val label: String,
    val desc: String,
    val suggestedTool: String,
) {
    MORNING_OPEN(
        code = "morning_open",
        label = "晨间/换挡点火",
        desc = "注入双端实测+逾期账本，让 Gemini 调 brain_dispatch_phone 直接下发今日前 2 块切片",
        suggestedTool = "brain_read_context + brain_dispatch_phone",
    ),
    REMOTE_VERIFY_PHOTO(
        code = "remote_verify_photo",
        label = "拍图免回执硬验收",
        desc = "挂最近20m书桌图+挑战码，让 Gemini 审完直调 brain_verdict_and_pass 秒过 +4m",
        suggestedTool = "brain_verdict_and_pass",
    ),
    THINKING_WARGAME(
        code = "thinking_wargame",
        label = "深度谋划与沙盘推演",
        desc = "先查旧账与历史底数，找唯一卡脖子变量并调 brain_write_obsidian 存待审区",
        suggestedTool = "brain_read_context + brain_write_obsidian",
    ),
    MISTAKE_DRILL(
        code = "mistake_drill",
        label = "错题/薄弱点炼题灌库",
        desc = "结合当前薄弱点生成 3 道变式题 + 15m 切片，调 brain_push_drills 秒推手机题库",
        suggestedTool = "brain_push_drills",
    ),
    FOUR_DEPT_INBOX(
        code = "four_dept_inbox",
        label = "四部门清淤入 Obsidian",
        desc = "把碎碎念与 72h 现实待办压成首步并调 brain_write_obsidian 写回四部门流水与待审区",
        suggestedTool = "brain_write_obsidian + brain_dispatch_phone",
    ),
    EVENING_VERDICT(
        code = "evening_verdict",
        label = "晚间对账与放风裁决",
        desc = "汇总全天双端实测与槽数，达标直调 brain_verdict_and_pass 批晚间 45m 双端无罪放风",
        suggestedTool = "brain_read_context + brain_verdict_and_pass",
    ),
    CHIEF_OF_STAFF_REPLAN(
        code = "chief_of_staff_replan",
        label = "参谋长管帐与灵活重排",
        desc = "只让 Gemini 梳理/拆解/出 A/B 拍板方案与 proofSpec 并回写切片，严禁代思考代做题",
        suggestedTool = "brain_read_context + brain_dispatch_phone",
    ),
    WEEKLY_FLYWHEEL_EVOLUTION(
        code = "weekly_flywheel_evolution",
        label = "周度资产飞轮复盘迭代",
        desc = "汇报思维阶梯/独立通过率/规避热区与 FSRS 攻克数，让参谋长调整下周难度与删减轨道",
        suggestedTool = "brain_read_context + brain_write_obsidian",
    ),
    REAL_WORLD_INTEL_SCOUT(
        code = "real_world_intel_scout",
        label = "现实排雷一手情报侦察",
        desc = "外包给 Gemini 列出必查 3 硬参数 + 官方渠道 + 3 句可照念话术并写回 72h 首步",
        suggestedTool = "brain_write_obsidian + brain_dispatch_phone",
    ),
    ERRAND_GROCERY_CHECKLIST(
        code = "errand_grocery_checklist",
        label = "60 秒买菜/出门视觉清单",
        desc = "按街区动线输出极简 3-6 样必买清单与预算，防止空手下楼来回逛 7 趟",
        suggestedTool = "brain_dispatch_phone",
    ),
    ;

    companion object {
        fun fromCode(raw: String?): GeminiTriggerScenario {
            val clean = raw?.trim()?.lowercase().orEmpty()
            return values().firstOrNull { it.code == clean } ?: MORNING_OPEN
        }
    }
}

data class GeminiTriggerContext(
    val logicalDay: String,
    val phaseLabel: String,
    val energyLabel: String,
    val studyMin: Int,
    val aiMin: Int,
    val liveMin: Int,
    val greyMin: Int,
    val entMin: Int,
    val verifiedSlots: Int,
    val targetSlots: Int,
    val breakBankMin: Int,
    val anchor12: String,
    val openSlicesSummary: String = "",
    val urgent72hSummary: String = "",
    val fragmentSummary: String = "",
    val pcUsageSummary: String = "",
    val pcVaultBrief: String = "",
    val challengeCode: String = "",
    val userDraftNote: String = "",
    val proofSpec: String = "",
    val lastBreakpointLine: String = "",
    val avoidanceOrLagSummary: String = "",
    val flywheelSummary: String = "",
)

/**
 * Pure JVM V22.0 Gemini `@BrainOS` Super Trigger Packet Engine:
 * Converts Gemini from a passive black-box into an active universal trigger by
 * injecting dense dual-end telemetry + Vault state + explicit BrainOS MCP directives.
 */
object GeminiTriggerPacketEngine {
    fun buildPacket(scenario: GeminiTriggerScenario, ctx: GeminiTriggerContext): String {
        val sb = StringBuilder()
        sb.append("@BrainOS 【语锚V22·").append(scenario.label).append("】")
            .append(ctx.logicalDay).append(" ").append(ctx.phaseLabel)
            .append("·").append(ctx.energyLabel).append('\n')
        sb.append("客观用时: 专注").append(ctx.studyMin).append("m | 共脑").append(ctx.aiMin)
            .append("m(Live").append(ctx.liveMin).append("m) | 灰区").append(ctx.greyMin)
            .append("m | 红区").append(ctx.entMin).append("m | 验收")
            .append(ctx.verifiedSlots).append('/').append(ctx.targetSlots).append("槽 | 银行")
            .append(ctx.breakBankMin).append("m\n")
        if (ctx.pcUsageSummary.isNotBlank()) {
            sb.append("PC实测: ").append(ctx.pcUsageSummary.take(120)).append('\n')
        }
        sb.append("12字焦点: ").append(ctx.anchor12.ifBlank { "待定" }).append('\n')
        if (ctx.openSlicesSummary.isNotBlank()) {
            sb.append("待跑切片: ").append(ctx.openSlicesSummary.take(140)).append('\n')
        }
        if (ctx.urgent72hSummary.isNotBlank()) {
            sb.append("72h急办: ").append(ctx.urgent72hSummary.take(140)).append('\n')
        }
        if (ctx.fragmentSummary.isNotBlank()) {
            sb.append("未清杂念: ").append(ctx.fragmentSummary.take(140)).append('\n')
        }
        if (ctx.pcVaultBrief.isNotBlank()) {
            sb.append("Obsidian摘要: ").append(ctx.pcVaultBrief.take(160)).append('\n')
        }
        if (ctx.userDraftNote.isNotBlank()) {
            sb.append("现场草稿/提交说明: ").append(ctx.userDraftNote.take(160)).append('\n')
        }
        if (ctx.lastBreakpointLine.isNotBlank()) {
            sb.append("上次原停点: ").append(ctx.lastBreakpointLine.take(100)).append('\n')
        }
        if (ctx.avoidanceOrLagSummary.isNotBlank()) {
            sb.append("规避/落后警报: ").append(ctx.avoidanceOrLagSummary.take(140)).append('\n')
        }
        if (ctx.flywheelSummary.isNotBlank()) {
            sb.append("资产飞轮盘面: ").append(ctx.flywheelSummary.take(140)).append('\n')
        }

        sb.append("执行指令(").append(scenario.suggestedTool).append("): ")
        when (scenario) {
            GeminiTriggerScenario.MORNING_OPEN -> {
                sb.append("先调 brain_read_context 核对逾期决策与昨日停点，然后锁死今日前2个最硬的15m微块，直接调用 brain_dispatch_phone 下发切片与12字焦点；不要长篇鸡汤。")
            }
            GeminiTriggerScenario.REMOTE_VERIFY_PHOTO -> {
                val code = ctx.challengeCode.ifBlank { "K-0000" }
                val spec = ctx.proofSpec.ifBlank { "清晰草稿/做题记录与明确卡点" }
                sb.append("对照验收标准「").append(spec.take(80))
                    .append("」严审我刚提交的现场图与说明；真实达标则直接调用 brain_verdict_and_pass(passed=true, award_verify_slot=true, challenge_code='$code', next_anchor_12='...')，由手机核对挑战码与实际奖励；糊弄则 passed=false 打回。\n")
                sb.append("（若PC离线兜底，回复末行输出 [YUMAO_PASS|CODE=").append(code)
                    .append("|SCORE=88|NEXT=下12字动作]）")
            }
            GeminiTriggerScenario.THINKING_WARGAME -> {
                sb.append("先调 brain_read_context(focus_topic='当前卡点') 与 strategy_wargame 查历史底数和同类基准率，只抓1个卡脖子变量，给出上中下三路径；定论调 brain_write_obsidian(department='谋划思考', ...) 存待审区。")
            }
            GeminiTriggerScenario.MISTAKE_DRILL -> {
                sb.append("针对我当前薄弱点出 3 道高质量变式选择题（4选1附解析），直接调用 brain_push_drills(bank_name='Gemini变式特训', ..., bonus_slice_title='变式特训15m') 秒推手机题库。")
            }
            GeminiTriggerScenario.FOUR_DEPT_INBOX -> {
                sb.append("把上述杂念与72h任务拆成可动物理首步（≤2分钟能开干），按归属部门调用 brain_write_obsidian(department='统筹规划'|'信息收集'|'行为管理', ...) 归档，并调 brain_dispatch_phone 把第1步推回手机。")
            }
            GeminiTriggerScenario.EVENING_VERDICT -> {
                sb.append("先调 brain_read_context 拉齐双端整天用时与完成槽数，严格裁决是否达标：若达标且允许休息，直接调 brain_verdict_and_pass(passed=true, award_verify_slot=false, break_minutes=45, break_target='ALL_EVENING') 批双端整块无罪放风；未达标则下发夜间最小止损收口切片。")
            }
            GeminiTriggerScenario.CHIEF_OF_STAFF_REPLAN -> {
                sb.append("【参谋长宪法：只准管帐梳理与重排，严禁替我做题或代思考！】先调 brain_read_context 核实逾期/落后轨道与规避记录；给出精准 2 选 1 方案（A=保主线砍枝缩量 / B=换轨重拆5m破冰），为每块切片写死可核验 proofSpec，待我选 A/B 后立刻调 brain_dispatch_phone 下发并回写。")
            }
            GeminiTriggerScenario.WEEKLY_FLYWHEEL_EVOLUTION -> {
                sb.append("基于上方资产飞轮实测（思维阶梯、独立通过率、IF-THEN 规则库、FSRS 攻克数与规避热区），用实证基准率诊断本周唯一卡脖子变量；严禁写空洞鸡汤，直接给出下周 3 块删减/调阻建议并调 brain_write_obsidian 写入 02_Staging_Review。")
            }
            GeminiTriggerScenario.REAL_WORLD_INTEL_SCOUT -> {
                sb.append("针对上述 72h 现实黑盒事项（如社保/就医/求职/报名），立刻输出：① 必须核死的 3 个硬参数与截止日；② 一手官方电话/网站入口；③ 可直接照念的 3 句提问话术，并调 brain_dispatch_phone 推回手机 2 分钟起手切片。")
            }
            GeminiTriggerScenario.ERRAND_GROCERY_CHECKLIST -> {
                sb.append("帮我把出门/买菜需求压缩成 1 张「3-6 样食材+动线顺序+预估金额」60 秒视觉清单，不要散文，直接按顺序列出并调 brain_dispatch_phone 下发。")
            }
        }
        return sb.toString().trim().take(2400)
    }
}
