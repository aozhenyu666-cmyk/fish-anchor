package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

data class KernelLiveProbeResult(
    val available: Boolean = false,
    val micRunning: Boolean = false,
    val cameraRunning: Boolean = false,
    val screenRunning: Boolean = false,
    val fgsLiveRunning: Boolean = false,
    val matchedPackage: String = "",
    val sourceSummary: String = "",
)

/**
 * Pure JVM parser for Shizuku `YumaoShizukuUserService.PROBE_SCRIPT` dumps on Android 14-16 / OriginOS 6.
 * Verified against real iQOO 12 captures:
 * - `dumpsys media_projection` (`TYPE_SCREEN_CAPTURE`) + `dumpsys display` (`ScreenRecorder`) give truth for screen share.
 * - `dumpsys activity services` uses `types=0x000000E0` on Android 16 (do NOT infer screen/camera from `types=` alone).
 * - `cmd appops get ... PROJECT_MEDIA` stays `ignore` on Android 16 even during active screen share.
 */
object ShizukuLiveDumpParser {
    private val LIVE_TARGET_PACKAGES = listOf(
        ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE,
        ProtectedAppPolicy.GEMINI_PACKAGE,
    )
    private val HISTORY_TS_RE = Regex("^\\d{2}-\\d{2}\\s+\\d{2}:\\d{2}:\\d{2}")
    private val APPOPS_RUNNING_RE = Regex("\\brunning\\b", RegexOption.IGNORE_CASE)
    private val OWNER_PKG_RE = Regex("""ownerpackagename\s*[:=]\s*([^\s,;}]+)""", RegexOption.IGNORE_CASE)

    fun parse(output: String): KernelLiveProbeResult {
        if (output.isBlank()) {
            return KernelLiveProbeResult(available = false)
        }
        var section = ""
        var micRunning = false
        var cameraRunning = false
        var screenRunning = false
        var fgsLiveRunning = false
        var matchedPkg = ""
        val tags = LinkedHashSet<String>()

        var inActiveCameraClients = false
        var inGeminiLiveService = false
        var currentServiceForeground = false
        var currentAppOpsPkg = ""

        fun markMatch(pkg: String?) {
            if (matchedPkg.isEmpty() && !pkg.isNullOrBlank()) {
                matchedPkg = pkg
            }
        }

        fun findTargetPkg(lineLower: String): String? =
            LIVE_TARGET_PACKAGES.firstOrNull { lineLower.contains(it) }

        for (rawLine in output.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            when (line) {
                "=== MEDIA_PROJECTION ===" -> { section = "MP"; continue }
                "=== DISPLAY_VIRTUAL ===" -> { section = "VDISP"; continue }
                "=== CAMERA ===" -> { section = "CAM"; inActiveCameraClients = false; continue }
                "=== AUDIO ===" -> { section = "AUDIO"; continue }
                "=== FGS ===" -> { section = "FGS"; inGeminiLiveService = false; currentServiceForeground = false; continue }
                "=== APPOPS ===" -> { section = "APPOPS"; currentAppOpsPkg = ""; continue }
            }

            val lower = line.lowercase()
            val targetPkg = findTargetPkg(lower)

            when (section) {
                "MP" -> {
                    val isInactive = lower.contains("null") ||
                        lower.contains("stopped=true") ||
                        lower.contains("isstopped=true") ||
                        lower.contains("mstopped=true") ||
                        lower.contains("ended=true") ||
                        lower.contains("revoked=true") ||
                        lower.contains("history") ||
                        lower.contains("previous")
                    if (targetPkg != null && !isInactive) {
                        screenRunning = true
                        markMatch(targetPkg)
                        tags.add("mp")
                    }
                }

                "VDISP" -> {
                    val isOff = lower.contains("state_off") ||
                        lower.contains("state=off") ||
                        lower.contains("state off")
                    val ownerHit = OWNER_PKG_RE.find(lower)?.groupValues?.getOrNull(1)?.let { owner ->
                        LIVE_TARGET_PACKAGES.any { owner.contains(it) }
                    } == true
                    val hasVirtualMarker = lower.contains("screenrecorder") ||
                        lower.contains("uniqueid=\"virtual:") ||
                        lower.contains("owner ") ||
                        lower.contains("ownerpackagename") ||
                        lower.contains("virtualdisplay")
                    if (!isOff && (ownerHit || (targetPkg != null && hasVirtualMarker))) {
                        screenRunning = true
                        markMatch(targetPkg ?: ProtectedAppPolicy.GOOGLE_LIVE_HOST_PACKAGE)
                        tags.add("vdisp")
                    }
                }

                "CAM" -> {
                    if (lower.startsWith("active camera clients:")) {
                        inActiveCameraClients = !(lower.contains("[]") || lower.contains("no active"))
                        continue
                    }
                    if (lower.contains("no active camera clients")) {
                        inActiveCameraClients = false
                        continue
                    }
                    val isHistoryLine = HISTORY_TS_RE.containsMatchIn(line) ||
                        lower.contains("connect device") ||
                        lower.contains("disconnect device")
                    if (isHistoryLine) {
                        inActiveCameraClients = false
                        continue
                    }
                    if (inActiveCameraClients && targetPkg != null &&
                        (lower.contains("client package name:") || !isHistoryLine)
                    ) {
                        cameraRunning = true
                        markMatch(targetPkg)
                        tags.add("cam")
                    }
                }

                "AUDIO" -> {
                    val isHistoryLine = HISTORY_TS_RE.containsMatchIn(line) ||
                        lower.contains("requestaudiofocus") ||
                        lower.contains("abandonaudiofocus") ||
                        lower.contains("new player")
                    if (!isHistoryLine && targetPkg != null) {
                        val isActiveAudio = lower.contains("rec_active") ||
                            lower.contains("audiorecording") ||
                            (lower.contains("audiotrack") && lower.contains("state:started") && lower.contains("usage_assistant"))
                        if (isActiveAudio) {
                            micRunning = true
                            markMatch(targetPkg)
                            tags.add("audio")
                        }
                    }
                }

                "FGS" -> {
                    if (line.contains("ServiceRecord{")) {
                        inGeminiLiveService = targetPkg != null &&
                            (lower.contains("liveservice") || lower.contains("conversationmode"))
                        currentServiceForeground = false
                        if (inGeminiLiveService) {
                            markMatch(targetPkg)
                        }
                    }
                    if (lower.contains("isforeground=true")) {
                        currentServiceForeground = true
                    } else if (lower.contains("isforeground=false")) {
                        currentServiceForeground = false
                    }
                    val hasFgsMarker = lower.contains("types=0x") ||
                        lower.contains("foregroundservicetype=0x") ||
                        lower.contains("convmode_notification_channel_id")
                    if (inGeminiLiveService && (currentServiceForeground || lower.contains("isforeground=true")) && hasFgsMarker) {
                        fgsLiveRunning = true
                        tags.add("fgs")
                    }
                }

                "APPOPS" -> {
                    if (line.startsWith("===") && line.endsWith("===")) {
                        currentAppOpsPkg = line.removePrefix("===").removeSuffix("===").trim()
                        continue
                    }
                    val effectivePkg = targetPkg ?: currentAppOpsPkg.takeIf { it in LIVE_TARGET_PACKAGES }
                    if (effectivePkg != null &&
                        !lower.contains("duration=") &&
                        !lower.contains("rejecttime=") &&
                        APPOPS_RUNNING_RE.containsMatchIn(lower)
                    ) {
                        val upper = line.uppercase()
                        var hit = false
                        if (upper.contains("RECORD_AUDIO")) {
                            micRunning = true
                            hit = true
                        }
                        if (upper.contains("CAMERA")) {
                            cameraRunning = true
                            hit = true
                        }
                        if (upper.contains("PROJECT_MEDIA")) {
                            screenRunning = true
                            hit = true
                        }
                        if (hit) {
                            markMatch(effectivePkg)
                            tags.add("appops")
                        }
                    }
                }
            }
        }

        return KernelLiveProbeResult(
            available = true,
            micRunning = micRunning,
            cameraRunning = cameraRunning,
            screenRunning = screenRunning,
            fgsLiveRunning = fgsLiveRunning,
            matchedPackage = matchedPkg,
            sourceSummary = tags.joinToString("+"),
        )
    }
}

data class GeminiNotifSignal(
    val liveActive: Boolean = false,
    val screenShareActive: Boolean = false,
    val cameraActive: Boolean = false,
)

/**
 * Pure JVM parser for Gemini Live ongoing CallStyle notifications (`convmode_notification_channel_id`).
 * Verified on Android 16 / OriginOS 6: screen-sharing notifications keep plain text "正在听…"
 * while setting hidden boolean extra `android.isScreenShareLiveUpdate = true`.
 */
object GeminiNotifSignalParser {
    const val LIVE_CHANNEL_ID = "convmode_notification_channel_id"
    const val EXTRA_SCREEN_SHARE_LIVE_UPDATE = "android.isScreenShareLiveUpdate"
    const val EXTRA_CALL_IS_VIDEO = "android.callIsVideo"

    private val ENDED_MARKERS = listOf("已结束", "通话结束", "session ended", "live ended")
    private val ACTIVE_MARKERS = listOf("正在听", "正在聆听", "挂断", "静音", "屏幕", "listening", "hang up", "mute", "stop sharing")
    private val LIVE_KEYWORDS = listOf("live", "通话", "语音", "正在听", "正在聆听", "挂断", "静音", "屏幕", "listening")
    private val SHARE_KEYWORDS = listOf("共享屏幕", "屏幕共享", "正在投屏", "sharing your screen", "stop sharing")
    private val CAMERA_KEYWORDS = listOf("摄像头", "相机", "camera", "video")

    fun parse(
        pkg: String,
        channelId: String?,
        category: String?,
        isOngoing: Boolean,
        title: String?,
        text: String?,
        actionTitles: List<String>,
        isScreenShareLiveUpdateExtra: Boolean,
        callIsVideoExtra: Boolean,
    ): GeminiNotifSignal {
        val cleanPkg = pkg.trim()
        if (cleanPkg !in ProtectedAppPolicy.GEMINI_PACKAGES) {
            return GeminiNotifSignal()
        }
        val isCallCategory = category.equals("call", ignoreCase = true)
        if (!isOngoing && !isCallCategory) {
            return GeminiNotifSignal()
        }

        val joined = buildString {
            append(title.orEmpty())
            append(' ')
            append(text.orEmpty())
            actionTitles.forEach {
                append(' ')
                append(it)
            }
        }.lowercase()

        if (ENDED_MARKERS.any { joined.contains(it) } && ACTIVE_MARKERS.none { joined.contains(it) }) {
            return GeminiNotifSignal()
        }

        val isLiveChannel = channelId?.trim() == LIVE_CHANNEL_ID
        if (cleanPkg == "com.google.android.gms" && !isLiveChannel && !joined.contains("gemini")) {
            return GeminiNotifSignal()
        }

        val liveActive = isLiveChannel || isCallCategory || LIVE_KEYWORDS.any { joined.contains(it) }
        if (!liveActive) {
            return GeminiNotifSignal()
        }

        val screenShareActive = isScreenShareLiveUpdateExtra || SHARE_KEYWORDS.any { joined.contains(it) }
        val cameraActive = callIsVideoExtra || CAMERA_KEYWORDS.any { joined.contains(it) }
        return GeminiNotifSignal(
            liveActive = true,
            screenShareActive = screenShareActive,
            cameraActive = cameraActive,
        )
    }
}
