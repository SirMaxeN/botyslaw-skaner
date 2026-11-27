package eu.komars.forgescanner.vision

import eu.komars.forgescanner.model.GameNumberParser

/** Multiple OCR passes may locate the same number at slightly different coordinates. */
object OcrChoices {
    fun label(candidate: OcrCandidate, formatInteger: (Long) -> String): String {
        val parsed = GameNumberParser.parse(GameNumberParser.cleanSuffixes(candidate.sourceText))
        if (parsed?.abbreviated == true && parsed.wholeValueOrNull() == candidate.value) return parsed.source
        return (if (candidate.approximate) "≈ " else "") + formatInteger(candidate.value)
    }

    fun unique(candidates: List<OcrCandidate>, isCost: Boolean): List<OcrCandidate> = candidates
        .filter { !isCost || it.value > 0 }
        .sortedWith(compareBy<OcrCandidate> { it.approximate }.thenByDescending { it.confidence })
        .distinctBy { it.value }
        .take(20)
}
