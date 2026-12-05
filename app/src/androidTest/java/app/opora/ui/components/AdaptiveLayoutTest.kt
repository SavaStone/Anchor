package app.opora.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.opora.ui.theme.OporaTheme
import java.util.Locale
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AdaptiveLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun englishMoodChoicesFitInOneRowOnACompactPhone() {
        compose.setContent {
            val config = Configuration(LocalConfiguration.current).apply { setLocale(Locale.ENGLISH) }
            val context = LocalContext.current.createConfigurationContext(config)
            CompositionLocalProvider(
                LocalContext provides context,
                LocalConfiguration provides config,
                LocalDensity provides Density(LocalDensity.current.density, 1f)
            ) {
                OporaTheme {
                    // A 360 dp phone leaves 296 dp inside the home mood card.
                    Box(Modifier.requiredWidth(296.dp)) { MoodScaleOptions(mood = null, onSelect = {}) }
                }
            }
        }
        val labels = listOf("Awful", "Difficult", "Okay", "Good", "Great")
        val bounds = labels.map { compose.onNodeWithText(it, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot }
        bounds.zipWithNext().forEach { (left, right) ->
            assertTrue(left.right <= right.left)
            assertTrue(kotlin.math.abs(left.center.y - right.center.y) <= 1f)
        }
    }

    @Test
    fun portraitActionFloatsAboveTheListEnd() {
        checkPanes(landscape = false, leftHanded = false)
    }

    @Test
    fun landscapeLeftHandedActionFloatsAtTheStart() {
        checkPanes(landscape = true, leftHanded = true)
    }

    private fun checkPanes(landscape: Boolean, leftHanded: Boolean) {
        compose.setContent {
            OporaTheme {
                Box(Modifier.requiredSize(if (landscape) 500.dp else 320.dp, if (landscape) 240.dp else 500.dp)) {
                    ActionPane(leftHanded, action = {
                        PrimaryFab("Add", "Add", {}, Modifier.testTag("action"), expanded = !it)
                    }) { clearance ->
                        Box(Modifier.fillMaxSize().testTag("viewport"))
                        Box(Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
                            .padding(bottom = clearance).testTag("lastItem").size(8.dp))
                    }
                }
            }
        }
        val list = compose.onNodeWithTag("viewport").fetchSemanticsNode().boundsInRoot
        val action = compose.onNodeWithTag("action").fetchSemanticsNode().boundsInRoot
        assertTrue(list.width > 0 && list.height > 0 && action.width > 0 && action.height > 0)
        assertTrue(list.contains(action.center))
        val lastItem = compose.onNodeWithTag("lastItem").fetchSemanticsNode().boundsInRoot
        assertTrue(lastItem.bottom <= action.top)
        if (leftHanded) assertTrue(action.center.x < list.center.x) else assertTrue(action.center.x > list.center.x)
    }

    @Test
    fun longSingleWordHeadingWrapsAtDoubleFontScale() {
        val title = "Самонаблюдение"
        compose.setContent {
            OporaTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    Box(Modifier.requiredSize(220.dp, 460.dp)) {
                        ChapterHeader(title, Chapter.Mood)
                    }
                }
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        val getLayout = compose.onNodeWithText(title, useUnmergedTree = true)
            .fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult]
        assertTrue(getLayout.action!!.invoke(layouts))
        val layout = layouts.single()
        assertTrue(layout.lineCount > 1)
        assertFalse(layout.hasVisualOverflow)
    }
}
