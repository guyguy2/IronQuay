package com.happypuppy.ironquay.render

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Matrix4
import com.happypuppy.ironquay.sim.CannonEntity
import com.happypuppy.ironquay.sim.GhostPlacement
import com.happypuppy.ironquay.sim.GridCoord
import com.happypuppy.ironquay.sim.HarborBallistics
import com.happypuppy.ironquay.sim.HarborEnclosureSystem
import com.happypuppy.ironquay.sim.HarborGrid
import com.happypuppy.ironquay.sim.HarborPhase
import com.happypuppy.ironquay.sim.HarborProjection
import com.happypuppy.ironquay.sim.HarborState
import com.happypuppy.ironquay.sim.KeepEntity
import com.happypuppy.ironquay.sim.PolyominoBag
import com.happypuppy.ironquay.sim.SapperEntity
import com.happypuppy.ironquay.sim.ShellEntity
import com.happypuppy.ironquay.sim.ShipEntity
import com.happypuppy.ironquay.sim.ShipKind
import com.happypuppy.ironquay.sim.Side
import com.happypuppy.ironquay.sim.TileTerrain
import com.happypuppy.ironquay.sim.Tuning
import com.happypuppy.ironquay.sim.VfxKind
import com.happypuppy.ironquay.sim.WallMaterial
import com.happypuppy.ironquay.ui.HarborThemeGdxColors
import com.happypuppy.ironquay.ui.IronQuayTypography
import com.happypuppy.ironquay.ui.IronQuayUiPalette
import com.happypuppy.ironquay.ui.IronQuayUiPrimitives
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Allocation-free 45-degree oblique-isometric Mediterranean Cliff & Limestone Bastion diorama
 * renderer for Iron Quay.
 *
 * Uses [HarborProjection] with strict diagonal-sweep (`s = col + (rows - 1 - row)`) back-to-front
 * painter's ordering so 1x1 extruded walls, 2x2 tall battlemented Keeps, 2x2 elevated brass
 * cannons, floating 3D ships, and marching sappers never z-fight and incur zero per-frame heap
 * allocations.
 */
internal class IsoHarborWorldRenderer {

    // Pre-allocated scratch buffers & colors (zero heap allocations inside render()).
    private val arcBuf = FloatArray(3)
    private val tmpColor = Color(1f, 1f, 1f, 1f)
    private val ghostBucketCells = IntArray(8)

    // --- Mediterranean Cliff & Limestone 3D Shading Palette ---
    private val inkOutline = IronQuayUiPalette.rgb(Tuning.INK_OUTLINE_HEX)
    private val shadowGround = Color(0.08f, 0.14f, 0.20f, 0.28f)
    private val shadowDeep = Color(0.04f, 0.10f, 0.16f, 0.40f)

    private val cliffSouth = Color(0.79f, 0.60f, 0.37f, 1f)
    private val cliffSouthDark = Color(0.66f, 0.47f, 0.27f, 1f)
    private val cliffEast = Color(0.60f, 0.43f, 0.25f, 1f)
    private val cliffEastDark = Color(0.47f, 0.33f, 0.18f, 1f)
    private val plinthEarthSouth = Color(0.55f, 0.39f, 0.24f, 1f)
    private val plinthWaterSouth = Color(0.06f, 0.33f, 0.48f, 0.94f)
    private val plinthWaterEast = Color(0.04f, 0.24f, 0.38f, 0.96f)

    private val oliveDark = Color(0.36f, 0.46f, 0.24f, 0.85f)
    private val oliveLight = Color(0.48f, 0.58f, 0.32f, 0.85f)

    // 1-HP breachable limestone-and-timber bastion walls (standard baseline)
    private val wall1Top = Color(0.93f, 0.89f, 0.80f, 1f)
    private val wall1South = Color(0.82f, 0.75f, 0.62f, 1f)
    private val wall1East = Color(0.63f, 0.56f, 0.44f, 1f)
    private val wall1TimberCap = Color(0.66f, 0.44f, 0.22f, 1f)
    private val wall1TimberDark = Color(0.48f, 0.31f, 0.15f, 1f)
    private val wallMortar = Color(0.50f, 0.43f, 0.33f, 0.62f)

    // 2-HP reinforced gilded brass walls (reserved for future upgrades/events)
    private val wall2Top = Color(0.96f, 0.93f, 0.85f, 1f)
    private val wall2South = Color(0.85f, 0.78f, 0.64f, 1f)
    private val wall2East = Color(0.66f, 0.59f, 0.46f, 1f)
    private val wall2BrassTrim = Color(0.87f, 0.56f, 0.20f, 1f)
    private val wall2BrassBright = Color(0.99f, 0.87f, 0.45f, 1f)

    private val keepWallTop = Color(0.96f, 0.93f, 0.86f, 1f)
    private val keepWallSouth = Color(0.88f, 0.82f, 0.70f, 1f)
    private val keepWallEast = Color(0.68f, 0.62f, 0.50f, 1f)
    private val keepRoofSouthClaimed = Color(0.16f, 0.44f, 0.76f, 1f)
    private val keepRoofEastClaimed = Color(0.10f, 0.30f, 0.56f, 1f)
    private val keepRoofSouthNeutral = Color(0.49f, 0.56f, 0.63f, 1f)
    private val keepRoofEastNeutral = Color(0.35f, 0.41f, 0.48f, 1f)
    private val terracottaTrim = Color(0.80f, 0.36f, 0.21f, 1f)
    private val terracottaDark = Color(0.59f, 0.24f, 0.14f, 1f)

    private val cannonStoneTop = Color(0.82f, 0.78f, 0.70f, 1f)
    private val cannonStoneSouth = Color(0.67f, 0.62f, 0.54f, 1f)
    private val cannonStoneEast = Color(0.50f, 0.46f, 0.40f, 1f)
    private val cannonInactive = Color(0.47f, 0.52f, 0.58f, 1f)
    private val timberCarriage = Color(0.56f, 0.35f, 0.19f, 1f)

    private val rivalRed = IronQuayUiPalette.rgb(Tuning.RIVAL_FACTION_HEX)
    private val rivalRedDark = Color(0.58f, 0.17f, 0.18f, 1f)
    private val rivalRedDeep = Color(0.40f, 0.11f, 0.12f, 1f)
    private val rivalDeck = Color(0.66f, 0.45f, 0.27f, 1f)
    private val sailCream = Color(0.99f, 0.96f, 0.89f, 1f)
    private val sailShade = Color(0.85f, 0.80f, 0.70f, 1f)
    private val ironcladHull = Color(0.31f, 0.37f, 0.44f, 1f)
    private val ironcladDark = Color(0.20f, 0.24f, 0.30f, 1f)
    private val ironcladTop = Color(0.46f, 0.53f, 0.60f, 1f)
    private val darkIron = Color(0.18f, 0.21f, 0.26f, 1f)
    private val hitFlashWhite = Color(1f, 0.99f, 0.95f, 1f)
    private val cottonWhite = Color(0.98f, 0.99f, 1.0f, 1f)
    private val emberOrange = Color(0.98f, 0.48f, 0.12f, 1f)
    private val craterChar = IronQuayUiPalette.rgb(Tuning.CRATER_CHAR_HEX)
    private val craterAsh = Color(0.43f, 0.37f, 0.34f, 1f)
    private val breachArrow = IronQuayUiPalette.rgb(Tuning.BREACH_ARROW_HEX)
    private val ghostValid = IronQuayUiPalette.rgb(Tuning.GHOST_VALID_HEX)
    private val ghostInvalid = IronQuayUiPalette.rgb(Tuning.GHOST_INVALID_HEX)
    private val worldTransform = Matrix4()
    private val identityMatrix = Matrix4()

    fun render(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        fontScaleFactor: Float,
        theme: HarborThemeGdxColors,
        state: HarborState,
        vfxPool: Array<IronQuayWorldRenderer.VfxInstance>,
        gridX: Float,
        gridY: Float,
        playfieldScale: Float = 1f,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        waveT: Float,
        reducedMotion: Boolean,
        showReticle: Boolean,
        reticlePlayfieldX: Float,
        reticlePlayfieldY: Float,
        tapPulseX: Float,
        tapPulseY: Float,
        tapPulseTimer: Float,
        cannonPads: List<GridCoord>,
    ) {
        val grid = state.grid

        IronQuayUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)

        // 1. Sunlit Mediterranean sea & sky horizon filling full ExtendViewport (zero pillarboxes).
        drawMediterraneanBackdrop(shapes, theme, leftX, bottomY, worldW, worldH, waveT)

        // When safe width constrains the harbor (< 944u), uniformly scale the diorama frame around (gridX, gridY).
        val scaled = playfieldScale < 0.9999f
        val localGridX = if (scaled) 0f else gridX
        val localGridY = if (scaled) 0f else gridY
        if (scaled) {
            shapes.end()
            worldTransform.idt().translate(gridX, gridY, 0f).scale(playfieldScale, playfieldScale, 1f)
            shapes.transformMatrix = worldTransform
            shapes.begin(ShapeRenderer.ShapeType.Filled)
        }

        // 2. Soft drop shadow + 3D cutaway plinth under the angled 25x14 harbor diorama slab.
        drawDioramaPlinth(shapes, grid, localGridX, localGridY)

        // 3. Back-to-front terrain & sea plane + 10u limestone coastal cliffs + courtyards + craters.
        drawTerrainAndCliffs(shapes, theme, state, localGridX, localGridY, waveT, reducedMotion)

        // 4. Crisp angled alignment grid during placement phases.
        if (state.phase == HarborPhase.REPAIR || state.phase == HarborPhase.ARM) {
            drawIsoPlacementGrid(shapes, theme, grid, localGridX, localGridY)
        }

        // 5. Valid 2x2 cannon pad highlights during manual ARM cannon placement.
        if (state.phase == HarborPhase.ARM && cannonPads.isNotEmpty()) {
            drawIsoCannonPadHighlights(shapes, theme, cannonPads, localGridX, localGridY, waveT, reducedMotion)
        }

        // 6. Strict back-to-front diagonal painter sweep for all 3D entities:
        //    Walls, Keeps, Cannons, Sappers, and floating 3D Naval Ships.
        drawEntitiesPainterSweep(shapes, theme, state, localGridX, localGridY, waveT, reducedMotion)

        // 7. Pulsing 3D coral breach markers during REPAIR.
        if (state.phase == HarborPhase.REPAIR) {
            drawIsoBreachHints(shapes, state, localGridX, localGridY, waveT, reducedMotion)
        }

        // 8. Extruded translucent 3D polyomino ghost walls during REPAIR.
        val ghost = state.ghostPlacement
        if (ghost != null && state.phase == HarborPhase.REPAIR) {
            drawIsoGhostPolyomino(shapes, theme, state, ghost, localGridX, localGridY, waveT, reducedMotion)
        }

        // 9. Raised 2.5D parabolic shell arcs with projected ground/sea shadows.
        drawIsoShells(shapes, theme, state, localGridX, localGridY)

        // 10. Projected VFX splashes, explosions, and courtyard seal rings.
        drawIsoVfxPool(shapes, vfxPool, grid, localGridX, localGridY, reducedMotion)

        // 11. Battle tap-fire pulse & optional drag-reticle projected onto the 45-degree plane.
        if (tapPulseTimer > 0f) {
            val zTap = surfaceElevationAtPlayfield(grid, tapPulseX, tapPulseY)
            val tx = HarborProjection.playfieldToScreenX(tapPulseX, tapPulseY, localGridX)
            val ty = HarborProjection.playfieldToScreenY(tapPulseX, tapPulseY, zTap, localGridY)
            drawIsoTapPulse(shapes, tx, ty, tapPulseTimer)
        }
        if (showReticle) {
            val zRet = surfaceElevationAtPlayfield(grid, reticlePlayfieldX, reticlePlayfieldY)
            val rx = HarborProjection.playfieldToScreenX(reticlePlayfieldX, reticlePlayfieldY, localGridX)
            val ry = HarborProjection.playfieldToScreenY(reticlePlayfieldX, reticlePlayfieldY, zRet, localGridY)
            drawIsoReticle(shapes, rx, ry, waveT, reducedMotion)
        }

        shapes.end()

        // 12. World-space crisp micro-badges (SELECT_KEEP callouts & SEALS ghost badge).
        val showKeepCallouts = state.phase == HarborPhase.SELECT_KEEP && state.keeps.isNotEmpty()
        val closeGhost = if (ghost != null && ghost.isValid && ghost.closesEnclosure && state.phase == HarborPhase.REPAIR) {
            ghost
        } else {
            null
        }

        if (showKeepCallouts || closeGhost != null) {
            IronQuayUiPrimitives.enableAlphaBlend()
            shapes.begin(ShapeRenderer.ShapeType.Filled)
            if (showKeepCallouts) {
                for (i in state.keeps.indices) {
                    val keep = state.keeps[i]
                    val kx = HarborProjection.playfieldToScreenX(keep.centerX, keep.centerY, localGridX)
                    val ky = HarborProjection.playfieldToScreenY(
                        keep.centerX,
                        keep.centerY,
                        HarborProjection.KEEP_TOWER_HEIGHT + HarborProjection.KEEP_ROOF_HEIGHT + 22f,
                        localGridY,
                    )
                    IronQuayUiPrimitives.drawBorderedRect(
                        shapes, kx - 34f, ky - 8f, 68f, 16f, 5f, theme.hudBg, theme.hudBorder, 1.5f,
                    )
                }
            }
            if (closeGhost != null) {
                val bw = PolyominoBag.widthFor(closeGhost.piece)
                val bh = PolyominoBag.heightFor(closeGhost.piece)
                val cx = HarborProjection.gridToScreenX(closeGhost.anchorCol + bw * 0.5f, closeGhost.anchorRow + bh * 0.5f, localGridX)
                val cy = HarborProjection.gridToScreenY(
                    closeGhost.anchorCol + bw * 0.5f,
                    closeGhost.anchorRow + bh * 0.5f,
                    HarborProjection.WALL_1HP_HEIGHT + 16f,
                    localGridY,
                ).coerceAtMost(localGridY + Tuning.PLAYFIELD_SCREEN_HEIGHT - 12f)
                IronQuayUiPrimitives.drawBorderedRect(
                    shapes, cx - 26f, cy - 8f, 52f, 16f, 5f, theme.hudBg, theme.courtyardSealFlash, 1.5f,
                )
            }
            shapes.end()

            if (scaled) {
                batch.transformMatrix = worldTransform
            }
            batch.begin()
            val badgeScale = IronQuayTypography.BADGE * 0.72f * fontScaleFactor
            if (showKeepCallouts) {
                for (i in state.keeps.indices) {
                    val keep = state.keeps[i]
                    val kx = HarborProjection.playfieldToScreenX(keep.centerX, keep.centerY, localGridX)
                    val ky = HarborProjection.playfieldToScreenY(
                        keep.centerX,
                        keep.centerY,
                        HarborProjection.KEEP_TOWER_HEIGHT + HarborProjection.KEEP_ROOF_HEIGHT + 22f,
                        localGridY,
                    )
                    IronQuayUiPrimitives.drawCenteredText(
                        batch, font, layout, LABEL_TAP_KEEP, kx, ky, badgeScale, theme.hudAccent,
                    )
                }
            }
            if (closeGhost != null) {
                val bw = PolyominoBag.widthFor(closeGhost.piece)
                val bh = PolyominoBag.heightFor(closeGhost.piece)
                val cx = HarborProjection.gridToScreenX(closeGhost.anchorCol + bw * 0.5f, closeGhost.anchorRow + bh * 0.5f, localGridX)
                val cy = HarborProjection.gridToScreenY(
                    closeGhost.anchorCol + bw * 0.5f,
                    closeGhost.anchorRow + bh * 0.5f,
                    HarborProjection.WALL_1HP_HEIGHT + 16f,
                    localGridY,
                ).coerceAtMost(localGridY + Tuning.PLAYFIELD_SCREEN_HEIGHT - 12f)
                IronQuayUiPrimitives.drawCenteredText(
                    batch, font, layout, LABEL_SEALS, cx, cy, badgeScale, theme.courtyardSealFlash,
                )
            }
            batch.end()
            if (scaled) {
                batch.transformMatrix = identityMatrix
            }

            // Re-enable GL_BLEND after SpriteBatch.end() for subsequent HUD draws.
            IronQuayUiPrimitives.enableAlphaBlend()
        }

        if (scaled) {
            shapes.transformMatrix = identityMatrix
        }
    }

    // -------------------------------------------------------------------------
    // 1. MEDITERRANEAN BACKDROP & 3D DIORAMA PLINTH
    // -------------------------------------------------------------------------

    private fun drawMediterraneanBackdrop(
        shapes: ShapeRenderer,
        theme: HarborThemeGdxColors,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        waveT: Float,
    ) {
        shapes.color = theme.seaDeep
        shapes.rect(leftX, bottomY, worldW, worldH)

        shapes.color = theme.seaMid
        shapes.rect(leftX, bottomY + worldH * 0.34f, worldW, worldH * 0.66f)

        tmpColor.set(theme.seaShallow.r, theme.seaShallow.g, theme.seaShallow.b, 0.52f)
        shapes.color = tmpColor
        shapes.rect(leftX, bottomY + worldH * 0.66f, worldW, worldH * 0.34f)

        tmpColor.set(theme.horizonSheen.r, theme.horizonSheen.g, theme.horizonSheen.b, 0.22f)
        shapes.color = tmpColor
        shapes.rect(leftX, bottomY + worldH - 96f, worldW, 96f)

        tmpColor.set(theme.seaCrest.r, theme.seaCrest.g, theme.seaCrest.b, 0.24f)
        shapes.color = tmpColor
        val drift = (waveT * 14f) % 88f
        val rows = 9
        for (i in 0 until rows) {
            val baseY = bottomY + 24f + i * 58f
            for (j in -1..12) {
                val sx = leftX + j * 96f + ((i and 1) * 44f) - drift
                val sy = baseY + sin(waveT * 1.3f + i * 0.9f + j * 0.7f) * 2.2f
                shapes.rectLine(
                    sx,
                    sy,
                    sx + HarborProjection.EAST_UNIT_X * 22f,
                    sy + HarborProjection.EAST_UNIT_Y * 22f,
                    2.0f,
                )
            }
        }
    }

    private fun drawDioramaPlinth(
        shapes: ShapeRenderer,
        grid: HarborGrid,
        gridX: Float,
        gridY: Float,
    ) {
        val colsF = grid.cols.toFloat()
        val rowsF = grid.rows.toFloat()

        val dropY = HarborProjection.SEA_LEVEL_Z - HarborProjection.WATER_PLINTH_DEPTH - 5f
        val swX = HarborProjection.gridToScreenX(0f, 0f, gridX) + 4f
        val swY = HarborProjection.gridToScreenY(0f, 0f, dropY, gridY)
        val seX = HarborProjection.gridToScreenX(colsF, 0f, gridX) + 5f
        val seY = HarborProjection.gridToScreenY(colsF, 0f, dropY, gridY)
        val neX = HarborProjection.gridToScreenX(colsF, rowsF, gridX) + 5f
        val neY = HarborProjection.gridToScreenY(colsF, rowsF, dropY, gridY)
        val nwX = HarborProjection.gridToScreenX(0f, rowsF, gridX) + 4f
        val nwY = HarborProjection.gridToScreenY(0f, rowsF, dropY, gridY)
        shapes.color = shadowDeep
        drawQuad(shapes, swX, swY, seX, seY, neX, neY, nwX, nwY)

        val skirtBottomZ = HarborProjection.SEA_LEVEL_Z - HarborProjection.WATER_PLINTH_DEPTH
        for (c in 0 until grid.cols) {
            val cell = grid.cell(c, 0)
            val topZ = if (cell.isLand) HarborProjection.LAND_LEVEL_Z else HarborProjection.SEA_LEVEL_Z
            val x0 = HarborProjection.gridToScreenX(c.toFloat(), 0f, gridX)
            val x1 = HarborProjection.gridToScreenX((c + 1).toFloat(), 0f, gridX)
            val y0Top = HarborProjection.gridToScreenY(c.toFloat(), 0f, topZ, gridY)
            val y1Top = HarborProjection.gridToScreenY((c + 1).toFloat(), 0f, topZ, gridY)
            val y0Bot = HarborProjection.gridToScreenY(c.toFloat(), 0f, skirtBottomZ, gridY)
            val y1Bot = HarborProjection.gridToScreenY((c + 1).toFloat(), 0f, skirtBottomZ, gridY)

            if (cell.isLand) {
                shapes.color = plinthEarthSouth
                drawQuad(shapes, x0, y0Bot, x1, y1Bot, x1, y1Top, x0, y0Top)
                shapes.color = cliffSouth
                drawQuad(shapes, x0, y0Top - 7f, x1, y1Top - 7f, x1, y1Top, x0, y0Top)
                shapes.color = cliffSouthDark
                shapes.rectLine(x0, y0Top - 7f, x1, y1Top - 7f, 1.3f)
            } else {
                shapes.color = plinthWaterSouth
                drawQuad(shapes, x0, y0Bot, x1, y1Bot, x1, y1Top, x0, y0Top)
            }
            shapes.color = inkOutline
            shapes.rectLine(x0, y0Bot, x1, y1Bot, 1.6f)
        }

        val eastColF = grid.cols.toFloat()
        for (r in (grid.rows - 1) downTo 0) {
            val topZ = HarborProjection.SEA_LEVEL_Z
            val x0 = HarborProjection.gridToScreenX(eastColF, r.toFloat(), gridX)
            val x1 = HarborProjection.gridToScreenX(eastColF, (r + 1).toFloat(), gridX)
            val y0Top = HarborProjection.gridToScreenY(eastColF, r.toFloat(), topZ, gridY)
            val y1Top = HarborProjection.gridToScreenY(eastColF, (r + 1).toFloat(), topZ, gridY)
            val y0Bot = HarborProjection.gridToScreenY(eastColF, r.toFloat(), skirtBottomZ, gridY)
            val y1Bot = HarborProjection.gridToScreenY(eastColF, (r + 1).toFloat(), skirtBottomZ, gridY)

            shapes.color = plinthWaterEast
            drawQuad(shapes, x0, y0Bot, x1, y1Bot, x1, y1Top, x0, y0Top)
            shapes.color = inkOutline
            shapes.rectLine(x0, y0Bot, x1, y1Bot, 1.6f)
        }
    }

    // -------------------------------------------------------------------------
    // 2. TERRAIN, CLIFF FACES, COURTYARDS & CRATERS
    // -------------------------------------------------------------------------

    private fun drawTerrainAndCliffs(
        shapes: ShapeRenderer,
        theme: HarborThemeGdxColors,
        state: HarborState,
        gridX: Float,
        gridY: Float,
        waveT: Float,
        reducedMotion: Boolean,
    ) {
        val grid = state.grid
        val maxBucket = grid.cols + grid.rows - 2
        val rawSealFlash = (state.courtyardSealFlashTimer / Tuning.COURTYARD_SEAL_FLASH_SECONDS).coerceIn(0f, 1f)
        val sealFlash = if (reducedMotion) rawSealFlash * 0.45f else rawSealFlash

        for (s in 0..maxBucket) {
            val minCol = (s - (grid.rows - 1)).coerceAtLeast(0)
            val maxCol = s.coerceAtMost(grid.cols - 1)
            for (c in minCol..maxCol) {
                val r = (grid.rows - 1) - (s - c)
                val cell = grid.cell(c, r)
                val checker = ((c + r) and 1) == 0

                if (cell.isWater) {
                    drawIsoWaterTile(shapes, theme, grid, c, r, checker, gridX, gridY, waveT)
                } else {
                    drawIsoLandTileWithCliffs(shapes, theme, grid, c, r, cell.terrain, cell.isEnclosed, cell.hasCrater, checker, sealFlash, gridX, gridY, waveT)
                }
            }
        }
    }

    private fun drawIsoWaterTile(
        shapes: ShapeRenderer,
        theme: HarborThemeGdxColors,
        grid: HarborGrid,
        c: Int,
        r: Int,
        checker: Boolean,
        gridX: Float,
        gridY: Float,
        waveT: Float,
    ) {
        val z = HarborProjection.SEA_LEVEL_Z
        val touchesWestLand = c > 0 && grid.cell(c - 1, r).isLand
        val touchesNorthLand = r + 1 < grid.rows && grid.cell(c, r + 1).isLand
        val nearLand = touchesWestLand || touchesNorthLand ||
            (c > 1 && grid.cell(c - 2, r).isLand) ||
            (r > 0 && grid.cell(c, r - 1).isLand)

        val baseColor = when {
            touchesWestLand || touchesNorthLand -> theme.seaShallow
            nearLand -> theme.seaMid
            else -> theme.seaDeep
        }
        tmpColor.set(
            (baseColor.r + if (checker) 0.018f else -0.012f).coerceIn(0f, 1f),
            (baseColor.g + if (checker) 0.022f else -0.012f).coerceIn(0f, 1f),
            (baseColor.b + if (checker) 0.024f else -0.012f).coerceIn(0f, 1f),
            1f,
        )
        shapes.color = tmpColor
        drawIsoTileTop(shapes, c.toFloat(), r.toFloat(), 1f, 1f, z, gridX, gridY, pad = 0.25f)

        val surfPulse = 0.65f + 0.35f * sin(waveT * 2.6f + r * 0.9f + c * 0.5f)
        if (touchesWestLand) {
            val x0 = HarborProjection.gridToScreenX(c.toFloat(), r.toFloat(), gridX)
            val y0 = HarborProjection.gridToScreenY(c.toFloat(), r.toFloat(), z, gridY)
            val x1 = HarborProjection.gridToScreenX(c.toFloat(), (r + 1).toFloat(), gridX)
            val y1 = HarborProjection.gridToScreenY(c.toFloat(), (r + 1).toFloat(), z, gridY)
            tmpColor.set(theme.seaFoam.r, theme.seaFoam.g, theme.seaFoam.b, 0.72f * surfPulse)
            shapes.color = tmpColor
            shapes.rectLine(x0 + 2f, y0 - 0.5f, x1 + 2f, y1 - 0.5f, 3.0f)
        }
        if (touchesNorthLand) {
            val x0 = HarborProjection.gridToScreenX(c.toFloat(), (r + 1).toFloat(), gridX)
            val y0 = HarborProjection.gridToScreenY(c.toFloat(), (r + 1).toFloat(), z, gridY)
            val x1 = HarborProjection.gridToScreenX((c + 1).toFloat(), (r + 1).toFloat(), gridX)
            val y1 = HarborProjection.gridToScreenY((c + 1).toFloat(), (r + 1).toFloat(), z, gridY)
            tmpColor.set(theme.seaFoam.r, theme.seaFoam.g, theme.seaFoam.b, 0.68f * surfPulse)
            shapes.color = tmpColor
            shapes.rectLine(x0, y0 - 1.5f, x1, y1 - 1.5f, 2.8f)
        }

        if (!touchesWestLand && ((c * 3 + r * 5) % 5 == 0)) {
            val shimmer = 0.5f + 0.5f * sin(waveT * 2.1f + c * 0.7f + r * 1.1f)
            val cx = HarborProjection.gridToScreenX(c + 0.5f, r + 0.5f, gridX)
            val cy = HarborProjection.gridToScreenY(c + 0.5f, r + 0.5f, z, gridY)
            tmpColor.set(theme.seaCrest.r, theme.seaCrest.g, theme.seaCrest.b, 0.34f * shimmer)
            shapes.color = tmpColor
            shapes.rectLine(
                cx - HarborProjection.EAST_UNIT_X * 5.6f,
                cy - HarborProjection.EAST_UNIT_Y * 5.6f,
                cx + HarborProjection.EAST_UNIT_X * 5.6f,
                cy + HarborProjection.EAST_UNIT_Y * 5.6f,
                1.5f,
            )
        }
    }

    private fun drawIsoLandTileWithCliffs(
        shapes: ShapeRenderer,
        theme: HarborThemeGdxColors,
        grid: HarborGrid,
        c: Int,
        r: Int,
        terrain: TileTerrain,
        isEnclosed: Boolean,
        hasCrater: Boolean,
        checker: Boolean,
        sealFlash: Float,
        gridX: Float,
        gridY: Float,
        waveT: Float,
    ) {
        val topZ = HarborProjection.LAND_LEVEL_Z
        val seaZ = HarborProjection.SEA_LEVEL_Z

        val waterEast = c + 1 < grid.cols && grid.cell(c + 1, r).isWater
        val waterSouth = r > 0 && grid.cell(c, r - 1).isWater

        if (waterSouth) {
            val x0 = HarborProjection.gridToScreenX(c.toFloat(), r.toFloat(), gridX)
            val x1 = HarborProjection.gridToScreenX((c + 1).toFloat(), r.toFloat(), gridX)
            val y0Top = HarborProjection.gridToScreenY(c.toFloat(), r.toFloat(), topZ, gridY)
            val y1Top = HarborProjection.gridToScreenY((c + 1).toFloat(), r.toFloat(), topZ, gridY)
            val y0Bot = HarborProjection.gridToScreenY(c.toFloat(), r.toFloat(), seaZ, gridY)
            val y1Bot = HarborProjection.gridToScreenY((c + 1).toFloat(), r.toFloat(), seaZ, gridY)
            shapes.color = cliffSouth
            drawQuad(shapes, x0, y0Bot, x1, y1Bot, x1, y1Top, x0, y0Top)
            shapes.color = cliffSouthDark
            shapes.rectLine(x0, y0Top - 4.5f, x1, y1Top - 4.5f, 1.3f)
            shapes.color = inkOutline
            shapes.rectLine(x0, y0Bot, x1, y1Bot, 1.2f)
        }
        if (waterEast) {
            val x0 = HarborProjection.gridToScreenX((c + 1).toFloat(), r.toFloat(), gridX)
            val x1 = HarborProjection.gridToScreenX((c + 1).toFloat(), (r + 1).toFloat(), gridX)
            val y0Top = HarborProjection.gridToScreenY((c + 1).toFloat(), r.toFloat(), topZ, gridY)
            val y1Top = HarborProjection.gridToScreenY((c + 1).toFloat(), (r + 1).toFloat(), topZ, gridY)
            val y0Bot = HarborProjection.gridToScreenY((c + 1).toFloat(), r.toFloat(), seaZ, gridY)
            val y1Bot = HarborProjection.gridToScreenY((c + 1).toFloat(), (r + 1).toFloat(), seaZ, gridY)
            shapes.color = cliffEast
            drawQuad(shapes, x0, y0Bot, x1, y1Bot, x1, y1Top, x0, y0Top)
            shapes.color = cliffEastDark
            shapes.rectLine(x0, y0Top - 4.5f, x1, y1Top - 4.5f, 1.3f)
            shapes.color = inkOutline
            shapes.rectLine(x0, y0Bot, x1, y1Bot, 1.2f)
        }

        val topColor = when {
            isEnclosed -> if (checker) theme.courtyardFill else theme.courtyardAlt
            terrain == TileTerrain.SHORE -> if (checker) theme.shoreBase else theme.shoreAlt
            else -> if (checker) theme.landBase else theme.landAlt
        }
        shapes.color = topColor
        drawIsoTileTop(shapes, c.toFloat(), r.toFloat(), 1f, 1f, topZ, gridX, gridY, pad = 0.25f)

        if (isEnclosed) {
            if (sealFlash > 0.01f) {
                tmpColor.set(
                    theme.courtyardSealFlash.r,
                    theme.courtyardSealFlash.g,
                    theme.courtyardSealFlash.b,
                    sealFlash * 0.45f,
                )
                shapes.color = tmpColor
                drawIsoTileTop(shapes, c.toFloat(), r.toFloat(), 1f, 1f, topZ, gridX, gridY)
            }
            tmpColor.set(theme.courtyardMortar.r, theme.courtyardMortar.g, theme.courtyardMortar.b, 0.38f)
            shapes.color = tmpColor
            drawIsoTileOutline(shapes, c.toFloat(), r.toFloat(), 1f, 1f, topZ, gridX, gridY, 1.0f)
        } else if (terrain == TileTerrain.LAND && ((c * 7 + r * 11) % 7 == 0)) {
            val tx = HarborProjection.gridToScreenX(c + 0.52f, r + 0.48f, gridX)
            val ty = HarborProjection.gridToScreenY(c + 0.52f, r + 0.48f, topZ, gridY)
            shapes.color = oliveDark
            shapes.circle(tx - 2.0f, ty + 0.6f, 2.8f, 8)
            shapes.color = oliveLight
            shapes.circle(tx + 1.4f, ty + 1.8f, 2.2f, 8)
        }

        if (waterEast) {
            val x0 = HarborProjection.gridToScreenX((c + 1).toFloat(), r.toFloat(), gridX)
            val y0 = HarborProjection.gridToScreenY((c + 1).toFloat(), r.toFloat(), topZ, gridY)
            val x1 = HarborProjection.gridToScreenX((c + 1).toFloat(), (r + 1).toFloat(), gridX)
            val y1 = HarborProjection.gridToScreenY((c + 1).toFloat(), (r + 1).toFloat(), topZ, gridY)
            shapes.color = theme.wallHighlight
            shapes.rectLine(x0, y0, x1, y1, 1.8f)
        }
        if (waterSouth) {
            val x0 = HarborProjection.gridToScreenX(c.toFloat(), r.toFloat(), gridX)
            val y0 = HarborProjection.gridToScreenY(c.toFloat(), r.toFloat(), topZ, gridY)
            val x1 = HarborProjection.gridToScreenX((c + 1).toFloat(), r.toFloat(), gridX)
            val y1 = HarborProjection.gridToScreenY((c + 1).toFloat(), r.toFloat(), topZ, gridY)
            shapes.color = theme.wallHighlight
            shapes.rectLine(x0, y0, x1, y1, 1.8f)
        }

        if (hasCrater) {
            val cx = HarborProjection.gridToScreenX(c + 0.5f, r + 0.5f, gridX)
            val cy = HarborProjection.gridToScreenY(c + 0.5f, r + 0.5f, topZ + 0.5f, gridY)
            shapes.color = craterAsh
            drawIsoDiamond(shapes, cx, cy, 10.5f, 6.2f)
            shapes.color = craterChar
            drawIsoDiamond(shapes, cx, cy, 7.6f, 4.4f)
            val emberAlpha = 0.55f + 0.35f * sin(waveT * 5.0f + c + r)
            tmpColor.set(emberOrange.r, emberOrange.g, emberOrange.b, emberAlpha)
            shapes.color = tmpColor
            shapes.circle(cx, cy, 2.2f, 8)
        }
    }

    private fun drawIsoPlacementGrid(
        shapes: ShapeRenderer,
        theme: HarborThemeGdxColors,
        grid: HarborGrid,
        gridX: Float,
        gridY: Float,
    ) {
        tmpColor.set(theme.gridLine.r, theme.gridLine.g, theme.gridLine.b, 0.22f)
        shapes.color = tmpColor
        val z = HarborProjection.LAND_LEVEL_Z + 0.3f
        for (r in 0 until grid.rows) {
            for (c in 0 until grid.cols) {
                if (!grid.cell(c, r).isLand) continue
                drawIsoTileOutline(shapes, c.toFloat(), r.toFloat(), 1f, 1f, z, gridX, gridY, 0.9f)
            }
        }
    }

    private fun drawIsoCannonPadHighlights(
        shapes: ShapeRenderer,
        theme: HarborThemeGdxColors,
        cannonPads: List<GridCoord>,
        gridX: Float,
        gridY: Float,
        waveT: Float,
        reducedMotion: Boolean,
    ) {
        val pulse = if (reducedMotion) 0.55f else 0.42f + 0.28f * sin(waveT * 4.5f)
        val z = HarborProjection.LAND_LEVEL_Z + 0.8f
        for (i in cannonPads.indices) {
            val pad = cannonPads[i]
            tmpColor.set(theme.padHighlight.r, theme.padHighlight.g, theme.padHighlight.b, pulse * 0.45f)
            shapes.color = tmpColor
            drawIsoTileTop(shapes, pad.col.toFloat(), pad.row.toFloat(), 2f, 2f, z, gridX, gridY)
            tmpColor.set(theme.padHighlight.r, theme.padHighlight.g, theme.padHighlight.b, 0.92f)
            shapes.color = tmpColor
            drawIsoTileOutline(shapes, pad.col.toFloat(), pad.row.toFloat(), 2f, 2f, z, gridX, gridY, 2.0f)
        }
    }

    // -------------------------------------------------------------------------
    // 3. STRICT DIAGONAL PAINTER SWEEP (WALLS, KEEPS, CANNONS, SAPPERS, SHIPS)
    // -------------------------------------------------------------------------

    private fun drawEntitiesPainterSweep(
        shapes: ShapeRenderer,
        theme: HarborThemeGdxColors,
        state: HarborState,
        gridX: Float,
        gridY: Float,
        waveT: Float,
        reducedMotion: Boolean,
    ) {
        val grid = state.grid
        val maxBucket = grid.cols + grid.rows - 2
        val rawSealFlash = (state.courtyardSealFlashTimer / Tuning.COURTYARD_SEAL_FLASH_SECONDS).coerceIn(0f, 1f)
        val sealRimAlpha = if (reducedMotion) rawSealFlash * 0.45f else rawSealFlash * 0.92f

        for (s in 0..maxBucket) {
            // 1. Extruded 1x1 Walls in diagonal slice s.
            val minCol = (s - (grid.rows - 1)).coerceAtLeast(0)
            val maxCol = s.coerceAtMost(grid.cols - 1)
            for (c in minCol..maxCol) {
                val r = (grid.rows - 1) - (s - c)
                val cell = grid.cell(c, r)
                if (cell.hasIntactWall) {
                    val rimAlpha = if (sealRimAlpha > 0.01f && isAdjacentToEnclosed(grid, c, r)) sealRimAlpha else 0f
                    drawIsoExtrudedWall(
                        shapes = shapes,
                        theme = theme,
                        c = c,
                        r = r,
                        isTwoHp = cell.wallMaterial == WallMaterial.BRASS_2HP && cell.wallHp >= Tuning.WALL_BRASS_HP,
                        autoTileMask = cell.autoTileMask,
                        sealRimAlpha = rimAlpha,
                        gridX = gridX,
                        gridY = gridY,
                    )
                }
            }

            // 2. Tall 3D 2x2 Keeps whose painter bucket == s.
            for (i in state.keeps.indices) {
                val keep = state.keeps[i]
                if (HarborProjection.painterBucket(keep.col, keep.row, grid.rows) == s) {
                    drawIsoKeep(shapes, theme, state, keep, gridX, gridY, waveT, reducedMotion)
                }
            }

            // 3. Elevated 3D 2x2 Brass Cannons whose painter bucket == s.
            for (i in state.cannons.indices) {
                val cannon = state.cannons[i]
                if (cannon.alive && HarborProjection.painterBucket(cannon.col, cannon.row, grid.rows) == s) {
                    drawIsoCannon(shapes, theme, cannon, gridX, gridY, reducedMotion)
                }
            }

            // 4. Marching 3D Shore Sappers in slice s.
            for (i in state.sappers.indices) {
                val sapper = state.sappers[i]
                if (!sapper.alive) continue
                val sc = floor(sapper.x / Tuning.TILE_SIZE).toInt().coerceIn(0, grid.cols - 1)
                val sr = floor(sapper.y / Tuning.TILE_SIZE).toInt().coerceIn(0, grid.rows - 1)
                if (HarborProjection.painterBucket(sc, sr, grid.rows) == s) {
                    drawIsoSapper(shapes, sapper, gridX, gridY, waveT, reducedMotion)
                }
            }

            // 5. Floating 3D Angled Naval Ships in slice s.
            for (i in state.ships.indices) {
                val ship = state.ships[i]
                if (!ship.alive) continue
                val sc = floor(ship.x / Tuning.TILE_SIZE).toInt().coerceIn(0, grid.cols - 1)
                val sr = floor(ship.y / Tuning.TILE_SIZE).toInt().coerceIn(0, grid.rows - 1)
                if (HarborProjection.painterBucket(sc, sr, grid.rows) == s) {
                    drawIsoShip(shapes, theme, ship, gridX, gridY, waveT, reducedMotion)
                }
            }
        }
    }

    private fun isAdjacentToEnclosed(grid: HarborGrid, c: Int, r: Int): Boolean =
        (r + 1 < grid.rows && grid.cell(c, r + 1).isEnclosed) ||
            (r - 1 >= 0 && grid.cell(c, r - 1).isEnclosed) ||
            (c + 1 < grid.cols && grid.cell(c + 1, r).isEnclosed) ||
            (c - 1 >= 0 && grid.cell(c - 1, r).isEnclosed)

    private fun drawIsoExtrudedWall(
        shapes: ShapeRenderer,
        theme: HarborThemeGdxColors,
        c: Int,
        r: Int,
        isTwoHp: Boolean,
        autoTileMask: Int,
        sealRimAlpha: Float,
        gridX: Float,
        gridY: Float,
    ) {
        val h = if (isTwoHp) HarborProjection.WALL_2HP_HEIGHT else HarborProjection.WALL_1HP_HEIGHT
        val z0 = HarborProjection.LAND_LEVEL_Z
        val cf = c.toFloat()
        val rf = r.toFloat()

        // Cast shadow slightly southeast on ground plane.
        val shOffX = h * 0.32f
        val shOffY = -h * 0.14f
        shapes.color = shadowGround
        val seX = HarborProjection.gridToScreenX(cf + 1f, rf, gridX)
        val seY = HarborProjection.gridToScreenY(cf + 1f, rf, z0, gridY)
        val neX = HarborProjection.gridToScreenX(cf + 1f, rf + 1f, gridX)
        val neY = HarborProjection.gridToScreenY(cf + 1f, rf + 1f, z0, gridY)
        val swX = HarborProjection.gridToScreenX(cf, rf, gridX)
        val swY = HarborProjection.gridToScreenY(cf, rf, z0, gridY)
        drawQuad(shapes, seX, seY, seX + shOffX, seY + shOffY, neX + shOffX, neY + shOffY, neX, neY)
        drawQuad(shapes, swX, swY, swX + shOffX, swY + shOffY, seX + shOffX, seY + shOffY, seX, seY)

        val topCol = if (isTwoHp) wall2Top else wall1Top
        val southCol = if (isTwoHp) wall2South else wall1South
        val eastCol = if (isTwoHp) wall2East else wall1East

        val nwX = HarborProjection.gridToScreenX(cf, rf + 1f, gridX)
        val nwY0 = HarborProjection.gridToScreenY(cf, rf + 1f, z0, gridY)
        val swY1 = swY + h
        val seY1 = seY + h
        val neY1 = neY + h
        val nwY1 = nwY0 + h

        // South front face.
        shapes.color = southCol
        drawQuad(shapes, swX, swY, seX, seY, seX, seY1, swX, swY1)

        // East seaward face.
        shapes.color = eastCol
        drawQuad(shapes, seX, seY, neX, neY, neX, neY1, seX, seY1)

        // Carved limestone block course seam across both faces.
        shapes.color = wallMortar
        val midH = h * 0.48f
        shapes.rectLine(swX, swY + midH, seX, seY + midH, 1.1f)
        shapes.rectLine(seX, seY + midH, neX, neY + midH, 1.1f)

        // Parapet trim band right below the top walkway (warm timber on 1-HP walls, gilded brass on 2-HP).
        if (isTwoHp) {
            shapes.color = wall2BrassTrim
            drawQuad(shapes, swX, swY1 - 3.6f, seX, seY1 - 3.6f, seX, seY1 - 0.8f, swX, swY1 - 0.8f)
            shapes.color = terracottaDark
            drawQuad(shapes, seX, seY1 - 3.6f, neX, neY1 - 3.6f, neX, neY1 - 0.8f, seX, seY1 - 0.8f)
        } else {
            shapes.color = wall1TimberCap
            drawQuad(shapes, swX, swY1 - 3.0f, seX, seY1 - 3.0f, seX, seY1 - 0.6f, swX, swY1 - 0.6f)
            shapes.color = wall1TimberDark
            drawQuad(shapes, seX, seY1 - 3.0f, neX, neY1 - 3.0f, neX, neY1 - 0.6f, seX, seY1 - 0.6f)
        }

        // Top sunlit battlement walkway face.
        shapes.color = topCol
        drawQuad(shapes, swX, swY1, seX, seY1, neX, neY1, nwX, nwY1)

        if (sealRimAlpha > 0.01f) {
            tmpColor.set(
                theme.courtyardSealFlash.r,
                theme.courtyardSealFlash.g,
                theme.courtyardSealFlash.b,
                sealRimAlpha * 0.65f,
            )
            shapes.color = tmpColor
            drawQuad(shapes, swX, swY1, seX, seY1, neX, neY1, nwX, nwY1)
        }

        if (isTwoHp) {
            shapes.color = wall2BrassTrim
            val cx = (swX + neX) * 0.5f
            val cy = (swY1 + neY1) * 0.5f
            drawIsoDiamond(shapes, cx, cy, 4.2f, 2.5f)
            shapes.color = wall2BrassBright
            shapes.circle(cx, cy + 0.5f, 1.7f, 8)
        }

        // Crisp dark-ink architectural edges (skip connected interior cardinal seams so walls fuse cleanly!).
        val connN = (autoTileMask and HarborEnclosureSystem.MASK_N) != 0
        val connE = (autoTileMask and HarborEnclosureSystem.MASK_E) != 0
        val connS = (autoTileMask and HarborEnclosureSystem.MASK_S) != 0
        val connW = (autoTileMask and HarborEnclosureSystem.MASK_W) != 0

        shapes.color = inkOutline
        if (!connS) shapes.rectLine(swX, swY1, seX, seY1, 1.4f)
        if (!connE) shapes.rectLine(seX, seY1, neX, neY1, 1.4f)
        if (!connN) shapes.rectLine(nwX, nwY1, neX, neY1, 1.3f)
        if (!connW) shapes.rectLine(swX, swY1, nwX, nwY1, 1.3f)
        if (!connS && !connW) shapes.rectLine(swX, swY, swX, swY1, 1.3f)
        if (!connS || !connE) shapes.rectLine(seX, seY, seX, seY1, 1.4f)
        if (!connE && !connN) shapes.rectLine(neX, neY, neX, neY1, 1.3f)
        if (!connS) shapes.rectLine(swX, swY, seX, seY, 1.2f)
        if (!connE) shapes.rectLine(seX, seY, neX, neY, 1.2f)
    }

    private fun drawIsoKeep(
        shapes: ShapeRenderer,
        theme: HarborThemeGdxColors,
        state: HarborState,
        keep: KeepEntity,
        gridX: Float,
        gridY: Float,
        waveT: Float,
        reducedMotion: Boolean,
    ) {
        val cf = keep.col.toFloat()
        val rf = keep.row.toFloat()
        val z0 = HarborProjection.LAND_LEVEL_Z
        val claimed = keep.isHomeKeep || keep.isEnclosed

        if (state.phase == HarborPhase.SELECT_KEEP) {
            val pulse = if (reducedMotion) 0.72f else 0.55f + 0.35f * sin(waveT * 4.2f + keep.id)
            tmpColor.set(theme.hudAccent.r, theme.hudAccent.g, theme.hudAccent.b, pulse * 0.42f)
            shapes.color = tmpColor
            drawIsoTileTop(shapes, cf - 0.18f, rf - 0.18f, 2.36f, 2.36f, z0 + 0.6f, gridX, gridY)
            tmpColor.set(theme.hudBorder.r, theme.hudBorder.g, theme.hudBorder.b, pulse)
            shapes.color = tmpColor
            drawIsoTileOutline(shapes, cf - 0.18f, rf - 0.18f, 2.36f, 2.36f, z0 + 0.8f, gridX, gridY, 2.4f)
        }

        shapes.color = shadowGround
        drawIsoTileTop(shapes, cf + 0.25f, rf - 0.20f, 2.15f, 2.05f, z0 + 0.2f, gridX, gridY)

        val plinthH = 8.0f
        drawIsoBox(
            shapes = shapes,
            colF = cf + 0.06f,
            rowF = rf + 0.06f,
            wTiles = 1.88f,
            hTiles = 1.88f,
            zBottom = z0,
            zTop = z0 + plinthH,
            gridX = gridX,
            gridY = gridY,
            topCol = keepWallTop,
            southCol = keepWallSouth,
            eastCol = keepWallEast,
            outlineWidth = 1.5f,
        )

        val turretH = 26f
        val turretRoofH = 7f
        val roofSouth = if (claimed) keepRoofSouthClaimed else keepRoofSouthNeutral
        val roofEast = if (claimed) keepRoofEastClaimed else keepRoofEastNeutral
        drawIsoTurret(shapes, cf + 0.08f, rf + 1.38f, 0.52f, z0 + plinthH, turretH, turretRoofH, roofSouth, roofEast, gridX, gridY)
        drawIsoTurret(shapes, cf + 1.40f, rf + 1.38f, 0.52f, z0 + plinthH, turretH, turretRoofH, roofSouth, roofEast, gridX, gridY)

        val towerZ1 = z0 + HarborProjection.KEEP_TOWER_HEIGHT
        drawIsoBox(
            shapes = shapes,
            colF = cf + 0.30f,
            rowF = rf + 0.30f,
            wTiles = 1.40f,
            hTiles = 1.40f,
            zBottom = z0 + plinthH,
            zTop = towerZ1,
            gridX = gridX,
            gridY = gridY,
            topCol = keepWallTop,
            southCol = keepWallSouth,
            eastCol = keepWallEast,
            outlineWidth = 1.6f,
        )

        drawIsoBox(
            shapes = shapes,
            colF = cf + 0.26f,
            rowF = rf + 0.26f,
            wTiles = 1.48f,
            hTiles = 1.48f,
            zBottom = towerZ1 - 3.5f,
            zTop = towerZ1 + 0.5f,
            gridX = gridX,
            gridY = gridY,
            topCol = keepWallTop,
            southCol = terracottaTrim,
            eastCol = terracottaDark,
            outlineWidth = 1.3f,
        )

        val southDoorX = HarborProjection.gridToScreenX(cf + 1.0f, rf + 0.30f, gridX)
        val southDoorY = HarborProjection.gridToScreenY(cf + 1.0f, rf + 0.30f, z0 + plinthH + 4f, gridY)
        shapes.color = inkOutline
        shapes.rect(southDoorX - 3.5f, southDoorY, 7.0f, 9.5f)
        shapes.circle(southDoorX, southDoorY + 9.5f, 3.5f, 10)
        val eastWinX = HarborProjection.gridToScreenX(cf + 1.70f, rf + 1.0f, gridX)
        val eastWinY = HarborProjection.gridToScreenY(cf + 1.70f, rf + 1.0f, z0 + plinthH + 10f, gridY)
        shapes.rect(eastWinX - 1.5f, eastWinY, 3.0f, 6.5f)

        val roofPeakX = HarborProjection.gridToScreenX(cf + 1.0f, rf + 1.0f, gridX)
        val roofPeakY = HarborProjection.gridToScreenY(cf + 1.0f, rf + 1.0f, towerZ1 + HarborProjection.KEEP_ROOF_HEIGHT, gridY)
        val rSwX = HarborProjection.gridToScreenX(cf + 0.24f, rf + 0.24f, gridX)
        val rSwY = HarborProjection.gridToScreenY(cf + 0.24f, rf + 0.24f, towerZ1 + 0.5f, gridY)
        val rSeX = HarborProjection.gridToScreenX(cf + 1.76f, rf + 0.24f, gridX)
        val rSeY = HarborProjection.gridToScreenY(cf + 1.76f, rf + 0.24f, towerZ1 + 0.5f, gridY)
        val rNeX = HarborProjection.gridToScreenX(cf + 1.76f, rf + 1.76f, gridX)
        val rNeY = HarborProjection.gridToScreenY(cf + 1.76f, rf + 1.76f, towerZ1 + 0.5f, gridY)
        val rNwX = HarborProjection.gridToScreenX(cf + 0.24f, rf + 1.76f, gridX)
        val rNwY = HarborProjection.gridToScreenY(cf + 0.24f, rf + 1.76f, towerZ1 + 0.5f, gridY)

        shapes.color = roofEast
        shapes.triangle(rNwX, rNwY, rNeX, rNeY, roofPeakX, roofPeakY)
        shapes.color = roofSouth
        shapes.triangle(rNwX, rNwY, rSwX, rSwY, roofPeakX, roofPeakY)
        shapes.color = if (claimed) theme.keepRoofClaimedHi else theme.keepRoofNeutralHi
        shapes.triangle(rSwX, rSwY, rSeX, rSeY, roofPeakX, roofPeakY)
        shapes.color = roofEast
        shapes.triangle(rSeX, rSeY, rNeX, rNeY, roofPeakX, roofPeakY)

        shapes.color = inkOutline
        shapes.rectLine(rSwX, rSwY, rSeX, rSeY, 1.5f)
        shapes.rectLine(rSeX, rSeY, rNeX, rNeY, 1.5f)
        shapes.rectLine(rSwX, rSwY, roofPeakX, roofPeakY, 1.4f)
        shapes.rectLine(rSeX, rSeY, roofPeakX, roofPeakY, 1.5f)
        shapes.rectLine(rNeX, rNeY, roofPeakX, roofPeakY, 1.3f)

        drawIsoTurret(shapes, cf + 0.08f, rf + 0.08f, 0.52f, z0 + plinthH, turretH - 4f, turretRoofH, roofSouth, roofEast, gridX, gridY)
        drawIsoTurret(shapes, cf + 1.40f, rf + 0.08f, 0.52f, z0 + plinthH, turretH - 4f, turretRoofH, roofSouth, roofEast, gridX, gridY)

        val poleH = if (claimed) 15f else 10f
        shapes.color = inkOutline
        shapes.rect(roofPeakX - 1.0f, roofPeakY, 2.0f, poleH)
        shapes.color = theme.keepTurretClaimed
        shapes.circle(roofPeakX, roofPeakY + poleH, 2.2f, 8)
        if (claimed) {
            val flutter = if (reducedMotion) 0f else sin(waveT * 6.5f + keep.id * 1.3f) * 2.4f
            shapes.color = theme.keepPennant
            shapes.triangle(
                roofPeakX + 1.0f, roofPeakY + poleH - 1.0f,
                roofPeakX + 1.0f, roofPeakY + poleH - 7.5f,
                roofPeakX + 13.5f, roofPeakY + poleH - 4.2f + flutter,
            )
        }
    }

    private fun drawIsoTurret(
        shapes: ShapeRenderer,
        colF: Float,
        rowF: Float,
        size: Float,
        zBase: Float,
        height: Float,
        roofH: Float,
        roofSouth: Color,
        roofEast: Color,
        gridX: Float,
        gridY: Float,
    ) {
        val zTop = zBase + height * 0.58f
        drawIsoBox(
            shapes = shapes,
            colF = colF,
            rowF = rowF,
            wTiles = size,
            hTiles = size,
            zBottom = zBase,
            zTop = zTop,
            gridX = gridX,
            gridY = gridY,
            topCol = keepWallTop,
            southCol = keepWallSouth,
            eastCol = keepWallEast,
            outlineWidth = 1.2f,
        )
        val peakX = HarborProjection.gridToScreenX(colF + size * 0.5f, rowF + size * 0.5f, gridX)
        val peakY = HarborProjection.gridToScreenY(colF + size * 0.5f, rowF + size * 0.5f, zTop + roofH, gridY)
        val swX = HarborProjection.gridToScreenX(colF, rowF, gridX)
        val swY = HarborProjection.gridToScreenY(colF, rowF, zTop, gridY)
        val seX = HarborProjection.gridToScreenX(colF + size, rowF, gridX)
        val seY = HarborProjection.gridToScreenY(colF + size, rowF, zTop, gridY)
        val neX = HarborProjection.gridToScreenX(colF + size, rowF + size, gridX)
        val neY = HarborProjection.gridToScreenY(colF + size, rowF + size, zTop, gridY)
        shapes.color = roofSouth
        shapes.triangle(swX, swY, seX, seY, peakX, peakY)
        shapes.color = roofEast
        shapes.triangle(seX, seY, neX, neY, peakX, peakY)
        shapes.color = inkOutline
        shapes.rectLine(swX, swY, peakX, peakY, 1.0f)
        shapes.rectLine(seX, seY, peakX, peakY, 1.1f)
        shapes.rectLine(neX, neY, peakX, peakY, 1.0f)
    }

    private fun drawIsoCannon(
        shapes: ShapeRenderer,
        theme: HarborThemeGdxColors,
        cannon: CannonEntity,
        gridX: Float,
        gridY: Float,
        reducedMotion: Boolean,
    ) {
        val cf = cannon.col.toFloat()
        val rf = cannon.row.toFloat()
        val z0 = HarborProjection.LAND_LEVEL_Z
        val pedH = HarborProjection.CANNON_PEDESTAL_HEIGHT

        shapes.color = shadowGround
        drawIsoTileTop(shapes, cf + 0.22f, rf - 0.14f, 1.78f, 1.70f, z0 + 0.2f, gridX, gridY)

        drawIsoBox(
            shapes = shapes,
            colF = cf + 0.18f,
            rowF = rf + 0.18f,
            wTiles = 1.64f,
            hTiles = 1.64f,
            zBottom = z0,
            zTop = z0 + pedH,
            gridX = gridX,
            gridY = gridY,
            topCol = if (cannon.active) cannonStoneTop else cannonInactive,
            southCol = cannonStoneSouth,
            eastCol = cannonStoneEast,
            outlineWidth = 1.4f,
        )

        val cx = HarborProjection.gridToScreenX(cf + 1.0f, rf + 1.0f, gridX)
        val cy = HarborProjection.gridToScreenY(cf + 1.0f, rf + 1.0f, z0 + pedH + 1.5f, gridY)

        // Subtle reload indicator or brass ready-glint on the stone pedestal.
        if (cannon.active && cannon.reloadRemaining > 0f) {
            val pct = (1f - cannon.reloadRemaining / Tuning.CANNON_RELOAD_SECONDS).coerceIn(0f, 1f)
            val barW = 20f
            val barX = cx - barW * 0.5f
            val barY = cy - 11.5f
            shapes.color = inkOutline
            shapes.rect(barX - 1f, barY - 1f, barW + 2f, 4.0f)
            shapes.color = theme.cannonBarrel
            shapes.rect(barX, barY, barW * pct, 2.0f)
        } else if (cannon.active && cannon.readyFlashTimer > 0f) {
            val flashU = (cannon.readyFlashTimer / Tuning.CANNON_READY_FLASH_SECONDS).coerceIn(0f, 1f)
            val glintAlpha = if (reducedMotion) flashU * 0.40f else flashU * 0.85f
            tmpColor.set(wall2BrassBright.r, wall2BrassBright.g, wall2BrassBright.b, glintAlpha)
            shapes.color = tmpColor
            drawIsoDiamondOutline(shapes, cx, cy + 0.4f, 14.5f + (1f - flashU) * 3.5f, 8.8f + (1f - flashU) * 2.1f, 2.2f)
        }

        shapes.color = inkOutline
        drawIsoDiamond(shapes, cx, cy, 13.5f, 8.2f)
        shapes.color = if (cannon.active) theme.cannonBase else cannonInactive
        drawIsoDiamond(shapes, cx, cy + 0.6f, 11.4f, 6.8f)

        shapes.color = timberCarriage
        shapes.circle(cx, cy + 2.5f, 6.8f, 14)

        val aimCos = cos(cannon.aimAngleRad)
        val aimSin = sin(cannon.aimAngleRad)
        val rawDirX = aimCos * HarborProjection.EAST_X + aimSin * HarborProjection.NORTH_X
        val rawDirY = aimCos * HarborProjection.EAST_Y + aimSin * HarborProjection.NORTH_Y
        val dirLen = hypot(rawDirX, rawDirY).coerceAtLeast(0.001f)
        val ux = rawDirX / dirLen
        val uy = rawDirY / dirLen
        val px = -uy
        val py = ux

        // Snappy 0.22s quadratic recoil kickback on fire (damped under reducedMotion).
        val rk = (cannon.recoilTimer / Tuning.CANNON_RECOIL_SECONDS).coerceIn(0f, 1f)
        val recoil = rk * rk * (if (reducedMotion) 2.5f else 8.0f)
        val bStartX = cx - ux * (4.0f + recoil)
        val bStartY = cy + 4.0f - uy * (4.0f + recoil)
        val bEndX = cx + ux * (17.5f - recoil)
        val bEndY = cy + 7.5f + uy * (17.5f - recoil)

        shapes.color = inkOutline
        drawQuad(
            shapes,
            bStartX - px * 5.2f, bStartY - py * 5.2f,
            bStartX + px * 5.2f, bStartY + py * 5.2f,
            bEndX + px * 3.8f, bEndY + py * 3.8f,
            bEndX - px * 3.8f, bEndY - py * 3.8f,
        )
        shapes.color = if (cannon.active) theme.cannonBarrel else cannonInactive
        drawQuad(
            shapes,
            bStartX - px * 3.8f, bStartY - py * 3.8f,
            bStartX + px * 3.8f, bStartY + py * 3.8f,
            bEndX + px * 2.6f, bEndY + py * 2.6f,
            bEndX - px * 2.6f, bEndY - py * 2.6f,
        )
        if (cannon.active) {
            shapes.color = theme.cannonBarrelHi
            shapes.rectLine(bStartX + px * 1.1f, bStartY + py * 1.1f, bEndX + px * 0.7f, bEndY + py * 0.7f, 1.5f)
        }
        shapes.color = inkOutline
        shapes.circle(bEndX, bEndY, 2.5f, 10)
        shapes.color = if (cannon.active) theme.cannonBarrelHi else cannonInactive
        shapes.circle(bStartX, bStartY, 3.0f, 10)
    }

    // -------------------------------------------------------------------------
    // 4. FLOATING 3D ANGLED NAVAL SHIPS & SHORE SAPPERS
    // -------------------------------------------------------------------------

    private fun drawIsoShip(
        shapes: ShapeRenderer,
        theme: HarborThemeGdxColors,
        ship: ShipEntity,
        gridX: Float,
        gridY: Float,
        waveT: Float,
        reducedMotion: Boolean,
    ) {
        val bob = if (reducedMotion) 0f else sin(waveT * 2.8f + ship.id * 1.4f) * 1.9f
        val zWater = HarborProjection.SEA_LEVEL_Z
        val sx = HarborProjection.playfieldToScreenX(ship.x, ship.y, gridX)
        val syWater = HarborProjection.playfieldToScreenY(ship.x, ship.y, zWater, gridY)
        val sy = syWater + bob

        val isFlashing = ship.hitFlashTimer > 0f
        val hullFront = if (isFlashing) hitFlashWhite else when (ship.kind) {
            ShipKind.IRONCLAD_MORTAR_BARGE -> ironcladHull
            ShipKind.POWDER_FIRE_SHIP -> rivalRedDark
            else -> rivalRed
        }
        val hullSide = if (isFlashing) hitFlashWhite else when (ship.kind) {
            ShipKind.IRONCLAD_MORTAR_BARGE -> ironcladDark
            else -> rivalRedDeep
        }
        val deckCol = if (isFlashing) hitFlashWhite else when (ship.kind) {
            ShipKind.IRONCLAD_MORTAR_BARGE -> ironcladTop
            else -> rivalDeck
        }

        val halfLen = (ship.width / Tuning.TILE_SIZE) * 11.5f
        val halfBeam = (ship.height / Tuning.TILE_SIZE) * 6.8f
        val hullH = when (ship.kind) {
            ShipKind.IRONCLAD_MORTAR_BARGE -> 11.5f
            ShipKind.BRASS_BRIGANTINE -> 10.0f
            else -> 8.0f
        }

        val ex = HarborProjection.EAST_UNIT_X
        val ey = HarborProjection.EAST_UNIT_Y
        val nx = HarborProjection.NORTH_UNIT_X
        val ny = HarborProjection.NORTH_UNIT_Y

        tmpColor.set(theme.seaFoam.r, theme.seaFoam.g, theme.seaFoam.b, 0.62f)
        shapes.color = tmpColor
        shapes.rectLine(sx + ex * halfLen * 0.8f, syWater + ey * halfLen * 0.8f, sx + ex * (halfLen + 15f), syWater + ey * (halfLen + 15f) + 3.5f, 2.2f)
        shapes.rectLine(sx + ex * halfLen * 0.8f, syWater + ey * halfLen * 0.8f, sx + ex * (halfLen + 14f), syWater + ey * (halfLen + 14f) - 4.0f, 2.0f)

        shapes.color = shadowDeep
        drawIsoDiamond(shapes, sx + 2f, syWater - 1.5f, halfLen * 1.15f, halfBeam * 1.05f)

        val bowX = sx - ex * halfLen * 1.20f
        val bowY = sy - ey * halfLen * 1.20f
        val sternSWx = sx + ex * halfLen - nx * halfBeam
        val sternSWy = sy + ey * halfLen - ny * halfBeam
        val sternNEx = sx + ex * halfLen + nx * halfBeam
        val sternNEy = sy + ey * halfLen + ny * halfBeam
        val midSWx = sx - ex * halfLen * 0.25f - nx * halfBeam
        val midSWy = sy - ey * halfLen * 0.25f - ny * halfBeam
        val midNWx = sx - ex * halfLen * 0.25f + nx * halfBeam
        val midNWy = sy - ey * halfLen * 0.25f + ny * halfBeam

        shapes.color = hullFront
        drawQuad(shapes, bowX, bowY + 2f, midSWx, midSWy, midSWx, midSWy + hullH, bowX, bowY + hullH + 2f)
        drawQuad(shapes, midSWx, midSWy, sternSWx, sternSWy, sternSWx, sternSWy + hullH, midSWx, midSWy + hullH)

        shapes.color = hullSide
        drawQuad(shapes, sternSWx, sternSWy, sternNEx, sternNEy, sternNEx, sternNEy + hullH, sternSWx, sternSWy + hullH)

        shapes.color = deckCol
        shapes.triangle(bowX, bowY + hullH + 2f, midSWx, midSWy + hullH, midNWx, midNWy + hullH)
        drawQuad(shapes, midSWx, midSWy + hullH, sternSWx, sternSWy + hullH, sternNEx, sternNEy + hullH, midNWx, midNWy + hullH)

        shapes.color = inkOutline
        shapes.rectLine(bowX, bowY + hullH + 2f, midSWx, midSWy + hullH, 1.5f)
        shapes.rectLine(midSWx, midSWy + hullH, sternSWx, sternSWy + hullH, 1.5f)
        shapes.rectLine(sternSWx, sternSWy + hullH, sternNEx, sternNEy + hullH, 1.4f)
        shapes.rectLine(sternNEx, sternNEy + hullH, midNWx, midNWy + hullH, 1.3f)
        shapes.rectLine(midNWx, midNWy + hullH, bowX, bowY + hullH + 2f, 1.4f)

        val deckY = sy + hullH + 1f
        when (ship.kind) {
            ShipKind.CORAL_SLOOP -> {
                drawIsoSailMast(shapes, sx - 2f, deckY, 24f, 11f, rivalRed, isFlashing)
            }
            ShipKind.BRASS_BRIGANTINE -> {
                shapes.color = wall2BrassBright
                shapes.circle((bowX + sternSWx) * 0.5f - 4f, (bowY + sternSWy) * 0.5f + hullH * 0.5f, 1.8f, 8)
                shapes.circle((bowX + sternSWx) * 0.5f + 5f, (bowY + sternSWy) * 0.5f + hullH * 0.45f, 1.8f, 8)
                drawIsoSailMast(shapes, sx - 8f, deckY + 2f, 25f, 10f, rivalRed, isFlashing)
                drawIsoSailMast(shapes, sx + 7f, deckY - 1f, 28f, 11f, wall2BrassBright, isFlashing)
            }
            ShipKind.IRONCLAD_MORTAR_BARGE -> {
                val casW = 16f
                val casH = 10f
                shapes.color = if (isFlashing) hitFlashWhite else ironcladHull
                shapes.rect(sx - casW * 0.5f, deckY, casW, casH)
                shapes.color = if (isFlashing) hitFlashWhite else ironcladTop
                drawIsoDiamond(shapes, sx, deckY + casH, casW * 0.72f, 5.2f)
                shapes.color = darkIron
                shapes.rectLine(sx - 2f, deckY + casH + 1f, sx - 13f, deckY + casH + 9f, 5.4f)
                shapes.color = wall2BrassBright
                shapes.circle(sx - 13f, deckY + casH + 9f, 2.2f, 8)
            }
            ShipKind.CORSAIR_LANDING_CRAFT -> {
                shapes.color = darkIron
                shapes.rectLine(bowX, bowY + hullH + 2f, bowX - 6f, bowY + hullH - 4f, 3.2f)
                shapes.color = rivalRed
                shapes.circle(sx - 4f, deckY + 3f, 3.2f, 8)
                shapes.circle(sx + 4f, deckY + 2f, 3.2f, 8)
                shapes.color = wall2BrassBright
                shapes.circle(sx, deckY + 5f, 2.4f, 8)
            }
            ShipKind.POWDER_FIRE_SHIP -> {
                shapes.color = timberCarriage
                shapes.rect(sx - 7f, deckY, 6f, 6f)
                shapes.rect(sx + 1f, deckY - 1f, 6f, 6f)
                val flicker = if (reducedMotion) 0f else sin(waveT * 14f + ship.id) * 2.5f
                shapes.color = emberOrange
                shapes.triangle(sx - 10f, deckY + 4f, sx + 6f, deckY + 4f, sx - 2f, deckY + 20f + flicker)
                shapes.color = wall2BrassBright
                shapes.triangle(sx - 6f, deckY + 4f, sx + 3f, deckY + 4f, sx - 1.5f, deckY + 14f + flicker * 0.7f)
            }
        }

        if (ship.hp < ship.maxHp && ship.maxHp > 1f) {
            val barW = 24f
            val barH = 3.8f
            val barX = sx - barW * 0.5f
            val barY = deckY + 31f
            shapes.color = inkOutline
            shapes.rect(barX - 1f, barY - 1f, barW + 2f, barH + 2f)
            shapes.color = rivalRed
            shapes.rect(barX, barY, barW * (ship.hp / ship.maxHp).coerceIn(0f, 1f), barH)
        }
    }

    private fun drawIsoSailMast(
        shapes: ShapeRenderer,
        mx: Float,
        my: Float,
        mastH: Float,
        sailW: Float,
        pennantCol: Color,
        isFlashing: Boolean,
    ) {
        shapes.color = inkOutline
        shapes.rect(mx - 1.1f, my, 2.2f, mastH)
        shapes.color = if (isFlashing) hitFlashWhite else sailShade
        shapes.triangle(mx + 1f, my + mastH - 3f, mx + 1f, my + 5f, mx - sailW, my + mastH * 0.48f)
        shapes.color = if (isFlashing) hitFlashWhite else sailCream
        shapes.triangle(mx - 0.5f, my + mastH - 3f, mx - 0.5f, my + 6f, mx - sailW * 0.86f, my + mastH * 0.52f)
        shapes.color = inkOutline
        shapes.rectLine(mx, my + mastH - 3f, mx - sailW, my + mastH * 0.48f, 1.1f)
        shapes.color = pennantCol
        shapes.triangle(mx + 1f, my + mastH, mx + 1f, my + mastH - 4.2f, mx + 8.5f, my + mastH - 2.1f)
    }

    private fun drawIsoSapper(
        shapes: ShapeRenderer,
        sapper: SapperEntity,
        gridX: Float,
        gridY: Float,
        waveT: Float,
        reducedMotion: Boolean,
    ) {
        val sx = HarborProjection.playfieldToScreenX(sapper.x, sapper.y, gridX)
        val sy = HarborProjection.playfieldToScreenY(sapper.x, sapper.y, HarborProjection.LAND_LEVEL_Z, gridY)
        val hop = if (reducedMotion) 0f else abs(sin(waveT * 10f + sapper.id)) * 2.5f

        shapes.color = shadowGround
        drawIsoDiamond(shapes, sx, sy, 6.5f, 3.6f)

        shapes.color = inkOutline
        shapes.circle(sx, sy + 6f + hop, 5.4f, 10)
        shapes.color = rivalRed
        shapes.circle(sx, sy + 6f + hop, 4.2f, 10)

        shapes.color = timberCarriage
        shapes.rect(sx - 3.6f, sy + 9.5f + hop, 7.2f, 5.2f)
        shapes.color = if (sapper.isArming) wall2BrassBright else emberOrange
        shapes.circle(sx + 3.2f, sy + 15.2f + hop, if (sapper.isArming) 3.0f else 2.0f, 8)
    }

    // -------------------------------------------------------------------------
    // 5. BREACH HINTS & 3D EXTRUDED GHOST POLYOMINO
    // -------------------------------------------------------------------------

    private fun drawIsoBreachHints(
        shapes: ShapeRenderer,
        state: HarborState,
        gridX: Float,
        gridY: Float,
        waveT: Float,
        reducedMotion: Boolean,
    ) {
        val bob = if (reducedMotion) 0f else sin(waveT * 5.5f) * 3.8f
        val z0 = HarborProjection.LAND_LEVEL_Z + 0.8f

        for (i in state.breachHints.indices) {
            val h = state.breachHints[i]
            tmpColor.set(breachArrow.r, breachArrow.g, breachArrow.b, 0.34f)
            shapes.color = tmpColor
            drawIsoTileTop(shapes, h.col.toFloat(), h.row.toFloat(), 1f, 1f, z0, gridX, gridY)
            shapes.color = breachArrow
            drawIsoTileOutline(shapes, h.col.toFloat(), h.row.toFloat(), 1f, 1f, z0, gridX, gridY, 1.8f)

            val cx = HarborProjection.gridToScreenX(h.col + 0.5f, h.row + 0.5f, gridX)
            val cy = HarborProjection.gridToScreenY(h.col + 0.5f, h.row + 0.5f, 14f + bob, gridY)
            shapes.color = inkOutline
            shapes.triangle(cx - 7.5f, cy + 8.5f, cx + 7.5f, cy + 8.5f, cx, cy - 2.0f)
            shapes.color = breachArrow
            shapes.triangle(cx - 5.5f, cy + 7.2f, cx + 5.5f, cy + 7.2f, cx, cy)
        }
    }

    private fun drawIsoGhostPolyomino(
        shapes: ShapeRenderer,
        theme: HarborThemeGdxColors,
        state: HarborState,
        ghost: GhostPlacement,
        gridX: Float,
        gridY: Float,
        waveT: Float,
        reducedMotion: Boolean,
    ) {
        val offsets = PolyominoBag.cellsFor(ghost.piece)
        val count = offsets.size.coerceAtMost(ghostBucketCells.size)
        val pulse = if (reducedMotion) 0.65f else 0.56f + 0.14f * sin(waveT * 6.0f)
        val baseTint = when {
            !ghost.isValid -> ghostInvalid
            ghost.closesEnclosure -> theme.courtyardSealFlash
            else -> ghostValid
        }

        // Insertion-sort ghost's <= 5 cell indices by painter bucket (zero allocations!).
        for (i in 0 until count) {
            ghostBucketCells[i] = i
        }
        for (i in 1 until count) {
            val keyIdx = ghostBucketCells[i]
            val keyBucket = HarborProjection.painterBucket(
                ghost.anchorCol + offsets[keyIdx].col,
                ghost.anchorRow + offsets[keyIdx].row,
                state.grid.rows,
            )
            var j = i - 1
            while (j >= 0) {
                val prevIdx = ghostBucketCells[j]
                val prevBucket = HarborProjection.painterBucket(
                    ghost.anchorCol + offsets[prevIdx].col,
                    ghost.anchorRow + offsets[prevIdx].row,
                    state.grid.rows,
                )
                if (prevBucket <= keyBucket) break
                ghostBucketCells[j + 1] = prevIdx
                j--
            }
            ghostBucketCells[j + 1] = keyIdx
        }

        val h = if (ghost.piece.material == WallMaterial.BRASS_2HP) {
            HarborProjection.WALL_2HP_HEIGHT
        } else {
            HarborProjection.WALL_1HP_HEIGHT
        }
        val z0 = HarborProjection.LAND_LEVEL_Z + 0.5f

        for (k in 0 until count) {
            val off = offsets[ghostBucketCells[k]]
            val c = ghost.anchorCol + off.col
            val r = ghost.anchorRow + off.row
            if (!state.grid.inBounds(c, r)) continue
            val cf = c.toFloat()
            val rf = r.toFloat()

            tmpColor.set(baseTint.r, baseTint.g, baseTint.b, 0.28f)
            shapes.color = tmpColor
            drawIsoTileTop(shapes, cf, rf, 1f, 1f, z0, gridX, gridY)

            val swX = HarborProjection.gridToScreenX(cf, rf, gridX)
            val swY = HarborProjection.gridToScreenY(cf, rf, z0, gridY)
            val seX = HarborProjection.gridToScreenX(cf + 1f, rf, gridX)
            val seY = HarborProjection.gridToScreenY(cf + 1f, rf, z0, gridY)
            val neX = HarborProjection.gridToScreenX(cf + 1f, rf + 1f, gridX)
            val neY = HarborProjection.gridToScreenY(cf + 1f, rf + 1f, z0, gridY)
            val nwX = HarborProjection.gridToScreenX(cf, rf + 1f, gridX)
            val nwY = HarborProjection.gridToScreenY(cf, rf + 1f, z0, gridY)

            tmpColor.set(baseTint.r * 0.85f, baseTint.g * 0.85f, baseTint.b * 0.85f, pulse * 0.62f)
            shapes.color = tmpColor
            drawQuad(shapes, swX, swY, seX, seY, seX, seY + h, swX, swY + h)

            tmpColor.set(baseTint.r * 0.65f, baseTint.g * 0.65f, baseTint.b * 0.65f, pulse * 0.62f)
            shapes.color = tmpColor
            drawQuad(shapes, seX, seY, neX, neY, neX, neY + h, seX, seY + h)

            tmpColor.set(
                (baseTint.r * 0.7f + 0.3f).coerceAtMost(1f),
                (baseTint.g * 0.7f + 0.3f).coerceAtMost(1f),
                (baseTint.b * 0.7f + 0.3f).coerceAtMost(1f),
                pulse * 0.78f,
            )
            shapes.color = tmpColor
            drawQuad(shapes, swX, swY + h, seX, seY + h, neX, neY + h, nwX, nwY + h)

            tmpColor.set(baseTint.r, baseTint.g, baseTint.b, 0.96f)
            shapes.color = tmpColor
            shapes.rectLine(swX, swY + h, seX, seY + h, 1.8f)
            shapes.rectLine(seX, seY + h, neX, neY + h, 1.8f)
            shapes.rectLine(neX, neY + h, nwX, nwY + h, 1.6f)
            shapes.rectLine(nwX, nwY + h, swX, swY + h, 1.6f)
        }
    }

    // -------------------------------------------------------------------------
    // 6. 2.5D PARABOLIC SHELL ARCS, VFX, TAP PULSE & RETICLE
    // -------------------------------------------------------------------------

    private fun drawIsoShells(
        shapes: ShapeRenderer,
        theme: HarborThemeGdxColors,
        state: HarborState,
        gridX: Float,
        gridY: Float,
    ) {
        val grid = state.grid
        for (i in state.shellPool.indices) {
            val shell = state.shellPool[i]
            if (!shell.active) continue
            drawIsoShell(shapes, theme, grid, shell, gridX, gridY)
        }
    }

    private fun drawIsoShell(
        shapes: ShapeRenderer,
        theme: HarborThemeGdxColors,
        grid: HarborGrid,
        shell: ShellEntity,
        gridX: Float,
        gridY: Float,
    ) {
        val progress = (shell.elapsed / shell.duration.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
        val groundZ = surfaceElevationAtPlayfield(grid, shell.x, shell.y)
        val shadowX = HarborProjection.playfieldToScreenX(shell.x, shell.y, gridX)
        val shadowY = HarborProjection.playfieldToScreenY(shell.x, shell.y, groundZ, gridY)

        val shadowScale = (1f - (shell.z / 180f).coerceIn(0f, 0.55f))
        shapes.color = shadowDeep
        drawIsoDiamond(shapes, shadowX, shadowY, 5.8f * shadowScale, 3.4f * shadowScale)

        val isPlayer = shell.side == Side.PLAYER
        val trailCol = if (isPlayer) theme.playerArcGlow else theme.enemyArcGlow
        val coreCol = if (isPlayer) theme.playerArcCore else rivalRed
        val startZ = if (isPlayer) HarborProjection.CANNON_PEDESTAL_HEIGHT + 6f else HarborProjection.SEA_LEVEL_Z + 12f
        val endZ = surfaceElevationAtPlayfield(grid, shell.targetX, shell.targetY)

        val steps = 7
        for (s in 1..steps) {
            val u = (progress - s * 0.055f).coerceAtLeast(0f)
            if (u <= 0f) break
            HarborBallistics.sampleArcPoint(
                shell.startX, shell.startY, shell.targetX, shell.targetY, shell.apexHeight, u, arcBuf,
            )
            val interpBaseZ = startZ + (endZ - startZ) * u
            val elev = interpBaseZ + arcBuf[2] * HarborProjection.SHELL_ELEVATION_SCALE
            val px = HarborProjection.playfieldToScreenX(arcBuf[0], arcBuf[1], gridX)
            val py = HarborProjection.playfieldToScreenY(arcBuf[0], arcBuf[1], elev, gridY)
            val fade = (1f - s.toFloat() / (steps + 1f))
            tmpColor.set(trailCol.r, trailCol.g, trailCol.b, 0.72f * fade)
            shapes.color = tmpColor
            shapes.circle(px, py, 2.2f + 1.8f * fade, 8)
        }

        val interpBaseZ = startZ + (endZ - startZ) * progress
        val shellElev = interpBaseZ + shell.z * HarborProjection.SHELL_ELEVATION_SCALE
        val sx = HarborProjection.playfieldToScreenX(shell.x, shell.y, gridX)
        val sy = HarborProjection.playfieldToScreenY(shell.x, shell.y, shellElev, gridY)
        val r = if (shell.isSiegeBomb) 5.6f else 4.2f

        tmpColor.set(trailCol.r, trailCol.g, trailCol.b, 0.42f)
        shapes.color = tmpColor
        shapes.circle(sx, sy, r * 1.85f, 12)
        shapes.color = inkOutline
        shapes.circle(sx, sy, r + 1.1f, 12)
        shapes.color = coreCol
        shapes.circle(sx, sy, r, 12)
        shapes.color = cottonWhite
        shapes.circle(sx - r * 0.25f, sy + r * 0.28f, r * 0.36f, 8)
    }

    private fun drawIsoVfxPool(
        shapes: ShapeRenderer,
        vfxPool: Array<IronQuayWorldRenderer.VfxInstance>,
        grid: HarborGrid,
        gridX: Float,
        gridY: Float,
        reducedMotion: Boolean,
    ) {
        for (i in vfxPool.indices) {
            val vfx = vfxPool[i]
            if (!vfx.active) continue
            val u = (vfx.elapsed / vfx.duration.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
            val fade = 1f - u
            val z = surfaceElevationAtPlayfield(grid, vfx.x, vfx.y)
            val sx = HarborProjection.playfieldToScreenX(vfx.x, vfx.y, gridX)
            val sy = HarborProjection.playfieldToScreenY(vfx.x, vfx.y, z + 4f, gridY)

            when (vfx.kind) {
                VfxKind.MUZZLE_FLASH -> {
                    val my = HarborProjection.playfieldToScreenY(
                        vfx.x,
                        vfx.y,
                        z + HarborProjection.CANNON_PEDESTAL_HEIGHT + 8f,
                        gridY,
                    )
                    val smokeRad = (6f + u * 11f)
                    tmpColor.set(cottonWhite.r, cottonWhite.g, cottonWhite.b, fade * 0.68f)
                    shapes.color = tmpColor
                    shapes.circle(sx + 6f * u, my + 4f * u, smokeRad, 10)
                    tmpColor.set(wall2BrassBright.r, wall2BrassBright.g, wall2BrassBright.b, fade * 0.92f)
                    shapes.color = tmpColor
                    shapes.circle(sx, my, (10.5f * fade).coerceAtLeast(2.0f), 10)
                }
                VfxKind.SHELL_SPLASH_WATER -> {
                    val rad = vfx.radius * (0.35f + 0.85f * u)
                    tmpColor.set(cottonWhite.r, cottonWhite.g, cottonWhite.b, fade * 0.85f)
                    shapes.color = tmpColor
                    drawIsoDiamond(shapes, sx, sy, rad * 0.9f, rad * 0.50f)
                    shapes.circle(sx, sy + u * 12f, (5.5f * fade).coerceAtLeast(1.2f), 10)
                }
                VfxKind.WALL_BREACHED -> {
                    val rad = vfx.radius * (0.45f + 0.75f * u)
                    tmpColor.set(breachArrow.r, breachArrow.g, breachArrow.b, fade * 0.70f)
                    shapes.color = tmpColor
                    drawIsoDiamondOutline(shapes, sx, sy + 6f, rad * 0.85f, rad * 0.52f, 2.4f)
                    tmpColor.set(wall1Top.r, wall1Top.g, wall1Top.b, fade * 0.85f)
                    shapes.color = tmpColor
                    if (reducedMotion) {
                        shapes.circle(sx, sy + 8f, 6.0f * fade + 1.5f, 10)
                    } else {
                        val spread = 5f + u * 18f
                        val lift = 10f * u * (1f - u) * 4f + 6f
                        shapes.circle(sx - spread, sy + lift, 3.2f * fade + 1f, 6)
                        shapes.circle(sx + spread * 0.9f, sy + lift * 0.85f, 2.8f * fade + 1f, 6)
                        shapes.color = wall1TimberCap
                        shapes.circle(sx + spread * 0.3f, sy + lift + 5f, 3.0f * fade + 1f, 6)
                        shapes.circle(sx - spread * 0.4f, sy + lift * 0.6f, 2.6f * fade + 1f, 6)
                    }
                }
                VfxKind.WALL_DAMAGED -> {
                    // Brass 2-HP wall deflection glint & armor ring.
                    val rad = vfx.radius * (0.40f + 0.70f * u)
                    tmpColor.set(wall2BrassBright.r, wall2BrassBright.g, wall2BrassBright.b, fade * 0.92f)
                    shapes.color = tmpColor
                    drawIsoDiamondOutline(shapes, sx, sy + 12f, rad * 0.85f, rad * 0.52f, 2.6f)
                    shapes.circle(sx, sy + 14f, (6.5f * fade).coerceAtLeast(1.8f), 10)
                }
                VfxKind.POWDER_CHAIN_BLAST,
                VfxKind.SAPPER_BLAST,
                VfxKind.SHIP_SUNK,
                -> {
                    val rad = vfx.radius * (0.25f + 0.85f * u)
                    tmpColor.set(emberOrange.r, emberOrange.g, emberOrange.b, fade * 0.65f)
                    shapes.color = tmpColor
                    shapes.circle(sx, sy + u * 6f, rad * 0.55f, 14)
                    tmpColor.set(wall2BrassBright.r, wall2BrassBright.g, wall2BrassBright.b, fade * 0.88f)
                    shapes.color = tmpColor
                    shapes.circle(sx, sy + u * 8f, rad * 0.30f, 12)
                }
                VfxKind.COURTYARD_SEALED -> {
                    val rad = vfx.radius * (0.4f + 0.75f * u)
                    val fillAlpha = if (reducedMotion) fade * 0.25f else fade * 0.42f
                    tmpColor.set(0.31f, 0.82f, 0.77f, fillAlpha)
                    shapes.color = tmpColor
                    drawIsoDiamond(shapes, sx, sy, rad * 0.9f, rad * 0.55f)
                    tmpColor.set(0.31f, 0.82f, 0.77f, fade * (if (reducedMotion) 0.55f else 0.92f))
                    shapes.color = tmpColor
                    drawIsoDiamondOutline(shapes, sx, sy + 2f, rad * 0.96f, rad * 0.59f, 2.4f)
                }
                else -> {
                    val rad = vfx.radius * (0.3f + 0.6f * u)
                    tmpColor.set(wall2BrassBright.r, wall2BrassBright.g, wall2BrassBright.b, fade * 0.82f)
                    shapes.color = tmpColor
                    shapes.circle(sx, sy + u * 6f, (rad * 0.38f).coerceAtLeast(2.0f), 10)
                }
            }
        }
    }

    private fun drawIsoTapPulse(shapes: ShapeRenderer, x: Float, y: Float, timer: Float) {
        val u = 1f - (timer / 0.30f).coerceIn(0f, 1f)
        val r = 8f + u * 18f
        tmpColor.set(wall2BrassBright.r, wall2BrassBright.g, wall2BrassBright.b, (1f - u) * 0.85f)
        shapes.color = tmpColor
        drawIsoDiamondOutline(shapes, x, y, r, r * 0.58f, 2.2f)
    }

    private fun drawIsoReticle(
        shapes: ShapeRenderer,
        x: Float,
        y: Float,
        waveT: Float,
        reducedMotion: Boolean,
    ) {
        val pulse = if (reducedMotion) 1f else 0.92f + 0.12f * sin(waveT * 6f)
        val r = 14f * pulse
        shapes.color = inkOutline
        drawIsoDiamondOutline(shapes, x, y, r + 1.5f, (r + 1.5f) * 0.6f, 3.2f)
        shapes.color = wall2BrassBright
        drawIsoDiamondOutline(shapes, x, y, r, r * 0.6f, 1.8f)
        shapes.circle(x, y, 2.4f, 8)
    }

    // -------------------------------------------------------------------------
    // 7. GEOMETRY HELPERS (ZERO ALLOCATIONS)
    // -------------------------------------------------------------------------

    private fun surfaceElevationAtPlayfield(grid: HarborGrid, px: Float, py: Float): Float {
        val col = grid.worldToCol(px).coerceIn(0, grid.cols - 1)
        val row = grid.worldToRow(py).coerceIn(0, grid.rows - 1)
        return if (grid.cell(col, row).isWater) HarborProjection.SEA_LEVEL_Z else HarborProjection.LAND_LEVEL_Z
    }

    private fun drawIsoBox(
        shapes: ShapeRenderer,
        colF: Float,
        rowF: Float,
        wTiles: Float,
        hTiles: Float,
        zBottom: Float,
        zTop: Float,
        gridX: Float,
        gridY: Float,
        topCol: Color,
        southCol: Color,
        eastCol: Color,
        outlineWidth: Float,
    ) {
        val swX = HarborProjection.gridToScreenX(colF, rowF, gridX)
        val swY0 = HarborProjection.gridToScreenY(colF, rowF, zBottom, gridY)
        val seX = HarborProjection.gridToScreenX(colF + wTiles, rowF, gridX)
        val seY0 = HarborProjection.gridToScreenY(colF + wTiles, rowF, zBottom, gridY)
        val neX = HarborProjection.gridToScreenX(colF + wTiles, rowF + hTiles, gridX)
        val neY0 = HarborProjection.gridToScreenY(colF + wTiles, rowF + hTiles, zBottom, gridY)
        val nwX = HarborProjection.gridToScreenX(colF, rowF + hTiles, gridX)
        val nwY0 = HarborProjection.gridToScreenY(colF, rowF + hTiles, zBottom, gridY)

        val h = zTop - zBottom
        val swY1 = swY0 + h
        val seY1 = seY0 + h
        val neY1 = neY0 + h
        val nwY1 = nwY0 + h

        shapes.color = southCol
        drawQuad(shapes, swX, swY0, seX, seY0, seX, seY1, swX, swY1)
        shapes.color = eastCol
        drawQuad(shapes, seX, seY0, neX, neY0, neX, neY1, seX, seY1)
        shapes.color = topCol
        drawQuad(shapes, swX, swY1, seX, seY1, neX, neY1, nwX, nwY1)

        if (outlineWidth > 0f) {
            shapes.color = inkOutline
            shapes.rectLine(swX, swY1, seX, seY1, outlineWidth)
            shapes.rectLine(seX, seY1, neX, neY1, outlineWidth)
            shapes.rectLine(neX, neY1, nwX, nwY1, outlineWidth * 0.85f)
            shapes.rectLine(nwX, nwY1, swX, swY1, outlineWidth * 0.85f)
            shapes.rectLine(swX, swY0, swX, swY1, outlineWidth * 0.9f)
            shapes.rectLine(seX, seY0, seX, seY1, outlineWidth)
            shapes.rectLine(neX, neY0, neX, neY1, outlineWidth * 0.9f)
            shapes.rectLine(swX, swY0, seX, seY0, outlineWidth * 0.9f)
            shapes.rectLine(seX, seY0, neX, neY0, outlineWidth * 0.9f)
        }
    }

    private fun drawIsoTileTop(
        shapes: ShapeRenderer,
        colF: Float,
        rowF: Float,
        wTiles: Float,
        hTiles: Float,
        z: Float,
        gridX: Float,
        gridY: Float,
        pad: Float = 0f,
    ) {
        val swX = HarborProjection.gridToScreenX(colF, rowF, gridX) - pad
        val swY = HarborProjection.gridToScreenY(colF, rowF, z, gridY)
        val seX = HarborProjection.gridToScreenX(colF + wTiles, rowF, gridX) + pad
        val seY = HarborProjection.gridToScreenY(colF + wTiles, rowF, z, gridY) - pad
        val neX = HarborProjection.gridToScreenX(colF + wTiles, rowF + hTiles, gridX) + pad
        val neY = HarborProjection.gridToScreenY(colF + wTiles, rowF + hTiles, z, gridY) + pad
        val nwX = HarborProjection.gridToScreenX(colF, rowF + hTiles, gridX) - pad
        val nwY = HarborProjection.gridToScreenY(colF, rowF + hTiles, z, gridY) + pad
        drawQuad(shapes, swX, swY, seX, seY, neX, neY, nwX, nwY)
    }

    private fun drawIsoTileOutline(
        shapes: ShapeRenderer,
        colF: Float,
        rowF: Float,
        wTiles: Float,
        hTiles: Float,
        z: Float,
        gridX: Float,
        gridY: Float,
        thickness: Float,
    ) {
        val swX = HarborProjection.gridToScreenX(colF, rowF, gridX)
        val swY = HarborProjection.gridToScreenY(colF, rowF, z, gridY)
        val seX = HarborProjection.gridToScreenX(colF + wTiles, rowF, gridX)
        val seY = HarborProjection.gridToScreenY(colF + wTiles, rowF, z, gridY)
        val neX = HarborProjection.gridToScreenX(colF + wTiles, rowF + hTiles, gridX)
        val neY = HarborProjection.gridToScreenY(colF + wTiles, rowF + hTiles, z, gridY)
        val nwX = HarborProjection.gridToScreenX(colF, rowF + hTiles, gridX)
        val nwY = HarborProjection.gridToScreenY(colF, rowF + hTiles, z, gridY)
        shapes.rectLine(swX, swY, seX, seY, thickness)
        shapes.rectLine(seX, seY, neX, neY, thickness)
        shapes.rectLine(neX, neY, nwX, nwY, thickness)
        shapes.rectLine(nwX, nwY, swX, swY, thickness)
    }

    private fun drawIsoDiamond(shapes: ShapeRenderer, cx: Float, cy: Float, rx: Float, ry: Float) {
        drawQuad(shapes, cx, cy - ry, cx + rx, cy, cx, cy + ry, cx - rx, cy)
    }

    private fun drawIsoDiamondOutline(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        rx: Float,
        ry: Float,
        thickness: Float,
    ) {
        shapes.rectLine(cx, cy - ry, cx + rx, cy, thickness)
        shapes.rectLine(cx + rx, cy, cx, cy + ry, thickness)
        shapes.rectLine(cx, cy + ry, cx - rx, cy, thickness)
        shapes.rectLine(cx - rx, cy, cx, cy - ry, thickness)
    }

    private fun drawQuad(
        shapes: ShapeRenderer,
        x1: Float, y1: Float,
        x2: Float, y2: Float,
        x3: Float, y3: Float,
        x4: Float, y4: Float,
    ) {
        shapes.triangle(x1, y1, x2, y2, x3, y3)
        shapes.triangle(x1, y1, x3, y3, x4, y4)
    }

    companion object {
        private const val LABEL_TAP_KEEP = "TAP KEEP"
        private const val LABEL_SEALS = "SEALS!"
    }
}
