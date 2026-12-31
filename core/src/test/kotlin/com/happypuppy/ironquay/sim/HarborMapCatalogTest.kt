package com.happypuppy.ironquay.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HarborMapCatalogTest {

    @Test
    fun allThreeMapsHaveThreeStaggeredKeepsFittingThreeStarterCannonsWithZeroOverlap() {
        assertEquals(3, HarborMapCatalog.MAP_COUNT)
        val enclosure = HarborEnclosureSystem()

        for (map in HarborMapCatalog.maps) {
            assertEquals("Map ${map.id} must define ${Tuning.GRID_ROWS} rows", Tuning.GRID_ROWS, map.landMaxColByRow.size)
            assertEquals("Map ${map.id} must define 3 Keeps", 3, map.keeps.size)

            val totalLandTiles = map.landMaxColByRow.sumOf { it + 1 }
            val landShare = totalLandTiles.toFloat() / Tuning.GRID_CELL_COUNT.toFloat()
            assertTrue(
                "Map ${map.id} must have >= 55% buildable land share (was ${landShare * 100f}%)",
                landShare >= 0.55f,
            )
            for (r in map.landMaxColByRow.indices) {
                val landCols = map.landMaxColByRow[r] + 1
                val seaCols = Tuning.GRID_COLS - landCols
                assertTrue("Map ${map.id} row $r must have >= 14 buildable land cols (was $landCols)", landCols >= 14)
                assertTrue("Map ${map.id} row $r must preserve >= 10 sea cols for naval lanes (was $seaCols)", seaCols >= 10)
            }

            // Starter 6x6 rings across all 3 Keeps must be mutually disjoint so Keeps feel spacious.
            for (i in map.keeps.indices) {
                for (j in (i + 1) until map.keeps.size) {
                    val a = map.keeps[i]
                    val b = map.keeps[j]
                    val colOverlap = a.starterRingCol <= b.starterRingCol + Tuning.STARTER_RING_SIZE_TILES - 1 &&
                        b.starterRingCol <= a.starterRingCol + Tuning.STARTER_RING_SIZE_TILES - 1
                    val rowOverlap = a.starterRingRow <= b.starterRingRow + Tuning.STARTER_RING_SIZE_TILES - 1 &&
                        b.starterRingRow <= a.starterRingRow + Tuning.STARTER_RING_SIZE_TILES - 1
                    assertFalse(
                        "Map ${map.id} starter rings for ${a.name} and ${b.name} must not overlap",
                        colOverlap && rowOverlap,
                    )
                }
            }

            for (keepSpec in map.keeps) {
                assertTrue(
                    "Map ${map.id} Keep ${keepSpec.name} south margin >= 2 rows",
                    keepSpec.row >= Tuning.MIN_KEEP_VERTICAL_MARGIN_ROWS,
                )
                assertTrue(
                    "Map ${map.id} Keep ${keepSpec.name} north margin >= 2 rows",
                    keepSpec.row + Tuning.KEEP_SIZE_TILES <= Tuning.GRID_ROWS - Tuning.MIN_KEEP_VERTICAL_MARGIN_ROWS,
                )

                val intMinCol = keepSpec.starterRingCol + 1
                val intMaxCol = keepSpec.starterRingCol + 4
                val intMinRow = keepSpec.starterRingRow + 1
                val intMaxRow = keepSpec.starterRingRow + 4
                val validCornerCols = setOf(intMinCol, intMaxCol - 1)
                val validCornerRows = setOf(intMinRow, intMaxRow - 1)
                assertTrue(
                    "Map ${map.id} Keep ${keepSpec.name} col must sit in corner quadrant",
                    keepSpec.col in validCornerCols,
                )
                assertTrue(
                    "Map ${map.id} Keep ${keepSpec.name} row must sit in corner quadrant",
                    keepSpec.row in validCornerRows,
                )

                val grid = HarborGrid()
                val keeps = mutableListOf<KeepEntity>()
                HarborMapCatalog.applyMapToGrid(map, grid, keeps)

                val c0 = keepSpec.starterRingCol
                val r0 = keepSpec.starterRingRow
                val c1 = c0 + Tuning.STARTER_RING_SIZE_TILES - 1
                val r1 = r0 + Tuning.STARTER_RING_SIZE_TILES - 1
                for (c in c0..c1) {
                    assertTrue("Map ${map.id} ${keepSpec.name} south ring ($c,$r0) buildable", grid.cell(c, r0).isBuildableForWall())
                    assertTrue("Map ${map.id} ${keepSpec.name} north ring ($c,$r1) buildable", grid.cell(c, r1).isBuildableForWall())
                }
                for (r in (r0 + 1) until r1) {
                    assertTrue("Map ${map.id} ${keepSpec.name} west ring ($c0,$r) buildable", grid.cell(c0, r).isBuildableForWall())
                    assertTrue("Map ${map.id} ${keepSpec.name} east ring ($c1,$r) buildable", grid.cell(c1, r).isBuildableForWall())
                }
                // Guarantee >= 1 seaward buildable land column outside the east wall on every ring row
                // so a single Ironclad Scorch Crater can never make a starter Keep unsealable.
                for (r in r0..r1) {
                    assertTrue(
                        "Map ${map.id} ${keepSpec.name} row $r must have >= 1 land detour tile east of ring col $c1",
                        map.landMaxColByRow[r] >= c1 + 1,
                    )
                }

                HarborMapCatalog.stampStarterWallRing(grid, keepSpec)
                assertEquals(WallMaterial.TIMBER_1HP, grid.cell(c0, r0).wallMaterial)
                assertEquals(Tuning.WALL_TIMBER_HP, grid.cell(c0, r0).wallHp)

                enclosure.updateWallMasks(grid)
                val summary = enclosure.evaluateEnclosures(grid, keeps, emptyList())
                assertEquals("Exactly 1 Keep enclosed initially on ${map.id}/${keepSpec.name}", 1, summary.enclosedKeepCount)
                assertEquals("4x4 interior = 16 tiles on ${map.id}/${keepSpec.name}", 16, summary.enclosedTileCount)
                assertTrue(keeps[keepSpec.id].isEnclosed)
                for (other in keeps) {
                    if (other.id != keepSpec.id) {
                        assertFalse("Non-chosen Keep ${other.name} must start unwalled", other.isEnclosed)
                    }
                }

                assertEquals(Tuning.STARTER_CANNON_COUNT, keepSpec.starterCannonPads.size)
                val occupied = mutableSetOf<GridCoord>()
                for (dc in 0..1) {
                    for (dr in 0..1) {
                        occupied.add(GridCoord(keepSpec.col + dc, keepSpec.row + dr))
                    }
                }
                for (pad in keepSpec.starterCannonPads) {
                    for (dc in 0..1) {
                        for (dr in 0..1) {
                            val coord = GridCoord(pad.col + dc, pad.row + dr)
                            val cell = grid.cell(coord.col, coord.row)
                            assertTrue(
                                "Cannon tile $coord on ${map.id}/${keepSpec.name} must be free & enclosed",
                                cell.isFreeForCannon(),
                            )
                            assertTrue(
                                "Cannon tile $coord must not overlap Keep or another cannon",
                                occupied.add(coord),
                            )
                        }
                    }
                }
                assertEquals("Keep (4) + 3 Cannons (12) must fill all 16 interior tiles", 16, occupied.size)
            }
        }
    }
}
