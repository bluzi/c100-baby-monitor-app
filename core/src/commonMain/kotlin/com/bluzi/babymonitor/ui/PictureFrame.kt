package com.bluzi.babymonitor.ui

/**
 * LIVE-22: which part of the picture fills the screen.
 *
 * [centerX]/[centerY] are the point of the picture in the middle of the screen, as fractions of the
 * picture (0..1), never pixels: the same frame then means the same cot on any screen size and in the
 * floating window. Build one with [of], which is what keeps the picture covering the screen.
 */
class PictureFrame private constructor(val zoom: Double, val centerX: Double, val centerY: Double) {
    val isWhole: Boolean get() = zoom <= 1.0

    /** How far to shift the picture, scaled about its middle, in screen widths and heights. */
    val shiftX: Double get() = (0.5 - centerX) * zoom
    val shiftY: Double get() = (0.5 - centerY) * zoom

    /**
     * One step of a gesture, in fractions of the screen: fingers centred at ([atX], [atY]) spread by
     * [zoomBy] and moved by ([byX], [byY]). What was under them stays under them.
     */
    fun moved(
        zoomBy: Double = 1.0,
        atX: Double = 0.5,
        atY: Double = 0.5,
        byX: Double = 0.0,
        byY: Double = 0.0,
    ): PictureFrame {
        val nextZoom = (zoom * zoomBy).coerceIn(1.0, MAX_ZOOM)
        return of(
            nextZoom,
            centerX + (atX - 0.5) / zoom - (atX + byX - 0.5) / nextZoom,
            centerY + (atY - 0.5) / zoom - (atY + byY - 0.5) / nextZoom,
        )
    }

    /** Where a finished gesture comes to rest: a zoom nobody can see is the whole picture. */
    fun settled(): PictureFrame = if (zoom < VISIBLE_ZOOM) WHOLE else this

    override fun equals(other: Any?): Boolean =
        other is PictureFrame && zoom == other.zoom && centerX == other.centerX && centerY == other.centerY

    override fun hashCode(): Int = (zoom.hashCode() * 31 + centerX.hashCode()) * 31 + centerY.hashCode()

    override fun toString(): String = "PictureFrame(${zoom}x at $centerX, $centerY)"

    companion object {
        const val MAX_ZOOM = 5.0
        private const val VISIBLE_ZOOM = 1.05

        val WHOLE = PictureFrame(1.0, 0.5, 0.5)

        /** The nearest frame that covers the screen; the whole picture if the numbers mean nothing. */
        fun of(zoom: Double, centerX: Double, centerY: Double): PictureFrame {
            if (zoom.isNaN() || centerX.isNaN() || centerY.isNaN() || zoom <= 1.0) return WHOLE
            val z = zoom.coerceAtMost(MAX_ZOOM)
            val margin = 0.5 / z // half of what the screen shows; the centre cannot be nearer an edge
            return PictureFrame(z, centerX.coerceIn(margin, 1 - margin), centerY.coerceIn(margin, 1 - margin))
        }
    }
}
