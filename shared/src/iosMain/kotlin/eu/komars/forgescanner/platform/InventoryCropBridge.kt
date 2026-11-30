package eu.komars.forgescanner.platform

import eu.komars.forgescanner.automation.GuidedRecordingFlow
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.posix.memcpy

/** Swift Data bridges to NSData. Copy the sampled list in one operation. */
@OptIn(ExperimentalForeignApi::class)
object InventoryCropBridge {
    fun observeEnd(flow: GuidedRecordingFlow, data: NSData, nowMillis: Long) {
        if (data.length == 0uL || data.length > Int.MAX_VALUE.toULong()) return
        val pixels = ByteArray(data.length.toInt())
        pixels.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
        flow.offerInventoryPixels(pixels, nowMillis)
    }
}
