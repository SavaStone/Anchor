package app.opora.reports

import app.opora.data.db.DoseLogEntity
import app.opora.data.db.JournalEntity
import app.opora.data.db.MoodEntity
import app.opora.data.db.journalDate
import java.time.LocalDate

internal fun List<JournalEntity>.inReportPeriod(from: LocalDate, to: LocalDate) =
    filter { it.journalDate() in from..to }

internal data class ReportSummary(
    val moodCount: Int,
    val averageMood: Double?,
    val doseCount: Int,
    val journalCount: Int,
    val firstDay: Long?
) {
    val journalOnly: Boolean get() = journalCount > 0 && moodCount == 0 && doseCount == 0
    val hasData: Boolean get() = firstDay != null
}

internal fun summarizeReport(
    moods: List<MoodEntity>,
    doses: List<DoseLogEntity>,
    journal: List<JournalEntity>
) = ReportSummary(
    moodCount = moods.size,
    averageMood = moods.map { it.mood }.average().takeUnless { it.isNaN() },
    doseCount = doses.size,
    journalCount = journal.size,
    firstDay = listOfNotNull(
        moods.minOfOrNull { it.date },
        doses.minOfOrNull { it.scheduledDate },
        journal.minOfOrNull { it.journalDate().toEpochDay() }
    ).minOrNull()
)
