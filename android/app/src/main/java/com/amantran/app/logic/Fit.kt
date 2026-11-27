package com.amantran.app.logic

/** Measures the width of a line of text drawn at a text size, in the same units as the box. */
typealias Measure = (text: String, size: Float) -> Float

data class FitResult(val lines: List<String>, val size: Float, val overflow: Boolean)

/**
 * Fits a guest's name into the width the host chose. The name keeps the host's text size when it
 * fits; longer names shrink, and very long ones wrap onto two lines rather than becoming tiny.
 */
object Fit {
    const val LINE_HEIGHT = 1.25f
    /** Names may shrink to this share of the chosen size before wrapping or overflowing. */
    const val MIN_SCALE = 0.55f
    /** Two-line names are drawn a little smaller so the block doesn't grow too tall. */
    const val TWO_LINE_SCALE = 0.8f

    /** Splits text into two lines at the space closest to the middle. */
    fun splitInTwo(text: String): List<String>? {
        val mid = text.length / 2.0
        var best = -1
        for (i in text.indices) {
            if (text[i] == ' ' && (best < 0 || kotlin.math.abs(i - mid) < kotlin.math.abs(best - mid))) best = i
        }
        if (best < 0) return null
        val a = text.substring(0, best).trim()
        val b = text.substring(best + 1).trim()
        return if (a.isEmpty() || b.isEmpty()) null else listOf(a, b)
    }

    /** The largest size up to [max] at which every line fits [width]. */
    private fun largestSize(lines: List<String>, width: Float, max: Float, measure: Measure): Float {
        val widest = lines.maxOf { measure(it, max) }
        if (widest <= width) return max
        // Text width grows in step with size; trim a little more for rounding in the font.
        var size = max * width / widest
        repeat(20) {
            if (lines.all { measure(it, size) <= width }) return size
            size *= 0.98f
        }
        return size
    }

    fun fit(text: String, width: Float, maxSize: Float, maxLines: Int, measure: Measure): FitResult {
        val clean = text.replace(Regex("\\s+"), " ").trim()
        if (clean.isEmpty() || width <= 0f || maxSize <= 0f) return FitResult(listOf(clean), maxSize, false)
        val min = maxSize * MIN_SCALE

        val one = largestSize(listOf(clean), width, maxSize, measure)
        if (one >= maxSize * 0.75f || maxLines < 2) {
            return FitResult(listOf(clean), one, one < min)
        }
        val two = splitInTwo(clean)
        if (two != null) {
            val twoSize = largestSize(two, width, maxSize * TWO_LINE_SCALE, measure)
            if (twoSize > one) return FitResult(two, twoSize, twoSize < min)
        }
        return FitResult(listOf(clean), one, one < min)
    }
}
