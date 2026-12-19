package io.github.ccch1mneyyy.dsh_app.fish.anchor.core

/**
 * V26.10.4 Zero-Reentry Fixed PC & API Auto-Provisioning + Dual-Host Failover Engine.
 * - Hydrates empty/fresh preferences from BuildConfig presets (Personal APK vs secret-stripped Public APK).
 * - Builds deduplicated ordered endpoint candidates (saved host -> primary Tailscale Funnel -> LAN fallbacks).
 * - Never overwrites explicit non-blank user overrides.
 */
object AutoProvisionEngine {

    data class FixedPresetProfile(
        val primaryHost: String = "",
        val primaryPort: Int = 443,
        val lanFallbackHosts: List<Pair<String, Int>> = emptyList(),
        val pcToken: String = "",
        val apiBaseUrl: String = "",
        val apiKey: String = "",
        val apiModel: String = "",
    )

    data class BridgeEndpointCandidate(
        val host: String,
        val port: Int,
        val label: String,
    )

    fun parseHostPortList(csv: String, defaultPort: Int = 8765): List<Pair<String, Int>> {
        if (csv.isBlank()) return emptyList()
        val seen = LinkedHashSet<String>()
        val out = ArrayList<Pair<String, Int>>()
        csv.split(",", ";", " ", "\n").forEach { rawToken ->
            val token = rawToken.trim()
                .removePrefix("http://")
                .removePrefix("https://")
                .substringBefore("/")
            if (token.isBlank()) return@forEach
            val hostPart = token.substringBefore(":").trim()
            val portPart = token.substringAfter(":", "").toIntOrNull()?.coerceIn(1, 65535) ?: defaultPort
            val normHost = TailscaleBridgeProtocol.normalizeHost(hostPart)
            if (normHost.isNotEmpty()) {
                val key = "$normHost:$portPart"
                if (seen.add(key)) out.add(normHost to portPart)
            }
        }
        return out
    }

    fun shouldHydrateBridge(
        currentCfg: TailscaleBridgeConfig,
        preset: FixedPresetProfile,
    ): Boolean {
        val hasPresetHost = TailscaleBridgeProtocol.normalizeHost(preset.primaryHost).isNotEmpty() ||
            preset.lanFallbackHosts.isNotEmpty()
        if (!hasPresetHost && preset.pcToken.isBlank()) return false
        val curHostEmpty = TailscaleBridgeProtocol.normalizeHost(currentCfg.host).isEmpty()
        val needToken = currentCfg.authToken.isBlank() && preset.pcToken.isNotBlank()
        return curHostEmpty || needToken
    }

    fun shouldHydrateApi(
        currentApiKey: String,
        preset: FixedPresetProfile,
    ): Boolean = currentApiKey.isBlank() && preset.apiKey.isNotBlank()

    fun buildHydratedBridgeConfig(
        currentCfg: TailscaleBridgeConfig,
        preset: FixedPresetProfile,
    ): TailscaleBridgeConfig {
        val curHost = TailscaleBridgeProtocol.normalizeHost(currentCfg.host)
        val firstLan = preset.lanFallbackHosts.firstOrNull()
        val presetPrimary = TailscaleBridgeProtocol.normalizeHost(preset.primaryHost)
        val chosenHost: String
        val chosenPort: Int
        if (curHost.isNotEmpty()) {
            chosenHost = curHost
            chosenPort = currentCfg.obsidianBridgePort
        } else if (firstLan != null && preset.pcToken.isNotBlank()) {
            // Prefer fast LAN on first boot at home; failover switches seamlessly to Tailscale when away
            chosenHost = firstLan.first
            chosenPort = firstLan.second
        } else if (presetPrimary.isNotEmpty()) {
            chosenHost = presetPrimary
            chosenPort = preset.primaryPort.coerceIn(1, 65535)
        } else if (firstLan != null) {
            chosenHost = firstLan.first
            chosenPort = firstLan.second
        } else {
            chosenHost = ""
            chosenPort = currentCfg.obsidianBridgePort
        }
        val finalToken = currentCfg.authToken.ifBlank { preset.pcToken.trim() }
        val finalAutoSync = currentCfg.autoSyncEnabled || (chosenHost.isNotEmpty() && finalToken.isNotBlank())
        return currentCfg.copy(
            host = chosenHost,
            obsidianBridgePort = chosenPort,
            authToken = finalToken,
            autoSyncEnabled = finalAutoSync,
        )
    }

    fun buildOrderedCandidates(
        currentCfg: TailscaleBridgeConfig,
        preset: FixedPresetProfile,
    ): List<BridgeEndpointCandidate> {
        val seen = LinkedHashSet<String>()
        val result = ArrayList<BridgeEndpointCandidate>()

        fun addCandidate(rawHost: String, port: Int, label: String) {
            val h = TailscaleBridgeProtocol.normalizeHost(rawHost)
            if (h.isEmpty()) return
            val p = port.coerceIn(1, 65535)
            val key = "$h:$p"
            if (seen.add(key)) {
                result.add(BridgeEndpointCandidate(host = h, port = p, label = label))
            }
        }

        val curHost = TailscaleBridgeProtocol.normalizeHost(currentCfg.host)
        if (curHost.isNotEmpty()) {
            addCandidate(curHost, currentCfg.obsidianBridgePort, "当前配置")
        }
        for ((lanH, lanP) in preset.lanFallbackHosts) {
            addCandidate(lanH, lanP, "局域网直连")
        }
        if (preset.primaryHost.isNotBlank()) {
            addCandidate(preset.primaryHost, preset.primaryPort, "Tailscale Funnel")
        }
        return result
    }

    fun isPcRelayAiUrl(baseUrl: String): Boolean {
        val clean = baseUrl.trim().lowercase()
        if (clean.isEmpty() || !clean.contains("/api/ai")) return false
        val host = TailscaleBridgeProtocol.normalizeHost(clean)
        return host.endsWith(".ts.net") ||
            host.startsWith("192.168.") ||
            host.startsWith("10.") ||
            host.startsWith("100.") ||
            host == "127.0.0.1"
    }

    fun rewritePcRelayAiUrl(savedBaseUrl: String, activeCfg: TailscaleBridgeConfig): String {
        if (!isPcRelayAiUrl(savedBaseUrl)) return savedBaseUrl
        val nextRelay = TailscaleBridgeProtocol.aiRelayBaseUrl(activeCfg)
        return nextRelay.ifBlank { savedBaseUrl }
    }
}
