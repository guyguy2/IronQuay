package com.happypuppy.ironquay.render

import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.happypuppy.ironquay.sim.GridCoord
import com.happypuppy.ironquay.sim.HarborState
import com.happypuppy.ironquay.sim.Tuning
import com.happypuppy.ironquay.sim.VfxEvent
import com.happypuppy.ironquay.sim.VfxKind
import com.happypuppy.ironquay.ui.HarborThemeGdxPalette
import kotlin.math.cos
import kotlin.math.sin

/**
 * Allocation-free world renderer shell for Iron Quay's 45-degree Mediterranean Cliff Bastion
 * diorama. Owns the pooled VFX ring buffer, animation clock, and reduced-motion screen shake,
 * delegating all world drawing directly to [IsoHarborWorldRenderer].
 */
class IronQuayWorldRenderer {

    internal class VfxInstance {
        var active: Boolean = false
        var kind: VfxKind = VfxKind.SHELL_SPLASH_WATER
        var x: Float = 0f
        var y: Float = 0f
        var radius: Float = 24f
        var elapsed: Float = 0f
        var duration: Float = 0.5f
        var seed: Int = 0
    }

    private val isoRenderer = IsoHarborWorldRenderer()

    private val vfxPool: Array<VfxInstance> = Array(MAX_VFX) { VfxInstance() }
    private var vfxCursor: Int = 0
    private var vfxSeedCounter: Int = 1
    private val vfxConsumer: (VfxEvent) -> Unit = { event -> spawnVfx(event) }

    private var animTime: Float = 0f

    fun clearVfx() {
        for (i in vfxPool.indices) {
            vfxPool[i].active = false
        }
        vfxCursor = 0
    }

    fun update(dt: Float, state: HarborState, reducedMotion: Boolean) {
        val safeDt = if (dt > 0f && dt.isFinite()) dt.coerceAtMost(Tuning.MAX_DT) else 0f
        if (!reducedMotion) {
            animTime += safeDt
        }

        state.drainVfxEvents(vfxConsumer)

        for (i in vfxPool.indices) {
            val vfx = vfxPool[i]
            if (!vfx.active) continue
            vfx.elapsed += safeDt
            if (vfx.elapsed >= vfx.duration) {
                vfx.active = false
            }
        }
    }

    fun render(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        fontScaleFactor: Float,
        state: HarborState,
        gridX: Float,
        gridY: Float,
        playfieldScale: Float = 1f,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        reducedMotion: Boolean,
        showReticle: Boolean,
        reticlePlayfieldX: Float,
        reticlePlayfieldY: Float,
        tapPulseX: Float,
        tapPulseY: Float,
        tapPulseTimer: Float,
        cannonPads: List<GridCoord>,
    ) {
        val shakeMag = if (!reducedMotion && state.screenShake > 0.01f) {
            state.screenShake.coerceAtMost(10f)
        } else {
            0f
        }
        val shakeX = if (shakeMag > 0f) sin(animTime * 59f) * shakeMag * 0.65f else 0f
        val shakeY = if (shakeMag > 0f) cos(animTime * 73f) * shakeMag * 0.65f else 0f
        val gx = gridX + shakeX
        val gy = gridY + shakeY
        val waveT = if (reducedMotion) 0f else animTime

        isoRenderer.render(
            shapes = shapes,
            batch = batch,
            font = font,
            layout = layout,
            fontScaleFactor = fontScaleFactor,
            theme = HarborThemeGdxPalette.active,
            state = state,
            vfxPool = vfxPool,
            gridX = gx,
            gridY = gy,
            playfieldScale = playfieldScale,
            leftX = leftX,
            bottomY = bottomY,
            worldW = worldW,
            worldH = worldH,
            waveT = waveT,
            reducedMotion = reducedMotion,
            showReticle = showReticle,
            reticlePlayfieldX = reticlePlayfieldX,
            reticlePlayfieldY = reticlePlayfieldY,
            tapPulseX = tapPulseX,
            tapPulseY = tapPulseY,
            tapPulseTimer = tapPulseTimer,
            cannonPads = cannonPads,
        )
    }

    private fun spawnVfx(event: VfxEvent) {
        val slot = vfxPool[vfxCursor]
        vfxCursor = (vfxCursor + 1) % vfxPool.size
        slot.active = true
        slot.kind = event.kind
        slot.x = event.x
        slot.y = event.y
        slot.radius = event.radius.coerceAtLeast(10f)
        slot.elapsed = 0f
        slot.seed = vfxSeedCounter++
        slot.duration = when (event.kind) {
            VfxKind.MUZZLE_FLASH -> 0.16f
            VfxKind.SHELL_SPLASH_WATER -> 0.42f
            VfxKind.SHELL_IMPACT_LAND -> 0.36f
            VfxKind.WALL_DAMAGED -> 0.34f
            VfxKind.WALL_BREACHED -> 0.52f
            VfxKind.POWDER_CHAIN_BLAST -> 0.62f
            VfxKind.COURTYARD_SEALED -> 0.65f
            VfxKind.SAPPER_BLAST -> 0.54f
            VfxKind.SHIP_SUNK -> 0.58f
        }
    }

    companion object {
        private const val MAX_VFX = 64
    }
}
