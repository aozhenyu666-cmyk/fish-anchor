package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DefensiveVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.EntertainmentFreezeController

/**
 * Shared BottomSheet dialog for granting 3m or 5m single-app Micro-Passes
 * on controlled semi-utility apps (e.g. IdleFish / Taobao) without consuming break-bank minutes.
 */
object MicroPassSheetHelper {

    fun showDialog(
        activity: Activity,
        onGranted: () -> Unit = {},
    ) {
        val pkgs = YumaoPrefs.controlledUtilityPackages(activity)
        if (pkgs.isEmpty()) {
            Toast.makeText(activity, "受控半刚需灰名单为空，可在总库 07 项中勾选", Toast.LENGTH_SHORT).show()
            return
        }
        val pm = activity.packageManager
        val appPairs = pkgs.map { pkg ->
            val lbl = runCatching {
                val ai = if (Build.VERSION.SDK_INT >= 33) pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
                else @Suppress("DEPRECATION") pm.getApplicationInfo(pkg, 0)
                pm.getApplicationLabel(ai).toString()
            }.getOrNull().orEmpty().ifBlank { pkg.substringAfterLast('.') }
            pkg to lbl
        }

        val policy = YumaoPrefs.defensiveLockPolicy(activity)
        val used = YumaoPrefs.todayMicroPassCount(activity)
        val dark = ClaudeTheme.isDark(activity)
        val dp = { v: Int -> ClaudeTheme.dp(activity, v) }

        ClaudeTheme.makeBottomSheetDialog(
            activity,
            title = "受控 App 临时办事通行证 (今日已用 $used/${policy.microPassDailyQuota})",
            subtitle = "仅放行选中的 1 个工具（如闲鱼/淘宝）3–5 分钟，不扣放风存款，到点精确闹钟自动重锁",
        ) { col, dialog ->
            var selectedIdx = 0
            val pickBtn = ClaudeTheme.makeStoneButton(activity, dark, "办事目标 App：${appPairs[0].second}  ›").apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setOnClickListener {
                    ClaudeTheme.makeBottomSheetDialog(activity, "选择需临时使用的受控 App") { pCol, pDialog ->
                        appPairs.forEachIndexed { idx, pair ->
                            pCol.addView(
                                ClaudeTheme.makeIndexedRowItem(
                                    activity,
                                    dark,
                                    "%02d".format(idx + 1),
                                    pair.second,
                                    pair.first,
                                    if (idx == selectedIdx) "●" else "›",
                                ) {
                                    selectedIdx = idx
                                    this@apply.text = "办事目标 App：${pair.second}  ›"
                                    pDialog.dismiss()
                                },
                            )
                        }
                    }.show()
                }
            }
            col.addView(
                pickBtn,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(8) },
            )

            val purposeEt = ClaudeTheme.makeEditText(
                activity,
                dark,
                "写明具体办事目的（≥4字，如：查看闲鱼快递单号 / 回复买家确认收货）",
            )
            col.addView(
                purposeEt,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(8) },
            )

            var selectedDur = 3
            val maxMin = policy.microPassMaxMin
            val durOptions = listOf(3, maxMin).distinct()
            val chipRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
            val chips = ArrayList<Pair<Int, Button>>()
            fun styleChips() {
                chips.forEach { (m, b) ->
                    val act = m == selectedDur
                    b.background = ClaudeTheme.buttonBackground(
                        activity,
                        if (act) ClaudeTheme.primaryCtaFill(dark) else ClaudeTheme.softPillColor(dark),
                        ClaudeTheme.rippleTintColor(dark),
                    )
                    b.setTextColor(if (act) ClaudeTheme.primaryCtaInk(dark) else ClaudeTheme.inkPrimary(dark))
                }
            }
            durOptions.forEachIndexed { idx, mins ->
                val b = ClaudeTheme.makeStoneButton(activity, dark, "限时 ${mins} 分钟").apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setOnClickListener { selectedDur = mins; styleChips() }
                }
                chips.add(mins to b)
                chipRow.addView(
                    b,
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx < durOptions.lastIndex) marginEnd = dp(6)
                    },
                )
            }
            styleChips()
            col.addView(
                chipRow,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(12) },
            )

            col.addView(
                ClaudeTheme.makeTerracottaButton(activity, "发放通行证并打开").apply {
                    setOnClickListener {
                        val (pkg, lbl) = appPairs[selectedIdx]
                        val purpose = purposeEt.text.toString().trim()
                        val check = DefensiveVerificationEngine.evaluateMicroPassRequest(
                            usedToday = used,
                            requestedMin = selectedDur,
                            targetPkg = pkg,
                            purpose = purpose,
                            policy = policy,
                        )
                        if (!check.allowed) {
                            Toast.makeText(activity, check.reason, Toast.LENGTH_LONG).show()
                            return@setOnClickListener
                        }
                        dialog.dismiss()
                        YumaoPrefs.incrementTodayMicroPassCount(activity)
                        EntertainmentFreezeController.grantControlledUtilityMicroPass(
                            context = activity,
                            targetPkg = pkg,
                            targetLabel = lbl,
                            minutes = check.grantedMin,
                            purpose = purpose,
                        ) { _, msg ->
                            activity.runOnUiThread {
                                Toast.makeText(activity, "$msg｜${check.reason}", Toast.LENGTH_LONG).show()
                                val launch = activity.packageManager.getLaunchIntentForPackage(pkg)
                                if (launch != null) {
                                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    runCatching { activity.startActivity(launch) }
                                }
                                onGranted()
                            }
                        }
                    }
                },
            )
        }.show()
    }
}
