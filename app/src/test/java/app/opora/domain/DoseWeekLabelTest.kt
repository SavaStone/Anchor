package app.opora.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class DoseWeekLabelTest {
    private val today = LocalDate.of(2026, 12, 5)
    private val ru = Locale.forLanguageTag("ru")

    @Test fun oneMonthUsesOneMonthName() {
        val week = LocalDate.of(2026, 11, 9)
        assertEquals("9–15 ноября", week.doseWeekLabel(today, ru))
        assertEquals("Nov 9–15", week.doseWeekLabel(today, Locale.ENGLISH))
    }

    @Test fun weeksCrossingMonthOrYearIdentifyBothEnds() {
        val november = LocalDate.of(2026, 11, 30)
        assertEquals("30 ноября – 6 декабря", november.doseWeekLabel(today, ru))
        assertEquals("Nov 30 – Dec 6", november.doseWeekLabel(today, Locale.ENGLISH))
        val december = LocalDate.of(2025, 12, 29)
        assertEquals("29 декабря 2025 – 4 января 2026", december.doseWeekLabel(today, ru))
        assertEquals("Dec 29, 2025 – Jan 4, 2026", december.doseWeekLabel(today, Locale.ENGLISH))
    }

    @Test fun olderWeeksShowTheirYearOnce() {
        val week = LocalDate.of(2025, 11, 10)
        assertEquals("10–16 ноября 2025", week.doseWeekLabel(today, ru))
        assertEquals("Nov 10–16, 2025", week.doseWeekLabel(today, Locale.ENGLISH))
    }
}
