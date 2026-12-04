package app.opora.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeContrastTest {

    private fun channel(value: Float): Double {
        val v = value.toDouble()
        return if (v <= 0.04045) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
    }

    private fun luminance(color: Color): Double =
        0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)

    private fun contrast(a: Color, b: Color): Double {
        val first = luminance(a)
        val second = luminance(b)
        val lighter = maxOf(first, second)
        val darker = minOf(first, second)
        return (lighter + 0.05) / (darker + 0.05)
    }

    @Test
    fun moodLevelsFollowSystemRolesAndKeepTheirMatchingInk() {
        for (scheme in listOf(LightColors, DarkColors)) {
            val palette = scheme.moodPalette()
            val roles = listOf(
                scheme.tertiary to scheme.onTertiary,
                scheme.tertiaryContainer to scheme.onTertiaryContainer,
                scheme.secondaryContainer to scheme.onSecondaryContainer,
                scheme.primaryContainer to scheme.onPrimaryContainer,
                scheme.primary to scheme.onPrimary
            )
            roles.forEachIndexed { index, (fill, ink) ->
                assertEquals(fill, palette.colorFor(index + 1))
                assertEquals(ink, palette.onColorFor(index + 1))
                assertTrue(contrast(fill, ink) >= 4.5)
            }
        }
        val recolored = LightColors.copy(primary = Color(0xFF403187), tertiary = Color(0xFF774058))
        assertNotEquals(LightColors.moodPalette().five, recolored.moodPalette().five)
        assertNotEquals(LightColors.moodPalette().one, recolored.moodPalette().one)
    }

    @Test
    fun fireInkIsReadableInBothThemes() {
        assertTrue(contrast(LightColors.onTertiary, LightColors.tertiary) >= 4.5)
        assertTrue(contrast(DarkColors.onTertiary, DarkColors.tertiary) >= 4.5)
    }

    @Test
    fun fireIconHasNonTextContrastOnLightContainers() {
        listOf(
            LightColors.primaryContainer,
            LightColors.secondaryContainer,
            LightColors.surfaceContainerLow
        ).forEach { background ->
            assertTrue(
                "contrast on $background",
                contrast(LightColors.tertiary, background) >= 3.0
            )
        }
    }

    @Test
    fun fireIconHasNonTextContrastOnDarkContainers() {
        listOf(
            DarkColors.primaryContainer,
            DarkColors.secondaryContainer,
            DarkColors.surfaceContainerLow
        ).forEach { background ->
            assertTrue(
                "contrast on $background",
                contrast(DarkColors.tertiary, background) >= 3.0
            )
        }
    }
}
