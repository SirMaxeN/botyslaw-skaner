package eu.komars.forgescanner.automation

import eu.komars.forgescanner.model.*
import kotlin.math.roundToInt

/** Player opens the top of the list, scrolls slowly, and signals its end by leaving the screen. */
internal class RecordingInventory(
    val kind: GameScreenKind, val key: String, private val baseCount: Int,
    private val width: Int, private val height: Int, private val region: PixelRegion, private val rowHeight: Int
) {
    private val session = ScrollAnalysisSession(5, rowHeight)
    private val end = InventoryEndDetector()
    private val matcher = ScrollSequenceAnalyzer()
    private var settledReference: GrayScrollFrame? = null
    private var stillSinceMillis = 0L
    private var endVisible = false
    var isSettling = true
        private set

    val status: String get() = when {
        endVisible -> "end_visible"
        isSettling -> "settling"
        else -> "ready_to_scroll"
    }

    fun instruction(): String = when {
        endVisible -> "Wykryto koniec listy. Zamknij ją, żeby zapisać wynik."
        isSettling -> "Zatrzymaj listę na chwilę, aż Botysław da sygnał."
        else -> "Przewiń powoli o 3–4 rzędy. Zostaw co najmniej jeden wspólny rząd i zatrzymaj listę."
    }

    fun offer(w: Int, h: Int, pixels: IntArray, nowMillis: Long) {
        if (w != width || h != height) return
        val frame = GrayScrollFrame(region.width, region.height, ByteArray(region.width * region.height) { index ->
            gray(pixels[(region.top + index / region.width) * w + region.left + index % region.width])
        }, timestampNanos = nowMillis * 1_000_000)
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
        if (result.failureFrame != null || result.uncertainFrames > 0 || result.count < baseCount) return null
        return RecordingValue(key, result.count - baseCount, !endVisible)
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
