package io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AgentProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BreakBankPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.GeminiBridgeParser
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.HardVerificationEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerCategory
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LedgerEntryType
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LifeLedgerModels
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveCompanionEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProtectedAppPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorLiveNotifListener
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.EntertainmentFreezeController
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GeminiLiveProbe
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.LifeLedgerExporter
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoApiAgent
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.ClaudeTheme
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.MainActivity
import io.github.ccch1mneyyy.dsh_app.fish.anchor.ui.VerificationSubmitActivity

/**
 * Native WindowManager overlay engine (`TYPE_APPLICATION_OVERLAY` with fallback to `TYPE_ACCESSIBILITY_OVERLAY`).
 * Works reliably over Vivo OriginOS without background `startActivity` suppression:
 * 1) Persistent draggable edge capsule (Live lamp, countdown, 1-tap fragment input & proactive Q&A).
 * 2) Timed pass modal for Tier 2 Life Utility apps (3m / 5m immediate select + hard expiry takeover).
 * 3) Fullscreen hard-intercept & expiry takeover guard for Tier 3 entertainment / expired timers.
 * 4) Top proactive prompt banner for scheduled nudges & Gemini questions.
 */
object WindowOverlayGuard {
    private val main = Handler(Looper.getMainLooper())

    private var capsuleWm: WindowManager? = null
    private var capsuleView: View? = null
    private var capsuleLp: WindowManager.LayoutParams? = null
    private var capsuleExpanded = false
    private var capsuleInputMode = false
    private var capsuleY = 260
    private var capsuleStatusTv: TextView? = null
    private var capsuleDrawerCol: LinearLayout? = null
    private var capsuleSubPanelCol: LinearLayout? = null

    private var interceptWm: WindowManager? = null
    private var interceptView: View? = null
    private var activeInterceptTag: String = ""

    private var bannerWm: WindowManager? = null
    private var bannerView: View? = null

    fun canRenderOverlay(context: Context): Boolean {
        val app = context.applicationContext ?: context
        return Settings.canDrawOverlays(app) || AnchorA11yService.instance != null
    }

    private fun resolveHost(context: Context): Pair<Context, Int>? {
        val app = context.applicationContext ?: context
        if (Settings.canDrawOverlays(app)) {
            val ctx = if (Build.VERSION.SDK_INT >= 30) {
                runCatching { app.createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null) }
                    .getOrDefault(app)
            } else app
            return ctx to WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }
        val a11y = AnchorA11yService.instance ?: return null
        return a11y to WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
    }

    private fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density + 0.5f).toInt()

    // ==================== 1. Edge Floating Capsule & Drawer ====================

    fun showOrUpdateCapsule(context: Context) {
        val app = context.applicationContext ?: context
        main.post {
            if (!YumaoPrefs.floatingCapsuleEnabled(app)) {
                dismissCapsuleInternal()
                return@post
            }
            val host = resolveHost(app) ?: return@post
            if (capsuleView == null) {
                buildCapsule(host.first, host.second, app)
            } else {
                refreshCapsuleUi(app)
            }
        }
    }

    fun dismissCapsule() {
        main.post { dismissCapsuleInternal() }
    }

    private fun dismissCapsuleInternal() {
        val v = capsuleView ?: return
        capsuleView = null
        capsuleLp = null
        capsuleExpanded = false
        capsuleInputMode = false
        capsuleStatusTv = null
        capsuleDrawerCol = null
        capsuleSubPanelCol = null
        runCatching { capsuleWm?.removeViewImmediate(v) }
        capsuleWm = null
    }

    private fun updateCapsuleFocusable(app: Context, focusable: Boolean) {
        capsuleInputMode = focusable
        val v = capsuleView ?: return
        val lp = capsuleLp ?: return
        val base = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        lp.flags = if (focusable) base else (base or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        runCatching { capsuleWm?.updateViewLayout(v, lp) }
    }

    private fun buildCapsule(ctx: Context, windowType: Int, app: Context) {
        val wm = ctx.getSystemService(WindowManager::class.java) ?: return
        capsuleWm = wm
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(ctx, 8)
            y = capsuleY
        }
        capsuleLp = lp

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
        }

        val pill = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(dp(ctx, 11), dp(ctx, 7), dp(ctx, 11), dp(ctx, 7))
            background = GradientDrawable().apply {
                cornerRadius = dp(ctx, 999).toFloat()
                setColor(Color.argb(230, 31, 41, 36))
                setStroke(dp(ctx, 1), Color.argb(150, 120, 180, 145))
            }
        }
        capsuleStatusTv = pill

        var downY = 0f
        var startLpY = 0
        var moved = false
        pill.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downY = ev.rawY
                    startLpY = lp.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = (ev.rawY - downY).toInt()
                    if (kotlin.math.abs(dy) > dp(ctx, 6)) moved = true
                    if (moved) {
                        lp.y = (startLpY + dy).coerceIn(dp(ctx, 48), dp(ctx, 680))
                        capsuleY = lp.y
                        runCatching { wm.updateViewLayout(root, lp) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        capsuleExpanded = !capsuleExpanded
                        if (!capsuleExpanded) {
                            updateCapsuleFocusable(app, false)
                            capsuleSubPanelCol?.removeAllViews()
                        }
                        refreshCapsuleUi(app)
                    }
                    true
                }
                else -> false
            }
        }
        root.addView(pill)

        val drawer = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            val p = dp(ctx, 12)
            setPadding(p, p, p, p)
            background = GradientDrawable().apply {
                cornerRadius = dp(ctx, 16).toFloat()
                setColor(Color.argb(245, 29, 31, 29))
                setStroke(dp(ctx, 1), Color.argb(120, 120, 180, 145))
            }
        }
        capsuleDrawerCol = drawer
        capsuleSubPanelCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }

        root.addView(
            drawer,
            LinearLayout.LayoutParams(dp(ctx, 276), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(ctx, 6)
            },
        )

        capsuleView = root
        runCatching { wm.addView(root, lp) }.onFailure {
            capsuleView = null
            capsuleWm = null
        }
        refreshCapsuleUi(app)
    }

    private fun refreshCapsuleUi(app: Context) {
        val pill = capsuleStatusTv ?: return
        val drawer = capsuleDrawerCol ?: return
        val now = System.currentTimeMillis()
        val liveOn = AnchorA11yService.latestLiveOnline || AnchorLiveNotifListener.liveNotificationActive
        val passUntil = YumaoPrefs.tempUnfreezeUntilWallMs(app)
        val microEnd = YumaoPrefs.microBlockEndWallMs(app)
        val (unitsToday, _, _) = YumaoDb.get(app).countTodayVerificationUnits()
        val defDecision = EntertainmentFreezeController.evaluateCurrentDefensiveLock(app)
        val openQuestions = YumaoDb.get(app).listOpenProactiveQuestions(3)

        val lamp = if (liveOn) "🟢Live" else if (openQuestions.isNotEmpty()) "❓待答" else "⚪"
        val timerPart = when {
            passUntil > now -> " 放行${((passUntil - now) / 1000L)}s"
            microEnd > now -> " 专${((microEnd - now) / 60_000L + 1)}m"
            else -> ""
        }
        pill.text = "$lamp $unitsToday/${defDecision.targetUnits}$timerPart"

        if (!capsuleExpanded) {
            drawer.visibility = View.GONE
            return
        }
        drawer.visibility = View.VISIBLE
        drawer.removeAllViews()
        val ctx = drawer.context

        val quota = LiveCompanionEngine.computeTextQuota(
            todayLiveSec = YumaoPrefs.todayLiveOnlineSec(app),
            todayGeminiTextUsedSec = YumaoPrefs.todayGeminiTextUsedSec(app),
        )
        drawer.addView(
            TextView(ctx).apply {
                text = "语锚伴航 · ${if (liveOn) "Live 在线" else "Live 离线"} · 2:1文字余 ${quota.remainingTextSec / 60}m"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#A7F3D0"))
                setPadding(0, 0, 0, dp(ctx, 8))
            },
        )

        fun addDrawerBtn(label: String, bgHex: String, onTap: () -> Unit) {
            drawer.addView(
                TextView(ctx).apply {
                    text = label
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(ctx, 10).toFloat()
                        setColor(Color.parseColor(bgHex))
                    }
                    setOnClickListener { onTap() }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(ctx, 6)
                },
            )
        }

        if (openQuestions.isNotEmpty()) {
            val topQ = openQuestions.first()
            addDrawerBtn("❓ 外脑提问：${topQ.questionText.take(26)}…（点击作答）", "#7C4D12") {
                showInlineQuestionInput(app, topQ.id, topQ.questionText)
            }
        }

        addDrawerBtn("🎙 一键进 Gemini Live（自动复制3天流水）", "#2B5B44") {
            capsuleExpanded = false
            updateCapsuleFocusable(app, false)
            refreshCapsuleUi(app)
            val (_, msg) = GeminiLiveProbe.launchGeminiApp(app, copyBriefFirst = true)
            Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
        }

        addDrawerBtn("💡 悬浮直接扔 1 句碎片（不用切页）", "#334155") {
            showInlineFragmentInput(app)
        }

        addDrawerBtn("📸 提交 10m 三槽硬验收", "#4338CA") {
            capsuleExpanded = false
            updateCapsuleFocusable(app, false)
            refreshCapsuleUi(app)
            runCatching {
                app.startActivity(Intent(app, VerificationSubmitActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                })
            }
        }

        addDrawerBtn("📋 粘贴回流 Gemini 回复（进防忽悠检查）", "#374151") {
            handleClipboardIngestFromOverlay(app)
        }

        capsuleSubPanelCol?.let { sub ->
            if (sub.parent != null) (sub.parent as? LinearLayout)?.removeView(sub)
            drawer.addView(sub)
        }

        addDrawerBtn("收起胶囊", "#1F2937") {
            capsuleExpanded = false
            capsuleSubPanelCol?.removeAllViews()
            updateCapsuleFocusable(app, false)
            refreshCapsuleUi(app)
        }
    }

    private fun showInlineFragmentInput(app: Context) {
        val sub = capsuleSubPanelCol ?: return
        val ctx = sub.context
        sub.removeAllViews()
        updateCapsuleFocusable(app, true)

        var chosenCat = LedgerCategory.THOUGHT
        val catRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val chips = ArrayList<Pair<LedgerCategory, TextView>>()
        listOf(LedgerCategory.THOUGHT, LedgerCategory.STUDY, LedgerCategory.REAL_LIFE).forEach { cat ->
            val tv = TextView(ctx).apply {
                text = cat.label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setPadding(dp(ctx, 8), dp(ctx, 4), dp(ctx, 8), dp(ctx, 4))
                setTextColor(Color.WHITE)
            }
            chips.add(cat to tv)
            catRow.addView(tv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(ctx, 6)
            })
        }
        fun paintChips() {
            chips.forEach { (cat, tv) ->
                tv.background = GradientDrawable().apply {
                    cornerRadius = dp(ctx, 8).toFloat()
                    setColor(if (cat == chosenCat) Color.parseColor("#2B5B44") else Color.parseColor("#374151"))
                }
            }
        }
        chips.forEach { (cat, tv) -> tv.setOnClickListener { chosenCat = cat; paintChips() } }
        paintChips()
        sub.addView(catRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(ctx, 6)
        })

        val et = EditText(ctx).apply {
            hint = "写一句此刻想法 / 卡点 / 现实线索…"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#9CA3AF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            minLines = 2
            background = GradientDrawable().apply {
                cornerRadius = dp(ctx, 8).toFloat()
                setColor(Color.parseColor("#111827"))
                setStroke(dp(ctx, 1), Color.parseColor("#4B5563"))
            }
            setPadding(dp(ctx, 8), dp(ctx, 8), dp(ctx, 8), dp(ctx, 8))
        }
        sub.addView(et, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(ctx, 6)
        })
        sub.addView(
            TextView(ctx).apply {
                text = "保存进长期收集器 + 自动 Obsidian"
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(ctx, 8), dp(ctx, 8), dp(ctx, 8), dp(ctx, 8))
                background = GradientDrawable().apply {
                    cornerRadius = dp(ctx, 8).toFloat()
                    setColor(Color.parseColor("#2B5B44"))
                }
                setOnClickListener {
                    val txt = et.text.toString().trim()
                    if (txt.isNotEmpty()) {
                        val db = YumaoDb.get(app)
                        db.insertLifeLedgerEntry(
                            entryType = LedgerEntryType.FRAGMENT,
                            category = chosenCat,
                            title = txt.take(40),
                            doneSlot = txt,
                        )
                        db.saveMemory("fragment", txt.take(32), txt)
                        LifeLedgerExporter.autoExportTodayAsync(app)
                        Toast.makeText(app, "已存入[${chosenCat.tag}]档案", Toast.LENGTH_SHORT).show()
                    }
                    sub.removeAllViews()
                    updateCapsuleFocusable(app, false)
                    capsuleExpanded = false
                    refreshCapsuleUi(app)
                }
            },
        )
        et.requestFocus()
    }

    private fun showInlineQuestionInput(app: Context, qId: String, qText: String) {
        val sub = capsuleSubPanelCol ?: return
        val ctx = sub.context
        sub.removeAllViews()
        updateCapsuleFocusable(app, true)

        sub.addView(
            TextView(ctx).apply {
                text = "追问：$qText"
                setTextColor(Color.parseColor("#FDE68A"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setPadding(0, dp(ctx, 2), 0, dp(ctx, 6))
            },
        )
        val et = EditText(ctx).apply {
            hint = "1句话回答这个关键问题…"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#9CA3AF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            minLines = 2
            background = GradientDrawable().apply {
                cornerRadius = dp(ctx, 8).toFloat()
                setColor(Color.parseColor("#111827"))
            }
            setPadding(dp(ctx, 8), dp(ctx, 8), dp(ctx, 8), dp(ctx, 8))
        }
        sub.addView(et, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(ctx, 6)
        })
        sub.addView(
            TextView(ctx).apply {
                text = "提交回答并写入档案"
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(ctx, 8), dp(ctx, 8), dp(ctx, 8), dp(ctx, 8))
                background = GradientDrawable().apply {
                    cornerRadius = dp(ctx, 8).toFloat()
                    setColor(Color.parseColor("#B45309"))
                }
                setOnClickListener {
                    val ans = et.text.toString().trim()
                    if (ans.length >= 2) {
                        YumaoDb.get(app).answerProactiveQuestion(qId, ans, qText)
                        LifeLedgerExporter.autoExportTodayAsync(app)
                        Toast.makeText(app, "追问已作答并写入档案", Toast.LENGTH_SHORT).show()
                    }
                    sub.removeAllViews()
                    updateCapsuleFocusable(app, false)
                    capsuleExpanded = false
                    refreshCapsuleUi(app)
                }
            },
        )
        et.requestFocus()
    }

    private fun handleClipboardIngestFromOverlay(app: Context) {
        val raw = runCatching {
            val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.primaryClip?.getItemAt(0)?.coerceToText(app)?.toString().orEmpty().trim()
        }.getOrDefault("")
        if (raw.isBlank()) {
            Toast.makeText(app, "剪贴板为空，请先在 Gemini 复制回复", Toast.LENGTH_SHORT).show()
            return
        }
        val db = YumaoDb.get(app)
        val qs = LifeLedgerModels.parseProactiveQuestionsFromText(raw)
        qs.forEach { db.addProactiveQuestion(it, "gemini_clip") }

        val parsed = GeminiBridgeParser.parseSharedText(raw)
        val guard = HardVerificationEngine.guardExternalDirective(parsed.directive, raw)
        if (!guard.allowed) {
            Toast.makeText(app, guard.reason, Toast.LENGTH_LONG).show()
            return
        }
        val msgParts = ArrayList<String>()
        if (qs.isNotEmpty()) msgParts.add("已收录 ${qs.size} 个明日主动追问")
        if (parsed.directive != null) {
            val (_, dirMsg, _) = YumaoApiAgent.executeDirective(app, parsed.directive)
            msgParts.add(dirMsg)
        }
        parsed.schedulePatch?.let { patch ->
            val next = patch.applyTo(YumaoPrefs.schedulePolicy(app))
            YumaoPrefs.saveSchedulePolicy(app, next)
            msgParts.add("已更新作息设定")
        }
        parsed.customTasks.forEach { db.upsertCustomTaskSource(it) }
        if (parsed.customTasks.isNotEmpty()) msgParts.add("导入 ${parsed.customTasks.size} 条固定任务")
        parsed.extractedRealTasks.forEach { db.addRealWorldTask(it) }
        if (parsed.extractedRealTasks.isNotEmpty()) msgParts.add("抽出 ${parsed.extractedRealTasks.size} 条现实待办")
        if (msgParts.isEmpty()) {
            db.insertLifeLedgerEntry(LedgerEntryType.FRAGMENT, LedgerCategory.THOUGHT, raw.take(36), raw.take(360))
            msgParts.add("已直接作为碎片存入档案")
        }
        LifeLedgerExporter.autoExportTodayAsync(app)
        Toast.makeText(app, msgParts.joinToString(" · "), Toast.LENGTH_LONG).show()
        refreshCapsuleUi(app)
    }

    // ==================== 2. Utility Timed Pass & Hard Intercept Fullscreen Overlays ====================

    fun showUtilityTimedPassOverlay(context: Context, targetPkg: String, appLabel: String) {
        val app = context.applicationContext ?: context
        val tag = "util:$targetPkg"
        main.post {
            if (interceptView != null && activeInterceptTag == tag) return@post
            dismissInterceptInternal()
            val host = resolveHost(app) ?: return@post
            val wm = host.first.getSystemService(WindowManager::class.java) ?: return@post
            interceptWm = wm
            activeInterceptTag = tag
            val ctx = host.first
            val dark = ClaudeTheme.isDark(app)
            val usedToday = YumaoPrefs.todayUtilityPassCount(app)
            val quotaMax = YumaoPrefs.defensiveLockPolicy(app).microPassDailyQuota.coerceAtLeast(5)
            val exhausted = usedToday >= quotaMax

            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                host.second,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            )

            val root = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setBackgroundColor(Color.argb(228, 22, 24, 22))
                setPadding(dp(ctx, 22), dp(ctx, 32), dp(ctx, 22), dp(ctx, 32))
            }
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(ctx, 20), dp(ctx, 22), dp(ctx, 20), dp(ctx, 22))
                background = GradientDrawable().apply {
                    cornerRadius = dp(ctx, 20).toFloat()
                    setColor(ClaudeTheme.cardColor(dark))
                    setStroke(dp(ctx, 1), ClaudeTheme.hairlineColor(dark))
                }
            }
            card.addView(ClaudeTheme.makePillBadge(ctx, dark, "二类生活刚需限时 · 今日 $usedToday/$quotaMax 次", ClaudeTheme.warnAmber()))
            card.addView(
                ClaudeTheme.makeDisplayTitle(ctx, dark, "即将进入「$appLabel」", 20f).apply {
                    setPadding(0, dp(ctx, 12), 0, dp(ctx, 6))
                },
            )
            card.addView(
                ClaudeTheme.makeBodyText(
                    ctx,
                    dark,
                    if (exhausted) {
                        "今日生活刚需免费临时次数已用完（$usedToday/$quotaMax），请先完成 1 格 10m 硬验收或直接回去干正事。"
                    } else {
                        "仅临时放行【$appLabel】办理必要事项（不扣娱乐存款），倒计时结束瞬间将强制盖屏收回！"
                    },
                    13.5f,
                ).apply { setPadding(0, 0, 0, dp(ctx, 16)) },
            )

            if (!exhausted) {
                val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
                row.addView(
                    ClaudeTheme.makeTerracottaButton(ctx, "用 3 分钟").apply {
                        setOnClickListener {
                            EntertainmentFreezeController.grantTimedPassForApp(app, targetPkg, appLabel, 3, "utility", "生活刚需3m")
                            dismissInterceptInternal()
                            showOrUpdateCapsule(app)
                        }
                    },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(ctx, 8) },
                )
                row.addView(
                    ClaudeTheme.makeStoneButton(ctx, dark, "用 5 分钟").apply {
                        setOnClickListener {
                            EntertainmentFreezeController.grantTimedPassForApp(app, targetPkg, appLabel, 5, "utility", "生活刚需5m")
                            dismissInterceptInternal()
                            showOrUpdateCapsule(app)
                        }
                    },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
                )
                card.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(ctx, 10)
                })
            }

            card.addView(
                ClaudeTheme.makeStoneButton(ctx, dark, "先不用，回桌面 / 语锚干正事").apply {
                    setOnClickListener {
                        dismissInterceptInternal()
                        goHome(app)
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT),
            )
            root.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

            interceptView = root
            runCatching { wm.addView(root, lp) }.onFailure {
                interceptView = null
                interceptWm = null
                activeInterceptTag = ""
            }
        }
    }

    fun showHardInterceptOverlay(context: Context, blockedPkg: String, appLabel: String, reason: String) {
        showTakeoverInternal(context, tag = "block:$blockedPkg", badge = "双层防线已拦截", headline = "「$appLabel」当前不可用", detail = reason, pkgToPlay = blockedPkg, appLabel = appLabel)
    }

    fun forceTakeoverOnExpiry(context: Context, appLabel: String) {
        showTakeoverInternal(
            context,
            tag = "expiry:${System.currentTimeMillis() / 1000L}",
            badge = "⏰ 放行倒计时结束 · 强制收回",
            headline = "「$appLabel」限时已到点",
            detail = "双层防线已强制接管前台并触发复冻！请回到 10m 正事推进或开启 Gemini Live，绝不无计时拖延。",
            pkgToPlay = "",
            appLabel = appLabel,
        )
    }

    private fun showTakeoverInternal(
        context: Context,
        tag: String,
        badge: String,
        headline: String,
        detail: String,
        pkgToPlay: String,
        appLabel: String,
    ) {
        val app = context.applicationContext ?: context
        main.post {
            if (interceptView != null && activeInterceptTag == tag) return@post
            dismissInterceptInternal()
            val host = resolveHost(app)
            if (host == null) {
                runCatching {
                    app.startActivity(Intent(app, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    })
                }
                return@post
            }
            val wm = host.first.getSystemService(WindowManager::class.java) ?: return@post
            interceptWm = wm
            activeInterceptTag = tag
            val ctx = host.first
            val dark = ClaudeTheme.isDark(app)
            val bankBal = YumaoPrefs.breakBankBalanceMin(app)

            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                host.second,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            )

            val root = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setBackgroundColor(Color.argb(242, 20, 22, 20))
                setPadding(dp(ctx, 22), dp(ctx, 32), dp(ctx, 22), dp(ctx, 32))
            }
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(ctx, 20), dp(ctx, 22), dp(ctx, 20), dp(ctx, 22))
                background = GradientDrawable().apply {
                    cornerRadius = dp(ctx, 20).toFloat()
                    setColor(ClaudeTheme.cardColor(dark))
                    setStroke(dp(ctx, 1), ClaudeTheme.hairlineColor(dark))
                }
            }
            card.addView(ClaudeTheme.makePillBadge(ctx, dark, badge, ClaudeTheme.errRed()))
            card.addView(
                ClaudeTheme.makeDisplayTitle(ctx, dark, headline, 20f).apply {
                    setPadding(0, dp(ctx, 12), 0, dp(ctx, 6))
                },
            )
            card.addView(
                ClaudeTheme.makeBodyText(ctx, dark, detail, 13.5f).apply {
                    setPadding(0, 0, 0, dp(ctx, 16))
                },
            )

            card.addView(
                ClaudeTheme.makeTerracottaButton(ctx, "📸 去做 10m 硬验收 / 回到语锚").apply {
                    setOnClickListener {
                        dismissInterceptInternal()
                        runCatching {
                            app.startActivity(Intent(app, VerificationSubmitActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            })
                        }
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(ctx, 8)
                },
            )

            card.addView(
                ClaudeTheme.makeStoneButton(ctx, dark, "🎙 连 Gemini Live 伴航（自动带流水）").apply {
                    setOnClickListener {
                        dismissInterceptInternal()
                        val (_, msg) = GeminiLiveProbe.launchGeminiApp(app, copyBriefFirst = true)
                        Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(ctx, 8)
                },
            )

            if (pkgToPlay.isNotBlank() && pkgToPlay in YumaoPrefs.blacklistPackages(app) && bankBal >= BreakBankPolicy.MIN_WITHDRAW_MIN) {
                val spend = minOf(10, bankBal)
                card.addView(
                    ClaudeTheme.makeStoneButton(ctx, dark, "🔑 花费 ${spend}m 存款放行「$appLabel」（余 ${bankBal}m）").apply {
                        setOnClickListener {
                            YumaoPrefs.addBreakBankMinutes(app, -spend)
                            EntertainmentFreezeController.grantTimedPassForApp(app, pkgToPlay, appLabel, spend, "entertainment", "存款单App放风")
                            dismissInterceptInternal()
                            showOrUpdateCapsule(app)
                        }
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(ctx, 8)
                    },
                )
            }

            card.addView(
                ClaudeTheme.makeStoneButton(ctx, dark, "返回桌面").apply {
                    setOnClickListener {
                        dismissInterceptInternal()
                        goHome(app)
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT),
            )

            root.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            interceptView = root
            runCatching { wm.addView(root, lp) }.onFailure {
                interceptView = null
                interceptWm = null
                activeInterceptTag = ""
            }
        }
    }

    fun dismissInterceptOverlays() {
        main.post { dismissInterceptInternal() }
    }

    private fun dismissInterceptInternal() {
        val v = interceptView ?: return
        interceptView = null
        activeInterceptTag = ""
        runCatching { interceptWm?.removeViewImmediate(v) }
        interceptWm = null
    }

    // ==================== 3. Top Proactive Prompt Overlay ====================

    fun showProactivePromptOverlay(context: Context, title: String, body: String, actionLabel: String = "立即处理") {
        val app = context.applicationContext ?: context
        main.post {
            dismissBannerInternal()
            val host = resolveHost(app) ?: return@post
            val wm = host.first.getSystemService(WindowManager::class.java) ?: return@post
            bannerWm = wm
            val ctx = host.first
            val dark = ClaudeTheme.isDark(app)

            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                host.second,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP
                y = dp(ctx, 36)
            }

            val wrap = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(ctx, 14), dp(ctx, 6), dp(ctx, 14), dp(ctx, 6))
            }
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(ctx, 14), dp(ctx, 12), dp(ctx, 14), dp(ctx, 12))
                background = GradientDrawable().apply {
                    cornerRadius = dp(ctx, 16).toFloat()
                    setColor(ClaudeTheme.cardColor(dark))
                    setStroke(dp(ctx, 1), ClaudeTheme.signalAccent())
                }
            }
            card.addView(ClaudeTheme.makePillBadge(ctx, dark, title, ClaudeTheme.signalAccent()))
            card.addView(
                ClaudeTheme.makeBodyText(ctx, dark, body, 13f).apply {
                    setPadding(0, dp(ctx, 6), 0, dp(ctx, 10))
                },
            )
            val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(
                ClaudeTheme.makeTerracottaButton(ctx, actionLabel).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setOnClickListener {
                        dismissBannerInternal()
                        runCatching {
                            app.startActivity(Intent(app, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            })
                        }
                    }
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f).apply { marginEnd = dp(ctx, 8) },
            )
            row.addView(
                ClaudeTheme.makeStoneButton(ctx, dark, "连 Live").apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setOnClickListener {
                        dismissBannerInternal()
                        GeminiLiveProbe.launchGeminiApp(app, copyBriefFirst = true)
                    }
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f).apply { marginEnd = dp(ctx, 8) },
            )
            row.addView(
                ClaudeTheme.makeStoneButton(ctx, dark, "知道了").apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setOnClickListener { dismissBannerInternal() }
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f),
            )
            card.addView(row)
            wrap.addView(card)

            bannerView = wrap
            runCatching { wm.addView(wrap, lp) }.onFailure {
                bannerView = null
                bannerWm = null
            }
        }
    }

    private fun dismissBannerInternal() {
        val v = bannerView ?: return
        bannerView = null
        runCatching { bannerWm?.removeViewImmediate(v) }
        bannerWm = null
    }

    private fun goHome(app: Context) {
        runCatching {
            app.startActivity(Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }
    }
}
