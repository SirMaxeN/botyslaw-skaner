package eu.komars.forgescanner.ui

import eu.komars.forgescanner.ui.tutorial.BotyslawLines
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BotyslawRemindersTest {
    @Test fun saturdayAndSundayRemindOfWarDaySixFirst() {
        val saturday = BotyslawLines.reminders(LocalDate.of(2026, 12, 5))
        assertTrue(saturday.first().text.contains("jutro (w niedzielę) jest 6. dzień wojny"))
        val sunday = BotyslawLines.reminders(LocalDate.of(2026, 12, 6))
        assertTrue(sunday.first().text.contains("dziś jest 6. dzień wojny"))
        assertTrue(sunday.first().text.contains("wyznaczonego przeciwnika"))
    }

    @Test fun weekdaysHaveNoWarDaySixReminder() {
        for (day in 7..11) {
            val lines = BotyslawLines.reminders(LocalDate.of(2026, 12, day))
            assertTrue(lines.none { it.text.contains("6. dzień wojny") })
        }
        // Tuesday: research on Wednesday (tomorrow) only.
        assertEquals(1, BotyslawLines.reminders(LocalDate.of(2026, 12, 8)).size)
    }
}
