package io.github.ccch1mneyyy.dsh_app.fish.anchor.data

import android.content.Context
import android.os.SystemClock
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorJson
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorLedger
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorRuntimeState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AnchorState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BlackboxRun
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BriefBuilder
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BriefTemplate
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ClipboardProtocol
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DailyUsageSnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DeptSupervisionState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.DiagnosticBlackbox
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FragmentItem
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FragmentPacker
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.LiveSignalsSnapshot
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.MaintenanceWindowPolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.NoncePoolState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PlanQueueState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PracticeState
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ProactivePopupDeck
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RandomPulsePolicy
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.UsageHistoryState
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.CopyOnWriteArraySet

object AnchorStore {
    private val lock = Any()
    private val listeners = CopyOnWriteArraySet<() -> Unit>()
    private val tzBeijing = TimeZone.getTimeZone("Asia/Shanghai")

    @Volatile private var initialized = false
    private lateinit var dir: File

    @Volatile private var cachedConfig = AnchorConfig()
    @Volatile private var cachedLedger = AnchorLedger()
    @Volatile private var cachedQueue = PlanQueueState()
    @Volatile private var cachedPractices = PracticeState()
    @Volatile private var cachedUsageHistory = UsageHistoryState()
    @Volatile private var cachedDepartments = DeptSupervisionState()
    @Volatile private var cachedFragments = emptyList<FragmentItem>()
    @Volatile private var cachedTemplates = BriefTemplate.DEFAULTS
    @Volatile private var cachedNonces = NoncePoolState()
    @Volatile private var cachedBlackbox = DiagnosticBlackbox()
    @Volatile private var extraCommand: String = ""
    @Volatile private var dbHelper: AnchorDbHelper? = null

    @Volatile var runtime: AnchorRuntimeState = AnchorRuntimeState()
        private set

    @Volatile var ownUiResumed: Boolean = false
    @Volatile var latestSignals: LiveSignalsSnapshot = LiveSignalsSnapshot()
    @Volatile var lastBlockedPackage: String = ""
    @Volatile var lastVoiceActivityElapsedMs: Long = 0L
    @Volatile var lastSilenceHeartbeatElapsedMs: Long = 0L
    @Volatile var lastGeminiForegroundWallMs: Long = 0L
    @Volatile var lastClipboardCheckWallMs: Long = 0L
    @Volatile var lastClipboardSignature: String = ""
    @Volatile var lastOwnWrittenClipboard: String = ""
    @Volatile var activeScalpelIndex: Int = 2
    @Volatile var activeCueFragIndex: Int = 0
    @Volatile var flipRollSeed: Int = 0
    @Volatile var lastUsageAuditDay: String = ""
    @Volatile var lastPracticePromptDay: String = ""
    @Volatile var lastDeptPromptDay: String = ""

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            val appCtx = context.applicationContext ?: context
            dir = File(appCtx.filesDir, "fish_anchor").apply { mkdirs() }
            cachedConfig = AnchorConfig.fromJson(readFile("config.json"))
            cachedLedger = AnchorLedger.fromJson(readFile("ledger.json"))
            cachedQueue = PlanQueueState.fromJson(readFile("queue.json"))
            cachedPractices = PracticeState.fromJson(readFile("practices.json"))
            cachedUsageHistory = UsageHistoryState.fromJson(readFile("usage_history.json"))
            cachedDepartments = DeptSupervisionState.fromJson(readFile("departments.json"))
            cachedFragments = FragmentItem.decodeList(readFile("fragments.json"))
            cachedTemplates = BriefTemplate.decodeList(readFile("templates.json"))
            cachedNonces = NoncePoolState.fromJson(readFile("nonces.json")).pruned(System.currentTimeMillis())
            cachedBlackbox = DiagnosticBlackbox.fromJson(readFile("blackbox.json"))
            extraCommand = readFile("extra_command.txt")
            runtime = restoreRuntimeLocked(cachedConfig)
            if (dbHelper == null) dbHelper = AnchorDbHelper(appCtx)
            initialized = true
        }
    }

    fun db(context: Context): AnchorDbHelper {
        init(context)
        return dbHelper ?: synchronized(lock) {
            dbHelper ?: AnchorDbHelper(context.applicationContext ?: context).also { dbHelper = it }
        }
    }

    private fun restoreRuntimeLocked(cfg: AnchorConfig): AnchorRuntimeState {
        val nowElapsed = SystemClock.elapsedRealtime()
        val raw = readFile("state_runtime.json")
        val base = if (raw.isBlank()) {
            AnchorRuntimeState()
        } else {
            val m = runCatching { AnchorJson.parse(raw) as? Map<*, *> }.getOrNull()
            if (m == null) {
                AnchorRuntimeState()
            } else {
                val stName = (m["state"] as? String).orEmpty()
                val st = AnchorState.entries.firstOrNull { it.name == stName } ?: AnchorState.IDLE_STANDBY
                val savedUptimeCheck = (m["savedElapsedMs"] as? Number)?.toLong() ?: 0L
                val rebooted = savedUptimeCheck > nowElapsed + 5_000L
                val remMs = ((m["remainingMs"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                val cooldownRemMs = ((m["cooldownRemainingMs"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                val focusRemMs = ((m["fallbackFocusRemainingMs"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                val retryRemMs = ((m["retrySilenceRemainingMs"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                val dwellElapsed = ((m["geminiDwellElapsedMs"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                val restoredState = if (rebooted && st == AnchorState.REWARD_PASS) AnchorState.IDLE_STANDBY else st
                val endsAt = if (remMs > 0L) nowElapsed + remMs else 0L
                val cooldownAt = if (cooldownRemMs > 0L) nowElapsed + cooldownRemMs else 0L
                val focusAt = if (focusRemMs > 0L) nowElapsed + focusRemMs else 0L
                val retryAt = if (retryRemMs > 0L) nowElapsed + retryRemMs else 0L
                val permitRemMs = ((m["permitRemainingMs"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                val permitPkg = if (!rebooted && permitRemMs > 0L) (m["activePermitPkg"] as? String).orEmpty() else ""
                val permitEndsAt = if (permitPkg.isNotBlank()) nowElapsed + permitRemMs else 0L
                val winStart = if (!rebooted && dwellElapsed > 0L) (nowElapsed - dwellElapsed).coerceAtLeast(1L) else 0L
                lastUsageAuditDay = (m["lastUsageAuditDay"] as? String).orEmpty()
                lastPracticePromptDay = (m["lastPracticePromptDay"] as? String).orEmpty()
                lastDeptPromptDay = (m["lastDeptPromptDay"] as? String).orEmpty()
                val nextHbRem = ((m["nextExamHeartbeatRemainingMs"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                val nextHbAt = if (!rebooted && nextHbRem > 0L) nowElapsed + nextHbRem else 0L
                val examAllowed = (m["examAllowedPkgs"] as? List<*>)
                    ?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                    ?: emptyList()
                val examCps = (m["examCheckpoints"] as? List<*>)
                    ?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                    ?: emptyList()
                val triggeredSlots = (m["triggeredAutopilotSlotIds"] as? List<*>)
                    ?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                    ?: emptyList()
                val wakeRemMs = ((m["wakeProofRepromptRemainingMs"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                val wakeAt = if (!rebooted && wakeRemMs > 0L) nowElapsed + wakeRemMs else 0L
                val wakeTitle = if (!rebooted) (m["pendingWakeProofTitle"] as? String).orEmpty() else ""
                AnchorRuntimeState(
                    state = restoredState,
                    stateEndsElapsedMs = endsAt,
                    geminiWindowStartedElapsedMs = winStart,
                    activeWindowCode = (m["activeWindowCode"] as? String).orEmpty(),
                    geminiCooldownUntilElapsedMs = cooldownAt,
                    consecutiveEmptyHanded = ((m["consecutiveEmptyHanded"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                    retrySilenceAtElapsedMs = retryAt,
                    lastTriggeredScheduleKey = (m["lastTriggeredScheduleKey"] as? String).orEmpty(),
                    fallbackSolvedCount = ((m["fallbackSolvedCount"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                    fallbackFocusEndsElapsedMs = focusAt,
                    activePermitPkg = permitPkg,
                    activePermitEndsElapsedMs = permitEndsAt,
                    permitsUsedDay = (m["permitsUsedDay"] as? String).orEmpty(),
                    permitsUsedToday = ((m["permitsUsedToday"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                    lastReason = (m["lastReason"] as? String).orEmpty().ifBlank { "restored" },
                    examTitle = (m["examTitle"] as? String).orEmpty(),
                    examAllowedPkgs = examAllowed,
                    examCheckpoints = examCps,
                    nextExamHeartbeatElapsedMs = nextHbAt,
                    consecutiveModalSkips = ((m["consecutiveModalSkips"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                    pendingModalJson = (m["pendingModalJson"] as? String).orEmpty(),
                    autopilotDayKey = (m["autopilotDayKey"] as? String).orEmpty(),
                    triggeredAutopilotSlotIds = triggeredSlots,
                    missedSlotsToday = ((m["missedSlotsToday"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                    pendingWakeProofTitle = wakeTitle,
                    wakeProofAttempts = if (wakeTitle.isNotBlank()) ((m["wakeProofAttempts"] as? Number)?.toInt() ?: 0).coerceAtLeast(0) else 0,
                    wakeProofRepromptElapsedMs = wakeAt,
                )
            }
        }
        val nextPulse = if (cfg.randomSilenceEnabled) {
            RandomPulsePolicy.computeNextPulseElapsedMs(nowElapsed, cfg)
        } else 0L
        val nextProactive = if (cfg.proactivePopupEnabled) {
            ProactivePopupDeck.computeNextProactivePopupElapsedMs(nowElapsed, cfg)
        } else 0L
        return base.copy(nextRandomPulseElapsedMs = nextPulse, nextProactivePopupElapsedMs = nextProactive)
    }

    fun persistRuntimeNow(context: Context) {
        init(context)
        val nowElapsed = SystemClock.elapsedRealtime()
        synchronized(lock) {
            val rt = runtime
            val dwellMs = if (rt.geminiWindowStartedElapsedMs > 0L) (nowElapsed - rt.geminiWindowStartedElapsedMs).coerceAtLeast(0L) else 0L
            val map = linkedMapOf(
                "state" to rt.state.name,
                "savedElapsedMs" to nowElapsed,
                "remainingMs" to (rt.stateEndsElapsedMs - nowElapsed).coerceAtLeast(0L),
                "geminiDwellElapsedMs" to dwellMs,
                "activeWindowCode" to rt.activeWindowCode,
                "cooldownRemainingMs" to (rt.geminiCooldownUntilElapsedMs - nowElapsed).coerceAtLeast(0L),
                "consecutiveEmptyHanded" to rt.consecutiveEmptyHanded,
                "retrySilenceRemainingMs" to (rt.retrySilenceAtElapsedMs - nowElapsed).coerceAtLeast(0L),
                "lastTriggeredScheduleKey" to rt.lastTriggeredScheduleKey,
                "fallbackSolvedCount" to rt.fallbackSolvedCount,
                "fallbackFocusRemainingMs" to (rt.fallbackFocusEndsElapsedMs - nowElapsed).coerceAtLeast(0L),
                "activePermitPkg" to rt.activePermitPkg,
                "permitRemainingMs" to (rt.activePermitEndsElapsedMs - nowElapsed).coerceAtLeast(0L),
                "permitsUsedDay" to rt.permitsUsedDay,
                "permitsUsedToday" to rt.permitsUsedToday,
                "lastUsageAuditDay" to lastUsageAuditDay,
                "lastPracticePromptDay" to lastPracticePromptDay,
                "lastDeptPromptDay" to lastDeptPromptDay,
                "lastReason" to rt.lastReason,
                "examTitle" to rt.examTitle,
                "examAllowedPkgs" to rt.examAllowedPkgs,
                "examCheckpoints" to rt.examCheckpoints,
                "nextExamHeartbeatRemainingMs" to (rt.nextExamHeartbeatElapsedMs - nowElapsed).coerceAtLeast(0L),
                "consecutiveModalSkips" to rt.consecutiveModalSkips,
                "pendingModalJson" to rt.pendingModalJson,
                "autopilotDayKey" to rt.autopilotDayKey,
                "triggeredAutopilotSlotIds" to rt.triggeredAutopilotSlotIds,
                "missedSlotsToday" to rt.missedSlotsToday,
                "pendingWakeProofTitle" to rt.pendingWakeProofTitle,
                "wakeProofAttempts" to rt.wakeProofAttempts,
                "wakeProofRepromptRemainingMs" to (rt.wakeProofRepromptElapsedMs - nowElapsed).coerceAtLeast(0L),
            )
            writeFile("state_runtime.json", AnchorJson.encode(map))
        }
    }

    fun updateRuntime(context: Context, persist: Boolean = true, transform: (AnchorRuntimeState) -> AnchorRuntimeState): AnchorRuntimeState {
        init(context)
        val next = synchronized(lock) {
            val updated = transform(runtime)
            runtime = updated
            updated
        }
        if (persist) persistRuntimeNow(context)
        notifyChanged()
        return next
    }

    fun addListener(l: () -> Unit) { listeners.add(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }
    fun notifyChanged() { for (l in listeners) runCatching { l() } }

    fun config(context: Context): AnchorConfig {
        init(context)
        return cachedConfig
    }

    /**
     * Enforces maintenance window protection on locked fields outside 22:00–22:30 once sealed.
     */
    fun updateConfig(context: Context, transform: (AnchorConfig) -> AnchorConfig): Pair<AnchorConfig, Boolean> {
        init(context)
        val minOfDay = minuteOfDay()
        val result: Pair<AnchorConfig, Boolean>
        synchronized(lock) {
            val proposed = transform(cachedConfig).normalized()
            val (enforced, blocked) = MaintenanceWindowPolicy.enforceProtectedUpdate(cachedConfig, proposed, minOfDay)
            cachedConfig = enforced
            writeFile("config.json", enforced.toJson())
            if (enforced.randomSilenceEnabled && runtime.nextRandomPulseElapsedMs <= 0L) {
                runtime = runtime.copy(
                    nextRandomPulseElapsedMs = RandomPulsePolicy.computeNextPulseElapsedMs(SystemClock.elapsedRealtime(), enforced),
                )
            } else if (!enforced.randomSilenceEnabled) {
                runtime = runtime.copy(nextRandomPulseElapsedMs = 0L)
            }
            if (enforced.proactivePopupEnabled && runtime.nextProactivePopupElapsedMs <= 0L) {
                runtime = runtime.copy(
                    nextProactivePopupElapsedMs = ProactivePopupDeck.computeNextProactivePopupElapsedMs(SystemClock.elapsedRealtime(), enforced),
                )
            } else if (!enforced.proactivePopupEnabled) {
                runtime = runtime.copy(nextProactivePopupElapsedMs = 0L)
            }
            result = enforced to blocked
        }
        notifyChanged()
        return result
    }

    fun queue(context: Context): PlanQueueState {
        init(context)
        return cachedQueue
    }

    fun updateQueue(context: Context, transform: (PlanQueueState) -> PlanQueueState): PlanQueueState {
        init(context)
        val next = synchronized(lock) {
            val updated = transform(cachedQueue)
            cachedQueue = updated
            writeFile("queue.json", updated.toJson())
            updated
        }
        notifyChanged()
        return next
    }

    fun practices(context: Context): PracticeState {
        init(context)
        return cachedPractices
    }

    fun updatePractices(context: Context, transform: (PracticeState) -> PracticeState): PracticeState {
        init(context)
        val next = synchronized(lock) {
            val updated = transform(cachedPractices)
            cachedPractices = updated
            writeFile("practices.json", updated.toJson())
            updated
        }
        notifyChanged()
        return next
    }

    fun usageHistory(context: Context): UsageHistoryState {
        init(context)
        return cachedUsageHistory
    }

    fun updateUsageHistory(context: Context, transform: (UsageHistoryState) -> UsageHistoryState): UsageHistoryState {
        init(context)
        val next = synchronized(lock) {
            val updated = transform(cachedUsageHistory)
            cachedUsageHistory = updated
            writeFile("usage_history.json", updated.toJson())
            updated
        }
        notifyChanged()
        return next
    }

    fun departments(context: Context): DeptSupervisionState {
        init(context)
        return cachedDepartments
    }

    fun updateDepartments(context: Context, transform: (DeptSupervisionState) -> DeptSupervisionState): DeptSupervisionState {
        init(context)
        val next = synchronized(lock) {
            val updated = transform(cachedDepartments)
            cachedDepartments = updated
            writeFile("departments.json", updated.toJson())
            updated
        }
        notifyChanged()
        return next
    }

    fun ledger(context: Context): AnchorLedger {
        init(context)
        return cachedLedger
    }

    fun updateLedger(context: Context, persist: Boolean = true, transform: (AnchorLedger) -> AnchorLedger): AnchorLedger {
        init(context)
        val next = synchronized(lock) {
            val updated = transform(cachedLedger)
            cachedLedger = updated
            if (persist) writeFile("ledger.json", updated.toJson())
            updated
        }
        notifyChanged()
        return next
    }

    fun persistLedgerNow(context: Context) {
        init(context)
        synchronized(lock) { writeFile("ledger.json", cachedLedger.toJson()) }
    }

    fun fragments(context: Context): List<FragmentItem> {
        init(context)
        return cachedFragments
    }

    fun openFragmentsSorted(context: Context): List<FragmentItem> =
        fragments(context)
            .filter { it.status == FragmentItem.STATUS_OPEN }
            .sortedWith(compareByDescending<FragmentItem> { it.pinned }.thenByDescending { it.createdAt })

    fun addFragments(context: Context, rawText: String, source: String = "manual", pinFirst: Boolean = false): Int {
        init(context)
        val now = System.currentTimeMillis()
        val parsed = FragmentPacker.splitMessyInput(rawText, source, now)
        if (parsed.isEmpty()) return 0
        var added = 0
        synchronized(lock) {
            val existingKeys = cachedFragments
                .filter { it.status == FragmentItem.STATUS_OPEN }
                .map { FragmentPacker.dedupKey(FragmentPacker.normalizeLine(it.text)) }
                .toHashSet()
            val toAdd = ArrayList<FragmentItem>()
            for ((idx, item) in parsed.withIndex()) {
                val k = FragmentPacker.dedupKey(item.text)
                if (k.isNotEmpty() && existingKeys.add(k)) {
                    toAdd.add(if (pinFirst && idx == 0) item.copy(pinned = true) else item)
                }
            }
            if (toAdd.isNotEmpty()) {
                cachedFragments = (toAdd + cachedFragments).take(500)
                writeFile("fragments.json", FragmentItem.encodeList(cachedFragments))
                added = toAdd.size
            }
        }
        if (added > 0) notifyChanged()
        return added
    }

    fun togglePin(context: Context, id: String) {
        init(context)
        synchronized(lock) {
            cachedFragments = cachedFragments.map { if (it.id == id) it.copy(pinned = !it.pinned) else it }
            writeFile("fragments.json", FragmentItem.encodeList(cachedFragments))
        }
        notifyChanged()
    }

    fun markFragmentDone(context: Context, id: String, done: Boolean = true) {
        init(context)
        synchronized(lock) {
            cachedFragments = cachedFragments.map {
                if (it.id == id) it.copy(status = if (done) FragmentItem.STATUS_DONE else FragmentItem.STATUS_OPEN) else it
            }
            writeFile("fragments.json", FragmentItem.encodeList(cachedFragments))
        }
        notifyChanged()
    }

    fun deleteFragment(context: Context, id: String) {
        init(context)
        synchronized(lock) {
            cachedFragments = cachedFragments.filterNot { it.id == id }
            writeFile("fragments.json", FragmentItem.encodeList(cachedFragments))
        }
        notifyChanged()
    }

    fun templates(context: Context): List<BriefTemplate> {
        init(context)
        return cachedTemplates
    }

    fun activeTemplate(context: Context): BriefTemplate {
        val cfg = config(context)
        val list = templates(context)
        return list.firstOrNull { it.id == cfg.activeTemplateId } ?: list.first()
    }

    fun extraCommand(context: Context): String {
        init(context)
        return extraCommand
    }

    fun nonces(context: Context): NoncePoolState {
        init(context)
        return cachedNonces
    }

    fun issueOrReuseNonceForWindow(context: Context, nowWall: Long = System.currentTimeMillis()): String {
        init(context)
        val boundCode = runtime.activeWindowCode.trim().uppercase()
        val code: String
        synchronized(lock) {
            if (boundCode.length == 4 && boundCode !in cachedNonces.consumed) {
                val ensured = cachedNonces.ensureSpecificCode(boundCode, nowWall)
                cachedNonces = ensured
                writeFile("nonces.json", ensured.toJson())
                code = boundCode
            } else {
                val (nextPool, issued) = cachedNonces.issueOrReuse(nowWall)
                cachedNonces = nextPool
                writeFile("nonces.json", nextPool.toJson())
                code = issued
            }
        }
        notifyChanged()
        return code
    }

    fun updateNonces(context: Context, pool: NoncePoolState) {
        init(context)
        synchronized(lock) {
            cachedNonces = pool
            writeFile("nonces.json", pool.toJson())
        }
        notifyChanged()
    }

    fun buildPlanBrief(context: Context, nowWall: Long = System.currentTimeMillis()): String {
        init(context)
        val day = todayKey(nowWall)
        return ClipboardProtocol.buildPlanBrief(
            nowWall = nowWall,
            day = day,
            ledger = ledger(context),
            planQueue = queue(context),
            openFragments = openFragmentsSorted(context),
            focusTracks = practices(context).visibleFocusTracks(day),
            usageSummary = usageHistory(context).toBriefSummary(day),
        )
    }

    fun buildVerifyBrief(context: Context, nowWall: Long = System.currentTimeMillis()): Pair<String, String> {
        init(context)
        val code = issueOrReuseNonceForWindow(context, nowWall)
        val day = todayKey(nowWall)
        val brief = ClipboardProtocol.buildVerifyBrief(
            nonce = code,
            nowWall = nowWall,
            day = day,
            ledger = ledger(context),
            planQueue = queue(context),
            openFragments = openFragmentsSorted(context),
            usageSummary = usageHistory(context).toBriefSummary(day),
        )
        return code to brief
    }

    fun buildLiveCommandBrief(context: Context): String {
        val cfg = config(context)
        val tmpl = activeTemplate(context)
        val packed = FragmentPacker.pack(openFragmentsSorted(context), maxChars = 1200, maxCount = 6)
        return BriefBuilder.buildLiveCommand(
            template = tmpl,
            packed = packed,
            extraCommand = extraCommand(context),
            checkMode = cfg.liveCheckMode,
        )
    }

    fun blackbox(context: Context): DiagnosticBlackbox {
        init(context)
        return cachedBlackbox
    }

    fun recordBlackboxRun(context: Context, run: BlackboxRun) {
        init(context)
        synchronized(lock) {
            cachedBlackbox = cachedBlackbox.record(run)
            writeFile("blackbox.json", cachedBlackbox.toJson())
        }
        notifyChanged()
    }

    fun shouldAutoCheckClipboardOnReturn(nowWall: Long = System.currentTimeMillis()): Boolean {
        val recentGemini = lastGeminiForegroundWallMs > 0L && (nowWall - lastGeminiForegroundWallMs) <= 5 * 60_000L
        val debounceOk = (nowWall - lastClipboardCheckWallMs) >= 1_200L
        val st = runtime.state
        val relevantState = st == AnchorState.GEMINI_PLAN_PASS ||
            st == AnchorState.GEMINI_VERIFY_PASS ||
            st == AnchorState.IDLE_STANDBY ||
            st == AnchorState.FOCUS_BLOCK
        return recentGemini && debounceOk && relevantState
    }

    fun todayKey(nowWall: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tzBeijing }.format(Date(nowWall))

    fun minuteOfDay(nowWall: Long = System.currentTimeMillis()): Int {
        val cal = Calendar.getInstance(tzBeijing)
        cal.timeInMillis = nowWall
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    private fun readFile(name: String): String = runCatching {
        val f = File(dir, name)
        if (f.isFile) f.readText(Charsets.UTF_8) else ""
    }.getOrDefault("")

    private fun writeFile(name: String, content: String) {
        runCatching {
            val target = File(dir, name)
            val tmp = File(dir, "$name.tmp")
            tmp.writeText(content, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.writeText(content, Charsets.UTF_8)
            }
        }
    }
}
