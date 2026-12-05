@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package app.opora.ui.screens

import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.LocalContentColor
import app.opora.ui.components.ActionPane
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.opora.data.db.JournalEntity
import app.opora.data.db.MoodEntity
import app.opora.data.db.journalDate
import app.opora.domain.EMOTIONS
import app.opora.domain.SYMPTOMS
import app.opora.domain.parseKeys
import app.opora.domain.dayMonthShort
import app.opora.domain.journalDateLabel
import app.opora.ui.JournalViewModel
import app.opora.ui.components.EmptyState
import app.opora.R
import app.opora.ui.components.LoadingState
import app.opora.ui.components.MoodDot
import app.opora.ui.components.OporaCard
import app.opora.ui.theme.OporaSpacing
import app.opora.ui.components.PrimaryFab
import app.opora.ui.components.Pill
import app.opora.ui.components.Chapter
import app.opora.ui.components.ChapterHeader
import app.opora.ui.components.SectionHeader
import app.opora.ui.text.displayLabel
import java.time.LocalDate

/**
 * Встроенные эмоции и симптомы живут в ресурсах, свои метки остаются текстом
 * пользователя. Разрешаем их один раз, чтобы карточки получали готовые подписи.
 */
internal fun resolvedTagLabels(context: Context, labels: Map<String, String>): Map<String, String> {
    val builtin = (EMOTIONS + SYMPTOMS).associate { it.key to it.displayLabel(context) }
    return labels.mapValues { (key, raw) -> builtin[key] ?: raw.ifBlank { key } }
}

@Composable
fun JournalScreen(
    vm: JournalViewModel,
    onOpen: (String) -> Unit,
    onNew: () -> Unit,
    modifier: Modifier = Modifier,
    leftHanded: Boolean = false
) {
    val state by vm.state.collectAsState()
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val today = LocalDate.now()
    val filtering = state.query.isNotBlank() || state.activeTag != null
    val labels = remember(state.tagLabels, context) {
        resolvedTagLabels(context, state.tagLabels)
    }
    val fabExpanded by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }

    ActionPane(leftHanded, modifier, action = { compact ->
        PrimaryFab(
            text = stringResource(R.string.journal_new_short),
            contentDescription = stringResource(R.string.journal_new_a11y),
            onClick = onNew,
            expanded = fabExpanded && !compact
        )
    }) { bottomClearance ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = OporaSpacing.screenGutter,
                end = OporaSpacing.screenGutter,
                top = OporaSpacing.screenTop,
                bottom = bottomClearance
            ),
            verticalArrangement = Arrangement.spacedBy(OporaSpacing.listGap)
        ) {
            item { ChapterHeader(stringResource(R.string.journal_title), Chapter.Journal) }
            item {
                TextField(
                    value = state.query,
                    onValueChange = vm::search,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.journal_search_placeholder)) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { vm.search("") }) {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.journal_search_clear)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() })
                )
            }
            if (state.loading) {
                item { LoadingState() }
            }
            if (state.tags.isNotEmpty()) {
                item {
                    if (state.tags.size > 6 || LocalDensity.current.fontScale >= 1.3f) {
                        var open by remember { mutableStateOf(false) }
                        Box {
                            FilterChip(
                                selected = state.activeTag != null,
                                onClick = { open = true },
                                leadingIcon = { Icon(Icons.Outlined.FilterList, null) },
                                label = { Text(state.activeTag?.let { labels[it] ?: it } ?: stringResource(R.string.journal_filter_all)) }
                            )
                            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.journal_filter_all)) },
                                    onClick = { vm.filterTag(null); open = false })
                                state.tags.forEach { tag ->
                                    DropdownMenuItem(text = { Text(labels[tag] ?: tag) },
                                        onClick = { vm.filterTag(tag); open = false })
                                }
                            }
                        }
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = state.activeTag == null,
                                onClick = { vm.filterTag(null) },
                                label = { Text(stringResource(R.string.journal_filter_all)) }
                            )
                            state.tags.forEach { tag ->
                                FilterChip(
                                    selected = state.activeTag == tag,
                                    onClick = { vm.filterTag(if (state.activeTag == tag) null else tag) },
                                    label = { Text(labels[tag] ?: tag) }
                                )
                            }
                        }
                    }
                }
            }
            if (filtering && !state.loading) {
                item {
                    Text(
                        stringResource(
                            R.string.journal_results,
                            pluralStringResource(
                                R.plurals.entries,
                                state.entries.size,
                                state.entries.size
                            )
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
            }
            if (state.entries.isEmpty() && !state.loading) {
                item {
                    if (filtering) {
                        EmptyState(
                            icon = Icons.Outlined.Search,
                            title = stringResource(R.string.journal_empty_search_title),
                            body = stringResource(R.string.journal_empty_search_body),
                            actionLabel = stringResource(R.string.journal_reset_filters),
                            onAction = {
                                vm.search("")
                                vm.filterTag(null)
                            }
                        )
                    } else {
                        EmptyState(
                            icon = Icons.Outlined.AutoStories,
                            title = stringResource(R.string.journal_empty_title),
                            body = stringResource(R.string.journal_empty_body),
                            actionLabel = stringResource(R.string.journal_first_entry),
                            onAction = onNew
                        )
                    }
                }
            } else {
                val pinned = state.entries.filter { it.pinned }
                val others = state.entries.filterNot { it.pinned }
                if (pinned.isNotEmpty()) {
                    item { SectionHeader(stringResource(R.string.journal_pinned)) }
                    items(pinned, key = { "pin-${it.id}" }) { entry ->
                        JournalCard(
                            entry = entry,
                            labels = labels,
                            dayMoods = state.moodsByDate[entry.journalDate().toEpochDay()].orEmpty(),
                            // У закреплённых нет заголовка даты: показываем её в карточке.
                            dateLabel = entry.journalDate().journalDateLabel(today, locale),
                            onClick = { onOpen(entry.id) }
                        )
                    }
                }
                val groups = others.groupBy { it.journalDate() }
                    .toSortedMap(compareByDescending { it })
                groups.forEach { (date, dayEntries) ->
                    item(key = "date-${date.toEpochDay()}") {
                        DateHeader(date)
                    }
                    items(dayEntries, key = { it.id }) { entry ->
                        JournalCard(
                            entry = entry,
                            labels = labels,
                            dayMoods = state.moodsByDate[entry.journalDate().toEpochDay()].orEmpty(),
                            onClick = { onOpen(entry.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DateHeader(date: LocalDate) {
    val locale = LocalConfiguration.current.locales[0]
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(date.journalDateLabel(LocalDate.now(), locale), style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
    }
}

/** Карточка заметки в духе Google Keep; лента — одна колонка по датам. */
@Composable
private fun JournalCard(
    entry: JournalEntity,
    labels: Map<String, String>,
    dayMoods: List<MoodEntity>,
    dateLabel: String? = null,
    onClick: () -> Unit
) {
    val tags = parseKeys(entry.tags)
    val pinnedState = stringResource(R.string.journal_pinned_state)
    val scheme = MaterialTheme.colorScheme
    val mood = entry.mood ?: dayMoods.maxByOrNull { it.createdAt }?.mood
    val locale = LocalConfiguration.current.locales[0]
    val date = entry.journalDate()
    Surface(onClick = onClick, color = if (entry.pinned) scheme.tertiaryContainer else scheme.surfaceContainer,
        shape = RoundedCornerShape(8.dp, 26.dp, 26.dp, 8.dp),
        modifier = Modifier.fillMaxWidth().semantics { if (entry.pinned) stateDescription = pinnedState }) {
        BoxWithConstraints {
            val compact = maxWidth < 300.dp || LocalDensity.current.fontScale >= 1.3f
            Row {
                if (!compact) Column(
                    Modifier.padding(6.dp).width(56.dp).clip(RoundedCornerShape(6.dp, 14.dp, 14.dp, 6.dp))
                        .background(if (entry.pinned) scheme.tertiary else scheme.secondaryContainer)
                        .padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val ink = if (entry.pinned) scheme.onTertiary else scheme.onSecondaryContainer
                    Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.headlineSmall, color = ink)
                    Text(date.month.getDisplayName(java.time.format.TextStyle.SHORT, locale),
                        style = MaterialTheme.typography.labelSmall, color = ink, textAlign = TextAlign.Center)
                    if (entry.pinned) {
                        Spacer(Modifier.height(8.dp))
                        Icon(Icons.Rounded.PushPin, null, modifier = Modifier.size(16.dp), tint = ink)
                    }
                }
                Column(Modifier.weight(1f).padding(start = if (compact) 14.dp else 4.dp, end = 14.dp, top = 14.dp, bottom = 16.dp)) {
                    if (compact || dateLabel != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (compact && entry.pinned) {
                                Icon(Icons.Rounded.PushPin, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(dateLabel ?: date.dayMonthShort(locale), style = MaterialTheme.typography.labelMedium)
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                    Text(entry.title.ifBlank { stringResource(R.string.journal_untitled_note) },
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Serif),
                        maxLines = 3, overflow = TextOverflow.Ellipsis)
                    if (entry.body.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(entry.body, style = MaterialTheme.typography.bodyMedium, maxLines = 5,
                            overflow = TextOverflow.Ellipsis)
                    }
                    if (mood != null) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            val levels = dayMoods.map { it.mood }.distinct().take(5)
                            (levels.ifEmpty { listOfNotNull(mood) }).forEach { level -> MoodDot(level, 10.dp) }
                        }
                    }
                    if (tags.isNotEmpty()) {
                        Spacer(Modifier.height(OporaSpacing.s))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(OporaSpacing.s),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            tags.take(4).forEach { tag ->
                                Pill(
                                    labels[tag] ?: tag,
                                    color = scheme.surface,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (tags.size > 4) {
                                Text(
                                    stringResource(R.string.journal_more_tags, tags.size - 4),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LocalContentColor.current,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Small inline preview used on the Today screen. */
@Composable
fun JournalPreviewCard(entry: JournalEntity, onClick: () -> Unit) {
    val date = entry.journalDate()
    val locale = LocalConfiguration.current.locales[0]
    OporaCard(onClick = onClick) {
        Column {
            Text(
                date.dayMonthShort(locale),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                entry.title.ifBlank { stringResource(R.string.journal_untitled_note) },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                entry.body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
