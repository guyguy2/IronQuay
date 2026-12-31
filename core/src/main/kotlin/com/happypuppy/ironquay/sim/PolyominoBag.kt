package com.happypuppy.ironquay.sim

/**
 * Pure-Kotlin 10-shape polyomino piece generator, zero-allocation 90-degree CW rotation lookup,
 * and strict 4-draw `1x1`/`1x2` drought guard for Iron Quay.
 *
 * All standard repair pieces use [WallMaterial.TIMBER_1HP] (`1 HP`) so enemy ships genuinely
 * threaten enclosures. Zero `android.*` or `com.badlogic.gdx.*` imports.
 */
class PolyominoBag(
    private val rng: SimRng = SimRng(),
) {
    private val bag: MutableList<PolyominoKind> = ArrayList(PolyominoKind.entries.size)
    private var drawsSinceSmall: Int = 0
    private var totalDraws: Int = 0

    val drawsCount: Int get() = totalDraws
    val consecutiveNonSmallDraws: Int get() = drawsSinceSmall

    fun reset(seed: Long? = null) {
        if (seed != null) {
            rng.reset(seed)
        }
        bag.clear()
        drawsSinceSmall = 0
        totalDraws = 0
    }

    /**
     * Draws the next 1-HP [PolyominoPiece].
     *
     * Guarantees:
     * - Shuffled 10-shape bag fairness (`1x1, 1x2, 1x3, 2x2, L-3, L-4, T-4, Z-4, U-5, Plus-5`).
     * - Strict 4-draw drought guard: at least one `1x1` or `1x2` appears in every window of
     *   [Tuning.BAG_DROUGHT_LIMIT] (`4`) consecutive draws.
     */
    fun drawNext(): PolyominoPiece {
        if (bag.isEmpty()) {
            refillBag()
        }

        val kind = if (drawsSinceSmall >= Tuning.BAG_DROUGHT_LIMIT - 1) {
            val smallIdx = bag.indexOfFirst { it.isSmallGuardEligible }
            if (smallIdx >= 0) {
                bag.removeAt(smallIdx)
            } else {
                if (rng.nextInt(2) == 0) PolyominoKind.SINGLE_1X1 else PolyominoKind.DOMINO_1X2
            }
        } else {
            bag.removeAt(bag.lastIndex)
        }

        totalDraws++
        if (kind.isSmallGuardEligible) {
            drawsSinceSmall = 0
        } else {
            drawsSinceSmall++
        }

        return PolyominoPiece(
            kind = kind,
            rotationSteps = 0,
            material = WallMaterial.TIMBER_1HP,
        )
    }

    private fun refillBag() {
        bag.clear()
        for (kind in PolyominoKind.entries) {
            bag.add(kind)
        }
        // Deterministic Fisher-Yates shuffle
        for (i in bag.lastIndex downTo 1) {
            val j = rng.nextInt(i + 1)
            val tmp = bag[i]
            bag[i] = bag[j]
            bag[j] = tmp
        }
    }

    companion object {
        private val BASE_SHAPES: Array<Array<GridCoord>> = arrayOf(
            // SINGLE_1X1
            arrayOf(GridCoord(0, 0)),
            // DOMINO_1X2
            arrayOf(GridCoord(0, 0), GridCoord(1, 0)),
            // BAR_1X3
            arrayOf(GridCoord(0, 0), GridCoord(1, 0), GridCoord(2, 0)),
            // SQUARE_2X2
            arrayOf(GridCoord(0, 0), GridCoord(1, 0), GridCoord(0, 1), GridCoord(1, 1)),
            // CORNER_L3
            arrayOf(GridCoord(0, 0), GridCoord(0, 1), GridCoord(1, 0)),
            // HOOK_L4
            arrayOf(GridCoord(0, 0), GridCoord(0, 1), GridCoord(0, 2), GridCoord(1, 0)),
            // TEE_T4
            arrayOf(GridCoord(0, 0), GridCoord(1, 0), GridCoord(2, 0), GridCoord(1, 1)),
            // ZIG_Z4
            arrayOf(GridCoord(0, 1), GridCoord(1, 1), GridCoord(1, 0), GridCoord(2, 0)),
            // ARCH_U5
            arrayOf(GridCoord(0, 0), GridCoord(0, 1), GridCoord(1, 0), GridCoord(2, 0), GridCoord(2, 1)),
            // PLUS_5
            arrayOf(GridCoord(1, 0), GridCoord(0, 1), GridCoord(1, 1), GridCoord(2, 1), GridCoord(1, 2)),
        )

        /**
         * Precomputed `[kind.ordinal][rotationSteps and 3]` cell offsets normalized to `(minCol=0, minRow=0)`.
         * Rotation is 90 degrees clockwise in a Y-up coordinate system: `(x, y) -> (y, -x)`.
         */
        private val ROTATED_TABLE: Array<Array<Array<GridCoord>>> = Array(PolyominoKind.entries.size) { k ->
            val rot0 = normalize(BASE_SHAPES[k])
            val rot1 = rotateCw90(rot0)
            val rot2 = rotateCw90(rot1)
            val rot3 = rotateCw90(rot2)
            arrayOf(rot0, rot1, rot2, rot3)
        }

        private val WIDTH_TABLE: Array<IntArray> = Array(PolyominoKind.entries.size) { k ->
            IntArray(4) { r -> ROTATED_TABLE[k][r].maxOf { it.col } + 1 }
        }

        private val HEIGHT_TABLE: Array<IntArray> = Array(PolyominoKind.entries.size) { k ->
            IntArray(4) { r -> ROTATED_TABLE[k][r].maxOf { it.row } + 1 }
        }

        fun cellsFor(kind: PolyominoKind, rotationSteps: Int = 0): Array<GridCoord> =
            ROTATED_TABLE[kind.ordinal][rotationSteps and 3]

        fun cellsFor(piece: PolyominoPiece): Array<GridCoord> =
            ROTATED_TABLE[piece.kind.ordinal][piece.rotationSteps and 3]

        fun widthFor(piece: PolyominoPiece): Int =
            WIDTH_TABLE[piece.kind.ordinal][piece.rotationSteps and 3]

        fun heightFor(piece: PolyominoPiece): Int =
            HEIGHT_TABLE[piece.kind.ordinal][piece.rotationSteps and 3]

        private fun rotateCw90(coords: Array<GridCoord>): Array<GridCoord> {
            val rotated = Array(coords.size) { i ->
                val c = coords[i]
                // Y-up 90 deg CW: +Y (North) -> +X (East), +X (East) -> -Y (South)
                GridCoord(col = c.row, row = -c.col)
            }
            return normalize(rotated)
        }

        private fun normalize(coords: Array<GridCoord>): Array<GridCoord> {
            var minC = Int.MAX_VALUE
            var minR = Int.MAX_VALUE
            for (c in coords) {
                if (c.col < minC) minC = c.col
                if (c.row < minR) minR = c.row
            }
            val shifted = Array(coords.size) { i ->
                GridCoord(coords[i].col - minC, coords[i].row - minR)
            }
            shifted.sortWith(compareBy<GridCoord> { it.col }.thenBy { it.row })
            return shifted
        }
    }
}
