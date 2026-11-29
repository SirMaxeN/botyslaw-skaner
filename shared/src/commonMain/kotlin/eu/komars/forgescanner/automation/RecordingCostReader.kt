package eu.komars.forgescanner.automation

import eu.komars.forgescanner.battle.GameDigitFont

/** Verifies the summon multiplier independently of the price. */
class RecordingCostReader(bundled: String, learned: String) {
    private val reference = GameDigitFont.decode(bundled)
    private var examples = GameDigitFont.decode(learned).filter { GameDigitFont.plausible(it, reference) }
    private val samples get() = reference + examples

    fun read(key: String, width: Int, height: Int, pixels: IntArray): String? {
        val multiplier = verifiedMultiplier(key, width, height, pixels) ?: return null
        val amount = price(width, height, pixels) ?: return null
        val value = GameDigitFont.readCounterShape(amount.width, amount.height, amount.pixels, samples)
            ?.takeIf { it > 0 } ?: return null
        return "x$multiplier\n$value"
    }

    fun learn(key: String, width: Int, height: Int, pixels: IntArray, value: Long): String? {
        verifiedMultiplier(key, width, height, pixels) ?: return null
        val amount = price(width, height, pixels) ?: return null
        val fresh = GameDigitFont.learnCounter(amount.width, amount.height, amount.pixels, value)
        if (fresh.isEmpty() || fresh.any { !GameDigitFont.plausible(it, reference) }) return null
        examples = (examples + fresh).distinct().takeLast(120)
        return GameDigitFont.encode(examples)
    }

    private fun verifiedMultiplier(key: String, width: Int, height: Int, pixels: IntArray): Long? {
        val expected = when (key) {
            "mount_cost" -> 1L
            "skill_cost_x5" -> 5L
            else -> return null
        }
        val label = crop(width, height, pixels, .63, .04, .98, .49) ?: return null
        val read = GameDigitFont.readCounterShape(label.width, label.height, label.pixels, samples)
            ?: return null
        return expected.takeIf { it == read }
    }

    private fun price(width: Int, height: Int, pixels: IntArray) =
        crop(width, height, pixels, .40, .49, .96, .96)

    private data class Crop(val width: Int, val height: Int, val pixels: IntArray)

    private fun crop(width: Int, height: Int, pixels: IntArray, left: Double, top: Double,
                     right: Double, bottom: Double): Crop? {
        if (width < 24 || height < 20 || width.toLong() * height != pixels.size.toLong()) return null
        val x = (left * width).toInt()
        val y = (top * height).toInt()
        val w = (right * width).toInt() - x
        val h = (bottom * height).toInt() - y
        return Crop(w, h, IntArray(w * h) { i -> pixels[(y + i / w) * width + x + i % w] })
    }
}
