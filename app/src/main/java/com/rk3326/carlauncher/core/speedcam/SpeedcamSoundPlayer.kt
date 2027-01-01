package com.rk3326.carlauncher.core.speedcam

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.rk3326.carlauncher.R

class SpeedcamSoundPlayer(context: Context) {
    private val appContext = context.applicationContext

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(2)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()

    private val approachSoundId: Int = soundPool.load(appContext, R.raw.speedcam_beep, 1)
    private val overspeedSoundId: Int = soundPool.load(appContext, R.raw.speedcam_overspeed, 1)

    fun play(event: SpeedcamSoundEvent, enabled: Boolean) {
        if (!enabled) return
        when (event) {
            SpeedcamSoundEvent.NONE -> Unit
            SpeedcamSoundEvent.APPROACH_BEEP -> {
                soundPool.play(approachSoundId, 0.75f, 0.75f, 1, 0, 1.0f)
            }
            SpeedcamSoundEvent.OVERSPEED_BEEP -> {
                soundPool.play(overspeedSoundId, 0.95f, 0.95f, 2, 0, 1.0f)
            }
        }
    }

    fun release() {
        soundPool.release()
    }
}
