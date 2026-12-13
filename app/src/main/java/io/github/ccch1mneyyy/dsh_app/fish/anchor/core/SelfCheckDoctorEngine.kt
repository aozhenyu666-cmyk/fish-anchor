package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class CheckSeverity(val tag: String) {
    PASS("PASS"),
    WARN("WARN"),
    FAIL("FAIL"),
}

data class SelfCheckItem(
    val id: String,
    val title: String,
    val severity: CheckSeverity,
    val summary: String,
    val fixHint: String = "",
)

data class SelfCheckSnapshot(
    val versionName: String,
    val versionCode: Long,
    val nowWallMs: Long,
    val dayPhase: DayPhase,
    val wartimeOverrideActive: Boolean,
    val lockDecision: DefensiveLockDecision,
    val a11yEnabled: Boolean,
    val watchdogAlive: Boolean,
    val a11yGuardSwitchOn: Boolean,
    val frontPackage: String,
    val detectedImeCount: Int,
    val detectedOrganPackages: List<String>,
    val leakedThirdPartyOrganPackages: List<String>,
    val shizukuReady: Boolean,
    val shizukuStatus: String,
    val notifListenerGranted: Boolean,
    val notifListenerConnected: Boolean,
    val rawGeminiNotifications: List<String>,
    val liveTruthVerdict: LiveTruthVerdict,
    val guidedVisionState: GuidedVisionButtonState,
    val apiConfigured: Boolean,
    val apiModel: String,
    val apiProbeOk: Boolean?,
    val apiProbeNote: String,
    val overlayReady: Boolean,
    val exactAlarmReady: Boolean,
    val batteryIgnored: Boolean,
    val escalationStageLevel: Int,
    val idleMinutes: Int,
    val fastTestEnabled: Boolean,
    val corruptedAnchorDetected: Boolean,
    val corruptedContractDetected: Boolean,
    val pinnedFocusAnchor: String,
    val safBound: Boolean,
    val obsidianSyncStatus: String,
    val mediaPermissionState: String = "unknown",
    val pcBridgeReachable: Boolean = false,
    val geminiTextQuotaSummary: String = "",
    val schedulerNudgesToday: Int = 0,
    val schedulerDailyCap: Int = 6,
    val lastGovernorSkipNote: String = "",
)

data class SelfCheckReport(
    val versionName: String,
    val generatedAtLabel: String,
    val passCount: Int,
    val warnCount: Int,
    val failCount: Int,
    val items: List<SelfCheckItem>,
    val markdownReport: String,
)

/**
 * Pure JVM Self-Check Diagnostic Engine (V13.1 Doctor):
 * Audits all 9 runtime subsystems and produces an actionable PASS/WARN/FAIL Markdown report
 * so upgrades verify themselves instead of relying on guesswork.
 */
object SelfCheckDoctorEngine {
    fun evaluate(s: SelfCheckSnapshot): SelfCheckReport {
        val items = ArrayList<SelfCheckItem>()
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Shanghai")
        }
        val tsLabel = fmt.format(Date(s.nowWallMs))

        // 1. Version & Build Identity
        val vOk = listOf("26.", "25.", "24.", "23.", "22.", "21.", "20.", "19.", "18.", "13.")
            .any { s.versionName.startsWith(it) }
        items += SelfCheckItem(
            id = "version",
            title = "1. 版本与构建身份",
            severity = if (vOk) CheckSeverity.PASS else CheckSeverity.WARN,
            summary = "当前运行 ${s.versionName} (code=${s.versionCode})",
            fixHint = if (vOk) "" else "请前往 GitHub Releases 获取最新 v26.9.0 APK。",
        )

        // 2. Clock / DayPhase / Why Lock IS or IS NOT active right now
        val lockSev = if (s.lockDecision.shouldKeepLocked || s.wartimeOverrideActive) CheckSeverity.PASS else CheckSeverity.WARN
        val warTag = if (s.wartimeOverrideActive) "战时强锁已开启" else "战时强锁未开"
        items += SelfCheckItem(
            id = "lock_clock",
            title = "2. 时区相位与当前锁机真相",
            severity = lockSev,
            summary = "相位=${s.dayPhase.label} | $warTag | 当前锁=${if (s.lockDecision.shouldKeepLocked) "ON" else "OFF"} (${s.lockDecision.reason})",
            fixHint = if (s.lockDecision.shouldKeepLocked) "" else "当前处于休息/封账窗口故默认退防；想在晚间立即测试强锁与升级，请点顶部「战时强锁」。",
        )

        // 3. Gemini Live 6-Way Hardware Cross-Truth vs Ghost Notification
        val liveSev = when {
            s.liveTruthVerdict.ghostNotificationSuspected -> CheckSeverity.FAIL
            !s.notifListenerGranted -> CheckSeverity.WARN
            else -> CheckSeverity.PASS
        }
        val rawNotifNote = if (s.rawGeminiNotifications.isEmpty()) "无通知" else s.rawGeminiNotifications.joinToString(" ; ")
        items += SelfCheckItem(
            id = "gemini_live_truth",
            title = "3. Gemini Live 硬件交叉裁决（防幽灵通知）",
            severity = liveSev,
            summary = "终判Live=${if (s.liveTruthVerdict.liveOnline) "在线" else "离线"} | 视界=${s.guidedVisionState.name} | 幽灵嫌疑=${s.liveTruthVerdict.ghostNotificationSuspected} | ${s.liveTruthVerdict.diagnosticReason} | 原始通知=[$rawNotifNote]",
            fixHint = if (s.liveTruthVerdict.ghostNotificationSuspected) {
                "检测到状态栏通知/FGS 残留但麦屏硬件已停；V13.1 裁决器已自动拦截其假在线状态。如仍异常请贴入本段原始通知供微调。"
            } else if (!s.notifListenerGranted) {
                "请先授予通知读取权限以监听 MediaSession 与 Live 通道。"
            } else "",
        )

        // 4. Accessibility Watchdog & Tier 0 Organ Hygiene
        val a11ySev = when {
            !s.a11yEnabled || !s.a11yGuardSwitchOn -> CheckSeverity.FAIL
            !s.watchdogAlive || s.leakedThirdPartyOrganPackages.isNotEmpty() -> CheckSeverity.WARN
            else -> CheckSeverity.PASS
        }
        val leakNote = if (s.leakedThirdPartyOrganPackages.isEmpty()) "0 泄漏" else "疑似过度免疫:${s.leakedThirdPartyOrganPackages.joinToString(",")}"
        items += SelfCheckItem(
            id = "a11y_organs",
            title = "4. 无障碍巡检与第 0 层器官卫生",
            severity = a11ySev,
            summary = "无障碍=${if (s.a11yEnabled) "开" else "关"} | 2s巡检=${if (s.watchdogAlive) "活" else "停"} | 前台=${s.frontPackage.ifBlank { "未知" }} | 输入法=${s.detectedImeCount} | 器官=${s.detectedOrganPackages.size} ($leakNote)",
            fixHint = if (!s.a11yEnabled) "去系统无障碍重新开启语锚服务。" else if (s.leakedThirdPartyOrganPackages.isNotEmpty()) "V13.1 已限定仅 FLAG_SYSTEM 组件免锁，请重启无障碍刷新。" else "",
        )

        // 5. Shizuku Kernel & Tier 3 Blacklist
        items += SelfCheckItem(
            id = "shizuku",
            title = "5. Shizuku 内核冻结与 appops 探测",
            severity = if (s.shizukuReady) CheckSeverity.PASS else CheckSeverity.WARN,
            summary = "Shizuku=${if (s.shizukuReady) "在线" else "离线"} (${s.shizukuStatus})",
            fixHint = if (s.shizukuReady) "" else "打开 Shizuku 激活并授权语锚，解锁应用灰显冻结与 appops 内核防幽灵探测。",
        )

        // 6. Built-in AI API Brain
        val apiSev = when {
            !s.apiConfigured -> CheckSeverity.WARN
            s.apiProbeOk == false -> CheckSeverity.FAIL
            else -> CheckSeverity.PASS
        }
        items += SelfCheckItem(
            id = "api_brain",
            title = "6. 内置 AI 调度主脑 API 连通",
            severity = apiSev,
            summary = if (s.apiConfigured) "模型=${s.apiModel} | 状态=${s.apiProbeNote}" else "未配置 API Key（目前仅依赖外接 Gemini / 离线正则）",
            fixHint = if (!s.apiConfigured || s.apiProbeOk == false) "去底部「AI脑」点右上角「API 配置 → 保存并实测连通」，彻底告别纯复制粘贴。" else "",
        )

        // 7. Proactivity & Wakeup Permissions Chain
        val allWakeReady = s.overlayReady && s.exactAlarmReady && s.batteryIgnored
        items += SelfCheckItem(
            id = "proactivity",
            title = "7. 主动性唤醒与 3 阶升级链",
            severity = if (allWakeReady) CheckSeverity.PASS else CheckSeverity.FAIL,
            summary = "悬浮窗=${okTag(s.overlayReady)} | 精确闹钟=${okTag(s.exactAlarmReady)} | 电池白名单=${okTag(s.batteryIgnored)} | 升级阶=S${s.escalationStageLevel} | 空转=${s.idleMinutes}m | 快测=${if (s.fastTestEnabled) "1m" else "15m"}",
            fixHint = if (allWakeReady) "" else "请在「防线」补齐缺失权限并在 OriginOS 多任务下拉锁定语锚，否则熄屏后无法主动强拉。",
        )

        // 8. Harvester Template Pollution Audit
        val dirty = s.corruptedAnchorDetected || s.corruptedContractDetected
        items += SelfCheckItem(
            id = "harvester_hygiene",
            title = "8. 自动收割防污染体检",
            severity = if (dirty) CheckSeverity.FAIL else CheckSeverity.PASS,
            summary = "焦点=「${s.pinnedFocusAnchor.ifBlank { "空白" }}」 | 占位符自收割异常=${if (dirty) "命中并已清理" else "0"}",
            fixHint = if (dirty) "旧版剪贴板/指令占位符已自动清除，请点上方「重置焦点」或用 AI 主脑重新发令。" else "",
        )

        // 9. Obsidian 4+1 Vault Sync
        items += SelfCheckItem(
            id = "obsidian_saf",
            title = "9. Obsidian 4+1 主权金库同步",
            severity = if (s.safBound) CheckSeverity.PASS else CheckSeverity.WARN,
            summary = "SAF目录=${if (s.safBound) "已绑定" else "未绑定"} | ${s.obsidianSyncStatus}",
            fixHint = if (s.safBound) "" else "去「账本」绑定 Obsidian 的 SAF 目录，自动双写 4 份长寿主档。",
        )

        // 10. Media Permission & Stage 2 Verification Pipeline
        val mediaSev = when (s.mediaPermissionState) {
            "full" -> if (s.pcBridgeReachable || s.apiConfigured) CheckSeverity.PASS else CheckSeverity.WARN
            "partial" -> CheckSeverity.WARN
            "denied" -> CheckSeverity.FAIL
            else -> if (s.pcBridgeReachable || s.apiConfigured) CheckSeverity.PASS else CheckSeverity.WARN
        }
        items += SelfCheckItem(
            id = "media_verify_pipeline",
            title = "10. 截图直抓权限与 Stage 2 裁判链路",
            severity = mediaSev,
            summary = "相册权限=${s.mediaPermissionState} | PC裁判=${if (s.pcBridgeReachable) "在线" else "离线"} | 手机API=${if (s.apiConfigured) "已配" else "未配"}",
            fixHint = when {
                s.mediaPermissionState == "denied" -> "未授相册读取权：无法抓近20m截图，请点「一键补全权限」或使用「相册直选(免权限)」。"
                s.mediaPermissionState == "partial" -> "Android 14/15 仅授「部分照片」：请去系统权限改为「全部允许」，或直接用「相册直选(免权限)」。"
                !s.pcBridgeReachable && !s.apiConfigured -> "PC 冷裁判与手机 API 均未连通，当前仅走本机离线兜底。"
                else -> ""
            },
        )

        // 11. Gemini Live-vs-Text Quota & Global Dispatch Governor
        items += SelfCheckItem(
            id = "gemini_quota_and_scheduler",
            title = "11. Gemini Live/文字配额与全局调度总闸",
            severity = if (s.schedulerNudgesToday > s.schedulerDailyCap) CheckSeverity.WARN else CheckSeverity.PASS,
            summary = "${s.geminiTextQuotaSummary.ifBlank { "Live→文字配额守卫已启用" }} | 今日主动调度=${s.schedulerNudgesToday}/${s.schedulerDailyCap} | ${s.lastGovernorSkipNote.ifBlank { "冷却队列正常" }}",
            fixHint = if (s.schedulerNudgesToday > s.schedulerDailyCap) "主动触发次数偏高，建议在「防线」点「静音 2h」。" else "",
        )

        val passCnt = items.count { it.severity == CheckSeverity.PASS }
        val warnCnt = items.count { it.severity == CheckSeverity.WARN }
        val failCnt = items.count { it.severity == CheckSeverity.FAIL }

        val md = buildString {
            appendLine("# 语锚全链路真机自检体检报告 ($tsLabel)")
            appendLine("- **版本**：`${s.versionName}` (`${s.versionCode}`) ｜ **结果**：`PASS $passCnt` / `WARN $warnCnt` / `FAIL $failCnt`")
            appendLine()
            items.forEach { item ->
                appendLine("### [${item.severity.tag}] ${item.title}")
                appendLine("- 实测：${item.summary}")
                if (item.fixHint.isNotBlank()) {
                    appendLine("- 处置：${item.fixHint}")
                }
            }
        }.trim()

        return SelfCheckReport(
            versionName = s.versionName,
            generatedAtLabel = tsLabel,
            passCount = passCnt,
            warnCount = warnCnt,
            failCount = failCnt,
            items = items,
            markdownReport = md,
        )
    }

    private fun okTag(ok: Boolean): String = if (ok) "OK" else "MISS"
}
