package com.example.ime.feedback

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.R
import com.example.data.prefs.KeyboardPreferences
import kotlin.math.roundToInt

class FeedbackController(context: Context) {

    private val appContext = context.applicationContext

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        manager?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val clickSoundId: Int = runCatching {
        soundPool.load(appContext, R.raw.key_click, 1)
    }.getOrDefault(0)

    fun performKeyFeedback(prefs: KeyboardPreferences, isSpecialKey: Boolean = false) {
        if (prefs.hapticEnabled) {
            triggerHaptic(prefs.hapticIntensity, isSpecialKey)
        }
        if (prefs.soundEnabled && clickSoundId != 0) {
            val vol = prefs.soundVolume.coerceIn(0.05f, 1.0f)
            val rate = if (isSpecialKey) 0.92f else 1.0f
            soundPool.play(clickSoundId, vol, vol, 0, 0, rate)
        }
    }

    fun performTrackpadTick(prefs: KeyboardPreferences) {
        if (prefs.hapticEnabled) {
            triggerHaptic((prefs.hapticIntensity * 0.5f).coerceAtLeast(0.15f), isSpecialKey = false)
        }
    }

    private fun triggerHaptic(intensity: Float, isSpecialKey: Boolean) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        val durationMs = if (isSpecialKey) 14L else 9L
        val amplitude = if (vib.hasAmplitudeControl()) {
            (intensity.coerceIn(0.1f, 1.0f) * 220f).roundToInt().coerceIn(1, 255)
        } else {
            VibrationEffect.DEFAULT_AMPLITUDE
        }
        val effect = VibrationEffect.createOneShot(durationMs, amplitude)
        vib.vibrate(effect)
    }

    fun release() {
        soundPool.release()
    }
}
