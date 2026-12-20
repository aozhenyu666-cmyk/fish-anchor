package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

data class ThinkingCard(
    val diceCode: String, // M1..M6
    val diceName: String,
    val question: String,
    val quickReplies: List<String>,
    val clarityOptions: List<String>,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "diceCode" to diceCode,
        "diceName" to diceName,
        "question" to question,
        "quickReplies" to quickReplies,
        "clarityOptions" to clarityOptions,
    )
}

data class BlindBoxEvent(
    val kind: String, // MEDITATE_3M | BOSS_POP_QUIZ | OLD_ACCOUNT_FOLLOWUP
    val title: String,
    val prompt: String,
    val durationMin: Int,
    val refId: String = "",
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "kind" to kind,
        "title" to title,
        "prompt" to prompt,
        "durationMin" to durationMin,
        "refId" to refId,
    )
}

/**
 * Pure JVM Adaptive Strategist Engine (Mode 2) hosted under the single DispatchGovernor:
 * - Tiered 60s 3-ball brake gate (skip for <=10m slices with clear bookmark & zero failStreak).
 * - Single-question Six Thinking Dice draw (M1-M6) without button-wall clutter.
 * - Controlled random blind box (3m meditation / 1-question Boss pop quiz / old-account followup).
 */
object DualModeStrategistEngine {
    const val BLIND_BOX_MIN_GAP_MS = 45 * 60_000L

    private val DICE_POOL = listOf(
        Triple("M1", "精简", "这 15 分钟只保留 1 个可交差的实物，你会砍掉哪件多余动作？"),
        Triple("M2", "预判", "按你现在的步骤干下去，最可能在哪一步卡死或走神？"),
        Triple("M3", "联想", "之前做过类似的求职/做题环节吗？直接复用哪个套路最快？"),
        Triple("M4", "提问", "动手前还缺哪个硬信息或材料没备齐？缺的话先切 5m 补齐。"),
        Triple("M5", "建网", "这一小步做完后，怎么直接接上【找工作】下一步交付？"),
        Triple("M6", "回想", "先不看资料，1 句话说出你上次停手的位置和核心结论。"),
    )

    /** Rule A3: skip brake gate ONLY when <=10m, clear non-blank bookmark, and failStreak == 0. */
    fun shouldRequireThreeBallBrake(
        durationMin: Int,
        nextStepBookmark: String,
        failStreak: Int,
    ): Boolean = durationMin >= 15 || nextStepBookmark.trim().length < 2 || failStreak >= 1

    fun drawSixThinkingCard(
        matterTitle: String,
        nextStep: String,
        seed: Int = (System.currentTimeMillis() / 60_000L).toInt(),
    ): ThinkingCard {
        val idx = abs(seed + matterTitle.hashCode()) % DICE_POOL.size
        val (code, name, q) = DICE_POOL[idx]
        val cleanNext = nextStep.trim().ifBlank { matterTitle.trim().ifBlank { "这一步" } }
        return ThinkingCard(
            diceCode = code,
            diceName = name,
            question = q,
            quickReplies = listOf("材料已齐，直接干：$cleanNext", "只交付 1 个丑陋初稿"),
            clarityOptions = listOf("缺材料 · 改派 5m 补齐", "脑子乱 · 改派 3m 冥想", "卡思路 · 开 5m Live 拆解"),
        )
    }

    /** Controlled random blind box during idle work windows (min 45m cooldown). */
    fun rollControlledBlindBox(
        nowMs: Long,
        lastBoxMs: Long,
        dueFsrsCount: Int,
        dueFsrsSummary: String,
        oldFragmentSummary: String,
        failStreak: Int,
    ): BlindBoxEvent? {
        if (lastBoxMs > 0L && (nowMs - lastBoxMs) < BLIND_BOX_MIN_GAP_MS) return null
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply { timeInMillis = nowMs }
        val bucket = abs("${cal.get(Calendar.DAY_OF_YEAR)}#${cal.get(Calendar.HOUR_OF_DAY)}#${cal.get(Calendar.MINUTE) / 15}".hashCode()) % 100
        if (failStreak >= 1 || bucket < 25) {
            return BlindBoxEvent(
                kind = "MEDITATE_3M",
                title = "3 分钟放空清脑",
                prompt = "放下手机闭眼深呼吸，打断惯性冲动后再回到 1 个丑陋初稿。",
                durationMin = 3,
            )
        }
        if (dueFsrsCount > 0 && dueFsrsSummary.isNotBlank() && bucket < 65) {
            return BlindBoxEvent(
                kind = "BOSS_POP_QUIZ",
                title = "突击 1 题闭卷抽查",
                prompt = "合上资料口述复现：${dueFsrsSummary.take(80)}",
                durationMin = 2,
            )
        }
        if (oldFragmentSummary.isNotBlank() && bucket < 85) {
            return BlindBoxEvent(
                kind = "OLD_ACCOUNT_FOLLOWUP",
                title = "随机翻旧账一问",
                prompt = "之前记下「${oldFragmentSummary.take(60)}」，今天收口还是删掉？",
                durationMin = 2,
            )
        }
        return null
    }

    fun buildFallbackPlanDraft(mainlineTitle: String, nextStep: String, dueFsrsHint: String): String {
        val core = mainlineTitle.ifBlank { "找工作" }
        val step = nextStep.ifBlank { "挑 1 份 JD 标出 3 条硬要求" }
        val flaw = if (dueFsrsHint.isNotBlank()) "，顺带清 1 条错因" else ""
        return "草案：上午两块 15m 推「$core」（首步：$step），下午 1 块改简历/做题$flaw。哪里要改？"
    }

    fun buildFallbackBossChallenge(slotTitle: String, userReport: String, dueFsrsHint: String): String = when {
        dueFsrsHint.isNotBlank() -> "先别急着领分：对照旧盲区「${dueFsrsHint.take(28)}」，你刚才这步具体避免了哪个坑？"
        slotTitle.contains("简历") || slotTitle.contains("求职") || slotTitle.contains("工作") || userReport.contains("投") ->
            "假设面试官追问：「你这段改写拿什么客观数据/结果证明是你做的？」用 1 句话硬答。"
        slotTitle.contains("题") || slotTitle.contains("资料") || slotTitle.contains("行测") ->
            "合上解析：如果题目把刚才的关键条件反过来问，你第 1 步怎么判？"
        else ->
            "如果上级现在要你证明「$slotTitle」没白干，最硬的 1 个证据或边界是什么？"
    }
}
