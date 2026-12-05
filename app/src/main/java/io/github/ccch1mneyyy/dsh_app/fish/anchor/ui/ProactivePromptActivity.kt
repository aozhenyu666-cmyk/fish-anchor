package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.a11y.GeminiLauncher
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DepartmentId
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PopupCardType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PopupDecision
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PracticeTrack
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactivePopupDeck
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.AnchorStore
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.DailyUsageStatsCollector

/**
 * Floating dimmed-scrim modal card shown proactively even when phone is NOT locked:
 * - Surfaces actionable micro-submissions (Long-Term Practice, Daily Usage Audit, 4-Dept Gemini Process Audit, Inbox Triage).
 * - Dismissible cleanly via "稍后再说" or tapping outer scrim; submitting records immediately to AnchorStore.
 */
class ProactivePromptActivity : Activity() {
    private lateinit var cardBox: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AnchorStore.init(this)
        DailyUsageStatsCollector.refreshIfStale(this, 60_000L)

        val dark = ClaudeTheme.isDark(this)
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }

        val scrim = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#9E141413"))
            setPadding(dp(20), dp(40), dp(20), dp(40))
            setOnClickListener { finish() }
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = false
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER,
            )
        }
        cardBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ClaudeTheme.cardDrawable(this@ProactivePromptActivity, dark, 22)
            setPadding(dp(20), dp(20), dp(20), dp(18))
            isClickable = true
            isFocusable = true
        }
        scroll.addView(cardBox)
        scrim.addView(scroll)
        setContentView(scrim)

        renderDecision(dark, dp)
    }

    override fun onResume() {
        super.onResume()
        AnchorStore.ownUiResumed = true
    }

    override fun onPause() {
        AnchorStore.ownUiResumed = false
        super.onPause()
    }

    private fun renderDecision(dark: Boolean, dp: (Int) -> Int) {
        val nowWall = System.currentTimeMillis()
        val day = AnchorStore.todayKey(nowWall)
        val usageSnap = AnchorStore.usageHistory(this).snapshotFor(day)
        val practice = AnchorStore.practices(this)
        val deptState = AnchorStore.departments(this)
        val openFrags = AnchorStore.openFragmentsSorted(this)
        AnchorStore.flipRollSeed++

        val forced = intent?.getStringExtra(EXTRA_FORCE_TYPE)
        val decision = when (forced) {
            PopupCardType.LONG_TERM_PRACTICE.name -> PopupDecision(PopupCardType.LONG_TERM_PRACTICE, "manual_preview")
            PopupCardType.USAGE_AUDIT.name -> PopupDecision(PopupCardType.USAGE_AUDIT, "manual_preview")
            PopupCardType.DEPT_AUDIT.name -> PopupDecision(
                PopupCardType.DEPT_AUDIT,
                "manual_preview",
                deptTarget = deptState.rotationForRoll(AnchorStore.flipRollSeed),
            )
            else -> ProactivePopupDeck.chooseStandaloneProactiveCard(
                practiceState = practice,
                usageToday = usageSnap,
                openFragments = openFrags,
                deptState = deptState,
                dayKey = day,
                minuteOfDay = AnchorStore.minuteOfDay(nowWall),
                nowWall = nowWall,
                roll = AnchorStore.flipRollSeed + (nowWall / 60_000L).toInt(),
                lastUsageAuditDay = AnchorStore.lastUsageAuditDay,
                lastPracticePromptDay = AnchorStore.lastPracticePromptDay,
                lastDeptPromptDay = AnchorStore.lastDeptPromptDay,
            )
        }

        cardBox.removeAllViews()
        when (decision.type) {
            PopupCardType.LONG_TERM_PRACTICE -> {
                cardBox.addView(ClaudeTheme.makePillBadge(this, dark, "主动浮窗 · 长期规划", ClaudeTheme.terracotta()).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(10)
                    }
                })
                cardBox.addView(ClaudeTheme.makeDisplayTitle(this, dark, "补一条长期主线或唤醒备忘", 19f).apply { setPadding(0, 0, 0, dp(6)) })
                cardBox.addView(ClaudeTheme.makeMutedText(this, dark, "避免只顾短期执行块，花 20 秒写下一条长期推进方向。", 12.5f).apply { setPadding(0, 0, 0, dp(10)) })
                val domEdit = ClaudeTheme.makeEditText(this, dark, "领域（如：公考 / 编程 / 家务）")
                val titleEdit = ClaudeTheme.makeEditText(this, dark, "主线标题")
                val nextEdit = ClaudeTheme.makeEditText(this, dark, "下一步物理动作")
                val wakeEdit = ClaudeTheme.makeEditText(this, dark, "可选：唤醒日期 yyyy-MM-dd（留空即激活）")
                cardBox.addView(domEdit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
                cardBox.addView(titleEdit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
                cardBox.addView(nextEdit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
                cardBox.addView(wakeEdit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
                cardBox.addView(ClaudeTheme.makeTerracottaButton(this, "提交并入库").apply {
                    setOnClickListener {
                        val t = titleEdit.text.toString().trim()
                        if (t.isEmpty()) { Toast.makeText(this@ProactivePromptActivity, "请先填写主线标题", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
                        val wake = wakeEdit.text.toString().trim()
                        val nowW = System.currentTimeMillis()
                        AnchorStore.updatePractices(this@ProactivePromptActivity) { s ->
                            s.upsert(
                                PracticeTrack(
                                    id = "prac_${nowW.toString(36)}",
                                    domain = domEdit.text.toString().trim().ifBlank { "主线" },
                                    title = t,
                                    nextAction = nextEdit.text.toString().trim().ifBlank { t },
                                    status = if (wake.isNotBlank()) PracticeTrack.STATUS_PARKED else PracticeTrack.STATUS_ACTIVE,
                                    wakeDate = wake,
                                    updatedAtWall = nowW,
                                ),
                            )
                        }
                        AnchorStore.lastPracticePromptDay = day
                        AnchorStore.persistRuntimeNow(this@ProactivePromptActivity)
                        Toast.makeText(this@ProactivePromptActivity, "已写入长期主线", Toast.LENGTH_SHORT).show()
                        finish()
                    }
                })
            }

            PopupCardType.DEPT_AUDIT -> {
                val dept = decision.deptTarget ?: DepartmentId.INFO_GATHER
                cardBox.addView(ClaudeTheme.makePillBadge(this, dark, "四部门随机抽查 · ${dept.displayName}", ClaudeTheme.terracotta()).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(10)
                    }
                })
                cardBox.addView(ClaudeTheme.makeDisplayTitle(this, dark, dept.displayName, 20f).apply { setPadding(0, 0, 0, dp(6)) })
                cardBox.addView(ClaudeTheme.makeBodyText(this, dark, dept.roleBrief, 13.5f).apply { setPadding(0, 0, 0, dp(8)) })
                val prev = deptState.latestFor(dept)
                if (prev != null) {
                    cardBox.addView(ClaudeTheme.makeMutedText(this, dark, "上次结论（${prev.score}分）：${prev.keyTakeaway}", 12.5f).apply { setPadding(0, 0, 0, dp(10)) })
                }
                cardBox.addView(
                    ClaudeTheme.makeTerracottaButton(this, "去 Gemini 沟通并回传验收").apply {
                        setOnClickListener {
                            val brief = deptState.buildGeminiDeptBrief(
                                dept = dept,
                                day = day,
                                usageSummary = AnchorStore.usageHistory(this@ProactivePromptActivity).toBriefSummary(day),
                                activeBlockTitle = AnchorStore.queue(this@ProactivePromptActivity).currentBlock()?.title.orEmpty(),
                            )
                            GeminiLauncher.copyToClipboard(this@ProactivePromptActivity, brief, "语锚四部门·${dept.displayName}")
                            AnchorStore.lastDeptPromptDay = day
                            AnchorStore.persistRuntimeNow(this@ProactivePromptActivity)
                            GeminiLauncher.launchPlanPass(this@ProactivePromptActivity) { ok -> if (ok) finish() }
                        }
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
                )
                cardBox.addView(
                    ClaudeTheme.makeInkButton(this, dark, "已聊完，直接提交过程盲测验收").apply {
                        setOnClickListener {
                            AnchorStore.lastDeptPromptDay = day
                            AnchorStore.persistRuntimeNow(this@ProactivePromptActivity)
                            startActivity(Intent(this@ProactivePromptActivity, VerifySubmissionActivity::class.java).apply {
                                putExtra(VerifySubmissionActivity.EXTRA_MODE, VerifySubmissionActivity.MODE_DEPT_AUDIT)
                                putExtra(VerifySubmissionActivity.EXTRA_DEPT_ID, dept.id)
                            })
                            finish()
                        }
                    },
                )
            }

            PopupCardType.USAGE_AUDIT -> {
                cardBox.addView(ClaudeTheme.makePillBadge(this, dark, "主动浮窗 · 今日时长对账", ClaudeTheme.terracotta()).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(10)
                    }
                })
                if (usageSnap != null) {
                    val topStr = usageSnap.topApps.take(5).joinToString("\n") { "• ${it.label} [${it.tier}] ${it.minutes}m" }
                    cardBox.addView(
                        ClaudeTheme.makeBodyText(
                            this,
                            dark,
                            "**今日总亮屏 ${usageSnap.totalScreenMin}m**（工具 ${usageSnap.studyMin}m · 灰区 ${usageSnap.grayMin}m · 娱乐 ${usageSnap.entertainmentMin}m）\n$topStr",
                            13.5f,
                        ).apply { setPadding(0, 0, 0, dp(12)) },
                    )
                }
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                fun tagBtn(label: String, tag: String) = ClaudeTheme.makeStoneButton(this, dark, label).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setOnClickListener {
                        AnchorStore.updateUsageHistory(this@ProactivePromptActivity) { h -> h.recordAttribution(day, tag) }
                        AnchorStore.lastUsageAuditDay = day
                        AnchorStore.persistRuntimeNow(this@ProactivePromptActivity)
                        Toast.makeText(this@ProactivePromptActivity, "已定性：$tag", Toast.LENGTH_SHORT).show()
                        finish()
                    }
                }
                row.addView(tagBtn("正常放风", "正常放风"), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
                row.addView(tagBtn("查资料超时", "查资料超时"), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
                row.addView(tagBtn("失控刷屏", "失控刷屏"), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                cardBox.addView(row)
            }

            PopupCardType.INBOX_TRIAGE -> {
                val item = decision.inboxTarget
                cardBox.addView(ClaudeTheme.makePillBadge(this, dark, "主动浮窗 · 消化碎片", ClaudeTheme.terracotta()).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(10)
                    }
                })
                if (item != null) {
                    cardBox.addView(ClaudeTheme.makeDisplayTitle(this, dark, item.text, 18f).apply { setPadding(0, 0, 0, dp(12)) })
                    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    row.addView(ClaudeTheme.makeStoneButton(this, dark, "升为主线").apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                        setOnClickListener {
                            val nowW = System.currentTimeMillis()
                            AnchorStore.updatePractices(this@ProactivePromptActivity) { s ->
                                s.upsert(PracticeTrack("prac_${nowW.toString(36)}", "碎片升级", item.text.take(40), item.text, PracticeTrack.STATUS_ACTIVE, updatedAtWall = nowW))
                            }
                            AnchorStore.markFragmentDone(this@ProactivePromptActivity, item.id, true)
                            finish()
                        }
                    }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
                    row.addView(ClaudeTheme.makeStoneButton(this, dark, "去拆块").apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                        setOnClickListener { GeminiLauncher.launchPlanPass(this@ProactivePromptActivity) { ok -> if (ok) finish() } }
                    }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
                    row.addView(ClaudeTheme.makeStoneButton(this, dark, "清理").apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                        setOnClickListener {
                            AnchorStore.markFragmentDone(this@ProactivePromptActivity, item.id, true)
                            finish()
                        }
                    }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    cardBox.addView(row)
                }
            }

            PopupCardType.TASK_FOCUS -> finish()
        }

        cardBox.addView(TextView(this).apply {
            text = "稍后再说"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = ClaudeTheme.thickBodyTypeface()
            setTextColor(ClaudeTheme.inkMuted(dark))
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(2))
            setOnClickListener { finish() }
        })
    }

    companion object {
        const val EXTRA_FORCE_TYPE = "forceType"
    }
}
