package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import kotlin.random.Random

/** Recommendations only. No settlement, challenge, timer or entitlement changes. */
object DualJudgeRouletteEngine {
    enum class Route(val label: String) {
        QUIZ_SPRINT("连刷 6 题快通"),
        LOCAL_THINKING_PROBE("本机思维反考"),
        GEMINI_REMOTE_AUDIT("@BrainOS 远程抽检"),
    }

    data class Context(
        val completedToday: Map<Route, Int> = emptyMap(),
        val recent: List<Route> = emptyList(), // newest first
        val pcOnline: Boolean,
        val geminiOnline: Boolean,
        val stage: NightCurfewStage,
        val seed: Long,
    )

    // A focus for a follow-up question, never a diagnosis of the learner.
    enum class Axis(val question: String) {
        R1_DRIFT("哪条原始约束决定你的回答仍然针对原问题？"),
        R2_BUZZWORD("把概念换成一次可观察的行动，哪种结果会让你改判？"),
        R3_LOGIC_GAP("如果撤掉最关键的一步假设，结论还能推出吗？"),
        R4_UNVERIFIED("哪份一手材料可以独立核对这个判断？"),
    }

    data class Probe(val skill: CognitiveSkillCode, val axis: Axis) {
        val prompt get() = skill.shortLabel + " · " + skill.coreRule + "。" + axis.question
        val tag get() = skill.code + "×" + axis.name.take(2)
    }

    data class Recommendation(val route: Route, val weights: Map<Route, Int>, val probe: Probe?) {
        val badge get() = "本轮推荐验收方式 · " + route.label + (probe?.let { " " + it.tag } ?: "")
        fun switchToSprint() = copy(route = Route.QUIZ_SPRINT, probe = null)
    }

    fun recommend(input: Context): Recommendation {
        val recent = input.recent.take(6)
        val sprintRatio = recent.count { it == Route.QUIZ_SPRINT }.toDouble() / recent.size.coerceAtLeast(1)
        val remoteAllowed = input.stage == NightCurfewStage.DAYTIME && input.pcOnline && input.geminiOnline
        val weights = Route.entries.associateWith { route ->
            val base = when (route) {
                Route.QUIZ_SPRINT -> 50.0 * (1.0 - 0.75 * sprintRatio)
                Route.LOCAL_THINKING_PROBE -> 30.0 + 20.0 * sprintRatio
                Route.GEMINI_REMOTE_AUDIT -> if (remoteAllowed) 20.0 + 10.0 * sprintRatio else 0.0
            }
            val count = (input.completedToday[route] ?: 0).coerceAtLeast(0)
            val repeat = if (recent.firstOrNull() == route) 0.6 else 1.0
            if (base == 0.0) 0 else (base * repeat / (1.0 + count * 0.25)).toInt().coerceAtLeast(1)
        }
        val random = Random(input.seed)
        var ticket = random.nextInt(weights.values.sum())
        val route = Route.entries.first { ticket -= weights.getValue(it); ticket < 0 }
        val probe = if (route == Route.LOCAL_THINKING_PROBE) {
            Probe(CognitiveSkillCode.entries.random(random), Axis.entries.random(random))
        } else null
        return Recommendation(route, weights, probe)
    }

    fun fromLog(channel: String) = when (channel) {
        "verify_quiz_sprint" -> Route.QUIZ_SPRINT
        "one_box_verify_10m" -> Route.LOCAL_THINKING_PROBE
        "gemini_mcp_remote_verify" -> Route.GEMINI_REMOTE_AUDIT
        else -> null
    }
}
