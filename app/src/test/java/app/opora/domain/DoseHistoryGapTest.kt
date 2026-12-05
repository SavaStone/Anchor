package app.opora.domain

import app.opora.data.db.MedicationEntity
import app.opora.data.db.MedicationPauseEntity
import app.opora.data.db.ScheduleSnapshotEntity
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class DoseHistoryGapTest {
    private val today = LocalDate.of(2026, 12, 5)
    private val start = today.minusWeeks(5).startOfDoseWeek()
    private val zone = ZoneId.systemDefault()
    private val med = MedicationEntity(id = "course", name = "Course", startDate = start.toEpochDay(),
        createdAt = start.atStartOfDay(zone).toInstant().toEpochMilli(), timesCsv = "18:00")
    private val prior = ScheduleSnapshotEntity(date = start.toEpochDay(), medicationId = med.id,
        scheduleType = "weekly", weekdaysCsv = "1,3", timesCsv = "08:00")

    @Test fun missingWeeksUseTheEarlierRegimenAndCanBeCreditedAndUndone() {
        val monday = today.startOfDoseWeek().minusWeeks(3)
        val snapshots = listOf(prior, prior.copy(date = start.plusDays(1).toEpochDay(), timesCsv = ""),
            prior.copy(date = today.toEpochDay(), timesCsv = "18:00", scheduleType = "daily"))
        val history = DoseDayHistory(listOf(med), emptyList(), snapshots, emptyList(), today, emptySet(), emptySet())
        assertTrue(history.day(monday).burned)
        assertTrue(history.day(monday.plusDays(1)).restDay)
        val plan = DoseDaySchedule(listOf(med), emptyList(), snapshots, emptyList(), today)
        val change = dosesToRestore(monday, plan.slots(monday), emptyList(), today.atStartOfDay(), zone).single()
        assertEquals("08:00", change.applied.scheduledTime)
        assertTrue(change.canUndo(change.applied, monday.toEpochDay()))
        val updated = DoseDayHistory(listOf(med), listOf(change.applied), snapshots, emptyList(),
            today, setOf(monday.toEpochDay()), emptySet())
        assertTrue(updated.day(monday).complete)
        assertTrue(history.day(today.plusDays(1)).restDay)
    }

    @Test fun oneTakenDoseInAMissingWeekDoesNotHideTheEveningDose() {
        val missing = start.plusWeeks(1)
        val snapshot = prior.copy(scheduleType = "daily", timesCsv = "08:00,20:00")
        val morning = app.opora.data.db.DoseLogEntity(medicationId = med.id,
            scheduledDate = missing.toEpochDay(), scheduledTime = "08:00", status = "taken")
        val history = DoseDayHistory(listOf(med), listOf(morning), listOf(snapshot), emptyList(),
            today, emptySet(), emptySet())
        val day = history.day(missing)
        assertTrue(day.burned)
        assertEquals(2, day.expected)
        assertEquals(1, day.taken)
        val plan = DoseDaySchedule(listOf(med), listOf(morning), listOf(snapshot), emptyList(), today)
        assertEquals("20:00", dosesToRestore(missing, plan.slots(missing), listOf(morning),
            today.atStartOfDay(), zone).single().applied.scheduledTime)
    }

    @Test fun unrecordedDaysRespectPauseCourseEndAndAnExplicitEmptySnapshot() {
        val day = start.plusWeeks(1)
        val end = day.plusWeeks(1)
        val pause = MedicationPauseEntity(medicationId = med.id,
            startAt = day.atStartOfDay(zone).toInstant().toEpochMilli(),
            endAt = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
        val history = DoseDayHistory(listOf(med.copy(endDate = end.toEpochDay())), emptyList(),
            listOf(prior, prior.copy(date = day.plusDays(2).toEpochDay(), timesCsv = "")),
            listOf(pause), today, emptySet(), emptySet())
        assertTrue(history.day(day).restDay)
        assertTrue(history.day(day.plusDays(2)).restDay)
        assertTrue(history.day(end).burned)
        assertTrue(history.day(end.plusDays(2)).restDay)
        assertTrue(history.day(start.minusWeeks(1)).restDay)
    }
}
