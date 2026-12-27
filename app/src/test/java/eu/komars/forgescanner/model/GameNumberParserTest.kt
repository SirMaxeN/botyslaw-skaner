package eu.komars.forgescanner.model

import org.junit.Assert.*
import org.junit.Test

class GameNumberParserTest {
    @Test fun readsAbbreviationsAndGrouping() {
        assertEquals(9880L, GameNumberParser.parse("9.88k")!!.wholeValueOrNull())
        assertEquals(9880L, GameNumberParser.parse("9,88K")!!.wholeValueOrNull())
        assertEquals(2840L, GameNumberParser.parse("2.84k")!!.wholeValueOrNull())
        assertEquals(1_250_000L, GameNumberParser.parse("1,25m")!!.wholeValueOrNull())
        assertEquals(11026L, GameNumberParser.parse("11 026")!!.wholeValueOrNull())
        assertEquals(11026L, GameNumberParser.parse("11\u202f026")!!.wholeValueOrNull())
        assertEquals(1080L, GameNumberParser.parse("1,080")!!.wholeValueOrNull())
    }

    @Test fun doesNotInventImplicitThousandsFromOcr() {
        assertEquals("9.88", GameNumberParser.parse("9.88")!!.value.toPlainString())
        assertNull(GameNumberParser.parse("9.88")!!.wholeValueOrNull())
        assertEquals(188L, GameNumberParser.parse("188")!!.wholeValueOrNull())
        assertEquals(0L, GameNumberParser.parse("0")!!.wholeValueOrNull())
    }

    @Test fun rejectsUnsafeAndMalformedValues() {
        listOf("-10", "NaN", "Infinity", "1e10", "3+2", "9kfoo", "1.2.3", "1 2 3", "9999999999999999999999").forEach {
            assertNull("Accepted $it", GameNumberParser.parse(it))
        }
    }

    @Test fun readsTrillionsAndNeverCutsALargerNumberShort() {
        assertEquals(1_250_000_000_000L, GameNumberParser.parse("1.25t")!!.wholeValueOrNull())
        // Counters stop at ScanSession.MAX_VALUE: larger values are unread, not shortened to "1".
        listOf("9.1t", "1.2q", "1.2Qa", "1.2qi", "3sx", "3Sp").forEach { assertNull("Accepted $it", GameNumberParser.parse(it)) }
        listOf("1.25t", "1.2q", "1.2Qa", "3sp").forEach {
            assertEquals(listOf(it), GameNumberParser.tokenPattern.findAll(it).map { m -> m.value }.toList())
        }
        assertEquals(listOf("188"), GameNumberParser.tokenPattern.findAll("188 t").map { it.value }.toList())
    }

    @Test fun ocrMisreadsOfTheSuffixAreRepaired() {
        assertEquals("1.25m", GameNumberParser.cleanSuffixes("1.25rn"))
        assertEquals("1.2M", GameNumberParser.cleanSuffixes("1.2IVI"))
        assertEquals("1.2M", GameNumberParser.cleanSuffixes("1.2MI"))
        assertEquals("16.2k", GameNumberParser.cleanSuffixes("16.2|<"))
        assertEquals("Klucze: 16.2k", GameNumberParser.cleanSuffixes("Klucze: 16.2kl"))
        // Words after a number are left alone.
        assertEquals("5 bilety", GameNumberParser.cleanSuffixes("5 bilety"))
        assertEquals("16 mln", GameNumberParser.cleanSuffixes("16 mln"))
        assertEquals("x5 188", GameNumberParser.cleanSuffixes("x5 188"))
    }
}
