package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

enum class EscalationStage(val level: Int, val label: String, val badge: String) {
    NONE(0, "静默待命", "待命"),
    STAGE_1_TAKEOVER(1, "1阶 · 全屏强接管", "S1 强接管"),
    STAGE_2_AUDIO_VIBRATE(2, "2阶 · 震动语音催办", "S2 催办"),
    STAGE_3_SHIZUKU_FREEZE(3, "3阶 · 冻结清场兜底", "S3 冻结"),
    ;

    companion object {
        fun fromLevel(level: Int): EscalationStage =
            entries.firstOrNull { it.level == level } ?: NONE
    }
}

data class EscalationContext(
    val isStudyWindow: Boolean,
    val hasActiveFocusSlice: Boolean,
    val hasLegalYield: Boolean,
    val idleSinceWallMs: Long,
    val stage1FiredWallMs: Long = 0L,
    val ignoredOrScreenOff: Boolean = false,
    val nowWallMs: Long = System.currentTimeMillis(),
    val idleThresholdMin: Int = ProactiveEscalatorEngine.IDLE_TRIGGER_MIN,
    val stage2DelayMin: Int = ProactiveEscalatorEngine.STAGE_2_DELAY_MIN,
    val stage3DelayMin: Int = ProactiveEscalatorEngine.STAGE_3_DELAY_MIN,
)

data class EscalationDecision(
    val stage: EscalationStage,
    val shouldLaunchTakeover: Boolean,
    val shouldUseShizukuAmStart: Boolean,
    val shouldVibrateAndTts: Boolean,
    val shouldFreezeNonEssential: Boolean,
    val reason: String,
)

data class StillWorkingCheckState(
    val armedAtWallMs: Long,
    val dueAtWallMs: Long,
    val anchorTask: String,
    val completed: Boolean = false,
)

data class DeskAnchorConfig(
    val boundNfcUidHex: String = "",
    val deskCodeToken: String = "",
)

data class DeskUnlockResult(
    val unlocked: Boolean,
    val bonusMin: Int,
    val reason: String,
)

/**
 * Pure JVM-testable V13 Breakthrough 1 & 2 Engine:
 * - 3-Stage unignorable proactive escalation when idle >= 15m inside active study windows.
 * - 5-Minute "Still-Working" follow-up check (回马枪) after morning/idle break-ice unlock.
 * - Physical Desk Anchor (NFC UID / printed Desk Code DK-XXXX + photo) to kill screen-off daydreaming.
 */
object ProactiveEscalatorEngine {
    const val IDLE_TRIGGER_MIN = 15
    const val STAGE_2_DELAY_MIN = 3
    const val STAGE_3_DELAY_MIN = 6
    const val STILL_WORKING_CHECK_DELAY_MIN = 5
    const val DESK_START_BONUS_MIN = 5
    private const val TOKEN_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
    private val VALID_PKG_CLASS_RE = Regex("^[a-zA-Z0-9._$]{3,160}$")

    fun evaluateEscalation(ctx: EscalationContext): EscalationDecision {
        if (!ctx.isStudyWindow || ctx.hasActiveFocusSlice || ctx.hasLegalYield) {
            val skipReason = when {
                !ctx.isStudyWindow -> "非学习时段不触发主动升级"
                ctx.hasActiveFocusSlice -> "当前已有进行中切片"
                else -> "处于合法互斥让行期内"
            }
            return EscalationDecision(
                stage = EscalationStage.NONE,
                shouldLaunchTakeover = false,
                shouldUseShizukuAmStart = false,
                shouldVibrateAndTts = false,
                shouldFreezeNonEssential = false,
                reason = skipReason,
            )
        }
        val idleMin = if (ctx.idleSinceWallMs > 0L && ctx.nowWallMs >= ctx.idleSinceWallMs) {
            ((ctx.nowWallMs - ctx.idleSinceWallMs) / 60_000L).toInt()
        } else 0

        val idleThresh = ctx.idleThresholdMin.coerceAtLeast(1)
        val s2Delay = ctx.stage2DelayMin.coerceAtLeast(1)
        val s3Delay = ctx.stage3DelayMin.coerceAtLeast(s2Delay + 1)

        if (ctx.stage1FiredWallMs <= 0L) {
            return if (idleMin >= idleThresh) {
                EscalationDecision(
                    stage = EscalationStage.STAGE_1_TAKEOVER,
                    shouldLaunchTakeover = true,
                    shouldUseShizukuAmStart = true,
                    shouldVibrateAndTts = false,
                    shouldFreezeNonEssential = false,
                    reason = "学习时段空转未起手已满 ${idleMin}m（≥${idleThresh}m）：触发 1 阶全屏强接管",
                )
            } else {
                EscalationDecision(
                    stage = EscalationStage.NONE,
                    shouldLaunchTakeover = false,
                    shouldUseShizukuAmStart = false,
                    shouldVibrateAndTts = false,
                    shouldFreezeNonEssential = false,
                    reason = "距主动接管阈值还余 ${(idleThresh - idleMin).coerceAtLeast(0)}m",
                )
            }
        }

        val sinceStage1Min = ((ctx.nowWallMs - ctx.stage1FiredWallMs).coerceAtLeast(0L) / 60_000L).toInt()
        if (sinceStage1Min >= s3Delay) {
            return EscalationDecision(
                stage = EscalationStage.STAGE_3_SHIZUKU_FREEZE,
                shouldLaunchTakeover = true,
                shouldUseShizukuAmStart = true,
                shouldVibrateAndTts = true,
                shouldFreezeNonEssential = true,
                reason = "1阶接管已过去 ${sinceStage1Min}m（≥${s3Delay}m）仍未破冰：执行 3 阶冻结清场并重拉接管台",
            )
        }
        if (sinceStage1Min >= s2Delay || (ctx.ignoredOrScreenOff && sinceStage1Min >= 1)) {
            return EscalationDecision(
                stage = EscalationStage.STAGE_2_AUDIO_VIBRATE,
                shouldLaunchTakeover = true,
                shouldUseShizukuAmStart = true,
                shouldVibrateAndTts = true,
                shouldFreezeNonEssential = false,
                reason = "1阶接管未响应（${sinceStage1Min}m）：触发 2 阶渐强震动 + 语音点名",
            )
        }
        return EscalationDecision(
            stage = EscalationStage.STAGE_1_TAKEOVER,
            shouldLaunchTakeover = false,
            shouldUseShizukuAmStart = false,
            shouldVibrateAndTts = false,
            shouldFreezeNonEssential = false,
            reason = "1阶强接管维持中（等待回应）",
        )
    }

    fun armStillWorkingCheck(
        anchorTask: String,
        nowWallMs: Long = System.currentTimeMillis(),
    ): StillWorkingCheckState = StillWorkingCheckState(
        armedAtWallMs = nowWallMs,
        dueAtWallMs = nowWallMs + STILL_WORKING_CHECK_DELAY_MIN * 60_000L,
        anchorTask = anchorTask.trim().ifBlank { "当前最小物理动作" },
        completed = false,
    )

    fun isStillWorkingCheckDue(
        state: StillWorkingCheckState?,
        nowWallMs: Long = System.currentTimeMillis(),
    ): Boolean = state != null && !state.completed && nowWallMs >= state.dueAtWallMs

    fun encodeStillWorkingState(state: StillWorkingCheckState?): String {
        if (state == null) return ""
        return AnchorJson.encode(
            linkedMapOf(
                "armedAtWallMs" to state.armedAtWallMs,
                "dueAtWallMs" to state.dueAtWallMs,
                "anchorTask" to state.anchorTask,
                "completed" to state.completed,
            ),
        )
    }

    fun decodeStillWorkingState(json: String): StillWorkingCheckState? {
        if (json.isBlank()) return null
        val m = runCatching { AnchorJson.parse(json) as? Map<*, *> }.getOrNull() ?: return null
        val armed = (m["armedAtWallMs"] as? Number)?.toLong() ?: return null
        val due = (m["dueAtWallMs"] as? Number)?.toLong() ?: return null
        return StillWorkingCheckState(
            armedAtWallMs = armed,
            dueAtWallMs = due,
            anchorTask = m["anchorTask"]?.toString().orEmpty(),
            completed = (m["completed"] as? Boolean) ?: false,
        )
    }

    fun generateDeskCodeToken(seed: Long = System.currentTimeMillis()): String {
        var acc = kotlin.math.abs(seed * 2862933555777941757L + 3037000493L)
        val chars = CharArray(4) { i ->
            val idx = ((acc ushr (i * 5)) % TOKEN_ALPHABET.length).toInt().let { if (it < 0) -it else it }
            acc = acc * 6364136223846793005L + 1L
            TOKEN_ALPHABET[idx]
        }
        return "DK-${String(chars)}"
    }

    fun verifyNfcUnlock(config: DeskAnchorConfig, scannedUidHex: String): DeskUnlockResult {
        val bound = config.boundNfcUidHex.trim().uppercase()
        val scanned = scannedUidHex.trim().uppercase()
        if (bound.isEmpty()) {
            return DeskUnlockResult(false, 0, "尚未绑定书桌 NFC 标签，请先在「防线」页贴近绑定。")
        }
        if (scanned.isEmpty() || scanned != bound) {
            return DeskUnlockResult(false, 0, "NFC 标签 UID 不匹配（期待 $bound，实际 $scanned）。")
        }
        return DeskUnlockResult(true, DESK_START_BONUS_MIN, "物理书桌 NFC 打卡成功！破冰门禁已解锁，奖励 +${DESK_START_BONUS_MIN}m 存款")
    }

    fun verifyDeskCodeAndPhoto(
        config: DeskAnchorConfig,
        typedCode: String,
        hasFreshPhoto: Boolean,
    ): DeskUnlockResult {
        val expected = config.deskCodeToken.trim().uppercase()
        val input = typedCode.trim().uppercase()
        if (expected.isEmpty()) {
            return DeskUnlockResult(false, 0, "尚未生成书桌视觉码，请先在「防线」页生成桌面码。")
        }
        if (input != expected && !hasFreshPhoto) {
            return DeskUnlockResult(false, 0, "请输入书桌码（$expected）或附拍 1 张近 20m 桌面翻书照片解锁。")
        }
        val mode = if (input == expected) "书桌验证码核对" else "桌面翻书现拍图核验"
        return DeskUnlockResult(true, DESK_START_BONUS_MIN, "$mode 成功！破冰门禁已解锁，奖励 +${DESK_START_BONUS_MIN}m 存款")
    }

    fun buildShizukuAmStartTakeoverCmd(
        ownPackage: String,
        activityClass: String,
        stageLevel: Int,
    ): String {
        val pkg = ownPackage.trim()
        val cls = activityClass.trim()
        require(VALID_PKG_CLASS_RE.matches(pkg)) { "Invalid package: $pkg" }
        require(VALID_PKG_CLASS_RE.matches(cls)) { "Invalid activity class: $cls" }
        val safeStage = stageLevel.coerceIn(1, 3)
        return "am start --user 0 -n $pkg/$cls --ei escalation_stage $safeStage -f 0x10008000"
    }
}
