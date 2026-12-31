package com.happypuppy.ironquay.input

import com.happypuppy.ironquay.sim.GridCoord
import com.happypuppy.ironquay.sim.HarborPhase
import com.happypuppy.ironquay.sim.HarborProjection
import com.happypuppy.ironquay.sim.IronQuayEngine
import com.happypuppy.ironquay.sim.IronQuaySettings
import com.happypuppy.ironquay.sim.PolyominoBag
import com.happypuppy.ironquay.sim.Tuning
import com.happypuppy.ironquay.ui.ActiveModal
import com.happypuppy.ironquay.ui.HarborViewportLayout
import com.happypuppy.ironquay.ui.HitRect
import com.happypuppy.ironquay.ui.UiControlId
import com.happypuppy.ironquay.ui.UiControlSpec
import kotlin.math.hypot

/**
 * Feedback events emitted by [IronQuayInputController] for renderer VFX, SFX, and haptic cues.
 */
enum class PlayfieldFeedbackKind {
    KEEP_SELECTED,
    WALL_PLACED,
    WALL_ROTATED,
    WALL_TELEPORTED,
    WALL_INVALID,
    CANNON_PLACED,
    CANNON_INVALID,
    SHOT_FIRED,
    SHOT_NO_READY_CANNON,
}

/**
 * Pure-Kotlin callback interface connecting [IronQuayInputController] to the app shell / audio.
 */
interface IronQuayInputListener {
    fun onUiControlClicked(id: UiControlId)
    fun onSplashSkipped() {}
    fun onPlayfieldFeedback(kind: PlayfieldFeedbackKind, playfieldX: Float, playfieldY: Float) {}
}

/**
 * Pure-Kotlin, pointer-ID isolated multi-touch input controller for Iron Quay's 45-degree
 * oblique-isometric harbor.
 *
 * Supports:
 * - Bijective [HarborProjection] touch picking & oblique trackpad deltas.
 * - Strict modal & splash touch isolation (touches starting on a modal or splash never leak into
 *   playfield or dock gameplay on drag or lift, even after dismissal).
 * - Multi-touch isolation between playfield (`playfieldPointerId`), dock actions (`dockPointerId`),
 *   Battle `DOCK_FIRE` hold (`activeDockFirePointerId`), and modal/top-bar UI (`modalPointerId`).
 * - Hybrid Trackpad Drag (`1.15x` relative glide + quick tap on ghost rotates 90 deg CW / quick tap
 *   elsewhere teleports) AND Tap-Place (`1:1` drag + place on release) wall controls.
 * - Manual `ARM` cannon placement snapping smoothly to the nearest valid `2x2` enclosed pad.
 * - Battle Tap-to-Fire + Hold-to-Track (`0.22s` auto-fire cadence) AND Drag-Reticle + independent
 *   multi-touch `DOCK_FIRE` button.
 *
 * Zero `android.*` or `com.badlogic.gdx.*` imports.
 */
class IronQuayInputController(
    private val listener: IronQuayInputListener,
) {
    private enum class PlayfieldPointerMode {
        NONE,
        TRACKPAD_WALL,
        TAP_PLACE_WALL,
        CANNON_TAP,
        KEEP_TAP,
        BATTLE_HOLD_FIRE,
        BATTLE_DRAG_RETICLE,
    }

    var reticlePlayfieldX: Float = DEFAULT_RETICLE_X
        private set
    var reticlePlayfieldY: Float = DEFAULT_RETICLE_Y
        private set
    var lastTapFireX: Float = -1f
        private set
    var lastTapFireY: Float = -1f
        private set
    var tapFirePulseTimer: Float = 0f
        private set
    var pressedControlId: UiControlId? = null
        private set

    val isHoldingBattleFire: Boolean
        get() = (playfieldPointerId != NO_POINTER && playfieldMode == PlayfieldPointerMode.BATTLE_HOLD_FIRE) ||
            activeDockFirePointerId != NO_POINTER

    private var playfieldPointerId: Int = NO_POINTER
    private var dockPointerId: Int = NO_POINTER
    private var activeDockFirePointerId: Int = NO_POINTER
    private var modalPointerId: Int = NO_POINTER

    private var playfieldMode: PlayfieldPointerMode = PlayfieldPointerMode.NONE
    private var playfieldStartX: Float = 0f
    private var playfieldStartY: Float = 0f
    private var playfieldLastX: Float = 0f
    private var playfieldLastY: Float = 0f
    private var playfieldMovedBeyondSlop: Boolean = false

    private var battleHoldAimX: Float = DEFAULT_RETICLE_X
    private var battleHoldAimY: Float = DEFAULT_RETICLE_Y
    private var battleHoldTimer: Float = 0f
    private var dockFireHoldTimer: Float = 0f

    private var dockPressedControl: UiControlId? = null
    private var modalPressedControl: UiControlId? = null
    private var modalConsumedWithoutAction: Boolean = false

    private val controlScratch: MutableList<UiControlSpec> = ArrayList(16)
    private val cannonPadScratch: MutableList<GridCoord> = ArrayList(64)

    fun resetPointers() {
        playfieldPointerId = NO_POINTER
        dockPointerId = NO_POINTER
        activeDockFirePointerId = NO_POINTER
        modalPointerId = NO_POINTER
        playfieldMode = PlayfieldPointerMode.NONE
        playfieldMovedBeyondSlop = false
        battleHoldTimer = 0f
        dockFireHoldTimer = 0f
        dockPressedControl = null
        modalPressedControl = null
        modalConsumedWithoutAction = false
        pressedControlId = null
    }

    fun resetForMatch() {
        resetPointers()
        reticlePlayfieldX = DEFAULT_RETICLE_X
        reticlePlayfieldY = DEFAULT_RETICLE_Y
        lastTapFireX = -1f
        lastTapFireY = -1f
        tapFirePulseTimer = 0f
    }

    fun touchDown(
        worldX: Float,
        worldY: Float,
        pointer: Int,
        engine: IronQuayEngine,
        layout: HarborViewportLayout,
        settings: IronQuaySettings,
        activeModal: ActiveModal,
        splashActive: Boolean,
    ): Boolean {
        if (splashActive) {
            clearGameplayPointers()
            if (modalPointerId == NO_POINTER) {
                modalPointerId = pointer
                modalPressedControl = null
                modalConsumedWithoutAction = true
                pressedControlId = null
                listener.onSplashSkipped()
            }
            return true
        }

        val state = engine.state
        val phase = state.phase

        if (activeModal != ActiveModal.NONE || phase == HarborPhase.TITLE) {
            clearGameplayPointers()
            if (modalPointerId != NO_POINTER) {
                return true
            }
            modalPointerId = pointer
            val hit = layout.findControlAt(worldX, worldY, phase, activeModal, settings, state, controlScratch)
            if (hit != null && hit.enabled) {
                modalPressedControl = hit.id
                modalConsumedWithoutAction = false
                pressedControlId = hit.id
            } else {
                modalPressedControl = null
                modalConsumedWithoutAction = true
                pressedControlId = null
            }
            return true
        }

        val hit = layout.findControlAt(worldX, worldY, phase, activeModal, settings, state, controlScratch)
        if (hit != null) {
            if (isTopBarControl(hit.id)) {
                if (modalPointerId == NO_POINTER && hit.enabled) {
                    modalPointerId = pointer
                    modalPressedControl = hit.id
                    modalConsumedWithoutAction = false
                    pressedControlId = hit.id
                }
                return true
            }

            if (hit.id == UiControlId.DOCK_FIRE) {
                if (activeDockFirePointerId == NO_POINTER && hit.enabled) {
                    activeDockFirePointerId = pointer
                    pressedControlId = UiControlId.DOCK_FIRE
                    dockFireHoldTimer = holdFireIntervalFor(engine)
                    fireBattleShot(engine, reticlePlayfieldX, reticlePlayfieldY)
                    listener.onUiControlClicked(UiControlId.DOCK_FIRE)
                }
                return true
            }

            if (isDockControl(hit.id)) {
                if (dockPointerId == NO_POINTER && hit.enabled) {
                    dockPointerId = pointer
                    dockPressedControl = hit.id
                    pressedControlId = hit.id
                }
                return true
            }
        }

        if (layout.playfieldRect.contains(worldX, worldY)) {
            if (playfieldPointerId != NO_POINTER) {
                return false
            }
            return handlePlayfieldTouchDown(worldX, worldY, pointer, engine, layout, settings)
        }

        return false
    }

    fun touchDragged(
        worldX: Float,
        worldY: Float,
        pointer: Int,
        engine: IronQuayEngine,
        layout: HarborViewportLayout,
        settings: IronQuaySettings,
        activeModal: ActiveModal,
        splashActive: Boolean,
    ): Boolean {
        if (pointer == modalPointerId) {
            val pressed = modalPressedControl
            if (!splashActive && pressed != null) {
                val rect = findActiveControlRect(pressed, engine, layout, settings, activeModal)
                pressedControlId = if (rect != null && rectContainsWithSlop(rect, worldX, worldY, CONTROL_RELEASE_SLOP_U)) {
                    pressed
                } else {
                    null
                }
            }
            return true
        }

        if (splashActive || activeModal != ActiveModal.NONE || engine.state.phase == HarborPhase.TITLE) {
            clearGameplayPointers()
            return true
        }

        if (pointer == activeDockFirePointerId) {
            return true
        }

        if (pointer == dockPointerId) {
            val pressed = dockPressedControl
            if (pressed != null) {
                val rect = findActiveControlRect(pressed, engine, layout, settings, activeModal)
                pressedControlId = if (rect != null && rectContainsWithSlop(rect, worldX, worldY, CONTROL_RELEASE_SLOP_U)) {
                    pressed
                } else {
                    null
                }
            }
            return true
        }

        if (pointer != playfieldPointerId) {
            return false
        }

        return handlePlayfieldTouchDragged(worldX, worldY, engine, layout)
    }

    fun touchUp(
        worldX: Float,
        worldY: Float,
        pointer: Int,
        engine: IronQuayEngine,
        layout: HarborViewportLayout,
        settings: IronQuaySettings,
        activeModal: ActiveModal,
        splashActive: Boolean,
    ): Boolean {
        if (pointer == modalPointerId) {
            val pressed = modalPressedControl
            val consumedOnly = modalConsumedWithoutAction
            modalPointerId = NO_POINTER
            modalPressedControl = null
            modalConsumedWithoutAction = false
            if (pressedControlId == pressed) {
                pressedControlId = null
            }
            if (!consumedOnly && !splashActive && pressed != null) {
                val rect = findActiveControlRect(pressed, engine, layout, settings, activeModal)
                if (rect != null && rectContainsWithSlop(rect, worldX, worldY, CONTROL_RELEASE_SLOP_U)) {
                    listener.onUiControlClicked(pressed)
                }
            }
            return true
        }

        if (pointer == activeDockFirePointerId) {
            activeDockFirePointerId = NO_POINTER
            dockFireHoldTimer = 0f
            if (pressedControlId == UiControlId.DOCK_FIRE) {
                pressedControlId = null
            }
            return true
        }

        if (pointer == dockPointerId) {
            val pressed = dockPressedControl
            dockPointerId = NO_POINTER
            dockPressedControl = null
            if (pressedControlId == pressed) {
                pressedControlId = null
            }
            if (!splashActive && activeModal == ActiveModal.NONE && pressed != null) {
                val rect = findActiveControlRect(pressed, engine, layout, settings, activeModal)
                if (rect != null && rectContainsWithSlop(rect, worldX, worldY, CONTROL_RELEASE_SLOP_U)) {
                    executeDockControl(pressed, engine)
                    listener.onUiControlClicked(pressed)
                }
            }
            return true
        }

        if (pointer == playfieldPointerId) {
            val mode = playfieldMode
            val moved = playfieldMovedBeyondSlop
            playfieldPointerId = NO_POINTER
            playfieldMode = PlayfieldPointerMode.NONE
            playfieldMovedBeyondSlop = false
            battleHoldTimer = 0f

            if (splashActive || activeModal != ActiveModal.NONE || engine.state.phase == HarborPhase.TITLE) {
                return true
            }
            return handlePlayfieldTouchUp(worldX, worldY, mode, moved, engine, layout)
        }

        return splashActive || activeModal != ActiveModal.NONE
    }

    fun update(
        dt: Float,
        engine: IronQuayEngine,
        settings: IronQuaySettings,
        activeModal: ActiveModal,
        splashActive: Boolean,
    ) {
        if (!dt.isFinite() || dt <= 0f) return

        if (tapFirePulseTimer > 0f) {
            tapFirePulseTimer = (tapFirePulseTimer - dt).coerceAtLeast(0f)
        }

        if (splashActive || activeModal != ActiveModal.NONE) {
            clearGameplayPointers()
            return
        }

        if (engine.state.phase != HarborPhase.BATTLE) {
            if (activeDockFirePointerId != NO_POINTER) {
                activeDockFirePointerId = NO_POINTER
                dockFireHoldTimer = 0f
                if (pressedControlId == UiControlId.DOCK_FIRE) {
                    pressedControlId = null
                }
            }
            if (playfieldMode == PlayfieldPointerMode.BATTLE_HOLD_FIRE ||
                playfieldMode == PlayfieldPointerMode.BATTLE_DRAG_RETICLE
            ) {
                playfieldPointerId = NO_POINTER
                playfieldMode = PlayfieldPointerMode.NONE
                battleHoldTimer = 0f
            }
            return
        }

        val holdInterval = holdFireIntervalFor(engine)

        if (!settings.reticleAiming &&
            playfieldPointerId != NO_POINTER &&
            playfieldMode == PlayfieldPointerMode.BATTLE_HOLD_FIRE
        ) {
            battleHoldTimer -= dt
            while (battleHoldTimer <= 0f) {
                battleHoldTimer += holdInterval
                fireBattleShot(engine, battleHoldAimX, battleHoldAimY)
            }
        }

        if (settings.reticleAiming && activeDockFirePointerId != NO_POINTER) {
            dockFireHoldTimer -= dt
            while (dockFireHoldTimer <= 0f) {
                dockFireHoldTimer += holdInterval
                fireBattleShot(engine, reticlePlayfieldX, reticlePlayfieldY)
            }
        }
    }

    private fun handlePlayfieldTouchDown(
        worldX: Float,
        worldY: Float,
        pointer: Int,
        engine: IronQuayEngine,
        layout: HarborViewportLayout,
        settings: IronQuaySettings,
    ): Boolean {
        val state = engine.state
        val px = toPlayfieldX(worldX, worldY, layout)
        val py = toPlayfieldY(worldX, worldY, layout)

        when (state.phase) {
            HarborPhase.SELECT_KEEP -> {
                playfieldPointerId = pointer
                playfieldMode = PlayfieldPointerMode.KEEP_TAP
                var nearestKeepId = -1
                var nearestDist = KEEP_TAP_RADIUS_U
                for (i in state.keeps.indices) {
                    val keep = state.keeps[i]
                    val baseD = hypot(px - keep.centerX, py - keep.centerY)
                    val visualX = layout.gridX + HarborProjection.playfieldToScreenX(keep.centerX, keep.centerY, 0f) * layout.playfieldScale
                    val visualY = layout.gridY + HarborProjection.playfieldToScreenY(
                        keep.centerX,
                        keep.centerY,
                        HarborProjection.KEEP_TOWER_HEIGHT * 0.55f,
                        0f,
                    ) * layout.playfieldScale
                    val d = minOf(baseD, hypot(worldX - visualX, worldY - visualY))
                    if (d <= nearestDist) {
                        nearestDist = d
                        nearestKeepId = keep.id
                    }
                }
                if (nearestKeepId >= 0 && engine.selectHomeKeep(nearestKeepId)) {
                    listener.onPlayfieldFeedback(PlayfieldFeedbackKind.KEEP_SELECTED, px, py)
                }
                return true
            }

            HarborPhase.ARM -> {
                playfieldPointerId = pointer
                playfieldMode = PlayfieldPointerMode.CANNON_TAP
                tryPlaceNearestCannonPad(px, py, engine)
                return true
            }

            HarborPhase.BATTLE -> {
                playfieldPointerId = pointer
                if (settings.reticleAiming) {
                    playfieldMode = PlayfieldPointerMode.BATTLE_DRAG_RETICLE
                    reticlePlayfieldX = px
                    reticlePlayfieldY = py
                } else {
                    playfieldMode = PlayfieldPointerMode.BATTLE_HOLD_FIRE
                    battleHoldAimX = px
                    battleHoldAimY = py
                    battleHoldTimer = holdFireIntervalFor(engine)
                    fireBattleShot(engine, px, py)
                }
                return true
            }

            HarborPhase.REPAIR -> {
                playfieldPointerId = pointer
                playfieldStartX = worldX
                playfieldStartY = worldY
                playfieldLastX = worldX
                playfieldLastY = worldY
                playfieldMovedBeyondSlop = false

                if (settings.tapPlaceWalls) {
                    playfieldMode = PlayfieldPointerMode.TAP_PLACE_WALL
                    moveGhostCenteredOnPlayfield(px, py, engine)
                } else {
                    playfieldMode = PlayfieldPointerMode.TRACKPAD_WALL
                }
                return true
            }

            HarborPhase.TITLE,
            HarborPhase.PAUSED,
            HarborPhase.VICTORY,
            HarborPhase.OVERRUN,
            -> return false
        }
    }

    private fun handlePlayfieldTouchDragged(
        worldX: Float,
        worldY: Float,
        engine: IronQuayEngine,
        layout: HarborViewportLayout,
    ): Boolean {
        val state = engine.state
        when (playfieldMode) {
            PlayfieldPointerMode.TRACKPAD_WALL -> {
                if (state.phase != HarborPhase.REPAIR) return true

                if (!playfieldMovedBeyondSlop) {
                    val dist = hypot(worldX - playfieldStartX, worldY - playfieldStartY)
                    if (dist <= TAP_SLOP_U) {
                        return true
                    }
                    playfieldMovedBeyondSlop = true
                }
                val dsx = (worldX - playfieldLastX) * TRACKPAD_GAIN / layout.playfieldScale
                val dsy = (worldY - playfieldLastY) * TRACKPAD_GAIN / layout.playfieldScale
                val dCol = HarborProjection.screenDeltaToColDelta(dsx, dsy)
                val dRow = HarborProjection.screenDeltaToRowDelta(dsx, dsy)
                playfieldLastX = worldX
                playfieldLastY = worldY

                engine.moveGhostToFractional(
                    state.ghostCursorCol + dCol,
                    state.ghostCursorRow + dRow,
                )
                return true
            }

            PlayfieldPointerMode.TAP_PLACE_WALL -> {
                if (state.phase != HarborPhase.REPAIR) return true
                val px = toPlayfieldX(worldX, worldY, layout)
                val py = toPlayfieldY(worldX, worldY, layout)
                moveGhostCenteredOnPlayfield(px, py, engine)
                return true
            }

            PlayfieldPointerMode.BATTLE_HOLD_FIRE -> {
                battleHoldAimX = toPlayfieldX(worldX, worldY, layout)
                battleHoldAimY = toPlayfieldY(worldX, worldY, layout)
                return true
            }

            PlayfieldPointerMode.BATTLE_DRAG_RETICLE -> {
                reticlePlayfieldX = toPlayfieldX(worldX, worldY, layout)
                reticlePlayfieldY = toPlayfieldY(worldX, worldY, layout)
                return true
            }

            PlayfieldPointerMode.CANNON_TAP,
            PlayfieldPointerMode.KEEP_TAP,
            PlayfieldPointerMode.NONE,
            -> return true
        }
    }

    private fun handlePlayfieldTouchUp(
        worldX: Float,
        worldY: Float,
        mode: PlayfieldPointerMode,
        movedBeyondSlop: Boolean,
        engine: IronQuayEngine,
        layout: HarborViewportLayout,
    ): Boolean {
        val state = engine.state
        val px = toPlayfieldX(worldX, worldY, layout)
        val py = toPlayfieldY(worldX, worldY, layout)

        when (mode) {
            PlayfieldPointerMode.TRACKPAD_WALL -> {
                if (movedBeyondSlop) return true
                if (state.phase != HarborPhase.REPAIR) return true

                val ux = unscaleX(worldX, layout)
                val uy = unscaleY(worldY, layout)
                val tappedOnGhost = isPointInsideActiveGhost(px, py, engine) ||
                    isPointInsideActiveGhost(
                        HarborProjection.screenToPlayfieldX(ux, uy, layout.gridX, layout.gridY, HarborProjection.WALL_1HP_HEIGHT * 0.55f),
                        HarborProjection.screenToPlayfieldY(ux, uy, layout.gridX, layout.gridY, HarborProjection.WALL_1HP_HEIGHT * 0.55f),
                        engine,
                    ) ||
                    isPointInsideActiveGhost(
                        HarborProjection.screenToPlayfieldX(ux, uy, layout.gridX, layout.gridY, HarborProjection.WALL_1HP_HEIGHT),
                        HarborProjection.screenToPlayfieldY(ux, uy, layout.gridX, layout.gridY, HarborProjection.WALL_1HP_HEIGHT),
                        engine,
                    )
                if (tappedOnGhost) {
                    if (engine.rotateGhostCw()) {
                        listener.onPlayfieldFeedback(PlayfieldFeedbackKind.WALL_ROTATED, px, py)
                    }
                } else {
                    moveGhostCenteredOnPlayfield(px, py, engine)
                    listener.onPlayfieldFeedback(PlayfieldFeedbackKind.WALL_TELEPORTED, px, py)
                }
                return true
            }

            PlayfieldPointerMode.TAP_PLACE_WALL -> {
                if (state.phase != HarborPhase.REPAIR) return true
                if (layout.playfieldRect.contains(worldX, worldY)) {
                    moveGhostCenteredOnPlayfield(px, py, engine)
                }
                if (engine.placeCurrentPiece()) {
                    listener.onPlayfieldFeedback(PlayfieldFeedbackKind.WALL_PLACED, px, py)
                } else {
                    listener.onPlayfieldFeedback(PlayfieldFeedbackKind.WALL_INVALID, px, py)
                }
                return true
            }

            PlayfieldPointerMode.BATTLE_HOLD_FIRE,
            PlayfieldPointerMode.BATTLE_DRAG_RETICLE,
            PlayfieldPointerMode.CANNON_TAP,
            PlayfieldPointerMode.KEEP_TAP,
            PlayfieldPointerMode.NONE,
            -> return true
        }
    }

    private fun executeDockControl(id: UiControlId, engine: IronQuayEngine) {
        val state = engine.state
        when (id) {
            UiControlId.DOCK_PLACE -> {
                val ghost = state.ghostPlacement
                val fx = if (ghost != null) state.grid.colToCenterX(ghost.anchorCol) else 0f
                val fy = if (ghost != null) state.grid.rowToCenterY(ghost.anchorRow) else 0f
                if (engine.placeCurrentPiece()) {
                    listener.onPlayfieldFeedback(PlayfieldFeedbackKind.WALL_PLACED, fx, fy)
                } else {
                    listener.onPlayfieldFeedback(PlayfieldFeedbackKind.WALL_INVALID, fx, fy)
                }
            }

            UiControlId.DOCK_ROTATE -> {
                if (engine.rotateGhostCw()) {
                    val ghost = state.ghostPlacement
                    val fx = if (ghost != null) state.grid.colToCenterX(ghost.anchorCol) else 0f
                    val fy = if (ghost != null) state.grid.rowToCenterY(ghost.anchorRow) else 0f
                    listener.onPlayfieldFeedback(PlayfieldFeedbackKind.WALL_ROTATED, fx, fy)
                }
            }

            UiControlId.DOCK_SKIP -> {
                engine.skipCurrentPiece()
            }

            else -> Unit
        }
    }

    private fun tryPlaceNearestCannonPad(px: Float, py: Float, engine: IronQuayEngine) {
        engine.listRecommendedCannonPads(cannonPadScratch)
        if (cannonPadScratch.isEmpty()) {
            listener.onPlayfieldFeedback(PlayfieldFeedbackKind.CANNON_INVALID, px, py)
            return
        }

        val maxSnapDistU = CANNON_SNAP_RADIUS_TILES * Tuning.TILE_SIZE
        var bestCol = -1
        var bestRow = -1
        var bestCenterDist = Float.POSITIVE_INFINITY

        for (i in cannonPadScratch.indices) {
            val pad = cannonPadScratch[i]
            val minX = pad.col * Tuning.TILE_SIZE
            val maxX = (pad.col + Tuning.CANNON_SIZE_TILES) * Tuning.TILE_SIZE
            val minY = pad.row * Tuning.TILE_SIZE
            val maxY = (pad.row + Tuning.CANNON_SIZE_TILES) * Tuning.TILE_SIZE
            val nearestX = px.coerceIn(minX, maxX)
            val nearestY = py.coerceIn(minY, maxY)
            val edgeDist = hypot(px - nearestX, py - nearestY)
            if (edgeDist > maxSnapDistU) continue

            val cx = (pad.col + 1f) * Tuning.TILE_SIZE
            val cy = (pad.row + 1f) * Tuning.TILE_SIZE
            val centerDist = hypot(px - cx, py - cy)
            if (centerDist < bestCenterDist) {
                bestCenterDist = centerDist
                bestCol = pad.col
                bestRow = pad.row
            }
        }

        if (bestCol >= 0 && engine.placeCannonAt(bestCol, bestRow)) {
            val cx = (bestCol + 1f) * Tuning.TILE_SIZE
            val cy = (bestRow + 1f) * Tuning.TILE_SIZE
            listener.onPlayfieldFeedback(PlayfieldFeedbackKind.CANNON_PLACED, cx, cy)
        } else {
            listener.onPlayfieldFeedback(PlayfieldFeedbackKind.CANNON_INVALID, px, py)
        }
    }

    private fun holdFireIntervalFor(engine: IronQuayEngine): Float {
        val active = engine.state.activeCannonCount().coerceAtLeast(1)
        val scaled = (Tuning.CANNON_RELOAD_SECONDS / active.toFloat()) * 0.85f
        return minOf(Tuning.HOLD_FIRE_INTERVAL_SECONDS, scaled)
            .coerceAtLeast(Tuning.HOLD_FIRE_MIN_INTERVAL_SECONDS)
    }

    private fun fireBattleShot(engine: IronQuayEngine, px: Float, py: Float) {
        val clampedX = px.coerceIn(0f, Tuning.PLAYFIELD_WIDTH)
        val clampedY = py.coerceIn(0f, Tuning.PLAYFIELD_HEIGHT)
        lastTapFireX = clampedX
        lastTapFireY = clampedY
        tapFirePulseTimer = TAP_FIRE_PULSE_DURATION
        val fired = engine.fireAt(clampedX, clampedY)
        listener.onPlayfieldFeedback(
            if (fired) PlayfieldFeedbackKind.SHOT_FIRED else PlayfieldFeedbackKind.SHOT_NO_READY_CANNON,
            clampedX,
            clampedY,
        )
    }

    private fun moveGhostCenteredOnPlayfield(px: Float, py: Float, engine: IronQuayEngine) {
        val state = engine.state
        val piece = state.activePiece ?: return
        val tappedCol = state.grid.worldToCol(px).coerceIn(0, state.grid.cols - 1)
        val tappedRow = state.grid.worldToRow(py).coerceIn(0, state.grid.rows - 1)
        val pieceW = PolyominoBag.widthFor(piece)
        val pieceH = PolyominoBag.heightFor(piece)
        val anchorCol = (tappedCol - (pieceW - 1) / 2).coerceIn(0, (state.grid.cols - pieceW).coerceAtLeast(0))
        val anchorRow = (tappedRow - (pieceH - 1) / 2).coerceIn(0, (state.grid.rows - pieceH).coerceAtLeast(0))
        engine.moveGhostToCell(anchorCol, anchorRow)
    }

    private fun isPointInsideActiveGhost(px: Float, py: Float, engine: IronQuayEngine): Boolean {
        val ghost = engine.state.ghostPlacement ?: return false
        val offsets = PolyominoBag.cellsFor(ghost.piece)
        var minCol = Int.MAX_VALUE
        var maxCol = Int.MIN_VALUE
        var minRow = Int.MAX_VALUE
        var maxRow = Int.MIN_VALUE
        for (i in offsets.indices) {
            val c = ghost.anchorCol + offsets[i].col
            val r = ghost.anchorRow + offsets[i].row
            if (c < minCol) minCol = c
            if (c > maxCol) maxCol = c
            if (r < minRow) minRow = r
            if (r > maxRow) maxRow = r
        }
        val minX = minCol * Tuning.TILE_SIZE - GHOST_TAP_MARGIN_U
        val maxX = (maxCol + 1) * Tuning.TILE_SIZE + GHOST_TAP_MARGIN_U
        val minY = minRow * Tuning.TILE_SIZE - GHOST_TAP_MARGIN_U
        val maxY = (maxRow + 1) * Tuning.TILE_SIZE + GHOST_TAP_MARGIN_U
        return px in minX..maxX && py in minY..maxY
    }

    private fun findActiveControlRect(
        id: UiControlId,
        engine: IronQuayEngine,
        layout: HarborViewportLayout,
        settings: IronQuaySettings,
        activeModal: ActiveModal,
    ): HitRect? {
        val state = engine.state
        layout.collectActiveControls(state.phase, activeModal, settings, controlScratch, state)
        for (i in controlScratch.indices) {
            val spec = controlScratch[i]
            if (spec.id == id && spec.enabled) {
                return spec.rect
            }
        }
        return null
    }

    private fun clearGameplayPointers() {
        playfieldPointerId = NO_POINTER
        dockPointerId = NO_POINTER
        activeDockFirePointerId = NO_POINTER
        playfieldMode = PlayfieldPointerMode.NONE
        playfieldMovedBeyondSlop = false
        battleHoldTimer = 0f
        dockFireHoldTimer = 0f
        if (pressedControlId == dockPressedControl || pressedControlId == UiControlId.DOCK_FIRE) {
            pressedControlId = null
        }
        dockPressedControl = null
    }

    private fun unscaleX(worldX: Float, layout: HarborViewportLayout): Float =
        layout.gridX + (worldX - layout.gridX) / layout.playfieldScale

    private fun unscaleY(worldY: Float, layout: HarborViewportLayout): Float =
        layout.gridY + (worldY - layout.gridY) / layout.playfieldScale

    private fun toPlayfieldX(worldX: Float, worldY: Float, layout: HarborViewportLayout): Float =
        HarborProjection.screenToPlayfieldX(unscaleX(worldX, layout), unscaleY(worldY, layout), layout.gridX, layout.gridY)

    private fun toPlayfieldY(worldX: Float, worldY: Float, layout: HarborViewportLayout): Float =
        HarborProjection.screenToPlayfieldY(unscaleX(worldX, layout), unscaleY(worldY, layout), layout.gridX, layout.gridY)

    private fun rectContainsWithSlop(rect: HitRect, x: Float, y: Float, slop: Float): Boolean =
        x >= rect.x - slop && x <= rect.x + rect.w + slop &&
            y >= rect.y - slop && y <= rect.y + rect.h + slop

    private fun isTopBarControl(id: UiControlId): Boolean = when (id) {
        UiControlId.HUD_PAUSE,
        UiControlId.HUD_MUTE,
        UiControlId.HUD_SETTINGS,
        UiControlId.HUD_HELP,
        -> true
        else -> false
    }

    private fun isDockControl(id: UiControlId): Boolean = when (id) {
        UiControlId.DOCK_PLACE,
        UiControlId.DOCK_ROTATE,
        UiControlId.DOCK_SKIP,
        UiControlId.DOCK_FIRE,
        -> true
        else -> false
    }

    companion object {
        const val NO_POINTER = -1
        const val TRACKPAD_GAIN = 1.15f
        const val TAP_SLOP_U = 10f
        const val GHOST_TAP_MARGIN_U = 14f
        const val KEEP_TAP_RADIUS_U = 52f
        const val CANNON_SNAP_RADIUS_TILES = 1.5f
        const val CONTROL_RELEASE_SLOP_U = 8f
        const val TAP_FIRE_PULSE_DURATION = 0.30f

        const val DEFAULT_RETICLE_X = Tuning.PLAYFIELD_WIDTH * 0.72f
        const val DEFAULT_RETICLE_Y = Tuning.PLAYFIELD_HEIGHT * 0.5f
    }
}
