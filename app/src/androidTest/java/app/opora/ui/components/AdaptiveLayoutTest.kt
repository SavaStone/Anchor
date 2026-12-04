package app.opora.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.opora.ui.theme.OporaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AdaptiveLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun portraitActionDoesNotCoverTheScrollArea() {
        checkPanes(landscape = false, leftHanded = false)
    }

    @Test
    fun landscapeLeftHandedActionDoesNotCoverTheScrollArea() {
        checkPanes(landscape = true, leftHanded = true)
    }

    private fun checkPanes(landscape: Boolean, leftHanded: Boolean) {
        compose.setContent {
            OporaTheme {
                Box(Modifier.requiredSize(if (landscape) 500.dp else 320.dp, if (landscape) 240.dp else 500.dp)) {
                    ActionPane(leftHanded, action = {
                        PrimaryFab("Add", "Add", {}, Modifier.testTag("action"), expanded = !it)
                    }) {
                        Box(Modifier.fillMaxSize().testTag("viewport"))
                    }
                }
            }
        }
        val list = compose.onNodeWithTag("viewport").fetchSemanticsNode().boundsInRoot
        val action = compose.onNodeWithTag("action").fetchSemanticsNode().boundsInRoot
        assertTrue(list.width > 0 && list.height > 0 && action.width > 0 && action.height > 0)
        if (landscape) assertTrue(action.right <= list.left) else assertTrue(list.bottom <= action.top)
    }

    @Test
    fun singleWordHeadingFitsAtDoubleFontScale() {
        compose.setContent {
            OporaTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    Box(Modifier.requiredSize(240.dp, 120.dp)) {
                        AdaptiveHeading("Настроение", MaterialTheme.typography.displaySmall, Modifier.testTag("title"))
                    }
                }
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        val getLayout = compose.onNodeWithTag("title").fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult]
        assertTrue(getLayout.action!!.invoke(layouts))
        assertEquals(1, layouts.single().lineCount)
        assertFalse(layouts.single().hasVisualOverflow)
    }
}
