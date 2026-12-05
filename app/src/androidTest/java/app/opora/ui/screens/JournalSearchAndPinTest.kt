package app.opora.ui.screens

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.opora.R
import app.opora.data.OporaRepository
import app.opora.data.db.JournalEntity
import app.opora.data.db.MoodEntity
import app.opora.data.db.OporaDatabase
import app.opora.data.prefs.SettingsRepository
import app.opora.ui.JournalViewModel
import app.opora.ui.TestStrings
import app.opora.ui.theme.OporaTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(AndroidJUnit4::class)
class JournalSearchAndPinTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var db: OporaDatabase
    private lateinit var repo: OporaRepository

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, OporaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = OporaRepository(context, db, SettingsRepository(context))
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun pinOnEmptyNoteDoesNotCreateEntry() {
        compose.setContent {
            OporaTheme {
                JournalEditorScreen(
                    entryId = null,
                    vm = JournalViewModel(repo),
                    onClose = {}
                )
            }
        }
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithContentDescription(TestStrings.get(R.string.journal_pin)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(TestStrings.get(R.string.journal_pin)).performClick()
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
        runBlocking {
            assertEquals(0, db.journalDao().getAll().size)
        }
    }

    @Test
    fun movingPipeBetweenTitleAndBodyPersistsBothFields() {
        val entry = runBlocking { repo.saveJournalText(JournalEntity(title = "a|b", body = "c")) }
        val vm = JournalViewModel(repo)
        val closed = AtomicBoolean()
        compose.setContent {
            OporaTheme { JournalEditorScreen(entry.id, vm, onClose = { closed.set(true) }) }
        }
        val title = TestStrings.get(R.string.journal_title_field_a11y)
        compose.waitUntil(10_000) {
            compose.onAllNodesWithContentDescription(title).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(title).performTextReplacement("a")
        compose.onNodeWithContentDescription(TestStrings.get(R.string.journal_body_field_a11y))
            .performTextReplacement("b|c")
        compose.onNodeWithText(TestStrings.get(R.string.journal_done)).performClick()
        compose.waitUntil(10_000) { closed.get() }
        val saved = runBlocking { repo.journalEntry(entry.id) }
        assertEquals("a", saved?.title)
        assertEquals("b|c", saved?.body)
    }

    @Test
    fun longTitleWrapsAndIsSavedBeforeOpeningMood() {
        val title = "Длинный заголовок записи в дневнике ".repeat(4).trimEnd()
        val vm = JournalViewModel(repo)
        val savedAtNavigation = java.util.concurrent.atomic.AtomicReference<String?>()
        compose.setContent {
            OporaTheme {
                JournalEditorScreen(null, vm, onClose = {}, onOpenMood = { _, _ ->
                    savedAtNavigation.set(runBlocking { db.journalDao().getAll().singleOrNull()?.title })
                })
            }
        }
        val label = TestStrings.get(R.string.journal_title_field_a11y)
        compose.waitUntil(10_000) {
            compose.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty()
        }
        val field = compose.onNodeWithContentDescription(label)
        field.performTextReplacement(title)
        val layouts = mutableListOf<TextLayoutResult>()
        val action = field.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult]
        assertTrue(action.action!!.invoke(layouts))
        assertTrue(layouts.single().lineCount > 1)
        assertFalse(layouts.single().hasVisualOverflow)
        compose.onNodeWithText(TestStrings.get(R.string.mood_mark_action)).performScrollTo().performClick()
        compose.waitUntil(10_000) { savedAtNavigation.get() == title }
    }

    @Test
    fun missingEntryCannotBeOverwrittenWithAnEmptyForm() {
        val vm = JournalViewModel(repo)
        compose.setContent {
            OporaTheme { JournalEditorScreen("deleted-note", vm, onClose = {}) }
        }
        val error = TestStrings.get(R.string.journal_error_load)
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText(error).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(TestStrings.get(R.string.journal_title_field_a11y))
            .assertDoesNotExist()
    }

    @Test
    fun emotionsFromJournalDayAreFoundBySearch() = runBlocking {
        val day = LocalDate.now()
        db.journalDao().upsert(
            JournalEntity(
                title = "Вечер",
                body = "Было тревожно",
                entryDate = day.toEpochDay()
            )
        )
        db.moodDao().insert(
            MoodEntity(
                date = day.toEpochDay(),
                mood = 3,
                emotions = "anxiety"
            )
        )
        val vm = JournalViewModel(repo)
        // Дожидаемся первого полного состояния, затем ищем по эмоции,
        // которая сохранена только в отметке этого дня.
        withTimeout(5_000) { vm.state.first { !it.loading && it.entries.size == 1 } }
        vm.search("тревога")
        val filtered = withTimeout(5_000) {
            vm.state.first { it.query == "тревога" && it.entries.size == 1 }
        }
        assertEquals("Вечер", filtered.entries.single().title)
    }

    @Test
    fun journalTagsAreStoredCaseInsensitively() = runBlocking {
        val saved = repo.saveJournalText(
            JournalEntity(
                title = "Метки",
                tags = "Тревога,тревога,сон,СОН",
                entryDate = LocalDate.now().toEpochDay()
            )
        )
        assertEquals("Тревога,сон", saved.tags)
    }
}
