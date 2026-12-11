package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * Pure 6-item stability & auto-start readiness evaluator for iQOO 12 / OriginOS + BrainOS dual-device keep-alive.
 */
data class StabilityCheckInput(
    val batteryOptimizationIgnored: Boolean,
    val exactAlarmGranted: Boolean,
    val guardianServiceRunning: Boolean,
    val a11yAlive: Boolean,
    val a11yOfflineSelfHealReady: Boolean,
    val sseOrRecentPcSyncOk: Boolean,
)

data class StabilityCheckItem(
    val key: String,
    val label: String,
    val ok: Boolean,
    val fixHint: String,
)

data class StabilityHealthReport(
    val readyCount: Int,
    val totalCount: Int,
    val scorePct: Int,
    val statusLabel: String,
    val items: List<StabilityCheckItem>,
)

object StabilityHealthEngine {
    fun evaluate(input: StabilityCheckInput): StabilityHealthReport {
        val items = listOf(
            StabilityCheckItem(
                key = "battery",
                label = "电池白名单",
                ok = input.batteryOptimizationIgnored,
                fixHint = "点「忽略电池优化」豁免休眠查杀",
            ),
            StabilityCheckItem(
                key = "exact_alarm",
                label = "精确闹钟",
                ok = input.exactAlarmGranted,
                fixHint = "开启闹钟与提醒权限保证准点复活与复冻",
            ),
            StabilityCheckItem(
                key = "guardian",
                label = "前台守卫",
                ok = input.guardianServiceRunning,
                fixHint = "守卫服务未在跑，点桌面进 App 或触发复活",
            ),
            StabilityCheckItem(
                key = "a11y",
                label = "无障碍内核",
                ok = input.a11yAlive,
                fixHint = "无障碍已掉线，可点一键软重启救回",
            ),
            StabilityCheckItem(
                key = "offline_heal",
                label = "离线自愈权",
                ok = input.a11yOfflineSelfHealReady,
                fixHint = "连 1 次 Shizuku 固化全权防杀命令",
            ),
            StabilityCheckItem(
                key = "pc_sse",
                label = "PC长连SSE",
                ok = input.sseOrRecentPcSyncOk,
                fixHint = "检查配对 Token / 网络或确认 PC :8765 在线",
            ),
        )
        val total = items.size
        val ready = items.count { it.ok }
        val pct = if (total > 0) (ready * 100) / total else 0
        val label = when {
            ready == total -> "全项稳固就绪"
            ready >= 4 -> "基础稳固（待补 ${total - ready} 项）"
            else -> "高风险易被杀（缺 ${total - ready} 项）"
        }
        return StabilityHealthReport(
            readyCount = ready,
            totalCount = total,
            scorePct = pct,
            statusLabel = label,
            items = items,
        )
    }
}
