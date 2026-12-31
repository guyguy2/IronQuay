package com.happypuppy.ironquay.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PolyominoBagTest {

    @Test
    fun allTenShapesHaveExpectedSizesAndFourRotationsReturnOriginal() {
        val expectedSizes = mapOf(
            PolyominoKind.SINGLE_1X1 to 1,
            PolyominoKind.DOMINO_1X2 to 2,
            PolyominoKind.BAR_1X3 to 3,
            PolyominoKind.SQUARE_2X2 to 4,
            PolyominoKind.CORNER_L3 to 3,
            PolyominoKind.HOOK_L4 to 4,
            PolyominoKind.TEE_T4 to 4,
            PolyominoKind.ZIG_Z4 to 4,
            PolyominoKind.ARCH_U5 to 5,
            PolyominoKind.PLUS_5 to 5,
        )
        assertEquals(10, PolyominoKind.entries.size)

        for (kind in PolyominoKind.entries) {
            val base = PolyominoBag.cellsFor(kind, 0).toSet()
            assertEquals("Size mismatch for $kind", expectedSizes[kind], base.size)

            var piece = PolyominoPiece(kind, rotationSteps = 0)
            for (step in 1..4) {
                piece = piece.rotatedCw()
                val cells = PolyominoBag.cellsFor(piece).toSet()
                assertEquals("Cell count changed after $step rotations for $kind", base.size, cells.size)
            }
            assertEquals("4 CW rotations must return original coords for $kind", base, PolyominoBag.cellsFor(piece).toSet())
        }

        val horiz = PolyominoBag.cellsFor(PolyominoKind.DOMINO_1X2, 0).toSet()
        val vert = PolyominoBag.cellsFor(PolyominoKind.DOMINO_1X2, 1).toSet()
        assertEquals(setOf(GridCoord(0, 0), GridCoord(1, 0)), horiz)
        assertEquals(setOf(GridCoord(0, 0), GridCoord(0, 1)), vert)
    }

    @Test
    fun fourDrawDroughtGuardHoldsAcrossThousandsOfDrawsAndSeeds() {
        val seeds = longArrayOf(1L, 42L, 9999L, -123456789L, SimRng.DEFAULT_SEED)
        for (seed in seeds) {
            val bag = PolyominoBag(SimRng(seed))
            val drawn = mutableListOf<PolyominoKind>()
            repeat(1000) {
                val piece = bag.drawNext()
                assertEquals("All standard bag pieces must be 1-HP TIMBER_1HP", WallMaterial.TIMBER_1HP, piece.material)
                drawn.add(piece.kind)
            }

            for (i in 0..(drawn.size - Tuning.BAG_DROUGHT_LIMIT)) {
                val window = drawn.subList(i, i + Tuning.BAG_DROUGHT_LIMIT)
                assertTrue(
                    "Drought violation at index $i (seed=$seed): $window",
                    window.any { it == PolyominoKind.SINGLE_1X1 || it == PolyominoKind.DOMINO_1X2 },
                )
            }
        }
    }

    @Test
    fun deterministicReplayMatchesExactSequence() {
        val a = PolyominoBag(SimRng(2026L))
        val b = PolyominoBag(SimRng(2026L))
        repeat(50) {
            assertEquals(a.drawNext(), b.drawNext())
        }
    }
}
