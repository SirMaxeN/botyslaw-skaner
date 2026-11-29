package eu.komars.forgescanner.automation

import eu.komars.forgescanner.battle.GameDigitFont

/** Verifies the summon multiplier independently of the price. */
class RecordingCostReader(bundled: String, learned: String) {
    private val reference = GameDigitFont.decode(bundled)
    private var examples = GameDigitFont.decode(learned).filter { GameDigitFont.plausible(it, reference) }
    private val samples get() = reference + examples

    fun readHammerCounter(width: Int, height: Int, pixels: IntArray): String? =
        GameDigitFont.readCounterShape(width, height, pixels, samples)?.toString()

    fun readMountKeys(width: Int, height: Int, pixels: IntArray): String? {
        val digits = crop(width, height, pixels, .34, .27, .91, .78) ?: return null
        return GameDigitFont.readCounterShape(digits.width, digits.height, digits.pixels, samples)?.toString()
    }

    fun read(key: String, width: Int, height: Int, pixels: IntArray): String? {
        val multiplier = verifiedMultiplier(key, width, height, pixels) ?: return null
        val value = sequenceOf(.40, .45).mapNotNull { left ->
            val amount = crop(width, height, pixels, left, .49, .98, .96) ?: return@mapNotNull null
            GameDigitFont.readCounterShape(amount.width, amount.height, amount.pixels, samples)
                ?.takeIf { it > 0 }
        }.firstOrNull() ?: return null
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
        val read = sequenceOf(.63, .74).mapNotNull { left ->
            val label = crop(width, height, pixels, left, .04, .98, .49) ?: return@mapNotNull null
            GameDigitFont.readCounterShape(label.width, label.height, label.pixels, samples)
        }.firstOrNull() ?: return null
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
