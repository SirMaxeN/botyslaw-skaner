package eu.komars.forgescanner.model

/**
 * The game's number abbreviations, in one place. "q" (10^15) follows "t"; fan tools that read the game's cards
 * use the same letter. What the game shows above "q" is not confirmed, so only the unambiguous two-letter
 * short-scale names are accepted there. A lone "Q" is always 10^15: OCR cannot tell it from "q".
 */
object GameUnits {
    private val exponents = mapOf("k" to 3, "m" to 6, "b" to 9, "t" to 12, "q" to 15,
        "qa" to 15, "qi" to 18, "sx" to 21, "sp" to 24)

    /** Lowercase regex alternation; use it with IGNORE_CASE or on normalized text. */
    const val PATTERN = "(?:qa|qi|sx|sp|[kmbtq])"

    /** Power of ten for a suffix in any case, 0 for no suffix, null for an unknown one. */
    fun exponent(suffix: String): Int? = if (suffix.isEmpty()) 0 else exponents[suffix.lowercase()]
}
