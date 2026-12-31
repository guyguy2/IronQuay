package com.happypuppy.ironquay.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HarborEnclosureSystemTest {

    private fun setupMap0(): Pair<HarborGrid, MutableList<KeepEntity>> {
        val grid = HarborGrid()
        val keeps = mutableListOf<KeepEntity>()
        HarborMapCatalog.applyMapToGrid(HarborMapCatalog.mapAt(0), grid, keeps)
        return grid to keeps
    }

    @Test
    fun cardinalStarterRingSealsAirtightAndDiagonalCornerLeakFails() {
        val (grid, keeps) = setupMap0()
        val enclosure = HarborEnclosureSystem()
        val northKeep = keeps[0]
        northKeep.isHomeKeep = true

        HarborMapCatalog.stampStarterWallRing(grid, northKeep.spec)
        enclosure.updateWallMasks(grid)
        val summary = enclosure.evaluateEnclosures(grid, keeps, emptyList())

        assertEquals(1, summary.enclosedKeepCount)
        assertEquals(16, summary.enclosedTileCount)
        assertTrue(northKeep.isEnclosed)

        // Remove top-right corner wall (7, 12): diagonal corners MUST leak!
        grid.cell(7, 12).clearWall()
        enclosure.updateWallMasks(grid)
        val hints = mutableListOf<GridCoord>()
        val leaked = enclosure.evaluateEnclosures(grid, keeps, emptyList(), breachHintsOut = hints)

        assertEquals("Diagonal corner gap must NOT count as sealed", 0, leaked.enclosedKeepCount)
        assertFalse(northKeep.isEnclosed)
        assertTrue("Breach hints must pinpoint diagonal corner leak (7, 12)", hints.contains(GridCoord(7, 12)))
        assertTrue("Breach hints capped at <= 4", hints.size in 1..Tuning.MAX_BREACH_HINTS)

        grid.cell(7, 12).placeWall(WallMaterial.TIMBER_1HP)
        enclosure.updateWallMasks(grid)
        val resealed = enclosure.evaluateEnclosures(grid, keeps, emptyList(), breachHintsOut = hints)
        assertEquals(1, resealed.enclosedKeepCount)
        assertTrue(northKeep.isEnclosed)
        assertTrue(hints.isEmpty())
    }

    @Test
    fun outerMapBorderNeverActsAsFreeWall() {
        val (grid, keeps) = setupMap0()
        val enclosure = HarborEnclosureSystem()
        val southKeep = keeps[2]

        for (c in 2..5) grid.cell(c, 4).placeWall(WallMaterial.TIMBER_1HP)
        for (r in 0..4) {
            grid.cell(2, r).placeWall(WallMaterial.TIMBER_1HP)
            grid.cell(5, r).placeWall(WallMaterial.TIMBER_1HP)
        }
        enclosure.updateWallMasks(grid)
        val summary = enclosure.evaluateEnclosures(grid, keeps, emptyList())

        assertEquals("Open map border must not enclose a Keep", 0, summary.enclosedKeepCount)
        assertFalse(southKeep.isEnclosed)

        grid.cell(3, 0).placeWall(WallMaterial.TIMBER_1HP)
        grid.cell(4, 0).placeWall(WallMaterial.TIMBER_1HP)
        enclosure.updateWallMasks(grid)
        val closed = enclosure.evaluateEnclosures(grid, keeps, emptyList())
        assertEquals(1, closed.enclosedKeepCount)
        assertTrue(southKeep.isEnclosed)
    }

    @Test
    fun autoTileMaskConnectsWallsOnlyAndExcludesKeeps() {
        val (grid, keeps) = setupMap0()
        val enclosure = HarborEnclosureSystem()
        val keep = keeps[0]

        grid.cell(2, 10).placeWall(WallMaterial.TIMBER_1HP)
        grid.cell(2, 11).placeWall(WallMaterial.TIMBER_1HP)
        enclosure.updateWallMasks(grid)

        assertEquals(HarborEnclosureSystem.MASK_N, grid.cell(2, 10).autoTileMask)
        assertEquals(HarborEnclosureSystem.MASK_S, grid.cell(2, 11).autoTileMask)
        assertEquals(0, grid.cell(keep.col, keep.row).autoTileMask)
    }

    @Test
    fun emptyWallPocketWithoutKeepIsNotEnclosed() {
        val (grid, keeps) = setupMap0()
        val enclosure = HarborEnclosureSystem()

        for (c in 0..3) {
            grid.cell(c, 5).placeWall(WallMaterial.TIMBER_1HP)
            grid.cell(c, 8).placeWall(WallMaterial.TIMBER_1HP)
        }
        for (r in 5..8) {
            grid.cell(0, r).placeWall(WallMaterial.TIMBER_1HP)
            grid.cell(3, r).placeWall(WallMaterial.TIMBER_1HP)
        }

        enclosure.updateWallMasks(grid)
        val summary = enclosure.evaluateEnclosures(grid, keeps, emptyList())

        assertEquals(0, summary.enclosedKeepCount)
        assertEquals(0, summary.liveComponentCount)
        assertFalse("Empty wall pocket without Keep must not be marked enclosed", grid.cell(1, 6).isEnclosed)
    }

    @Test
    fun ghostEvaluationNeverAutoSolvesWithSmartSnapAndStillDetectsManualSeal() {
        val (grid, keeps) = setupMap0()
        val enclosure = HarborEnclosureSystem()
        val northKeep = keeps[0]
        northKeep.isHomeKeep = true

        HarborMapCatalog.stampStarterWallRing(grid, northKeep.spec)
        grid.cell(7, 9).clearWall()
        enclosure.updateWallMasks(grid)
        val hints = mutableListOf<GridCoord>()
        enclosure.evaluateEnclosures(grid, keeps, emptyList(), breachHintsOut = hints)
        assertTrue("Breach hint should include (7, 9)", hints.contains(GridCoord(7, 9)))

        val piece = PolyominoPiece(PolyominoKind.SINGLE_1X1, 0, WallMaterial.TIMBER_1HP)

        // Placed 1 tile away at (8, 9): MUST stay at exact (8, 9) and NEVER auto-snap into (7, 9)!
        val adjacent = enclosure.evaluateGhostPlacement(grid, keeps, piece, anchorCol = 8, anchorRow = 9)
        assertTrue(adjacent.isValid)
        assertEquals(8, adjacent.anchorCol)
        assertEquals(9, adjacent.anchorRow)
        assertFalse("Adjacent unaligned placement must not claim to close enclosure", adjacent.closesEnclosure)

        // Manually aligned directly onto breach (7, 9): reports closesEnclosure = true.
        val aligned = enclosure.evaluateGhostPlacement(grid, keeps, piece, anchorCol = 7, anchorRow = 9)
        assertTrue(aligned.isValid)
        assertEquals(7, aligned.anchorCol)
        assertEquals(9, aligned.anchorRow)
        assertTrue("Manually aligned placement on breach must report closesEnclosure", aligned.closesEnclosure)
    }

    @Test
    fun craterOnBreachProducesBuildableDetourBreachHints() {
        val (grid, keeps) = setupMap0()
        val enclosure = HarborEnclosureSystem()
        val centralKeep = keeps[1]
        centralKeep.isHomeKeep = true

        HarborMapCatalog.stampStarterWallRing(grid, centralKeep.spec)
        grid.cell(10, 7).clearWall()
        grid.cell(10, 7).craterWavesRemaining = 1
        enclosure.updateWallMasks(grid)

        val hints = mutableListOf<GridCoord>()
        val res = enclosure.evaluateEnclosures(grid, keeps, emptyList(), breachHintsOut = hints)
        assertEquals(0, res.enclosedKeepCount)
        assertTrue("Scorch Crater breach must still surface buildable detour hints", hints.isNotEmpty())
        assertTrue("Every breach hint must be buildable for wall", hints.all { grid.cell(it.col, it.row).isBuildableForWall() })
    }

    @Test
    fun multiCraterWideBreachStillSurfacesBuildableBreachHints() {
        val (grid, keeps) = setupMap0()
        val enclosure = HarborEnclosureSystem()
        val centralKeep = keeps[1]
        centralKeep.isHomeKeep = true

        HarborMapCatalog.stampStarterWallRing(grid, centralKeep.spec)
        // Simulate a 2x2 Fire-Ship crater wiping out the east wall + adjacent land cells.
        for (c in 10..11) {
            for (r in 6..7) {
                grid.cell(c, r).clearWall()
                grid.cell(c, r).craterWavesRemaining = 1
            }
        }
        enclosure.updateWallMasks(grid)

        val hints = mutableListOf<GridCoord>()
        val res = enclosure.evaluateEnclosures(grid, keeps, emptyList(), breachHintsOut = hints)
        assertEquals(0, res.enclosedKeepCount)
        assertTrue("Wide 2x2 crater breach must still surface buildable detour hints", hints.isNotEmpty())
        assertTrue("Every breach hint must be buildable", hints.all { grid.cell(it.col, it.row).isBuildableForWall() })
    }
}
