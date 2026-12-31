package com.bluzi.babymonitor.monitor

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.os.Build
import com.bluzi.babymonitor.data.Settings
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

/** LIVE-21: the phone volume the feed plays at. Whatever plays, reads or changes it must agree. */
fun feedStream(feedSound: String): Int =
    if (feedSound == Settings.FEED_SOUND_MEDIA) AudioManager.STREAM_MUSIC else AudioManager.STREAM_ALARM

/**
 * Whether Do Not Disturb could be why the feed's volume reads 0. For alarms, being on at all is enough:
 * their volume does not otherwise read 0. Media does, whenever it is turned all the way down, so
 * there it has to be a Do Not Disturb that really blocks media ("alarms only" does not).
 */
fun doNotDisturbBlocks(feedSound: String, filter: Int, mediaAllowed: () -> Boolean): Boolean =
    when (filter) {
        NotificationManager.INTERRUPTION_FILTER_ALL,
        NotificationManager.INTERRUPTION_FILTER_UNKNOWN,
        -> false
        else -> feedSound != Settings.FEED_SOUND_MEDIA ||
            filter == NotificationManager.INTERRUPTION_FILTER_NONE ||
            (filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY && !mediaAllowed())
    }

/**
 * [doNotDisturb] is whether it could be silencing this sound ([doNotDisturbBlocks]). While it does,
 * Android reads the volume as 0, so the two together mean blocked; Do Not Disturb that lets the sound
 * through leaves the real volume.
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

/** The volume the feed is playing at right now. */
fun readMonitorVolume(context: Context, feedSound: String): MonitorVolume {
    val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val notifications = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val stream = feedStream(feedSound)
    return monitorVolume(
        current = audio.getStreamVolume(stream),
        max = audio.getStreamMaxVolume(stream),
        doNotDisturb = doNotDisturbBlocks(feedSound, notifications.currentInterruptionFilter) {
            mediaAllowedByDnd(notifications)
        },
    )
}

/** Before Android 11 an app cannot ask, so this gives Do Not Disturb's default: media is allowed. */
private fun mediaAllowedByDnd(notifications: NotificationManager): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return true
    val policy = notifications.consolidatedNotificationPolicy
    return policy.priorityCategories and NotificationManager.Policy.PRIORITY_CATEGORY_MEDIA != 0
}
