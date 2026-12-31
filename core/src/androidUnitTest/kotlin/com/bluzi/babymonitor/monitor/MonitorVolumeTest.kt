package com.bluzi.babymonitor.monitor

import android.app.NotificationManager
import android.media.AudioManager
import com.bluzi.babymonitor.data.Settings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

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

    @Test
    fun `LIVE-21 the feed's volume is the alarm's unless media is chosen`() {
        assertEquals(AudioManager.STREAM_ALARM, feedStream(Settings.FEED_SOUND_ALARM))
        assertEquals(AudioManager.STREAM_MUSIC, feedStream(Settings.FEED_SOUND_MEDIA))
    }

    @Test
    fun `LIVE-20+LIVE-21 media at zero blames Do Not Disturb only when it really blocks media`() {
        // Media, unlike alarms, can be turned to zero by hand, and Do Not Disturb lets media through
        // by default: naming it for a volume the parent turned down would send them to the wrong fix.
        fun blocks(filter: Int, mediaAllowed: Boolean) =
            doNotDisturbBlocks(Settings.FEED_SOUND_MEDIA, filter) { mediaAllowed }
        assertFalse(blocks(NotificationManager.INTERRUPTION_FILTER_ALL, mediaAllowed = false))
        assertFalse(blocks(NotificationManager.INTERRUPTION_FILTER_PRIORITY, mediaAllowed = true))
        assertTrue(blocks(NotificationManager.INTERRUPTION_FILTER_PRIORITY, mediaAllowed = false))
        assertFalse(blocks(NotificationManager.INTERRUPTION_FILTER_ALARMS, mediaAllowed = false))
        assertTrue(blocks(NotificationManager.INTERRUPTION_FILTER_NONE, mediaAllowed = true))
    }
}
