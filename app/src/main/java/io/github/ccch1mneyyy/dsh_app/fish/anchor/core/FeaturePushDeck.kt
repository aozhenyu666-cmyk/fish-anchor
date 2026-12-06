package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

enum class FeaturePushStage(
    val code: String,
    val label: String,
    val subtitle: String,
) {
    FOCUS_LAUNCHPAD(
        code = "focus_launchpad",
        label = "专注局启动台",
        subtitle = "45m/20m 沉浸式表盘 · 1 键立刻开局",
    ),
    GEMINI_VOICE_STAGE(
        code = "gemini_voice_stage",
        label = "Gemini Live 声波邀约台",
        subtitle = "动态声波卡 · 3 主题外脑语音直达",
    ),
    BREAK_BANK_VAULT(
        code = "break_bank_vault",
        label = "放风银行与单 App 柜台",
        subtitle = "存款金库账本 · 现场申报单 App 放风",
    ),
    USAGE_RHYTHM_STUDIO(
        code = "usage_rhythm_studio",
        label = "24h 用时节律全景",
        subtitle = "实时柱状图可视化 · 一眼看清漏电时段",
    ),
    EVENING_SETTLEMENT(
        code = "evening_settlement",
        label = "晚间封账与明日锚定台",
        subtitle = "日记仪式卡 · 30 秒定明日档位与起手",
    ),
    ;

    companion object {
        fun fromCode(code: String?): FeaturePushStage =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: FOCUS_LAUNCHPAD
    }
}

enum class PushDestinationType {
    FEATURE_STAGE,
    COGNITIVE_CARD,
}

data class PushRouteDecision(
    val type: PushDestinationType,
    val featureStage: FeaturePushStage? = null,
    val cognitiveKind: ProactiveCardKind? = null,
    val historyKey: String,
    val triggerBadge: String,
)

data class PushContext(
    val hourOfDay: Int,
    val todayCoreMin: Int,
    val todayGreyMin: Int,
    val geminiTodayMin: Int,
    val breakBankMin: Int,
    val hasUrgentRealTask24h: Boolean,
    val morningKickoffDoneToday: Boolean,
    val eveningSettledToday: Boolean,
    val recentHistoryKeys: List<String>,
    val rollSeed: Int,
)

/**
 * Pure JVM-testable zero-initiative Push-First director:
 * Alternates core interactive Feature Stages (Focus Launchpad, Gemini Voice Stage, Break Bank Vault,
 * 24h Rhythm Studio, Evening Settlement) with cognitive accountability cards on anti-repeat rules.
 */
object FeaturePushDeck {

    fun featureKey(stage: FeaturePushStage): String = "feature:${stage.code}"
    fun cardKey(kind: ProactiveCardKind): String = "card:${kind.name}"

    fun selectNextPush(ctx: PushContext): PushRouteDecision {
        // Priority 1: Zero-initiative Morning First-Unlock Kickoff
        if (ctx.hourOfDay in 7..11 && !ctx.morningKickoffDoneToday && ctx.todayCoreMin == 0) {
            return PushRouteDecision(
                type = PushDestinationType.FEATURE_STAGE,
                featureStage = FeaturePushStage.FOCUS_LAUNCHPAD,
                historyKey = featureKey(FeaturePushStage.FOCUS_LAUNCHPAD),
                triggerBadge = "晨间开机 · 直接定下今日第一局专注",
            )
        }

        // Priority 2: Zero-initiative Evening Closing Settlement
        if (ctx.hourOfDay >= 20 && !ctx.eveningSettledToday) {
            return PushRouteDecision(
                type = PushDestinationType.FEATURE_STAGE,
                featureStage = FeaturePushStage.EVENING_SETTLEMENT,
                historyKey = featureKey(FeaturePushStage.EVENING_SETTLEMENT),
                triggerBadge = "晚间封账 · 30 秒锁好明早第 1 步",
            )
        }

        val candidates = ArrayList<PushRouteDecision>()
        candidates.add(
            PushRouteDecision(
                type = PushDestinationType.FEATURE_STAGE,
                featureStage = FeaturePushStage.FOCUS_LAUNCHPAD,
                historyKey = featureKey(FeaturePushStage.FOCUS_LAUNCHPAD),
                triggerBadge = "功能直推 · 专注局表盘已备好",
            ),
        )
        candidates.add(
            PushRouteDecision(
                type = PushDestinationType.FEATURE_STAGE,
                featureStage = FeaturePushStage.GEMINI_VOICE_STAGE,
                historyKey = featureKey(FeaturePushStage.GEMINI_VOICE_STAGE),
                triggerBadge = "功能直推 · 带今日账本去 Gemini 开口拆解",
            ),
        )
        if (ctx.breakBankMin >= 5 || ctx.todayCoreMin >= 15) {
            candidates.add(
                PushRouteDecision(
                    type = PushDestinationType.FEATURE_STAGE,
                    featureStage = FeaturePushStage.BREAK_BANK_VAULT,
                    historyKey = featureKey(FeaturePushStage.BREAK_BANK_VAULT),
                    triggerBadge = "功能直推 · 查看放风金库 (${ctx.breakBankMin}m)",
                ),
            )
        }
        candidates.add(
            PushRouteDecision(
                type = PushDestinationType.FEATURE_STAGE,
                featureStage = FeaturePushStage.USAGE_RHYTHM_STUDIO,
                historyKey = featureKey(FeaturePushStage.USAGE_RHYTHM_STUDIO),
                triggerBadge = "功能直推 · 今日 24h 用时节律全景",
            ),
        )

        ProactiveCardEngine.RANDOM_POOL.forEach { kind ->
            if (kind == ProactiveCardKind.REAL_TASK_PUSH && !ctx.hasUrgentRealTask24h) return@forEach
            candidates.add(
                PushRouteDecision(
                    type = PushDestinationType.COGNITIVE_CARD,
                    cognitiveKind = kind,
                    historyKey = cardKey(kind),
                    triggerBadge = "主动思考突击 · ${kind.label}",
                ),
            )
        }

        val recent3 = ctx.recentHistoryKeys.takeLast(3).toSet()
        val recent1 = ctx.recentHistoryKeys.takeLast(1).toSet()
        val allowed = candidates.filterNot { it.historyKey in recent3 }
            .ifEmpty { candidates.filterNot { it.historyKey in recent1 } }
            .ifEmpty { candidates }
        val allowedByKey = allowed.associateBy { it.historyKey }
        val safeSeed = (ctx.rollSeed and 0x7FFFFFFF)

        // Contextual smart preferences (strictly honoring anti-repeat `allowedByKey`)
        if (ctx.hasUrgentRealTask24h && (safeSeed % 3 == 0)) {
            allowedByKey[cardKey(ProactiveCardKind.REAL_TASK_PUSH)]?.let { return it }
        }
        if (ctx.todayCoreMin == 0 && ctx.hourOfDay in 9..19) {
            allowedByKey[featureKey(FeaturePushStage.FOCUS_LAUNCHPAD)]?.let { return it }
        }
        if (ctx.geminiTodayMin == 0 && ctx.hourOfDay in 11..20 && (safeSeed % 2 == 0)) {
            allowedByKey[featureKey(FeaturePushStage.GEMINI_VOICE_STAGE)]?.let { return it }
        }
        if (ctx.todayGreyMin >= 20 && (safeSeed % 2 == 1)) {
            allowedByKey[featureKey(FeaturePushStage.USAGE_RHYTHM_STUDIO)]?.let { return it }
        }
        if (ctx.breakBankMin >= 15 && ctx.todayCoreMin >= 20) {
            allowedByKey[featureKey(FeaturePushStage.BREAK_BANK_VAULT)]?.let { return it }
        }

        // Balanced alternation between Feature Stages and Cognitive Cards
        val lastWasCard = ctx.recentHistoryKeys.lastOrNull()?.startsWith("card:") == true
        val preferFeature = lastWasCard || (safeSeed % 2 == 0)
        val featurePool = allowed.filter { it.type == PushDestinationType.FEATURE_STAGE }
        val cardPool = allowed.filter { it.type == PushDestinationType.COGNITIVE_CARD }

        val targetPool = when {
            preferFeature && featurePool.isNotEmpty() -> featurePool
            !preferFeature && cardPool.isNotEmpty() -> cardPool
            else -> allowed
        }
        return targetPool[safeSeed % targetPool.size]
    }
}
