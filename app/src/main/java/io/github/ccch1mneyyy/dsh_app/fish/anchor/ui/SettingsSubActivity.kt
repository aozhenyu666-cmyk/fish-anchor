package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y.GeminiLauncher
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ApiProviderPresets
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DepartmentId
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DynamicModalSpec
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCheckMode
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MaintenanceWindowPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ModalOption
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PackageFreezePolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TimeWindowRange
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.AnchorStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.CalibrationTarget
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.CoordinateCalibratorOverlay
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorDeviceAdminReceiver
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorKeeperService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorNotifListenerService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.DailyUsageStatsCollector
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.DeviceAuthorityController
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GovernanceBrainExecutor
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.JudgeApiClient
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.KeepAliveWatchdog
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LiveSignalEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.OemAutoStartHelper
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.ShizukuFreezeController
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Multi-level sub-page host for infrequently changed controls & detailed ledgers,
 * keeping `MainActivity` clutter-free.
 */
class SettingsSubActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var bodyLayout: LinearLayout
    private var page: String = PAGE_APPS
    private var renderedOnce: Boolean = false
    private var showEscalationSection: Boolean = false
    private var showKeyPlain: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AnchorStore.init(this)
        page = intent?.getStringExtra(EXTRA_PAGE).orEmpty().ifBlank { PAGE_APPS }

        val dark = ClaudeTheme.isDark(this)
        ClaudeTheme.applyEdgeBars(window, dark)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ClaudeTheme.bgColor(dark))
        }
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(10))
        }
        topBar.addView(
            ClaudeTheme.makeStoneButton(this, dark, "← 控制中心").apply {
                setPadding(dp(12), dp(6), dp(12), dp(6))
                setOnClickListener { finish() }
            },
        )
        val pageTitle = when (page) {
            PAGE_APPS -> "锁机与三层应用管控"
            PAGE_RHYTHM -> "节律与放风绿洲"
            PAGE_JUDGE_API -> "双重验收 API 配置"
            PAGE_LEDGER -> "战绩账本与 Obsidian 导出"
            PAGE_USAGE -> "手机时长与 7 天时间损益"
            PAGE_DEPARTMENTS -> "四部门监督库"
            else -> "高级与低频工具箱"
        }
        topBar.addView(
            ClaudeTheme.makeSectionTitle(this, dark, pageTitle).apply { setPadding(dp(12), 0, 0, 0) },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        root.addView(topBar)

        val scroll = ScrollView(this).apply { isFillViewport = true }
        bodyLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(4), dp(20), dp(32))
        }
        scroll.addView(bodyLayout)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        render()
        renderedOnce = true
    }

    override fun onResume() {
        super.onResume()
        AnchorStore.ownUiResumed = true
        if (renderedOnce && page != PAGE_JUDGE_API && page != PAGE_RHYTHM) {
            render()
        }
    }

    override fun onPause() {
        AnchorStore.ownUiResumed = false
        super.onPause()
    }

    private fun currentMinuteOfDay(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    private fun render() {
        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        bodyLayout.removeAllViews()
        when (page) {
            PAGE_APPS -> renderAppsPage(dark, dp)
            PAGE_RHYTHM -> renderRhythmPage(dark, dp)
            PAGE_JUDGE_API -> renderJudgeApiPage(dark, dp)
            PAGE_LEDGER -> renderLedgerPage(dark, dp)
            PAGE_USAGE -> renderUsagePage(dark, dp)
            PAGE_DEPARTMENTS -> renderDepartmentsPage(dark, dp)
            else -> renderAdvancedPage(dark, dp)
        }
    }

    private fun addMaintenanceBanner(dark: Boolean, dp: (Int) -> Int): Boolean {
        val cfg = AnchorStore.config(this)
        val canEdit = MaintenanceWindowPolicy.canEditProtectedSettings(currentMinuteOfDay(), cfg)
        val mwStart = AnchorConfig.formatMinutesOfDay(cfg.maintenanceStartMin)
        val mwEnd = AnchorConfig.formatMinutesOfDay(cfg.maintenanceEndMin)
        val card = ClaudeTheme.makeCard(this, dark)
        if (!cfg.onboardingSealed) {
            card.addView(ClaudeTheme.makeBodyText(this, dark, "当前处于**首次配置未封印状态**，配好名单和放风段后请激活硬锁：").apply {
                setPadding(0, 0, 0, dp(8))
            })
            card.addView(ClaudeTheme.makeTerracottaButton(this, "🔒 确认配置并激活 $mwStart–$mwEnd 维护窗硬锁").apply {
                setOnClickListener {
                    AnchorStore.updateConfig(this@SettingsSubActivity) { it.copy(onboardingSealed = true) }
                    ShizukuFreezeController.freezeAll(this@SettingsSubActivity, "onboarding_seal")
                    Toast.makeText(this@SettingsSubActivity, "已封印！仅每日 $mwStart–$mwEnd 可改核心锁规", Toast.LENGTH_LONG).show()
                    render()
                }
            })
        } else if (canEdit) {
            card.addView(ClaudeTheme.makeBodyText(this, dark, "✓ **当前在每日维护窗（$mwStart–$mwEnd）内**：受保护规则可自由编辑。").apply {
                setTextColor(ClaudeTheme.okGreen())
            })
        } else {
            card.addView(ClaudeTheme.makeBodyText(this, dark, "🔒 **维护窗外硬锁中**：总开关、变砖、放风段与三层应用名单已锁定，每日 **$mwStart–$mwEnd** 开放修改。").apply {
                setTextColor(ClaudeTheme.errRed())
            })
        }
        bodyLayout.addView(card)
        return canEdit
    }

    private fun renderAppsPage(dark: Boolean, dp: (Int) -> Int) {
        val canEdit = addMaintenanceBanner(dark, dp)
        val cfg = AnchorStore.config(this)
        val mwStr = "${AnchorConfig.formatMinutesOfDay(cfg.maintenanceStartMin)}–${AnchorConfig.formatMinutesOfDay(cfg.maintenanceEndMin)}"
        val isOwner = AnchorDeviceAdminReceiver.isDeviceOwner(this)

        // Emergency reversible unlock & Device Owner exit card (always accessible!)
        val safetyCard = ClaudeTheme.makeCard(this, dark)
        safetyCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "🛡 一键解冻与权限可逆开关"))
        safetyCard.addView(
            ClaudeTheme.makeBodyText(
                this,
                dark,
                "微信、支付宝与主流浏览器默认**永久免疫不冻结**；任何时候都能在 App 内亲手解冻全部应用并解除 Device Owner。",
                13f,
            ).apply { setPadding(0, 0, 0, dp(10)) },
        )
        safetyCard.addView(
            ClaudeTheme.makeTerracottaButton(this, "🔓 一键全部解冻恢复所有软件").apply {
                setOnClickListener {
                    AlertDialog.Builder(this@SettingsSubActivity)
                        .setTitle("确认一键全部解冻？")
                        .setMessage("将退回待命态，并恢复全部受控与第三方应用正常打开。")
                        .setPositiveButton("立即解冻") { _, _ ->
                            ShizukuFreezeController.emergencyUnfreezeEverything(this@SettingsSubActivity, "settings_emergency_unfreeze") { _, msg ->
                                main.post {
                                    Toast.makeText(this@SettingsSubActivity, msg, Toast.LENGTH_LONG).show()
                                    render()
                                }
                            }
                        }
                        .setNegativeButton("取消", null)
                        .show()
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
        )
        safetyCard.addView(
            ClaudeTheme.makeStoneButton(
                this,
                dark,
                if (isOwner) "🛑 一键退出 Device Owner（恢复可卸载）" else "✓ 当前未激活 Device Owner（可随时正常卸载）",
            ).apply {
                isEnabled = isOwner
                alpha = if (isOwner) 1f else 0.65f
                setOnClickListener {
                    AlertDialog.Builder(this@SettingsSubActivity)
                        .setTitle("退出 Device Owner？")
                        .setMessage("退出后防卸载锁将被移除，本 App 将恢复可普通卸载状态；如需再启可随时通过 ADB 重绑。")
                        .setPositiveButton("确认退出") { _, _ ->
                            val (ok, detail) = AnchorDeviceAdminReceiver.clearDeviceOwner(this@SettingsSubActivity)
                            Toast.makeText(
                                this@SettingsSubActivity,
                                if (ok) "已退出 Device Owner ($detail)" else "退出失败：$detail",
                                Toast.LENGTH_LONG,
                            ).show()
                            render()
                        }
                        .setNegativeButton("取消", null)
                        .show()
                }
            },
        )
        bodyLayout.addView(safetyCard)

        // Core lock switches
        val switchCard = ClaudeTheme.makeCard(this, dark)
        switchCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "底网硬锁开关"))
        switchCard.addView(makeSwitchRow(dark, "锁机底网总开关", cfg.lockEnabled, enabled = canEdit) { on ->
            val (_, blocked) = AnchorStore.updateConfig(this) { it.copy(lockEnabled = on) }
            if (blocked) {
                Toast.makeText(this, "仅每日 $mwStr 可改", Toast.LENGTH_SHORT).show()
                render(); return@makeSwitchRow
            }
            if (on) {
                AnchorKeeperService.ensureRunning(this); KeepAliveWatchdog.schedule(this)
                ShizukuFreezeController.freezeAll(this, "switch_on")
            } else {
                KeepAliveWatchdog.cancel(this); ShizukuFreezeController.unfreezeAll(this, "switch_off")
            }
        })
        switchCard.addView(makeSwitchRow(dark, "Shizuku pm suspend 硬冻结", cfg.shizukuFreezeEnabled, enabled = canEdit) { on ->
            val (_, blocked) = AnchorStore.updateConfig(this) { it.copy(shizukuFreezeEnabled = on) }
            if (blocked) { Toast.makeText(this, "维护窗外禁止修改", Toast.LENGTH_SHORT).show(); render() }
        })
        switchCard.addView(makeSwitchRow(dark, "仅在考场/专注期间冻结软件（待命不误锁）", cfg.freezeOnlyDuringActiveSession, enabled = canEdit) { on ->
            val (_, blocked) = AnchorStore.updateConfig(this) { it.copy(freezeOnlyDuringActiveSession = on) }
            if (blocked) { Toast.makeText(this, "维护窗外禁止修改", Toast.LENGTH_SHORT).show(); render() }
        })
        switchCard.addView(makeSwitchRow(dark, "全天定时自动排班触发与失约降档 15m", cfg.autopilotScheduleEnabled, enabled = canEdit) { on ->
            val (_, blocked) = AnchorStore.updateConfig(this) { it.copy(autopilotScheduleEnabled = on) }
            if (blocked) { Toast.makeText(this, "维护窗外禁止修改", Toast.LENGTH_SHORT).show(); render() }
        })
        switchCard.addView(makeSwitchRow(dark, "彻底变砖模式（禁用桌面与工具旁路）", cfg.pureBrickMode, enabled = canEdit) { on ->
            val (_, blocked) = AnchorStore.updateConfig(this) { it.copy(pureBrickMode = on) }
            if (blocked) { Toast.makeText(this, "维护窗外禁止修改", Toast.LENGTH_SHORT).show(); render() }
        })
        switchCard.addView(makeSwitchRow(dark, "白名单全冻模式（未授权第三方 App 一律灰显）", cfg.whitelistOnlyFreezeMode, enabled = canEdit) { on ->
            val (_, blocked) = AnchorStore.updateConfig(this) { it.copy(whitelistOnlyFreezeMode = on) }
            if (blocked) { Toast.makeText(this, "维护窗外禁止修改", Toast.LENGTH_SHORT).show(); render() }
            else ShizukuFreezeController.freezeAll(this, "whitelist_mode_toggle")
        })
        switchCard.addView(makeSwitchRow(dark, "新装 / 卸载重装娱乐应用瞬间自动秒冻", cfg.autoFreezeNewInstalls, enabled = canEdit) { on ->
            val (_, blocked) = AnchorStore.updateConfig(this) { it.copy(autoFreezeNewInstalls = on) }
            if (blocked) { Toast.makeText(this, "维护窗外禁止修改", Toast.LENGTH_SHORT).show(); render() }
        })
        switchCard.addView(makeSwitchRow(dark, "Device Owner 防冲动卸载保护", cfg.deviceOwnerUninstallBlock, enabled = canEdit) { on ->
            val (_, blocked) = AnchorStore.updateConfig(this) { it.copy(deviceOwnerUninstallBlock = on) }
            if (blocked) { Toast.makeText(this, "维护窗外禁止修改", Toast.LENGTH_SHORT).show(); render() }
            else DeviceAuthorityController.syncUninstallProtection(this)
        })
        bodyLayout.addView(switchCard)

        // Device Owner / Dhizuku Authority card
        val ownerCard = ClaudeTheme.makeCard(this, dark)
        val hasDhizuku = AnchorDeviceAdminReceiver.isDhizukuInstalled(this)
        val adbCmd = AnchorDeviceAdminReceiver.adbDeviceOwnerCommand(this)
        ownerCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "最高治理权限（防卸载 / 白名单全冻）"))
        ownerCard.addView(
            ClaudeTheme.makeBodyText(
                this,
                dark,
                "当前最高权限：**${DeviceAuthorityController.authorityBadge(this)}** · Device Owner：${if (isOwner) "✓ 已激活" else "○ 未激活"} · Dhizuku：${if (hasDhizuku) "已安装" else "未安装"}\n如尚未激活防卸载，连接电脑执行一次以下命令：",
                13f,
            ).apply { setPadding(0, 0, 0, dp(8)) },
        )
        ownerCard.addView(ClaudeTheme.makeMutedText(this, dark, adbCmd, 11.5f).apply { setPadding(0, 0, 0, dp(8)) })
        ownerCard.addView(
            ClaudeTheme.makeInkButton(this, dark, "复制 ADB Device Owner 激活命令").apply {
                setOnClickListener {
                    GeminiLauncher.copyToClipboard(this@SettingsSubActivity, adbCmd, "语锚ADB命令")
                    Toast.makeText(this@SettingsSubActivity, "已复制 ADB 激活命令", Toast.LENGTH_SHORT).show()
                }
            },
        )
        bodyLayout.addView(ownerCard)

        // 3-tier app list editors
        val tierCard = ClaudeTheme.makeCard(this, dark)
        tierCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "三层应用分级管控"))
        tierCard.addView(
            ClaudeTheme.makeBodyText(
                this,
                dark,
                "• **L1 死锁黑名单**：专注期硬冻结，**永远禁止特批**\n• **L2 学习工具白名单**：专注期自由切出不弹回\n• **L3 高危灰区池**：默认冻结，仅限凭 AI 审批单包限时借用\n• **默认生活免疫**：微信 / 支付宝 / 主流浏览器默认不自动冻结（除非主动放入 L1）",
                13f,
            ).apply { setPadding(0, 0, 0, dp(10)) },
        )
        tierCard.addView(
            ClaudeTheme.makeStoneButton(this, dark, "L1 死锁黑名单（${cfg.freezeBlacklistPackages.size} 个）").apply {
                isEnabled = canEdit; alpha = if (canEdit) 1f else 0.5f
                setOnClickListener { showTierPicker("L1 死锁黑名单（绝不放行/绝不特批）", cfg.freezeBlacklistPackages, PackageFreezePolicy.DEFAULT_FREEZE_BLACKLIST) { sel ->
                    AnchorStore.updateConfig(this@SettingsSubActivity) { it.copy(freezeBlacklistPackages = sel) }
                    ShizukuFreezeController.freezeAll(this@SettingsSubActivity, "l1_updated")
                    render()
                } }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
        )
        tierCard.addView(
            ClaudeTheme.makeStoneButton(this, dark, "L2 纯工具白名单（${cfg.toolWhitelistPackages.size} 个 · 专注期自由切）").apply {
                isEnabled = canEdit; alpha = if (canEdit) 1f else 0.5f
                setOnClickListener { showTierPicker("L2 纯工具白名单（Obsidian / 刷题 / Termux）", cfg.toolWhitelistPackages, PackageFreezePolicy.DEFAULT_TOOL_WHITELIST) { sel ->
                    AnchorStore.updateConfig(this@SettingsSubActivity) { it.copy(toolWhitelistPackages = sel) }
                    ShizukuFreezeController.freezeAll(this@SettingsSubActivity, "l2_updated")
                    render()
                } }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
        )
        tierCard.addView(
            ClaudeTheme.makeStoneButton(this, dark, "L3 高危灰区池（${cfg.grayZonePackages.size} 个 · B站/闲鱼）").apply {
                isEnabled = canEdit; alpha = if (canEdit) 1f else 0.5f
                setOnClickListener { showTierPicker("L3 高危灰区池（默认冻结，需高摩擦特批）", cfg.grayZonePackages, PackageFreezePolicy.DEFAULT_GRAY_ZONE_PACKAGES) { sel ->
                    AnchorStore.updateConfig(this@SettingsSubActivity) { it.copy(grayZonePackages = sel) }
                    ShizukuFreezeController.freezeAll(this@SettingsSubActivity, "l3_updated")
                    render()
                } }
            },
        )
        bodyLayout.addView(tierCard)
    }

    private fun renderRhythmPage(dark: Boolean, dp: (Int) -> Int) {
        val canEdit = addMaintenanceBanner(dark, dp)
        val cfg = AnchorStore.config(this)

        val freeCard = ClaudeTheme.makeCard(this, dark)
        freeCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "🟢 固定放风绿洲窗（无条件合法放松）"))
        freeCard.addView(ClaudeTheme.makeMutedText(this, dark, "格式 HH:MM-HH:MM，多段逗号分隔；到点自动全解冻，结束强行复冻回 3m 黑屏：", 12.5f).apply {
            setPadding(0, 0, 0, dp(6))
        })
        val freeEdit = ClaudeTheme.makeEditText(this, dark, "12:00-13:30, 21:30-22:30").apply {
            setText(TimeWindowRange.formatList(cfg.freeWindows))
            isEnabled = canEdit; alpha = if (canEdit) 1f else 0.55f
        }
        freeCard.addView(freeEdit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        freeCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "🔴 夜间睡眠硬死锁时段（禁止任何放风）"))
        val nightEdit = ClaudeTheme.makeEditText(this, dark, "23:30-07:30").apply {
            setText(TimeWindowRange(cfg.nightHardLockStartMin, cfg.nightHardLockEndMin).format())
            isEnabled = canEdit; alpha = if (canEdit) 1f else 0.55f
        }
        freeCard.addView(nightEdit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        freeCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "每日固定 3 分钟静默节点"))
        val schedEdit = ClaudeTheme.makeEditText(this, dark, "08:30, 21:30").apply {
            setText(cfg.scheduledSilenceMinutes.joinToString(", ") { AnchorConfig.formatMinutesOfDay(it) })
            isEnabled = canEdit; alpha = if (canEdit) 1f else 0.55f
        }
        freeCard.addView(schedEdit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        freeCard.addView(
            ClaudeTheme.makeTerracottaButton(this, if (canEdit) "保存三色节律配置" else "🔒 维护窗外不可修改").apply {
                isEnabled = canEdit; alpha = if (canEdit) 1f else 0.5f
                setOnClickListener {
                    if (AnchorStore.runtime.state == AnchorState.SILENCE_3M) {
                        Toast.makeText(this@SettingsSubActivity, "静默清脑中禁止修改", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    val freeList = TimeWindowRange.parseList(freeEdit.text.toString())
                    val nightRange = TimeWindowRange.parseList(nightEdit.text.toString()).firstOrNull()
                    val sched = schedEdit.text.toString().split(',', ' ', '，', ';').mapNotNull { tok ->
                        val m = Regex("^(\\d{1,2})[:：](\\d{1,2})$").matchEntire(tok.trim()) ?: return@mapNotNull null
                        val h = m.groupValues[1].toIntOrNull() ?: return@mapNotNull null
                        val mm = m.groupValues[2].toIntOrNull() ?: return@mapNotNull null
                        if (h in 0..23 && mm in 0..59) h * 60 + mm else null
                    }.distinct().sorted()
                    val (_, blocked) = AnchorStore.updateConfig(this@SettingsSubActivity) { cur ->
                        cur.copy(
                            freeWindows = freeList,
                            nightHardLockStartMin = nightRange?.startMin ?: cur.nightHardLockStartMin,
                            nightHardLockEndMin = nightRange?.endMin ?: cur.nightHardLockEndMin,
                            scheduledSilenceMinutes = sched,
                        )
                    }
                    if (blocked) {
                        Toast.makeText(this@SettingsSubActivity, "维护窗外已拦截受保护修改", Toast.LENGTH_SHORT).show()
                    } else {
                        KeepAliveWatchdog.scheduleNextSilenceAlarm(this@SettingsSubActivity)
                        Toast.makeText(this@SettingsSubActivity, "已保存 ${freeList.size} 段放风窗与 ${sched.size} 个静默点", Toast.LENGTH_SHORT).show()
                    }
                    render()
                }
            },
        )
        bodyLayout.addView(freeCard)

        val climbCard = ClaudeTheme.makeCard(this, dark)
        climbCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "主动微弹窗 & 考场答辩参数"))
        climbCard.addView(makeSwitchRow(dark, "启用中枢大脑自动巡检与动态弹窗", cfg.autonomousBrainEnabled) { on ->
            AnchorStore.updateConfig(this) { it.copy(autonomousBrainEnabled = on) }
        })
        climbCard.addView(makeSwitchRow(dark, "非锁机时段随机主动弹窗（35–75m 浮动填表/复盘）", cfg.proactivePopupEnabled) { on ->
            AnchorStore.updateConfig(this) { it.copy(proactivePopupEnabled = on) }
        })
        climbCard.addView(makeSwitchRow(dark, "白昼随机静默抽查（45–110m 随机翻转）", cfg.randomSilenceEnabled) { on ->
            AnchorStore.updateConfig(this) { it.copy(randomSilenceEnabled = on) }
        })
        climbCard.addView(ClaudeTheme.makeMutedText(this, dark, "考场默认 ${cfg.examDefaultMin}m / 硬上限 ${cfg.examHardCapMin}m（5h） · 场内心跳每 ${cfg.examHeartbeatIntervalMin}m · 纯变砖上限 ${cfg.pureBrickMaxMin}m", 12.5f).apply {
            setPadding(0, dp(4), 0, dp(8))
        })
        climbCard.addView(
            ClaudeTheme.makeStoneButton(this, dark, "将维护窗设为午间清醒时段（12:30–12:45）").apply {
                isEnabled = canEdit; alpha = if (canEdit) 1f else 0.5f
                setOnClickListener {
                    AnchorStore.updateConfig(this@SettingsSubActivity) { cur ->
                        cur.copy(maintenanceStartMin = 12 * 60 + 30, maintenanceEndMin = 12 * 60 + 45)
                    }
                    Toast.makeText(this@SettingsSubActivity, "已改至每日 12:30–12:45 午间维护窗", Toast.LENGTH_SHORT).show()
                    render()
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
        )
        climbCard.addView(ClaudeTheme.makeMutedText(this, dark, "残血结转（SCORE 30–59 分）默认发放 ${cfg.partialPassRewardMin} 分钟解冻喘息：", 12.5f).apply {
            setPadding(0, dp(6), 0, dp(6))
        })
        climbCard.addView(
            ClaudeTheme.makeStoneButton(this, dark, "当前残血喘息：${cfg.partialPassRewardMin} 分钟（点击切换）").apply {
                setOnClickListener {
                    val nextVal = when (cfg.partialPassRewardMin) {
                        5 -> 3
                        3 -> 0
                        else -> 5
                    }
                    AnchorStore.updateConfig(this@SettingsSubActivity) { it.copy(partialPassRewardMin = nextVal) }
                    render()
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
        )
        climbCard.addView(
            ClaudeTheme.makeInkButton(this, dark, "立即预览动态主动弹窗").apply {
                setOnClickListener {
                    val previewSpec = DynamicModalSpec(
                        modalKind = DynamicModalSpec.KIND_PLAN_PICKER,
                        badge = "语锚中枢 · 动态弹窗预览",
                        title = "现在没有明确计划，直接选一轨开跑",
                        body = "不要用思考消耗意志力。点下面任意一个通用动作，或写一句当下阻力交由中枢处理。",
                        options = listOf(
                            ModalOption("ex", "开考 2h 标准考场答辩", "exam_2h"),
                            ModalOption("low", "先跑 15m 残血防走神微块", "low_15"),
                            ModalOption("err", "放行 10m 集中处理日常杂事", "errand_10"),
                            ModalOption("gem", "C线打包数据库交 Gemini 拆解", "open_gemini"),
                        ),
                        inputHint = "或直接说一句此刻想干嘛 / 卡在哪",
                        lockDismissSec = 6,
                    )
                    GovernanceBrainExecutor.launchPopupActivity(this@SettingsSubActivity, previewSpec)
                }
            },
        )
        bodyLayout.addView(climbCard)
    }

    private fun showModelPickerDialog(title: String, baseUrl: String, models: List<String>, onPick: (String) -> Unit) {
        val list = models.ifEmpty { ApiProviderPresets.suggestedModelsFor(baseUrl) }.distinct()
        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(list.toTypedArray()) { _, which -> onPick(list[which]) }
            .setNegativeButton("手动输入", null)
            .show()
    }

    private fun renderJudgeApiPage(dark: Boolean, dp: (Int) -> Int) {
        val canEdit = addMaintenanceBanner(dark, dp)
        val cfg = AnchorStore.config(this)

        val apiCard = ClaudeTheme.makeCard(this, dark)
        apiCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "一键选择服务商（OpenAI 兼容）"))
        apiCard.addView(ClaudeTheme.makeMutedText(this, dark, "仿 CherryStudio / ChatBox：先点服务商自动填好地址，填 Key 后即可在线拉取并自选模型。", 12f).apply {
            setPadding(0, 0, 0, dp(8))
        })

        val urlEdit = ClaudeTheme.makeEditText(this, dark, "https://api.deepseek.com/v1").apply {
            setText(cfg.judgeApiBaseUrl)
        }
        val keyEdit = ClaudeTheme.makeEditText(this, dark, "sk-...").apply {
            inputType = if (showKeyPlain) InputType.TYPE_CLASS_TEXT else (InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
            setText(cfg.judgeApiKey)
        }
        val modelEdit = ClaudeTheme.makeEditText(this, dark, "deepseek-chat").apply {
            setText(cfg.judgeApiModel)
        }

        val presetScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val presetRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val matchedPreset = ApiProviderPresets.findByBaseUrl(cfg.judgeApiBaseUrl)
        for (p in ApiProviderPresets.PRESETS) {
            val selected = matchedPreset?.id == p.id
            val btn = if (selected) ClaudeTheme.makeInkButton(this, dark, p.name) else ClaudeTheme.makeStoneButton(this, dark, p.name)
            btn.setPadding(dp(12), dp(7), dp(12), dp(7))
            btn.setOnClickListener {
                urlEdit.setText(p.baseUrl)
                modelEdit.setText(p.defaultModel)
                Toast.makeText(this@SettingsSubActivity, "已切换为 ${p.name}（默认 ${p.defaultModel}）", Toast.LENGTH_SHORT).show()
            }
            presetRow.addView(btn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
        }
        presetScroll.addView(presetRow)
        apiCard.addView(presetScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })

        apiCard.addView(ClaudeTheme.makeMutedText(this, dark, "Base URL：", 12f))
        apiCard.addView(urlEdit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        val keyHead = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        keyHead.addView(ClaudeTheme.makeMutedText(this, dark, "API Key（仅存本机）：", 12f), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        keyHead.addView(ClaudeTheme.makeMutedText(this, dark, if (showKeyPlain) "隐藏明文" else "显示明文", 12f).apply {
            setTextColor(ClaudeTheme.terracotta())
            setPadding(dp(8), dp(2), dp(4), dp(2))
            setOnClickListener {
                showKeyPlain = !showKeyPlain
                keyEdit.inputType = if (showKeyPlain) InputType.TYPE_CLASS_TEXT else (InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
                text = if (showKeyPlain) "隐藏明文" else "显示明文"
            }
        })
        apiCard.addView(keyHead)
        apiCard.addView(keyEdit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        apiCard.addView(ClaudeTheme.makeMutedText(this, dark, "当前使用模型（可手填或点击右侧拉取列表）：", 12f))
        val modelRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        modelRow.addView(modelEdit, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
        modelRow.addView(
            ClaudeTheme.makeInkButton(this, dark, "拉取自选").apply {
                setPadding(dp(12), dp(10), dp(12), dp(10))
                setOnClickListener {
                    val u = urlEdit.text.toString().trim()
                    val k = keyEdit.text.toString().trim()
                    if (k.isBlank()) {
                        showModelPickerDialog("常用推荐模型（填 Key 后可拉取在线列表）", u, ApiProviderPresets.suggestedModelsFor(u)) { picked ->
                            modelEdit.setText(picked)
                        }
                        return@setOnClickListener
                    }
                    Toast.makeText(this@SettingsSubActivity, "正在拉取在线模型列表…", Toast.LENGTH_SHORT).show()
                    JudgeApiClient.fetchModels(u, k) { ok, list, err ->
                        val title = if (ok) "在线模型（共 ${list.size} 个，点击选中）" else "选取模型（$err）"
                        showModelPickerDialog(title, u, list) { picked -> modelEdit.setText(picked) }
                    }
                }
            },
        )
        apiCard.addView(modelRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        var visionFlag = cfg.judgeSupportsVision
        apiCard.addView(makeSwitchRow(dark, "模型支持图片输入（随盲测上传现场直拍照片）", visionFlag) { on ->
            visionFlag = on
        })
        apiCard.addView(makeSwitchRow(dark, "强制 API 双重盲测拦截（维护窗外锁定）", cfg.judgeStrictDoubleCheck, enabled = canEdit) { on ->
            val (_, blocked) = AnchorStore.updateConfig(this) { it.copy(judgeStrictDoubleCheck = on) }
            if (blocked) { Toast.makeText(this, "维护窗外禁止关闭严格双审", Toast.LENGTH_SHORT).show(); render() }
        })

        val escWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (showEscalationSection || cfg.escalationApiKey.isNotBlank()) android.view.View.VISIBLE else android.view.View.GONE
        }
        val escUrlEdit = ClaudeTheme.makeEditText(this, dark, "外援 Base URL（留空复用主配置）").apply { setText(cfg.escalationApiBaseUrl) }
        val escKeyEdit = ClaudeTheme.makeEditText(this, dark, "外援 API Key（留空复用）").apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(cfg.escalationApiKey)
        }
        val escModelEdit = ClaudeTheme.makeEditText(this, dark, "deepseek-reasoner").apply { setText(cfg.escalationApiModel) }
        escWrap.addView(escUrlEdit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
        escWrap.addView(escKeyEdit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
        val escModelRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        escModelRow.addView(escModelEdit, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
        escModelRow.addView(ClaudeTheme.makeStoneButton(this, dark, "选模型").apply {
            setOnClickListener {
                val u = escUrlEdit.text.toString().trim().ifBlank { urlEdit.text.toString().trim() }
                val k = escKeyEdit.text.toString().trim().ifBlank { keyEdit.text.toString().trim() }
                JudgeApiClient.fetchModels(u, k) { ok, list, err ->
                    showModelPickerDialog(if (ok) "C线外援模型" else "推荐模型（$err）", u, list) { picked -> escModelEdit.setText(picked) }
                }
            }
        })
        escWrap.addView(escModelRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        apiCard.addView(
            ClaudeTheme.makeMutedText(this, dark, if (escWrap.visibility == android.view.View.VISIBLE) "▾ 收起：可选 C 线外援独立模型" else "▸ 展开可选：单独配置 C 线外援强推理模型", 12.5f).apply {
                setTextColor(ClaudeTheme.terracotta())
                setPadding(0, dp(6), 0, dp(6))
                setOnClickListener {
                    showEscalationSection = escWrap.visibility != android.view.View.VISIBLE
                    escWrap.visibility = if (showEscalationSection) android.view.View.VISIBLE else android.view.View.GONE
                    text = if (showEscalationSection) "▾ 收起：可选 C 线外援独立模型" else "▸ 展开可选：单独配置 C 线外援强推理模型"
                }
            },
        )
        apiCard.addView(escWrap)

        apiCard.addView(
            ClaudeTheme.makeTerracottaButton(this, "保存 API 配置").apply {
                setOnClickListener {
                    AnchorStore.updateConfig(this@SettingsSubActivity) { cur ->
                        cur.copy(
                            judgeApiBaseUrl = urlEdit.text.toString().trim(),
                            judgeApiKey = keyEdit.text.toString().trim(),
                            judgeApiModel = modelEdit.text.toString().trim(),
                            judgeSupportsVision = visionFlag,
                            escalationApiBaseUrl = escUrlEdit.text.toString().trim(),
                            escalationApiKey = escKeyEdit.text.toString().trim(),
                            escalationApiModel = escModelEdit.text.toString().trim(),
                        )
                    }
                    Toast.makeText(this@SettingsSubActivity, "已保存：${modelEdit.text.toString().trim()}", Toast.LENGTH_SHORT).show()
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8); bottomMargin = dp(8)
            },
        )
        apiCard.addView(
            ClaudeTheme.makeInkButton(this, dark, "🔌 测试当前模型连通性").apply {
                setOnClickListener {
                    val tempCfg = AnchorStore.config(this@SettingsSubActivity).copy(
                        judgeApiBaseUrl = urlEdit.text.toString().trim(),
                        judgeApiKey = keyEdit.text.toString().trim(),
                        judgeApiModel = modelEdit.text.toString().trim(),
                    ).normalized()
                    Toast.makeText(this@SettingsSubActivity, "正在探测 ${tempCfg.judgeApiModel}…", Toast.LENGTH_SHORT).show()
                    JudgeApiClient.testConnection(tempCfg) { ok, msg ->
                        Toast.makeText(this@SettingsSubActivity, (if (ok) "✓ " else "✗ ") + msg, Toast.LENGTH_LONG).show()
                    }
                }
            },
        )
        bodyLayout.addView(apiCard)
    }

    private fun renderLedgerPage(dark: Boolean, dp: (Int) -> Int) {
        val ledger = AnchorStore.ledger(this)
        val queue = AnchorStore.queue(this)
        val day = AnchorStore.todayKey()
        val usageHistory = AnchorStore.usageHistory(this)
        val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.US)

        val counts = AnchorStore.db(this).tableCounts()
        val card = ClaudeTheme.makeCard(this, dark)
        card.addView(ClaudeTheme.makeSectionTitle(this, dark, "SQLite 6表数据库 & 回执账本"))
        card.addView(
            ClaudeTheme.makeMutedText(
                this,
                dark,
                "SQLite 实存：模板=${counts["playbooks"] ?: 0} · 对话=${counts["brain_messages"] ?: 0} · 考场=${counts["exam_sessions"] ?: 0} · 遥测=${counts["usage_telemetry"] ?: 0} · 部门=${counts["dept_audits"] ?: 0} · 记忆=${counts["agent_memory"] ?: 0}",
                12f,
            ).apply { setPadding(0, 0, 0, dp(10)) },
        )
        card.addView(
            ClaudeTheme.makeTerracottaButton(this, "复制今日 Obsidian Markdown 日报").apply {
                setOnClickListener {
                    DailyUsageStatsCollector.refreshIfStale(this@SettingsSubActivity, 60_000L)
                    val sec = AnchorStore.usageHistory(this@SettingsSubActivity).toObsidianSection(day)
                    val deptSec = AnchorStore.departments(this@SettingsSubActivity).toObsidianSection(day)
                    val dbSec = AnchorStore.db(this@SettingsSubActivity).exportObsidianSection(day)
                    val md = ledger.toObsidianMarkdown(day, queue.lastBreakpoint, sec, "$deptSec\n\n$dbSec")
                    GeminiLauncher.copyToClipboard(this@SettingsSubActivity, md, "语锚·静默 日报")
                    Toast.makeText(this@SettingsSubActivity, "已复制今日日报与 SQLite 档案 Markdown", Toast.LENGTH_SHORT).show()
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) },
        )

        val recentReceipts = ledger.receipts.takeLast(15).reversed()
        if (recentReceipts.isEmpty()) {
            card.addView(ClaudeTheme.makeMutedText(this, dark, "尚无验收回执记录。"))
        } else {
            recentReceipts.forEach { r ->
                val ts = if (r.atWall > 0L) fmt.format(Date(r.atWall)) else r.day
                val bp = if (r.breakpoint.isNotBlank()) "\n断点：${r.breakpoint}" else ""
                card.addView(
                    ClaudeTheme.makeBodyText(
                        this,
                        dark,
                        "**[$ts · ${r.result} · ${r.score}分 · ${r.code}]** ${r.did.ifBlank { r.task }} (+${r.rewardMin}m)$bp",
                        13f,
                    ).apply { setPadding(0, 0, 0, dp(8)) },
                )
            }
        }
        val recentEmergencies = ledger.emergencies.takeLast(8).reversed()
        if (recentEmergencies.isNotEmpty()) {
            card.addView(ClaudeTheme.makeSectionTitle(this, dark, "15s 应急记录").apply { setPadding(0, dp(8), 0, dp(4)) })
            recentEmergencies.forEach { e ->
                card.addView(
                    ClaudeTheme.makeBodyText(this, dark, "🆘 ${fmt.format(Date(e.atWall))} 临时放行 ${e.durationMin}m — ${e.reason}", 12.5f).apply {
                        setTextColor(ClaudeTheme.errRed()); setPadding(0, 0, 0, dp(4))
                    },
                )
            }
        }
        bodyLayout.addView(card)
    }

    private fun renderUsagePage(dark: Boolean, dp: (Int) -> Int) {
        val day = AnchorStore.todayKey()
        DailyUsageStatsCollector.refreshIfStale(this, 60_000L)
        val history = AnchorStore.usageHistory(this)
        val snap = history.snapshotFor(day)

        val topCard = ClaudeTheme.makeCard(this, dark)
        topCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "今日手机三色时间损益（$day）"))
        if (!LiveSignalEngine.hasUsageStatsAccess(this)) {
            topCard.addView(ClaudeTheme.makeBodyText(this, dark, "尚未开启「使用情况统计」权限，无法采集每日各 App 使用分钟数。", 13.5f).apply {
                setTextColor(ClaudeTheme.errRed()); setPadding(0, 0, 0, dp(8))
            })
            topCard.addView(ClaudeTheme.makeTerracottaButton(this, "前往开启使用情况统计").apply {
                setOnClickListener { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
            })
            bodyLayout.addView(topCard)
            return
        }
        if (snap == null) {
            topCard.addView(ClaudeTheme.makeMutedText(this, dark, "今日尚无前台会话记录，点击下方刷新。"))
        } else {
            topCard.addView(
                ClaudeTheme.makeDisplayTitle(
                    this,
                    dark,
                    "总亮屏 ${snap.totalScreenMin}m（🟢${snap.studyMin} · 🟡${snap.grayMin} · 🔴${snap.entertainmentMin}）",
                    18.5f,
                ).apply { setPadding(0, 0, 0, dp(6)) },
            )
            if (snap.attributionTag.isNotBlank()) {
                topCard.addView(ClaudeTheme.makeBodyText(this, dark, "**今日弹窗定性：**${snap.attributionTag}", 13f).apply { setPadding(0, 0, 0, dp(6)) })
            }
            snap.topApps.forEach { entry ->
                val tierLabel = when (entry.tier) {
                    "L1" -> "🔴黑名单"
                    "L2" -> "🟢学习工具"
                    "L3" -> "🟡灰区"
                    else -> "⚪常规"
                }
                topCard.addView(
                    ClaudeTheme.makeBodyText(this, dark, "$tierLabel **${entry.label}** — ${entry.minutes} 分钟", 13f)
                        .apply { setPadding(0, dp(2), 0, dp(2)) },
                )
            }
        }
        topCard.addView(
            ClaudeTheme.makeStoneButton(this, dark, "🔄 立即重新采集今日 UsageEvents").apply {
                setOnClickListener {
                    DailyUsageStatsCollector.collectNow(this@SettingsSubActivity)
                    render()
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) },
        )
        bodyLayout.addView(topCard)

        val weekCard = ClaudeTheme.makeCard(this, dark)
        weekCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "近 7 天时间损益对比"))
        val days7 = history.last7Days()
        if (days7.isEmpty()) {
            weekCard.addView(ClaudeTheme.makeMutedText(this, dark, "暂无多日记录。"))
        } else {
            days7.forEach { d ->
                val attr = if (d.attributionTag.isNotBlank()) " · ${d.attributionTag}" else ""
                weekCard.addView(
                    ClaudeTheme.makeBodyText(
                        this,
                        dark,
                        "**${d.day}**：🟢${d.studyMin}m / 🟡${d.grayMin}m / 🔴${d.entertainmentMin}m (总 ${d.totalScreenMin}m$attr)",
                        13f,
                    ).apply { setPadding(0, 0, 0, dp(6)) },
                )
            }
        }
        bodyLayout.addView(weekCard)
    }

    private fun renderDepartmentsPage(dark: Boolean, dp: (Int) -> Int) {
        val day = AnchorStore.todayKey()
        val deptState = AnchorStore.departments(this)
        val usageSummary = AnchorStore.usageHistory(this).toBriefSummary(day)

        val introCard = ClaudeTheme.makeCard(this, dark)
        introCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "四部门监督库"))
        introCard.addView(
            ClaudeTheme.makeMutedText(
                this,
                dark,
                "外部与 Gemini 交流，最终由语锚内置 Judge API 独立盲测验收流程含金量并沉淀结论。",
                12.5f,
            ),
        )
        bodyLayout.addView(introCard)

        DepartmentId.entries.forEach { dept ->
            val latest = deptState.latestFor(dept)
            val passCnt = deptState.passedCountFor(dept)
            val card = ClaudeTheme.makeCard(this, dark)
            card.addView(
                ClaudeTheme.makeSectionTitle(this, dark, "${dept.displayName} · 过审 $passCnt 次"),
            )
            card.addView(ClaudeTheme.makeMutedText(this, dark, dept.roleBrief, 12.5f).apply { setPadding(0, 0, 0, dp(6)) })
            if (latest != null) {
                card.addView(
                    ClaudeTheme.makeBodyText(
                        this,
                        dark,
                        "**最近结论 (${latest.score}分)：**${latest.keyTakeaway}",
                        13f,
                    ).apply { setPadding(0, 0, 0, dp(10)) },
                )
            }
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(
                ClaudeTheme.makeStoneButton(this, dark, "去 Gemini 沟通").apply {
                    setOnClickListener {
                        val brief = deptState.buildGeminiDeptBrief(
                            dept = dept,
                            day = day,
                            usageSummary = usageSummary,
                            activeBlockTitle = AnchorStore.queue(this@SettingsSubActivity).currentBlock()?.title.orEmpty(),
                        )
                        GeminiLauncher.copyToClipboard(this@SettingsSubActivity, brief, "语锚四部门·${dept.displayName}")
                        GeminiLauncher.launchPlanPass(this@SettingsSubActivity)
                    }
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
            )
            row.addView(
                ClaudeTheme.makeInkButton(this, dark, "验收此过程").apply {
                    setOnClickListener {
                        startActivity(Intent(this@SettingsSubActivity, VerifySubmissionActivity::class.java).apply {
                            putExtra(VerifySubmissionActivity.EXTRA_MODE, VerifySubmissionActivity.MODE_DEPT_AUDIT)
                            putExtra(VerifySubmissionActivity.EXTRA_DEPT_ID, dept.id)
                        })
                    }
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            card.addView(row)
            bodyLayout.addView(card)
        }
    }

    private fun renderAdvancedPage(dark: Boolean, dp: (Int) -> Int) {
        val cfg = AnchorStore.config(this)
        val shizukuOk = LiveSignalEngine.isShizukuPermissionGranted()

        // Shizuku & Live calibration
        val shCard = ClaudeTheme.makeCard(this, dark)
        shCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "Shizuku 硬冻结调试 & 渐进界面开关"))
        shCard.addView(ClaudeTheme.makeBodyText(this, dark, "Shizuku 状态：${ShizukuFreezeController.lastStatus}", 13f).apply {
            setPadding(0, 0, 0, dp(8))
        })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(
            ClaudeTheme.makeInkButton(this, dark, "❄ 冻结测试").apply {
                setOnClickListener {
                    ShizukuFreezeController.freezeAll(this@SettingsSubActivity, "adv_test") { _, m ->
                        main.post { Toast.makeText(this@SettingsSubActivity, m, Toast.LENGTH_SHORT).show(); render() }
                    }
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
        )
        row.addView(
            ClaudeTheme.makeStoneButton(this, dark, "🩹 自愈无障碍").apply {
                setOnClickListener {
                    ShizukuFreezeController.healAccessibility(this@SettingsSubActivity) { _, m ->
                        main.post { Toast.makeText(this@SettingsSubActivity, m, Toast.LENGTH_SHORT).show(); render() }
                    }
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        shCard.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        shCard.addView(makeSwitchRow(dark, "显示「长期主线 Practice」能力", cfg.showPracticeTab) { on ->
            AnchorStore.updateConfig(this) { it.copy(showPracticeTab = on) }
        })
        shCard.addView(makeSwitchRow(dark, "显示 Gemini Live 快捷入口与心跳", cfg.showLiveControls) { on ->
            AnchorStore.updateConfig(this) { it.copy(showLiveControls = on) }
            render()
        })
        if (cfg.showLiveControls) {
            shCard.addView(makeSwitchRow(dark, "Live 通话侧边提词胶囊", cfg.cueCapsuleEnabled) { on ->
                AnchorStore.updateConfig(this) { it.copy(cueCapsuleEnabled = on) }
            })
            shCard.addView(makeSwitchRow(dark, "Live 95s 静默防断语音心跳", cfg.silenceKeepaliveEnabled) { on ->
                AnchorStore.updateConfig(this) { it.copy(silenceKeepaliveEnabled = on) }
            })
        }
        bodyLayout.addView(shCard)

        // Tailscale PC URL placeholder (for Wave 2 DeepTutor bridge)
        val pcCard = ClaudeTheme.makeCard(this, dark)
        pcCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "PC 端 DeepTutor / Tailscale 联动地址（预留）"))
        val pcEdit = ClaudeTheme.makeEditText(this, dark, "http://100.x.x.x:3782").apply { setText(cfg.pcTailscaleUrl) }
        pcCard.addView(pcEdit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        pcCard.addView(ClaudeTheme.makeStoneButton(this, dark, "保存 PC 联动地址").apply {
            setOnClickListener {
                AnchorStore.updateConfig(this@SettingsSubActivity) { it.copy(pcTailscaleUrl = pcEdit.text.toString().trim()) }
                Toast.makeText(this@SettingsSubActivity, "已保存 Tailscale 地址", Toast.LENGTH_SHORT).show()
            }
        })
        bodyLayout.addView(pcCard)

        // Live mode & coordinate calibration (hidden by default unless showLiveControls is enabled)
        if (cfg.showLiveControls) {
            val liveCard = ClaudeTheme.makeCard(this, dark)
            liveCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "Gemini Live 模式与坐标标定"))
            liveCard.addView(
                ClaudeTheme.makeStoneButton(this, dark, "盯梢模式：${LiveCheckMode.label(cfg.liveCheckMode)}（点击切换）").apply {
                    setOnClickListener {
                        val idx = LiveCheckMode.ALL.indexOf(LiveCheckMode.normalize(cfg.liveCheckMode))
                        val nextMode = LiveCheckMode.ALL[(idx + 1) % LiveCheckMode.ALL.size]
                        AnchorStore.updateConfig(this@SettingsSubActivity) { it.copy(liveCheckMode = nextMode) }
                        render()
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
            )
            val calRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            calRow.addView(
                ClaudeTheme.makeStoneButton(this, dark, if (cfg.hasCalibratedLive()) "✓ Live" else "标定Live").apply {
                    setOnClickListener { CoordinateCalibratorOverlay.show(this@SettingsSubActivity, CalibrationTarget.LIVE) { render() } }
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
            )
            calRow.addView(
                ClaudeTheme.makeStoneButton(this, dark, if (cfg.hasCalibratedShare()) "✓ 共享屏" else "标定共享").apply {
                    setOnClickListener { CoordinateCalibratorOverlay.show(this@SettingsSubActivity, CalibrationTarget.SHARE) { render() } }
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) },
            )
            calRow.addView(
                ClaudeTheme.makeStoneButton(this, dark, if (cfg.hasCalibratedCamera()) "✓ 相机" else "标定相机").apply {
                    setOnClickListener { CoordinateCalibratorOverlay.show(this@SettingsSubActivity, CalibrationTarget.CAMERA) { render() } }
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            liveCard.addView(calRow)
            bodyLayout.addView(liveCard)
        }

        // Permission Doctor
        val permCard = ClaudeTheme.makeCard(this, dark)
        permCard.addView(ClaudeTheme.makeSectionTitle(this, dark, "系统权限体检（防杀后台）"))
        val a11yOk = AnchorA11yService.isConnected(this)
        val overlayOk = Settings.canDrawOverlays(this)
        val usageOk = LiveSignalEngine.hasUsageStatsAccess(this)
        val notifOk = AnchorNotifListenerService.isEnabled(this)
        val adminOk = AnchorDeviceAdminReceiver.isAdminActive(this)
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryOk = pm?.isIgnoringBatteryOptimizations(packageName) == true

        fun permBtn(label: String, ok: Boolean, onClick: () -> Unit) {
            permCard.addView(
                ClaudeTheme.makeStoneButton(this, dark, "${if (ok) "✓" else "○"} $label").apply {
                    setTextColor(if (ok) ClaudeTheme.okGreen() else ClaudeTheme.errRed())
                    setOnClickListener { onClick() }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
            )
        }
        permBtn("Shizuku 系统级硬冻结", shizukuOk) { LiveSignalEngine.requestShizukuPermission() }
        permBtn("无障碍服务（多窗口拦截）", a11yOk) {
            runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        permBtn("悬浮窗权限（提词胶囊 + 标定）", overlayOk) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        permBtn("使用情况统计", usageOk) { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        permBtn("通知读取", notifOk) { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        permBtn("设备管理器（防卸载强停）", adminOk) { startActivity(AnchorDeviceAdminReceiver.requestActivationIntent(this)) }
        permBtn("忽略电池优化", batteryOk) {
            runCatching { startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))) }
        }
        permCard.addView(
            ClaudeTheme.makeStoneButton(this, dark, "打开 ${OemAutoStartHelper.manufacturerLabel()} 自启动/后台锁定设置").apply {
                setOnClickListener { OemAutoStartHelper.openAutoStartSettings(this@SettingsSubActivity) }
            },
        )
        bodyLayout.addView(permCard)
    }

    private fun makeSwitchRow(
        dark: Boolean,
        label: String,
        checked: Boolean,
        enabled: Boolean = true,
        onToggle: (Boolean) -> Unit,
    ): LinearLayout {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            alpha = if (enabled) 1f else 0.52f
            setPadding(0, dp(6), 0, dp(6))
            addView(ClaudeTheme.makeBodyText(this@SettingsSubActivity, dark, label, 13.5f), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(Switch(this@SettingsSubActivity).apply {
                isChecked = checked
                isEnabled = enabled
                setOnCheckedChangeListener { _, isChecked -> onToggle(isChecked) }
            })
        }
    }

    private fun showTierPicker(
        title: String,
        current: List<String>,
        defaults: List<String>,
        onSave: (List<String>) -> Unit,
    ) {
        val pm = packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val installed = runCatching { pm.queryIntentActivities(mainIntent, 0) }.getOrDefault(emptyList())
            .mapNotNull { ri ->
                val pkg = ri.activityInfo?.packageName?.trim().orEmpty()
                if (pkg.isEmpty() || PackageFreezePolicy.isNeverSuspendProtected(pkg, packageName)) null
                else pkg to ri.loadLabel(pm).toString()
            }.toMap()

        val allPkgs = (installed.keys + current + defaults)
            .distinct()
            .filterNot { PackageFreezePolicy.isNeverSuspendProtected(it, packageName) }
            .sortedBy { installed[it] ?: it }
        val labels = allPkgs.map { pkg -> installed[pkg]?.let { "$it ($pkg)" } ?: pkg }.toTypedArray()
        val selected = current.toMutableSet()
        val checked = BooleanArray(allPkgs.size) { allPkgs[it] in selected }

        AlertDialog.Builder(this)
            .setTitle(title)
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                val pkg = allPkgs[which]
                if (isChecked) selected.add(pkg) else selected.remove(pkg)
            }
            .setPositiveButton("保存") { _, _ -> onSave(selected.toList()) }
            .setNegativeButton("取消", null)
            .show()
    }

    companion object {
        const val EXTRA_PAGE = "page"
        const val PAGE_APPS = "apps"
        const val PAGE_RHYTHM = "rhythm"
        const val PAGE_JUDGE_API = "judge_api"
        const val PAGE_LEDGER = "ledger"
        const val PAGE_USAGE = "usage"
        const val PAGE_DEPARTMENTS = "departments"
        const val PAGE_ADVANCED = "advanced"
    }
}
