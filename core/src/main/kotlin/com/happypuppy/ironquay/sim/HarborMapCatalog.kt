package com.happypuppy.ironquay.sim

/**
 * Catalog of the 3 curved coastal harbor maps for Iron Quay:
 * 0. Bay of Brass (`bay_of_brass`)
 * 1. Twin Headlands (`twin_headlands`)
 * 2. Reef Crescent (`reef_crescent`)
 *
 * Every map guarantees:
 * - `27x15` grid (`cols 0..26`, `rows 0..14`), expanded left-land (`14..17` buildable columns,
 *   ~58-60% land share) / right-sea (`10..13` columns) layout.
 * - 3 staggered `2x2` Keeps with `>= 2`-row north/south margins (`row in 2..11`, so `row+1 <= 12`).
 * - Each Keep occupies a corner quadrant of its `6x6` starter ring's `4x4` interior so `2x2` Keep
 *   + `3` `2x2` starter cannons fit cleanly with zero overlap and 100% on land.
 * - All 3 Keeps' `6x6` starter rings are mutually disjoint and keep `>= 1` seaward detour column
 *   of buildable land east of their east wall on every ring row.
 */
object HarborMapCatalog {

    val maps: List<HarborMapSpec> = listOf(
        // Map 0: Bay of Brass - Bold central headland jutting out between curving north & south bays.
        HarborMapSpec(
            index = 0,
            id = "bay_of_brass",
            displayName = "Bay of Brass",
            landMaxColByRow = intArrayOf(
                13, // row 0  (14 land cols, 13 sea cols)
                14, // row 1  (15 land cols, 12 sea cols)
                14, // row 2
                14, // row 3
                15, // row 4
                16, // row 5  (17 land cols, 10 sea cols - central headland)
                16, // row 6
                16, // row 7
                16, // row 8
                16, // row 9
                15, // row 10 (keeps >= 1 seaward detour tile east of Central Headland ring col 14)
                14, // row 11
                14, // row 12
                14, // row 13
                13, // row 14
            ),
            keeps = listOf(
                // North Bluff Keep: cols 3..4, rows 11..12 in ring cols 2..7, rows 8..13 (interior 3..6, 9..12)
                KeepSpec(
                    id = 0,
                    name = "North Bluff",
                    col = 3,
                    row = 11,
                    starterRingCol = 2,
                    starterRingRow = 8,
                    starterCannonPads = listOf(
                        GridCoord(5, 11),
                        GridCoord(3, 9),
                        GridCoord(5, 9),
                    ),
                ),
                // Central Headland Keep: cols 12..13, rows 6..7 in ring cols 9..14, rows 5..10 (interior 10..13, 6..9)
                KeepSpec(
                    id = 1,
                    name = "Central Headland",
                    col = 12,
                    row = 6,
                    starterRingCol = 9,
                    starterRingRow = 5,
                    starterCannonPads = listOf(
                        GridCoord(10, 6),
                        GridCoord(10, 8),
                        GridCoord(12, 8),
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

        // Map 1: Twin Headlands - Bold northern & southern promontories framing a recessed central cove.
        HarborMapSpec(
            index = 1,
            id = "twin_headlands",
            displayName = "Twin Headlands",
            landMaxColByRow = intArrayOf(
                14, // row 0
                16, // row 1  (south promontory: 17 land cols, 10 sea cols)
                16, // row 2
                16, // row 3
                16, // row 4
                15, // row 5
                14, // row 6  (recessed cove: 15 land cols, 12 sea cols)
                14, // row 7
                14, // row 8
                15, // row 9
                16, // row 10 (north promontory: 17 land cols, 10 sea cols)
                16, // row 11
                16, // row 12
                16, // row 13
                14, // row 14
            ),
            keeps = listOf(
                // North Promontory Keep: cols 11..12, rows 11..12 in ring cols 8..13, rows 8..13 (interior 9..12, 9..12)
                KeepSpec(
                    id = 0,
                    name = "North Promontory",
                    col = 11,
                    row = 11,
                    starterRingCol = 8,
                    starterRingRow = 8,
                    starterCannonPads = listOf(
                        GridCoord(9, 11),
                        GridCoord(9, 9),
                        GridCoord(11, 9),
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
                // South Promontory Keep: cols 11..12, rows 2..3 in ring cols 8..13, rows 1..6 (interior 9..12, 2..5)
                KeepSpec(
                    id = 2,
                    name = "South Promontory",
                    col = 11,
                    row = 2,
                    starterRingCol = 8,
                    starterRingRow = 1,
                    starterCannonPads = listOf(
                        GridCoord(9, 2),
                        GridCoord(9, 4),
                        GridCoord(11, 4),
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
                13, // row 0
                15, // row 1
                15, // row 2
                15, // row 3
                16, // row 4  (mid-south spit: 17 land cols, 10 sea cols)
                16, // row 5
                16, // row 6
                15, // row 7
                14, // row 8  (crescent notch; keeps >= 1 detour tile east of Crescent North ring col 13)
                14, // row 9
                15, // row 10
                16, // row 11 (north horn: 17 land cols, 10 sea cols)
                16, // row 12
                16, // row 13
                14, // row 14
            ),
            keeps = listOf(
                // Crescent North Keep: cols 11..12, rows 11..12 in ring cols 8..13, rows 8..13 (interior 9..12, 9..12)
                KeepSpec(
                    id = 0,
                    name = "Crescent North",
                    col = 11,
                    row = 11,
                    starterRingCol = 8,
                    starterRingRow = 8,
                    starterCannonPads = listOf(
                        GridCoord(9, 11),
                        GridCoord(9, 9),
                        GridCoord(11, 9),
                    ),
                ),
                // Harbor Ridge Keep: cols 2..3, rows 8..9 in ring cols 1..6, rows 5..10 (interior 2..5, 6..9)
                KeepSpec(
                    id = 1,
                    name = "Harbor Ridge",
                    col = 2,
                    row = 8,
                    starterRingCol = 1,
                    starterRingRow = 5,
                    starterCannonPads = listOf(
                        GridCoord(4, 8),
                        GridCoord(2, 6),
                        GridCoord(4, 6),
                    ),
                ),
                // Reef South Keep: cols 10..11, rows 2..3 in ring cols 7..12, rows 1..6 (interior 8..11, 2..5)
                KeepSpec(
                    id = 2,
                    name = "Reef South",
                    col = 10,
                    row = 2,
                    starterRingCol = 7,
                    starterRingRow = 1,
                    starterCannonPads = listOf(
                        GridCoord(8, 2),
                        GridCoord(8, 4),
                        GridCoord(10, 4),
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
