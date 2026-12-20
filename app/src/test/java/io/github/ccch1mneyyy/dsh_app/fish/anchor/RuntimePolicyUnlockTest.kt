package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.ExternalIngestConfig
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.RuntimePolicyConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimePolicyUnlockTest {
    @Test
    fun gmailForwardingAndExternalIngestPersistWithoutHardLock() {
        val cfg = RuntimePolicyConfig(
            gmailForwardingEnabled = true,
            choreSlotMinute = 18 * 60,
            externalIngest = ExternalIngestConfig(
                enabled = true,
                gmailForwardingEnabled = true,
                providerPreset = "agent_reach",
                baseUrl = "https://agent-r.example.local",
                syncEndpoint = "/api/v1/feed",
                httpMethod = "POST",
                authType = "API_KEY_HEADER",
                authHeaderName = "X-Agent-Key",
                pollIntervalMin = 15,
                rateLimitPerHour = 60,
            ),
        )
        val normalized = cfg.normalized()
        assertTrue(normalized.gmailForwardingEnabled)
        assertTrue(normalized.externalIngest.gmailForwardingEnabled)

        val roundTrip = RuntimePolicyConfig.fromJson(normalized.toJson())
        assertTrue(roundTrip.gmailForwardingEnabled)
        assertTrue(roundTrip.externalIngest.enabled)
        assertTrue(roundTrip.externalIngest.gmailForwardingEnabled)
        assertEquals("https://agent-r.example.local", roundTrip.externalIngest.baseUrl)
        assertEquals("POST", roundTrip.externalIngest.httpMethod)
        assertEquals("API_KEY_HEADER", roundTrip.externalIngest.authType)
        assertEquals(15, roundTrip.externalIngest.pollIntervalMin)
        assertEquals(18 * 60, roundTrip.choreSlotMinute)
    }

    @Test
    fun externalIngestDefaultsAndNormalization() {
        val bad = ExternalIngestConfig(
            httpMethod = "DELETE",
            authType = "weird",
            pollIntervalMin = -10,
            rateLimitPerHour = 9999,
            backoffSec = 1,
        ).normalized()
        assertEquals("GET", bad.httpMethod)
        assertEquals("BEARER", bad.authType)
        assertEquals(0, bad.pollIntervalMin)
        assertEquals(300, bad.rateLimitPerHour)
        assertEquals(5, bad.backoffSec)
    }

    @Test
    fun nextDbDdlContainsFourTablesAndMainlineTriggers() {
        val db = io.github.ccch1mneyyy.dsh_app.fish.anchor.data.NextDb::class.java
        val matters = db.getField("SQL_CREATE_MATTERS").get(null) as String
        val frags = db.getField("SQL_CREATE_FRAGMENTS").get(null) as String
        val slot = db.getField("SQL_CREATE_ACTIVE_SLOT").get(null) as String
        val pp = db.getField("SQL_CREATE_PINGPONG").get(null) as String
        val trg = db.getField("SQL_TRG_MAINLINE_INSERT").get(null) as String
        assertTrue(matters.contains("weekly_quota_pct <= 15"))
        assertTrue(frags.contains("REFERENCES matters(id)"))
        assertTrue(slot.contains("retry_count BETWEEN 0 AND 1"))
        assertTrue(pp.contains("pingpong_threads"))
        assertTrue(trg.contains("MAINLINE_CAP_EXCEEDED"))
    }
}
