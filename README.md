# Iron Quay

A 45-degree oblique-isometric coastal bastion artillery and polyomino wall-repair game for Android (with MobiVM/RoboVM iOS stub), built with **libGDX 1.14.2** and **Kotlin**.

## Features

- **45-Degree Mediterranean Cliff Bastion Diorama:** Extruded limestone seawalls, tall battlemented keeps with waving pennants, elevated brass cannons, 5 angled 3D naval silhouettes, and raised 2.5D parabolic shell arcs with projected sea shadows.
- **Classic Timed 3-Phase Tension:** Claim a Home Keep (`SELECT_KEEP`), manually position your cannons before the `12s` `ARM` clock expires, defend the bay across 5 escalating naval waves (`BATTLE`), and race a tightening `20s -> 14s` `REPAIR` clock to seal `1-HP` wall breaches airtight with rotating polyominoes.
- **Strict Cardinal Enclosure & Fair Bag:** 8-way outside flood-fill ensures visual 4-bit walls match airtight enclosures 1:1, paired with a 4-draw small-piece drought guard, zero free `PATCH` charges, and zero auto-solving Smart-Snap.
- **3 Handcrafted Coastal Harbors:** `Bay of Brass`, `Twin Headlands`, and `Reef Crescent`, with local high-score persistence per map.
- **Mobile-First Touch Ergonomics:** Bijective `screenToGrid` oblique picking, `Trackpad Drag` (zero finger occlusion) or `Tap-Place`, `Tap-Fire` or `Drag-Reticle`, mirrorable Left/Right dock, 1-tap Rotate, and `ARM > BATTLE > REPAIR` top-bar step indicator.

## Privacy

100% offline-first: zero `INTERNET` permission, zero ads, zero analytics trackers, and zero accounts.

## Requirements

- JDK 17+ (for example, Android Studio's bundled JBR)
- Android SDK 36 (`minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`)
- Optional for iOS builds: macOS with Xcode and MobiVM/RoboVM `3.0.2`

## Tech Stack

- **Engine:** libGDX `1.14.2` (Kotlin)
- **Modules:** `:core` (JVM 11), `:app` (JVM 17, Android R8 + 16 KB ELF alignment), `:ios` (JVM 11, RoboVM `3.0.2` stub)
- **Design Doc:** [docs/GAME_BRIEF.md](docs/GAME_BRIEF.md)

## Building & Testing

```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
  ./gradlew :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```

Target the `Pixel_10` emulator explicitly with `-s emulator-5564` (never run bare `adb` or `./gradlew connectedDebugAndroidTest`).

## Architecture

```text
iron-quay/
|-- core/        # JVM 11 libGDX core + pure-Kotlin sim/ (Tuning.kt, HarborProjection.kt; zero android.* or gdx.*)
|-- app/         # Android launcher (JVM 17, minSdk 26, compileSdk/targetSdk 36, 16 KB ELF, R8)
|-- ios/         # MobiVM / RoboVM 3.0.2 Universal iPhone + iPad launcher stub (JVM 11)
`-- docs/        # Canonical one-page GAME_BRIEF.md and store-assets/icon_512.png
```

## License

MIT License - see [MIT](LICENSE) for details.
