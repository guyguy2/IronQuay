package com.happypuppy.ironquay.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Zero-allocation `ShapeRenderer` vector icons for Iron Quay's 3-tier HUD, dock, and modals.
 *
 * Uses precomputed unit trig tables so zero heap allocations occur inside `render()`.
 * Never substitutes raw ASCII glyphs (`"II"`, `"?"`, `"<-"`, `"X"`) for icons.
 */
object IronQuayIcons {
    private const val DEG_TO_RAD = (PI / 180.0).toFloat()

    private val GEAR_COS = FloatArray(8) { i -> cos(i * 45.0 * PI / 180.0).toFloat() }
    private val GEAR_SIN = FloatArray(8) { i -> sin(i * 45.0 * PI / 180.0).toFloat() }

    private val STAR_COS = FloatArray(10) { i -> cos((90.0 + i * 36.0) * PI / 180.0).toFloat() }
    private val STAR_SIN = FloatArray(10) { i -> sin((90.0 + i * 36.0) * PI / 180.0).toFloat() }

    private val SALVO_COS = FloatArray(16) { i -> cos((22.5 + i * 22.5) * PI / 180.0).toFloat() }
    private val SALVO_SIN = FloatArray(16) { i -> sin((22.5 + i * 22.5) * PI / 180.0).toFloat() }

    private val WAVE_X = FloatArray(9) { i -> -8.8f + i * 2.2f }
    private val WAVE_Y = FloatArray(9) { i -> -6.8f + sin(i * (PI / 2.0)).toFloat() * 1.9f }

    fun drawPauseBars(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        val barW = 4.8f * scale
        val barH = 16.5f * scale
        val gap = 5.4f * scale
        val r = 1.6f * scale
        val by = cy - barH * 0.5f
        IronQuayUiPrimitives.drawRoundedRectFilled(shapes, cx - gap * 0.5f - barW, by, barW, barH, r, color)
        IronQuayUiPrimitives.drawRoundedRectFilled(shapes, cx + gap * 0.5f, by, barW, barH, r, color)
    }

    fun drawPlayTriangle(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        shapes.color = color
        val hh = 8.4f * scale
        val lx = cx - 5.8f * scale
        val rx = cx + 7.6f * scale
        shapes.triangle(lx, cy - hh, lx, cy + hh, rx, cy)
    }

    fun drawSpeaker(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, muted: Boolean, scale: Float = 1f) {
        shapes.color = color
        shapes.rect(cx - 8.2f * scale, cy - 3.4f * scale, 4.0f * scale, 6.8f * scale)
        drawQuad(
            shapes,
            cx - 4.4f * scale, cy - 3.4f * scale,
            cx + 0.9f * scale, cy - 7.8f * scale,
            cx + 0.9f * scale, cy + 7.8f * scale,
            cx - 4.4f * scale, cy + 3.4f * scale,
        )
        if (!muted) {
            drawArcStroke(shapes, cx + 1.5f * scale, cy, 3.0f * scale, 4.8f * scale, 48f, -48f, 8)
            drawArcStroke(shapes, cx + 1.5f * scale, cy, 6.4f * scale, 8.2f * scale, 52f, -52f, 10)
        } else {
            drawThickLine(shapes, cx + 3.4f * scale, cy - 4.0f * scale, cx + 9.4f * scale, cy + 4.0f * scale, 2.3f * scale)
            drawThickLine(shapes, cx + 3.4f * scale, cy + 4.0f * scale, cx + 9.4f * scale, cy - 4.0f * scale, 2.3f * scale)
        }
    }

    fun drawSettingsGear(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, cutout: Color, scale: Float = 1f) {
        shapes.color = color
        val innerR = 6.8f * scale
        val outerR = 11.4f * scale
        val hw = 2.2f * scale
        for (i in 0 until 8) {
            val ux = GEAR_COS[i]
            val uy = GEAR_SIN[i]
            val px = -uy * hw
            val py = ux * hw
            val x1 = cx + ux * innerR
            val y1 = cy + uy * innerR
            val x2 = cx + ux * outerR
            val y2 = cy + uy * outerR
            drawQuad(
                shapes,
                x1 - px, y1 - py,
                x1 + px, y1 + py,
                x2 + px * 0.80f, y2 + py * 0.80f,
                x2 - px * 0.80f, y2 - py * 0.80f,
            )
        }
        shapes.circle(cx, cy, 8.4f * scale, 20)
        shapes.color = cutout
        shapes.circle(cx, cy, 4.0f * scale, 16)
    }

    fun drawInfoBadge(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, cutout: Color, scale: Float = 1f) {
        shapes.color = color
        shapes.circle(cx, cy, 11.2f * scale, 22)
        shapes.color = cutout
        shapes.circle(cx, cy, 8.8f * scale, 20)
        shapes.color = color
        shapes.circle(cx, cy + 4.6f * scale, 1.75f * scale, 10)
        IronQuayUiPrimitives.drawRoundedRectFilled(
            shapes,
            cx - 1.55f * scale,
            cy - 6.0f * scale,
            3.1f * scale,
            8.0f * scale,
            1.2f * scale,
            color,
        )
    }

    fun drawHelpBadge(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, cutout: Color, scale: Float = 1f) {
        shapes.color = color
        shapes.circle(cx, cy, 11.2f * scale, 22)
        shapes.color = cutout
        shapes.circle(cx, cy, 8.8f * scale, 20)
        shapes.color = color
        drawArcStroke(shapes, cx, cy + 2.3f * scale, 2.5f * scale, 4.7f * scale, 170f, -35f, 10)
        drawThickLine(shapes, cx + 2.8f * scale, cy + 0.3f * scale, cx, cy - 2.0f * scale, 2.2f * scale)
        shapes.circle(cx, cy - 5.4f * scale, 1.65f * scale, 10)
    }

    fun drawCloseX(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        shapes.color = color
        val d = 7.4f * scale
        val t = 3.0f * scale
        drawThickLine(shapes, cx - d, cy - d, cx + d, cy + d, t)
        drawThickLine(shapes, cx - d, cy + d, cx + d, cy - d, t)
        shapes.circle(cx - d, cy - d, t * 0.5f, 8)
        shapes.circle(cx + d, cy + d, t * 0.5f, 8)
        shapes.circle(cx - d, cy + d, t * 0.5f, 8)
        shapes.circle(cx + d, cy - d, t * 0.5f, 8)
    }

    fun drawBackArrow(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        shapes.color = color
        val t = 3.0f * scale
        val lx = cx - 8.2f * scale
        val rx = cx + 8.4f * scale
        drawThickLine(shapes, lx + 1.8f * scale, cy, rx, cy, t)
        drawThickLine(shapes, lx, cy, cx - 1.0f * scale, cy + 6.8f * scale, t)
        drawThickLine(shapes, lx, cy, cx - 1.0f * scale, cy - 6.8f * scale, t)
        shapes.circle(lx, cy, t * 0.5f, 8)
        shapes.circle(rx, cy, t * 0.5f, 8)
        shapes.circle(cx - 1.0f * scale, cy + 6.8f * scale, t * 0.5f, 8)
        shapes.circle(cx - 1.0f * scale, cy - 6.8f * scale, t * 0.5f, 8)
    }

    fun drawRetryArrow(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        shapes.color = color
        drawArcStroke(shapes, cx, cy, 5.4f * scale, 8.6f * scale, 225f, -55f, 12)
        val ax = cx + 5.8f * scale
        val ay = cy + 6.8f * scale
        shapes.triangle(
            ax - 5.2f * scale, ay + 2.4f * scale,
            ax + 3.2f * scale, ay + 1.8f * scale,
            ax + 0.6f * scale, ay - 5.4f * scale,
        )
    }

    /** Clockwise 90-degree rotation arrow for polyomino dock button. */
    fun drawRotateCwArrow(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        shapes.color = color
        drawArcStroke(shapes, cx, cy, 5.2f * scale, 8.4f * scale, 150f, -125f, 14)
        val tipX = cx + 8.6f * scale
        val tipY = cy + 2.6f * scale
        shapes.triangle(
            tipX - 5.2f * scale, tipY + 1.8f * scale,
            tipX + 2.2f * scale, tipY + 1.6f * scale,
            tipX - 1.0f * scale, tipY - 5.4f * scale,
        )
    }

    /** Universal skip-next glyph (`>|`) for skipping the current repair polyomino piece. */
    fun drawSkipArrow(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        shapes.color = color
        val hh = 8.4f * scale
        shapes.triangle(cx - 8.2f * scale, cy - hh, cx - 8.2f * scale, cy + hh, cx + 3.2f * scale, cy)
        IronQuayUiPrimitives.drawRoundedRectFilled(
            shapes,
            cx + 4.4f * scale,
            cy - hh,
            3.6f * scale,
            hh * 2f,
            1.4f * scale,
            color,
        )
    }

    /** Minimal enclosed courtyard ring with pulsing tap ripple inside for the ARM dock card. */
    fun drawCourtyardTapSchematic(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        wallColor: Color,
        courtyardColor: Color,
        accentColor: Color,
        dotColor: Color,
        inkColor: Color,
        pulse: Float = 0.5f,
        scale: Float = 1f,
    ) {
        val s = scale
        val outer = 34f * s
        val wallThick = 4.6f * s
        val inner = outer - wallThick * 2f
        val p = pulse.coerceIn(0f, 1f)

        // Outer ink rim + limestone wall ring + cobalt courtyard floor.
        IronQuayUiPrimitives.drawBorderedRect(
            shapes,
            cx - outer * 0.5f, cy - outer * 0.5f,
            outer, outer,
            radius = 3.2f * s,
            fill = wallColor,
            border = inkColor,
            borderWidth = 1.6f * s,
        )
        IronQuayUiPrimitives.drawBorderedRect(
            shapes,
            cx - inner * 0.5f, cy - inner * 0.5f,
            inner, inner,
            radius = 1.6f * s,
            fill = courtyardColor,
            border = inkColor,
            borderWidth = 1.1f * s,
        )
        // Corner bastion merlons so the square reads unmistakably as a walled courtyard.
        val merlon = 5.4f * s
        val ox = outer * 0.5f - merlon * 0.6f
        val oy = outer * 0.5f - merlon * 0.6f
        IronQuayUiPrimitives.drawBorderedRect(shapes, cx - ox - merlon * 0.5f, cy + oy - merlon * 0.5f, merlon, merlon, 1.0f * s, wallColor, inkColor, 1.0f * s)
        IronQuayUiPrimitives.drawBorderedRect(shapes, cx + ox - merlon * 0.5f, cy + oy - merlon * 0.5f, merlon, merlon, 1.0f * s, wallColor, inkColor, 1.0f * s)
        IronQuayUiPrimitives.drawBorderedRect(shapes, cx - ox - merlon * 0.5f, cy - oy - merlon * 0.5f, merlon, merlon, 1.0f * s, wallColor, inkColor, 1.0f * s)
        IronQuayUiPrimitives.drawBorderedRect(shapes, cx + ox - merlon * 0.5f, cy - oy - merlon * 0.5f, merlon, merlon, 1.0f * s, wallColor, inkColor, 1.0f * s)

        // Pulsing tap ripple + crisp center placement dot inside courtyard.
        val ringOuter = (7.2f + p * 3.0f) * s
        val ringInner = ringOuter - 1.9f * s
        shapes.color = accentColor
        shapes.circle(cx, cy, ringOuter, 20)
        shapes.color = courtyardColor
        shapes.circle(cx, cy, ringInner, 18)
        shapes.color = dotColor
        shapes.circle(cx, cy, 3.3f * s, 12)
    }

    /** Concentric tap-ripple glyph indicating Tap-to-Fire aim mode in the BATTLE dock card. */
    fun drawTapRipple(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        ringColor: Color,
        dotColor: Color,
        cutoutColor: Color,
        pulse: Float = 0.5f,
        scale: Float = 1f,
    ) {
        val s = scale
        val p = pulse.coerceIn(0f, 1f)
        val outerR = (10.4f + p * 3.2f) * s
        val midR = (6.4f + p * 1.4f) * s

        shapes.color = ringColor
        shapes.circle(cx, cy, outerR, 22)
        shapes.color = cutoutColor
        shapes.circle(cx, cy, outerR - 1.8f * s, 20)

        shapes.color = ringColor
        shapes.circle(cx, cy, midR, 18)
        shapes.color = cutoutColor
        shapes.circle(cx, cy, midR - 1.7f * s, 16)

        shapes.color = dotColor
        shapes.circle(cx, cy, 3.1f * s, 12)
    }

    /** Reticle framed by four outward drag nubs indicating Drag-Reticle + Fire aim mode. */
    fun drawDragReticle(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        cutoutColor: Color,
        arrowColor: Color,
        scale: Float = 1f,
    ) {
        val s = scale
        drawCrosshair(shapes, cx, cy, color, cutoutColor, scale = s * 0.88f)
        shapes.color = arrowColor
        val d = 11.4f * s
        val tip = 15.2f * s
        val hw = 3.2f * s
        shapes.triangle(cx - hw, cy + d, cx + hw, cy + d, cx, cy + tip)
        shapes.triangle(cx - hw, cy - d, cx + hw, cy - d, cx, cy - tip)
        shapes.triangle(cx + d, cy - hw, cx + d, cy + hw, cx + tip, cy)
        shapes.triangle(cx - d, cy - hw, cx - d, cy + hw, cx - tip, cy)
    }

    /** Concentric pulsing target ring with 4 cardinal ticks framing the SELECT_KEEP castle icon. */
    fun drawTargetRing(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        ringColor: Color,
        cutoutColor: Color,
        pulse: Float = 0.5f,
        scale: Float = 1f,
    ) {
        val s = scale
        val p = pulse.coerceIn(0f, 1f)
        val outerR = (25.5f + p * 4.5f) * s
        val innerR = 20.5f * s
        val tickW = 3.0f * s
        val tickLen = 6.2f * s

        shapes.color = ringColor
        shapes.circle(cx, cy, outerR, 28)
        shapes.color = cutoutColor
        shapes.circle(cx, cy, outerR - 2.6f * s, 26)

        shapes.color = ringColor
        shapes.circle(cx, cy, innerR, 24)
        shapes.color = cutoutColor
        shapes.circle(cx, cy, innerR - 1.8f * s, 22)

        shapes.color = ringColor
        shapes.rect(cx - tickW * 0.5f, cy + outerR - tickLen * 0.55f, tickW, tickLen)
        shapes.rect(cx - tickW * 0.5f, cy - outerR - tickLen * 0.45f, tickW, tickLen)
        shapes.rect(cx + outerR - tickLen * 0.55f, cy - tickW * 0.5f, tickLen, tickW)
        shapes.rect(cx - outerR - tickLen * 0.45f, cy - tickW * 0.5f, tickLen, tickW)
    }

    /** Compact armored brass wall-block badge for earned 2-HP Brass Wall status in REPAIR dock. */
    fun drawBrassWallBadge(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        wallColor: Color,
        highlightColor: Color,
        rivetColor: Color,
        inkColor: Color,
        scale: Float = 1f,
    ) {
        val s = scale
        val w = 24f * s
        val h = 18f * s
        IronQuayUiPrimitives.drawBorderedRect(
            shapes, cx - w * 0.5f, cy - h * 0.5f, w, h,
            radius = 2.4f * s,
            fill = wallColor,
            border = inkColor,
            borderWidth = 1.6f * s,
        )
        shapes.color = highlightColor
        shapes.rect(cx - w * 0.5f + 2f * s, cy + h * 0.5f - 5.2f * s, w - 4f * s, 3.2f * s)
        shapes.color = inkColor
        shapes.rect(cx - w * 0.5f, cy - 0.8f * s, w, 1.5f * s)
        shapes.rect(cx - 0.8f * s, cy - h * 0.5f, 1.6f * s, h * 0.5f)
        shapes.color = rivetColor
        val rx = w * 0.5f - 3.6f * s
        val ry = h * 0.5f - 3.6f * s
        shapes.circle(cx - rx, cy - ry, 1.2f * s, 6)
        shapes.circle(cx + rx, cy - ry, 1.2f * s, 6)
    }

    /** L-shaped riveted wall stamp glyph for Place button. */
    fun drawStampWall(shapes: ShapeRenderer, cx: Float, cy: Float, fill: Color, outline: Color, scale: Float = 1f) {
        val u = 6.2f * scale
        val r = 1.2f * scale
        IronQuayUiPrimitives.drawBorderedRect(shapes, cx - u * 1.1f, cy - u * 1.1f, u * 1.1f, u * 2.2f, r, fill, outline, 1.2f * scale)
        IronQuayUiPrimitives.drawBorderedRect(shapes, cx - u * 1.1f, cy - u * 1.1f, u * 2.2f, u * 1.1f, r, fill, outline, 1.2f * scale)
    }

    /** Top-down naval artillery cannon with wheeled carriage, tapered barrel, and flared muzzle. */
    fun drawCannonTopDown(shapes: ShapeRenderer, cx: Float, cy: Float, brassColor: Color, inkColor: Color, scale: Float = 1f) {
        val s = scale
        // Subtle ink outline behind the carriage wheels and barrel for crisp figure-ground pop.
        IronQuayUiPrimitives.drawRoundedRectFilled(shapes, cx - 7.4f * s, cy - 8.6f * s, 9.4f * s, 17.2f * s, 2.0f * s, inkColor)
        shapes.color = inkColor
        shapes.circle(cx - 8.4f * s, cy, 3.1f * s, 10)
        drawQuad(
            shapes,
            cx - 6.8f * s, cy - 5.2f * s,
            cx + 7.4f * s, cy - 3.7f * s,
            cx + 7.4f * s, cy + 3.7f * s,
            cx - 6.8f * s, cy + 5.2f * s,
        )
        IronQuayUiPrimitives.drawRoundedRectFilled(shapes, cx + 6.0f * s, cy - 4.7f * s, 4.8f * s, 9.4f * s, 1.3f * s, inkColor)

        // Top and bottom carriage wheels flanking the barrel.
        IronQuayUiPrimitives.drawRoundedRectFilled(shapes, cx - 6.4f * s, cy - 7.7f * s, 7.6f * s, 3.1f * s, 1.1f * s, brassColor)
        IronQuayUiPrimitives.drawRoundedRectFilled(shapes, cx - 6.4f * s, cy + 4.6f * s, 7.6f * s, 3.1f * s, 1.1f * s, brassColor)
        // Rear cascabel knob.
        shapes.color = brassColor
        shapes.circle(cx - 8.4f * s, cy, 2.2f * s, 10)
        // Tapered artillery barrel + flared muzzle collar.
        drawQuad(
            shapes,
            cx - 6.8f * s, cy - 4.1f * s,
            cx + 6.8f * s, cy - 2.6f * s,
            cx + 6.8f * s, cy + 2.6f * s,
            cx - 6.8f * s, cy + 4.1f * s,
        )
        IronQuayUiPrimitives.drawRoundedRectFilled(shapes, cx + 6.6f * s, cy - 3.8f * s, 3.4f * s, 7.6f * s, 1.0f * s, brassColor)
        // Subtle breech band separator.
        shapes.color = inkColor
        shapes.rect(cx - 3.2f * s, cy - 3.6f * s, 1.3f * s, 7.2f * s)
    }

    /** Crenelated castle keep glyph. */
    fun drawCastleKeep(shapes: ShapeRenderer, cx: Float, cy: Float, wallColor: Color, roofColor: Color, inkColor: Color, scale: Float = 1f) {
        val s = 15.6f * scale
        IronQuayUiPrimitives.drawBorderedRect(shapes, cx - s * 0.5f, cy - s * 0.5f, s, s, 2.0f * scale, wallColor, inkColor, 1.5f * scale)
        val inner = 8.4f * scale
        IronQuayUiPrimitives.drawRoundedRectFilled(shapes, cx - inner * 0.5f, cy - inner * 0.5f, inner, inner, 1.5f * scale, roofColor)
        val c = 3.6f * scale
        shapes.color = inkColor
        shapes.rect(cx - s * 0.5f, cy + s * 0.5f - c, c, c)
        shapes.rect(cx + s * 0.5f - c, cy + s * 0.5f - c, c, c)
        shapes.rect(cx - s * 0.5f, cy - s * 0.5f, c, c)
        shapes.rect(cx + s * 0.5f - c, cy - s * 0.5f, c, c)
    }

    /** 45-degree extruded 3D isometric limestone bastion cube & pitched roof tower emblem. */
    fun drawIsoBastionCube(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        topColor: Color,
        leftFaceColor: Color,
        rightFaceColor: Color,
        roofColor: Color,
        pennantColor: Color,
        inkColor: Color,
        scale: Float = 1f,
    ) {
        val hw = 10.6f * scale
        val hh = 4.6f * scale
        val h = 11.2f * scale
        val baseY = cy - 9.2f * scale
        val topY = baseY + h

        shapes.color = inkColor
        drawQuad(
            shapes,
            cx - hw - 1.2f * scale, baseY + hh,
            cx, baseY - 1.4f * scale,
            cx + hw + 1.2f * scale, baseY + hh,
            cx, topY + hh * 2f + 1.2f * scale,
        )
        shapes.color = leftFaceColor
        drawQuad(shapes, cx - hw, baseY + hh, cx, baseY, cx, topY, cx - hw, topY + hh)
        shapes.color = rightFaceColor
        drawQuad(shapes, cx, baseY, cx + hw, baseY + hh, cx + hw, topY + hh, cx, topY)
        shapes.color = topColor
        drawQuad(shapes, cx, topY, cx + hw, topY + hh, cx, topY + hh * 2f, cx - hw, topY + hh)

        val rh = 5.4f * scale
        val rw = 6.2f * scale
        val rBaseY = topY + hh
        shapes.color = roofColor
        shapes.triangle(cx - rw, rBaseY, cx, rBaseY - hh * 0.58f, cx, rBaseY + rh)
        shapes.color = inkColor
        shapes.triangle(cx, rBaseY - hh * 0.58f, cx + rw, rBaseY, cx, rBaseY + rh)

        shapes.color = inkColor
        shapes.rect(cx - 0.7f * scale, rBaseY + rh - 0.5f * scale, 1.4f * scale, 5.4f * scale)
        shapes.color = pennantColor
        shapes.triangle(
            cx + 0.6f * scale, rBaseY + rh + 4.8f * scale,
            cx + 0.6f * scale, rBaseY + rh + 1.2f * scale,
            cx + 6.4f * scale, rBaseY + rh + 3.0f * scale,
        )
    }

    /** Compact right chevron `>` for `ARM > BATTLE > REPAIR` phase progression strip. */
    fun drawChevronRight(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        shapes.color = color
        val t = 2.0f * scale
        drawThickLine(shapes, cx - 2.6f * scale, cy + 4.2f * scale, cx + 2.6f * scale, cy, t)
        drawThickLine(shapes, cx - 2.6f * scale, cy - 4.2f * scale, cx + 2.6f * scale, cy, t)
    }

    fun drawCheckmark(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, scale: Float = 1f) {
        shapes.color = color
        val t = 2.8f * scale
        val x0 = cx - 6.2f * scale
        val y0 = cy - 0.5f * scale
        val x1 = cx - 1.6f * scale
        val y1 = cy - 5.0f * scale
        val x2 = cx + 6.6f * scale
        val y2 = cy + 4.8f * scale
        drawThickLine(shapes, x0, y0, x1, y1, t)
        drawThickLine(shapes, x1, y1, x2, y2, t)
        shapes.circle(x0, y0, t * 0.5f, 8)
        shapes.circle(x1, y1, t * 0.5f, 8)
        shapes.circle(x2, y2, t * 0.5f, 8)
    }

    fun drawCrosshair(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, cutout: Color, scale: Float = 1f) {
        shapes.color = color
        shapes.circle(cx, cy, 7.6f * scale, 18)
        shapes.color = cutout
        shapes.circle(cx, cy, 5.2f * scale, 16)
        shapes.color = color
        val t = 2.2f * scale
        shapes.rect(cx - t * 0.5f, cy + 3.8f * scale, t, 6.2f * scale)
        shapes.rect(cx - t * 0.5f, cy - 10.0f * scale, t, 6.2f * scale)
        shapes.rect(cx + 3.8f * scale, cy - t * 0.5f, 6.2f * scale, t)
        shapes.rect(cx - 10.0f * scale, cy - t * 0.5f, 6.2f * scale, t)
        shapes.circle(cx, cy, 2.0f * scale, 10)
    }

    fun drawStar(shapes: ShapeRenderer, cx: Float, cy: Float, color: Color, cutout: Color? = null, scale: Float = 1f) {
        val rOut = 10.8f * scale
        val rIn = 4.6f * scale
        shapes.color = color
        drawStarShape(shapes, cx, cy, rOut, rIn)
        if (cutout != null) {
            shapes.color = cutout
            drawStarShape(shapes, cx, cy, rOut * 0.62f, rIn * 0.56f)
        }
    }

    /** Bursting artillery shell / salvo blast glyph for `BATTLE` phase indicator. */
    fun drawBattleSalvo(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        burstColor: Color,
        coreColor: Color,
        cutoutColor: Color,
        scale: Float = 1f,
    ) {
        val rLong = 10.8f * scale
        val rMid = 8.4f * scale
        val rIn = 4.6f * scale
        shapes.color = burstColor
        for (i in 0 until 16) {
            val next = (i + 1) % 16
            val r1 = when {
                i % 4 == 0 -> rLong
                i % 2 == 0 -> rMid
                else -> rIn
            }
            val r2 = when {
                next % 4 == 0 -> rLong
                next % 2 == 0 -> rMid
                else -> rIn
            }
            shapes.triangle(
                cx, cy,
                cx + SALVO_COS[i] * r1, cy + SALVO_SIN[i] * r1,
                cx + SALVO_COS[next] * r2, cy + SALVO_SIN[next] * r2,
            )
        }
        shapes.color = cutoutColor
        shapes.circle(cx, cy, 4.3f * scale, 14)
        shapes.color = coreColor
        shapes.circle(cx, cy, 2.5f * scale, 12)
    }

    /** Running-bond brick wall overlaid with a masonry trowel for `REPAIR` phase indicator. */
    fun drawWallRepair(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        wallColor: Color,
        toolColor: Color,
        inkColor: Color,
        scale: Float = 1f,
    ) {
        val s = scale
        // Dark mortar backing behind the 3-course brick wall.
        IronQuayUiPrimitives.drawRoundedRectFilled(shapes, cx - 10.4f * s, cy - 8.2f * s, 16.0f * s, 12.6f * s, 1.4f * s, inkColor)
        shapes.color = wallColor
        // Bottom course: 2 bricks.
        shapes.rect(cx - 9.4f * s, cy - 7.2f * s, 6.5f * s, 2.9f * s)
        shapes.rect(cx - 1.9f * s, cy - 7.2f * s, 6.5f * s, 2.9f * s)
        // Middle course: offset running bond.
        shapes.rect(cx - 9.4f * s, cy - 3.3f * s, 3.0f * s, 2.9f * s)
        shapes.rect(cx - 5.4f * s, cy - 3.3f * s, 6.5f * s, 2.9f * s)
        shapes.rect(cx + 2.1f * s, cy - 3.3f * s, 2.5f * s, 2.9f * s)
        // Top course: 2 bricks.
        shapes.rect(cx - 9.4f * s, cy + 0.6f * s, 6.5f * s, 2.9f * s)
        shapes.rect(cx - 1.9f * s, cy + 0.6f * s, 6.5f * s, 2.9f * s)

        // Bold diagonal masonry trowel in upper-right quadrant with ink halo.
        shapes.color = inkColor
        drawThickLine(shapes, cx - 1.8f * s, cy - 3.2f * s, cx + 2.6f * s, cy + 1.2f * s, 4.4f * s)
        drawQuad(
            shapes,
            cx + 0.4f * s, cy + 2.0f * s,
            cx + 4.4f * s, cy - 2.0f * s,
            cx + 10.6f * s, cy + 8.6f * s,
            cx + 1.8f * s, cy + 3.4f * s,
        )
        shapes.color = toolColor
        drawThickLine(shapes, cx - 1.4f * s, cy - 2.8f * s, cx + 2.6f * s, cy + 1.2f * s, 2.4f * s)
        shapes.triangle(
            cx + 1.6f * s, cy + 2.2f * s,
            cx + 4.4f * s, cy - 0.6f * s,
            cx + 9.4f * s, cy + 7.6f * s,
        )
        shapes.triangle(
            cx + 1.6f * s, cy + 2.2f * s,
            cx + 9.4f * s, cy + 7.6f * s,
            cx + 2.6f * s, cy + 3.2f * s,
        )
    }

    /** Clean stopwatch dial glyph for phase countdown timer. */
    fun drawClock(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        cutout: Color,
        scale: Float = 1f,
    ) {
        val s = scale
        val bodyY = cy - 0.9f * s
        shapes.color = color
        // Top crown stem and button.
        shapes.rect(cx - 1.3f * s, bodyY + 8.2f * s, 2.6f * s, 2.0f * s)
        IronQuayUiPrimitives.drawRoundedRectFilled(shapes, cx - 2.9f * s, bodyY + 9.5f * s, 5.8f * s, 2.2f * s, 1.0f * s, color)
        // Outer rim + inner dial cutout.
        shapes.circle(cx, bodyY, 9.2f * s, 22)
        shapes.color = cutout
        shapes.circle(cx, bodyY, 6.7f * s, 20)
        // 4 cardinal ticks + hands (12 and ~2 o'clock) + pivot.
        shapes.color = color
        shapes.rect(cx - 0.7f * s, bodyY + 4.9f * s, 1.4f * s, 1.6f * s)
        shapes.rect(cx - 0.7f * s, bodyY - 6.5f * s, 1.4f * s, 1.6f * s)
        shapes.rect(cx + 4.9f * s, bodyY - 0.7f * s, 1.6f * s, 1.4f * s)
        shapes.rect(cx - 6.5f * s, bodyY - 0.7f * s, 1.6f * s, 1.4f * s)
        drawThickLine(shapes, cx, bodyY, cx, bodyY + 4.4f * s, 2.0f * s)
        drawThickLine(shapes, cx, bodyY, cx + 3.6f * s, bodyY + 1.9f * s, 2.0f * s)
        shapes.circle(cx, bodyY, 1.5f * s, 8)
    }

    /** Naval pennant above a sinusoidal wave crest for the Wave counter pill. */
    fun drawWaveFlag(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        poleColor: Color,
        flagColor: Color,
        waveColor: Color,
        scale: Float = 1f,
    ) {
        val s = scale
        val mastX = cx - 6.4f * s
        // Billowing naval pennant.
        shapes.color = flagColor
        shapes.triangle(
            mastX + 0.8f * s, cy + 8.6f * s,
            mastX + 0.8f * s, cy + 0.4f * s,
            cx + 8.8f * s, cy + 4.5f * s,
        )
        // Vertical mast and finial.
        shapes.color = poleColor
        shapes.rect(mastX - 1.1f * s, cy - 4.4f * s, 2.2f * s, 13.6f * s)
        shapes.circle(mastX, cy + 9.4f * s, 1.6f * s, 8)
        // Ocean wave crest along the base (precomputed table, zero trig calls).
        shapes.color = waveColor
        val thick = 2.3f * s
        for (i in 0 until WAVE_X.size - 1) {
            val x0 = cx + WAVE_X[i] * s
            val y0 = cy + WAVE_Y[i] * s
            val x1 = cx + WAVE_X[i + 1] * s
            val y1 = cy + WAVE_Y[i + 1] * s
            drawThickLine(shapes, x0, y0, x1, y1, thick)
        }
        shapes.circle(cx + WAVE_X[0] * s, cy + WAVE_Y[0] * s, thick * 0.5f, 6)
        shapes.circle(cx + WAVE_X[WAVE_X.lastIndex] * s, cy + WAVE_Y[WAVE_Y.lastIndex] * s, thick * 0.5f, 6)
    }

    /** Minimal side-profile naval hull + sail badge for dock and modal reuse. */
    fun drawShipBadge(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        hullColor: Color,
        sailColor: Color,
        inkColor: Color,
        scale: Float = 1f,
    ) {
        val s = scale
        // Mast and ink backing behind hull/sails.
        shapes.color = inkColor
        shapes.rect(cx - 1.4f * s, cy - 2.0f * s, 2.4f * s, 11.4f * s)
        drawQuad(
            shapes,
            cx - 10.6f * s, cy - 1.2f * s,
            cx + 11.0f * s, cy + 0.0f * s,
            cx + 7.4f * s, cy - 7.8f * s,
            cx - 8.2f * s, cy - 7.8f * s,
        )
        // Hull silhouette.
        shapes.color = hullColor
        drawQuad(
            shapes,
            cx - 9.0f * s, cy - 2.3f * s,
            cx + 9.4f * s, cy - 1.2f * s,
            cx + 6.4f * s, cy - 6.6f * s,
            cx - 7.0f * s, cy - 6.6f * s,
        )
        // Mainsail and forward jib sail.
        shapes.color = sailColor
        shapes.triangle(
            cx - 1.2f * s, cy + 8.8f * s,
            cx - 1.2f * s, cy - 0.2f * s,
            cx - 7.8f * s, cy + 0.8f * s,
        )
        shapes.triangle(
            cx + 0.8f * s, cy + 7.6f * s,
            cx + 0.8f * s, cy + 0.0f * s,
            cx + 7.6f * s, cy + 0.6f * s,
        )
    }

    /** Minimal Shore Sapper badge matching the in-world corsair sapper silhouette. */
    fun drawSapperBadge(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        bodyColor: Color,
        packColor: Color,
        sparkColor: Color,
        inkColor: Color,
        scale: Float = 1f,
    ) {
        val s = scale
        // Round ink-rimmed sapper torso/head.
        shapes.color = inkColor
        shapes.circle(cx - 0.8f * s, cy - 3.0f * s, 6.4f * s, 14)
        shapes.color = bodyColor
        shapes.circle(cx - 0.8f * s, cy - 3.0f * s, 5.0f * s, 14)
        // Banded timber powder pack.
        IronQuayUiPrimitives.drawBorderedRect(
            shapes,
            cx - 5.2f * s, cy + 0.6f * s,
            8.8f * s, 5.8f * s,
            1.2f * s, packColor, inkColor, 1.3f * s,
        )
        shapes.color = inkColor
        shapes.rect(cx - 5.2f * s, cy + 3.0f * s, 8.8f * s, 1.3f * s)
        // Lit fuse line + glowing spark.
        drawThickLine(shapes, cx + 3.2f * s, cy + 4.8f * s, cx + 6.0f * s, cy + 7.6f * s, 1.8f * s)
        shapes.color = sparkColor
        shapes.circle(cx + 6.2f * s, cy + 7.8f * s, 3.0f * s, 10)
    }

    /** Beamed double eighth-note glyph for the Music settings toggle. */
    fun drawMusicNote(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        muted: Boolean = false,
        scale: Float = 1f,
    ) {
        val s = scale
        shapes.color = color
        // Left and right stems.
        shapes.rect(cx - 3.1f * s, cy - 5.2f * s, 2.2f * s, 13.0f * s)
        shapes.rect(cx + 5.7f * s, cy - 3.2f * s, 2.2f * s, 13.2f * s)
        // Slanted top beam joining both stems.
        drawQuad(
            shapes,
            cx - 3.1f * s, cy + 7.8f * s,
            cx + 7.9f * s, cy + 10.0f * s,
            cx + 7.9f * s, cy + 6.6f * s,
            cx - 3.1f * s, cy + 4.4f * s,
        )
        // Noteheads.
        shapes.circle(cx - 4.7f * s, cy - 5.8f * s, 3.4f * s, 12)
        shapes.circle(cx + 4.1f * s, cy - 3.8f * s, 3.4f * s, 12)
        if (muted) {
            drawThickLine(shapes, cx - 8.4f * s, cy - 8.4f * s, cx + 8.6f * s, cy + 8.6f * s, 2.4f * s)
        }
    }

    /** Studio announcer microphone glyph for the Voice settings toggle. */
    fun drawVoiceWave(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        muted: Boolean = false,
        scale: Float = 1f,
    ) {
        val s = scale
        // Mic capsule body.
        IronQuayUiPrimitives.drawRoundedRectFilled(
            shapes,
            cx - 3.6f * s, cy - 1.4f * s,
            7.2f * s, 10.6f * s,
            3.6f * s, color,
        )
        // U-cradle arc + vertical stand + horizontal base.
        shapes.color = color
        drawArcStroke(shapes, cx, cy + 0.6f * s, 4.9f * s, 6.9f * s, 180f, 360f, 12)
        shapes.rect(cx - 1.1f * s, cy - 8.8f * s, 2.2f * s, 3.4f * s)
        IronQuayUiPrimitives.drawRoundedRectFilled(shapes, cx - 4.6f * s, cy - 9.6f * s, 9.2f * s, 2.2f * s, 1.0f * s, color)
        if (muted) {
            drawThickLine(shapes, cx - 8.2f * s, cy - 7.8f * s, cx + 8.2f * s, cy + 8.2f * s, 2.4f * s)
        }
    }

    /** Handheld device flanked by vibration wave arcs for the Haptics settings toggle. */
    fun drawHapticsPulse(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        cutout: Color,
        muted: Boolean = false,
        scale: Float = 1f,
    ) {
        val s = scale
        IronQuayUiPrimitives.drawRoundedRectFilled(shapes, cx - 4.8f * s, cy - 8.6f * s, 9.6f * s, 17.2f * s, 2.2f * s, color)
        IronQuayUiPrimitives.drawRoundedRectFilled(shapes, cx - 3.0f * s, cy - 5.4f * s, 6.0f * s, 11.2f * s, 1.0f * s, cutout)
        shapes.color = color
        shapes.circle(cx, cy - 6.9f * s, 1.0f * s, 6)
        if (!muted) {
            drawArcStroke(shapes, cx - 5.2f * s, cy, 2.4f * s, 4.2f * s, 130f, 230f, 8)
            drawArcStroke(shapes, cx - 5.2f * s, cy, 5.2f * s, 6.9f * s, 128f, 232f, 8)
            drawArcStroke(shapes, cx + 5.2f * s, cy, 2.4f * s, 4.2f * s, -50f, 50f, 8)
            drawArcStroke(shapes, cx + 5.2f * s, cy, 5.2f * s, 6.9f * s, -52f, 52f, 8)
        } else {
            drawThickLine(shapes, cx - 8.6f * s, cy - 7.8f * s, cx + 8.6f * s, cy + 7.8f * s, 2.4f * s)
        }
    }

    /** Trailing motion orbs (or calm steady orb when reduced) for the Reduced Motion toggle. */
    fun drawReducedMotion(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        color: Color,
        cutout: Color,
        reduced: Boolean = false,
        scale: Float = 1f,
    ) {
        val s = scale
        if (reduced) {
            // Calm steady target orb flanked by grounded bars.
            shapes.color = color
            shapes.circle(cx, cy, 6.4f * s, 18)
            shapes.color = cutout
            shapes.circle(cx, cy, 3.8f * s, 14)
            shapes.color = color
            IronQuayUiPrimitives.drawRoundedRectFilled(shapes, cx - 9.8f * s, cy - 1.2f * s, 4.2f * s, 2.4f * s, 1.1f * s, color)
            IronQuayUiPrimitives.drawRoundedRectFilled(shapes, cx + 5.6f * s, cy - 1.2f * s, 4.2f * s, 2.4f * s, 1.1f * s, color)
        } else {
            // Dynamic three-orb motion trail indicating active animation.
            shapes.color = color
            shapes.circle(cx - 7.4f * s, cy, 2.4f * s, 10)
            shapes.circle(cx - 1.8f * s, cy, 4.0f * s, 14)
            shapes.circle(cx + 5.2f * s, cy, 5.6f * s, 18)
            shapes.color = cutout
            shapes.circle(cx + 5.2f * s, cy, 2.2f * s, 10)
        }
    }

    /** Landscape frame showing the highlighted contextual dock on the left or right side. */
    fun drawDockSideIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        frameColor: Color,
        dockColor: Color,
        cutoutColor: Color,
        leftHanded: Boolean,
        scale: Float = 1f,
    ) {
        val s = scale
        val fw = 20.8f * s
        val fh = 14.4f * s
        IronQuayUiPrimitives.drawBorderedRect(
            shapes,
            cx - fw * 0.5f, cy - fh * 0.5f,
            fw, fh,
            radius = 2.0f * s,
            fill = cutoutColor,
            border = frameColor,
            borderWidth = 1.7f * s,
        )
        val dockW = 5.8f * s
        val dockX = if (leftHanded) cx - fw * 0.5f + 1.6f * s else cx + fw * 0.5f - dockW - 1.6f * s
        IronQuayUiPrimitives.drawRoundedRectFilled(
            shapes,
            dockX,
            cy - fh * 0.5f + 1.6f * s,
            dockW,
            fh - 3.2f * s,
            1.1f * s,
            dockColor,
        )
    }

    /** Wall placement mode glyph distinguishing Tap-Place (stamp L-wall) from Trackpad (glide pad). */
    fun drawWallModeIcon(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        wallColor: Color,
        accentColor: Color,
        inkColor: Color,
        tapPlace: Boolean,
        scale: Float = 1f,
    ) {
        val s = scale
        drawStampWall(shapes, cx - (if (tapPlace) 0f else 1.8f * s), cy, wallColor, inkColor, scale = s * 0.92f)
        if (tapPlace) {
            shapes.color = accentColor
            shapes.circle(cx + 4.4f * s, cy + 4.4f * s, 3.2f * s, 10)
        } else {
            // Subtle directional glide caret beside the wall stamp indicating trackpad steering.
            shapes.color = accentColor
            val ax = cx + 6.4f * s
            val ay = cy + 3.8f * s
            shapes.triangle(ax - 1.4f * s, ay + 3.2f * s, ax - 1.4f * s, ay - 3.2f * s, ax + 3.4f * s, ay)
            shapes.triangle(ax - 4.4f * s, ay - 1.2f * s, ax + 0.4f * s, ay - 1.2f * s, ax - 2.0f * s, ay - 5.2f * s)
        }
    }

    /**
     * Accessible pill toggle switch using BOTH thumb position (left=OFF, right=ON) AND an inner
     * glyph (dash=OFF, checkmark=ON) so state never relies on color alone.
     */
    fun drawToggleSwitch(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        enabled: Boolean,
        trackOnFill: Color,
        trackOnBorder: Color,
        trackOffFill: Color,
        trackOffBorder: Color,
        thumbOn: Color,
        thumbOff: Color,
        glyphColor: Color,
        scale: Float = 1f,
    ) {
        val s = scale
        val trackW = 44f * s
        val trackH = 24f * s
        val r = trackH * 0.5f
        val fill = if (enabled) trackOnFill else trackOffFill
        val border = if (enabled) trackOnBorder else trackOffBorder
        IronQuayUiPrimitives.drawBorderedRect(
            shapes,
            cx - trackW * 0.5f,
            cy - trackH * 0.5f,
            trackW,
            trackH,
            radius = r,
            fill = fill,
            border = border,
            borderWidth = 1.8f * s,
        )

        val thumbR = 9.0f * s
        val offset = trackW * 0.5f - thumbR - 3.0f * s
        val thumbX = if (enabled) cx + offset else cx - offset
        shapes.color = if (enabled) thumbOn else thumbOff
        shapes.circle(thumbX, cy, thumbR, 18)

        if (enabled) {
            drawCheckmark(shapes, thumbX + 0.2f * s, cy, glyphColor, scale = 0.66f * s)
        } else {
            IronQuayUiPrimitives.drawRoundedRectFilled(
                shapes,
                thumbX - 4.4f * s,
                cy - 1.2f * s,
                8.8f * s,
                2.4f * s,
                1.1f * s,
                glyphColor,
            )
        }
    }

    /**
     * Two-option segmented pill selector for binary mode choices where neither option is "OFF".
     * Highlights the active half with a raised bordered pill cap so selection never relies on
     * color alone and the default mode never reads as disabled.
     */
    fun drawSegmentedControlTrack(
        shapes: ShapeRenderer,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        rightSelected: Boolean,
        trackFill: Color,
        trackBorder: Color,
        activeFill: Color,
        activeBorder: Color,
        pad: Float = 3f,
        segGap: Float = 2f,
    ) {
        val outerBorderW = 1.5f
        IronQuayUiPrimitives.drawBorderedRect(
            shapes,
            x + outerBorderW,
            y + outerBorderW,
            w - outerBorderW * 2f,
            h - outerBorderW * 2f,
            radius = 7f,
            fill = trackFill,
            border = trackBorder,
            borderWidth = outerBorderW,
        )

        val segW = (w - pad * 2f - segGap) * 0.5f
        val segH = h - pad * 2f
        val segX = if (rightSelected) x + pad + segW + segGap else x + pad
        val segY = y + pad
        val activeBorderW = 1.6f
        IronQuayUiPrimitives.drawBorderedRect(
            shapes,
            segX + activeBorderW,
            segY + activeBorderW,
            segW - activeBorderW * 2f,
            segH - activeBorderW * 2f,
            radius = 5f,
            fill = activeFill,
            border = activeBorder,
            borderWidth = activeBorderW,
        )
    }

    /**
     * Mini 2x2 wall diagram illustrating a strict 4-way cardinal airtight corner (3 joined wall
     * blocks sealing the cobalt courtyard) paired with a green checkmark badge.
     */
    fun drawCardinalAirtightDiagram(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        wallColor: Color,
        wallHighlight: Color,
        courtyardColor: Color,
        badgeFill: Color,
        glyphColor: Color,
        inkColor: Color,
        scale: Float = 1f,
    ) {
        val s = scale
        val cell = 18f * s
        val gap = 1.6f * s
        val leftX = cx - cell - gap * 0.5f
        val bottomY = cy - cell - gap * 0.5f
        val rightX = cx + gap * 0.5f
        val topY = cy + gap * 0.5f

        // Top-right cell: sealed cobalt courtyard interior.
        IronQuayUiPrimitives.drawBorderedRect(
            shapes, rightX, topY, cell, cell, 2.0f * s, courtyardColor, inkColor, 1.3f * s,
        )
        // Three wall blocks joined along cardinal edges: (0,0), (1,0), (0,1).
        IronQuayUiPrimitives.drawBorderedRect(shapes, leftX, bottomY, cell, cell, 2.0f * s, wallColor, inkColor, 1.3f * s)
        IronQuayUiPrimitives.drawBorderedRect(shapes, rightX, bottomY, cell, cell, 2.0f * s, wallColor, inkColor, 1.3f * s)
        IronQuayUiPrimitives.drawBorderedRect(shapes, leftX, topY, cell, cell, 2.0f * s, wallColor, inkColor, 1.3f * s)

        // Solid cardinal bridge bands + parapet highlight across both shared edges.
        shapes.color = wallColor
        shapes.rect(leftX + cell - 2.2f * s, bottomY + 2.0f * s, gap + 4.4f * s, cell - 4.0f * s)
        shapes.rect(leftX + 2.0f * s, bottomY + cell - 2.2f * s, cell - 4.0f * s, gap + 4.4f * s)
        shapes.color = wallHighlight
        shapes.rect(leftX + 2.5f * s, topY + cell - 5.2f * s, cell - 5.0f * s, 3.0f * s)
        shapes.rect(leftX + 2.5f * s, bottomY + cell - 5.2f * s, cell * 2f + gap - 5.0f * s, 3.0f * s)

        // Green check badge anchored cleanly on the outer lower-right corner.
        val bx = cx + cell + 14f * s
        val by = cy + 2f * s
        shapes.color = inkColor
        shapes.circle(bx, by, 10.6f * s, 18)
        shapes.color = badgeFill
        shapes.circle(bx, by, 9.0f * s, 18)
        drawCheckmark(shapes, bx, by, glyphColor, scale = 0.78f * s)
    }

    /**
     * Mini 2x2 wall diagram illustrating a leaking diagonal-only corner (2 walls meeting at a point
     * with a coral breach arrow pushing through into the interior) paired with a red X badge.
     */
    fun drawDiagonalLeakDiagram(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        wallColor: Color,
        wallHighlight: Color,
        groundColor: Color,
        leakColor: Color,
        badgeFill: Color,
        glyphColor: Color,
        inkColor: Color,
        scale: Float = 1f,
    ) {
        val s = scale
        val cell = 18f * s
        val gap = 1.6f * s
        val leftX = cx - cell - gap * 0.5f
        val bottomY = cy - cell - gap * 0.5f
        val rightX = cx + gap * 0.5f
        val topY = cy + gap * 0.5f

        // Empty corner cells (open outside air squeezing through).
        IronQuayUiPrimitives.drawBorderedRect(shapes, leftX, bottomY, cell, cell, 2.0f * s, groundColor, inkColor, 1.1f * s)
        IronQuayUiPrimitives.drawBorderedRect(shapes, rightX, topY, cell, cell, 2.0f * s, groundColor, inkColor, 1.1f * s)

        // Two diagonal-only walls: (0,1) and (1,0).
        IronQuayUiPrimitives.drawBorderedRect(shapes, leftX, topY, cell, cell, 2.0f * s, wallColor, inkColor, 1.3f * s)
        IronQuayUiPrimitives.drawBorderedRect(shapes, rightX, bottomY, cell, cell, 2.0f * s, wallColor, inkColor, 1.3f * s)
        shapes.color = wallHighlight
        shapes.rect(leftX + 2.5f * s, topY + cell - 5.2f * s, cell - 5.0f * s, 3.0f * s)
        shapes.rect(rightX + 2.5f * s, bottomY + cell - 5.2f * s, cell - 5.0f * s, 3.0f * s)

        // Coral leak arrow threading right through the diagonal pinch.
        shapes.color = inkColor
        drawThickLine(shapes, leftX + 6.5f * s, bottomY + 6.5f * s, rightX + 9.0f * s, topY + 9.0f * s, 4.4f * s)
        shapes.color = leakColor
        drawThickLine(shapes, leftX + 6.5f * s, bottomY + 6.5f * s, rightX + 8.5f * s, topY + 8.5f * s, 2.6f * s)
        val tx = rightX + 12.2f * s
        val ty = topY + 12.2f * s
        shapes.triangle(tx - 6.8f * s, ty - 1.2f * s, tx - 1.2f * s, ty - 6.8f * s, tx, ty)

        // Red X badge anchored cleanly beside the diagram.
        val bx = cx + cell + 14f * s
        val by = cy + 2f * s
        shapes.color = inkColor
        shapes.circle(bx, by, 10.6f * s, 18)
        shapes.color = badgeFill
        shapes.circle(bx, by, 9.0f * s, 18)
        drawCloseX(shapes, bx, by, glyphColor, scale = 0.66f * s)
    }

    private fun drawStarShape(shapes: ShapeRenderer, cx: Float, cy: Float, rOut: Float, rIn: Float) {
        for (i in 0 until 10) {
            val next = (i + 1) % 10
            val r1 = if (i % 2 == 0) rOut else rIn
            val r2 = if (next % 2 == 0) rOut else rIn
            shapes.triangle(
                cx, cy,
                cx + STAR_COS[i] * r1, cy + STAR_SIN[i] * r1,
                cx + STAR_COS[next] * r2, cy + STAR_SIN[next] * r2,
            )
        }
    }

    private fun drawArcStroke(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        innerR: Float,
        outerR: Float,
        startDeg: Float,
        endDeg: Float,
        segments: Int,
    ) {
        val step = (endDeg - startDeg) / segments.toFloat()
        for (i in 0 until segments) {
            val a0 = (startDeg + i * step) * DEG_TO_RAD
            val a1 = (startDeg + (i + 1) * step) * DEG_TO_RAD
            val c0 = cos(a0)
            val s0 = sin(a0)
            val c1 = cos(a1)
            val s1 = sin(a1)
            drawQuad(
                shapes,
                cx + c0 * innerR, cy + s0 * innerR,
                cx + c0 * outerR, cy + s0 * outerR,
                cx + c1 * outerR, cy + s1 * outerR,
                cx + c1 * innerR, cy + s1 * innerR,
            )
        }
    }

    private fun drawThickLine(
        shapes: ShapeRenderer,
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        thickness: Float,
    ) {
        shapes.rectLine(x0, y0, x1, y1, thickness)
    }

    private fun drawQuad(
        shapes: ShapeRenderer,
        x1: Float, y1: Float,
        x2: Float, y2: Float,
        x3: Float, y3: Float,
        x4: Float, y4: Float,
    ) {
        shapes.triangle(x1, y1, x2, y2, x3, y3)
        shapes.triangle(x1, y1, x3, y3, x4, y4)
    }
}
