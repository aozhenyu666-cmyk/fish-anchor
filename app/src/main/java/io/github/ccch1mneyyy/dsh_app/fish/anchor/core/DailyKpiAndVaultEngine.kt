package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pure-JVM Daily Execution KPI & Knowledge-Base Interrogation Engine:
 * - Tracks 4 high-signal daily metrics (resumes sent, study minutes, questions solved, Live companion minutes).
 * - Maintains Obsidian Vault interrogation cards & dynamically picks the sharpest question grounded in live gaps.
 */
data class DailyKpiSnapshot(
    val day: String,
    val resumesSent: Int,
    val resumesTarget: Int,
    val studyMin: Int,
    val studyTargetMin: Int,
    val questionsSolved: Int,
    val questionsTarget: Int,
    val liveMin: Int,
    val liveTargetMin: Int,
    val microPingsDone: Int = 0,
) {
    fun completionScorePct(): Int {
        val rPct = if (resumesTarget > 0) (resumesSent.toDouble() / resumesTarget).coerceIn(0.0, 1.0) else 1.0
        val sPct = if (studyTargetMin > 0) (studyMin.toDouble() / studyTargetMin).coerceIn(0.0, 1.0) else 1.0
        val qPct = if (questionsTarget > 0) (questionsSolved.toDouble() / questionsTarget).coerceIn(0.0, 1.0) else 1.0
        val lPct = if (liveTargetMin > 0) (liveMin.toDouble() / liveTargetMin).coerceIn(0.0, 1.0) else 1.0
        return (((rPct + sPct + qPct + lPct) / 4.0) * 100.0).toInt().coerceIn(0, 100)
    }

    fun weakestGapLabel(hourOfDay: Int): String {
        val rRatio = if (resumesTarget > 0) resumesSent.toDouble() / resumesTarget else 1.0
        val sRatio = if (studyTargetMin > 0) studyMin.toDouble() / studyTargetMin else 1.0
        val qRatio = if (questionsTarget > 0) questionsSolved.toDouble() / questionsTarget else 1.0
        val lRatio = if (liveTargetMin > 0) liveMin.toDouble() / liveTargetMin else 1.0
        if (hourOfDay >= 14 && resumesSent == 0) {
            return "投递简历 0/${resumesTarget}（高成本信号缺口）"
        }
        return when {
            rRatio <= sRatio && rRatio <= qRatio && rRatio <= lRatio ->
                "投递简历 ${resumesSent}/${resumesTarget}"
            qRatio <= sRatio && qRatio <= lRatio ->
                "刷题 ${questionsSolved}/${questionsTarget}题"
            sRatio <= lRatio ->
                "学习 ${studyMin}/${studyTargetMin}m"
            else ->
                "Live伴航 ${liveMin}/${liveTargetMin}m"
        }
    }

    fun toAgentBrief(): String =
        "投递 ${resumesSent}/${resumesTarget}份 · 学习 ${studyMin}/${studyTargetMin}m · 刷题 ${questionsSolved}/${questionsTarget}题 · Live ${liveMin}/${liveTargetMin}m · 微签收 ${microPingsDone}次（综合 ${completionScorePct()}%）"

    fun toMap(): Map<String, Any?> = linkedMapOf(
        "day" to day,
        "resumesSent" to resumesSent,
        "resumesTarget" to resumesTarget,
        "studyMin" to studyMin,
        "studyTargetMin" to studyTargetMin,
        "questionsSolved" to questionsSolved,
        "questionsTarget" to questionsTarget,
        "liveMin" to liveMin,
        "liveTargetMin" to liveTargetMin,
        "microPingsDone" to microPingsDone,
        "scorePct" to completionScorePct(),
    )
}

data class VaultInterrogationCard(
    val id: String,
    val source: String,
    val title: String,
    val excerpt: String,
    val question: String,
    val expectedEvidence: String,
    val tag: String = "vault",
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "id" to id,
        "source" to source,
        "title" to title,
        "excerpt" to excerpt,
        "question" to question,
        "expectedEvidence" to expectedEvidence,
        "tag" to tag,
    )
}

object DailyKpiAndVaultEngine {
    const val DEFAULT_RESUMES_TARGET = 5
    const val DEFAULT_STUDY_TARGET_MIN = 120
    const val DEFAULT_QUESTIONS_TARGET = 30
    const val DEFAULT_LIVE_TARGET_MIN = 60

    val DEFAULT_VAULT_CARDS: List<VaultInterrogationCard> = listOf(
        VaultInterrogationCard(
            id = "vault_if_then",
            source = "02_Staging_Review/IF-THEN反脆弱铁律母表",
            title = "低电量逃避识别与 IF-THEN 止损",
            excerpt = "一旦出现拿工具/改配置/无目的看微信超过 5m，立即判定为「低电量伪努力位移」。",
            question = "对照 IF-THEN 铁律：你刚才这 20 分钟是在推进真实交付，还是在借「调工具/闲逛」逃避某个具体动作？说出那个被你绕开的 10 分钟起点。",
            expectedEvidence = "具体页码/公司名/物理动作",
            tag = "if_then",
        ),
        VaultInterrogationCard(
            id = "vault_50pct_decay",
            source = "05_Projects_And_Plans/语锚OS终局收敛宪法",
            title = "50% 衰减规律与 10m 微切片校准",
            excerpt = "定 10 分计划通常只做到 5 分；超过 15-20m 无具体视觉抓手极易进入白日梦空转。",
            question = "别报宏大目标！把你接下来 15 分钟必须落地的「最小物理产物」砍成一句话（必须带页码、题数或投递家数）。",
            expectedEvidence = "带数字或页码的 15m 切片",
            tag = "plan_slice",
        ),
        VaultInterrogationCard(
            id = "vault_72h_radar",
            source = "01_Inbox_Raw/四大真实失灵场景红队暴露",
            title = "72h 现实生存死线扫雷",
            excerpt = "最容易翻车的不是没学习，而是家里就医/社保/求职回电等外部死线被「今天不急」拖到爆雷。",
            question = "未来 72 小时内，除了刷题和闲逛，哪件跟家人或求职相关的事如果不今天发微信/打电话确认就会错过节点？准备几点联系谁？",
            expectedEvidence = "具体联系人+确认时间",
            tag = "risk_72h",
        ),
        VaultInterrogationCard(
            id = "vault_costly_signal",
            source = "03_Thinking_Models/实证基准率与反事实推理法",
            title = "高成本信号 vs 口头安慰（Cheap Talk）",
            excerpt = "看招聘贴/改字体/写决心都是零成本噪声；真正在市场上产生概率改变的只有：投递、约面、闭卷输出错因。",
            question = "今天到现在你产出过哪个别人能验证的「高成本信号」？如果还没有，接下来 10 分钟选哪一条立刻做出第 1 个可验证痕迹？",
            expectedEvidence = "已投岗位/错因口诀/截图",
            tag = "signal",
        ),
        VaultInterrogationCard(
            id = "vault_base_rate",
            source = "03_Thinking_Models/实证基准率与反事实推理法",
            title = "反事实剃刀：卡住结果的唯一变量",
            excerpt = "不堆“一方面…另一方面…”，只找如果改掉这 1 个变量就能立刻扭转今天走势的卡脖子项。",
            question = "如果今晚睡前回看今天，最可能让整天彻底滑坡的「唯一 1 个触发点」是什么？现在就地设一条阻断措施。",
            expectedEvidence = "1 个根因 + 1 个阻断动作",
            tag = "counterfactual",
        ),
        VaultInterrogationCard(
            id = "vault_sunk_cost",
            source = "02_Staging_Review/决策账本逾期全量复盘",
            title = "沉没成本清零与 10 秒重启",
            excerpt = "上午/中午低效滑坡已成既定沉没成本，用自责“算了明天再来”继续烂掉是二次止损失败。",
            question = "上午怎么废掉的别翻旧账了。只答一句：从现在起 30 秒内能翻开哪页纸或打开哪个岗位页面？",
            expectedEvidence = "立刻可执行的 30 秒动作",
            tag = "restart",
        ),
    )

    fun encodeVaultCards(cards: List<VaultInterrogationCard>): String =
        AnchorJson.encode(cards.take(12).map { it.toMap() })

    fun decodeVaultCards(rawJson: String): List<VaultInterrogationCard> {
        if (rawJson.isBlank()) return emptyList()
        val parsed = runCatching { AnchorJson.parse(rawJson) as? List<*> }.getOrNull() ?: return emptyList()
        return parsed.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val title = (m["title"] as? String)?.trim().orEmpty()
            val question = (m["question"] as? String)?.trim().orEmpty()
            if (title.isBlank() || question.isBlank()) return@mapNotNull null
            VaultInterrogationCard(
                id = (m["id"] as? String)?.trim().orEmpty().ifBlank { "vault_${title.hashCode()}" },
                source = (m["source"] as? String)?.trim().orEmpty().ifBlank { "Obsidian Vault" },
                title = title,
                excerpt = (m["excerpt"] as? String)?.trim().orEmpty(),
                question = question,
                expectedEvidence = (m["expectedEvidence"] as? String)?.trim().orEmpty().ifBlank { "具体动作与数字" },
                tag = (m["tag"] as? String)?.trim().orEmpty().ifBlank { "vault" },
            )
        }
    }

    fun pickInterrogationCard(
        syncedCards: List<VaultInterrogationCard>,
        kpi: DailyKpiSnapshot,
        openRealTaskTitle: String,
        unreadHighIntelSummary: String,
        recentMistakeStem: String,
        hourOfDay: Int,
        seed: Long,
    ): VaultInterrogationCard {
        if (unreadHighIntelSummary.isNotBlank()) {
            return VaultInterrogationCard(
                id = "live_intel_${seed}",
                source = "高优信息收集部 · 实时拦截",
                title = "高优未处理情报待拍板",
                excerpt = unreadHighIntelSummary.take(140),
                question = "信息收集部刚抓到高优信号「${unreadHighIntelSummary.take(48)}」。你打算直接转 10m 切片处理、现在回一句话，还是为什么故意不处理？",
                expectedEvidence = "回复内容或转切片时间",
                tag = "intel_high",
            )
        }
        if (kpi.resumesSent == 0 && hourOfDay >= 14) {
            return VaultInterrogationCard(
                id = "kpi_resume_gap_${kpi.day}",
                source = "03_Thinking_Models · 今日指标硬审计",
                title = "今日简历投递为 0（${hourOfDay}:00 红灯）",
                excerpt = "当前投递 ${kpi.resumesSent}/${kpi.resumesTarget} · 学习 ${kpi.studyMin}/${kpi.studyTargetMin}m · Live ${kpi.liveMin}/${kpi.liveTargetMin}m。",
                question = "现在已经 ${hourOfDay}:00，今天投递数为 0。你是在打磨简历逃避投递，还是卡在筛选岗位？说出接下来 15 分钟就去 BOSS 沟通/投递的 1 个具体岗位名。",
                expectedEvidence = "具体岗位/公司名 + 行动",
                tag = "kpi_gap",
            )
        }
        if (openRealTaskTitle.isNotBlank() && (seed % 3L == 0L)) {
            return VaultInterrogationCard(
                id = "real_72h_${seed}",
                source = "72h 生存死线雷达",
                title = "未结现实死线：${openRealTaskTitle.take(28)}",
                excerpt = "该现实任务仍挂在 72h 队列未核销，拖延将触发高昂补救成本。",
                question = "关于「${openRealTaskTitle.take(36)}」，今天最核心的物理下一步是什么（联系谁/带什么材料/几点办）？给一句可验收实答。",
                expectedEvidence = "联系对象或办理时刻",
                tag = "risk_72h",
            )
        }
        if (recentMistakeStem.isNotBlank() && (seed % 3L == 1L)) {
            return VaultInterrogationCard(
                id = "fsrs_mistake_${seed}",
                source = "FSRS 错题库 · 防伪懂闭卷抽查",
                title = "错题防假懂回头看",
                excerpt = recentMistakeStem.take(120),
                question = "不翻解析直接答：这道错题「${recentMistakeStem.take(44)}」上回真正卡死你的错因分界线是什么（时间基点/概念偷换/漏条件）？",
                expectedEvidence = "1 句清晰错因分界线",
                tag = "fsrs",
            )
        }
        val pool = syncedCards.ifEmpty { DEFAULT_VAULT_CARDS }
        val idx = ((seed and 0x7fffffffL) % pool.size.toLong()).toInt()
        return pool[idx]
    }
}
