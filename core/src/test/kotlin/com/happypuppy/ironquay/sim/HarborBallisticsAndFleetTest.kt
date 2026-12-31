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
        val wallCol = 5
        val wallRow = 10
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
        val wallCell = engine.state.grid.cell(10, 7)
        assertTrue(wallCell.hasIntactWall)
        assertEquals(WallMaterial.TIMBER_1HP, wallCell.wallMaterial)
        assertEquals(1, wallCell.wallHp)

        engine.ballistics.fireEnemyShell(
            state = engine.state,
            startX = 620f,
            startY = 240f,
            targetCol = 10,
            targetRow = 7,
            leavesCrater = false,
            isSiegeBomb = false,
        )
        repeat(100) { engine.ballistics.step(engine.state, engine.enclosureSystem, Tuning.FIXED_TIMESTEP) }
        assertFalse("Single enemy shell must breach 1-HP starter wall immediately", wallCell.hasIntactWall)

        val sloop = engine.fleetSystem.spawnShipImmediate(engine.state, ShipKind.CORAL_SLOOP, x = 580f, y = 220f)
        assertTrue(engine.fireAt(sloop.x, sloop.y))
        repeat(90) { engine.ballistics.step(engine.state, engine.enclosureSystem, Tuning.FIXED_TIMESTEP) }
        assertFalse("Coral Sloop sinks in 1 direct hit", sloop.alive)

        // 2. Brass Brigantine: survives 1 direct hit, sinks on 2nd; fires staggered 2-shell broadside.
        for (c in engine.state.cannons) c.reloadRemaining = 0f
        val brig = engine.fleetSystem.spawnShipImmediate(engine.state, ShipKind.BRASS_BRIGANTINE, x = 620f, y = 240f)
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
        val ironclad = engine.fleetSystem.spawnShipImmediate(engine.state, ShipKind.IRONCLAD_MORTAR_BARGE, x = 660f, y = 240f)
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

        val wallCell2 = engine.state.grid.cell(10, 8)
        assertTrue(wallCell2.hasIntactWall)
        engine.ballistics.fireEnemyShell(
            state = engine.state,
            startX = 640f,
            startY = 260f,
            targetCol = 10,
            targetRow = 8,
            leavesCrater = true,
            isSiegeBomb = true,
        )
        repeat(100) { engine.ballistics.step(engine.state, engine.enclosureSystem, Tuning.FIXED_TIMESTEP) }
        assertFalse("Siege bomb breaches 1-HP wall", wallCell2.hasIntactWall)
        assertTrue("Siege bomb leaves Scorch Crater", wallCell2.hasCrater)
        assertFalse("Crater blocks wall rebuild", wallCell2.isBuildableForWall())

        // 4. Corsair Landing Craft beaches & spawns Shore Sapper that blasts a 2-tile wall breach!
        val wallsBefore = engine.state.grid.cells.count { it.hasIntactWall }
        val craft = engine.fleetSystem.spawnShipImmediate(engine.state, ShipKind.CORSAIR_LANDING_CRAFT, x = 440f, y = 210f)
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
        val fireShip = engine.fleetSystem.spawnShipImmediate(engine.state, ShipKind.POWDER_FIRE_SHIP, x = 600f, y = 220f)
        val nearbyBrig = engine.fleetSystem.spawnShipImmediate(engine.state, ShipKind.BRASS_BRIGANTINE, x = 650f, y = 220f)

        assertTrue(engine.fireAt(fireShip.x, fireShip.y))
        repeat(90) { engine.ballistics.step(engine.state, engine.enclosureSystem, Tuning.FIXED_TIMESTEP) }
        assertFalse("Fire-Ship sunk at sea", fireShip.alive)
        assertFalse("Nearby 2-HP Brigantine within 96u sunk by Powder-Chain blast", nearbyBrig.alive)
        assertEquals(1, engine.state.powderChainsTriggered)
    }

    @Test
    fun fireShipReachingShoreBlastsTwoByTwoCrater() {
        val engine = startBattleEngine()
        val fireShip = engine.fleetSystem.spawnShipImmediate(engine.state, ShipKind.POWDER_FIRE_SHIP, x = 440f, y = 210f)
        repeat(180) {
            engine.fleetSystem.step(engine.state, engine.ballistics, engine.enclosureSystem, Tuning.FIXED_TIMESTEP)
        }
        assertTrue("Fire-Ship reaches shore and detonates", fireShip.beached)
        assertFalse(fireShip.alive)
        val craterCount = engine.state.grid.cells.count { it.hasCrater }
        assertTrue("Fire-Ship shore blast must stamp 2x2 crater (expected >= 2, got $craterCount)", craterCount >= 2)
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
}
