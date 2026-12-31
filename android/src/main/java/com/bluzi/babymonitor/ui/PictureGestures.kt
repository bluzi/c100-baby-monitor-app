package com.bluzi.babymonitor.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChanged
import kotlin.math.abs

/**
 * LIVE-22: two fingers zoom and move the picture; one finger moves it, but only once it is zoomed.
 *
 * Compose's own detectTransformGestures would claim every one-finger slide, and a claimed slide is no
 * longer a tap. Taps show and hide the controls (LIVE-11) and a half-asleep tap slides, so here a
 * finger that has nothing to drag is left alone. So is one that lands on a control, though a pinch may
 * start anywhere: with the controls up they cover much of the screen.
 */
suspend fun PointerInputScope.detectPictureGestures(
    isZoomed: () -> Boolean,
    /** Everything in fractions of the screen — see [PictureFrame.moved]. */
    onMove: (zoomBy: Double, atX: Double, atY: Double, byX: Double, byY: Double) -> Unit,
    onEnd: () -> Unit,
) = awaitEachGesture {
    val onPicture = !awaitFirstDown(requireUnconsumed = false).isConsumed // a control consumes its press
    var moving = false
    var zoom = 1f
    var pan = Offset.Zero
    try {
        do {
            val event = awaitPointerEvent()
            val zoomBy = event.calculateZoom()
            val by = event.calculatePan()
            if (!moving) {
                zoom *= zoomBy
                pan += by
                val slid = pan.getDistance() > viewConfiguration.touchSlop
                moving = if (event.changes.count { it.pressed } >= 2) {
                    val spread = abs(1 - zoom) * event.calculateCentroidSize(useCurrent = false)
                    slid || spread > viewConfiguration.touchSlop
                } else {
                    slid && onPicture && isZoomed()
                }
            }
            if (moving) {
                val at = event.calculateCentroid(useCurrent = false)
                if (at.isSpecified && size.width > 0 && size.height > 0) {
                    onMove(
                        zoomBy.toDouble(),
                        (at.x / size.width).toDouble(),
                        (at.y / size.height).toDouble(),
                        (by.x / size.width).toDouble(),
                        (by.y / size.height).toDouble(),
                    )
                }
                // Claimed: whatever was waiting for these fingers to be a tap stops waiting.
                event.changes.forEach { if (it.positionChanged()) it.consume() }
            }
        } while (event.changes.any { it.pressed })
    } finally {
        if (moving) onEnd() // also when the gesture is cut short, so what is on screen is what is kept
    }
}
