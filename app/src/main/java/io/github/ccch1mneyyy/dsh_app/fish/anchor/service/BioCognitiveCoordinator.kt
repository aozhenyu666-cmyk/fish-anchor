package io.github.ccch1mneyyy.dsh_app.fish.anchor.service

import android.content.Context
import android.net.Uri
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TestClock
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.bio.*
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.*
import java.util.Calendar
import java.util.UUID

/**
 * Single Bio-Mimetic Neural Coordinator (v28.2-bio-mimetic).
 * Unifies all 4 end-to-end neural loops and replaces the 9 retired specialized engines:
 * - Link A: Real-time hot chat (System 1/2 -> ACC MetaCog -> multi-bubble -> self-reflection feedback)
 * - Link B: Background 30m slot clock + Void Detection + DMN wandering + habituation/silent_reclaim
 * - Link C: Sleep-time consolidation (MemCell -> MemScene, bi-temporal, SPARK, ACTIVE_BOARD <= 25L, SKILL.md)
 * - Link D: Lossless native Intent.ACTION_SEND bidirectional Gemini bridge (zero A11y UI scraping)
 */
object BioCognitiveCoordinator {
    @Volatile private var brainstemState = BrainstemState()
    @Volatile private var densityRho = DensityRho()
    @Volatile private var tension = RelationshipTension()
    @Volatile private var lastReflected = ReflectedEmotionState("平静", 0.35, false)
    @Volatile private var activeAProcess: Map<String, Double> = emptyMap()
    @Volatile private var activeBProcess: Map<String, Double> = emptyMap()
    @Volatile private var lastSleepConsolidationMs = 0L
    @Volatile private var lastSensoryTickMs = 0L
    @Volatile private var latestDmnOutreach: DmnThoughtRow? = null
    @Volatile private var nonWhitelistChurnWindow = 0

    fun recordNonWhitelistChurn() {
        nonWhitelistChurnWindow += 1
    }

    fun getCurrentLimbicWords(): String =
        LimbicEmotionEngine.projectActiveChannels(
            LimbicEmotionEngine.netEmotions(activeAProcess, activeBProcess),
            tension,
        )

    fun getLastReflectedEmotion(): ReflectedEmotionState = lastReflected

    fun getPendingDmnOutreach(): DmnThoughtRow? = latestDmnOutreach

    /** Link A: Real-time hot-path conversational turn. */
    fun handleUserTurn(
        context: Context,
        userText: String,
        receiptPtr: String = "",
        attachedImageDesc: String = "",
    ): Map<String, Any?> {
        val app = context.applicationContext ?: context
        val now = TestClock.nowMs(app)
        val trimmed = userText.trim()
        if (trimmed.isEmpty()) return mapOf("ok" to false, "reason" to "内容为空")

        val db = CognitiveCoreDb.get(app)
        val mainDb = NextDb.get(app)
        val correction = HippocampusEngramEngine.detectUserCorrection(trimmed)

        // F8 tinkering impulse -> silently park in PARKING_LOT.md during focus hours
        val parked = SocialPragmaticsAndAccEngine.isF8ParkingIdea(trimmed) && !BioContractFormat.isUnboxWindowOpen(now)
        val parkedLine = if (parked) BioContractStore.appendParkingLot(app, trimmed, now) else ""

        // Step 1: Real-time zero-LLM MemCell commit
        val cellId = "mc_${UUID.randomUUID().toString().take(8)}"
        val cellContent = buildString {
            append(trimmed)
            if (attachedImageDesc.isNotBlank()) append(" [附图：$attachedImageDesc]")
            if (receiptPtr.isNotBlank()) append(" [外部回执：$receiptPtr]")
        }
        db.insertMemCell(cellId, cellContent, "user_turn", correction, receiptPtr, false, now)

        // Check quick bi-temporal statements ("已报名...", "不去了...", "进度...")
        extractTemporalEdgeFromText(trimmed)?.let { (subj, pred, obj) ->
            db.upsertTemporalEdgeWithInvalidation("te_${UUID.randomUUID().toString().take(8)}", subj, pred, obj, cellId, now)
        }

        // Step 2: Build 6-step memory supply packet + active board + sensory snapshot
        val recentCells = db.listRecentMemCells(24)
        val scenes = db.listMemScenes(60)
        val activeEdges = db.listActiveTemporalEdges(40)
        val tombstones = db.listTombstones(60)
        val memoryPacket = HippocampusEngramEngine.supplyMemoryContext(trimmed, recentCells, scenes, activeEdges, tombstones, now)
        val sensorySummary = buildSensorySummary(app, now)
        val activeSid = NextPrefs.lastActiveSessionId(app).ifBlank { "default" }
        val recentHistoryMaps = mainDb.listSessionMessages(activeSid, 10).map { mapOf("role" to it.role, "content" to it.content) }
        val recentUserTexts = recentHistoryMaps.filter { it["role"] == "user" }.map { it["content"].orEmpty() }

        // Step 3: Pragmatic decoding + ToM update + Limbic non-commutative kick
        val decoding = SocialPragmaticsAndAccEngine.decodePragmatics(trimmed, recentUserTexts, activeEdges, sensorySummary)
        val oldTomRow = db.getTomState()
        val oldTom = TomSnapshot(
            oldTomRow.energyLevel, oldTomRow.defensiveness, oldTomRow.avoidanceThreshold,
            oldTomRow.topAvoidedThing, oldTomRow.trustReserve, oldTomRow.agreementStreak,
        )
        val recentSlot = db.listRecentSensorySlots(1).firstOrNull()
        val nextTom = SocialPragmaticsAndAccEngine.updateTomState(
            oldTom, decoding.act, recentSlot?.voidSilentMin ?: 0, nonWhitelistChurnWindow,
        )
        val isWarm = decoding.act == PragmaticAct.CONCRETE_PROGRESS
        val isCold = decoding.act in setOf(PragmaticAct.EVASIVE_VAGUE, PragmaticAct.FACE_SAVING_BLUFF)
        densityRho = LimbicEmotionEngine.applyKick(
            densityRho,
            theta = if (isWarm) 0.45 else if (isCold) -0.55 else 0.15,
            phi = if (decoding.act == PragmaticAct.VENTING_ANGER) 0.7 else 0.25,
        )
        tension = LimbicEmotionEngine.updateTension(
            tension,
            evasiveOrNoShow = isCold,
            concreteFollowThrough = isWarm && receiptPtr.isNotBlank(),
            deepHonestShare = decoding.act == PragmaticAct.VENTING_ANGER,
        )
        activeAProcess = when (decoding.act) {
            PragmaticAct.VENTING_ANGER -> mapOf("anticipation" to 0.72, "sadness" to 0.45)
            PragmaticAct.EVASIVE_VAGUE, PragmaticAct.FACE_SAVING_BLUFF -> mapOf("anger" to 0.55, "anticipation" to 0.65)
            PragmaticAct.CONCRETE_PROGRESS -> mapOf("trust" to 0.68, "joy" to 0.52)
            else -> mapOf("anticipation" to 0.62)
        }
        activeBProcess = mapOf("anger" to 0.15, "sadness" to 0.10)
        val limbicWords = getCurrentLimbicWords()

        // Step 4: Two-Surface Cache Split + @ Depth 0..2 assembly
        val activeBoardMd = ensureActiveBoardExists(app, now)
        val autoHistory = scenes.filter { it.pinned || it.hitCount >= 2 }.take(3).joinToString("；") { "${it.topic}：${it.summary.take(50)}" }
        val prompt = SocialPragmaticsAndAccEngine.assembleTwoSurfaceMessages(
            autobiographicalHistory = autoHistory,
            recentHistory = recentHistoryMaps,
            userMessage = trimmed,
            decoding = decoding,
            limbicWords = limbicWords,
            tom = nextTom,
            activeBoardMd = activeBoardMd,
            memoryPacket = memoryPacket,
            selfReflectedEmotion = lastReflected,
        )

        // Step 5: System 1 / System 2 inference (API with clean local cognitive fallback)
        val useSys2 = decoding.thinkingTier == ThinkingTier.SYSTEM_2_SLOW
        val apiRaw = runCatching {
            Agent2ApiClient.postMessagesWithFailover(
                app, prompt.messagesForApi, useSystem2 = useSys2, maxTokens = if (useSys2) 420 else 220, budgetMs = 15_000L,
            )
        }.getOrNull()

        val (innerOs, candidateReply) = if (!apiRaw.isNullOrBlank()) {
            val baseInner = "[${decoding.thinkingTier.name}] ${decoding.act.labelZh} | 底色:${limbicWords.ifBlank { "平稳" }} | 拼图缺口:${decoding.puzzleBoard.missingPieces.joinToString("、")}"
            baseInner to apiRaw
        } else {
            SocialPragmaticsAndAccEngine.buildLocalCognitiveFallback(
                trimmed, decoding, limbicWords, memoryPacket.randomFarMemory, oldTom.agreementStreak,
            )
        }

        // Step 6: ACC MetaCog Audit (anti-sycophancy breaker + de-AI-slop + multi-bubble)
        val audit = SocialPragmaticsAndAccEngine.auditAndPolishReply(candidateReply, innerOs, oldTom.agreementStreak, decoding)
        val finalBubbles = if (parked) {
            listOf("这个点子我先悄悄丢进 21:30 的停车场了，现在别分心。", audit.bubbles.first())
        } else audit.bubbles

        // Save ToM & turn-end self-reflection feedback
        db.saveTomState(
            TomUserStateRow(
                nextTom.energyLevel, nextTom.defensiveness, nextTom.avoidanceThreshold,
                nextTom.topAvoidedThing, nextTom.trustReserve, audit.nextAgreementStreak, now,
            ),
        )
        lastReflected = LimbicEmotionEngine.reflectAssistantTurn(lastReflected, audit.cleanedReply)

        // Persist message + X-ray JSON into pingpong_threads (no new table in NextDb)
        val xrayMap = linkedMapOf(
            "innerOs" to audit.innerOs,
            "limbicWords" to limbicWords.ifBlank { "平稳" },
            "reflectedSelf" to lastReflected.label,
            "tom" to linkedMapOf(
                "energy" to nextTom.energyLevel,
                "defensiveness" to nextTom.defensiveness,
                "trust" to nextTom.trustReserve,
                "agreementStreak" to audit.nextAgreementStreak,
            ),
            "pragmaticAct" to decoding.act.labelZh,
            "thinkingTier" to decoding.thinkingTier.name,
            "puzzle" to linkedMapOf(
                "core" to decoding.puzzleBoard.coreSituation,
                "known" to decoding.puzzleBoard.knownPieces,
                "missing" to decoding.puzzleBoard.missingPieces,
            ),
            "evidences" to memoryPacket.items.map { "[${it.grade.name}] ${it.text}" },
            "randomFar" to memoryPacket.randomFarMemory,
            "accRaw" to audit.rawReply,
            "accFixed" to audit.violationsFixed,
            "accBreaker" to audit.agreementStreakTriggered,
            "bubbles" to finalBubbles,
            "receiptPtr" to receiptPtr,
            "progress" to BioContractFormat.enforceReceiptProgress(receiptPtr),
            "parkedLine" to parkedLine,
            "dmnTrace" to db.listRecentDmnThoughts(3).map { "${it.decision}:${it.topic}" },
        )
        val xrayJson = AnchorJson.encode(xrayMap)
        val dayKey = NextDb.todayKey(now)
        val userMsgId = "bio_u_${UUID.randomUUID().toString().take(8)}"
        val replyMsgId = "bio_a_${UUID.randomUUID().toString().take(8)}"
        mainDb.appendPingPong(PingPongRow(id = userMsgId, dayKey = dayKey, sessionId = activeSid, sessionTitle = "语锚对话", role = "user", content = trimmed, actionCardsJson = "[]", createdMs = now))
        mainDb.appendPingPong(PingPongRow(id = replyMsgId, dayKey = dayKey, sessionId = activeSid, sessionTitle = "语锚对话", role = "assistant", content = finalBubbles.joinToString("\n"), actionCardsJson = xrayJson, createdMs = now + 1))

        // Append to dialogue_stack.jsonl (progress locked to 0 without external receipt)
        BioContractStore.appendDialogueStack(
            app,
            DialogueStackRecord(
                ts = now, userText = trimmed, sensorySnapshot = sensorySummary,
                pragmaticTag = decoding.act.code,
                tomSnapshot = "e=${nextTom.energyLevel},d=${"%.2f".format(nextTom.defensiveness)}",
                innerOs = audit.innerOs, bubbles = finalBubbles, receiptPtr = receiptPtr,
                progress = BioContractFormat.enforceReceiptProgress(receiptPtr), xrayJson = xrayJson,
            ),
        )

        // Reset churn counter after conversational check-in
        nonWhitelistChurnWindow = 0
        if (receiptPtr.isNotBlank()) {
            refreshActiveBoard(app, now)
        }

        return linkedMapOf(
            "ok" to true,
            "messageId" to replyMsgId,
            "bubbles" to finalBubbles,
            "content" to finalBubbles.joinToString("\n"),
            "xray" to xrayMap,
            "parked" to parked,
            "activeBoard" to BioContractStore.readActiveBoard(app),
        )
    }

    /** Link B: 30m brainstem slot integration + Void Detection + DMN collision & 3-gate filter. */
    fun onSensoryTick(context: Context, nowMs: Long = System.currentTimeMillis(), screenOff: Boolean = false, frontPkg: String = "") {
        val app = context.applicationContext ?: context
        if (nowMs - lastSensoryTickMs < 60_000L && lastSensoryTickMs > 0L) return
        lastSensoryTickMs = nowMs

        val db = CognitiveCoreDb.get(app)
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val offAt = NextPrefs.lastScreenOffAtMs(app)
        val voidSilentMin = if (screenOff && offAt > 0L) ((nowMs - offAt) / 60_000L).toInt().coerceAtLeast(0) else 0
        val screenOnMin = NextPrefs.continuousScreenOnSec(app) / 60

        // Integrate explicit 30-min slots
        val prevMs = brainstemState.lastIntegratedMs
        val activity = if (screenOff) 0.0 else if (nonWhitelistChurnWindow > 0) 0.8 else 0.45
        val prevSlots = brainstemState.integratedSlotCount
        brainstemState = BrainstemClockEngine.integrateSlots(brainstemState, prevMs, nowMs, List(24) { activity })
        if (brainstemState.integratedSlotCount > prevSlots || prevMs == 0L) {
            db.insertSensorySlot(
                SensorySlotRow(
                    slotStartMs = (nowMs / BrainstemClockEngine.SLOT_MS) * BrainstemClockEngine.SLOT_MS,
                    activity = activity, frontPkg = frontPkg,
                    nonWhitelistChurn = nonWhitelistChurnWindow, voidSilentMin = voidSilentMin,
                    screenOnMin = screenOnMin,
                    summary = if (voidSilentMin >= 20) "离屏死寂 ${voidSilentMin}m" else if (nonWhitelistChurnWindow >= 4) "非白名单狂滑 ${nonWhitelistChurnWindow}次" else "正常节律",
                ),
            )
            // Trigger sleep consolidation automatically inside sleep window (once per 6h)
            val drowsy = BrainstemClockEngine.drowsinessOf(hour, minute, screenOnMin)
            if (drowsy >= 1.0 && nowMs - lastSleepConsolidationMs >= 6 * 3600_000L) {
                runSleepConsolidationNow(app, nowMs)
            }
            // Run DMN collision against top unresolved matter
            evaluateDmnOnce(app, nowMs, hour, minute, screenOnMin, voidSilentMin)
        }
    }

    private fun evaluateDmnOnce(app: Context, nowMs: Long, hour: Int, minute: Int, screenOnMin: Int, voidSilentMin: Int) {
        val db = CognitiveCoreDb.get(app)
        val topMatter = NextDb.get(app).listMatters(lane = "MAINLINE", includeDone = false).firstOrNull() ?: return
        val ageDays = ((nowMs - topMatter.lastTouchedMs).coerceAtLeast(0L)) / 86_400_000.0
        val uWeight = BrainstemClockEngine.unresolvedWeight(ageDays, hasExternalReceipt = false)
        val anomalyBoost = when {
            nonWhitelistChurnWindow >= 5 -> 0.40
            voidSilentMin >= 25 -> 0.32
            else -> 0.12
        }
        val cand = DmnCandidate(
            topic = topMatter.title,
            hypothesis = topMatter.nextStep.ifBlank { "拿到 1 个外部真实回执" },
            rawUrgency = (0.35 + anomalyBoost + (ageDays * 0.08)).coerceIn(0.0, 1.0),
            unresolvedWeight = uWeight.coerceIn(0.0, 1.0),
            sourceAnchor = topMatter.id,
        )
        val habitRow = db.getHabituation(cand.topic)?.let {
            HabituationState(it.topicKey, it.lastTriggeredMs, it.trace, it.snoozeCount, it.snoozeUntilMs)
        }
        val tom = db.getTomState()
        val drowsy = BrainstemClockEngine.drowsinessOf(hour, minute, screenOnMin)
        val outreachLastHour = db.countReachOutsSince(nowMs - 3600_000L)
        val eval = DmnAndSleepConsolidationEngine.evaluateDmnCollision(
            cand, habitRow, tom.defensiveness, tom.energyLevel, drowsy, outreachLastHour, nowMs,
        )
        val row = DmnThoughtRow(
            id = "dmn_${UUID.randomUUID().toString().take(8)}",
            topic = cand.topic,
            hypothesis = if (eval.decision == DmnDecision.REACH_OUT) eval.outreachBubble else cand.hypothesis,
            decision = eval.decision.name,
            reclaimTombstone = eval.reclaimTombstone,
            urgency = eval.effectiveUrgency,
            snoozed = false,
            createdMs = nowMs,
        )
        db.insertDmnThought(row)
        if (eval.decision == DmnDecision.REACH_OUT) {
            latestDmnOutreach = row
            db.upsertHabituation(HabituationRow(cand.topic, nowMs, 0.85, habitRow?.snoozeCount ?: 0, 0L))
        }
    }

    /** User tapped "等会再聊" on a DMN light bubble -> trigger habituation cooling. */
    fun snoozeDmnTopic(context: Context, topic: String): Map<String, Any?> {
        val app = context.applicationContext ?: context
        val db = CognitiveCoreDb.get(app)
        val now = System.currentTimeMillis()
        val prev = db.getHabituation(topic)
        val count = (prev?.snoozeCount ?: 0) + 1
        val cooldownMs = (DmnAndSleepConsolidationEngine.SAME_TOPIC_HARD_LOCK_MIN * 60_000L) + (count * 60 * 60_000L)
        db.upsertHabituation(HabituationRow(topic, now, 1.0, count, now + cooldownMs))
        db.markDmnSnoozed(topic)
        if (latestDmnOutreach?.topic == topic) latestDmnOutreach = null
        return mapOf("ok" to true, "message" to "已降温，${cooldownMs / 3600_000L} 小时内不再提这事")
    }

    /** Link C: Sleep-time consolidation (heat/cold separation). */
    fun runSleepConsolidationNow(context: Context, nowMs: Long = TestClock.nowMs(context)): Map<String, Any?> {
        val app = context.applicationContext ?: context
        lastSleepConsolidationMs = nowMs
        val db = CognitiveCoreDb.get(app)
        val cells = db.listRecentMemCells(60, onlyUnconsolidated = true)
        val scenes = db.listMemScenes(80)
        val mainlines = NextDb.get(app).listMatters(lane = "MAINLINE", includeDone = false)
        val cases = mainlines.map { m ->
            ActiveBoardCase(
                title = m.title,
                ageDays = ((nowMs - m.lastTouchedMs).coerceAtLeast(0L)) / 86_400_000.0,
                hasReceipt = m.status == "DONE",
                nextAction = m.nextStep.ifBlank { m.stage },
            )
        }
        val facts = db.listActiveTemporalEdges(6).map { "${it.subject}${it.predicate}：${it.objectVal}" }
        val pendingReceipts = mainlines.filter { it.status != "DONE" }.map { "${it.title} · 等外部回执" }
        val prevBoard = BioContractStore.readActiveBoard(app)
        val res = DmnAndSleepConsolidationEngine.runSleepTimeConsolidation(
            unconsolidatedCells = cells, existingScenes = scenes, cases = cases,
            blackboxFacts = facts, pendingReceipts = pendingReceipts,
            previousBoardMd = prevBoard, updatedDate = NextDb.todayKey(nowMs), nowMs = nowMs,
        )
        res.mergedScenes.forEach(db::upsertMemScene)
        db.markCellsConsolidated(cells.map { it.id })
        val (boardOk, boardMsg) = BioContractStore.overwriteActiveBoard(app, res.activeBoardMd)

        // Update SPARK beliefs gently from verified cells
        val existingBeliefs = db.listBeliefs(10)
        val baseBelief = existingBeliefs.firstOrNull()?.let {
            SparkBeliefState(it.statement, it.predictedValence, it.confidence, it.centrality, it.rigidity, it.evidenceCount)
        } ?: SparkBeliefState("拿外部回执比内部空想更有效", 0.5, 0.55, 0.45, 0.25, 1)
        val hasReceiptEvidence = cells.any { it.content.contains("外部回执") }
        val nextBelief = DmnAndSleepConsolidationEngine.updateSparkBelief(baseBelief, if (hasReceiptEvidence) 0.8 else 0.1, hasReceiptEvidence)
        db.upsertBelief(SparkBeliefRow("bl_core", nextBelief.statement, nextBelief.predictedValence, nextBelief.confidence, nextBelief.centrality, nextBelief.rigidity, nextBelief.evidenceCount, nowMs))

        val savedSkill = res.candidateSkillMd?.let { md ->
            BioContractStore.saveCandidateSkillMd(app, "resolved-pattern", md)
        }.orEmpty()

        return linkedMapOf(
            "ok" to boardOk,
            "mergedCount" to res.mergedCount,
            "newCount" to res.newCount,
            "boardMsg" to boardMsg,
            "safeCheck" to res.safeCheck.reason,
            "activeBoard" to res.activeBoardMd,
            "candidateSkillSaved" to savedSkill.isNotBlank(),
        )
    }

    /** External real-world collision receipt clearing unresolved_weight to 0.0. */
    fun submitExternalReceipt(context: Context, matterIdOrTitle: String, receiptSummary: String): Map<String, Any?> {
        val app = context.applicationContext ?: context
        val now = TestClock.nowMs(app)
        val clean = receiptSummary.trim()
        if (clean.length < 3) return mapOf("ok" to false, "reason" to "请填写至少 3 字的真实回执凭证")
        val db = CognitiveCoreDb.get(app)
        db.insertMemCell("rc_${UUID.randomUUID().toString().take(8)}", "回执：$matterIdOrTitle — $clean", "external_receipt", CorrectionStrength.NONE, "receipt:$now", false, now)
        val mainDb = NextDb.get(app)
        val hit = mainDb.listMatters(includeDone = false).firstOrNull { it.id == matterIdOrTitle || it.title.contains(matterIdOrTitle) }
        if (hit != null) {
            mainDb.upsertMatter(hit.copy(lastTouchedMs = now, nextStep = "已获回执：${clean.take(40)}", updatedMs = now))
        }
        BioContractStore.appendDialogueStack(
            app,
            DialogueStackRecord(
                ts = now, userText = "[外部回执] $matterIdOrTitle: $clean",
                sensorySnapshot = "receipt_verified", pragmaticTag = "CONCRETE_PROGRESS",
                tomSnapshot = "trust_up", innerOs = "外部现实碰撞已落袋",
                bubbles = listOf("收到这条实锤回执了，这事总算往前拱了一步。"),
                receiptPtr = "receipt:$now:${clean.take(24)}", progress = 1,
            ),
        )
        refreshActiveBoard(app, now)
        return mapOf("ok" to true, "message" to "外部回执已核销，已更新活战局", "activeBoard" to BioContractStore.readActiveBoard(app))
    }

    /** Link D: Outbound native Intent.ACTION_SEND to Gemini Live / Deep Research. */
    fun handoffToGemini(context: Context, focusedQuestion: String): Map<String, Any?> {
        val app = context.applicationContext ?: context
        val board = ensureActiveBoardExists(app, TestClock.nowMs(app))
        val payload = GeminiHandoffBridge.buildOutboundContext(board, focusedQuestion)
        val (ok, msg) = GeminiHandoffBridge.launchShareToGemini(app, payload)
        return mapOf("ok" to ok, "message" to msg, "payloadPreview" to payload.take(240))
    }

    /** Link D: Inbound share return from Gemini app -> MemCell + bi-temporal + active board refresh. */
    fun ingestGeminiShare(context: Context, sharedText: String, imageUri: Uri? = null): Map<String, Any?> {
        val app = context.applicationContext ?: context
        val now = TestClock.nowMs(app)
        val clean = sharedText.trim()
        val db = CognitiveCoreDb.get(app)
        val cellId = "gm_${UUID.randomUUID().toString().take(8)}"
        val content = buildString {
            append(if (clean.isNotBlank()) "Gemini回流：$clean" else "Gemini回流图片")
            if (imageUri != null) append(" [图:$imageUri]")
        }
        db.insertMemCell(cellId, content, "gemini_share_return", CorrectionStrength.NONE, imageUri?.toString().orEmpty(), false, now)
        val facts = GeminiHandoffBridge.extractReturnFacts(clean)
        facts.take(2).forEachIndexed { idx, line ->
            db.upsertTemporalEdgeWithInvalidation("gte_${UUID.randomUUID().toString().take(6)}_$idx", "Gemini结论", "核查点${idx + 1}", line.take(80), cellId, now)
        }
        val dayKey = NextDb.todayKey(now)
        val activeSid = NextPrefs.lastActiveSessionId(app).ifBlank { "default" }
        NextDb.get(app).appendPingPong(PingPongRow(id = "gm_${UUID.randomUUID().toString().take(8)}", dayKey = dayKey, sessionId = activeSid, sessionTitle = "语锚对话", role = "assistant", content = "刚接回 Gemini 分享回流，已落入海马体（${facts.size} 条要点）。", actionCardsJson = "{}", createdMs = now))
        refreshActiveBoard(app, now)
        return mapOf("ok" to true, "factCount" to facts.size, "message" to "已无损接回 Gemini 结论并刷新活战局")
    }

    fun refreshActiveBoard(context: Context, nowMs: Long = TestClock.nowMs(context)): String {
        val app = context.applicationContext ?: context
        val mainlines = NextDb.get(app).listMatters(lane = "MAINLINE", includeDone = false)
        val db = CognitiveCoreDb.get(app)
        val cases = mainlines.map { m ->
            ActiveBoardCase(m.title, ((nowMs - m.lastTouchedMs).coerceAtLeast(0L)) / 86_400_000.0, m.status == "DONE", m.nextStep.ifBlank { m.stage })
        }
        val facts = db.listActiveTemporalEdges(4).map { "${it.subject}${it.predicate}：${it.objectVal}" }
        val anchor = cases.maxByOrNull { BrainstemClockEngine.unresolvedWeight(it.ageDays, it.hasReceipt) }
            ?.let { "${it.title}：${it.nextAction.ifBlank { "获取 1 个外部回执" }}" }.orEmpty()
        val md = BioContractFormat.renderActiveBoard(
            anchor = anchor, blackboxFacts = facts, cases = cases,
            pendingReceipts = mainlines.filter { it.status != "DONE" }.map { "${it.title} · 待回执" },
            updatedDate = NextDb.todayKey(nowMs),
        )
        BioContractStore.overwriteActiveBoard(app, md)
        return md
    }

    fun ensureActiveBoardExists(context: Context, nowMs: Long): String {
        val existing = BioContractStore.readActiveBoard(context)
        return existing.ifBlank { refreshActiveBoard(context, nowMs) }
    }

    fun buildBioSnapshot(context: Context): Map<String, Any?> {
        val app = context.applicationContext ?: context
        val now = TestClock.nowMs(app)
        val db = CognitiveCoreDb.get(app)
        val scenes = db.listMemScenes(20).map {
            linkedMapOf("id" to it.id, "topic" to it.topic, "summary" to it.summary, "hitCount" to it.hitCount, "pinned" to it.pinned)
        }
        val contradictions = db.listInvalidatedContradictions(10).map {
            linkedMapOf("subject" to it.subject, "predicate" to it.predicate, "oldVal" to it.objectVal, "invalidAt" to it.invalidAt)
        }
        val tombstones = db.listTombstones(20).map {
            linkedMapOf("id" to it.id, "pattern" to it.pattern, "reason" to it.reason)
        }
        val beliefs = db.listBeliefs(10).map { it.toMap() }
        val dmn = db.listRecentDmnThoughts(10).map { it.toMap() }
        val totalDmn = dmn.size
        val reclaimCount = dmn.count { it["decision"] == "SILENT_RECLAIM" }
        return linkedMapOf(
            "version" to "28.2.0-bio-mimetic",
            "activeBoard" to ensureActiveBoardExists(app, now),
            "parkingLot" to BioContractStore.readParkingLot(app),
            "parkingOpen" to BioContractFormat.isUnboxWindowOpen(now),
            "limbicWords" to getCurrentLimbicWords().ifBlank { "平稳" },
            "reflectedSelf" to lastReflected.label,
            "tom" to db.getTomState().toMap(),
            "scenes" to scenes,
            "contradictions" to contradictions,
            "tombstones" to tombstones,
            "beliefs" to beliefs,
            "dmnThoughts" to dmn,
            "pendingDmn" to latestDmnOutreach?.toMap(),
            "silentReclaimRate" to if (totalDmn > 0) (reclaimCount * 100 / totalDmn) else 100,
            "candidateSkills" to BioContractStore.listCandidateSkills(app),
            "sqliteTableCount" to db.tableCount(),
        )
    }

    private fun buildSensorySummary(app: Context, nowMs: Long): String {
        val db = CognitiveCoreDb.get(app)
        val slot = db.listRecentSensorySlots(1).firstOrNull()
        val parts = mutableListOf<String>()
        if (nonWhitelistChurnWindow >= 4) parts.add("非白名单狂滑${nonWhitelistChurnWindow}次")
        if (slot != null && slot.voidSilentMin >= 20) parts.add("离屏死寂${slot.voidSilentMin}m")
        return parts.joinToString("，")
    }

    private fun extractTemporalEdgeFromText(text: String): Triple<String, String, String>? = when {
        text.contains("决定报名") || text.contains("准备报名") -> Triple("当前主线", "口径", "准备报名冲刺")
        text.contains("放弃报名") || text.contains("不报名了") -> Triple("当前主线", "口径", "放弃报名")
        text.contains("已投递") -> Triple("求职", "投递状态", text.take(36))
        else -> null
    }
}
