package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.Agent2ApiConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.bio.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * v28.3 Orchestrator Master 8-Gate Death-Verification Suite.
 * Gate 1: Model failover chain & non-truncating token caps (glm-5.4 / glm-5.3 / glm-5.2, zero deepseek default)
 * Gate 2: Real Full-Brain JSON protocol & zero static baseInner / 3-regex stubs
 * Gate 3: Universal Process Scheduler 4 primitives + 2 anti-explosion patches
 * Gate 4: Hard anti-bullshit closeout (blank/short receiptPtr hard-rejected)
 * Gate 5: 4-Source Hot-Path Ammo (<= 1400 chars) + Real FadeMem 14-day decay & pinned preservation
 * Gate 6: Evidence-gated 5D thinking trait promotion (>=2 quotes) & tombstone block
 * Gate 7: 5-part Gemini outbound/return ticket + Obsidian 03_Thinking_Models/ SecurityException
 * Gate 8: 4-Tab dock, Optical 3-tier touchpoints, zero built-in mic icon, OriginOS 6 keepalive, JS<->KT 0 missing
 */
class V283SchedulerAndAntiStubTest {
    private fun appDir(): File =
        listOf(File("app"), File(".")).first { File(it, "src/main/AndroidManifest.xml").exists() }

    private fun srcRoot(): File =
        File(appDir(), "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor")

    @Test
    fun gate1_modelChainDefaultsAndTokenCapsAreNonTruncating() {
        val cfg = Agent2ApiConfig()
        assertEquals("glm-5.4", cfg.activeModel)
        assertEquals("glm-5.3", cfg.system2Model)
        assertEquals("glm-5.4", cfg.docModel)
        assertTrue(cfg.modelsChain.containsAll(listOf("glm-5.4", "glm-5.3", "glm-5.2")))
        assertFalse("deepseek-v4.1-flash must NOT be in default failover chain", cfg.modelsChain.any { it.contains("deepseek", ignoreCase = true) })
        assertTrue("readTimeoutSec must accommodate glm-5.3 slow reasoning", cfg.readTimeoutSec >= 20)

        val roundTrip = Agent2ApiConfig.fromMap(cfg.copy(docModel = "deepseek-v4.1-flash").toMap())
        assertEquals("deepseek-v4.1-flash", roundTrip.docModel)

        val coord = File(srcRoot(), "service/BioCognitiveCoordinator.kt").readText(Charsets.UTF_8)
        assertFalse("Must remove legacy 420/220 truncating token cap", coord.contains("if (useSys2) 420 else 220"))
        assertTrue("Hot-path must use >= 950 / 1200 maxTokens", coord.contains("if (useSys2) 1200 else 950"))
    }

    @Test
    fun gate2_realFullBrainJsonAndZeroFakeStubTemplates() {
        val raw = """
            ```json
            {
              "inner_thought": "对方避开具体合同条款，竞争假设是怕问出坏结果或单纯拖延，必须先拉回书面回执。",
              "user_trait_signal": {"dimension": "信息核实习惯", "summary": "偏好先查外部一手条款", "quote": "我打算先看第4条原件"},
              "tom_delta": {"energy_delta": -5, "defensiveness_delta": 0.1, "top_avoided": "打12333核验"},
              "extracted_edges": [{"subject": "外包社保", "predicate": "口径", "object_val": "按最低档4511代缴"}],
              "memory_callbacks": ["Obsidian:社保核查清单"],
              "dispatch_actions": [
                {"type": "PARK_IDEA", "target_id": "", "title": "改配色", "value": "周末调主题", "reason": "F8冲动"},
                {"type": "ADD_PROCESS", "target_id": "", "title": "核实4511基数", "value": "拿到12333录音或工单", "reason": "缺一手回执"}
              ],
              "bubbles": ["先别慌，你打算先看合同原件是对的。", "打完12333把对方原话记下来扔给我。"]
            }
            ```
        """.trimIndent()

        val parsed = SocialPragmaticsAndAccEngine.parseFullBrainJson(raw)
        assertTrue(parsed.parsedFromJson)
        assertTrue(parsed.innerThought.contains("竞争假设"))
        assertEquals("信息核实习惯", parsed.userTraitSignal?.dimension)
        assertEquals(-5, parsed.tomDelta.energyDelta)
        assertEquals(1, parsed.extractedEdges.size)
        assertEquals("外包社保", parsed.extractedEdges[0].subject)
        assertEquals(1, parsed.memoryCallbacks.size)
        assertEquals(2, parsed.dispatchActions.size)
        assertTrue(parsed.dispatchActions[0].isTier1Auto)
        assertFalse(parsed.dispatchActions[1].isTier1Auto)
        assertEquals(2, parsed.bubbles.size)

        // Plain-text fallback must NOT synthesize fake inner_thought
        val plain = SocialPragmaticsAndAccEngine.parseFullBrainJson("直接说一句人话，先做最重要那件。")
        assertFalse(plain.parsedFromJson)
        assertEquals("", plain.innerThought)

        // Static anti-stub audit on BioCognitiveCoordinator.kt
        val coord = File(srcRoot(), "service/BioCognitiveCoordinator.kt").readText(Charsets.UTF_8)
        assertFalse("Fake baseInner string template must be deleted", coord.contains("val baseInner = \"[\${decoding.thinkingTier.name}]"))
        assertFalse("Hardcoded 3-regex extractTemporalEdgeFromText must be deleted", coord.contains("extractTemporalEdgeFromText"))
        assertTrue("Coordinator must call parseFullBrainJson", coord.contains("parseFullBrainJson"))
    }

    @Test
    fun gate3_schedulerFourPrimitivesAndTwoAntiExplosionPatches() {
        val now = 1_700_000_000_000L
        val fiveActive = (1..5).map { ProcessNode("p$it", "进程$it", ProcessState.READY, energyCost = 1, updatedMs = now) }
        assertFalse("6th active process must be hard-rejected", ProcessSchedulerEngine.canAddActiveProcess(fiveActive).ok)

        val fourActive = fiveActive.dropLast(1)
        assertTrue(ProcessSchedulerEngine.canAddActiveProcess(fourActive).ok)

        // Cycle detection (self-loop & A->B->C->A)
        assertFalse(ProcessSchedulerEngine.validateDependency(fourActive, "p1", "p1").ok)
        val cyclic = listOf(
            ProcessNode("a", "A", ProcessState.READY, dependsOnId = "c"),
            ProcessNode("b", "B", ProcessState.READY, dependsOnId = "a"),
            ProcessNode("c", "C", ProcessState.READY, dependsOnId = "b"),
        )
        assertFalse("Multi-hop cycle must be blocked", ProcessSchedulerEngine.validateDependency(cyclic, "a", "c").ok)

        // Block RUNNING when dependency is not DONE
        val depChain = listOf(
            ProcessNode("dep", "前置", ProcessState.READY),
            ProcessNode("cur", "后置", ProcessState.READY, dependsOnId = "dep"),
        )
        assertFalse(ProcessSchedulerEngine.canStartRunning(depChain, "cur").ok)
        val depDone = listOf(
            ProcessNode("dep", "前置", ProcessState.DONE, receiptPtr = "mail_ok"),
            ProcessNode("cur", "后置", ProcessState.READY, dependsOnId = "dep"),
        )
        assertTrue(ProcessSchedulerEngine.canStartRunning(depDone, "cur").ok)

        // Finite energy budget (auto-defer excess)
        val heavy = listOf(
            ProcessNode("e1", "紧迫", ProcessState.READY, deadlineMs = now + 3600_000L, energyCost = 2),
            ProcessNode("e2", "主线", ProcessState.RUNNING, energyCost = 2),
            ProcessNode("e3", "低优", ProcessState.READY, energyCost = 2),
        )
        val energyPlan = ProcessSchedulerEngine.scheduleWithinEnergyBudget(heavy, dailyBudget = 4, nowMs = now)
        assertEquals(4, energyPlan.usedEnergy)
        assertEquals(listOf("e1", "e2"), energyPlan.todayIds)
        assertEquals(listOf("e3"), energyPlan.deferredIds)

        // 90m cooldown blocks full reconcile, downgrades to in-place slice
        val cool = ProcessSchedulerEngine.evaluateReconcile(
            listOf(ProcessNode("r1", "主线", ProcessState.RUNNING, deferCount = 2)),
            lastReconcileMs = now - 30 * 60_000L,
            nowMs = now,
            driftLevel = 1,
        )
        assertTrue(cool.cooldownBlocked)
        assertFalse(cool.triggered)
        assertTrue(cool.actions.any { it.kind == ReconcileActionKind.DOWNSIZE_IN_PLACE })
        assertTrue("defer_count >= 2 must require binary decision", cool.actions.any { it.kind == ReconcileActionKind.REQUIRE_BINARY_DECISION })

        // Deadline < 60m bypasses 90m cooldown
        val urgent = ProcessSchedulerEngine.evaluateReconcile(
            listOf(ProcessNode("u1", "截止", ProcessState.RUNNING, deadlineMs = now + 40 * 60_000L)),
            lastReconcileMs = now - 10 * 60_000L,
            nowMs = now,
            driftLevel = 1,
        )
        assertTrue(urgent.urgentDeadlineBypass)
        assertTrue(urgent.triggered)
    }

    @Test
    fun gate4_blankShortOrFillerReceiptHardRejectedFromDone() {
        val node = ProcessNode("p1", "问清外包社保", ProcessState.WAITING_RECEIPT)
        assertFalse(ProcessSchedulerEngine.markProcessDone(node, "").ok)
        assertFalse(ProcessSchedulerEngine.markProcessDone(node, "  ").ok)
        assertFalse(ProcessSchedulerEngine.markProcessDone(node, "好了").ok)
        assertFalse("Filler '好了嘛' must be hard-rejected", ProcessSchedulerEngine.markProcessDone(node, "好了嘛").ok)
        assertFalse("Filler '搞定了' must be hard-rejected", ProcessSchedulerEngine.markProcessDone(node, "搞定了").ok)
        assertFalse("Filler 'ok' must be hard-rejected", ProcessSchedulerEngine.markProcessDone(node, "ok").ok)
        val ok = ProcessSchedulerEngine.markProcessDone(node, "12333工单#8821书面回复")
        assertTrue(ok.ok)
        assertEquals(ProcessState.DONE, ok.updatedNode?.state)
    }

    @Test
    fun gate5_fourSourceAmmoCapAndRealFadeMemDecay() {
        val now = 200L * 86_400_000L
        val scenes = listOf(
            MemSceneModel("hot", "近期主线", "正在核对合同条款", 2, pinned = false, qValue = 0.6, availability = 1.0, updatedMs = now - 14L * 86_400_000L),
            MemSceneModel("cold", "陈年琐事", "两个月前随口聊过", 1, pinned = false, qValue = 0.4, availability = 1.0, updatedMs = now - 60L * 86_400_000L),
            MemSceneModel("pin", "铁律红线", "绝对不靠空想做决定", 5, pinned = true, qValue = 0.9, availability = 1.0, updatedMs = now - 60L * 86_400_000L),
        )
        val fade = HippocampusEngramEngine.applyFadeMetabolism(scenes, now, tauDays = 14.0, coldThreshold = 0.18)
        val hotAfter = fade.updatedScenes.first { it.id == "hot" }
        val coldAfter = fade.updatedScenes.first { it.id == "cold" }
        val pinAfter = fade.updatedScenes.first { it.id == "pin" }
        assertEquals(0.3679, hotAfter.availability, 0.01)
        assertTrue("60d unpinned scene must fall below 0.18 cold archive", coldAfter.availability < 0.18)
        assertEquals("pinned scene must NEVER decay", 1.0, pinAfter.availability, 1e-9)
        assertEquals(1, fade.coldArchivedScenes.size)
        assertEquals(1, fade.pinnedCount)

        // Ensure cold scene is excluded from supplyMemoryContext
        val supply = HippocampusEngramEngine.supplyMemoryContext("陈年琐事", emptyList(), fade.updatedScenes, emptyList(), emptyList(), now)
        assertFalse(supply.renderedAnchor.contains("陈年琐事"))

        // 4-Source Hot Ammo <= 1400 chars with all 4 sections present
        val ammo = HippocampusEngramEngine.buildFourSourceHotAmmo(
            usageSummary = "Top5: 微信20m、浏览器15m | 学习10m/娱乐5m",
            obsidianHits = listOf("社保核查: 查第4条派遣方"),
            activeProcesses = listOf(ProcessNode("p1", "核查社保", ProcessState.RUNNING, energyCost = 2)),
            activeEdges = listOf(TemporalEdgeModel("e1", "社保", "口径", "4511最低档", now)),
            invalidatedEdges = emptyList(),
            promotedTraits = listOf("信息核实习惯" to "倾向抓书面证据", "已被墓碑维度" to "不该出现"),
            hotScenes = fade.hotScenes,
            tombstones = listOf(TombstoneModel("t1", "已被墓碑维度", "用户拒绝", now)),
            randomSeed = 7L,
            maxChars = 1400,
        )
        assertTrue(ammo.rendered.length <= 1400)
        assertTrue(ammo.rendered.contains("[1.手机用量与体感]"))
        assertTrue(ammo.rendered.contains("[2.Obsidian笔记]"))
        assertTrue(ammo.rendered.contains("[3.活进程与双时态]"))
        assertTrue(ammo.rendered.contains("[4.特质与远期闪回]"))
        assertFalse("Tombstoned trait must be excluded from ammo", ammo.rendered.contains("已被墓碑维度"))
    }

    @Test
    fun gate6_traitEvidenceThresholdAndTombstoneGate() {
        val dbSrc = File(srcRoot(), "data/CognitiveCoreDb.kt").readText(Charsets.UTF_8)
        assertTrue("CognitiveCoreDb must upgrade to v2 with process_board & thinking_traits", dbSrc.contains("DB_VERSION = 2") && dbSrc.contains("process_board") && dbSrc.contains("thinking_traits"))
        assertTrue("Trait promotion MUST require >= 2 independent quotes", dbSrc.contains("val promoted = quotes.size >= 2"))
        assertTrue("Traits query MUST filter out tombstones", dbSrc.contains("HippocampusEngramEngine.matchesTombstone"))
    }

    @Test
    fun gate7_fivePartGeminiTicketReturnParsingAndWriteGuard() {
        val ticket = GeminiHandoffBridge.buildOutboundTicket(
            activeBoardMd = "# 当前活战局\n- 锚点：核查4511社保",
            recentTurns = listOf("我：外包说最低档交", "语锚：先别猜，拿条款"),
            knownFacts = listOf("外包合同由派遣方代缴"),
            unknowns = listOf("当地最低基数是否合法", "单位统筹能否转嫁"),
            exitProofSpec = "拿到12333书面口径或HR回复截图",
            usageSummary = "学习12m / 娱乐4m",
            obsidianHits = listOf("劳动法笔记: 禁止单位统筹转嫁"),
            focusedQuestion = "怎么温和但钉死问出缴纳基数？",
            ticketId = "TK-9A2F",
            targetProcessTitle = "核查外包社保",
        )
        assertEquals("TK-9A2F", ticket.ticketId)
        assertTrue(ticket.payload.contains("【1. 工单 #TK-9A2F"))
        assertTrue(ticket.payload.contains("【2. 最近对话脉络】"))
        assertTrue(ticket.payload.contains("【3. 已知 / 待破黑盒 / 已排除死路 / 退出验收标准】"))
        assertTrue(ticket.payload.contains("【4. 现实佐证"))
        assertTrue(ticket.payload.contains("【5. 本次唯一聚焦问题与回传格式】"))
        assertTrue(ticket.payload.contains("[回传尾标 #TK-9A2F]"))

        val ret = GeminiHandoffBridge.parseReturnTicket(
            """
            建议直接发这句确认基数与主体。
            [回传尾标 #TK-9A2F]
            结论：最低档4511必须与实际工资核算核对，不得由个人承担单位部分。
            下一步物理动作：把这句问话发给HR并截图留存。
            需核验回执：HR明确回复缴纳主体与基数的聊天截图。
            """.trimIndent(),
        )
        assertEquals("TK-9A2F", ret.ticketId)
        assertTrue(ret.conclusion.contains("4511"))
        assertTrue(ret.nextAction.contains("HR"))
        assertTrue(ret.proofNeeded.contains("截图"))

        var threw = false
        try {
            ObsidianWriteGuard.assertSafeWritePath("03_Thinking_Models/illegal.md")
        } catch (_: SecurityException) {
            threw = true
        }
        assertTrue("Writing to 03_Thinking_Models/ MUST throw SecurityException", threw)
    }

    @Test
    fun gate8_threeGoldenTabsHubOpticalUiZeroMicKeepaliveAndBridgeComplete() {
        val html = File(appDir(), "src/main/assets/next/index.html").readText(Charsets.UTF_8)
        val css = File(appDir(), "src/main/assets/next/components.css").readText(Charsets.UTF_8)
        val js = File(appDir(), "src/main/assets/next/app.js").readText(Charsets.UTF_8)
        val main = File(srcRoot(), "ui/MainActivity.kt").readText(Charsets.UTF_8)
        val policySrc = File(srcRoot(), "core/RuntimePolicyModels.kt").readText(Charsets.UTF_8)
        val prefsSrc = File(srcRoot(), "data/NextPrefs.kt").readText(Charsets.UTF_8)

        // V9-92 / v28.4: Strictly 3 Golden Tabs + Right Compass Hub ◎ opening #sheetHubDrawer
        assertEquals("Bottom dock must have strictly 3 golden tabs", 3, Regex("""class="dock-tab\b""").findAll(html).count())
        assertTrue("Global compass hub button & drawer must exist", html.contains("id=\"btnOpenHubDrawer\"") && html.contains("id=\"sheetHubDrawer\""))
        assertTrue("Dedicated AI chat page tabP04Chat must exist", html.contains("id=\"tabP04Chat\""))
        assertTrue("Settings multi-role model pickers must exist", html.contains("cfgA2Sys2Model") && html.contains("cfgA2DocModel") && html.contains("btnProbeA2"))

        // M6 Editorial Parallax Horizon Rails + V10 Atelier Tickets & Braun Organ Deck + P0-3 Pending Banner
        assertTrue("Matters horizon rail (主线/全景/印章) must exist", html.contains("id=\"mattersHorizonRail\"") && html.contains("id=\"v10TicketBoard\"") && html.contains("id=\"v10StampView\""))
        assertTrue("Brain horizon rail (对话/记忆星盘/器官仪/睡眠志) must exist", html.contains("id=\"brainHorizonRail\"") && html.contains("id=\"brainStarSubView\"") && html.contains("id=\"brainSleepSubView\""))
        assertTrue("Braun organ deck & vernier slider must exist", html.contains("id=\"v10EngineSlider\"") && html.contains("id=\"toggleBraunDmn\""))
        assertTrue("P0-3 pending Gemini return confirmation banner must exist", html.contains("id=\"v10GeminiPendingCard\"") && html.contains("id=\"btnGpApply\""))

        // P0-2 safety defaults: grayscale off by default & 30m curfew bypass persisted
        assertTrue("Grayscale detox must default to FALSE", policySrc.contains("grayscaleDetoxEnabled: Boolean = false"))
        assertTrue("NextPrefs must persist curfewBypassUntilMs", prefsSrc.contains("curfewBypassUntilMs"))

        // 3-tier optical touchpoints + draft manuscript + clipboard magnet
        assertTrue(html.contains("sheetOpticalAsk") && html.contains("sheetOpticalArc") && html.contains("sheetOpticalField"))
        assertTrue(html.contains("sheetDraftManuscript") && html.contains("v8ClipMagnet"))
        assertTrue(js.contains("toggleOrigamiAnnotate") && js.contains("openOpticalField"))

        // Zero built-in microphone / waveform button in composer
        val composerIdx = html.indexOf("id=\"bioComposer\"")
        assertTrue(composerIdx > 0)
        val composerSlice = html.substring(composerIdx, (composerIdx + 1200).coerceAtMost(html.length))
        assertFalse("Composer must NOT contain built-in microphone/voice button", composerSlice.contains("唤起语音") || composerSlice.contains("x1=\"14\" y1=\"9\" x2=\"14\" y2=\"15\""))

        // Keepalive & banned string redlines
        assertTrue(main.contains("releaseWebViewMemory") && main.contains("45_000L"))
        assertFalse(main.contains("excludeFromRecents"))
        assertFalse(css.contains("!important", ignoreCase = true) || css.contains("#F4F1EA", ignoreCase = true))
        assertFalse(html.contains("峰价") || html.contains("谷价"))

        // JS -> KT NextBridge 0 missing
        val called = Regex("""\bB\.([a-zA-Z0-9_]+)\s*\(""").findAll(js).map { it.groupValues[1] }.toSet()
        val declared = Regex("""@JavascriptInterface\s+fun\s+([a-zA-Z0-9_]+)\s*\(""").findAll(main).map { it.groupValues[1] }.toSet()
        val missing = called - declared
        assertTrue("JS->KT NextBridge missing methods: $missing", missing.isEmpty())

        // Self-audit & v28.4 regressions locked
        val apiSrc = File(srcRoot(), "service/Agent2ApiClient.kt").readText(Charsets.UTF_8)
        val coordSrc = File(srcRoot(), "service/BioCognitiveCoordinator.kt").readText(Charsets.UTF_8)
        assertTrue("Three-golden-tab dock MUST define repeat(3, 1fr) grid", css.contains("grid-template-columns: repeat(3, 1fr)"))
        assertTrue("Chat tab pane MUST clear inherited bottom padding", css.contains("padding-bottom: 0;"))
        assertTrue("docModel MUST be actively wired through summarizeWithDocModel", apiSrc.contains("fun summarizeWithDocModel") && apiSrc.contains("role = \"doc\"") && coordSrc.contains("summarizeWithDocModel"))
        assertTrue("Reconcile loop MUST be actively callable via triggerReconcileNow & undoLastAutoReconcile", coordSrc.contains("fun triggerReconcileNow") && coordSrc.contains("fun undoLastAutoReconcile") && main.contains("fun bioUndoLastReconcile()"))
        assertTrue("Live FadeMem stats MUST compute from SQLite scenes instead of cold-start zeros", coordSrc.contains("val liveCold = allScenes.count"))
        assertTrue("Chat UX polish: thinking row, dynamic draft origin, pointercancel guards", js.contains("bioThinkingRow") && js.contains("activeDraftOrigin = String(bubbles") && js.contains("onpointercancel"))
        assertTrue("Settings MUST expose explicit role target pills & Plate 85 evidence/slots", html.contains("cfgA2RoleTargetBar") && html.contains("optAskEvidence") && html.contains("optAskSentence") && html.contains("btnTriggerReconcile"))

        // Tab 1 restores v27.7.0 journey-feed; Tab 2 houses AI Brain 4-chapter rail
        val tab1Start = html.indexOf("id=\"tabP01\"")
        val tab2Start = html.indexOf("id=\"tabP02\"")
        assertTrue("tabP01 must appear before tabP02", tab1Start > 0 && tab2Start > tab1Start)
        val tab1Html = html.substring(tab1Start, tab2Start)
        assertTrue("Tab 1 MUST restore visible journey-feed & hero-stop-card", tab1Html.contains("class=\"journey-feed\"") && tab1Html.contains("class=\"hero-stop-card\""))
        assertFalse("Tab 1 MUST NOT wrap journey-feed inside legacy hidden container", tab1Html.contains("Legacy compatibility containers kept hidden"))
        assertTrue("AI Brain tab MUST include 4-chapter rail (对话 / 记忆星盘 / 器官仪 / 睡眠志)", html.contains("id=\"btnBrainSubChat\"") && html.contains("id=\"btnBrainSubHub\"") && html.contains("id=\"brainHubSubView\""))
    }
}
