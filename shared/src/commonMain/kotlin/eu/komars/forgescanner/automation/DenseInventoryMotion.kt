package eu.komars.forgescanner.automation

import eu.komars.forgescanner.model.GrayScrollFrame
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.roundToInt

/** Matches nearby frames, using observed motion direction when a drag crosses half a row. */
internal class DenseInventoryMotion(initialPitch: Double, private val replay: Boolean) {
    private var pitch = initialPitch
    private var previous: GrayScrollFrame? = null
    private var lastInputNanos: Long? = null
    private var firstRowBottom: Int? = null
    private var offset = 0.0
    private var tail: Long? = null
    private var bridgedTail: Long? = null
    private var bridgedOffset = 0.0
    private var movingInputGaps = 0
    private var rejected = 0
    private var frames = 0
    private var movingGaps = 0
    private var recentShift = 0.0
    private var phaseWeights: Array<DoubleArray>? = null
    private var lastPhase: Double? = null
    private var phaseTravel = 0.0
    private var phaseGaps = 0
    private var phaseNearHalfRow = 0
    private var recoveredMatches = 0
    private var phaseTail: Long? = null

    val hasLongTravel: Boolean get() = offset > pitch * 6
    val diagnostic: String get() = "denseFrames=$frames,denseRejected=$rejected,denseMovingGaps=$movingGaps,movingInputGaps=$movingInputGaps,denseRows=${(offset / pitch).roundToInt()},pitchTenths=${(pitch * 10).roundToInt()},phaseGaps=$phaseGaps,phaseNearHalfRow=$phaseNearHalfRow,recoveredMatches=$recoveredMatches"

    fun offer(frame: GrayScrollFrame) {
        val prior = previous
        val inputGap = lastInputNanos?.let { (frame.timestampNanos - it) / 1_000_000 } ?: 0
        lastInputNanos = frame.timestampNanos
        previous = frame
        frames++
        val first = firstRowBottom ?: firstOccupiedBottom(frame)?.also {
            firstRowBottom = it
            pitch = measureInitialPitch(frame) ?: pitch
        }
        val gridShift = if (replay && first != null) trackGridPhase(frame, inputGap) else null
        if (prior != null) {
            val elapsed = (frame.timestampNanos - prior.timestampNanos) / 1_000_000
            val maxShift = (pitch * .46).toInt().coerceAtLeast(3)
            val limit = (4 + elapsed * .46).toInt().coerceIn(3, maxShift)
            val extended = (pitch * .65).toInt().coerceAtLeast(limit)
            val forward = if (recentShift >= pitch * .20 && elapsed <= 70) extended else limit
            val backward = if (recentShift <= -pitch * .20 && elapsed <= 70) extended else limit
            val move = displacement(prior, frame, backward, forward)
                ?: gridShift?.takeIf { elapsed == inputGap && inputGap in 1..50 && abs(it) < pitch * .43 }
                    ?.let { shift ->
                        val center = shift.roundToInt()
                        val radius = (pitch * .12).roundToInt().coerceAtLeast(3)
                        // The grid can suggest a wider search, but the pixel
                        // matcher must still verify the proposed displacement.
                        match(prior, frame, center - radius, center + radius, shift)
                            ?.also { recoveredMatches++ }
                    }
            if (move == null) {
                rejected++
            } else if (elapsed > 100 && abs(move) > pitch * .10) {
                movingGaps++
                if (inputGap > 100) movingInputGaps++
                else bridgedOffset += move
                recentShift = 0.0
            } else {
                // Preserve the negative pull at the top so the rebound does not add a row.
                offset += move
                // Keep comparing to the same image until slow motion rises above compression noise.
                if (move == 0.0 && elapsed <= 70) previous = prior
                recentShift = move
            }
        }
        if (hasLongTravel && first != null) {
            val bottom = lastOccupiedBottom(frame) ?: return
            val occupied = trailingCells(frame, bottom)
            if (occupied in 1..4 && frame.height - bottom >= 3) {
                updateTail(first, bottom, occupied)
            }
        }
    }

    fun confirmEnd(frame: GrayScrollFrame) {
        val first = firstRowBottom ?: return
        val bottom = lastOccupiedBottom(frame) ?: return
        val occupied = trailingCells(frame, bottom)
        if (occupied > 0) updateTail(first, bottom, occupied)
    }

    private fun updateTail(first: Int, bottom: Int, occupied: Int) {
        fun countAt(travel: Double): Long = ((travel + bottom - first) / pitch).roundToInt() * 5L + occupied
        tail = countAt(offset)
        bridgedTail = countAt(offset + bridgedOffset)
        if (lastPhase != null) phaseTail = countAt(phaseTravel)
    }

    private fun trackGridPhase(frame: GrayScrollFrame, inputGap: Long): Double? {
        // The dominant spatial frequency gives the position within a row.
        // Taper the viewport edges so entering and leaving rows contribute less.
        val weights = phaseWeights ?: Array(2) { component ->
            DoubleArray(frame.height) { y ->
                val taper = .5 - .5 * cos(2 * PI * y / (frame.height - 1))
                val angle = 2 * PI * y / pitch
                taper * if (component == 0) cos(angle) else sin(angle)
            }
        }.also { phaseWeights = it }
        var real = 0.0
        var imaginary = 0.0
        for (y in 0 until frame.height) {
            var ink = 0
            for (x in 8 until frame.width - 8) if (frame.pixel(x, y) < 185) ink++
            real += ink * weights[0][y]
            imaginary += ink * weights[1][y]
        }
        if (inputGap > 100) phaseGaps++
        if (real * real + imaginary * imaginary < frame.width.toDouble() * frame.width) {
            phaseGaps++
            lastPhase = null
            return null
        }
        val phase = atan2(imaginary, real)
        val shift = lastPhase?.let { prior ->
            val angle = prior - phase
            atan2(sin(angle), cos(angle)) * pitch / (2 * PI)
        }
        lastPhase = phase
        if (shift != null) {
            phaseTravel += shift
            if (abs(shift) >= pitch * .43) phaseNearHalfRow++
        }
        return shift
    }

    fun estimate(useGridPhase: Boolean): Long? = tail?.takeIf {
        hasLongTravel && frames >= 30 && rejected <= maxOf(4, frames / 30) &&
            movingGaps <= maxOf(2, frames / 100)
    }?.let { baseline ->
        // Missing frames make the number of whole rows unobservable. Keep the
        // original match when cadence or the independent estimate disagrees.
        phaseTail?.takeIf {
            useGridPhase && phaseGaps <= 1 && abs(it - baseline) <= 30
        } ?: baseline
    }

    // A retained still frame can span several valid inputs. Accumulate its later
    // displacement for manual review while preserving the stricter primary estimate.
    fun candidate(): Long? = bridgedTail?.takeIf {
        hasLongTravel && frames >= 30 && rejected <= maxOf(8, frames / 20) &&
            movingInputGaps <= maxOf(3, frames / 50)
    } ?: phaseTail?.takeIf { count ->
        // Only offer the independent estimate for manual verification when
        // the grid was visible continuously and rarely moved by half a row.
        replay && hasLongTravel && frames >= 30 && phaseGaps == 0 &&
            phaseNearHalfRow <= maxOf(2, frames / 200) && count > 0
    }

    private fun displacement(old: GrayScrollFrame, next: GrayScrollFrame, backward: Int, forward: Int): Double? {
        val expected = if (forward != backward) recentShift else 0.0
        return match(old, next, -backward, forward, expected)
    }

    private fun match(old: GrayScrollFrame, next: GrayScrollFrame, minShift: Int, maxShift: Int,
                      expected: Double): Double? {
        val top = next.height / 10 + maxOf(0, -minShift)
        val bottom = next.height * 9 / 10 - maxOf(0, maxShift)
        val scores = DoubleArray(maxShift - minShift + 1)
        var best = 0
        var bestError = Double.POSITIVE_INFINITY
        for (shift in minShift..maxShift) {
            var error = 0L
            var samples = 0
            for (y in top until bottom step 2) for (x in 5 until next.width - 5 step 5) {
                error += abs(old.pixel(x, y + shift) - next.pixel(x, y))
                samples++
            }
            val index = shift - minShift
            scores[index] = error.toDouble() / samples.coerceAtLeast(1)
            val value = scores[index] + abs(shift - expected) * .035
            if (value < bestError) {
                best = index
                bestError = value
            }
        }
        if (best == 0 || best == scores.lastIndex || scores[best] > 24) return null
        if (0 in minShift..maxShift && scores[-minShift] - scores[best] < .25) return 0.0
        val a = scores[best - 1]
        val b = scores[best]
        val c = scores[best + 1]
        val curvature = a - 2 * b + c
        val fraction = if (curvature > .1) (.5 * (a - c) / curvature).coerceIn(-.5, .5) else 0.0
        return best + minShift + fraction
    }

    private fun rowHasInk(frame: GrayScrollFrame, y: Int): Boolean {
        var dark = 0
        for (x in 8 until frame.width - 8) if (frame.pixel(x, y) < 185) dark++
        return dark >= maxOf(5, frame.width / 29)
    }

    private fun measureInitialPitch(frame: GrayScrollFrame): Double? {
        val starts = mutableListOf<Int>()
        var runStart = 0
        var runLength = 0
        for (y in 0 until frame.height) {
            if (rowHasInk(frame, y)) {
                if (runLength == 0) runStart = y
                if (++runLength == 4) starts += runStart
            } else {
                runLength = 0
            }
        }
        val spacings = starts.zipWithNext { upper, lower -> lower - upper }
            .filter { it.toDouble() in pitch * .86..pitch * 1.14 }
        if (spacings.size < 3) return null
        val measured = spacings.average()
        return measured.takeIf { abs(it - pitch) <= pitch * .06 }
    }

    private fun firstOccupiedBottom(frame: GrayScrollFrame): Int? {
        val start = (0 until frame.height).firstOrNull { rowHasInk(frame, it) } ?: return null
        if (start > pitch * .6) return null
        var last = start
        for (y in start until minOf(frame.height, start + (pitch * 1.15).toInt())) {
            if (rowHasInk(frame, y)) last = y
            else if (y - last >= maxOf(3, (pitch * .12).toInt())) break
        }
        return last.takeIf { it - start >= pitch * .4 }
    }

    private fun lastOccupiedBottom(frame: GrayScrollFrame): Int? =
        (frame.height - 1 downTo 0).firstOrNull { rowHasInk(frame, it) }

    private fun trailingCells(frame: GrayScrollFrame, bottom: Int): Int {
        val top = (bottom - (pitch * .63).roundToInt()).coerceAtLeast(0)
        val cells = BooleanArray(5) { column ->
            val left = column * frame.width / 5
            val right = (column + 1) * frame.width / 5
            val inset = (right - left) / 6
            var ink = 0
            for (y in top..bottom) for (x in left + inset until right - inset) {
                if (frame.pixel(x, y) < 185) ink++
            }
            ink >= maxOf(18, (bottom - top + 1) * (right - left) / 28)
        }
        val prefix = cells.takeWhile { it }.size
        return if (cells.drop(prefix).none { it }) prefix else 0
    }
}
