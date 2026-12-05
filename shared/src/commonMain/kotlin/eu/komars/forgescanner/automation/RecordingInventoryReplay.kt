package eu.komars.forgescanner.automation

import eu.komars.forgescanner.model.GameScreenKind
import eu.komars.forgescanner.model.PixelRegion
import kotlin.math.roundToInt

data class RecordingInventoryClip(val key: String, val width: Int, val height: Int, val pitch: Double)

/** Replays cropped grayscale frames outside the broadcast process. */
class RecordingInventoryReplay(clip: RecordingInventoryClip) {
    private val inventory = RecordingInventory(
        if (clip.key == "mounts") GameScreenKind.MOUNTS else GameScreenKind.PETS,
        clip.key, if (clip.key == "mounts") 1 else 3, clip.width, clip.height,
        PixelRegion(0, 0, clip.width, clip.height), clip.pitch.roundToInt().coerceAtLeast(8), clip.pitch,
        replayFullSequence = true
    )

    fun offer(pixels: ByteArray, nowMillis: Long) = inventory.offerCrop(pixels, nowMillis)

    fun finish(): RecordingValue? = inventory.finish()

    val suggestion: Long? get() = inventory.suggestion()

    val diagnostic: String? get() = inventory.diagnostic
}
