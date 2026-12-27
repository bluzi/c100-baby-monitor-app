package com.bluzi.babymonitor.monitor

import kotlin.test.Test
import kotlin.test.assertEquals

class MonitorVolumeTest {
    private fun level(current: Int, max: Int) = monitorVolume(current, max, doNotDisturb = false).level

    @Test
    fun `LIVE-20 half volume and up is good — below half warns — below a quarter is an error`() {
        assertEquals(VolumeLevel.OK, level(20, 20))
        assertEquals(VolumeLevel.OK, level(10, 20))
        assertEquals(VolumeLevel.WARNING, level(9, 20))
        assertEquals(VolumeLevel.WARNING, level(5, 20))
        assertEquals(VolumeLevel.ERROR, level(4, 20))
        assertEquals(VolumeLevel.ERROR, level(0, 20))
    }

    @Test
    fun `LIVE-20 a phone with only seven volume steps still warns and errors`() {
        assertEquals(
            listOf(
                VolumeLevel.ERROR, VolumeLevel.ERROR, VolumeLevel.WARNING, VolumeLevel.WARNING,
                VolumeLevel.OK, VolumeLevel.OK, VolumeLevel.OK, VolumeLevel.OK,
            ),
            (0..7).map { level(it, 7) },
        )
    }

    @Test
    fun `LIVE-20 each level says something different in words`() {
        fun text(current: Int, dnd: Boolean = false) = monitorVolume(current, 20, dnd).text(muted = false)
        assertEquals("Volume 80%", text(16))
        assertEquals("Volume low — 40%", text(8))
        assertEquals("Volume very low — 10%", text(2))
        assertEquals("No sound — volume is 0%", text(0))
        assertEquals("Silenced by Do Not Disturb", text(0, dnd = true))
    }

    @Test
    fun `LIVE-2+LIVE-20 muted reads as muted and never hides a volume that is too low`() {
        fun text(current: Int, dnd: Boolean = false) = monitorVolume(current, 20, dnd).text(muted = true)
        assertEquals("Muted — volume 80%", text(16))
        assertEquals("Volume low — 40%", text(8))
        assertEquals("Silenced by Do Not Disturb", text(0, dnd = true))
    }

    @Test
    fun `LIVE-20 Do Not Disturb is an error only when it blocks alarms`() {
        val blocked = monitorVolume(current = 0, max = 7, doNotDisturb = true)
        assertEquals(VolumeLevel.ERROR, blocked.level)
        assertEquals(true, blocked.blockedByDnd)
        val allowed = monitorVolume(current = 6, max = 7, doNotDisturb = true)
        assertEquals(VolumeLevel.OK, allowed.level)
        assertEquals(false, allowed.blockedByDnd)
    }
}
