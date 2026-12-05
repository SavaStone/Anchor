package app.opora.data

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.opora.data.db.DoseLogEntity
import app.opora.data.db.MedicationEntity
import app.opora.data.db.OporaDatabase
import app.opora.data.prefs.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class MedicationDoseIntegrityTest {
    private lateinit var db: OporaDatabase
    private lateinit var repo: OporaRepository
    private val today: LocalDate = LocalDate.now()

    @Before
    fun setUp() {
        val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, OporaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = OporaRepository(context, db, SettingsRepository(context))
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun seed(
        name: String = "Арипипразол",
        stock: Double? = null,
        startDate: LocalDate = today
    ): MedicationEntity {
        val med = MedicationEntity(
            name = name,
            dosage = "1 таблетка",
            timesCsv = "09:00",
            startDate = startDate.toEpochDay(),
            inventoryCount = stock,
            createdAt = startDate.atStartOfDay(ZoneId.systemDefault())
                .toInstant().toEpochMilli()
        )
        db.medicationDao().upsert(med)
        repo.ensureTodayLogs()
        return med
    }

    @Test
    fun restoringAnUnopenedDayThreeWeeksAgoWritesHistoryAndRefundsOnUndo() = runBlocking {
        val start = today.minusWeeks(4)
        val missing = today.minusWeeks(3)
        val med = seed(stock = 20.0, startDate = start)
        repo.ensureTodayLogs(start)
        val day = missing.toEpochDay()
        assertTrue(db.doseDao().forDay(day).isEmpty())
        assertTrue(db.scheduleSnapshotDao().forDay(day).isEmpty())

        repo.forgiveDoseDay(missing)
        repo.forgiveDoseDay(missing)
        val log = db.doseDao().forDay(day).single()
        assertEquals("09:00", log.scheduledTime)
        assertEquals("taken", log.status)
        assertEquals(19.0, db.medicationDao().byId(med.id)!!.inventoryCount!!, 0.0)

        repo.unforgiveDoseDay(missing)
        assertTrue(db.doseDao().forDay(day).isEmpty())
        assertEquals(20.0, db.medicationDao().byId(med.id)!!.inventoryCount!!, 0.0)
    }

    @Test
    fun restoringDayAndUndoingItCreditsOnlyChangedDosesOnce() = runBlocking {
        val yesterday = today.minusDays(1)
        val med = seed(stock = 20.0, startDate = yesterday)
        db.medicationDao().upsert(med.copy(timesCsv = "08:00,12:00,18:00"))
        repo.ensureTodayLogs(yesterday)
        val day = yesterday.toEpochDay()
        val initial = db.doseDao().forDay(day).sortedBy { it.scheduledTime }
        repo.setDoseStatus(initial[0].id, "taken")
        repo.setDoseStatus(initial[1].id, "skipped", "original note")
        db.doseDao().deleteById(initial[2].id)
        val manual = db.doseDao().byId(initial[0].id)
        val skipped = db.doseDao().byId(initial[1].id)
        coroutineScope {
            List(3) { async(Dispatchers.Default) { repo.forgiveDoseDay(yesterday) } }.awaitAll()
        }
        assertEquals(3, db.doseDao().forDay(day).count { it.status == "taken" })
        assertEquals(17.0, db.medicationDao().byId(med.id)!!.inventoryCount!!, 0.0)
        // A later manual edit must survive undo, even after reopening the repository.
        repo.updateDoseTime(initial[2].id, java.time.LocalTime.of(18, 30))
        val reopened = OporaRepository(repo.appContext, db, SettingsRepository(repo.appContext))
        reopened.unforgiveDoseDay(yesterday)
        reopened.unforgiveDoseDay(yesterday)
        assertEquals(manual, db.doseDao().byId(initial[0].id))
        assertEquals(skipped, db.doseDao().byId(initial[1].id))
        assertEquals("taken", db.doseDao().byId(initial[2].id)!!.status)
        assertEquals(18.0, db.medicationDao().byId(med.id)!!.inventoryCount!!, 0.0)
        assertNull(db.forgivenDoseDayDao().forDay(day))
    }

    @Test
    fun undoAfterMedicationDeletionKeepsTakenDose() = runBlocking {
        val med = seed()
        val dose = db.doseDao().forDay(today.toEpochDay()).single()
        repo.setDoseStatus(dose.id, "taken")

        repo.deleteMedication(med.id)
        repo.setDoseStatus(dose.id, "pending")

        assertNull(db.medicationDao().byId(med.id))
        assertNotNull(db.doseDao().byId(dose.id))
        assertEquals("taken", db.doseDao().byId(dose.id)!!.status)
    }

    @Test
    fun concurrentTakesOfOneDoseDeductStockOnce() = runBlocking {
        val med = seed(stock = 10.0)
        val dose = db.doseDao().forDay(today.toEpochDay()).single()

        coroutineScope {
            (0 until 20).map {
                async(Dispatchers.Default) { repo.setDoseStatus(dose.id, "taken") }
            }.awaitAll()
        }

        assertEquals(9.0, db.medicationDao().byId(med.id)!!.inventoryCount!!, 0.0001)
        assertEquals(1.0, db.doseDao().byId(dose.id)!!.stockDeducted!!, 0.0001)
    }

    @Test
    fun savingMedicationKeepsYesterdaysPendingDose() = runBlocking {
        val med = seed(startDate = today.minusDays(1))
        val yesterday = today.minusDays(1)
        val oldDose = DoseLogEntity(
            id = "old-pending",
            medicationId = med.id,
            medicationName = med.name,
            dosage = med.dosage,
            scheduledDate = yesterday.toEpochDay(),
            scheduledTime = "09:00",
            status = "pending"
        )
        db.doseDao().upsert(oldDose)

        repo.saveMedication(med.copy(notes = "новая заметка"))

        assertTrue(
            db.doseDao().forDay(yesterday.toEpochDay()).any { it.id == oldDose.id }
        )
        assertTrue(
            db.doseDao().forDay(today.toEpochDay()).any {
                it.medicationId == med.id && it.status == "pending"
            }
        )
    }

    @Test
    fun medicationEditKeepsSnoozeForUnchangedSlot() = runBlocking {
        val med = seed()
        val dose = db.doseDao().forDay(today.toEpochDay()).single()
        val until = System.currentTimeMillis() + 600_000L
        db.doseDao().snooze(dose.id, until, System.currentTimeMillis())
        repo.saveMedication(med.copy(name = "Новое название", timesCsv = "09:00,21:00"))
        val kept = db.doseDao().byId(dose.id)!!
        assertEquals(until, kept.snoozeUntil)
        assertEquals("Новое название", kept.medicationName)
    }

    @Test
    fun secondTakenActionKeepsManuallyEditedTime() = runBlocking {
        val med = seed(stock = 5.0)
        val dose = db.doseDao().forDay(today.toEpochDay()).single()
        repo.setDoseStatus(dose.id, "taken")
        repo.updateDoseTime(dose.id, java.time.LocalTime.of(7, 45))
        val time = db.doseDao().byId(dose.id)!!.takenAt
        repo.setDoseStatus(dose.id, "taken")
        assertEquals(time, db.doseDao().byId(dose.id)!!.takenAt)
        assertEquals(4.0, db.medicationDao().byId(med.id)!!.inventoryCount!!, 0.0001)
    }
}
