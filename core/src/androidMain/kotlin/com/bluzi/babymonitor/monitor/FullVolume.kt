package com.bluzi.babymonitor.monitor

import com.bluzi.babymonitor.data.AppStore
import com.bluzi.babymonitor.log.Log

// LIVE-20: the monitor is as loud as the phone can be, whatever the phone's own volume says — and
// when something the app cannot override silences it anyway, that is known and said.

/** Whether the monitor can actually be heard, as far as the phone is concerned. */
enum class Loudness {
    FULL,

    /** Do Not Disturb is set to block alarms, and with them everything this app plays. */
    SILENCED_BY_DND,

    /** The phone would not let the volume be raised. */
    TURNED_DOWN,
}

/**
 * The phone's alarm volume — the stream the feed and the alarms both play on. Android's behaviour,
 * which the logic below leans on: while Do Not Disturb blocks alarms, [current] reads 0 and setting
 * it does nothing (the real value is untouched underneath and comes back when it ends).
 */
interface PhoneAlarmVolume {
    val max: Int
    var current: Int
    val doNotDisturb: Boolean
}

/**
 * Holds the phone's alarm volume at full while monitoring runs, and puts it back afterwards.
 *
 * Someone must call [check] regularly: that is what undoes a volume turned down mid-watch, and what
 * notices Do Not Disturb coming on. It is polled rather than driven by a broadcast because Android
 * documents none for volume changes, and a missed one would be a monitor silently gone quiet.
 */
class FullVolume(private val phone: PhoneAlarmVolume, private val store: AppStore) {
    private var holding = false

    @Synchronized
    fun start(): Loudness {
        restore() // settle what an earlier run left behind before taking a new "before"
        holding = true
        return check()
    }

    /** Raise the volume if it is not at full, and report whether the monitor can be heard. */
    @Synchronized
    fun check(): Loudness {
        // A tick already in flight when monitoring stopped must not turn the phone back up.
        if (!holding) return Loudness.FULL
        val before = phone.current
        if (before >= phone.max) return Loudness.FULL
        phone.current = phone.max
        if (phone.current >= phone.max) {
            Log.i("service", "alarm volume was $before/${phone.max} — raised to full")
            // Only the first raise knows what the parent had; later ones only undo a turn-down.
            // Recorded after the raise is seen to work, so a 0 that is only Do Not Disturb talking
            // is never taken for the parent's setting and "restored" onto their alarm clock.
            if (store.alarmVolumeRestore() == null) {
                store.setAlarmVolumeRestore(previous = before, raisedTo = phone.max)
            }
            return Loudness.FULL
        }
        return if (phone.doNotDisturb) Loudness.SILENCED_BY_DND else Loudness.TURNED_DOWN
    }

    @Synchronized
    fun release() {
        holding = false
        restore()
    }

    /** Put the parent's alarm volume back, if it is still ours to put back. */
    @Synchronized
    fun restore() {
        val (previous, raisedTo) = store.alarmVolumeRestore() ?: return
        val current = phone.current
        // Do Not Disturb is hiding the real volume and would ignore the change: keep the record, and
        // the next run puts it back.
        if (current == 0 && phone.doNotDisturb) return
        store.setAlarmVolumeRestore(null, null)
        if (current != raisedTo) {
            // The parent has set it themselves since. Theirs wins — putting our old value back could
            // silence the alarm clock they just set.
            Log.i("service", "alarm volume changed by the user ($current) — leaving it alone")
            return
        }
        phone.current = previous
        Log.i("service", "alarm volume restored to $previous")
    }
}

/** What to tell the parent when the phone is keeping the monitor quiet; null when it is not. */
fun loudnessWarning(loudness: Loudness): String? = when (loudness) {
    Loudness.FULL -> null
    Loudness.SILENCED_BY_DND -> "Do Not Disturb is silencing the monitor"
    Loudness.TURNED_DOWN -> "The phone won't let the monitor play at full volume"
}

/**
 * The ongoing notification's line (BG-2). It leads with whatever is keeping the monitor quiet: the
 * text is cut short on a lock screen, and "Live" alone would read as "you would hear the baby".
 */
fun notificationText(rawStatus: String, muted: Boolean, loudness: Loudness): String =
    listOfNotNull(
        loudnessWarning(loudness),
        friendlyStatus(rawStatus),
        if (muted) "muted" else null,
    ).joinToString(" · ")
