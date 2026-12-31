package com.happypuppy.ironquay.sim

import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HarborProjectionTest {

    @Test
    fun gridToScreenAndScreenToGridRoundTripExactlyAcrossAllCellsAndCorners() {
        val gridX = 16f
        val gridY = 18f
        val screenBuf = FloatArray(2)
        val gridBuf = FloatArray(2)

        val offsets = arrayOf(
            0.50f to 0.50f,
            0.05f to 0.05f,
            0.95f to 0.05f,
            0.05f to 0.95f,
            0.95f to 0.95f,
        )
        for (row in 0 until Tuning.GRID_ROWS) {
            for (col in 0 until Tuning.GRID_COLS) {
                for ((dc, dr) in offsets) {
                    val colF = col + dc
                    val rowF = row + dr
                    HarborProjection.gridToScreen(colF, rowF, HarborProjection.LAND_LEVEL_Z, gridX, gridY, screenBuf)
                    HarborProjection.screenToGrid(screenBuf[0], screenBuf[1], gridX, gridY, gridBuf, HarborProjection.LAND_LEVEL_Z)

                    assertEquals("colF mismatch at ($col,$row)+($dc,$dr)", colF, gridBuf[0], 1e-4f)
                    assertEquals("rowF mismatch at ($col,$row)+($dc,$dr)", rowF, gridBuf[1], 1e-4f)
                    assertEquals(
                        "Exact cell col mismatch at ($col,$row)+($dc,$dr)",
                        col,
                        HarborProjection.screenToGridCol(screenBuf[0], screenBuf[1], gridX, gridY),
                    )
                    assertEquals(
                        "Exact cell row mismatch at ($col,$row)+($dc,$dr)",
                        row,
                        HarborProjection.screenToGridRow(screenBuf[0], screenBuf[1], gridX, gridY),
                    )
                }
            }
        }

        val colsF = Tuning.GRID_COLS.toFloat()
        val rowsF = Tuning.GRID_ROWS.toFloat()
        val corners = arrayOf(0f to 0f, colsF to 0f, 0f to rowsF, colsF to rowsF)
        val elevations = floatArrayOf(HarborProjection.SEA_LEVEL_Z, 0f, HarborProjection.WALL_1HP_HEIGHT, HarborProjection.WALL_2HP_HEIGHT)
        for (elev in elevations) {
            for ((cf, rf) in corners) {
                val sx = HarborProjection.gridToScreenX(cf, rf, gridX)
                val sy = HarborProjection.gridToScreenY(cf, rf, elev, gridY)
                assertEquals("Corner col mismatch ($cf,$rf) z=$elev", cf, HarborProjection.screenToGridColF(sx, sy, gridX, gridY, elev), 1e-4f)
                assertEquals("Corner row mismatch ($cf,$rf) z=$elev", rf, HarborProjection.screenToGridRowF(sx, sy, gridX, gridY, elev), 1e-4f)
            }
        }
    }

    @Test
    fun projectedHarborDioramaPlinthKeepsAndBadgesFitCleanlyInside800x448Playfield() {
        val gridX = 10f
        val gridY = 18f
        val maxX = gridX + Tuning.PLAYFIELD_SCREEN_WIDTH
        val maxY = gridY + Tuning.PLAYFIELD_SCREEN_HEIGHT

        val colsF = Tuning.GRID_COLS.toFloat()
        val rowsF = Tuning.GRID_ROWS.toFloat()
        val corners = arrayOf(0f to 0f, colsF to 0f, 0f to rowsF, colsF to rowsF)
        val lowestZ = HarborProjection.SEA_LEVEL_Z - HarborProjection.WATER_PLINTH_DEPTH
        for ((cf, rf) in corners) {
            val sx = HarborProjection.gridToScreenX(cf, rf, gridX)
            val syBot = HarborProjection.gridToScreenY(cf, rf, lowestZ, gridY)
            val syWallTop = HarborProjection.gridToScreenY(cf, rf, HarborProjection.WALL_2HP_HEIGHT, gridY)
            assertTrue("Corner ($cf,$rf) X=$sx outside [$gridX, $maxX]", sx in gridX..maxX)
            assertTrue("Corner ($cf,$rf) bottom Y=$syBot below $gridY", syBot >= gridY)
            assertTrue("Corner ($cf,$rf) wall top Y=$syWallTop above $maxY", syWallTop <= maxY)
        }

        val keepPeakZ = HarborProjection.KEEP_TOWER_HEIGHT + HarborProjection.KEEP_ROOF_HEIGHT + 15f
        val keepBadgeTopZ = HarborProjection.KEEP_TOWER_HEIGHT + HarborProjection.KEEP_ROOF_HEIGHT + 30f
        for (spec in HarborMapCatalog.maps) {
            for (keep in spec.keeps) {
                val peakY = HarborProjection.gridToScreenY(keep.col + 1f, keep.row + 1f, keepPeakZ, gridY)
                val badgeTopY = HarborProjection.gridToScreenY(keep.col + 1f, keep.row + 1f, keepBadgeTopZ, gridY)
                assertTrue(
                    "Keep ${keep.name} on ${spec.id} peakY=$peakY exceeds playfield top $maxY",
                    peakY <= maxY,
                )
                assertTrue(
                    "Keep ${keep.name} on ${spec.id} TAP KEEP badge top=$badgeTopY exceeds playfield top $maxY",
                    badgeTopY <= maxY,
                )
            }
        }
    }

    @Test
    fun reclaimedMarginsPreserveGenerousTileTouchFootprintAndUnitBasisVectors() {
        val playfieldArea = Tuning.PLAYFIELD_SCREEN_WIDTH * Tuning.PLAYFIELD_SCREEN_HEIGHT
        val slabArea = Tuning.GRID_CELL_COUNT * HarborProjection.DET
        val fillRatio = slabArea / playfieldArea
        assertTrue("Expected slab fill >= 58% of 800x448u (was ${fillRatio * 100f}%)", fillRatio >= 0.58f)
        assertTrue("Expected tile DET >= 520 u^2 (was ${HarborProjection.DET})", HarborProjection.DET >= 520f)

        val eastLen = hypot(HarborProjection.EAST_X, HarborProjection.EAST_Y)
        val northLen = hypot(HarborProjection.NORTH_X, HarborProjection.NORTH_Y)
        val minPerp = minOf(HarborProjection.DET / eastLen, HarborProjection.DET / northLen)
        assertTrue("Expected min tile perpendicular width >= 20.5u for 1x1 touch accuracy (was $minPerp)", minPerp >= 20.5f)

        assertEquals(1f, hypot(HarborProjection.EAST_UNIT_X, HarborProjection.EAST_UNIT_Y), 1e-4f)
        assertEquals(1f, hypot(HarborProjection.NORTH_UNIT_X, HarborProjection.NORTH_UNIT_Y), 1e-4f)
    }

    @Test
    fun screenDeltaToGridDeltaMatchesInverseBasisVectorsExactly() {
        assertEquals(1f, HarborProjection.screenDeltaToColDelta(HarborProjection.EAST_X, HarborProjection.EAST_Y), 1e-4f)
        assertEquals(0f, HarborProjection.screenDeltaToRowDelta(HarborProjection.EAST_X, HarborProjection.EAST_Y), 1e-4f)

        assertEquals(0f, HarborProjection.screenDeltaToColDelta(HarborProjection.NORTH_X, HarborProjection.NORTH_Y), 1e-4f)
        assertEquals(1f, HarborProjection.screenDeltaToRowDelta(HarborProjection.NORTH_X, HarborProjection.NORTH_Y), 1e-4f)
    }

    @Test
    fun diagonalPainterBucketStrictlyOrdersAllNeighborsAround2x2Keep() {
        val keepBucket = HarborProjection.painterBucket(3, 11)

        val backNeighbors = listOf(3 to 13, 4 to 13, 2 to 12, 2 to 11)
        for ((c, r) in backNeighbors) {
            assertTrue(
                "Back neighbor ($c,$r) bucket ${HarborProjection.painterBucket(c, r)} must be < $keepBucket",
                HarborProjection.painterBucket(c, r) < keepBucket,
            )
        }

        val frontNeighbors = listOf(3 to 10, 4 to 10, 5 to 12, 5 to 11)
        for ((c, r) in frontNeighbors) {
            assertTrue(
                "Front neighbor ($c,$r) bucket ${HarborProjection.painterBucket(c, r)} must be > $keepBucket",
                HarborProjection.painterBucket(c, r) > keepBucket,
            )
        }
    }
}
