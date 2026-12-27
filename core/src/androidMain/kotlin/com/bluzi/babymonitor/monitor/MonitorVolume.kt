package com.bluzi.babymonitor.monitor

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import kotlin.math.roundToInt

// LIVE-20: how loud the monitor is on this phone, and whether that is loud enough.

enum class VolumeLevel { OK, WARNING, ERROR }

data class MonitorVolume(val percent: Int, val level: VolumeLevel, val blockedByDnd: Boolean) {
    /**
     * Muted and too quiet are different things and never share words: one the parent chose, the
     * other they may not know about. While muted, a low volume is still said, because it is what
     * unmuting would give them.
     */
    fun text(muted: Boolean): String =
        when {
            blockedByDnd -> "Silenced by Do Not Disturb"
            percent == 0 -> "No sound — volume is 0%"
            level == VolumeLevel.ERROR -> "Volume very low — $percent%"
            level == VolumeLevel.WARNING -> "Volume low — $percent%"
            muted -> "Muted — volume $percent%"
            else -> "Volume $percent%"
        }
}

private const val WARNING_BELOW = 0.5
private const val ERROR_BELOW = 0.25

/**
 * [doNotDisturb] is whether it is on at all. While it blocks alarms Android reads their volume as 0,
 * so the two together mean blocked; Do Not Disturb that lets alarms through leaves the real volume.
 */
fun monitorVolume(current: Int, max: Int, doNotDisturb: Boolean): MonitorVolume {
    val fraction = if (max > 0) current.toDouble() / max else 0.0
    return MonitorVolume(
        percent = (fraction * 100).roundToInt(),
        level = when {
            fraction < ERROR_BELOW -> VolumeLevel.ERROR
            fraction < WARNING_BELOW -> VolumeLevel.WARNING
            else -> VolumeLevel.OK
        },
        blockedByDnd = current == 0 && doNotDisturb,
    )
}

/** The phone's alarm volume right now — the stream the feed and the alarms play on. */
fun readMonitorVolume(context: Context): MonitorVolume {
    val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val notifications = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val filter = notifications.currentInterruptionFilter
    return monitorVolume(
        current = audio.getStreamVolume(AudioManager.STREAM_ALARM),
        max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM),
        doNotDisturb = filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN,
    )
}
