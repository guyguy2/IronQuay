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

    /** L-shaped riveted wall stamp glyph for Place button. */
    fun drawStampWall(shapes: ShapeRenderer, cx: Float, cy: Float, fill: Color, outline: Color, scale: Float = 1f) {
        val u = 6.2f * scale
        val r = 1.2f * scale
        IronQuayUiPrimitives.drawBorderedRect(shapes, cx - u * 1.1f, cy - u * 1.1f, u * 1.1f, u * 2.2f, r, fill, outline, 1.2f * scale)
        IronQuayUiPrimitives.drawBorderedRect(shapes, cx - u * 1.1f, cy - u * 1.1f, u * 2.2f, u * 1.1f, r, fill, outline, 1.2f * scale)
    }

    /** Brass artillery cannon turret glyph. */
    fun drawCannonTopDown(shapes: ShapeRenderer, cx: Float, cy: Float, brassColor: Color, inkColor: Color, scale: Float = 1f) {
        shapes.color = inkColor
        shapes.circle(cx - 1.2f * scale, cy, 7.6f * scale, 16)
        shapes.color = brassColor
        shapes.circle(cx - 1.2f * scale, cy, 5.8f * scale, 16)
        drawQuad(
            shapes,
            cx, cy - 3.0f * scale,
            cx + 10.6f * scale, cy - 2.3f * scale,
            cx + 10.6f * scale, cy + 2.3f * scale,
            cx, cy + 3.0f * scale,
        )
        shapes.color = inkColor
        shapes.circle(cx - 1.2f * scale, cy, 2.2f * scale, 10)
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
