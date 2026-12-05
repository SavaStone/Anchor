package app.opora.reports

import app.opora.data.db.DoseLogEntity
import app.opora.data.db.JournalEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ReportPeriodTest {
    private val today = LocalDate.of(2026, 12, 5)
    private fun note(day: LocalDate) = JournalEntity(entryDate = day.toEpochDay())

    @Test
    fun journalPreviewAndExportShareInclusiveBoundariesIncludingLegacyNotes() {
        val start = today.minusDays(29)
        val legacy = JournalEntity(createdAt = start.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())
        val first = note(start)
        val last = note(today)
        val entries = listOf(note(start.minusDays(1)), first, legacy, last, note(today.plusDays(1)))
        assertEquals(listOf(first, legacy, last), entries.inReportPeriod(start, today))
    }

    @Test
    fun allTimeIncludesEarlierJournalAndDoseHistoryWithoutMoodEntries() {
        val journal = listOf(note(today.minusDays(300)))
        val notesOnly = summarizeReport(emptyList(), emptyList(), journal)
        assertTrue(notesOnly.journalOnly)
        assertEquals(today.minusDays(300).toEpochDay(), notesOnly.firstDay)
        val dose = DoseLogEntity(medicationId = "m", medicationName = "M", scheduledTime = "10:00",
            scheduledAt = 0L, scheduledDate = today.minusDays(400).toEpochDay(), dosage = "", color = 0L)
        val mixed = summarizeReport(emptyList(), listOf(dose), journal)
        assertFalse(mixed.journalOnly)
        assertEquals(dose.scheduledDate, mixed.firstDay)
        assertFalse(summarizeReport(emptyList(), emptyList(), emptyList()).hasData)
    }
}
