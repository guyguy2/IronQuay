package com.happypuppy.ironquay.ui

import com.happypuppy.ironquay.sim.Tuning
import kotlin.math.pow

/**
 * Pure-Kotlin UI geometry, palette hex tokens, typography scale tokens, and WCAG 2.1 contrast helper.
 *
 * Zero `android.*` or `com.badlogic.gdx.*` imports so JVM tests verify contrast and geometry directly.
 */
data class HitRect(
    var x: Float = 0f,
    var y: Float = 0f,
    var w: Float = 0f,
    var h: Float = 0f,
) {
    val centerX: Float get() = x + w * 0.5f
    val centerY: Float get() = y + h * 0.5f

    fun contains(px: Float, py: Float): Boolean =
        px >= x && px <= x + w && py >= y && py <= y + h

    fun overlaps(other: HitRect, epsilon: Float = 0.01f): Boolean =
        x < other.x + other.w - epsilon && x + w > other.x + epsilon &&
            y < other.y + other.h - epsilon && y + h > other.y + epsilon

    fun set(nx: Float, ny: Float, nw: Float, nh: Float): HitRect {
        x = nx
        y = ny
        w = nw
        h = nh
        return this
    }
}

object IronQuayPaletteHex {
    const val SKY_TOP = Tuning.SKY_TOP_HEX // 0xCBE8F2
    const val SKY_BOTTOM = Tuning.SKY_BOTTOM_HEX // 0x9ED5E8
    const val SEA_SHALLOW = Tuning.SEA_SHALLOW_HEX // 0x2DA5B8
    const val SEA_DEEP = Tuning.SEA_DEEP_HEX // 0x125B7E
    const val TURF_SAGE = Tuning.TURF_SAGE_HEX // 0xC9B27C
    const val SAND_SHORE = Tuning.SAND_SHORE_HEX // 0xE7D5A8
    const val HUD_BG = Tuning.HUD_BG_HEX // 0x10242B
    const val HUD_ELEVATED = 0x18343E
    const val HUD_PRESSED = 0x224856
    const val CARD_BG = 0x10242B
    const val CARD_ROW = 0x142D36
    const val BORDER_BRASS = Tuning.BRASS_ACCENT_HEX // 0xF0A842
    const val BORDER_SUBTLE = 0x2B515E
    const val TEXT_PRIMARY = Tuning.HUD_TEXT_HEX // 0xF8FAFC
    const val TEXT_SECONDARY = 0xCFE3EA
    const val TEXT_MUTED = 0x9BB5BE
    const val TEXT_ON_BRASS = 0x10242B
    const val TEXT_ON_LIGHT = 0x10242B
    const val PILL_CREAM = 0xF6F1E5
    const val PILL_CREAM_BORDER = Tuning.TIMBER_BEAM_HEX // 0x9F6B36
    const val ACCENT_PRIMARY = 0x4FD1C5
    const val ACCENT_AMBER = 0xF5B041
    const val ACCENT_SUCCESS = 0x34D399
    const val ACCENT_DANGER = 0xFB7185
    const val ACTION_PRIMARY_BG = 0xF0A842
    const val ACTION_SECONDARY_BG = 0x165E5A
    const val ACTION_DANGER_BG = 0x9F2A38
    const val ACTION_SUCCESS_BG = 0x1D6F52
}

object IronQuayTypography {
    const val ARCADE_FONT_SCALE_FACTOR: Float = 1.0f
    const val FALLBACK_FONT_SCALE_FACTOR: Float = 1.4f
    const val CAP_OPTICAL_OFFSET: Float = 10f

    const val HERO_TITLE: Float = 0.96f
    const val HERO_SPLASH: Float = 0.92f
    const val MODAL_TITLE: Float = 0.74f
    const val CTA_PRIMARY: Float = 0.62f
    const val CTA_SECONDARY: Float = 0.52f
    const val HUD_TIMER: Float = 0.62f
    const val HUD_RESOURCE: Float = 0.56f
    const val ROW_LABEL: Float = 0.48f
    const val CARD_TITLE: Float = 0.44f
    const val CARD_COST: Float = 0.40f
    const val BODY: Float = 0.42f
    const val BADGE: Float = 0.38f

    fun opticalYOffset(scale: Float): Float = CAP_OPTICAL_OFFSET * scale
}

object WcagContrast {
    fun relativeLuminance(rgbHex: Int): Double {
        val r = srgbChannelToLinear(((rgbHex shr 16) and 0xFF) / 255.0)
        val g = srgbChannelToLinear(((rgbHex shr 8) and 0xFF) / 255.0)
        val b = srgbChannelToLinear((rgbHex and 0xFF) / 255.0)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    fun contrastRatio(hexA: Int, hexB: Int): Double {
        val lumA = relativeLuminance(hexA)
        val lumB = relativeLuminance(hexB)
        val lighter = maxOf(lumA, lumB)
        val darker = minOf(lumA, lumB)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun srgbChannelToLinear(c: Double): Double =
        if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
}
