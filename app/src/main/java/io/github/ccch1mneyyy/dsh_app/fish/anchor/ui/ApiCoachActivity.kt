package io.github.ccch1mneyyy.dsh_app.fish.anchor.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.ccch1mneyyy.dsh_app.fish.anchor.R
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ApiProviderPresets
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ContextRouterKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanSliceRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PorcelainTokens
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.ChatMessageRow
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoDb
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.YumaoPrefs
import io.github.ccch1mneyyy.dsh_app.fish.anchor.overlay.WindowOverlayGuard
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.AnchorA11yService
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.GeminiLiveProbe
import io.github.ccch1mneyyy.dsh_app.fish.anchor.service.YumaoApiAgent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * V13.1 First-Class In-App AI API Brain & Dispatcher (`AI 脑`):
 * - Zero copy-paste direct OpenAI-compatible conversation with tool calling (`READ_DETAILED_USAGE`, `UPDATE_CAMPAIGN`, `APPROVE_BREAK_PASS`, etc.).
 * - Collapsible top API configuration & 1-tap RTT latency ping card.
 * - 1-tap extraction of any AI reply straight into `Today_Relay_Queue`.
 */
class ApiCoachActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private var appliedThemeSig = ""
    private var configExpanded = false
    private var sending = false

    private lateinit var chatScroll: ScrollView
    private lateinit var chatCol: LinearLayout
    private lateinit var configPanel: LinearLayout
    private lateinit var statusPill: TextView
    private lateinit var inputEt: android.widget.EditText
    private lateinit var sendBtn: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ClaudeTheme.isDark(this)
        appliedThemeSig = ClaudeTheme.activeThemeSignature(this)
        ClaudeTheme.applyEdgeBars(window, false)
        configExpanded = YumaoPrefs.apiKey(this).isBlank()

        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ClaudeTheme.canvasGradientDrawable()
        }

        // Top Bar with safe status bar clearance
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(10))
        }
        topBar.addView(
            ClaudeTheme.makeGhostChip(this, false, "‹ 返回") { finish() },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(10)
            },
        )
        val titleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleCol.addView(ClaudeTheme.makeDisplayTitle(this, false, "内置 AI 调度主脑", 18.5f))
        statusPill = ClaudeTheme.makeMutedText(this, false, buildApiStatusText(), 11f).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        titleCol.addView(statusPill)
        topBar.addView(titleCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        topBar.addView(
            ClaudeTheme.makeGhostChip(this, false, "API 配置") {
                configExpanded = !configExpanded
                configPanel.visibility = if (configExpanded) View.VISIBLE else View.GONE
            },
        )
        root.addView(topBar)
        root.addView(ClaudeTheme.makeHairlineDivider(this, false))

        // Collapsible API Config & Real Connectivity Ping Card
        configPanel = buildConfigPanel(dp)
        configPanel.visibility = if (configExpanded) View.VISIBLE else View.GONE
        root.addView(configPanel)

        // Chat Transcript Area
        chatCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        chatScroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(chatCol)
        }
        root.addView(chatScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        // Quick Dispatch Prompt Chips
        val quickRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }
        val quickPrompts = listOf(
            "排2h切片" to "请读取我今天的客观用时与待办战役，只给我接下来 2 小时的 15m 接力切片清单（含名称/时长/唯一允许App）。",
            "验收刚才15m" to "我刚完成一个 15 分钟切片，请结合客观用时与挑战码状态严格验收，只问我 1 个防假动作核查问题。",
            "清淤72h杂念" to "请整理我最近未归类的碎碎念和 72h 现实事务，砍掉伪紧急焦虑，只给今天能 2 分钟消除的 1 个行动。",
            "找外脑Gemini" to "__EXTERNAL_GEMINI__",
        )
        quickPrompts.forEachIndexed { idx, (lbl, prompt) ->
            quickRow.addView(
                ClaudeTheme.makeGhostChip(this, false, lbl) {
                    if (prompt == "__EXTERNAL_GEMINI__") {
                        GeminiLiveProbe.dispatchToGeminiViaRouter(this, ContextRouterKind.SCHEDULE_DISPATCH)
                    } else {
                        sendMessageText(prompt)
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    if (idx < quickPrompts.lastIndex) marginEnd = dp(6)
                },
            )
        }
        root.addView(
            HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                addView(quickRow)
            },
        )

        // Bottom Input Bar (supports Doubao voice input cleanly)
        val inputBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                setStroke(dp(1).coerceAtLeast(1), ClaudeTheme.hairlineColor(false))
            }
            setPadding(dp(12), dp(8), dp(12), dp(12))
        }
        inputEt = ClaudeTheme.makeEditText(this, false, "直接语音或打字下达指令 / 汇报进度…").apply {
            maxLines = 4
        }
        inputBar.addView(
            inputEt,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) },
        )
        sendBtn = TextView(this).apply {
            text = "发送"
            gravity = Gravity.CENTER
            maxLines = 1
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = ClaudeTheme.thickTitleTypeface()
            setTextColor(Color.WHITE)
            background = ClaudeTheme.buttonBackground(this@ApiCoachActivity, ClaudeTheme.primaryCtaFill(false), ClaudeTheme.primaryCtaPressed(false), radiusDp = 14)
            setPadding(dp(16), dp(11), dp(16), dp(11))
            setOnClickListener {
                val txt = inputEt.text.toString().trim()
                if (txt.isNotEmpty()) {
                    inputEt.setText("")
                    sendMessageText(txt)
                }
            }
        }
        inputBar.addView(sendBtn)
        root.addView(inputBar)

        setContentView(root)
        renderMessages()
    }

    override fun onResume() {
        super.onResume()
        AnchorA11yService.ownUiResumed = true
        WindowOverlayGuard.dismissCapsule()
        if (appliedThemeSig != ClaudeTheme.activeThemeSignature(this)) {
            recreate()
        }
    }

    override fun onPause() {
        AnchorA11yService.ownUiResumed = false
        WindowOverlayGuard.showOrUpdateCapsule(this)
        super.onPause()
    }

    private fun buildApiStatusText(): String {
        val keyOk = YumaoPrefs.apiKey(this).isNotBlank()
        val model = YumaoPrefs.apiModel(this)
        val probeNote = YumaoApiAgent.lastApiProbeNote
        return if (!keyOk) "未填 API Key（点右上角 10 秒配好）" else "$model · $probeNote"
    }

    private fun buildConfigPanel(dp: (Int) -> Int): LinearLayout {
        val box = ClaudeTheme.makePorcelainCard(this, tintedMist = true, topAccentColor = ClaudeTheme.sapphire()).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(14), dp(10), dp(14), dp(6))
            }
        }
        box.addView(ClaudeTheme.makeSectionTitle(this, false, "OpenAI 兼容接口配置与真机测活"))

        val baseEt = ClaudeTheme.makeEditText(this, false, "Base URL (例: https://api.deepseek.com/v1)").apply {
            setText(YumaoPrefs.apiBaseUrl(this@ApiCoachActivity))
            setSingleLine(true)
        }
        val keyEt = ClaudeTheme.makeEditText(this, false, "API Key (sk-...)").apply {
            setText(YumaoPrefs.apiKey(this@ApiCoachActivity))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }
        val modelEt = ClaudeTheme.makeEditText(this, false, "模型名 (例: deepseek-chat)").apply {
            setText(YumaoPrefs.apiModel(this@ApiCoachActivity))
            setSingleLine(true)
        }

        // Preset pills
        val presetRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        ApiProviderPresets.PRESETS.take(4).forEachIndexed { idx, preset ->
            presetRow.addView(
                ClaudeTheme.makeGhostChip(this, false, preset.name) {
                    baseEt.setText(preset.baseUrl)
                    modelEt.setText(preset.defaultModel)
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    if (idx < 3) marginEnd = dp(6)
                },
            )
        }
        box.addView(
            HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                addView(presetRow)
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) },
        )

        box.addView(baseEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
        box.addView(keyEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
        box.addView(modelEt, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        val testResultTv = ClaudeTheme.makeMutedText(this, false, YumaoApiAgent.lastApiProbeNote, 11.5f).apply {
            setPadding(0, 0, 0, dp(8))
        }
        box.addView(testResultTv)

        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnRow.addView(
            ClaudeTheme.makeTerracottaButton(this, "保存并实测连通").apply {
                setOnClickListener {
                    YumaoPrefs.saveApiConfig(
                        this@ApiCoachActivity,
                        baseEt.text.toString(),
                        keyEt.text.toString(),
                        modelEt.text.toString(),
                    )
                    testResultTv.text = "正在发送实测请求…"
                    statusPill.text = "实测连通中…"
                    YumaoApiAgent.testApiConnectionAsync(this@ApiCoachActivity) { ok, _, detail ->
                        main.post {
                            testResultTv.text = detail
                            testResultTv.setTextColor(if (ok) ClaudeTheme.signalAccent() else ClaudeTheme.vermilion())
                            statusPill.text = buildApiStatusText()
                            if (ok) {
                                Toast.makeText(this@ApiCoachActivity, detail, Toast.LENGTH_SHORT).show()
                                configExpanded = false
                                configPanel.visibility = View.GONE
                            }
                        }
                    }
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f).apply { marginEnd = dp(8) },
        )
        btnRow.addView(
            ClaudeTheme.makeStoneButton(this, false, "收起").apply {
                setOnClickListener {
                    YumaoPrefs.saveApiConfig(
                        this@ApiCoachActivity,
                        baseEt.text.toString(),
                        keyEt.text.toString(),
                        modelEt.text.toString(),
                    )
                    configExpanded = false
                    configPanel.visibility = View.GONE
                    statusPill.text = buildApiStatusText()
                }
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.7f),
        )
        box.addView(btnRow)
        return box
    }

    private fun sendMessageText(text: String) {
        if (sending) {
            Toast.makeText(this, "上一条请求正在响应中…", Toast.LENGTH_SHORT).show()
            return
        }
        sending = true
        sendBtn.text = "思考中"
        renderMessages()
        YumaoApiAgent.sendUserMessage(this, text) { _, _ ->
            main.post {
                sending = false
                sendBtn.text = "发送"
                statusPill.text = buildApiStatusText()
                renderMessages()
            }
        }
    }

    private fun renderMessages() {
        val dp = { v: Int -> ClaudeTheme.dp(this, v) }
        val msgs = YumaoDb.get(this).recentChatMessages(30)
        chatCol.removeAllViews()
        if (msgs.isEmpty()) {
            val emptyCard = ClaudeTheme.makePorcelainCard(this, tintedMist = true, topAccentColor = ClaudeTheme.signalAccent())
            emptyCard.addView(ClaudeTheme.makeSectionTitle(this, false, "内置 AI 参谋就绪"))
            emptyCard.addView(
                ClaudeTheme.makeBodyText(
                    this,
                    false,
                    "无需来回复制粘贴：配置好 API Key 后，你可以直接在下方发语音或文字，AI 会读取你真实的手机用时账本、题库与未结战役，直接下发切片与批放风。",
                    13.5f,
                ),
            )
            chatCol.addView(emptyCard)
            return
        }
        val fmt = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone("Asia/Shanghai") }
        msgs.forEach { m ->
            addMessageBubble(m, fmt, dp)
        }
        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun addMessageBubble(m: ChatMessageRow, fmt: SimpleDateFormat, dp: (Int) -> Int) {
        val isUser = m.role == "user"
        val card = if (isUser) {
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    cornerRadius = dp(18).toFloat()
                    setColor(Color.parseColor(PorcelainTokens.INK_PRIMARY))
                }
                setPadding(dp(14), dp(11), dp(14), dp(11))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginStart = dp(36)
                    bottomMargin = dp(10)
                }
            }
        } else {
            ClaudeTheme.makePorcelainCard(this, tintedMist = false, topAccentColor = ClaudeTheme.sapphire()).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(16)
                    bottomMargin = dp(10)
                }
            }
        }

        val metaText = if (isUser) {
            "我 · ${fmt.format(Date(m.createdAt))}"
        } else {
            "${m.moodTag.ifBlank { "语锚主脑" }} · ${fmt.format(Date(m.createdAt))}"
        }
        card.addView(
            TextView(this).apply {
                text = metaText
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                typeface = ClaudeTheme.monoBoldTypeface()
                setTextColor(if (isUser) Color.argb(180, 255, 255, 255) else ClaudeTheme.inkMuted(false))
                setPadding(0, 0, 0, dp(4))
            },
        )
        card.addView(
            TextView(this).apply {
                text = m.content
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                typeface = ClaudeTheme.thickBodyTypeface()
                setTextColor(if (isUser) Color.WHITE else ClaudeTheme.inkPrimary(false))
                setLineSpacing(dp(4).toFloat(), 1.12f)
                setTextIsSelectable(true)
            },
        )
        if (!isUser && m.toolBadges.isNotEmpty()) {
            card.addView(
                ClaudeTheme.makeMutedText(this, false, m.toolBadges.joinToString(" · "), 11f).apply {
                    setTextColor(ClaudeTheme.signalAccent())
                    setPadding(0, dp(6), 0, 0)
                },
            )
        }
        if (!isUser && m.content.length >= 24) {
            card.addView(
                ClaudeTheme.makeGhostChip(this, false, "将这条回复切入今日 15m 队列") {
                    YumaoApiAgent.parseGeminiReplyToRelaySlicesAsync(this, m.content) { parsed, note ->
                        main.post {
                            if (parsed.isNotEmpty()) {
                                val day = YumaoDb.todayKey()
                                val nowTs = System.currentTimeMillis()
                                val rows = parsed.mapIndexed { idx, p ->
                                    PlanSliceRow(
                                        id = "sl_ai_${nowTs.toString(36)}_$idx",
                                        day = day,
                                        title = p.title,
                                        durationMin = p.durationMin,
                                        workProfileCode = p.profileCode,
                                        orderIndex = idx,
                                        createdAt = nowTs + idx,
                                    )
                                }
                                YumaoDb.get(this).replaceTodaySlices(rows, day)
                            }
                            Toast.makeText(this, note, Toast.LENGTH_LONG).show()
                        }
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(8)
                },
            )
        }
        chatCol.addView(card)
    }
}
