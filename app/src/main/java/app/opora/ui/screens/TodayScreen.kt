package app.opora.ui.screens

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Surface
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.platform.LocalDensity
import app.opora.ui.components.EmptyState
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import app.opora.ui.components.MoodFace
import app.opora.domain.moodLevel
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.heading
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.opora.R
import app.opora.data.db.DoseLogEntity
import app.opora.data.db.MedicationEntity
import app.opora.domain.HomeBlock
import app.opora.domain.hhmm
import app.opora.domain.activeSnoozeUntil
import app.opora.domain.isOverdue
import app.opora.domain.visibleHomeBlocks
import app.opora.domain.weekdayDate
import app.opora.ui.TodayViewModel
import app.opora.ui.text.formatSleep

import app.opora.ui.components.MedActionCallbacks
import app.opora.ui.components.MedActionsMenu
import app.opora.ui.components.ConfirmDialog
import app.opora.ui.components.MoodScaleOptions
import app.opora.ui.components.OporaCard
import app.opora.ui.components.OporaSnackbarHost
import app.opora.ui.components.SectionHeader
import app.opora.ui.theme.OporaIconSize
import app.opora.ui.theme.OporaSpacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

@Composable
fun TodayScreen(
    vm: TodayViewModel,
    onEditMood: (LocalDate, Long?) -> Unit,
    onOpenMeds: () -> Unit,
    onAddMedication: () -> Unit,
    onOpenJournal: () -> Unit,
    onOpenAppointments: () -> Unit,
    onEditMedication: (String) -> Unit = {},
    onSelectMood: (LocalDate, Int) -> Unit = { _, _ -> },
    onNewJournalEntry: () -> Unit = onOpenJournal
) {
    val state by vm.state.collectAsState()
    if (state.loading) {
        Box(Modifier.fillMaxWidth().padding(top = 120.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var stopping by remember { mutableStateOf<MedicationEntity?>(null) }
    val medsById = remember(state.meds) { state.meds.associateBy { it.id } }
    val undoLabel = stringResource(R.string.today_snackbar_undo)

    fun takeDose(dose: DoseLogEntity) {
        vm.take(dose.id)
        val message = context.getString(R.string.today_snackbar_taken, dose.medicationName)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) vm.undo(dose.id)
        }
    }

    fun skipDose(dose: DoseLogEntity) {
        vm.skip(dose.id)
        val message = context.getString(R.string.today_snackbar_skipped, dose.medicationName)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) vm.undo(dose.id)
        }
    }

    // Возврат к приложению после паузы: сразу перечитываем сегодняшнюю дату.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        nowMillis = System.currentTimeMillis()
        vm.refresh()
    }

    // Экран не должен «застывать» на вчерашней дате, если приложение открыто всю ночь.
    LaunchedEffect(Unit) {
        if (state.today != LocalDate.now()) vm.refresh()
        var lastDate = LocalDate.now()
        while (true) {
            delay(60_000L - System.currentTimeMillis() % 60_000L)
            nowMillis = System.currentTimeMillis()
            val currentDate = LocalDate.now()
            if (currentDate != lastDate) {
                lastDate = currentDate
                vm.refresh()
            }
        }
    }

    stopping?.let { med ->
        ConfirmDialog(
            title = stringResource(R.string.today_stop_title),
            text = stringResource(R.string.today_stop_body, med.name),
            confirmLabel = stringResource(R.string.actions_discontinue),
            onConfirm = {
                vm.discontinue(med.id)
                stopping = null
            },
            onDismiss = { stopping = null }
        )
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(
                start = OporaSpacing.screenGutter,
                end = OporaSpacing.screenGutter,
                top = OporaSpacing.screenTop,
                bottom = OporaSpacing.screenBottom
            ),
            verticalArrangement = Arrangement.spacedBy(OporaSpacing.listGap)
        ) {
            item {
                HeaderDate(date = state.today)
            }

            val home = visibleHomeBlocks(
                state.settings.homeBlocks,
                state.settings.hiddenHomeBlocks
            )
            home.forEach { block ->
                when (block) {
                    HomeBlock.MOOD -> {
                        item {
                            MoodCheckInCard(
                                mood = state.mood,
                                onSelect = { level -> onSelectMood(state.today, level) },
                                onDetails = { onEditMood(state.today, state.mood?.id) }
                            )
                        }
                    }

                    HomeBlock.MEDS -> {
                        if (state.meds.isEmpty()) {
                            item {
                                EmptyState(
                                    icon = Icons.Outlined.Medication,
                                    title = stringResource(R.string.empty_med_title),
                                    body = stringResource(R.string.today_meds_empty_body),
                                    actionLabel = stringResource(R.string.add_medication),
                                    onAction = onAddMedication
                                )
                            }
                        } else {
                            item(key = "home-dose-summary") {
                                Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                                    SectionHeader(stringResource(R.string.home_block_meds))
                                    if (state.doses.isEmpty()) {
                                        Text(stringResource(R.string.today_no_doses), style = MaterialTheme.typography.bodyMedium)
                                    } else {
                                        val taken = state.doses.count { it.status == "taken" }
                                        Text(stringResource(R.string.meds_taken_of_a11y, taken, state.doses.size),
                                            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.height(8.dp))
                                        LinearProgressIndicator(progress = { taken.toFloat() / state.doses.size },
                                            modifier = Modifier.fillMaxWidth())
                                    }
                                    if (state.doseStreak.current > 0) {
                                        Text(stringResource(R.string.meds_streak_title) + " · " +
                                            pluralStringResource(R.plurals.days, state.doseStreak.current, state.doseStreak.current),
                                            style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                            items(state.doses, key = { "home-dose-${it.id}" }) { dose ->
                                OporaCard(color = MaterialTheme.colorScheme.surfaceContainer, contentPadding = 8.dp) {
                                    DoseRow(
                                        dose = dose,
                                        nowMillis = nowMillis,
                                        dosageText = dosageWithForm(
                                            context,
                                            dose.dosage,
                                            medsById[dose.medicationId]?.form
                                        ),
                                        onTake = { takeDose(dose) },
                                        onSkip = { skipDose(dose) },
                                        onUndo = { vm.undo(dose.id) },
                                        onEditTime = { vm.setDoseTime(dose.id, it) },
                                        onDelete = { vm.deleteDose(dose.id) },
                                        medication = medsById[dose.medicationId],
                                        onPause = {
                                            medsById[dose.medicationId]?.let { vm.pause(it.id) }
                                        },
                                        onResume = {
                                            medsById[dose.medicationId]?.let { vm.resume(it.id) }
                                        },
                                        onDiscontinue = {
                                            medsById[dose.medicationId]?.let { stopping = it }
                                        },
                                        onDeleteMedication = {
                                            medsById[dose.medicationId]?.let { vm.deleteMedication(it.id) }
                                        },
                                        onOpenMedication = medsById[dose.medicationId]?.let { med ->
                                            { onEditMedication(med.id) }
                                        }
                                    )
                                }
                            }
                            item {
                                TextButton(onClick = onOpenMeds) {
                                    Text(stringResource(R.string.today_all_meds))
                                    Icon(Icons.Outlined.ChevronRight, null, modifier = Modifier.size(OporaIconSize.inline))
                                }
                            }
                        }
                    }

                    HomeBlock.APPOINTMENT -> {
                        state.nextAppointment?.let { appointment ->
                            item {
                                val days = ChronoUnit.DAYS.between(state.today, LocalDate.ofEpochDay(
                                    java.time.Instant.ofEpochMilli(appointment.startsAt)
                                        .atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay()
                                ))
                                OporaCard(
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                    onClick = onOpenAppointments
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            Modifier
                                                .size(46.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.1f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Outlined.Event,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                                            )
                                        }
                                        Spacer(Modifier.width(OporaSpacing.listGap))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                appointment.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer
                                            )
                                            Text(
                                                appointmentSubtitle(appointment.startsAt, appointment.place, days),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer
                                            )
                                        }
                                        Icon(
                                            Icons.Outlined.ChevronRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onTertiaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HomeBlock.JOURNAL -> item {
                        OporaCard(color = MaterialTheme.colorScheme.tertiaryContainer) {
                            Column {
                                Text(stringResource(R.string.home_block_journal), style = MaterialTheme.typography.headlineSmall)
                                Text(stringResource(R.string.today_journal_subtitle), style = MaterialTheme.typography.bodyMedium)
                                Spacer(Modifier.height(12.dp))
                                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = onNewJournalEntry) {
                                        Icon(Icons.Outlined.Edit, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(stringResource(R.string.journal_new_short))
                                    }
                                    TextButton(onClick = onOpenJournal, colors = ButtonDefaults.textButtonColors(
                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer)) { Text(stringResource(R.string.journal_title)) }
                                }
                            }
                        }
                    }
                }
            }
        }

        OporaSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Composable
private fun HeaderDate(
    date: LocalDate,
    modifier: Modifier = Modifier
) {
    val locale = LocalConfiguration.current.locales[0]
    Column(modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)) {
        Text(date.weekdayDate(locale), style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary)
        val titleStyle = if (LocalDensity.current.fontScale >= 1.5f) {
            MaterialTheme.typography.headlineLarge
        } else MaterialTheme.typography.displaySmall
        Text(stringResource(R.string.tab_today), style = titleStyle,
            modifier = Modifier.semantics { heading() })
    }
}

/**
 * «сегодня, 10:30 · Клиника» в одной строке; относительный день, время и место
 * приходят готовыми ресурсами.
 */
@Composable
private fun appointmentSubtitle(startsAt: Long, place: String, days: Long): String {
    val whenText = when {
        days <= 0L -> stringResource(R.string.today_appointment_today)
        days == 1L -> stringResource(R.string.today_appointment_tomorrow)
        else -> pluralStringResource(
            R.plurals.today_appointment_in_days,
            days.toInt(),
            days.toInt()
        )
    }
    val time = Instant.ofEpochMilli(startsAt)
        .atZone(ZoneId.systemDefault()).toLocalTime().hhmm()
    return if (place.isNotBlank()) {
        stringResource(R.string.today_appointment_time_place, whenText, time, place)
    } else {
        stringResource(R.string.today_appointment_time, whenText, time)
    }
}

@Composable
private fun MoodCheckInCard(
    mood: app.opora.data.db.MoodEntity?,
    onSelect: (Int) -> Unit,
    onDetails: () -> Unit
) {
    val current = mood?.mood
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val background = if (current == null) colors.secondaryContainer else colors.primaryContainer
    val ink = if (current == null) colors.onSecondaryContainer else colors.onPrimaryContainer
    OporaCard(color = background, contentPadding = 16.dp) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.home_block_mood), style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(current?.let { moodLevel(it).labelRes } ?: R.string.mood_scale_title),
                        style = MaterialTheme.typography.headlineMedium)
                }
                if (current != null && LocalDensity.current.fontScale < 1.3f) {
                    Spacer(Modifier.width(10.dp))
                    Surface(shape = CircleShape, color = colors.surface) {
                        Box(Modifier.padding(5.dp)) { MoodFace(current, selected = false, size = 56.dp) }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            MoodScaleOptions(current, onSelect)
            TextButton(onClick = onDetails, modifier = Modifier.align(Alignment.End),
                colors = ButtonDefaults.textButtonColors(contentColor = ink)) {
                Text(stringResource(if (current == null) R.string.today_add_details else R.string.today_details))
                Icon(Icons.Outlined.ChevronRight, null, modifier = Modifier.size(18.dp))
            }
            val sleep = mood?.sleepMinutes?.let { formatSleep(context, it) }
            val anxiety = mood?.anxiety
            if (sleep != null || anxiety != null) {
                Spacer(Modifier.height(8.dp))
                val sleepText = sleep?.let { stringResource(R.string.today_sleep, it) }
                val anxietyText = anxiety?.let { stringResource(R.string.today_anxiety, it) }
                val stats = when {
                    sleepText != null && anxietyText != null ->
                        stringResource(R.string.today_stats_join, sleepText, anxietyText)
                    else -> sleepText ?: anxietyText
                }
                Text(
                    stats.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = ink
                )
            }
        }
    }
}

@Composable
fun DoseRow(
    dose: DoseLogEntity,
    onTake: () -> Unit,
    onSkip: () -> Unit,
    onUndo: () -> Unit,
    onEditTime: (LocalTime) -> Unit,
    onDelete: () -> Unit,
    dosageText: String? = null,
    onOpenMedication: (() -> Unit)? = null,
    medication: MedicationEntity? = null,
    onPause: (() -> Unit)? = null,
    onResume: (() -> Unit)? = null,
    onDiscontinue: (() -> Unit)? = null,
    onDeleteMedication: (() -> Unit)? = null,
    nowMillis: Long = System.currentTimeMillis()
) {
    val actualTime = dose.takenAt?.let {
        Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalTime()
    }
    val snoozeTime = dose.activeSnoozeUntil(nowMillis)?.let {
        Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalTime()
    }
    val overdue = dose.isOverdue(nowMillis)
    val skippedLabel = stringResource(R.string.dose_status_skipped).lowercase()
    val missedLabel = stringResource(R.string.dose_status_missed).lowercase()
    val overdueLabel = stringResource(R.string.dose_status_overdue).lowercase()
    // Дозировка и статус — одна строка: «5 мг · принято в 09:12».
    val dosage = dosageText ?: dose.dosage
    val doseLabel = when (dose.status) {
        "taken" -> {
            val at = actualTime?.hhmm()
            if (at != null && at != dose.scheduledTime) {
                stringResource(R.string.dose_line_taken_at, dosage, at)
            } else {
                stringResource(R.string.dose_line_taken, dosage)
            }
        }
        "skipped" -> stringResource(R.string.dose_line_join, dosage, skippedLabel)
        "missed" -> stringResource(R.string.dose_line_join, dosage, missedLabel)
        else -> when {
            snoozeTime != null ->
                stringResource(R.string.dose_line_snoozed, dosage, snoozeTime.hhmm())
            overdue -> stringResource(R.string.dose_line_join, dosage, overdueLabel)
            else -> dosage
        }
    }
    val statusColor = when (dose.status) {
        "taken" -> MaterialTheme.colorScheme.primary
        "skipped" -> MaterialTheme.colorScheme.outline
        "missed" -> MaterialTheme.colorScheme.error
        else -> if (overdue) MaterialTheme.colorScheme.error
        else MaterialTheme.colorScheme.onSurfaceVariant
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        val time: @Composable () -> Unit = {
            Text(
                dose.scheduledTime,
                style = MaterialTheme.typography.titleSmall,
                color = statusColor,
                maxLines = 1,
                modifier = Modifier.padding(end = 8.dp)
                    .clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .padding(horizontal = 8.dp, vertical = 7.dp)
            )
        }
        val identity: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier) {
                Text(
                    dose.medicationName,
                    style = MaterialTheme.typography.titleSmall,
                    textDecoration = if (dose.status == "taken") TextDecoration.LineThrough else null,
                    color = if (dose.status == "taken") MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    doseLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = statusColor
                )
            }
        }
        val actions: @Composable RowScope.() -> Unit = {
            DoseStatusAction(
                dose = dose,
                onTake = onTake,
                onUndo = onUndo,
                interactive = medication?.active == true
            )
            DoseOverflowButton(
                dose = dose,
                onSkip = onSkip,
                onUndo = onUndo,
                onEditTime = onEditTime,
                onDelete = onDelete,
                onOpenMedication = onOpenMedication,
                medication = medication,
                onPause = onPause,
                onResume = onResume,
                onDiscontinue = onDiscontinue,
                onDeleteMedication = onDeleteMedication
            )
        }
        if (maxWidth < 276.dp || LocalDensity.current.fontScale >= 1.3f) {
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    time()
                    Spacer(Modifier.weight(1f))
                    actions()
                }
                identity(Modifier.fillMaxWidth().padding(horizontal = 4.dp))
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                time()
                identity(Modifier.weight(1f))
                actions()
            }
        }
    }
}

/** Крупный круг «принять»: пустой контур ожидает действия, галочка — уже принято. */
@Composable
fun DoseStatusAction(
    dose: DoseLogEntity,
    onTake: () -> Unit,
    onUndo: () -> Unit,
    interactive: Boolean = true
) {
    val takenUndoA11y = stringResource(R.string.dose_taken_a11y, dose.medicationName)
    val takenA11y = stringResource(R.string.dose_taken_prn_a11y, dose.medicationName)
    val clickAction: (() -> Unit)? = when {
        !interactive -> null
        dose.status == "taken" -> if (dose.isPrn) null else onUndo
        dose.status == "skipped" -> onUndo
        else -> onTake
    }
    val statusA11y = when (dose.status) {
        "taken" -> if (clickAction != null) takenUndoA11y else takenA11y
        "skipped" -> if (clickAction != null) {
            stringResource(R.string.actions_undo)
        } else {
            stringResource(R.string.a11y_dose_named, stringResource(R.string.dose_status_skipped), dose.medicationName)
        }
        "missed" -> if (clickAction != null) {
            stringResource(R.string.dose_take_late_a11y)
        } else {
            stringResource(R.string.a11y_dose_named, stringResource(R.string.dose_status_missed), dose.medicationName)
        }
        else -> if (clickAction != null) stringResource(R.string.dose_take_a11y) else null
    }
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .then(
                if (clickAction != null) {
                    Modifier.clickable(role = Role.Button, onClick = clickAction)
                } else {
                    Modifier
                }
            )
            .then(
                if (statusA11y != null) {
                    Modifier.semantics { contentDescription = statusA11y }
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        DoseStatusVisual(dose.status)
    }
}

/**
 * Единственный глиф статуса дозы. Внешний диаметр у taken / pending / missed /
 * skipped одинаков: у Material CheckCircle окружность занимает лишь 20/24
 * вьюпорта, поэтому заливка рисуется отдельным кругом, а не глифом.
 */
@Composable
fun DoseStatusVisual(
    status: String,
    modifier: Modifier = Modifier
) {
    val color = when (status) {
        "missed" -> MaterialTheme.colorScheme.error
        "skipped" -> MaterialTheme.colorScheme.outline
        else -> MaterialTheme.colorScheme.primary
    }
    Box(
        modifier
            .size(38.dp)
            .testTag("dose-status-visual"),
        contentAlignment = Alignment.Center
    ) {
        when (status) {
            "taken" -> {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(color, CircleShape)
                )
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.size(OporaIconSize.row)
                )
            }
            "skipped" -> {
                Box(
                    Modifier
                        .fillMaxSize()
                        .border(2.dp, color, CircleShape)
                )
                Icon(
                    Icons.Outlined.Close,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(OporaIconSize.inline)
                )
            }
            else -> Box(
                Modifier
                    .fillMaxSize()
                    .border(2.dp, color, CircleShape)
            )
        }
    }
}

/** Меню действий приёма, общее для списка дня, карточки лекарства и истории. */
@Composable
fun DoseOverflowButton(
    dose: DoseLogEntity,
    onSkip: () -> Unit,
    onUndo: () -> Unit,
    onEditTime: (LocalTime) -> Unit,
    onDelete: () -> Unit,
    onOpenMedication: (() -> Unit)? = null,
    medication: MedicationEntity? = null,
    onPause: (() -> Unit)? = null,
    onResume: (() -> Unit)? = null,
    onDiscontinue: (() -> Unit)? = null,
    onDeleteMedication: (() -> Unit)? = null
) {
    MedActionsMenu(
        medication = medication,
        dose = dose,
        callbacks = MedActionCallbacks(
            onSkip = onSkip,
            onEditTime = onEditTime,
            onUndo = onUndo,
            onDeleteDose = onDelete,
            onPause = onPause,
            onResume = onResume,
            onDiscontinue = onDiscontinue,
            onEditMedication = onOpenMedication,
            onDeleteMedication = onDeleteMedication
        ),
        contentDescription = stringResource(
            R.string.a11y_dose_overflow,
            dose.medicationName,
            dose.scheduledTime
        )
    )
}
