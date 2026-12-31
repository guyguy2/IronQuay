package com.happypuppy.ironquay

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class AndroidHapticDriver(context: Context) : HapticDriver {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        mgr?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    override fun trigger(kind: HapticKind) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        val effect = when (kind) {
            HapticKind.UI_TAP -> VibrationEffect.createOneShot(14L, 70)
            HapticKind.PIECE_SNAP -> VibrationEffect.createOneShot(16L, 90)
            HapticKind.WALL_ENCLOSED -> VibrationEffect.createOneShot(28L, 145)
            HapticKind.CANNON_FIRE -> VibrationEffect.createOneShot(24L, 125)
            HapticKind.SHIP_SUNK -> VibrationEffect.createOneShot(36L, 175)
            HapticKind.BREACH_ALARM -> VibrationEffect.createOneShot(46L, 210)
            HapticKind.MATCH_OVER -> VibrationEffect.createWaveform(
                longArrayOf(0, 35, 50, 55),
                intArrayOf(0, 140, 0, 210),
                -1,
            )
        }
        try {
            vib.vibrate(effect)
        } catch (_: Exception) {
            // Ignore hardware/emulator vibration errors safely.
        }
    }
}
