package com.happypuppy.ironquay.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HarborBallisticsAndFleetTest {

    private fun startBattleEngine(seed: Long = 101L): IronQuayEngine {
        val engine = IronQuayEngine(seed)
        engine.startMatch(mapIndex = 0, seed = seed)
        assertTrue(engine.selectHomeKeep(1)) // Central Headland Keep -> ARM (manual placement)
        assertEquals(HarborPhase.ARM, engine.state.phase)
        for (pad in engine.state.keeps[1].spec.starterCannonPads) {
            assertTrue(engine.placeCannonAt(pad.col, pad.row))
        }
        assertEquals(HarborPhase.BATTLE, engine.state.phase)
        engine.state.ships.clear()
        engine.state.sappers.clear()
        engine.fleetSystem.reset(seed)
        engine.ballistics.clearAllShells(engine.state)
        return engine
    }

    @Test
    fun parabolicArcSamplesLinearGroundAndParabolicHeight() {
        val out = FloatArray(3)
        HarborBallistics.sampleArcPoint(100f, 100f, 500f, 300f, 80f, 0f, out)
        assertEquals(100f, out[0], 0.01f)
        assertEquals(100f, out[1], 0.01f)
        assertEquals(0f, out[2], 0.01f)

        HarborBallistics.sampleArcPoint(100f, 100f, 500f, 300f, 80f, 0.5f, out)
        assertEquals(300f, out[0], 0.01f)
        assertEquals(200f, out[1], 0.01f)
        assertEquals(80f, out[2], 0.01f)

        HarborBallistics.sampleArcPoint(100f, 100f, 500f, 300f, 80f, 1f, out)
        assertEquals(500f, out[0], 0.01f)
        assertEquals(300f, out[1], 0.01f)
        assertEquals(0f, out[2], 0.01f)
    }

    @Test
    fun friendlyFireIsOffAndInlandSapperTargetingRespectsSelfSafeRadius() {
        val engine = startBattleEngine()
        val cannon = engine.state.cannons[0]
        for (i in 1 until engine.state.cannons.size) {
            engine.state.cannons[i].active = false
        }

        // Targeting within 1.5-tile self-safe radius (48u) MUST be rejected.
        assertFalse(engine.fireAt(cannon.centerX + 20f, cannon.centerY))

        // Targeting an inland wall outside 48u is allowed and NEVER damages player walls (friendly fire OFF).
        val keepSpec = engine.state.keeps[1].spec
        val wallCol = keepSpec.starterRingCol
        val wallRow = keepSpec.starterRingRow + Tuning.STARTER_RING_SIZE_TILES - 1
        assertTrue(engine.state.grid.cell(wallCol, wallRow).hasIntactWall)
        val wallX = engine.state.grid.colToCenterX(wallCol)
        val wallY = engine.state.grid.rowToCenterY(wallRow)
        val sapper = engine.fleetSystem.spawnSapperImmediate(engine.state, wallX - 32f, wallY)
        assertTrue(engine.fireAt(wallX, wallY))

        repeat(80) { engine.fixedStep() }

        assertTrue("Friendly wall must remain completely intact (friendly fire OFF)", engine.state.grid.cell(wallCol, wallRow).hasIntactWall)
        assertFalse("36u splash must kill inland Shore Sapper cleanly", sapper.alive)
        assertEquals(1, engine.state.sappersKilledTotal)
    }

    @Test
    fun allFiveThreatsBehaveDistinctlyIncludingOneHpBreachesCratersSappersAndPowderChain() {
        val engine = startBattleEngine(seed = 202L)
        engine.fleetSystem.reset(202L)

        // 1. Coral Sloop: 1 direct hit sinks it, and 1 enemy shot breaches 1-HP starter wall!
        val keepSpec = engine.state.keeps[1].spec
        val eastWallCol = keepSpec.starterRingCol + Tuning.STARTER_RING_SIZE_TILES - 1
        val midWallRow = keepSpec.starterRingRow + 2
        val wallCell = engine.state.grid.cell(eastWallCol, midWallRow)
        assertTrue(wallCell.hasIntactWall)
        assertEquals(WallMaterial.TIMBER_1HP, wallCell.wallMaterial)
        assertEquals(1, wallCell.wallHp)

        engine.ballistics.fireEnemyShell(
            state = engine.state,
            startX = 720f,
            startY = 240f,
            targetCol = eastWallCol,
            targetRow = midWallRow,
            leavesCrater = false,
            isSiegeBomb = false,
        )
        repeat(100) { engine.ballistics.step(engine.state, engine.enclosureSystem, Tuning.FIXED_TIMESTEP) }
        assertFalse("Single enemy shell must breach 1-HP starter wall immediately", wallCell.hasIntactWall)

        val sloop = engine.fleetSystem.spawnShipImmediate(engine.state, ShipKind.CORAL_SLOOP, x = 680f, y = 220f)
        assertTrue(engine.fireAt(sloop.x, sloop.y))
        repeat(90) { engine.ballistics.step(engine.state, engine.enclosureSystem, Tuning.FIXED_TIMESTEP) }
        assertFalse("Coral Sloop sinks in 1 direct hit", sloop.alive)

        // 2. Brass Brigantine: survives 1 direct hit, sinks on 2nd; fires staggered 2-shell broadside.
        for (c in engine.state.cannons) c.reloadRemaining = 0f
        val brig = engine.fleetSystem.spawnShipImmediate(engine.state, ShipKind.BRASS_BRIGANTINE, x = 720f, y = 240f)
        brig.fireCooldown = 0.05f
        repeat(40) { engine.fleetSystem.step(engine.state, engine.ballistics, engine.enclosureSystem, Tuning.FIXED_TIMESTEP) }
        assertTrue(
            "Brigantine should launch 2-shell broadside salvo",
            engine.ballistics.activeShellCount(engine.state, Side.ENEMY) >= 2,
        )
        engine.ballistics.clearAllShells(engine.state)
        assertTrue(engine.fireAt(brig.x, brig.y))
        repeat(90) { engine.ballistics.step(engine.state, engine.enclosureSystem, Tuning.FIXED_TIMESTEP) }
        assertTrue("Brigantine survives 1st direct hit (1 HP left)", brig.alive)
        for (c in engine.state.cannons) c.reloadRemaining = 0f
        assertTrue(engine.fireAt(brig.x, brig.y))
        repeat(90) { engine.ballistics.step(engine.state, engine.enclosureSystem, Tuning.FIXED_TIMESTEP) }
        assertFalse("Brigantine sinks on 2nd direct hit", brig.alive)

        // 3. Ironclad Mortar Barge: 4 HP standard, Siege Bomb breaches 1-HP wall and leaves Scorch Crater.
        val ironclad = engine.fleetSystem.spawnShipImmediate(engine.state, ShipKind.IRONCLAD_MORTAR_BARGE, x = 740f, y = 240f)
        repeat(3) {
            engine.state.cannons.forEach { it.reloadRemaining = 0f }
            assertTrue(engine.fireAt(ironclad.x, ironclad.y))
            repeat(90) { engine.ballistics.step(engine.state, engine.enclosureSystem, Tuning.FIXED_TIMESTEP) }
        }
        assertTrue("Ironclad survives 3 direct hits (1.0 HP left)", ironclad.alive)
        engine.state.cannons.forEach { it.reloadRemaining = 0f }
        assertTrue(engine.fireAt(ironclad.x, ironclad.y))
        repeat(90) { engine.ballistics.step(engine.state, engine.enclosureSystem, Tuning.FIXED_TIMESTEP) }
        assertFalse("Ironclad sinks on 4th direct hit", ironclad.alive)

        val wallCell2 = engine.state.grid.cell(eastWallCol, midWallRow + 1)
        assertTrue(wallCell2.hasIntactWall)
        engine.ballistics.fireEnemyShell(
            state = engine.state,
            startX = 740f,
            startY = 260f,
            targetCol = eastWallCol,
            targetRow = midWallRow + 1,
            leavesCrater = true,
            isSiegeBomb = true,
        )
        repeat(100) { engine.ballistics.step(engine.state, engine.enclosureSystem, Tuning.FIXED_TIMESTEP) }
        assertFalse("Siege bomb breaches 1-HP wall", wallCell2.hasIntactWall)
        assertTrue("Siege bomb leaves Scorch Crater", wallCell2.hasCrater)
        assertFalse("Crater blocks wall rebuild", wallCell2.isBuildableForWall())

        // 4. Corsair Landing Craft beaches & spawns Shore Sapper that blasts a 2-tile wall breach!
        val wallsBefore = engine.state.grid.cells.count { it.hasIntactWall }
        val craft = engine.fleetSystem.spawnShipImmediate(engine.state, ShipKind.CORSAIR_LANDING_CRAFT, x = 620f, y = 210f)
        repeat(240) {
            engine.fleetSystem.step(engine.state, engine.ballistics, engine.enclosureSystem, Tuning.FIXED_TIMESTEP)
        }
        assertTrue("Landing Craft should beach on shore", craft.beached)
        assertTrue(
            "Shore Sapper should breach 2 wall tiles",
            engine.state.grid.cells.count { it.hasIntactWall } <= wallsBefore - 2,
        )

        // 5. Powder Fire-Ship: sinking at sea triggers 96u Powder-Chain explosion!
        engine.state.ships.clear()
        engine.state.cannons.forEach { it.reloadRemaining = 0f }
        val fireShip = engine.fleetSystem.spawnShipImmediate(engine.state, ShipKind.POWDER_FIRE_SHIP, x = 680f, y = 220f)
        val nearbyBrig = engine.fleetSystem.spawnShipImmediate(engine.state, ShipKind.BRASS_BRIGANTINE, x = 730f, y = 220f)

        assertTrue(engine.fireAt(fireShip.x, fireShip.y))
        repeat(90) { engine.ballistics.step(engine.state, engine.enclosureSystem, Tuning.FIXED_TIMESTEP) }
        assertFalse("Fire-Ship sunk at sea", fireShip.alive)
        assertFalse("Nearby 2-HP Brigantine within 96u sunk by Powder-Chain blast", nearbyBrig.alive)
        assertEquals(1, engine.state.powderChainsTriggered)
    }

    @Test
    fun fireShipReachingShoreBlastsTwoByTwoCrater() {
        val engine = startBattleEngine()
        val fireShip = engine.fleetSystem.spawnShipImmediate(engine.state, ShipKind.POWDER_FIRE_SHIP, x = 620f, y = 210f)
        repeat(180) {
            engine.fleetSystem.step(engine.state, engine.ballistics, engine.enclosureSystem, Tuning.FIXED_TIMESTEP)
        }
        assertTrue("Fire-Ship reaches shore and detonates", fireShip.beached)
        assertFalse(fireShip.alive)
        val craterCount = engine.state.grid.cells.count { it.hasCrater }
        assertTrue("Fire-Ship shore blast must stamp 2x2 crater (expected >= 2, got $craterCount)", craterCount >= 2)
    }

    @Test
    fun navalFiringLanesGiveAllThreeMapsCleanApproachAndStandoffWater() {
        for (mapIdx in 0 until HarborMapCatalog.MAP_COUNT) {
            val engine = IronQuayEngine(seed = 400L + mapIdx)
            engine.startMatch(mapIndex = mapIdx, seed = 400L + mapIdx)
            val map = HarborMapCatalog.mapAt(mapIdx)
            for (row in 2..(Tuning.GRID_ROWS - 3)) {
                val shoreX = (map.landMaxColByRow[row] + 1) * Tuning.TILE_SIZE
                val y = engine.state.grid.rowToCenterY(row)
                val sloop = engine.fleetSystem.spawnShipImmediate(engine.state, ShipKind.CORAL_SLOOP, y = y)
                val brig = engine.fleetSystem.spawnShipImmediate(engine.state, ShipKind.BRASS_BRIGANTINE, y = y)
                val ironclad = engine.fleetSystem.spawnShipImmediate(engine.state, ShipKind.IRONCLAD_MORTAR_BARGE, y = y)

                assertTrue("Sloop anchorX off map $mapIdx row $row", sloop.anchorX in (shoreX + 100f)..(Tuning.PLAYFIELD_WIDTH - 48f))
                assertTrue("Brig anchorX off map $mapIdx row $row", brig.anchorX in (shoreX + 95f)..(Tuning.PLAYFIELD_WIDTH - 56f))
                assertTrue("Ironclad anchorX off map $mapIdx row $row", ironclad.anchorX in (shoreX + 145f)..(Tuning.PLAYFIELD_WIDTH - 56f))
                engine.state.ships.clear()
            }
        }
    }

    @Test
    fun sloopTakesTwoSplashHitsAndSapperDestroysExposedCannonWhenUnwalled() {
        val engine = startBattleEngine()

        val sloop = engine.fleetSystem.spawnShipImmediate(engine.state, ShipKind.CORAL_SLOOP, x = 600f, y = 220f)
        val splashX = sloop.x
        val splashY = sloop.y + sloop.height * 0.5f + 28f
        assertTrue(engine.fireAt(splashX, splashY))
        repeat(90) { engine.ballistics.step(engine.state, engine.enclosureSystem, Tuning.FIXED_TIMESTEP) }
        assertTrue("Sloop survives 1 splash hit at 0.5 HP", sloop.alive)
        assertEquals(0.5f, sloop.hp, 0.01f)

        engine.state.cannons.forEach { it.reloadRemaining = 0f }
        assertTrue(engine.fireAt(splashX, splashY))
        repeat(90) { engine.ballistics.step(engine.state, engine.enclosureSystem, Tuning.FIXED_TIMESTEP) }
        assertFalse("Sloop sinks on 2nd splash hit", sloop.alive)

        engine.state.grid.cells.forEach { it.clearWall() }
        val cannonsBefore = engine.state.aliveCannonCount()
        assertTrue(cannonsBefore > 0)
        val targetCannon = engine.state.cannons.first { it.alive }
        engine.fleetSystem.spawnSapperImmediate(engine.state, targetCannon.centerX + 40f, targetCannon.centerY)
        repeat(180) {
            engine.fleetSystem.step(engine.state, engine.ballistics, engine.enclosureSystem, Tuning.FIXED_TIMESTEP)
        }
        assertEquals("Exposed cannon destroyed by Shore Sapper", cannonsBefore - 1, engine.state.aliveCannonCount())
    }

    @Test
    fun cannonRecoilReadyFlashAndShipSinkBreachHitstopTriggerDeterministically() {
        val engine = startBattleEngine(seed = 303L)
        // Keep an enemy ship on screen so Battle doesn't clear early before 1.60s reload completes.
        val anchorShip = engine.fleetSystem.spawnShipImmediate(engine.state, ShipKind.IRONCLAD_MORTAR_BARGE, 760f, 380f)
        anchorShip.fireCooldown = 99f
        assertTrue(engine.fireAt(600f, 120f))
        val cannon = engine.state.cannons.first { it.reloadRemaining > 0f }
        assertEquals(Tuning.CANNON_RECOIL_SECONDS, cannon.recoilTimer, 0.001f)
        assertEquals(0f, cannon.readyFlashTimer, 0.001f)

        // Step past recoil (0.22s) and through reload (1.60s) -> readyFlashTimer sparks cleanly.
        var sawReadyFlash = false
        repeat(120) {
            engine.fixedStep()
            if (cannon.readyFlashTimer > 0f) sawReadyFlash = true
        }
        assertEquals(0f, cannon.recoilTimer, 0.001f)
        assertTrue("Cannon must trigger readyFlashTimer when reload completes", sawReadyFlash)
        engine.state.ships.clear()

        // Brigantine sink triggers ship-sink hitstop & shake.
        val brig = engine.fleetSystem.spawnShipImmediate(engine.state, ShipKind.BRASS_BRIGANTINE, 600f, 220f)
        brig.hp = 1.0f
        engine.state.hitstopTimer = 0f
        engine.state.screenShake = 0f
        engine.state.cannons.forEach { it.reloadRemaining = 0f }
        assertTrue(engine.fireAt(brig.x, brig.y))
        repeat(90) { engine.ballistics.step(engine.state, engine.enclosureSystem, Tuning.FIXED_TIMESTEP) }
        assertFalse(brig.alive)
        assertTrue(engine.state.hitstopTimer >= Tuning.HITSTOP_SHIP_SINK_SECONDS - 0.001f)
        assertTrue(engine.state.screenShake >= Tuning.SHAKE_BRIG_SINK - 0.01f)

        // Ironclad sink triggers heavy hitstop & shake.
        val ironclad = engine.fleetSystem.spawnShipImmediate(engine.state, ShipKind.IRONCLAD_MORTAR_BARGE, 600f, 220f)
        ironclad.hp = 1.0f
        engine.state.hitstopTimer = 0f
        engine.state.screenShake = 0f
        engine.state.cannons.forEach { it.reloadRemaining = 0f }
        assertTrue(engine.fireAt(ironclad.x, ironclad.y))
        repeat(90) { engine.ballistics.step(engine.state, engine.enclosureSystem, Tuning.FIXED_TIMESTEP) }
        assertFalse(ironclad.alive)
        assertTrue(engine.state.hitstopTimer >= Tuning.HITSTOP_HEAVY_SINK_SECONDS - 0.001f)
        assertTrue(engine.state.screenShake >= Tuning.SHAKE_IRONCLAD_SINK - 0.01f)

        // Enemy wall breach triggers breach hitstop & shake.
        val keepSpec = engine.state.keeps[1].spec
        val breachCol = keepSpec.starterRingCol + Tuning.STARTER_RING_SIZE_TILES - 1
        val breachRow = keepSpec.starterRingRow + 2
        engine.state.hitstopTimer = 0f
        engine.state.screenShake = 0f
        engine.ballistics.fireEnemyShell(engine.state, 720f, 240f, breachCol, breachRow, leavesCrater = false, isSiegeBomb = false)
        repeat(100) { engine.ballistics.step(engine.state, engine.enclosureSystem, Tuning.FIXED_TIMESTEP) }
        assertTrue(engine.state.hitstopTimer >= Tuning.HITSTOP_BREACH_SECONDS - 0.001f)
        assertTrue(engine.state.screenShake >= Tuning.SHAKE_WALL_BREACH - 0.01f)
    }

    @Test
    fun waveSchedulesEscalateSmoothlyAndEscortFireShipsWithinPowderChainRange() {
        var prevTotalHp = 0f
        for (wave in 1..Tuning.TOTAL_WAVES) {
            val schedule = NavalFleetSystem.buildWaveSchedule(wave)
            assertTrue("Wave $wave must schedule ships", schedule.isNotEmpty())
            val battleDur = Tuning.battleDuration(wave)
            var lastT = 0f
            var totalHp = 0f
            for (s in schedule) {
                assertTrue("Wave $wave spawn times must be non-decreasing", s.spawnAtElapsed >= lastT)
                assertTrue("Wave $wave last spawn must leave >= 12s before ceasefire", s.spawnAtElapsed <= battleDur - 12f)
                assertTrue("Wave $wave preferredRow in playable sea rows", s.preferredRow in 2..(Tuning.GRID_ROWS - 3))
                lastT = s.spawnAtElapsed
                totalHp += s.kind.maxHp
            }
            assertTrue("Wave $wave total HP ($totalHp) must escalate over wave ${wave - 1} ($prevTotalHp)", totalHp > prevTotalHp)
            prevTotalHp = totalHp

            if (wave >= 3) {
                val hasEscortedFireShip = schedule.any { fire ->
                    fire.kind == ShipKind.POWDER_FIRE_SHIP &&
                        schedule.any { escort ->
                            escort !== fire &&
                                kotlin.math.abs(escort.spawnAtElapsed - fire.spawnAtElapsed) <= 1.0f &&
                                kotlin.math.abs(escort.preferredRow - fire.preferredRow) <= 2
                        }
                }
                assertTrue("Wave $wave must pair at least one Fire-Ship with an escort for Powder-Chain play", hasEscortedFireShip)
            }
        }
    }

    @Test
    fun campaignLevelsRampWaveSchedulesWhilePreservingCeasefireBuffer() {
        for (wave in 1..Tuning.TOTAL_WAVES) {
            val l1 = NavalFleetSystem.buildWaveSchedule(wave, mapIndex = 0)
            val l2 = NavalFleetSystem.buildWaveSchedule(wave, mapIndex = 1)
            val l3 = NavalFleetSystem.buildWaveSchedule(wave, mapIndex = 2)
            assertTrue("Level 2 wave $wave must add ships over Level 1", l2.size > l1.size)
            assertTrue("Level 3 wave $wave must add ships over Level 2", l3.size > l2.size)
            val l1Hp = l1.sumOf { it.kind.maxHp.toDouble() }
            val l2Hp = l2.sumOf { it.kind.maxHp.toDouble() }
            val l3Hp = l3.sumOf { it.kind.maxHp.toDouble() }
            assertTrue("Level 2 wave $wave total HP must exceed Level 1", l2Hp > l1Hp)
            assertTrue("Level 3 wave $wave total HP must exceed Level 2", l3Hp > l2Hp)

            val battleDur = Tuning.battleDuration(wave)
            for (lvl in 1..2) {
                val sched = if (lvl == 1) l2 else l3
                var lastT = 0f
                for (s in sched) {
                    assertTrue("Level ${lvl + 1} wave $wave spawn times must be non-decreasing", s.spawnAtElapsed >= lastT)
                    assertTrue("Level ${lvl + 1} wave $wave last spawn must leave >= 12s before ceasefire", s.spawnAtElapsed <= battleDur - 12f)
                    lastT = s.spawnAtElapsed
                }
            }
        }
    }
}
