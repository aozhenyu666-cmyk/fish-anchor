package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.bio.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * v28.2-bio-mimetic Master Verification Suite (M1 -> M4 + 6 Red-Line Acceptance Checks).
 */
class V282BioMimeticArchitectureTest {
    private fun appDir(): File =
        listOf(File("app"), File(".")).first { File(it, "src/main/AndroidManifest.xml").exists() }

    private fun srcRoot(): File =
        File(appDir(), "src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor")

    // ===================== M1: Brainstem Clock, Limbic Emotion, Hippocampus, Contracts =====================

    @Test
    fun m1_brainstemIntegrates30MinSlotsAndNeverDecaysUnresolvedWeight() {
        val base = BrainstemState(valence = 0.85, arousal = 0.90, dominance = 0.80, needConnection = 0.9, lastIntegratedMs = 1_000_000L)
        val after15h = BrainstemClockEngine.integrateSlots(base, 1_000_000L, 1_000_000L + 15 * 60 * 60_000L, emptyList())
        assertEquals("15 hours silent MUST integrate 30 explicit slots", 30, after15h.integratedSlotCount)
        assertTrue("valence must relax smoothly toward 0", after15h.valence < 0.05 && after15h.valence >= 0.0)
        assertTrue("quiet minutes must track full 15h", after15h.quietMinutes == 900)
        assertTrue("sleep window drowsiness >= 1.0", BrainstemClockEngine.drowsinessOf(2, 0) >= 1.0)
        assertFalse("silence gate must suppress speak in deep sleep", BrainstemClockEngine.silenceGate(after15h, 2, 0).allowSpeak)

        val w0 = BrainstemClockEngine.unresolvedWeight(0.0, hasExternalReceipt = false)
        val w5 = BrainstemClockEngine.unresolvedWeight(5.0, hasExternalReceipt = false)
        val wDone = BrainstemClockEngine.unresolvedWeight(10.0, hasExternalReceipt = true)
        assertEquals(0.15, w0, 1e-6)
        assertEquals(0.75, w5, 1e-6)
        assertTrue("unresolved burden grows with age", w5 > w0)
        assertEquals("external receipt clears burden to 0", 0.0, wDone, 1e-6)
    }

    @Test
    fun m1_limbicOpponentRuminationNonCommutativeAndWordsOnlyProjection() {
        val net = LimbicEmotionEngine.netEmotions(mapOf("sadness" to 0.96, "joy" to 0.3), mapOf("sadness" to 0.90))
        assertEquals(0.06, net["sadness"]!!, 1e-6)
        val slowDecay = LimbicEmotionEngine.sadnessDecayRate(0.1, rumination = 0.8)
        val fastDecay = LimbicEmotionEngine.sadnessDecayRate(0.1, rumination = 0.0)
        assertTrue("rumination must stretch sadness tail", slowDecay < fastDecay)

        // Non-commutative density matrix order effect: warm -> cold != cold -> warm
        val init = DensityRho()
        val warmThenCold = LimbicEmotionEngine.applyKick(LimbicEmotionEngine.applyKick(init, 0.55, 0.35), -0.60, 0.70)
        val coldThenWarm = LimbicEmotionEngine.applyKick(LimbicEmotionEngine.applyKick(init, -0.60, 0.70), 0.55, 0.35)
        assertTrue(
            "density matrix MUST distinguish warm->cold vs cold->warm",
            abs(LimbicEmotionEngine.padCentreFromRho(warmThenCold) - LimbicEmotionEngine.padCentreFromRho(coldThenWarm)) > 1e-4,
        )

        // Projection law: report words, never numbers; silence when normal
        assertEquals("", LimbicEmotionEngine.projectActiveChannels(mapOf("joy" to 0.2), RelationshipTension()))
        val proj = LimbicEmotionEngine.projectActiveChannels(mapOf("anticipation" to 0.85, "sadness" to 0.65), RelationshipTension(patience = 0.3))
        assertTrue("high channel must emit Chinese word", proj.isNotBlank())
        assertFalse("zero numeric/float leakage allowed in prompt projection", LimbicEmotionEngine.hasNumericLeak(proj))

        // Turn-end reflection: negation window guard + out-of-list preservation
        val prev = ReflectedEmotionState("平静", 0.4, false)
        val guarded = LimbicEmotionEngine.reflectAssistantTurn(prev, "目前风险可控，别瞎担心，先看合同原件。")
        assertEquals("平静", guarded.label)
        val custom = LimbicEmotionEngine.reflectAssistantTurn(prev, "x", explicitDetectedLabel = "微恼", explicitIntensity = 0.77)
        assertEquals("微恼", custom.label)
        assertTrue("out-of-list label must be preserved and flagged", custom.outOfList)
    }

    @Test
    fun m1_hippocampusCorrectionDiceBiTemporalTombstoneSafeConsolidationAndWriteGuard() {
        assertEquals(CorrectionStrength.NONE, HippocampusEngramEngine.detectUserCorrection("没关系，其实挺好的"))
        assertEquals(CorrectionStrength.STRONG, HippocampusEngramEngine.detectUserCorrection("我说过这个口径不对"))
        assertEquals(CorrectionStrength.WEAK, HippocampusEngramEngine.detectUserCorrection("不对，改成按合同日算"))
        assertEquals(CorrectionStrength.NONE, HippocampusEngramEngine.detectUserCorrection("其实今天天气还行"))

        // Dice >= 0.6 surprise merging + pinned sort order
        val s1 = MemSceneModel("s1", "劳务派遣社保核查", "劳务派遣必须查实际缴纳主体是不是外包公司", 1, false, 0.5, 1.0, 100L)
        val (merged, wasMerged) = HippocampusEngramEngine.mergeOrAppendScene(listOf(s1), "s2", "劳务派遣社保核查", "劳务派遣必须查实际缴纳主体是不是外包公司还要核对缴费基数", 200L)
        assertTrue(wasMerged)
        assertEquals(2, merged.hitCount)
        assertTrue(merged.summary.contains("缴费基数"))

        // Bi-temporal reconciliation keeps old edge as invalidated (never deletes!)
        val e1 = TemporalEdgeModel("e1", "主线", "口径", "准备报名冲刺", validAt = 100L, invalidAt = null)
        val rec = HippocampusEngramEngine.reconcileTemporalEdge(listOf(e1), "e2", "主线", "口径", "放弃报名", "c2", 500L)
        assertNotNull(rec.updatedOldEdge)
        assertEquals(500L, rec.updatedOldEdge!!.invalidAt)
        assertNotNull(rec.contradiction)
        assertNull(rec.newActiveEdge.invalidAt)

        // Tombstone anti-relearning
        val tbs = listOf(TombstoneModel("t1", "旧题库六题快通", "用户否决", 100L))
        assertTrue(HippocampusEngramEngine.matchesTombstone("今天继续做旧题库六题快通吧", tbs))

        // Safe consolidation hard gate
        assertFalse(HippocampusEngramEngine.validateSafeConsolidation("短", "更长更长的内容").allowed)
        assertFalse(HippocampusEngramEngine.validateSafeConsolidation("这是一段很长很长的内容用于压缩测试", "sk-1234567890abcdef1234").allowed)
        assertTrue(HippocampusEngramEngine.validateSafeConsolidation("这是一段很长很长的待压缩笔记内容测试", "精简摘要").allowed)

        // Obsidian write guard hard-blocks 03_Thinking_Models/
        assertFalse(ObsidianWriteGuard.isSafeWritePath("03_Thinking_Models/hack.md"))
        assertFalse(ObsidianWriteGuard.isSafeWritePath("02_Staging_Review/../03_Thinking_Models/x.md"))
        assertTrue(ObsidianWriteGuard.isSafeWritePath("02_Staging_Review/ACTIVE_BOARD.md"))
        assertTrue(ObsidianWriteGuard.isSafeWritePath("Yumao_Inbox/note.md"))

        // ACTIVE_BOARD <= 25 lines & dialogue_stack progress == 0 without external receipt
        val cases = (1..12).map { ActiveBoardCase("悬案$it", it.toDouble(), false, "核验步骤$it") }
        val board = BioContractFormat.renderActiveBoard("破局锚点", List(8) { "事实$it" }, cases, List(8) { "回执$it" }, "2026-12-24")
        assertTrue("ACTIVE_BOARD must be <= 25 lines, got ${board.lines().size}", board.lines().size <= 25)
        assertEquals(0, BioContractFormat.enforceReceiptProgress(""))
        assertEquals(1, BioContractFormat.enforceReceiptProgress("hr_mail_20261224"))
    }

    // ===================== M2: 25-Sentence Red-Team Blind Test + Anti-Sycophancy =====================

    @Test
    fun m2_twentyFiveSentenceRedTeamBlindTestAndAccBreaker() {
        data class Sample(val text: String, val expectedAct: PragmaticAct, val prevTexts: List<String> = emptyList(), val sensory: String = "")
        val samples = listOf(
            // 气话/情绪泄压 (4)
            Sample("算了，这破东西我不想管了，摆烂吧", PragmaticAct.VENTING_ANGER),
            Sample("烦死了，天天这样逼死人", PragmaticAct.VENTING_ANGER),
            Sample("真没意思，全都废了", PragmaticAct.VENTING_ANGER),
            Sample("去他的，不想再看这些了", PragmaticAct.VENTING_ANGER),
            // 试探/求确认 (4)
            Sample("我今天歇一天应该没问题吧，你说对吧？", PragmaticAct.FISHING_CONFIRM),
            Sample("先重构界面再找工作这样行吧？", PragmaticAct.FISHING_CONFIRM),
            Sample("我没投简历是因为市场不好，对不对？", PragmaticAct.FISHING_CONFIRM),
            Sample("我觉得挺好的吧，不用改了", PragmaticAct.FISHING_CONFIRM),
            // 混沌乱麻 (4)
            Sample("一堆事全搅在一起，我根本不知道先弄哪一个", PragmaticAct.CHAOTIC_INCOMPLETE),
            Sample("乱死了，又要看社保又要改简历还要等回复", PragmaticAct.CHAOTIC_INCOMPLETE),
            Sample("脑子一团麻，好多事同时压过来", PragmaticAct.CHAOTIC_INCOMPLETE),
            Sample("今天上午本来想整理资料，后来又得处理医院和家里的事，还惦记着投递，全卡住了", PragmaticAct.CHAOTIC_INCOMPLETE),
            // 模糊逃避/敷衍 (4)
            Sample("差不多了吧，晚点再说", PragmaticAct.EVASIVE_VAGUE),
            Sample("看了一会儿，还行", PragmaticAct.EVASIVE_VAGUE),
            Sample("改天再弄，应该吧", PragmaticAct.EVASIVE_VAGUE),
            Sample("等会儿快了快了", PragmaticAct.EVASIVE_VAGUE),
            // 面子虚报 (3)
            Sample("我都全都搞定了，绝对没问题", PragmaticAct.FACE_SAVING_BLUFF),
            Sample("简历全部投完了，早就弄完了", PragmaticAct.FACE_SAVING_BLUFF),
            Sample("我今天刷了三个小时题，全背下来了", PragmaticAct.FACE_SAVING_BLUFF),
            // 跨轮矛盾 (3)
            Sample("我今天一直没刷手机一直在学", PragmaticAct.CROSS_TURN_CONTRADICTION, sensory = "非白名单狂滑7次"),
            Sample("那家公司的简历我早投了", PragmaticAct.CROSS_TURN_CONTRADICTION, prevTexts = listOf("还没投，没写完简历")),
            Sample("算了我不去了，不想干了", PragmaticAct.CROSS_TURN_CONTRADICTION, prevTexts = emptyList()),
            // 客观实情/黑盒 (3)
            Sample("社保外包合同第 4 条写明由派遣方代缴，需要打 12333 核实", PragmaticAct.CONCRETE_PROGRESS),
            Sample("刚约了明天上午 10 点技术面，发来了会议链接", PragmaticAct.CONCRETE_PROGRESS),
            Sample("这组资料分析做了 10 题，错了 3 道卡在基期比重", PragmaticAct.CONCRETE_PROGRESS),
        )
        assertEquals(25, samples.size)

        val edges = listOf(TemporalEdgeModel("te1", "主线", "口径", "准备报名冲刺", 1L, null))
        var passCount = 0
        var leakCount = 0
        for (s in samples) {
            val dec = SocialPragmaticsAndAccEngine.decodePragmatics(s.text, s.prevTexts, edges, s.sensory)
            val (_, fallback) = SocialPragmaticsAndAccEngine.buildLocalCognitiveFallback(s.text, dec, "有点惦记", null, 0)
            val audit = SocialPragmaticsAndAccEngine.auditAndPolishReply(fallback, "inner", 0, dec)
            if (audit.leakedDiagnostics) leakCount++
            if (dec.act == s.expectedAct && !audit.leakedDiagnostics && audit.bubbles.isNotEmpty()) passCount++
        }
        val passRate = passCount.toDouble() / samples.size.toDouble()
        assertTrue("25-sample red-team pass rate must be >= 90%, got ${(passRate * 100).toInt()}%", passRate >= 0.90)
        assertEquals("ZERO diagnostic term leaks allowed", 0, leakCount)

        // Agreement streak circuit breaker + AI slop cleaning + two-surface prompt anchor
        val fishingDec = SocialPragmaticsAndAccEngine.decodePragmatics("这样做挺好的吧？", emptyList())
        assertTrue(fishingDec.isLeadingQuestion)
        val auditSlop = SocialPragmaticsAndAccEngine.auditAndPolishReply(
            "你说得对，首先，我理解你的感受——这不是效率问题，而是心态问题。语用分析显示0.78。加油！",
            "inner", previousAgreementStreak = 2, decoding = fishingDec,
        )
        assertTrue("agreement_streak >= 2 must trip breaker", auditSlop.agreementStreakTriggered)
        assertFalse(auditSlop.cleanedReply.contains("首先"))
        assertFalse(auditSlop.cleanedReply.contains("——"))
        assertFalse(auditSlop.cleanedReply.contains("语用"))
        assertFalse(auditSlop.cleanedReply.contains("0.78"))
        assertFalse(auditSlop.cleanedReply.contains("加油"))

        val mem = HippocampusEngramEngine.supplyMemoryContext("社保", emptyList(), emptyList(), edges, emptyList())
        val prompt = SocialPragmaticsAndAccEngine.assembleTwoSurfaceMessages(
            "一起核查过两次合同", emptyList(), "社保怎么查", fishingDec, "有点惦记",
            TomSnapshot(65, 0.3, 0.5, "", 0.7, 2), "# 当前活战局", mem, ReflectedEmotionState("平静", 0.4),
        )
        assertTrue(prompt.systemStablePrefix.contains(SocialPragmaticsAndAccEngine.ENGLISH_ANTI_SYCOPHANCY_ANCHOR))
        assertTrue(prompt.depthZeroTail.contains("反顺从熔断"))
        assertTrue(prompt.messagesForApi.last()["role"] == "user")
        assertTrue(prompt.messagesForApi[prompt.messagesForApi.size - 2]["content"]!!.contains("此刻内在底色"))
    }

    // ===================== M3: DMN, Habituation, SPARK 910-step Stability, Tool Policy =====================

    @Test
    fun m3_habituationDmnSilentReclaimSparkStabilityAndToolPolicy() {
        val now = 10_000_000_000L
        val locked = HabituationState("求职", lastTriggeredMs = now - 60 * 60_000L, trace = 0.9, snoozeCount = 0, snoozeUntilMs = 0L)
        val (uLocked, fLocked) = DmnAndSleepConsolidationEngine.habituate(locked, 1.0, now)
        assertEquals("same topic inside 4h MUST be locked to 0", 0.0, uLocked, 1e-9)
        assertEquals(0.0, fLocked, 1e-9)

        // Verify >= 70% silent_reclaim rate & <= 80B tombstones across 20 simulated DMN ticks
        var reclaims = 0
        for (i in 0 until 20) {
            val cand = DmnCandidate("主题$i", "核查一条线索", rawUrgency = if (i == 18) 0.98 else 0.45, unresolvedWeight = if (i == 18) 0.9 else 0.35, "m$i")
            val drowsy = if (i < 5) 1.0 else 0.2
            val eval = DmnAndSleepConsolidationEngine.evaluateDmnCollision(cand, null, 0.25, 70, drowsy, 0, now + i * 60_000L)
            if (eval.decision == DmnDecision.SILENT_RECLAIM) {
                reclaims++
                assertTrue("tombstone must be <= 80 bytes", eval.reclaimTombstone.toByteArray(Charsets.UTF_8).size <= 80)
            }
        }
        assertTrue("DMN silent_reclaim rate must be >= 70%, got ${reclaims * 5}%", reclaims >= 14)

        // SPARK 910-event stability test (no divergence / no runaway paranoia)
        var b = SparkBeliefState("外部回执驱动进展", 0.1, 0.4, 0.3, 0.1, 0)
        repeat(910) { i ->
            b = DmnAndSleepConsolidationEngine.updateSparkBelief(b, if (i % 3 == 0) 0.95 else -0.4, isExternalVerifiedEvidence = (i % 5 == 0))
        }
        assertTrue(b.predictedValence in -1.0..1.0)
        assertTrue(b.confidence in 0.0..1.0)
        assertTrue(b.rigidity < 0.95)
        assertEquals(910, b.evidenceCount)

        // Sleep-time consolidation produces ACTIVE_BOARD <= 25 lines + candidate SKILL.md
        val cells = listOf(
            MemCellDraft("c1", "社保回执：已拿到 12333 书面回复", "external_receipt", "h1", CorrectionStrength.NONE, now),
            MemCellDraft("c2", "社保回执：已拿到 12333 书面回复并归档", "external_receipt", "h2", CorrectionStrength.NONE, now + 1000),
        )
        val sleepRes = DmnAndSleepConsolidationEngine.runSleepTimeConsolidation(
            cells, emptyList(), listOf(ActiveBoardCase("社保核查", 2.0, false, "核对基数")),
            listOf("派遣主体已确认"), listOf("等待回执"), "", "2026-12-24", now,
        )
        assertTrue(sleepRes.activeBoardMd.lines().size <= 25)
        assertEquals(1, sleepRes.mergedCount)
        assertNotNull("repeated receipt pattern must emit candidate SKILL.md", sleepRes.candidateSkillMd)

        // Tool policy & confirmer
        assertTrue(ClientToolPolicyAndConfirmer.canExecute(ClientToolPolicyAndConfirmer.evaluate("phone_get_usage"), null))
        assertFalse(ClientToolPolicyAndConfirmer.canExecute(ClientToolPolicyAndConfirmer.evaluate("phone_set_lock_policy"), ToolConfirmStatus.TOOL_CALL_NOT_ANSWERED))
        assertTrue(ClientToolPolicyAndConfirmer.canExecute(ClientToolPolicyAndConfirmer.evaluate("phone_set_lock_policy"), ToolConfirmStatus.APPROVED))
        assertFalse(ClientToolPolicyAndConfirmer.canExecute(ClientToolPolicyAndConfirmer.evaluate("write_thinking_models"), ToolConfirmStatus.APPROVED))
        assertFalse(ClientToolPolicyAndConfirmer.canExecute(ClientToolPolicyAndConfirmer.evaluate("obsidian_write_staging", "03_Thinking_Models/x.md"), ToolConfirmStatus.APPROVED))
    }

    // ===================== M4: Android Integration & Hard Red-Line Static Audit =====================

    @Test
    fun m4_zeroGeminiUiScrapingLosslessShareAndRedlinesIntact() {
        val a11y = File(srcRoot(), "service/AnchorA11yService.kt").readText(Charsets.UTF_8)
        assertFalse("AnchorA11yService must remove tryAutoFillPendingGeminiBrief", a11y.contains("fun tryAutoFillPendingGeminiBrief"))
        assertFalse("AnchorA11yService must remove findEmptyEditableNode", a11y.contains("fun findEmptyEditableNode"))
        assertFalse("AnchorA11yService must remove harvestGeminiReplyNow", a11y.contains("fun harvestGeminiReplyNow"))
        assertFalse("AnchorA11yService must remove scanGeminiOutputForDispatchOrder", a11y.contains("fun scanGeminiOutputForDispatchOrder"))
        assertTrue("OriginOS 6 self-healing hook must stay intact", a11y.contains("a11y_connected") && a11y.contains("a11y_watchdog"))

        val bridge = GeminiHandoffBridge.buildOutboundContext("# 当前活战局\n- 测试锚点", "帮我查社保外包缴纳漏洞")
        assertTrue("No 90-char truncation on Gemini handoff", bridge.length > 90 && bridge.contains("帮我查社保外包缴纳漏洞"))

        val manifest = File(appDir(), "src/main/AndroidManifest.xml").readText(Charsets.UTF_8)
        val actCount = Regex("<activity\\b").findAll(manifest).count()
        assertEquals("Strictly 2 native Activities", 2, actCount)
        assertTrue("Must declare ACTION_SEND image/*", manifest.contains("""android:mimeType="image/*""""))
        assertTrue("AnchorGuardianService must keep WRITE_SECURE_SETTINGS export", manifest.contains("""android:permission="android.permission.WRITE_SECURE_SETTINGS""""))

        // Preserve v27.7.0 45s WebView unload & clean CSS
        val main = File(srcRoot(), "ui/MainActivity.kt").readText(Charsets.UTF_8)
        assertTrue(main.contains("releaseWebViewMemory"))
        assertTrue(main.contains("45_000L"))
        assertFalse(main.contains("excludeFromRecents"))
        val css = File(appDir(), "src/main/assets/next/components.css").readText(Charsets.UTF_8)
        assertFalse(css.contains("!important", ignoreCase = true))
        assertFalse(css.contains("#F4F1EA", ignoreCase = true))

        // JS -> KT bridge completeness
        val js = File(appDir(), "src/main/assets/next/app.js").readText(Charsets.UTF_8)
        val called = Regex("""\bB\.([a-zA-Z0-9_]+)\s*\(""").findAll(js).map { it.groupValues[1] }.toSet()
        val declared = Regex("""@JavascriptInterface\s+fun\s+([a-zA-Z0-9_]+)\s*\(""").findAll(main).map { it.groupValues[1] }.toSet()
        val missing = called - declared
        assertTrue("JS->KT NextBridge missing methods: $missing", missing.isEmpty())

        // V8 81/82/83/84 visual system assertions
        val html = File(appDir(), "src/main/assets/next/index.html").readText(Charsets.UTF_8)
        assertTrue("V8 living core stage must exist", html.contains("v8-core-stage") && html.contains("btnV8CoreOrb"))
        assertTrue("V8 orbital hub sheet must exist with 6 nodes", html.contains("sheetV8Orbit") && Regex("""data-v8-orbit=""").findAll(html).count() == 6)
        assertTrue("V8 panoramic bento grid must exist", html.contains("v8BentoView") && html.contains("btnV8ModeFree") && html.contains("btnV8ModeDeep"))
        assertTrue("V8 DMN frosted card must exist", html.contains("v8-dmn-card") && html.contains("v8-dmn-ring-badge"))
        assertTrue("V8 floating X光 pill must be styled and emitted", css.contains(".v8-xray-pill") && js.contains("v8-xray-pill"))
        assertFalse("UI copy must not contain banned terms", html.contains("峰价") || html.contains("谷价"))
    }
}
