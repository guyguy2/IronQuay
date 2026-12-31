package com.happypuppy.ironquay.sim

/**
 * Catalog of the 3 curved coastal harbor maps for Iron Quay:
 * 0. Bay of Brass (`bay_of_brass`)
 * 1. Twin Headlands (`twin_headlands`)
 * 2. Reef Crescent (`reef_crescent`)
 *
 * Every map guarantees:
 * - `25x14` grid (`cols 0..24`, `rows 0..13`), left-land / right-sea layout.
 * - 3 staggered `2x2` Keeps with `>= 2`-row north/south margins (`row in 2..10`, so `row+1 <= 11`).
 * - Each Keep occupies a corner quadrant of its `6x6` starter ring's `4x4` interior so `2x2` Keep
 *   + `3` `2x2` starter cannons fit cleanly with zero overlap and 100% on land.
 * - No Keep's `6x6` starter ring overlaps any other Keep.
 */
object HarborMapCatalog {

    val maps: List<HarborMapSpec> = listOf(
        // Map 0: Bay of Brass - Central headland jutting out between curving north & south bays.
        HarborMapSpec(
            index = 0,
            id = "bay_of_brass",
            displayName = "Bay of Brass",
            landMaxColByRow = intArrayOf(
                10, // row 0
                10, // row 1
                10, // row 2
                10, // row 3
                11, // row 4
                12, // row 5
                12, // row 6
                12, // row 7
                12, // row 8
                11, // row 9
                11, // row 10 (keeps >= 1 seaward detour tile east of Central Headland ring col 10)
                10, // row 11
                10, // row 12
                10, // row 13
            ),
            keeps = listOf(
                // North Bluff Keep: cols 3..4, rows 10..11 in ring cols 2..7, rows 7..12 (interior 3..6, 8..11)
                KeepSpec(
                    id = 0,
                    name = "North Bluff",
                    col = 3,
                    row = 10,
                    starterRingCol = 2,
                    starterRingRow = 7,
                    starterCannonPads = listOf(
                        GridCoord(5, 10),
                        GridCoord(3, 8),
                        GridCoord(5, 8),
                    ),
                ),
                // Central Headland Keep: cols 8..9, rows 6..7 in ring cols 5..10, rows 5..10 (interior 6..9, 6..9)
                KeepSpec(
                    id = 1,
                    name = "Central Headland",
                    col = 8,
                    row = 6,
                    starterRingCol = 5,
                    starterRingRow = 5,
                    starterCannonPads = listOf(
                        GridCoord(6, 6),
                        GridCoord(6, 8),
                        GridCoord(8, 8),
                    ),
                ),
                // South Bastion Keep: cols 3..4, rows 2..3 in ring cols 2..7, rows 1..6 (interior 3..6, 2..5)
                KeepSpec(
                    id = 2,
                    name = "South Bastion",
                    col = 3,
                    row = 2,
                    starterRingCol = 2,
                    starterRingRow = 1,
                    starterCannonPads = listOf(
                        GridCoord(5, 2),
                        GridCoord(3, 4),
                        GridCoord(5, 4),
                    ),
                ),
            ),
        ),

        // Map 1: Twin Headlands - Bold northern & southern promontories framing a recessed cove.
        HarborMapSpec(
            index = 1,
            id = "twin_headlands",
            displayName = "Twin Headlands",
            landMaxColByRow = intArrayOf(
                10, // row 0
                13, // row 1
                13, // row 2
                13, // row 3
                12, // row 4
                11, // row 5
                11, // row 6
                11, // row 7
                11, // row 8
                12, // row 9
                13, // row 10
                13, // row 11
                13, // row 12
                10, // row 13
            ),
            keeps = listOf(
                // North Promontory Keep: cols 7..8, rows 10..11 in ring cols 4..9, rows 7..12 (interior 5..8, 8..11)
                KeepSpec(
                    id = 0,
                    name = "North Promontory",
                    col = 7,
                    row = 10,
                    starterRingCol = 4,
                    starterRingRow = 7,
                    starterCannonPads = listOf(
                        GridCoord(5, 10),
                        GridCoord(5, 8),
                        GridCoord(7, 8),
                    ),
                ),
                // Cove Watch Keep: cols 2..3, rows 5..6 in ring cols 1..6, rows 4..9 (interior 2..5, 5..8)
                KeepSpec(
                    id = 1,
                    name = "Cove Watch",
                    col = 2,
                    row = 5,
                    starterRingCol = 1,
                    starterRingRow = 4,
                    starterCannonPads = listOf(
                        GridCoord(4, 5),
                        GridCoord(2, 7),
                        GridCoord(4, 7),
                    ),
                ),
                // South Promontory Keep: cols 7..8, rows 2..3 in ring cols 4..9, rows 1..6 (interior 5..8, 2..5)
                KeepSpec(
                    id = 2,
                    name = "South Promontory",
                    col = 7,
                    row = 2,
                    starterRingCol = 4,
                    starterRingRow = 1,
                    starterCannonPads = listOf(
                        GridCoord(5, 2),
                        GridCoord(5, 4),
                        GridCoord(7, 4),
                    ),
                ),
            ),
        ),

        // Map 2: Reef Crescent - Sweeping coastal crescent with offset mid-south headland spit.
        HarborMapSpec(
            index = 2,
            id = "reef_crescent",
            displayName = "Reef Crescent",
            landMaxColByRow = intArrayOf(
                10, // row 0
                11, // row 1
                11, // row 2
                11, // row 3
                12, // row 4
                12, // row 5
                12, // row 6
                11, // row 7
                11, // row 8 (keeps >= 1 seaward detour tile east of Crescent North ring col 10)
                11, // row 9
                12, // row 10
                12, // row 11
                12, // row 12
                11, // row 13
            ),
            keeps = listOf(
                // Crescent North Keep: cols 8..9, rows 10..11 in ring cols 5..10, rows 7..12 (interior 6..9, 8..11)
                KeepSpec(
                    id = 0,
                    name = "Crescent North",
                    col = 8,
                    row = 10,
                    starterRingCol = 5,
                    starterRingRow = 7,
                    starterCannonPads = listOf(
                        GridCoord(6, 10),
                        GridCoord(6, 8),
                        GridCoord(8, 8),
                    ),
                ),
                // Harbor Ridge Keep: cols 3..4, rows 7..8 in ring cols 2..7, rows 4..9 (interior 3..6, 5..8)
                KeepSpec(
                    id = 1,
                    name = "Harbor Ridge",
                    col = 3,
                    row = 7,
                    starterRingCol = 2,
                    starterRingRow = 4,
                    starterCannonPads = listOf(
                        GridCoord(5, 7),
                        GridCoord(3, 5),
                        GridCoord(5, 5),
                    ),
                ),
                // Reef South Keep: cols 7..8, rows 2..3 in ring cols 4..9, rows 1..6 (interior 5..8, 2..5)
                KeepSpec(
                    id = 2,
                    name = "Reef South",
                    col = 7,
                    row = 2,
                    starterRingCol = 4,
                    starterRingRow = 1,
                    starterCannonPads = listOf(
                        GridCoord(5, 2),
                        GridCoord(5, 4),
                        GridCoord(7, 4),
                    ),
                ),
            ),
        ),
    )

    val MAP_COUNT: Int get() = maps.size

    fun mapAt(index: Int): HarborMapSpec = maps[index.coerceIn(0, maps.lastIndex)]

    fun findById(id: String): HarborMapSpec? = maps.firstOrNull { it.id == id }

    /**
     * Populates [grid] and [keepsOut] from [spec].
     * Land cells directly adjacent (4-way) to water are tagged [TileTerrain.SHORE] for shoreline
     * rendering and Landing Craft targeting; all other land cells are [TileTerrain.LAND].
     */
    fun applyMapToGrid(
        spec: HarborMapSpec,
        grid: HarborGrid,
        keepsOut: MutableList<KeepEntity>,
    ) {
        keepsOut.clear()

        for (r in 0 until grid.rows) {
            val maxLandCol = spec.landMaxColByRow[r]
            for (c in 0 until grid.cols) {
                val cell = grid.cell(c, r)
                cell.resetDynamicState()
                cell.terrain = if (c <= maxLandCol) TileTerrain.LAND else TileTerrain.WATER
            }
        }

        // Tag land tiles bordering water as SHORE.
        for (r in 0 until grid.rows) {
            for (c in 0 until grid.cols) {
                val cell = grid.cell(c, r)
                if (!cell.isLand) continue
                val touchesWater =
                    (c + 1 < grid.cols && grid.cell(c + 1, r).isWater) ||
                        (c - 1 >= 0 && grid.cell(c - 1, r).isWater) ||
                        (r + 1 < grid.rows && grid.cell(c, r + 1).isWater) ||
                        (r - 1 >= 0 && grid.cell(c, r - 1).isWater)
                if (touchesWater) {
                    cell.terrain = TileTerrain.SHORE
                }
            }
        }

        for (keepSpec in spec.keeps) {
            val entity = KeepEntity(keepSpec)
            keepsOut.add(entity)
            for (dc in 0 until Tuning.KEEP_SIZE_TILES) {
                for (dr in 0 until Tuning.KEEP_SIZE_TILES) {
                    grid.cell(keepSpec.col + dc, keepSpec.row + dr).keepId = keepSpec.id
                }
            }
        }
    }

    /**
     * Stamps the `6x6` perimeter wall ring for [keepSpec] onto [grid] using [material]
     * (default [WallMaterial.TIMBER_1HP], 1-HP breachable starter walls).
     * Only the 20 perimeter tiles are walled; the `4x4` interior remains open for Keep + cannons.
     */
    fun stampStarterWallRing(
        grid: HarborGrid,
        keepSpec: KeepSpec,
        material: WallMaterial = WallMaterial.TIMBER_1HP,
    ) {
        val c0 = keepSpec.starterRingCol
        val r0 = keepSpec.starterRingRow
        val c1 = c0 + Tuning.STARTER_RING_SIZE_TILES - 1
        val r1 = r0 + Tuning.STARTER_RING_SIZE_TILES - 1

        for (c in c0..c1) {
            grid.cell(c, r0).placeWall(material)
            grid.cell(c, r1).placeWall(material)
        }
        for (r in (r0 + 1) until r1) {
            grid.cell(c0, r).placeWall(material)
            grid.cell(c1, r).placeWall(material)
        }
    }
}
