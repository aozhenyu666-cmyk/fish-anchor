package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

data class BreakPurposeValidation(
    val allowed: Boolean,
    val reason: String,
)

data class BreakWithdrawalCheck(
    val allowed: Boolean,
    val grantedMin: Int,
    val remainingBankMin: Int,
    val reason: String,
)

data class BreakHopAudit(
    val violated: Boolean,
    val switchCount: Int,
    val unexpectedPkgs: List<String>,
    val penaltyMin: Int,
    val reason: String,
)

/**
 * Pure JVM-testable Phone Break-Time Bank, Single-App Purpose Gate, and Anti-Hopping Auditor:
 * - Break minutes are earned by completing 15/20m micro-blocks (+5m), 45m structured sessions (+15m),
 *   and verified proactive thinking popups (+3m), capped at 120m.
 * - Withdrawing break time requires specifying ONE entertainment app + a concrete purpose (>= 6 chars,
 *   no vague filler like "随便看看" / "刷视频").
 * - Switching to other blacklisted apps or hopping across apps (> maxAllowedSwitches) during a declared
 *   break triggers a bank deduction penalty (-5m).
 */
object BreakBankPolicy {
    const val MAX_BANK_CAP_MIN = 120
    const val REWARD_MICRO_15_20_MIN = 5
    const val REWARD_SESSION_45_MIN = 15
    const val REWARD_POPUP_THINK_MIN = 3
    const val MIN_WITHDRAW_MIN = 5
    const val MICRO_WITHDRAW_MIN = 3
    const val HOP_PENALTY_MIN = 5

    private val STRIP_RE = Regex("[\\s\\p{Punct}，。！？、；：“”‘’（）【】]+")
    private val VAGUE_PURPOSES = setOf(
        "随便看看", "随便刷刷", "刷一会", "玩一会", "放松一下", "看视频", "刷视频",
        "休息一下", "无聊", "摸鱼", "刷抖音", "看b站", "看B站", "刷小红书", "打游戏",
        "看看手机", "随便逛逛", "解解闷", "看会儿", "玩会儿",
    )

    fun earnMinutes(
        currentBalance: Int,
        earnedMin: Int,
        capMin: Int = MAX_BANK_CAP_MIN,
    ): Int = (currentBalance.coerceAtLeast(0) + earnedMin.coerceAtLeast(0)).coerceAtMost(capMin.coerceAtLeast(1))

    fun deductMinutes(currentBalance: Int, deductMin: Int): Int =
        (currentBalance.coerceAtLeast(0) - deductMin.coerceAtLeast(0)).coerceAtLeast(0)

    fun validateEntertainmentDeclaration(targetPkg: String, rawPurpose: String): BreakPurposeValidation {
        if (targetPkg.trim().isEmpty()) {
            return BreakPurposeValidation(false, "必须指定唯一 1 个娱乐 App（禁止笼统解冻全部黑名单）。")
        }
        val raw = rawPurpose.trim()
        val norm = STRIP_RE.replace(raw, "")
        if (norm.length < 6) {
            return BreakPurposeValidation(
                false,
                "娱乐目的过短（${norm.length}/6 字）：请写清具体看什么或玩几局（如“看1集历史纪录片”或“打1局排位”）。",
            )
        }
        if (norm in VAGUE_PURPOSES || norm.lowercase() in VAGUE_PURPOSES) {
            return BreakPurposeValidation(
                false,
                "禁止用「$norm」这类模糊套话放风：必须明确具体内容、集数或局数。",
            )
        }
        return BreakPurposeValidation(true, "单 App 放风申报核验通过")
    }

    fun evaluateWithdrawal(
        currentBalance: Int,
        requestedMin: Int,
        maxSingleBreakMin: Int,
        targetPkg: String,
        rawPurpose: String,
    ): BreakWithdrawalCheck {
        val purposeCheck = validateEntertainmentDeclaration(targetPkg, rawPurpose)
        if (!purposeCheck.allowed) {
            return BreakWithdrawalCheck(false, 0, currentBalance.coerceAtLeast(0), purposeCheck.reason)
        }
        val safeBal = currentBalance.coerceAtLeast(0)
        if (safeBal < MIN_WITHDRAW_MIN) {
            return BreakWithdrawalCheck(
                allowed = false,
                grantedMin = 0,
                remainingBankMin = safeBal,
                reason = "放风存款仅 ${safeBal}m（满 ${MIN_WITHDRAW_MIN}m 起兑），请先完成 15m/45m 专注块积累存款。",
            )
        }
        val maxHard = minOf(safeBal, maxSingleBreakMin.coerceIn(MIN_WITHDRAW_MIN, 45))
        val granted = requestedMin.coerceIn(MIN_WITHDRAW_MIN, maxHard)
        val remaining = (safeBal - granted).coerceAtLeast(0)
        return BreakWithdrawalCheck(
            allowed = true,
            grantedMin = granted,
            remainingBankMin = remaining,
            reason = "已从放风存款支取 ${granted}m（余 ${remaining}m）",
        )
    }

    fun auditBreakAppHopping(
        events: List<RawUsageEvent>,
        breakStartWall: Long,
        nowWall: Long,
        declaredPkg: String,
        blacklistPkgs: Collection<String>,
        ownPackage: String = ProtectedAppPolicy.OWN_PACKAGE,
        maxAllowedSwitches: Int = 5,
    ): BreakHopAudit {
        if (declaredPkg.isBlank() || nowWall <= breakStartWall) {
            return BreakHopAudit(false, 0, emptyList(), 0, "无活跃单App放风声明")
        }
        val blacklistSet = blacklistPkgs.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val resEvents = events
            .filter { it.type == RawUsageEvent.TYPE_RESUMED && it.timestampWall in breakStartWall..nowWall }
            .sortedBy { it.timestampWall }

        var lastPkg = ""
        var switchCount = 0
        val unexpected = LinkedHashSet<String>()
        for (ev in resEvents) {
            val pkg = ev.pkg.trim()
            if (pkg.isEmpty() || pkg == ownPackage || pkg == "com.android.systemui" || isLauncherLike(pkg)) continue
            if (pkg != lastPkg) {
                if (lastPkg.isNotEmpty()) switchCount++
                lastPkg = pkg
            }
            if (pkg != declaredPkg && pkg in blacklistSet) {
                unexpected.add(pkg)
            }
        }
        if (unexpected.isNotEmpty()) {
            val listStr = unexpected.joinToString(", ") { it.substringAfterLast('.') }
            return BreakHopAudit(
                violated = true,
                switchCount = switchCount,
                unexpectedPkgs = unexpected.toList(),
                penaltyMin = HOP_PENALTY_MIN,
                reason = "申报使用「${declaredPkg.substringAfterLast('.')}」，却打开未报备黑名单($listStr)，扣减放风存款 ${HOP_PENALTY_MIN}m。",
            )
        }
        if (switchCount > maxAllowedSwitches) {
            return BreakHopAudit(
                violated = true,
                switchCount = switchCount,
                unexpectedPkgs = emptyList(),
                penaltyMin = HOP_PENALTY_MIN,
                reason = "放风期间频繁来回切屏（$switchCount 次，上限 $maxAllowedSwitches 次），扣减放风存款 ${HOP_PENALTY_MIN}m。",
            )
        }
        return BreakHopAudit(false, switchCount, emptyList(), 0, "单App守规（切屏 $switchCount 次）")
    }

    private fun isLauncherLike(pkg: String): Boolean {
        val low = pkg.lowercase()
        return low.contains("launcher") || low.endsWith(".home") || low.contains("trebuchet")
    }
}
