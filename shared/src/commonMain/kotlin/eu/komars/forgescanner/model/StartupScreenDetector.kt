package eu.komars.forgescanner.model

import kotlin.math.abs

/**
 * Screens Forge Master shows after a long break that block reading (user report 2026-12-05):
 * - the connecting screen ("Łączenie." / "Connecting."): a plain beige sky over the whole upper half;
 * - a popup closed with the game's standard red round X under a white panel, e.g. "Nagroda offline" / "Offline reward".
 * Found by colour and shape only, so it works in every game language. Pixels are ARGB, any resolution.
 */
object StartupScreenDetector {
    sealed interface Result {
        data object None : Result
        data object Connecting : Result
        /** Centre of the red X, in pixels of the analysed frame. */
        data class Popup(val closeX: Int, val closeY: Int) : Result
    }

    fun detect(width: Int, height: Int, pixels: IntArray): Result {
        if (width < 60 || height < 100 || pixels.size < width * height) return Result.None
        if (connecting(width, height, pixels)) return Result.Connecting
        return popupClose(width, height, pixels) ?: Result.None
    }

    private fun r(c: Int) = c shr 16 and 255
    private fun g(c: Int) = c shr 8 and 255
    private fun b(c: Int) = c and 255

    private fun beige(c: Int) = r(c) >= 232 && g(c) >= 212 && b(c) >= 190 && r(c) - b(c) in 12..70
    private fun white(c: Int) = r(c) >= 236 && g(c) >= 236 && b(c) >= 236
    private fun red(c: Int) = r(c) >= 200 && g(c) in 40..140 && b(c) in 40..140 && r(c) - g(c) >= 90 && abs(g(c) - b(c)) <= 40

    /** Connecting: at least 88 % of the upper half is beige sky (a white sun is allowed), and some of it is pure beige. */
    private fun connecting(width: Int, height: Int, pixels: IntArray): Boolean {
        var sky = 0; var beigeOnly = 0; var total = 0
        val step = maxOf(1, width / 90)
        for (y in height * 5 / 100 until height * 55 / 100 step step) for (x in 0 until width step step) {
            val c = pixels[y * width + x]; total++
            if (beige(c)) { sky++; beigeOnly++ } else if (white(c)) sky++
        }
        return total > 0 && sky >= total * 88 / 100 && beigeOnly >= total * 55 / 100
    }

    /**
     * The round red close button: a red blob in the lower-middle part of the screen, about as wide as tall, with the
     * white X in its middle, sitting on the bottom edge of a white panel (white just above it on both sides).
     */
    private fun popupClose(width: Int, height: Int, pixels: IntArray): Result.Popup? {
        val step = maxOf(1, width / 270)
        val y0 = height * 55 / 100; val y1 = height * 92 / 100; val x0 = width * 30 / 100; val x1 = width * 70 / 100
        val rows = IntArray(height); val cols = IntArray(width)
        for (y in y0 until y1 step step) for (x in x0 until x1 step step) if (red(pixels[y * width + x])) { rows[y]++; cols[x]++ }
        // The button is the biggest red run; small badges (red dots on other buttons) fall under the threshold.
        fun run(counts: IntArray): IntRange? {
            val peak = counts.indices.maxByOrNull { counts[it] } ?: return null
            if (counts[peak] < 4) return null
            val limit = maxOf(2, counts[peak] / 4)
            var a = peak; var b = peak
            while (a - step >= 0 && counts[a - step] >= limit) a -= step
            while (b + step < counts.size && counts[b + step] >= limit) b += step
            return a..b
        }
        val rowRun = run(rows) ?: return null; val colRun = run(cols) ?: return null
        val top = rowRun.first; val bottom = rowRun.last; val left = colRun.first; val right = colRun.last
        var count = 0; var sumX = 0L; var sumY = 0L
        for (y in top..bottom step step) for (x in left..right step step) if (red(pixels[y * width + x])) { count++; sumX += x; sumY += y }
        if (count == 0) return null
        val blobW = right - left + 1; val blobH = bottom - top + 1
        if (blobW < width * 7 / 100 || blobW > width * 22 / 100) return null
        if (blobH * 10 < blobW * 7 || blobH * 10 > blobW * 13) return null
        val fill = count.toLong() * step * step * 100 / (blobW.toLong() * blobH)
        if (fill < 45) return null // a ring or scattered red is not the button
        val cx = (sumX / count).toInt(); val cy = (sumY / count).toInt()
        if (abs(cx - width / 2) > width * 8 / 100) return null
        // The white X inside.
        var inner = 0; var innerTotal = 0
        val rx = blobW / 5; val ry = blobH / 5
        for (y in cy - ry..cy + ry) for (x in cx - rx..cx + rx) { innerTotal++; if (white(pixels[y * width + x])) inner++ }
        if (inner * 100 < innerTotal * 12) return null
        // White panel just above the button, left and right of it.
        val panelY = top - blobH / 3
        if (panelY < 0) return null
        var panel = 0; var panelTotal = 0
        for (x in width * 15 / 100 until width * 85 / 100 step step) {
            if (x in left - blobW / 4..right + blobW / 4) continue
            panelTotal++; if (white(pixels[panelY * width + x])) panel++
        }
        if (panelTotal == 0 || panel * 100 < panelTotal * 75) return null
        return Result.Popup(cx, cy)
    }
}
