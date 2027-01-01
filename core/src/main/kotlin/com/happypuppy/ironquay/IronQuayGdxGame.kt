package com.happypuppy.ironquay

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.Preferences
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.utils.viewport.ExtendViewport
import com.happypuppy.ironquay.audio.IronQuayAudioController
import com.happypuppy.ironquay.data.IronQuayRepository
import com.happypuppy.ironquay.input.IronQuayInputController
import com.happypuppy.ironquay.input.IronQuayInputListener
import com.happypuppy.ironquay.input.PlayfieldFeedbackKind
import com.happypuppy.ironquay.render.IronQuayWorldRenderer
import com.happypuppy.ironquay.sim.CannonEntity
import com.happypuppy.ironquay.sim.GridCoord
import com.happypuppy.ironquay.sim.HarborBallistics
import com.happypuppy.ironquay.sim.HarborMapCatalog
import com.happypuppy.ironquay.sim.HarborPhase
import com.happypuppy.ironquay.sim.HarborState
import com.happypuppy.ironquay.sim.IronQuayEngine
import com.happypuppy.ironquay.sim.IronQuaySaveData
import com.happypuppy.ironquay.sim.IronQuaySettings
import com.happypuppy.ironquay.sim.ShipEntity
import com.happypuppy.ironquay.sim.ShipKind
import com.happypuppy.ironquay.sim.Side
import com.happypuppy.ironquay.sim.SimAudioCue
import com.happypuppy.ironquay.sim.SimRng
import com.happypuppy.ironquay.sim.Tuning
import com.happypuppy.ironquay.sim.WallMaterial
import com.happypuppy.ironquay.ui.ActiveModal
import com.happypuppy.ironquay.ui.HarborThemeGdxPalette
import com.happypuppy.ironquay.ui.HarborViewportLayout
import com.happypuppy.ironquay.ui.IronQuayHudAndModals
import com.happypuppy.ironquay.ui.IronQuayTypography
import com.happypuppy.ironquay.ui.IronQuayUiPalette
import com.happypuppy.ironquay.ui.IronQuayUiPrimitives
import com.happypuppy.ironquay.ui.StartupSplashController
import com.happypuppy.ironquay.ui.UiControlId

/**
 * libGDX `Preferences`-backed [PreferencesStore] implementation.
 */
class GdxPreferencesStore(
    prefsName: String = PREFS_NAME,
) : PreferencesStore {
    private val prefs: Preferences = Gdx.app.getPreferences(prefsName)

    override fun getString(key: String, default: String): String =
        prefs.getString(key, default) ?: default

    override fun putString(key: String, value: String) {
        prefs.putString(key, value)
    }

    override fun flush() {
        prefs.flush()
    }

    companion object {
        const val PREFS_NAME = "iron_quay_prefs"
    }
}

/**
 * Main libGDX 1.14.2 entry point for **Iron Quay**.
 *
 * Connects the strict timed 3-phase simulation ([IronQuayEngine]), persistence
 * ([IronQuayRepository]), bijective 45-degree pointer-ID isolated multi-touch controller
 * ([IronQuayInputController]), allocation-free Mediterranean Cliff Bastion renderer
 * ([IronQuayWorldRenderer]), 3-tier HUD & modals ([IronQuayHudAndModals]), studio splash
 * ([StartupSplashController]), and audio controller ([IronQuayAudioController]).
 */
class IronQuayGdxGame(
    private val bridge: PlatformBridge = PlatformBridge(),
    private val storeFactory: () -> PreferencesStore = { GdxPreferencesStore() },
) : ApplicationAdapter(), IronQuayInputListener {

    private lateinit var viewport: ExtendViewport
    private lateinit var batch: SpriteBatch
    private lateinit var shapes: ShapeRenderer
    private lateinit var font: BitmapFont
    private lateinit var layout: GlyphLayout
    private lateinit var audioController: IronQuayAudioController
    private lateinit var repository: IronQuayRepository
    private lateinit var engine: IronQuayEngine
    private lateinit var worldRenderer: IronQuayWorldRenderer
    private lateinit var hudAndModals: IronQuayHudAndModals
    private lateinit var inputController: IronQuayInputController
    private lateinit var viewportLayout: HarborViewportLayout

    private var logoTexture: Texture? = null
    private var fontScaleFactor: Float = IronQuayTypography.ARCADE_FONT_SCALE_FACTOR

    private val splash = StartupSplashController()
    private val titlePreviewState = HarborState()
    private val safeInsetsPxBuffer = FloatArray(4)
    private val previewArcScratch = FloatArray(3)
    private val touchWorldScratch = Vector2()
    private val cannonPadsScratch: MutableList<GridCoord> = ArrayList(64)
    private val audioCueConsumer: (SimAudioCue) -> Unit = { cue ->
        audioController.handleCue(
            cue.event,
            cue.side,
            cue.worldX,
            engine.state.phase,
            engine.state.phaseTimer,
            engine.state.wave,
        )
    }

    private var saveData: IronQuaySaveData = IronQuaySaveData()
    private var activeModal: ActiveModal = ActiveModal.NONE
    private val modalBackStack: Array<ActiveModal> = Array(4) { ActiveModal.NONE }
    private var modalBackStackSize: Int = 0
    private var runOutcomeRecorded: Boolean = false
    private var isNewBestRun: Boolean = false
    private var matchSeedCounter: Long = 0L
    private var campaignCheckpointScore: Int = 0
    private var campaignCheckpointShipsSunk: Int = 0
    private var campaignCheckpointSappersKilled: Int = 0
    private var campaignCheckpointPowderChains: Int = 0

    private var safeTopWorld = 0f
    private var safeBottomWorld = 0f
    private var safeLeftWorld = 0f
    private var safeRightWorld = 0f
    private var systemReducedMotion = false
    private var uiAnimSeconds: Float = 0f
    private var notifiedFirstFrame = false
    private var lifecyclePaused = false
    private var preMuteSfx = true
    private var preMuteMusic = true
    private var preMuteVoice = true

    @Volatile
    var shouldInterceptSystemBack: Boolean = false
        private set

    override fun create() {
        viewport = ExtendViewport(Tuning.VIRTUAL_WIDTH, Tuning.VIRTUAL_HEIGHT)
        batch = SpriteBatch()
        shapes = ShapeRenderer()
        layout = GlyphLayout()

        val fontFile = Gdx.files.internal("fonts/arcade_ui.fnt")
        if (fontFile.exists()) {
            font = BitmapFont(fontFile).apply {
                region.texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
                setUseIntegerPositions(false)
                setFixedWidthGlyphs("0123456789")
            }
            fontScaleFactor = IronQuayTypography.ARCADE_FONT_SCALE_FACTOR
        } else {
            font = BitmapFont().apply {
                region.texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
                setFixedWidthGlyphs("0123456789")
            }
            fontScaleFactor = IronQuayTypography.FALLBACK_FONT_SCALE_FACTOR
        }

        val logoFile = Gdx.files.internal("images/happy_puppy_logo.png")
        if (logoFile.exists()) {
            logoTexture = Texture(logoFile).apply {
                setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
            }
        }

        repository = IronQuayRepository(storeFactory())
        saveData = repository.load()
        preMuteSfx = saveData.settings.sfxEnabled
        preMuteMusic = saveData.settings.musicEnabled
        preMuteVoice = saveData.settings.voiceEnabled

        systemReducedMotion = bridge.systemReducedMotionProvider()
        audioController = IronQuayAudioController(bridge.hapticDriver).apply {
            applySettings(saveData.settings)
        }

        engine = IronQuayEngine()
        worldRenderer = IronQuayWorldRenderer()
        hudAndModals = IronQuayHudAndModals()
        viewportLayout = HarborViewportLayout()
        inputController = IronQuayInputController(this)

        rebuildTitlePreview(saveData.selectedMapIndex)

        Gdx.input.inputProcessor = object : InputAdapter() {
            override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
                unprojectTouch(screenX, screenY)
                return inputController.touchDown(
                    worldX = touchWorldScratch.x,
                    worldY = touchWorldScratch.y,
                    pointer = pointer,
                    engine = engine,
                    layout = viewportLayout,
                    settings = saveData.settings,
                    activeModal = activeModal,
                    splashActive = splash.isActive,
                )
            }

            override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
                unprojectTouch(screenX, screenY)
                return inputController.touchDragged(
                    worldX = touchWorldScratch.x,
                    worldY = touchWorldScratch.y,
                    pointer = pointer,
                    engine = engine,
                    layout = viewportLayout,
                    settings = saveData.settings,
                    activeModal = activeModal,
                    splashActive = splash.isActive,
                )
            }

            override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
                unprojectTouch(screenX, screenY)
                return inputController.touchUp(
                    worldX = touchWorldScratch.x,
                    worldY = touchWorldScratch.y,
                    pointer = pointer,
                    engine = engine,
                    layout = viewportLayout,
                    settings = saveData.settings,
                    activeModal = activeModal,
                    splashActive = splash.isActive,
                )
            }

            override fun keyDown(keycode: Int): Boolean {
                if (keycode == Input.Keys.BACK || keycode == Input.Keys.ESCAPE) {
                    handleSystemBack()
                    return true
                }
                return false
            }
        }
    }

    override fun onSplashSkipped() {
        if (splash.skip()) {
            audioController.playUiClick()
        }
    }

    override fun onPlayfieldFeedback(kind: PlayfieldFeedbackKind, playfieldX: Float, playfieldY: Float) {
        when (kind) {
            PlayfieldFeedbackKind.WALL_ROTATED,
            PlayfieldFeedbackKind.WALL_TELEPORTED,
            PlayfieldFeedbackKind.KEEP_SELECTED,
            PlayfieldFeedbackKind.WALL_INVALID,
            PlayfieldFeedbackKind.CANNON_INVALID,
            -> audioController.playUiClick()

            else -> Unit
        }
    }

    override fun onUiControlClicked(id: UiControlId) {
        if (id != UiControlId.DOCK_FIRE) {
            audioController.playUiClick()
        }
        when (id) {
            // --- Title screen ---
            UiControlId.TITLE_PLAY -> launchMatch(saveData.selectedMapIndex)
            UiControlId.TITLE_MAP_0 -> selectMap(0)
            UiControlId.TITLE_MAP_1 -> selectMap(1)
            UiControlId.TITLE_MAP_2 -> selectMap(2)
            UiControlId.TITLE_MUTE -> toggleMuteAll()
            UiControlId.TITLE_SETTINGS -> pushOverlayModal(ActiveModal.SETTINGS)
            UiControlId.TITLE_HELP -> pushOverlayModal(ActiveModal.HELP)
            UiControlId.TITLE_ABOUT -> pushOverlayModal(ActiveModal.ABOUT)

            // --- In-game Top HUD Bar ---
            UiControlId.HUD_PAUSE -> openPauseModal()
            UiControlId.HUD_MUTE -> toggleMuteAll()
            UiControlId.HUD_SETTINGS -> {
                if (isInActiveGameplayPhase(engine.state.phase)) {
                    engine.pause()
                    audioController.stopAllVoices()
                }
                pushOverlayModal(ActiveModal.SETTINGS)
            }
            UiControlId.HUD_HELP -> {
                if (isInActiveGameplayPhase(engine.state.phase)) {
                    engine.pause()
                    audioController.stopAllVoices()
                }
                pushOverlayModal(ActiveModal.HELP)
            }

            // --- Pause modal ---
            UiControlId.PAUSE_RESUME -> popOverlayAndResumeIfNeeded()
            UiControlId.PAUSE_RETRY -> retryCurrentHarbor()
            UiControlId.PAUSE_SETTINGS -> pushOverlayModal(ActiveModal.SETTINGS)
            UiControlId.PAUSE_HELP -> pushOverlayModal(ActiveModal.HELP)
            UiControlId.PAUSE_TITLE -> pushOverlayModal(ActiveModal.CONFIRM_QUIT)

            // --- Settings modal ---
            UiControlId.SETTINGS_CLOSE -> popOverlayAndResumeIfNeeded()
            UiControlId.SETTINGS_WALL_MODE -> updateSettings { it.copy(tapPlaceWalls = !it.tapPlaceWalls) }
            UiControlId.SETTINGS_AIM_MODE -> updateSettings { it.copy(reticleAiming = !it.reticleAiming) }
            UiControlId.SETTINGS_DOCK_SIDE -> updateSettings { it.copy(leftHandedDock = !it.leftHandedDock) }
            UiControlId.SETTINGS_SFX -> updateSettings { it.copy(sfxEnabled = !it.sfxEnabled) }
            UiControlId.SETTINGS_MUSIC -> updateSettings { it.copy(musicEnabled = !it.musicEnabled) }
            UiControlId.SETTINGS_VOICE -> updateSettings { it.copy(voiceEnabled = !it.voiceEnabled) }
            UiControlId.SETTINGS_HAPTICS -> updateSettings { it.copy(hapticsEnabled = !it.hapticsEnabled) }
            UiControlId.SETTINGS_REDUCED_MOTION -> updateSettings { it.copy(reducedMotion = !it.reducedMotion) }
            UiControlId.SETTINGS_ABOUT -> pushOverlayModal(ActiveModal.ABOUT)
            UiControlId.SETTINGS_RESET_BEST -> pushOverlayModal(ActiveModal.CONFIRM_RESET)

            // --- About / Help modals ---
            UiControlId.ABOUT_PRIVACY -> bridge.onOpenPrivacyPolicy()
            UiControlId.ABOUT_RATE -> bridge.onRateApp()
            UiControlId.ABOUT_CLOSE_X,
            UiControlId.ABOUT_CLOSE_BTN,
            UiControlId.HELP_CLOSE_X,
            UiControlId.HELP_GOT_IT,
            -> popOverlayAndResumeIfNeeded()

            // --- Overrun / Victory modals ---
            UiControlId.OVERRUN_RETRY -> retryCurrentHarbor()
            UiControlId.VICTORY_PLAY_AGAIN -> {
                if (engine.state.hasNextHarbor()) {
                    launchMatch(
                        mapIndex = engine.state.nextMapIndex(),
                        carryScore = engine.state.score,
                        carryShipsSunk = engine.state.shipsSunkTotal,
                        carrySappersKilled = engine.state.sappersKilledTotal,
                        carryPowderChains = engine.state.powderChainsTriggered,
                    )
                } else {
                    launchMatch(mapIndex = 0)
                }
            }

            UiControlId.OVERRUN_TITLE,
            UiControlId.VICTORY_TITLE,
            -> returnToTitle()

            // --- Confirm modal ---
            UiControlId.CONFIRM_CANCEL -> popOverlayAndResumeIfNeeded()
            UiControlId.CONFIRM_OK -> {
                when (activeModal) {
                    ActiveModal.CONFIRM_QUIT -> returnToTitle()
                    ActiveModal.CONFIRM_RESET -> {
                        saveData = repository.resetProgress()
                        popOverlayAndResumeIfNeeded()
                    }
                    else -> popOverlayAndResumeIfNeeded()
                }
            }

            // Dock controls are executed directly by IronQuayInputController.
            else -> Unit
        }
    }

    fun handleSystemBack() {
        if (splash.isActive) {
            splash.skip()
            return
        }
        when (activeModal) {
            ActiveModal.CONFIRM_QUIT,
            ActiveModal.CONFIRM_RESET,
            ActiveModal.SETTINGS,
            ActiveModal.ABOUT,
            ActiveModal.HELP,
            ActiveModal.PAUSE,
            -> popOverlayAndResumeIfNeeded()

            ActiveModal.OVERRUN,
            ActiveModal.VICTORY,
            -> returnToTitle()

            ActiveModal.NONE -> {
                if (engine.state.phase == HarborPhase.TITLE) {
                    bridge.onExitApp()
                } else {
                    openPauseModal()
                }
            }
        }
    }

    override fun resize(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        viewport.update(width, height, true)
        updateSafeInsets()
        recomputeViewportLayout()
    }

    override fun pause() {
        lifecyclePaused = true
        if (isInActiveGameplayPhase(engine.state.phase)) {
            engine.pause()
            if (activeModal == ActiveModal.NONE) {
                activeModal = ActiveModal.PAUSE
                clearModalStack()
            }
        }
        inputController.resetPointers()
        audioController.onPause()
    }

    override fun resume() {
        lifecyclePaused = false
        systemReducedMotion = bridge.systemReducedMotionProvider()
        audioController.onResume()
        updateSafeInsets()
        recomputeViewportLayout()
    }

    override fun render() {
        val rawDt = Gdx.graphics.deltaTime
        val dt = rawDt.coerceIn(0f, Tuning.MAX_DT)
        val settings = saveData.settings
        val reducedMotion = settings.reducedMotion || systemReducedMotion

        updateSafeInsets()

        if (!lifecyclePaused) {
            splash.step(dt, reducedMotion)
            if (!splash.isActive && activeModal == ActiveModal.NONE && engine.state.phase != HarborPhase.TITLE) {
                inputController.update(dt, engine, settings, activeModal, splashActive = false)
                engine.step(dt)
                checkEndOfRunTransition()
            }
            engine.state.drainAudioCues(audioCueConsumer)
            val renderState = if (engine.state.phase == HarborPhase.TITLE) titlePreviewState else engine.state
            worldRenderer.update(dt, renderState, reducedMotion)
            if (!reducedMotion) {
                uiAnimSeconds = (uiAnimSeconds + dt) % 628.3185f
            }
            val effectiveMusicPhase = if (activeModal != ActiveModal.NONE && engine.state.phase != HarborPhase.TITLE) {
                HarborPhase.PAUSED
            } else {
                engine.state.phase
            }
            audioController.updateMusic(effectiveMusicPhase, dt)
        }

        shouldInterceptSystemBack = splash.isActive ||
            activeModal != ActiveModal.NONE ||
            engine.state.phase != HarborPhase.TITLE

        recomputeViewportLayout()

        val worldW = viewport.worldWidth
        val worldH = viewport.worldHeight
        val leftX = viewport.camera.position.x - worldW * 0.5f
        val bottomY = viewport.camera.position.y - worldH * 0.5f
        val contentCenterX = viewportLayout.safeCenterX
        val contentCenterY = viewportLayout.safeCenterY

        val stateToDraw = if (engine.state.phase == HarborPhase.TITLE) titlePreviewState else engine.state
        val clearColor = HarborThemeGdxPalette.active.clearSky
        Gdx.gl.glClearColor(clearColor.r, clearColor.g, clearColor.b, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)

        viewport.apply()
        shapes.projectionMatrix = viewport.camera.combined
        batch.projectionMatrix = viewport.camera.combined

        if (stateToDraw.phase == HarborPhase.ARM) {
            engine.listRecommendedCannonPads(cannonPadsScratch)
        } else {
            cannonPadsScratch.clear()
        }

        worldRenderer.render(
            shapes = shapes,
            batch = batch,
            font = font,
            layout = layout,
            fontScaleFactor = fontScaleFactor,
            state = stateToDraw,
            gridX = viewportLayout.gridX,
            gridY = viewportLayout.gridY,
            playfieldScale = viewportLayout.playfieldScale,
            leftX = leftX,
            bottomY = bottomY,
            worldW = worldW,
            worldH = worldH,
            reducedMotion = reducedMotion,
            showReticle = stateToDraw.phase == HarborPhase.BATTLE && settings.reticleAiming && activeModal == ActiveModal.NONE,
            reticlePlayfieldX = inputController.reticlePlayfieldX,
            reticlePlayfieldY = inputController.reticlePlayfieldY,
            tapPulseX = inputController.lastTapFireX,
            tapPulseY = inputController.lastTapFireY,
            tapPulseTimer = inputController.tapFirePulseTimer,
            cannonPads = cannonPadsScratch,
        )

        hudAndModals.render(
            shapes = shapes,
            batch = batch,
            font = font,
            layout = layout,
            fontScaleFactor = fontScaleFactor,
            viewportLayout = viewportLayout,
            state = engine.state,
            saveData = saveData,
            activeModal = activeModal,
            pressedControlId = inputController.pressedControlId,
            isNewBestRun = isNewBestRun,
            bridge = bridge,
            logoTexture = logoTexture,
            reducedMotion = reducedMotion,
            animSeconds = uiAnimSeconds,
        )

        // Re-enable GL_BLEND after SpriteBatch.end() before blended ShapeRenderer splash overlay.
        if (splash.isActive) {
            drawSplashOverlay(leftX, bottomY, worldW, worldH, contentCenterX, contentCenterY)
        }

        if (!notifiedFirstFrame) {
            notifiedFirstFrame = true
            bridge.onFirstFrameRendered()
        }
    }

    private fun retryCurrentHarbor() {
        launchMatch(
            mapIndex = engine.state.mapIndex,
            carryScore = campaignCheckpointScore,
            carryShipsSunk = campaignCheckpointShipsSunk,
            carrySappersKilled = campaignCheckpointSappersKilled,
            carryPowderChains = campaignCheckpointPowderChains,
        )
    }

    private fun launchMatch(
        mapIndex: Int = saveData.selectedMapIndex,
        carryScore: Int = 0,
        carryShipsSunk: Int = 0,
        carrySappersKilled: Int = 0,
        carryPowderChains: Int = 0,
    ) {
        audioController.stopAllVoices()
        matchSeedCounter++
        val seed = SimRng.DEFAULT_SEED xor (matchSeedCounter * 0x9E3779B97F4A7C15UL.toLong()) xor mapIndex.toLong()
        campaignCheckpointScore = carryScore.coerceAtLeast(0)
        campaignCheckpointShipsSunk = carryShipsSunk.coerceAtLeast(0)
        campaignCheckpointSappersKilled = carrySappersKilled.coerceAtLeast(0)
        campaignCheckpointPowderChains = carryPowderChains.coerceAtLeast(0)
        engine.startMatch(
            mapIndex = mapIndex,
            seed = seed,
            carryScore = campaignCheckpointScore,
            carryShipsSunk = campaignCheckpointShipsSunk,
            carrySappersKilled = campaignCheckpointSappersKilled,
            carryPowderChains = campaignCheckpointPowderChains,
        )
        worldRenderer.clearVfx()
        inputController.resetForMatch()
        activeModal = ActiveModal.NONE
        clearModalStack()
        runOutcomeRecorded = false
        isNewBestRun = false
        recomputeViewportLayout()
    }

    private fun returnToTitle() {
        engine.state.phase = HarborPhase.TITLE
        engine.state.ships.clear()
        engine.state.sappers.clear()
        engine.ballistics.clearAllShells(engine.state)
        audioController.stopAllVoices()
        worldRenderer.clearVfx()
        inputController.resetPointers()
        activeModal = ActiveModal.NONE
        clearModalStack()
        runOutcomeRecorded = false
        isNewBestRun = false
        rebuildTitlePreview(saveData.selectedMapIndex)
    }

    private fun selectMap(mapIndex: Int) {
        saveData = repository.setSelectedMap(mapIndex)
        rebuildTitlePreview(saveData.selectedMapIndex)
    }

    private fun openPauseModal() {
        if (isInActiveGameplayPhase(engine.state.phase)) {
            engine.pause()
        }
        audioController.stopAllVoices()
        clearModalStack()
        activeModal = ActiveModal.PAUSE
        inputController.resetPointers()
    }

    private fun pushOverlayModal(modal: ActiveModal) {
        if (activeModal != ActiveModal.NONE && modalBackStackSize < modalBackStack.size) {
            modalBackStack[modalBackStackSize++] = activeModal
        }
        activeModal = modal
        inputController.resetPointers()
    }

    private fun popOverlayAndResumeIfNeeded() {
        activeModal = if (modalBackStackSize > 0) {
            modalBackStack[--modalBackStackSize]
        } else {
            ActiveModal.NONE
        }
        if (activeModal == ActiveModal.NONE && engine.state.phase == HarborPhase.PAUSED) {
            engine.resume()
        }
        inputController.resetPointers()
    }

    private fun clearModalStack() {
        modalBackStackSize = 0
        for (i in modalBackStack.indices) {
            modalBackStack[i] = ActiveModal.NONE
        }
    }

    private fun toggleMuteAll() {
        val current = saveData.settings
        val muted = !current.sfxEnabled && !current.musicEnabled && !current.voiceEnabled
        if (muted) {
            val allWereOff = !preMuteSfx && !preMuteMusic && !preMuteVoice
            val restoreSfx = if (allWereOff) true else preMuteSfx
            val restoreMusic = if (allWereOff) true else preMuteMusic
            val restoreVoice = if (allWereOff) true else preMuteVoice
            updateSettings { it.copy(sfxEnabled = restoreSfx, musicEnabled = restoreMusic, voiceEnabled = restoreVoice) }
        } else {
            preMuteSfx = current.sfxEnabled
            preMuteMusic = current.musicEnabled
            preMuteVoice = current.voiceEnabled
            updateSettings { it.copy(sfxEnabled = false, musicEnabled = false, voiceEnabled = false) }
        }
    }

    private fun updateSettings(transform: (IronQuaySettings) -> IronQuaySettings) {
        saveData = repository.updateSettings(transform)
        audioController.applySettings(saveData.settings)
        recomputeViewportLayout()
    }

    private fun checkEndOfRunTransition() {
        val phase = engine.state.phase
        if (phase != HarborPhase.VICTORY && phase != HarborPhase.OVERRUN) return
        if (!runOutcomeRecorded) {
            runOutcomeRecorded = true
            isNewBestRun = engine.state.score > saveData.bestScore && engine.state.score > 0
            saveData = repository.recordRunResult(
                waveReached = engine.state.wave,
                score = engine.state.score,
                victory = phase == HarborPhase.VICTORY && !engine.state.hasNextHarbor(),
            )
            inputController.resetPointers()
        }
        activeModal = if (phase == HarborPhase.VICTORY) ActiveModal.VICTORY else ActiveModal.OVERRUN
        clearModalStack()
    }

    private fun rebuildTitlePreview(mapIndex: Int) {
        val spec = HarborMapCatalog.mapAt(mapIndex)
        titlePreviewState.phase = HarborPhase.TITLE
        titlePreviewState.mapIndex = spec.index
        titlePreviewState.mapId = spec.id
        titlePreviewState.mapName = spec.displayName
        titlePreviewState.cannons.clear()
        titlePreviewState.ships.clear()
        titlePreviewState.sappers.clear()
        titlePreviewState.breachHints.clear()
        engine.ballistics.clearAllShells(titlePreviewState)

        HarborMapCatalog.applyMapToGrid(
            spec = spec,
            grid = titlePreviewState.grid,
            keepsOut = titlePreviewState.keeps,
        )

        val showcaseKeep = titlePreviewState.keeps.getOrNull(1) ?: titlePreviewState.keeps.firstOrNull()
        if (showcaseKeep != null) {
            showcaseKeep.isHomeKeep = true
            HarborMapCatalog.stampStarterWallRing(titlePreviewState.grid, showcaseKeep.spec, WallMaterial.TIMBER_1HP)
            for (idx in showcaseKeep.spec.starterCannonPads.indices) {
                val pad = showcaseKeep.spec.starterCannonPads[idx]
                val cannon = CannonEntity(id = idx + 1, col = pad.col, row = pad.row)
                cannon.aimAngleRad = when (idx) {
                    0 -> 0.14f
                    1 -> -0.08f
                    else -> -0.20f
                }
                titlePreviewState.cannons.add(cannon)
                for (dc in 0 until Tuning.CANNON_SIZE_TILES) {
                    for (dr in 0 until Tuning.CANNON_SIZE_TILES) {
                        titlePreviewState.grid.cell(pad.col + dc, pad.row + dr).cannonId = cannon.id
                    }
                }
            }
        }

        // Stage dramatic 3D ships & glowing 2.5D parabolic shell arcs across the cliff bastion diorama.
        if (titlePreviewState.cannons.isNotEmpty()) {
            val brigX = Tuning.PLAYFIELD_WIDTH * 0.80f
            val brigY = Tuning.PLAYFIELD_HEIGHT * 0.62f
            val sloopX = Tuning.PLAYFIELD_WIDTH * 0.74f
            val sloopY = Tuning.PLAYFIELD_HEIGHT * 0.31f
            val brig = ShipEntity(
                id = 1,
                kind = ShipKind.BRASS_BRIGANTINE,
                x = brigX,
                y = brigY,
                anchorX = brigX,
                anchorY = brigY,
                fireCooldown = 2f,
            )
            val sloop = ShipEntity(
                id = 2,
                kind = ShipKind.CORAL_SLOOP,
                x = sloopX,
                y = sloopY,
                anchorX = sloopX,
                anchorY = sloopY,
                fireCooldown = 1.5f,
            )
            titlePreviewState.ships.add(brig)
            titlePreviewState.ships.add(sloop)

            val c0 = titlePreviewState.cannons[0]
            stagePreviewShell(
                slotIndex = 0,
                side = Side.PLAYER,
                startX = c0.centerX,
                startY = c0.centerY,
                targetX = brig.x - 16f,
                targetY = brig.y + 4f,
                apex = 112f,
                progressU = 0.62f,
            )
            stagePreviewShell(
                slotIndex = 1,
                side = Side.ENEMY,
                startX = sloop.x,
                startY = sloop.y,
                targetX = c0.centerX + 36f,
                targetY = c0.centerY - 24f,
                apex = 96f,
                progressU = 0.56f,
            )
        }

        engine.enclosureSystem.updateWallMasks(titlePreviewState.grid)
        engine.enclosureSystem.evaluateEnclosures(
            grid = titlePreviewState.grid,
            keeps = titlePreviewState.keeps,
            cannons = titlePreviewState.cannons,
            breachHintsOut = null,
            computeBreachHints = false,
        )
    }

    private fun stagePreviewShell(
        slotIndex: Int,
        side: Side,
        startX: Float,
        startY: Float,
        targetX: Float,
        targetY: Float,
        apex: Float,
        progressU: Float,
    ) {
        val shell = titlePreviewState.shellPool[slotIndex]
        shell.reset()
        shell.active = true
        shell.id = slotIndex + 1
        shell.side = side
        shell.startX = startX
        shell.startY = startY
        shell.targetX = targetX
        shell.targetY = targetY
        shell.duration = 1.0f
        shell.elapsed = progressU
        shell.apexHeight = apex
        HarborBallistics.sampleArcPoint(startX, startY, targetX, targetY, apex, progressU, previewArcScratch)
        shell.x = previewArcScratch[0]
        shell.y = previewArcScratch[1]
        shell.z = previewArcScratch[2]
    }

    private fun isInActiveGameplayPhase(phase: HarborPhase): Boolean = when (phase) {
        HarborPhase.SELECT_KEEP,
        HarborPhase.ARM,
        HarborPhase.BATTLE,
        HarborPhase.REPAIR,
        -> true
        else -> false
    }

    private fun unprojectTouch(screenX: Int, screenY: Int) {
        touchWorldScratch.set(screenX.toFloat(), screenY.toFloat())
        viewport.unproject(touchWorldScratch)
    }

    private fun recomputeViewportLayout() {
        val worldW = viewport.worldWidth
        val worldH = viewport.worldHeight
        val leftX = viewport.camera.position.x - worldW * 0.5f
        val bottomY = viewport.camera.position.y - worldH * 0.5f
        viewportLayout.recompute(
            worldW = worldW,
            worldH = worldH,
            leftX = leftX,
            bottomY = bottomY,
            safeTop = safeTopWorld,
            safeBottom = safeBottomWorld,
            safeLeft = safeLeftWorld,
            safeRight = safeRightWorld,
            leftHandedDock = saveData.settings.leftHandedDock,
            modal = activeModal,
        )
    }

    private fun drawSplashOverlay(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        cx: Float,
        cy: Float,
    ) {
        IronQuayUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.setColor(
            IronQuayUiPalette.SKY_TOP.r,
            IronQuayUiPalette.SKY_TOP.g,
            IronQuayUiPalette.SKY_TOP.b,
            splash.backdropAlpha,
        )
        shapes.rect(leftX, bottomY, worldW, worldH)
        shapes.end()

        val logo = logoTexture ?: return
        val alpha = splash.contentAlpha
        if (alpha <= 0.01f) return
        val size = 180f * splash.contentScale
        batch.begin()
        batch.setColor(1f, 1f, 1f, alpha)
        batch.draw(logo, cx - size * 0.5f, cy - size * 0.5f + 16f, size, size)
        batch.setColor(1f, 1f, 1f, 1f)
        IronQuayUiPrimitives.drawCenteredText(
            batch, font, layout, "IRON QUAY",
            cx, cy - size * 0.5f - 18f,
            IronQuayTypography.HERO_SPLASH * fontScaleFactor,
            IronQuayUiPalette.TEXT_ON_LIGHT,
        )
        batch.end()
    }

    private fun updateSafeInsets() {
        val screenH = Gdx.graphics.height.toFloat()
        val screenW = Gdx.graphics.width.toFloat()
        if (screenH <= 0f || screenW <= 0f) return
        val reader = bridge.safeInsetsPxReader
        if (reader != null) {
            reader(safeInsetsPxBuffer)
            safeTopWorld = safeInsetsPxBuffer[0] * (viewport.worldHeight / screenH)
            safeBottomWorld = safeInsetsPxBuffer[1] * (viewport.worldHeight / screenH)
            safeLeftWorld = safeInsetsPxBuffer[2] * (viewport.worldWidth / screenW)
            safeRightWorld = safeInsetsPxBuffer[3] * (viewport.worldWidth / screenW)
        } else {
            val (topPx, bottomPx) = bridge.safeInsetsPxProvider()
            val (leftPx, rightPx) = bridge.safeHorizontalInsetsPxProvider()
            safeTopWorld = topPx * (viewport.worldHeight / screenH)
            safeBottomWorld = bottomPx * (viewport.worldHeight / screenH)
            safeLeftWorld = leftPx * (viewport.worldWidth / screenW)
            safeRightWorld = rightPx * (viewport.worldWidth / screenW)
        }
    }

    override fun dispose() {
        audioController.dispose()
        logoTexture?.dispose()
        logoTexture = null
        font.dispose()
        shapes.dispose()
        batch.dispose()
    }
}
