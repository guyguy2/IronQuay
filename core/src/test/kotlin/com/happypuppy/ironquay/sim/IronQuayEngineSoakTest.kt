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
        engine.state.grid.cell(7, 9).clearWall()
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

            assertEquals("Expected VICTORY for map $mapIdx", HarborPhase.VICTORY, runA.finalPhase)
            assertTrue("Expected positive score for map $mapIdx", runA.finalScore > 0)
            assertTrue("Expected ships sunk > 0 for map $mapIdx", runA.shipsSunk > 0)
            assertNotEquals(0f, runA.elapsedSeconds)
        }
    }

    private data class SoakResult(
        val finalPhase: HarborPhase,
        val finalScore: Int,
        val shipsSunk: Int,
        val elapsedSeconds: Float,
    )

    private fun runBotSoak(mapIndex: Int, seed: Long): SoakResult {
        val engine = IronQuayEngine(seed)
        engine.startMatch(mapIndex = mapIndex, seed = seed)
        assertTrue(engine.selectHomeKeep(1))

        var ticks = 0
        val maxTicks = 60 * 60 * 6
        val padBuf = mutableListOf<GridCoord>()

        while (engine.state.phase != HarborPhase.VICTORY &&
            engine.state.phase != HarborPhase.OVERRUN &&
            ticks < maxTicks
        ) {
            when (engine.state.phase) {
                HarborPhase.ARM -> {
                    engine.listValidCannonPads(padBuf)
                    if (padBuf.isNotEmpty() && engine.state.pendingCannonsToPlace > 0) {
                        engine.placeCannonAt(padBuf.last().col, padBuf.last().row)
                    }
                }
                HarborPhase.BATTLE -> {
                    if (ticks % 10 == 0) {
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
                    if (engine.state.enclosedKeepCount == 0 && engine.state.breachHints.isNotEmpty()) {
                        if (ticks % 4 == 0) {
                            var placed = false
                            val hintsSnapshot = engine.state.breachHints.toList()
                            outer@ for (hint in hintsSnapshot) {
                                for (rot in 0 until 4) {
                                    val piece = engine.state.activePiece ?: break@outer
                                    val offsets = PolyominoBag.cellsFor(piece)
                                    for (off in offsets) {
                                        engine.moveGhostToCell(hint.col - off.col, hint.row - off.row)
                                        if (engine.placeCurrentPiece()) {
                                            placed = true
                                            break@outer
                                        }
                                    }
                                    engine.rotateGhostCw()
                                }
                            }
                            if (!placed && engine.state.skipCooldown <= 0f) {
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

        return SoakResult(
            finalPhase = engine.state.phase,
            finalScore = engine.state.score,
            shipsSunk = engine.state.shipsSunkTotal,
            elapsedSeconds = engine.state.elapsedMatchSeconds,
        )
    }
}
