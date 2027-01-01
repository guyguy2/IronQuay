package com.happypuppy.ironquay.sim

import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Pure-Kotlin zero-allocation 2.5D parabolic ballistics, splash resolution, Scorch Craters,
 * and `96u` Powder-Chain detonations for Iron Quay.
 *
 * Shell flight uses linear ground-plane `(x, y)` motion combined with a parabolic visual height
 * `z(u) = 4 * apexHeight * u * (1 - u)` for elevated shell & sea-shadow rendering.
 * Friendly fire is strictly OFF; inland Sapper targeting is allowed outside each cannon's
 * `1.5`-tile self-safe radius.
 *
 * Zero `android.*` or `com.badlogic.gdx.*` imports.
 */
class HarborBallistics {

    private var nextShellId: Int = 1
    // Pre-allocated stack for iterative Powder-Chain detonations (zero heap allocations).
    private val chainQueueX = FloatArray(16)
    private val chainQueueY = FloatArray(16)

    fun reset() {
        nextShellId = 1
    }

    fun clearAllShells(state: HarborState) {
        for (i in state.shellPool.indices) {
            state.shellPool[i].reset()
        }
        for (i in state.cannons.indices) {
            state.cannons[i].activeShellCount = 0
        }
    }

    fun activeShellCount(state: HarborState, side: Side? = null): Int {
        var count = 0
        for (i in state.shellPool.indices) {
            val s = state.shellPool[i]
            if (s.active && (side == null || s.side == side)) count++
        }
        return count
    }

    /**
     * Fires the nearest ready active cannon at `(targetX, targetY)` in playfield coordinates.
     *
     * Allows targeting anywhere inside the playfield (sea OR inland Sappers) strictly outside the
     * firing cannon's `1.5`-tile self-safe radius (`48u`). Friendly fire is always OFF.
     */
    fun firePlayerCannon(
        state: HarborState,
        targetX: Float,
        targetY: Float,
    ): Boolean {
        if (targetX < 0f || targetX > Tuning.PLAYFIELD_WIDTH ||
            targetY < 0f || targetY > Tuning.PLAYFIELD_HEIGHT
        ) {
            return false
        }

        val minSafeDistSq = Tuning.CANNON_SELF_SAFE_RADIUS_U * Tuning.CANNON_SELF_SAFE_RADIUS_U
        var chosen: CannonEntity? = null
        var bestDistSq = Float.POSITIVE_INFINITY

        for (i in state.cannons.indices) {
            val c = state.cannons[i]
            if (!c.isReadyToFire()) continue
            val dx = targetX - c.centerX
            val dy = targetY - c.centerY
            val distSq = dx * dx + dy * dy
            if (distSq < minSafeDistSq) continue
            if (distSq < bestDistSq) {
                bestDistSq = distSq
                chosen = c
            }
        }
        val cannon = chosen ?: return false

        val dx = targetX - cannon.centerX
        val dy = targetY - cannon.centerY
        val dist = hypot(dx, dy).coerceAtLeast(1f)

        val duration = computePlayerFlightDuration(dist)
        val apex = computeApexHeight(dist)

        val launched = acquireAndLaunchShell(
            state = state,
            side = Side.PLAYER,
            sourceCannonId = cannon.id,
            startX = cannon.centerX,
            startY = cannon.centerY,
            targetX = targetX,
            targetY = targetY,
            duration = duration,
            apexHeight = apex,
            damage = Tuning.SHELL_PLAYER_DIRECT_DAMAGE,
            splashRadius = Tuning.SHELL_SPLASH_RADIUS,
            leavesCrater = false,
            isSiegeBomb = false,
            targetWallCol = -1,
            targetWallRow = -1,
        )
        if (!launched) return false
        cannon.aimAngleRad = atan2(dy, dx)
        cannon.reloadRemaining = Tuning.CANNON_RELOAD_SECONDS
        cannon.recoilTimer = Tuning.CANNON_RECOIL_SECONDS
        cannon.readyFlashTimer = 0f
        cannon.activeShellCount = 1
        state.audioCues.add(SimAudioCue(SimAudioEvent.CANNON_FIRE, Side.PLAYER, cannon.centerX))
        state.vfxEvents.add(
            VfxEvent(
                kind = VfxKind.MUZZLE_FLASH,
                x = cannon.centerX,
                y = cannon.centerY,
                radius = 18f,
                colorHex = Tuning.ARC_AMBER_HEX,
            ),
        )
        return true
    }

    /**
     * Launches an enemy naval shell or Ironclad Mortar Barge Siege Bomb toward `(targetCol, targetRow)`.
     */
    fun fireEnemyShell(
        state: HarborState,
        startX: Float,
        startY: Float,
        targetCol: Int,
        targetRow: Int,
        leavesCrater: Boolean,
        isSiegeBomb: Boolean,
    ): Boolean {
        val targetX = state.grid.colToCenterX(targetCol)
        val targetY = state.grid.rowToCenterY(targetRow)
        val dist = hypot(targetX - startX, targetY - startY).coerceAtLeast(1f)
        val duration = if (isSiegeBomb) {
            Tuning.SIEGE_BOMB_FLIGHT_SECONDS
        } else {
            val t = (dist / Tuning.PLAYFIELD_WIDTH).coerceIn(0f, 1f)
            Tuning.ENEMY_SHELL_FLIGHT_MIN + (Tuning.ENEMY_SHELL_FLIGHT_MAX - Tuning.ENEMY_SHELL_FLIGHT_MIN) * t
        }
        val apex = if (isSiegeBomb) Tuning.SHELL_ARC_APEX_MAX else computeApexHeight(dist)

        val launched = acquireAndLaunchShell(
            state = state,
            side = Side.ENEMY,
            sourceCannonId = -1,
            startX = startX,
            startY = startY,
            targetX = targetX,
            targetY = targetY,
            duration = duration,
            apexHeight = apex,
            damage = 1.0f,
            splashRadius = Tuning.TILE_SIZE * 0.5f,
            leavesCrater = leavesCrater,
            isSiegeBomb = isSiegeBomb,
            targetWallCol = targetCol,
            targetWallRow = targetRow,
        )
        if (launched) {
            val cue = if (isSiegeBomb) SimAudioEvent.MORTAR_FIRE else SimAudioEvent.CANNON_FIRE
            state.audioCues.add(SimAudioCue(cue, Side.ENEMY, startX))
        }
        return launched
    }

    /**
     * Advances all active shells by [dt] and resolves any impacts that land this tick.
     */
    fun step(
        state: HarborState,
        enclosureSystem: HarborEnclosureSystem,
        dt: Float,
    ) {
        val pool = state.shellPool
        for (i in pool.indices) {
            val shell = pool[i]
            if (!shell.active) continue

            shell.elapsed += dt
            val u = (shell.elapsed / shell.duration).coerceIn(0f, 1f)
            shell.x = shell.startX + (shell.targetX - shell.startX) * u
            shell.y = shell.startY + (shell.targetY - shell.startY) * u
            shell.z = 4f * shell.apexHeight * u * (1f - u)

            if (shell.elapsed >= shell.duration) {
                if (shell.side == Side.PLAYER) {
                    resolvePlayerImpact(state, shell)
                } else {
                    resolveEnemyImpact(state, enclosureSystem, shell)
                }
                shell.reset()
            }
        }
    }

    private fun resolvePlayerImpact(state: HarborState, shell: ShellEntity) {
        if (shell.sourceCannonId >= 0) {
            for (i in state.cannons.indices) {
                val c = state.cannons[i]
                if (c.id == shell.sourceCannonId) {
                    c.activeShellCount = (c.activeShellCount - 1).coerceAtLeast(0)
                    break
                }
            }
        }

        val tx = shell.targetX
        val ty = shell.targetY
        val splashScale = Tuning.SHELL_PLAYER_SPLASH_DAMAGE / Tuning.SHELL_PLAYER_DIRECT_DAMAGE
        var hitAnyEnemy = false

        // 1. Check ships (direct hit vs splash).
        for (i in state.ships.indices) {
            val ship = state.ships[i]
            if (!ship.alive) continue
            val dist = distPointToAabb(tx, ty, ship.x, ship.y, ship.width * 0.5f, ship.height * 0.5f)
            if (dist <= shell.splashRadius) {
                val dmg = if (dist <= Tuning.SHELL_DIRECT_HIT_RADIUS) {
                    shell.damage
                } else {
                    shell.damage * splashScale
                }
                applyShipDamage(state, ship, dmg)
                hitAnyEnemy = true
            }
        }

        // 2. Check inland Shore Sappers (36u splash kills cleanly).
        for (i in state.sappers.indices) {
            val sapper = state.sappers[i]
            if (!sapper.alive) continue
            val dist = hypot(sapper.x - tx, sapper.y - ty)
            if (dist <= shell.splashRadius) {
                sapper.hp -= shell.damage
                hitAnyEnemy = true
                if (sapper.hp <= 0f) {
                    sapper.alive = false
                    state.sappersKilledTotal++
                    state.score += Tuning.scaledScore(Tuning.SAPPER_SCORE, state.mapIndex)
                    state.vfxEvents.add(
                        VfxEvent(VfxKind.SHIP_SUNK, sapper.x, sapper.y, 24f, Tuning.RIVAL_FACTION_HEX),
                    )
                }
            }
        }

        // 3. Impact audio & VFX (water splash vs land impact).
        val col = state.grid.worldToCol(tx).coerceIn(0, state.grid.cols - 1)
        val row = state.grid.worldToRow(ty).coerceIn(0, state.grid.rows - 1)
        val isWater = state.grid.cell(col, row).isWater
        val vfxKind = if (isWater) VfxKind.SHELL_SPLASH_WATER else VfxKind.SHELL_IMPACT_LAND
        state.vfxEvents.add(
            VfxEvent(
                kind = vfxKind,
                x = tx,
                y = ty,
                radius = shell.splashRadius,
                colorHex = Tuning.SKY_TOP_HEX,
            ),
        )
        if (hitAnyEnemy) {
            state.audioCues.add(SimAudioCue(SimAudioEvent.SHELL_IMPACT, Side.PLAYER, tx))
        }
    }

    private fun applyShipDamage(state: HarborState, ship: ShipEntity, damage: Float) {
        if (!ship.alive) return
        ship.hp -= damage
        ship.hitFlashTimer = 0.16f
        if (ship.hp <= 0f) {
            ship.alive = false
            state.shipsSunkTotal++
            state.score += Tuning.scaledScore(ship.kind.scoreValue, state.mapIndex)
            applyShipSinkFeedback(state, ship)
            state.audioCues.add(SimAudioCue(SimAudioEvent.SHIELD_BREAK, Side.PLAYER, ship.x))
            state.vfxEvents.add(
                VfxEvent(VfxKind.SHIP_SUNK, ship.x, ship.y, ship.width * 0.55f, Tuning.RIVAL_FACTION_HEX),
            )
            if (ship.kind == ShipKind.IRONCLAD_MORTAR_BARGE) {
                tryAwardCombatBrassWall(state, ship.x, ship.y)
            }
            if (ship.kind == ShipKind.POWDER_FIRE_SHIP && !ship.beached) {
                detonatePowderChain(state, ship.x, ship.y)
            }
        }
    }

    private fun applyShipSinkFeedback(state: HarborState, ship: ShipEntity) {
        when (ship.kind) {
            ShipKind.IRONCLAD_MORTAR_BARGE -> {
                state.hitstopTimer = maxOf(state.hitstopTimer, Tuning.HITSTOP_HEAVY_SINK_SECONDS)
                state.screenShake = maxOf(state.screenShake, Tuning.SHAKE_IRONCLAD_SINK)
            }
            ShipKind.BRASS_BRIGANTINE -> {
                state.hitstopTimer = maxOf(state.hitstopTimer, Tuning.HITSTOP_SHIP_SINK_SECONDS)
                state.screenShake = maxOf(state.screenShake, Tuning.SHAKE_BRIG_SINK)
            }
            else -> {
                state.screenShake = maxOf(state.screenShake, Tuning.SHAKE_SLOOP_SINK)
            }
        }
    }

    private fun tryAwardCombatBrassWall(state: HarborState, x: Float, y: Float) {
        if (state.wave < Tuning.BRASS_REWARD_MIN_WAVE) return
        if (state.combatBrassAwardedThisWave) return
        if (state.earnedBrassWallCharges >= Tuning.MAX_EARNED_BRASS_CHARGES) return
        state.combatBrassAwardedThisWave = true
        state.earnedBrassWallCharges++
        state.brassWallsEarnedTotal++
        state.audioCues.add(SimAudioCue(SimAudioEvent.BRASS_REWARD_EARNED, Side.PLAYER, x))
        state.vfxEvents.add(
            VfxEvent(VfxKind.COURTYARD_SEALED, x, y, 52f, Tuning.BRASS_ACCENT_HEX),
        )
    }

    /**
     * Detonates a `96u` Powder-Chain explosion when a Powder Fire-Ship is sunk at sea, dealing
     * `2.0f` damage to nearby ships (chain-detonating additional Fire-Ships iteratively).
     */
    fun detonatePowderChain(state: HarborState, originX: Float, originY: Float) {
        var qHead = 0
        var qTail = 0
        chainQueueX[qTail] = originX
        chainQueueY[qTail] = originY
        qTail++

        while (qHead < qTail) {
            val cx = chainQueueX[qHead]
            val cy = chainQueueY[qHead]
            qHead++

            state.powderChainsTriggered++
            state.score += Tuning.scaledScore(Tuning.SCORE_POWDER_CHAIN_BONUS, state.mapIndex)
            state.hitstopTimer = maxOf(state.hitstopTimer, Tuning.HITSTOP_HEAVY_SINK_SECONDS)
            state.screenShake = maxOf(state.screenShake, Tuning.SHAKE_POWDER_CHAIN)
            tryAwardCombatBrassWall(state, cx, cy)

            state.audioCues.add(SimAudioCue(SimAudioEvent.SALVO_HORN, Side.PLAYER, cx))
            state.vfxEvents.add(
                VfxEvent(
                    kind = VfxKind.POWDER_CHAIN_BLAST,
                    x = cx,
                    y = cy,
                    radius = Tuning.POWDER_CHAIN_RADIUS,
                    colorHex = Tuning.ARC_AMBER_HEX,
                ),
            )

            for (i in state.ships.indices) {
                val other = state.ships[i]
                if (!other.alive) continue
                val dist = distPointToAabb(cx, cy, other.x, other.y, other.width * 0.5f, other.height * 0.5f)
                if (dist <= Tuning.POWDER_CHAIN_RADIUS) {
                    other.hp -= Tuning.POWDER_CHAIN_DAMAGE
                    other.hitFlashTimer = 0.22f
                    if (other.hp <= 0f) {
                        other.alive = false
                        state.shipsSunkTotal++
                        state.score += Tuning.scaledScore(other.kind.scoreValue, state.mapIndex)
                        state.vfxEvents.add(
                            VfxEvent(VfxKind.SHIP_SUNK, other.x, other.y, other.width * 0.55f, Tuning.RIVAL_FACTION_HEX),
                        )
                        if (other.kind == ShipKind.IRONCLAD_MORTAR_BARGE) {
                            tryAwardCombatBrassWall(state, other.x, other.y)
                        }
                        if (other.kind == ShipKind.POWDER_FIRE_SHIP && !other.beached && qTail < chainQueueX.size) {
                            chainQueueX[qTail] = other.x
                            chainQueueY[qTail] = other.y
                            qTail++
                        }
                    }
                }
            }

            for (i in state.sappers.indices) {
                val sapper = state.sappers[i]
                if (!sapper.alive) continue
                if (hypot(sapper.x - cx, sapper.y - cy) <= Tuning.POWDER_CHAIN_RADIUS) {
                    sapper.alive = false
                    state.sappersKilledTotal++
                    state.score += Tuning.scaledScore(Tuning.SAPPER_SCORE, state.mapIndex)
                }
            }
        }
    }

    private fun resolveEnemyImpact(
        state: HarborState,
        enclosureSystem: HarborEnclosureSystem,
        shell: ShellEntity,
    ) {
        val col = if (shell.targetWallCol >= 0) {
            shell.targetWallCol
        } else {
            state.grid.worldToCol(shell.targetX)
        }
        val row = if (shell.targetWallRow >= 0) {
            shell.targetWallRow
        } else {
            state.grid.worldToRow(shell.targetY)
        }
        val cell = state.grid.cellOrNull(col, row) ?: return
        val cx = state.grid.colToCenterX(col)
        val cy = state.grid.rowToCenterY(row)

        if (cell.hasIntactWall) {
            cell.wallHp--
            if (cell.wallHp > 0) {
                cell.wallMaterial = WallMaterial.TIMBER_1HP
                state.audioCues.add(SimAudioCue(SimAudioEvent.SHIELD_BLOCK, Side.ENEMY, cx))
                state.vfxEvents.add(
                    VfxEvent(VfxKind.WALL_DAMAGED, cx, cy, 22f, Tuning.BRASS_ACCENT_HEX),
                )
            } else {
                cell.clearWall()
                enclosureSystem.updateWallMasks(state.grid)
                state.hitstopTimer = maxOf(state.hitstopTimer, Tuning.HITSTOP_BREACH_SECONDS)
                state.screenShake = maxOf(state.screenShake, Tuning.SHAKE_WALL_BREACH)
                state.audioCues.add(SimAudioCue(SimAudioEvent.BREACH_ALARM, Side.ENEMY, cx))
                state.vfxEvents.add(
                    VfxEvent(VfxKind.WALL_BREACHED, cx, cy, 26f, Tuning.RIVAL_FACTION_HEX),
                )
            }
        } else {
            state.audioCues.add(SimAudioCue(SimAudioEvent.SHELL_IMPACT, Side.ENEMY, cx))
            state.vfxEvents.add(
                VfxEvent(
                    kind = if (cell.isWater) VfxKind.SHELL_SPLASH_WATER else VfxKind.SHELL_IMPACT_LAND,
                    x = cx,
                    y = cy,
                    radius = 20f,
                    colorHex = Tuning.RIVAL_FACTION_HEX,
                ),
            )
        }

        // Ironclad Mortar Barge Siege Bomb leaves a Scorch Crater on breached/open inland tiles
        // (never on the 8-way cliff rim bordering water or wedged against un-enclosed Keep masonry,
        // preventing unsealable geometric pinch RNG while keeping fair detour craters on walls).
        if (shell.leavesCrater &&
            cell.isLand &&
            !cell.hasIntactWall &&
            cell.keepId < 0 &&
            cell.cannonId < 0 &&
            !isCraterPinchTile(state, col, row)
        ) {
            cell.craterWavesRemaining = Tuning.CRATER_DURATION_WAVES
        }
    }

    private fun isCraterPinchTile(state: HarborState, col: Int, row: Int): Boolean {
        val grid = state.grid
        for (dr in -1..1) {
            for (dc in -1..1) {
                if (dc == 0 && dr == 0) continue
                val neighbor = grid.cellOrNull(col + dc, row + dr) ?: continue
                if (neighbor.isWater) return true
                if (neighbor.keepId >= 0) {
                    val keep = findKeepById(state, neighbor.keepId)
                    if (keep != null && !keep.isEnclosed) return true
                }
            }
        }
        return false
    }

    private fun findKeepById(state: HarborState, keepId: Int): KeepEntity? {
        for (i in state.keeps.indices) {
            val k = state.keeps[i]
            if (k.id == keepId) return k
        }
        return null
    }

    private fun acquireAndLaunchShell(
        state: HarborState,
        side: Side,
        sourceCannonId: Int,
        startX: Float,
        startY: Float,
        targetX: Float,
        targetY: Float,
        duration: Float,
        apexHeight: Float,
        damage: Float,
        splashRadius: Float,
        leavesCrater: Boolean,
        isSiegeBomb: Boolean,
        targetWallCol: Int,
        targetWallRow: Int,
    ): Boolean {
        val pool = state.shellPool
        var slot: ShellEntity? = null
        for (i in pool.indices) {
            if (!pool[i].active) {
                slot = pool[i]
                break
            }
        }
        val shell = slot ?: return false
        shell.reset()
        shell.active = true
        shell.id = nextShellId++
        shell.side = side
        shell.sourceCannonId = sourceCannonId
        shell.startX = startX
        shell.startY = startY
        shell.targetX = targetX
        shell.targetY = targetY
        shell.x = startX
        shell.y = startY
        shell.z = 0f
        shell.elapsed = 0f
        shell.duration = duration.coerceAtLeast(0.05f)
        shell.apexHeight = apexHeight
        shell.damage = damage
        shell.splashRadius = splashRadius
        shell.leavesCrater = leavesCrater
        shell.isSiegeBomb = isSiegeBomb
        shell.targetWallCol = targetWallCol
        shell.targetWallRow = targetWallRow
        return true
    }

    companion object {
        fun computePlayerFlightDuration(distance: Float): Float {
            val norm = (distance / Tuning.PLAYFIELD_WIDTH).coerceIn(0f, 1f)
            return Tuning.SHELL_FLIGHT_MIN + (Tuning.SHELL_FLIGHT_MAX - Tuning.SHELL_FLIGHT_MIN) * norm
        }

        fun computeApexHeight(distance: Float): Float {
            val norm = (distance / 640f).coerceIn(0f, 1f)
            return Tuning.SHELL_ARC_APEX_MIN + (Tuning.SHELL_ARC_APEX_MAX - Tuning.SHELL_ARC_APEX_MIN) * norm
        }

        /**
         * Zero-allocation 2.5D parabolic arc sampler writing `[x, y, z]` into [outXyz] (size >= 3).
         */
        fun sampleArcPoint(
            startX: Float,
            startY: Float,
            targetX: Float,
            targetY: Float,
            apexHeight: Float,
            u: Float,
            outXyz: FloatArray,
        ) {
            val clamped = u.coerceIn(0f, 1f)
            outXyz[0] = startX + (targetX - startX) * clamped
            outXyz[1] = startY + (targetY - startY) * clamped
            outXyz[2] = 4f * apexHeight * clamped * (1f - clamped)
        }

        fun distPointToAabb(
            px: Float,
            py: Float,
            cx: Float,
            cy: Float,
            halfW: Float,
            halfH: Float,
        ): Float {
            val dx = (kotlin.math.abs(px - cx) - halfW).coerceAtLeast(0f)
            val dy = (kotlin.math.abs(py - cy) - halfH).coerceAtLeast(0f)
            return hypot(dx, dy)
        }
    }
}
