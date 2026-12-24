package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * External versioned runtime hot policy (`filesDir/config/runtime_policy.json`).
 * v27.1: replaces legacy AgentR fragment poller with Agent2API reverse proxy + heterogeneous backup + Obsidian SAF.
 */
enum class DayModeOverride(val code: String, val label: String) {
    AUTO_CALENDAR("auto_calendar", "按日历自动"),
    FORCE_WORKDAY("force_workday", "强制工作日"),
    FORCE_WEEKEND("force_weekend", "强制周末"),
    ;

    companion object {
        fun fromCode(raw: String?): DayModeOverride =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: AUTO_CALENDAR
    }
}

data class BusyWindow(
    val startMin: Int, val endMin: Int, val label: String = "专注忙时",
) {
    fun contains(minuteOfDay: Int): Boolean =
        if (startMin <= endMin) minuteOfDay in startMin until endMin
        else minuteOfDay >= startMin || minuteOfDay < endMin

    fun toMap(): Map<String, Any?> = mapOf("startMin" to startMin, "endMin" to endMin, "label" to label)

    companion object {
        fun fromMap(m: Map<*, *>): BusyWindow? {
            val s = (m["startMin"] as? Number)?.toInt() ?: return null
            val e = (m["endMin"] as? Number)?.toInt() ?: return null
            return BusyWindow(s.coerceIn(0, 1439), e.coerceIn(0, 1440), (m["label"] as? String).orEmpty().ifBlank { "专注忙时" })
        }
    }
}

data class DayModeTruthConfig(
    val mode: DayModeOverride = DayModeOverride.AUTO_CALENDAR, val overrideUntilMs: Long = 0L,
    val weekendIsoDays: List<Int> = listOf(6, 7),
    val busyWindows: List<BusyWindow> = listOf(
        BusyWindow(8 * 60 + 30, 12 * 60, "上午学习段"),
        BusyWindow(14 * 60, 18 * 60 + 30, "下午学习段"),
        BusyWindow(20 * 60, 22 * 60, "晚间学习段"),
    ),
    val curfewExemptNightIsoDays: List<Int> = listOf(5, 6),
    val windDownStartMin: Int = 22 * 60 + 30, val hardCurfewStartMin: Int = 23 * 60 + 30, val wakeEndMin: Int = 6 * 60 + 30,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "mode" to mode.code, "overrideUntilMs" to overrideUntilMs, "weekendIsoDays" to weekendIsoDays,
        "busyWindows" to busyWindows.map { it.toMap() },
        "curfewExemptNightIsoDays" to curfewExemptNightIsoDays, "windDownStartMin" to windDownStartMin,
        "hardCurfewStartMin" to hardCurfewStartMin, "wakeEndMin" to wakeEndMin,
    )

    companion object {
        fun fromMap(m: Map<*, *>?): DayModeTruthConfig {
            if (m == null) return DayModeTruthConfig()
            val wk = (m["weekendIsoDays"] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }?.filter { it in 1..7 }
                ?.distinct().orEmpty().ifEmpty { listOf(6, 7) }
            val ex = (m["curfewExemptNightIsoDays"] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }?.filter { it in 1..7 }
                ?.distinct().orEmpty().ifEmpty { listOf(5, 6) }
            val bw = (m["busyWindows"] as? List<*>)?.mapNotNull { (it as? Map<*, *>)?.let(BusyWindow::fromMap) }
                .orEmpty().ifEmpty { DayModeTruthConfig().busyWindows }
            return DayModeTruthConfig(
                mode = DayModeOverride.fromCode(m["mode"] as? String),
                overrideUntilMs = (m["overrideUntilMs"] as? Number)?.toLong() ?: 0L,
                weekendIsoDays = wk, busyWindows = bw, curfewExemptNightIsoDays = ex,
                windDownStartMin = ((m["windDownStartMin"] as? Number)?.toInt() ?: (22 * 60 + 30)).coerceIn(18 * 60, 23 * 60 + 50),
                hardCurfewStartMin = ((m["hardCurfewStartMin"] as? Number)?.toInt() ?: (23 * 60 + 30)).coerceIn(20 * 60, 23 * 60 + 59),
                wakeEndMin = ((m["wakeEndMin"] as? Number)?.toInt() ?: (6 * 60 + 30)).coerceIn(4 * 60, 10 * 60),
            )
        }
    }
}

data class ThreeTierGuardConfig(
    val bufferSinglePassMin: Int = 5, val bufferDailyMaxPasses: Int = 1, val bufferSameAppCooldownMin: Int = 15,
    val bufferDailyCapMin: Int = 180, val workdayEntDailyHardCapMin: Int = 180, val weekendEntDailyHardCapMin: Int = 240,
    val highDopamineDailyCapMin: Int = 90, val rolling10mEntHopCapSec: Int = 90, val forceRefreezeOnCap: Boolean = true,
) {
    fun normalized(): ThreeTierGuardConfig = copy(
        bufferSinglePassMin = bufferSinglePassMin.coerceIn(2, 15),
        bufferDailyMaxPasses = bufferDailyMaxPasses.coerceIn(1, 12),
        bufferSameAppCooldownMin = bufferSameAppCooldownMin.coerceIn(5, 60),
        bufferDailyCapMin = bufferDailyCapMin.coerceIn(15, 240),
        workdayEntDailyHardCapMin = workdayEntDailyHardCapMin.coerceIn(30, 240),
        weekendEntDailyHardCapMin = weekendEntDailyHardCapMin.coerceIn(30, 300),
        highDopamineDailyCapMin = highDopamineDailyCapMin.coerceIn(15, 180),
        rolling10mEntHopCapSec = rolling10mEntHopCapSec.coerceIn(30, 300),
    )

    fun toMap(): Map<String, Any?> = mapOf(
        "bufferSinglePassMin" to bufferSinglePassMin, "bufferDailyMaxPasses" to bufferDailyMaxPasses,
        "bufferSameAppCooldownMin" to bufferSameAppCooldownMin, "bufferDailyCapMin" to bufferDailyCapMin,
        "workdayEntDailyHardCapMin" to workdayEntDailyHardCapMin, "weekendEntDailyHardCapMin" to weekendEntDailyHardCapMin,
        "highDopamineDailyCapMin" to highDopamineDailyCapMin, "rolling10mEntHopCapSec" to rolling10mEntHopCapSec,
        "forceRefreezeOnCap" to forceRefreezeOnCap,
    )

    companion object {
        fun fromMap(m: Map<*, *>?): ThreeTierGuardConfig {
            if (m == null) return ThreeTierGuardConfig()
            return ThreeTierGuardConfig(
                bufferSinglePassMin = (m["bufferSinglePassMin"] as? Number)?.toInt() ?: 5,
                bufferDailyMaxPasses = (m["bufferDailyMaxPasses"] as? Number)?.toInt() ?: 1,
                bufferSameAppCooldownMin = (m["bufferSameAppCooldownMin"] as? Number)?.toInt() ?: 15,
                bufferDailyCapMin = (m["bufferDailyCapMin"] as? Number)?.toInt() ?: 180,
                workdayEntDailyHardCapMin = (m["workdayEntDailyHardCapMin"] as? Number)?.toInt() ?: 180,
                weekendEntDailyHardCapMin = (m["weekendEntDailyHardCapMin"] as? Number)?.toInt() ?: 240,
                highDopamineDailyCapMin = (m["highDopamineDailyCapMin"] as? Number)?.toInt() ?: 90,
                rolling10mEntHopCapSec = (m["rolling10mEntHopCapSec"] as? Number)?.toInt() ?: 90,
                forceRefreezeOnCap = (m["forceRefreezeOnCap"] as? Boolean) ?: true,
            ).normalized()
        }
    }
}

data class RewardRedemptionConfig(
    val busyCostMultiplier: Double = 1.5, val busySinglePassMaxMin: Int = 15, val busyGlobalCooldownMin: Int = 15,
    val idleCostMultiplier: Double = 1.0, val idleSinglePassMaxMin: Int = 35, val weekendSinglePassMaxMin: Int = 45,
    val idleGlobalCooldownMin: Int = 10, val antiStackingEnabled: Boolean = true, val daytimeIdleAutoRelaxEnabled: Boolean = true,
) {
    fun normalized(): RewardRedemptionConfig = copy(
        busyCostMultiplier = busyCostMultiplier.coerceIn(1.0, 4.0),
        busySinglePassMaxMin = busySinglePassMaxMin.coerceIn(5, 25),
        busyGlobalCooldownMin = busyGlobalCooldownMin.coerceIn(5, 60),
        idleCostMultiplier = idleCostMultiplier.coerceIn(0.5, 2.0),
        idleSinglePassMaxMin = idleSinglePassMaxMin.coerceIn(5, 45),
        weekendSinglePassMaxMin = weekendSinglePassMaxMin.coerceIn(5, 60),
        idleGlobalCooldownMin = idleGlobalCooldownMin.coerceIn(3, 45),
    )

    fun toMap(): Map<String, Any?> = mapOf(
        "busyCostMultiplier" to busyCostMultiplier, "busySinglePassMaxMin" to busySinglePassMaxMin,
        "busyGlobalCooldownMin" to busyGlobalCooldownMin, "idleCostMultiplier" to idleCostMultiplier,
        "idleSinglePassMaxMin" to idleSinglePassMaxMin, "weekendSinglePassMaxMin" to weekendSinglePassMaxMin,
        "idleGlobalCooldownMin" to idleGlobalCooldownMin, "antiStackingEnabled" to antiStackingEnabled,
        "daytimeIdleAutoRelaxEnabled" to daytimeIdleAutoRelaxEnabled,
    )

    companion object {
        fun fromMap(m: Map<*, *>?): RewardRedemptionConfig {
            if (m == null) return RewardRedemptionConfig()
            return RewardRedemptionConfig(
                busyCostMultiplier = (m["busyCostMultiplier"] as? Number)?.toDouble() ?: 1.5,
                busySinglePassMaxMin = (m["busySinglePassMaxMin"] as? Number)?.toInt() ?: 15,
                busyGlobalCooldownMin = (m["busyGlobalCooldownMin"] as? Number)?.toInt() ?: 15,
                idleCostMultiplier = (m["idleCostMultiplier"] as? Number)?.toDouble() ?: 1.0,
                idleSinglePassMaxMin = (m["idleSinglePassMaxMin"] as? Number)?.toInt() ?: 35,
                weekendSinglePassMaxMin = (m["weekendSinglePassMaxMin"] as? Number)?.toInt() ?: 45,
                idleGlobalCooldownMin = (m["idleGlobalCooldownMin"] as? Number)?.toInt() ?: 10,
                antiStackingEnabled = (m["antiStackingEnabled"] as? Boolean) ?: true,
                daytimeIdleAutoRelaxEnabled = (m["daytimeIdleAutoRelaxEnabled"] as? Boolean) ?: true,
            ).normalized()
        }
    }
}

data class Agent2ApiConfig(
    val baseUrl: String = "",
    val modelsChain: List<String> = listOf("glm-5.4", "glm-5.3", "glm-5.2"),
    val activeModel: String = "glm-5.4", val system2Model: String = "glm-5.3",
    val docModel: String = "glm-5.4",
    val screenpipeBaseUrl: String = "", val connectTimeoutSec: Int = 6, val readTimeoutSec: Int = 25,
    val pcHubBaseUrl: String = "", val pcVaultBriefEnabled: Boolean = false, val pcSyncEnabled: Boolean = false,
    val deepTutorUrl: String = "",
) {
    fun normalized(): Agent2ApiConfig {
        val deadSet = setOf("glm-5.3-flash", "hy4flash-free", "gemini-3-flash", "gemini-2.5-pro")
        val cleanChain = modelsChain.map { it.trim().lowercase() }
            .filter { it.isNotEmpty() && it !in deadSet }.distinct().take(8)
        val rawActive = activeModel.trim().lowercase().let { if (it in deadSet || it.isBlank()) "glm-5.4" else it }
        val safeModel = rawActive.ifBlank { cleanChain.firstOrNull() ?: "glm-5.4" }
        val finalChain = (if (cleanChain.isEmpty()) listOf("glm-5.4", "glm-5.3", "glm-5.2") else cleanChain).distinct()
        val safeSys2 = system2Model.trim().lowercase().let { if (it in deadSet || it.isBlank()) "glm-5.3" else it }
        val safeDoc = docModel.trim().lowercase().let { if (it in deadSet || it.isBlank()) safeModel else it }
        return copy(
            baseUrl = baseUrl.trim().trimEnd('/'),
            modelsChain = finalChain, activeModel = safeModel,
            system2Model = safeSys2,
            docModel = safeDoc,
            screenpipeBaseUrl = screenpipeBaseUrl.trim().trimEnd('/'),
            connectTimeoutSec = connectTimeoutSec.coerceIn(4, 12),
            readTimeoutSec = readTimeoutSec.coerceIn(20, 45),
            pcHubBaseUrl = pcHubBaseUrl.trim().trimEnd('/'),
            deepTutorUrl = deepTutorUrl.trim(),
        )
    }

    fun toMap(): Map<String, Any?> = linkedMapOf(
        "baseUrl" to baseUrl, "modelsChain" to modelsChain, "activeModel" to activeModel,
        "system2Model" to system2Model, "docModel" to docModel, "screenpipeBaseUrl" to screenpipeBaseUrl,
        "connectTimeoutSec" to connectTimeoutSec, "readTimeoutSec" to readTimeoutSec, "pcHubBaseUrl" to pcHubBaseUrl,
        "pcVaultBriefEnabled" to pcVaultBriefEnabled, "pcSyncEnabled" to pcSyncEnabled, "deepTutorUrl" to deepTutorUrl,
    )

    companion object {
        fun fromMap(m: Map<*, *>?): Agent2ApiConfig {
            if (m == null) return Agent2ApiConfig()
            val chain = (m["modelsChain"] as? List<*>)
                ?.mapNotNull { it?.toString()?.trim()?.lowercase()?.takeIf { s -> s.isNotEmpty() } }
                .orEmpty()
            val active = (m["activeModel"] as? String).orEmpty().trim().lowercase().ifBlank { "glm-5.4" }
            return Agent2ApiConfig(
                baseUrl = (m["baseUrl"] as? String).orEmpty(),
                modelsChain = chain.ifEmpty { Agent2ApiConfig().modelsChain },
                activeModel = active,
                system2Model = (m["system2Model"] as? String).orEmpty().trim().lowercase().ifBlank { "glm-5.3" },
                docModel = (m["docModel"] as? String).orEmpty().trim().lowercase().ifBlank { active },
                screenpipeBaseUrl = (m["screenpipeBaseUrl"] as? String).orEmpty(),
                connectTimeoutSec = (m["connectTimeoutSec"] as? Number)?.toInt() ?: 6,
                readTimeoutSec = (m["readTimeoutSec"] as? Number)?.toInt() ?: 25,
                pcHubBaseUrl = (m["pcHubBaseUrl"] as? String).orEmpty(),
                pcVaultBriefEnabled = (m["pcVaultBriefEnabled"] as? Boolean) ?: false,
                pcSyncEnabled = (m["pcSyncEnabled"] as? Boolean) ?: false,
                deepTutorUrl = (m["deepTutorUrl"] as? String).orEmpty(),
            ).normalized()
        }
    }
}

data class BackupApiConfig(
    val enabled: Boolean = false,
    val baseUrl: String = "https://api.deepseek.com/v1",
    val model: String = "deepseek-chat",
) {
    fun normalized(): BackupApiConfig = copy(
        baseUrl = baseUrl.trim().trimEnd('/').ifBlank { "https://api.deepseek.com/v1" },
        model = model.trim().ifBlank { "deepseek-chat" },
    )

    fun toMap(): Map<String, Any?> = linkedMapOf(
        "enabled" to enabled, "baseUrl" to baseUrl, "model" to model,
    )

    companion object {
        fun fromMap(m: Map<*, *>?): BackupApiConfig {
            if (m == null) return BackupApiConfig()
            return BackupApiConfig(
                enabled = (m["enabled"] as? Boolean) ?: false,
                baseUrl = (m["baseUrl"] as? String).orEmpty(),
                model = (m["model"] as? String).orEmpty(),
            ).normalized()
        }
    }
}

data class ObsidianSyncConfig(
    val enabled: Boolean = true, val inboxFolder: String = "Yumao_Inbox", val autoWriteOnPass: Boolean = true,
) {
    fun normalized(): ObsidianSyncConfig = copy(
        inboxFolder = inboxFolder.trim().trim('/').ifBlank { "Yumao_Inbox" },
    )

    fun toMap(): Map<String, Any?> = linkedMapOf(
        "enabled" to enabled, "inboxFolder" to inboxFolder, "autoWriteOnPass" to autoWriteOnPass,
    )

    companion object {
        fun fromMap(m: Map<*, *>?): ObsidianSyncConfig {
            if (m == null) return ObsidianSyncConfig()
            return ObsidianSyncConfig(
                enabled = (m["enabled"] as? Boolean) ?: true,
                inboxFolder = (m["inboxFolder"] as? String).orEmpty(),
                autoWriteOnPass = (m["autoWriteOnPass"] as? Boolean) ?: true,
            ).normalized()
        }
    }
}

data class RuntimePolicyConfig(
    val version: Int = 1, val updatedAtMs: Long = 0L, val updatedBy: String = "default", val changeReason: String = "初始出厂默认策略",
    val dayModeTruth: DayModeTruthConfig = DayModeTruthConfig(), val threeTier: ThreeTierGuardConfig = ThreeTierGuardConfig(),
    val redemption: RewardRedemptionConfig = RewardRedemptionConfig(), val defaultBlockMin: Int = 15, val lateLaunchGraceMin: Int = 5,
    val choreSlotMinute: Int = 17 * 60 + 30, val morningCheckMinute: Int = 8 * 60 + 30, val middayCheckMinute: Int = 13 * 60 + 30,
    val eveningCheckMinute: Int = 21 * 60 + 30, val autoTuneEnabled: Boolean = true, val gmailForwardingEnabled: Boolean = false,
    val agent2Api: Agent2ApiConfig = Agent2ApiConfig(), val backupApi: BackupApiConfig = BackupApiConfig(),
    val obsidianSync: ObsidianSyncConfig = ObsidianSyncConfig(), val liveDropThresholdSec: Int = 15, val hybridResearchMin: Int = 6,
    val homeWifiSsid: String = "", val nightCurfewEnabled: Boolean = true, val diaryCheckinMinute: Int = 22 * 60,
    val dailyPlanMinute: Int = 9 * 60, val greyRenewCostPts: Int = 5, val greyRenewMin: Int = 5, val bossStrictMode: Boolean = true,
    val allDayStudyLiveEnforce: Boolean = false, val defaultStrictClassify: Boolean = true, val grayscaleDetoxEnabled: Boolean = false,
    val offscreenBrickEnabled: Boolean = true, val brickScreenOnThresholdMin: Int = 45, val brickDurationMin: Int = 12,
    val daytimeRandomQuietEnabled: Boolean = true, val dailyTargetSlots: Int = 6, val breathingGateEnabled: Boolean = true,
    val settingsAntiTamperEnabled: Boolean = true, val githubRepoSlug: String = "",
) {
    fun normalized(): RuntimePolicyConfig = copy(
        version = version.coerceAtLeast(1),
        threeTier = threeTier.normalized(),
        redemption = redemption.normalized(),
        agent2Api = agent2Api.normalized(),
        backupApi = backupApi.normalized(),
        obsidianSync = obsidianSync.normalized(),
        defaultBlockMin = defaultBlockMin.coerceIn(10, 60),
        lateLaunchGraceMin = lateLaunchGraceMin.coerceIn(2, 20),
        choreSlotMinute = choreSlotMinute.coerceIn(6 * 60, 23 * 60 + 30),
        morningCheckMinute = morningCheckMinute.coerceIn(5 * 60, 11 * 60),
        middayCheckMinute = middayCheckMinute.coerceIn(11 * 60 + 30, 16 * 60),
        eveningCheckMinute = eveningCheckMinute.coerceIn(19 * 60, 23 * 60 + 30),
        liveDropThresholdSec = if (liveDropThresholdSec >= 25) 30 else 15,
        hybridResearchMin = hybridResearchMin.coerceIn(3, 10),
        homeWifiSsid = homeWifiSsid.trim().take(64),
        diaryCheckinMinute = diaryCheckinMinute.coerceIn(19 * 60, 23 * 60 + 30),
        dailyPlanMinute = dailyPlanMinute.coerceIn(6 * 60, 12 * 60),
        greyRenewCostPts = greyRenewCostPts.coerceIn(1, 20),
        greyRenewMin = greyRenewMin.coerceIn(2, 15),
        brickScreenOnThresholdMin = brickScreenOnThresholdMin.coerceIn(15, 120),
        brickDurationMin = brickDurationMin.coerceIn(5, 25),
        dailyTargetSlots = when { dailyTargetSlots <= 4 -> 3; dailyTargetSlots <= 7 -> 6; else -> 8 },
    )

    fun toJson(): String = AnchorJson.encode(toMap())

    fun toMap(): Map<String, Any?> = linkedMapOf(
        "version" to version, "updatedAtMs" to updatedAtMs, "updatedBy" to updatedBy, "changeReason" to changeReason,
        "dayModeTruth" to dayModeTruth.toMap(),
        "threeTier" to threeTier.toMap(),
        "redemption" to redemption.toMap(),
        "defaultBlockMin" to defaultBlockMin, "lateLaunchGraceMin" to lateLaunchGraceMin, "choreSlotMinute" to choreSlotMinute,
        "morningCheckMinute" to morningCheckMinute, "middayCheckMinute" to middayCheckMinute,
        "eveningCheckMinute" to eveningCheckMinute, "autoTuneEnabled" to autoTuneEnabled,
        "gmailForwardingEnabled" to gmailForwardingEnabled,
        "agent2Api" to agent2Api.toMap(),
        "backupApi" to backupApi.toMap(),
        "obsidianSync" to obsidianSync.toMap(),
        "liveDropThresholdSec" to liveDropThresholdSec, "hybridResearchMin" to hybridResearchMin, "homeWifiSsid" to homeWifiSsid,
        "nightCurfewEnabled" to nightCurfewEnabled, "diaryCheckinMinute" to diaryCheckinMinute,
        "dailyPlanMinute" to dailyPlanMinute, "greyRenewCostPts" to greyRenewCostPts, "greyRenewMin" to greyRenewMin,
        "bossStrictMode" to bossStrictMode, "allDayStudyLiveEnforce" to allDayStudyLiveEnforce,
        "defaultStrictClassify" to defaultStrictClassify, "grayscaleDetoxEnabled" to grayscaleDetoxEnabled,
        "offscreenBrickEnabled" to offscreenBrickEnabled, "brickScreenOnThresholdMin" to brickScreenOnThresholdMin,
        "brickDurationMin" to brickDurationMin, "daytimeRandomQuietEnabled" to daytimeRandomQuietEnabled,
        "dailyTargetSlots" to dailyTargetSlots, "breathingGateEnabled" to breathingGateEnabled,
        "settingsAntiTamperEnabled" to settingsAntiTamperEnabled, "githubRepoSlug" to githubRepoSlug,
    )

    companion object {
        fun fromJson(raw: String?): RuntimePolicyConfig {
            if (raw.isNullOrBlank()) return RuntimePolicyConfig()
            val m = runCatching { AnchorJson.parse(raw) as? Map<*, *> }.getOrNull() ?: return RuntimePolicyConfig()
            return RuntimePolicyConfig(
                version = (m["version"] as? Number)?.toInt() ?: 1,
                updatedAtMs = (m["updatedAtMs"] as? Number)?.toLong() ?: 0L,
                updatedBy = (m["updatedBy"] as? String).orEmpty().ifBlank { "default" },
                changeReason = (m["changeReason"] as? String).orEmpty().ifBlank { "读取外置策略" },
                dayModeTruth = DayModeTruthConfig.fromMap(m["dayModeTruth"] as? Map<*, *>),
                threeTier = ThreeTierGuardConfig.fromMap(m["threeTier"] as? Map<*, *>),
                redemption = RewardRedemptionConfig.fromMap(m["redemption"] as? Map<*, *>),
                defaultBlockMin = (m["defaultBlockMin"] as? Number)?.toInt() ?: 15,
                lateLaunchGraceMin = (m["lateLaunchGraceMin"] as? Number)?.toInt() ?: 5,
                choreSlotMinute = (m["choreSlotMinute"] as? Number)?.toInt() ?: (17 * 60 + 30),
                morningCheckMinute = (m["morningCheckMinute"] as? Number)?.toInt() ?: (8 * 60 + 30),
                middayCheckMinute = (m["middayCheckMinute"] as? Number)?.toInt() ?: (13 * 60 + 30),
                eveningCheckMinute = (m["eveningCheckMinute"] as? Number)?.toInt() ?: (21 * 60 + 30),
                autoTuneEnabled = (m["autoTuneEnabled"] as? Boolean) ?: true,
                gmailForwardingEnabled = (m["gmailForwardingEnabled"] as? Boolean) ?: false,
                agent2Api = Agent2ApiConfig.fromMap(m["agent2Api"] as? Map<*, *>),
                backupApi = BackupApiConfig.fromMap(m["backupApi"] as? Map<*, *>),
                obsidianSync = ObsidianSyncConfig.fromMap(m["obsidianSync"] as? Map<*, *>),
                liveDropThresholdSec = (m["liveDropThresholdSec"] as? Number)?.toInt() ?: 15,
                hybridResearchMin = (m["hybridResearchMin"] as? Number)?.toInt() ?: 6,
                homeWifiSsid = (m["homeWifiSsid"] as? String).orEmpty(),
                nightCurfewEnabled = (m["nightCurfewEnabled"] as? Boolean) ?: true,
                diaryCheckinMinute = (m["diaryCheckinMinute"] as? Number)?.toInt() ?: (22 * 60),
                dailyPlanMinute = (m["dailyPlanMinute"] as? Number)?.toInt() ?: (9 * 60),
                greyRenewCostPts = (m["greyRenewCostPts"] as? Number)?.toInt() ?: 5,
                greyRenewMin = (m["greyRenewMin"] as? Number)?.toInt() ?: 5,
                bossStrictMode = (m["bossStrictMode"] as? Boolean) ?: true,
                allDayStudyLiveEnforce = (m["allDayStudyLiveEnforce"] as? Boolean) ?: false,
                defaultStrictClassify = (m["defaultStrictClassify"] as? Boolean) ?: true,
                grayscaleDetoxEnabled = (m["grayscaleDetoxEnabled"] as? Boolean) ?: false,
                offscreenBrickEnabled = (m["offscreenBrickEnabled"] as? Boolean) ?: true,
                brickScreenOnThresholdMin = (m["brickScreenOnThresholdMin"] as? Number)?.toInt() ?: 45,
                brickDurationMin = (m["brickDurationMin"] as? Number)?.toInt() ?: 12,
                daytimeRandomQuietEnabled = (m["daytimeRandomQuietEnabled"] as? Boolean) ?: true,
                dailyTargetSlots = (m["dailyTargetSlots"] as? Number)?.toInt() ?: 6,
                breathingGateEnabled = (m["breathingGateEnabled"] as? Boolean) ?: true,
                settingsAntiTamperEnabled = (m["settingsAntiTamperEnabled"] as? Boolean) ?: true,
                githubRepoSlug = (m["githubRepoSlug"] as? String).orEmpty(),
            ).normalized()
        }
    }
}
