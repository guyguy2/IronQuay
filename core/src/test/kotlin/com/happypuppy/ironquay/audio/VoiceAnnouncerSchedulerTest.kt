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
    fun allTenExpectedVoiceAssetsAreRegistered() {
        val names = VoiceCallout.entries.map { it.name }.toSet()
        assertEquals(
            setOf(
                "READY",
                "PLACE_CANNONS",
                "OPEN_FIRE",
                "CEASEFIRE",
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
}
