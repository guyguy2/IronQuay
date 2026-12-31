package com.happypuppy.ironquay.sim

import kotlin.math.abs

/**
 * Pure-Kotlin topological harbor enclosure, 4-bit wall-only auto-tiling, multi-Keep component
 * ownership, breach-hint finder, and exact-cell ghost evaluator (zero auto-solving Smart-Snap).
 *
 * Uses discrete `(4, 8)` Jordan curve duality:
 * - Only intact WALL tiles (`wallHp > 0`) act as barriers.
 * - Outside BFS seeds all WATER cells and all non-wall outer border cells, traversing in **8-way**
 *   directions so diagonal-only wall corners ALWAYS leak outside (1:1 match with 4-bit cardinal
 *   wall continuity).
 * - Uses pre-allocated primitive buffers (`350` cells) for zero per-call heap allocations.
 *
 * Zero `android.*` or `com.badlogic.gdx.*` imports.
 */
class HarborEnclosureSystem {

    data class EnclosureSummary(
        val enclosedKeepCount: Int,
        val enclosedTileCount: Int,
        val liveComponentCount: Int,
    )

    // Reusable scratch buffers for zero-allocation evaluation on 25x14 = 350 cells.
    private val outsideVisited = BooleanArray(Tuning.GRID_CELL_COUNT)
    private val compVisited = BooleanArray(Tuning.GRID_CELL_COUNT)
    private val bfsQueue = IntArray(Tuning.GRID_CELL_COUNT)
    private val compCellsBuffer = IntArray(Tuning.GRID_CELL_COUNT)

    // Secondary scratch buffers for speculative enclosure-close checks (visual SEALS! highlight only).
    private val specOutsideVisited = BooleanArray(Tuning.GRID_CELL_COUNT)
    private val specQueue = IntArray(Tuning.GRID_CELL_COUNT)

    // Scratch buffers for breach-hint shortest-exit BFS.
    private val breachDist = IntArray(Tuning.GRID_CELL_COUNT)
    private val breachParent = IntArray(Tuning.GRID_CELL_COUNT)
    private val breachOnPath = BooleanArray(Tuning.GRID_CELL_COUNT)
    private val breachScoreBuf = IntArray(Tuning.GRID_CELL_COUNT)
    private val breachCandIdxBuf = IntArray(Tuning.GRID_CELL_COUNT)

    /**
     * Recomputes 4-bit cardinal wall-only `autoTileMask` (`N=1, E=2, S=4, W=8`).
     * Keeps and Cannons are strictly excluded so visual wall continuity matches airtightness 1:1.
     */
    fun updateWallMasks(grid: HarborGrid) {
        val cols = grid.cols
        val rows = grid.rows
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val cell = grid.cell(c, r)
                if (!cell.hasIntactWall) {
                    cell.autoTileMask = 0
                    continue
                }
                var mask = 0
                if (r + 1 < rows && grid.cell(c, r + 1).hasIntactWall) mask = mask or MASK_N
                if (c + 1 < cols && grid.cell(c + 1, r).hasIntactWall) mask = mask or MASK_E
                if (r - 1 >= 0 && grid.cell(c, r - 1).hasIntactWall) mask = mask or MASK_S
                if (c - 1 >= 0 && grid.cell(c - 1, r).hasIntactWall) mask = mask or MASK_W
                cell.autoTileMask = mask
            }
        }
    }

    /**
     * Runs 8-way outside BFS, 4-way interior component grouping, Keep/Cannon component assignment,
     * and optional breach-hint detection.
     */
    fun evaluateEnclosures(
        grid: HarborGrid,
        keeps: List<KeepEntity>,
        cannons: List<CannonEntity>,
        breachHintsOut: MutableList<GridCoord>? = null,
        computeBreachHints: Boolean = true,
    ): EnclosureSummary {
        val cols = grid.cols
        val rows = grid.rows
        val total = cols * rows

        for (i in 0 until total) {
            outsideVisited[i] = false
            compVisited[i] = false
            val cell = grid.cells[i]
            cell.isOutside = false
            cell.isEnclosed = false
            cell.componentId = -1
            cell.isBreachHint = false
        }

        // 1. Seed 8-way outside BFS from all WATER tiles and all non-wall outer border cells.
        var qHead = 0
        var qTail = 0
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val idx = r * cols + c
                val cell = grid.cells[idx]
                val isBorder = c == 0 || c == cols - 1 || r == 0 || r == rows - 1
                if (cell.isWater || (isBorder && !cell.hasIntactWall)) {
                    outsideVisited[idx] = true
                    cell.isOutside = true
                    bfsQueue[qTail++] = idx
                }
            }
        }

        // 2. Expand 8-way outside BFS through non-wall tiles (diagonal corners leak!).
        while (qHead < qTail) {
            val idx = bfsQueue[qHead++]
            val c = idx % cols
            val r = idx / cols
            for (d in 0 until 8) {
                val nc = c + DX_8[d]
                val nr = r + DY_8[d]
                if (nc !in 0 until cols || nr !in 0 until rows) continue
                val nIdx = nr * cols + nc
                if (outsideVisited[nIdx]) continue
                val neighbor = grid.cells[nIdx]
                if (!neighbor.hasIntactWall) {
                    outsideVisited[nIdx] = true
                    neighbor.isOutside = true
                    bfsQueue[qTail++] = nIdx
                }
            }
        }

        // Reset entity enclosure fields before labeling Live Castle components.
        for (i in keeps.indices) {
            val k = keeps[i]
            k.wasEnclosedLastEval = k.isEnclosed
            k.isEnclosed = false
            k.componentId = -1
        }
        for (i in cannons.indices) {
            cannons[i].componentId = -1
        }

        // 3. Flood-fill remaining interior cells (4-way) into connected components.
        var nextCompId = 0
        var enclosedKeepCount = 0
        var enclosedTileCount = 0
        var liveComponentCount = 0

        for (startIdx in 0 until total) {
            if (outsideVisited[startIdx] || compVisited[startIdx]) continue
            if (grid.cells[startIdx].hasIntactWall) continue

            var cHead = 0
            var cTail = 0
            compVisited[startIdx] = true
            compCellsBuffer[cTail++] = startIdx

            while (cHead < cTail) {
                val idx = compCellsBuffer[cHead++]
                val c = idx % cols
                val r = idx / cols
                for (d in 0 until 4) {
                    val nc = c + DX_4[d]
                    val nr = r + DY_4[d]
                    if (nc !in 0 until cols || nr !in 0 until rows) continue
                    val nIdx = nr * cols + nc
                    if (outsideVisited[nIdx] || compVisited[nIdx]) continue
                    if (!grid.cells[nIdx].hasIntactWall) {
                        compVisited[nIdx] = true
                        compCellsBuffer[cTail++] = nIdx
                    }
                }
            }

            val compId = nextCompId++
            for (i in 0 until cTail) {
                grid.cells[compCellsBuffer[i]].componentId = compId
            }

            var keepsInComponent = 0
            for (ki in keeps.indices) {
                val keep = keeps[ki]
                if (isFootprintInComponent(grid, keep.col, keep.row, Tuning.KEEP_SIZE_TILES, compId)) {
                    keep.isEnclosed = true
                    keep.componentId = compId
                    keepsInComponent++
                }
            }

            if (keepsInComponent > 0) {
                liveComponentCount++
                enclosedKeepCount += keepsInComponent
                enclosedTileCount += cTail
                for (i in 0 until cTail) {
                    grid.cells[compCellsBuffer[i]].isEnclosed = true
                }

                for (ci in cannons.indices) {
                    val cannon = cannons[ci]
                    if (cannon.alive && isFootprintInComponent(grid, cannon.col, cannon.row, Tuning.CANNON_SIZE_TILES, compId)) {
                        cannon.componentId = compId
                    }
                }
            } else {
                for (i in 0 until cTail) {
                    grid.cells[compCellsBuffer[i]].componentId = -1
                }
            }
        }

        if (computeBreachHints && breachHintsOut != null) {
            findBreachHints(grid, keeps, breachHintsOut)
        }

        return EnclosureSummary(
            enclosedKeepCount = enclosedKeepCount,
            enclosedTileCount = enclosedTileCount,
            liveComponentCount = liveComponentCount,
        )
    }

    /**
     * Checks whether [piece] placed with its normalized `(0, 0)` origin at `(anchorCol, anchorRow)`
     * fits strictly inside bounds and exclusively on buildable land cells.
     */
    fun canPlacePiece(
        grid: HarborGrid,
        piece: PolyominoPiece,
        anchorCol: Int,
        anchorRow: Int,
    ): Boolean {
        val offsets = PolyominoBag.cellsFor(piece)
        for (i in offsets.indices) {
            val c = anchorCol + offsets[i].col
            val r = anchorRow + offsets[i].row
            if (!grid.inBounds(c, r)) return false
            if (!grid.cell(c, r).isBuildableForWall()) return false
        }
        return true
    }

    /**
     * Evaluates an exact-cell placement at `(anchorCol, anchorRow)` with ZERO auto-solving Smart-Snap
     * repositioning. Still reports [GhostPlacement.closesEnclosure] so the player sees a crisp teal
     * `SEALS!` highlight when they manually align a closing piece.
     */
    fun evaluateGhostPlacement(
        grid: HarborGrid,
        keeps: List<KeepEntity>,
        piece: PolyominoPiece,
        anchorCol: Int,
        anchorRow: Int,
    ): GhostPlacement {
        if (!canPlacePiece(grid, piece, anchorCol, anchorRow)) {
            return GhostPlacement(
                anchorCol = anchorCol,
                anchorRow = anchorRow,
                piece = piece,
                isValid = false,
                closesEnclosure = false,
            )
        }

        val currentEnclosedKeeps = countEnclosedKeepsFast(grid, keeps)
        val offsets = PolyominoBag.cellsFor(piece)
        for (i in offsets.indices) {
            val cell = grid.cell(anchorCol + offsets[i].col, anchorRow + offsets[i].row)
            cell.wallMaterial = piece.material
            cell.wallHp = piece.material.maxHp
        }
        val afterEnclosedKeeps = countEnclosedKeepsFast(grid, keeps)
        for (i in offsets.indices) {
            val cell = grid.cell(anchorCol + offsets[i].col, anchorRow + offsets[i].row)
            cell.wallMaterial = WallMaterial.NONE
            cell.wallHp = 0
        }

        return GhostPlacement(
            anchorCol = anchorCol,
            anchorRow = anchorRow,
            piece = piece,
            isValid = true,
            closesEnclosure = afterEnclosedKeeps > currentEnclosedKeeps,
        )
    }

    /**
     * Fast zero-allocation 8-way outside BFS returning how many Keeps have all 4 tiles unvisited
     * by outside water/border.
     */
    fun countEnclosedKeepsFast(grid: HarborGrid, keeps: List<KeepEntity>): Int {
        val cols = grid.cols
        val rows = grid.rows
        val total = cols * rows
        for (i in 0 until total) {
            specOutsideVisited[i] = false
        }

        var qHead = 0
        var qTail = 0
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val idx = r * cols + c
                val cell = grid.cells[idx]
                val isBorder = c == 0 || c == cols - 1 || r == 0 || r == rows - 1
                if (cell.isWater || (isBorder && !cell.hasIntactWall)) {
                    specOutsideVisited[idx] = true
                    specQueue[qTail++] = idx
                }
            }
        }

        while (qHead < qTail) {
            val idx = specQueue[qHead++]
            val c = idx % cols
            val r = idx / cols
            for (d in 0 until 8) {
                val nc = c + DX_8[d]
                val nr = r + DY_8[d]
                if (nc !in 0 until cols || nr !in 0 until rows) continue
                val nIdx = nr * cols + nc
                if (specOutsideVisited[nIdx]) continue
                if (!grid.cells[nIdx].hasIntactWall) {
                    specOutsideVisited[nIdx] = true
                    specQueue[qTail++] = nIdx
                }
            }
        }

        var count = 0
        for (ki in keeps.indices) {
            val k = keeps[ki]
            val c0 = k.col
            val r0 = k.row
            if (
                !specOutsideVisited[r0 * cols + c0] &&
                !specOutsideVisited[r0 * cols + c0 + 1] &&
                !specOutsideVisited[(r0 + 1) * cols + c0] &&
                !specOutsideVisited[(r0 + 1) * cols + c0 + 1]
            ) {
                count++
            }
        }
        return count
    }

    /**
     * Finds up to [Tuning.MAX_BREACH_HINTS] (`4`) outside buildable land cells that pinpoint wall
     * breaches or diagonal corner leaks around un-enclosed Keeps (prioritizing Home Keep).
     */
    fun findBreachHints(
        grid: HarborGrid,
        keeps: List<KeepEntity>,
        out: MutableList<GridCoord>,
    ) {
        out.clear()
        val cols = grid.cols
        val rows = grid.rows
        val total = cols * rows

        var wallCount = 0
        for (i in 0 until total) {
            if (grid.cells[i].hasIntactWall) wallCount++
            breachOnPath[i] = false
            breachScoreBuf[i] = 0
        }
        if (wallCount == 0) return

        var targetKeep: KeepEntity? = null
        for (i in keeps.indices) {
            val k = keeps[i]
            if (!k.isEnclosed && k.isHomeKeep) {
                targetKeep = k
                break
            }
        }
        if (targetKeep == null) {
            for (i in keeps.indices) {
                val k = keeps[i]
                if (!k.isEnclosed && countWallsNearKeep(grid, k, 5) >= 3) {
                    targetKeep = k
                    break
                }
            }
        }
        val focusKeep = targetKeep ?: return

        for (i in 0 until total) {
            breachDist[i] = -1
            breachParent[i] = -1
        }
        var qHead = 0
        var qTail = 0
        for (dc in 0 until Tuning.KEEP_SIZE_TILES) {
            for (dr in 0 until Tuning.KEEP_SIZE_TILES) {
                val idx = (focusKeep.row + dr) * cols + (focusKeep.col + dc)
                breachDist[idx] = 0
                bfsQueue[qTail++] = idx
            }
        }

        var exitIdx = -1
        while (qHead < qTail) {
            val idx = bfsQueue[qHead++]
            val c = idx % cols
            val r = idx / cols
            val cell = grid.cells[idx]
            val isBorder = c == 0 || c == cols - 1 || r == 0 || r == rows - 1
            if (cell.isWater || (isBorder && !cell.hasIntactWall)) {
                exitIdx = idx
                break
            }
            for (d in 0 until 8) {
                val nc = c + DX_8[d]
                val nr = r + DY_8[d]
                if (nc !in 0 until cols || nr !in 0 until rows) continue
                val nIdx = nr * cols + nc
                if (breachDist[nIdx] >= 0) continue
                if (!grid.cells[nIdx].hasIntactWall) {
                    breachDist[nIdx] = breachDist[idx] + 1
                    breachParent[nIdx] = idx
                    bfsQueue[qTail++] = nIdx
                }
            }
        }

        if (exitIdx >= 0) {
            var cur = exitIdx
            while (cur >= 0) {
                breachOnPath[cur] = true
                if (grid.cells[cur].hasCrater) {
                    val cc = cur % cols
                    val cr = cur / cols
                    for (d in 0 until 8) {
                        val nc = cc + DX_8[d]
                        val nr = cr + DY_8[d]
                        if (nc in 0 until cols && nr in 0 until rows) {
                            breachOnPath[nr * cols + nc] = true
                        }
                    }
                }
                cur = breachParent[cur]
            }
        }

        var candCount = 0
        val keepCenterC = focusKeep.col + 0.5f
        val keepCenterR = focusKeep.row + 0.5f

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val idx = r * cols + c
                val cell = grid.cells[idx]
                if (!cell.isOutside || !cell.isBuildableForWall()) continue

                var adjWalls4 = 0
                for (d in 0 until 4) {
                    val nc = c + DX_4[d]
                    val nr = r + DY_4[d]
                    if (grid.inBounds(nc, nr) && grid.cell(nc, nr).hasIntactWall) {
                        adjWalls4++
                    }
                }
                val onPath = breachOnPath[idx]
                val distKeep = abs(c - keepCenterC) + abs(r - keepCenterR)
                if (adjWalls4 < 2 && !(onPath && adjWalls4 >= 1)) continue
                if (distKeep > 8.5f && !onPath) continue

                val score =
                    (if (adjWalls4 >= 2) 24 else 8) +
                        adjWalls4 * 6 +
                        (if (onPath) 20 else 0) -
                        distKeep.toInt()
                breachScoreBuf[idx] = score
                breachCandIdxBuf[candCount++] = idx
            }
        }

        // Fallback for wide multi-crater breaches or diagonal exit paths around the Home Keep
        // where no cell along the shortest exit path is cardinally adjacent to an intact wall:
        // still surface buildable on-path / crater-adjacent cells so breach arrows never vanish.
        if (candCount == 0 && exitIdx >= 0 && focusKeep.isHomeKeep) {
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val idx = r * cols + c
                    if (!breachOnPath[idx]) continue
                    val cell = grid.cells[idx]
                    if (!cell.isOutside || !cell.isBuildableForWall()) continue

                    var adjWalls8 = 0
                    for (d in 0 until 8) {
                        val nc = c + DX_8[d]
                        val nr = r + DY_8[d]
                        if (grid.inBounds(nc, nr) && grid.cell(nc, nr).hasIntactWall) {
                            adjWalls8++
                        }
                    }
                    val distKeep = abs(c - keepCenterC) + abs(r - keepCenterR)
                    breachScoreBuf[idx] = 16 + adjWalls8 * 5 - distKeep.toInt()
                    breachCandIdxBuf[candCount++] = idx
                }
            }
        }

        val limit = minOf(candCount, Tuning.MAX_BREACH_HINTS)
        for (pick in 0 until limit) {
            var bestPos = pick
            for (j in (pick + 1) until candCount) {
                val idxA = breachCandIdxBuf[j]
                val idxB = breachCandIdxBuf[bestPos]
                val sA = breachScoreBuf[idxA]
                val sB = breachScoreBuf[idxB]
                if (sA > sB || (sA == sB && idxA < idxB)) {
                    bestPos = j
                }
            }
            val chosenIdx = breachCandIdxBuf[bestPos]
            breachCandIdxBuf[bestPos] = breachCandIdxBuf[pick]
            breachCandIdxBuf[pick] = chosenIdx

            val chosenCell = grid.cells[chosenIdx]
            chosenCell.isBreachHint = true
            out.add(GridCoord(chosenCell.col, chosenCell.row))
        }
    }

    private fun countWallsNearKeep(grid: HarborGrid, keep: KeepEntity, radius: Int): Int {
        var count = 0
        val minC = (keep.col - radius).coerceAtLeast(0)
        val maxC = (keep.col + 1 + radius).coerceAtMost(grid.cols - 1)
        val minR = (keep.row - radius).coerceAtLeast(0)
        val maxR = (keep.row + 1 + radius).coerceAtMost(grid.rows - 1)
        for (r in minR..maxR) {
            for (c in minC..maxC) {
                if (grid.cell(c, r).hasIntactWall) count++
            }
        }
        return count
    }

    private fun isFootprintInComponent(
        grid: HarborGrid,
        baseCol: Int,
        baseRow: Int,
        size: Int,
        compId: Int,
    ): Boolean {
        for (dc in 0 until size) {
            for (dr in 0 until size) {
                val c = baseCol + dc
                val r = baseRow + dr
                if (!grid.inBounds(c, r)) return false
                if (grid.cell(c, r).componentId != compId) return false
            }
        }
        return true
    }

    companion object {
        const val MASK_N = 1
        const val MASK_E = 2
        const val MASK_S = 4
        const val MASK_W = 8

        private val DX_4 = intArrayOf(0, 1, 0, -1)
        private val DY_4 = intArrayOf(1, 0, -1, 0)

        private val DX_8 = intArrayOf(0, 1, 1, 1, 0, -1, -1, -1)
        private val DY_8 = intArrayOf(1, 1, 0, -1, -1, -1, 0, 1)
    }
}
