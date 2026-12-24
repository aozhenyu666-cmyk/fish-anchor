package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.Agent2ApiConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.BackupApiConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ObsidianSyncConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RuntimePolicyConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextDb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimePolicyUnlockTest {
    @Test
    fun agent2ApiBackupAndObsidianPersistAcrossRoundTrip() {
        val cfg = RuntimePolicyConfig(
            gmailForwardingEnabled = true,
            choreSlotMinute = 18 * 60,
            liveDropThresholdSec = 30,
            hybridResearchMin = 6,
            homeWifiSsid = "Home-5G",
            nightCurfewEnabled = true,
            agent2Api = Agent2ApiConfig(
                baseUrl = "http://100.64.0.10:3065/v1/",
                modelsChain = listOf("GLM-5.4", "glm-5.3", "glm-5.2", "glm-5.3-flash", "gemini-3-flash"),
                activeModel = "GLM-5.4",
                connectTimeoutSec = 4,
                readTimeoutSec = 8,
                pcHubBaseUrl = "http://100.64.0.10:8765/",
                pcVaultBriefEnabled = true,
                pcSyncEnabled = true,
                deepTutorUrl = "http://100.64.0.10:8765/dt-web/",
            ),
            backupApi = BackupApiConfig(
                enabled = true,
                baseUrl = "https://api.deepseek.com/v1/",
                model = "deepseek-chat",
            ),
            obsidianSync = ObsidianSyncConfig(
                enabled = true,
                inboxFolder = "/Yumao_Inbox/",
                autoWriteOnPass = true,
            ),
        )
        val norm = cfg.normalized()
        val rt = RuntimePolicyConfig.fromJson(norm.toJson())

        assertTrue(rt.gmailForwardingEnabled)
        assertEquals(18 * 60, rt.choreSlotMinute)
        assertEquals(30, rt.liveDropThresholdSec)
        assertEquals(6, rt.hybridResearchMin)
        assertEquals("Home-5G", rt.homeWifiSsid)
        assertEquals("http://100.64.0.10:3065/v1", rt.agent2Api.baseUrl)
        assertEquals(listOf("glm-5.4", "glm-5.3", "glm-5.2"), rt.agent2Api.modelsChain)
        assertEquals("glm-5.4", rt.agent2Api.activeModel)
        assertTrue(rt.agent2Api.readTimeoutSec >= 20)
        assertEquals("http://100.64.0.10:8765", rt.agent2Api.pcHubBaseUrl)
        assertTrue(rt.agent2Api.pcVaultBriefEnabled)
        assertTrue(rt.agent2Api.pcSyncEnabled)
        assertTrue(rt.backupApi.enabled)
        assertEquals("https://api.deepseek.com/v1", rt.backupApi.baseUrl)
        assertEquals("Yumao_Inbox", rt.obsidianSync.inboxFolder)
    }

    @Test
    fun liveDropThresholdSnapsOnlyTo15Or30() {
        assertEquals(15, RuntimePolicyConfig(liveDropThresholdSec = 10).normalized().liveDropThresholdSec)
        assertEquals(15, RuntimePolicyConfig(liveDropThresholdSec = 24).normalized().liveDropThresholdSec)
        assertEquals(30, RuntimePolicyConfig(liveDropThresholdSec = 25).normalized().liveDropThresholdSec)
        assertEquals(30, RuntimePolicyConfig(liveDropThresholdSec = 90).normalized().liveDropThresholdSec)
        val json = RuntimePolicyConfig().toJson()
        assertFalse(json.contains("externalIngest"))
    }

    @Test
    fun nextDbDdlKeepsFourTablesV2ColumnsAndTriggers() {
        val db = NextDb::class.java
        val matters = db.getField("SQL_CREATE_MATTERS").get(null) as String
        val frags = db.getField("SQL_CREATE_FRAGMENTS").get(null) as String
        val slot = db.getField("SQL_CREATE_ACTIVE_SLOT").get(null) as String
        val pp = db.getField("SQL_CREATE_PINGPONG").get(null) as String
        val trg = db.getField("SQL_TRG_MAINLINE_INSERT").get(null) as String
        assertEquals(4, db.getField("DB_VERSION").getInt(null))
        assertTrue(frags.contains("diary_entry"))
        assertTrue(frags.contains("micro_ping"))
        assertTrue(frags.contains("auto_capture"))
        assertTrue(frags.contains("parking_lot"))
        assertTrue(frags.contains("schedule_log"))
        assertTrue(slot.contains("BETWEEN 2 AND 60"))
        assertTrue(matters.contains("weekly_quota_pct <= 15"))
        assertTrue(matters.contains("fail_streak"))
        assertTrue(matters.contains("dossier_json"))
        assertTrue(frags.contains("REFERENCES matters(id)"))
        assertTrue(frags.contains("interval_days"))
        assertTrue(frags.contains("obsidian_path"))
        assertTrue(slot.contains("retry_count BETWEEN 0 AND 1"))
        assertTrue(slot.contains("posture_mode"))
        assertTrue(slot.contains("tier_kind"))
        assertTrue(slot.contains("end_bookmark"))
        assertTrue(pp.contains("session_id"))
        assertTrue(pp.contains("is_collapsed"))
        assertTrue(trg.contains("MAINLINE_CAP_EXCEEDED"))
    }
}
