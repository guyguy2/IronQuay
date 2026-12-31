# Iron Quay - AGENTS.md

Repo-specific contract for **Iron Quay** (`com.happypuppy.ironquay`). Workspace rules in [../AGENTS.md](../AGENTS.md) and [../../AGENTS.md](../../AGENTS.md) also apply.

## Project
- **Package ID:** `com.happypuppy.ironquay` (`cicd/apps.json` alias: `ironquay`)
- **Stack:** libGDX `1.14.2` (Kotlin), multi-module `:core` (JVM 11) + `:app` (JVM 17, `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`) + `:ios` (MobiVM/RoboVM `3.0.2`, JVM 11)
- **Viewport & Orientation:** `sensorLandscape`, `ExtendViewport(960f, 540f)` Y-up, zero `INTERNET` permission
- **Art Direction:** 45-degree oblique-isometric **Mediterranean Cliff Bastion** diorama (HappyPuppyApps daytime/cozy light palette exception `[decided 2026-12-20]`)
- **Design Contract:** Read [docs/GAME_BRIEF.md](docs/GAME_BRIEF.md) before modifying gameplay, balance, art, or UI; respect `Keep` pins (tied to `sim/Tuning.kt` and `sim/HarborProjection.kt`) and `Avoid` guardrails.

## Commands
Run Gradle with Android Studio's bundled JBR (or local Adoptium JDK 21 at `/Users/guy/.gradle/jdks/eclipse_adoptium-21-aarch64-os_x.2/jdk-21.0.7+6/Contents/Home` if Android Studio is not installed):
```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
  ./gradlew :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```
- Local CI gate: `/Users/guy/dev/android/cicd/scripts/local-ci.sh --app ironquay --allow-dirty`
- Emulator verification: target `Pixel_10` explicitly with `-s emulator-5564` (or auto-picked free even port via `/Users/guy/dev/android/cicd/scripts/local-emulator-test.sh`; use `-read-only` for parallel instances). Never run bare `adb`, bare `./gradlew connectedDebugAndroidTest`, or install test builds on physical devices.

## Gameplay & UX Invariants
- **Strict timed 3-phase loop:** `SELECT_KEEP -> ARM (12s) -> BATTLE (28..40s, 5 waves) -> REPAIR (20s -> 14s)`. Never reintroduce auto-deploying cannons, free `1x1` `PATCH` charges, or automatic `Smart-Snap` repositioning.
- **1-HP breachable walls:** Starter rings and bag repair pieces use `WallMaterial.TIMBER_1HP` (`1 HP`) so naval broadsides create real breaches.
- **Strict cardinal enclosure:** Visual 4-bit wall connections MUST match the 8-way outside BFS airtight enclosure 1:1 (zero diagonal sealing).
- **3-tier icon-first HUD:** Follow [../common_ui/STANDARDS.md](../common_ui/STANDARDS.md) (`>= 48u` touch targets, `>= 8u` gap, tabular numerals, reduced motion, auto-pause on background, overlay input isolation, `ARM > BATTLE > REPAIR` top-bar step indicator).
- **Daytime polarity & contrast:** Keep Android 12+ system splash sky `#CBE8F2`, deep teal-slate HUD pills `#10242B` with `#F8FAFC` text (`>= 4.5:1` WCAG contrast), and Android string resources in `app/src/main/res/values/strings.xml`.
- **R8 & edge-to-edge:** Keep minimal JNI-only `app/proguard-rules.pro` (no blanket `com.badlogic.gdx.**` `-keep` wildcards or `-dontwarn`) and API 35+ edge-to-edge theming in `app/src/main/res/values-v35/styles.xml`.

## Architecture
- `:core` MUST have zero `android.*`, `androidx.*`, and `BuildConfig` imports.
- `core/src/main/kotlin/com/happypuppy/ironquay/sim/` MUST have zero `com.badlogic.gdx.*` imports so `:core:test` runs deterministically on the JVM.
- Centralize gameplay constants in `sim/Tuning.kt` and oblique projection math in `sim/HarborProjection.kt`.
- Keep `render()` allocation-free, re-enable `GL_BLEND` after `SpriteBatch.end()` before blended `ShapeRenderer` draws, and dispose all GPU/audio assets in `dispose()`.
- Never copy *Rampart*'s name, logos, sprites, audio, voice recordings, or exact maps (future `#402` voice callouts must be 100% original).

## Testing
- `:app:testDebugUnitTest` depends on `:core:test` so local CI runs all pure-JVM simulation, projection bijection, strict 3-phase rule, soak, WCAG contrast, and `UiIconControlsTest` checks.
- `:app:testDebugUnitTest` also runs `R8AndEdgeToEdgeGuardTest`, `LauncherIconAssetTest`, and `IronQuayAssetsTest`.

## Build, Versioning and Release
- Release builds stay unsigned when no keystore is configured (never fall back to debug signing).
- Override versions via `-PversionCode` / `-PversionName` (or `VERSION_CODE` / `VERSION_NAME` env vars); keep clean semver `versionName` (`1.0.0`).
- `copyAndroidNatives` extracts 16 KB aligned `arm64-v8a` and `x86_64` `.so` libraries into `app/src/main/jniLibs/` (`useLegacyPackaging = false`).
- `ndk.debugSymbolLevel = "SYMBOL_TABLE"` and `androidComponents` enforces `targetSdk >= 36` on release variants.

## Release and CI/CD (Linked Repos)
- Local CI/CD hub: `/Users/guy/dev/android/cicd` (`app-state.md`, `apps.json`, `scripts/local-*.sh`, `rex/pipeline.lua`).
- Never modify sibling games (`../bastion-salvo/`, `../stone-and-siege/`) from Iron Quay tasks.
