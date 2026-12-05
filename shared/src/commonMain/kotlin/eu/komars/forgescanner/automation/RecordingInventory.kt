package eu.komars.forgescanner.automation

import eu.komars.forgescanner.model.*
import kotlin.math.roundToInt

/** Tracks the list from the top and uses the held final rows to refine the estimate. */
internal class RecordingInventory(
    val kind: GameScreenKind, val key: String, private val baseCount: Int,
    private val width: Int, private val height: Int, val region: PixelRegion, private val rowHeight: Int, val pitch: Double = rowHeight.toDouble(),
    private val countFrames: Boolean = true,
    private val replayFullSequence: Boolean = false
) {
    private val session = ScrollAnalysisSession(5, rowHeight, allowEstimation = true)
    private val end = InventoryEndDetector()
    private val dense = if (kind == GameScreenKind.PETS || (kind == GameScreenKind.MOUNTS && replayFullSequence)) DenseInventoryMotion(pitch, replayFullSequence) else null
    private val matcher = ScrollSequenceAnalyzer()
    private var settledReference: GrayScrollFrame? = null
    private var firstFrame: GrayScrollFrame? = null
    private var latestFrame: GrayScrollFrame? = null
    private var fallbackSuggestion: Long? = null
    var diagnostic: String? = null
        private set
    private var stillSinceMillis = 0L
    private var nextEndCheckMillis = 0L
    var endVisible = false
        private set
    var isSettling = true
        private set

    val status: String get() = when {
        endVisible -> "end_visible"
        isSettling -> "settling"
        else -> "ready_to_scroll"
    }

    fun instruction(): String {
        val name = if (kind == GameScreenKind.MOUNTS) "Wierzchowce" else "Zwierzaki"
        return "$name. Zacznij przewijać powoli od góry. Na końcu przeciągnij listę jeszcze kawałek i przytrzymaj."
    }

    fun offer(w: Int, h: Int, pixels: IntArray, nowMillis: Long) {
        if (w != width || h != height) return
        offerCrop(ByteArray(region.width * region.height) { index ->
            gray(pixels[(region.top + index / region.width) * w + region.left + index % region.width])
        }, nowMillis)
    }

    fun needsEndCheck(nowMillis: Long): Boolean = nowMillis >= nextEndCheckMillis

    fun offerCrop(pixels: ByteArray, nowMillis: Long) {
        if (replayFullSequence && endVisible) return
        val frame = GrayScrollFrame(region.width, region.height, pixels, timestampNanos = nowMillis * 1_000_000)
        if (countFrames) {
            if (firstFrame == null) firstFrame = frame
            latestFrame = frame
            if (replayFullSequence || dense?.hasLongTravel != true) session.offer(frame)
            dense?.offer(frame)
        }
        if ((!countFrames || dense?.hasLongTravel == true) && nowMillis < nextEndCheckMillis) return
        nextEndCheckMillis = nowMillis + 100
        val endStatus = end.observe(frame, rowHeight, nowMillis)
        endVisible = endStatus == InventoryEndDetector.Status.VISIBLE_END
        if (replayFullSequence && endVisible) dense?.confirmEnd(frame)
        if (!countFrames) return
        val reference = settledReference
        if (reference == null || !matcher.repeatedCapture(reference, frame)) {
            settledReference = frame
            stillSinceMillis = nowMillis
        }
        isSettling = !endVisible && (endStatus == InventoryEndDetector.Status.CHECKING || nowMillis - stillSinceMillis < 900)
    }

    fun suggestion(): Long? =
        dense?.candidate()?.takeIf { endVisible }?.minus(baseCount)?.takeIf { it >= 0 } ?: fallbackSuggestion

    fun finish(): RecordingValue? {
        dense?.estimate(endVisible)?.takeIf { kind != GameScreenKind.MOUNTS || endVisible }?.let { count ->
            diagnostic = "$key:${dense.diagnostic},end=$endVisible"
            return RecordingValue(key, count - baseCount, true)
        }
        val result = session.finish()
        if (replayFullSequence) fallbackSuggestion = (result.count - baseCount).takeIf { it > 0 }
        diagnostic = "$key:frames=${result.frames},gap=${result.largestGapMillis},uncertain=${result.uncertainFrames},inferred=${result.inferredRows},lowConfidence=${result.lowConfidence},end=$endVisible"
        val first = firstFrame
        val last = latestFrame
        if (kind == GameScreenKind.MOUNTS && endVisible && first != null && last != null &&
            matcher.repeatedCapture(first, last)) {
            val visibleCells = InventoryRowAccumulator(5, rowHeight)
            visibleCells.observe(last, 0.0)
            if (visibleCells.count == 1L && visibleCells.lastOccupiedRow == 0) return RecordingValue(key, 0, false)
        }
        dense?.let { diagnostic += ",${it.diagnostic}" }
        if (dense?.hasLongTravel == true && (!replayFullSequence || !endVisible || result.failureFrame != null)) {
            return null
        }
        val estimate = result.approximate || result.failureFrame != null || !endVisible
        val count = result.count - baseCount
        if (result.lowConfidence || count < 0 || (count == 0L && estimate)) return null
        return RecordingValue(key, count, estimate)
    }

    companion object {
        private fun gray(color: Int): Byte {
            val red = color ushr 16 and 255
            val green = color ushr 8 and 255
            val blue = color and 255
            return ((red * 299 + green * 587 + blue * 114) / 1000).toByte()
        }

        fun begin(kind: GameScreenKind, detector: GameUiGeometryDetector, width: Int, height: Int, pixels: IntArray, countFrames: Boolean): RecordingInventory? {
            val target = when (kind) {
                GameScreenKind.MOUNTS -> Triple(AutoScanStep.MOUNT_LIST, "mounts", 1)
                GameScreenKind.PETS -> Triple(AutoScanStep.PET_LIST, "pets", 3)
                else -> return null
            }
            val rough = detector.detect(target.first)?.region ?: return null
            val frame = GrayScrollFrame(width, height, ByteArray(pixels.size) { gray(pixels[it]) })
            val grid = GridGeometryDetector().detect(frame, rough, compactViewport = detector.compactTabletLayout) ?: return null
            val region = PixelRegion(grid.region.left, rough.top, grid.region.right, minOf(rough.bottom, grid.region.bottom))
            if (region.width < 20 || region.height < 16) return null
            return RecordingInventory(kind, target.second, target.third, width, height, region, grid.rowHeight.roundToInt().coerceAtLeast(8), grid.rowHeight, countFrames)
        }
    }
}
