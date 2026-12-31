package com.happypuppy.ironquay.input

import com.happypuppy.ironquay.sim.HarborPhase
import com.happypuppy.ironquay.sim.HarborProjection
import com.happypuppy.ironquay.sim.IronQuayEngine
import com.happypuppy.ironquay.sim.IronQuaySettings
import com.happypuppy.ironquay.sim.PolyominoBag
import com.happypuppy.ironquay.sim.PolyominoKind
import com.happypuppy.ironquay.sim.PolyominoPiece
import com.happypuppy.ironquay.sim.Side
import com.happypuppy.ironquay.sim.Tuning
import com.happypuppy.ironquay.sim.WallMaterial
import com.happypuppy.ironquay.ui.ActiveModal
import com.happypuppy.ironquay.ui.HarborViewportLayout
import com.happypuppy.ironquay.ui.UiControlId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IronQuayInputControllerTest {

    private class RecordingListener(
        var onControlHook: ((UiControlId) -> Unit)? = null,
    ) : IronQuayInputListener {
        val clickedControls = mutableListOf<UiControlId>()
        val feedbackEvents = mutableListOf<PlayfieldFeedbackKind>()
        var splashSkippedCount = 0

        override fun onUiControlClicked(id: UiControlId) {
            clickedControls.add(id)
            onControlHook?.invoke(id)
        }

        override fun onSplashSkipped() {
            splashSkippedCount++
        }

        override fun onPlayfieldFeedback(kind: PlayfieldFeedbackKind, playfieldX: Float, playfieldY: Float) {
            feedbackEvents.add(kind)
        }
    }

    private fun createLayout(leftHandedDock: Boolean = false): HarborViewportLayout =
        HarborViewportLayout().apply {
            recompute(
                worldW = Tuning.VIRTUAL_WIDTH,
                worldH = Tuning.VIRTUAL_HEIGHT,
                leftHandedDock = leftHandedDock,
            )
        }

    private fun enterBattlePhase(seed: Long = 42L): IronQuayEngine {
        val engine = IronQuayEngine(seed = seed)
        engine.startMatch(mapIndex = 0, seed = seed)
        assertTrue(engine.selectHomeKeep(0))
        assertEquals(HarborPhase.ARM, engine.state.phase)
        for (pad in engine.state.keeps[0].spec.starterCannonPads) {
            assertTrue(engine.placeCannonAt(pad.col, pad.row))
        }
        assertEquals(HarborPhase.BATTLE, engine.state.phase)
        return engine
    }

    private fun enterRepairPhase(seed: Long = 42L): IronQuayEngine {
        val engine = enterBattlePhase(seed)
        repeat(3000) {
            if (engine.state.phase == HarborPhase.BATTLE) {
                engine.fixedStep()
            }
        }
        assertEquals(HarborPhase.REPAIR, engine.state.phase)
        return engine
    }

    private fun activePlayerShellCount(engine: IronQuayEngine): Int =
        engine.state.shellPool.count { it.active && it.side == Side.PLAYER }

    @Test
    fun isometricTrackpadDragGlidesGhostAlongObliqueBasisAt115xGain() {
        val engine = enterRepairPhase()
        engine.state.activePiece = PolyominoPiece(PolyominoKind.CORNER_L3, rotationSteps = 0, material = WallMaterial.TIMBER_1HP)
        engine.moveGhostToCell(2, 2)

        val layout = createLayout()
        val settings = IronQuaySettings(tapPlaceWalls = false)
        val listener = RecordingListener()
        val controller = IronQuayInputController(listener)

        val startCol = engine.state.ghostCursorCol
        val startRow = engine.state.ghostCursorRow
        val startRot = engine.state.activePiece!!.rotationSteps

        val touchX = layout.gridX + 420f
        val touchY = layout.gridY + 180f
        assertTrue(controller.touchDown(touchX, touchY, 0, engine, layout, settings, ActiveModal.NONE, false))
        // Drag by 1 isometric East vector -> expected +1.15 cols, ~0 rows
        assertTrue(
            controller.touchDragged(
                touchX + HarborProjection.EAST_X,
                touchY + HarborProjection.EAST_Y,
                0,
                engine,
                layout,
                settings,
                ActiveModal.NONE,
                false,
            ),
        )
        assertEquals(startCol + IronQuayInputController.TRACKPAD_GAIN, engine.state.ghostCursorCol, 0.02f)
        assertEquals(startRow, engine.state.ghostCursorRow, 0.02f)

        assertTrue(
            controller.touchUp(
                touchX + HarborProjection.EAST_X,
                touchY + HarborProjection.EAST_Y,
                0,
                engine,
                layout,
                settings,
                ActiveModal.NONE,
                false,
            ),
        )
        assertEquals(startRot, engine.state.activePiece!!.rotationSteps)
        assertFalse(PlayfieldFeedbackKind.WALL_ROTATED in listener.feedbackEvents)
        assertFalse(PlayfieldFeedbackKind.WALL_TELEPORTED in listener.feedbackEvents)
    }

    @Test
    fun isometricTrackpadQuickTapOnGhostRotatesCwAndTapElsewhereTeleports() {
        val engine = enterRepairPhase()
        engine.state.activePiece = PolyominoPiece(PolyominoKind.HOOK_L4, rotationSteps = 0, material = WallMaterial.TIMBER_1HP)
        engine.moveGhostToCell(2, 2)

        val layout = createLayout()
        val settings = IronQuaySettings(tapPlaceWalls = false)
        val listener = RecordingListener()
        val controller = IronQuayInputController(listener)

        val ghost = requireNotNull(engine.state.ghostPlacement)
        val ghostWorldX = HarborProjection.gridToScreenX(ghost.anchorCol + 0.5f, ghost.anchorRow + 0.5f, layout.gridX)
        val ghostWorldY = HarborProjection.gridToScreenY(ghost.anchorCol + 0.5f, ghost.anchorRow + 0.5f, HarborProjection.LAND_LEVEL_Z, layout.gridY)

        controller.touchDown(ghostWorldX, ghostWorldY, 0, engine, layout, settings, ActiveModal.NONE, false)
        controller.touchDragged(ghostWorldX + 4f, ghostWorldY - 3f, 0, engine, layout, settings, ActiveModal.NONE, false)
        controller.touchUp(ghostWorldX + 4f, ghostWorldY - 3f, 0, engine, layout, settings, ActiveModal.NONE, false)

        assertEquals(1, engine.state.activePiece!!.rotationSteps)
        assertEquals(PlayfieldFeedbackKind.WALL_ROTATED, listener.feedbackEvents.last())

        val farWorldX = HarborProjection.gridToScreenX(8.5f, 10.5f, layout.gridX)
        val farWorldY = HarborProjection.gridToScreenY(8.5f, 10.5f, HarborProjection.LAND_LEVEL_Z, layout.gridY)
        controller.touchDown(farWorldX, farWorldY, 0, engine, layout, settings, ActiveModal.NONE, false)
        controller.touchUp(farWorldX, farWorldY, 0, engine, layout, settings, ActiveModal.NONE, false)

        assertEquals(1, engine.state.activePiece!!.rotationSteps)
        assertEquals(PlayfieldFeedbackKind.WALL_TELEPORTED, listener.feedbackEvents.last())
        val movedGhost = requireNotNull(engine.state.ghostPlacement)
        val pieceW = PolyominoBag.widthFor(movedGhost.piece)
        val pieceH = PolyominoBag.heightFor(movedGhost.piece)
        assertEquals(8 - (pieceW - 1) / 2, movedGhost.anchorCol)
        assertEquals(10 - (pieceH - 1) / 2, movedGhost.anchorRow)
    }

    @Test
    fun isometricTapPlaceMovesAndPlacesWallOnExactAngledTile() {
        val engine = enterRepairPhase()
        engine.state.activePiece = PolyominoPiece(PolyominoKind.SINGLE_1X1, rotationSteps = 0, material = WallMaterial.TIMBER_1HP)
        engine.moveGhostToCell(0, 0)

        val targetCol = 1
        val targetRow = 2
        assertTrue(engine.state.grid.cell(targetCol, targetRow).isBuildableForWall())

        val layout = createLayout()
        val settings = IronQuaySettings(tapPlaceWalls = true)
        val listener = RecordingListener()
        val controller = IronQuayInputController(listener)

        val wallsBefore = engine.state.wallsPlacedTotal
        val tx = HarborProjection.gridToScreenX(targetCol + 0.5f, targetRow + 0.5f, layout.gridX)
        val ty = HarborProjection.gridToScreenY(targetCol + 0.5f, targetRow + 0.5f, HarborProjection.LAND_LEVEL_Z, layout.gridY)

        controller.touchDown(tx, ty, 0, engine, layout, settings, ActiveModal.NONE, false)
        controller.touchUp(tx, ty, 0, engine, layout, settings, ActiveModal.NONE, false)

        assertEquals(wallsBefore + 1, engine.state.wallsPlacedTotal)
        assertTrue(engine.state.grid.cell(targetCol, targetRow).hasIntactWall)
        assertEquals(PlayfieldFeedbackKind.WALL_PLACED, listener.feedbackEvents.last())
    }

    @Test
    fun battleTapToFireAndHoldToTrackFiresOn022sCadence() {
        val engine = enterBattlePhase(seed = 11L)
        val layout = createLayout()
        val settings = IronQuaySettings(reticleAiming = false)
        val listener = RecordingListener()
        val controller = IronQuayInputController(listener)

        val aim1ColF = 17.5f
        val aim1RowF = 6.5f
        val aim1X = HarborProjection.gridToScreenX(aim1ColF, aim1RowF, layout.gridX)
        val aim1Y = HarborProjection.gridToScreenY(aim1ColF, aim1RowF, HarborProjection.LAND_LEVEL_Z, layout.gridY)
        controller.touchDown(aim1X, aim1Y, 0, engine, layout, settings, ActiveModal.NONE, false)
        assertEquals(1, activePlayerShellCount(engine))
        assertEquals(aim1ColF * Tuning.TILE_SIZE, controller.lastTapFireX, 0.25f)
        assertEquals(aim1RowF * Tuning.TILE_SIZE, controller.lastTapFireY, 0.25f)

        controller.update(0.10f, engine, settings, ActiveModal.NONE, false)
        assertEquals(1, activePlayerShellCount(engine))

        val aim2ColF = 19.5f
        val aim2RowF = 8.5f
        val aim2X = HarborProjection.gridToScreenX(aim2ColF, aim2RowF, layout.gridX)
        val aim2Y = HarborProjection.gridToScreenY(aim2ColF, aim2RowF, HarborProjection.LAND_LEVEL_Z, layout.gridY)
        controller.touchDragged(aim2X, aim2Y, 0, engine, layout, settings, ActiveModal.NONE, false)
        controller.update(0.13f, engine, settings, ActiveModal.NONE, false)
        assertEquals(2, activePlayerShellCount(engine))
        assertEquals(aim2ColF * Tuning.TILE_SIZE, controller.lastTapFireX, 0.25f)
        assertEquals(aim2RowF * Tuning.TILE_SIZE, controller.lastTapFireY, 0.25f)

        controller.update(0.22f, engine, settings, ActiveModal.NONE, false)
        assertEquals(3, activePlayerShellCount(engine))

        controller.touchUp(aim2X, aim2Y, 0, engine, layout, settings, ActiveModal.NONE, false)
        assertFalse(controller.isHoldingBattleFire)
    }

    @Test
    fun battleDragReticleAndMultiTouchDockFireArePointerIsolated() {
        val engine = enterBattlePhase(seed = 23L)
        val layout = createLayout()
        val settings = IronQuaySettings(reticleAiming = true)
        val listener = RecordingListener()
        val controller = IronQuayInputController(listener)

        val sx0 = HarborProjection.gridToScreenX(16.5f, 5.5f, layout.gridX)
        val sy0 = HarborProjection.gridToScreenY(16.5f, 5.5f, HarborProjection.LAND_LEVEL_Z, layout.gridY)
        val sx1 = HarborProjection.gridToScreenX(18.5f, 7.5f, layout.gridX)
        val sy1 = HarborProjection.gridToScreenY(18.5f, 7.5f, HarborProjection.LAND_LEVEL_Z, layout.gridY)

        controller.touchDown(sx0, sy0, 0, engine, layout, settings, ActiveModal.NONE, false)
        controller.touchDragged(sx1, sy1, 0, engine, layout, settings, ActiveModal.NONE, false)
        assertEquals(0, activePlayerShellCount(engine))
        assertEquals(18.5f * Tuning.TILE_SIZE, controller.reticlePlayfieldX, 0.25f)
        assertEquals(7.5f * Tuning.TILE_SIZE, controller.reticlePlayfieldY, 0.25f)

        val fireRect = layout.rectOf(UiControlId.DOCK_FIRE)
        controller.touchDown(fireRect.centerX, fireRect.centerY, 1, engine, layout, settings, ActiveModal.NONE, false)
        assertEquals(1, activePlayerShellCount(engine))
        assertTrue(UiControlId.DOCK_FIRE in listener.clickedControls)

        val sx2 = HarborProjection.gridToScreenX(20.5f, 9.5f, layout.gridX)
        val sy2 = HarborProjection.gridToScreenY(20.5f, 9.5f, HarborProjection.LAND_LEVEL_Z, layout.gridY)
        controller.touchDragged(sx2, sy2, 0, engine, layout, settings, ActiveModal.NONE, false)
        controller.update(0.23f, engine, settings, ActiveModal.NONE, false)
        assertEquals(2, activePlayerShellCount(engine))
        assertEquals(20.5f * Tuning.TILE_SIZE, controller.lastTapFireX, 0.25f)

        controller.touchUp(fireRect.centerX, fireRect.centerY, 1, engine, layout, settings, ActiveModal.NONE, false)
        assertFalse(controller.isHoldingBattleFire)
    }

    @Test
    fun repairMultiTouchIsolatesPlayfieldDragFromDockRotateAndPlace() {
        val engine = enterRepairPhase()
        engine.state.activePiece = PolyominoPiece(PolyominoKind.CORNER_L3, rotationSteps = 0, material = WallMaterial.TIMBER_1HP)
        engine.moveGhostToCell(0, 1)

        val layout = createLayout()
        val settings = IronQuaySettings(tapPlaceWalls = false)
        val listener = RecordingListener()
        val controller = IronQuayInputController(listener)

        val px = layout.gridX + 400f
        val py = layout.gridY + 200f
        controller.touchDown(px, py, 0, engine, layout, settings, ActiveModal.NONE, false)
        controller.touchDragged(px + HarborProjection.EAST_X, py + HarborProjection.EAST_Y, 0, engine, layout, settings, ActiveModal.NONE, false)
        val colAfterDrag1 = engine.state.ghostCursorCol

        val rotRect = layout.rectOf(UiControlId.DOCK_ROTATE)
        controller.touchDown(rotRect.centerX, rotRect.centerY, 1, engine, layout, settings, ActiveModal.NONE, false)
        controller.touchUp(rotRect.centerX, rotRect.centerY, 1, engine, layout, settings, ActiveModal.NONE, false)
        assertEquals(1, engine.state.activePiece!!.rotationSteps)
        assertTrue(UiControlId.DOCK_ROTATE in listener.clickedControls)

        controller.touchDragged(px + HarborProjection.EAST_X * 2f, py + HarborProjection.EAST_Y * 2f, 0, engine, layout, settings, ActiveModal.NONE, false)
        assertTrue(engine.state.ghostCursorCol > colAfterDrag1)

        engine.state.activePiece = PolyominoPiece(PolyominoKind.SINGLE_1X1, rotationSteps = 0, material = WallMaterial.TIMBER_1HP)
        engine.moveGhostToCell(0, 1)
        val wallsBefore = engine.state.wallsPlacedTotal
        val placeRect = layout.rectOf(UiControlId.DOCK_PLACE)
        controller.touchDown(placeRect.centerX, placeRect.centerY, 1, engine, layout, settings, ActiveModal.NONE, false)
        controller.touchUp(placeRect.centerX, placeRect.centerY, 1, engine, layout, settings, ActiveModal.NONE, false)

        assertEquals(wallsBefore + 1, engine.state.wallsPlacedTotal)
        assertTrue(UiControlId.DOCK_PLACE in listener.clickedControls)
    }

    @Test
    fun leftHandedDockMirrorsDockAndPlayfieldHitboxesCleanly() {
        val engine = enterRepairPhase()
        engine.state.activePiece = PolyominoPiece(PolyominoKind.BAR_1X3, rotationSteps = 0, material = WallMaterial.TIMBER_1HP)
        engine.moveGhostToCell(1, 1)

        val layout = createLayout(leftHandedDock = true)
        assertTrue("Dock must be left of playfield", layout.dockX + Tuning.DOCK_WIDTH < layout.gridX)

        val settings = IronQuaySettings(leftHandedDock = true, tapPlaceWalls = false)
        val listener = RecordingListener()
        val controller = IronQuayInputController(listener)

        val rotRect = layout.rectOf(UiControlId.DOCK_ROTATE)
        assertTrue(rotRect.centerX < layout.gridX)
        controller.touchDown(rotRect.centerX, rotRect.centerY, 0, engine, layout, settings, ActiveModal.NONE, false)
        controller.touchUp(rotRect.centerX, rotRect.centerY, 0, engine, layout, settings, ActiveModal.NONE, false)
        assertEquals(1, engine.state.activePiece!!.rotationSteps)

        val wx = HarborProjection.gridToScreenX(8.5f, 6.5f, layout.gridX)
        val wy = HarborProjection.gridToScreenY(8.5f, 6.5f, HarborProjection.LAND_LEVEL_Z, layout.gridY)
        controller.touchDown(wx, wy, 0, engine, layout, settings, ActiveModal.NONE, false)
        controller.touchUp(wx, wy, 0, engine, layout, settings, ActiveModal.NONE, false)
        assertNotEquals(1, engine.state.ghostPlacement!!.anchorCol)
        assertEquals(PlayfieldFeedbackKind.WALL_TELEPORTED, listener.feedbackEvents.last())
    }

    @Test
    fun strictSplashAndModalTouchIsolationNeverLeaksIntoGameplay() {
        val engine = enterBattlePhase(seed = 37L)
        val layout = createLayout()
        val settings = IronQuaySettings(reticleAiming = false)
        var activeModal = ActiveModal.NONE
        var splashActive = true

        val listener = RecordingListener { id ->
            if (id == UiControlId.PAUSE_RESUME) {
                activeModal = ActiveModal.NONE
            }
        }
        val controller = IronQuayInputController(listener)

        val seaX = HarborProjection.gridToScreenX(18.5f, 6.5f, layout.gridX)
        val seaY = HarborProjection.gridToScreenY(18.5f, 6.5f, HarborProjection.LAND_LEVEL_Z, layout.gridY)
        controller.touchDown(seaX, seaY, 0, engine, layout, settings, activeModal, splashActive = true)
        assertEquals(1, listener.splashSkippedCount)
        assertEquals(0, activePlayerShellCount(engine))
        splashActive = false
        controller.touchDragged(seaX + 20f, seaY, 0, engine, layout, settings, activeModal, splashActive)
        controller.touchUp(seaX + 20f, seaY, 0, engine, layout, settings, activeModal, splashActive)
        assertEquals(0, activePlayerShellCount(engine))

        activeModal = ActiveModal.PAUSE
        layout.recompute(Tuning.VIRTUAL_WIDTH, Tuning.VIRTUAL_HEIGHT, modal = activeModal)
        controller.touchDown(seaX, seaY, 0, engine, layout, settings, activeModal, splashActive = false)
        controller.touchUp(seaX, seaY, 0, engine, layout, settings, activeModal, splashActive = false)
        assertEquals(0, activePlayerShellCount(engine))

        val resumeRect = layout.rectOf(UiControlId.PAUSE_RESUME)
        controller.touchDown(resumeRect.centerX, resumeRect.centerY, 0, engine, layout, settings, activeModal, splashActive = false)
        controller.touchUp(resumeRect.centerX, resumeRect.centerY, 0, engine, layout, settings, activeModal, splashActive = false)
        assertEquals(ActiveModal.NONE, activeModal)
        assertEquals(0, activePlayerShellCount(engine))

        activeModal = ActiveModal.SETTINGS
        layout.recompute(Tuning.VIRTUAL_WIDTH, Tuning.VIRTUAL_HEIGHT, modal = activeModal)
        val wallToggleRect = layout.rectOf(UiControlId.SETTINGS_WALL_MODE)
        controller.touchDown(wallToggleRect.centerX, wallToggleRect.centerY, 0, engine, layout, settings, activeModal, splashActive = false)
        activeModal = ActiveModal.NONE
        controller.touchUp(seaX, seaY, 0, engine, layout, settings, activeModal, splashActive = false)
        assertEquals(0, activePlayerShellCount(engine))

        controller.touchDown(seaX, seaY, 0, engine, layout, settings, ActiveModal.NONE, splashActive = false)
        assertEquals(1, activePlayerShellCount(engine))
        activeModal = ActiveModal.PAUSE
        controller.update(0.50f, engine, settings, activeModal, splashActive = false)
        assertEquals(1, activePlayerShellCount(engine))
        assertFalse(controller.isHoldingBattleFire)
    }

    @Test
    fun isometricSelectKeepAndManualArmCannonPlacementTransitionToBattle() {
        val engine = IronQuayEngine(seed = 55L)
        engine.startMatch(mapIndex = 0, seed = 55L)
        assertEquals(HarborPhase.SELECT_KEEP, engine.state.phase)

        val layout = createLayout()
        val settings = IronQuaySettings()
        val listener = RecordingListener()
        val controller = IronQuayInputController(listener)

        // Tap Keep 1's projected 45-degree tower -> enters 12s manual ARM with 3 pending cannons.
        val keep1 = engine.state.keeps[1]
        val keepScreenX = HarborProjection.playfieldToScreenX(keep1.centerX, keep1.centerY, layout.gridX)
        val keepScreenY = HarborProjection.playfieldToScreenY(keep1.centerX, keep1.centerY, HarborProjection.KEEP_TOWER_HEIGHT * 0.5f, layout.gridY)
        controller.touchDown(keepScreenX, keepScreenY, 0, engine, layout, settings, ActiveModal.NONE, false)
        controller.touchUp(keepScreenX, keepScreenY, 0, engine, layout, settings, ActiveModal.NONE, false)
        assertEquals(HarborPhase.ARM, engine.state.phase)
        assertEquals(3, engine.state.pendingCannonsToPlace)
        assertEquals(0, engine.state.aliveCannonCount())
        assertEquals(PlayfieldFeedbackKind.KEEP_SELECTED, listener.feedbackEvents.last())

        // Manually tap all 3 starter cannon pads inside the courtyard -> enters BATTLE!
        for (pad in keep1.spec.starterCannonPads) {
            val padScreenX = HarborProjection.gridToScreenX(pad.col + 1f, pad.row + 1f, layout.gridX)
            val padScreenY = HarborProjection.gridToScreenY(pad.col + 1f, pad.row + 1f, HarborProjection.LAND_LEVEL_Z, layout.gridY)
            controller.touchDown(padScreenX, padScreenY, 0, engine, layout, settings, ActiveModal.NONE, false)
            controller.touchUp(padScreenX, padScreenY, 0, engine, layout, settings, ActiveModal.NONE, false)
        }
        assertEquals(HarborPhase.BATTLE, engine.state.phase)
        assertEquals(3, engine.state.activeCannonCount())
        assertEquals(0, engine.state.pendingCannonsToPlace)
    }

    @Test
    fun armTapNearMiddleOfStarterCourtyardSnapsToNonStrandingPad() {
        val engine = IronQuayEngine(seed = 66L)
        engine.startMatch(mapIndex = 0, seed = 66L)
        assertTrue(engine.selectHomeKeep(0)) // North Bluff interior cols 3..6, rows 9..12
        val layout = createLayout()
        val settings = IronQuaySettings()
        val listener = RecordingListener()
        val controller = IronQuayInputController(listener)

        // Tap directly over the stranding middle coordinate (4, 9) -> must snap to non-stranding pad!
        val midX = HarborProjection.gridToScreenX(5.0f, 10.0f, layout.gridX)
        val midY = HarborProjection.gridToScreenY(5.0f, 10.0f, HarborProjection.LAND_LEVEL_Z, layout.gridY)
        controller.touchDown(midX, midY, 0, engine, layout, settings, ActiveModal.NONE, false)
        controller.touchUp(midX, midY, 0, engine, layout, settings, ActiveModal.NONE, false)
        assertEquals(1, engine.state.aliveCannonCount())
        val placed = engine.state.cannons[0]
        assertFalse("Must not snap onto stranding pad (4, 9)", placed.col == 4 && placed.row == 9)

        // Remaining 2 starter cannons must still fit cleanly.
        val pads = mutableListOf<com.happypuppy.ironquay.sim.GridCoord>()
        repeat(2) {
            engine.listRecommendedCannonPads(pads)
            assertTrue(pads.isNotEmpty())
            assertTrue(engine.placeCannonAt(pads[0].col, pads[0].row))
        }
        assertEquals(HarborPhase.BATTLE, engine.state.phase)
        assertEquals(3, engine.state.aliveCannonCount())
    }

    @Test
    fun singleTileTapPlaceHitsExactIntendedCellAcrossExpandedLandFootprint() {
        val layout = createLayout()
        val settings = IronQuaySettings(tapPlaceWalls = true)

        for (mapIdx in 0 until com.happypuppy.ironquay.sim.HarborMapCatalog.MAP_COUNT) {
            val engine = IronQuayEngine(seed = 88L + mapIdx)
            engine.startMatch(mapIndex = mapIdx, seed = 88L + mapIdx)
            assertTrue(engine.selectHomeKeep(0))
            for (pad in engine.state.keeps[0].spec.starterCannonPads) {
                assertTrue(engine.placeCannonAt(pad.col, pad.row))
            }
            repeat(3000) {
                if (engine.state.phase == HarborPhase.BATTLE) engine.fixedStep()
            }
            assertEquals(HarborPhase.REPAIR, engine.state.phase)

            val controller = IronQuayInputController(RecordingListener())
            // Sample interior, coastal, and perimeter buildable land cells across the 27x15 map.
            var tested = 0
            for (r in 0 until Tuning.GRID_ROWS step 2) {
                for (c in 0 until Tuning.GRID_COLS step 3) {
                    if (!engine.state.grid.cell(c, r).isBuildableForWall()) continue
                    engine.state.activePiece = PolyominoPiece(PolyominoKind.SINGLE_1X1, 0, WallMaterial.TIMBER_1HP)
                    val tx = HarborProjection.gridToScreenX(c + 0.5f, r + 0.5f, layout.gridX)
                    val ty = HarborProjection.gridToScreenY(c + 0.5f, r + 0.5f, HarborProjection.LAND_LEVEL_Z, layout.gridY)
                    assertTrue("Buildable cell ($c,$r) on map $mapIdx must lie inside playfieldRect", layout.playfieldRect.contains(tx, ty))
                    controller.touchDown(tx, ty, 0, engine, layout, settings, ActiveModal.NONE, false)
                    controller.touchUp(tx, ty, 0, engine, layout, settings, ActiveModal.NONE, false)
                    assertTrue("1x1 Tap-Place must place wall on exact cell ($c,$r) on map $mapIdx", engine.state.grid.cell(c, r).hasIntactWall)
                    tested++
                }
            }
            assertTrue("Expected >= 25 sampled buildable cells on map $mapIdx (tested $tested)", tested >= 25)
        }
    }

    @Test
    fun holdFireCadenceScalesFasterForEightPlusCannons() {
        val engine = enterBattlePhase(seed = 77L)
        // Add 6 more active cannons (9 total) to verify dynamic hold-fire beats 0.22s cap.
        for (i in 0 until 6) {
            val extra = com.happypuppy.ironquay.sim.CannonEntity(id = 100 + i, col = 1, row = 2 + i)
            extra.active = true
            extra.alive = true
            engine.state.cannons.add(extra)
        }
        assertEquals(9, engine.state.activeCannonCount())

        val layout = createLayout()
        val settings = IronQuaySettings(reticleAiming = false)
        val controller = IronQuayInputController(RecordingListener())

        val aimX = HarborProjection.gridToScreenX(18.5f, 6.5f, layout.gridX)
        val aimY = HarborProjection.gridToScreenY(18.5f, 6.5f, HarborProjection.LAND_LEVEL_Z, layout.gridY)
        controller.touchDown(aimX, aimY, 0, engine, layout, settings, ActiveModal.NONE, false)
        assertEquals(1, activePlayerShellCount(engine))

        // At 0.22s fixed cadence, 0.36s would fire only 1 additional shot (2 total).
        // With dynamic scaling (1.60 / 9 * 0.85 = 0.151s), 0.36s fires 2 additional shots (3 total)!
        controller.update(0.36f, engine, settings, ActiveModal.NONE, false)
        assertTrue("Expected >= 3 shells in 0.36s with 9 active cannons", activePlayerShellCount(engine) >= 3)
    }

    @Test
    fun scaledPlayfieldWithLeftCutoutMapsTapsAndTrackpadDragsAccurately() {
        for (leftHanded in listOf(false, true)) {
            val layout = HarborViewportLayout().apply {
                recompute(
                    worldW = Tuning.VIRTUAL_WIDTH,
                    worldH = Tuning.VIRTUAL_HEIGHT,
                    safeLeft = 71f,
                    safeRight = 0f,
                    leftHandedDock = leftHanded,
                )
            }
            assertTrue("Expected scaled playfield under 889u safe width", layout.playfieldScale < 1f)

            val engine = IronQuayEngine(seed = 123L)
            engine.startMatch(mapIndex = 0, seed = 123L)
            val keep = engine.state.keeps[1]
            val keepSx = layout.gridX + HarborProjection.playfieldToScreenX(keep.centerX, keep.centerY, 0f) * layout.playfieldScale
            val keepSy = layout.gridY + HarborProjection.playfieldToScreenY(
                keep.centerX,
                keep.centerY,
                HarborProjection.KEEP_TOWER_HEIGHT * 0.5f,
                0f,
            ) * layout.playfieldScale
            assertTrue("Keep screen coord must lie inside scaled playfieldRect", layout.playfieldRect.contains(keepSx, keepSy))

            val controller = IronQuayInputController(RecordingListener())
            val tapSettings = IronQuaySettings(tapPlaceWalls = true, leftHandedDock = leftHanded)
            controller.touchDown(keepSx, keepSy, 0, engine, layout, tapSettings, ActiveModal.NONE, false)
            controller.touchUp(keepSx, keepSy, 0, engine, layout, tapSettings, ActiveModal.NONE, false)
            assertEquals("Expected KEEP tap on scaled playfield to enter ARM", HarborPhase.ARM, engine.state.phase)

            // Place all starter cannons via scaled screen coordinates.
            for (pad in keep.spec.starterCannonPads) {
                val px = layout.gridX + HarborProjection.gridToScreenX(pad.col + 1f, pad.row + 1f, 0f) * layout.playfieldScale
                val py = layout.gridY + HarborProjection.gridToScreenY(pad.col + 1f, pad.row + 1f, HarborProjection.LAND_LEVEL_Z, 0f) * layout.playfieldScale
                controller.touchDown(px, py, 0, engine, layout, tapSettings, ActiveModal.NONE, false)
                controller.touchUp(px, py, 0, engine, layout, tapSettings, ActiveModal.NONE, false)
            }
            assertEquals("Expected manual ARM placements to enter BATTLE", HarborPhase.BATTLE, engine.state.phase)

            repeat(3000) {
                if (engine.state.phase == HarborPhase.BATTLE) engine.fixedStep()
            }
            assertEquals(HarborPhase.REPAIR, engine.state.phase)

            // Sample buildable cells across the scaled playfield using Tap-Place.
            var tested = 0
            for (r in 0 until Tuning.GRID_ROWS step 3) {
                for (c in 0 until Tuning.GRID_COLS step 4) {
                    if (!engine.state.grid.cell(c, r).isBuildableForWall()) continue
                    engine.state.activePiece = PolyominoPiece(PolyominoKind.SINGLE_1X1, 0, WallMaterial.TIMBER_1HP)
                    val tx = layout.gridX + HarborProjection.gridToScreenX(c + 0.5f, r + 0.5f, 0f) * layout.playfieldScale
                    val ty = layout.gridY + HarborProjection.gridToScreenY(c + 0.5f, r + 0.5f, HarborProjection.LAND_LEVEL_Z, 0f) * layout.playfieldScale
                    assertTrue("Scaled cell ($c,$r) must lie inside playfieldRect", layout.playfieldRect.contains(tx, ty))
                    controller.touchDown(tx, ty, 0, engine, layout, tapSettings, ActiveModal.NONE, false)
                    controller.touchUp(tx, ty, 0, engine, layout, tapSettings, ActiveModal.NONE, false)
                    assertTrue("Scaled Tap-Place must hit exact cell ($c,$r) lh=$leftHanded", engine.state.grid.cell(c, r).hasIntactWall)
                    tested++
                }
            }
            assertTrue("Expected >= 12 sampled buildable cells (tested $tested)", tested >= 12)

            // Verify Trackpad drag delta scales inversely with playfieldScale.
            val trackpadSettings = IronQuaySettings(tapPlaceWalls = false, leftHandedDock = leftHanded)
            engine.state.activePiece = PolyominoPiece(PolyominoKind.SINGLE_1X1, 0, WallMaterial.TIMBER_1HP)
            engine.moveGhostToFractional(4.5f, 7.5f)
            val startCol = engine.state.ghostCursorCol
            val startX = layout.gridX + 300f * layout.playfieldScale
            val startY = layout.gridY + 200f * layout.playfieldScale
            controller.touchDown(startX, startY, 0, engine, layout, trackpadSettings, ActiveModal.NONE, false)
            controller.touchDragged(
                startX + HarborProjection.EAST_X * layout.playfieldScale * 2f,
                startY + HarborProjection.EAST_Y * layout.playfieldScale * 2f,
                0,
                engine,
                layout,
                trackpadSettings,
                ActiveModal.NONE,
                false,
            )
            controller.touchUp(
                startX + HarborProjection.EAST_X * layout.playfieldScale * 2f,
                startY + HarborProjection.EAST_Y * layout.playfieldScale * 2f,
                0,
                engine,
                layout,
                trackpadSettings,
                ActiveModal.NONE,
                false,
            )
            val expectedDelta = 2f * 1.15f
            assertEquals("Trackpad drag should scale 1:1 with visual tiles", startCol + expectedDelta, engine.state.ghostCursorCol, 0.05f)
        }
    }
}
