package com.happypuppy.ironquay.ui

import com.happypuppy.ironquay.sim.GridCoord
import com.happypuppy.ironquay.sim.HarborPhase
import com.happypuppy.ironquay.sim.HarborState
import com.happypuppy.ironquay.sim.IronQuayEngine
import com.happypuppy.ironquay.sim.IronQuaySettings
import com.happypuppy.ironquay.sim.Tuning
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiIconControlsTest {

    private data class ViewportCase(
        val name: String,
        val worldW: Float,
        val worldH: Float,
        val safeTop: Float,
        val safeBottom: Float,
        val safeLeft: Float,
        val safeRight: Float,
        val expectedBarY: Float,
        val expectedDockGap: Float,
    )

    private val viewports = listOf(
        ViewportCase(
            name = "960x540_standard",
            worldW = 960f,
            worldH = 540f,
            safeTop = 0f,
            safeBottom = 0f,
            safeLeft = 0f,
            safeRight = 0f,
            expectedBarY = 484f,
            expectedDockGap = 12f,
        ),
        ViewportCase(
            name = "1120x540_notched_wide",
            worldW = 1120f,
            worldH = 540f,
            safeTop = 16f,
            safeBottom = 18f,
            safeLeft = 48f,
            safeRight = 48f,
            expectedBarY = 468f,
            expectedDockGap = 16f,
        ),
    )

    private val constrainedViewports = listOf(
        ViewportCase(
            name = "960x540_cutout_left_71",
            worldW = 960f,
            worldH = 540f,
            safeTop = 0f,
            safeBottom = 0f,
            safeLeft = 71f,
            safeRight = 0f,
            expectedBarY = 484f,
            expectedDockGap = 8f,
        ),
        ViewportCase(
            name = "960x540_cutout_right_71",
            worldW = 960f,
            worldH = 540f,
            safeTop = 0f,
            safeBottom = 0f,
            safeLeft = 0f,
            safeRight = 71f,
            expectedBarY = 484f,
            expectedDockGap = 8f,
        ),
        ViewportCase(
            name = "960x540_cutout_both_71",
            worldW = 960f,
            worldH = 540f,
            safeTop = 0f,
            safeBottom = 0f,
            safeLeft = 71f,
            safeRight = 71f,
            expectedBarY = 484f,
            expectedDockGap = 8f,
        ),
        ViewportCase(
            name = "960x720_foldable_4_3_cutouts",
            worldW = 960f,
            worldH = 720f,
            safeTop = 0f,
            safeBottom = 0f,
            safeLeft = 48f,
            safeRight = 48f,
            expectedBarY = 664f,
            expectedDockGap = 8f,
        ),
        ViewportCase(
            name = "960x540_exact_936",
            worldW = 960f,
            worldH = 540f,
            safeTop = 0f,
            safeBottom = 0f,
            safeLeft = 12f,
            safeRight = 12f,
            expectedBarY = 484f,
            expectedDockGap = 8f,
        ),
    )

    @Test
    fun constrainedSafeWidthScalesPlayfieldAndPreventsDockAndTopBarClipping() {
        val layout = HarborViewportLayout()
        val controls = mutableListOf<UiControlSpec>()
        val scenarios = listOf(
            HarborPhase.TITLE to ActiveModal.NONE,
            HarborPhase.SELECT_KEEP to ActiveModal.NONE,
            HarborPhase.ARM to ActiveModal.NONE,
            HarborPhase.REPAIR to ActiveModal.NONE,
            HarborPhase.BATTLE to ActiveModal.NONE,
            HarborPhase.PAUSED to ActiveModal.PAUSE,
            HarborPhase.PAUSED to ActiveModal.SETTINGS,
            HarborPhase.PAUSED to ActiveModal.HELP,
            HarborPhase.OVERRUN to ActiveModal.OVERRUN,
        )

        for (vp in constrainedViewports) {
            val expectedSafeW = vp.worldW - vp.safeLeft - vp.safeRight
            for (leftHanded in listOf(false, true)) {
                layout.recompute(
                    worldW = vp.worldW,
                    worldH = vp.worldH,
                    leftX = 0f,
                    bottomY = 0f,
                    safeTop = vp.safeTop,
                    safeBottom = vp.safeBottom,
                    safeLeft = vp.safeLeft,
                    safeRight = vp.safeRight,
                    leftHandedDock = leftHanded,
                )

                val tag = "${vp.name} leftHanded=$leftHanded"
                assertEquals("safeWidth on $tag", expectedSafeW, layout.safeWidth, 0.01f)
                assertEquals("topBarRect right edge on $tag", layout.safeRightX, layout.topBarRect.x + layout.topBarRect.w, 0.01f)
                assertEquals("barY on $tag", vp.expectedBarY, layout.barY, 0.01f)
                assertEquals("dockGap on $tag", vp.expectedDockGap, layout.dockGap, 0.01f)
                assertTrue("playfieldScale must shrink below 1 on $tag", layout.playfieldScale < 1f)
                assertTrue("playfieldScale must remain playable on $tag", layout.playfieldScale >= 0.75f)
                assertEquals("playfieldRect.w matches scale on $tag", Tuning.PLAYFIELD_SCREEN_WIDTH * layout.playfieldScale, layout.playfieldRect.w, 0.01f)
                assertEquals("playfieldRect.h matches scale on $tag", Tuning.PLAYFIELD_SCREEN_HEIGHT * layout.playfieldScale, layout.playfieldRect.h, 0.01f)

                assertTrue("dockRect keeps full width on $tag", layout.dockRect.w >= Tuning.DOCK_WIDTH - 0.01f)
                assertTrue("dockRect keeps full height on $tag", layout.dockRect.h >= Tuning.PLAYFIELD_SCREEN_HEIGHT - 0.01f)
                assertTrue("dockRect left clears border stroke inside safeLeft on $tag", layout.dockRect.x >= layout.safeLeftX + 2.2f - 0.01f)
                assertTrue("dockRect right clears border stroke inside safeRight on $tag", layout.dockRect.x + layout.dockRect.w <= layout.safeRightX - 2.2f + 0.01f)
                assertTrue("playfield inside safeLeft on $tag", layout.playfieldRect.x >= layout.safeLeftX - 0.01f)
                assertTrue("playfield inside safeRight on $tag", layout.playfieldRect.x + layout.playfieldRect.w <= layout.safeRightX + 0.01f)
                assertTrue("playfield vertically inside [safeBottom, barY] on $tag", layout.playfieldRect.y >= layout.safeBottomY - 0.01f && layout.playfieldRect.y + layout.playfieldRect.h <= layout.barY + 0.01f)
                assertTrue("dock vertically inside [safeBottom, barY] on $tag", layout.dockRect.y >= layout.safeBottomY - 0.01f && layout.dockRect.y + layout.dockRect.h <= layout.barY + 0.01f)
                assertFalse("playfield and dock must not overlap on $tag", layout.playfieldRect.overlaps(layout.dockRect))

                val expectedGap = if (!leftHanded) {
                    layout.dockRect.x - (layout.playfieldRect.x + layout.playfieldRect.w)
                } else {
                    layout.playfieldRect.x - (layout.dockRect.x + layout.dockRect.w)
                }
                assertEquals("gap between playfield and dock on $tag", vp.expectedDockGap, expectedGap, 0.01f)

                val pills = listOf(
                    layout.hudWavePillRect,
                    layout.hudPhaseStripRect,
                    layout.hudTimerPillRect,
                    layout.hudCastlesPillRect,
                    layout.hudScorePillRect,
                )
                for (p in pills) {
                    assertTrue(
                        "top bar pill $p outside topBarInfoRect ${layout.topBarInfoRect} on $tag",
                        p.x >= layout.topBarInfoRect.x - 0.01f &&
                            p.x + p.w <= layout.topBarInfoRect.x + layout.topBarInfoRect.w + 0.01f,
                    )
                    assertFalse("top bar pill $p overlaps HUD_HELP on $tag", p.overlaps(layout.rectOf(UiControlId.HUD_HELP)))
                }
                for (i in 0 until pills.size - 1) {
                    assertFalse("top bar pills $i and ${i + 1} overlap on $tag", pills[i].overlaps(pills[i + 1]))
                }

                val settings = IronQuaySettings(leftHandedDock = leftHanded, reticleAiming = true)
                for ((phase, modal) in scenarios) {
                    layout.recompute(
                        worldW = vp.worldW,
                        worldH = vp.worldH,
                        leftX = 0f,
                        bottomY = 0f,
                        safeTop = vp.safeTop,
                        safeBottom = vp.safeBottom,
                        safeLeft = vp.safeLeft,
                        safeRight = vp.safeRight,
                        leftHandedDock = leftHanded,
                        modal = modal,
                    )
                    layout.collectActiveControls(phase, modal, settings, controls)
                    val ctx = "$tag phase=$phase modal=$modal"
                    for (c in controls) {
                        assertTrue("${c.id} width ${c.rect.w} < 48 on $ctx", c.rect.w >= Tuning.MIN_TOUCH_TARGET - 0.01f)
                        assertTrue("${c.id} height ${c.rect.h} < 48 on $ctx", c.rect.h >= Tuning.MIN_TOUCH_TARGET - 0.01f)
                        assertTrue(
                            "${c.id} outside safe X [${layout.safeLeftX}, ${layout.safeRightX}] on $ctx: ${c.rect}",
                            c.rect.x >= layout.safeLeftX - 0.01f && c.rect.x + c.rect.w <= layout.safeRightX + 0.01f,
                        )
                        if (c.id.name.startsWith("DOCK_")) {
                            assertTrue(
                                "Dock button ${c.id} outside dockRect ${layout.dockRect} on $ctx: ${c.rect}",
                                c.rect.x >= layout.dockRect.x - 0.01f &&
                                    c.rect.x + c.rect.w <= layout.dockRect.x + layout.dockRect.w + 0.01f &&
                                    c.rect.y >= layout.dockRect.y - 0.01f &&
                                    c.rect.y + c.rect.h <= layout.dockRect.y + layout.dockRect.h + 0.01f,
                            )
                        }
                    }
                    for (i in controls.indices) {
                        for (j in i + 1 until controls.size) {
                            val a = controls[i]
                            val b = controls[j]
                            assertFalse("Controls ${a.id} and ${b.id} overlap on $ctx", a.rect.overlaps(b.rect))
                            val gap = edgeToEdgeGap(a.rect, b.rect)
                            assertTrue("Controls ${a.id} and ${b.id} gap $gap < 8 on $ctx", gap >= Tuning.MIN_CONTROL_GAP - 0.01f)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun playfieldDockAndTopBarMeetSafeAreaClearanceAndMirroring() {
        val layout = HarborViewportLayout()
        for (vp in viewports) {
            for (leftHanded in listOf(false, true)) {
                layout.recompute(
                    worldW = vp.worldW,
                    worldH = vp.worldH,
                    leftX = 0f,
                    bottomY = 0f,
                    safeTop = vp.safeTop,
                    safeBottom = vp.safeBottom,
                    safeLeft = vp.safeLeft,
                    safeRight = vp.safeRight,
                    leftHandedDock = leftHanded,
                )

                val tag = "${vp.name} leftHanded=$leftHanded"
                assertEquals("gridY on $tag", 18f, layout.gridY, 0.01f)
                assertEquals("playfield top on $tag", 466f, layout.gridY + Tuning.PLAYFIELD_SCREEN_HEIGHT, 0.01f)
                assertEquals("barY on $tag", vp.expectedBarY, layout.barY, 0.01f)
                assertEquals("dockGap on $tag", vp.expectedDockGap, layout.dockGap, 0.01f)
                assertTrue("gridY >= safeBottom on $tag", layout.gridY >= vp.safeBottom)
                assertTrue("barY >= gridY + PLAYFIELD_SCREEN_HEIGHT on $tag", layout.barY >= layout.gridY + Tuning.PLAYFIELD_SCREEN_HEIGHT)

                assertTrue("playfield inside safeLeft on $tag", layout.playfieldRect.x >= layout.safeLeftX - 0.01f)
                assertTrue("playfield inside safeRight on $tag", layout.playfieldRect.x + layout.playfieldRect.w <= layout.safeRightX + 0.01f)
                assertTrue("dock inside safeLeft on $tag", layout.dockRect.x >= layout.safeLeftX - 0.01f)
                assertTrue("dock inside safeRight on $tag", layout.dockRect.x + layout.dockRect.w <= layout.safeRightX + 0.01f)
                assertFalse("playfield and dock must not overlap on $tag", layout.playfieldRect.overlaps(layout.dockRect))

                if (!leftHanded) {
                    assertEquals(
                        "Right-handed dock X on $tag",
                        layout.gridX + Tuning.PLAYFIELD_SCREEN_WIDTH + vp.expectedDockGap,
                        layout.dockX,
                        0.01f,
                    )
                } else {
                    assertEquals(
                        "Left-handed grid X on $tag",
                        layout.dockX + Tuning.DOCK_WIDTH + vp.expectedDockGap,
                        layout.gridX,
                        0.01f,
                    )
                }

                for (hudId in listOf(UiControlId.HUD_HELP, UiControlId.HUD_SETTINGS, UiControlId.HUD_MUTE, UiControlId.HUD_PAUSE)) {
                    assertFalse(
                        "topBarInfoRect overlaps $hudId on $tag",
                        layout.topBarInfoRect.overlaps(layout.rectOf(hudId)),
                    )
                }
            }
        }
    }

    @Test
    fun allActiveControlsMeetTouchTargetGapAndSafeBoundsAcrossAllScreensAndModals() {
        val layout = HarborViewportLayout()
        val controls = mutableListOf<UiControlSpec>()

        val scenarios = listOf(
            HarborPhase.TITLE to ActiveModal.NONE,
            HarborPhase.SELECT_KEEP to ActiveModal.NONE,
            HarborPhase.ARM to ActiveModal.NONE,
            HarborPhase.REPAIR to ActiveModal.NONE,
            HarborPhase.BATTLE to ActiveModal.NONE,
            HarborPhase.PAUSED to ActiveModal.PAUSE,
            HarborPhase.PAUSED to ActiveModal.SETTINGS,
            HarborPhase.PAUSED to ActiveModal.ABOUT,
            HarborPhase.PAUSED to ActiveModal.HELP,
            HarborPhase.OVERRUN to ActiveModal.OVERRUN,
            HarborPhase.VICTORY to ActiveModal.VICTORY,
            HarborPhase.PAUSED to ActiveModal.CONFIRM_QUIT,
            HarborPhase.PAUSED to ActiveModal.CONFIRM_RESET,
        )

        for (vp in viewports) {
            for (leftHanded in listOf(false, true)) {
                for (reticleAiming in listOf(false, true)) {
                    val settings = IronQuaySettings(
                        leftHandedDock = leftHanded,
                        reticleAiming = reticleAiming,
                    )
                    for ((phase, modal) in scenarios) {
                        layout.recompute(
                            worldW = vp.worldW,
                            worldH = vp.worldH,
                            safeTop = vp.safeTop,
                            safeBottom = vp.safeBottom,
                            safeLeft = vp.safeLeft,
                            safeRight = vp.safeRight,
                            leftHandedDock = leftHanded,
                            modal = modal,
                        )
                        layout.collectActiveControls(phase, modal, settings, controls)

                        val ctx = "${vp.name} lh=$leftHanded ret=$reticleAiming phase=$phase modal=$modal"
                        assertTrue("Expected at least 1 control for $ctx", controls.isNotEmpty())

                        for (c in controls) {
                            assertTrue("${c.id} width ${c.rect.w} < 48 on $ctx", c.rect.w >= Tuning.MIN_TOUCH_TARGET - 0.01f)
                            assertTrue("${c.id} height ${c.rect.h} < 48 on $ctx", c.rect.h >= Tuning.MIN_TOUCH_TARGET - 0.01f)
                            if (c.id.name.startsWith("DOCK_")) {
                                assertTrue("Dock button ${c.id} width ${c.rect.w} < 104 on $ctx", c.rect.w >= 104f - 0.01f)
                                assertTrue(
                                    "Dock button ${c.id} outside dockRect on $ctx",
                                    c.rect.x >= layout.dockRect.x - 0.01f &&
                                        c.rect.x + c.rect.w <= layout.dockRect.x + layout.dockRect.w + 0.01f &&
                                        c.rect.y >= layout.dockRect.y - 0.01f &&
                                        c.rect.y + c.rect.h <= layout.dockRect.y + layout.dockRect.h + 0.01f,
                                )
                            }
                            assertTrue(
                                "${c.id} outside safe X [${layout.safeLeftX}, ${layout.safeRightX}] on $ctx: ${c.rect}",
                                c.rect.x >= layout.safeLeftX - 0.01f &&
                                    c.rect.x + c.rect.w <= layout.safeRightX + 0.01f,
                            )
                            assertTrue(
                                "${c.id} outside safe Y [${layout.safeBottomY}, ${layout.safeTopY}] on $ctx: ${c.rect}",
                                c.rect.y >= layout.safeBottomY - 0.01f &&
                                    c.rect.y + c.rect.h <= layout.safeTopY + 0.01f,
                            )
                            assertTrue("${c.id} must have non-empty contentDescription on $ctx", c.contentDescription.isNotBlank())
                            if (c.tier == ControlTier.TIER1_ICON_ONLY) {
                                assertEquals("TIER1_ICON_ONLY ${c.id} must have empty label", "", c.label)
                            }
                            if (modal != ActiveModal.NONE) {
                                val card = layout.modalCardRectFor(modal)
                                assertTrue(
                                    "Modal control ${c.id} outside modalCardRect $card on $ctx: ${c.rect}",
                                    c.rect.x >= card.x - 0.01f &&
                                        c.rect.x + c.rect.w <= card.x + card.w + 0.01f &&
                                        c.rect.y >= card.y - 0.01f &&
                                        c.rect.y + c.rect.h <= card.y + card.h + 0.01f,
                                )
                            }
                        }

                        for (i in controls.indices) {
                            for (j in i + 1 until controls.size) {
                                val a = controls[i]
                                val b = controls[j]
                                assertFalse("Controls ${a.id} and ${b.id} overlap on $ctx", a.rect.overlaps(b.rect))
                                val gap = edgeToEdgeGap(a.rect, b.rect)
                                assertTrue("Controls ${a.id} and ${b.id} gap $gap < 8 on $ctx", gap >= Tuning.MIN_CONTROL_GAP - 0.01f)
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun titleControlsAndDismissibleModalsHaveSymmetricCloseClearance() {
        val layout = HarborViewportLayout()
        for (vp in viewports) {
            for (modal in listOf(ActiveModal.SETTINGS, ActiveModal.ABOUT, ActiveModal.HELP)) {
                layout.recompute(
                    worldW = vp.worldW,
                    worldH = vp.worldH,
                    safeTop = vp.safeTop,
                    safeBottom = vp.safeBottom,
                    safeLeft = vp.safeLeft,
                    safeRight = vp.safeRight,
                    modal = modal,
                )

                val playRect = layout.rectOf(UiControlId.TITLE_PLAY)
                assertTrue("PLAY CTA width >= 200 on ${vp.name}", playRect.w >= 200f)
                assertTrue("PLAY CTA height >= 48 on ${vp.name}", playRect.h >= Tuning.MIN_TOUCH_TARGET)

                val maps = listOf(
                    layout.rectOf(UiControlId.TITLE_MAP_0),
                    layout.rectOf(UiControlId.TITLE_MAP_1),
                    layout.rectOf(UiControlId.TITLE_MAP_2),
                )
                for (i in 0 until maps.size - 1) {
                    val gap = maps[i + 1].x - (maps[i].x + maps[i].w)
                    assertTrue("Map pill gap $gap < 12 on ${vp.name}", gap >= 12f - 0.01f)
                    assertFalse("Map pills overlap on ${vp.name}", maps[i].overlaps(maps[i + 1]))
                }

                val closeId = when (modal) {
                    ActiveModal.SETTINGS -> UiControlId.SETTINGS_CLOSE
                    ActiveModal.ABOUT -> UiControlId.ABOUT_CLOSE_X
                    ActiveModal.HELP -> UiControlId.HELP_CLOSE_X
                    else -> error("unexpected")
                }
                val closeRect = layout.rectOf(closeId)
                assertEquals(48f, closeRect.w, 0.01f)
                assertEquals(48f, closeRect.h, 0.01f)
                assertFalse("Title clearance rect must not overlap $closeId", layout.modalTitleClearRect.overlaps(closeRect))
                assertEquals(
                    "Title clearance rect must stay centered in card for $modal",
                    layout.modalCardRect.centerX,
                    layout.modalTitleClearRect.centerX,
                    0.01f,
                )
            }
        }
    }

    @Test
    fun tier1IconControlsNeverUseRawAsciiGlyphLabels() {
        val forbiddenAscii = setOf("II", "?", "<-", "X", "x", "|>", ">", "<")
        val layout = HarborViewportLayout()
        val controls = mutableListOf<UiControlSpec>()
        val settings = IronQuaySettings()

        val checks = listOf(
            HarborPhase.TITLE to ActiveModal.NONE,
            HarborPhase.REPAIR to ActiveModal.NONE,
            HarborPhase.PAUSED to ActiveModal.SETTINGS,
            HarborPhase.PAUSED to ActiveModal.ABOUT,
            HarborPhase.PAUSED to ActiveModal.HELP,
        )
        var tier1Count = 0
        for ((phase, modal) in checks) {
            layout.collectActiveControls(phase, modal, settings, controls)
            for (c in controls) {
                if (c.tier == ControlTier.TIER1_ICON_ONLY) {
                    tier1Count++
                    assertFalse("Forbidden ASCII label '${c.label}' on ${c.id}", c.label in forbiddenAscii)
                    assertEquals("Expected blank label on TIER1 ${c.id}", "", c.label)
                    assertTrue("Expected non-blank contentDescription on ${c.id}", c.contentDescription.isNotBlank())
                }
            }
        }
        assertTrue("Expected at least 13 Tier-1 controls checked, got $tier1Count", tier1Count >= 13)
    }

    @Test
    fun contextualDockReplacesProseStacksAndVerifiesStatesAcrossAimAndHandedness() {
        var dir = File(requireNotNull(System.getProperty("user.dir"))).canonicalFile
        while (dir.parentFile != null && !File(dir, "settings.gradle.kts").exists()) {
            dir = requireNotNull(dir.parentFile)
        }
        val hudFile = File(dir, "core/src/main/kotlin/com/happypuppy/ironquay/ui/IronQuayHudAndModals.kt")
        assertTrue("Expected IronQuayHudAndModals.kt to exist", hudFile.exists())
        val src = hudFile.readText()
        val dockFn = src.substringAfter("private fun renderContextualDock(").substringBefore("private fun drawDockButtonShape(")

        val forbiddenProse = listOf(
            "\"GUNS x\"",
            "\"TAP INSIDE\"",
            "\"COURTYARD\"",
            "\"MANUAL ARM\"",
            "\"READY \"",
            "\"SHIPS \"",
            "\"DRAG BAY\"",
            "\"TAP FIRE\"",
            "\"TAP BAY\"",
            "\"HOLD TRACK\"",
            "\"TAP A KEEP\"",
            "\"ON SHORE\"",
            "\"BRASS 2HP\"",
            "\"READY x\"",
            "\"EXPAND\"",
            "\"FOR +1 GUN\"",
            "\"WAIT \"",
            "\"EMPTY\"",
        )
        for (phrase in forbiddenProse) {
            assertFalse("renderContextualDock must not render legacy prose $phrase", dockFn.contains(phrase))
        }
        assertTrue("renderContextualDock must reuse drawShipBadge", dockFn.contains("drawShipBadge"))
        assertTrue("renderContextualDock must draw courtyard tap schematic", dockFn.contains("drawCourtyardTapSchematic"))
        assertTrue("renderContextualDock must draw target ring around keep", dockFn.contains("drawTargetRing"))

        val layout = HarborViewportLayout()
        val engine = IronQuayEngine()
        engine.startMatch(mapIndex = 0)
        engine.selectHomeKeep(1)
        val controls = mutableListOf<UiControlSpec>()

        for (vp in viewports) {
            for (leftHanded in listOf(false, true)) {
                for (reticleAiming in listOf(false, true)) {
                    val settings = IronQuaySettings(leftHandedDock = leftHanded, reticleAiming = reticleAiming)
                    layout.recompute(
                        worldW = vp.worldW,
                        worldH = vp.worldH,
                        safeTop = vp.safeTop,
                        safeBottom = vp.safeBottom,
                        safeLeft = vp.safeLeft,
                        safeRight = vp.safeRight,
                        leftHandedDock = leftHanded,
                    )

                    // SELECT_KEEP and ARM must have zero dock action buttons (strict manual play).
                    layout.collectActiveControls(HarborPhase.SELECT_KEEP, ActiveModal.NONE, settings, controls, engine.state)
                    assertTrue("SELECT_KEEP must have no DOCK_ controls", controls.none { it.id.name.startsWith("DOCK_") })

                    layout.collectActiveControls(HarborPhase.ARM, ActiveModal.NONE, settings, controls, engine.state)
                    assertTrue("ARM must have no DOCK_ controls", controls.none { it.id.name.startsWith("DOCK_") })

                    // BATTLE: DOCK_FIRE appears iff reticleAiming == true.
                    layout.collectActiveControls(HarborPhase.BATTLE, ActiveModal.NONE, settings, controls, engine.state)
                    val fireSpec = controls.find { it.id == UiControlId.DOCK_FIRE }
                    if (reticleAiming) {
                        assertTrue("Expected DOCK_FIRE when reticleAiming=true", fireSpec != null)
                        assertEquals(ControlTier.TIER2_ICON_LABEL, fireSpec!!.tier)
                        assertEquals("FIRE", fireSpec.label)
                        assertTrue(fireSpec.contentDescription.isNotBlank())
                        assertTrue(fireSpec.enabled)
                    } else {
                        assertTrue("Unexpected DOCK_FIRE when reticleAiming=false", fireSpec == null)
                    }

                    // REPAIR: ROTATE & SKIP are Tier-1 icon-only; PLACE is Tier-2 icon+label; enabled reflects state.
                    engine.state.skipCooldown = 0f
                    engine.state.ghostPlacement = null
                    layout.collectActiveControls(HarborPhase.REPAIR, ActiveModal.NONE, settings, controls, engine.state)
                    val placeDisabled = controls.first { it.id == UiControlId.DOCK_PLACE }
                    val rotateSpec = controls.first { it.id == UiControlId.DOCK_ROTATE }
                    val skipReady = controls.first { it.id == UiControlId.DOCK_SKIP }

                    assertEquals(ControlTier.TIER2_ICON_LABEL, placeDisabled.tier)
                    assertEquals("PLACE", placeDisabled.label)
                    assertFalse("DOCK_PLACE must be disabled when ghostPlacement is null", placeDisabled.enabled)

                    assertEquals(ControlTier.TIER1_ICON_ONLY, rotateSpec.tier)
                    assertEquals("", rotateSpec.label)
                    assertTrue("DOCK_ROTATE must be enabled", rotateSpec.enabled)

                    assertEquals(ControlTier.TIER1_ICON_ONLY, skipReady.tier)
                    assertEquals("", skipReady.label)
                    assertTrue("DOCK_SKIP must be enabled when skipCooldown == 0", skipReady.enabled)

                    engine.state.skipCooldown = 0.8f
                    layout.collectActiveControls(HarborPhase.REPAIR, ActiveModal.NONE, settings, controls, engine.state)
                    val skipCooling = controls.first { it.id == UiControlId.DOCK_SKIP }
                    assertFalse("DOCK_SKIP must be disabled during skipCooldown > 0", skipCooling.enabled)
                    engine.state.skipCooldown = 0f
                }
            }
        }

        // Dock card & cooldown contentDescription helpers.
        assertEquals("Cannons to place: 3. Tap inside courtyard.", HarborViewportLayout.armCardContentDescription(3))
        assertEquals(
            "Ready cannons: 2 of 3. Ships remaining: 4. Tap bay to fire.",
            HarborViewportLayout.battleCardContentDescription(2, 3, 4, reticleAiming = false),
        )
        assertEquals(
            "Ready cannons: 1 of 3. Ships remaining: 2. Drag reticle and tap fire.",
            HarborViewportLayout.battleCardContentDescription(1, 3, 2, reticleAiming = true),
        )
        assertEquals("Claim a Home Keep on shore", HarborViewportLayout.selectKeepCardContentDescription())
        assertEquals("Skip Wall Piece", HarborViewportLayout.skipButtonContentDescription(0))
        assertEquals("Skip Wall Piece (1 second cooldown)", HarborViewportLayout.skipButtonContentDescription(1))
        assertEquals("Skip Wall Piece (2 seconds cooldown)", HarborViewportLayout.skipButtonContentDescription(2))
    }

    @Test
    fun wcagContrastPasses45To1ForAllUiTextAndMediterraneanThemePairs() {
        val palettePairs = listOf(
            "TEXT_PRIMARY on HUD_BG" to (IronQuayPaletteHex.TEXT_PRIMARY to IronQuayPaletteHex.HUD_BG),
            "TEXT_SECONDARY on HUD_BG" to (IronQuayPaletteHex.TEXT_SECONDARY to IronQuayPaletteHex.HUD_BG),
            "TEXT_MUTED on HUD_BG" to (IronQuayPaletteHex.TEXT_MUTED to IronQuayPaletteHex.HUD_BG),
            "TEXT_PRIMARY on HUD_ELEVATED" to (IronQuayPaletteHex.TEXT_PRIMARY to IronQuayPaletteHex.HUD_ELEVATED),
            "TEXT_PRIMARY on HUD_PRESSED" to (IronQuayPaletteHex.TEXT_PRIMARY to IronQuayPaletteHex.HUD_PRESSED),
            "TEXT_PRIMARY on CARD_ROW" to (IronQuayPaletteHex.TEXT_PRIMARY to IronQuayPaletteHex.CARD_ROW),
            "TEXT_SECONDARY on CARD_ROW" to (IronQuayPaletteHex.TEXT_SECONDARY to IronQuayPaletteHex.CARD_ROW),
            "TEXT_MUTED on CARD_ROW" to (IronQuayPaletteHex.TEXT_MUTED to IronQuayPaletteHex.CARD_ROW),
            "TEXT_ON_BRASS on ACTION_PRIMARY_BG" to (IronQuayPaletteHex.TEXT_ON_BRASS to IronQuayPaletteHex.ACTION_PRIMARY_BG),
            "TEXT_PRIMARY on ACTION_SECONDARY_BG" to (IronQuayPaletteHex.TEXT_PRIMARY to IronQuayPaletteHex.ACTION_SECONDARY_BG),
            "TEXT_PRIMARY on ACTION_DANGER_BG" to (IronQuayPaletteHex.TEXT_PRIMARY to IronQuayPaletteHex.ACTION_DANGER_BG),
            "TEXT_PRIMARY on ACTION_SUCCESS_BG" to (IronQuayPaletteHex.TEXT_PRIMARY to IronQuayPaletteHex.ACTION_SUCCESS_BG),
            "TEXT_ON_LIGHT on PILL_CREAM" to (IronQuayPaletteHex.TEXT_ON_LIGHT to IronQuayPaletteHex.PILL_CREAM),
            "TEXT_ON_LIGHT on SKY_TOP" to (IronQuayPaletteHex.TEXT_ON_LIGHT to IronQuayPaletteHex.SKY_TOP),
            "ACCENT_PRIMARY on HUD_BG" to (IronQuayPaletteHex.ACCENT_PRIMARY to IronQuayPaletteHex.HUD_BG),
            "ACCENT_AMBER on HUD_BG" to (IronQuayPaletteHex.ACCENT_AMBER to IronQuayPaletteHex.HUD_BG),
            "ACCENT_SUCCESS on HUD_BG" to (IronQuayPaletteHex.ACCENT_SUCCESS to IronQuayPaletteHex.HUD_BG),
            "ACCENT_DANGER on HUD_BG" to (IronQuayPaletteHex.ACCENT_DANGER to IronQuayPaletteHex.HUD_BG),
        )
        for ((label, pair) in palettePairs) {
            val ratio = WcagContrast.contrastRatio(pair.first, pair.second)
            assertTrue("WCAG contrast for $label was ${"%.2f".format(ratio)}:1 (< 4.5:1)", ratio >= 4.5)
        }

        val theme = HarborVisualTheme.MEDITERRANEAN
        val themePairs = listOf(
            "textPrimary on hudBg" to (theme.textPrimaryHex to theme.hudBgHex),
            "textSecondary on hudBg" to (theme.textSecondaryHex to theme.hudBgHex),
            "textMuted on hudBg" to (theme.textMutedHex to theme.hudBgHex),
            "textPrimary on hudElevated" to (theme.textPrimaryHex to theme.hudElevatedHex),
            "textPrimary on hudCardRow" to (theme.textPrimaryHex to theme.hudCardRowHex),
            "textSecondary on hudCardRow" to (theme.textSecondaryHex to theme.hudCardRowHex),
            "textMuted on phaseStepInactiveBg" to (theme.textMutedHex to theme.phaseStepInactiveBgHex),
            "textPrimary on phaseStepActiveBg" to (theme.textPrimaryHex to theme.phaseStepActiveBgHex),
            "textPrimary on hudSecondaryBg" to (theme.textPrimaryHex to theme.hudSecondaryBgHex),
            "textOnPrimary on actionPrimaryBg" to (theme.textOnPrimaryHex to theme.actionPrimaryBgHex),
            "hudAccent on hudBg" to (theme.hudAccentHex to theme.hudBgHex),
            "hudAccent on hudCardRow" to (theme.hudAccentHex to theme.hudCardRowHex),
            "hudSecondaryAccent on hudCardRow" to (theme.hudSecondaryAccentHex to theme.hudCardRowHex),
            "hudBorder on hudBg" to (theme.hudBorderHex to theme.hudBgHex),
            "hudBorder on hudCardRow" to (theme.hudBorderHex to theme.hudCardRowHex),
            "phaseStepActiveBorder on hudBg" to (theme.phaseStepActiveBorderHex to theme.hudBgHex),
            "brassWallBright on phaseStepActiveBg" to (theme.brassWallBrightHex to theme.phaseStepActiveBgHex),
            "wallHighlight on phaseStepActiveBg" to (theme.wallHighlightHex to theme.phaseStepActiveBgHex),
            "brassWallBright on hudSecondaryBg" to (theme.brassWallBrightHex to theme.hudSecondaryBgHex),
            "brassWallBright on hudCardRow" to (theme.brassWallBrightHex to theme.hudCardRowHex),
            "textPrimary on ACTION_DANGER_BG" to (theme.textPrimaryHex to IronQuayPaletteHex.ACTION_DANGER_BG),
            "ACCENT_DANGER on hudCardRow" to (IronQuayPaletteHex.ACCENT_DANGER to theme.hudCardRowHex),
            "textMuted on hudCardRow" to (theme.textMutedHex to theme.hudCardRowHex),
            "textMuted on disabledFill (0x1C303B)" to (theme.textMutedHex to 0x1C303B),
        )
        for ((label, pair) in themePairs) {
            val ratio = WcagContrast.contrastRatio(pair.first, pair.second)
            assertTrue("WCAG contrast for Mediterranean $label was ${"%.2f".format(ratio)}:1 (< 4.5:1)", ratio >= 4.5)
        }

        // Graphical UI highlight contrasts (>= 3.0:1).
        val uiHighlightPairs = listOf(
            "hudAccent on hudSecondaryBg (wave crest)" to (theme.hudAccentHex to theme.hudSecondaryBgHex),
            "hudBorder on hudBg (chevrons)" to (theme.hudBorderHex to theme.hudBgHex),
            "phaseStepActiveBorder on hudBg (active ring)" to (theme.phaseStepActiveBorderHex to theme.hudBgHex),
        )
        for ((label, pair) in uiHighlightPairs) {
            val ratio = WcagContrast.contrastRatio(pair.first, pair.second)
            assertTrue("WCAG UI contrast for Mediterranean $label was ${"%.2f".format(ratio)}:1 (< 3.0:1)", ratio >= 3.0)
        }
    }

    @Test
    fun topHudAndTitleSubtitleContainNoLegacyTextLabels() {
        var dir = File(requireNotNull(System.getProperty("user.dir"))).canonicalFile
        while (dir.parentFile != null && !File(dir, "settings.gradle.kts").exists()) {
            dir = requireNotNull(dir.parentFile)
        }
        val hudFile = File(dir, "core/src/main/kotlin/com/happypuppy/ironquay/ui/IronQuayHudAndModals.kt")
        assertTrue("Expected IronQuayHudAndModals.kt to exist", hudFile.exists())
        val src = hudFile.readText()

        val titleFn = src.substringAfter("private fun renderTitleScreen(").substringBefore("private fun renderTopHudBar(")
        assertFalse("Title subtitle must not render ARM > BATTLE > REPAIR text", titleFn.contains("\"ARM > BATTLE > REPAIR\""))

        val topHudFn = src.substringAfter("private fun renderTopHudBar(").substringBefore("private fun renderContextualDock(")
        for (forbidden in listOf("\"W\"", "\"ARM\"", "\"BATTLE\"", "\"REPAIR\"", "\"PTS \"")) {
            assertFalse("renderTopHudBar must not contain $forbidden text label", topHudFn.contains(forbidden))
        }

        val timerFn = src.substringAfter("private fun formatCompactPhaseTimer(").substringBefore("private fun isDockControlId(")
        for (forbidden in listOf("\"ARM \"", "\"BTL \"", "\"REP \"")) {
            assertFalse("formatCompactPhaseTimer must not contain $forbidden text label", timerFn.contains(forbidden))
        }
        assertTrue("formatCompactPhaseTimer must format seconds with lowercase 's'", timerFn.contains(".append('s')"))
        assertTrue("formatCompactPhaseTimer must preserve KEEP state", timerFn.contains("\"KEEP\""))

        // Readout content descriptions remain accurate and non-blank.
        assertEquals("Wave 2 of 5", HarborViewportLayout.waveContentDescription(2, 5))
        assertEquals("Phase: Arm cannons (1 of 3)", HarborViewportLayout.phaseStripContentDescription(HarborPhase.ARM))
        assertEquals("Phase: Battle fleet (2 of 3)", HarborViewportLayout.phaseStripContentDescription(HarborPhase.BATTLE))
        assertEquals("Phase: Repair walls (3 of 3)", HarborViewportLayout.phaseStripContentDescription(HarborPhase.REPAIR))
        assertEquals("Repair timer: 14 seconds remaining", HarborViewportLayout.timerContentDescription(HarborPhase.REPAIR, 14))
        assertEquals("Enclosed keeps: 2 of 3", HarborViewportLayout.castlesContentDescription(2, 3))
        assertEquals("Score: 1250 points", HarborViewportLayout.scoreContentDescription(1250))
    }

    @Test
    fun topHudThreePhaseStripRespectsGapsAndSafeBoundsAcrossViewports() {
        val layout = HarborViewportLayout()
        for (vp in viewports) {
            layout.recompute(
                worldW = vp.worldW,
                worldH = vp.worldH,
                safeTop = vp.safeTop,
                safeBottom = vp.safeBottom,
                safeLeft = vp.safeLeft,
                safeRight = vp.safeRight,
            )
            layout.computeTopBarHudPills()
            val ctx = vp.name

            val outerPills = listOf(
                layout.hudWavePillRect,
                layout.hudPhaseStripRect,
                layout.hudTimerPillRect,
                layout.hudCastlesPillRect,
                layout.hudScorePillRect,
            )
            for (pill in outerPills) {
                assertTrue("Pill width >= 56 on $ctx", pill.w >= 56f)
                assertTrue("Pill height >= 36 on $ctx", pill.h >= 36f)
                assertTrue(
                    "Pill $pill outside topBarInfoRect ${layout.topBarInfoRect} on $ctx",
                    pill.x >= layout.topBarInfoRect.x - 0.01f &&
                        pill.x + pill.w <= layout.topBarInfoRect.x + layout.topBarInfoRect.w + 0.01f,
                )
                for (hudId in listOf(UiControlId.HUD_HELP, UiControlId.HUD_SETTINGS, UiControlId.HUD_MUTE, UiControlId.HUD_PAUSE)) {
                    assertFalse("Pill $pill overlaps $hudId on $ctx", pill.overlaps(layout.rectOf(hudId)))
                }
            }
            for (i in 0 until outerPills.size - 1) {
                val gap = outerPills[i + 1].x - (outerPills[i].x + outerPills[i].w)
                assertTrue("Outer HUD pill gap[$i] = $gap < 8 on $ctx", gap >= Tuning.MIN_CONTROL_GAP - 0.01f)
            }
            assertTrue("Score pill must remain balanced (<= 152u) on $ctx, got ${layout.hudScorePillRect.w}", layout.hudScorePillRect.w <= 152.01f)

            val steps = listOf(layout.hudPhaseStep0Rect, layout.hudPhaseStep1Rect, layout.hudPhaseStep2Rect)
            for (step in steps) {
                assertTrue("Step icon pill width >= 44 on $ctx, got ${step.w}", step.w >= 44f)
                assertTrue("Step icon pill height >= 28 on $ctx, got ${step.h}", step.h >= 28f)
                assertTrue(
                    "Step $step outside strip ${layout.hudPhaseStripRect} on $ctx",
                    step.x >= layout.hudPhaseStripRect.x - 0.01f &&
                        step.x + step.w <= layout.hudPhaseStripRect.x + layout.hudPhaseStripRect.w + 0.01f &&
                        step.y >= layout.hudPhaseStripRect.y - 0.01f &&
                        step.y + step.h <= layout.hudPhaseStripRect.y + layout.hudPhaseStripRect.h + 0.01f,
                )
            }
            for (i in 0 until steps.size - 1) {
                val stepGap = steps[i + 1].x - (steps[i].x + steps[i].w)
                assertTrue("Step chevron gap[$i] = $stepGap < 14 on $ctx", stepGap >= 14f - 0.01f)
            }
            for (i in steps.indices) {
                for (j in i + 1 until steps.size) {
                    assertFalse("Steps $i and $j overlap on $ctx", steps[i].overlaps(steps[j]))
                }
            }
        }
    }

    @Test
    fun pureKotlinUiAndInputFilesHaveZeroAndroidOrGdxImports() {
        var dir = File(requireNotNull(System.getProperty("user.dir"))).canonicalFile
        while (dir.parentFile != null && !File(dir, "settings.gradle.kts").exists()) {
            dir = requireNotNull(dir.parentFile)
        }
        val basePkg = File(dir, "core/src/main/kotlin/com/happypuppy/ironquay")
        val targetFiles = listOf(
            File(basePkg, "ui/HarborVisualTheme.kt"),
            File(basePkg, "ui/IronQuayUiControls.kt"),
            File(basePkg, "ui/IronQuayUiTokens.kt"),
            File(basePkg, "ui/StartupSplashController.kt"),
            File(basePkg, "input/IronQuayInputController.kt"),
        )
        val forbidden = listOf(
            "import android.",
            "import androidx.",
            "import com.badlogic.gdx.",
            "BuildConfig",
        )

        for (file in targetFiles) {
            assertTrue("Expected pure-Kotlin file to exist: ${file.absolutePath}", file.exists())
            file.readLines().forEachIndexed { idx, line ->
                val trimmed = line.trim()
                for (prefix in forbidden) {
                    assertFalse(
                        "Forbidden '$prefix' in ${file.name}:${idx + 1}: $trimmed",
                        trimmed.startsWith(prefix) || (prefix == "BuildConfig" && trimmed.contains("BuildConfig")),
                    )
                }
            }
        }
    }

    @Test
    fun helpLegendSettingsSwitchesAndModalStatPillsReplaceProseAndUseNonColorCues() {
        var dir = File(requireNotNull(System.getProperty("user.dir"))).canonicalFile
        while (dir.parentFile != null && !File(dir, "settings.gradle.kts").exists()) {
            dir = requireNotNull(dir.parentFile)
        }
        val hudFile = File(dir, "core/src/main/kotlin/com/happypuppy/ironquay/ui/IronQuayHudAndModals.kt")
        assertTrue("Expected IronQuayHudAndModals.kt to exist", hudFile.exists())
        val src = hudFile.readText()

        // HELP modal: visual 2-column legend teaching exact Top HUD & Dock icons; zero drawHelpLine prose.
        assertFalse("drawHelpLine prose helper must be removed", src.contains("drawHelpLine("))
        val helpShapesFn = src.substringAfter("private fun drawHelpLegendShapes(").substringBefore("private fun drawHelpLegendText(")
        val helpTextFn = src.substringAfter("private fun drawHelpLegendText(").substringBefore("private fun drawModalButtonShape(")
        for (glyph in listOf(
            "drawTargetRing",
            "drawCastleKeep",
            "drawCannonTopDown",
            "drawBattleSalvo",
            "drawWallRepair",
            "drawClock",
            "drawCardinalAirtightDiagram",
            "drawDiagonalLeakDiagram",
        )) {
            assertTrue("HELP legend must draw $glyph", helpShapesFn.contains(glyph))
        }
        assertTrue("HELP legend must derive ARM timer from Tuning.ARM_SECONDS", helpTextFn.contains("Tuning.ARM_SECONDS"))
        assertTrue("HELP legend must derive REPAIR timer from Tuning.repairDuration", helpTextFn.contains("Tuning.repairDuration"))

        // SETTINGS modal: leading zero-alloc icons for all 8 toggles + non-color pill toggle switch.
        val modalBtnFn = src.substringAfter("private fun drawModalButtonShape(").substringBefore("private fun isSettingsToggleId(")
        for (iconCall in listOf(
            "drawWallModeIcon",
            "drawCrosshair",
            "drawDockSideIcon",
            "drawSpeaker",
            "drawMusicNote",
            "drawVoiceWave",
            "drawHapticsPulse",
            "drawReducedMotion",
            "drawInfoBadge",
            "drawToggleSwitch",
        )) {
            assertTrue("drawModalButtonShape must draw $iconCall", modalBtnFn.contains(iconCall))
        }
        assertTrue("SETTINGS_ABOUT must retain leading info icon", modalBtnFn.contains("UiControlId.SETTINGS_ABOUT -> IronQuayIcons.drawInfoBadge"))
        val toggleIdFn = src.substringAfter("private fun isSettingsToggleId(").substringBefore("private fun drawIconButtonShape(")
        for (toggleId in listOf(
            "SETTINGS_WALL_MODE",
            "SETTINGS_AIM_MODE",
            "SETTINGS_DOCK_SIDE",
            "SETTINGS_SFX",
            "SETTINGS_MUSIC",
            "SETTINGS_VOICE",
            "SETTINGS_HAPTICS",
            "SETTINGS_REDUCED_MOTION",
        )) {
            assertTrue("isSettingsToggleId must include $toggleId", toggleIdFn.contains(toggleId))
        }

        // Toggle switch non-color cue verification (thumb position + checkmark/dash glyph).
        val iconsFile = File(dir, "core/src/main/kotlin/com/happypuppy/ironquay/ui/IronQuayIcons.kt")
        val iconsSrc = iconsFile.readText()
        val switchFn = iconsSrc.substringAfter("fun drawToggleSwitch(").substringBefore("fun drawCardinalAirtightDiagram(")
        assertTrue("drawToggleSwitch must draw checkmark when enabled", switchFn.contains("drawCheckmark"))
        assertTrue("drawToggleSwitch must shift thumb based on enabled state", switchFn.contains("cx + offset") && switchFn.contains("cx - offset"))

        // PAUSE / VICTORY / OVERRUN stat pills replace prose status lines.
        val modalFn = src.substringAfter("private fun renderModal(").substringBefore("private fun drawPauseStatsShapes(")
        assertFalse("PAUSE modal must not render legacy ' - PTS ' string", modalFn.contains("\" - PTS \""))
        val pauseShapesFn = src.substringAfter("private fun drawPauseStatsShapes(").substringBefore("private fun drawPauseStatsText(")
        assertTrue("PAUSE stat pills must draw wave flag", pauseShapesFn.contains("drawWaveFlag"))
        assertTrue("PAUSE stat pills must draw score star", pauseShapesFn.contains("drawStar"))

        val endShapesFn = src.substringAfter("private fun drawEndOfRunStatsShapes(").substringBefore("private fun drawEndOfRunStatsText(")
        val endTextFn = src.substringAfter("private fun drawEndOfRunStatsText(").substringBefore("private fun drawHelpLegendShapes(")
        for (glyph in listOf("drawWaveFlag", "drawStar", "drawShipBadge", "drawSapperBadge")) {
            assertTrue("End-of-run stat pills must draw $glyph", endShapesFn.contains(glyph))
        }
        for (forbidden in listOf("\"SCORE: \"", "\"BEST: \"", "\"SHIPS SUNK: \"", "\"SAPPERS: \"", "\" - WAVE \"")) {
            assertFalse("End-of-run stats must not render legacy prose $forbidden", endTextFn.contains(forbidden))
        }

        // Stateful SETTINGS contentDescriptions and modal summary descriptions.
        val layout = HarborViewportLayout()
        val controls = mutableListOf<UiControlSpec>()
        val offSettings = IronQuaySettings(
            tapPlaceWalls = false,
            reticleAiming = false,
            leftHandedDock = false,
            sfxEnabled = false,
            musicEnabled = false,
            voiceEnabled = false,
            hapticsEnabled = false,
            reducedMotion = false,
        )
        layout.collectActiveControls(HarborPhase.PAUSED, ActiveModal.SETTINGS, offSettings, controls)
        assertEquals("Wall Placement Mode: Trackpad", controls.first { it.id == UiControlId.SETTINGS_WALL_MODE }.contentDescription)
        assertEquals("Battle Aim Mode: Tap to Fire", controls.first { it.id == UiControlId.SETTINGS_AIM_MODE }.contentDescription)
        assertEquals("Dock Side: Right Hand", controls.first { it.id == UiControlId.SETTINGS_DOCK_SIDE }.contentDescription)
        assertEquals("Sound Effects: Off", controls.first { it.id == UiControlId.SETTINGS_SFX }.contentDescription)
        assertEquals("Music: Off", controls.first { it.id == UiControlId.SETTINGS_MUSIC }.contentDescription)
        assertEquals("Announcer Voice: Off", controls.first { it.id == UiControlId.SETTINGS_VOICE }.contentDescription)
        assertEquals("Haptic Feedback: Off", controls.first { it.id == UiControlId.SETTINGS_HAPTICS }.contentDescription)
        assertEquals("Reduced Motion: Off", controls.first { it.id == UiControlId.SETTINGS_REDUCED_MOTION }.contentDescription)

        val onSettings = IronQuaySettings(
            tapPlaceWalls = true,
            reticleAiming = true,
            leftHandedDock = true,
            sfxEnabled = true,
            musicEnabled = true,
            voiceEnabled = true,
            hapticsEnabled = true,
            reducedMotion = true,
        )
        layout.collectActiveControls(HarborPhase.PAUSED, ActiveModal.SETTINGS, onSettings, controls)
        assertEquals("Wall Placement Mode: Tap-Place", controls.first { it.id == UiControlId.SETTINGS_WALL_MODE }.contentDescription)
        assertEquals("Battle Aim Mode: Reticle and Fire", controls.first { it.id == UiControlId.SETTINGS_AIM_MODE }.contentDescription)
        assertEquals("Dock Side: Left Hand", controls.first { it.id == UiControlId.SETTINGS_DOCK_SIDE }.contentDescription)
        assertEquals("Sound Effects: On", controls.first { it.id == UiControlId.SETTINGS_SFX }.contentDescription)
        assertEquals("Music: On", controls.first { it.id == UiControlId.SETTINGS_MUSIC }.contentDescription)
        assertEquals("Announcer Voice: On", controls.first { it.id == UiControlId.SETTINGS_VOICE }.contentDescription)
        assertEquals("Haptic Feedback: On", controls.first { it.id == UiControlId.SETTINGS_HAPTICS }.contentDescription)
        assertEquals("Reduced Motion: On", controls.first { it.id == UiControlId.SETTINGS_REDUCED_MOTION }.contentDescription)

        assertTrue(HarborViewportLayout.helpLegendContentDescription().contains("${Tuning.ARM_SECONDS.toInt()} seconds"))
        assertTrue(
            HarborViewportLayout.endOfRunStatsContentDescription("Bay of Brass", 3, 5, 1250, 2400, 14, 3)
                .contains("Ships sunk: 14"),
        )

        // WCAG contrast for toggle switch, active row fill, and Help diagram badges.
        val switchAndBadgeTextPairs = listOf(
            "TEXT_PRIMARY on activeToggle (0x175E59)" to (IronQuayPaletteHex.TEXT_PRIMARY to 0x175E59),
            "HUD_BG on thumbOn (TEXT_PRIMARY)" to (IronQuayPaletteHex.HUD_BG to IronQuayPaletteHex.TEXT_PRIMARY),
            "HUD_BG on thumbOff (TEXT_MUTED)" to (IronQuayPaletteHex.HUD_BG to IronQuayPaletteHex.TEXT_MUTED),
            "HUD_BG on Help green badge (ACCENT_SUCCESS)" to (IronQuayPaletteHex.HUD_BG to IronQuayPaletteHex.ACCENT_SUCCESS),
            "HUD_BG on Help red badge (ACCENT_DANGER)" to (IronQuayPaletteHex.HUD_BG to IronQuayPaletteHex.ACCENT_DANGER),
        )
        for ((label, pair) in switchAndBadgeTextPairs) {
            val ratio = WcagContrast.contrastRatio(pair.first, pair.second)
            assertTrue("WCAG contrast for $label was ${"%.2f".format(ratio)}:1 (< 4.5:1)", ratio >= 4.5)
        }
        val switchUiPairs = listOf(
            "thumbOn on trackOnFill (ACTION_SUCCESS_BG)" to (IronQuayPaletteHex.TEXT_PRIMARY to IronQuayPaletteHex.ACTION_SUCCESS_BG),
            "trackOnBorder on activeToggle (0x175E59)" to (IronQuayPaletteHex.ACCENT_SUCCESS to 0x175E59),
            "trackOffBorder on CARD_ROW" to (IronQuayPaletteHex.TEXT_MUTED to IronQuayPaletteHex.CARD_ROW),
            "thumbOff on trackOffFill (HUD_BG)" to (IronQuayPaletteHex.TEXT_MUTED to IronQuayPaletteHex.HUD_BG),
        )
        for ((label, pair) in switchUiPairs) {
            val ratio = WcagContrast.contrastRatio(pair.first, pair.second)
            assertTrue("WCAG UI contrast for $label was ${"%.2f".format(ratio)}:1 (< 3.0:1)", ratio >= 3.0)
        }

        // Verify PAUSE stat pill row clears title & PAUSE_RESUME on both viewports.
        for (vp in viewports) {
            layout.recompute(
                worldW = vp.worldW,
                worldH = vp.worldH,
                safeTop = vp.safeTop,
                safeBottom = vp.safeBottom,
                safeLeft = vp.safeLeft,
                safeRight = vp.safeRight,
                modal = ActiveModal.PAUSE,
            )
            val pauseCard = layout.modalCardRectFor(ActiveModal.PAUSE)
            val resumeTop = layout.rectOf(UiControlId.PAUSE_RESUME).y + layout.rectOf(UiControlId.PAUSE_RESUME).h
            val pillBottom = pauseCard.y + pauseCard.h - 94f
            assertTrue("PAUSE stat pills must clear RESUME button on ${vp.name}", pillBottom - resumeTop >= 12f)
            assertTrue("PAUSE card must fit inside safeHeight on ${vp.name}", pauseCard.h <= layout.safeHeight - 16f + 0.01f)
        }
    }

    @Test
    fun settingsModeRowsUseSegmentedChipsModalHidesEmptyDockAndTier2ButtonsCenterGroup() {
        var dir = File(requireNotNull(System.getProperty("user.dir"))).canonicalFile
        while (dir.parentFile != null && !File(dir, "settings.gradle.kts").exists()) {
            dir = requireNotNull(dir.parentFile)
        }
        val hudSrc = File(dir, "core/src/main/kotlin/com/happypuppy/ironquay/ui/IronQuayHudAndModals.kt").readText()
        val iconsSrc = File(dir, "core/src/main/kotlin/com/happypuppy/ironquay/ui/IronQuayIcons.kt").readText()

        // (1) Segmented chips for SETTINGS mode selectors (never rendered as OFF '-' switches).
        assertTrue("IronQuayIcons must provide drawSegmentedControlTrack", iconsSrc.contains("fun drawSegmentedControlTrack("))
        val modeIdFn = hudSrc.substringAfter("private fun isSettingsModeSelectorId(").substringBefore("private fun isSettingsToggleId(")
        for (modeId in listOf("SETTINGS_WALL_MODE", "SETTINGS_AIM_MODE", "SETTINGS_DOCK_SIDE")) {
            assertTrue("isSettingsModeSelectorId must include $modeId", modeIdFn.contains(modeId))
        }
        val modalBtnFn = hudSrc.substringAfter("private fun drawModalButtonShape(").substringBefore("private fun drawSettingsModeRowText(")
        assertTrue("Mode selector rows must render drawSegmentedControlTrack", modalBtnFn.contains("if (isModeSelector)"))
        assertTrue("Boolean toggle branch must be else-if after isModeSelector", modalBtnFn.contains("} else if (modal == ActiveModal.SETTINGS && isSettingsToggleId(spec.id))"))
        assertTrue("Mode selector outer row fill must not use activeToggleFill", modalBtnFn.contains("!isModeSelector && isActiveSetting -> activeToggleFill"))
        assertTrue("Mode selector leading icon must not dim to textMuted", modalBtnFn.contains("!isModeSelector && !isActiveSetting"))

        val modeTextFn = hudSrc.substringAfter("private fun drawSettingsModeRowText(").substringBefore("private fun modalButtonLabelScale(")
        for (label in listOf("\"WALLS\"", "\"TRACKPAD\"", "\"TAP-PLACE\"", "\"AIM\"", "\"TAP-FIRE\"", "\"RETICLE\"", "\"DOCK\"", "\"RIGHT\"", "\"LEFT\"")) {
            assertTrue("drawSettingsModeRowText must include $label", modeTextFn.contains(label))
        }

        // WCAG contrast for segmented chip text and active pill border.
        val segTextPairs = listOf(
            "TEXT_PRIMARY on activeToggle (0x175E59)" to (IronQuayPaletteHex.TEXT_PRIMARY to 0x175E59),
            "TEXT_MUTED on HUD_BG" to (IronQuayPaletteHex.TEXT_MUTED to IronQuayPaletteHex.HUD_BG),
            "TEXT_PRIMARY on HUD_BG" to (IronQuayPaletteHex.TEXT_PRIMARY to IronQuayPaletteHex.HUD_BG),
        )
        for ((name, pair) in segTextPairs) {
            val ratio = WcagContrast.contrastRatio(pair.first, pair.second)
            assertTrue("WCAG text contrast for segmented chip $name was ${"%.2f".format(ratio)}:1 (< 4.5:1)", ratio >= 4.5)
        }
        val segUiPairs = listOf(
            "ACCENT_PRIMARY on HUD_BG" to (IronQuayPaletteHex.ACCENT_PRIMARY to IronQuayPaletteHex.HUD_BG),
            "ACCENT_PRIMARY on activeToggle (0x175E59)" to (IronQuayPaletteHex.ACCENT_PRIMARY to 0x175E59),
        )
        for ((name, pair) in segUiPairs) {
            val ratio = WcagContrast.contrastRatio(pair.first, pair.second)
            assertTrue("WCAG UI contrast for segmented chip $name was ${"%.2f".format(ratio)}:1 (< 3.0:1)", ratio >= 3.0)
        }

        // (2) Empty dock chrome hidden behind in-game modals and non-playing phases.
        val renderFn = hudSrc.substringAfter("fun render(").substringBefore("private fun renderTitleScreen(")
        assertTrue(
            "render() must gate renderContextualDock on activeModal == ActiveModal.NONE",
            renderFn.contains("activeModal == ActiveModal.NONE") && renderFn.contains("renderContextualDock("),
        )
        assertTrue("render() must skip dock on PAUSED", renderFn.contains("phase != HarborPhase.PAUSED"))
        assertTrue("render() must skip dock on OVERRUN", renderFn.contains("phase != HarborPhase.OVERRUN"))
        assertTrue("render() must skip dock on VICTORY", renderFn.contains("phase != HarborPhase.VICTORY"))

        // (3) Wide TIER2_ICON_LABEL modal buttons group icon and text tightly around button center.
        val renderModalFn = hudSrc.substringAfter("private fun renderModal(").substringBefore("private fun drawPauseStatsShapes(")
        assertTrue("renderModal must compute grouped icon/text X", renderModalFn.contains("computeGroupedIconAndTextX("))
        assertTrue("renderModal must pass grouped iconCx to drawModalButtonShape", renderModalFn.contains("groupIconCx"))
        assertTrue("renderModal must draw TIER2 label at groupTextCx", renderModalFn.contains("groupTextCx"))
        assertFalse("renderModal must not hardcode rect.centerX + 12f for TIER2 buttons", renderModalFn.contains("rect.centerX + 12f"))
        assertFalse("drawModalButtonShape must not hardcode iconX = rect.x + 26f", modalBtnFn.contains("val iconX = rect.x + 26f"))
    }

    @Test
    fun hotPathControlCollectionAndCannonPadListingReusePooledObjects() {
        val layout = HarborViewportLayout()
        val settings = IronQuaySettings()
        val engine = IronQuayEngine()
        engine.startMatch(mapIndex = 0)
        engine.selectHomeKeep(1)

        val firstControls = ArrayList<UiControlSpec>(16)
        val secondControls = ArrayList<UiControlSpec>(16)
        layout.collectActiveControls(HarborPhase.REPAIR, ActiveModal.NONE, settings, firstControls, engine.state)
        layout.collectActiveControls(HarborPhase.REPAIR, ActiveModal.NONE, settings, secondControls, engine.state)
        assertEquals(firstControls.size, secondControls.size)
        for (i in firstControls.indices) {
            assertTrue("collectActiveControls must reuse pooled UiControlSpec instances", firstControls[i] === secondControls[i])
        }

        val firstPads = ArrayList<GridCoord>(32)
        val secondPads = ArrayList<GridCoord>(32)
        engine.listValidCannonPads(firstPads)
        engine.listValidCannonPads(secondPads)
        assertTrue("Expected valid cannon pads in starter courtyard", firstPads.isNotEmpty())
        assertEquals(firstPads.size, secondPads.size)
        for (i in firstPads.indices) {
            assertTrue("listValidCannonPads must reuse pooled GridCoord instances", firstPads[i] === secondPads[i])
        }

        engine.listRecommendedCannonPads(firstPads)
        engine.listRecommendedCannonPads(secondPads)
        assertEquals(3, firstPads.size)
        for (i in firstPads.indices) {
            assertTrue("listRecommendedCannonPads must reuse pooled GridCoord instances", firstPads[i] === secondPads[i])
        }
    }

    @Test
    fun victoryModalAdvancesToNextHarborUntilFinalCampaignLevel() {
        val layout = HarborViewportLayout()
        val settings = IronQuaySettings()
        val controls = mutableListOf<UiControlSpec>()
        val state = HarborState()

        state.phase = HarborPhase.VICTORY
        state.mapIndex = 0
        layout.collectActiveControls(HarborPhase.VICTORY, ActiveModal.VICTORY, settings, controls, state)
        assertEquals("NEXT HARBOR", controls.first { it.id == UiControlId.VICTORY_PLAY_AGAIN }.label)

        state.mapIndex = 1
        layout.collectActiveControls(HarborPhase.VICTORY, ActiveModal.VICTORY, settings, controls, state)
        assertEquals("NEXT HARBOR", controls.first { it.id == UiControlId.VICTORY_PLAY_AGAIN }.label)

        state.mapIndex = 2
        layout.collectActiveControls(HarborPhase.VICTORY, ActiveModal.VICTORY, settings, controls, state)
        assertEquals("PLAY AGAIN", controls.first { it.id == UiControlId.VICTORY_PLAY_AGAIN }.label)
    }

    private fun edgeToEdgeGap(a: HitRect, b: HitRect): Float {
        val dx = maxOf(0f, maxOf(a.x - (b.x + b.w), b.x - (a.x + a.w)))
        val dy = maxOf(0f, maxOf(a.y - (b.y + b.h), b.y - (a.y + a.h)))
        return maxOf(dx, dy)
    }
}
