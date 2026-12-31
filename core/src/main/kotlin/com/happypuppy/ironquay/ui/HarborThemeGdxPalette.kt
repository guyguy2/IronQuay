package com.happypuppy.ironquay.ui

import com.badlogic.gdx.graphics.Color

/**
 * Pre-allocated libGDX [Color] mirror of [HarborVisualTheme.MEDITERRANEAN].
 *
 * All [Color] objects are allocated once at class load time so `render()` stays 100% allocation-free.
 */
class HarborThemeGdxColors(val spec: HarborVisualTheme) {
    val clearSky: Color = IronQuayUiPalette.rgb(spec.clearSkyHex)
    val seaDeep: Color = IronQuayUiPalette.rgb(spec.seaDeepHex)
    val seaMid: Color = IronQuayUiPalette.rgb(spec.seaMidHex)
    val seaShallow: Color = IronQuayUiPalette.rgb(spec.seaShallowHex)
    val seaShelfGlow: Color = IronQuayUiPalette.rgb(spec.seaShelfGlowHex, 0.56f)
    val seaFoam: Color = IronQuayUiPalette.rgb(spec.seaFoamHex, 0.74f)
    val seaCrest: Color = IronQuayUiPalette.rgb(spec.seaCrestHex, 0.36f)
    val horizonSheen: Color = IronQuayUiPalette.rgb(spec.horizonSheenHex, 0.14f)

    val landBase: Color = IronQuayUiPalette.rgb(spec.landBaseHex)
    val landAlt: Color = IronQuayUiPalette.rgb(spec.landAltHex)
    val landDetail: Color = IronQuayUiPalette.rgb(spec.landDetailHex, 0.62f)
    val shoreBase: Color = IronQuayUiPalette.rgb(spec.shoreBaseHex)
    val shoreAlt: Color = IronQuayUiPalette.rgb(spec.shoreAltHex)
    val shoreWet: Color = IronQuayUiPalette.rgb(spec.shoreWetHex, 0.68f)
    val gridLine: Color = IronQuayUiPalette.rgb(spec.gridLineHex, 0.18f)
    val frameTrim: Color = IronQuayUiPalette.rgb(spec.frameTrimHex)
    val courtyardFill: Color = IronQuayUiPalette.rgb(spec.courtyardFillHex)
    val courtyardAlt: Color = IronQuayUiPalette.rgb(spec.courtyardAltHex)
    val courtyardMortar: Color = IronQuayUiPalette.rgb(spec.courtyardMortarHex, 0.42f)
    val courtyardSealFlash: Color = IronQuayUiPalette.rgb(spec.courtyardSealFlashHex)

    val wallBody: Color = IronQuayUiPalette.rgb(spec.wallBodyHex)
    val wallHighlight: Color = IronQuayUiPalette.rgb(spec.wallHighlightHex)
    val wallDark: Color = IronQuayUiPalette.rgb(spec.wallDarkHex)
    val wallTrim: Color = IronQuayUiPalette.rgb(spec.wallTrimHex)
    val brassWallBody: Color = IronQuayUiPalette.rgb(spec.brassWallBodyHex)
    val brassWallHighlight: Color = IronQuayUiPalette.rgb(spec.brassWallHighlightHex)
    val brassWallBright: Color = IronQuayUiPalette.rgb(spec.brassWallBrightHex)
    val brassWallDark: Color = IronQuayUiPalette.rgb(spec.brassWallDarkHex)
    val keepOuterWall: Color = IronQuayUiPalette.rgb(spec.keepOuterWallHex)
    val keepParapet: Color = IronQuayUiPalette.rgb(spec.keepParapetHex)
    val keepRoofClaimed: Color = IronQuayUiPalette.rgb(spec.keepRoofClaimedHex)
    val keepRoofClaimedHi: Color = IronQuayUiPalette.rgb(spec.keepRoofClaimedHiHex)
    val keepRoofNeutral: Color = IronQuayUiPalette.rgb(spec.keepRoofNeutralHex)
    val keepRoofNeutralHi: Color = IronQuayUiPalette.rgb(spec.keepRoofNeutralHiHex)
    val keepTurretClaimed: Color = IronQuayUiPalette.rgb(spec.keepTurretClaimedHex)
    val keepPennant: Color = IronQuayUiPalette.rgb(spec.keepPennantHex)
    val cannonBase: Color = IronQuayUiPalette.rgb(spec.cannonBaseHex)
    val cannonCarriage: Color = IronQuayUiPalette.rgb(spec.cannonCarriageHex)
    val cannonBarrel: Color = IronQuayUiPalette.rgb(spec.cannonBarrelHex)
    val cannonBarrelHi: Color = IronQuayUiPalette.rgb(spec.cannonBarrelHiHex)
    val playerArcCore: Color = IronQuayUiPalette.rgb(spec.playerArcCoreHex)
    val playerArcGlow: Color = IronQuayUiPalette.rgb(spec.playerArcGlowHex)
    val enemyArcGlow: Color = IronQuayUiPalette.rgb(spec.enemyArcGlowHex)
    val padHighlight: Color = IronQuayUiPalette.rgb(spec.padHighlightHex)

    val hudBg: Color = IronQuayUiPalette.rgb(spec.hudBgHex, 0.96f)
    val hudBgSolid: Color = IronQuayUiPalette.rgb(spec.hudBgHex)
    val dockBg: Color = IronQuayUiPalette.rgb(spec.hudBgHex, 0.94f)
    val hudElevated: Color = IronQuayUiPalette.rgb(spec.hudElevatedHex)
    val hudPressed: Color = IronQuayUiPalette.rgb(spec.hudPressedHex)
    val hudCardRow: Color = IronQuayUiPalette.rgb(spec.hudCardRowHex)
    val hudBorder: Color = IronQuayUiPalette.rgb(spec.hudBorderHex)
    val hudBorderSubtle: Color = IronQuayUiPalette.rgb(spec.hudBorderSubtleHex)
    val hudAccent: Color = IronQuayUiPalette.rgb(spec.hudAccentHex)
    val hudSecondaryAccent: Color = IronQuayUiPalette.rgb(spec.hudSecondaryAccentHex)
    val hudSecondaryBg: Color = IronQuayUiPalette.rgb(spec.hudSecondaryBgHex)
    val phaseStepActiveBg: Color = IronQuayUiPalette.rgb(spec.phaseStepActiveBgHex)
    val phaseStepActiveBorder: Color = IronQuayUiPalette.rgb(spec.phaseStepActiveBorderHex)
    val phaseStepInactiveBg: Color = IronQuayUiPalette.rgb(spec.phaseStepInactiveBgHex)
    val actionPrimaryBg: Color = IronQuayUiPalette.rgb(spec.actionPrimaryBgHex)
    val textOnPrimary: Color = IronQuayUiPalette.rgb(spec.textOnPrimaryHex)
    val textPrimary: Color = IronQuayUiPalette.rgb(spec.textPrimaryHex)
    val textSecondary: Color = IronQuayUiPalette.rgb(spec.textSecondaryHex)
    val textMuted: Color = IronQuayUiPalette.rgb(spec.textMutedHex)
}

object HarborThemeGdxPalette {
    val active: HarborThemeGdxColors = HarborThemeGdxColors(HarborVisualTheme.MEDITERRANEAN)
}
