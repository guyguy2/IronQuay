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
     * Populates the escalating 5-wave naval fleet schedule:
     * - Wave 1: Coral Sloop + Brass Brigantine
     * - Wave 2: + Ironclad Mortar Barge + Corsair Landing Craft (Shore Sapper)
     * - Wave 3+: + Powder Fire-Ship with escalating fleet pressure through Wave 5
     */
    fun beginWave(state: HarborState) {
        state.ships.clear()
        state.sappers.clear()
        spawnSchedule.clear()
        nextSpawnIndex = 0
        waveElapsed = 0f

        val wave = state.wave
        val battleDuration = Tuning.battleDuration(wave)
        val spawnWindow = (battleDuration * 0.62f).coerceAtLeast(6f)

        val roster = buildWaveRoster(wave)
        val count = roster.size
        for (i in 0 until count) {
            val t = if (i == 0) {
                0.35f
            } else {
                0.35f + (spawnWindow * i.toFloat() / count.toFloat())
            }
            val preferredRow = 2 + ((i * 4 + wave * 3) % (Tuning.GRID_ROWS - 4))
            spawnSchedule.add(ScheduledSpawn(roster[i], t, preferredRow))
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
            ShipKind.CORAL_SLOOP -> (shoreX + 180f + rng.nextFloat(0f, 110f)).coerceIn(shoreX + 120f, Tuning.PLAYFIELD_WIDTH - 48f)
            ShipKind.BRASS_BRIGANTINE -> (shoreX + 150f + rng.nextFloat(0f, 95f)).coerceIn(shoreX + 110f, Tuning.PLAYFIELD_WIDTH - 56f)
            ShipKind.IRONCLAD_MORTAR_BARGE -> (shoreX + 240f + rng.nextFloat(0f, 90f)).coerceIn(shoreX + 170f, Tuning.PLAYFIELD_WIDTH - 56f)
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
            val target = findSeawardWallTarget(state, ship.y)
            if (target != null) {
                ballistics.fireEnemyShell(
                    state = state,
                    startX = ship.x,
                    startY = ship.y,
                    targetCol = target.col,
                    targetRow = target.row,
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
                val target = findSeawardWallTarget(state, ship.y + if (ship.salvoPending == 1) 32f else -32f)
                if (target != null) {
                    ballistics.fireEnemyShell(
                        state = state,
                        startX = ship.x,
                        startY = ship.y,
                        targetCol = target.col,
                        targetRow = target.row,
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
            val target = findSeawardWallTarget(state, ship.y)
            if (target != null) {
                ballistics.fireEnemyShell(
                    state = state,
                    startX = ship.x,
                    startY = ship.y,
                    targetCol = target.col,
                    targetRow = target.row,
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
            val target = findSeawardWallTarget(state, ship.y)
            if (target != null) {
                ship.targetWallCol = target.col
                ship.targetWallRow = target.row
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
        state.screenShake = maxOf(state.screenShake, 9f)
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
                val cannon = state.cannons.firstOrNull { it.id == sapper.targetCannonId }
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
            val cannon = state.cannons.firstOrNull { it.id == sapper.targetCannonId && it.alive }
            if (cannon == null) return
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
                val dc4 = intArrayOf(0, 0, -1, 1)
                val dr4 = intArrayOf(1, -1, 0, 0)
                for (d in 0 until 4) {
                    val nc = sapper.targetCol + dc4[d]
                    val nr = sapper.targetRow + dr4[d]
                    val adj = grid.cellOrNull(nc, nr)
                    if (adj != null && adj.hasIntactWall) {
                        adj.clearWall()
                        break
                    }
                }
            }
            enclosureSystem.updateWallMasks(grid)
        } else if (sapper.targetCannonId >= 0) {
            val cannon = state.cannons.firstOrNull { it.id == sapper.targetCannonId && it.alive }
            if (cannon != null) {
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

        state.screenShake = maxOf(state.screenShake, 7f)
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

    private fun findSeawardWallTarget(state: HarborState, preferredY: Float): GridCoord? {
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
        if (bestCol >= 0) return GridCoord(bestCol, bestRow)

        val homeKeep = state.keeps.firstOrNull { it.isHomeKeep } ?: state.keeps.firstOrNull()
        return if (homeKeep != null) GridCoord(homeKeep.col, homeKeep.row) else null
    }

    companion object {
        fun buildWaveRoster(wave: Int): List<ShipKind> = when (wave) {
            1 -> listOf(
                ShipKind.CORAL_SLOOP,
                ShipKind.CORAL_SLOOP,
                ShipKind.BRASS_BRIGANTINE,
                ShipKind.CORAL_SLOOP,
            )
            2 -> listOf(
                ShipKind.CORAL_SLOOP,
                ShipKind.IRONCLAD_MORTAR_BARGE,
                ShipKind.CORSAIR_LANDING_CRAFT,
                ShipKind.BRASS_BRIGANTINE,
                ShipKind.CORAL_SLOOP,
            )
            3 -> listOf(
                ShipKind.CORAL_SLOOP,
                ShipKind.POWDER_FIRE_SHIP,
                ShipKind.IRONCLAD_MORTAR_BARGE,
                ShipKind.CORSAIR_LANDING_CRAFT,
                ShipKind.BRASS_BRIGANTINE,
                ShipKind.CORAL_SLOOP,
            )
            4 -> listOf(
                ShipKind.CORAL_SLOOP,
                ShipKind.POWDER_FIRE_SHIP,
                ShipKind.IRONCLAD_MORTAR_BARGE,
                ShipKind.CORSAIR_LANDING_CRAFT,
                ShipKind.BRASS_BRIGANTINE,
                ShipKind.POWDER_FIRE_SHIP,
                ShipKind.IRONCLAD_MORTAR_BARGE,
                ShipKind.CORSAIR_LANDING_CRAFT,
            )
            else -> listOf(
                ShipKind.CORAL_SLOOP,
                ShipKind.POWDER_FIRE_SHIP,
                ShipKind.IRONCLAD_MORTAR_BARGE,
                ShipKind.CORSAIR_LANDING_CRAFT,
                ShipKind.BRASS_BRIGANTINE,
                ShipKind.POWDER_FIRE_SHIP,
                ShipKind.CORSAIR_LANDING_CRAFT,
                ShipKind.IRONCLAD_MORTAR_BARGE,
                ShipKind.BRASS_BRIGANTINE,
                ShipKind.POWDER_FIRE_SHIP,
            )
        }
    }
}
