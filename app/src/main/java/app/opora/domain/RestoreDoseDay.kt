package app.opora.domain

import app.opora.data.db.DoseLogEntity
import app.opora.data.db.MedicationEntity
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@Serializable
internal data class RestoredDose(val previous: DoseLogEntity?, val applied: DoseLogEntity) {
    fun canUndo(current: DoseLogEntity?, date: Long): Boolean =
        current == applied && applied.scheduledDate == date && !applied.isPrn &&
            applied.status == "taken" && (previous == null || (
                previous.id == applied.id && previous.medicationId == applied.medicationId &&
                    previous.scheduledDate == date && previous.scheduledTime == applied.scheduledTime &&
                    !previous.isPrn && previous.status != "taken"
                ))
}

internal fun dosesToRestore(
    date: LocalDate,
    slots: List<Pair<MedicationEntity, LocalDateTime>>,
    history: List<DoseLogEntity>,
    now: LocalDateTime,
    zone: ZoneId
): List<RestoredDose> {
    val day = date.toEpochDay()
    val timestamp = now.atZone(zone).toInstant().toEpochMilli()
    val existing = history.filter { it.scheduledDate == day && !it.isPrn }
        .associateBy { it.medicationId to it.scheduledTime }
    return slots.mapNotNull { (med, at) ->
        if (at.toLocalDate() != date || at > now) return@mapNotNull null
        val time = at.toLocalTime().hhmm()
        val previous = existing[med.id to time]
        if (previous?.status == "taken") return@mapNotNull null
        val log = previous ?: DoseLogEntity(
            id = DoseLogEntity.scheduledId(med.id, day, time),
            medicationId = med.id, medicationName = med.name, dosage = med.dosage,
            color = med.color, scheduledDate = day, scheduledTime = time,
            scheduledAt = at.atZone(zone).toInstant().toEpochMilli(), createdAt = timestamp
        )
        // The user confirms intake for the day, without specifying the time it happened.
        RestoredDose(previous, log.copy(status = "taken", takenAt = null, snoozeUntil = null, updatedAt = timestamp))
    }
}
