package com.happypuppy.ironquay.sim

import kotlin.math.roundToInt

/**
 * Pure-Kotlin gameplay tuning constants and Mediterranean Cliff Bastion palette anchors for Iron Quay.
 *
 * Zero `android.*` or `com.badlogic.gdx.*` imports so JVM unit tests and balance audits can read
 * these constants directly.
 */
object Tuning {
    // --- Virtual world & safe-area harbor layout (landscape ExtendViewport) ---
    const val VIRTUAL_WIDTH = 960f
    const val VIRTUAL_HEIGHT = 540f
    const val FIXED_TIMESTEP = 1f / 60f
    const val MAX_DT = 0.05f
    const val MAX_SUBSTEPS = 4

    const val GRID_COLS = 27
    const val GRID_ROWS = 15
    const val GRID_CELL_COUNT = GRID_COLS * GRID_ROWS // 405
    const val TILE_SIZE = 32f
    const val PLAYFIELD_WIDTH = GRID_COLS * TILE_SIZE // 864f (sim-space width)
    const val PLAYFIELD_HEIGHT = GRID_ROWS * TILE_SIZE // 480f (sim-space height)
    const val PLAYFIELD_SCREEN_WIDTH = 800f // Locked screen-space playfield frame width
    const val PLAYFIELD_SCREEN_HEIGHT = 448f // Locked screen-space playfield frame height
    const val DOCK_WIDTH = 128f
    const val TOP_BAR_HEIGHT = 56f

    const val MIN_TOUCH_TARGET = 48f
    const val MIN_CONTROL_GAP = 8f

    // --- Footprint & starter ring constants ---
    const val KEEP_SIZE_TILES = 2
    const val CANNON_SIZE_TILES = 2
    const val ENTITY_2X2_WORLD_SIZE = KEEP_SIZE_TILES * TILE_SIZE // 64f
    const val STARTER_RING_SIZE_TILES = 6
    const val STARTER_INTERIOR_SIZE_TILES = 4
    const val STARTER_CANNON_COUNT = 3
    const val MAX_CANNONS = 12
    const val MIN_KEEP_VERTICAL_MARGIN_ROWS = 2

    // --- Strict 3-phase wave counts & phase timers (seconds) ---
    const val TOTAL_WAVES = 5
    const val TOTAL_LEVELS = 3
    const val ARM_SECONDS = 12f
    private val BATTLE_SECONDS = floatArrayOf(28f, 32f, 35f, 38f, 40f)
    private val REPAIR_SECONDS = floatArrayOf(20f, 18f, 17f, 15f, 14f)
    private val LEVEL_REPAIR_PENALTY_SECONDS = floatArrayOf(0f, 1f, 2f)
    private val LEVEL_SCORE_MULTIPLIERS = floatArrayOf(1.0f, 1.25f, 1.5f)
    const val MIN_REPAIR_SECONDS = 12f
    const val WAVE_CLEAR_SETTLE_SECONDS = 0.55f

    fun campaignLevel(mapIndex: Int): Int = (mapIndex + 1).coerceIn(1, TOTAL_LEVELS)

    fun hasNextLevel(mapIndex: Int): Boolean = mapIndex + 1 < TOTAL_LEVELS

    fun battleDuration(wave: Int): Float {
        val idx = (wave - 1).coerceIn(0, BATTLE_SECONDS.lastIndex)
        return BATTLE_SECONDS[idx]
    }

    fun repairDuration(wave: Int, mapIndex: Int = 0): Float {
        val idx = (wave - 1).coerceIn(0, REPAIR_SECONDS.lastIndex)
        val lvlIdx = mapIndex.coerceIn(0, LEVEL_REPAIR_PENALTY_SECONDS.lastIndex)
        return (REPAIR_SECONDS[idx] - LEVEL_REPAIR_PENALTY_SECONDS[lvlIdx]).coerceAtLeast(MIN_REPAIR_SECONDS)
    }

    fun scoreMultiplier(mapIndex: Int): Float {
        val lvlIdx = mapIndex.coerceIn(0, LEVEL_SCORE_MULTIPLIERS.lastIndex)
        return LEVEL_SCORE_MULTIPLIERS[lvlIdx]
    }

    fun scaledScore(baseScore: Int, mapIndex: Int): Int =
        (baseScore * scoreMultiplier(mapIndex)).roundToInt()

    // --- Polyomino bag, 1-HP breachable walls, and breach hints ---
    const val BAG_DROUGHT_LIMIT = 4
    const val SKIP_COOLDOWN_SECONDS = 1.0f

    const val WALL_TIMBER_HP = 1
    const val WALL_BRASS_HP = 2
    const val BRASS_REWARD_MIN_WAVE = 3
    const val MAX_EARNED_BRASS_CHARGES = 2
    const val CRATER_DURATION_WAVES = 1
    const val MAX_BREACH_HINTS = 4
    const val COUNTDOWN_URGENCY_SECONDS = 5.0f

    // --- Cannons & 2.5D Ballistics ---
    const val CANNON_RELOAD_SECONDS = 1.60f
    const val SHELL_FLIGHT_MIN = 0.65f
    const val SHELL_FLIGHT_MAX = 1.15f

    const val HOLD_FIRE_INTERVAL_SECONDS = 0.22f
    const val HOLD_FIRE_MIN_INTERVAL_SECONDS = 0.11f
    const val CANNON_RECOIL_SECONDS = 0.22f
    const val CANNON_READY_FLASH_SECONDS = 0.24f
    const val CANNON_SELF_SAFE_RADIUS_TILES = 1.5f
    const val CANNON_SELF_SAFE_RADIUS_U = CANNON_SELF_SAFE_RADIUS_TILES * TILE_SIZE // 48f

    const val SHELL_DIRECT_HIT_RADIUS = 20f
    const val SHELL_SPLASH_RADIUS = 36f
    const val SHELL_PLAYER_DIRECT_DAMAGE = 1.0f
    const val SHELL_PLAYER_SPLASH_DAMAGE = 0.5f
    const val SHELL_ARC_APEX_MIN = 46f
    const val SHELL_ARC_APEX_MAX = 124f
    const val ENEMY_SHELL_FLIGHT_MIN = 0.85f
    const val ENEMY_SHELL_FLIGHT_MAX = 1.25f
    const val SIEGE_BOMB_FLIGHT_SECONDS = 1.30f
    const val MAX_ACTIVE_SHELLS = 64

    const val POWDER_CHAIN_RADIUS = 96f
    const val POWDER_CHAIN_DAMAGE = 2.0f

    // --- Naval Fleet & Shore Sapper Stats ---
    const val SLOOP_SPEED = 58f
    const val SLOOP_HP = 1.0f
    const val SLOOP_FIRE_INTERVAL = 4.5f
    const val SLOOP_WIDTH = 64f
    const val SLOOP_HEIGHT = 32f
    const val SLOOP_SCORE = 100

    const val BRIGANTINE_SPEED = 34f
    const val BRIGANTINE_HP = 2.0f
    const val BRIGANTINE_FIRE_INTERVAL = 5.2f
    const val BRIGANTINE_SALVO_STAGGER = 0.35f
    const val BRIGANTINE_WIDTH = 96f
    const val BRIGANTINE_HEIGHT = 32f
    const val BRIGANTINE_SCORE = 220

    const val IRONCLAD_SPEED = 18f
    const val IRONCLAD_HP = 4.0f
    const val IRONCLAD_FIRE_INTERVAL = 6.2f
    const val IRONCLAD_WIDTH = 96f
    const val IRONCLAD_HEIGHT = 64f
    const val IRONCLAD_SCORE = 400

    const val LANDING_CRAFT_SPEED = 44f
    const val LANDING_CRAFT_HP = 1.0f
    const val LANDING_CRAFT_WIDTH = 64f
    const val LANDING_CRAFT_HEIGHT = 32f
    const val LANDING_CRAFT_SCORE = 140

    const val SAPPER_SPEED = 28f
    const val SAPPER_HP = 0.5f
    const val SAPPER_SIZE = 32f
    const val SAPPER_ARMING_SECONDS = 0.35f
    const val SAPPER_BREACH_TILES = 2
    const val SAPPER_SCORE = 120

    const val FIRE_SHIP_SPEED = 46f
    const val FIRE_SHIP_HP = 1.0f
    const val FIRE_SHIP_WIDTH = 64f
    const val FIRE_SHIP_HEIGHT = 32f
    const val FIRE_SHIP_SCORE = 260
    const val FIRE_SHIP_SHORE_CRATER_SIZE = 2

    // --- Scoring ---
    const val SCORE_PER_ENCLOSED_TILE = 10
    const val SCORE_PER_ENCLOSED_KEEP = 250
    const val SCORE_WAVE_CLEAR_BONUS = 200
    const val SCORE_POWDER_CHAIN_BONUS = 150

    // --- Feel, hitstop & screen-shake anchors ---
    const val HITSTOP_SECONDS = 0.045f
    const val HITSTOP_BREACH_SECONDS = 0.025f
    const val HITSTOP_SHIP_SINK_SECONDS = 0.028f
    const val HITSTOP_HEAVY_SINK_SECONDS = 0.045f
    const val SCREEN_SHAKE_DECAY = 8.0f
    const val SHAKE_SLOOP_SINK = 2.4f
    const val SHAKE_BRIG_SINK = 4.2f
    const val SHAKE_IRONCLAD_SINK = 7.2f
    const val SHAKE_WALL_BREACH = 5.5f
    const val SHAKE_SAPPER_BLAST = 7.0f
    const val SHAKE_FIRE_SHIP_BLAST = 9.0f
    const val SHAKE_POWDER_CHAIN = 10.0f
    const val COURTYARD_SEAL_FLASH_SECONDS = 0.60f
    const val COURTYARD_EXPAND_FLASH_SECONDS = 0.30f

    // --- Palette anchors (Mediterranean Cliff Bastion daytime exception [decided 2026-12-20]) ---
    const val SKY_TOP_HEX = 0xCBE8F2
    const val SKY_BOTTOM_HEX = 0x9ED5E8
    const val SEA_SHALLOW_HEX = 0x2DA5B8
    const val SEA_DEEP_HEX = 0x125B7E
    const val TURF_SAGE_HEX = 0xC9B27C
    const val SAND_SHORE_HEX = 0xE7D5A8
    const val PLAYER_FACTION_HEX = 0x1F5FA8
    const val RIVAL_FACTION_HEX = 0xD64545
    const val BRASS_ACCENT_HEX = 0xF0A842
    const val BRASS_WALL_HEX = 0xD9B578
    const val TIMBER_BEAM_HEX = 0x9F6B36
    const val INK_OUTLINE_HEX = 0x1B2436
    const val HUD_BG_HEX = 0x10242B
    const val HUD_TEXT_HEX = 0xF8FAFC
    const val COURTYARD_FILL_HEX = 0x2B6BA8
    const val COURTYARD_SEAL_FLASH_HEX = 0x4FD1C5
    const val BREACH_ARROW_HEX = 0xEF4444
    const val CRATER_CHAR_HEX = 0x332B29
    const val GHOST_VALID_HEX = 0x22C55E
    const val GHOST_INVALID_HEX = 0xEF4444
    const val ARC_AMBER_HEX = 0xF59E0B
}
