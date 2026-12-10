package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AcousticCueKind
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AcousticGateInput
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.AcousticLiveBridgeEngine
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.TailscaleBridgeProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V211OnboardingAcousticAndResumeSyncTest {

    private fun resolveProjectRoot(): File {
        var cur: File? = File(System.getProperty("user.dir") ?: ".")
        repeat(4) {
            if (cur != null && File(cur, "app/src/main").exists()) return cur
            cur = cur?.parentFile
        }
        return File("D:/code/fish-anchor")
    }

    @Test
    fun parseQuickPairingInput_supportsTriadUrlAndBareToken() {
        val triad = TailscaleBridgeProtocol.parseQuickPairingInput(
            "主机: laptop-hanac4q6.tailc51dda.ts.net\n端口: 443\nToken: abc_SECRET_token_12345",
        )
        assertTrue(triad.matchedTriadOrUrl)
        assertEquals("laptop-hanac4q6.tailc51dda.ts.net", triad.host)
        assertEquals(443, triad.port)
        assertEquals("abc_SECRET_token_12345", triad.token)

        val fullUrl = TailscaleBridgeProtocol.parseQuickPairingInput(
            "https://laptop-hanac4q6.tailc51dda.ts.net/ui/xyz_token_value_9988",
        )
        assertTrue(fullUrl.matchedTriadOrUrl)
        assertEquals("laptop-hanac4q6.tailc51dda.ts.net", fullUrl.host)
        assertEquals(443, fullUrl.port)
        assertEquals("xyz_token_value_9988", fullUrl.token)

        val bare = TailscaleBridgeProtocol.parseQuickPairingInput(
            "plain_token_only_67890",
            fallbackHost = "100.77.226.124",
            fallbackPort = 8765,
        )
        assertFalse(bare.matchedTriadOrUrl)
        assertEquals("100.77.226.124", bare.host)
        assertEquals(8765, bare.port)
        assertEquals("plain_token_only_67890", bare.token)
    }

    @Test
    fun acousticBridge_returnsFineGrainedSkipCodesAndOkCode() {
        val base = AcousticGateInput(
            enabled = true,
            screenInteractive = true,
            keyguardLocked = false,
            liveHardwareOnline = true,
            headsetConnected = false,
            inPhoneCall = false,
            mediaVolumeZero = false,
            nowMs = 1_800_000_000_000L,
            lastGlobalSpeakMs = 0L,
            lastSameKindSpeakMs = 0L,
            kind = AcousticCueKind.SLICE_DUE_VERIFY,
            focusAnchor = "资料分析P14前5题",
            indoorOnly = true,
            wifiConnected = true,
        )
        val ok = AcousticLiveBridgeEngine.evaluate(base)
        assertTrue(ok.allowSpeak)
        assertEquals("acoustic_speak_ok", ok.skipCode)

        assertEquals("acoustic_skip_headset", AcousticLiveBridgeEngine.evaluate(base.copy(headsetConnected = true)).skipCode)
        assertEquals("acoustic_skip_live_offline", AcousticLiveBridgeEngine.evaluate(base.copy(liveHardwareOnline = false)).skipCode)
        assertEquals("acoustic_skip_wifi", AcousticLiveBridgeEngine.evaluate(base.copy(wifiConnected = false)).skipCode)
        assertEquals("acoustic_skip_in_call", AcousticLiveBridgeEngine.evaluate(base.copy(inPhoneCall = true)).skipCode)
        assertEquals("acoustic_skip_vol0", AcousticLiveBridgeEngine.evaluate(base.copy(mediaVolumeZero = true)).skipCode)
    }

    @Test
    fun v211ResumeSyncPreSilenceAndOfflineAssets_wiredProperly() {
        val root = resolveProjectRoot()
        val mainKt = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui/MainActivity.kt").readText(Charsets.UTF_8)
        assertTrue(mainKt.contains("syncIfStaleOnResume"))
        assertTrue(mainKt.contains("parseQuickPairingInput"))

        val sanctuaryKt = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/ui/FocusSanctuaryActivity.kt").readText(Charsets.UTF_8)
        assertTrue(sanctuaryKt.contains("syncIfStaleOnResume"))

        val speakerKt = File(root, "app/src/main/java/io/github/ccch1mneyyy/dsh_app/fish/anchor/service/YumaoVoiceSpeaker.kt").readText(Charsets.UTF_8)
        assertTrue(speakerKt.contains("playSilentUtterance"))
        assertTrue(speakerKt.contains("verdict.skipCode"))

        for (rel in listOf(
            "app/src/main/assets/cockpit/index.html",
            "app/src/main/assets/sanctuary/index.html",
            "app/src/main/assets/aicoach/index.html",
        )) {
            val html = File(root, rel).readText(Charsets.UTF_8)
            assertFalse("No external http:// CDN in $rel", html.contains("http://"))
            assertFalse("No external https:// CDN in $rel", html.contains("https://"))
        }
    }
}
