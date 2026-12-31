package com.happypuppy.ironquay.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceAnnouncerSchedulerTest {

    private fun newScheduler(
        played: MutableList<VoiceCallout>,
        stopped: MutableList<VoiceCallout>,
        durationSec: Float = 0.8f,
    ): VoiceAnnouncerScheduler {
        val durations = FloatArray(VoiceCallout.entries.size) { durationSec }
        return VoiceAnnouncerScheduler(
            durationsSec = durations,
            onPlay = { played.add(it) },
            onStop = { stopped.add(it) },
        )
    }

    @Test
    fun queuesRebuildAfterCeasefireWithoutOverlapping() {
        val played = mutableListOf<VoiceCallout>()
        val stopped = mutableListOf<VoiceCallout>()
        val scheduler = newScheduler(played, stopped, durationSec = 0.8f)

        assertTrue(scheduler.request(VoiceCallout.CEASEFIRE))
        assertFalse(scheduler.request(VoiceCallout.REBUILD, allowQueueAfterActivePhase = true))

        assertEquals(listOf(VoiceCallout.CEASEFIRE), played)
        assertTrue(stopped.isEmpty())
        assertEquals(VoiceCallout.CEASEFIRE, scheduler.activeVoice)
        assertEquals(VoiceCallout.REBUILD, scheduler.pendingVoice)

        // Halfway through ceasefire + breath gap: still only ceasefire playing.
        scheduler.update(0.5f)
        assertEquals(listOf(VoiceCallout.CEASEFIRE), played)
        assertTrue(scheduler.isVoicePlaying)

        // After 0.8s + 0.16s breath gap: ceasefire finishes and rebuild begins cleanly.
        scheduler.update(0.5f)
        assertEquals(listOf(VoiceCallout.CEASEFIRE, VoiceCallout.REBUILD), played)
        assertEquals(VoiceCallout.REBUILD, scheduler.activeVoice)
        assertNull(scheduler.pendingVoice)
    }

    @Test
    fun criticalVictoryPreemptsActiveVoiceAndClearsPending() {
        val played = mutableListOf<VoiceCallout>()
        val stopped = mutableListOf<VoiceCallout>()
        val scheduler = newScheduler(played, stopped, durationSec = 1.0f)

        scheduler.request(VoiceCallout.WAVE_CLEAR)
        scheduler.request(VoiceCallout.REBUILD, allowQueueAfterActivePhase = true)
        assertEquals(VoiceCallout.REBUILD, scheduler.pendingVoice)

        assertTrue(scheduler.request(VoiceCallout.VICTORY))
        assertEquals(listOf(VoiceCallout.WAVE_CLEAR), stopped)
        assertEquals(listOf(VoiceCallout.WAVE_CLEAR, VoiceCallout.VICTORY), played)
        assertNull(scheduler.pendingVoice)
        assertEquals(VoiceCallout.VICTORY, scheduler.activeVoice)

        // A lower-priority phase line cannot preempt active VICTORY.
        assertFalse(scheduler.request(VoiceCallout.READY))
        assertEquals(VoiceCallout.VICTORY, scheduler.activeVoice)
    }

    @Test
    fun breachAndHarborSealedRespectCooldownsAndNeverInterruptPhaseVoices() {
        val played = mutableListOf<VoiceCallout>()
        val stopped = mutableListOf<VoiceCallout>()
        val scheduler = newScheduler(played, stopped, durationSec = 0.7f)

        // Phase voice blocks event callout.
        assertTrue(scheduler.request(VoiceCallout.OPEN_FIRE))
        assertFalse(scheduler.request(VoiceCallout.BREACH))
        assertTrue(stopped.isEmpty())

        // Once OPEN_FIRE finishes, BREACH plays once and enforces 4.5s cooldown.
        scheduler.update(1.0f)
        assertFalse(scheduler.isVoicePlaying)
        assertTrue(scheduler.request(VoiceCallout.BREACH))
        scheduler.update(1.5f)
        assertFalse(scheduler.request(VoiceCallout.BREACH))
        scheduler.update(3.1f) // total 4.6s since first BREACH
        assertTrue(scheduler.request(VoiceCallout.BREACH))
        assertEquals(listOf(VoiceCallout.OPEN_FIRE, VoiceCallout.BREACH, VoiceCallout.BREACH), played)

        // HARBOR_SEALED enforces 3.0s cooldown.
        scheduler.update(1.0f)
        assertTrue(scheduler.request(VoiceCallout.HARBOR_SEALED))
        scheduler.update(2.0f)
        assertFalse(scheduler.request(VoiceCallout.HARBOR_SEALED))
        scheduler.update(1.1f)
        assertTrue(scheduler.request(VoiceCallout.HARBOR_SEALED))
    }

    @Test
    fun disablingOrPausingStopsActiveVoiceAndClearsQueue() {
        val played = mutableListOf<VoiceCallout>()
        val stopped = mutableListOf<VoiceCallout>()
        val scheduler = newScheduler(played, stopped, durationSec = 0.8f)

        scheduler.request(VoiceCallout.WAVE_CLEAR)
        scheduler.request(VoiceCallout.REBUILD, allowQueueAfterActivePhase = true)
        scheduler.enabled = false

        assertEquals(listOf(VoiceCallout.WAVE_CLEAR), stopped)
        assertNull(scheduler.activeVoice)
        assertNull(scheduler.pendingVoice)
        assertFalse(scheduler.request(VoiceCallout.OPEN_FIRE))

        scheduler.enabled = true
        assertTrue(scheduler.request(VoiceCallout.READY))
        scheduler.stopAndClear()
        assertEquals(listOf(VoiceCallout.WAVE_CLEAR, VoiceCallout.READY), stopped)
        assertNull(scheduler.activeVoice)
    }

    @Test
    fun allThirteenExpectedVoiceAssetsAreRegistered() {
        val names = VoiceCallout.entries.map { it.name }.toSet()
        assertEquals(
            setOf(
                "READY",
                "PLACE_CANNONS",
                "PLACE_YOUR_CANNONS",
                "OPEN_FIRE",
                "READY_AIM_FIRE",
                "CEASEFIRE",
                "CEASE_FIRE",
                "REBUILD",
                "HARBOR_SEALED",
                "WAVE_CLEAR",
                "BREACH",
                "VICTORY",
                "OVERRUN",
            ),
            names,
        )
    }

    @Test
    fun classicAndOriginalPhrasesRotateDeterministicallyAcrossWavesWithoutOverlap() {
        val played = mutableListOf<VoiceCallout>()
        val stopped = mutableListOf<VoiceCallout>()
        val scheduler = newScheduler(played, stopped, durationSec = 1.0f)

        // Non-positive wave numbers clamp safely to Wave 1 classic phrasing.
        assertEquals(VoiceCallout.PLACE_YOUR_CANNONS, VoiceAnnouncerScheduler.selectArmCallout(0))
        assertEquals(VoiceCallout.READY_AIM_FIRE, VoiceAnnouncerScheduler.selectBattleStartCallout(-2))
        assertEquals(VoiceCallout.CEASE_FIRE, VoiceAnnouncerScheduler.selectCeasefireCallout(0))

        // Simulate full 5-wave loop: ARM -> BATTLE -> CEASEFIRE (+ queued REBUILD)
        for (wave in 1..5) {
            val arm = VoiceAnnouncerScheduler.selectArmCallout(wave)
            assertTrue(scheduler.request(arm))
            assertEquals(arm, scheduler.activeVoice)
            scheduler.update(12.0f)

            val battle = VoiceAnnouncerScheduler.selectBattleStartCallout(wave)
            assertTrue(scheduler.request(battle))
            assertEquals(battle, scheduler.activeVoice)
            scheduler.update(28.0f)

            val ceasefire = VoiceAnnouncerScheduler.selectCeasefireCallout(wave)
            assertTrue(scheduler.request(ceasefire))
            assertFalse(scheduler.request(VoiceCallout.REBUILD, allowQueueAfterActivePhase = true))
            assertEquals(ceasefire, scheduler.activeVoice)
            assertEquals(VoiceCallout.REBUILD, scheduler.pendingVoice)

            // Wait through clip duration + breath gap; REBUILD begins cleanly with zero overlap.
            scheduler.update(1.2f)
            assertEquals(VoiceCallout.REBUILD, scheduler.activeVoice)
            assertNull(scheduler.pendingVoice)
            scheduler.update(14.0f)
        }

        assertEquals(
            listOf(
                VoiceCallout.PLACE_YOUR_CANNONS,
                VoiceCallout.READY_AIM_FIRE,
                VoiceCallout.CEASE_FIRE,
                VoiceCallout.REBUILD,
                VoiceCallout.PLACE_CANNONS,
                VoiceCallout.OPEN_FIRE,
                VoiceCallout.CEASEFIRE,
                VoiceCallout.REBUILD,
                VoiceCallout.PLACE_YOUR_CANNONS,
                VoiceCallout.READY_AIM_FIRE,
                VoiceCallout.CEASE_FIRE,
                VoiceCallout.REBUILD,
                VoiceCallout.PLACE_CANNONS,
                VoiceCallout.OPEN_FIRE,
                VoiceCallout.CEASEFIRE,
                VoiceCallout.REBUILD,
                VoiceCallout.PLACE_YOUR_CANNONS,
                VoiceCallout.READY_AIM_FIRE,
                VoiceCallout.CEASE_FIRE,
                VoiceCallout.REBUILD,
            ),
            played,
        )
        assertTrue("No phase transition should preempt/overlap another when spaced across waves", stopped.isEmpty())
    }

    @Test
    fun classicCalloutsRespectPreemptionCooldownAndMute() {
        val played = mutableListOf<VoiceCallout>()
        val stopped = mutableListOf<VoiceCallout>()
        val scheduler = newScheduler(played, stopped, durationSec = 1.0f)

        // Rapid double-trigger of PLACE_YOUR_CANNONS is blocked by cooldown.
        assertTrue(scheduler.request(VoiceCallout.PLACE_YOUR_CANNONS))
        scheduler.update(0.3f)
        assertFalse(scheduler.request(VoiceCallout.PLACE_YOUR_CANNONS))

        // Critical OVERRUN preempts active CEASE_FIRE and discards queued REBUILD.
        scheduler.update(1.0f)
        assertTrue(scheduler.request(VoiceCallout.CEASE_FIRE))
        assertFalse(scheduler.request(VoiceCallout.REBUILD, allowQueueAfterActivePhase = true))
        assertTrue(scheduler.request(VoiceCallout.OVERRUN))
        assertEquals(listOf(VoiceCallout.CEASE_FIRE), stopped)
        assertNull(scheduler.pendingVoice)
        assertEquals(VoiceCallout.OVERRUN, scheduler.activeVoice)

        // Master mute / disabling voice stops active READY_AIM_FIRE and suppresses new requests.
        scheduler.update(1.2f)
        assertTrue(scheduler.request(VoiceCallout.READY_AIM_FIRE))
        scheduler.enabled = false
        assertEquals(listOf(VoiceCallout.CEASE_FIRE, VoiceCallout.READY_AIM_FIRE), stopped)
        assertNull(scheduler.activeVoice)
        assertFalse(scheduler.request(VoiceCallout.PLACE_YOUR_CANNONS))
    }
}
