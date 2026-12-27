package com.bluzi.babymonitor.monitor

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import com.bluzi.babymonitor.log.Log

/** The real phone under [FullVolume] (LIVE-20). Never throws: a refusal shows in what [current] reads. */
class AndroidAlarmVolume(context: Context) : PhoneAlarmVolume {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val notifications = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    override val max: Int
        get() = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)

    override var current: Int
        get() = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        set(value) {
            runCatching { audio.setStreamVolume(AudioManager.STREAM_ALARM, value, 0) }
                .onFailure { Log.w("service", "could not set the alarm volume: ${it.message}") }
        }

    override val doNotDisturb: Boolean
        get() = when (notifications.currentInterruptionFilter) {
            NotificationManager.INTERRUPTION_FILTER_ALL,
            NotificationManager.INTERRUPTION_FILTER_UNKNOWN,
            -> false
            else -> true
        }
}
