package app.opora.ui.screens

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithText
import app.opora.domain.journalDateLabel
import app.opora.domain.startOfDoseWeek
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import app.opora.AppLanguage
import app.opora.R
import app.opora.domain.DoseDayState
import app.opora.domain.weekdayDate
import app.opora.domain.DoseStreak
import app.opora.ui.TestStrings
import app.opora.ui.theme.OporaTheme
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class MedsStreakCardTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun navigateThreeWeeksBackAndRestoreANumberedDay() {
        val today = LocalDate.of(2026, 11, 10)
        val current = today.startOfDoseWeek()
        var restored: LocalDate? = null
        val locale = AppLanguage.locale(InstrumentationRegistry.getInstrumentation().targetContext)
        fun range(start: LocalDate) =
            "${start.journalDateLabel(today, locale)} – ${start.plusDays(6).journalDateLabel(today, locale)}"
        compose.setContent {
            OporaTheme {
                Box(Modifier.width(360.dp)) {
                    FlameStreakCard(
                        streak = DoseStreak(), today = today, firstDate = current.minusWeeks(3),
                        observeWeek = { start, _ -> flowOf((0L..6L).map {
                            val date = start.plusDays(it)
                            DoseDayState(date, expected = 1, pending = 1, isToday = date == today)
                        }) },
                        nextDoseText = null, onForgive = { restored = it }, onUnforgive = {}
                    )
                }
            }
        }
        compose.onNodeWithContentDescription(range(current.plusWeeks(1))).assertIsNotEnabled()
        for (offset in 1L..3L) compose.onNodeWithContentDescription(range(current.minusWeeks(offset))).performClick()
        val target = current.minusWeeks(3)
        compose.onNodeWithContentDescription(range(target.minusWeeks(1))).assertIsNotEnabled()
        compose.onNodeWithText(target.dayOfMonth.toString(), useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription(TestStrings.get(
            R.string.meds_day_a11y, target.weekdayDate(locale), TestStrings.get(R.string.meds_day_missed)
        )).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText(TestStrings.get(R.string.restore_day_action)).performClick()
        compose.runOnIdle { assertEquals(target, restored) }
    }
}
