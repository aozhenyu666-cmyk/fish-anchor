package io.github.ccch1mneyyy.dsh_app.fish.anchor

import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FeaturePushDeck
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.FeaturePushStage
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PushContext
import io.github.ccch1mneyyy.dsh_app.fish.anchor.core.PushDestinationType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V77FeaturePushDeckTest {

    @Test
    fun `morning first unlock pushes Focus Launchpad and evening pushes Settlement stage`() {
        val morning = FeaturePushDeck.selectNextPush(
            PushContext(
                hourOfDay = 8,
                todayCoreMin = 0,
                todayGreyMin = 0,
                geminiTodayMin = 0,
                breakBankMin = 0,
                hasUrgentRealTask24h = false,
                morningKickoffDoneToday = false,
                eveningSettledToday = false,
                recentHistoryKeys = emptyList(),
                rollSeed = 1,
            ),
        )
        assertEquals(PushDestinationType.FEATURE_STAGE, morning.type)
        assertEquals(FeaturePushStage.FOCUS_LAUNCHPAD, morning.featureStage)

        val evening = FeaturePushDeck.selectNextPush(
            PushContext(
                hourOfDay = 21,
                todayCoreMin = 95,
                todayGreyMin = 20,
                geminiTodayMin = 10,
                breakBankMin = 15,
                hasUrgentRealTask24h = false,
                morningKickoffDoneToday = true,
                eveningSettledToday = false,
                recentHistoryKeys = emptyList(),
                rollSeed = 5,
            ),
        )
        assertEquals(PushDestinationType.FEATURE_STAGE, evening.type)
        assertEquals(FeaturePushStage.EVENING_SETTLEMENT, evening.featureStage)
    }

    @Test
    fun `anti-repeat history prevents back-to-back duplicates and covers both feature stages and cognitive cards`() {
        val history = ArrayList<String>()
        val typesSeen = HashSet<PushDestinationType>()
        for (i in 0 until 10) {
            val dec = FeaturePushDeck.selectNextPush(
                PushContext(
                    hourOfDay = 15,
                    todayCoreMin = 45,
                    todayGreyMin = 15,
                    geminiTodayMin = 10,
                    breakBankMin = 10,
                    hasUrgentRealTask24h = false,
                    morningKickoffDoneToday = true,
                    eveningSettledToday = false,
                    recentHistoryKeys = history.toList(),
                    rollSeed = i,
                ),
            )
            if (history.isNotEmpty()) {
                assertNotEquals(history.last(), dec.historyKey)
            }
            history.add(dec.historyKey)
            typesSeen.add(dec.type)
        }
        assertTrue(typesSeen.contains(PushDestinationType.FEATURE_STAGE))
        assertTrue(typesSeen.contains(PushDestinationType.COGNITIVE_CARD))
        assertTrue(history.distinct().size >= 5)
    }

    @Test
    fun `context weights surface Gemini Voice stage, Rhythm Studio, and Break Bank Vault`() {
        val geminiPick = FeaturePushDeck.selectNextPush(
            PushContext(
                hourOfDay = 14,
                todayCoreMin = 40,
                todayGreyMin = 5,
                geminiTodayMin = 0,
                breakBankMin = 0,
                hasUrgentRealTask24h = false,
                morningKickoffDoneToday = true,
                eveningSettledToday = false,
                recentHistoryKeys = emptyList(),
                rollSeed = 2,
            ),
        )
        assertEquals(FeaturePushStage.GEMINI_VOICE_STAGE, geminiPick.featureStage)

        val rhythmPick = FeaturePushDeck.selectNextPush(
            PushContext(
                hourOfDay = 16,
                todayCoreMin = 30,
                todayGreyMin = 30,
                geminiTodayMin = 12,
                breakBankMin = 5,
                hasUrgentRealTask24h = false,
                morningKickoffDoneToday = true,
                eveningSettledToday = false,
                recentHistoryKeys = emptyList(),
                rollSeed = 1,
            ),
        )
        assertEquals(FeaturePushStage.USAGE_RHYTHM_STUDIO, rhythmPick.featureStage)

        val vaultPick = FeaturePushDeck.selectNextPush(
            PushContext(
                hourOfDay = 17,
                todayCoreMin = 60,
                todayGreyMin = 5,
                geminiTodayMin = 15,
                breakBankMin = 20,
                hasUrgentRealTask24h = false,
                morningKickoffDoneToday = true,
                eveningSettledToday = false,
                recentHistoryKeys = emptyList(),
                rollSeed = 1,
            ),
        )
        assertEquals(FeaturePushStage.BREAK_BANK_VAULT, vaultPick.featureStage)
    }
}
