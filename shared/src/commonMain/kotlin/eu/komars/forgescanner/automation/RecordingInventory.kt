package eu.komars.forgescanner.automation

import eu.komars.forgescanner.model.*
import kotlin.math.roundToInt

/** Tracks the list from the top and uses the held final rows to refine the estimate. */
internal class RecordingInventory(
    val kind: GameScreenKind, val key: String, private val baseCount: Int,
    private val width: Int, private val height: Int, private val region: PixelRegion, private val rowHeight: Int
) {
    private val session = ScrollAnalysisSession(5, rowHeight, allowEstimation = true)
    private val end = InventoryEndDetector()
    private val matcher = ScrollSequenceAnalyzer()
    private var settledReference: GrayScrollFrame? = null
    private var firstFrame: GrayScrollFrame? = null
    private var latestFrame: GrayScrollFrame? = null
    var diagnostic: String? = null
        private set
    private var stillSinceMillis = 0L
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
        val frame = GrayScrollFrame(region.width, region.height, ByteArray(region.width * region.height) { index ->
            gray(pixels[(region.top + index / region.width) * w + region.left + index % region.width])
        }, timestampNanos = nowMillis * 1_000_000)
        if (firstFrame == null) firstFrame = frame
        latestFrame = frame
        session.offer(frame)
        val endStatus = end.observe(frame, rowHeight, nowMillis)
        endVisible = endStatus == InventoryEndDetector.Status.VISIBLE_END
        val reference = settledReference
        if (reference == null || !matcher.repeatedCapture(reference, frame)) {
            settledReference = frame
            stillSinceMillis = nowMillis
        }
        isSettling = !endVisible && (endStatus == InventoryEndDetector.Status.CHECKING || nowMillis - stillSinceMillis < 900)
    }

    fun finish(): RecordingValue? {
        val result = session.finish()
        diagnostic = "$key:frames=${result.frames},gap=${result.largestGapMillis},uncertain=${result.uncertainFrames},inferred=${result.inferredRows},lowConfidence=${result.lowConfidence},end=$endVisible"
        val first = firstFrame
        val last = latestFrame
        if (kind == GameScreenKind.MOUNTS && endVisible && first != null && last != null &&
            matcher.repeatedCapture(first, last)) {
            val visibleCells = InventoryRowAccumulator(5, rowHeight)
            visibleCells.observe(last, 0.0)
            if (visibleCells.count == 1L && visibleCells.lastOccupiedRow == 0) return RecordingValue(key, 0, false)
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

        fun begin(kind: GameScreenKind, detector: GameUiGeometryDetector, width: Int, height: Int, pixels: IntArray): RecordingInventory? {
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
            return RecordingInventory(kind, target.second, target.third, width, height, region, grid.rowHeight.roundToInt().coerceAtLeast(8))
        }
    }
}
