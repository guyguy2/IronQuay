package com.happypuppy.ironquay.sim

import kotlin.math.floor
import kotlin.math.hypot

/**
 * Pure-Kotlin, zero-allocation bijective 45-degree oblique-isometric projection for Iron Quay.
 *
 * Maps the `27x15` harbor grid (`cols 0..26` left-land -> right-sea, `rows 0..14` south -> north)
 * onto an angled 3D diorama fitted tightly inside the `800x448u` playfield frame so both South
 * (front) and East (seaward) extruded faces are visible and strictly back-to-front sortable via
 * diagonal sweep `s = col + (rows - 1 - row)`.
 *
 * Zero `android.*` or `com.badlogic.gdx.*` imports.
 */
object HarborProjection {
    // Basis vectors fitted tightly inside 800x448u playfield with room for 3D cliffs & tall Keeps.
    // East (+col): slopes right & gently down (-7.9 deg).
    // North (+row): slants up & right (+67.6 deg, tilted ~22.4 deg off vertical).
    const val EAST_X: Float = 24.6f
    const val EAST_Y: Float = -3.4f
    const val NORTH_X: Float = 8.4f
    const val NORTH_Y: Float = 20.4f

    // Exact 2x2 determinant (area of one projected tile in virtual units^2 = 530.40).
    const val DET: Float = EAST_X * NORTH_Y - EAST_Y * NORTH_X

    // Precomputed unit basis vectors for aligning angled 3D ships and sea crests.
    private val eastLen: Float = hypot(EAST_X, EAST_Y)
    private val northLen: Float = hypot(NORTH_X, NORTH_Y)
    val EAST_UNIT_X: Float = EAST_X / eastLen
    val EAST_UNIT_Y: Float = EAST_Y / eastLen
    val NORTH_UNIT_X: Float = NORTH_X / northLen
    val NORTH_UNIT_Y: Float = NORTH_Y / northLen

    // Origin offset relative to (playfieldGridX, playfieldGridY) so the entire 27x15 slab,
    // 10u limestone sea cliff drop, 8u water cutaway plinth, and tall Keeps stay inside 800x448u.
    const val ORIGIN_OFFSET_X: Float = 4.9f
    const val ORIGIN_OFFSET_Y: Float = 117.0f

    // Vertical extrusion heights in screen-Y virtual units.
    const val SEA_LEVEL_Z: Float = -10.0f
    const val LAND_LEVEL_Z: Float = 0.0f
    const val LAND_PLINTH_DEPTH: Float = 18.0f
    const val WATER_PLINTH_DEPTH: Float = 8.0f
    const val WALL_1HP_HEIGHT: Float = 15.5f
    const val WALL_2HP_HEIGHT: Float = 21.0f
    const val KEEP_TOWER_HEIGHT: Float = 32.0f
    const val KEEP_ROOF_HEIGHT: Float = 13.0f
    const val CANNON_PEDESTAL_HEIGHT: Float = 11.5f
    const val SHELL_ELEVATION_SCALE: Float = 0.85f

    /** Projects continuous grid coords `(colF in 0..27, rowF in 0..15)` to screen X. */
    fun gridToScreenX(colF: Float, rowF: Float, gridX: Float): Float =
        gridX + ORIGIN_OFFSET_X + colF * EAST_X + rowF * NORTH_X

    /** Projects continuous grid coords `(colF in 0..27, rowF in 0..15)` + vertical [elevation] to screen Y. */
    fun gridToScreenY(colF: Float, rowF: Float, elevation: Float, gridY: Float): Float =
        gridY + ORIGIN_OFFSET_Y + colF * EAST_Y + rowF * NORTH_Y + elevation

    /** Zero-allocation pair projection writing `[screenX, screenY]` into [outXY]. */
    fun gridToScreen(
        colF: Float,
        rowF: Float,
        elevation: Float,
        gridX: Float,
        gridY: Float,
        outXY: FloatArray,
    ) {
        outXY[0] = gridToScreenX(colF, rowF, gridX)
        outXY[1] = gridToScreenY(colF, rowF, elevation, gridY)
    }

    /** Projects playfield world coords `(px in 0..PLAYFIELD_WIDTH, py in 0..PLAYFIELD_HEIGHT)` to screen X. */
    fun playfieldToScreenX(px: Float, py: Float, gridX: Float): Float =
        gridToScreenX(px / Tuning.TILE_SIZE, py / Tuning.TILE_SIZE, gridX)

    /** Projects playfield world coords `(px in 0..PLAYFIELD_WIDTH, py in 0..PLAYFIELD_HEIGHT)` + vertical [elevation] to screen Y. */
    fun playfieldToScreenY(px: Float, py: Float, elevation: Float, gridY: Float): Float =
        gridToScreenY(px / Tuning.TILE_SIZE, py / Tuning.TILE_SIZE, elevation, gridY)

    /** Exact inverse projection from screen `(sx, sy)` onto plane at [elevation] -> continuous grid col. */
    fun screenToGridColF(
        sx: Float,
        sy: Float,
        gridX: Float,
        gridY: Float,
        elevation: Float = LAND_LEVEL_Z,
    ): Float {
        val dx = sx - (gridX + ORIGIN_OFFSET_X)
        val dy = sy - (gridY + ORIGIN_OFFSET_Y + elevation)
        return (dx * NORTH_Y - dy * NORTH_X) / DET
    }

    /** Exact inverse projection from screen `(sx, sy)` onto plane at [elevation] -> continuous grid row. */
    fun screenToGridRowF(
        sx: Float,
        sy: Float,
        gridX: Float,
        gridY: Float,
        elevation: Float = LAND_LEVEL_Z,
    ): Float {
        val dx = sx - (gridX + ORIGIN_OFFSET_X)
        val dy = sy - (gridY + ORIGIN_OFFSET_Y + elevation)
        return (EAST_X * dy - EAST_Y * dx) / DET
    }

    /** Zero-allocation inverse projection writing `[colF, rowF]` into [outColRow]. */
    fun screenToGrid(
        sx: Float,
        sy: Float,
        gridX: Float,
        gridY: Float,
        outColRow: FloatArray,
        elevation: Float = LAND_LEVEL_Z,
    ) {
        val dx = sx - (gridX + ORIGIN_OFFSET_X)
        val dy = sy - (gridY + ORIGIN_OFFSET_Y + elevation)
        outColRow[0] = (dx * NORTH_Y - dy * NORTH_X) / DET
        outColRow[1] = (EAST_X * dy - EAST_Y * dx) / DET
    }

    /** Exact inverse projection to integer grid cell column (floor). */
    fun screenToGridCol(
        sx: Float,
        sy: Float,
        gridX: Float,
        gridY: Float,
        elevation: Float = LAND_LEVEL_Z,
    ): Int = floor(screenToGridColF(sx, sy, gridX, gridY, elevation)).toInt()

    /** Exact inverse projection to integer grid cell row (floor). */
    fun screenToGridRow(
        sx: Float,
        sy: Float,
        gridX: Float,
        gridY: Float,
        elevation: Float = LAND_LEVEL_Z,
    ): Int = floor(screenToGridRowF(sx, sy, gridX, gridY, elevation)).toInt()

    /** Inverse projection directly into clamped playfield coordinates `[0..PLAYFIELD_WIDTH] x [0..PLAYFIELD_HEIGHT]`. */
    fun screenToPlayfieldX(
        sx: Float,
        sy: Float,
        gridX: Float,
        gridY: Float,
        elevation: Float = LAND_LEVEL_Z,
    ): Float = (screenToGridColF(sx, sy, gridX, gridY, elevation) * Tuning.TILE_SIZE)
        .coerceIn(0f, Tuning.PLAYFIELD_WIDTH)

    fun screenToPlayfieldY(
        sx: Float,
        sy: Float,
        gridX: Float,
        gridY: Float,
        elevation: Float = LAND_LEVEL_Z,
    ): Float = (screenToGridRowF(sx, sy, gridX, gridY, elevation) * Tuning.TILE_SIZE)
        .coerceIn(0f, Tuning.PLAYFIELD_HEIGHT)

    /** Transforms a screen-space drag delta `(dsx, dsy)` into continuous grid `(dCol, dRow)`. */
    fun screenDeltaToColDelta(dsx: Float, dsy: Float): Float =
        (dsx * NORTH_Y - dsy * NORTH_X) / DET

    fun screenDeltaToRowDelta(dsx: Float, dsy: Float): Float =
        (EAST_X * dsy - EAST_Y * dsx) / DET

    /**
     * Strict painter's algorithm diagonal bucket for a `1x1` cell `(col, row)` or `2x2` entity
     * anchored at bottom-left `(col, row)`. Lower buckets are strictly behind higher buckets.
     */
    fun painterBucket(col: Int, row: Int, rows: Int = Tuning.GRID_ROWS): Int =
        col + (rows - 1 - row)
}
