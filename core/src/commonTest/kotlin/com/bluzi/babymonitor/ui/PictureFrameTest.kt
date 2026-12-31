package com.bluzi.babymonitor.ui

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PictureFrameTest {
    /** The point of the picture shown at a point of the screen; both run 0..1. */
    private fun PictureFrame.pictureXAt(screenX: Double) = centerX + (screenX - 0.5) / zoom
    private fun PictureFrame.pictureYAt(screenY: Double) = centerY + (screenY - 0.5) / zoom

    private fun assertNear(expected: Double, actual: Double) =
        assertTrue(abs(expected - actual) < 1e-9, "expected $expected, was $actual")

    /** Every edge of the screen still shows picture. */
    private fun assertCoversScreen(frame: PictureFrame) {
        for (edge in listOf(0.0, 1.0)) {
            assertTrue(frame.pictureXAt(edge) in -1e-9..1 + 1e-9, "$frame leaves the screen bare")
            assertTrue(frame.pictureYAt(edge) in -1e-9..1 + 1e-9, "$frame leaves the screen bare")
        }
    }

    @Test
    fun `LIVE-22 what is under the fingers stays under them while zooming`() {
        val before = PictureFrame.of(2.0, 0.5, 0.5)
        val after = before.moved(zoomBy = 1.5, atX = 0.4, atY = 0.7)
        assertNear(3.0, after.zoom)
        assertNear(before.pictureXAt(0.4), after.pictureXAt(0.4))
        assertNear(before.pictureYAt(0.7), after.pictureYAt(0.7))
    }

    @Test
    fun `LIVE-22 fingers that move while zooming carry the picture with them`() {
        val before = PictureFrame.of(2.0, 0.5, 0.5)
        val after = before.moved(zoomBy = 1.2, atX = 0.4, atY = 0.4, byX = 0.1, byY = -0.05)
        assertNear(before.pictureXAt(0.4), after.pictureXAt(0.5))
        assertNear(before.pictureYAt(0.4), after.pictureYAt(0.35))
    }

    @Test
    fun `LIVE-22 a drag moves the picture with the finger and never past its edge`() {
        val zoomed = PictureFrame.of(2.0, 0.5, 0.5)
        val dragged = zoomed.moved(byX = 0.1)
        assertNear(zoomed.pictureXAt(0.3), dragged.pictureXAt(0.4))

        val farRight = zoomed.moved(byX = -5.0, byY = -5.0)
        assertNear(1.0, farRight.pictureXAt(1.0))
        assertNear(1.0, farRight.pictureYAt(1.0))
        assertCoversScreen(farRight)
        assertCoversScreen(zoomed.moved(byX = 5.0, byY = 5.0))
    }

    @Test
    fun `LIVE-22 zoom stays between the whole picture and five times`() {
        assertEquals(PictureFrame.WHOLE, PictureFrame.of(2.0, 0.3, 0.6).moved(zoomBy = 0.01))
        assertNear(5.0, PictureFrame.WHOLE.moved(zoomBy = 100.0).zoom)
        // Zooming out at a corner must slide back over the screen, not leave it bare.
        val corner = PictureFrame.of(4.0, 1.0, 1.0)
        assertCoversScreen(corner.moved(zoomBy = 0.5, atX = 0.0, atY = 0.0))
    }

    @Test
    fun `LIVE-22 the whole picture cannot be dragged`() {
        assertEquals(PictureFrame.WHOLE, PictureFrame.WHOLE.moved(byX = 0.4, byY = -0.4))
        assertTrue(PictureFrame.WHOLE.isWhole)
        assertFalse(PictureFrame.of(1.5, 0.5, 0.5).isWhole)
    }

    @Test
    fun `LIVE-22 a zoom too slight to see settles on the whole picture`() {
        // Otherwise pinching all the way out would leave a "zoomed" button over a picture that isn't.
        assertEquals(PictureFrame.WHOLE, PictureFrame.of(1.03, 0.5, 0.5).settled())
        val zoomed = PictureFrame.of(1.5, 0.4, 0.5)
        assertEquals(zoomed, zoomed.settled())
    }

    @Test
    fun `LIVE-22 a position that makes no sense is the whole picture or its nearest edge`() {
        assertEquals(PictureFrame.WHOLE, PictureFrame.of(Double.NaN, 0.5, 0.5))
        assertEquals(PictureFrame.WHOLE, PictureFrame.of(2.0, Double.NaN, 0.5))
        assertEquals(PictureFrame.WHOLE, PictureFrame.of(0.0, 0.5, 0.5))
        assertCoversScreen(PictureFrame.of(3.0, 40.0, -7.0))
    }

    @Test
    fun `LIVE-22 the screen shows the part of the picture the frame describes`() {
        // Drawn scaled about its middle, then shifted: a picture point lands where the frame says.
        val frame = PictureFrame.of(3.0, 0.7, 0.4)
        fun drawnAt(picture: Double, shift: Double) = 0.5 + (picture - 0.5) * frame.zoom + shift
        assertNear(0.2, drawnAt(frame.pictureXAt(0.2), frame.shiftX))
        assertNear(0.9, drawnAt(frame.pictureYAt(0.9), frame.shiftY))
        assertNear(0.0, PictureFrame.WHOLE.shiftX)
    }
}
