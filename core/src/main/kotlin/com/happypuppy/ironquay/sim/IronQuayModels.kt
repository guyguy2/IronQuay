package com.happypuppy.ironquay.sim

/**
 * Core pure-Kotlin enums, entities, grid structures, and deterministic RNG for Iron Quay.
 *
 * Zero `android.*` or `com.badlogic.gdx.*` imports.
 */
enum class HarborPhase {
    TITLE,
    SELECT_KEEP,
    ARM,
    BATTLE,
    REPAIR,
    PAUSED,
    VICTORY,
    OVERRUN,
}

enum class Side {
    PLAYER,
    ENEMY,
}

enum class TileTerrain {
    LAND,
    SHORE,
    WATER,
}

enum class WallMaterial(val maxHp: Int) {
    NONE(0),
    TIMBER_1HP(Tuning.WALL_TIMBER_HP),
    BRASS_2HP(Tuning.WALL_BRASS_HP),
}

enum class ShipKind(
    val displayName: String,
    val width: Float,
    val height: Float,
    val maxHp: Float,
    val speed: Float,
    val scoreValue: Int,
) {
    CORAL_SLOOP(
        "Coral Sloop",
        Tuning.SLOOP_WIDTH,
        Tuning.SLOOP_HEIGHT,
        Tuning.SLOOP_HP,
        Tuning.SLOOP_SPEED,
        Tuning.SLOOP_SCORE,
    ),
    BRASS_BRIGANTINE(
        "Brass Brigantine",
        Tuning.BRIGANTINE_WIDTH,
        Tuning.BRIGANTINE_HEIGHT,
        Tuning.BRIGANTINE_HP,
        Tuning.BRIGANTINE_SPEED,
        Tuning.BRIGANTINE_SCORE,
    ),
    IRONCLAD_MORTAR_BARGE(
        "Ironclad Mortar Barge",
        Tuning.IRONCLAD_WIDTH,
        Tuning.IRONCLAD_HEIGHT,
        Tuning.IRONCLAD_HP,
        Tuning.IRONCLAD_SPEED,
        Tuning.IRONCLAD_SCORE,
    ),
    CORSAIR_LANDING_CRAFT(
        "Corsair Landing Craft",
        Tuning.LANDING_CRAFT_WIDTH,
        Tuning.LANDING_CRAFT_HEIGHT,
        Tuning.LANDING_CRAFT_HP,
        Tuning.LANDING_CRAFT_SPEED,
        Tuning.LANDING_CRAFT_SCORE,
    ),
    POWDER_FIRE_SHIP(
        "Powder Fire-Ship",
        Tuning.FIRE_SHIP_WIDTH,
        Tuning.FIRE_SHIP_HEIGHT,
        Tuning.FIRE_SHIP_HP,
        Tuning.FIRE_SHIP_SPEED,
        Tuning.FIRE_SHIP_SCORE,
    ),
}

enum class PolyominoKind(val displayName: String, val isSmallGuardEligible: Boolean) {
    SINGLE_1X1("1x1", true),
    DOMINO_1X2("1x2", true),
    BAR_1X3("1x3", false),
    SQUARE_2X2("2x2", false),
    CORNER_L3("L-3", false),
    HOOK_L4("L-4", false),
    TEE_T4("T-4", false),
    ZIG_Z4("Z-4", false),
    ARCH_U5("U-5", false),
    PLUS_5("Plus-5", false),
}

enum class SimAudioEvent {
    MATCH_READY,
    PHASE_ARM,
    CANNON_FIRE,
    MORTAR_FIRE,
    SHELL_IMPACT,
    SHIELD_BLOCK,
    SHIELD_BREAK,
    FLAK_INTERCEPT,
    WALL_PLACE,
    WALL_ENCLOSED,
    COURTYARD_EXPANDED,
    BRASS_REWARD_EARNED,
    COUNTDOWN_TICK,
    BREACH_ALARM,
    SALVO_HORN,
    WALL_SCRAP,
    WAVE_START,
    WAVE_CLEAR,
    CEASEFIRE,
    PHASE_REPAIR,
    VICTORY,
    DEFEAT,
}

enum class VfxKind {
    MUZZLE_FLASH,
    SHELL_SPLASH_WATER,
    SHELL_IMPACT_LAND,
    WALL_DAMAGED,
    WALL_BREACHED,
    POWDER_CHAIN_BLAST,
    COURTYARD_SEALED,
    SAPPER_BLAST,
    SHIP_SUNK,
}

data class SimAudioCue(
    val event: SimAudioEvent,
    val side: Side,
    val worldX: Float,
)

data class VfxEvent(
    val kind: VfxKind,
    val x: Float,
    val y: Float,
    val radius: Float = 24f,
    val colorHex: Int = 0,
)

data class GridCoord(val col: Int, val row: Int)

data class IronQuaySettings(
    val sfxEnabled: Boolean = true,
    val musicEnabled: Boolean = true,
    val voiceEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val reducedMotion: Boolean = false,
    val tapPlaceWalls: Boolean = false,
    val reticleAiming: Boolean = false,
    val leftHandedDock: Boolean = false,
)

data class IronQuaySaveData(
    val bestWave: Int = 0,
    val bestScore: Int = 0,
    val victories: Int = 0,
    val runsPlayed: Int = 0,
    val selectedMapIndex: Int = 0,
    val settings: IronQuaySettings = IronQuaySettings(),
)

/**
 * Deterministic SplitMix64-seeded XorShift64* PRNG with zero heap allocations.
 */
class SimRng(seed: Long = DEFAULT_SEED) {
    private var state: Long = splitMix64(if (seed == 0L) DEFAULT_SEED else seed)

    fun reset(seed: Long) {
        state = splitMix64(if (seed == 0L) DEFAULT_SEED else seed)
    }

    fun nextLong(): Long {
        var x = state
        x = x xor (x ushr 12)
        x = x xor (x shl 25)
        x = x xor (x ushr 27)
        state = x
        return x * 2685821657736338717L
    }

    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be > 0, got $bound" }
        val r = (nextLong() ushr 1)
        return (r % bound.toLong()).toInt()
    }

    fun nextFloat(): Float {
        val bits = (nextLong() ushr 40).toInt()
        return bits / 16777216f
    }

    fun nextFloat(min: Float, max: Float): Float = min + (max - min) * nextFloat()

    companion object {
        const val DEFAULT_SEED = 0x51A7B3C9D4E2F105L

        private fun splitMix64(seed: Long): Long {
            var z = seed + -7046029254386353131L
            z = (z xor (z ushr 30)) * -4658895280553007687L
            z = (z xor (z ushr 27)) * -7723592293110705685L
            val mixed = z xor (z ushr 31)
            return if (mixed == 0L) 0x9E3779B97F4A7C15UL.toLong() else mixed
        }
    }
}

class GridCell(
    val col: Int,
    val row: Int,
    var terrain: TileTerrain = TileTerrain.LAND,
) {
    var wallMaterial: WallMaterial = WallMaterial.NONE
    var wallHp: Int = 0
    var autoTileMask: Int = 0
    var craterWavesRemaining: Int = 0
    var componentId: Int = -1
    var isEnclosed: Boolean = false
    var isOutside: Boolean = true
    var isBreachHint: Boolean = false
    var keepId: Int = -1
    var cannonId: Int = -1

    val isLand: Boolean get() = terrain != TileTerrain.WATER
    val isWater: Boolean get() = terrain == TileTerrain.WATER
    val hasIntactWall: Boolean get() = wallMaterial != WallMaterial.NONE && wallHp > 0
    val hasCrater: Boolean get() = craterWavesRemaining > 0

    fun isBuildableForWall(): Boolean =
        isLand &&
            !hasIntactWall &&
            !hasCrater &&
            keepId < 0 &&
            cannonId < 0

    fun isFreeForCannon(): Boolean =
        isLand &&
            isEnclosed &&
            !hasIntactWall &&
            !hasCrater &&
            keepId < 0 &&
            cannonId < 0

    fun placeWall(material: WallMaterial) {
        wallMaterial = material
        wallHp = material.maxHp
    }

    fun clearWall() {
        wallMaterial = WallMaterial.NONE
        wallHp = 0
        autoTileMask = 0
    }

    fun resetDynamicState() {
        wallMaterial = WallMaterial.NONE
        wallHp = 0
        autoTileMask = 0
        craterWavesRemaining = 0
        componentId = -1
        isEnclosed = false
        isOutside = true
        isBreachHint = false
        keepId = -1
        cannonId = -1
    }
}

class HarborGrid(
    val cols: Int = Tuning.GRID_COLS,
    val rows: Int = Tuning.GRID_ROWS,
) {
    val cells: Array<GridCell> = Array(cols * rows) { idx ->
        GridCell(col = idx % cols, row = idx / cols)
    }

    val cellCount: Int get() = cells.size

    fun inBounds(col: Int, row: Int): Boolean = col in 0 until cols && row in 0 until rows

    fun index(col: Int, row: Int): Int = row * cols + col

    fun cell(col: Int, row: Int): GridCell = cells[row * cols + col]

    fun cellOrNull(col: Int, row: Int): GridCell? =
        if (inBounds(col, row)) cells[row * cols + col] else null

    fun colToCenterX(col: Int): Float = col * Tuning.TILE_SIZE + Tuning.TILE_SIZE * 0.5f

    fun rowToCenterY(row: Int): Float = row * Tuning.TILE_SIZE + Tuning.TILE_SIZE * 0.5f

    fun worldToCol(x: Float): Int = kotlin.math.floor(x / Tuning.TILE_SIZE).toInt()

    fun worldToRow(y: Float): Int = kotlin.math.floor(y / Tuning.TILE_SIZE).toInt()
}

data class KeepSpec(
    val id: Int,
    val name: String,
    val col: Int,
    val row: Int,
    val starterRingCol: Int,
    val starterRingRow: Int,
    val starterCannonPads: List<GridCoord>,
)

class KeepEntity(
    val spec: KeepSpec,
) {
    val id: Int get() = spec.id
    val name: String get() = spec.name
    val col: Int get() = spec.col
    val row: Int get() = spec.row
    val centerX: Float get() = (col + 1f) * Tuning.TILE_SIZE
    val centerY: Float get() = (row + 1f) * Tuning.TILE_SIZE

    var isHomeKeep: Boolean = false
    var isEnclosed: Boolean = false
    var wasEnclosedLastEval: Boolean = false
    var hasBonusBrassRewarded: Boolean = false
    var componentId: Int = -1
}

class CannonEntity(
    val id: Int,
    val col: Int,
    val row: Int,
) {
    val centerX: Float get() = (col + 1f) * Tuning.TILE_SIZE
    val centerY: Float get() = (row + 1f) * Tuning.TILE_SIZE

    var alive: Boolean = true
    var active: Boolean = true
    var reloadRemaining: Float = 0f
    var recoilTimer: Float = 0f
    var readyFlashTimer: Float = 0f
    var activeShellCount: Int = 0
    var componentId: Int = -1
    var aimAngleRad: Float = 0f

    fun isReadyToFire(): Boolean = alive && active && reloadRemaining <= 0f && activeShellCount == 0
}

class ShipEntity(
    val id: Int,
    val kind: ShipKind,
    var x: Float,
    var y: Float,
    var anchorX: Float,
    var anchorY: Float,
    var fireCooldown: Float,
    var patrolDirY: Float = 1f,
) {
    val width: Float get() = kind.width
    val height: Float get() = kind.height
    val maxHp: Float get() = kind.maxHp

    var hp: Float = kind.maxHp
    var vx: Float = -kind.speed
    var vy: Float = 0f
    var headingRad: Float = kotlin.math.PI.toFloat()
    var alive: Boolean = true
    var beached: Boolean = false
    var salvoPending: Int = 0
    var salvoDelay: Float = 0f
    var zigzagTimer: Float = 0f
    var orbitPhase: Float = 0f
    var hitFlashTimer: Float = 0f
    var targetWallCol: Int = -1
    var targetWallRow: Int = -1
}

class SapperEntity(
    val id: Int,
    var x: Float,
    var y: Float,
) {
    var hp: Float = Tuning.SAPPER_HP
    var alive: Boolean = true
    var targetCol: Int = -1
    var targetRow: Int = -1
    var targetCannonId: Int = -1
    var armingTimer: Float = 0f
    var isArming: Boolean = false
}

class ShellEntity {
    var active: Boolean = false
    var id: Int = 0
    var side: Side = Side.PLAYER
    var sourceCannonId: Int = -1
    var startX: Float = 0f
    var startY: Float = 0f
    var targetX: Float = 0f
    var targetY: Float = 0f
    var x: Float = 0f
    var y: Float = 0f
    var z: Float = 0f
    var elapsed: Float = 0f
    var duration: Float = 1f
    var apexHeight: Float = Tuning.SHELL_ARC_APEX_MIN
    var damage: Float = Tuning.SHELL_PLAYER_DIRECT_DAMAGE
    var splashRadius: Float = Tuning.SHELL_SPLASH_RADIUS
    var leavesCrater: Boolean = false
    var isSiegeBomb: Boolean = false
    var targetWallCol: Int = -1
    var targetWallRow: Int = -1

    fun reset() {
        active = false
        id = 0
        side = Side.PLAYER
        sourceCannonId = -1
        startX = 0f
        startY = 0f
        targetX = 0f
        targetY = 0f
        x = 0f
        y = 0f
        z = 0f
        elapsed = 0f
        duration = 1f
        apexHeight = Tuning.SHELL_ARC_APEX_MIN
        damage = Tuning.SHELL_PLAYER_DIRECT_DAMAGE
        splashRadius = Tuning.SHELL_SPLASH_RADIUS
        leavesCrater = false
        isSiegeBomb = false
        targetWallCol = -1
        targetWallRow = -1
    }
}

data class PolyominoPiece(
    val kind: PolyominoKind,
    val rotationSteps: Int = 0,
    val material: WallMaterial = WallMaterial.TIMBER_1HP,
) {
    fun rotatedCw(): PolyominoPiece = copy(rotationSteps = (rotationSteps + 1) and 3)
}

data class GhostPlacement(
    val anchorCol: Int,
    val anchorRow: Int,
    val piece: PolyominoPiece,
    val isValid: Boolean,
    val closesEnclosure: Boolean,
)

data class HarborMapSpec(
    val index: Int,
    val id: String,
    val displayName: String,
    val landMaxColByRow: IntArray,
    val keeps: List<KeepSpec>,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HarborMapSpec) return false
        return index == other.index &&
            id == other.id &&
            displayName == other.displayName &&
            landMaxColByRow.contentEquals(other.landMaxColByRow) &&
            keeps == other.keeps
    }

    override fun hashCode(): Int {
        var result = index
        result = 31 * result + id.hashCode()
        result = 31 * result + displayName.hashCode()
        result = 31 * result + landMaxColByRow.contentHashCode()
        result = 31 * result + keeps.hashCode()
        return result
    }
}

class HarborState(
    val grid: HarborGrid = HarborGrid(),
) {
    var mapIndex: Int = 0
    var mapId: String = ""
    var mapName: String = ""
    var phase: HarborPhase = HarborPhase.TITLE
    var phaseBeforePause: HarborPhase = HarborPhase.TITLE

    var wave: Int = 1
    var totalWaves: Int = Tuning.TOTAL_WAVES
    var phaseTimer: Float = 0f
    var phaseDuration: Float = 0f
    var elapsedMatchSeconds: Float = 0f
    var score: Int = 0
    var levelStartScore: Int = 0

    var selectedHomeKeepId: Int = -1
    var enclosedKeepCount: Int = 0
    var enclosedTileCount: Int = 0
    var pendingCannonsToPlace: Int = 0
    var hasOpenCannonPad: Boolean = false
    var earnedBrassWallCharges: Int = 0
    var combatBrassAwardedThisWave: Boolean = false

    var skipCooldown: Float = 0f
    var lastUrgencyTickSecond: Int = -1

    var activePiece: PolyominoPiece? = null
    var ghostPlacement: GhostPlacement? = null
    var ghostCursorCol: Float = 0f
    var ghostCursorRow: Float = 0f

    var hitstopTimer: Float = 0f
    var screenShake: Float = 0f
    var courtyardSealFlashTimer: Float = 0f

    var shipsSunkTotal: Int = 0
    var sappersKilledTotal: Int = 0
    var powderChainsTriggered: Int = 0
    var wallsPlacedTotal: Int = 0
    var brassWallsEarnedTotal: Int = 0
    var brassWallsPlacedTotal: Int = 0

    val keeps: MutableList<KeepEntity> = mutableListOf()
    val cannons: MutableList<CannonEntity> = mutableListOf()
    val ships: MutableList<ShipEntity> = mutableListOf()
    val sappers: MutableList<SapperEntity> = mutableListOf()
    val shellPool: Array<ShellEntity> = Array(Tuning.MAX_ACTIVE_SHELLS) { ShellEntity() }

    val breachHints: MutableList<GridCoord> = mutableListOf()
    val audioCues: MutableList<SimAudioCue> = mutableListOf()
    val vfxEvents: MutableList<VfxEvent> = mutableListOf()

    fun activeCannonCount(): Int {
        var count = 0
        for (i in cannons.indices) {
            val c = cannons[i]
            if (c.alive && c.active) count++
        }
        return count
    }

    fun aliveCannonCount(): Int {
        var count = 0
        for (i in cannons.indices) {
            if (cannons[i].alive) count++
        }
        return count
    }

    fun aliveShipCount(): Int {
        var count = 0
        for (i in ships.indices) {
            if (ships[i].alive) count++
        }
        return count
    }

    fun aliveSapperCount(): Int {
        var count = 0
        for (i in sappers.indices) {
            if (sappers[i].alive) count++
        }
        return count
    }

    fun hasNextHarbor(): Boolean = mapIndex + 1 < HarborMapCatalog.MAP_COUNT

    fun nextMapIndex(): Int = (mapIndex + 1).coerceAtMost(HarborMapCatalog.MAP_COUNT - 1)

    fun drainAudioCues(consumer: (SimAudioCue) -> Unit) {
        for (i in audioCues.indices) {
            consumer(audioCues[i])
        }
        audioCues.clear()
    }

    fun drainVfxEvents(consumer: (VfxEvent) -> Unit) {
        for (i in vfxEvents.indices) {
            consumer(vfxEvents[i])
        }
        vfxEvents.clear()
    }
}
