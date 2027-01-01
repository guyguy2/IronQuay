package com.happypuppy.ironquay.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IronQuayEngineSoakTest {

    @Test
    fun strictThreePhaseLoopZeroAutoDeployOneHpBreachSkipCooldownAndOverrun() {
        val engine = IronQuayEngine(seed = 11L)
        engine.startMatch(mapIndex = 0, seed = 11L)
        assertEquals(HarborPhase.SELECT_KEEP, engine.state.phase)
        assertEquals(Tuning.TOTAL_WAVES, engine.state.totalWaves)

        // Claiming Keep stamps 1-HP starter ring and enters 12s ARM with ZERO auto-deployed cannons.
        assertTrue(engine.selectHomeKeep(0)) // North Bluff Keep
        assertEquals(HarborPhase.ARM, engine.state.phase)
        assertEquals(Tuning.ARM_SECONDS, engine.state.phaseTimer, 0.01f)
        assertEquals(0, engine.state.aliveCannonCount())
        assertEquals(Tuning.STARTER_CANNON_COUNT, engine.state.pendingCannonsToPlace)

        val keepSpec = HarborMapCatalog.mapAt(0).keeps[0]
        val starterWall = engine.state.grid.cell(keepSpec.starterRingCol, keepSpec.starterRingRow)
        assertEquals(WallMaterial.TIMBER_1HP, starterWall.wallMaterial)
        assertEquals(1, starterWall.wallHp)

        // Manually place all 3 starter cannons -> transitions straight into BATTLE.
        for (pad in keepSpec.starterCannonPads) {
            assertTrue(engine.placeCannonAt(pad.col, pad.row))
        }
        assertEquals(HarborPhase.BATTLE, engine.state.phase)
        assertEquals(3, engine.state.activeCannonCount())

        // Breach a wall mid-Battle -> active cannons MUST stay operational throughout Battle!
        val breachCol = keepSpec.starterRingCol + Tuning.STARTER_RING_SIZE_TILES - 1
        val breachRow = keepSpec.starterRingRow + 2
        engine.state.grid.cell(breachCol, breachRow).clearWall()
        assertEquals(3, engine.state.activeCannonCount())
        assertTrue("Active cannons must keep firing after mid-Battle wall breach", engine.fireAt(600f, 300f))

        // Finish Wave 1 Battle -> transitions to timed REPAIR (20s on Wave 1, tightening down to 14s).
        engine.state.phaseTimer = 0.01f
        engine.fixedStep()
        assertEquals(HarborPhase.REPAIR, engine.state.phase)
        assertEquals(Tuning.repairDuration(1), engine.state.phaseDuration, 0.01f)
        assertEquals(20f, Tuning.repairDuration(1), 0.01f)
        assertEquals(14f, Tuning.repairDuration(5), 0.01f)
        assertEquals(WallMaterial.TIMBER_1HP, engine.state.activePiece?.material)
        assertTrue("Breach hints populated on entering Repair", engine.state.breachHints.isNotEmpty())

        // Test SKIP cooldown (1.0s).
        assertTrue(engine.skipCurrentPiece())
        assertEquals(Tuning.SKIP_COOLDOWN_SECONDS, engine.state.skipCooldown, 0.01f)
        assertFalse("SKIP blocked while cooldown active", engine.skipCurrentPiece())
        repeat(65) { engine.fixedStep() }
        assertTrue("SKIP allowed after 1.0s cooldown", engine.skipCurrentPiece())

        // Let Repair timer expire without plugging the breach -> 0 enclosed Keeps -> OVERRUN!
        engine.state.phaseTimer = 0.01f
        engine.fixedStep()
        assertEquals(HarborPhase.OVERRUN, engine.state.phase)
    }

    @Test
    fun armTimerExpiryForfeitsUnplacedCannonsWithZeroAutoDeploy() {
        val engine = IronQuayEngine(seed = 22L)
        engine.startMatch(mapIndex = 1, seed = 22L)
        assertTrue(engine.selectHomeKeep(1))
        assertEquals(HarborPhase.ARM, engine.state.phase)
        assertEquals(3, engine.state.pendingCannonsToPlace)
        assertEquals(0, engine.state.aliveCannonCount())

        // Place only 1 cannon manually, then let the 12s ARM timer expire.
        val firstPad = HarborMapCatalog.mapAt(1).keeps[1].starterCannonPads[0]
        assertTrue(engine.placeCannonAt(firstPad.col, firstPad.row))
        assertEquals(1, engine.state.aliveCannonCount())
        assertEquals(2, engine.state.pendingCannonsToPlace)

        engine.state.phaseTimer = 0.01f
        engine.fixedStep()

        // Must enter BATTLE with ONLY the 1 manually placed cannon (2 unplaced forfeited, ZERO auto-deploy!).
        assertEquals(HarborPhase.BATTLE, engine.state.phase)
        assertEquals(1, engine.state.aliveCannonCount())
        assertEquals(1, engine.state.activeCannonCount())
        assertEquals(0, engine.state.pendingCannonsToPlace)
    }

    @Test
    fun pauseFreezesTimersAndResumeClampsLargeDt() {
        val engine = IronQuayEngine(seed = 55L)
        engine.startMatch(mapIndex = 0, seed = 55L)
        assertTrue(engine.selectHomeKeep(1))
        for (pad in HarborMapCatalog.mapAt(0).keeps[1].starterCannonPads) {
            assertTrue(engine.placeCannonAt(pad.col, pad.row))
        }
        assertEquals(HarborPhase.BATTLE, engine.state.phase)

        val timerBeforePause = engine.state.phaseTimer
        engine.pause()
        assertEquals(HarborPhase.PAUSED, engine.state.phase)
        engine.step(0.5f)
        assertEquals(timerBeforePause, engine.state.phaseTimer, 0.0001f)

        engine.resume()
        assertEquals(HarborPhase.BATTLE, engine.state.phase)
        engine.step(2.0f)
        assertTrue(timerBeforePause - engine.state.phaseTimer <= Tuning.MAX_DT + 0.001f)
    }

    @Test
    fun fullFiveWaveDeterministicSoakAcrossAllThreeMaps() {
        for (mapIdx in 0 until HarborMapCatalog.MAP_COUNT) {
            val seed = 1000L + mapIdx * 100L
            val runA = runBotSoak(mapIdx, seed)
            val runB = runBotSoak(mapIdx, seed)

            assertEquals("Determinism failed for map $mapIdx phase", runA.finalPhase, runB.finalPhase)
            assertEquals("Determinism failed for map $mapIdx score", runA.finalScore, runB.finalScore)
            assertEquals("Determinism failed for map $mapIdx shipsSunk", runA.shipsSunk, runB.shipsSunk)

            assertEquals(
                "Expected VICTORY for map $mapIdx (failed on wave ${runA.finalWave}, score=${runA.finalScore}, sunk=${runA.shipsSunk})",
                HarborPhase.VICTORY,
                runA.finalPhase,
            )
            assertTrue("Expected positive score for map $mapIdx", runA.finalScore > 0)
            assertTrue("Expected ships sunk > 0 for map $mapIdx", runA.shipsSunk > 0)
            assertNotEquals(0f, runA.elapsedSeconds)
        }
    }

    @Test
    fun waveFiveRequiresFourteenSecondFinalSealAndRejectsAfkWin() {
        // 1. AFK / unsealed keep at Wave 5 Battle end MUST enter 14s REPAIR and lose if left open.
        val engineLose = IronQuayEngine(seed = 501L)
        engineLose.startMatch(mapIndex = 0, seed = 501L)
        assertTrue(engineLose.selectHomeKeep(1))
        for (pad in HarborMapCatalog.mapAt(0).keeps[1].starterCannonPads) {
            assertTrue(engineLose.placeCannonAt(pad.col, pad.row))
        }
        engineLose.state.wave = Tuning.TOTAL_WAVES
        val centralSpec = HarborMapCatalog.mapAt(0).keeps[1]
        val breachCol = centralSpec.starterRingCol + Tuning.STARTER_RING_SIZE_TILES - 1
        val breachRow = centralSpec.starterRingRow + 2
        // Breach starter wall right before Wave 5 battle ends.
        engineLose.state.grid.cell(breachCol, breachRow).clearWall()
        engineLose.state.phaseTimer = 0.01f
        engineLose.fixedStep()

        assertEquals("Wave 5 Battle must transition to 14s Final Seal REPAIR", HarborPhase.REPAIR, engineLose.state.phase)
        assertEquals(Tuning.repairDuration(5), engineLose.state.phaseDuration, 0.01f)
        assertEquals(14f, engineLose.state.phaseDuration, 0.01f)
        assertEquals(0, engineLose.state.enclosedKeepCount)

        // Expire Wave 5 Repair with 0 enclosed Keeps -> OVERRUN (zero AFK-to-win exploit).
        engineLose.state.phaseTimer = 0.01f
        engineLose.fixedStep()
        assertEquals(HarborPhase.OVERRUN, engineLose.state.phase)

        // 2. Sealing the breach during Wave 5 Repair wins the match!
        val engineWin = IronQuayEngine(seed = 502L)
        engineWin.startMatch(mapIndex = 0, seed = 502L)
        assertTrue(engineWin.selectHomeKeep(1))
        for (pad in centralSpec.starterCannonPads) {
            assertTrue(engineWin.placeCannonAt(pad.col, pad.row))
        }
        engineWin.state.wave = Tuning.TOTAL_WAVES
        engineWin.state.grid.cell(breachCol, breachRow).clearWall()
        engineWin.state.phaseTimer = 0.01f
        engineWin.fixedStep()
        assertEquals(HarborPhase.REPAIR, engineWin.state.phase)

        // Plug the 1x1 breach manually.
        engineWin.state.activePiece = PolyominoPiece(PolyominoKind.SINGLE_1X1, 0, WallMaterial.TIMBER_1HP)
        engineWin.moveGhostToCell(breachCol, breachRow)
        assertTrue(engineWin.placeCurrentPiece())
        assertEquals(1, engineWin.state.enclosedKeepCount)

        engineWin.state.phaseTimer = 0.01f
        engineWin.fixedStep()
        assertEquals("Surviving Wave 5's 14s Final Seal must award VICTORY", HarborPhase.VICTORY, engineWin.state.phase)
    }

    @Test
    fun earnedBrassWallsPreserveWaveOneToThreeBaselineAndRewardSkillOnWaveThreePlus() {
        val engine = IronQuayEngine(seed = 707L)
        engine.startMatch(mapIndex = 0, seed = 707L)
        assertTrue(engine.selectHomeKeep(1))
        for (pad in HarborMapCatalog.mapAt(0).keeps[1].starterCannonPads) {
            assertTrue(engine.placeCannonAt(pad.col, pad.row))
        }

        // Wave 2 Battle: sinking an Ironclad must NOT award Brass walls (Waves 1-3 stay pure 1-HP).
        engine.state.wave = 2
        engine.state.ships.clear()
        val w2Ironclad = engine.fleetSystem.spawnShipImmediate(engine.state, ShipKind.IRONCLAD_MORTAR_BARGE, 600f, 220f)
        w2Ironclad.hp = 1.0f
        engine.state.cannons.forEach { it.reloadRemaining = 0f }
        assertTrue(engine.fireAt(w2Ironclad.x, w2Ironclad.y))
        repeat(90) { engine.ballistics.step(engine.state, engine.enclosureSystem, Tuning.FIXED_TIMESTEP) }
        assertFalse(w2Ironclad.alive)
        assertEquals("Wave 2 must keep 1-HP baseline (0 earned Brass charges)", 0, engine.state.earnedBrassWallCharges)

        // Wave 3 Battle: sinking an Ironclad earns +1 Brass Wall charge & emits BRASS_REWARD_EARNED.
        engine.state.wave = Tuning.BRASS_REWARD_MIN_WAVE
        engine.state.combatBrassAwardedThisWave = false
        engine.state.audioCues.clear()
        val w3Ironclad = engine.fleetSystem.spawnShipImmediate(engine.state, ShipKind.IRONCLAD_MORTAR_BARGE, 600f, 220f)
        w3Ironclad.hp = 1.0f
        engine.state.cannons.forEach { it.reloadRemaining = 0f }
        assertTrue(engine.fireAt(w3Ironclad.x, w3Ironclad.y))
        repeat(90) { engine.ballistics.step(engine.state, engine.enclosureSystem, Tuning.FIXED_TIMESTEP) }
        assertFalse(w3Ironclad.alive)
        assertEquals(1, engine.state.earnedBrassWallCharges)
        assertEquals(1, engine.state.brassWallsEarnedTotal)
        assertTrue(engine.state.audioCues.any { it.event == SimAudioEvent.BRASS_REWARD_EARNED })

        // Transition to Wave 3 Repair (step past heavy sink hitstop): active piece promoted to BRASS_2HP; SKIP preserves charge!
        engine.state.phaseTimer = 0.01f
        repeat(6) {
            if (engine.state.phase == HarborPhase.BATTLE) engine.fixedStep()
        }
        assertEquals(HarborPhase.REPAIR, engine.state.phase)
        assertEquals(WallMaterial.BRASS_2HP, engine.state.activePiece?.material)
        assertTrue(engine.skipCurrentPiece())
        assertEquals("SKIP must preserve earned Brass charge", 1, engine.state.earnedBrassWallCharges)
        assertEquals("Next piece after SKIP stays BRASS_2HP", WallMaterial.BRASS_2HP, engine.state.activePiece?.material)

        // Place a 1x1 Brass wall -> consumes charge, stamps 2-HP wall, returns next piece to 1-HP.
        engine.state.activePiece = PolyominoPiece(PolyominoKind.SINGLE_1X1, 0, WallMaterial.BRASS_2HP)
        engine.moveGhostToCell(1, 1)
        assertTrue(engine.placeCurrentPiece())
        val brassCell = engine.state.grid.cell(1, 1)
        assertEquals(WallMaterial.BRASS_2HP, brassCell.wallMaterial)
        assertEquals(2, brassCell.wallHp)
        assertEquals(0, engine.state.earnedBrassWallCharges)
        assertEquals(1, engine.state.brassWallsPlacedTotal)
        assertEquals(WallMaterial.TIMBER_1HP, engine.state.activePiece?.material)

        // Verify 2-HP Brass wall absorbs 1 enemy shell (downgrades to 1-HP) and breaches on 2nd shell!
        engine.ballistics.fireEnemyShell(engine.state, 640f, 100f, 1, 1, leavesCrater = true, isSiegeBomb = true)
        repeat(100) { engine.ballistics.step(engine.state, engine.enclosureSystem, Tuning.FIXED_TIMESTEP) }
        assertTrue("2-HP Brass wall survives 1st siege bomb", brassCell.hasIntactWall)
        assertEquals(1, brassCell.wallHp)
        assertFalse("Intact Brass wall blocks crater on 1st hit", brassCell.hasCrater)

        engine.ballistics.fireEnemyShell(engine.state, 640f, 100f, 1, 1, leavesCrater = true, isSiegeBomb = true)
        repeat(100) { engine.ballistics.step(engine.state, engine.enclosureSystem, Tuning.FIXED_TIMESTEP) }
        assertFalse("2nd hit breaches downgraded wall", brassCell.hasIntactWall)

        // Sealing a bonus secondary Keep during Wave 3+ Repair earns +1 Brass Wall charge once (not farmable).
        val bonusKeep = engine.state.keeps[0] // North Bluff (non-home Keep)
        HarborMapCatalog.stampStarterWallRing(engine.state.grid, bonusKeep.spec, WallMaterial.TIMBER_1HP)
        val gapCol = bonusKeep.spec.starterRingCol
        val gapRow = bonusKeep.spec.starterRingRow + 3
        engine.state.grid.cell(gapCol, gapRow).clearWall()
        engine.enclosureSystem.updateWallMasks(engine.state.grid)
        engine.enclosureSystem.evaluateEnclosures(engine.state.grid, engine.state.keeps, engine.state.cannons)
        assertFalse(bonusKeep.isEnclosed)

        engine.state.activePiece = PolyominoPiece(PolyominoKind.SINGLE_1X1, 0, WallMaterial.TIMBER_1HP)
        engine.moveGhostToCell(gapCol, gapRow)
        assertTrue(engine.placeCurrentPiece())
        assertTrue(bonusKeep.isEnclosed)
        assertTrue(bonusKeep.hasBonusBrassRewarded)
        assertEquals("Sealing secondary Keep awards +1 Brass charge", 1, engine.state.earnedBrassWallCharges)
        assertEquals("Next drawn piece immediately upgraded to BRASS_2HP", WallMaterial.BRASS_2HP, engine.state.activePiece?.material)

        // Unsealing and re-sealing the same secondary Keep must NOT farm another Brass Wall.
        engine.state.earnedBrassWallCharges = 0
        engine.state.grid.cell(gapCol, gapRow).clearWall()
        engine.enclosureSystem.evaluateEnclosures(engine.state.grid, engine.state.keeps, engine.state.cannons)
        engine.state.activePiece = PolyominoPiece(PolyominoKind.SINGLE_1X1, 0, WallMaterial.TIMBER_1HP)
        engine.moveGhostToCell(gapCol, gapRow)
        assertTrue(engine.placeCurrentPiece())
        assertEquals("Re-sealing same Keep must not farm Brass Walls", 0, engine.state.earnedBrassWallCharges)
    }

    @Test
    fun countdownUrgencyTicksEmitFiveToOneOnceEachInArmAndRepair() {
        val engine = IronQuayEngine(seed = 808L)
        engine.startMatch(mapIndex = 0, seed = 808L)
        assertTrue(engine.selectHomeKeep(1))
        assertEquals(HarborPhase.ARM, engine.state.phase)

        // Fast-forward to 5.2s remaining in ARM and count COUNTDOWN_TICK cues through expiry.
        engine.state.phaseTimer = 5.2f
        engine.state.audioCues.clear()
        var armTicks = 0
        while (engine.state.phase == HarborPhase.ARM) {
            engine.fixedStep()
            engine.state.drainAudioCues { cue ->
                if (cue.event == SimAudioEvent.COUNTDOWN_TICK) armTicks++
            }
        }
        assertEquals("Expected exactly 5 urgency ticks (5..1s) in ARM", 5, armTicks)

        // Advance to REPAIR and check 5..1s ticks there too.
        engine.state.phaseTimer = 0.01f
        engine.fixedStep()
        assertEquals(HarborPhase.REPAIR, engine.state.phase)
        engine.state.phaseTimer = 5.2f
        engine.state.audioCues.clear()
        var repairTicks = 0
        while (engine.state.phase == HarborPhase.REPAIR) {
            engine.fixedStep()
            engine.state.drainAudioCues { cue ->
                if (cue.event == SimAudioEvent.COUNTDOWN_TICK) repairTicks++
            }
        }
        assertEquals("Expected exactly 5 urgency ticks (5..1s) in REPAIR", 5, repairTicks)
    }

    @Test
    fun starterCourtyardRecommendedPadsPreventStrandingAcrossAllMapsAndKeeps() {
        val pads = mutableListOf<GridCoord>()
        for (mapIdx in 0 until HarborMapCatalog.MAP_COUNT) {
            for (keepId in 0 until 3) {
                val engine = IronQuayEngine(seed = 900L + mapIdx * 10L + keepId)
                engine.startMatch(mapIndex = mapIdx, seed = 900L + mapIdx * 10L + keepId)
                assertTrue(engine.selectHomeKeep(keepId))
                assertEquals(HarborPhase.ARM, engine.state.phase)
                assertEquals(Tuning.STARTER_CANNON_COUNT, engine.state.pendingCannonsToPlace)

                // Placing on the first recommended pad each step MUST always fit all 3 starter cannons!
                repeat(Tuning.STARTER_CANNON_COUNT) { stepIdx ->
                    engine.listRecommendedCannonPads(pads)
                    assertTrue(
                        "Map $mapIdx keep $keepId step $stepIdx must have recommended pads",
                        pads.isNotEmpty(),
                    )
                    if (stepIdx == 0) {
                        assertEquals(
                            "Map $mapIdx keep $keepId must filter out middle stranding pads (3 clean corner pads)",
                            3,
                            pads.size,
                        )
                    }
                    assertTrue(engine.placeCannonAt(pads[0].col, pads[0].row))
                }
                assertEquals("All 3 cannons placed -> BATTLE", HarborPhase.BATTLE, engine.state.phase)
                assertEquals(3, engine.state.aliveCannonCount())
            }
        }

        // If a caller directly forces a stranding middle pad (4, 9) and then fills the only remaining pad,
        // ARM must exit cleanly once 0 valid pads remain instead of stranding the player!
        val stranded = IronQuayEngine(seed = 999L)
        stranded.startMatch(mapIndex = 0, seed = 999L)
        assertTrue(stranded.selectHomeKeep(0)) // North Bluff interior cols 3..6, rows 9..12
        assertTrue(stranded.placeCannonAt(4, 9)) // stranding middle pad
        assertEquals(HarborPhase.ARM, stranded.state.phase)
        assertTrue(stranded.placeCannonAt(5, 11)) // last remaining pad
        assertEquals("ARM must exit immediately when 0 valid pads remain", HarborPhase.BATTLE, stranded.state.phase)
        assertEquals(2, stranded.state.aliveCannonCount())
        assertEquals(0, stranded.state.pendingCannonsToPlace)
    }

    @Test
    fun multiSeedBalanceSoakVerifiesFairPacingBreachPressureAndBrassRewards() {
        var totalRuns = 0
        var totalBreachesAcrossRuns = 0
        var totalBrassEarnedAcrossRuns = 0
        val seeds = longArrayOf(101L, 202L, 303L, 404L, 505L)

        for (mapIdx in 0 until HarborMapCatalog.MAP_COUNT) {
            for (seed in seeds) {
                val res = runBotSoak(mapIdx, seed)
                totalRuns++
                assertEquals(
                    "Bot soak must reach VICTORY on map=$mapIdx seed=$seed (ended wave=${res.finalWave}, breaches=${res.breachWaves}, craters=${res.finalCraters}, hints=${res.finalHints}, sunk=${res.shipsSunk}, grid=${res.finalGridSnap})",
                    HarborPhase.VICTORY,
                    res.finalPhase,
                )
                assertTrue("Match time should be within 60..320s (was ${res.elapsedSeconds}s)", res.elapsedSeconds in 60f..320f)
                assertTrue("Must sink fleet ships on map=$mapIdx seed=$seed", res.shipsSunk >= 20)
                totalBreachesAcrossRuns += res.breachWaves
                totalBrassEarnedAcrossRuns += res.brassEarned
            }
        }
        assertEquals(15, totalRuns)
        assertTrue("Expected real 1-HP breach pressure across soak runs (got $totalBreachesAcrossRuns)", totalBreachesAcrossRuns > 0)
        assertTrue("Expected earned Brass Walls across Wave 3+ soak runs (got $totalBrassEarnedAcrossRuns)", totalBrassEarnedAcrossRuns > 0)
    }

    private data class SoakResult(
        val finalPhase: HarborPhase,
        val finalWave: Int,
        val finalScore: Int,
        val shipsSunk: Int,
        val elapsedSeconds: Float,
        val breachWaves: Int,
        val brassEarned: Int,
        val finalCraters: Int,
        val finalHints: Int,
        val finalGridSnap: String,
    )

    private fun runBotSoak(mapIndex: Int, seed: Long): SoakResult {
        val engine = IronQuayEngine(seed)
        engine.startMatch(mapIndex = mapIndex, seed = seed)
        assertTrue(engine.selectHomeKeep(1))

        var ticks = 0
        val maxTicks = 60 * 60 * 6
        val padBuf = mutableListOf<GridCoord>()
        var breachWaves = 0
        var countedBreachThisWave = false

        while (engine.state.phase != HarborPhase.VICTORY &&
            engine.state.phase != HarborPhase.OVERRUN &&
            ticks < maxTicks
        ) {
            when (engine.state.phase) {
                HarborPhase.ARM -> {
                    countedBreachThisWave = false
                    engine.listRecommendedCannonPads(padBuf)
                    if (padBuf.isNotEmpty() && engine.state.pendingCannonsToPlace > 0) {
                        engine.placeCannonAt(padBuf.last().col, padBuf.last().row)
                    }
                }
                HarborPhase.BATTLE -> {
                    countedBreachThisWave = false
                    if (ticks % 12 == 0) {
                        val sapper = engine.state.sappers.firstOrNull { it.alive }
                        val ship = engine.state.ships
                            .filter { it.alive && it.x < Tuning.PLAYFIELD_WIDTH - 8f }
                            .minByOrNull { s ->
                                when (s.kind) {
                                    ShipKind.POWDER_FIRE_SHIP -> 0
                                    ShipKind.CORSAIR_LANDING_CRAFT -> 1
                                    ShipKind.IRONCLAD_MORTAR_BARGE -> 2
                                    ShipKind.BRASS_BRIGANTINE -> 3
                                    ShipKind.CORAL_SLOOP -> 4
                                }
                            }
                        if (sapper != null) {
                            engine.fireAt(sapper.x, sapper.y)
                        } else if (ship != null) {
                            val leadX = (ship.x + ship.vx * 0.45f).coerceIn(32f, Tuning.PLAYFIELD_WIDTH - 16f)
                            val leadY = (ship.y + ship.vy * 0.45f).coerceIn(16f, Tuning.PLAYFIELD_HEIGHT - 16f)
                            engine.fireAt(leadX, leadY)
                        }
                    }
                }
                HarborPhase.REPAIR -> {
                    if (!countedBreachThisWave && engine.state.enclosedKeepCount == 0) {
                        breachWaves++
                        countedBreachThisWave = true
                    }
                    if (engine.state.enclosedKeepCount == 0 && engine.state.breachHints.isNotEmpty()) {
                        if (ticks % 4 == 0) {
                            var placed = false
                            val hintsSnapshot = engine.state.breachHints.toList()
                            // First look for a direct sealing placement (just like watching the SEALS! badge).
                            var bestCol = -1
                            var bestRow = -1
                            var bestRot = -1
                            var foundSeal = false
                            val startRot = engine.state.activePiece?.rotationSteps ?: 0
                            search@ for (rotStep in 0 until 4) {
                                val piece = engine.state.activePiece ?: break@search
                                val offsets = PolyominoBag.cellsFor(piece)
                                for (hint in hintsSnapshot) {
                                    for (off in offsets) {
                                        val ac = hint.col - off.col
                                        val ar = hint.row - off.row
                                        engine.moveGhostToCell(ac, ar)
                                        val g = engine.state.ghostPlacement
                                        if (g != null && g.isValid) {
                                            if (g.closesEnclosure) {
                                                bestCol = ac
                                                bestRow = ar
                                                bestRot = (startRot + rotStep) and 3
                                                foundSeal = true
                                                break@search
                                            }
                                            if (bestCol < 0) {
                                                bestCol = ac
                                                bestRow = ar
                                                bestRot = (startRot + rotStep) and 3
                                            }
                                        }
                                    }
                                }
                                engine.rotateGhostCw()
                            }
                            if (bestCol >= 0) {
                                while ((engine.state.activePiece?.rotationSteps ?: 0) != bestRot) {
                                    engine.rotateGhostCw()
                                }
                                engine.moveGhostToCell(bestCol, bestRow)
                                placed = engine.placeCurrentPiece()
                            }
                            if (!placed && !foundSeal && engine.state.skipCooldown <= 0f) {
                                engine.skipCurrentPiece()
                            }
                        }
                    }
                }
                else -> Unit
            }

            engine.step(Tuning.FIXED_TIMESTEP)
            assertTrue("Elapsed match seconds must stay finite", engine.state.elapsedMatchSeconds.isFinite())
            assertTrue("Screen shake must stay finite", engine.state.screenShake.isFinite())
            ticks++
        }

        val snap = if (engine.state.phase == HarborPhase.OVERRUN) {
            buildString {
                append('\n')
                for (r in (engine.state.grid.rows - 1) downTo 0) {
                    for (c in 0 until engine.state.grid.cols) {
                        val cell = engine.state.grid.cell(c, r)
                        append(
                            when {
                                cell.isWater -> '~'
                                cell.keepId >= 0 -> 'K'
                                cell.cannonId >= 0 -> 'C'
                                cell.hasIntactWall -> '#'
                                cell.hasCrater -> 'X'
                                else -> '.'
                            },
                        )
                    }
                    append('\n')
                }
            }
        } else {
            ""
        }
        return SoakResult(
            finalPhase = engine.state.phase,
            finalWave = engine.state.wave,
            finalScore = engine.state.score,
            shipsSunk = engine.state.shipsSunkTotal,
            elapsedSeconds = engine.state.elapsedMatchSeconds,
            breachWaves = breachWaves,
            brassEarned = engine.state.brassWallsEarnedTotal,
            finalCraters = engine.state.grid.cells.count { it.hasCrater },
            finalHints = engine.state.breachHints.size,
            finalGridSnap = snap,
        )
    }

    @Test
    fun campaignCarryScoreCheckpointRepairTighteningAndMultipliers() {
        assertEquals(20f, Tuning.repairDuration(1, mapIndex = 0), 0.01f)
        assertEquals(14f, Tuning.repairDuration(5, mapIndex = 0), 0.01f)
        assertEquals(19f, Tuning.repairDuration(1, mapIndex = 1), 0.01f)
        assertEquals(13f, Tuning.repairDuration(5, mapIndex = 1), 0.01f)
        assertEquals(18f, Tuning.repairDuration(1, mapIndex = 2), 0.01f)
        assertEquals(12f, Tuning.repairDuration(5, mapIndex = 2), 0.01f)

        assertEquals(200, Tuning.scaledScore(200, mapIndex = 0))
        assertEquals(250, Tuning.scaledScore(200, mapIndex = 1))
        assertEquals(300, Tuning.scaledScore(200, mapIndex = 2))

        val engine = IronQuayEngine(seed = 77L)
        engine.startMatch(
            mapIndex = 1,
            seed = 77L,
            carryScore = 1500,
            carryShipsSunk = 12,
            carrySappersKilled = 2,
            carryPowderChains = 1,
        )
        assertEquals(1500, engine.state.levelStartScore)
        assertEquals(1500, engine.state.score)
        assertEquals(12, engine.state.shipsSunkTotal)
        assertEquals(2, engine.state.sappersKilledTotal)
        assertEquals(1, engine.state.powderChainsTriggered)
        assertTrue(engine.state.hasNextHarbor())
        assertEquals(2, engine.state.nextMapIndex())

        // Clearing Wave 1 on Level 2 applies Level 2's 1.25x score multiplier & tighter 19s repair timer.
        assertTrue(engine.selectHomeKeep(1))
        repeat(15 * 60) { engine.fixedStep() }
        assertEquals(HarborPhase.BATTLE, engine.state.phase)
        repeat(30 * 60) {
            if (engine.state.phase == HarborPhase.BATTLE) engine.fixedStep()
        }
        assertEquals(HarborPhase.REPAIR, engine.state.phase)
        assertEquals(19f, engine.state.phaseDuration, 0.01f)
        assertEquals(1500 + 250, engine.state.score)

        // Level 3 is the final harbor.
        engine.startMatch(mapIndex = 2, seed = 88L, carryScore = engine.state.score)
        assertEquals(1750, engine.state.levelStartScore)
        assertEquals(1750, engine.state.score)
        assertFalse(engine.state.hasNextHarbor())
    }
}
