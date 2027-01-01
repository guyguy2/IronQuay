package com.happypuppy.ironquay.sim

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Pure-Kotlin wave director and AI for Iron Quay's 5 naval & shore threats:
 * 1. [ShipKind.CORAL_SLOOP]: Fast zigzag raider firing single light wall shots (`4.5s`).
 * 2. [ShipKind.BRASS_BRIGANTINE]: 2-HP cruiser firing staggered 2-shell broadside salvos.
 * 3. [ShipKind.IRONCLAD_MORTAR_BARGE]: 4-HP outer-bay siege barge lobbing crater-leaving Siege Bombs.
 * 4. [ShipKind.CORSAIR_LANDING_CRAFT] + [SapperEntity]: Beaches on shore and deploys an inland
 *    Shore Sapper that blasts a 2-tile wall breach or destroys an exposed cannon.
 * 5. [ShipKind.POWDER_FIRE_SHIP]: Fast rush toward seawalls; explodes in a `2x2` shore crater on
 *    contact, or triggers a `96u` Powder-Chain blast when sunk at sea.
 *
 * Zero `android.*` or `com.badlogic.gdx.*` imports.
 */
class NavalFleetSystem(
    private val rng: SimRng = SimRng(),
) {
    data class ScheduledSpawn(
        val kind: ShipKind,
        val spawnAtElapsed: Float,
        val preferredRow: Int,
    )

    private val spawnSchedule: MutableList<ScheduledSpawn> = mutableListOf()
    private var nextSpawnIndex: Int = 0
    private var waveElapsed: Float = 0f
    private var nextShipId: Int = 1
    private var nextSapperId: Int = 1
    // Zero-allocation scratch buffer `[col, row]` for seaward wall targeting.
    private val wallTargetBuf = IntArray(2)

    val remainingScheduledSpawns: Int
        get() = (spawnSchedule.size - nextSpawnIndex).coerceAtLeast(0)

    fun reset(seed: Long? = null) {
        if (seed != null) {
            rng.reset(seed)
        }
        spawnSchedule.clear()
        nextSpawnIndex = 0
        waveElapsed = 0f
        nextShipId = 1
        nextSapperId = 1
    }

    /**
     * Populates the escalating 5-wave naval fleet formation schedule:
     * - Wave 1: Coral Sloop opening pincer + Brass Brigantine escort (creates real 1-HP breach tension)
     * - Wave 2: + Ironclad Mortar Barge + Corsair Landing Craft (Shore Sapper)
     * - Wave 3+: + Escorted Powder Fire-Ships arriving within `1-2` rows of cruisers for `96u`
     *   Powder-Chain skill snipes, escalating smoothly to the Wave 5 climax armada.
     */
    fun beginWave(state: HarborState) {
        state.ships.clear()
        state.sappers.clear()
        spawnSchedule.clear()
        nextSpawnIndex = 0
        waveElapsed = 0f

        val formations = buildWaveSchedule(state.wave, state.mapIndex)
        for (i in formations.indices) {
            spawnSchedule.add(formations[i])
        }
    }

    fun spawnShipImmediate(
        state: HarborState,
        kind: ShipKind,
        x: Float = Tuning.PLAYFIELD_WIDTH + kind.width * 0.35f,
        y: Float = Tuning.PLAYFIELD_HEIGHT * 0.5f,
    ): ShipEntity {
        val clampedY = y.coerceIn(Tuning.TILE_SIZE * 1.5f, Tuning.PLAYFIELD_HEIGHT - Tuning.TILE_SIZE * 1.5f)
        val row = state.grid.worldToRow(clampedY).coerceIn(1, state.grid.rows - 2)
        val shoreX = findShoreWorldX(state.grid, row)
        val anchorX = when (kind) {
            ShipKind.CORAL_SLOOP -> (shoreX + 145f + rng.nextFloat(0f, 95f)).coerceIn(shoreX + 105f, Tuning.PLAYFIELD_WIDTH - 48f)
            ShipKind.BRASS_BRIGANTINE -> (shoreX + 135f + rng.nextFloat(0f, 85f)).coerceIn(shoreX + 100f, Tuning.PLAYFIELD_WIDTH - 56f)
            ShipKind.IRONCLAD_MORTAR_BARGE -> (shoreX + 200f + rng.nextFloat(0f, 80f)).coerceIn(shoreX + 150f, Tuning.PLAYFIELD_WIDTH - 56f)
            ShipKind.CORSAIR_LANDING_CRAFT -> shoreX
            ShipKind.POWDER_FIRE_SHIP -> shoreX
        }

        val initialCooldown = when (kind) {
            ShipKind.CORAL_SLOOP -> Tuning.SLOOP_FIRE_INTERVAL * 0.55f
            ShipKind.BRASS_BRIGANTINE -> Tuning.BRIGANTINE_FIRE_INTERVAL * 0.55f
            ShipKind.IRONCLAD_MORTAR_BARGE -> Tuning.IRONCLAD_FIRE_INTERVAL * 0.50f
            ShipKind.CORSAIR_LANDING_CRAFT -> 999f
            ShipKind.POWDER_FIRE_SHIP -> 999f
        }

        val ship = ShipEntity(
            id = nextShipId++,
            kind = kind,
            x = x,
            y = clampedY,
            anchorX = anchorX,
            anchorY = clampedY,
            fireCooldown = initialCooldown,
            patrolDirY = if ((nextShipId and 1) == 0) 1f else -1f,
        )
        state.ships.add(ship)
        return ship
    }

    fun spawnSapperImmediate(state: HarborState, x: Float, y: Float): SapperEntity {
        val sapper = SapperEntity(
            id = nextSapperId++,
            x = x,
            y = y,
        )
        assignSapperTarget(state, sapper)
        state.sappers.add(sapper)
        return sapper
    }

    fun step(
        state: HarborState,
        ballistics: HarborBallistics,
        enclosureSystem: HarborEnclosureSystem,
        dt: Float,
    ) {
        waveElapsed += dt

        while (nextSpawnIndex < spawnSchedule.size && waveElapsed >= spawnSchedule[nextSpawnIndex].spawnAtElapsed) {
            val spec = spawnSchedule[nextSpawnIndex++]
            val spawnY = state.grid.rowToCenterY(spec.preferredRow)
            spawnShipImmediate(state, spec.kind, Tuning.PLAYFIELD_WIDTH + spec.kind.width * 0.35f, spawnY)
        }

        for (i in state.ships.indices) {
            val ship = state.ships[i]
            if (!ship.alive) continue
            if (ship.hitFlashTimer > 0f) {
                ship.hitFlashTimer = (ship.hitFlashTimer - dt).coerceAtLeast(0f)
            }
            when (ship.kind) {
                ShipKind.CORAL_SLOOP -> stepSloop(state, ship, ballistics, dt)
                ShipKind.BRASS_BRIGANTINE -> stepBrigantine(state, ship, ballistics, dt)
                ShipKind.IRONCLAD_MORTAR_BARGE -> stepIronclad(state, ship, ballistics, dt)
                ShipKind.CORSAIR_LANDING_CRAFT -> stepLandingCraft(state, ship, dt)
                ShipKind.POWDER_FIRE_SHIP -> stepFireShip(state, ship, enclosureSystem, dt)
            }
        }

        for (i in state.sappers.indices) {
            val sapper = state.sappers[i]
            if (!sapper.alive) continue
            stepSapper(state, sapper, enclosureSystem, dt)
        }
    }

    fun isWaveCleared(state: HarborState, ballistics: HarborBallistics): Boolean {
        if (remainingScheduledSpawns > 0) return false
        if (state.aliveShipCount() > 0) return false
        if (state.aliveSapperCount() > 0) return false
        if (ballistics.activeShellCount(state, Side.ENEMY) > 0) return false
        return true
    }

    private fun stepSloop(
        state: HarborState,
        ship: ShipEntity,
        ballistics: HarborBallistics,
        dt: Float,
    ) {
        ship.zigzagTimer += dt
        val speed = ship.kind.speed
        val minY = Tuning.TILE_SIZE * 1.4f
        val maxY = Tuning.PLAYFIELD_HEIGHT - Tuning.TILE_SIZE * 1.4f

        if (ship.x > ship.anchorX) {
            ship.vx = -speed * 0.92f
            ship.vy = sin(ship.zigzagTimer * 3.1f) * speed * 0.40f
        } else {
            val waveX = cos(ship.zigzagTimer * 1.9f) * speed * 0.35f
            ship.vx = waveX
            ship.vy = ship.patrolDirY * speed * 0.85f
            if (ship.y <= minY) ship.patrolDirY = 1f
            if (ship.y >= maxY) ship.patrolDirY = -1f
        }

        advanceShipPositionInWater(state.grid, ship, dt)

        ship.fireCooldown -= dt
        if (ship.fireCooldown <= 0f && ship.x < Tuning.PLAYFIELD_WIDTH - 24f) {
            if (findSeawardWallTarget(state, ship.y, wallTargetBuf)) {
                ballistics.fireEnemyShell(
                    state = state,
                    startX = ship.x,
                    startY = ship.y,
                    targetCol = wallTargetBuf[0],
                    targetRow = wallTargetBuf[1],
                    leavesCrater = false,
                    isSiegeBomb = false,
                )
            }
            ship.fireCooldown = Tuning.SLOOP_FIRE_INTERVAL
        }
    }

    private fun stepBrigantine(
        state: HarborState,
        ship: ShipEntity,
        ballistics: HarborBallistics,
        dt: Float,
    ) {
        val speed = ship.kind.speed
        val minY = Tuning.TILE_SIZE * 1.8f
        val maxY = Tuning.PLAYFIELD_HEIGHT - Tuning.TILE_SIZE * 1.8f

        if (ship.x > ship.anchorX) {
            ship.vx = -speed
            ship.vy = 0f
        } else {
            ship.vx = 0f
            ship.vy = ship.patrolDirY * speed * 0.78f
            if (ship.y <= minY) ship.patrolDirY = 1f
            if (ship.y >= maxY) ship.patrolDirY = -1f
        }

        advanceShipPositionInWater(state.grid, ship, dt)

        if (ship.salvoPending > 0) {
            ship.salvoDelay -= dt
            if (ship.salvoDelay <= 0f) {
                if (findSeawardWallTarget(state, ship.y + if (ship.salvoPending == 1) 32f else -32f, wallTargetBuf)) {
                    ballistics.fireEnemyShell(
                        state = state,
                        startX = ship.x,
                        startY = ship.y,
                        targetCol = wallTargetBuf[0],
                        targetRow = wallTargetBuf[1],
                        leavesCrater = false,
                        isSiegeBomb = false,
                    )
                }
                ship.salvoPending--
                ship.salvoDelay = Tuning.BRIGANTINE_SALVO_STAGGER
            }
        } else {
            ship.fireCooldown -= dt
            if (ship.fireCooldown <= 0f && ship.x < Tuning.PLAYFIELD_WIDTH - 32f) {
                ship.salvoPending = 2
                ship.salvoDelay = 0f
                ship.fireCooldown = Tuning.BRIGANTINE_FIRE_INTERVAL
            }
        }
    }

    private fun stepIronclad(
        state: HarborState,
        ship: ShipEntity,
        ballistics: HarborBallistics,
        dt: Float,
    ) {
        val speed = ship.kind.speed
        ship.orbitPhase += dt * 0.65f
        if (ship.x > ship.anchorX) {
            ship.vx = -speed
            ship.vy = 0f
        } else {
            ship.vx = cos(ship.orbitPhase) * speed * 0.5f
            ship.vy = sin(ship.orbitPhase) * speed * 0.9f
        }

        advanceShipPositionInWater(state.grid, ship, dt)

        ship.fireCooldown -= dt
        if (ship.fireCooldown <= 0f && ship.x < Tuning.PLAYFIELD_WIDTH - 24f) {
            if (findSeawardWallTarget(state, ship.y, wallTargetBuf)) {
                ballistics.fireEnemyShell(
                    state = state,
                    startX = ship.x,
                    startY = ship.y,
                    targetCol = wallTargetBuf[0],
                    targetRow = wallTargetBuf[1],
                    leavesCrater = true,
                    isSiegeBomb = true,
                )
            }
            ship.fireCooldown = Tuning.IRONCLAD_FIRE_INTERVAL
        }
    }

    private fun stepLandingCraft(
        state: HarborState,
        ship: ShipEntity,
        dt: Float,
    ) {
        val speed = ship.kind.speed
        ship.vx = -speed
        ship.vy = 0f
        ship.x += ship.vx * dt
        ship.headingRad = kotlin.math.PI.toFloat()

        val prowCol = state.grid.worldToCol(ship.x - ship.width * 0.35f).coerceIn(0, state.grid.cols - 1)
        val row = state.grid.worldToRow(ship.y).coerceIn(0, state.grid.rows - 1)
        if (state.grid.cell(prowCol, row).isLand) {
            ship.beached = true
            ship.alive = false
            val spawnX = state.grid.colToCenterX(prowCol)
            val spawnY = state.grid.rowToCenterY(row)
            spawnSapperImmediate(state, spawnX, spawnY)
            state.audioCues.add(SimAudioCue(SimAudioEvent.FLAK_INTERCEPT, Side.ENEMY, spawnX))
        }
    }

    private fun stepFireShip(
        state: HarborState,
        ship: ShipEntity,
        enclosureSystem: HarborEnclosureSystem,
        dt: Float,
    ) {
        if (ship.targetWallCol < 0 || !state.grid.inBounds(ship.targetWallCol, ship.targetWallRow) ||
            !state.grid.cell(ship.targetWallCol, ship.targetWallRow).hasIntactWall
        ) {
            if (findSeawardWallTarget(state, ship.y, wallTargetBuf)) {
                ship.targetWallCol = wallTargetBuf[0]
                ship.targetWallRow = wallTargetBuf[1]
            } else {
                val row = state.grid.worldToRow(ship.y).coerceIn(1, state.grid.rows - 2)
                ship.targetWallCol = findShoreCol(state.grid, row)
                ship.targetWallRow = row
            }
        }

        val tx = state.grid.colToCenterX(ship.targetWallCol)
        val ty = state.grid.rowToCenterY(ship.targetWallRow)
        val dx = tx - ship.x
        val dy = ty - ship.y
        val dist = hypot(dx, dy).coerceAtLeast(1f)
        val speed = ship.kind.speed

        ship.vx = (dx / dist) * speed
        ship.vy = (dy / dist) * speed
        ship.x += ship.vx * dt
        ship.y = (ship.y + ship.vy * dt).coerceIn(Tuning.TILE_SIZE * 0.6f, Tuning.PLAYFIELD_HEIGHT - Tuning.TILE_SIZE * 0.6f)
        ship.headingRad = atan2(ship.vy, ship.vx)

        val prowCol = state.grid.worldToCol(ship.x - ship.width * 0.3f).coerceIn(0, state.grid.cols - 1)
        val prowRow = state.grid.worldToRow(ship.y).coerceIn(0, state.grid.rows - 1)
        if (dist <= 22f || state.grid.cell(prowCol, prowRow).isLand) {
            ship.beached = true
            ship.alive = false
            val impactCol = if (state.grid.cell(prowCol, prowRow).isLand) prowCol else ship.targetWallCol
            val impactRow = if (state.grid.cell(prowCol, prowRow).isLand) prowRow else ship.targetWallRow
            detonateFireShipOnShore(state, enclosureSystem, impactCol, impactRow)
        }
    }

    private fun detonateFireShipOnShore(
        state: HarborState,
        enclosureSystem: HarborEnclosureSystem,
        baseCol: Int,
        baseRow: Int,
    ) {
        val grid = state.grid
        var breachedAny = false
        val startCol = (baseCol - 1).coerceAtLeast(0)
        val endCol = (startCol + Tuning.FIRE_SHIP_SHORE_CRATER_SIZE - 1).coerceAtMost(grid.cols - 1)
        val startRow = baseRow.coerceIn(0, grid.rows - Tuning.FIRE_SHIP_SHORE_CRATER_SIZE)
        val endRow = (startRow + Tuning.FIRE_SHIP_SHORE_CRATER_SIZE - 1).coerceAtMost(grid.rows - 1)

        for (r in startRow..endRow) {
            for (c in startCol..endCol) {
                val cell = grid.cell(c, r)
                if (!cell.isLand) continue
                if (cell.hasIntactWall) {
                    cell.clearWall()
                    breachedAny = true
                }
                if (cell.keepId < 0 && cell.cannonId < 0) {
                    cell.craterWavesRemaining = Tuning.CRATER_DURATION_WAVES
                }
            }
        }
        if (breachedAny) {
            enclosureSystem.updateWallMasks(grid)
        }

        val cx = grid.colToCenterX(baseCol.coerceIn(0, grid.cols - 1))
        val cy = grid.rowToCenterY(baseRow.coerceIn(0, grid.rows - 1))
        state.hitstopTimer = maxOf(state.hitstopTimer, Tuning.HITSTOP_HEAVY_SINK_SECONDS)
        state.screenShake = maxOf(state.screenShake, Tuning.SHAKE_FIRE_SHIP_BLAST)
        state.audioCues.add(SimAudioCue(SimAudioEvent.BREACH_ALARM, Side.ENEMY, cx))
        state.vfxEvents.add(
            VfxEvent(VfxKind.POWDER_CHAIN_BLAST, cx, cy, 48f, Tuning.RIVAL_FACTION_HEX),
        )
    }

    private fun stepSapper(
        state: HarborState,
        sapper: SapperEntity,
        enclosureSystem: HarborEnclosureSystem,
        dt: Float,
    ) {
        val needsNewTarget = when {
            sapper.targetCol >= 0 -> {
                val c = state.grid.cellOrNull(sapper.targetCol, sapper.targetRow)
                c == null || !c.hasIntactWall
            }
            sapper.targetCannonId >= 0 -> {
                val cannon = findCannonById(state, sapper.targetCannonId)
                cannon == null || !cannon.alive
            }
            else -> true
        }
        if (needsNewTarget) {
            sapper.isArming = false
            sapper.armingTimer = 0f
            assignSapperTarget(state, sapper)
        }

        val targetX: Float
        val targetY: Float
        val reachDist: Float
        if (sapper.targetCol >= 0) {
            targetX = state.grid.colToCenterX(sapper.targetCol)
            targetY = state.grid.rowToCenterY(sapper.targetRow)
            reachDist = 18f
        } else if (sapper.targetCannonId >= 0) {
            val cannon = findCannonById(state, sapper.targetCannonId)
            if (cannon == null || !cannon.alive) return
            targetX = cannon.centerX
            targetY = cannon.centerY
            reachDist = 26f
        } else {
            return
        }

        val dx = targetX - sapper.x
        val dy = targetY - sapper.y
        val dist = hypot(dx, dy)

        if (!sapper.isArming && dist > reachDist) {
            val speed = Tuning.SAPPER_SPEED
            sapper.x = (sapper.x + (dx / dist) * speed * dt).coerceIn(8f, Tuning.PLAYFIELD_WIDTH - 8f)
            sapper.y = (sapper.y + (dy / dist) * speed * dt).coerceIn(8f, Tuning.PLAYFIELD_HEIGHT - 8f)
        } else {
            sapper.isArming = true
            sapper.armingTimer += dt
            if (sapper.armingTimer >= Tuning.SAPPER_ARMING_SECONDS) {
                detonateSapper(state, sapper, enclosureSystem)
            }
        }
    }

    private fun detonateSapper(
        state: HarborState,
        sapper: SapperEntity,
        enclosureSystem: HarborEnclosureSystem,
    ) {
        sapper.alive = false
        val grid = state.grid

        if (sapper.targetCol >= 0 && grid.inBounds(sapper.targetCol, sapper.targetRow)) {
            val primary = grid.cell(sapper.targetCol, sapper.targetRow)
            var breached = 0
            if (primary.hasIntactWall) {
                primary.clearWall()
                breached++
            }
            if (breached < Tuning.SAPPER_BREACH_TILES) {
                for (d in 0 until 4) {
                    val nc = sapper.targetCol + DC4[d]
                    val nr = sapper.targetRow + DR4[d]
                    val adj = grid.cellOrNull(nc, nr)
                    if (adj != null && adj.hasIntactWall) {
                        adj.clearWall()
                        break
                    }
                }
            }
            enclosureSystem.updateWallMasks(grid)
        } else if (sapper.targetCannonId >= 0) {
            val cannon = findCannonById(state, sapper.targetCannonId)
            if (cannon != null && cannon.alive) {
                cannon.alive = false
                cannon.active = false
                for (dc in 0 until Tuning.CANNON_SIZE_TILES) {
                    for (dr in 0 until Tuning.CANNON_SIZE_TILES) {
                        grid.cellOrNull(cannon.col + dc, cannon.row + dr)?.let { cell ->
                            if (cell.cannonId == cannon.id) cell.cannonId = -1
                        }
                    }
                }
            }
        }

        state.hitstopTimer = maxOf(state.hitstopTimer, Tuning.HITSTOP_HEAVY_SINK_SECONDS)
        state.screenShake = maxOf(state.screenShake, Tuning.SHAKE_SAPPER_BLAST)
        state.audioCues.add(SimAudioCue(SimAudioEvent.BREACH_ALARM, Side.ENEMY, sapper.x))
        state.vfxEvents.add(
            VfxEvent(VfxKind.SAPPER_BLAST, sapper.x, sapper.y, 34f, Tuning.RIVAL_FACTION_HEX),
        )
    }

    private fun assignSapperTarget(state: HarborState, sapper: SapperEntity) {
        sapper.targetCol = -1
        sapper.targetRow = -1
        sapper.targetCannonId = -1

        var bestWallCol = -1
        var bestWallRow = -1
        var bestWallDist = Float.POSITIVE_INFINITY
        val grid = state.grid
        for (i in grid.cells.indices) {
            val cell = grid.cells[i]
            if (!cell.hasIntactWall) continue
            val d = hypot(grid.colToCenterX(cell.col) - sapper.x, grid.rowToCenterY(cell.row) - sapper.y)
            if (d < bestWallDist) {
                bestWallDist = d
                bestWallCol = cell.col
                bestWallRow = cell.row
            }
        }

        var bestCannonId = -1
        var bestCannonDist = Float.POSITIVE_INFINITY
        for (i in state.cannons.indices) {
            val c = state.cannons[i]
            if (!c.alive) continue
            val d = hypot(c.centerX - sapper.x, c.centerY - sapper.y)
            if (d < bestCannonDist) {
                bestCannonDist = d
                bestCannonId = c.id
            }
        }

        if (bestWallCol >= 0 && (bestCannonId < 0 || bestWallDist <= bestCannonDist + Tuning.TILE_SIZE)) {
            sapper.targetCol = bestWallCol
            sapper.targetRow = bestWallRow
        } else if (bestCannonId >= 0) {
            sapper.targetCannonId = bestCannonId
        }
    }

    private fun advanceShipPositionInWater(grid: HarborGrid, ship: ShipEntity, dt: Float) {
        val nextX = ship.x + ship.vx * dt
        val nextY = (ship.y + ship.vy * dt).coerceIn(Tuning.TILE_SIZE * 1.1f, Tuning.PLAYFIELD_HEIGHT - Tuning.TILE_SIZE * 1.1f)
        val row = grid.worldToRow(nextY).coerceIn(0, grid.rows - 1)
        val minWaterX = findShoreWorldX(grid, row) + ship.width * 0.55f
        ship.x = nextX.coerceAtLeast(minWaterX)
        ship.y = nextY
        if (hypot(ship.vx, ship.vy) > 1f) {
            ship.headingRad = atan2(ship.vy, ship.vx)
        }
    }

    private fun findShoreCol(grid: HarborGrid, row: Int): Int {
        val r = row.coerceIn(0, grid.rows - 1)
        for (c in (grid.cols - 1) downTo 0) {
            if (grid.cell(c, r).isLand) return c
        }
        return 0
    }

    private fun findShoreWorldX(grid: HarborGrid, row: Int): Float =
        (findShoreCol(grid, row) + 1) * Tuning.TILE_SIZE

    private fun findCannonById(state: HarborState, id: Int): CannonEntity? {
        for (i in state.cannons.indices) {
            val c = state.cannons[i]
            if (c.id == id) return c
        }
        return null
    }

    private fun findSeawardWallTarget(state: HarborState, preferredY: Float, outColRow: IntArray): Boolean {
        val grid = state.grid
        var bestCol = -1
        var bestRow = -1
        var bestScore = Float.NEGATIVE_INFINITY

        for (i in grid.cells.indices) {
            val cell = grid.cells[i]
            if (!cell.hasIntactWall) continue
            val cy = grid.rowToCenterY(cell.row)
            val yPenalty = kotlin.math.abs(cy - preferredY) / Tuning.TILE_SIZE
            val score = cell.col * 2.2f - yPenalty * 0.65f + rng.nextFloat(0f, 1.8f)
            if (score > bestScore) {
                bestScore = score
                bestCol = cell.col
                bestRow = cell.row
            }
        }
        if (bestCol >= 0) {
            outColRow[0] = bestCol
            outColRow[1] = bestRow
            return true
        }

        var fallbackKeep: KeepEntity? = null
        for (i in state.keeps.indices) {
            val k = state.keeps[i]
            if (k.isHomeKeep) {
                fallbackKeep = k
                break
            }
            if (fallbackKeep == null) fallbackKeep = k
        }
        if (fallbackKeep != null) {
            outColRow[0] = fallbackKeep.col
            outColRow[1] = fallbackKeep.row
            return true
        }
        return false
    }

    companion object {
        private val DC4 = intArrayOf(0, 0, -1, 1)
        private val DR4 = intArrayOf(1, -1, 0, 0)

        fun buildWaveSchedule(wave: Int, mapIndex: Int = 0): List<ScheduledSpawn> {
            val base = when (wave) {
                // Wave 1 (28s): Opening pincer creates real 1-HP breach pressure + Brigantine mid-wave.
                1 -> listOf(
                    ScheduledSpawn(ShipKind.CORAL_SLOOP, 0.35f, 4),
                    ScheduledSpawn(ShipKind.CORAL_SLOOP, 1.20f, 10),
                    ScheduledSpawn(ShipKind.BRASS_BRIGANTINE, 7.50f, 7),
                    ScheduledSpawn(ShipKind.CORAL_SLOOP, 8.60f, 11),
                    ScheduledSpawn(ShipKind.CORAL_SLOOP, 14.50f, 3),
                )
                // Wave 2 (32s): Introduces Ironclad Mortar Barge (crater) + Corsair Landing Craft (Sapper).
                2 -> listOf(
                    ScheduledSpawn(ShipKind.CORAL_SLOOP, 0.35f, 10),
                    ScheduledSpawn(ShipKind.CORAL_SLOOP, 1.35f, 3),
                    ScheduledSpawn(ShipKind.IRONCLAD_MORTAR_BARGE, 6.80f, 7),
                    ScheduledSpawn(ShipKind.CORSAIR_LANDING_CRAFT, 7.80f, 11),
                    ScheduledSpawn(ShipKind.BRASS_BRIGANTINE, 14.20f, 4),
                    ScheduledSpawn(ShipKind.CORAL_SLOOP, 15.60f, 9),
                )
                // Wave 3 (35s): Escorted Powder Fire-Ship arrives alongside Ironclad for 96u Powder-Chain.
                3 -> listOf(
                    ScheduledSpawn(ShipKind.CORAL_SLOOP, 0.35f, 3),
                    ScheduledSpawn(ShipKind.CORAL_SLOOP, 1.20f, 10),
                    ScheduledSpawn(ShipKind.IRONCLAD_MORTAR_BARGE, 6.50f, 7),
                    ScheduledSpawn(ShipKind.POWDER_FIRE_SHIP, 7.35f, 8),
                    ScheduledSpawn(ShipKind.CORSAIR_LANDING_CRAFT, 13.50f, 11),
                    ScheduledSpawn(ShipKind.BRASS_BRIGANTINE, 14.40f, 5),
                    ScheduledSpawn(ShipKind.CORAL_SLOOP, 19.80f, 9),
                )
                // Wave 4 (38s): Escalated two-salvo siege with dual escorted Fire-Ships & dual Landers.
                4 -> listOf(
                    ScheduledSpawn(ShipKind.CORAL_SLOOP, 0.35f, 9),
                    ScheduledSpawn(ShipKind.CORSAIR_LANDING_CRAFT, 1.10f, 3),
                    ScheduledSpawn(ShipKind.IRONCLAD_MORTAR_BARGE, 5.80f, 5),
                    ScheduledSpawn(ShipKind.POWDER_FIRE_SHIP, 6.50f, 6),
                    ScheduledSpawn(ShipKind.BRASS_BRIGANTINE, 11.80f, 10),
                    ScheduledSpawn(ShipKind.CORSAIR_LANDING_CRAFT, 12.60f, 11),
                    ScheduledSpawn(ShipKind.IRONCLAD_MORTAR_BARGE, 17.50f, 8),
                    ScheduledSpawn(ShipKind.POWDER_FIRE_SHIP, 18.20f, 7),
                    ScheduledSpawn(ShipKind.CORAL_SLOOP, 19.50f, 4),
                )
                // Wave 5 (40s): Climax armada leading into the Final Seal Repair phase.
                else -> listOf(
                    ScheduledSpawn(ShipKind.BRASS_BRIGANTINE, 0.35f, 5),
                    ScheduledSpawn(ShipKind.POWDER_FIRE_SHIP, 1.05f, 6),
                    ScheduledSpawn(ShipKind.IRONCLAD_MORTAR_BARGE, 5.50f, 10),
                    ScheduledSpawn(ShipKind.CORSAIR_LANDING_CRAFT, 6.20f, 3),
                    ScheduledSpawn(ShipKind.BRASS_BRIGANTINE, 10.80f, 4),
                    ScheduledSpawn(ShipKind.POWDER_FIRE_SHIP, 11.50f, 5),
                    ScheduledSpawn(ShipKind.CORAL_SLOOP, 12.40f, 11),
                    ScheduledSpawn(ShipKind.IRONCLAD_MORTAR_BARGE, 17.20f, 8),
                    ScheduledSpawn(ShipKind.CORSAIR_LANDING_CRAFT, 18.00f, 10),
                    ScheduledSpawn(ShipKind.POWDER_FIRE_SHIP, 22.40f, 7),
                    ScheduledSpawn(ShipKind.CORAL_SLOOP, 23.20f, 3),
                )
            }
            val level = Tuning.campaignLevel(mapIndex)
            if (level <= 1) return base
            // Gentle campaign ramp on Levels 2-3 (+1/+2 staggered flankers, always >= 12s before ceasefire).
            val extras = when (wave) {
                1 -> if (level == 2) {
                    listOf(ScheduledSpawn(ShipKind.CORAL_SLOOP, 15.50f, 8))
                } else {
                    listOf(
                        ScheduledSpawn(ShipKind.CORAL_SLOOP, 15.50f, 8),
                        ScheduledSpawn(ShipKind.BRASS_BRIGANTINE, 16.00f, 5),
                    )
                }
                2 -> if (level == 2) {
                    listOf(ScheduledSpawn(ShipKind.CORAL_SLOOP, 17.00f, 6))
                } else {
                    listOf(
                        ScheduledSpawn(ShipKind.CORAL_SLOOP, 17.00f, 6),
                        ScheduledSpawn(ShipKind.IRONCLAD_MORTAR_BARGE, 18.60f, 10),
                    )
                }
                3 -> if (level == 2) {
                    listOf(ScheduledSpawn(ShipKind.BRASS_BRIGANTINE, 21.00f, 4))
                } else {
                    listOf(
                        ScheduledSpawn(ShipKind.BRASS_BRIGANTINE, 21.00f, 4),
                        ScheduledSpawn(ShipKind.CORSAIR_LANDING_CRAFT, 22.20f, 8),
                    )
                }
                4 -> if (level == 2) {
                    listOf(ScheduledSpawn(ShipKind.CORAL_SLOOP, 21.00f, 10))
                } else {
                    listOf(
                        ScheduledSpawn(ShipKind.CORAL_SLOOP, 21.00f, 10),
                        ScheduledSpawn(ShipKind.BRASS_BRIGANTINE, 22.60f, 3),
                    )
                }
                else -> if (level == 2) {
                    listOf(ScheduledSpawn(ShipKind.BRASS_BRIGANTINE, 24.60f, 9))
                } else {
                    listOf(
                        ScheduledSpawn(ShipKind.BRASS_BRIGANTINE, 24.60f, 9),
                        ScheduledSpawn(ShipKind.POWDER_FIRE_SHIP, 25.50f, 4),
                    )
                }
            }
            return base + extras
        }

        fun buildWaveRoster(wave: Int, mapIndex: Int = 0): List<ShipKind> =
            buildWaveSchedule(wave, mapIndex).map { it.kind }
    }
}
