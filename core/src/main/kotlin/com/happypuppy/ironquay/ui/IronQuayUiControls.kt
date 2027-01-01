package com.happypuppy.ironquay.ui

import com.happypuppy.ironquay.sim.HarborMapCatalog
import com.happypuppy.ironquay.sim.HarborPhase
import com.happypuppy.ironquay.sim.HarborState
import com.happypuppy.ironquay.sim.IronQuaySettings
import com.happypuppy.ironquay.sim.Tuning

/**
 * 3-tier icon-first UI control hierarchy per HappyPuppyApps UI standards.
 */
enum class ControlTier {
    TIER1_ICON_ONLY,
    TIER2_ICON_LABEL,
    TIER3_TEXT_CTA,
}

/**
 * Active modal overlay state. Only one modal may be active at a time and it strictly isolates input.
 */
enum class ActiveModal {
    NONE,
    PAUSE,
    SETTINGS,
    ABOUT,
    HELP,
    OVERRUN,
    VICTORY,
    CONFIRM_QUIT,
    CONFIRM_RESET,
}

/**
 * Exhaustive registry of interactive UI controls across Title, Top HUD Bar, Contextual Dock, and Modals.
 */
enum class UiControlId {
    // Title screen
    TITLE_PLAY,
    TITLE_MAP_0,
    TITLE_MAP_1,
    TITLE_MAP_2,
    TITLE_MUTE,
    TITLE_SETTINGS,
    TITLE_HELP,
    TITLE_ABOUT,

    // Top HUD bar
    HUD_PAUSE,
    HUD_MUTE,
    HUD_SETTINGS,
    HUD_HELP,

    // Contextual right/left dock
    DOCK_PLACE,
    DOCK_ROTATE,
    DOCK_SKIP,
    DOCK_FIRE,

    // Pause modal
    PAUSE_RESUME,
    PAUSE_RETRY,
    PAUSE_SETTINGS,
    PAUSE_HELP,
    PAUSE_TITLE,

    // Settings modal
    SETTINGS_CLOSE,
    SETTINGS_WALL_MODE,
    SETTINGS_AIM_MODE,
    SETTINGS_DOCK_SIDE,
    SETTINGS_SFX,
    SETTINGS_MUSIC,
    SETTINGS_VOICE,
    SETTINGS_HAPTICS,
    SETTINGS_REDUCED_MOTION,
    SETTINGS_ABOUT,
    SETTINGS_RESET_BEST,

    // Overrun modal
    OVERRUN_RETRY,
    OVERRUN_TITLE,

    // Victory modal
    VICTORY_PLAY_AGAIN,
    VICTORY_TITLE,

    // About modal
    ABOUT_CLOSE_X,
    ABOUT_PRIVACY,
    ABOUT_RATE,
    ABOUT_CLOSE_BTN,

    // Help modal
    HELP_CLOSE_X,
    HELP_GOT_IT,

    // Confirm modal (Quit / Reset)
    CONFIRM_CANCEL,
    CONFIRM_OK,
}

class UiControlSpec(
    val id: UiControlId,
    var tier: ControlTier,
    var contentDescription: String,
    var label: String,
    var rect: HitRect,
    var enabled: Boolean = true,
) {
    fun configure(
        tier: ControlTier,
        contentDescription: String,
        label: String,
        rect: HitRect,
        enabled: Boolean = true,
    ): UiControlSpec {
        this.tier = tier
        this.contentDescription = contentDescription
        this.label = label
        this.rect = rect
        this.enabled = enabled
        return this
    }
}

/**
 * Reusable, zero-allocation pure-Kotlin layout calculator for Iron Quay's fixed single-screen
 * 45-degree harbor (`27x15` oblique diorama fitted inside `800x448u` + `128u` contextual dock
 * + `56u` top HUD bar) and all Title / Modal overlays across both `960x540` and wide notched
 * (`1120x540`) viewports.
 *
 * Zero `android.*` or `com.badlogic.gdx.*` imports.
 */
class HarborViewportLayout {
    var worldW: Float = Tuning.VIRTUAL_WIDTH
        private set
    var worldH: Float = Tuning.VIRTUAL_HEIGHT
        private set
    var leftX: Float = 0f
        private set
    var bottomY: Float = 0f
        private set
    var safeTop: Float = 0f
        private set
    var safeBottom: Float = 0f
        private set
    var safeLeft: Float = 0f
        private set
    var safeRight: Float = 0f
        private set
    var leftHandedDock: Boolean = false
        private set

    var safeLeftX: Float = 0f
        private set
    var safeRightX: Float = Tuning.VIRTUAL_WIDTH
        private set
    var safeBottomY: Float = 0f
        private set
    var safeTopY: Float = Tuning.VIRTUAL_HEIGHT
        private set
    var safeWidth: Float = Tuning.VIRTUAL_WIDTH
        private set
    var safeHeight: Float = Tuning.VIRTUAL_HEIGHT
        private set
    var safeCenterX: Float = Tuning.VIRTUAL_WIDTH * 0.5f
        private set
    var safeCenterY: Float = Tuning.VIRTUAL_HEIGHT * 0.5f
        private set

    var barY: Float = Tuning.VIRTUAL_HEIGHT - Tuning.TOP_BAR_HEIGHT
        private set
    var barH: Float = Tuning.TOP_BAR_HEIGHT
        private set
    var gridX: Float = 10f
        private set
    var gridY: Float = BASE_GRID_Y
        private set
    var dockX: Float = 822f
        private set
    var dockY: Float = BASE_GRID_Y
        private set
    var dockGap: Float = DOCK_GAP_STANDARD
        private set
    var playfieldScale: Float = 1f
        private set

    val playfieldRect: HitRect = HitRect()
    val dockRect: HitRect = HitRect()
    val topBarRect: HitRect = HitRect()
    val topBarInfoRect: HitRect = HitRect()
    val hudWavePillRect: HitRect = HitRect()
    val hudPhaseStripRect: HitRect = HitRect()
    val hudPhaseStep0Rect: HitRect = HitRect()
    val hudPhaseStep1Rect: HitRect = HitRect()
    val hudPhaseStep2Rect: HitRect = HitRect()
    val hudTimerPillRect: HitRect = HitRect()
    val hudCastlesPillRect: HitRect = HitRect()
    val hudScorePillRect: HitRect = HitRect()
    val dockPreviewRect: HitRect = HitRect()
    val modalCardRect: HitRect = HitRect()
    val modalTitleClearRect: HitRect = HitRect()

    // Pre-allocated modal card bounds per ActiveModal.
    private val modalCards: Array<HitRect> = Array(ActiveModal.entries.size) { HitRect() }

    // Pre-allocated HitRect per UiControlId (reused across recompute calls).
    private val controlRects: Array<HitRect> = Array(UiControlId.entries.size) { HitRect() }

    // Pre-allocated UiControlSpec pool indexed by UiControlId (zero allocations in collectActiveControls).
    private val controlSpecs: Array<UiControlSpec> = Array(UiControlId.entries.size) { idx ->
        UiControlSpec(
            id = UiControlId.entries[idx],
            tier = ControlTier.TIER1_ICON_ONLY,
            contentDescription = "",
            label = "",
            rect = controlRects[idx],
            enabled = true,
        )
    }

    private fun specFor(
        id: UiControlId,
        tier: ControlTier,
        contentDescription: String,
        label: String,
        rect: HitRect = rectOf(id),
        enabled: Boolean = true,
    ): UiControlSpec = controlSpecs[id.ordinal].configure(tier, contentDescription, label, rect, enabled)

    // Reusable scratch list for hit-testing when caller does not pass its own scratch buffer.
    private val hitTestScratch: MutableList<UiControlSpec> = ArrayList(16)

    init {
        recompute(
            worldW = Tuning.VIRTUAL_WIDTH,
            worldH = Tuning.VIRTUAL_HEIGHT,
            leftX = 0f,
            bottomY = 0f,
            safeTop = 0f,
            safeBottom = 0f,
            safeLeft = 0f,
            safeRight = 0f,
            leftHandedDock = false,
            modal = ActiveModal.NONE,
        )
    }

    /**
     * Recomputes all viewport, harbor, dock, title, top bar, and modal rects in place with zero
     * heap allocations.
     */
    fun recompute(
        worldW: Float,
        worldH: Float,
        leftX: Float = 0f,
        bottomY: Float = 0f,
        safeTop: Float = 0f,
        safeBottom: Float = 0f,
        safeLeft: Float = 0f,
        safeRight: Float = 0f,
        leftHandedDock: Boolean = false,
        modal: ActiveModal = ActiveModal.NONE,
    ) {
        this.worldW = worldW
        this.worldH = worldH
        this.leftX = leftX
        this.bottomY = bottomY
        this.safeTop = safeTop
        this.safeBottom = safeBottom
        this.safeLeft = safeLeft
        this.safeRight = safeRight
        this.leftHandedDock = leftHandedDock

        safeLeftX = leftX + safeLeft
        safeRightX = leftX + worldW - safeRight
        safeBottomY = bottomY + safeBottom
        safeTopY = bottomY + worldH - safeTop
        safeWidth = (safeRightX - safeLeftX).coerceAtLeast(MIN_SAFE_WIDTH)
        safeHeight = (safeTopY - safeBottomY).coerceAtLeast(480f)
        safeCenterX = (safeLeftX + safeRightX) * 0.5f
        safeCenterY = (safeBottomY + safeTopY) * 0.5f

        // Top HUD bar pinned under safeTop inset.
        barH = Tuning.TOP_BAR_HEIGHT
        barY = safeTopY - barH
        topBarRect.set(safeLeftX, barY, safeWidth, barH)

        // Dock stays full 128x448 so dock controls/labels never clip; scale playfield uniformly when constrained.
        val minDockY = bottomY + BASE_GRID_Y
        val desiredDockY = if (safeBottom > BASE_GRID_Y) bottomY + safeBottom else minDockY
        val maxDockY = (barY - Tuning.PLAYFIELD_SCREEN_HEIGHT).coerceAtLeast(bottomY)
        dockY = desiredDockY.coerceAtMost(maxDockY)

        // Horizontal harbor centering with >=8u gap (12u on 960, 16u on wide screens).
        dockGap = when {
            safeWidth > Tuning.VIRTUAL_WIDTH + 16f -> DOCK_GAP_WIDE
            safeWidth >= Tuning.PLAYFIELD_SCREEN_WIDTH + Tuning.DOCK_WIDTH + DOCK_GAP_STANDARD -> DOCK_GAP_STANDARD
            else -> Tuning.MIN_CONTROL_GAP
        }
        val minUnscaledWithPad =
            Tuning.PLAYFIELD_SCREEN_WIDTH + Tuning.MIN_CONTROL_GAP + Tuning.DOCK_WIDTH + HARBOR_BORDER_PAD * 2f
        playfieldScale = if (safeWidth < minUnscaledWithPad) {
            val availPlayfieldW = safeWidth - HARBOR_BORDER_PAD * 2f - dockGap - Tuning.DOCK_WIDTH
            (availPlayfieldW / Tuning.PLAYFIELD_SCREEN_WIDTH).coerceIn(MIN_PLAYFIELD_SCALE, 1f)
        } else {
            1f
        }
        val playfieldW = Tuning.PLAYFIELD_SCREEN_WIDTH * playfieldScale
        val playfieldH = Tuning.PLAYFIELD_SCREEN_HEIGHT * playfieldScale
        gridY = dockY + (Tuning.PLAYFIELD_SCREEN_HEIGHT - playfieldH) * 0.5f

        val totalHarborW = playfieldW + dockGap + Tuning.DOCK_WIDTH
        val harborStartX = safeLeftX + (safeWidth - totalHarborW) * 0.5f
        if (leftHandedDock) {
            dockX = harborStartX
            gridX = dockX + Tuning.DOCK_WIDTH + dockGap
        } else {
            gridX = harborStartX
            dockX = gridX + playfieldW + dockGap
        }

        playfieldRect.set(gridX, gridY, playfieldW, playfieldH)
        dockRect.set(dockX, dockY, Tuning.DOCK_WIDTH, Tuning.PLAYFIELD_SCREEN_HEIGHT)

        recomputeTopBarControls()
        recomputeTitleControls()
        recomputeDockControls()
        recomputeAllModals(modal)
    }

    fun rectOf(id: UiControlId): HitRect = controlRects[id.ordinal]

    fun modalCardRectFor(modal: ActiveModal): HitRect = modalCards[modal.ordinal]

    /**
     * Computes all non-overlapping Top HUD Bar pills (`Wave`, icon-only 3-phase progression strip,
     * `Timer`, `Castles`, `Score`) inside [topBarInfoRect] with zero heap allocations and generous
     * breathing room across both `960x540` and `1120x540`.
     */
    fun computeTopBarHudPills() {
        val info = topBarInfoRect
        val pillH = 40f
        val pillY = barY + (barH - pillH) * 0.5f

        val baseWaveW = 84f
        val baseStripTotalW = 204f
        val baseTimerW = 94f
        val baseCastlesW = 84f
        val baseFixedCoreW = baseWaveW + baseStripTotalW + baseTimerW + baseCastlesW
        val minScoreW = 124f
        val desiredScoreW = 144f
        val minGap = Tuning.MIN_CONTROL_GAP
        val minUnscaledInfoW = baseFixedCoreW + minScoreW + minGap * 4f

        val waveW: Float
        val stripTotalW: Float
        val timerW: Float
        val castlesW: Float
        val scoreW: Float
        val gap: Float
        if (info.w >= minUnscaledInfoW) {
            waveW = baseWaveW
            stripTotalW = baseStripTotalW
            timerW = baseTimerW
            castlesW = baseCastlesW
            gap = ((info.w - baseFixedCoreW - desiredScoreW) / 4f).coerceIn(minGap, 24f)
            scoreW = (info.w - baseFixedCoreW - gap * 4f).coerceIn(minScoreW, 152f)
        } else {
            gap = minGap
            val availPillsW = (info.w - gap * 4f).coerceAtLeast(100f)
            val pillScale = (availPillsW / (baseFixedCoreW + minScoreW)).coerceIn(0.4f, 1f)
            waveW = baseWaveW * pillScale
            stripTotalW = baseStripTotalW * pillScale
            timerW = baseTimerW * pillScale
            castlesW = baseCastlesW * pillScale
            scoreW = (availPillsW - waveW - stripTotalW - timerW - castlesW).coerceAtLeast(1f)
        }

        val waveX = info.x
        val stripX = waveX + waveW + gap
        val timerX = stripX + stripTotalW + gap
        val castlesX = timerX + timerW + gap
        val scoreX = castlesX + castlesW + gap

        hudWavePillRect.set(waveX, pillY, waveW, pillH)
        hudPhaseStripRect.set(stripX, pillY, stripTotalW, pillH)
        hudTimerPillRect.set(timerX, pillY, timerW, pillH)
        hudCastlesPillRect.set(castlesX, pillY, castlesW, pillH)
        hudScorePillRect.set(scoreX, pillY, scoreW, pillH)

        val stepPadX = 8f
        val stepH = 30f
        val stepY = pillY + (pillH - stepH) * 0.5f
        val chevGap = 16f
        val stepW = (stripTotalW - stepPadX * 2f - chevGap * 2f) / 3f
        val s0X = stripX + stepPadX
        val s1X = s0X + stepW + chevGap
        val s2X = s1X + stepW + chevGap
        hudPhaseStep0Rect.set(s0X, stepY, stepW, stepH)
        hudPhaseStep1Rect.set(s1X, stepY, stepW, stepH)
        hudPhaseStep2Rect.set(s2X, stepY, stepW, stepH)
    }

    /**
     * Populates [out] with the currently active interactive controls for [phase], [modal], and
     * [settings]. Enforces strict modal isolation: when [modal] != [ActiveModal.NONE], ONLY that
     * modal's controls are emitted.
     */
    fun collectActiveControls(
        phase: HarborPhase,
        modal: ActiveModal,
        settings: IronQuaySettings,
        out: MutableList<UiControlSpec>,
        state: HarborState? = null,
    ) {
        out.clear()

        if (modal != ActiveModal.NONE) {
            collectModalControls(modal, settings, out, state)
            return
        }

        if (phase == HarborPhase.TITLE) {
            collectTitleControls(settings, out)
            return
        }

        // In-game Top HUD Bar controls (Tier 1 icon-only).
        val muted = !settings.sfxEnabled && !settings.musicEnabled && !settings.voiceEnabled
        out.add(specFor(UiControlId.HUD_HELP, ControlTier.TIER1_ICON_ONLY, "How to Play", ""))
        out.add(specFor(UiControlId.HUD_SETTINGS, ControlTier.TIER1_ICON_ONLY, "Settings", ""))
        out.add(specFor(UiControlId.HUD_MUTE, ControlTier.TIER1_ICON_ONLY, if (muted) "Unmute Audio" else "Mute Audio", ""))
        out.add(specFor(UiControlId.HUD_PAUSE, ControlTier.TIER1_ICON_ONLY, "Pause Match", ""))

        // Contextual Dock controls for the current gameplay phase.
        when (phase) {
            HarborPhase.REPAIR -> {
                val canPlace = state == null || state.ghostPlacement?.isValid == true
                val canSkip = state == null || state.skipCooldown <= 0f
                out.add(specFor(UiControlId.DOCK_PLACE, ControlTier.TIER2_ICON_LABEL, "Place Wall Piece", "PLACE", enabled = canPlace))
                out.add(specFor(UiControlId.DOCK_ROTATE, ControlTier.TIER1_ICON_ONLY, "Rotate Wall Piece Clockwise", ""))
                out.add(specFor(UiControlId.DOCK_SKIP, ControlTier.TIER1_ICON_ONLY, "Skip Wall Piece", "", enabled = canSkip))
            }

            HarborPhase.BATTLE -> {
                if (settings.reticleAiming) {
                    out.add(specFor(UiControlId.DOCK_FIRE, ControlTier.TIER2_ICON_LABEL, "Fire Salvo at Reticle", "FIRE"))
                }
            }

            // ARM is strictly manual placement on playfield (zero auto-arm dock button).
            HarborPhase.ARM,
            HarborPhase.SELECT_KEEP,
            HarborPhase.TITLE,
            HarborPhase.PAUSED,
            HarborPhase.VICTORY,
            HarborPhase.OVERRUN,
            -> Unit
        }
    }

    fun findControlAt(
        x: Float,
        y: Float,
        phase: HarborPhase,
        modal: ActiveModal,
        settings: IronQuaySettings,
        state: HarborState? = null,
        scratch: MutableList<UiControlSpec>? = null,
    ): UiControlSpec? {
        val list = scratch ?: hitTestScratch
        collectActiveControls(phase, modal, settings, list, state)
        for (i in list.lastIndex downTo 0) {
            val spec = list[i]
            if (spec.rect.contains(x, y)) {
                return spec
            }
        }
        return null
    }

    private fun collectTitleControls(
        settings: IronQuaySettings,
        out: MutableList<UiControlSpec>,
    ) {
        val muted = !settings.sfxEnabled && !settings.musicEnabled && !settings.voiceEnabled
        out.add(specFor(UiControlId.TITLE_MUTE, ControlTier.TIER1_ICON_ONLY, if (muted) "Unmute Audio" else "Mute Audio", ""))
        out.add(specFor(UiControlId.TITLE_SETTINGS, ControlTier.TIER1_ICON_ONLY, "Open Settings", ""))
        out.add(specFor(UiControlId.TITLE_HELP, ControlTier.TIER1_ICON_ONLY, "How to Play", ""))
        out.add(specFor(UiControlId.TITLE_ABOUT, ControlTier.TIER1_ICON_ONLY, "About Iron Quay", ""))

        out.add(specFor(UiControlId.TITLE_PLAY, ControlTier.TIER3_TEXT_CTA, "Start Harbor Defense", "PLAY"))

        val maps = HarborMapCatalog.maps
        out.add(specFor(UiControlId.TITLE_MAP_0, ControlTier.TIER2_ICON_LABEL, MAP_DESCRIPTIONS[0], maps[0].displayName))
        out.add(specFor(UiControlId.TITLE_MAP_1, ControlTier.TIER2_ICON_LABEL, MAP_DESCRIPTIONS[1], maps[1].displayName))
        out.add(specFor(UiControlId.TITLE_MAP_2, ControlTier.TIER2_ICON_LABEL, MAP_DESCRIPTIONS[2], maps[2].displayName))
    }

    private fun collectModalControls(
        modal: ActiveModal,
        settings: IronQuaySettings,
        out: MutableList<UiControlSpec>,
        state: HarborState? = null,
    ) {
        when (modal) {
            ActiveModal.NONE -> Unit

            ActiveModal.PAUSE -> {
                out.add(specFor(UiControlId.PAUSE_RESUME, ControlTier.TIER2_ICON_LABEL, "Resume Match", "RESUME"))
                out.add(specFor(UiControlId.PAUSE_RETRY, ControlTier.TIER2_ICON_LABEL, "Restart Current Match", "RETRY"))
                out.add(specFor(UiControlId.PAUSE_SETTINGS, ControlTier.TIER2_ICON_LABEL, "Open Settings", "SETTINGS"))
                out.add(specFor(UiControlId.PAUSE_HELP, ControlTier.TIER2_ICON_LABEL, "How to Play", "HOW TO PLAY"))
                out.add(specFor(UiControlId.PAUSE_TITLE, ControlTier.TIER2_ICON_LABEL, "Return to Title Screen", "TITLE"))
            }

            ActiveModal.SETTINGS -> {
                out.add(specFor(UiControlId.SETTINGS_CLOSE, ControlTier.TIER1_ICON_ONLY, "Close Settings", ""))
                out.add(
                    specFor(
                        UiControlId.SETTINGS_WALL_MODE,
                        ControlTier.TIER3_TEXT_CTA,
                        if (settings.tapPlaceWalls) "Wall Placement Mode: Tap-Place" else "Wall Placement Mode: Trackpad",
                        if (settings.tapPlaceWalls) "WALLS: TAP-PLACE" else "WALLS: TRACKPAD",
                    ),
                )
                out.add(
                    specFor(
                        UiControlId.SETTINGS_AIM_MODE,
                        ControlTier.TIER3_TEXT_CTA,
                        if (settings.reticleAiming) "Battle Aim Mode: Reticle and Fire" else "Battle Aim Mode: Tap to Fire",
                        if (settings.reticleAiming) "AIM: RETICLE+FIRE" else "AIM: TAP-FIRE",
                    ),
                )
                out.add(
                    specFor(
                        UiControlId.SETTINGS_DOCK_SIDE,
                        ControlTier.TIER3_TEXT_CTA,
                        if (settings.leftHandedDock) "Dock Side: Left Hand" else "Dock Side: Right Hand",
                        if (settings.leftHandedDock) "DOCK: LEFT HAND" else "DOCK: RIGHT HAND",
                    ),
                )
                out.add(
                    specFor(
                        UiControlId.SETTINGS_SFX,
                        ControlTier.TIER3_TEXT_CTA,
                        if (settings.sfxEnabled) "Sound Effects: On" else "Sound Effects: Off",
                        "SFX",
                    ),
                )
                out.add(
                    specFor(
                        UiControlId.SETTINGS_MUSIC,
                        ControlTier.TIER3_TEXT_CTA,
                        if (settings.musicEnabled) "Music: On" else "Music: Off",
                        "MUSIC",
                    ),
                )
                out.add(
                    specFor(
                        UiControlId.SETTINGS_VOICE,
                        ControlTier.TIER3_TEXT_CTA,
                        if (settings.voiceEnabled) "Announcer Voice: On" else "Announcer Voice: Off",
                        "VOICE",
                    ),
                )
                out.add(
                    specFor(
                        UiControlId.SETTINGS_HAPTICS,
                        ControlTier.TIER3_TEXT_CTA,
                        if (settings.hapticsEnabled) "Haptic Feedback: On" else "Haptic Feedback: Off",
                        "HAPTICS",
                    ),
                )
                out.add(
                    specFor(
                        UiControlId.SETTINGS_REDUCED_MOTION,
                        ControlTier.TIER3_TEXT_CTA,
                        if (settings.reducedMotion) "Reduced Motion: On" else "Reduced Motion: Off",
                        "REDUCED MOTION",
                    ),
                )
                out.add(specFor(UiControlId.SETTINGS_ABOUT, ControlTier.TIER2_ICON_LABEL, "About Iron Quay", "ABOUT"))
                out.add(specFor(UiControlId.SETTINGS_RESET_BEST, ControlTier.TIER3_TEXT_CTA, "Reset Best Records", "RESET BEST"))
            }

            ActiveModal.ABOUT -> {
                out.add(specFor(UiControlId.ABOUT_CLOSE_X, ControlTier.TIER1_ICON_ONLY, "Close About", ""))
                out.add(specFor(UiControlId.ABOUT_PRIVACY, ControlTier.TIER3_TEXT_CTA, "Open Privacy Policy", "PRIVACY"))
                out.add(specFor(UiControlId.ABOUT_RATE, ControlTier.TIER3_TEXT_CTA, "Rate Iron Quay", "RATE"))
                out.add(specFor(UiControlId.ABOUT_CLOSE_BTN, ControlTier.TIER3_TEXT_CTA, "Close About Dialog", "CLOSE"))
            }

            ActiveModal.HELP -> {
                out.add(specFor(UiControlId.HELP_CLOSE_X, ControlTier.TIER1_ICON_ONLY, "Close Help", ""))
                out.add(specFor(UiControlId.HELP_GOT_IT, ControlTier.TIER3_TEXT_CTA, "Dismiss How to Play", "GOT IT"))
            }

            ActiveModal.OVERRUN -> {
                out.add(specFor(UiControlId.OVERRUN_RETRY, ControlTier.TIER2_ICON_LABEL, "Retry Match", "RETRY"))
                out.add(specFor(UiControlId.OVERRUN_TITLE, ControlTier.TIER2_ICON_LABEL, "Return to Title Screen", "TITLE"))
            }

            ActiveModal.VICTORY -> {
                val hasNext = state?.hasNextHarbor() == true
                out.add(
                    specFor(
                        UiControlId.VICTORY_PLAY_AGAIN,
                        ControlTier.TIER2_ICON_LABEL,
                        if (hasNext) "Advance to Next Harbor" else "Replay Campaign from Level 1",
                        if (hasNext) "NEXT HARBOR" else "PLAY AGAIN",
                    ),
                )
                out.add(specFor(UiControlId.VICTORY_TITLE, ControlTier.TIER2_ICON_LABEL, "Return to Title Screen", "TITLE"))
            }

            ActiveModal.CONFIRM_QUIT,
            ActiveModal.CONFIRM_RESET,
            -> {
                out.add(specFor(UiControlId.CONFIRM_CANCEL, ControlTier.TIER3_TEXT_CTA, "Cancel", "CANCEL"))
                out.add(
                    specFor(
                        UiControlId.CONFIRM_OK,
                        ControlTier.TIER3_TEXT_CTA,
                        if (modal == ActiveModal.CONFIRM_RESET) "Confirm Reset Best" else "Confirm Quit to Title",
                        if (modal == ActiveModal.CONFIRM_RESET) "RESET" else "QUIT",
                    ),
                )
            }
        }
    }

    private fun recomputeTopBarControls() {
        val btn = ICON_BTN_SIZE
        val gap = Tuning.MIN_CONTROL_GAP
        val btnY = barY + (barH - btn) * 0.5f

        val pauseX = safeRightX - gap - btn
        val muteX = pauseX - gap - btn
        val settingsX = muteX - gap - btn
        val helpX = settingsX - gap - btn

        rectOf(UiControlId.HUD_PAUSE).set(pauseX, btnY, btn, btn)
        rectOf(UiControlId.HUD_MUTE).set(muteX, btnY, btn, btn)
        rectOf(UiControlId.HUD_SETTINGS).set(settingsX, btnY, btn, btn)
        rectOf(UiControlId.HUD_HELP).set(helpX, btnY, btn, btn)

        val infoLeft = safeLeftX + gap
        val infoRight = helpX - 12f
        topBarInfoRect.set(infoLeft, barY + 4f, (infoRight - infoLeft).coerceAtLeast(120f), barH - 8f)
        computeTopBarHudPills()
    }

    private fun recomputeTitleControls() {
        val btn = ICON_BTN_SIZE
        val gap = Tuning.MIN_CONTROL_GAP
        val topBtnY = safeTopY - gap - btn

        val aboutX = safeRightX - gap - btn
        val helpX = aboutX - gap - btn
        val settingsX = helpX - gap - btn
        val muteX = settingsX - gap - btn

        rectOf(UiControlId.TITLE_MUTE).set(muteX, topBtnY, btn, btn)
        rectOf(UiControlId.TITLE_SETTINGS).set(settingsX, topBtnY, btn, btn)
        rectOf(UiControlId.TITLE_HELP).set(helpX, topBtnY, btn, btn)
        rectOf(UiControlId.TITLE_ABOUT).set(aboutX, topBtnY, btn, btn)

        // Prominent centered PLAY primary CTA leaving the 45-degree cliff bastion diorama visible around it.
        val playW = 280f
        val playH = 66f
        val playY = safeBottomY + 124f
        rectOf(UiControlId.TITLE_PLAY).set(safeCenterX - playW * 0.5f, playY, playW, playH)

        // 3 Harbor Map selector pills below PLAY CTA (22u vertical gap).
        val pillW = 210f
        val pillH = 48f
        val pillGap = 16f
        val totalPillsW = pillW * 3f + pillGap * 2f
        val pillsStartX = safeCenterX - totalPillsW * 0.5f
        val pillsY = safeBottomY + 52f

        rectOf(UiControlId.TITLE_MAP_0).set(pillsStartX, pillsY, pillW, pillH)
        rectOf(UiControlId.TITLE_MAP_1).set(pillsStartX + pillW + pillGap, pillsY, pillW, pillH)
        rectOf(UiControlId.TITLE_MAP_2).set(pillsStartX + (pillW + pillGap) * 2f, pillsY, pillW, pillH)
    }

    private fun recomputeDockControls() {
        val btnX = dockX + DOCK_INNER_PAD
        val btnW = Tuning.DOCK_WIDTH - DOCK_INNER_PAD * 2f // 112f >= 104f

        // REPAIR: preview box (104) + PLACE (80) + ROTATE (80) + SKIP (56)
        dockPreviewRect.set(btnX, dockY + 334f, btnW, 104f)
        rectOf(UiControlId.DOCK_PLACE).set(btnX, dockY + 240f, btnW, 80f)
        rectOf(UiControlId.DOCK_ROTATE).set(btnX, dockY + 148f, btnW, 80f)
        rectOf(UiControlId.DOCK_SKIP).set(btnX, dockY + 76f, btnW, 56f)

        // BATTLE (Reticle mode): prominent thumb-zone FIRE button
        rectOf(UiControlId.DOCK_FIRE).set(btnX, dockY + 24f, btnW, 112f)
    }

    private fun recomputeAllModals(activeModal: ActiveModal) {
        modalCards[ActiveModal.NONE.ordinal].set(0f, 0f, 0f, 0f)

        // 1. PAUSE modal (400 x 440) with balanced icon + numeral stat pills below title
        val pauseCard = setCenteredCard(ActiveModal.PAUSE, 400f, 440f)
        val pauseBtnW = 320f
        val pauseBtnH = 52f
        val pauseBtnGap = 12f
        val pauseBtnX = pauseCard.centerX - pauseBtnW * 0.5f
        var py = pauseCard.y + pauseCard.h - 108f - pauseBtnH
        rectOf(UiControlId.PAUSE_RESUME).set(pauseBtnX, py, pauseBtnW, pauseBtnH)
        py -= pauseBtnH + pauseBtnGap
        rectOf(UiControlId.PAUSE_RETRY).set(pauseBtnX, py, pauseBtnW, pauseBtnH)
        py -= pauseBtnH + pauseBtnGap
        rectOf(UiControlId.PAUSE_SETTINGS).set(pauseBtnX, py, pauseBtnW, pauseBtnH)
        py -= pauseBtnH + pauseBtnGap
        rectOf(UiControlId.PAUSE_HELP).set(pauseBtnX, py, pauseBtnW, pauseBtnH)
        py -= pauseBtnH + pauseBtnGap
        rectOf(UiControlId.PAUSE_TITLE).set(pauseBtnX, py, pauseBtnW, pauseBtnH)

        // 2. SETTINGS modal (720 x 412, 2-column grid + symmetric top-right X close)
        val setCard = setCenteredCard(ActiveModal.SETTINGS, 720f, 412f)
        val closeXPad = 14f
        val closeYPad = 12f
        rectOf(UiControlId.SETTINGS_CLOSE).set(
            setCard.x + setCard.w - closeXPad - ICON_BTN_SIZE,
            setCard.y + setCard.h - closeYPad - ICON_BTN_SIZE,
            ICON_BTN_SIZE,
            ICON_BTN_SIZE,
        )
        val colMargin = 24f
        val colGap = 16f
        val colW = (setCard.w - colMargin * 2f - colGap) * 0.5f // 328f
        val leftColX = setCard.x + colMargin
        val rightColX = leftColX + colW + colGap
        val rowH = 52f
        val rowGap = 12f
        val row0Y = setCard.y + setCard.h - 76f - rowH
        val row1Y = row0Y - (rowH + rowGap)
        val row2Y = row1Y - (rowH + rowGap)
        val row3Y = row2Y - (rowH + rowGap)
        val footerY = row3Y - (rowH + 16f)

        rectOf(UiControlId.SETTINGS_WALL_MODE).set(leftColX, row0Y, colW, rowH)
        rectOf(UiControlId.SETTINGS_SFX).set(rightColX, row0Y, colW, rowH)
        rectOf(UiControlId.SETTINGS_AIM_MODE).set(leftColX, row1Y, colW, rowH)
        rectOf(UiControlId.SETTINGS_MUSIC).set(rightColX, row1Y, colW, rowH)
        rectOf(UiControlId.SETTINGS_DOCK_SIDE).set(leftColX, row2Y, colW, rowH)
        rectOf(UiControlId.SETTINGS_HAPTICS).set(rightColX, row2Y, colW, rowH)
        rectOf(UiControlId.SETTINGS_REDUCED_MOTION).set(leftColX, row3Y, colW, rowH)
        rectOf(UiControlId.SETTINGS_VOICE).set(rightColX, row3Y, colW, rowH)
        rectOf(UiControlId.SETTINGS_ABOUT).set(leftColX, footerY, colW, rowH)
        rectOf(UiControlId.SETTINGS_RESET_BEST).set(rightColX, footerY, colW, rowH)

        // 3. ABOUT modal (580 x 390) with Privacy, Rate, and Close buttons
        val aboutCard = setCenteredCard(ActiveModal.ABOUT, 580f, 390f)
        rectOf(UiControlId.ABOUT_CLOSE_X).set(
            aboutCard.x + aboutCard.w - closeXPad - ICON_BTN_SIZE,
            aboutCard.y + aboutCard.h - closeYPad - ICON_BTN_SIZE,
            ICON_BTN_SIZE,
            ICON_BTN_SIZE,
        )
        val aboutBtnW = 160f
        val aboutBtnH = 50f
        val aboutBtnGap = 14f
        val aboutTotalW = aboutBtnW * 3f + aboutBtnGap * 2f
        val aboutStartX = aboutCard.centerX - aboutTotalW * 0.5f
        val aboutBtnY = aboutCard.y + 20f
        rectOf(UiControlId.ABOUT_PRIVACY).set(aboutStartX, aboutBtnY, aboutBtnW, aboutBtnH)
        rectOf(UiControlId.ABOUT_RATE).set(aboutStartX + aboutBtnW + aboutBtnGap, aboutBtnY, aboutBtnW, aboutBtnH)
        rectOf(UiControlId.ABOUT_CLOSE_BTN).set(aboutStartX + (aboutBtnW + aboutBtnGap) * 2f, aboutBtnY, aboutBtnW, aboutBtnH)

        // 4. HELP modal (640 x 390)
        val helpCard = setCenteredCard(ActiveModal.HELP, 640f, 390f)
        rectOf(UiControlId.HELP_CLOSE_X).set(
            helpCard.x + helpCard.w - closeXPad - ICON_BTN_SIZE,
            helpCard.y + helpCard.h - closeYPad - ICON_BTN_SIZE,
            ICON_BTN_SIZE,
            ICON_BTN_SIZE,
        )
        rectOf(UiControlId.HELP_GOT_IT).set(helpCard.centerX - 110f, helpCard.y + 20f, 220f, 52f)

        // 5. OVERRUN modal (520 x 330)
        val overrunCard = setCenteredCard(ActiveModal.OVERRUN, 520f, 330f)
        layoutEndOfRunRow(
            card = overrunCard,
            leftId = UiControlId.OVERRUN_RETRY,
            rightId = UiControlId.OVERRUN_TITLE,
        )

        // 6. VICTORY modal (520 x 330)
        val victoryCard = setCenteredCard(ActiveModal.VICTORY, 520f, 330f)
        layoutEndOfRunRow(
            card = victoryCard,
            leftId = UiControlId.VICTORY_PLAY_AGAIN,
            rightId = UiControlId.VICTORY_TITLE,
        )

        // 7 & 8. CONFIRM_QUIT / CONFIRM_RESET modals (460 x 240)
        val confirmCard = setCenteredCard(ActiveModal.CONFIRM_QUIT, 460f, 240f)
        modalCards[ActiveModal.CONFIRM_RESET.ordinal].set(
            confirmCard.x, confirmCard.y, confirmCard.w, confirmCard.h,
        )
        val confirmBtnW = 172f
        val confirmBtnH = 54f
        val confirmGap = 20f
        val confirmRowX = confirmCard.centerX - (confirmBtnW * 2f + confirmGap) * 0.5f
        rectOf(UiControlId.CONFIRM_CANCEL).set(confirmRowX, confirmCard.y + 24f, confirmBtnW, confirmBtnH)
        rectOf(UiControlId.CONFIRM_OK).set(confirmRowX + confirmBtnW + confirmGap, confirmCard.y + 24f, confirmBtnW, confirmBtnH)

        // Update active modal card rect & symmetric header clearance rect.
        val activeCard = modalCards[activeModal.ordinal]
        modalCardRect.set(activeCard.x, activeCard.y, activeCard.w, activeCard.h)
        val headerClearMargin = closeXPad + ICON_BTN_SIZE + 8f
        if (activeCard.w > headerClearMargin * 2f) {
            modalTitleClearRect.set(
                activeCard.x + headerClearMargin,
                activeCard.y + activeCard.h - closeYPad - ICON_BTN_SIZE,
                activeCard.w - headerClearMargin * 2f,
                ICON_BTN_SIZE,
            )
        } else {
            modalTitleClearRect.set(activeCard.x, activeCard.y, activeCard.w, 0f)
        }
    }

    private fun layoutEndOfRunRow(
        card: HitRect,
        leftId: UiControlId,
        rightId: UiControlId,
    ) {
        val btnW = 208f
        val gap = 20f
        val totalW = btnW * 2f + gap
        val startX = card.centerX - totalW * 0.5f
        val btnY = card.y + 24f
        val btnH = 56f
        rectOf(leftId).set(startX, btnY, btnW, btnH)
        rectOf(rightId).set(startX + btnW + gap, btnY, btnW, btnH)
    }

    private fun setCenteredCard(modal: ActiveModal, width: Float, height: Float): HitRect {
        val w = width.coerceAtMost(safeWidth - 16f)
        val h = height.coerceAtMost(safeHeight - 16f)
        val x = safeCenterX - w * 0.5f
        val y = safeCenterY - h * 0.5f
        return modalCards[modal.ordinal].set(x, y, w, h)
    }

    companion object {
        const val BASE_GRID_Y = 18f
        const val ICON_BTN_SIZE = Tuning.MIN_TOUCH_TARGET // 48f
        const val DOCK_GAP_STANDARD = 12f
        const val DOCK_GAP_WIDE = 16f
        const val DOCK_INNER_PAD = 8f
        const val MIN_SAFE_WIDTH = 480f
        const val HARBOR_BORDER_PAD = 4f // Clears drawBorderedRect's 2.2u outer dock border stroke
        const val MIN_PLAYFIELD_SCALE = 0.4f

        private val MAP_DESCRIPTIONS: Array<String> = Array(HarborMapCatalog.MAP_COUNT) { idx ->
            "Select Map ${HarborMapCatalog.mapAt(idx).displayName}"
        }

        fun waveContentDescription(wave: Int, totalWaves: Int): String =
            "Wave $wave of $totalWaves"

        fun phaseStripContentDescription(phase: HarborPhase): String = when (phase) {
            HarborPhase.SELECT_KEEP -> "Phase: Claim Keep, then Arm, Battle, Repair"
            HarborPhase.ARM -> "Phase: Arm cannons (1 of 3)"
            HarborPhase.BATTLE -> "Phase: Battle fleet (2 of 3)"
            HarborPhase.REPAIR -> "Phase: Repair walls (3 of 3)"
            HarborPhase.PAUSED -> "Phase: Paused"
            HarborPhase.VICTORY -> "Phase: Victory"
            HarborPhase.OVERRUN -> "Phase: Overrun"
            HarborPhase.TITLE -> "Phase order: Arm, Battle, Repair"
        }

        fun timerContentDescription(phase: HarborPhase, secondsRemaining: Int): String = when (phase) {
            HarborPhase.SELECT_KEEP -> "Select Home Keep"
            HarborPhase.ARM -> "Arm timer: $secondsRemaining seconds remaining"
            HarborPhase.BATTLE -> "Battle timer: $secondsRemaining seconds remaining"
            HarborPhase.REPAIR -> "Repair timer: $secondsRemaining seconds remaining"
            HarborPhase.PAUSED -> "Match paused"
            HarborPhase.VICTORY -> "Harbor victory"
            HarborPhase.OVERRUN -> "Harbor overrun"
            HarborPhase.TITLE -> "Harbor ready"
        }

        fun castlesContentDescription(enclosed: Int, total: Int): String =
            "Enclosed keeps: $enclosed of $total"

        fun scoreContentDescription(score: Int): String =
            "Score: $score points"

        fun armCardContentDescription(pendingCannons: Int): String =
            "Cannons to place: $pendingCannons. Tap inside courtyard."

        fun battleCardContentDescription(
            readyCannons: Int,
            activeCannons: Int,
            shipsRemaining: Int,
            reticleAiming: Boolean,
        ): String {
            val aimLabel = if (reticleAiming) "Drag reticle and tap fire" else "Tap bay to fire"
            return "Ready cannons: $readyCannons of $activeCannons. Ships remaining: $shipsRemaining. $aimLabel."
        }

        fun selectKeepCardContentDescription(): String =
            "Claim a Home Keep on shore"

        fun skipButtonContentDescription(cooldownSeconds: Int): String = when {
            cooldownSeconds <= 0 -> "Skip Wall Piece"
            cooldownSeconds == 1 -> "Skip Wall Piece (1 second cooldown)"
            else -> "Skip Wall Piece ($cooldownSeconds seconds cooldown)"
        }

        fun endOfRunStatsContentDescription(
            mapName: String,
            wave: Int,
            totalWaves: Int,
            score: Int,
            bestScore: Int,
            shipsSunk: Int,
            sappersKilled: Int,
        ): String =
            "$mapName. Wave $wave of $totalWaves. Score $score. Best $bestScore. Ships sunk: $shipsSunk. Sappers defeated: $sappersKilled."

        fun helpLegendContentDescription(): String =
            "How to play: Claim a Keep. Arm cannons in ${Tuning.ARM_SECONDS.toInt()} seconds. Battle the fleet. Repair breaches in ${Tuning.repairDuration(1).toInt()} down to ${Tuning.repairDuration(Tuning.TOTAL_WAVES).toInt()} seconds. Cardinal wall edges seal courtyards; diagonal corners leak."
    }
}
