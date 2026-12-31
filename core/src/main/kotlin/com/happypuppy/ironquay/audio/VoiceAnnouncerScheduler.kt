package com.happypuppy.ironquay.audio

/**
 * Pure-Kotlin priority & cooldown scheduler for Iron Quay's original arcade announcer voice
 * callouts. Ensures voices never overlap, enforces per-event cooldowns, sequences paired phase
 * transitions (e.g., `CEASEFIRE` / `WAVE_CLEAR` -> `REBUILD`), and supports instant preemption
 * on `VICTORY` / `OVERRUN`, mute, and lifecycle pause.
 *
 * Zero `android.*` or `com.badlogic.gdx.*` imports.
 */
enum class VoicePriority {
    EVENT,
    PHASE,
    CRITICAL,
}

enum class VoiceCallout(
    val path: String,
    val priority: VoicePriority,
    val cooldownSec: Float,
) {
    READY("voice/voice_ready.wav", VoicePriority.PHASE, 0.8f),
    PLACE_CANNONS("voice/voice_place_cannons.wav", VoicePriority.PHASE, 0.8f),
    PLACE_YOUR_CANNONS("voice/voice_place_your_cannons.wav", VoicePriority.PHASE, 0.8f),
    OPEN_FIRE("voice/voice_open_fire.wav", VoicePriority.PHASE, 0.8f),
    READY_AIM_FIRE("voice/voice_ready_aim_fire.wav", VoicePriority.PHASE, 0.8f),
    CEASEFIRE("voice/voice_ceasefire.wav", VoicePriority.PHASE, 0.8f),
    CEASE_FIRE("voice/voice_cease_fire.wav", VoicePriority.PHASE, 0.8f),
    REBUILD("voice/voice_rebuild.wav", VoicePriority.PHASE, 0.8f),
    HARBOR_SEALED("voice/voice_harbor_sealed.wav", VoicePriority.EVENT, 3.0f),
    WAVE_CLEAR("voice/voice_wave_clear.wav", VoicePriority.PHASE, 0.8f),
    BREACH("voice/voice_breach.wav", VoicePriority.EVENT, 4.5f),
    VICTORY("voice/voice_victory.wav", VoicePriority.CRITICAL, 0.5f),
    OVERRUN("voice/voice_overrun.wav", VoicePriority.CRITICAL, 0.5f),
}

class VoiceAnnouncerScheduler(
    private val durationsSec: FloatArray = FloatArray(VoiceCallout.entries.size) { DEFAULT_CLIP_DURATION_SEC },
    private val onPlay: (VoiceCallout) -> Unit = {},
    private val onStop: (VoiceCallout) -> Unit = {},
) {
    var enabled: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            if (!value) {
                stopAndClear()
            }
        }

    var activeVoice: VoiceCallout? = null
        private set
    var pendingVoice: VoiceCallout? = null
        private set
    var activeRemainingSec: Float = 0f
        private set

    val isVoicePlaying: Boolean get() = activeVoice != null

    private var clockSec: Float = 0f
    private val lastPlayedAtSec = FloatArray(VoiceCallout.entries.size) { -999f }

    fun setDurationSec(callout: VoiceCallout, seconds: Float) {
        durationsSec[callout.ordinal] = seconds.coerceIn(0.15f, 5.0f)
    }

    /**
     * Attempts to play [callout]. Returns `true` if started immediately, `false` if suppressed
     * by mute/cooldown/priority or queued behind an active phase announcement.
     */
    fun request(
        callout: VoiceCallout,
        allowQueueAfterActivePhase: Boolean = false,
    ): Boolean {
        if (!enabled) return false
        val idx = callout.ordinal
        if (clockSec - lastPlayedAtSec[idx] < callout.cooldownSec) {
            return false
        }

        val current = activeVoice
        if (current == null) {
            startNow(callout)
            return true
        }

        when (callout.priority) {
            VoicePriority.CRITICAL -> {
                onStop(current)
                pendingVoice = null
                startNow(callout)
                return true
            }

            VoicePriority.PHASE -> {
                if (allowQueueAfterActivePhase && current.priority == VoicePriority.PHASE) {
                    pendingVoice = callout
                    return false
                }
                if (current.priority == VoicePriority.CRITICAL) {
                    return false
                }
                onStop(current)
                pendingVoice = null
                startNow(callout)
                return true
            }

            VoicePriority.EVENT -> {
                return false
            }
        }
    }

    fun update(dt: Float) {
        if (dt <= 0f || !dt.isFinite()) return
        clockSec += dt
        val current = activeVoice ?: return
        activeRemainingSec -= dt
        if (activeRemainingSec > 0f) return

        activeVoice = null
        activeRemainingSec = 0f
        val next = pendingVoice
        pendingVoice = null
        if (next != null && enabled) {
            startNow(next)
        }
        // Keep current reference unused-free for clarity.
        @Suppress("UNUSED_EXPRESSION")
        current
    }

    fun stopAndClear() {
        val current = activeVoice
        activeVoice = null
        activeRemainingSec = 0f
        pendingVoice = null
        if (current != null) {
            onStop(current)
        }
    }

    private fun startNow(callout: VoiceCallout) {
        activeVoice = callout
        activeRemainingSec = durationsSec[callout.ordinal] + BREATH_GAP_SEC
        lastPlayedAtSec[callout.ordinal] = clockSec
        onPlay(callout)
    }

    companion object {
        const val DEFAULT_CLIP_DURATION_SEC: Float = 0.95f
        const val BREATH_GAP_SEC: Float = 0.16f

        /**
         * Selects the ARM-phase callout for [wave], opening Wave 1 (and odd waves) with the
         * classic arcade phrasing and rotating with Iron Quay's existing phrasing on even waves.
         */
        fun selectArmCallout(wave: Int): VoiceCallout =
            if (wave.coerceAtLeast(1) % 2 == 1) VoiceCallout.PLACE_YOUR_CANNONS else VoiceCallout.PLACE_CANNONS

        /**
         * Selects the BATTLE-start callout for [wave], opening Wave 1 (and odd waves) with the
         * classic arcade phrasing and rotating with Iron Quay's existing phrasing on even waves.
         */
        fun selectBattleStartCallout(wave: Int): VoiceCallout =
            if (wave.coerceAtLeast(1) % 2 == 1) VoiceCallout.READY_AIM_FIRE else VoiceCallout.OPEN_FIRE

        /**
         * Selects the timer-expiry ceasefire callout for [wave], alternating between the crisp
         * two-word classic cadence on odd waves and the tighter single-word cadence on even waves.
         */
        fun selectCeasefireCallout(wave: Int): VoiceCallout =
            if (wave.coerceAtLeast(1) % 2 == 1) VoiceCallout.CEASE_FIRE else VoiceCallout.CEASEFIRE
    }
}
