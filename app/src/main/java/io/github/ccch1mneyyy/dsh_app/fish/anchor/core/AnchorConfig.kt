package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

object LiveCheckMode {
    const val ANY_LIVE = "any_live"
    const val VISUAL_LIVE = "visual_live"
    const val SCREEN_SHARE_REQUIRED = "screen_share_required"
    const val CAMERA_REQUIRED = "camera_required"

    val ALL = listOf(ANY_LIVE, VISUAL_LIVE, SCREEN_SHARE_REQUIRED, CAMERA_REQUIRED)

    fun normalize(raw: String?): String {
        val norm = raw?.trim()?.lowercase().orEmpty()
        return if (norm in ALL) norm else ANY_LIVE
    }

    fun label(mode: String): String = when (normalize(mode)) {
        VISUAL_LIVE -> "语音+看屏/摄像头"
        SCREEN_SHARE_REQUIRED -> "必须共享屏幕"
        CAMERA_REQUIRED -> "必须开启摄像头"
        else -> "仅语音/任意Live"
    }
}

object LaunchMode {
    const val INJECT_AND_LIVE = "inject_and_live"
    const val DIRECT_LIVE = "direct_live"

    fun normalize(raw: String?): String =
        if (raw?.trim()?.lowercase() == DIRECT_LIVE) DIRECT_LIVE else INJECT_AND_LIVE
}

/**
 * Pure JVM-testable configuration for 「语锚·静默 V5.3」.
 */
data class AnchorConfig(
    val lockEnabled: Boolean = true,
    val pureBrickMode: Boolean = false,
    val allowPhoneSms: Boolean = true,
    val shizukuFreezeEnabled: Boolean = true,
    val freezeBlacklistPackages: List<String> = PackageFreezePolicy.DEFAULT_FREEZE_BLACKLIST,
    val grayZonePackages: List<String> = PackageFreezePolicy.DEFAULT_GRAY_ZONE_PACKAGES,
    val toolWhitelistPackages: List<String> = PackageFreezePolicy.DEFAULT_TOOL_WHITELIST,
    val maintenanceStartMin: Int = 22 * 60,
    val maintenanceEndMin: Int = 22 * 60 + 30,
    val onboardingSealed: Boolean = false,
    // 3-color daily rhythm
    val freeWindows: List<TimeWindowRange> = FreeWindowPolicy.DEFAULT_FREE_WINDOWS,
    val nightHardLockStartMin: Int = 23 * 60 + 30,
    val nightHardLockEndMin: Int = 7 * 60 + 30,
    // Timers & rewards
    val geminiPassDurationMin: Int = 10,
    val liveWatchDurationMin: Int = 25,
    val liveHarvestGraceMin: Int = 3,
    val silenceDurationSec: Int = 180,
    val collisionThreshold: Int = 3,
    val collisionWindowSec: Int = 300,
    val emptyHandedLimit: Int = 2,
    val retrySilenceDelayMin: Int = 15,
    val geminiCooldownMin: Int = 20,
    val minVerifyDwellSec: Int = 60,
    val minVerifyScore: Int = 60,
    val partialPassRewardMin: Int = 5,
    val maxRewardPerPassMin: Int = 25,
    val dailyRewardCapMin: Int = 90,
    val emergencyDurationMin: Int = 3,
    // High-friction app permit caps
    val permitMaxMin: Int = 15,
    val permitDailyCap: Int = 3,
    val permitSameAppCooldownMin: Int = 45,
    // OpenAI-Compatible stateless Judge API
    val judgeApiBaseUrl: String = "https://api.deepseek.com/v1",
    val judgeApiKey: String = "",
    val judgeApiModel: String = "deepseek-chat",
    val judgeSupportsVision: Boolean = false,
    val judgeStrictDoubleCheck: Boolean = true,
    // Fixed & random schedule
    val scheduledSilenceMinutes: List<Int> = listOf(8 * 60 + 30, 21 * 60 + 30),
    val randomSilenceEnabled: Boolean = true,
    val randomMinGapMin: Int = 45,
    val randomMaxGapMin: Int = 110,
    val activeStartMin: Int = 7 * 60 + 30,
    val activeEndMin: Int = 23 * 60,
    // Proactive standalone micro-submit popup (even when phone is unlocked)
    val proactivePopupEnabled: Boolean = true,
    val proactiveMinGapMin: Int = 35,
    val proactiveMaxGapMin: Int = 75,
    // Fallback
    val fallbackQuizRequired: Int = 10,
    val fallbackFocusMin: Int = 15,
    val fallbackRewardMin: Int = 3,
    val fallbackDailyCap: Int = 2,
    // Live settings
    val liveCheckMode: String = LiveCheckMode.ANY_LIVE,
    val defaultLaunchMode: String = LaunchMode.INJECT_AND_LIVE,
    val liveBtnX: Float = -1f,
    val liveBtnY: Float = -1f,
    val shareBtnX: Float = -1f,
    val shareBtnY: Float = -1f,
    val cameraBtnX: Float = -1f,
    val cameraBtnY: Float = -1f,
    val connectingWindowSec: Int = 20,
    val mutedPauseSec: Int = 60,
    val headsetAcousticRecall: Boolean = true,
    val silenceKeepaliveEnabled: Boolean = true,
    val silenceKeepaliveIntervalSec: Int = 95,
    val silenceKeepalivePhrase: String = DEFAULT_SILENCE_KEEPALIVE_PHRASE,
    val keepScreenAwakeInLive: Boolean = true,
    val cueCapsuleEnabled: Boolean = true,
    val antiTamperEnabled: Boolean = true,
    val autoStartWatchdogEnabled: Boolean = true,
    val customWhitelistPackages: List<String> = emptyList(),
    val boundProxyPackage: String = "",
    val activeTemplateId: String = "strict_push",
    // WorkspaceConfig progressive UI toggles & PC companion bridge URL
    val pcTailscaleUrl: String = "",
    val showPracticeTab: Boolean = true,
    val showLiveControls: Boolean = false,
    // V6.0 Autonomous Governance Hub & High-Privilege Authority
    val whitelistOnlyFreezeMode: Boolean = false,
    val autoFreezeNewInstalls: Boolean = true,
    val deviceOwnerUninstallBlock: Boolean = true,
    val examDefaultMin: Int = 120,
    val examHardCapMin: Int = 300,
    val examHeartbeatIntervalMin: Int = 25,
    val pureBrickMaxMin: Int = 30,
    val autonomousBrainEnabled: Boolean = true,
    val escalationApiBaseUrl: String = "",
    val escalationApiKey: String = "",
    val escalationApiModel: String = "",
    // V6.2 Safe reversible lock + Zero-willpower full-day autopilot schedule
    val freezeOnlyDuringActiveSession: Boolean = true,
    val autopilotScheduleEnabled: Boolean = true,
) {
    fun normalized(): AnchorConfig {
        val minGap = randomMinGapMin.coerceIn(15, 240)
        val maxGap = randomMaxGapMin.coerceIn(minGap, 360)
        val pMin = proactiveMinGapMin.coerceIn(15, 180)
        val pMax = proactiveMaxGapMin.coerceIn(pMin, 240)
        val cleanTools = PackageFreezePolicy.sanitizePackageList(toolWhitelistPackages, maxCount = 24)
        val toolSet = cleanTools.toSet()
        val cleanL1 = PackageFreezePolicy.sanitizeFreezeTargets(freezeBlacklistPackages)
            .filterNot { it in toolSet }
        val cleanL3 = PackageFreezePolicy.sanitizePackageList(grayZonePackages, maxCount = 32)
            .filterNot { it in toolSet || it in cleanL1 }
        return copy(
            freezeBlacklistPackages = cleanL1,
            grayZonePackages = cleanL3,
            toolWhitelistPackages = cleanTools,
            maintenanceStartMin = maintenanceStartMin.coerceIn(0, 1439),
            maintenanceEndMin = maintenanceEndMin.coerceIn(0, 1439),
            freeWindows = freeWindows.map { it.normalized() }.distinct().take(6),
            nightHardLockStartMin = nightHardLockStartMin.coerceIn(0, 1439),
            nightHardLockEndMin = nightHardLockEndMin.coerceIn(0, 1439),
            geminiPassDurationMin = geminiPassDurationMin.coerceIn(3, 30),
            liveWatchDurationMin = liveWatchDurationMin.coerceIn(5, 90),
            liveHarvestGraceMin = liveHarvestGraceMin.coerceIn(1, 10),
            silenceDurationSec = silenceDurationSec.coerceIn(30, 600),
            collisionThreshold = collisionThreshold.coerceIn(2, 10),
            collisionWindowSec = collisionWindowSec.coerceIn(60, 1800),
            emptyHandedLimit = emptyHandedLimit.coerceIn(1, 5),
            retrySilenceDelayMin = retrySilenceDelayMin.coerceIn(3, 60),
            geminiCooldownMin = geminiCooldownMin.coerceIn(5, 90),
            minVerifyDwellSec = minVerifyDwellSec.coerceIn(0, 300),
            minVerifyScore = minVerifyScore.coerceIn(40, 100),
            partialPassRewardMin = partialPassRewardMin.coerceIn(0, 8),
            maxRewardPerPassMin = maxRewardPerPassMin.coerceIn(5, 60),
            dailyRewardCapMin = dailyRewardCapMin.coerceIn(15, 240),
            emergencyDurationMin = emergencyDurationMin.coerceIn(1, 10),
            permitMaxMin = permitMaxMin.coerceIn(5, 15),
            permitDailyCap = permitDailyCap.coerceIn(1, 6),
            permitSameAppCooldownMin = permitSameAppCooldownMin.coerceIn(10, 180),
            judgeApiBaseUrl = judgeApiBaseUrl.trim().ifBlank { "https://api.deepseek.com/v1" },
            judgeApiKey = judgeApiKey.trim(),
            judgeApiModel = judgeApiModel.trim().ifBlank { "deepseek-chat" },
            scheduledSilenceMinutes = scheduledSilenceMinutes.map { it.coerceIn(0, 1439) }.distinct().sorted().take(6),
            randomMinGapMin = minGap,
            randomMaxGapMin = maxGap,
            activeStartMin = activeStartMin.coerceIn(0, 1439),
            activeEndMin = activeEndMin.coerceIn(0, 1439),
            proactiveMinGapMin = pMin,
            proactiveMaxGapMin = pMax,
            fallbackQuizRequired = fallbackQuizRequired.coerceIn(3, 25),
            fallbackFocusMin = fallbackFocusMin.coerceIn(5, 60),
            fallbackRewardMin = fallbackRewardMin.coerceIn(0, 5),
            fallbackDailyCap = fallbackDailyCap.coerceIn(1, 4),
            liveCheckMode = LiveCheckMode.normalize(liveCheckMode),
            defaultLaunchMode = LaunchMode.normalize(defaultLaunchMode),
            connectingWindowSec = connectingWindowSec.coerceIn(10, 45),
            mutedPauseSec = mutedPauseSec.coerceIn(15, 300),
            silenceKeepaliveIntervalSec = silenceKeepaliveIntervalSec.coerceIn(45, 240),
            silenceKeepalivePhrase = silenceKeepalivePhrase.trim().take(120).ifBlank { DEFAULT_SILENCE_KEEPALIVE_PHRASE },
            customWhitelistPackages = customWhitelistPackages.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(8),
            boundProxyPackage = boundProxyPackage.trim(),
            activeTemplateId = activeTemplateId.trim().ifBlank { "strict_push" },
            pcTailscaleUrl = pcTailscaleUrl.trim(),
            examDefaultMin = examDefaultMin.coerceIn(30, 300),
            examHardCapMin = examHardCapMin.coerceIn(60, 300),
            examHeartbeatIntervalMin = examHeartbeatIntervalMin.coerceIn(10, 60),
            pureBrickMaxMin = pureBrickMaxMin.coerceIn(3, 45),
            escalationApiBaseUrl = escalationApiBaseUrl.trim(),
            escalationApiKey = escalationApiKey.trim(),
            escalationApiModel = escalationApiModel.trim(),
        )
    }

    fun hasCalibratedLive(): Boolean = liveBtnX in 0.02f..0.98f && liveBtnY in 0.02f..0.98f
    fun hasCalibratedShare(): Boolean = shareBtnX in 0.02f..0.98f && shareBtnY in 0.02f..0.98f
    fun hasCalibratedCamera(): Boolean = cameraBtnX in 0.02f..0.98f && cameraBtnY in 0.02f..0.98f

    fun toMap(): Map<String, Any?> = linkedMapOf(
        "lockEnabled" to lockEnabled,
        "pureBrickMode" to pureBrickMode,
        "allowPhoneSms" to allowPhoneSms,
        "shizukuFreezeEnabled" to shizukuFreezeEnabled,
        "freezeBlacklistPackages" to freezeBlacklistPackages,
        "grayZonePackages" to grayZonePackages,
        "toolWhitelistPackages" to toolWhitelistPackages,
        "maintenanceStartMin" to maintenanceStartMin,
        "maintenanceEndMin" to maintenanceEndMin,
        "onboardingSealed" to onboardingSealed,
        "freeWindows" to freeWindows.map { it.toMap() },
        "nightHardLockStartMin" to nightHardLockStartMin,
        "nightHardLockEndMin" to nightHardLockEndMin,
        "geminiPassDurationMin" to geminiPassDurationMin,
        "liveWatchDurationMin" to liveWatchDurationMin,
        "liveHarvestGraceMin" to liveHarvestGraceMin,
        "silenceDurationSec" to silenceDurationSec,
        "collisionThreshold" to collisionThreshold,
        "collisionWindowSec" to collisionWindowSec,
        "emptyHandedLimit" to emptyHandedLimit,
        "retrySilenceDelayMin" to retrySilenceDelayMin,
        "geminiCooldownMin" to geminiCooldownMin,
        "minVerifyDwellSec" to minVerifyDwellSec,
        "minVerifyScore" to minVerifyScore,
        "partialPassRewardMin" to partialPassRewardMin,
        "maxRewardPerPassMin" to maxRewardPerPassMin,
        "dailyRewardCapMin" to dailyRewardCapMin,
        "emergencyDurationMin" to emergencyDurationMin,
        "permitMaxMin" to permitMaxMin,
        "permitDailyCap" to permitDailyCap,
        "permitSameAppCooldownMin" to permitSameAppCooldownMin,
        "judgeApiBaseUrl" to judgeApiBaseUrl,
        "judgeApiKey" to judgeApiKey,
        "judgeApiModel" to judgeApiModel,
        "judgeSupportsVision" to judgeSupportsVision,
        "judgeStrictDoubleCheck" to judgeStrictDoubleCheck,
        "scheduledSilenceMinutes" to scheduledSilenceMinutes,
        "randomSilenceEnabled" to randomSilenceEnabled,
        "randomMinGapMin" to randomMinGapMin,
        "randomMaxGapMin" to randomMaxGapMin,
        "activeStartMin" to activeStartMin,
        "activeEndMin" to activeEndMin,
        "proactivePopupEnabled" to proactivePopupEnabled,
        "proactiveMinGapMin" to proactiveMinGapMin,
        "proactiveMaxGapMin" to proactiveMaxGapMin,
        "fallbackQuizRequired" to fallbackQuizRequired,
        "fallbackFocusMin" to fallbackFocusMin,
        "fallbackRewardMin" to fallbackRewardMin,
        "fallbackDailyCap" to fallbackDailyCap,
        "liveCheckMode" to liveCheckMode,
        "defaultLaunchMode" to defaultLaunchMode,
        "liveBtnX" to liveBtnX.toDouble(),
        "liveBtnY" to liveBtnY.toDouble(),
        "shareBtnX" to shareBtnX.toDouble(),
        "shareBtnY" to shareBtnY.toDouble(),
        "cameraBtnX" to cameraBtnX.toDouble(),
        "cameraBtnY" to cameraBtnY.toDouble(),
        "connectingWindowSec" to connectingWindowSec,
        "mutedPauseSec" to mutedPauseSec,
        "headsetAcousticRecall" to headsetAcousticRecall,
        "silenceKeepaliveEnabled" to silenceKeepaliveEnabled,
        "silenceKeepaliveIntervalSec" to silenceKeepaliveIntervalSec,
        "silenceKeepalivePhrase" to silenceKeepalivePhrase,
        "keepScreenAwakeInLive" to keepScreenAwakeInLive,
        "cueCapsuleEnabled" to cueCapsuleEnabled,
        "antiTamperEnabled" to antiTamperEnabled,
        "autoStartWatchdogEnabled" to autoStartWatchdogEnabled,
        "customWhitelistPackages" to customWhitelistPackages,
        "boundProxyPackage" to boundProxyPackage,
        "activeTemplateId" to activeTemplateId,
        "pcTailscaleUrl" to pcTailscaleUrl,
        "showPracticeTab" to showPracticeTab,
        "showLiveControls" to showLiveControls,
        "whitelistOnlyFreezeMode" to whitelistOnlyFreezeMode,
        "autoFreezeNewInstalls" to autoFreezeNewInstalls,
        "deviceOwnerUninstallBlock" to deviceOwnerUninstallBlock,
        "examDefaultMin" to examDefaultMin,
        "examHardCapMin" to examHardCapMin,
        "examHeartbeatIntervalMin" to examHeartbeatIntervalMin,
        "pureBrickMaxMin" to pureBrickMaxMin,
        "autonomousBrainEnabled" to autonomousBrainEnabled,
        "escalationApiBaseUrl" to escalationApiBaseUrl,
        "escalationApiKey" to escalationApiKey,
        "escalationApiModel" to escalationApiModel,
        "freezeOnlyDuringActiveSession" to freezeOnlyDuringActiveSession,
        "autopilotScheduleEnabled" to autopilotScheduleEnabled,
    )

    fun toJson(): String = AnchorJson.encode(toMap())

    companion object {
        const val DEFAULT_SILENCE_KEEPALIVE_PHRASE = "继续静默监考，我在专注做题，保持在线回个在就行"

        fun formatMinutesOfDay(minuteOfDay: Int): String {
            val m = minuteOfDay.coerceIn(0, 1439)
            return "%02d:%02d".format(m / 60, m % 60)
        }

        fun fromJson(json: String): AnchorConfig {
            if (json.isBlank()) return AnchorConfig()
            val m = runCatching { AnchorJson.parse(json) as? Map<*, *> }.getOrNull() ?: return AnchorConfig()
            return fromMap(m)
        }

        fun fromMap(m: Map<*, *>): AnchorConfig {
            val sched = (m["scheduledSilenceMinutes"] as? List<*>)
                ?.mapNotNull { (it as? Number)?.toInt() }
                ?: listOf(8 * 60 + 30, 21 * 60 + 30)
            val wl = (m["customWhitelistPackages"] as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                ?: emptyList()
            val bl = (m["freezeBlacklistPackages"] as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                ?: PackageFreezePolicy.DEFAULT_FREEZE_BLACKLIST
            val gray = (m["grayZonePackages"] as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                ?: PackageFreezePolicy.DEFAULT_GRAY_ZONE_PACKAGES
            val tools = (m["toolWhitelistPackages"] as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                ?: PackageFreezePolicy.DEFAULT_TOOL_WHITELIST
            val freeWins = if (m.containsKey("freeWindows")) {
                (m["freeWindows"] as? List<*>)
                    ?.mapNotNull { (it as? Map<*, *>)?.let(TimeWindowRange::fromMap) }
                    ?: emptyList()
            } else {
                FreeWindowPolicy.DEFAULT_FREE_WINDOWS
            }
            return AnchorConfig(
                lockEnabled = m["lockEnabled"] != false,
                pureBrickMode = m["pureBrickMode"] == true,
                allowPhoneSms = m["allowPhoneSms"] != false,
                shizukuFreezeEnabled = m["shizukuFreezeEnabled"] != false,
                freezeBlacklistPackages = bl,
                grayZonePackages = gray,
                toolWhitelistPackages = tools,
                maintenanceStartMin = (m["maintenanceStartMin"] as? Number)?.toInt() ?: (22 * 60),
                maintenanceEndMin = (m["maintenanceEndMin"] as? Number)?.toInt() ?: (22 * 60 + 30),
                onboardingSealed = m["onboardingSealed"] == true,
                freeWindows = freeWins,
                nightHardLockStartMin = (m["nightHardLockStartMin"] as? Number)?.toInt() ?: (23 * 60 + 30),
                nightHardLockEndMin = (m["nightHardLockEndMin"] as? Number)?.toInt() ?: (7 * 60 + 30),
                geminiPassDurationMin = (m["geminiPassDurationMin"] as? Number)?.toInt() ?: 10,
                liveWatchDurationMin = (m["liveWatchDurationMin"] as? Number)?.toInt() ?: 25,
                liveHarvestGraceMin = (m["liveHarvestGraceMin"] as? Number)?.toInt() ?: 3,
                silenceDurationSec = (m["silenceDurationSec"] as? Number)?.toInt() ?: 180,
                collisionThreshold = (m["collisionThreshold"] as? Number)?.toInt() ?: 3,
                collisionWindowSec = (m["collisionWindowSec"] as? Number)?.toInt() ?: 300,
                emptyHandedLimit = (m["emptyHandedLimit"] as? Number)?.toInt() ?: 2,
                retrySilenceDelayMin = (m["retrySilenceDelayMin"] as? Number)?.toInt() ?: 15,
                geminiCooldownMin = (m["geminiCooldownMin"] as? Number)?.toInt() ?: 20,
                minVerifyDwellSec = (m["minVerifyDwellSec"] as? Number)?.toInt() ?: 60,
                minVerifyScore = (m["minVerifyScore"] as? Number)?.toInt() ?: 60,
                partialPassRewardMin = (m["partialPassRewardMin"] as? Number)?.toInt() ?: 5,
                maxRewardPerPassMin = (m["maxRewardPerPassMin"] as? Number)?.toInt() ?: 25,
                dailyRewardCapMin = (m["dailyRewardCapMin"] as? Number)?.toInt() ?: 90,
                emergencyDurationMin = (m["emergencyDurationMin"] as? Number)?.toInt() ?: 3,
                permitMaxMin = (m["permitMaxMin"] as? Number)?.toInt() ?: 15,
                permitDailyCap = (m["permitDailyCap"] as? Number)?.toInt() ?: 3,
                permitSameAppCooldownMin = (m["permitSameAppCooldownMin"] as? Number)?.toInt() ?: 45,
                judgeApiBaseUrl = (m["judgeApiBaseUrl"] as? String)?.ifBlank { "https://api.deepseek.com/v1" } ?: "https://api.deepseek.com/v1",
                judgeApiKey = (m["judgeApiKey"] as? String).orEmpty(),
                judgeApiModel = (m["judgeApiModel"] as? String)?.ifBlank { "deepseek-chat" } ?: "deepseek-chat",
                judgeSupportsVision = m["judgeSupportsVision"] == true,
                judgeStrictDoubleCheck = m["judgeStrictDoubleCheck"] != false,
                scheduledSilenceMinutes = sched,
                randomSilenceEnabled = m["randomSilenceEnabled"] != false,
                randomMinGapMin = (m["randomMinGapMin"] as? Number)?.toInt() ?: 45,
                randomMaxGapMin = (m["randomMaxGapMin"] as? Number)?.toInt() ?: 110,
                activeStartMin = (m["activeStartMin"] as? Number)?.toInt() ?: (7 * 60 + 30),
                activeEndMin = (m["activeEndMin"] as? Number)?.toInt() ?: (23 * 60),
                proactivePopupEnabled = m["proactivePopupEnabled"] != false,
                proactiveMinGapMin = (m["proactiveMinGapMin"] as? Number)?.toInt() ?: 35,
                proactiveMaxGapMin = (m["proactiveMaxGapMin"] as? Number)?.toInt() ?: 75,
                fallbackQuizRequired = (m["fallbackQuizRequired"] as? Number)?.toInt() ?: 10,
                fallbackFocusMin = (m["fallbackFocusMin"] as? Number)?.toInt() ?: 15,
                fallbackRewardMin = (m["fallbackRewardMin"] as? Number)?.toInt() ?: 3,
                fallbackDailyCap = (m["fallbackDailyCap"] as? Number)?.toInt() ?: 2,
                liveCheckMode = (m["liveCheckMode"] as? String) ?: LiveCheckMode.ANY_LIVE,
                defaultLaunchMode = (m["defaultLaunchMode"] as? String) ?: LaunchMode.INJECT_AND_LIVE,
                liveBtnX = (m["liveBtnX"] as? Number)?.toFloat() ?: -1f,
                liveBtnY = (m["liveBtnY"] as? Number)?.toFloat() ?: -1f,
                shareBtnX = (m["shareBtnX"] as? Number)?.toFloat() ?: -1f,
                shareBtnY = (m["shareBtnY"] as? Number)?.toFloat() ?: -1f,
                cameraBtnX = (m["cameraBtnX"] as? Number)?.toFloat() ?: -1f,
                cameraBtnY = (m["cameraBtnY"] as? Number)?.toFloat() ?: -1f,
                connectingWindowSec = (m["connectingWindowSec"] as? Number)?.toInt() ?: 20,
                mutedPauseSec = (m["mutedPauseSec"] as? Number)?.toInt() ?: 60,
                headsetAcousticRecall = m["headsetAcousticRecall"] != false,
                silenceKeepaliveEnabled = m["silenceKeepaliveEnabled"] != false,
                silenceKeepaliveIntervalSec = (m["silenceKeepaliveIntervalSec"] as? Number)?.toInt() ?: 95,
                silenceKeepalivePhrase = (m["silenceKeepalivePhrase"] as? String)?.ifBlank { DEFAULT_SILENCE_KEEPALIVE_PHRASE }
                    ?: DEFAULT_SILENCE_KEEPALIVE_PHRASE,
                keepScreenAwakeInLive = m["keepScreenAwakeInLive"] != false,
                cueCapsuleEnabled = m["cueCapsuleEnabled"] != false,
                antiTamperEnabled = m["antiTamperEnabled"] != false,
                autoStartWatchdogEnabled = m["autoStartWatchdogEnabled"] != false,
                customWhitelistPackages = wl,
                boundProxyPackage = (m["boundProxyPackage"] as? String).orEmpty(),
                activeTemplateId = (m["activeTemplateId"] as? String)?.ifBlank { "strict_push" } ?: "strict_push",
                pcTailscaleUrl = (m["pcTailscaleUrl"] as? String).orEmpty(),
                showPracticeTab = m["showPracticeTab"] != false,
                showLiveControls = m["showLiveControls"] == true,
                whitelistOnlyFreezeMode = m["whitelistOnlyFreezeMode"] == true,
                autoFreezeNewInstalls = m["autoFreezeNewInstalls"] != false,
                deviceOwnerUninstallBlock = m["deviceOwnerUninstallBlock"] != false,
                examDefaultMin = (m["examDefaultMin"] as? Number)?.toInt() ?: 120,
                examHardCapMin = (m["examHardCapMin"] as? Number)?.toInt() ?: 300,
                examHeartbeatIntervalMin = (m["examHeartbeatIntervalMin"] as? Number)?.toInt() ?: 25,
                pureBrickMaxMin = (m["pureBrickMaxMin"] as? Number)?.toInt() ?: 30,
                autonomousBrainEnabled = m["autonomousBrainEnabled"] != false,
                escalationApiBaseUrl = (m["escalationApiBaseUrl"] as? String).orEmpty(),
                escalationApiKey = (m["escalationApiKey"] as? String).orEmpty(),
                escalationApiModel = (m["escalationApiModel"] as? String).orEmpty(),
                freezeOnlyDuringActiveSession = m["freezeOnlyDuringActiveSession"] != false,
                autopilotScheduleEnabled = m["autopilotScheduleEnabled"] != false,
            ).normalized()
        }
    }
}
