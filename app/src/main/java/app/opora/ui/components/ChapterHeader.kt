package app.opora.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp

internal enum class Chapter { Today, Mood, Medication, Journal, More }

@Composable
internal fun ChapterHeader(title: String, chapter: Chapter, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val (paper, ink) = when (chapter) {
        Chapter.Today -> colors.primary to colors.onPrimary
        Chapter.Mood -> colors.primaryContainer to colors.onPrimaryContainer
        Chapter.Medication -> colors.secondaryContainer to colors.onSecondaryContainer
        Chapter.Journal -> colors.tertiaryContainer to colors.onTertiaryContainer
        Chapter.More -> colors.surfaceContainerHigh to colors.onSurface
    }
    val isToday = chapter == Chapter.Today
    val corners = RoundedCornerShape(
        topStart = 28.dp, topEnd = 28.dp, bottomStart = 8.dp, bottomEnd = 28.dp
    )
    Surface(modifier.fillMaxWidth(), shape = corners, color = paper, contentColor = ink) {
        BoxWithConstraints {
            val artSize = if (isToday && maxWidth >= 380.dp) 96.dp else 72.dp
            val density = LocalDensity.current
            val measurer = rememberTextMeasurer()
            val titleStyle = if (density.fontScale >= 1.5f) {
                MaterialTheme.typography.headlineLarge
            } else MaterialTheme.typography.displaySmall
            val showArt = maxWidth >= 304.dp && density.fontScale < 1.3f &&
                measurer.measure(title, style = titleStyle, softWrap = false).size.width <=
                with(density) { (maxWidth - 40.dp - 12.dp - artSize).roundToPx() }
            Row(
                Modifier.fillMaxWidth().heightIn(min = if (isToday) 124.dp else 92.dp)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f).semantics { heading() },
                    style = titleStyle,
                    color = ink
                )
                if (showArt) ChapterArt(chapter, Modifier.size(artSize))
            }
        }
    }
}

/** Small paper-cut illustrations in the user's palette, drawn in a 100 × 100 viewport. */
@Composable
internal fun ChapterArt(chapter: Chapter, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Canvas(modifier.clip(CircleShape)) {
        scale(size.width / 100f, size.height / 100f, pivot = Offset.Zero) {
            when (chapter) {
                Chapter.Today -> {
                    drawCircle(c.tertiaryContainer, 50f, Offset(50f, 50f))
                    drawCircle(c.onTertiaryContainer, 13f, Offset(65f, 28f))
                    drawPath(Path().apply {
                        moveTo(0f, 71f)
                        cubicTo(22f, 62f, 36f, 24f, 64f, 48f)
                        cubicTo(77f, 58f, 88f, 60f, 100f, 48f)
                        lineTo(100f, 100f)
                        lineTo(0f, 100f)
                        close()
                    }, c.secondary)
                    drawPath(Path().apply {
                        moveTo(0f, 76f)
                        cubicTo(33f, 96f, 66f, 48f, 100f, 64f)
                        lineTo(100f, 100f)
                        lineTo(0f, 100f)
                        close()
                    }, c.primaryContainer)
                }
                Chapter.Mood -> {
                    repeat(8) { petal ->
                        rotate(petal * 45f, Offset(50f, 50f)) {
                            drawOval(c.primary, Offset(37f, 4f), Size(26f, 49f))
                        }
                    }
                    drawCircle(c.tertiaryContainer, 17f, Offset(50f, 50f))
                    drawCircle(c.onTertiaryContainer, 7f, Offset(50f, 50f))
                }
                Chapter.Medication -> {
                    rotate(33f, Offset(50f, 50f)) {
                        capsule(20f, 24f, c.primary, c.primaryContainer)
                        capsule(54f, 8f, c.tertiary, c.tertiaryContainer)
                    }
                }
                Chapter.Journal -> {
                    rotate(-14f, Offset(50f, 50f)) {
                        drawRoundRect(c.tertiary, Offset(22f, 15f), Size(60f, 72f), CornerRadius(8f))
                        drawRoundRect(c.surfaceContainerLowest, Offset(17f, 11f), Size(60f, 72f), CornerRadius(8f))
                        drawRect(c.tertiary, Offset(28f, 11f), Size(4f, 72f))
                        repeat(3) { line ->
                            val y = 33f + line * 10f
                            drawLine(c.secondary, Offset(41f, y), Offset(64f - line * 3f, y), 2f)
                        }
                    }
                }
                Chapter.More -> {
                    drawCircle(c.primary, 20f, Offset(29f, 29f))
                    drawRoundRect(c.tertiary, Offset(52f, 9f), Size(39f, 39f), CornerRadius(8f))
                    drawRoundRect(c.secondary, Offset(9f, 52f), Size(39f, 39f), CornerRadius(8f))
                    drawCircle(c.primaryContainer, 20f, Offset(71f, 71f))
                }
            }
        }
    }
}

private fun DrawScope.capsule(x: Float, y: Float, shell: Color, fill: Color) {
    drawRoundRect(shell, Offset(x, y), Size(28f, 64f), CornerRadius(14f))
    drawRoundRect(fill, Offset(x + 3f, y + 3f), Size(22f, 36f), CornerRadius(11f))
    drawRect(fill, Offset(x + 3f, y + 18f), Size(22f, 15f))
}
