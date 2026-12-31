package com.happypuppy.ironquay.audio

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.audio.Music
import com.badlogic.gdx.audio.Sound
import com.badlogic.gdx.math.MathUtils
import com.happypuppy.ironquay.HapticDriver
import com.happypuppy.ironquay.HapticKind
import com.happypuppy.ironquay.NoOpHapticDriver
import com.happypuppy.ironquay.sim.HarborPhase
import com.happypuppy.ironquay.sim.IronQuaySettings
import com.happypuppy.ironquay.sim.Side
import com.happypuppy.ironquay.sim.SimAudioEvent
import com.happypuppy.ironquay.sim.Tuning

/**
 * Cooldown-throttled cartoon-brass audio controller for Iron Quay.
 *
 * Uses peak-normalized 16-bit mono PCM `.wav` assets (`22050 Hz`), zero-allocation array lookups,
 * subtle pitch variation, stereo world-X panning, dynamic music ducking on heavy impacts, clean
 * pause/resume lifecycle handling, and guaranteed `dispose()`.
 */
class IronQuayAudioController(
    private val hapticDriver: HapticDriver = NoOpHapticDriver,
) {
    enum class SfxKey(val path: String, val defaultCooldownNs: Long = DEFAULT_SFX_COOLDOWN_NS) {
        MORTAR_THUMP("sfx/mortar_thump.wav", 65_000_000L),
        CANNON_SNAP("sfx/cannon_snap.wav", 55_000_000L),
        SHELL_IMPACT("sfx/shell_impact.wav", 60_000_000L),
        FLAK_POP("sfx/flak_pop.wav", 60_000_000L),
        SHIELD_PING("sfx/shield_ping.wav", 70_000_000L),
        SHIELD_BREAK("sfx/shield_break.wav", 120_000_000L),
        BUILD_HAMMER("sfx/build_hammer.wav", 70_000_000L),
        MODULE_READY("sfx/module_ready.wav", 80_000_000L),
        UPGRADE_READY("sfx/upgrade_ready.wav", 120_000_000L),
        REPAIR_RATCHET("sfx/repair_ratchet.wav", 140_000_000L),
        SALVO_HORN("sfx/salvo_horn.wav", 250_000_000L),
        SALVO_VOLLEY("sfx/salvo_volley.wav", 200_000_000L),
        CORE_BREACH("sfx/core_breach.wav", 160_000_000L),
        MODULE_SCRAP("sfx/module_scrap.wav", 70_000_000L),
        OVERDRIVE_HORN("sfx/overdrive_horn.wav", 500_000_000L),
        VICTORY_FANFARE("sfx/victory_fanfare.wav", 500_000_000L),
        DEFEAT_THUD("sfx/defeat_thud.wav", 500_000_000L),
        STAR_1("sfx/star_1.wav", 90_000_000L),
        STAR_2("sfx/star_2.wav", 90_000_000L),
        STAR_3("sfx/star_3.wav", 90_000_000L),
        UNLOCK_FANFARE("sfx/unlock_fanfare.wav", 300_000_000L),
        UI_CLICK("sfx/ui_click.wav", 45_000_000L),
    }

    var sfxEnabled: Boolean = true
        private set
    var musicEnabled: Boolean = true
        private set
    var hapticsEnabled: Boolean = true
        private set

    private val sounds = arrayOfNulls<Sound>(SfxKey.entries.size)
    private val lastPlayTimeNs = LongArray(SfxKey.entries.size)
    private var skirmishMusic: Music? = null
    private var musicDuckFactor: Float = 1.0f
    private var musicPausedForLifecycle: Boolean = false
    private var disposed: Boolean = false

    init {
        for (key in SfxKey.entries) {
            val file = Gdx.files.internal(key.path)
            if (file.exists()) {
                sounds[key.ordinal] = Gdx.audio.newSound(file)
            }
        }
        val musicFile = Gdx.files.internal(SKIRMISH_MUSIC_PATH)
        if (musicFile.exists()) {
            skirmishMusic = Gdx.audio.newMusic(musicFile).apply {
                isLooping = true
                volume = BASE_MUSIC_VOLUME
            }
        }
    }

    fun applySettings(settings: IronQuaySettings) {
        sfxEnabled = settings.sfxEnabled
        musicEnabled = settings.musicEnabled
        hapticsEnabled = settings.hapticsEnabled
        if (!sfxEnabled) stopAllSounds()
        if (!musicEnabled) stopMusic()
    }

    fun playUiClick() {
        playSfx(SfxKey.UI_CLICK, volume = 0.72f, pan = 0f, pitchJitter = 0.03f)
        triggerHaptic(HapticKind.UI_TAP)
    }

    fun updateMusic(phase: HarborPhase, dt: Float) {
        if (disposed) return
        if (!musicEnabled || musicPausedForLifecycle) {
            pauseMusicIfPlaying()
            return
        }

        if (musicDuckFactor < 1.0f) {
            musicDuckFactor = (musicDuckFactor + dt * DUCK_RECOVERY_PER_SEC).coerceAtMost(1.0f)
        }

        val music = skirmishMusic ?: return
        when (phase) {
            HarborPhase.BATTLE, HarborPhase.REPAIR,
            HarborPhase.ARM, HarborPhase.SELECT_KEEP -> {
                music.volume = BASE_MUSIC_VOLUME * musicDuckFactor
                if (!music.isPlaying) music.play()
            }
            HarborPhase.TITLE -> {
                music.volume = MENU_MUSIC_VOLUME * musicDuckFactor
                if (!music.isPlaying) music.play()
            }
            HarborPhase.PAUSED -> {
                if (music.isPlaying) music.pause()
            }
            HarborPhase.VICTORY, HarborPhase.OVERRUN -> {
                if (music.isPlaying) music.stop()
            }
        }
    }

    fun handleCue(event: SimAudioEvent, side: Side, worldX: Float) {
        if (disposed) return
        val pan = worldXToPan(worldX)
        val isPlayer = side == Side.PLAYER
        val sideGain = if (isPlayer) 1.0f else ENEMY_SIDE_GAIN
        when (event) {
            SimAudioEvent.CANNON_FIRE -> {
                playSfx(SfxKey.CANNON_SNAP, volume = 0.88f * sideGain, pan = pan, pitchJitter = 0.05f)
                if (isPlayer) triggerHaptic(HapticKind.CANNON_FIRE)
            }
            SimAudioEvent.MORTAR_FIRE -> {
                playSfx(SfxKey.MORTAR_THUMP, volume = 0.90f * sideGain, pan = pan, pitchJitter = 0.06f)
            }
            SimAudioEvent.SHELL_IMPACT -> {
                playSfx(SfxKey.SHELL_IMPACT, volume = 0.92f, pan = pan, pitchJitter = 0.07f)
            }
            SimAudioEvent.SHIELD_BLOCK -> {
                playSfx(SfxKey.SHIELD_PING, volume = 0.84f, pan = pan, pitchJitter = 0.06f)
            }
            SimAudioEvent.SHIELD_BREAK -> {
                playSfx(SfxKey.SHIELD_BREAK, volume = 0.95f, pan = pan, pitchJitter = 0.04f)
                duckMusic(0.55f)
                triggerHaptic(HapticKind.SHIP_SUNK)
            }
            SimAudioEvent.FLAK_INTERCEPT -> {
                playSfx(SfxKey.FLAK_POP, volume = 0.86f * sideGain, pan = pan, pitchJitter = 0.08f)
            }
            SimAudioEvent.WALL_PLACE -> {
                playSfx(SfxKey.BUILD_HAMMER, volume = 0.84f, pan = pan, pitchJitter = 0.05f)
                triggerHaptic(HapticKind.PIECE_SNAP)
            }
            SimAudioEvent.WALL_ENCLOSED -> {
                playSfx(SfxKey.MODULE_READY, volume = 0.90f, pan = pan, pitchJitter = 0.02f)
                triggerHaptic(HapticKind.WALL_ENCLOSED)
            }
            SimAudioEvent.BREACH_ALARM -> {
                playSfx(SfxKey.CORE_BREACH, volume = 0.96f, pan = pan, pitchJitter = 0.04f)
                duckMusic(0.45f)
                triggerHaptic(HapticKind.BREACH_ALARM)
            }
            SimAudioEvent.SALVO_HORN -> {
                playSfx(SfxKey.SALVO_HORN, volume = 0.90f, pan = pan * 0.5f, pitchJitter = 0.02f)
                duckMusic(0.55f)
            }
            SimAudioEvent.WALL_SCRAP -> {
                playSfx(SfxKey.MODULE_SCRAP, volume = 0.78f, pan = pan, pitchJitter = 0.04f)
                triggerHaptic(HapticKind.UI_TAP)
            }
            SimAudioEvent.WAVE_START -> {
                playSfx(SfxKey.OVERDRIVE_HORN, volume = 0.92f, pan = 0f, pitchJitter = 0f)
                duckMusic(0.48f)
            }
            SimAudioEvent.VICTORY -> {
                stopMusic()
                playSfx(SfxKey.VICTORY_FANFARE, volume = 0.92f, pan = 0f, pitchJitter = 0f)
                triggerHaptic(HapticKind.MATCH_OVER)
            }
            SimAudioEvent.DEFEAT -> {
                stopMusic()
                playSfx(SfxKey.DEFEAT_THUD, volume = 0.88f, pan = 0f, pitchJitter = 0f)
                triggerHaptic(HapticKind.MATCH_OVER)
            }
        }
    }

    fun onPause() {
        musicPausedForLifecycle = true
        stopAllSounds()
        pauseMusicIfPlaying()
    }

    fun onResume() {
        musicPausedForLifecycle = false
    }

    fun stopAllSounds() {
        for (i in sounds.indices) {
            sounds[i]?.stop()
        }
    }

    fun stopMusic() {
        musicDuckFactor = 1.0f
        skirmishMusic?.let { m ->
            if (m.isPlaying) m.stop()
        }
    }

    private fun pauseMusicIfPlaying() {
        skirmishMusic?.let { m ->
            if (m.isPlaying) m.pause()
        }
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        stopAllSounds()
        stopMusic()
        for (i in sounds.indices) {
            sounds[i]?.dispose()
            sounds[i] = null
        }
        skirmishMusic?.dispose()
        skirmishMusic = null
    }

    private fun playSfx(key: SfxKey, volume: Float, pan: Float, pitchJitter: Float) {
        if (!sfxEnabled || disposed) return
        val idx = key.ordinal
        val sound = sounds[idx] ?: return
        val now = System.nanoTime()
        if (now - lastPlayTimeNs[idx] < key.defaultCooldownNs) return
        lastPlayTimeNs[idx] = now
        val pitch = if (pitchJitter > 0f) MathUtils.random(1f - pitchJitter, 1f + pitchJitter) else 1f
        sound.play(volume, pitch, pan)
    }

    private fun duckMusic(factor: Float) {
        if (factor < musicDuckFactor) {
            musicDuckFactor = factor
            skirmishMusic?.let { m ->
                if (m.isPlaying) m.volume = BASE_MUSIC_VOLUME * musicDuckFactor
            }
        }
    }

    private fun worldXToPan(worldX: Float): Float =
        ((worldX / Tuning.PLAYFIELD_WIDTH) * 2f - 1f).coerceIn(-0.65f, 0.65f)

    private fun triggerHaptic(kind: HapticKind) {
        if (hapticsEnabled) {
            hapticDriver.trigger(kind)
        }
    }

    companion object {
        const val SKIRMISH_MUSIC_PATH = "music/skirmish_loop.wav"
        private const val BASE_MUSIC_VOLUME = 0.38f
        private const val MENU_MUSIC_VOLUME = 0.24f
        private const val ENEMY_SIDE_GAIN = 0.82f
        private const val DUCK_RECOVERY_PER_SEC = 0.85f
        private const val DEFAULT_SFX_COOLDOWN_NS = 55_000_000L
    }
}
