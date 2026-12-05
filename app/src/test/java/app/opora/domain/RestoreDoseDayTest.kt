package app.opora.domain

import app.opora.data.db.DoseLogEntity
import app.opora.data.db.MedicationEntity
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class RestoreDoseDayTest {
    private val zone = ZoneId.systemDefault()
    private val day = LocalDate.of(2026, 12, 4)
    private val med = MedicationEntity(id = "daily", name = "Morning", timesCsv = "08:00,10:00,12:00,18:00",
        startDate = day.toEpochDay(), createdAt = day.atStartOfDay(zone).toInstant().toEpochMilli())
    private fun log(time: String, status: String) = DoseLogEntity(
        id = "daily-$time", medicationId = med.id, scheduledDate = day.toEpochDay(), scheduledTime = time,
        status = status, dosage = "½", note = "Existing note"
    )

    @Test fun restorePreservesManualHistoryAndLeavesFutureDosesPending() {
        val existing = listOf(log("08:00", "taken"), log("10:00", "skipped"),
            log("12:00", "taken").copy(id = "prn", isPrn = true), log("18:00", "pending"))
        val now = day.atTime(12, 30)
        val schedule = DoseDaySchedule(listOf(med), existing, emptyList(), emptyList(), day)
        val changes = dosesToRestore(day, schedule.slots(day), existing, now, zone)
        assertEquals(listOf("10:00", "12:00"), changes.map { it.applied.scheduledTime })
        assertEquals(existing[1], changes[0].previous)
        assertEquals(existing[1].note, changes[0].applied.note)
        assertEquals("½", changes[0].applied.dosage)
        assertNull(changes[1].previous)
        assertEquals(DoseLogEntity.scheduledId(med.id, day.toEpochDay(), "12:00"), changes[1].applied.id)
        assertTrue(changes.all { it.applied.status == "taken" && it.applied.takenAt == null })
        val result = existing.filterNot { it.id == existing[1].id } + changes.map { it.applied }
        assertTrue(dosesToRestore(day, schedule.slots(day), result, now, zone).isEmpty())
        val streak = doseStreak(listOf(med), result, setOf(day.toEpochDay()), day, now,
            windowDays = 1, maxLookbackDays = 1, legacyForgivenDays = emptySet()).days.single()
        assertTrue(streak.forgiven)
        assertFalse(streak.complete)
        assertEquals(3, streak.taken)
        assertEquals(1, streak.pending)
    }

    @Test fun pastScheduleIsRestoredEvenIfMedicineIsNowAsNeeded() {
        val today = day.plusDays(2)
        val snapshot = app.opora.data.db.ScheduleSnapshotEntity(
            date = day.toEpochDay(), medicationId = med.id, timesCsv = "08:00,10:00"
        )
        val pause = app.opora.data.db.MedicationPauseEntity(
            medicationId = med.id, startAt = day.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        )
        val schedule = DoseDaySchedule(listOf(med.copy(scheduleType = "as_needed")), emptyList(),
            listOf(snapshot), listOf(pause), today)
        val changes = dosesToRestore(day, schedule.slots(day), emptyList(), today.atStartOfDay(), zone)
        assertEquals(listOf("08:00"), changes.map { it.applied.scheduledTime })
        assertTrue(schedule.slots(today).isEmpty())
    }

    @Test fun undoOnlyMatchesTheUneditedDoseForThisDay() {
        val previous = log("10:00", "missed")
        val applied = previous.copy(status = "taken", stockDeducted = 0.5)
        val change = RestoredDose(previous, applied)
        assertTrue(change.canUndo(applied, day.toEpochDay()))
        assertFalse(change.canUndo(applied.copy(note = "changed"), day.toEpochDay()))
        assertFalse(change.canUndo(applied.copy(status = "pending"), day.toEpochDay()))
        assertFalse(change.canUndo(null, day.toEpochDay()))
        assertFalse(change.canUndo(applied, day.minusDays(1).toEpochDay()))
    }
}
