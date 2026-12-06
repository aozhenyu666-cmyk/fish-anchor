package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

enum class GeminiLiveHealth(val label: String, val isHealthy: Boolean) {
    LIVE_ACTIVE("疑似正在 Gemini Live 对话中", true),
    READY("Gemini Live 就绪可用", true),
    NETWORK_BLOCKED("宿主已装 · 代理链路未通", false),
    SUSPENDED_WARNING("宿主被冻结或停用", false),
    NOT_INSTALLED("未安装 Gemini / Google 宿主", false),
}

data class PackageProbeInfo(
    val pkg: String,
    val label: String,
    val installed: Boolean,
    val enabled: Boolean,
    val suspended: Boolean,
    val versionName: String,
    val constitutionallyProtected: Boolean,
)

data class GeminiUsageSnapshot(
    val todayMin: Int,
    val todayLaunches: Int,
    val lastActiveWallMs: Long,
    val lastSessionMin: Int,
    val activeWithin5Min: Boolean,
    val recent7dMin: Int,
)

data class GeminiLiveReport(
    val health: GeminiLiveHealth,
    val headline: String,
    val detailHint: String,
    val bardInfo: PackageProbeInfo,
    val googleHostInfo: PackageProbeInfo,
    val gmsInfo: PackageProbeInfo,
    val hasNetwork: Boolean,
    val vpnActive: Boolean,
    val reachabilityOk: Boolean?,
    val reachabilityLatencyMs: Int?,
    val reachabilityNote: String,
    val audioInComm: Boolean,
    val usageAccessGranted: Boolean,
    val usage: GeminiUsageSnapshot,
    val clipboardHasDirective: Boolean,
    val clipboardHasBrief: Boolean,
)

/**
 * Pure JVM-testable Gemini Live telemetry extractor and health matrix evaluator.
 */
object GeminiLiveDetector {
    private val GEMINI_SESSION_PACKAGES: Set<String> = setOf(
        ProtectedAppPolicy.GEMINI_PACKAGE,
        ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE,
    )

    fun extractGeminiUsageSnapshot(
        events: List<RawUsageEvent>,
        nowWall: Long,
        dayStartWall: Long,
        recent7dMin: Int = 0,
    ): GeminiUsageSnapshot {
        val sorted = events.filter { it.timestampWall in 1L..nowWall }.sortedBy { it.timestampWall }
        var activePkg = ""
        var activeStart = 0L
        var totalSec = 0L
        var launches = 0
        var lastActiveWall = 0L
        var lastSessionSec = 0L

        fun closeSession(endWall: Long) {
            if (activePkg.isEmpty() || activeStart <= 0L) {
                activePkg = ""
                activeStart = 0L
                return
            }
            if (activePkg in GEMINI_SESSION_PACKAGES) {
                val s = maxOf(activeStart, dayStartWall)
                val e = minOf(endWall, nowWall)
                if (e > s) {
                    val durSec = ((e - s) / 1000L).coerceAtMost(4 * 3600L)
                    if (durSec > 0L) {
                        totalSec += durSec
                        lastActiveWall = maxOf(lastActiveWall, s + durSec * 1000L)
                        lastSessionSec = durSec
                    }
                }
            }
            activePkg = ""
            activeStart = 0L
        }

        for (ev in sorted) {
            when (ev.type) {
                RawUsageEvent.TYPE_RESUMED -> {
                    if (ev.pkg != activePkg) {
                        closeSession(ev.timestampWall)
                        activePkg = ev.pkg
                        activeStart = ev.timestampWall
                        if (ev.timestampWall >= dayStartWall && ev.pkg in GEMINI_SESSION_PACKAGES) {
                            launches++
                            lastActiveWall = maxOf(lastActiveWall, ev.timestampWall)
                        }
                    }
                }
                RawUsageEvent.TYPE_PAUSED -> {
                    if (ev.pkg == activePkg) closeSession(ev.timestampWall)
                }
                RawUsageEvent.TYPE_SCREEN_NON_INTERACTIVE,
                RawUsageEvent.TYPE_KEYGUARD_SHOWN -> closeSession(ev.timestampWall)
            }
        }
        closeSession(nowWall)

        val within5Min = lastActiveWall > 0L && (nowWall - lastActiveWall) <= 5 * 60_000L
        val totalMin = (totalSec / 60L).toInt()
        val lastMin = if (lastSessionSec > 0L) ((lastSessionSec + 59L) / 60L).toInt().coerceAtLeast(1) else 0
        return GeminiUsageSnapshot(
            todayMin = totalMin,
            todayLaunches = launches,
            lastActiveWallMs = lastActiveWall,
            lastSessionMin = lastMin,
            activeWithin5Min = within5Min,
            recent7dMin = maxOf(recent7dMin, totalMin),
        )
    }

    fun evaluateHealth(
        bard: PackageProbeInfo,
        googleHost: PackageProbeInfo,
        gms: PackageProbeInfo,
        hasNetwork: Boolean,
        vpnActive: Boolean,
        reachabilityOk: Boolean?,
        audioInComm: Boolean,
        usage: GeminiUsageSnapshot,
    ): Pair<GeminiLiveHealth, String> {
        val anyMainInstalled = bard.installed || googleHost.installed
        if (!anyMainInstalled) {
            return GeminiLiveHealth.NOT_INSTALLED to
                "未检测到 Gemini 或 Google 应用，请先安装并确保已授予宪法保护白名单。"
        }
        if (bard.suspended || googleHost.suspended || (bard.installed && !bard.enabled) || (googleHost.installed && !googleHost.enabled)) {
            return GeminiLiveHealth.SUSPENDED_WARNING to
                "检测到 Gemini 或 Google 宿主被冻结/停用！请立即点击下方「紧急解冻 Gemini 宿主」恢复。"
        }
        if (!hasNetwork) {
            return GeminiLiveHealth.NETWORK_BLOCKED to
                "当前设备无可用网络连接，Gemini Live 语音链路暂不可用。"
        }
        if (reachabilityOk == false) {
            val vpnHint = if (vpnActive) "（VPN 已开启但节点暂未连上 Google API，建议切节点后重测）" else "（未检测到系统代理/VPN，请先开启代理）"
            return GeminiLiveHealth.NETWORK_BLOCKED to
                "宿主运行正常，但 Google Gemini 接口探测超时$vpnHint。"
        }
        if ((usage.activeWithin5Min && audioInComm) || (usage.activeWithin5Min && usage.todayLaunches > 0 && reachabilityOk == true && audioInComm)) {
            return GeminiLiveHealth.LIVE_ACTIVE to
                "近 5 分钟内刚使用过 Gemini 且语音通道正处于通话/Live 模式。"
        }
        if (usage.activeWithin5Min) {
            val netOkNote = if (reachabilityOk == true) "链路畅通" else "网络在线"
            return GeminiLiveHealth.READY to
                "近 5 分钟内活跃过 Gemini（$netOkNote）；如需语音对讲可在 Gemini 右下角点 Live 图标。"
        }
        val extra = when {
            reachabilityOk == true && !gms.installed -> "（链路畅通；未装 Play 服务可能影响部分语音入口）"
            reachabilityOk == true -> "（代理直连验证通过，随时可带今日账本一键呼起）"
            vpnActive -> "（代理已挂载，正在等待实时连通验证或随时可呼起）"
            else -> "（宿主正常，若国内直连卡顿请确认代理规则覆盖 Google/Gemini）"
        }
        return GeminiLiveHealth.READY to "Gemini 宿主完整且受宪法保护，点击主按钮即可带最新账本启动$extra。"
    }
}
