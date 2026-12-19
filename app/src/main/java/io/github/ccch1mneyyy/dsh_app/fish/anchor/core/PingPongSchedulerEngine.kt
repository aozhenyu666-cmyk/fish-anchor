package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pure JVM-testable 4-beat Ping-Pong Workflow Deduction Engine for composite long-term tasks.
 *
 * Works 100% deterministically offline so PlanningHub / AI Coach never collapses into generic
 * walls of text or dead stateless forms when PC/API is temporarily disconnected:
 *   Beat 1 GOAL_ANCHOR      -> measurable outcome + hard deadline
 *   Beat 2 BOTTLENECK_PROBE -> single critical blocker (info / skill / external wait / cold start)
 *   Beat 3 FIRST_SLICE      -> 10-20m physical opening step executable right now
 *   Beat 4 RISK_FALLBACK    -> interrupt defense + 10-second resume anchor
 *   READY                   -> ready to commit as PlanSliceRow + memory + optional Gemini Live brief
 */
object PingPongSchedulerEngine {
    const val MAX_VAGUE_NUDGES_PER_BEAT = 2

    enum class Beat(val index: Int, val label: String, val question: String, val placeholder: String) {
        GOAL_ANCHOR(
            index = 1,
            label = "定靶心",
            question = "第 1/4 拍 · 这件事做到什么可见结果算完？截止哪天？",
            placeholder = "例：本周五前定稿 1 页简历并投出 10 家目标岗位",
        ),
        BOTTLENECK_PROBE(
            index = 2,
            label = "揪卡点",
            question = "第 2/4 拍 · 离完成最卡脖子的是哪 1 件事？",
            placeholder = "例：项目经历写得太散，还没对照 JD 提炼量化数字",
        ),
        FIRST_SLICE(
            index = 3,
            label = "压首步",
            question = "第 3/4 拍 · 接下来 15 分钟能立刻动手的最小物理动作是？",
            placeholder = "例：打开简历第 1 页，只改写项目 A 的 2 行量化成果",
        ),
        RISK_FALLBACK(
            index = 4,
            label = "防断线",
            question = "第 4/4 拍 · 最可能被什么打断？打断后怎么 10 秒接回？",
            placeholder = "例：怕切去刷 B 站，先开 15m 锁并在末尾留下一行接续坐标",
        ),
        READY(
            index = 5,
            label = "可落盘",
            question = "4 拍推演完成，已压成可立刻开跑的物理首槽与断线兜底卡。",
            placeholder = "",
        ),
    }

    data class SessionState(
        val beat: Beat = Beat.GOAL_ANCHOR,
        val goalAnchor: String = "",
        val bottleneck: String = "",
        val firstSlice: String = "",
        val riskFallback: String = "",
        val vagueNudgesInBeat: Int = 0,
        val lastCoachNote: String = "一步一拍推进：每次只回答眼前这 1 问，也可直接点下方快捷选项。",
        val suggestedSliceMin: Int = 15,
    )

    data class TurnResult(
        val nextState: SessionState,
        val acceptedBeat: Boolean,
        val feedback: String,
        val quickChoices: List<String>,
        val readySummary: String,
    )

    private val VAGUE_TOKENS = setOf(
        "不知道", "随便", "加油", "努力", "差不多", "看着办", "以后", "再说", "好好干",
        "ok", "111", "好的", "嗯", "行", "开始", "推进一下",
    )

    fun quickChoicesFor(beat: Beat): List<String> = when (beat) {
        Beat.GOAL_ANCHOR -> listOf(
            "今晚 22:00 前完成资料分析 15 题并订正错因",
            "周五前定稿 1 页简历并在 BOSS 投递 10 个岗位",
            "72 小时内问清社保/考试关键参数并拿到一手答复",
        )
        Beat.BOTTLENECK_PROBE -> listOf(
            "缺一手信息（必须先查官网/电话确认参数）",
            "卡在启动阻力（知道怎么做但坐下就发散）",
            "卡在材料太多（需要砍成 1 个核心模块先做）",
        )
        Beat.FIRST_SLICE -> listOf(
            "15m：翻开资料分析前 5 题，限时写完不查答案",
            "15m：打开 BOSS 筛出 3 个对口岗并投递第 1 份",
            "10m：列出要问的 2 个参数并直接拨通官方电话",
        )
        Beat.RISK_FALLBACK -> listOf(
            "防刷视频：先开 15m 锁，打断后只看原页码续做",
            "防困倦空转：站起来喝水 30s，切 10m 闭卷 5 题保底",
            "防 AI 空聊：先关长对话，完成后再贴 1 句结果复核",
        )
        Beat.READY -> emptyList()
    }

    fun startFresh(): SessionState = SessionState()

    fun isVagueInput(beat: Beat, raw: String): Boolean {
        val clean = raw.trim().lowercase()
        if (clean.length < 4) return true
        if (clean in VAGUE_TOKENS) return true
        val stripped = clean.replace(Regex("[\\s，。！？、,.!?；;]+"), "")
        if (stripped.length < 4) return true
        return when (beat) {
            Beat.FIRST_SLICE -> stripped.length < 6 && !Regex("\\d").containsMatchIn(stripped)
            else -> false
        }
    }

    fun inferSliceMinutes(firstSlice: String): Int {
        val m = Regex("(\\d{1,2})\\s*(?:m|min|分钟)", RegexOption.IGNORE_CASE).find(firstSlice)
        val parsed = m?.groupValues?.get(1)?.toIntOrNull()
        return when {
            parsed == null -> 15
            parsed < 10 -> 10
            parsed > 25 -> 20
            else -> parsed
        }
    }

    fun advance(state: SessionState, userInput: String): TurnResult {
        val clean = userInput.trim()
        if (state.beat == Beat.READY) {
            return TurnResult(
                nextState = state,
                acceptedBeat = true,
                feedback = "推演已就绪，直接点「写入今日首槽」或「带入 Gemini Live」。",
                quickChoices = emptyList(),
                readySummary = buildReadySummary(state),
            )
        }

        val vague = isVagueInput(state.beat, clean)
        if (vague && state.vagueNudgesInBeat < MAX_VAGUE_NUDGES_PER_BEAT) {
            val nextNudge = state.vagueNudgesInBeat + 1
            val hint = if (nextNudge == 1) {
                "稍微再具体一点（写出数字/对象/时间中的任意 1 个），不想打字直接点下面快捷选项："
            } else {
                "防卡死提示（第 $nextNudge/$MAX_VAGUE_NUDGES_PER_BEAT 拍）：选 1 条最接近的快捷项就能直接进下一步。"
            }
            return TurnResult(
                nextState = state.copy(vagueNudgesInBeat = nextNudge, lastCoachNote = hint),
                acceptedBeat = false,
                feedback = hint,
                quickChoices = quickChoicesFor(state.beat),
                readySummary = "",
            )
        }

        val acceptedText = if (clean.length >= 2) clean else quickChoicesFor(state.beat).firstOrNull().orEmpty()
        val updated = when (state.beat) {
            Beat.GOAL_ANCHOR -> state.copy(
                goalAnchor = acceptedText,
                beat = Beat.BOTTLENECK_PROBE,
                vagueNudgesInBeat = 0,
                lastCoachNote = "✓ 已锁靶心：「${acceptedText.take(28)}」。下一步只抓 1 个最卡脖子的点。",
            )
            Beat.BOTTLENECK_PROBE -> state.copy(
                bottleneck = acceptedText,
                beat = Beat.FIRST_SLICE,
                vagueNudgesInBeat = 0,
                lastCoachNote = "✓ 已抓卡点：「${acceptedText.take(24)}」。现在把它压成 10–20m 能动手的物理首步。",
            )
            Beat.FIRST_SLICE -> {
                val mins = inferSliceMinutes(acceptedText)
                state.copy(
                    firstSlice = acceptedText,
                    suggestedSliceMin = mins,
                    beat = Beat.RISK_FALLBACK,
                    vagueNudgesInBeat = 0,
                    lastCoachNote = "✓ 已定首步（建议 ${mins}m）。最后一拍：写清最怕什么打断 + 10 秒接回法。",
                )
            }
            Beat.RISK_FALLBACK -> state.copy(
                riskFallback = acceptedText,
                beat = Beat.READY,
                vagueNudgesInBeat = 0,
                lastCoachNote = "✓ 4 拍推演闭环完成！现在可直接落盘今日首槽并开跑。",
            )
            Beat.READY -> state
        }

        val ready = if (updated.beat == Beat.READY) buildReadySummary(updated) else ""
        return TurnResult(
            nextState = updated,
            acceptedBeat = true,
            feedback = updated.lastCoachNote,
            quickChoices = quickChoicesFor(updated.beat),
            readySummary = ready,
        )
    }

    fun stepBack(state: SessionState): SessionState = when (state.beat) {
        Beat.GOAL_ANCHOR -> state
        Beat.BOTTLENECK_PROBE -> state.copy(beat = Beat.GOAL_ANCHOR, vagueNudgesInBeat = 0, lastCoachNote = "已回到第 1 拍修改靶心。")
        Beat.FIRST_SLICE -> state.copy(beat = Beat.BOTTLENECK_PROBE, vagueNudgesInBeat = 0, lastCoachNote = "已回到第 2 拍修改卡点。")
        Beat.RISK_FALLBACK -> state.copy(beat = Beat.FIRST_SLICE, vagueNudgesInBeat = 0, lastCoachNote = "已回到第 3 拍修改首步。")
        Beat.READY -> state.copy(beat = Beat.RISK_FALLBACK, vagueNudgesInBeat = 0, lastCoachNote = "已回到第 4 拍微调兜底。")
    }

    fun buildReadySummary(state: SessionState): String = buildString {
        append("【4 拍乒乓推演卡】")
        append("\n• 靶心：").append(state.goalAnchor.ifBlank { "未填" })
        append("\n• 卡点：").append(state.bottleneck.ifBlank { "未填" })
        append("\n• 首步（").append(state.suggestedSliceMin).append("m）：").append(state.firstSlice.ifBlank { "未填" })
        append("\n• 断线兜底：").append(state.riskFallback.ifBlank { "未填" })
    }

    fun buildLiveHandoffBrief(state: SessionState): String =
        "${buildReadySummary(state)}\n请按这个已定好的首步陪我用短回合推进，别发散长文。"
}
