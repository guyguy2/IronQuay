# Game Brief: Iron Quay

<!--
ONE-PAGE GAME BRIEF for HappyPuppyApps Android/iOS 2D games.
Mark provenance: locked owner decisions = unmarked | recommended defaults = *(provisional)* | inferred = *(guessed)*.
-->

## In your words
- Owner locked prototype & graduation decisions (2026-12-30): Fork the Rampart-inspired coastal wall-building artillery concept into **Iron Quay**, keeping **Bastion Salvo** (`games/bastion-salvo`) and **Stone & Siege** (`games/stone-and-siege`) untouched on Google Play. Landscape `960x540` `ExtendViewport` (`sensorLandscape`), solo vs escalating naval fleet, offline-first, zero ads, zero `INTERNET` permission.
- `After play: What's the difference? All POCs look the same to me.` (led to visual differentiation)
- `After play: Also, maybe one of the POCs, or maybe a fourth one, should be with a different perspective, like 45 degree angle, not just top down.`
- `After play: Also, I like the voices. In the original Rampart, they were A digital recording voice of a man saying, Ready, fire, ceasefire, etc. We can add those waves later.` (tracked in `#402`)
- `After play: I like the fourth one. But didn't the original rampart, didn't you have like a, a short amount of time to build the walls, or put the guns or something? If you just auto claim and auto arm, isn't that too easy?`

---

**Pitch:** Command a sunlit 45-degree Mediterranean cliffside bastion, placing cannons manually under the clock, blasting an escalating naval fleet with lead-target cannon arcs, and racing a shrinking timer to seal 1-HP breached walls airtight with rotating polyominoes before the next barrage hits.

**Genre:** Tower Defense / Arcade Artillery + Polyomino Grid Puzzle (Mashup)

**Stack & Orientation:** libGDX 1.14.2 Kotlin (`:core` JVM 11 + `:app` Android JVM 17 + `:ios` MobiVM/RoboVM `3.0.2` stub) | Landscape `960x540` `ExtendViewport`, locked `sensorLandscape`

**Controls:** Fixed single-screen 45-degree oblique-isometric cliff harbor (`27x15` grid fitted tightly inside `800x448u` via bijective `HarborProjection.screenToGrid` + `128u` contextual right dock, mirrorable for left-hand play). Battle: tap-to-fire or hold-to-track lead arcs anywhere on sea or shore (plus optional Drag-Reticle toggle). Arm & Repair: relative `Trackpad Drag` (`1.15x` oblique gain, quick tap on ghost rotates 90 deg CW, quick tap elsewhere teleports) with zero finger occlusion + `72x72u` `ROTATE`, `PLACE`, and `SKIP` dock controls (plus optional `Tap-Place` toggle).

**Hooks:** (1) Dramatic 45-degree oblique-isometric limestone cliff bastion diorama with extruded walls, tall battlemented keeps, elevated brass cannons, angled 3D naval hulls, and raised 2.5D shell arcs with sea-shadow dots. (2) Classic timed 3-phase *Rampart* tension (`SELECT_KEEP -> ARM (12s) -> BATTLE -> REPAIR (20s -> 14s)`) with manual cannon deployment, 1-HP breachable walls, zero auto-solving, and strict cardinal airtight enclosure.

## Look and references
- **Palette & mood:** Mediterranean Cliff Bastion daytime exception (`[decided 2026-12-20]`). Warm sky (`#CBE8F2` -> `#9ED5E8`), turquoise shallows (`#2DA5B8`) fading to deep cerulean (`#125B7E`), sunlit limestone cliff drop (`10u` height) and coastal turf (`#C9B27C` / `#E7D5A8`). Player **Cobalt Blue** (`#1F5FA8`) pennants & courtyards vs Enemy **Coral Red** (`#D64545`) fleet; warm brass (`#F0A842`), limestone walls (`#D9B578`) with timber parapet trim (`#9F6B36`), dark ink outlines (`#1B2436`), and deep teal-slate HUD pills (`#10242B`) with `#F8FAFC` tabular numerals (`>= 14:1` contrast).
- **Camera & shapes:** Bijective 45-degree oblique-isometric diorama (`HarborProjection`: `EAST=(24.6, -3.4)`, `NORTH=(8.4, 20.4)`, `DET=530.40`, `27x15` grid filling ~60% of `800x448u` with `14-17` buildable land columns), strictly back-to-front sorted by diagonal painter sweep `col + (rows - 1 - row)`. Tall battlemented keeps with sloped roofs and waving pennants, elevated brass cannons on stone pedestals, and 5 distinct angled 3D enemy silhouettes (`Coral Sloop`, `Brass Brigantine`, `Ironclad Mortar Barge`, `Corsair Landing Craft + Shore Sapper`, `Powder Fire-Ship`). Zero emoji art.
- **Detail budget:** Crisp ink silhouettes, carved limestone courses, timber parapet caps, white bow wakes, and glowing amber parabolic arcs live on Keeps, Cannons, Walls, and Ships; sea and coastal cliffs stay calm and uncluttered so breach arrows and ghost polyominoes read instantly on phone glass.
- **Signature detail:** Elevated 2.5D cannon arcs with ground/sea shadow dots, cartoon cotton-white splash rings, extruded 4-bit cardinal limestone walls that flash seafoam-cobalt the instant a courtyard seals airtight, and pulsing coral breach arrows on open wall gaps.
- **References:** *Rampart* (1990) inspires the timed 3-phase coastal castle-enclosure and naval artillery rhythm; *Bastion Salvo* and *Stone & Siege* supply our in-house libGDX architecture, HUD chrome, and cardinal auto-tiling engineering. Never copy *Rampart*'s name, logos, sprites, audio, or exact maps.

## First minute
1. **0-6s (Claim Home Keep):** The 45-degree cliff harbor opens with 3 coastal Keeps across the chosen map (`Bay of Brass`, `Twin Headlands`, or `Reef Crescent`). Player taps a Home Keep; a `6x6` starter ring of `1-HP` limestone-and-timber walls snaps around it and `3` starter cannons enter the manual placement queue.
2. **6-18s (Manual ARM - 12s):** Player places all `3` starter cannons inside the enclosed courtyard before the `12s` timer expires (any unplaced cannons are forfeited, creating immediate classic tension).
3. **18-46s (Wave 1 Naval Barrage):** Coral Sloops and a Brass Brigantine sail into the bay. Player taps ahead of moving hulls; arcing brass shells splash them into timber puffs while enemy broadsides punch real `1x1` gaps into the `1-HP` seawall.
4. **46-66s (Timed REPAIR - 20s):** Phase shifts to Polyomino Repair. Pulsing coral breach arrows flag gaps. Player rotates and drags polyomino pieces to close the wall ring airtight (zero free `PATCH`, zero Smart-Snap auto-solving), flooding the courtyard Cobalt Blue (+score chime, +bonus cannons earned for the next `12s` `ARM` phase).

## Challenge
- **Wave 2** introduces **Ironclad Mortar Barges** (leaving Scorch Craters for 1 wave that force creative polyomino detours) and **Corsair Landing Craft** deploying **Shore Sappers** that march inland to blow 2-tile breaches.
- **Wave 3-5** adds **Powder Fire-Ships** (chain-explosion risk/reward at sea vs `2x2` crater on shore) and tightens the `REPAIR` clock (`20s -> 18s -> 17s -> 15s -> 14s`), escalating spatial and target-priority pressure without spongy HP bloat.
- **Loss cost:** Having `0` enclosed Castles when the `REPAIR` timer expires ends the 2.5-4.5 min run; single-tap `RETRY` restarts immediately with zero energy timers or penalties.

## Core loop
- Pick starting Harbor Map -> `SELECT_KEEP` (claim starter ring) -> `ARM` (`12s` manual placement of starter + earned cannons) -> `BATTLE` (`28..40s` lead-target naval defense across 5 waves) -> `REPAIR` (`20s -> 14s` on Level 1, tightening `-1s`/`-2s` to a `12s` floor on Levels 2-3) -> Repeat through Wave 5 -> Advance to **Next Harbor** (`Bay of Brass` -> `Twin Headlands` -> `Reef Crescent`) with carried score & `1.0x / 1.25x / 1.5x` campaign multipliers -> **Campaign Victory** after Level 3.
- **Mashup leads:**
  - *Input, camera & threats:* **Arcade Artillery / Tower Defense** (fixed 45-degree oblique harbor, tap-to-fire lead arcs, 5 counter-driven naval/shore threats).
  - *Spatial rules & bag fairness:* **Polyomino Puzzle** (4-draw drought-guarded 10-shape bag, 90-deg rotation, 8-way outside BFS cardinal enclosure, pulsing breach hints).
  - *Stakes & pacing:* **Arcade Classic** (strict timed 3-phase rhythm, manual arming, 0 enclosed castles = defeat, retry current harbor from entry score checkpoint).

## Goal & fail state
- **Goal:** Defend all 3 coastal harbors (Levels 1-3, 5 escalating naval waves each) from whichever starting map you pick forward, maximizing cumulative Harbor Score across `1.0x / 1.25x / 1.5x` multipliers.
- **Fail state:** `0` enclosed Castles remain when `REPAIR` ends -> Harbor Overrun modal with **Retry** (restarts the current harbor from its entry score checkpoint) and **Title**.

## Features (v1.0.0 Graduated Release)
- [x] Pure-Kotlin deterministic harbor sim (`27x15` grid with `14-17` buildable land columns, bijective `HarborProjection`, 8-way outside BFS strict cardinal enclosure, 4-bit wall auto-tiling, pulsing breach hints, 4-draw drought-guarded 10-shape polyomino bag)
- [x] Strict timed 3-phase classic loop (`SELECT_KEEP -> ARM (12s) -> BATTLE (28..40s) -> REPAIR (20..14s)`), manual cannon deployment, `1-HP` breachable walls, zero free `PATCH`, zero Smart-Snap auto-solve
- [x] 5 distinct 3D angled naval & shore threats (`Coral Sloop`, `Brass Brigantine`, `Ironclad Mortar Barge` + Scorch Craters, `Corsair Landing Craft + Shore Sapper`, `Powder Fire-Ship` with chain explosions)
- [x] 3 handcrafted coastal harbor maps (`Bay of Brass`, `Twin Headlands`, `Reef Crescent`) selectable directly from the focused single-game Title Screen
- [x] Fair mobile touch ergonomics (`Trackpad Drag` vs `Tap-Place`, `Tap-Fire` vs `Drag-Reticle`, `Right` vs `Left` dock, 1-tap `ROTATE` / `PLACE` / `SKIP`, `ARM > BATTLE > REPAIR` top-bar step indicator) + 3-tier icon-first HUD (`UiIconControlsTest`, `>= 48u` targets across `960x540` & `1120x540`)
- [x] Dedicated Iron Quay adaptive + monochrome launcher icons, `:ios` RoboVM `3.0.2` stub, R8/16 KB/edge-to-edge guards, and `Pixel_10` minified release verification
- [x] Original synthesized arcade announcer voice callouts (13-clip superset: `Ready!`, `Place cannons!`, `Place your cannons!`, `Open fire!`, `Ready, aim, fire!`, `Ceasefire!`, `Cease fire!`, `Rebuild!`, `Harbor sealed!`, `Wave clear!`, `Breach!`, `Victory!`, `Overrun!`) generated with Apache-2.0 Kokoro-82M `am_michael` (`16-bit 22050 Hz mono PCM .wav`, `502 KiB` total) with deterministic wave rotation, priority queue, cooldowns, music ducking, Settings `VOICE` toggle, and master Mute support (`#402`, `#421`)
- [x] Wave 1-5 formation pacing & Final Seal (`14s` Wave 5 Repair before Victory), coastal crater-pinch guard (zero unsealable RNG), non-stranding starter-courtyard `ARM` pad snapping, Wave 3+ skill-earned `2-HP` Brass Wall rewards (ironclad sink / Powder-Chain / secondary Keep seal; Waves 1-3 stay pure `1-HP` baseline), and tactile juice polish (snappy cannon recoil + ready glint, ship-sink/breach hitstop & VFX, wall-seal parapet flash & chime, `<= 5s` countdown urgency ticks, `reducedMotion` parity) (`#403`)

## Keep
Pinned feel & rule constants tied directly to `core/src/main/kotlin/com/happypuppy/ironquay/sim/Tuning.kt` and `HarborProjection.kt`:
- **45-degree oblique-isometric cliff diorama:** `Tuning.GRID_COLS = 27`, `Tuning.GRID_ROWS = 15`, `Tuning.PLAYFIELD_SCREEN_WIDTH = 800f`, `Tuning.PLAYFIELD_SCREEN_HEIGHT = 448f`, `HarborProjection.EAST_X = 24.6f`, `EAST_Y = -3.4f`, `NORTH_X = 8.4f`, `NORTH_Y = 20.4f`, `ORIGIN_OFFSET_X = 4.9f`, `ORIGIN_OFFSET_Y = 117.0f`, `SEA_LEVEL_Z = -10.0f`, `WALL_1HP_HEIGHT = 15.5f`, `KEEP_TOWER_HEIGHT = 32.0f`, `CANNON_PEDESTAL_HEIGHT = 11.5f` with exact bijective `screenToGrid` inverse picking.
- **Strict timed 3-phase loop:** `Tuning.TOTAL_WAVES = 5`, `Tuning.ARM_SECONDS = 12f`, `Tuning.battleDuration(1..5) = 28f..40f`, `Tuning.repairDuration(1..5) = 20f, 18f, 17f, 15f, 14f`.
- **Manual cannon arming (zero auto-deploy):** `Tuning.STARTER_CANNON_COUNT = 3` queued into `pendingCannonsToPlace` during `ARM`; unplaced cannons forfeit when `ARM_SECONDS` expires.
- **1-HP breachable baseline walls:** `Tuning.WALL_TIMBER_HP = 1` for starter rings and all standard repair polyominoes so enemy hits create genuine breaches.
- **Fair mobile touch & bag drought guard:** `Tuning.BAG_DROUGHT_LIMIT = 4` (guarantees a `1x1`/`1x2` small filler piece within 4 draws), `Tuning.SKIP_COOLDOWN_SECONDS = 1.0f`, `Trackpad Drag` (`1.15x` oblique gain) + `Tap-Place` option, crisp 1-tap Rotate, and `ARM > BATTLE > REPAIR` top-bar step indicator.

## Avoid
- Offline-only, zero ads, zero tracking, zero `INTERNET` permission (`docs/PRODUCT.md`).
- Never copy *Rampart*'s name, logos, sprites, audio, voice recordings, or exact maps (`android-game-brief` originality rule; `#402` voice callouts must be 100% original recordings/synthesis).
- Never reintroduce auto-deploying cannons (`auto-arm`), automatic `Smart-Snap` repositioning, free `1x1` `PATCH` charges, or free 2-HP starter walls that trivialize the timed puzzle.
- Never allow diagonal-only wall corners to count as sealed (visual 4-bit cardinal wall continuity must match airtight 8-way outside BFS enclosure 1:1).
- Zero edits to `games/bastion-salvo` or `games/stone-and-siege`.
- Zero camera pan/zoom, zero simultaneous real-time wall-building during Battle, zero mid-Battle cannon lockout on wall breach, zero grimdark gore, zero emojis or em dashes.

## Out of scope
- Online multiplayer, local 2-player versus, and global leaderboards
- Play Store listing onboarding, privacy policy hosting, and keystore generation (separate pre-release onboarding ticket)

## Target player & session
Classic arcade strategy and puzzle-action players seeking crisp, high-tension 2.5-4.5 minute landscape harbor defense bursts, 100% offline.
