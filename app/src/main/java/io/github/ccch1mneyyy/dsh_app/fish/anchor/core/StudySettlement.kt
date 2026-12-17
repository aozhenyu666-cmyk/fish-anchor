package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

object StudySettlement {
    fun sprintSettleBlockReason(correct: Int, wrong: Int): String? = when {
        correct < 6 || correct < 2 * wrong -> "答对至少 6 题且正确率达到 2/3（当前对 $correct / 错 $wrong）才可核销"
        else -> null
    }

    fun matches(code: String, current: SliceChallengeState?, focusId: String) =
        current != null && code.isNotBlank() && code == current.code &&
            (current.sliceId == focusId.ifBlank { "manual" } || (focusId.isBlank() && current.sliceId.startsWith("lock_"))) && current.status == ChallengeCodeStatus.CLEAN

    fun award(requested: Int, hour: Int, minute: Int, policy: NightCurfewPolicy, dayOfWeek: Int? = null): Int =
        if (NightCurfewAndBudgetEngine.resolveStage(hour, minute, policy, dayOfWeek = dayOfWeek) == NightCurfewStage.DAYTIME)
            requested.coerceAtLeast(0) else 0
}
