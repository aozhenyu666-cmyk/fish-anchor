package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import kotlin.math.abs

data class CognitiveWarmupCase(
    val id: String,
    val domainBadge: String,
    val scenario: String,
    val question: String,
    val choices: List<String>,
    val correctIndex: Int,
    val firstPrinciplesBreakdown: String,
    val causalPrompt: String,
)

data class WarmupVerdict(
    val accepted: Boolean,
    val isChoiceCorrect: Boolean,
    val bonusBankMin: Int,
    val feedbackHeadline: String,
    val breakdownText: String,
    val geminiFollowUpBrief: String,
)

data class HeadsetMistakeSnippet(
    val topic: String,
    val stem: String,
    val answer: String,
    val analysis: String,
)

/**
 * Pure JVM-testable V22.2 Prefrontal Reasoning Warmup & Headset Audio Briefing Engine:
 * - Trains first-principles operational thinking ("why / bottleneck / trade-off" before jumping to tactics)
 *   using micro decision scenarios across strategy games, CSAT/civil-service problem solving, & real life.
 * - Rejects vague cliché explanations and prepares a targeted ping-pong prompt for Gemini.
 * - Synthesizes segmented headset audio briefing scripts with deliberate thinking pauses for night/tea walks.
 */
object CognitiveWarmupEngine {
    private val VAGUE_REASON_RE = Regex("^(不知道|随便|感觉|看着选|猜的|大概|没错|选这个|就是这样|对的)[。！!.]*$")
    private val CAUSAL_OR_ANCHOR_RE = Regex("(?:因为|所以|如果|否则|先|再|核心|前提|节奏|视野|成本|时间|信息|瓶颈|比值|增长|边界|退路|风险|交换|条件|错|对|[0-9])")

    val CASES: List<CognitiveWarmupCase> = listOf(
        CognitiveWarmupCase(
            id = "cw_moba_macro_01",
            domainBadge = "战局推演 · 刷新与抓人时机",
            scenario = "打野位 3 分钟河蟹刚刷且你方中下双线压过半场，敌方打野大概率也在上河道，此时你身上刚刷完半区蓝、有惩戒。",
            question = "这一拍最底层的一阶决策顺序是什么？",
            choices = listOf(
                "不管兵线和敌野动向，硬着头皮直接钻草蹲人头",
                "先借线权占位河道抢核心资源，确认敌野位置后再反蹲压线的边路",
                "退回野区把所有小野刷完再看，哪怕河蟹与线权全丢",
            ),
            correctIndex = 1,
            firstPrinciplesBreakdown = "底层逻辑是【信息优先于开团，确定性资源优先于赌博抓人】：我方中下压线 = 队友先动支援更快（兵线时间差）；先控河蟹与河道视野，把敌方打野逼到明牌位置，反蹲压线路必赚不亏。",
            causalPrompt = "用 1 句话写出为什么「线权 + 视野」必须排在抓人前面：",
        ),
        CognitiveWarmupCase(
            id = "cw_moba_tower_02",
            domainBadge = "战局推演 · 阵型与开火条件",
            scenario = "逆风局我方高地前，对手带大龙线压塔但辅助探草失误瞬间被秒，此时你方核心输出闪现大招全在，对手前排刚交完位移。",
            question = "此刻到底能不能开火反打？决定胜负的唯一卡脖子变量是什么？",
            choices = listOf(
                "必须看对手关键控制和位移是否处于真空期、以及能秒掉的威胁输出是否在射程内",
                "少了一个人肯定不能打，直接撤回泉水放掉水晶",
                "技能全在就立刻无脑冲上去一换一",
            ),
            correctIndex = 0,
            firstPrinciplesBreakdown = "人数只是表象，本质是【局部技能差与射程站位】：高地塔是第 5 个输出点且对方前排突进已交（与后排脱节），如果能 1 秒融化脱节核心就打局部 4v1；若对手关键群控捏在手里且阵型紧实，就清线拖复活。",
            causalPrompt = "写明判断「局部能打 vs 必须止损」的核心变量：",
        ),
        CognitiveWarmupCase(
            id = "cw_fps_east_03",
            domainBadge = "空间博弈 · 东楼拉枪与撤离",
            scenario = "摸金局东楼走廊听见楼上两队刚交完火并响起打药声，你独自一人在楼梯拐角，手里已有高价值核心物资，撤离点倒计时剩 3 分钟。",
            question = "此时在东楼的第一性推演思路是什么？",
            choices = listOf(
                "听见枪声必有人残血，直接静步冲上楼赌一波全收",
                "先算清时间约束与盈亏比：已拿高价值目标时收益封顶、暴露风险无限，优先封烟/架死退路转撤离",
                "在拐角原地卡死等 2 分钟看谁先露头",
            ),
            correctIndex = 1,
            firstPrinciplesBreakdown = "核心框架是【非对称盈亏比 + 信息盲区代价】：你听到打药却不知第三方黄雀和余弹数；手里已有主收益时，每多接一架都是拿高确定性收益赌极低赔率。",
            causalPrompt = "一句话写清你现在做任何事时，怎么区分「收益封顶该收口」还是「必须再搏」：",
        ),
        CognitiveWarmupCase(
            id = "cw_exam_data_04",
            domainBadge = "资料分析 · 基期与乘积陷阱",
            scenario = "题目同时给出 2025 年某省产量与同比增长率，但问题问的是「2024 年占全国的比重」还是「2023 年两期平均增长率」，选项前两位数字接近。",
            question = "动笔前哪 1 个检查能直接避开 70% 的错题坑？",
            choices = listOf(
                "直接套用 A/(1+r) 算出结果最快的那个选项",
                "先圈死时间基期（今年/去年/前年）、主体名称（全省/全国）与单位，再判断误差允许范围决定直除几位数",
                "先做完后面文字题再回头蒙这道",
            ),
            correctIndex = 1,
            firstPrinciplesBreakdown = "资料分析失分不是算术慢，而是【题目对象错位】：先花 3 秒圈「时间 + 主体 + 单位」，再看选项差距（>10% 两位估算，<2% 精算三位），能直接消灭 90% 的低级看反。",
            causalPrompt = "写下你今天做资料分析最容易跳过的 1 个圈画动作：",
        ),
        CognitiveWarmupCase(
            id = "cw_morning_coldstart_05",
            domainBadge = "认知热身 · 早间浑噩破冰",
            scenario = "刚起床脑子像蒙了一层雾，打开手机看见十几个待办和几百条攻略，看什么都觉得很大、不动手光刷攻略又越看越焦虑。",
            question = "为什么读 10 篇方法论还是动不了，怎么打破第一拍死锁？",
            choices = listOf(
                "再多找 3 篇更完整的复盘攻略直到彻底想明白",
                "停掉泛读攻略，只锁定「1 个物理对象 + 10 分钟可验证结果」（如 P14 前 5 题拍草稿）先行运转，用反馈拉活大脑",
                "强行硬扛着坐在椅子上发呆等状态自己回来",
            ),
            correctIndex = 1,
            firstPrinciplesBreakdown = "大脑前额叶不是「想通了才启动」，而是【低阻力小反馈回流才点亮】：无边界信息消费会榨干工作记忆；物理切到单一 10 分钟微切片，做完拍图拿 1 次小胜利，思维才会真正接通。",
            causalPrompt = "写出接下来 10 分钟你桌面前唯一要翻开的物理页码/文件：",
        ),
        CognitiveWarmupCase(
            id = "cw_study_fake_mastery_06",
            domainBadge = "备考诊断 · 真懂 vs 假懂",
            scenario = "听网课老师讲一道数量/言语题时觉得「太有道理了，完全听懂」，合上解析 2 小时后遇到同结构变式题依然卡死。",
            question = "判断一道题究竟「真掌握」还是「伪掌握」的唯一试金石是什么？",
            choices = listOf(
                "看听课笔记记了多少页、视频有没有开 2 倍速刷完",
                "不看答案能不能独立说出「题干触发词 → 第一步排错依据 → 关键边界条件」并做对 1 道同类变式",
                "把正确选项背下来",
            ),
            correctIndex = 1,
            firstPrinciplesBreakdown = "听懂是「被动识别信号」，做对是【主动检索+条件映射】：没有写出触发条件（看见什么词就想什么公式/反例），知识在考场上根本调不出来。",
            causalPrompt = "拿昨天错的 1 题或当前难点击破：看到什么信号该用什么反例：",
        ),
        CognitiveWarmupCase(
            id = "cw_plan_budget_07",
            domainBadge = "资源调度 · 时间片分配",
            scenario = "今晚有效清醒时间只剩 90 分钟，既想做完一套 40 分钟行测套卷+复盘，又想投 5 家春招岗位，还要修改 1 页简历和看一节网课。",
            question = "资源有限时，专业调度者怎么排优先级而非全部开一半烂尾？",
            choices = listOf(
                "每件事各干 15 分钟全部沾一遍",
                "先识别死线硬约束与杠杆最大项：先完成不可逆外部死线（投递/改简历1段）+ 1 个完整闭环切片（做题+错因），其余明确砍到明天切片",
                "挑最容易但最无关痛痒的看网课耗完 90 分钟",
            ),
            correctIndex = 1,
            firstPrinciplesBreakdown = "并行切碎切换会产生高达 30% 的注意力切换损耗；必须用【时间盒封顶 + 强闭环】，宁可完美交付 2 件事，也绝不半吊子拖死 4 件事。",
            causalPrompt = "列出今晚/此刻砍掉哪 1 件低优先级诱惑，只保哪 1 件事闭环：",
        ),
        CognitiveWarmupCase(
            id = "cw_debug_loop_08",
            domainBadge = "工程推演 · 定位最小瓶颈",
            scenario = "系统连续出 3 个现象：输入文字卡顿、跳转被踢回、电脑没同步，你如果一边改界面皮肤、一边换模型、一边调网络，最后问题反而更多。",
            question = "复杂故障排查的第一性原则顺序是什么？",
            choices = listOf(
                "先看界面好不好看，重画一套交互",
                "用最小可观测探针隔离变量：先锁死阻塞主链路的 P0 阻断点（线程阻塞/权限/错误日志），逐层拿实测数据验证后再扩功能",
                "全部推翻重写",
            ),
            correctIndex = 1,
            firstPrinciplesBreakdown = "永远遵循【日志事实 > 猜测；单变量隔离 > 多头乱改】：先拿到具体一行报错和耗时探针，找到唯一卡脖子环节一刀切断，再验再推进。",
            causalPrompt = "用 1 句话总结你当前学习/求职里最卡脖子的那 1 个单点瓶颈：",
        ),
        CognitiveWarmupCase(
            id = "cw_real_risk_09",
            domainBadge = "现实排雷 · 关键前提核实",
            scenario = "办重要现实事务（如社保缴费年限/校招投递截止/报销单据）时，口头问熟人听说「下周再去也来得及」，但你自己没打过官方电话或查公告原文。",
            question = "现实博弈中最致命的信息漏斗错误是什么？",
            choices = listOf(
                "熟人都这么说应该不会出大事，先拖到下周",
                "把二手模糊猜测当成既定事实：任何涉及窗口关闭/不可逆损失的前提，必须 5 分钟内拿官方一手依据或电话录音核死边界日期",
                "反复焦虑纠结但不打电话确认",
            ),
            correctIndex = 1,
            firstPrinciplesBreakdown = "不可逆硬死线的代价远大于核实成本：用 1 通 2 分钟电话或查官网原文件把「以为」变成「实证死线」，就能防止 99% 的突发翻车。",
            causalPrompt = "未来 72 小时内有没有一件你靠「猜/以为」还没核实的现实前提？",
        ),
    )

    fun pickDailyWarmup(dayKey: String, offset: Int = 0): CognitiveWarmupCase {
        val hash = abs(dayKey.hashCode())
        val idx = (hash + offset.coerceAtLeast(0)) % CASES.size
        return CASES[idx]
    }

    fun evaluateWarmupSubmission(
        caseItem: CognitiveWarmupCase,
        chosenIndex: Int,
        reasonText: String,
    ): WarmupVerdict {
        if (chosenIndex !in caseItem.choices.indices) {
            return WarmupVerdict(
                accepted = false,
                isChoiceCorrect = false,
                bonusBankMin = 0,
                feedbackHeadline = "请先选择一个推演选项",
                breakdownText = "先做出明确判断，才能检验你原本直觉和第一性底层逻辑差在哪一步。",
                geminiFollowUpBrief = "",
            )
        }
        val cleanReason = reasonText.trim()
        val isCorrect = chosenIndex == caseItem.correctIndex
        if (cleanReason.length < 6 || VAGUE_REASON_RE.matches(cleanReason)) {
            return WarmupVerdict(
                accepted = false,
                isChoiceCorrect = isCorrect,
                bonusBankMin = 0,
                feedbackHeadline = "还差一句你自己的因果依据（≥6字）",
                breakdownText = "光选选项还是猜答案：${caseItem.causalPrompt}",
                geminiFollowUpBrief = "",
            )
        }
        if (!CAUSAL_OR_ANCHOR_RE.containsMatchIn(cleanReason)) {
            return WarmupVerdict(
                accepted = false,
                isChoiceCorrect = isCorrect,
                bonusBankMin = 0,
                feedbackHeadline = "依据偏空：请加上「因为/先/条件/页码」等因果锚点",
                breakdownText = "例如写明「因为视野和线权在先所以先占河蟹」或「接下来翻开资料P14」。",
                geminiFollowUpBrief = "",
            )
        }
        val bonus = if (isCorrect) 2 else 1
        val headline = if (isCorrect) {
            "前额叶推演通关（+${bonus}m）· 抓住一阶变量"
        } else {
            "推演纠偏完成（+${bonus}m）· 比盲做更有价值"
        }
        val brief = buildString {
            append("@BrainOS 刚完成语锚「3分钟前额叶思维热身」（").append(caseItem.domainBadge).append("）：\n")
            append("- 情境：").append(caseItem.scenario).append("\n")
            append("- 我选了第").append(chosenIndex + 1).append("项（")
                .append(if (isCorrect) "判断正确" else "判断偏差，正解是第${caseItem.correctIndex + 1}项").append("）\n")
            append("- 我的推演依据：「").append(cleanReason).append("」\n")
            append("请你用 2 句话犀利指出我这段推演还漏了哪个真实前提，并立刻帮我把思维迁移到今天第 1 块 10m 动作上！")
        }
        return WarmupVerdict(
            accepted = true,
            isChoiceCorrect = isCorrect,
            bonusBankMin = bonus,
            feedbackHeadline = headline,
            breakdownText = caseItem.firstPrinciplesBreakdown,
            geminiFollowUpBrief = brief,
        )
    }

    /**
     * Builds segmented TTS coaching briefing for private headset playback (evening review / pouring tea / walking).
     * Includes deliberate pause markers (`PAUSE_THINK`) so the speaker injects thinking silence before revealing answers.
     */
    fun buildHeadsetAudioBriefingScript(
        studyMin: Int,
        aiMin: Int,
        greyMin: Int,
        entMin: Int,
        verifiedSlots: Int,
        targetSlots: Int,
        openRealTasks: List<String>,
        recentMistakes: List<HeadsetMistakeSnippet>,
        tomorrowFirst10s: String,
        dueIfThenRules: List<String> = emptyList(),
    ): List<String> {
        val segments = ArrayList<String>()
        segments += buildString {
            append("语锚耳机私密复盘电台开始。")
            append("今日实测账本：学习正事 ").append(studyMin).append(" 分钟，")
            append("AI 共脑 ").append(aiMin).append(" 分钟，")
            append("灰区漏电 ").append(greyMin).append(" 分钟，")
            append("纯娱乐 ").append(entMin).append(" 分钟。")
            append("今日硬验收已完成 ").append(verifiedSlots).append(" 槽，目标 ").append(targetSlots).append(" 槽。")
        }
        if (openRealTasks.isNotEmpty()) {
            segments += "72 小时现实硬死线提醒：" + openRealTasks.take(3).joinToString("；")
        } else {
            segments += "目前没有挂起的 72 小时现实硬死线。"
        }
        val picks = recentMistakes.take(2)
        if (picks.isNotEmpty()) {
            picks.forEachIndexed { idx, m ->
                segments += "耳机错题抽考第 ${idx + 1} 题，${m.topic}：${m.stem.take(120)}。请先闭眼思考五秒，抓住题眼前提。"
                segments += "__PAUSE_4500__"
                segments += "揭晓答案与避坑错因：正确答案 ${m.answer}。${m.analysis.take(140)}"
            }
        } else {
            segments += "目前错题库暂无待抽考错题，睡前可以想一遍今天做的最卡的一道题为什么卡住。"
        }
        val rulePicks = dueIfThenRules.map { it.trim() }.filter { it.isNotEmpty() }.take(2)
        rulePicks.forEachIndexed { idx, rule ->
            val parts = rule.split("->", "→", limit = 2)
            if (parts.size == 2) {
                segments += "个人思维规则抽考第 ${idx + 1} 条：如果 ${parts[0].removePrefix("IF").trim()}，你第一步该怎么做？默想四秒。"
                segments += "__PAUSE_4500__"
                segments += "标准条件反射动作：${parts[1].removePrefix("THEN").trim()}"
            } else {
                segments += "今日沉淀规则提醒：$rule"
            }
        }
        val cleanTom = tomorrowFirst10s.trim()
        segments += if (cleanTom.isNotEmpty()) {
            "明早十秒物理起手已锁定为：$cleanTom。不用靠早上现想，坐到桌前直接翻开动手，播报结束。"
        } else {
            "特别提醒：明早十秒物理起手还没锁定！请在睡前主台用一句话定好明早翻开哪一页，播报结束。"
        }
        return segments
    }
}
