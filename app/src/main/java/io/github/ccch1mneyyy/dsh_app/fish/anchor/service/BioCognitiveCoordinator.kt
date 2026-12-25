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
 * Single Bio-Mimetic Neural Coordinator (v28.3-orchestrator).
 * Zero fake templates, zero dead stubs:
 * - Module 1: Universal Process Scheduler Kernel (`process_board`, <=5 active, DAG, energy budget, 90m cooldown, receipt gate)
 * - Module 2: Real Full-Brain JSON Protocol (GLM-5.4 fast / GLM-5.3 deep / user-picked doc model), 1-retry brake, 4-Modality Skill, tiered dispatch actions
 * - Module 3: Real FadeMem metabolism (6h tick + sleep consolidation, 14d tau, <0.18 cold archive) + 4-Source Hot-Path Ammo (<=1400 chars)
 * - Module 4: 5-part lossless Gemini ticket handoff & return ticket auto-advancing BLOCKED_GEMINI processes
 * - Module 5: Evidence-gated 5D thinking traits (>=2 quotes + tombstone block) & L0/L1/L2 plugin control plane
 */
object BioCognitiveCoordinator {
    const val MAX_INTERNAL_RETRIES = 1
    const val FADE_TICK_INTERVAL_MS = 6 * 3600_000L
    private const val PLUGIN_PREFS = "yumao_bio_plugins"

    @Volatile private var brainstemState = BrainstemState()
    @Volatile private var densityRho = DensityRho()
    @Volatile private var tension = RelationshipTension()
    @Volatile private var lastReflected = ReflectedEmotionState("平静", 0.35, false)
    @Volatile private var activeAProcess: Map<String, Double> = emptyMap()
    @Volatile private var activeBProcess: Map<String, Double> = emptyMap()
    @Volatile private var lastSleepConsolidationMs = 0L
    @Volatile private var lastFadeTickMs = 0L
    @Volatile private var lastReconcileMs = 0L
    @Volatile private var lastSensoryTickMs = 0L
    @Volatile private var latestDmnOutreach: DmnThoughtRow? = null
    @Volatile private var nonWhitelistChurnWindow = 0
    @Volatile private var lastFadeStats: Map<String, Any?> = mapOf("hotCount" to 0, "coldCount" to 0, "pinnedCount" to 0, "lastFadeMs" to 0L)
    @Volatile private var lastAutoReconcileSnapshot: List<ProcessNode> = emptyList()
    @Volatile private var lastAutoReconcileSummary: String = ""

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

    fun isPluginEnabled(context: Context, pluginId: String, defaultOn: Boolean = true): Boolean {
        val sp = (context.applicationContext ?: context).getSharedPreferences(PLUGIN_PREFS, Context.MODE_PRIVATE)
        return sp.getBoolean("pl_$pluginId", defaultOn)
    }

    fun setPluginEnabled(context: Context, pluginId: String, enabled: Boolean) {
        val sp = (context.applicationContext ?: context).getSharedPreferences(PLUGIN_PREFS, Context.MODE_PRIVATE)
        sp.edit().putBoolean("pl_$pluginId", enabled).apply()
    }

    /** Seed initial active process from NextDb top mainline if process_board is completely empty. */
    private fun ensureSeededProcesses(app: Context, nowMs: Long) {
        val db = CognitiveCoreDb.get(app)
        if (db.listProcesses(includeClosed = true).isNotEmpty()) return
        val mainlines = NextDb.get(app).listMatters(lane = "MAINLINE", includeDone = false).take(3)
        mainlines.forEachIndexed { idx, m ->
            db.upsertProcess(
                ProcessNode(
                    id = "pr_${m.id.take(12)}",
                    title = m.title.take(40),
                    state = if (idx == 0) ProcessState.RUNNING else ProcessState.READY,
                    energyCost = if (idx == 0) 2 else 1,
                    exitProofSpec = m.nextStep.ifBlank { "获取 1 条可核验外部回执" }.take(120),
                    updatedMs = nowMs,
                ),
            )
        }
    }

    /** Link A: Real-time hot-path conversational turn with real LLM JSON reasoning & 4-source ammo. */
    fun handleUserTurn(
        context: Context,
        userText: String,
        receiptPtr: String = "",
        attachedImageDesc: String = "",
        modalityCode: String = "SCHEDULE_CMD",
        forceSystem2: Boolean = false,
    ): Map<String, Any?> {
        val app = context.applicationContext ?: context
        val now = TestClock.nowMs(app)
        val trimmed = userText.trim()
        if (trimmed.isEmpty()) return mapOf("ok" to false, "reason" to "内容为空")

        val db = CognitiveCoreDb.get(app)
        val mainDb = NextDb.get(app)
        ensureSeededProcesses(app, now)
        val modality = OrchestratorModality.fromCode(modalityCode)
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

        // Optional throttled FadeMem check on active path
        if (now - lastFadeTickMs >= FADE_TICK_INTERVAL_MS) {
            runFadeMemMetabolism(app, now)
        }

        // Step 2: Gather 4-source hot-path ammo (<= 1400 chars, cold-archived & tombstones excluded)
        val recentCells = db.listRecentMemCells(24)
        val allScenes = db.listMemScenes(80)
        val hotScenes = allScenes.filter { it.pinned || it.availability >= 0.18 }
        val activeEdges = db.listActiveTemporalEdges(40)
        val invalidatedEdges = db.listInvalidatedContradictions(10)
        val tombstones = db.listTombstones(80)
        val activeProcesses = db.listProcesses(includeClosed = false)
        val traits = db.listThinkingTraits(tombstones)
        val promotedTraits = traits.filter { it.promoted }.map { it.dimension to it.summary }

        val usageSummary = buildRealUsageAndSensorySummary(app, now)
        val obsHits = if (isPluginEnabled(app, "obsidian_saf", true)) {
            runCatching {
                ObsidianSafSyncService.findRelatedNotes(app, trimmed, 2)
                    .map { "${it.title}:${it.summarySnippet.take(70)}" }
            }.getOrDefault(emptyList())
        } else listOf("Obsidian检索插件已关闭")

        val ammoBase = HippocampusEngramEngine.buildFourSourceHotAmmo(
            usageSummary = usageSummary,
            obsidianHits = obsHits,
            activeProcesses = activeProcesses,
            activeEdges = activeEdges,
            invalidatedEdges = invalidatedEdges,
            promotedTraits = promotedTraits,
            hotScenes = hotScenes,
            tombstones = tombstones,
            randomSeed = now,
            maxChars = 1400,
        )
        val reconcilePlan = ProcessSchedulerEngine.evaluateReconcile(activeProcesses, lastReconcileMs, now, driftLevel = 0)
        val reconcileAlerts = reconcilePlan.actions
            .filter { it.kind == ReconcileActionKind.REQUIRE_BINARY_DECISION || reconcilePlan.urgentDeadlineBypass }
            .map { it.summary }
        val focusProc = activeProcesses.firstOrNull { it.state == ProcessState.RUNNING } ?: activeProcesses.firstOrNull()
        val dossierSummary = focusProc?.let { CaseDossier.fromJson(it.dossierJson).toCompactPromptSummary(360) }.orEmpty()
        val ammoPack = run {
            var txt = ammoBase.rendered
            if (dossierSummary.isNotBlank()) txt += "\n[当前卷宗:${focusProc?.title.orEmpty()}]\n$dossierSummary"
            if (reconcileAlerts.isNotEmpty()) txt += "\n[排程警报] ${reconcileAlerts.take(2).joinToString("；")}"
            ammoBase.copy(rendered = txt.take(1400))
        }

        val memoryPacket = HippocampusEngramEngine.supplyMemoryContext(trimmed, recentCells, hotScenes, activeEdges, tombstones, now)
        val activeSid = NextPrefs.lastActiveSessionId(app).ifBlank { "default" }
        val recentHistoryMaps = mainDb.listSessionMessages(activeSid, 10).map { mapOf("role" to it.role, "content" to it.content) }
        val recentUserTexts = recentHistoryMaps.filter { it["role"] == "user" }.map { it["content"].orEmpty() }

        // Step 3: Pragmatic decoding + ToM update + Limbic non-commutative kick
        val decoding = SocialPragmaticsAndAccEngine.decodePragmatics(trimmed, recentUserTexts, activeEdges, usageSummary)
        val oldTomRow = db.getTomState()
        val oldTom = TomSnapshot(
            oldTomRow.energyLevel, oldTomRow.defensiveness, oldTomRow.avoidanceThreshold,
            oldTomRow.topAvoidedThing, oldTomRow.trustReserve, oldTomRow.agreementStreak,
        )
        val recentSlot = db.listRecentSensorySlots(1).firstOrNull()
        val nextTomBase = SocialPragmaticsAndAccEngine.updateTomState(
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

        // Step 4: Two-Surface Cache Split + 4-Modality Skill + 4-Source Ammo
        val activeBoardMd = ensureActiveBoardExists(app, now)
        val autoHistory = hotScenes.filter { it.pinned || it.hitCount >= 2 }.take(3).joinToString("；") { "${it.topic}：${it.summary.take(50)}" }
        val prompt = SocialPragmaticsAndAccEngine.assembleTwoSurfaceMessages(
            autobiographicalHistory = autoHistory,
            recentHistory = recentHistoryMaps,
            userMessage = trimmed,
            decoding = decoding,
            limbicWords = limbicWords,
            tom = nextTomBase,
            activeBoardMd = activeBoardMd,
            memoryPacket = memoryPacket,
            selfReflectedEmotion = lastReflected,
            modality = modality,
            fourSourceAmmo = ammoPack.rendered,
        )

        // Step 5: Real LLM Full-Brain JSON Call (aligned strictly with Fast/Deep toggle, zero silent fake reply)
        val useSys2 = forceSystem2 || (decoding.act == PragmaticAct.CROSS_TURN_CONTRADICTION)
        val maxTokens = if (useSys2) 1200 else 950
        val callStart = System.currentTimeMillis()
        var retryCount = 0
        var modelUsed = ""
        var rawOutcome = runCatching {
            Agent2ApiClient.postMessagesWithOutcome(
                app, prompt.messagesForApi, useSystem2 = useSys2, role = if (useSys2) "deep" else "fast",
                maxTokens = maxTokens, budgetMs = Agent2ApiClient.TOTAL_BUDGET_MS,
            )
        }.getOrElse { e -> Agent2ApiClient.ApiCallOutcome(ok = false, errorTrace = e.javaClass.simpleName + ":" + e.message.orEmpty()) }

        var brainJson: FullBrainJsonOutput? = if (rawOutcome.ok && rawOutcome.content.isNotBlank()) {
            modelUsed = rawOutcome.modelUsed
            SocialPragmaticsAndAccEngine.parseFullBrainJson(rawOutcome.content, rawOutcome.reasoningContent)
        } else null

        // Internal format retry (strictly <= 1 retry)
        val needsRetry = (brainJson == null || !brainJson.parsedFromJson || brainJson.innerThought.isBlank()) &&
            (System.currentTimeMillis() - callStart) < 26_000L
        if (needsRetry && retryCount < MAX_INTERNAL_RETRIES) {
            retryCount++
            val retryMsgs = prompt.messagesForApi + listOf(
                linkedMapOf("role" to "system", "content" to "上轮未按合法JSON输出或缺少真实inner_thought。只输出单个合法JSON对象，含inner_thought/extracted_edges/dispatch_actions/bubbles。"),
            )
            val second = runCatching {
                Agent2ApiClient.postMessagesWithOutcome(
                    app, retryMsgs, useSystem2 = useSys2, role = if (useSys2) "deep" else "fast",
                    maxTokens = maxTokens, budgetMs = 24_000L,
                )
            }.getOrElse { e -> Agent2ApiClient.ApiCallOutcome(ok = false, errorTrace = e.javaClass.simpleName) }
            if (second.ok && second.content.isNotBlank()) {
                rawOutcome = second
                modelUsed = second.modelUsed
                brainJson = SocialPragmaticsAndAccEngine.parseFullBrainJson(second.content, second.reasoningContent)
            } else if (second.errorTrace.isNotBlank()) {
                rawOutcome = rawOutcome.copy(errorTrace = (rawOutcome.errorTrace + " | retry:" + second.errorTrace).take(260))
            }
        }

        val (realInnerOs, candidateReply, isOfflineFallback) = if (brainJson != null) {
            val thought = brainJson.innerThought.ifBlank { rawOutcome.reasoningContent.take(360) }
            Triple(thought, brainJson.bubbles.joinToString("\n"), false)
        } else {
            val errDetail = rawOutcome.errorTrace.ifBlank { "未返回可用内容" }
            val honestMsg = "模型网关本次未联通（${errDetail.take(140)}）。点右下角 ◎ → 完整设置 → AI 网关测活确认，避免用假模板糊弄你。"
            Triple("网关调用失败：$errDetail（已禁止伪造离线建议）", honestMsg, true)
        }

        // Persist real LLM-extracted bi-temporal edges + promote directly into MemScene so FadeMem stays alive
        val savedEdges = mutableListOf<String>()
        if (brainJson != null) {
            val existingScenes = db.listMemScenes(80)
            brainJson.extractedEdges.forEachIndexed { idx, edge ->
                val rec = db.upsertTemporalEdgeWithInvalidation(
                    "te_${UUID.randomUUID().toString().take(6)}_$idx",
                    edge.subject, edge.predicate, edge.objectVal, cellId, now,
                )
                savedEdges.add(if (rec.contradiction != null) "${edge.subject}${edge.predicate}:${edge.objectVal}(推翻旧:${rec.contradiction.oldVal})" else "${edge.subject}${edge.predicate}:${edge.objectVal}")
                val (sc, _) = HippocampusEngramEngine.mergeOrAppendScene(
                    existingScenes, "sc_${UUID.randomUUID().toString().take(8)}",
                    "${edge.subject}·${edge.predicate}", "${edge.subject}${edge.predicate}：${edge.objectVal}", now,
                )
                db.upsertMemScene(sc)
                // v28.5: roll discovered facts straight into matching process CaseDossier
                val tri = CaseDossierEngine.triageAndMergeLocal("${edge.subject}${edge.predicate}：${edge.objectVal}", activeProcesses, focusProc?.id.orEmpty(), now)
                if (tri.matchedProcessId.isNotBlank()) {
                    db.updateProcessDossier(tri.matchedProcessId, tri.updatedDossier.toJson(), nowMs = now)
                }
            }
            if (brainJson.extractedEdges.isEmpty() && trimmed.length >= 16 && !isOfflineFallback) {
                val (sc, _) = HippocampusEngramEngine.mergeOrAppendScene(
                    existingScenes, "sc_${UUID.randomUUID().toString().take(8)}",
                    trimmed.take(14), "${trimmed.take(80)} → ${brainJson.bubbles.firstOrNull().orEmpty().take(60)}", now,
                )
                db.upsertMemScene(sc)
            }
        }

        // Persist evidence-gated 5D thinking trait signal (tombstone-checked, >=2 quotes to promote)
        var savedTraitLabel = ""
        if (brainJson?.userTraitSignal != null) {
            val sig = brainJson.userTraitSignal
            if (!HippocampusEngramEngine.matchesTombstone("${sig.dimension} ${sig.summary}", tombstones)) {
                val updated = db.recordTraitEvidence(sig.dimension, sig.summary, sig.quote, now)
                if (updated != null) {
                    savedTraitLabel = "${updated.dimension}(${updated.evidenceCount}/2${if (updated.promoted) "·已晋升" else "·观察中"})"
                }
            }
        }

        // Tiered dispatch_actions: Tier-1 auto-executes, Tier-2 waits for inline user confirm/reject
        val autoExecuted = mutableListOf<String>()
        val pendingActions = mutableListOf<Map<String, Any?>>()
        if (brainJson != null) {
            for (act in brainJson.dispatchActions) {
                when (act.type.uppercase()) {
                    "PARK_IDEA" -> if (act.value.isNotBlank() || act.title.isNotBlank()) {
                        BioContractStore.appendParkingLot(app, "${act.title} ${act.value}".trim(), now)
                        autoExecuted.add("已自动泊车：${act.title.ifBlank { act.value.take(20) }}")
                    }
                    "SEARCH_OBSIDIAN" -> {
                        val hitCnt = runCatching { ObsidianSafSyncService.findRelatedNotes(app, act.value.ifBlank { trimmed }, 2).size }.getOrDefault(0)
                        autoExecuted.add("已查本地笔记(${hitCnt}条)")
                    }
                    "UPDATE_ANCHOR", "ADD_PROCESS", "INVALIDATE_EDGE", "SET_BLOCKED_GEMINI" -> {
                        pendingActions.add(act.toMap())
                    }
                }
            }
        }

        // Step 6: ACC MetaCog Audit (anti-sycophancy breaker + de-AI-slop + multi-bubble)
        val audit = SocialPragmaticsAndAccEngine.auditAndPolishReply(candidateReply, realInnerOs, oldTom.agreementStreak, decoding)
        val finalBubbles = if (parked) {
            listOf("这个点子我先悄悄丢进 21:30 的泊位了，现在别分心。", audit.bubbles.first())
        } else audit.bubbles

        // Merge ToM deltas from real LLM
        val td = brainJson?.tomDelta ?: TomDelta()
        val finalTom = TomSnapshot(
            energyLevel = (nextTomBase.energyLevel + td.energyDelta).coerceIn(10, 100),
            defensiveness = (nextTomBase.defensiveness + td.defensivenessDelta).coerceIn(0.05, 1.0),
            avoidanceThreshold = nextTomBase.avoidanceThreshold,
            topAvoidedThing = td.topAvoided.ifBlank { nextTomBase.topAvoidedThing },
            trustReserve = nextTomBase.trustReserve,
            agreementStreak = audit.nextAgreementStreak,
        )
        db.saveTomState(
            TomUserStateRow(
                finalTom.energyLevel, finalTom.defensiveness, finalTom.avoidanceThreshold,
                finalTom.topAvoidedThing, finalTom.trustReserve, finalTom.agreementStreak, now,
            ),
        )
        lastReflected = LimbicEmotionEngine.reflectAssistantTurn(lastReflected, audit.cleanedReply)

        // 4-Layer Honest X-Ray payload
        val xrayMap = linkedMapOf(
            "innerOs" to audit.innerOs,
            "modelUsed" to (modelUsed.ifBlank { "local_offline" }),
            "parsedFromJson" to (brainJson?.parsedFromJson ?: false),
            "retryCount" to retryCount,
            "offlineFallback" to isOfflineFallback,
            "modality" to modality.labelZh,
            "limbicWords" to limbicWords.ifBlank { "平稳" },
            "reflectedSelf" to lastReflected.label,
            "tom" to linkedMapOf(
                "energy" to finalTom.energyLevel,
                "defensiveness" to finalTom.defensiveness,
                "trust" to finalTom.trustReserve,
                "agreementStreak" to finalTom.agreementStreak,
            ),
            "pragmaticAct" to decoding.act.labelZh,
            "thinkingTier" to if (useSys2) "SYSTEM_2_DEEP" else "SYSTEM_1_FAST",
            "errorTrace" to rawOutcome.errorTrace,
            "puzzle" to linkedMapOf(
                "core" to decoding.puzzleBoard.coreSituation,
                "known" to decoding.puzzleBoard.knownPieces,
                "missing" to decoding.puzzleBoard.missingPieces,
            ),
            "fourSourceAmmo" to linkedMapOf(
                "usage" to ammoPack.usageSummary,
                "obsidian" to ammoPack.obsidianSummary,
                "processAndEdges" to ammoPack.processAndEdgesSummary,
                "traitsAndFar" to ammoPack.traitsAndFarSummary,
            ),
            "evidences" to (brainJson?.memoryCallbacks.orEmpty().ifEmpty { memoryPacket.items.map { "[${it.grade.name}] ${it.text}" } }),
            "reconcileAlerts" to reconcileAlerts,
            "extractedEdges" to savedEdges,
            "traitSignal" to savedTraitLabel,
            "autoExecuted" to autoExecuted,
            "pendingActions" to pendingActions,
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

        BioContractStore.appendDialogueStack(
            app,
            DialogueStackRecord(
                ts = now, userText = trimmed, sensorySnapshot = usageSummary.take(180),
                pragmaticTag = decoding.act.code,
                tomSnapshot = "e=${finalTom.energyLevel},d=${"%.2f".format(finalTom.defensiveness)}",
                innerOs = audit.innerOs.take(400), bubbles = finalBubbles, receiptPtr = receiptPtr,
                progress = BioContractFormat.enforceReceiptProgress(receiptPtr), xrayJson = xrayJson,
            ),
        )

        nonWhitelistChurnWindow = 0
        if (receiptPtr.isNotBlank() || savedEdges.isNotEmpty()) refreshActiveBoard(app, now)

        return linkedMapOf(
            "ok" to true,
            "messageId" to replyMsgId,
            "bubbles" to finalBubbles,
            "content" to finalBubbles.joinToString("\n"),
            "pendingActions" to pendingActions,
            "autoExecuted" to autoExecuted,
            "xray" to xrayMap,
            "parked" to parked,
            "activeBoard" to BioContractStore.readActiveBoard(app),
        )
    }

    /** Execute or reject a Tier-2 dispatch action surfaced inline in chat. */
    fun applyPendingDispatchAction(context: Context, actionJson: String, approved: Boolean): Map<String, Any?> {
        val app = context.applicationContext ?: context
        val now = TestClock.nowMs(app)
        val m = runCatching { AnchorJson.parse(actionJson) as? Map<*, *> }.getOrNull()
            ?: return mapOf("ok" to false, "message" to "动作数据格式异常")
        val type = m["type"]?.toString()?.trim()?.uppercase().orEmpty()
        val title = m["title"]?.toString()?.trim().orEmpty()
        val value = m["value"]?.toString()?.trim().orEmpty()
        val targetId = m["targetId"]?.toString()?.trim().orEmpty()
        if (!approved) return mapOf("ok" to true, "message" to "已驳回：$type")

        val db = CognitiveCoreDb.get(app)
        ensureSeededProcesses(app, now)
        return when (type) {
            "ADD_PROCESS" -> {
                val res = upsertProcess(app, "", title.ifBlank { value.take(24) }, "READY", "", 0L, 2, value, now)
                refreshActiveBoard(app, now)
                res
            }
            "UPDATE_ANCHOR" -> {
                val target = if (targetId.isNotBlank()) db.getProcess(targetId) else db.listProcesses(false).firstOrNull()
                if (target != null) {
                    db.upsertProcess(target.copy(exitProofSpec = value.ifBlank { title }.take(140), state = ProcessState.RUNNING, updatedMs = now))
                    refreshActiveBoard(app, now)
                    mapOf("ok" to true, "message" to "已更新唯一锚点：${target.title}")
                } else {
                    upsertProcess(app, "", title.ifBlank { "当前锚点" }, "RUNNING", "", 0L, 2, value, now)
                }
            }
            "INVALIDATE_EDGE" -> {
                val parts = value.split(":", "：", limit = 2)
                val subj = title.ifBlank { parts.firstOrNull().orEmpty().ifBlank { "主线" } }
                val newVal = parts.getOrNull(1)?.trim().orEmpty().ifBlank { value }
                db.upsertTemporalEdgeWithInvalidation("te_${UUID.randomUUID().toString().take(8)}", subj, "口径", newVal, "confirm_action", now)
                refreshActiveBoard(app, now)
                mapOf("ok" to true, "message" to "已记录口径变更并留痕旧记录")
            }
            "SET_BLOCKED_GEMINI" -> {
                val target = if (targetId.isNotBlank()) db.getProcess(targetId) else db.listProcesses(false).firstOrNull()
                val res = handoffToGemini(app, value.ifBlank { title }, target?.id.orEmpty())
                res
            }
            else -> mapOf("ok" to false, "message" to "未知动作类型：$type")
        }
    }

    /** Module 1 / v28.5: Create or update a process with hard <=5 cap, DAG checks, constraints & matter sync. */
    fun upsertProcess(
        context: Context,
        id: String,
        title: String,
        stateCode: String = "READY",
        dependsOnId: String = "",
        deadlineMs: Long = 0L,
        energyCost: Int = 2,
        exitProofSpec: String = "",
        nowMs: Long = TestClock.nowMs(context),
        windowRuleCode: String = "",
        contextTagCode: String = "",
        waitingFor: String = "",
        followUpHours: Int = 0,
    ): Map<String, Any?> {
        val app = context.applicationContext ?: context
        val db = CognitiveCoreDb.get(app)
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return mapOf("ok" to false, "message" to "进程标题不能为空")
        val existingList = db.listProcesses(includeClosed = true)
        val pid = id.trim().ifBlank { "pr_${UUID.randomUUID().toString().take(8)}" }
        val isNew = existingList.none { it.id == pid }
        if (isNew) {
            val capCheck = ProcessSchedulerEngine.canAddActiveProcess(existingList)
            if (!capCheck.ok) return mapOf("ok" to false, "message" to capCheck.reason)
        }
        val depCheck = ProcessSchedulerEngine.validateDependency(existingList, pid, dependsOnId)
        if (!depCheck.ok) return mapOf("ok" to false, "message" to depCheck.reason)

        val desiredState = ProcessState.fromCode(stateCode)
        val existingNode = existingList.firstOrNull { it.id == pid }
        val nextWaiting = waitingFor.trim().ifBlank { existingNode?.waitingFor.orEmpty() }
        val nextFollowUp = when {
            followUpHours > 0 -> nowMs + followUpHours * 3_600_000L
            waitingFor.isNotBlank() && (existingNode?.followUpAtMs ?: 0L) <= 0L -> nowMs + 48 * 3_600_000L
            else -> existingNode?.followUpAtMs ?: 0L
        }
        val node = ProcessNode(
            id = pid,
            title = cleanTitle.take(48),
            state = if (nextWaiting.isNotBlank() && waitingFor.isNotBlank() && desiredState == ProcessState.READY) ProcessState.WAITING_RECEIPT else desiredState,
            dependsOnId = dependsOnId.trim(),
            deadlineMs = deadlineMs,
            energyCost = energyCost.coerceIn(1, 3),
            exitProofSpec = exitProofSpec.trim().take(140),
            receiptPtr = existingNode?.receiptPtr.orEmpty(),
            deferCount = existingNode?.deferCount ?: 0,
            geminiTicketId = existingNode?.geminiTicketId.orEmpty(),
            updatedMs = nowMs,
            windowRule = if (windowRuleCode.isNotBlank()) TimeWindowRule.fromCode(windowRuleCode) else (existingNode?.windowRule ?: TimeWindowRule.ANYTIME),
            contextTag = if (contextTagCode.isNotBlank()) ContextTag.fromCode(contextTagCode) else (existingNode?.contextTag ?: ContextTag.ANY),
            waitingFor = nextWaiting.take(48),
            followUpAtMs = nextFollowUp,
            dossierJson = existingNode?.dossierJson ?: "{}",
        )
        if (desiredState == ProcessState.RUNNING && node.dependsOnId.isNotEmpty()) {
            val startCheck = ProcessSchedulerEngine.canStartRunning(existingList + node, pid)
            if (!startCheck.ok) return mapOf("ok" to false, "message" to startCheck.reason)
        }
        db.upsertProcess(node)
        // Reverse-sync matching NextDb.matters so both boards stay aligned
        runCatching {
            val mainDb = NextDb.get(app)
            val hit = mainDb.listMatters(includeDone = false).firstOrNull {
                "pr_${it.id.take(12)}" == pid || it.title == cleanTitle
            }
            if (hit != null && node.exitProofSpec.isNotBlank()) {
                mainDb.upsertMatter(hit.copy(nextStep = node.exitProofSpec.take(60), lastTouchedMs = nowMs, updatedMs = nowMs))
            }
        }
        refreshActiveBoard(app, nowMs)
        return mapOf("ok" to true, "message" to "已保存进程：${node.title}", "process" to node.toMap())
    }

    /** v28.5: Update real-world constraint fields (time window, context, waiting-for follow-up). */
    fun updateProcessConstraints(
        context: Context,
        processId: String,
        windowRuleCode: String,
        contextTagCode: String,
        waitingFor: String,
        followUpHours: Int,
        nowMs: Long = TestClock.nowMs(context),
    ): Map<String, Any?> {
        val app = context.applicationContext ?: context
        val db = CognitiveCoreDb.get(app)
        val node = db.getProcess(processId) ?: return mapOf("ok" to false, "message" to "未找到进程")
        val cleanWait = waitingFor.trim()
        val followUpMs = when {
            followUpHours > 0 -> nowMs + followUpHours * 3_600_000L
            cleanWait.isNotBlank() && node.followUpAtMs <= 0L -> nowMs + 48 * 3_600_000L
            cleanWait.isBlank() -> 0L
            else -> node.followUpAtMs
        }
        val nextState = if (cleanWait.isNotBlank() && node.state == ProcessState.READY) ProcessState.WAITING_RECEIPT else node.state
        val updated = node.copy(
            state = nextState,
            windowRule = TimeWindowRule.fromCode(windowRuleCode),
            contextTag = ContextTag.fromCode(contextTagCode),
            waitingFor = cleanWait.take(48),
            followUpAtMs = followUpMs,
            updatedMs = nowMs,
        )
        db.upsertProcess(updated)
        refreshActiveBoard(app, nowMs)
        return mapOf("ok" to true, "message" to "已更新约束：${updated.windowRule.labelZh} · ${updated.contextTag.labelZh}")
    }

    /** v28.5: Unified inbox clue capture -> auto-triage into matching process CaseDossier (or parking lot). */
    fun ingestInboxClue(
        context: Context,
        rawClue: String,
        targetProcessId: String = "",
        nowMs: Long = TestClock.nowMs(context),
    ): Map<String, Any?> {
        val app = context.applicationContext ?: context
        val clean = rawClue.trim()
        if (clean.isEmpty()) return mapOf("ok" to false, "message" to "线索内容为空")
        val db = CognitiveCoreDb.get(app)
        ensureSeededProcesses(app, nowMs)
        val active = db.listProcesses(false)
        db.insertMemCell("ic_${UUID.randomUUID().toString().take(8)}", clean, "inbox_clue", CorrectionStrength.NONE, "", false, nowMs)
        val tri = CaseDossierEngine.triageAndMergeLocal(clean, active, targetProcessId, nowMs)
        if (tri.matchedProcessId.isBlank()) {
            BioContractStore.appendParkingLot(app, clean, nowMs)
            return mapOf("ok" to true, "matched" to false, "message" to "未命中活跃事务，已先收入灵感泊位")
        }
        val matched = active.first { it.id == tri.matchedProcessId }
        val nextWait = if (tri.detectedWaitingFor.isNotBlank()) tri.detectedWaitingFor else matched.waitingFor
        val nextFollowUp = if (tri.detectedWaitingFor.isNotBlank()) nowMs + 48 * 3_600_000L else matched.followUpAtMs
        db.updateProcessDossier(
            id = matched.id,
            dossierJson = tri.updatedDossier.toJson(),
            waitingFor = nextWait,
            followUpAtMs = nextFollowUp,
            nowMs = nowMs,
        )
        if (tri.detectedWaitingFor.isNotBlank() && matched.state == ProcessState.READY) {
            db.updateProcessState(matched.id, ProcessState.WAITING_RECEIPT, nowMs = nowMs)
        }
        // Auto-distill every 2 new clues if doc model reachable (best-effort)
        if (tri.updatedDossier.rawClueCount > 0 && tri.updatedDossier.rawClueCount % 2 == 0) {
            runCatching { distillProcessDossier(app, matched.id, nowMs) }
        }
        refreshActiveBoard(app, nowMs)
        val catLabel = when (tri.category) {
            "UNKNOWN" -> "待破黑盒"
            "FAILED_PATH" -> "已排死路"
            "WAITING" -> "等待催办"
            else -> "已知事实"
        }
        return mapOf(
            "ok" to true,
            "matched" to true,
            "processId" to matched.id,
            "category" to tri.category,
            "message" to "已归档到「${matched.title} · $catLabel」",
        )
    }

    /** v28.5: Distill a process's living CaseDossier using docModel (merges clues & constraints cleanly). */
    fun distillProcessDossier(
        context: Context,
        processId: String,
        nowMs: Long = TestClock.nowMs(context),
    ): Map<String, Any?> {
        val app = context.applicationContext ?: context
        val db = CognitiveCoreDb.get(app)
        val proc = db.getProcess(processId) ?: return mapOf("ok" to false, "message" to "未找到对应事务")
        val current = CaseDossier.fromJson(proc.dossierJson)
        val recentClues = db.listRecentMemCells(24)
            .filter { it.source in setOf("inbox_clue", "gemini_share_return", "user_turn") && (it.content.contains(proc.title.take(4)) || current.isEmpty()) }
            .map { it.content }
        val edges = db.listActiveTemporalEdges(8).map { "${it.subject}${it.predicate}=${it.objectVal}" }
        val msgs = CaseDossierEngine.buildDossierDistillPrompt(proc.title, current, recentClues.ifEmpty { listOf(proc.exitProofSpec) }, edges)
        val outcome = runCatching {
            Agent2ApiClient.postMessagesWithOutcome(app, msgs, useSystem2 = false, role = "doc", maxTokens = 750, budgetMs = 26_000L)
        }.getOrElse { e -> Agent2ApiClient.ApiCallOutcome(ok = false, errorTrace = e.javaClass.simpleName) }
        if (!outcome.ok || outcome.content.isBlank()) {
            return mapOf("ok" to false, "message" to "卷宗蒸馏暂未联通（${outcome.errorTrace.ifBlank { "网络不可达" }}）")
        }
        val parsed = CaseDossierEngine.parseDossierDistillJson(outcome.content, current, nowMs)
        if (!parsed.ok) return mapOf("ok" to false, "message" to "蒸馏返回格式异常，已保留原卷宗")
        val nextWin = if (parsed.windowRule.isNotBlank()) TimeWindowRule.fromCode(parsed.windowRule) else proc.windowRule
        val nextCtx = if (parsed.contextTag.isNotBlank()) ContextTag.fromCode(parsed.contextTag) else proc.contextTag
        val nextWait = parsed.waitingFor.ifBlank { proc.waitingFor }
        val nextFollowUp = if (parsed.waitingFor.isNotBlank() && proc.followUpAtMs <= 0L) nowMs + 48 * 3_600_000L else proc.followUpAtMs
        db.updateProcessDossier(proc.id, parsed.dossier.toJson(), nextWait, nextFollowUp, nextWin, nextCtx, nowMs)
        refreshActiveBoard(app, nowMs)
        return mapOf("ok" to true, "message" to "已重新蒸馏「${proc.title}」卷宗（已知${parsed.dossier.knownFacts.size} · 黑盒${parsed.dossier.openUnknowns.size}）")
    }

    /** Compute real 7-day average completions from NextDb for RealityCheckAuditor & TacticalBriefing. */
    private fun computeAvgDailyDone7d(app: Context, nowMs: Long): Double {
        return runCatching {
            val mainDb = NextDb.get(app)
            val cache = mutableMapOf<String, Map<String, Int>>()
            var total = 0
            for (d in 0 until 7) {
                val dk = NextDb.todayKey(nowMs - d * 86_400_000L)
                val ym = dk.take(7)
                val map = cache.getOrPut(ym) { mainDb.listAchievementCountsByDay(ym) }
                total += map[dk] ?: 0
            }
            (total / 7.0).coerceAtLeast(0.0)
        }.getOrDefault(1.5)
    }

    /** Sync NextDb matter add/advance/close into CognitiveCoreDb.process_board so both stay aligned. */
    fun syncMatterToProcessBoard(context: Context, matter: MatterRow, markDone: Boolean = false) {
        val app = context.applicationContext ?: context
        val db = CognitiveCoreDb.get(app)
        val pid = "pr_${matter.id.take(12)}"
        val now = System.currentTimeMillis()
        val existing = db.getProcess(pid)
        if (markDone) {
            if (existing != null) db.updateProcessState(pid, ProcessState.DONE, receiptPtr = "matter_done:${matter.title.take(18)}", nowMs = now)
            return
        }
        if (existing != null) {
            db.upsertProcess(existing.copy(title = matter.title.take(48), exitProofSpec = matter.nextStep.ifBlank { existing.exitProofSpec }.take(140), updatedMs = now))
        } else if (matter.lane == "MAINLINE" && ProcessSchedulerEngine.canAddActiveProcess(db.listProcesses(false)).ok) {
            db.upsertProcess(ProcessNode(id = pid, title = matter.title.take(48), state = ProcessState.READY, energyCost = 2, exitProofSpec = matter.nextStep.ifBlank { "获取 1 条可核验外部回执" }.take(140), updatedMs = now))
        }
    }

    /** Module 1: Transition state strictly honoring dependency & non-blank receiptPtr gates. */
    fun updateProcessState(
        context: Context,
        id: String,
        targetStateCode: String,
        receiptPtr: String = "",
        nowMs: Long = TestClock.nowMs(context),
    ): Map<String, Any?> {
        val app = context.applicationContext ?: context
        val db = CognitiveCoreDb.get(app)
        val all = db.listProcesses(includeClosed = true)
        val node = all.firstOrNull { it.id == id } ?: return mapOf("ok" to false, "message" to "未找到进程")
        val target = ProcessState.fromCode(targetStateCode)

        if (target == ProcessState.DONE) {
            val doneCheck = ProcessSchedulerEngine.markProcessDone(node, receiptPtr, nowMs)
            if (!doneCheck.ok) return mapOf("ok" to false, "message" to doneCheck.reason)
            db.upsertProcess(doneCheck.updatedNode!!)
            refreshActiveBoard(app, nowMs)
            return mapOf("ok" to true, "message" to doneCheck.reason)
        }
        if (target == ProcessState.RUNNING) {
            val runCheck = ProcessSchedulerEngine.canStartRunning(all, id)
            if (!runCheck.ok) return mapOf("ok" to false, "message" to runCheck.reason)
        }
        val nextDefer = if (target == ProcessState.READY && node.state == ProcessState.RUNNING) node.deferCount + 1 else node.deferCount
        db.updateProcessState(id, target, deferCount = nextDefer, nowMs = nowMs)
        refreshActiveBoard(app, nowMs)
        return mapOf("ok" to true, "message" to "「${node.title}」已切为 ${target.labelZh}")
    }

    /** Reject a thinking trait dimension -> permanently tombstoned. */
    fun rejectTraitDimension(context: Context, dimension: String): Map<String, Any?> {
        val app = context.applicationContext ?: context
        val dim = dimension.trim()
        if (dim.isEmpty()) return mapOf("ok" to false, "message" to "维度为空")
        CognitiveCoreDb.get(app).addTombstone("tb_tr_${UUID.randomUUID().toString().take(6)}", dim, "用户不认该思维特质", System.currentTimeMillis())
        return mapOf("ok" to true, "message" to "已把「$dim」写入墓碑，后续不再推断展示")
    }

    /** Module 3: Real FadeMem metabolism persisted into `mem_scenes.availability`. */
    fun runFadeMemMetabolism(context: Context, nowMs: Long = TestClock.nowMs(context)): Map<String, Any?> {
        val app = context.applicationContext ?: context
        val db = CognitiveCoreDb.get(app)
        val scenes = db.listMemScenes(200)
        val res = HippocampusEngramEngine.applyFadeMetabolism(scenes, nowMs, tauDays = 14.0, coldThreshold = 0.18)
        res.updatedScenes.forEach { sc -> db.updateSceneAvailability(sc.id, sc.availability) }
        lastFadeTickMs = nowMs
        val stats = linkedMapOf(
            "hotCount" to res.hotScenes.size,
            "coldCount" to res.coldArchivedScenes.size,
            "pinnedCount" to res.pinnedCount,
            "lastFadeMs" to nowMs,
        )
        lastFadeStats = stats
        return stats
    }

    /** Link B: 30m brainstem slot integration + Void Detection + FadeMem + DMN collision. */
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
            if (isPluginEnabled(app, "fademem", true) && nowMs - lastFadeTickMs >= FADE_TICK_INTERVAL_MS) {
                runFadeMemMetabolism(app, nowMs)
            }
            val drowsy = BrainstemClockEngine.drowsinessOf(hour, minute, screenOnMin)
            if (drowsy >= 1.0 && nowMs - lastSleepConsolidationMs >= 6 * 3600_000L) {
                runSleepConsolidationNow(app, nowMs)
            }
            if (isPluginEnabled(app, "dmn_wander", true)) {
                evaluateDmnOnce(app, nowMs, hour, minute, screenOnMin, voidSilentMin)
            }
            // v28.4 Closed-loop auto-reconcile on real behavioral drift (churn >= 6 or screen-off >= 30m)
            if ((nonWhitelistChurnWindow >= 6 || voidSilentMin >= 30) &&
                db.listProcesses(false).any { it.state == ProcessState.RUNNING }
            ) {
                triggerReconcileNow(app, driftLevel = 2, nowMs = nowMs)
            }
        }
    }

    private fun evaluateDmnOnce(app: Context, nowMs: Long, hour: Int, minute: Int, screenOnMin: Int, voidSilentMin: Int) {
        val db = CognitiveCoreDb.get(app)
        ensureSeededProcesses(app, nowMs)
        val topProc = db.listProcesses(false).firstOrNull()
        val topMatter = NextDb.get(app).listMatters(lane = "MAINLINE", includeDone = false).firstOrNull()
        val topic = topProc?.title ?: topMatter?.title ?: return
        val hypothesis = topProc?.exitProofSpec?.ifBlank { "拿到 1 个外部真实回执" } ?: topMatter?.nextStep.orEmpty()
        val lastTouched = topProc?.updatedMs ?: topMatter?.lastTouchedMs ?: nowMs
        val ageDays = ((nowMs - lastTouched).coerceAtLeast(0L)) / 86_400_000.0
        val uWeight = BrainstemClockEngine.unresolvedWeight(ageDays, hasExternalReceipt = false)
        val anomalyBoost = when {
            nonWhitelistChurnWindow >= 5 -> 0.40
            voidSilentMin >= 25 -> 0.32
            else -> 0.12
        }
        val cand = DmnCandidate(
            topic = topic,
            hypothesis = hypothesis.ifBlank { "拿到 1 个外部真实回执" },
            rawUrgency = (0.35 + anomalyBoost + (ageDays * 0.08)).coerceIn(0.0, 1.0),
            unresolvedWeight = uWeight.coerceIn(0.0, 1.0),
            sourceAnchor = topProc?.id ?: topMatter?.id.orEmpty(),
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

    /** Link C: Sleep-time consolidation (heat/cold separation + FadeMem decay). */
    fun runSleepConsolidationNow(context: Context, nowMs: Long = TestClock.nowMs(context)): Map<String, Any?> {
        val app = context.applicationContext ?: context
        lastSleepConsolidationMs = nowMs
        val db = CognitiveCoreDb.get(app)
        val cells = db.listRecentMemCells(60, onlyUnconsolidated = true)
        val scenes = db.listMemScenes(80)
        val activeProcs = db.listProcesses(false)
        val cases = activeProcs.map { p ->
            ActiveBoardCase(
                title = p.title,
                ageDays = ((nowMs - p.updatedMs).coerceAtLeast(0L)) / 86_400_000.0,
                hasReceipt = p.state == ProcessState.DONE,
                nextAction = p.exitProofSpec.ifBlank { p.state.labelZh },
            )
        }
        val facts = db.listActiveTemporalEdges(6).map { "${it.subject}${it.predicate}：${it.objectVal}" }
        val pendingReceipts = activeProcs.map { "${it.title} · ${it.state.labelZh}" }
        val prevBoard = BioContractStore.readActiveBoard(app)
        val res = DmnAndSleepConsolidationEngine.runSleepTimeConsolidation(
            unconsolidatedCells = cells, existingScenes = scenes, cases = cases,
            blackboxFacts = facts, pendingReceipts = pendingReceipts,
            previousBoardMd = prevBoard, updatedDate = NextDb.todayKey(nowMs), nowMs = nowMs,
        )
        res.mergedScenes.forEach(db::upsertMemScene)
        db.markCellsConsolidated(cells.map { it.id })
        // Doc-role model digest for >=3 unconsolidated cells (gracefully offline-safe)
        var docDigest = ""
        if (cells.size >= 3) {
            val rawCellsText = cells.takeLast(12).joinToString("\n") { "- ${it.content.take(140)}" }
            docDigest = runCatching {
                Agent2ApiClient.summarizeWithDocModel(app, "睡眠期记忆整理", rawCellsText, maxTokens = 420).orEmpty()
            }.getOrDefault("")
            if (docDigest.isNotBlank()) {
                db.upsertMemScene(
                    MemSceneModel(
                        id = "sc_digest_${NextDb.todayKey(nowMs)}",
                        topic = "${NextDb.todayKey(nowMs)} 整理摘要",
                        summary = docDigest.take(280),
                        hitCount = 1, pinned = false, qValue = 0.65, availability = 1.0, updatedMs = nowMs,
                    ),
                )
            }
        }
        val fadeStats = runFadeMemMetabolism(app, nowMs)
        val (boardOk, boardMsg) = BioContractStore.overwriteActiveBoard(app, res.activeBoardMd)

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
            "boardMsg" to "$boardMsg · 热${fadeStats["hotCount"]}/冷${fadeStats["coldCount"]}",
            "safeCheck" to res.safeCheck.reason,
            "activeBoard" to res.activeBoardMd,
            "candidateSkillSaved" to savedSkill.isNotBlank(),
            "docDigestUsed" to docDigest.isNotBlank(),
            "fadeStats" to fadeStats,
        )
    }

    /** v28.4 Closed-Loop Auto-Reconcile: actually mutates SQLite energy budget & saves undo snapshot. */
    fun applyEnergyBudgetToBoard(
        context: Context,
        dailyBudget: Int = 4,
        nowMs: Long = TestClock.nowMs(context),
    ): List<String> {
        val app = context.applicationContext ?: context
        val db = CognitiveCoreDb.get(app)
        val active = db.listProcesses(includeClosed = false)
        val plan = ProcessSchedulerEngine.scheduleWithinEnergyBudget(active, dailyBudget, nowMs)
        val changed = mutableListOf<String>()
        for (proc in active) {
            if (proc.id in plan.deferredIds && proc.state == ProcessState.RUNNING) {
                val updated = proc.copy(state = ProcessState.READY, deferCount = proc.deferCount + 1, updatedMs = nowMs)
                db.upsertProcess(updated)
                changed.add("降档「${proc.title}」(超电量预算)")
            }
        }
        return changed
    }

    /** Module 1: Reconcile Loop that REALLY mutates process_board (with undo snapshot & zero auto-abandon). */
    fun triggerReconcileNow(context: Context, driftLevel: Int = 1, nowMs: Long = TestClock.nowMs(context)): Map<String, Any?> {
        val app = context.applicationContext ?: context
        val db = CognitiveCoreDb.get(app)
        ensureSeededProcesses(app, nowMs)
        val activeProcs = db.listProcesses(includeClosed = false)
        val plan = ProcessSchedulerEngine.evaluateReconcile(activeProcs, lastReconcileMs, nowMs, driftLevel)
        val mutated = mutableListOf<String>()
        if (plan.triggered) {
            lastAutoReconcileSnapshot = activeProcs
            mutated.addAll(applyEnergyBudgetToBoard(app, dailyBudget = 4, nowMs = nowMs))
            val latest = db.listProcesses(includeClosed = false)
            if (latest.none { it.state == ProcessState.RUNNING }) {
                val topEligible = latest.firstOrNull { ProcessSchedulerEngine.canStartRunning(db.listProcesses(true), it.id).ok }
                if (topEligible != null) {
                    db.updateProcessState(topEligible.id, ProcessState.RUNNING, nowMs = nowMs)
                    mutated.add("提升「${topEligible.title}」为推进中")
                }
            }
            lastReconcileMs = nowMs
            val auditText = if (mutated.isEmpty()) "重排校准：当前电量与主次合理" else "自动重排：${mutated.joinToString("；")}"
            lastAutoReconcileSummary = auditText
            db.insertMemCell("ar_${UUID.randomUUID().toString().take(8)}", auditText, "auto_reconcile", CorrectionStrength.NONE, "", false, nowMs)
            refreshActiveBoard(app, nowMs)
        } else if (driftLevel >= 2) {
            val running = activeProcs.firstOrNull { it.state == ProcessState.RUNNING }
            if (running != null && !running.exitProofSpec.contains("[缩片5-10m]")) {
                lastAutoReconcileSnapshot = activeProcs
                db.upsertProcess(running.copy(exitProofSpec = "[缩片5-10m] ${running.exitProofSpec}".take(140), updatedMs = nowMs))
                lastAutoReconcileSummary = "冷却期内原地缩片「${running.title}」为 5-10m"
                mutated.add(lastAutoReconcileSummary)
                db.insertMemCell("ar_${UUID.randomUUID().toString().take(8)}", lastAutoReconcileSummary, "auto_reconcile", CorrectionStrength.NONE, "", false, nowMs)
                refreshActiveBoard(app, nowMs)
            }
        }
        val msg = if (mutated.isNotEmpty()) mutated.joinToString(" · ")
            else (plan.actions.firstOrNull()?.summary ?: if (plan.cooldownBlocked) "仍在重排冷却窗口内" else "排程已校准")
        return linkedMapOf(
            "ok" to true,
            "triggered" to plan.triggered,
            "cooldownBlocked" to plan.cooldownBlocked,
            "urgentDeadlineBypass" to plan.urgentDeadlineBypass,
            "mutated" to mutated,
            "reason" to plan.reason,
            "message" to msg,
            "actions" to plan.actions.map { mapOf("kind" to it.kind.name, "targetId" to it.targetId, "summary" to it.summary) },
        )
    }

    /** 1-tap rollback for last auto-reconcile state mutation. */
    fun undoLastAutoReconcile(context: Context): Map<String, Any?> {
        val app = context.applicationContext ?: context
        if (lastAutoReconcileSnapshot.isEmpty()) return mapOf("ok" to false, "message" to "暂无可撤销的自动重排记录")
        val db = CognitiveCoreDb.get(app)
        lastAutoReconcileSnapshot.forEach(db::upsertProcess)
        val restoredCount = lastAutoReconcileSnapshot.size
        lastAutoReconcileSnapshot = emptyList()
        lastAutoReconcileSummary = ""
        refreshActiveBoard(app, TestClock.nowMs(app))
        return mapOf("ok" to true, "message" to "已撤销上次自动重排（恢复 $restoredCount 个进程状态）")
    }

    /** External real-world collision receipt clearing unresolved_weight & closing matching process (strict anti-filler). */
    fun submitExternalReceipt(context: Context, matterIdOrTitle: String, receiptSummary: String): Map<String, Any?> {
        val app = context.applicationContext ?: context
        val now = TestClock.nowMs(app)
        val clean = receiptSummary.trim()
        val db = CognitiveCoreDb.get(app)
        val matchedProc = db.listProcesses(false).firstOrNull {
            matterIdOrTitle.isBlank() || it.id == matterIdOrTitle || it.title.contains(matterIdOrTitle)
        }
        val checkNode = matchedProc ?: ProcessNode("tmp", matterIdOrTitle.ifBlank { "回执" }, ProcessState.WAITING_RECEIPT)
        val doneCheck = ProcessSchedulerEngine.markProcessDone(checkNode, clean, now)
        if (!doneCheck.ok) {
            return mapOf("ok" to false, "reason" to doneCheck.reason)
        }
        db.insertMemCell("rc_${UUID.randomUUID().toString().take(8)}", "回执：$matterIdOrTitle — $clean", "external_receipt", CorrectionStrength.NONE, "receipt:$now", false, now)
        // Pin verified receipt directly into MemScene so FadeMem keeps real high-value memories!
        val pinnedScene = MemSceneModel("sc_rc_${UUID.randomUUID().toString().take(6)}", matterIdOrTitle.ifBlank { "外部实锤" }.take(24), clean.take(180), hitCount = 1, pinned = true, qValue = 0.9, availability = 1.0, updatedMs = now)
        db.upsertMemScene(pinnedScene)

        if (matchedProc != null && doneCheck.updatedNode != null) {
            db.upsertProcess(doneCheck.updatedNode)
        }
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
        return mapOf("ok" to true, "message" to "外部回执已核销，已刷新活战局", "activeBoard" to BioContractStore.readActiveBoard(app))
    }

    /** Module 4 / v28.5: Mode-targeted 5-part dossier-aware Gemini ticket over native Intent.ACTION_SEND. */
    fun handoffToGemini(
        context: Context,
        focusedQuestion: String,
        processId: String = "",
        modeCode: String = "SCOUT_BLACKBOX",
    ): Map<String, Any?> {
        val app = context.applicationContext ?: context
        val now = TestClock.nowMs(app)
        val db = CognitiveCoreDb.get(app)
        ensureSeededProcesses(app, now)
        val targetProc = if (processId.isNotBlank()) db.getProcess(processId) else db.listProcesses(false).firstOrNull()
        val targetDossier = targetProc?.let { CaseDossier.fromJson(it.dossierJson) }
        val mode = GeminiTicketMode.fromCode(modeCode)
        val board = ensureActiveBoardExists(app, now)
        val activeSid = NextPrefs.lastActiveSessionId(app).ifBlank { "default" }
        val recentTurns = NextDb.get(app).listSessionMessages(activeSid, 5)
            .map { "${if (it.role == "user") "我" else "语锚"}：${it.content.take(90)}" }
        val knownFacts = db.listActiveTemporalEdges(4).map { "${it.subject}${it.predicate}=${it.objectVal}" }
        val usage = buildRealUsageAndSensorySummary(app, now)
        val obsHits = runCatching {
            ObsidianSafSyncService.findRelatedNotes(app, "${targetProc?.title.orEmpty()} $focusedQuestion", 2)
                .map { "${it.title}:${it.summarySnippet.take(60)}" }
        }.getOrDefault(emptyList())

        val ticket = GeminiHandoffBridge.buildOutboundTicket(
            activeBoardMd = board,
            recentTurns = recentTurns,
            knownFacts = knownFacts,
            unknowns = listOf("最容易踩坑的隐藏条款/口径是什么", "如何用 1 句问话拿回书面实锤"),
            exitProofSpec = targetProc?.exitProofSpec.orEmpty(),
            usageSummary = usage,
            obsidianHits = obsHits,
            focusedQuestion = focusedQuestion,
            targetProcessTitle = targetProc?.title.orEmpty(),
            mode = mode,
            dossier = targetDossier,
        )
        if (targetProc != null && targetProc.state.isActive) {
            db.updateProcessState(targetProc.id, ProcessState.BLOCKED_GEMINI, geminiTicketId = ticket.ticketId, nowMs = now)
            refreshActiveBoard(app, now)
        }
        val (ok, msg) = GeminiHandoffBridge.launchShareToGemini(app, ticket.payload)
        return mapOf("ok" to ok, "ticketId" to ticket.ticketId, "mode" to mode.labelZh, "message" to "$msg（${mode.labelZh} #${ticket.ticketId}）", "payloadPreview" to ticket.payload.take(280))
    }

    /** Module 4 / v28.5: Full structured distillation + RealityCheckAuditor before user confirms. */
    fun ingestGeminiShare(context: Context, sharedText: String, imageUri: Uri? = null): Map<String, Any?> {
        val app = context.applicationContext ?: context
        val now = TestClock.nowMs(app)
        val clean = sharedText.trim()
        val db = CognitiveCoreDb.get(app)
        val baseParsed = GeminiHandoffBridge.parseReturnTicket(clean)
        val matchedProc = (if (baseParsed.ticketId.isNotBlank()) db.findProcessByTicketId(baseParsed.ticketId) else null)
            ?: db.listProcesses(false).firstOrNull { it.state == ProcessState.BLOCKED_GEMINI }

        val distilledRaw = if (clean.length >= 120) {
            runCatching {
                val prompt = GeminiHandoffBridge.buildGeminiDistillPrompt(clean, matchedProc?.title.orEmpty())
                Agent2ApiClient.postMessagesWithOutcome(app, prompt, useSystem2 = false, role = "doc", maxTokens = 850, budgetMs = 28_000L).content
            }.getOrDefault("")
        } else ""
        val rich = GeminiHandoffBridge.parseRichReturn(clean, distilledRaw)

        val activeProcs = db.listProcesses(false)
        val avg7d = computeAvgDailyDone7d(app, now)
        val energyUsed = activeProcs.filter { it.state == ProcessState.RUNNING }.sumOf { it.energyCost.coerceIn(1, 3) }
        val audit = RealityCheckAuditor.auditGeminiProposal(
            candidateSteps = rich.candidateSteps,
            activeProcessCount = activeProcs.size,
            remainingEnergyBudget = (4 - energyUsed).coerceAtLeast(1),
            avgDailyDone7d = avg7d,
        )

        val cellId = "gm_${UUID.randomUUID().toString().take(8)}"
        val headline = rich.conclusion.ifBlank { clean.take(220) }
        val content = buildString {
            append(if (clean.isNotBlank()) "Gemini回流：$headline" else "Gemini回流图片")
            if (imageUri != null) append(" [图:$imageUri]")
            if (rich.ticketId.isNotBlank()) append(" [#${rich.ticketId}]")
        }
        db.insertMemCell(cellId, content, "gemini_share_return", CorrectionStrength.NONE, imageUri?.toString().orEmpty(), false, now)

        val pendingPayload = linkedMapOf<String, Any?>(
            "id" to cellId,
            "ticketId" to rich.ticketId,
            "matchedProcessId" to matchedProc?.id.orEmpty(),
            "matchedProcessTitle" to matchedProc?.title.orEmpty(),
            "conclusion" to headline.take(220),
            "nextAction" to rich.candidateSteps.firstOrNull()?.title.orEmpty(),
            "proofNeeded" to rich.proofNeeded.take(140),
            "facts" to rich.newFacts.take(4),
            "unknowns" to rich.remainingUnknowns.take(4),
            "risks" to rich.risks.take(4),
            "candidateSteps" to rich.candidateSteps.map { it.toMap() },
            "realityAudit" to audit.toMap(),
            "critiqueSummary" to audit.critiqueSummary,
            "overloaded" to audit.overloaded,
            "createdMs" to now,
        )
        NextPrefs.setPendingGeminiReturnJson(app, AnchorJson.encode(pendingPayload))

        val dayKey = NextDb.todayKey(now)
        val activeSid = NextPrefs.lastActiveSessionId(app).ifBlank { "default" }
        val replyLine = "已结构化蒸馏 Gemini 回流（新事实${rich.newFacts.size} · 候选步${rich.candidateSteps.size}），并完成现实底数反审。请回「大脑 → 对话」顶部确认「采纳瘦身版 / 全量采纳 / 仅存记忆」。"
        NextDb.get(app).appendPingPong(PingPongRow(id = "gm_${UUID.randomUUID().toString().take(8)}", dayKey = dayKey, sessionId = activeSid, sessionTitle = "语锚对话", role = "assistant", content = replyLine, actionCardsJson = "{}", createdMs = now))
        return mapOf("ok" to true, "pending" to true, "ticketId" to rich.ticketId, "overloaded" to audit.overloaded, "message" to replyLine)
    }

    /** User explicitly confirms/saves/ignores a staged Gemini return ticket (supports apply_trimmed). */
    fun confirmPendingGeminiReturn(context: Context, action: String): Map<String, Any?> {
        val app = context.applicationContext ?: context
        val now = TestClock.nowMs(app)
        val raw = NextPrefs.pendingGeminiReturnJson(app)
        if (raw.isBlank()) return mapOf("ok" to false, "message" to "当前无待确认的 Gemini 回执")
        val m = runCatching { AnchorJson.parse(raw) as? Map<*, *> }.getOrNull()
        NextPrefs.setPendingGeminiReturnJson(app, "")
        if (m == null || action.equals("ignore", true)) {
            return mapOf("ok" to true, "message" to "已忽略该条 Gemini 回流")
        }
        val db = CognitiveCoreDb.get(app)
        val conclusion = m["conclusion"]?.toString().orEmpty()
        val proofNeeded = m["proofNeeded"]?.toString().orEmpty()
        val nextAction = m["nextAction"]?.toString().orEmpty()
        val procId = m["matchedProcessId"]?.toString().orEmpty()
        val cellId = m["id"]?.toString().orEmpty()
        val newFacts = (m["facts"] as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }.orEmpty()
        val unknowns = (m["unknowns"] as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }.orEmpty()
        val risks = (m["risks"] as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }.orEmpty()

        if (conclusion.isNotBlank()) {
            db.upsertTemporalEdgeWithInvalidation("gte_${UUID.randomUUID().toString().take(6)}", "Gemini核验", "结论", conclusion.take(90), cellId, now)
            db.upsertMemScene(MemSceneModel("sc_gm_${UUID.randomUUID().toString().take(6)}", "Gemini核验结论", conclusion.take(200), hitCount = 1, pinned = false, qValue = 0.78, availability = 1.0, updatedMs = now))
        }
        val matched = if (procId.isNotBlank()) db.getProcess(procId) else null
        if (matched != null) {
            val merged = CaseDossierEngine.mergeDossier(
                CaseDossier.fromJson(matched.dossierJson),
                CaseDossier(knownFacts = newFacts, openUnknowns = unknowns, nextCheckpoints = risks.map { "避坑：$it" }),
                now,
            )
            db.updateProcessDossier(matched.id, merged.toJson(), nowMs = now)
        }

        if (action.equals("apply_trimmed", true) || action.equals("apply", true)) {
            val auditMap = m["realityAudit"] as? Map<*, *>
            val stepsSrc = if (action.equals("apply_trimmed", true)) {
                (auditMap?.get("trimmedSteps") as? List<*>).orEmpty()
            } else {
                (m["candidateSteps"] as? List<*>).orEmpty()
            }
            var addedCount = 0
            stepsSrc.forEach { item ->
                val sm = item as? Map<*, *> ?: return@forEach
                val stTitle = sm["title"]?.toString()?.trim().orEmpty()
                if (stTitle.isEmpty()) return@forEach
                if (addedCount == 0 && matched != null) {
                    val nextState = if (proofNeeded.isNotBlank()) ProcessState.WAITING_RECEIPT else ProcessState.READY
                    val nextProof = sm["exitProofSpec"]?.toString().orEmpty().ifBlank { proofNeeded }.ifBlank { stTitle }
                    db.upsertProcess(db.getProcess(matched.id)!!.copy(state = nextState, exitProofSpec = nextProof.take(140), windowRule = TimeWindowRule.fromCode(sm["windowRule"]?.toString()), energyCost = ((sm["energyCost"] as? Number)?.toInt() ?: 2).coerceIn(1, 3), updatedMs = now))
                    addedCount++
                } else if (ProcessSchedulerEngine.canAddActiveProcess(db.listProcesses(false)).ok) {
                    upsertProcess(app, "", stTitle, "READY", matched?.id.orEmpty(), 0L, ((sm["energyCost"] as? Number)?.toInt() ?: 2).coerceIn(1, 3), sm["exitProofSpec"]?.toString().orEmpty(), now, sm["windowRule"]?.toString().orEmpty())
                    addedCount++
                }
            }
            if (addedCount == 0 && matched != null) {
                val nextState = if (proofNeeded.isNotBlank()) ProcessState.WAITING_RECEIPT else ProcessState.READY
                val nextProof = proofNeeded.ifBlank { nextAction }.ifBlank { matched.exitProofSpec }
                db.upsertProcess(db.getProcess(matched.id)!!.copy(state = nextState, exitProofSpec = nextProof.take(140), updatedMs = now))
            }
            refreshActiveBoard(app, now)
            val label = if (action.equals("apply_trimmed", true)) "瘦身版" else "全量"
            return mapOf("ok" to true, "message" to "已按$label 采纳回流并更新卷宗（落盘 ${addedCount.coerceAtLeast(1)} 项）")
        }
        refreshActiveBoard(app, now)
        return mapOf("ok" to true, "message" to "已仅存入卷宗与记忆库，未改动进程排程")
    }

    fun refreshActiveBoard(context: Context, nowMs: Long = TestClock.nowMs(context)): String {
        val app = context.applicationContext ?: context
        val db = CognitiveCoreDb.get(app)
        ensureSeededProcesses(app, nowMs)
        val activeProcs = db.listProcesses(false)
        val cases = activeProcs.map { p ->
            ActiveBoardCase(p.title, ((nowMs - p.updatedMs).coerceAtLeast(0L)) / 86_400_000.0, p.state == ProcessState.DONE, p.exitProofSpec.ifBlank { p.state.labelZh })
        }
        val facts = db.listActiveTemporalEdges(4).map { "${it.subject}${it.predicate}：${it.objectVal}" }
        val anchor = activeProcs.firstOrNull { it.state == ProcessState.RUNNING }?.let { "${it.title}：${it.exitProofSpec.ifBlank { "拿到 1 个外部回执" }}" }
            ?: cases.firstOrNull()?.let { "${it.title}：${it.nextAction}" }.orEmpty()
        val md = BioContractFormat.renderActiveBoard(
            anchor = anchor, blackboxFacts = facts, cases = cases,
            pendingReceipts = activeProcs.filter { it.state != ProcessState.DONE }.map { "${it.title} · ${it.state.labelZh}" },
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
        ensureSeededProcesses(app, now)
        val since24h = now - 86_400_000L
        val tombstones = db.listTombstones(40)
        val allScenes = db.listMemScenes(40)
        val livePinned = allScenes.count { it.pinned }
        val liveCold = allScenes.count { !it.pinned && it.availability < 0.18 }
        val liveHot = allScenes.size - liveCold
        val liveFadeStats = linkedMapOf<String, Any?>(
            "hotCount" to liveHot,
            "coldCount" to liveCold,
            "pinnedCount" to livePinned,
            "lastFadeMs" to lastFadeTickMs,
        )
        val scenes = allScenes.map {
            linkedMapOf("id" to it.id, "topic" to it.topic, "summary" to it.summary, "hitCount" to it.hitCount, "pinned" to it.pinned, "availability" to it.availability, "cold" to (!it.pinned && it.availability < 0.18))
        }
        val contradictions = db.listInvalidatedContradictions(10).map {
            linkedMapOf("subject" to it.subject, "predicate" to it.predicate, "oldVal" to it.objectVal, "invalidAt" to it.invalidAt)
        }
        val beliefs = db.listBeliefs(10).map { it.toMap() }
        val dmn = db.listRecentDmnThoughts(10).map { it.toMap() }
        val totalDmn = dmn.size
        val reclaimCount = dmn.count { it["decision"] == "SILENT_RECLAIM" }
        val activeProcs = db.listProcesses(includeClosed = false)
        val energyPlan = ProcessSchedulerEngine.scheduleWithinEnergyBudget(activeProcs, dailyBudget = 4, nowMs = now)
        val reconcilePlan = ProcessSchedulerEngine.evaluateReconcile(activeProcs, lastReconcileMs, now, driftLevel = 0)
        val traits = db.listThinkingTraits(tombstones).map { it.toMap() }

        val plugins = listOf(
            linkedMapOf("id" to "sensory_clock", "layer" to "L0", "name" to "30m 体感钟", "enabled" to isPluginEnabled(app, "sensory_clock", true), "count24h" to db.countRecentRecordsSince("sensory_slots", "slot_start_ms", since24h)),
            linkedMapOf("id" to "fademem", "layer" to "L1", "name" to "FadeMem 代谢", "enabled" to isPluginEnabled(app, "fademem", true), "count24h" to liveCold),
            linkedMapOf("id" to "bitemporal", "layer" to "L1", "name" to "双时态事实账本", "enabled" to isPluginEnabled(app, "bitemporal", true), "count24h" to db.countRecentRecordsSince("temporal_edges", "valid_at", since24h)),
            linkedMapOf("id" to "dmn_wander", "layer" to "L1", "name" to "DMN 后台游走", "enabled" to isPluginEnabled(app, "dmn_wander", true), "count24h" to db.countRecentRecordsSince("dmn_thoughts", "created_ms", since24h)),
            linkedMapOf("id" to "obsidian_saf", "layer" to "L2", "name" to "Obsidian 检索桥", "enabled" to isPluginEnabled(app, "obsidian_saf", true), "count24h" to ObsidianSafSyncService.indexCount(app)),
            linkedMapOf("id" to "gemini_ticket", "layer" to "L2", "name" to "Gemini 工单桥", "enabled" to isPluginEnabled(app, "gemini_ticket", true), "count24h" to activeProcs.count { it.state == ProcessState.BLOCKED_GEMINI }),
        )

        val pendingRet = NextPrefs.pendingGeminiReturnJson(app).takeIf { it.isNotBlank() }?.let {
            runCatching { AnchorJson.parse(it) as? Map<*, *> }.getOrNull()
        }
        val autoAudit = db.listRecentMemCells(12).filter { it.source == "auto_reconcile" }.map { it.content }
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val isWeekend = cal.get(Calendar.DAY_OF_WEEK) in setOf(Calendar.SATURDAY, Calendar.SUNDAY)
        val isOutdoor = NextPrefs.timeModality(app) == TimeModality.FRAGMENT
        val avg7d = computeAvgDailyDone7d(app, now)
        val tactical = ProcessSchedulerEngine.buildTacticalBriefing(
            nodes = activeProcs,
            dailyBudget = 4,
            nowMs = now,
            hourOfDay = hour,
            isWeekend = isWeekend,
            isOutdoorNow = isOutdoor,
            avgDailyDone7d = avg7d,
        )

        return linkedMapOf(
            "version" to "28.5.0-orchestrator",
            "tacticalBriefing" to tactical.toMap(),
            "pendingGeminiReturn" to pendingRet,
            "hasUndoReconcile" to lastAutoReconcileSnapshot.isNotEmpty(),
            "lastAutoReconcileSummary" to lastAutoReconcileSummary,
            "autoReconcileHistory" to autoAudit,
            "activeBoard" to ensureActiveBoardExists(app, now),
            "parkingLot" to BioContractStore.readParkingLot(app),
            "parkingOpen" to BioContractFormat.isUnboxWindowOpen(now),
            "limbicWords" to getCurrentLimbicWords().ifBlank { "平稳" },
            "reflectedSelf" to lastReflected.label,
            "tom" to db.getTomState().toMap(),
            "processes" to activeProcs.map { it.toMap() },
            "energyPlan" to linkedMapOf("budget" to energyPlan.dailyBudget, "used" to energyPlan.usedEnergy, "todayIds" to energyPlan.todayIds, "deferredIds" to energyPlan.deferredIds),
            "reconcile" to linkedMapOf("cooldownBlocked" to reconcilePlan.cooldownBlocked, "reason" to reconcilePlan.reason, "actions" to reconcilePlan.actions.map { mapOf("kind" to it.kind.name, "targetId" to it.targetId, "summary" to it.summary) }),
            "traits" to traits,
            "fadeStats" to liveFadeStats,
            "plugins" to plugins,
            "scenes" to scenes,
            "contradictions" to contradictions,
            "tombstones" to tombstones.map { linkedMapOf("id" to it.id, "pattern" to it.pattern, "reason" to it.reason) },
            "beliefs" to beliefs,
            "dmnThoughts" to dmn,
            "pendingDmn" to latestDmnOutreach?.toMap(),
            "silentReclaimRate" to if (totalDmn > 0) (reclaimCount * 100 / totalDmn) else 100,
            "candidateSkills" to BioContractStore.listCandidateSkills(app),
            "sqliteTableCount" to db.tableCount(),
        )
    }

    private fun buildRealUsageAndSensorySummary(app: Context, nowMs: Long): String {
        val db = CognitiveCoreDb.get(app)
        val slot = db.listRecentSensorySlots(1).firstOrNull()
        val usageText = runCatching {
            val sum = UsageStatsCollector.collectToday(app, nowMs)
            val top5 = sum.topApps.take(5).joinToString("、") { "${it.appLabel}${it.foregroundMin}m" }
            val parts = mutableListOf<String>()
            if (top5.isNotBlank()) parts.add("Top5:$top5")
            parts.add("学习${sum.studyMin}m/娱乐${sum.entertainmentMin}m/灰区${sum.rawGreyZoneMin}m")
            parts.joinToString("；")
        }.getOrDefault("")
        val extra = mutableListOf<String>()
        if (usageText.isNotBlank()) extra.add(usageText)
        if (nonWhitelistChurnWindow > 0) extra.add("近45m非白名单切屏${nonWhitelistChurnWindow}次")
        if (slot != null && slot.voidSilentMin >= 20) extra.add("离屏死寂${slot.voidSilentMin}m")
        return extra.joinToString(" | ")
    }
}
