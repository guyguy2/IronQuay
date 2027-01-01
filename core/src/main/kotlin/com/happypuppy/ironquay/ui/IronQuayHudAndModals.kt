package com.happypuppy.ironquay.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.happypuppy.ironquay.PlatformBridge
import com.happypuppy.ironquay.sim.HarborMapCatalog
import com.happypuppy.ironquay.sim.HarborPhase
import com.happypuppy.ironquay.sim.HarborState
import com.happypuppy.ironquay.sim.IronQuaySaveData
import com.happypuppy.ironquay.sim.IronQuaySettings
import com.happypuppy.ironquay.sim.PolyominoBag
import com.happypuppy.ironquay.sim.PolyominoPiece
import com.happypuppy.ironquay.sim.Tuning
import com.happypuppy.ironquay.sim.WallMaterial
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sin

/**
 * Allocation-free renderer for Iron Quay's focused Title screen, 56u Top HUD Bar with
 * icon-first phase progression strip, 128u Contextual Dock, and all 8 Modal overlays.
 *
 * Uses [IronQuayIcons] vector glyphs exclusively for Tier-1 controls and top HUD icons (zero raw
 * ASCII icons), maintains >= 4.5:1 WCAG contrast on `#10242B` Aegean slate surfaces with `#F8FAFC`
 * tabular numerals, and re-enables `GL_BLEND` after every `SpriteBatch.end()` before blended shapes.
 */
class IronQuayHudAndModals {

    private val activeControlsScratch: MutableList<UiControlSpec> = ArrayList(20)
    private val pillRect = HitRect()
    private val headerBannerRect = HitRect()
    private val subPillRect = HitRect()
    private val statPill0 = HitRect()
    private val statPill1 = HitRect()
    private val statPill2 = HitRect()
    private val statPill3 = HitRect()
    private val statPill4 = HitRect()
    private val statPill5 = HitRect()
    private val helpCardRect = HitRect()

    private val disabledFill = Color(0.11f, 0.19f, 0.23f, 0.85f)
    private val disabledBorder = Color(0.20f, 0.31f, 0.36f, 1f)
    private val disabledText = Color(0.58f, 0.67f, 0.72f, 1f)
    private val activeToggleFill = Color(0.09f, 0.37f, 0.35f, 1f)
    private val brassBright = Color(0.99f, 0.88f, 0.48f, 1f)

    private val sbWave = StringBuilder(16)
    private val sbPhaseTimer = StringBuilder(24)
    private val sbCastles = StringBuilder(12)
    private val sbScore = StringBuilder(24)
    private val sbBest = StringBuilder(36)
    private val sbAux = StringBuilder(36)
    private var groupIconCx: Float = 0f
    private var groupTextCx: Float = 0f

    fun render(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        fontScaleFactor: Float,
        viewportLayout: HarborViewportLayout,
        state: HarborState,
        saveData: IronQuaySaveData,
        activeModal: ActiveModal,
        pressedControlId: UiControlId?,
        isNewBestRun: Boolean,
        bridge: PlatformBridge,
        logoTexture: Texture?,
        reducedMotion: Boolean = false,
        animSeconds: Float = state.elapsedMatchSeconds,
    ) {
        val settings = saveData.settings
        val phase = state.phase

        if (phase == HarborPhase.TITLE) {
            renderTitleScreen(
                shapes = shapes,
                batch = batch,
                font = font,
                layout = layout,
                fontScaleFactor = fontScaleFactor,
                vl = viewportLayout,
                saveData = saveData,
                pressedControlId = pressedControlId,
                bridge = bridge,
            )
        } else {
            renderTopHudBar(
                shapes = shapes,
                batch = batch,
                font = font,
                layout = layout,
                fontScaleFactor = fontScaleFactor,
                vl = viewportLayout,
                state = state,
                settings = settings,
                pressedControlId = pressedControlId,
                reducedMotion = reducedMotion,
            )
            if (activeModal == ActiveModal.NONE &&
                phase != HarborPhase.PAUSED &&
                phase != HarborPhase.OVERRUN &&
                phase != HarborPhase.VICTORY
            ) {
                renderContextualDock(
                    shapes = shapes,
                    batch = batch,
                    font = font,
                    layout = layout,
                    fontScaleFactor = fontScaleFactor,
                    vl = viewportLayout,
                    state = state,
                    settings = settings,
                    pressedControlId = pressedControlId,
                    reducedMotion = reducedMotion,
                    animSeconds = animSeconds,
                )
            }
        }

        if (activeModal != ActiveModal.NONE) {
            renderModal(
                shapes = shapes,
                batch = batch,
                font = font,
                layout = layout,
                fontScaleFactor = fontScaleFactor,
                vl = viewportLayout,
                state = state,
                saveData = saveData,
                modal = activeModal,
                pressedControlId = pressedControlId,
                isNewBestRun = isNewBestRun,
                bridge = bridge,
                logoTexture = logoTexture,
                reducedMotion = reducedMotion,
                animSeconds = animSeconds,
            )
        }
    }

    // -------------------------------------------------------------------------
    // FOCUSED TITLE SCREEN (Live 45-degree diorama + PLAY CTA + 3-map picker)
    // -------------------------------------------------------------------------

    private fun renderTitleScreen(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        fontScaleFactor: Float,
        vl: HarborViewportLayout,
        saveData: IronQuaySaveData,
        pressedControlId: UiControlId?,
        bridge: PlatformBridge,
    ) {
        val settings = saveData.settings
        val muted = !settings.sfxEnabled && !settings.musicEnabled && !settings.voiceEnabled
        val theme = HarborThemeGdxPalette.active

        // Light scrim preserving crisp visibility of the live 45-degree cliff bastion diorama.
        IronQuayUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.setColor(0.03f, 0.08f, 0.12f, 0.28f)
        shapes.rect(vl.leftX, vl.bottomY, vl.worldW, vl.worldH)

        // Hero title banner positioned cleanly above the PLAY CTA.
        val headerW = 540f
        val headerH = 112f
        val topBtnBottom = vl.rectOf(UiControlId.TITLE_MUTE).y
        val playRect = vl.rectOf(UiControlId.TITLE_PLAY)
        val playTop = playRect.y + playRect.h
        val headerY = (playTop + (topBtnBottom - playTop - headerH) * 0.52f).coerceAtLeast(playTop + 18f)
        headerBannerRect.set(vl.safeCenterX - headerW * 0.5f, headerY, headerW, headerH)
        IronQuayUiPrimitives.drawBorderedRect(
            shapes,
            headerBannerRect.x,
            headerBannerRect.y,
            headerBannerRect.w,
            headerBannerRect.h,
            radius = 16f,
            fill = theme.hudBg,
            border = theme.hudBorder,
            borderWidth = 3f,
        )
        IronQuayIcons.drawIsoBastionCube(
            shapes,
            headerBannerRect.x + 48f,
            headerBannerRect.centerY,
            theme.wallHighlight,
            theme.wallBody,
            theme.wallDark,
            theme.keepRoofClaimedHi,
            theme.keepPennant,
            IronQuayUiPalette.INK,
            scale = 1.45f,
        )
        IronQuayIcons.drawIsoBastionCube(
            shapes,
            headerBannerRect.x + headerBannerRect.w - 48f,
            headerBannerRect.centerY,
            theme.wallHighlight,
            theme.wallBody,
            theme.wallDark,
            theme.keepRoofClaimedHi,
            theme.keepPennant,
            IronQuayUiPalette.INK,
            scale = 1.45f,
        )

        // When no runs have been played, show the 3-icon phase progression strip inside the title banner.
        if (saveData.runsPlayed <= 0) {
            val stepW = 46f
            val stepH = 28f
            val chevGap = 18f
            val stripW = stepW * 3f + chevGap * 2f + 16f
            val stripH = 36f
            val sx = headerBannerRect.centerX - stripW * 0.5f
            val sy = headerBannerRect.y + 12f
            IronQuayUiPrimitives.drawBorderedRect(
                shapes, sx, sy, stripW, stripH,
                radius = 9f,
                fill = theme.hudBgSolid,
                border = theme.hudBorderSubtle,
                borderWidth = 1.4f,
            )
            val s0x = sx + 8f
            val s1x = s0x + stepW + chevGap
            val s2x = s1x + stepW + chevGap
            val stepY = sy + (stripH - stepH) * 0.5f
            val stepCy = stepY + stepH * 0.5f
            IronQuayUiPrimitives.drawBorderedRect(shapes, s0x, stepY, stepW, stepH, 6f, theme.hudElevated, theme.hudBorderSubtle, 1.1f)
            IronQuayUiPrimitives.drawBorderedRect(shapes, s1x, stepY, stepW, stepH, 6f, theme.hudElevated, theme.hudBorderSubtle, 1.1f)
            IronQuayUiPrimitives.drawBorderedRect(shapes, s2x, stepY, stepW, stepH, 6f, theme.hudElevated, theme.hudBorderSubtle, 1.1f)
            IronQuayIcons.drawCannonTopDown(shapes, s0x + stepW * 0.5f, stepCy, theme.brassWallBright, theme.hudBgSolid, 0.86f)
            IronQuayIcons.drawBattleSalvo(shapes, s1x + stepW * 0.5f, stepCy, theme.brassWallBright, theme.textPrimary, theme.hudElevated, 0.86f)
            IronQuayIcons.drawWallRepair(shapes, s2x + stepW * 0.5f, stepCy, theme.wallHighlight, theme.brassWallBright, theme.hudBgSolid, 0.86f)
            IronQuayIcons.drawChevronRight(shapes, s0x + stepW + chevGap * 0.5f, stepCy, theme.hudAccent, 0.85f)
            IronQuayIcons.drawChevronRight(shapes, s1x + stepW + chevGap * 0.5f, stepCy, theme.hudAccent, 0.85f)
        }

        // Top-right Tier-1 icon utility buttons.
        drawIconButtonShape(shapes, vl.rectOf(UiControlId.TITLE_MUTE), pressedControlId == UiControlId.TITLE_MUTE, theme)
        IronQuayIcons.drawSpeaker(
            shapes,
            vl.rectOf(UiControlId.TITLE_MUTE).centerX,
            vl.rectOf(UiControlId.TITLE_MUTE).centerY,
            if (muted) IronQuayUiPalette.ACCENT_DANGER else theme.textPrimary,
            muted = muted,
            scale = 1.0f,
        )

        drawIconButtonShape(shapes, vl.rectOf(UiControlId.TITLE_SETTINGS), pressedControlId == UiControlId.TITLE_SETTINGS, theme)
        IronQuayIcons.drawSettingsGear(
            shapes,
            vl.rectOf(UiControlId.TITLE_SETTINGS).centerX,
            vl.rectOf(UiControlId.TITLE_SETTINGS).centerY,
            theme.textPrimary,
            theme.hudElevated,
            scale = 1.0f,
        )

        drawIconButtonShape(shapes, vl.rectOf(UiControlId.TITLE_HELP), pressedControlId == UiControlId.TITLE_HELP, theme)
        IronQuayIcons.drawHelpBadge(
            shapes,
            vl.rectOf(UiControlId.TITLE_HELP).centerX,
            vl.rectOf(UiControlId.TITLE_HELP).centerY,
            theme.textPrimary,
            theme.hudElevated,
            scale = 1.0f,
        )

        drawIconButtonShape(shapes, vl.rectOf(UiControlId.TITLE_ABOUT), pressedControlId == UiControlId.TITLE_ABOUT, theme)
        IronQuayIcons.drawInfoBadge(
            shapes,
            vl.rectOf(UiControlId.TITLE_ABOUT).centerX,
            vl.rectOf(UiControlId.TITLE_ABOUT).centerY,
            theme.textPrimary,
            theme.hudElevated,
            scale = 1.0f,
        )

        // Prominent brass PLAY CTA button.
        val playPressed = pressedControlId == UiControlId.TITLE_PLAY
        IronQuayUiPrimitives.drawButton(
            shapes,
            playRect,
            fill = if (playPressed) theme.hudPressed else theme.actionPrimaryBg,
            border = if (playPressed) theme.hudBorder else brassBright,
            radius = 14f,
            borderWidth = 3f,
        )
        IronQuayIcons.drawPlayTriangle(
            shapes,
            playRect.centerX - 52f,
            playRect.centerY,
            if (playPressed) theme.textPrimary else theme.textOnPrimary,
            scale = 1.30f,
        )

        // 3 Harbor Map Selector Pills.
        for (idx in 0 until HarborMapCatalog.MAP_COUNT) {
            val id = mapControlId(idx)
            val rect = vl.rectOf(id)
            val selected = saveData.selectedMapIndex == idx
            val pressed = pressedControlId == id
            val fill = when {
                pressed -> theme.hudPressed
                selected -> theme.hudSecondaryBg
                else -> theme.hudBg
            }
            val border = if (selected) theme.hudBorder else theme.hudBorderSubtle
            IronQuayUiPrimitives.drawButton(shapes, rect, fill, border, radius = 10f, borderWidth = if (selected) 2.5f else 2f)
            if (selected) {
                IronQuayIcons.drawCheckmark(
                    shapes,
                    rect.x + 20f,
                    rect.centerY,
                    theme.hudAccent,
                    scale = 0.85f,
                )
            }
        }

        // Offline trust pill footer.
        val trustW = 360f
        val trustH = 26f
        subPillRect.set(vl.safeCenterX - trustW * 0.5f, vl.safeBottomY + 12f, trustW, trustH)
        IronQuayUiPrimitives.drawBorderedRect(
            shapes,
            subPillRect.x,
            subPillRect.y,
            subPillRect.w,
            subPillRect.h,
            radius = 12f,
            fill = theme.hudBg,
            border = theme.hudBorderSubtle,
            borderWidth = 1.5f,
        )
        shapes.end()

        // Title text pass.
        batch.begin()
        IronQuayUiPrimitives.drawCenteredText(
            batch, font, layout,
            "IRON QUAY",
            headerBannerRect.centerX,
            headerBannerRect.y + headerBannerRect.h - 36f,
            IronQuayTypography.HERO_TITLE * fontScaleFactor,
            theme.textPrimary,
        )
        if (saveData.runsPlayed > 0) {
            sbBest.setLength(0)
            sbBest.append("BEST WAVE ").append(saveData.bestWave)
                .append(" - SCORE ").append(saveData.bestScore)
            IronQuayUiPrimitives.drawCenteredText(
                batch, font, layout,
                sbBest,
                headerBannerRect.centerX,
                headerBannerRect.y + 28f,
                IronQuayTypography.BODY * fontScaleFactor,
                theme.hudAccent,
            )
        }

        IronQuayUiPrimitives.drawCenteredText(
            batch, font, layout,
            "PLAY",
            playRect.centerX + 12f,
            playRect.centerY,
            IronQuayTypography.CTA_PRIMARY * fontScaleFactor,
            if (playPressed) theme.textPrimary else theme.textOnPrimary,
        )

        for (idx in 0 until HarborMapCatalog.MAP_COUNT) {
            val rect = vl.rectOf(mapControlId(idx))
            val selected = saveData.selectedMapIndex == idx
            val textX = if (selected) rect.centerX + 8f else rect.centerX
            IronQuayUiPrimitives.drawCenteredText(
                batch, font, layout,
                MAP_NAMES_UPPER[idx],
                textX,
                rect.centerY,
                IronQuayTypography.BADGE * fontScaleFactor,
                if (selected) theme.textPrimary else theme.textSecondary,
            )
        }

        IronQuayUiPrimitives.drawCenteredText(
            batch, font, layout,
            bridge.offlineNotice,
            subPillRect.centerX,
            subPillRect.centerY,
            IronQuayTypography.BADGE * 0.90f * fontScaleFactor,
            theme.textSecondary,
        )
        batch.end()
    }

    // -------------------------------------------------------------------------
    // TOP HUD BAR (56u, `ARM > BATTLE > REPAIR` progression strip + pills)
    // -------------------------------------------------------------------------

    private fun renderTopHudBar(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        fontScaleFactor: Float,
        vl: HarborViewportLayout,
        state: HarborState,
        settings: IronQuaySettings,
        pressedControlId: UiControlId?,
        reducedMotion: Boolean,
    ) {
        val muted = !settings.sfxEnabled && !settings.musicEnabled && !settings.voiceEnabled
        val theme = HarborThemeGdxPalette.active
        vl.computeTopBarHudPills()

        val timerUrgent = (state.phase == HarborPhase.REPAIR || state.phase == HarborPhase.ARM) &&
            state.phaseTimer in 0.01f..Tuning.COUNTDOWN_URGENCY_SECONDS
        val timerFrac = if (timerUrgent && !reducedMotion) {
            (state.phaseTimer - floor(state.phaseTimer.toDouble()).toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val timerPulse = timerFrac * timerFrac
        val zeroCastlesDanger = state.phase == HarborPhase.REPAIR && state.enclosedKeepCount <= 0

        IronQuayUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)

        // Full-width top bar backdrop strip (extends behind cutouts/margins).
        shapes.color = theme.hudBg
        shapes.rect(vl.leftX, vl.barY, vl.worldW, vl.barH + vl.safeTop)
        shapes.color = theme.hudBorder
        shapes.rect(vl.leftX, vl.barY, vl.worldW, 2.5f)

        // Pill 1: Wave (naval pennant + tabular counter).
        IronQuayUiPrimitives.drawBorderedRect(
            shapes, vl.hudWavePillRect.x, vl.hudWavePillRect.y, vl.hudWavePillRect.w, vl.hudWavePillRect.h, 10f,
            fill = theme.hudSecondaryBg,
            border = theme.hudBorder,
            borderWidth = 1.8f,
        )
        IronQuayIcons.drawWaveFlag(
            shapes,
            vl.hudWavePillRect.x + 21f,
            vl.hudWavePillRect.centerY,
            poleColor = theme.textPrimary,
            flagColor = theme.brassWallBright,
            waveColor = theme.hudAccent,
            scale = 0.88f,
        )

        // Pill 2: Icon-only 3-phase progression strip separated by chevrons.
        val strip = vl.hudPhaseStripRect
        IronQuayUiPrimitives.drawBorderedRect(
            shapes, strip.x, strip.y, strip.w, strip.h, 10f,
            fill = theme.hudBgSolid,
            border = theme.hudBorder,
            borderWidth = 1.6f,
        )
        val effectivePhase = if (state.phase == HarborPhase.PAUSED) state.phaseBeforePause else state.phase
        val armActive = effectivePhase == HarborPhase.ARM || effectivePhase == HarborPhase.SELECT_KEEP
        val battleActive = effectivePhase == HarborPhase.BATTLE
        val repairActive = effectivePhase == HarborPhase.REPAIR
        drawPhaseStepPill(shapes, vl.hudPhaseStep0Rect, armActive, theme)
        drawPhaseStepPill(shapes, vl.hudPhaseStep1Rect, battleActive, theme)
        drawPhaseStepPill(shapes, vl.hudPhaseStep2Rect, repairActive, theme)
        IronQuayIcons.drawCannonTopDown(
            shapes,
            vl.hudPhaseStep0Rect.centerX,
            vl.hudPhaseStep0Rect.centerY,
            brassColor = if (armActive) theme.brassWallBright else theme.textMuted,
            inkColor = theme.hudBgSolid,
            scale = if (armActive) 0.96f else 0.78f,
        )
        IronQuayIcons.drawBattleSalvo(
            shapes,
            vl.hudPhaseStep1Rect.centerX,
            vl.hudPhaseStep1Rect.centerY,
            burstColor = if (battleActive) theme.brassWallBright else theme.textMuted,
            coreColor = if (battleActive) theme.textPrimary else theme.textMuted,
            cutoutColor = if (battleActive) theme.phaseStepActiveBg else theme.phaseStepInactiveBg,
            scale = if (battleActive) 0.96f else 0.78f,
        )
        IronQuayIcons.drawWallRepair(
            shapes,
            vl.hudPhaseStep2Rect.centerX,
            vl.hudPhaseStep2Rect.centerY,
            wallColor = if (repairActive) theme.wallHighlight else theme.textMuted,
            toolColor = if (repairActive) theme.brassWallBright else theme.textMuted,
            inkColor = theme.hudBgSolid,
            scale = if (repairActive) 0.96f else 0.78f,
        )
        val c1x = (vl.hudPhaseStep0Rect.x + vl.hudPhaseStep0Rect.w + vl.hudPhaseStep1Rect.x) * 0.5f
        val c2x = (vl.hudPhaseStep1Rect.x + vl.hudPhaseStep1Rect.w + vl.hudPhaseStep2Rect.x) * 0.5f
        IronQuayIcons.drawChevronRight(shapes, c1x, strip.centerY, theme.hudBorder, 0.85f)
        IronQuayIcons.drawChevronRight(shapes, c2x, strip.centerY, theme.hudBorder, 0.85f)

        // Pill 3: Countdown Timer dial (pulses rhythmically on each <= 5s tick unless reducedMotion is enabled).
        val timerFill = if (timerUrgent) IronQuayUiPalette.ACTION_DANGER_BG else theme.hudCardRow
        val timerBorderColor = when {
            timerUrgent && !reducedMotion && timerPulse > 0.35f -> brassBright
            timerUrgent -> IronQuayUiPalette.ACCENT_DANGER
            else -> theme.hudBorder
        }
        val timerBorderWidth = when {
            timerUrgent && reducedMotion -> 2.4f
            timerUrgent -> 1.8f + timerPulse * 1.8f
            else -> 1.5f
        }
        IronQuayUiPrimitives.drawBorderedRect(
            shapes, vl.hudTimerPillRect.x, vl.hudTimerPillRect.y, vl.hudTimerPillRect.w, vl.hudTimerPillRect.h, 10f,
            fill = timerFill,
            border = timerBorderColor,
            borderWidth = timerBorderWidth,
        )
        val showClockIcon = state.phase == HarborPhase.ARM ||
            state.phase == HarborPhase.BATTLE ||
            state.phase == HarborPhase.REPAIR
        if (showClockIcon) {
            IronQuayIcons.drawClock(
                shapes,
                vl.hudTimerPillRect.x + 22f,
                vl.hudTimerPillRect.centerY,
                color = if (timerUrgent) theme.textPrimary else theme.hudAccent,
                cutout = timerFill,
                scale = 0.88f,
            )
        }

        // Pill 4: Enclosed Castles.
        IronQuayUiPrimitives.drawBorderedRect(
            shapes, vl.hudCastlesPillRect.x, vl.hudCastlesPillRect.y, vl.hudCastlesPillRect.w, vl.hudCastlesPillRect.h, 10f,
            fill = if (zeroCastlesDanger) IronQuayUiPalette.ACTION_DANGER_BG else theme.hudCardRow,
            border = if (zeroCastlesDanger) IronQuayUiPalette.ACCENT_DANGER else theme.hudBorderSubtle,
            borderWidth = 1.5f,
        )
        IronQuayIcons.drawCastleKeep(
            shapes,
            vl.hudCastlesPillRect.x + 22f,
            vl.hudCastlesPillRect.centerY,
            theme.keepOuterWall,
            if (zeroCastlesDanger) IronQuayUiPalette.RIVAL_RED else theme.keepRoofClaimed,
            IronQuayUiPalette.INK,
            scale = 0.82f,
        )

        // Pill 5: Score (brass star + tabular value).
        IronQuayUiPrimitives.drawBorderedRect(
            shapes, vl.hudScorePillRect.x, vl.hudScorePillRect.y, vl.hudScorePillRect.w, vl.hudScorePillRect.h, 10f,
            fill = theme.hudCardRow,
            border = theme.hudBorderSubtle,
            borderWidth = 1.5f,
        )
        IronQuayIcons.drawStar(
            shapes,
            vl.hudScorePillRect.x + 25f,
            vl.hudScorePillRect.centerY,
            color = theme.brassWallBright,
            cutout = null,
            scale = 0.86f,
        )

        // Right-aligned Tier-1 icon controls (Help, Settings, Mute, Pause).
        val helpRect = vl.rectOf(UiControlId.HUD_HELP)
        drawIconButtonShape(shapes, helpRect, pressedControlId == UiControlId.HUD_HELP, theme)
        IronQuayIcons.drawHelpBadge(shapes, helpRect.centerX, helpRect.centerY, theme.textPrimary, theme.hudElevated)

        val setRect = vl.rectOf(UiControlId.HUD_SETTINGS)
        drawIconButtonShape(shapes, setRect, pressedControlId == UiControlId.HUD_SETTINGS, theme)
        IronQuayIcons.drawSettingsGear(shapes, setRect.centerX, setRect.centerY, theme.textPrimary, theme.hudElevated)

        val muteRect = vl.rectOf(UiControlId.HUD_MUTE)
        drawIconButtonShape(shapes, muteRect, pressedControlId == UiControlId.HUD_MUTE, theme)
        IronQuayIcons.drawSpeaker(
            shapes, muteRect.centerX, muteRect.centerY,
            if (muted) IronQuayUiPalette.ACCENT_DANGER else theme.textPrimary,
            muted = muted,
        )

        val pauseRect = vl.rectOf(UiControlId.HUD_PAUSE)
        drawIconButtonShape(shapes, pauseRect, pressedControlId == UiControlId.HUD_PAUSE, theme)
        IronQuayIcons.drawPauseBars(shapes, pauseRect.centerX, pauseRect.centerY, theme.textPrimary)

        shapes.end()

        // Text pass (tabular digits, zero redundant word labels in top bar).
        val textY = vl.hudWavePillRect.centerY
        batch.begin()
        sbWave.setLength(0)
        sbWave.append(state.wave).append('/').append(state.totalWaves)
        IronQuayUiPrimitives.drawCenteredText(
            batch, font, layout, sbWave,
            vl.hudWavePillRect.x + 56f, textY,
            IronQuayTypography.HUD_RESOURCE * 0.88f * fontScaleFactor,
            theme.textPrimary,
        )

        formatCompactPhaseTimer(state, sbPhaseTimer)
        val timerTextX = if (showClockIcon) vl.hudTimerPillRect.x + 59f else vl.hudTimerPillRect.centerX
        IronQuayUiPrimitives.drawCenteredText(
            batch, font, layout, sbPhaseTimer,
            timerTextX, textY,
            IronQuayTypography.HUD_RESOURCE * 0.88f * fontScaleFactor,
            if (timerUrgent) theme.textPrimary else theme.hudAccent,
        )

        sbCastles.setLength(0)
        sbCastles.append(state.enclosedKeepCount).append('/').append(state.keeps.size.coerceAtLeast(3))
        IronQuayUiPrimitives.drawCenteredText(
            batch, font, layout, sbCastles,
            vl.hudCastlesPillRect.x + 56f, textY,
            IronQuayTypography.HUD_RESOURCE * 0.88f * fontScaleFactor,
            theme.textPrimary,
        )

        sbScore.setLength(0)
        sbScore.append(state.score)
        val scoreTextX = (vl.hudScorePillRect.x + 42f + (vl.hudScorePillRect.x + vl.hudScorePillRect.w - 8f)) * 0.5f
        IronQuayUiPrimitives.drawCenteredText(
            batch, font, layout, sbScore,
            scoreTextX, textY,
            IronQuayTypography.HUD_RESOURCE * 0.90f * fontScaleFactor,
            theme.textPrimary,
        )
        batch.end()
    }

    private fun drawPhaseStepPill(shapes: ShapeRenderer, rect: HitRect, active: Boolean, theme: HarborThemeGdxColors) {
        IronQuayUiPrimitives.drawBorderedRect(
            shapes,
            rect.x,
            rect.y,
            rect.w,
            rect.h,
            radius = 7f,
            fill = if (active) theme.phaseStepActiveBg else theme.phaseStepInactiveBg,
            border = if (active) theme.phaseStepActiveBorder else theme.hudBorderSubtle,
            borderWidth = if (active) 2.4f else 1.0f,
        )
    }

    // -------------------------------------------------------------------------
    // CONTEXTUAL 128u DOCK (mirrorable via leftHandedDock)
    // -------------------------------------------------------------------------

    private fun renderContextualDock(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        fontScaleFactor: Float,
        vl: HarborViewportLayout,
        state: HarborState,
        settings: IronQuaySettings,
        pressedControlId: UiControlId?,
        reducedMotion: Boolean,
        animSeconds: Float,
    ) {
        val dock = vl.dockRect
        val phase = state.phase
        val theme = HarborThemeGdxPalette.active
        val pulse = if (reducedMotion) 0.5f else (0.5f + 0.5f * sin(animSeconds.toDouble() * 4.2).toFloat())

        IronQuayUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)

        IronQuayUiPrimitives.drawBorderedRect(
            shapes, dock.x, dock.y, dock.w, dock.h,
            radius = 12f,
            fill = theme.dockBg,
            border = theme.hudBorder,
            borderWidth = 2.2f,
        )

        vl.collectActiveControls(phase, ActiveModal.NONE, settings, activeControlsScratch, state)

        when (phase) {
            HarborPhase.REPAIR -> {
                val preview = vl.dockPreviewRect
                val isBrassPiece = state.activePiece?.material == WallMaterial.BRASS_2HP
                IronQuayUiPrimitives.drawBorderedRect(
                    shapes, preview.x, preview.y, preview.w, preview.h,
                    radius = 8f,
                    fill = theme.hudCardRow,
                    border = if (isBrassPiece) brassBright else theme.hudBorderSubtle,
                    borderWidth = if (isBrassPiece) 2.6f else 1.5f,
                )
                val piece = state.activePiece
                if (piece != null) {
                    drawPolyominoMiniPreview(shapes, theme, preview, piece)
                } else {
                    IronQuayUiPrimitives.drawBorderedRect(
                        shapes, preview.centerX - 18f, preview.centerY - 18f, 36f, 36f,
                        radius = 4f, fill = theme.hudBgSolid, border = theme.hudBorderSubtle, borderWidth = 1.5f,
                    )
                }

                // Read-only icon-first status pill below SKIP: earned Brass 2-HP badge or +1 cannon expand hint.
                val showBrassStatus = isBrassPiece || state.earnedBrassWallCharges > 0
                val showExpandHint = !showBrassStatus &&
                    state.enclosedKeepCount > 0 &&
                    !state.hasOpenCannonPad &&
                    state.aliveCannonCount() < Tuning.MAX_CANNONS
                if (showBrassStatus || showExpandHint) {
                    subPillRect.set(dock.x + 8f, dock.y + 8f, dock.w - 16f, 56f)
                    IronQuayUiPrimitives.drawBorderedRect(
                        shapes, subPillRect.x, subPillRect.y, subPillRect.w, subPillRect.h,
                        radius = 8f,
                        fill = theme.hudCardRow,
                        border = if (showBrassStatus) theme.hudBorder else theme.hudBorderSubtle,
                        borderWidth = if (showBrassStatus) 1.8f else 1.4f,
                    )
                    if (showBrassStatus) {
                        IronQuayIcons.drawBrassWallBadge(
                            shapes,
                            subPillRect.x + 30f,
                            subPillRect.centerY,
                            wallColor = theme.brassWallBody,
                            highlightColor = theme.brassWallBright,
                            rivetColor = theme.brassWallHighlight,
                            inkColor = IronQuayUiPalette.INK,
                            scale = 1.25f,
                        )
                    } else {
                        IronQuayIcons.drawCannonTopDown(
                            shapes,
                            subPillRect.x + 34f,
                            subPillRect.centerY,
                            theme.cannonBarrel,
                            IronQuayUiPalette.INK,
                            scale = 1.08f,
                        )
                    }
                }
            }

            HarborPhase.ARM -> {
                pillRect.set(dock.x + 8f, dock.y + dock.h - 160f, dock.w - 16f, 148f)
                IronQuayUiPrimitives.drawBorderedRect(
                    shapes, pillRect.x, pillRect.y, pillRect.w, pillRect.h,
                    radius = 8f, fill = theme.hudCardRow, border = theme.hudBorder, borderWidth = 1.6f,
                )
                // Row 1: cannon icon + xN tabular badge.
                IronQuayIcons.drawCannonTopDown(
                    shapes, pillRect.x + 34f, pillRect.y + 114f,
                    theme.cannonBarrel, IronQuayUiPalette.INK, scale = 1.20f,
                )
                // Subtle horizontal divider separating count from courtyard-tap schematic.
                shapes.color = theme.hudBorderSubtle
                shapes.rect(pillRect.x + 12f, pillRect.y + 84f, pillRect.w - 24f, 1.5f)
                // Row 2: minimal courtyard ring with pulsing tap ripple inside.
                IronQuayIcons.drawCourtyardTapSchematic(
                    shapes,
                    pillRect.centerX,
                    pillRect.y + 42f,
                    wallColor = theme.wallHighlight,
                    courtyardColor = theme.courtyardFill,
                    accentColor = theme.hudAccent,
                    dotColor = theme.brassWallBright,
                    inkColor = IronQuayUiPalette.INK,
                    pulse = pulse,
                    scale = 1.38f,
                )
            }

            HarborPhase.BATTLE -> {
                var readyCannons = 0
                for (ci in state.cannons.indices) {
                    val c = state.cannons[ci]
                    if (c.alive && c.active && c.isReadyToFire()) readyCannons++
                }
                pillRect.set(dock.x + 8f, dock.y + dock.h - 178f, dock.w - 16f, 166f)
                IronQuayUiPrimitives.drawBorderedRect(
                    shapes, pillRect.x, pillRect.y, pillRect.w, pillRect.h,
                    radius = 8f, fill = theme.hudCardRow, border = theme.hudBorderSubtle, borderWidth = 1.6f,
                )
                // Row 1: ready cannon icon + "3/3".
                IronQuayIcons.drawCannonTopDown(
                    shapes, pillRect.x + 30f, pillRect.y + 134f,
                    if (readyCannons > 0) theme.brassWallBright else theme.textMuted,
                    IronQuayUiPalette.INK, scale = 1.05f,
                )
                // Row 2: enemy ship badge + remaining ship count.
                IronQuayIcons.drawShipBadge(
                    shapes, pillRect.x + 30f, pillRect.y + 92f,
                    IronQuayUiPalette.RIVAL_RED, theme.wallHighlight, IronQuayUiPalette.INK, scale = 1.12f,
                )
                // Subtle divider above active aim mode icon badge.
                shapes.color = theme.hudBorderSubtle
                shapes.rect(pillRect.x + 12f, pillRect.y + 66f, pillRect.w - 24f, 1.5f)
                // Row 3: compact tap/reticle aim mode indicator.
                subPillRect.set(pillRect.x + 12f, pillRect.y + 11f, pillRect.w - 24f, 44f)
                IronQuayUiPrimitives.drawBorderedRect(
                    shapes, subPillRect.x, subPillRect.y, subPillRect.w, subPillRect.h,
                    radius = 8f,
                    fill = theme.hudBgSolid,
                    border = if (settings.reticleAiming) theme.brassWallBright else theme.hudAccent,
                    borderWidth = 1.5f,
                )
                if (settings.reticleAiming) {
                    IronQuayIcons.drawDragReticle(
                        shapes,
                        subPillRect.centerX,
                        subPillRect.centerY,
                        color = theme.textPrimary,
                        cutoutColor = theme.hudBgSolid,
                        arrowColor = theme.brassWallBright,
                        scale = 1.02f,
                    )
                } else {
                    IronQuayIcons.drawTapRipple(
                        shapes,
                        subPillRect.centerX,
                        subPillRect.centerY,
                        ringColor = theme.hudAccent,
                        dotColor = theme.brassWallBright,
                        cutoutColor = theme.hudBgSolid,
                        pulse = pulse,
                        scale = 1.05f,
                    )
                }
            }

            HarborPhase.SELECT_KEEP -> {
                pillRect.set(dock.x + 8f, dock.y + dock.h - 154f, dock.w - 16f, 142f)
                IronQuayUiPrimitives.drawBorderedRect(
                    shapes, pillRect.x, pillRect.y, pillRect.w, pillRect.h,
                    radius = 8f, fill = theme.hudCardRow, border = theme.hudBorder, borderWidth = 1.6f,
                )
                val targetCy = pillRect.y + 84f
                IronQuayIcons.drawTargetRing(
                    shapes,
                    pillRect.centerX,
                    targetCy,
                    ringColor = theme.hudAccent,
                    cutoutColor = theme.hudCardRow,
                    pulse = pulse,
                    scale = 1.15f,
                )
                IronQuayIcons.drawCastleKeep(
                    shapes,
                    pillRect.centerX,
                    targetCy,
                    theme.keepOuterWall,
                    theme.keepRoofClaimed,
                    IronQuayUiPalette.INK,
                    scale = 1.55f,
                )
            }

            else -> Unit
        }

        val hasReadyBattleCannon = if (phase == HarborPhase.BATTLE) {
            var ready = false
            for (ci in state.cannons.indices) {
                val c = state.cannons[ci]
                if (c.alive && c.active && c.isReadyToFire()) {
                    ready = true
                    break
                }
            }
            ready
        } else {
            false
        }

        for (i in activeControlsScratch.indices) {
            val spec = activeControlsScratch[i]
            if (!isDockControlId(spec.id)) continue
            drawDockButtonShape(
                shapes = shapes,
                theme = theme,
                spec = spec,
                pressed = pressedControlId == spec.id,
                skipCooldown = state.skipCooldown,
                battleCannonReady = hasReadyBattleCannon,
            )
        }
        shapes.end()

        batch.begin()
        when (phase) {
            HarborPhase.REPAIR -> {
                val isBrassPiece = state.activePiece?.material == WallMaterial.BRASS_2HP
                val showBrassStatus = isBrassPiece || state.earnedBrassWallCharges > 0
                val showExpandHint = !showBrassStatus &&
                    state.enclosedKeepCount > 0 &&
                    !state.hasOpenCannonPad &&
                    state.aliveCannonCount() < Tuning.MAX_CANNONS
                if (showBrassStatus) {
                    IronQuayUiPrimitives.drawCenteredText(
                        batch, font, layout, "2HP",
                        subPillRect.x + 78f, subPillRect.y + 37f,
                        IronQuayTypography.BADGE * 0.88f * fontScaleFactor,
                        theme.hudSecondaryAccent,
                    )
                    sbAux.setLength(0)
                    sbAux.append('x').append(state.earnedBrassWallCharges.coerceAtLeast(1))
                    IronQuayUiPrimitives.drawCenteredText(
                        batch, font, layout, sbAux,
                        subPillRect.x + 78f, subPillRect.y + 18f,
                        IronQuayTypography.HUD_RESOURCE * 0.82f * fontScaleFactor,
                        theme.textPrimary,
                    )
                } else if (showExpandHint) {
                    IronQuayUiPrimitives.drawCenteredText(
                        batch, font, layout, "+1",
                        subPillRect.x + 79f, subPillRect.centerY,
                        IronQuayTypography.HUD_RESOURCE * 0.96f * fontScaleFactor,
                        theme.hudAccent,
                    )
                }
            }

            HarborPhase.ARM -> {
                sbAux.setLength(0)
                sbAux.append('x').append(state.pendingCannonsToPlace)
                IronQuayUiPrimitives.drawCenteredText(
                    batch, font, layout, sbAux,
                    pillRect.x + 80f, pillRect.y + 114f,
                    IronQuayTypography.HUD_RESOURCE * 0.98f * fontScaleFactor,
                    if (state.pendingCannonsToPlace > 0) theme.brassWallBright else theme.hudAccent,
                )
            }

            HarborPhase.BATTLE -> {
                var readyCannons = 0
                var activeCannons = 0
                for (ci in state.cannons.indices) {
                    val c = state.cannons[ci]
                    if (c.alive && c.active) {
                        activeCannons++
                        if (c.isReadyToFire()) readyCannons++
                    }
                }
                sbAux.setLength(0)
                sbAux.append(readyCannons).append('/').append(activeCannons)
                IronQuayUiPrimitives.drawCenteredText(
                    batch, font, layout, sbAux,
                    pillRect.x + 78f, pillRect.y + 134f,
                    IronQuayTypography.HUD_RESOURCE * 0.92f * fontScaleFactor,
                    theme.textPrimary,
                )

                sbAux.setLength(0)
                sbAux.append(state.aliveShipCount())
                IronQuayUiPrimitives.drawCenteredText(
                    batch, font, layout, sbAux,
                    pillRect.x + 78f, pillRect.y + 92f,
                    IronQuayTypography.HUD_RESOURCE * 0.94f * fontScaleFactor,
                    IronQuayUiPalette.ACCENT_DANGER,
                )
            }

            HarborPhase.SELECT_KEEP -> {
                IronQuayUiPrimitives.drawCenteredText(
                    batch, font, layout, "CLAIM",
                    pillRect.centerX, pillRect.y + 24f,
                    IronQuayTypography.ROW_LABEL * fontScaleFactor,
                    theme.hudAccent,
                )
            }

            else -> Unit
        }

        for (i in activeControlsScratch.indices) {
            val spec = activeControlsScratch[i]
            if (!isDockControlId(spec.id)) continue
            val rect = spec.rect
            if (spec.id == UiControlId.DOCK_SKIP && state.skipCooldown > 0f) {
                sbAux.setLength(0)
                sbAux.append(ceil(state.skipCooldown.toDouble()).toInt()).append('s')
                IronQuayUiPrimitives.drawCenteredText(
                    batch, font, layout, sbAux,
                    rect.centerX, rect.centerY + 2f,
                    IronQuayTypography.HUD_RESOURCE * 0.94f * fontScaleFactor,
                    theme.textMuted,
                )
                continue
            }
            if (spec.tier == ControlTier.TIER1_ICON_ONLY || spec.label.isEmpty()) continue
            val textColor = when {
                !spec.enabled -> theme.textMuted
                spec.id == UiControlId.DOCK_PLACE -> theme.textOnPrimary
                else -> theme.textPrimary
            }
            val labelY = if (rect.h >= 96f) rect.y + 22f else rect.y + 18f
            IronQuayUiPrimitives.drawCenteredText(
                batch, font, layout, spec.label,
                rect.centerX, labelY,
                IronQuayTypography.BADGE * 0.94f * fontScaleFactor,
                textColor,
            )
        }
        batch.end()
    }

    private fun drawDockButtonShape(
        shapes: ShapeRenderer,
        theme: HarborThemeGdxColors,
        spec: UiControlSpec,
        pressed: Boolean,
        skipCooldown: Float,
        battleCannonReady: Boolean,
    ) {
        val rect = spec.rect
        val fill: Color
        val border: Color
        if (!spec.enabled) {
            fill = disabledFill
            border = disabledBorder
        } else if (pressed) {
            fill = theme.hudPressed
            border = theme.hudBorder
        } else {
            when (spec.id) {
                UiControlId.DOCK_PLACE -> {
                    fill = theme.actionPrimaryBg
                    border = theme.brassWallBright
                }
                UiControlId.DOCK_ROTATE -> {
                    fill = theme.hudSecondaryBg
                    border = theme.hudAccent
                }
                UiControlId.DOCK_SKIP -> {
                    fill = theme.hudCardRow
                    border = theme.hudBorderSubtle
                }
                UiControlId.DOCK_FIRE -> {
                    fill = IronQuayUiPalette.ACTION_DANGER_BG
                    border = if (battleCannonReady) theme.brassWallBright else theme.hudBorderSubtle
                }
                else -> {
                    fill = theme.hudCardRow
                    border = theme.hudBorderSubtle
                }
            }
        }
        IronQuayUiPrimitives.drawButton(shapes, rect, fill, border, radius = 10f, borderWidth = 2f)

        val iconTint = if (spec.enabled) theme.textPrimary else disabledText

        when (spec.id) {
            UiControlId.DOCK_PLACE -> IronQuayIcons.drawStampWall(
                shapes,
                rect.centerX,
                rect.y + rect.h - 27f,
                if (spec.enabled) theme.textOnPrimary else disabledText,
                if (spec.enabled) theme.brassWallBright else disabledBorder,
                1.22f,
            )
            UiControlId.DOCK_ROTATE -> IronQuayIcons.drawRotateCwArrow(
                shapes,
                rect.centerX,
                rect.centerY,
                iconTint,
                1.50f,
            )
            UiControlId.DOCK_SKIP -> {
                if (skipCooldown > 0f) {
                    val frac = (skipCooldown / Tuning.SKIP_COOLDOWN_SECONDS).coerceIn(0f, 1f)
                    val barW = (rect.w - 16f) * frac
                    IronQuayUiPrimitives.drawRoundedRectFilled(
                        shapes,
                        rect.x + 8f,
                        rect.y + 7f,
                        barW,
                        4.5f,
                        2.0f,
                        theme.textMuted,
                    )
                } else {
                    IronQuayIcons.drawSkipArrow(shapes, rect.centerX, rect.centerY, iconTint, 1.25f)
                }
            }
            UiControlId.DOCK_FIRE -> IronQuayIcons.drawCrosshair(
                shapes,
                rect.centerX,
                rect.centerY + 14f,
                theme.textPrimary,
                fill,
                1.62f,
            )
            else -> Unit
        }
    }

    private fun drawPolyominoMiniPreview(
        shapes: ShapeRenderer,
        theme: HarborThemeGdxColors,
        box: HitRect,
        piece: PolyominoPiece,
    ) {
        val cells = PolyominoBag.cellsFor(piece)
        val pw = PolyominoBag.widthFor(piece)
        val ph = PolyominoBag.heightFor(piece)
        val availW = box.w - 18f
        val availH = box.h - 18f
        val cellSize = minOf(availW / pw.coerceAtLeast(1), availH / ph.coerceAtLeast(1), 24f)
        val totalW = pw * cellSize
        val totalH = ph * cellSize
        val startX = box.centerX - totalW * 0.5f
        val startY = box.centerY - totalH * 0.5f
        val isBrass = piece.material == WallMaterial.BRASS_2HP
        val fill = if (isBrass) theme.brassWallHighlight else theme.wallBody

        for (i in cells.indices) {
            val c = cells[i]
            val cx = startX + c.col * cellSize
            val cy = startY + c.row * cellSize
            IronQuayUiPrimitives.drawBorderedRect(
                shapes, cx + 1f, cy + 1f, cellSize - 2f, cellSize - 2f,
                radius = 2.4f, fill = fill, border = IronQuayUiPalette.INK, borderWidth = 1.4f,
            )
            if (isBrass) {
                shapes.color = theme.brassWallBright
                shapes.rect(cx + 3f, cy + cellSize - 5.5f, cellSize - 6f, 3.0f)
            }
        }
    }

    // -------------------------------------------------------------------------
    // MODALS (Pause, Settings, Overrun, Victory, About, Help, Confirm)
    // -------------------------------------------------------------------------

    private fun renderModal(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        fontScaleFactor: Float,
        vl: HarborViewportLayout,
        state: HarborState,
        saveData: IronQuaySaveData,
        modal: ActiveModal,
        pressedControlId: UiControlId?,
        isNewBestRun: Boolean,
        bridge: PlatformBridge,
        logoTexture: Texture?,
        reducedMotion: Boolean = false,
        animSeconds: Float = state.elapsedMatchSeconds,
    ) {
        val card = vl.modalCardRectFor(modal)
        val theme = HarborThemeGdxPalette.active
        val pulse = if (reducedMotion) 0.5f else (0.5f + 0.5f * sin(animSeconds.toDouble() * 4.2).toFloat())
        val borderColor = when (modal) {
            ActiveModal.OVERRUN, ActiveModal.CONFIRM_RESET, ActiveModal.CONFIRM_QUIT -> IronQuayUiPalette.ACCENT_DANGER
            ActiveModal.VICTORY -> IronQuayUiPalette.ACCENT_SUCCESS
            else -> IronQuayUiPalette.BORDER_BRASS
        }

        vl.collectActiveControls(state.phase, modal, saveData.settings, activeControlsScratch, state)

        IronQuayUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        IronQuayUiPrimitives.drawModalCard(shapes, vl.leftX, vl.bottomY, vl.worldW, vl.worldH, card, borderColor)

        when (modal) {
            ActiveModal.PAUSE -> drawPauseStatsShapes(shapes, card, theme)
            ActiveModal.OVERRUN, ActiveModal.VICTORY -> drawEndOfRunStatsShapes(shapes, card, theme, isNewBestRun)
            ActiveModal.HELP -> drawHelpLegendShapes(shapes, card, theme, pulse)
            ActiveModal.ABOUT -> {
                val trustW = card.w - 64f
                subPillRect.set(card.centerX - trustW * 0.5f, card.y + 124f, trustW, 34f)
                IronQuayUiPrimitives.drawBorderedRect(
                    shapes, subPillRect.x, subPillRect.y, subPillRect.w, subPillRect.h,
                    radius = 16f, fill = IronQuayUiPalette.CARD_ROW, border = IronQuayUiPalette.ACCENT_SUCCESS, borderWidth = 1.5f,
                )
            }
            else -> Unit
        }

        for (i in activeControlsScratch.indices) {
            val spec = activeControlsScratch[i]
            val iconCx = if (spec.tier == ControlTier.TIER2_ICON_LABEL && spec.label.isNotEmpty()) {
                val scale = modalButtonLabelScale(modal, fontScaleFactor)
                computeGroupedIconAndTextX(spec.rect, spec.label, font, layout, scale)
                groupIconCx
            } else {
                spec.rect.x + 26f
            }
            drawModalButtonShape(shapes, spec, modal, saveData.settings, pressedControlId == spec.id, theme, iconCx)
        }
        shapes.end()

        batch.begin()
        when (modal) {
            ActiveModal.PAUSE -> {
                IronQuayUiPrimitives.drawCenteredText(
                    batch, font, layout, "PAUSED",
                    card.centerX, card.y + card.h - 28f,
                    IronQuayTypography.MODAL_TITLE * fontScaleFactor,
                    IronQuayUiPalette.TEXT_PRIMARY,
                )
                drawPauseStatsText(batch, font, layout, fontScaleFactor, state, theme)
            }

            ActiveModal.SETTINGS -> {
                val titleCenterX = vl.modalTitleClearRect.centerX
                val titleCenterY = vl.modalTitleClearRect.centerY
                IronQuayUiPrimitives.drawCenteredText(
                    batch, font, layout, "SETTINGS",
                    titleCenterX, titleCenterY,
                    IronQuayTypography.MODAL_TITLE * fontScaleFactor,
                    IronQuayUiPalette.TEXT_PRIMARY,
                )
            }

            ActiveModal.OVERRUN -> {
                val level = Tuning.campaignLevel(state.mapIndex)
                val overrunSubtitle = if (level > 1) {
                    "0 CASTLES - RETRY LEVEL $level"
                } else {
                    "0 ENCLOSED CASTLES REMAINING"
                }
                IronQuayUiPrimitives.drawCenteredText(
                    batch, font, layout, "HARBOR OVERRUN",
                    card.centerX, card.y + card.h - 36f,
                    IronQuayTypography.MODAL_TITLE * fontScaleFactor,
                    IronQuayUiPalette.ACCENT_DANGER,
                )
                IronQuayUiPrimitives.drawCenteredText(
                    batch, font, layout, overrunSubtitle,
                    card.centerX, card.y + card.h - 68f,
                    IronQuayTypography.BODY * fontScaleFactor,
                    IronQuayUiPalette.TEXT_SECONDARY,
                )
                drawEndOfRunStatsText(batch, font, layout, fontScaleFactor, state, saveData, isNewBestRun, theme)
            }

            ActiveModal.VICTORY -> {
                val hasNext = state.hasNextHarbor()
                val level = Tuning.campaignLevel(state.mapIndex)
                val title = if (hasNext) "LEVEL $level CLEARED!" else "CAMPAIGN VICTORY!"
                val subtitle = when {
                    hasNext && isNewBestRun -> "NEW BEST! NEXT: ${MAP_NAMES_UPPER[state.nextMapIndex()]}"
                    hasNext -> "NEXT: ${MAP_NAMES_UPPER[state.nextMapIndex()]}"
                    isNewBestRun -> "NEW HIGH SCORE!"
                    else -> "ALL ${Tuning.TOTAL_LEVELS} HARBORS DEFENDED"
                }
                IronQuayUiPrimitives.drawCenteredText(
                    batch, font, layout, title,
                    card.centerX, card.y + card.h - 36f,
                    IronQuayTypography.MODAL_TITLE * fontScaleFactor,
                    IronQuayUiPalette.ACCENT_SUCCESS,
                )
                IronQuayUiPrimitives.drawCenteredText(
                    batch, font, layout,
                    subtitle,
                    card.centerX, card.y + card.h - 68f,
                    IronQuayTypography.BODY * (if (hasNext && isNewBestRun) 0.88f else 1f) * fontScaleFactor,
                    if (isNewBestRun) IronQuayUiPalette.BORDER_BRASS else IronQuayUiPalette.TEXT_SECONDARY,
                )
                drawEndOfRunStatsText(batch, font, layout, fontScaleFactor, state, saveData, isNewBestRun, theme)
            }

            ActiveModal.ABOUT -> {
                val titleCenterX = vl.modalTitleClearRect.centerX
                val titleCenterY = vl.modalTitleClearRect.centerY
                IronQuayUiPrimitives.drawCenteredText(
                    batch, font, layout, "ABOUT IRON QUAY",
                    titleCenterX, titleCenterY,
                    IronQuayTypography.MODAL_TITLE * 0.92f * fontScaleFactor,
                    IronQuayUiPalette.TEXT_PRIMARY,
                )
                if (logoTexture != null) {
                    val logoSize = 72f
                    batch.setColor(1f, 1f, 1f, 1f)
                    batch.draw(logoTexture, card.centerX - logoSize * 0.5f, card.y + card.h - 148f, logoSize, logoSize)
                }
                sbAux.setLength(0)
                sbAux.append("v").append(bridge.appVersionName).append(" (").append(bridge.appVersionCode).append(')')
                IronQuayUiPrimitives.drawCenteredText(
                    batch, font, layout, sbAux,
                    card.centerX, card.y + 216f,
                    IronQuayTypography.BODY * fontScaleFactor,
                    IronQuayUiPalette.BORDER_BRASS,
                )
                IronQuayUiPrimitives.drawCenteredText(
                    batch, font, layout, "COASTAL BASTION & POLYOMINO ARTILLERY",
                    card.centerX, card.y + 186f,
                    IronQuayTypography.BADGE * 0.92f * fontScaleFactor,
                    IronQuayUiPalette.TEXT_SECONDARY,
                )
                IronQuayUiPrimitives.drawCenteredText(
                    batch, font, layout, bridge.offlineNotice,
                    subPillRect.centerX, subPillRect.centerY,
                    IronQuayTypography.BADGE * fontScaleFactor,
                    IronQuayUiPalette.TEXT_PRIMARY,
                )
                IronQuayUiPrimitives.drawCenteredText(
                    batch, font, layout, "HAPPY PUPPY APPS",
                    card.centerX, card.y + 96f,
                    IronQuayTypography.BADGE * fontScaleFactor,
                    IronQuayUiPalette.TEXT_MUTED,
                )
            }

            ActiveModal.HELP -> {
                val titleCenterX = vl.modalTitleClearRect.centerX
                val titleCenterY = vl.modalTitleClearRect.centerY
                IronQuayUiPrimitives.drawCenteredText(
                    batch, font, layout, "HOW TO PLAY",
                    titleCenterX, titleCenterY,
                    IronQuayTypography.MODAL_TITLE * 0.94f * fontScaleFactor,
                    IronQuayUiPalette.TEXT_PRIMARY,
                )
                drawHelpLegendText(batch, font, layout, fontScaleFactor, theme)
            }

            ActiveModal.CONFIRM_QUIT -> {
                IronQuayUiPrimitives.drawCenteredText(
                    batch, font, layout, "QUIT TO TITLE?",
                    card.centerX, card.y + card.h - 46f,
                    IronQuayTypography.MODAL_TITLE * 0.92f * fontScaleFactor,
                    IronQuayUiPalette.TEXT_PRIMARY,
                )
                IronQuayUiPrimitives.drawCenteredText(
                    batch, font, layout, "CURRENT HARBOR RUN WILL END.",
                    card.centerX, card.y + card.h - 102f,
                    IronQuayTypography.BODY * fontScaleFactor,
                    IronQuayUiPalette.TEXT_SECONDARY,
                )
            }

            ActiveModal.CONFIRM_RESET -> {
                IronQuayUiPrimitives.drawCenteredText(
                    batch, font, layout, "RESET BEST RECORDS?",
                    card.centerX, card.y + card.h - 46f,
                    IronQuayTypography.MODAL_TITLE * 0.90f * fontScaleFactor,
                    IronQuayUiPalette.ACCENT_DANGER,
                )
                IronQuayUiPrimitives.drawCenteredText(
                    batch, font, layout, "CLEARS BEST WAVE & SCORE. SETTINGS STAY.",
                    card.centerX, card.y + card.h - 102f,
                    IronQuayTypography.BADGE * fontScaleFactor,
                    IronQuayUiPalette.TEXT_SECONDARY,
                )
            }

            ActiveModal.NONE -> Unit
        }

        for (i in activeControlsScratch.indices) {
            val spec = activeControlsScratch[i]
            if (spec.tier == ControlTier.TIER1_ICON_ONLY || spec.label.isEmpty()) continue
            val rect = spec.rect
            val isPrimaryBrass = spec.id == UiControlId.PAUSE_RESUME ||
                spec.id == UiControlId.OVERRUN_RETRY ||
                spec.id == UiControlId.VICTORY_PLAY_AGAIN ||
                spec.id == UiControlId.HELP_GOT_IT ||
                spec.id == UiControlId.ABOUT_CLOSE_BTN
            val textColor = if (isPrimaryBrass) IronQuayUiPalette.TEXT_ON_BRASS else IronQuayUiPalette.TEXT_PRIMARY
            if (modal == ActiveModal.SETTINGS && isSettingsModeSelectorId(spec.id)) {
                drawSettingsModeRowText(batch, font, layout, fontScaleFactor, spec, saveData.settings)
            } else if (modal == ActiveModal.SETTINGS && isSettingsToggleId(spec.id)) {
                IronQuayUiPrimitives.drawLeftText(
                    batch, font, layout, spec.label,
                    rect.x + 48f, rect.centerY,
                    IronQuayTypography.CARD_TITLE * 0.92f * fontScaleFactor,
                    textColor,
                )
            } else {
                val scale = modalButtonLabelScale(modal, fontScaleFactor)
                val textX = if (spec.tier == ControlTier.TIER2_ICON_LABEL) {
                    computeGroupedIconAndTextX(rect, spec.label, font, layout, scale)
                    groupTextCx
                } else {
                    rect.centerX
                }
                IronQuayUiPrimitives.drawCenteredText(
                    batch, font, layout, spec.label,
                    textX, rect.centerY,
                    scale, textColor,
                )
            }
        }
        batch.end()
    }

    private fun drawPauseStatsShapes(shapes: ShapeRenderer, card: HitRect, theme: HarborThemeGdxColors) {
        val waveW = 100f
        val scoreW = 152f
        val gap = 12f
        val h = 36f
        val startX = card.centerX - (waveW + gap + scoreW) * 0.5f
        val y = card.y + card.h - 94f

        statPill0.set(startX, y, waveW, h)
        statPill1.set(startX + waveW + gap, y, scoreW, h)

        IronQuayUiPrimitives.drawBorderedRect(
            shapes, statPill0.x, statPill0.y, statPill0.w, statPill0.h, 10f,
            fill = theme.hudSecondaryBg, border = theme.hudBorder, borderWidth = 1.6f,
        )
        IronQuayIcons.drawWaveFlag(
            shapes, statPill0.x + 22f, statPill0.centerY,
            poleColor = theme.textPrimary, flagColor = theme.brassWallBright, waveColor = theme.hudAccent, scale = 0.84f,
        )

        IronQuayUiPrimitives.drawBorderedRect(
            shapes, statPill1.x, statPill1.y, statPill1.w, statPill1.h, 10f,
            fill = theme.hudCardRow, border = theme.hudBorderSubtle, borderWidth = 1.6f,
        )
        IronQuayIcons.drawStar(
            shapes, statPill1.x + 24f, statPill1.centerY,
            color = theme.brassWallBright, cutout = null, scale = 0.84f,
        )
    }

    private fun drawPauseStatsText(
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        fontScaleFactor: Float,
        state: HarborState,
        theme: HarborThemeGdxColors,
    ) {
        sbWave.setLength(0)
        sbWave.append(state.wave).append('/').append(state.totalWaves)
        IronQuayUiPrimitives.drawCenteredText(
            batch, font, layout, sbWave,
            statPill0.x + 63f, statPill0.centerY,
            IronQuayTypography.HUD_RESOURCE * 0.86f * fontScaleFactor,
            theme.textPrimary,
        )

        sbScore.setLength(0)
        sbScore.append(state.score)
        val scoreTextX = (statPill1.x + 40f + (statPill1.x + statPill1.w - 8f)) * 0.5f
        IronQuayUiPrimitives.drawCenteredText(
            batch, font, layout, sbScore,
            scoreTextX, statPill1.centerY,
            IronQuayTypography.HUD_RESOURCE * 0.88f * fontScaleFactor,
            theme.textPrimary,
        )
    }

    private fun drawEndOfRunStatsShapes(
        shapes: ShapeRenderer,
        card: HitRect,
        theme: HarborThemeGdxColors,
        isNewBestRun: Boolean,
    ) {
        val rowW = 436f
        val startX = card.centerX - rowW * 0.5f
        val rowH = 44f
        val row1Y = card.y + 178f
        val row2Y = card.y + 118f

        // Row 1: Wave | Score | Best
        val waveW = 108f
        val scoreW = 152f
        val bestW = 152f
        val row1Gap = 12f
        statPill0.set(startX, row1Y, waveW, rowH)
        statPill1.set(startX + waveW + row1Gap, row1Y, scoreW, rowH)
        statPill2.set(statPill1.x + scoreW + row1Gap, row1Y, bestW, rowH)

        IronQuayUiPrimitives.drawBorderedRect(
            shapes, statPill0.x, statPill0.y, statPill0.w, statPill0.h, 10f,
            fill = theme.hudSecondaryBg, border = theme.hudBorder, borderWidth = 1.6f,
        )
        IronQuayIcons.drawWaveFlag(
            shapes, statPill0.x + 24f, statPill0.centerY,
            poleColor = theme.textPrimary, flagColor = theme.brassWallBright, waveColor = theme.hudAccent, scale = 0.90f,
        )

        IronQuayUiPrimitives.drawBorderedRect(
            shapes, statPill1.x, statPill1.y, statPill1.w, statPill1.h, 10f,
            fill = theme.hudCardRow,
            border = if (isNewBestRun) brassBright else theme.hudBorderSubtle,
            borderWidth = if (isNewBestRun) 2.2f else 1.6f,
        )
        IronQuayIcons.drawStar(
            shapes, statPill1.x + 26f, statPill1.centerY,
            color = theme.brassWallBright, cutout = null, scale = 0.92f,
        )

        IronQuayUiPrimitives.drawBorderedRect(
            shapes, statPill2.x, statPill2.y, statPill2.w, statPill2.h, 10f,
            fill = theme.hudCardRow,
            border = if (isNewBestRun) IronQuayUiPalette.BORDER_BRASS else theme.hudBorderSubtle,
            borderWidth = 1.6f,
        )
        IronQuayIcons.drawStar(
            shapes, statPill2.x + 26f, statPill2.centerY,
            color = theme.hudSecondaryAccent, cutout = theme.hudCardRow, scale = 0.92f,
        )

        // Row 2: Ships Sunk | Sappers | Harbor Map
        val shipW = 112f
        val sapperW = 112f
        val mapW = 184f
        val row2Gap = 14f
        statPill3.set(startX, row2Y, shipW, rowH)
        statPill4.set(startX + shipW + row2Gap, row2Y, sapperW, rowH)
        statPill5.set(statPill4.x + sapperW + row2Gap, row2Y, mapW, rowH)

        IronQuayUiPrimitives.drawBorderedRect(
            shapes, statPill3.x, statPill3.y, statPill3.w, statPill3.h, 10f,
            fill = theme.hudCardRow, border = theme.hudBorderSubtle, borderWidth = 1.6f,
        )
        IronQuayIcons.drawShipBadge(
            shapes, statPill3.x + 28f, statPill3.centerY,
            hullColor = IronQuayUiPalette.RIVAL_RED, sailColor = theme.wallHighlight, inkColor = IronQuayUiPalette.INK, scale = 1.12f,
        )

        IronQuayUiPrimitives.drawBorderedRect(
            shapes, statPill4.x, statPill4.y, statPill4.w, statPill4.h, 10f,
            fill = theme.hudCardRow, border = theme.hudBorderSubtle, borderWidth = 1.6f,
        )
        IronQuayIcons.drawSapperBadge(
            shapes, statPill4.x + 28f, statPill4.centerY,
            bodyColor = IronQuayUiPalette.RIVAL_RED, packColor = theme.wallBody, sparkColor = theme.brassWallBright, inkColor = IronQuayUiPalette.INK, scale = 1.10f,
        )

        IronQuayUiPrimitives.drawBorderedRect(
            shapes, statPill5.x, statPill5.y, statPill5.w, statPill5.h, 10f,
            fill = theme.hudCardRow, border = theme.hudBorderSubtle, borderWidth = 1.6f,
        )
    }

    private fun drawEndOfRunStatsText(
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        fontScaleFactor: Float,
        state: HarborState,
        saveData: IronQuaySaveData,
        isNewBestRun: Boolean,
        theme: HarborThemeGdxColors,
    ) {
        val bestScore = maxOf(saveData.bestScore, state.score)

        sbWave.setLength(0)
        sbWave.append(state.wave).append('/').append(state.totalWaves)
        IronQuayUiPrimitives.drawCenteredText(
            batch, font, layout, sbWave,
            statPill0.x + 69f, statPill0.centerY,
            IronQuayTypography.HUD_RESOURCE * 0.90f * fontScaleFactor,
            theme.textPrimary,
        )

        sbScore.setLength(0)
        sbScore.append(state.score)
        val scoreTextX = (statPill1.x + 42f + (statPill1.x + statPill1.w - 8f)) * 0.5f
        IronQuayUiPrimitives.drawCenteredText(
            batch, font, layout, sbScore,
            scoreTextX, statPill1.centerY,
            IronQuayTypography.HUD_RESOURCE * 0.92f * fontScaleFactor,
            if (isNewBestRun) IronQuayUiPalette.BORDER_BRASS else theme.textPrimary,
        )

        val bestTextX = (statPill2.x + 42f + (statPill2.x + statPill2.w - 8f)) * 0.5f
        IronQuayUiPrimitives.drawCenteredText(
            batch, font, layout, "BEST",
            bestTextX, statPill2.y + statPill2.h - 11f,
            IronQuayTypography.BADGE * 0.68f * fontScaleFactor,
            theme.textMuted,
        )
        sbBest.setLength(0)
        sbBest.append(bestScore)
        IronQuayUiPrimitives.drawCenteredText(
            batch, font, layout, sbBest,
            bestTextX, statPill2.y + 15f,
            IronQuayTypography.HUD_RESOURCE * 0.80f * fontScaleFactor,
            theme.textPrimary,
        )

        sbAux.setLength(0)
        sbAux.append(state.shipsSunkTotal)
        IronQuayUiPrimitives.drawCenteredText(
            batch, font, layout, sbAux,
            statPill3.x + 76f, statPill3.centerY,
            IronQuayTypography.HUD_RESOURCE * 0.92f * fontScaleFactor,
            theme.textPrimary,
        )

        sbAux.setLength(0)
        sbAux.append(state.sappersKilledTotal)
        IronQuayUiPrimitives.drawCenteredText(
            batch, font, layout, sbAux,
            statPill4.x + 76f, statPill4.centerY,
            IronQuayTypography.HUD_RESOURCE * 0.92f * fontScaleFactor,
            theme.textPrimary,
        )

        val mapIdx = state.mapIndex.coerceIn(0, MAP_NAMES_UPPER.lastIndex)
        sbAux.setLength(0)
        sbAux.append('L').append(Tuning.campaignLevel(mapIdx)).append(' ').append(MAP_NAMES_UPPER[mapIdx])
        IronQuayUiPrimitives.drawCenteredText(
            batch, font, layout,
            sbAux,
            statPill5.centerX, statPill5.centerY,
            IronQuayTypography.BADGE * 0.80f * fontScaleFactor,
            theme.hudAccent,
        )
    }

    private fun drawHelpLegendShapes(
        shapes: ShapeRenderer,
        card: HitRect,
        theme: HarborThemeGdxColors,
        pulse: Float,
    ) {
        val sidePad = 24f
        val colGap = 16f
        val colW = (card.w - sidePad * 2f - colGap) * 0.5f // 288f
        val leftX = card.x + sidePad
        val rightX = leftX + colW + colGap
        val rowH = 60f
        val row0Y = card.y + card.h - 72f - rowH // card.y + 258
        val row1Y = row0Y - 12f - rowH           // card.y + 186

        statPill0.set(leftX, row0Y, colW, rowH)   // Keep claim
        statPill1.set(rightX, row0Y, colW, rowH)  // Arm
        statPill2.set(leftX, row1Y, colW, rowH)   // Battle
        statPill3.set(rightX, row1Y, colW, rowH)  // Repair
        helpCardRect.set(leftX, card.y + 88f, card.w - sidePad * 2f, 86f) // Cardinal vs Diagonal

        // Card 1: Claim Keep (exact SELECT_KEEP dock icon combo).
        IronQuayUiPrimitives.drawBorderedRect(
            shapes, statPill0.x, statPill0.y, statPill0.w, statPill0.h, 10f,
            fill = theme.hudCardRow, border = theme.hudBorderSubtle, borderWidth = 1.6f,
        )
        val keepCx = statPill0.x + 36f
        val keepCy = statPill0.centerY
        IronQuayIcons.drawTargetRing(shapes, keepCx, keepCy, theme.hudAccent, theme.hudCardRow, pulse = pulse, scale = 0.72f)
        IronQuayIcons.drawCastleKeep(shapes, keepCx, keepCy, theme.keepOuterWall, theme.keepRoofClaimed, IronQuayUiPalette.INK, scale = 1.05f)

        // Card 2: Arm (exact Top HUD Bar active phase step pill + clock 12s badge).
        IronQuayUiPrimitives.drawBorderedRect(
            shapes, statPill1.x, statPill1.y, statPill1.w, statPill1.h, 10f,
            fill = theme.hudCardRow, border = theme.hudBorderSubtle, borderWidth = 1.6f,
        )
        statPill4.set(statPill1.x + 12f, statPill1.centerY - 19f, 52f, 38f)
        drawPhaseStepPill(shapes, statPill4, active = true, theme = theme)
        IronQuayIcons.drawCannonTopDown(shapes, statPill4.centerX, statPill4.centerY, theme.brassWallBright, theme.hudBgSolid, scale = 1.06f)
        // Timer sub-pill (clock + 12s).
        subPillRect.set(statPill1.x + statPill1.w - 86f, statPill1.centerY - 15f, 74f, 30f)
        IronQuayUiPrimitives.drawBorderedRect(
            shapes, subPillRect.x, subPillRect.y, subPillRect.w, subPillRect.h, 8f,
            fill = theme.hudBgSolid, border = theme.hudBorder, borderWidth = 1.3f,
        )
        IronQuayIcons.drawClock(shapes, subPillRect.x + 17f, subPillRect.centerY, theme.hudAccent, theme.hudBgSolid, scale = 0.72f)

        // Card 3: Battle (exact Top HUD Bar active phase step pill + crosshair tap-fire badge).
        IronQuayUiPrimitives.drawBorderedRect(
            shapes, statPill2.x, statPill2.y, statPill2.w, statPill2.h, 10f,
            fill = theme.hudCardRow, border = theme.hudBorderSubtle, borderWidth = 1.6f,
        )
        statPill4.set(statPill2.x + 12f, statPill2.centerY - 19f, 52f, 38f)
        drawPhaseStepPill(shapes, statPill4, active = true, theme = theme)
        IronQuayIcons.drawBattleSalvo(shapes, statPill4.centerX, statPill4.centerY, theme.brassWallBright, theme.textPrimary, theme.phaseStepActiveBg, scale = 1.06f)
        IronQuayIcons.drawCrosshair(shapes, statPill2.x + statPill2.w - 30f, statPill2.centerY, theme.hudAccent, theme.hudCardRow, scale = 1.0f)

        // Card 4: Repair (exact Top HUD Bar active phase step pill + tightening timer pill).
        IronQuayUiPrimitives.drawBorderedRect(
            shapes, statPill3.x, statPill3.y, statPill3.w, statPill3.h, 10f,
            fill = theme.hudCardRow, border = theme.hudBorderSubtle, borderWidth = 1.6f,
        )
        statPill4.set(statPill3.x + 12f, statPill3.centerY - 19f, 52f, 38f)
        drawPhaseStepPill(shapes, statPill4, active = true, theme = theme)
        IronQuayIcons.drawWallRepair(shapes, statPill4.centerX, statPill4.centerY, theme.wallHighlight, theme.brassWallBright, theme.hudBgSolid, scale = 1.06f)
        statPill5.set(statPill3.x + statPill3.w - 102f, statPill3.centerY - 15f, 90f, 30f)
        IronQuayUiPrimitives.drawBorderedRect(
            shapes, statPill5.x, statPill5.y, statPill5.w, statPill5.h, 8f,
            fill = theme.hudBgSolid, border = theme.hudBorder, borderWidth = 1.3f,
        )
        IronQuayIcons.drawClock(shapes, statPill5.x + 16f, statPill5.centerY, theme.hudAccent, theme.hudBgSolid, scale = 0.72f)

        // Bottom full-width card: Cardinal (airtight check) vs Diagonal (leak X) mini-diagram.
        IronQuayUiPrimitives.drawBorderedRect(
            shapes, helpCardRect.x, helpCardRect.y, helpCardRect.w, helpCardRect.h, 10f,
            fill = theme.hudCardRow, border = theme.hudBorderSubtle, borderWidth = 1.6f,
        )
        // Center divider separating Cardinal from Diagonal halves.
        shapes.color = theme.hudBorderSubtle
        shapes.rect(helpCardRect.centerX - 0.8f, helpCardRect.y + 12f, 1.6f, helpCardRect.h - 24f)

        IronQuayIcons.drawCardinalAirtightDiagram(
            shapes,
            cx = helpCardRect.x + 74f,
            cy = helpCardRect.centerY,
            wallColor = theme.wallBody,
            wallHighlight = theme.wallHighlight,
            courtyardColor = theme.courtyardFill,
            badgeFill = IronQuayUiPalette.ACCENT_SUCCESS,
            glyphColor = IronQuayUiPalette.HUD_BG_SOLID,
            inkColor = IronQuayUiPalette.INK,
            scale = 1.06f,
        )
        IronQuayIcons.drawDiagonalLeakDiagram(
            shapes,
            cx = helpCardRect.centerX + 74f,
            cy = helpCardRect.centerY,
            wallColor = theme.wallBody,
            wallHighlight = theme.wallHighlight,
            groundColor = theme.landAlt,
            leakColor = IronQuayUiPalette.ACCENT_DANGER,
            badgeFill = IronQuayUiPalette.ACCENT_DANGER,
            glyphColor = IronQuayUiPalette.HUD_BG_SOLID,
            inkColor = IronQuayUiPalette.INK,
            scale = 1.06f,
        )
    }

    private fun drawHelpLegendText(
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        fontScaleFactor: Float,
        theme: HarborThemeGdxColors,
    ) {
        IronQuayUiPrimitives.drawLeftText(
            batch, font, layout, "CLAIM KEEP",
            statPill0.x + 76f, statPill0.centerY,
            IronQuayTypography.ROW_LABEL * 0.92f * fontScaleFactor,
            IronQuayUiPalette.TEXT_PRIMARY,
        )

        IronQuayUiPrimitives.drawLeftText(
            batch, font, layout, "ARM GUNS",
            statPill1.x + 76f, statPill1.centerY,
            IronQuayTypography.ROW_LABEL * 0.88f * fontScaleFactor,
            IronQuayUiPalette.TEXT_PRIMARY,
        )
        sbAux.setLength(0)
        sbAux.append(Tuning.ARM_SECONDS.toInt()).append('s')
        IronQuayUiPrimitives.drawCenteredText(
            batch, font, layout, sbAux,
            subPillRect.x + 48f, subPillRect.centerY,
            IronQuayTypography.BADGE * 0.92f * fontScaleFactor,
            theme.hudAccent,
        )

        IronQuayUiPrimitives.drawLeftText(
            batch, font, layout, "BATTLE FLEET",
            statPill2.x + 76f, statPill2.centerY,
            IronQuayTypography.ROW_LABEL * 0.86f * fontScaleFactor,
            IronQuayUiPalette.TEXT_PRIMARY,
        )

        IronQuayUiPrimitives.drawLeftText(
            batch, font, layout, "REPAIR",
            statPill3.x + 76f, statPill3.centerY,
            IronQuayTypography.ROW_LABEL * 0.88f * fontScaleFactor,
            IronQuayUiPalette.TEXT_PRIMARY,
        )
        sbAux.setLength(0)
        sbAux.append(Tuning.repairDuration(1).toInt())
            .append('-')
            .append(Tuning.repairDuration(Tuning.TOTAL_WAVES).toInt())
            .append('s')
        IronQuayUiPrimitives.drawCenteredText(
            batch, font, layout, sbAux,
            statPill5.x + 56f, statPill5.centerY,
            IronQuayTypography.BADGE * 0.84f * fontScaleFactor,
            theme.hudAccent,
        )

        // Short captions paired with the Cardinal vs Diagonal mini-diagram.
        IronQuayUiPrimitives.drawLeftText(
            batch, font, layout, "CARDINAL",
            helpCardRect.x + 136f, helpCardRect.centerY + 12f,
            IronQuayTypography.BADGE * 0.96f * fontScaleFactor,
            IronQuayUiPalette.ACCENT_SUCCESS,
        )
        IronQuayUiPrimitives.drawLeftText(
            batch, font, layout, "SEALS TIGHT",
            helpCardRect.x + 136f, helpCardRect.centerY - 12f,
            IronQuayTypography.BADGE * 0.86f * fontScaleFactor,
            IronQuayUiPalette.TEXT_PRIMARY,
        )

        IronQuayUiPrimitives.drawLeftText(
            batch, font, layout, "DIAGONAL",
            helpCardRect.centerX + 136f, helpCardRect.centerY + 12f,
            IronQuayTypography.BADGE * 0.96f * fontScaleFactor,
            IronQuayUiPalette.ACCENT_DANGER,
        )
        IronQuayUiPrimitives.drawLeftText(
            batch, font, layout, "LEAKS OPEN",
            helpCardRect.centerX + 136f, helpCardRect.centerY - 12f,
            IronQuayTypography.BADGE * 0.86f * fontScaleFactor,
            IronQuayUiPalette.TEXT_PRIMARY,
        )
    }

    private fun drawModalButtonShape(
        shapes: ShapeRenderer,
        spec: UiControlSpec,
        modal: ActiveModal,
        settings: IronQuaySettings,
        pressed: Boolean,
        theme: HarborThemeGdxColors,
        leadingIconX: Float,
    ) {
        val rect = spec.rect
        if (spec.tier == ControlTier.TIER1_ICON_ONLY) {
            drawIconButtonShape(shapes, rect, pressed)
            IronQuayIcons.drawCloseX(shapes, rect.centerX, rect.centerY, IronQuayUiPalette.TEXT_PRIMARY, 0.95f)
            return
        }

        val isPrimaryBrass = spec.id == UiControlId.PAUSE_RESUME ||
            spec.id == UiControlId.OVERRUN_RETRY ||
            spec.id == UiControlId.VICTORY_PLAY_AGAIN ||
            spec.id == UiControlId.HELP_GOT_IT ||
            spec.id == UiControlId.ABOUT_CLOSE_BTN

        val isDanger = spec.id == UiControlId.SETTINGS_RESET_BEST ||
            spec.id == UiControlId.CONFIRM_OK

        val isModeSelector = modal == ActiveModal.SETTINGS && isSettingsModeSelectorId(spec.id)
        val isActiveSetting = when (spec.id) {
            UiControlId.SETTINGS_SFX -> settings.sfxEnabled
            UiControlId.SETTINGS_MUSIC -> settings.musicEnabled
            UiControlId.SETTINGS_VOICE -> settings.voiceEnabled
            UiControlId.SETTINGS_HAPTICS -> settings.hapticsEnabled
            UiControlId.SETTINGS_REDUCED_MOTION -> settings.reducedMotion
            UiControlId.SETTINGS_WALL_MODE -> settings.tapPlaceWalls
            UiControlId.SETTINGS_AIM_MODE -> settings.reticleAiming
            UiControlId.SETTINGS_DOCK_SIDE -> settings.leftHandedDock
            else -> false
        }

        val fill = when {
            pressed -> IronQuayUiPalette.HUD_PRESSED
            isPrimaryBrass -> IronQuayUiPalette.ACTION_PRIMARY_BG
            isDanger -> IronQuayUiPalette.ACTION_DANGER_BG
            modal == ActiveModal.SETTINGS && !isModeSelector && isActiveSetting -> activeToggleFill
            spec.id == UiControlId.ABOUT_PRIVACY || spec.id == UiControlId.ABOUT_RATE -> IronQuayUiPalette.ACTION_SECONDARY_BG
            else -> IronQuayUiPalette.CARD_ROW
        }
        val border = when {
            isPrimaryBrass -> brassBright
            isDanger -> IronQuayUiPalette.ACCENT_DANGER
            modal == ActiveModal.SETTINGS && !isModeSelector && isActiveSetting -> IronQuayUiPalette.ACCENT_PRIMARY
            else -> IronQuayUiPalette.BORDER_SUBTLE
        }
        IronQuayUiPrimitives.drawButton(shapes, rect, fill, border, radius = 10f, borderWidth = 2f)

        val iconX = leadingIconX
        val iconY = rect.centerY
        val iconTint = if (modal == ActiveModal.SETTINGS && isSettingsToggleId(spec.id) && !isModeSelector && !isActiveSetting) {
            theme.textMuted
        } else {
            IronQuayUiPalette.TEXT_PRIMARY
        }

        when (spec.id) {
            UiControlId.PAUSE_RESUME -> IronQuayIcons.drawPlayTriangle(shapes, iconX, iconY, IronQuayUiPalette.TEXT_ON_BRASS, 0.95f)
            UiControlId.PAUSE_RETRY -> IronQuayIcons.drawRetryArrow(shapes, iconX, iconY, IronQuayUiPalette.TEXT_PRIMARY, 0.90f)
            UiControlId.OVERRUN_RETRY ->
                IronQuayIcons.drawRetryArrow(shapes, iconX, iconY, IronQuayUiPalette.TEXT_ON_BRASS, 0.90f)
            UiControlId.VICTORY_PLAY_AGAIN -> {
                if (spec.label == "NEXT HARBOR") {
                    IronQuayIcons.drawPlayTriangle(shapes, iconX, iconY, IronQuayUiPalette.TEXT_ON_BRASS, 0.95f)
                } else {
                    IronQuayIcons.drawRetryArrow(shapes, iconX, iconY, IronQuayUiPalette.TEXT_ON_BRASS, 0.90f)
                }
            }
            UiControlId.PAUSE_SETTINGS -> IronQuayIcons.drawSettingsGear(shapes, iconX, iconY, IronQuayUiPalette.TEXT_PRIMARY, fill, 0.85f)
            UiControlId.PAUSE_HELP -> IronQuayIcons.drawHelpBadge(shapes, iconX, iconY, IronQuayUiPalette.TEXT_PRIMARY, fill, 0.85f)
            UiControlId.PAUSE_TITLE, UiControlId.OVERRUN_TITLE, UiControlId.VICTORY_TITLE ->
                IronQuayIcons.drawBackArrow(shapes, iconX, iconY, IronQuayUiPalette.TEXT_PRIMARY, 0.85f)
            UiControlId.SETTINGS_ABOUT -> IronQuayIcons.drawInfoBadge(shapes, iconX, iconY, IronQuayUiPalette.TEXT_PRIMARY, fill, 0.85f)

            // Settings leading icons (3 mode selectors + 5 boolean toggles).
            UiControlId.SETTINGS_WALL_MODE ->
                IronQuayIcons.drawWallModeIcon(shapes, iconX, iconY, theme.wallHighlight, theme.hudAccent, IronQuayUiPalette.INK, settings.tapPlaceWalls, 0.92f)
            UiControlId.SETTINGS_AIM_MODE ->
                IronQuayIcons.drawCrosshair(shapes, iconX, iconY, theme.textPrimary, fill, 0.90f)
            UiControlId.SETTINGS_DOCK_SIDE ->
                IronQuayIcons.drawDockSideIcon(shapes, iconX, iconY, theme.textPrimary, theme.hudAccent, fill, settings.leftHandedDock, 0.96f)
            UiControlId.SETTINGS_SFX ->
                IronQuayIcons.drawSpeaker(shapes, iconX, iconY, iconTint, muted = !settings.sfxEnabled, scale = 0.90f)
            UiControlId.SETTINGS_MUSIC ->
                IronQuayIcons.drawMusicNote(shapes, iconX, iconY, iconTint, muted = !settings.musicEnabled, scale = 0.90f)
            UiControlId.SETTINGS_VOICE ->
                IronQuayIcons.drawVoiceWave(shapes, iconX, iconY, iconTint, muted = !settings.voiceEnabled, scale = 0.90f)
            UiControlId.SETTINGS_HAPTICS ->
                IronQuayIcons.drawHapticsPulse(shapes, iconX, iconY, iconTint, fill, muted = !settings.hapticsEnabled, scale = 0.90f)
            UiControlId.SETTINGS_REDUCED_MOTION ->
                IronQuayIcons.drawReducedMotion(shapes, iconX, iconY, iconTint, fill, reduced = settings.reducedMotion, scale = 0.90f)
            else -> Unit
        }

        if (isModeSelector) {
            val trackX = rect.x + rect.w - MODE_SEG_RIGHT_MARGIN - MODE_SEG_TRACK_W
            val trackY = rect.centerY - MODE_SEG_TRACK_H * 0.5f
            IronQuayIcons.drawSegmentedControlTrack(
                shapes = shapes,
                x = trackX,
                y = trackY,
                w = MODE_SEG_TRACK_W,
                h = MODE_SEG_TRACK_H,
                rightSelected = isActiveSetting,
                trackFill = IronQuayUiPalette.HUD_BG_SOLID,
                trackBorder = IronQuayUiPalette.BORDER_SUBTLE,
                activeFill = activeToggleFill,
                activeBorder = IronQuayUiPalette.ACCENT_PRIMARY,
                pad = MODE_SEG_PAD,
                segGap = MODE_SEG_GAP,
            )
        } else if (modal == ActiveModal.SETTINGS && isSettingsToggleId(spec.id)) {
            IronQuayIcons.drawToggleSwitch(
                shapes = shapes,
                cx = rect.x + rect.w - 36f,
                cy = rect.centerY,
                enabled = isActiveSetting,
                trackOnFill = IronQuayUiPalette.ACTION_SUCCESS_BG,
                trackOnBorder = IronQuayUiPalette.ACCENT_SUCCESS,
                trackOffFill = IronQuayUiPalette.HUD_BG_SOLID,
                trackOffBorder = IronQuayUiPalette.TEXT_MUTED,
                thumbOn = IronQuayUiPalette.TEXT_PRIMARY,
                thumbOff = IronQuayUiPalette.TEXT_MUTED,
                glyphColor = IronQuayUiPalette.HUD_BG_SOLID,
                scale = 1.0f,
            )
        }
    }

    private fun drawSettingsModeRowText(
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        fontScaleFactor: Float,
        spec: UiControlSpec,
        settings: IronQuaySettings,
    ) {
        val rect = spec.rect
        val category: String
        val leftOption: String
        val rightOption: String
        val rightSelected: Boolean
        when (spec.id) {
            UiControlId.SETTINGS_WALL_MODE -> {
                category = "WALLS"
                leftOption = "TRACKPAD"
                rightOption = "TAP-PLACE"
                rightSelected = settings.tapPlaceWalls
            }
            UiControlId.SETTINGS_AIM_MODE -> {
                category = "AIM"
                leftOption = "TAP-FIRE"
                rightOption = "RETICLE"
                rightSelected = settings.reticleAiming
            }
            UiControlId.SETTINGS_DOCK_SIDE -> {
                category = "DOCK"
                leftOption = "RIGHT"
                rightOption = "LEFT"
                rightSelected = settings.leftHandedDock
            }
            else -> return
        }

        IronQuayUiPrimitives.drawLeftText(
            batch, font, layout, category,
            rect.x + 48f, rect.centerY,
            IronQuayTypography.CARD_TITLE * 0.92f * fontScaleFactor,
            IronQuayUiPalette.TEXT_PRIMARY,
        )

        val trackX = rect.x + rect.w - MODE_SEG_RIGHT_MARGIN - MODE_SEG_TRACK_W
        val segW = (MODE_SEG_TRACK_W - MODE_SEG_PAD * 2f - MODE_SEG_GAP) * 0.5f
        val leftCx = trackX + MODE_SEG_PAD + segW * 0.5f
        val rightCx = trackX + MODE_SEG_PAD + segW + MODE_SEG_GAP + segW * 0.5f
        val segScale = IronQuayTypography.BADGE * 0.86f * fontScaleFactor

        IronQuayUiPrimitives.drawCenteredText(
            batch, font, layout, leftOption,
            leftCx, rect.centerY,
            segScale,
            if (!rightSelected) IronQuayUiPalette.TEXT_PRIMARY else IronQuayUiPalette.TEXT_MUTED,
        )
        IronQuayUiPrimitives.drawCenteredText(
            batch, font, layout, rightOption,
            rightCx, rect.centerY,
            segScale,
            if (rightSelected) IronQuayUiPalette.TEXT_PRIMARY else IronQuayUiPalette.TEXT_MUTED,
        )
    }

    private fun modalButtonLabelScale(modal: ActiveModal, fontScaleFactor: Float): Float =
        if (modal == ActiveModal.SETTINGS) {
            IronQuayTypography.CARD_TITLE * 0.95f * fontScaleFactor
        } else {
            IronQuayTypography.CTA_SECONDARY * 0.95f * fontScaleFactor
        }

    private fun computeGroupedIconAndTextX(
        rect: HitRect,
        label: CharSequence,
        font: BitmapFont,
        layout: GlyphLayout,
        scale: Float,
        iconVisualW: Float = 20f,
        gap: Float = 10f,
    ) {
        font.data.setScale(scale)
        layout.setText(font, label)
        val totalW = iconVisualW + gap + layout.width
        val startX = rect.centerX - totalW * 0.5f
        groupIconCx = startX + iconVisualW * 0.5f
        groupTextCx = startX + iconVisualW + gap + layout.width * 0.5f
    }

    private fun isSettingsModeSelectorId(id: UiControlId): Boolean = when (id) {
        UiControlId.SETTINGS_WALL_MODE,
        UiControlId.SETTINGS_AIM_MODE,
        UiControlId.SETTINGS_DOCK_SIDE,
        -> true
        else -> false
    }

    private fun isSettingsToggleId(id: UiControlId): Boolean = when (id) {
        UiControlId.SETTINGS_WALL_MODE,
        UiControlId.SETTINGS_AIM_MODE,
        UiControlId.SETTINGS_DOCK_SIDE,
        UiControlId.SETTINGS_SFX,
        UiControlId.SETTINGS_MUSIC,
        UiControlId.SETTINGS_VOICE,
        UiControlId.SETTINGS_HAPTICS,
        UiControlId.SETTINGS_REDUCED_MOTION,
        -> true
        else -> false
    }

    private fun drawIconButtonShape(
        shapes: ShapeRenderer,
        rect: HitRect,
        pressed: Boolean,
        theme: HarborThemeGdxColors? = null,
    ) {
        val fill = if (pressed) {
            theme?.hudPressed ?: IronQuayUiPalette.HUD_PRESSED
        } else {
            theme?.hudElevated ?: IronQuayUiPalette.HUD_ELEVATED
        }
        val border = if (pressed) {
            theme?.hudBorder ?: IronQuayUiPalette.BORDER_BRASS
        } else {
            theme?.hudBorderSubtle ?: IronQuayUiPalette.BORDER_SUBTLE
        }
        IronQuayUiPrimitives.drawButton(
            shapes,
            rect,
            fill = fill,
            border = border,
            radius = 10f,
            borderWidth = 2f,
        )
    }

    private fun formatCompactPhaseTimer(state: HarborState, out: StringBuilder) {
        out.setLength(0)
        val secs = ceil(state.phaseTimer.coerceAtLeast(0f).toDouble()).toInt()
        when (state.phase) {
            HarborPhase.SELECT_KEEP -> out.append("KEEP")
            HarborPhase.ARM,
            HarborPhase.BATTLE,
            HarborPhase.REPAIR,
            -> out.append(secs).append('s')
            HarborPhase.PAUSED -> out.append("PAUSE")
            HarborPhase.VICTORY -> out.append("WIN!")
            HarborPhase.OVERRUN -> out.append("LOST")
            HarborPhase.TITLE -> out.append("HARBOR")
        }
    }

    private fun isDockControlId(id: UiControlId): Boolean = when (id) {
        UiControlId.DOCK_PLACE,
        UiControlId.DOCK_ROTATE,
        UiControlId.DOCK_SKIP,
        UiControlId.DOCK_FIRE,
        -> true
        else -> false
    }

    private fun mapControlId(index: Int): UiControlId = when (index) {
        0 -> UiControlId.TITLE_MAP_0
        1 -> UiControlId.TITLE_MAP_1
        else -> UiControlId.TITLE_MAP_2
    }

    companion object {
        private const val MODE_SEG_TRACK_W = 204f
        private const val MODE_SEG_TRACK_H = 34f
        private const val MODE_SEG_RIGHT_MARGIN = 8f
        private const val MODE_SEG_PAD = 3f
        private const val MODE_SEG_GAP = 2f

        private val MAP_NAMES_UPPER: Array<String> = Array(HarborMapCatalog.MAP_COUNT) { idx ->
            HarborMapCatalog.mapAt(idx).displayName.uppercase()
        }
    }
}
