package com.bluzi.babymonitor.monitor

import com.bluzi.babymonitor.data.AppStore
import com.bluzi.babymonitor.data.KeyValueStore
import com.bluzi.babymonitor.data.SecretBox
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val MAX = 7

/** A phone's alarm volume, behaving as Android's does: DND hides it (reads 0) and ignores writes. */
private class FakePhone(var volume: Int) : PhoneAlarmVolume {
    var dndBlocksAlarms = false
    var refuses = false
    var writes = 0

    override val max = MAX
    override val doNotDisturb get() = dndBlocksAlarms
    override var current: Int
        get() = if (dndBlocksAlarms) 0 else volume
        set(value) {
            writes++
            if (!dndBlocksAlarms && !refuses) volume = value
        }
}

private class MemoryKv : KeyValueStore {
    val map = mutableMapOf<String, String>()
    override fun get(key: String): String? = map[key]
    override fun put(key: String, value: String) {
        map[key] = value
    }

    override fun remove(key: String) {
        map.remove(key)
    }
}

private object PlainBox : SecretBox {
    override fun seal(plain: String): String = plain
    override fun open(sealed: String): String = sealed
}

class FullVolumeTest {
    private val kv = MemoryKv()

    /** A fresh instance over the same storage — what a new process sees. */
    private fun hold(phone: FakePhone) = FullVolume(phone, AppStore(kv, PlainBox))

    @Test
    fun `LIVE-20 monitoring plays at full with the phone at zero and stopping puts it back`() {
        val phone = FakePhone(volume = 0)
        val hold = hold(phone)
        assertEquals(Loudness.FULL, hold.start())
        assertEquals(MAX, phone.volume)
        hold.release()
        assertEquals(0, phone.volume)
    }

    @Test
    fun `LIVE-20 a volume turned down while monitoring goes back to full and the original is what returns`() {
        val phone = FakePhone(volume = 3)
        val hold = hold(phone)
        hold.start()
        phone.volume = 1
        assertEquals(Loudness.FULL, hold.check())
        assertEquals(MAX, phone.volume)
        hold.release()
        assertEquals(3, phone.volume)
    }

    @Test
    fun `LIVE-20 a phone already at full is never touched`() {
        val phone = FakePhone(volume = MAX)
        val hold = hold(phone)
        hold.start()
        hold.check()
        hold.release()
        assertEquals(MAX, phone.volume)
        assertEquals(0, phone.writes)
    }

    @Test
    fun `LIVE-20 a check that lands after stopping never raises the volume again`() {
        val phone = FakePhone(volume = 2)
        val hold = hold(phone)
        hold.start()
        hold.release()
        hold.check()
        assertEquals(2, phone.volume)
    }

    @Test
    fun `LIVE-20 killed while monitoring — the next run puts the volume back`() {
        val phone = FakePhone(volume = 2)
        hold(phone).start() // and the process dies here
        hold(phone).restore()
        assertEquals(2, phone.volume)
        assertNull(AppStore(kv, PlainBox).alarmVolumeRestore())
    }

    @Test
    fun `LIVE-20 killed while monitoring and restarted — the original volume is still the one that returns`() {
        val phone = FakePhone(volume = 2)
        hold(phone).start()
        val next = hold(phone)
        next.start()
        assertEquals(MAX, phone.volume)
        next.release()
        assertEquals(2, phone.volume)
    }

    @Test
    fun `LIVE-20 a volume the parent set while the app was gone wins`() {
        val phone = FakePhone(volume = 2)
        hold(phone).start()
        phone.volume = 5
        hold(phone).restore()
        assertEquals(5, phone.volume)
        val next = hold(phone)
        next.start()
        next.release()
        assertEquals(5, phone.volume)
    }

    @Test
    fun `LIVE-20 Do Not Disturb silencing the monitor is reported and full volume returns when it ends`() {
        val phone = FakePhone(volume = 4)
        val hold = hold(phone)
        assertEquals(Loudness.FULL, hold.start())
        phone.dndBlocksAlarms = true
        assertEquals(Loudness.SILENCED_BY_DND, hold.check())
        phone.dndBlocksAlarms = false
        assertEquals(Loudness.FULL, hold.check())
        hold.release()
        assertEquals(4, phone.volume)
    }

    @Test
    fun `LIVE-20 the zero Do Not Disturb shows is never mistaken for the parent's own volume`() {
        val phone = FakePhone(volume = 4).apply { dndBlocksAlarms = true }
        val hold = hold(phone)
        assertEquals(Loudness.SILENCED_BY_DND, hold.start())
        phone.dndBlocksAlarms = false
        assertEquals(Loudness.FULL, hold.check())
        assertEquals(MAX, phone.volume)
        hold.release()
        assertEquals(4, phone.volume)
    }

    @Test
    fun `LIVE-20 stopped while Do Not Disturb hides the volume — it is put back on the next run`() {
        val phone = FakePhone(volume = 4)
        val hold = hold(phone)
        hold.start()
        phone.dndBlocksAlarms = true
        hold.release()
        phone.dndBlocksAlarms = false
        hold(phone).restore()
        assertEquals(4, phone.volume)
    }

    @Test
    fun `LIVE-20 a phone that refuses the change is reported and leaves nothing to put back`() {
        val phone = FakePhone(volume = 3).apply { refuses = true }
        val hold = hold(phone)
        assertEquals(Loudness.TURNED_DOWN, hold.start())
        hold.release()
        assertEquals(3, phone.volume)
        assertNull(AppStore(kv, PlainBox).alarmVolumeRestore())
    }

    @Test
    fun `LIVE-20 the notification never reads as plain Live while no sound can be heard`() {
        assertEquals("Live", notificationText(STATUS_LIVE, muted = false, Loudness.FULL))
        assertEquals("Live · muted", notificationText(STATUS_LIVE, muted = true, Loudness.FULL))
        assertEquals(
            "Do Not Disturb is silencing the monitor · Live",
            notificationText(STATUS_LIVE, muted = false, Loudness.SILENCED_BY_DND),
        )
        assertEquals(
            "The phone won't let the monitor play at full volume · Live",
            notificationText(STATUS_LIVE, muted = false, Loudness.TURNED_DOWN),
        )
    }
}
