package app.opora.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.padding
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.size
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.opora.ui.theme.OporaSpacing
import app.opora.R
import app.opora.data.db.MoodEntity
import app.opora.domain.MOOD_LEVELS
import app.opora.domain.monthYear
import app.opora.domain.moodLevel
import app.opora.domain.weekdayDate
import app.opora.ui.theme.onMoodColor
import app.opora.ui.theme.moodColor
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle

@Composable
fun MoodCalendar(
    month: YearMonth,
    entries: Map<Long, List<MoodEntity>>,
    selected: LocalDate,
    onSelect: (LocalDate) -> Unit,
    onMonthChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    today: LocalDate? = null
) {
    // today не читается в композиции напрямую: экран может передать своё значение,
    // иначе фиксируем дату на входе в композицию.
    val rememberedToday = remember { LocalDate.now() }
    val currentToday = today ?: rememberedToday
    val locale = LocalConfiguration.current.locales[0]
    val weekdayLabels = remember(locale) {
        (1..7).map { day ->
            DayOfWeek.of(day).getDisplayName(TextStyle.SHORT, locale)
                .replaceFirstChar { it.titlecase(locale) }
        }
    }

    Column(modifier.fillMaxWidth()) {
        val title = month.atDay(1).monthYear(locale)
        val controls: @Composable RowScope.() -> Unit = {
            if (month != YearMonth.from(currentToday)) {
                TextButton(onClick = {
                    val diff = (currentToday.year - month.year) * 12 +
                        (currentToday.monthValue - month.monthValue)
                    onMonthChange(diff)
                }) { Text(stringResource(R.string.tab_today)) }
            }
            IconButton(onClick = { onMonthChange(-1) }) {
                Icon(
                    Icons.Outlined.ChevronLeft,
                    contentDescription = stringResource(R.string.calendar_prev_month)
                )
            }
            IconButton(onClick = { onMonthChange(1) }, enabled = month < YearMonth.from(currentToday)) {
                Icon(
                    Icons.Outlined.ChevronRight,
                    contentDescription = stringResource(R.string.calendar_next_month)
                )
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth < 328.dp || LocalDensity.current.fontScale >= 1.3f) {
                Column {
                    Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically, content = controls)
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).semantics { heading() })
                    controls()
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth()) {
            weekdayLabels.forEach { label ->
                Text(
                    if (LocalDensity.current.fontScale >= 1.5f) label.take(2) else label,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(OporaSpacing.s))
        AnimatedContent(
            targetState = month,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "month"
        ) { animatedMonth ->
            val animatedFirst = animatedMonth.atDay(1)
            val animatedLead = animatedFirst.dayOfWeek.value - 1
            val animatedDays = animatedMonth.lengthOfMonth()
            val animatedCells = ((animatedLead + animatedDays + 6) / 7) * 7
            // Уходящий слой ещё видим во время fade, но не должен принимать нажатия
            // и попадать в дерево TalkBack.
            val isCurrentLayer = animatedMonth == month
            Column(
                Modifier
                    .fillMaxWidth()
                    .then(if (isCurrentLayer) Modifier else Modifier.clearAndSetSemantics { })
            ) {
                for (row in 0 until animatedCells / 7) {
                    Row(Modifier.fillMaxWidth()) {
                        for (col in 0 until 7) {
                            val index = row * 7 + col
                            val dayNumber = index - animatedLead + 1
                            if (dayNumber in 1..animatedDays) {
                                val date = animatedMonth.atDay(dayNumber)
                                CalendarCell(
                                    date = date,
                                    entries = entries[date.toEpochDay()].orEmpty(),
                                    isSelected = date == selected,
                                    isToday = date == currentToday,
                                    isFuture = date.isAfter(currentToday),
                                    enabled = isCurrentLayer,
                                    onClick = { if (isCurrentLayer) onSelect(date) },
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                Spacer(Modifier.weight(1f).height(48.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarCell(
    date: LocalDate,
    entries: List<MoodEntity>,
    isSelected: Boolean,
    isToday: Boolean,
    isFuture: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Each distinct level gets one mark beneath the day number.
    val moods = remember(entries) {
        entries.map { it.mood }.distinct().sorted()
    }
    // Штрих под номером показывает уровень последней отметки.
    val latestMood = remember(entries) {
        entries.maxByOrNull { it.createdAt }?.mood
    }
    val dayInk = when {
        isFuture -> MaterialTheme.colorScheme.onSurfaceVariant
        isToday && latestMood == null -> MaterialTheme.colorScheme.onPrimaryContainer
        latestMood != null -> onMoodColor(latestMood)
        else -> MaterialTheme.colorScheme.onSurface
    }
    val cellShape = remember(latestMood, isToday) {
        if (latestMood != null) moodShape(latestMood) else RoundedCornerShape(if (isToday) 22.dp else 12.dp)
    }
    val bg by animateColorAsState(when {
        isFuture -> Color.Transparent
        latestMood != null -> moodColor(latestMood)
        isToday -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }, label = "calendarDay")
    val borderColor = if (latestMood != null) dayInk else MaterialTheme.colorScheme.primary
    val interactive = enabled && !isFuture
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val description = remember(date, moods, isToday, isSelected, isFuture, locale, context) {
        val base = "${date.weekdayDate(locale)} ${date.year}"
        val dayText = when {
            isToday -> context.getString(R.string.a11y_calendar_today, base)
            isFuture -> context.getString(R.string.a11y_calendar_future, base)
            else -> base
        }
        val moodText = when {
            isFuture -> dayText
            moods.size == 1 -> context.getString(
                R.string.a11y_calendar_mood,
                dayText,
                moods.single(),
                context.getString(moodLevel(moods.single()).labelRes).lowercase()
            )
            moods.isNotEmpty() -> context.getString(
                R.string.a11y_calendar_moods,
                dayText,
                moods.joinToString(", ") { context.getString(moodLevel(it).labelRes).lowercase() }
            )
            else -> context.getString(R.string.a11y_calendar_no_mood, dayText)
        }
        if (isSelected) context.getString(R.string.a11y_calendar_selected, moodText) else moodText
    }
    Box(
        modifier
            .heightIn(min = 48.dp)
            .selectable(
                selected = isSelected,
                enabled = interactive,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.fillMaxWidth().padding(2.dp).clip(cellShape).background(bg)
                .then(if (isSelected) Modifier.border(2.dp, borderColor, cellShape) else Modifier)
                .padding(vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BasicText(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (isToday || isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = dayInk, textAlign = TextAlign.Center,
                    textDecoration = if (isToday) TextDecoration.Underline else TextDecoration.None
                ),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = MaterialTheme.typography.bodyMedium.fontSize)
            )
            if (latestMood != null && !isFuture) {
                Spacer(Modifier.height(3.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    moods.forEach { level ->
                        Box(Modifier.width(if (level == latestMood) (4 + level * 2).dp else 3.dp)
                            .height(3.dp).clip(CircleShape).background(
                                if (level == latestMood) dayInk else moodColor(level)
                            ))
                    }
                }
            } else {
                // Держим одинаковую высоту ячейки, чтобы номера дней не «прыгали».
                Spacer(Modifier.height(OporaSpacing.s))
            }
        }
    }
}

@Composable
fun MoodLegend(modifier: Modifier = Modifier) {
    val scaleLabel = stringResource(R.string.calendar_mood_scale_a11y)
    FlowRow(
        modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = scaleLabel },
        horizontalArrangement = Arrangement.spacedBy(OporaSpacing.s),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        MOOD_LEVELS.forEach { level ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                MoodDot(level.value, 7.dp)
                Spacer(Modifier.width(4.dp))
                Text(
                    stringResource(level.labelRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
