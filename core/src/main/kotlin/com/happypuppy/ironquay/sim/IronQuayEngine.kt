package com.happypuppy.ironquay.sim

import kotlin.math.roundToInt

/**
 * Pure-Kotlin fixed-timestep (`60 Hz`, `dt <= 0.05f`, max `4` substeps) simulation engine for
 * **Iron Quay**.
 *
 * Implements the strict timed 3-phase arcade loop (`5` escalating naval waves):
 * `SELECT_KEEP -> ARM (12s manual cannon placement) -> BATTLE -> REPAIR (20s -> 14s) -> ARM ...`
 *
 * Locked gameplay invariants:
 * - Zero auto-deploy cannons: player manually places all `3` starter cannons during the opening
 *   `12s` [HarborPhase.ARM] phase and manually places earned bonus cannons each round. Unplaced
 *   cannons when the `ARM` timer expires are forfeited.
 * - `1-HP` breachable starter walls and repair pieces (`TIMBER_1HP`) so enemy ships genuinely
 *   threaten enclosures.
 * - Zero free `PATCH` charge and zero auto-solving Smart-Snap repositioning.
 * - Strict cardinal airtight enclosure via 8-way outside BFS (diagonal wall corners leak).
 * - Active cannons stay operational throughout [HarborPhase.BATTLE] (zero mid-Battle lockout).
 * - `0` enclosed Keeps at the end of [HarborPhase.REPAIR] ends the run (`OVERRUN`).
 *
 * Zero `android.*` or `com.badlogic.gdx.*` imports.
 */
class IronQuayEngine(
    seed: Long = SimRng.DEFAULT_SEED,
) {
    val state: HarborState = HarborState()
    val enclosureSystem: HarborEnclosureSystem = HarborEnclosureSystem()
    val rng: SimRng = SimRng(seed)
    val polyominoBag: PolyominoBag = PolyominoBag(rng)
    val ballistics: HarborBallistics = HarborBallistics()
    val fleetSystem: NavalFleetSystem = NavalFleetSystem(rng)

    private var accumulator: Float = 0f
    private var nextCannonId: Int = 1
    private var waveClearSettleTimer: Float = 0f
    private var cachedGhostCol: Int = Int.MIN_VALUE
    private var cachedGhostRow: Int = Int.MIN_VALUE
    private var cachedGhostPiece: PolyominoPiece? = null

    // Pre-allocated GridCoord lookup pool so listValidCannonPads() is 100% allocation-free.
    private val gridCoordsPool = Array(Tuning.GRID_CELL_COUNT) { idx ->
        GridCoord(col = idx % Tuning.GRID_COLS, row = idx / Tuning.GRID_COLS)
    }
    private val validPadsScratch: MutableList<GridCoord> = ArrayList(64)

    /**
     * Starts a fresh 5-wave match on map [mapIndex] with deterministic [seed].
     * When advancing through the 3-harbor campaign, callers pass carried cumulative totals so
     * [HarborState.levelStartScore] captures the retry checkpoint for this level.
     * Leaves the engine in [HarborPhase.SELECT_KEEP] waiting for [selectHomeKeep].
     */
    fun startMatch(
        mapIndex: Int = 0,
        seed: Long = SimRng.DEFAULT_SEED,
        carryScore: Int = 0,
        carryShipsSunk: Int = 0,
        carrySappersKilled: Int = 0,
        carryPowderChains: Int = 0,
    ) {
        val mapSpec = HarborMapCatalog.mapAt(mapIndex)
        rng.reset(seed)
        polyominoBag.reset()
        ballistics.reset()
        fleetSystem.reset()
        ballistics.clearAllShells(state)

        accumulator = 0f
        nextCannonId = 1
        waveClearSettleTimer = 0f
        invalidateGhostCache()

        state.mapIndex = mapSpec.index
        state.mapId = mapSpec.id
        state.mapName = mapSpec.displayName
        state.phase = HarborPhase.SELECT_KEEP
        state.phaseBeforePause = HarborPhase.SELECT_KEEP
        state.wave = 1
        state.totalWaves = Tuning.TOTAL_WAVES
        state.phaseTimer = 0f
        state.phaseDuration = 0f
        state.elapsedMatchSeconds = 0f
        state.levelStartScore = carryScore.coerceAtLeast(0)
        state.score = state.levelStartScore

        state.selectedHomeKeepId = -1
        state.enclosedKeepCount = 0
        state.enclosedTileCount = 0
        state.pendingCannonsToPlace = 0
        state.hasOpenCannonPad = false
        state.earnedBrassWallCharges = 0
        state.combatBrassAwardedThisWave = false
        state.skipCooldown = 0f
        state.lastUrgencyTickSecond = -1
        state.activePiece = null
        state.ghostPlacement = null
        state.hitstopTimer = 0f
        state.screenShake = 0f
        state.courtyardSealFlashTimer = 0f
        state.shipsSunkTotal = carryShipsSunk.coerceAtLeast(0)
        state.sappersKilledTotal = carrySappersKilled.coerceAtLeast(0)
        state.powderChainsTriggered = carryPowderChains.coerceAtLeast(0)
        state.wallsPlacedTotal = 0
        state.brassWallsEarnedTotal = 0
        state.brassWallsPlacedTotal = 0

        state.cannons.clear()
        state.ships.clear()
        state.sappers.clear()
        state.breachHints.clear()
        state.audioCues.clear()
        state.vfxEvents.clear()

        HarborMapCatalog.applyMapToGrid(
            spec = mapSpec,
            grid = state.grid,
            keepsOut = state.keeps,
        )
        enclosureSystem.updateWallMasks(state.grid)
        refreshEnclosures(computeBreachHints = false)
        state.audioCues.add(SimAudioCue(SimAudioEvent.MATCH_READY, Side.PLAYER, Tuning.PLAYFIELD_WIDTH * 0.5f))
    }

    /**
     * Chooses one of the 3 staggered Keeps as Home Keep, stamps its `6x6` `1-HP` starter wall ring,
     * and enters the `12s` [HarborPhase.ARM] phase with `3` starter cannons to place manually.
     * Never auto-deploys cannons.
     */
    fun selectHomeKeep(keepId: Int): Boolean {
        if (state.phase != HarborPhase.SELECT_KEEP) return false
        val keep = state.keeps.firstOrNull { it.id == keepId } ?: return false

        keep.isHomeKeep = true
        state.selectedHomeKeepId = keep.id

        HarborMapCatalog.stampStarterWallRing(state.grid, keep.spec, WallMaterial.TIMBER_1HP)
        enclosureSystem.updateWallMasks(state.grid)
        refreshEnclosures(computeBreachHints = false)
        state.audioCues.add(SimAudioCue(SimAudioEvent.WALL_ENCLOSED, Side.PLAYER, keep.centerX))
        state.vfxEvents.add(
            VfxEvent(VfxKind.COURTYARD_SEALED, keep.centerX, keep.centerY, 96f, Tuning.COURTYARD_SEAL_FLASH_HEX),
        )
        state.courtyardSealFlashTimer = Tuning.COURTYARD_SEAL_FLASH_SECONDS

        state.pendingCannonsToPlace = Tuning.STARTER_CANNON_COUNT
        enterArmPhase()
        return true
    }

    fun pause() {
        val p = state.phase
        if (p == HarborPhase.TITLE || p == HarborPhase.PAUSED || p == HarborPhase.VICTORY || p == HarborPhase.OVERRUN) {
            return
        }
        state.phaseBeforePause = p
        state.phase = HarborPhase.PAUSED
    }

    fun resume() {
        if (state.phase == HarborPhase.PAUSED) {
            state.phase = state.phaseBeforePause
        }
    }

    /**
     * Variable-dt frame entry point using fixed `60 Hz` substeps (`dt <= 0.05f`, max `4` substeps).
     */
    fun step(rawDt: Float) {
        if (rawDt <= 0f || !rawDt.isFinite()) return
        val clamped = rawDt.coerceAtMost(Tuning.MAX_DT)
        accumulator += clamped
        var substeps = 0
        while (accumulator >= Tuning.FIXED_TIMESTEP && substeps < Tuning.MAX_SUBSTEPS) {
            fixedStep(Tuning.FIXED_TIMESTEP)
            accumulator -= Tuning.FIXED_TIMESTEP
            substeps++
        }
        if (substeps == Tuning.MAX_SUBSTEPS && accumulator > Tuning.FIXED_TIMESTEP) {
            accumulator = 0f
        }
    }

    /**
     * Executes a single deterministic simulation tick of length [dt] (default `1/60s`).
     */
    fun fixedStep(dt: Float = Tuning.FIXED_TIMESTEP) {
        if (state.screenShake > 0f) {
            state.screenShake = (state.screenShake - Tuning.SCREEN_SHAKE_DECAY * dt).coerceAtLeast(0f)
        }
        if (state.courtyardSealFlashTimer > 0f) {
            state.courtyardSealFlashTimer = (state.courtyardSealFlashTimer - dt).coerceAtLeast(0f)
        }

        when (state.phase) {
            HarborPhase.TITLE,
            HarborPhase.SELECT_KEEP,
            HarborPhase.PAUSED,
            HarborPhase.VICTORY,
            HarborPhase.OVERRUN,
            -> return

            HarborPhase.ARM -> stepArmPhase(dt)
            HarborPhase.BATTLE -> stepBattlePhase(dt)
            HarborPhase.REPAIR -> stepRepairPhase(dt)
        }
    }

    // --- Battle controls ---

    fun fireAt(playfieldX: Float, playfieldY: Float): Boolean {
        if (state.phase != HarborPhase.BATTLE) return false
        return ballistics.firePlayerCannon(state, playfieldX, playfieldY)
    }

    // --- Repair controls ---

    fun moveGhostToCell(col: Int, row: Int) {
        val clampedCol = col.coerceIn(0, state.grid.cols - 1)
        val clampedRow = row.coerceIn(0, state.grid.rows - 1)
        state.ghostCursorCol = clampedCol.toFloat()
        state.ghostCursorRow = clampedRow.toFloat()
        updateGhostPlacement(clampedCol, clampedRow)
    }

    fun moveGhostToFractional(colF: Float, rowF: Float) {
        val clampedColF = colF.coerceIn(0f, (state.grid.cols - 1).toFloat())
        val clampedRowF = rowF.coerceIn(0f, (state.grid.rows - 1).toFloat())
        state.ghostCursorCol = clampedColF
        state.ghostCursorRow = clampedRowF
        updateGhostPlacement(
            rawCol = clampedColF.roundToInt().coerceIn(0, state.grid.cols - 1),
            rawRow = clampedRowF.roundToInt().coerceIn(0, state.grid.rows - 1),
        )
    }

    fun rotateGhostCw(): Boolean {
        if (state.phase != HarborPhase.REPAIR) return false
        val piece = state.activePiece ?: return false
        state.activePiece = piece.rotatedCw()
        updateGhostPlacement(
            rawCol = state.ghostCursorCol.roundToInt().coerceIn(0, state.grid.cols - 1),
            rawRow = state.ghostCursorRow.roundToInt().coerceIn(0, state.grid.rows - 1),
        )
        return true
    }

    fun placeCurrentPiece(): Boolean {
        if (state.phase != HarborPhase.REPAIR) return false
        val ghost = state.ghostPlacement ?: return false
        if (!ghost.isValid) return false

        val piece = ghost.piece
        val offsets = PolyominoBag.cellsFor(piece)
        for (i in offsets.indices) {
            val c = ghost.anchorCol + offsets[i].col
            val r = ghost.anchorRow + offsets[i].row
            state.grid.cell(c, r).placeWall(piece.material)
        }
        state.wallsPlacedTotal += offsets.size
        if (piece.material == WallMaterial.BRASS_2HP) {
            state.earnedBrassWallCharges = (state.earnedBrassWallCharges - 1).coerceAtLeast(0)
            state.brassWallsPlacedTotal++
        }

        val anchorWorldX = state.grid.colToCenterX(ghost.anchorCol.coerceIn(0, state.grid.cols - 1))
        state.audioCues.add(SimAudioCue(SimAudioEvent.WALL_PLACE, Side.PLAYER, anchorWorldX))

        val prevEnclosedTiles = state.enclosedTileCount
        enclosureSystem.updateWallMasks(state.grid)
        refreshEnclosures(computeBreachHints = true)
        val sealedAnyKeep = checkNewlyEnclosedKeeps()
        if (!sealedAnyKeep && state.enclosedTileCount > prevEnclosedTiles) {
            state.courtyardSealFlashTimer = maxOf(state.courtyardSealFlashTimer, Tuning.COURTYARD_EXPAND_FLASH_SECONDS)
            state.audioCues.add(SimAudioCue(SimAudioEvent.COURTYARD_EXPANDED, Side.PLAYER, anchorWorldX))
        }

        state.activePiece = drawNextRepairPiece()
        invalidateGhostCache()

        val nextCol = state.ghostCursorCol.roundToInt().coerceIn(0, state.grid.cols - 1)
        val nextRow = state.ghostCursorRow.roundToInt().coerceIn(0, state.grid.rows - 1)
        updateGhostPlacement(nextCol, nextRow)
        return true
    }

    /**
     * `SKIP` action (`1.0s` cooldown): discards the active bag piece and draws the next one
     * (preserving any earned `2-HP` Brass Wall charge for the newly drawn shape).
     */
    fun skipCurrentPiece(): Boolean {
        if (state.phase != HarborPhase.REPAIR) return false
        if (state.skipCooldown > 0f) return false

        state.activePiece = drawNextRepairPiece()
        invalidateGhostCache()
        state.skipCooldown = Tuning.SKIP_COOLDOWN_SECONDS
        state.audioCues.add(SimAudioCue(SimAudioEvent.WALL_SCRAP, Side.PLAYER, Tuning.PLAYFIELD_WIDTH * 0.35f))
        updateGhostPlacement(
            rawCol = state.ghostCursorCol.roundToInt().coerceIn(0, state.grid.cols - 1),
            rawRow = state.ghostCursorRow.roundToInt().coerceIn(0, state.grid.rows - 1),
        )
        return true
    }

    /**
     * Manually places a `2x2` Brass Cannon with bottom-left at `(col, row)` inside an enclosed
     * Live Castle during [HarborPhase.ARM]. Transitions to [HarborPhase.BATTLE] once all pending
     * cannons have been placed or no valid pads remain in any enclosed courtyard.
     */
    fun placeCannonAt(col: Int, row: Int): Boolean {
        if (state.phase != HarborPhase.ARM || state.pendingCannonsToPlace <= 0) return false
        if (state.aliveCannonCount() >= Tuning.MAX_CANNONS) return false
        if (!canPlaceCannonAt(col, row)) return false

        val cannon = stampCannonEntity(col, row)
        state.pendingCannonsToPlace--
        state.hasOpenCannonPad = hasAnyValidCannonPad()
        state.audioCues.add(SimAudioCue(SimAudioEvent.WALL_PLACE, Side.PLAYER, cannon.centerX))

        if (state.pendingCannonsToPlace <= 0 || !state.hasOpenCannonPad) {
            state.pendingCannonsToPlace = 0
            enterBattlePhase()
        }
        return true
    }

    fun canPlaceCannonAt(col: Int, row: Int): Boolean {
        val grid = state.grid
        for (dc in 0 until Tuning.CANNON_SIZE_TILES) {
            for (dr in 0 until Tuning.CANNON_SIZE_TILES) {
                val cell = grid.cellOrNull(col + dc, row + dr) ?: return false
                if (!cell.isFreeForCannon()) return false
            }
        }
        return true
    }

    fun listValidCannonPads(out: MutableList<GridCoord>) {
        out.clear()
        val maxCol = state.grid.cols - Tuning.CANNON_SIZE_TILES
        val maxRow = state.grid.rows - Tuning.CANNON_SIZE_TILES
        for (r in 0..maxRow) {
            for (c in 0..maxCol) {
                if (canPlaceCannonAt(c, r)) {
                    out.add(gridCoordsPool[state.grid.index(c, r)])
                }
            }
        }
    }

    /**
     * Lists non-stranding `2x2` cannon pads (reusing [gridCoordsPool], zero allocations) so tight
     * `4x4` starter courtyards highlight and snap to corner pads that still leave room for all
     * remaining [HarborState.pendingCannonsToPlace]. Falls back to all valid pads if none can fit
     * every remaining cannon.
     */
    fun listRecommendedCannonPads(out: MutableList<GridCoord>) {
        listValidCannonPads(validPadsScratch)
        out.clear()
        val neededAfter = (state.pendingCannonsToPlace - 1).coerceAtLeast(0)
        if (neededAfter == 0 || validPadsScratch.size <= 1) {
            for (i in validPadsScratch.indices) {
                out.add(validPadsScratch[i])
            }
            return
        }
        for (i in validPadsScratch.indices) {
            val cand = validPadsScratch[i]
            if (canFitRemainingPadsAfter(validPadsScratch, cand.col, cand.row, neededAfter)) {
                out.add(cand)
            }
        }
        if (out.isEmpty()) {
            for (i in validPadsScratch.indices) {
                out.add(validPadsScratch[i])
            }
        }
    }

    /**
     * Returns true if placing a `2x2` cannon at `(pickCol, pickRow)` still leaves at least
     * [neededAfter] mutually non-overlapping valid `2x2` pads among [allValidPads].
     */
    private fun canFitRemainingPadsAfter(
        allValidPads: List<GridCoord>,
        pickCol: Int,
        pickRow: Int,
        neededAfter: Int,
    ): Boolean {
        if (neededAfter <= 0) return true
        // Fast path for neededAfter == 1: any single non-overlapping pad suffices.
        if (neededAfter == 1) {
            for (i in allValidPads.indices) {
                val p = allValidPads[i]
                if (padsDisjoint(pickCol, pickRow, p.col, p.row)) return true
            }
            return false
        }
        // For neededAfter >= 2 (e.g., Wave 1 starter 3 cannons): check if there exists a disjoint
        // pair (or neededAfter mutually disjoint pads via deterministic greedy scan).
        for (i in allValidPads.indices) {
            val p1 = allValidPads[i]
            if (!padsDisjoint(pickCol, pickRow, p1.col, p1.row)) continue
            for (j in (i + 1) until allValidPads.size) {
                val p2 = allValidPads[j]
                if (!padsDisjoint(pickCol, pickRow, p2.col, p2.row)) continue
                if (padsDisjoint(p1.col, p1.row, p2.col, p2.row)) {
                    if (neededAfter == 2) return true
                    // For >= 3 remaining cannons (multi-Keep ARM), verify greedy count >= neededAfter.
                    var found = 2
                    for (k in (j + 1) until allValidPads.size) {
                        val pk = allValidPads[k]
                        if (padsDisjoint(pickCol, pickRow, pk.col, pk.row) &&
                            padsDisjoint(p1.col, p1.row, pk.col, pk.row) &&
                            padsDisjoint(p2.col, p2.row, pk.col, pk.row)
                        ) {
                            found++
                            if (found >= neededAfter) return true
                        }
                    }
                }
            }
        }
        return false
    }

    private fun padsDisjoint(c1: Int, r1: Int, c2: Int, r2: Int): Boolean =
        kotlin.math.abs(c1 - c2) >= Tuning.CANNON_SIZE_TILES ||
            kotlin.math.abs(r1 - r2) >= Tuning.CANNON_SIZE_TILES

    // --- Internal phase state machine ---

    private fun enterArmPhase() {
        state.phase = HarborPhase.ARM
        state.phaseDuration = Tuning.ARM_SECONDS
        state.phaseTimer = Tuning.ARM_SECONDS
        state.lastUrgencyTickSecond = -1
        state.activePiece = null
        state.ghostPlacement = null
        invalidateGhostCache()
        state.hasOpenCannonPad = hasAnyValidCannonPad()
        state.audioCues.add(SimAudioCue(SimAudioEvent.PHASE_ARM, Side.PLAYER, Tuning.PLAYFIELD_WIDTH * 0.5f))
    }

    private fun stepArmPhase(dt: Float) {
        state.elapsedMatchSeconds += dt
        state.phaseTimer -= dt
        emitCountdownUrgencyTickIfNeeded()
        if (state.phaseTimer <= 0f) {
            state.phaseTimer = 0f
            // Strict classic rules: zero auto-deploy; any unplaced cannons are forfeited.
            state.pendingCannonsToPlace = 0
            enterBattlePhase()
        }
    }

    private fun enterBattlePhase() {
        if (state.wave > 1) {
            for (i in state.grid.cells.indices) {
                val cell = state.grid.cells[i]
                if (cell.craterWavesRemaining > 0) {
                    cell.craterWavesRemaining--
                }
            }
        }

        enclosureSystem.updateWallMasks(state.grid)
        refreshEnclosures(computeBreachHints = false)

        for (i in state.cannons.indices) {
            val cannon = state.cannons[i]
            cannon.active = cannon.alive && cannon.componentId >= 0
            cannon.reloadRemaining = 0f
            cannon.recoilTimer = 0f
            cannon.readyFlashTimer = 0f
            cannon.activeShellCount = 0
        }

        state.phase = HarborPhase.BATTLE
        state.phaseDuration = Tuning.battleDuration(state.wave)
        state.phaseTimer = state.phaseDuration
        state.lastUrgencyTickSecond = -1
        state.combatBrassAwardedThisWave = false
        state.activePiece = null
        state.ghostPlacement = null
        invalidateGhostCache()
        waveClearSettleTimer = 0f

        ballistics.clearAllShells(state)
        fleetSystem.beginWave(state)
        state.audioCues.add(SimAudioCue(SimAudioEvent.WAVE_START, Side.PLAYER, Tuning.PLAYFIELD_WIDTH * 0.5f))
    }

    private fun stepBattlePhase(dt: Float) {
        state.elapsedMatchSeconds += dt

        if (state.hitstopTimer > 0f) {
            state.hitstopTimer = (state.hitstopTimer - dt).coerceAtLeast(0f)
            return
        }

        for (i in state.cannons.indices) {
            val c = state.cannons[i]
            if (!c.alive) continue
            if (c.recoilTimer > 0f) {
                c.recoilTimer = (c.recoilTimer - dt).coerceAtLeast(0f)
            }
            if (c.readyFlashTimer > 0f) {
                c.readyFlashTimer = (c.readyFlashTimer - dt).coerceAtLeast(0f)
            }
            if (c.reloadRemaining > 0f) {
                c.reloadRemaining = (c.reloadRemaining - dt).coerceAtLeast(0f)
                if (c.reloadRemaining <= 0f) {
                    c.readyFlashTimer = Tuning.CANNON_READY_FLASH_SECONDS
                }
            }
        }

        ballistics.step(state, enclosureSystem, dt)
        fleetSystem.step(state, ballistics, enclosureSystem, dt)

        state.phaseTimer = (state.phaseTimer - dt).coerceAtLeast(0f)

        val clearedEarly = fleetSystem.isWaveCleared(state, ballistics)
        if (clearedEarly) {
            waveClearSettleTimer += dt
        }

        if (state.phaseTimer <= 0f || (clearedEarly && waveClearSettleTimer >= Tuning.WAVE_CLEAR_SETTLE_SECONDS)) {
            concludeBattlePhase(clearedEarly = clearedEarly)
        }
    }

    private fun concludeBattlePhase(clearedEarly: Boolean) {
        ballistics.clearAllShells(state)
        state.ships.clear()
        state.sappers.clear()
        state.score += Tuning.scaledScore(Tuning.SCORE_WAVE_CLEAR_BONUS, state.mapIndex)

        enclosureSystem.updateWallMasks(state.grid)
        refreshEnclosures(computeBreachHints = true)

        // All 5 waves (including Wave 5's Final Seal) must survive timed REPAIR.
        val duration = Tuning.repairDuration(state.wave, state.mapIndex)
        state.phase = HarborPhase.REPAIR
        state.phaseDuration = duration
        state.phaseTimer = duration
        state.lastUrgencyTickSecond = -1
        state.skipCooldown = 0f

        state.activePiece = drawNextRepairPiece()
        invalidateGhostCache()
        positionGhostOnBestInitialCell()

        val battleEndEvent = if (clearedEarly) SimAudioEvent.WAVE_CLEAR else SimAudioEvent.CEASEFIRE
        state.audioCues.add(SimAudioCue(battleEndEvent, Side.PLAYER, Tuning.PLAYFIELD_WIDTH * 0.5f))
        state.audioCues.add(SimAudioCue(SimAudioEvent.PHASE_REPAIR, Side.PLAYER, Tuning.PLAYFIELD_WIDTH * 0.5f))
    }

    private fun stepRepairPhase(dt: Float) {
        state.elapsedMatchSeconds += dt
        if (state.skipCooldown > 0f) {
            state.skipCooldown = (state.skipCooldown - dt).coerceAtLeast(0f)
        }
        state.phaseTimer -= dt
        emitCountdownUrgencyTickIfNeeded()
        if (state.phaseTimer <= 0f) {
            state.phaseTimer = 0f
            concludeRepairPhase()
        }
    }

    private fun concludeRepairPhase() {
        enclosureSystem.updateWallMasks(state.grid)
        refreshEnclosures(computeBreachHints = false)
        awardCourtyardScore()

        // Fail state: 0 enclosed Castles at end of Repair -> Harbor Overrun!
        if (state.enclosedKeepCount <= 0) {
            state.phase = HarborPhase.OVERRUN
            state.activePiece = null
            state.ghostPlacement = null
            invalidateGhostCache()
            state.audioCues.add(SimAudioCue(SimAudioEvent.DEFEAT, Side.ENEMY, Tuning.PLAYFIELD_WIDTH * 0.5f))
            return
        }

        // Surviving Wave 5's 14s Final Seal completes the match in Victory!
        if (state.wave >= state.totalWaves) {
            state.phase = HarborPhase.VICTORY
            state.activePiece = null
            state.ghostPlacement = null
            invalidateGhostCache()
            state.audioCues.add(SimAudioCue(SimAudioEvent.VICTORY, Side.PLAYER, Tuning.PLAYFIELD_WIDTH * 0.5f))
            return
        }

        state.wave++

        for (i in state.cannons.indices) {
            val c = state.cannons[i]
            c.active = c.alive && c.componentId >= 0
        }

        val roomForCannons = (Tuning.MAX_CANNONS - state.aliveCannonCount()).coerceAtLeast(0)
        state.pendingCannonsToPlace = state.enclosedKeepCount.coerceAtMost(roomForCannons)
        state.hasOpenCannonPad = hasAnyValidCannonPad()
        if (state.pendingCannonsToPlace > 0 && state.hasOpenCannonPad) {
            enterArmPhase()
        } else {
            state.pendingCannonsToPlace = 0
            enterBattlePhase()
        }
    }

    private fun emitCountdownUrgencyTickIfNeeded() {
        val t = state.phaseTimer
        if (t <= 0f || t > Tuning.COUNTDOWN_URGENCY_SECONDS) return
        val sec = kotlin.math.ceil(t.toDouble()).toInt().coerceIn(1, 5)
        if (sec != state.lastUrgencyTickSecond) {
            state.lastUrgencyTickSecond = sec
            state.audioCues.add(SimAudioCue(SimAudioEvent.COUNTDOWN_TICK, Side.PLAYER, Tuning.PLAYFIELD_WIDTH * 0.5f))
        }
    }

    private fun drawNextRepairPiece(): PolyominoPiece {
        val base = polyominoBag.drawNext()
        return if (state.wave >= Tuning.BRASS_REWARD_MIN_WAVE && state.earnedBrassWallCharges > 0) {
            base.copy(material = WallMaterial.BRASS_2HP)
        } else {
            base
        }
    }

    private fun refreshEnclosures(computeBreachHints: Boolean) {
        val summary = enclosureSystem.evaluateEnclosures(
            grid = state.grid,
            keeps = state.keeps,
            cannons = state.cannons,
            breachHintsOut = state.breachHints,
            computeBreachHints = computeBreachHints,
        )
        state.enclosedKeepCount = summary.enclosedKeepCount
        state.enclosedTileCount = summary.enclosedTileCount
        state.hasOpenCannonPad = hasAnyValidCannonPad()
    }

    private fun checkNewlyEnclosedKeeps(): Boolean {
        var sealedAnyKeep = false
        for (i in state.keeps.indices) {
            val keep = state.keeps[i]
            if (keep.isEnclosed && !keep.wasEnclosedLastEval) {
                sealedAnyKeep = true
                state.vfxEvents.add(
                    VfxEvent(VfxKind.COURTYARD_SEALED, keep.centerX, keep.centerY, 80f, Tuning.COURTYARD_SEAL_FLASH_HEX),
                )
                // Sealing a bonus secondary Keep on Wave 3+ earns 1 reinforced 2-HP Brass Wall piece!
                if (state.phase == HarborPhase.REPAIR &&
                    state.wave >= Tuning.BRASS_REWARD_MIN_WAVE &&
                    !keep.isHomeKeep &&
                    !keep.hasBonusBrassRewarded &&
                    state.earnedBrassWallCharges < Tuning.MAX_EARNED_BRASS_CHARGES
                ) {
                    keep.hasBonusBrassRewarded = true
                    state.earnedBrassWallCharges++
                    state.brassWallsEarnedTotal++
                    state.audioCues.add(SimAudioCue(SimAudioEvent.BRASS_REWARD_EARNED, Side.PLAYER, keep.centerX))
                }
            }
        }
        if (sealedAnyKeep) {
            state.courtyardSealFlashTimer = Tuning.COURTYARD_SEAL_FLASH_SECONDS
            state.audioCues.add(SimAudioCue(SimAudioEvent.WALL_ENCLOSED, Side.PLAYER, Tuning.PLAYFIELD_WIDTH * 0.3f))
        }
        return sealedAnyKeep
    }

    private fun awardCourtyardScore() {
        val base = state.enclosedTileCount * Tuning.SCORE_PER_ENCLOSED_TILE +
            state.enclosedKeepCount * Tuning.SCORE_PER_ENCLOSED_KEEP
        state.score += Tuning.scaledScore(base, state.mapIndex)
    }

    private fun positionGhostOnBestInitialCell() {
        val target = state.breachHints.firstOrNull() ?: run {
            val home = state.keeps.firstOrNull { it.isHomeKeep } ?: state.keeps.firstOrNull()
            if (home != null) GridCoord((home.col + 2).coerceAtMost(state.grid.cols - 1), home.row) else GridCoord(4, 6)
        }
        moveGhostToCell(target.col, target.row)
    }

    private fun invalidateGhostCache() {
        cachedGhostCol = Int.MIN_VALUE
        cachedGhostRow = Int.MIN_VALUE
        cachedGhostPiece = null
    }

    private fun updateGhostPlacement(rawCol: Int, rawRow: Int) {
        val piece = state.activePiece
        if (piece == null) {
            state.ghostPlacement = null
            invalidateGhostCache()
            return
        }
        if (state.ghostPlacement != null &&
            cachedGhostCol == rawCol &&
            cachedGhostRow == rawRow &&
            cachedGhostPiece == piece
        ) {
            return
        }
        cachedGhostCol = rawCol
        cachedGhostRow = rawRow
        cachedGhostPiece = piece
        state.ghostPlacement = enclosureSystem.evaluateGhostPlacement(
            grid = state.grid,
            keeps = state.keeps,
            piece = piece,
            anchorCol = rawCol,
            anchorRow = rawRow,
        )
    }

    private fun stampCannonEntity(col: Int, row: Int): CannonEntity {
        val cannon = CannonEntity(id = nextCannonId++, col = col, row = row)
        cannon.componentId = state.grid.cell(col, row).componentId
        cannon.active = true
        state.cannons.add(cannon)
        for (dc in 0 until Tuning.CANNON_SIZE_TILES) {
            for (dr in 0 until Tuning.CANNON_SIZE_TILES) {
                state.grid.cell(col + dc, row + dr).cannonId = cannon.id
            }
        }
        return cannon
    }

    private fun hasAnyValidCannonPad(): Boolean {
        val maxCol = state.grid.cols - Tuning.CANNON_SIZE_TILES
        val maxRow = state.grid.rows - Tuning.CANNON_SIZE_TILES
        for (r in 0..maxRow) {
            for (c in 0..maxCol) {
                if (canPlaceCannonAt(c, r)) return true
            }
        }
        return false
    }
}
