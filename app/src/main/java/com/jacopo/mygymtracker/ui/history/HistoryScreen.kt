package com.jacopo.mygymtracker.ui.history

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.domain.history.groupByDay
import com.jacopo.mygymtracker.domain.history.groupByWeek
import com.jacopo.mygymtracker.domain.history.monthWeeks
import com.jacopo.mygymtracker.domain.model.BodyWeight
import com.jacopo.mygymtracker.domain.model.WeightUnit
import com.jacopo.mygymtracker.domain.model.WorkoutSummary
import com.jacopo.mygymtracker.ui.components.AppBottomSheet
import com.jacopo.mygymtracker.ui.components.AppHeader
import com.jacopo.mygymtracker.ui.components.ConnectedToggles
import com.jacopo.mygymtracker.ui.components.EmptyStateText
import com.jacopo.mygymtracker.ui.components.FloatingDockClearance
import com.jacopo.mygymtracker.ui.components.Pill
import com.jacopo.mygymtracker.ui.components.SectionLabel
import com.jacopo.mygymtracker.ui.components.segmentedItems
import com.jacopo.mygymtracker.ui.components.TabScreenContainerColor
import com.jacopo.mygymtracker.ui.components.tabCascade
import com.jacopo.mygymtracker.ui.format.formatDate
import com.jacopo.mygymtracker.ui.format.formatDuration
import com.jacopo.mygymtracker.ui.format.formatMonthYear
import com.jacopo.mygymtracker.ui.format.formatVolume
import com.jacopo.mygymtracker.ui.format.formatWeekdayTime
import com.jacopo.mygymtracker.ui.format.formatWithUnit
import com.jacopo.mygymtracker.ui.format.shortDateFormatter
import com.jacopo.mygymtracker.ui.theme.AppTheme
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle

@Composable
fun HistoryScreen(
    uiState: HistoryUiState,
    onWorkoutClick: (sessionId: Int) -> Unit,
    onBodyWeightClick: () -> Unit,
    onToggleSelection: (sessionId: Int) -> Unit,
    onClearSelection: () -> Unit,
    onDeleteSelected: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val haptics = LocalHapticFeedback.current
    var isDeleteDialogOpen by rememberSaveable { mutableStateOf(false) }
    var isCalendarShown by rememberSaveable { mutableStateOf(false) }
    // null follows the current month, so the calendar moves on with the date.
    var shownMonth by rememberSaveable { mutableStateOf<YearMonth?>(null) }
    var openDay by rememberSaveable { mutableStateOf<LocalDate?>(null) }

    BackHandler(enabled = uiState.isSelecting, onBack = onClearSelection)

    // Waits for the workouts to load when restored after process death.
    openDay?.let { day ->
        uiState.workoutsByDay[day]?.let { workouts ->
            DayWorkoutsSheet(
                day = day,
                workouts = workouts,
                weightUnit = uiState.weightUnit,
                onWorkoutClick = { sessionId ->
                    openDay = null
                    onWorkoutClick(sessionId)
                },
                onDismiss = { openDay = null },
            )
        }
    }

    if (isDeleteDialogOpen && uiState.isSelecting) {
        val selectedCount = uiState.selectedEntries.size
        AlertDialog(
            onDismissRequest = { isDeleteDialogOpen = false },
            title = {
                Text(pluralStringResource(R.plurals.history_delete_selected_title, selectedCount, selectedCount))
            },
            text = {
                Text(pluralStringResource(R.plurals.history_delete_selected_message, selectedCount, selectedCount))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        isDeleteDialogOpen = false
                        onDeleteSelected()
                    },
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { isDeleteDialogOpen = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    Scaffold(
        topBar = {
            val selectedCount = uiState.selectedEntries.size
            AppHeader(
                title = if (uiState.isSelecting) {
                    pluralStringResource(R.plurals.history_selected_count, selectedCount, selectedCount)
                } else {
                    stringResource(R.string.history_title)
                },
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    if (uiState.isSelecting) {
                        IconButton(onClick = onClearSelection) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.action_cancel),
                            )
                        }
                    }
                },
                actions = {
                    if (uiState.isSelecting) {
                        IconButton(onClick = { isDeleteDialogOpen = true }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = stringResource(R.string.action_delete),
                            )
                        }
                    } else {
                        ConnectedToggles(
                            options = listOf(false, true),
                            selected = isCalendarShown,
                            onSelect = { isCalendarShown = it },
                            label = { isCalendar ->
                                stringResource(
                                    if (isCalendar) R.string.history_view_calendar else R.string.history_view_list,
                                )
                            },
                            modifier = Modifier.padding(end = 12.dp),
                        )
                    }
                },
                pills = { if (!uiState.isLoading) HeaderPills(uiState.workoutCount, uiState.streakWeeks) },
                modifier = Modifier.tabCascade(),
            ) {
                if (!isCalendarShown) {
                    WeekStrip(days = uiState.weekDays, today = uiState.today, trainedDays = uiState.workoutsByDay.keys)
                }
            }
        },
        containerColor = TabScreenContainerColor,
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
    ) { innerPadding ->
        if (uiState.isLoading) return@Scaffold
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = FloatingDockClearance),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            item(key = "body-weight") {
                BodyWeightItem(
                    latest = uiState.latestBodyWeight,
                    weightUnit = uiState.weightUnit,
                    enabled = !uiState.isSelecting,
                    onClick = onBodyWeightClick,
                    modifier = Modifier
                        .animateItem()
                        .tabCascade()
                        .padding(bottom = 16.dp),
                )
            }
            when {
                uiState.weeks.isEmpty() -> item(key = "empty") {
                    EmptyStateText(
                        text = stringResource(R.string.history_empty),
                        modifier = Modifier
                            .tabCascade()
                            .padding(horizontal = 12.dp),
                    )
                }
                isCalendarShown -> item(key = "calendar") {
                    MonthCalendar(
                        month = shownMonth ?: YearMonth.from(uiState.today),
                        today = uiState.today,
                        firstDayOfWeek = uiState.firstDayOfWeek,
                        firstWorkoutMonth = uiState.firstWorkoutMonth,
                        workoutsByDay = uiState.workoutsByDay,
                        onMonthChange = { shownMonth = it },
                        onDayClick = { day ->
                            val workouts = uiState.workoutsByDay.getValue(day)
                            if (workouts.size == 1) onWorkoutClick(workouts.single().id) else openDay = day
                        },
                        modifier = Modifier
                            .animateItem()
                            .tabCascade(),
                    )
                }
                else -> uiState.weeks.forEachIndexed { weekIndex, week ->
                    item(key = "week-${week.start}") {
                        SectionLabel(
                            text = weekLabel(week.start, thisWeek = uiState.weekDays.firstOrNull()),
                            modifier = Modifier
                                .animateItem()
                                .tabCascade()
                                .padding(top = if (weekIndex == 0) 0.dp else 16.dp),
                        )
                    }
                    segmentedItems(items = week.workouts, key = { it.id }) { workout, shapes ->
                        val isSelected = workout.id in uiState.selectedEntries
                        fun toggleWithHaptics() {
                            val feedback = if (isSelected) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn
                            haptics.performHapticFeedback(feedback)
                            onToggleSelection(workout.id)
                        }
                        WorkoutListItem(
                            workout = workout,
                            weightUnit = uiState.weightUnit,
                            selected = isSelected,
                            shapes = shapes,
                            onClick = {
                                if (uiState.isSelecting) {
                                    toggleWithHaptics()
                                } else {
                                    onWorkoutClick(workout.id)
                                }
                            },
                            onLongClick = { toggleWithHaptics() },
                            modifier = Modifier
                                .animateItem()
                                .tabCascade(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderPills(workoutCount: Int, streakWeeks: Int) {
    Pill(
        icon = painterResource(R.drawable.ic_fitness_center),
        text = pluralStringResource(R.plurals.history_workout_count, workoutCount, workoutCount),
    )
    if (streakWeeks > 0) {
        Pill(
            icon = painterResource(R.drawable.ic_history),
            text = pluralStringResource(R.plurals.history_week_streak, streakWeeks, streakWeeks),
        )
    }
}

/** The current week, one day per column. */
@Composable
private fun WeekStrip(days: List<LocalDate>, today: LocalDate, trainedDays: Set<LocalDate>) {
    val locale = LocalConfiguration.current.locales[0]
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
    ) {
        days.forEach { day ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.semantics(mergeDescendants = true) {},
            ) {
                Text(
                    text = day.dayOfWeek.getDisplayName(TextStyle.NARROW, locale),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                DayCell(day = day, today = today, isTrained = day in trainedDays, modifier = Modifier.size(40.dp))
            }
        }
    }
}

/**
 * [month]'s days in weeks starting on [firstDayOfWeek]; a trained day opens its workouts through [onDayClick].
 * The arrows stop at [firstWorkoutMonth] and at the current one.
 *
 * @param firstWorkoutMonth the month of the first workout, or null without any.
 */
@Composable
private fun MonthCalendar(
    month: YearMonth,
    today: LocalDate,
    firstDayOfWeek: DayOfWeek,
    firstWorkoutMonth: YearMonth?,
    workoutsByDay: Map<LocalDate, List<WorkoutSummary>>,
    onMonthChange: (YearMonth) -> Unit,
    onDayClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentMonth = YearMonth.from(today)
    val firstMonth = firstWorkoutMonth ?: currentMonth
    val weeks = remember(month, firstDayOfWeek) { monthWeeks(month, firstDayOfWeek) }
    val workoutCount = weeks.sumOf { week -> week.sumOf { day -> workoutsByDay[day]?.size ?: 0 } }
    val locale = LocalConfiguration.current.locales[0]
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.extraLarge)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onMonthChange(month.minusMonths(1)) }, enabled = month > firstMonth) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.history_previous_month),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Text(
                    text = formatMonthYear(month),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = pluralStringResource(R.plurals.history_workout_count, workoutCount, workoutCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { onMonthChange(month.plusMonths(1)) }, enabled = month < currentMonth) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.history_next_month),
                )
            }
        }
        Row(modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)) {
            repeat(7) { offset ->
                Text(
                    text = firstDayOfWeek.plus(offset.toLong()).getDisplayName(TextStyle.NARROW, locale),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        weeks.forEach { week ->
            Row {
                week.forEach { day ->
                    val cellModifier = Modifier
                        .weight(1f)
                        .padding(2.dp)
                        .aspectRatio(1f)
                    if (day == null) {
                        Spacer(modifier = cellModifier)
                    } else {
                        val isTrained = day in workoutsByDay
                        DayCell(
                            day = day,
                            today = today,
                            isTrained = isTrained,
                            modifier = cellModifier,
                            onClick = { onDayClick(day) }.takeIf { isTrained },
                        )
                    }
                }
            }
        }
    }
}

/** A day in the [WeekStrip] or [MonthCalendar]: a cookie when trained, an outline for today, muted when still ahead. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DayCell(
    day: LocalDate,
    today: LocalDate,
    isTrained: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val trainedDescription = stringResource(R.string.history_day_trained)
    val cookie = MaterialShapes.Cookie9Sided.toShape()
    val isToday = day == today
    val decoration = when {
        isTrained -> Modifier.background(MaterialTheme.colorScheme.primary, cookie)
        isToday -> Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
        else -> Modifier
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .then(decoration)
            .then(if (onClick != null) Modifier.clip(cookie).clickable(role = Role.Button, onClick = onClick) else Modifier)
            .semantics { if (isTrained) stateDescription = trainedDescription },
    ) {
        Text(
            text = day.dayOfMonth.toString(),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (isTrained || isToday) FontWeight.SemiBold else null,
            color = when {
                isTrained -> MaterialTheme.colorScheme.onPrimary
                isToday -> MaterialTheme.colorScheme.primary
                day.isAfter(today) -> MaterialTheme.colorScheme.outline
                else -> MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

@Composable
private fun weekLabel(start: LocalDate, thisWeek: LocalDate?): String = when (start) {
    thisWeek -> stringResource(R.string.history_this_week)
    thisWeek?.minusWeeks(1) -> stringResource(R.string.history_last_week)
    else -> stringResource(R.string.history_week_of, shortDateFormatter().format(start))
}

/** Opens the body weight log: the latest weight and its date, or a hint when nothing is logged. */
@Composable
private fun BodyWeightItem(
    latest: BodyWeight?,
    weightUnit: WeightUnit,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SegmentedListItem(
        onClick = onClick,
        enabled = enabled,
        shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
        modifier = modifier,
        supportingContent = {
            Text(text = if (latest != null) formatDate(latest.date) else stringResource(R.string.body_weight_hint))
        },
        trailingContent = latest?.let {
            {
                Text(
                    text = weightUnit.formatWithUnit(it.weightKg),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        },
    ) {
        Text(text = stringResource(R.string.body_weight_title), fontWeight = FontWeight.SemiBold)
    }
}

/** A finished workout in the list: a tap opens it, or toggles it while selecting; a long press toggles it. */
@Composable
private fun WorkoutListItem(
    workout: WorkoutSummary,
    weightUnit: WeightUnit,
    selected: Boolean,
    shapes: ListItemShapes,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SegmentedListItem(
        checked = selected,
        onCheckedChange = { onClick() },
        onLongClick = onLongClick,
        shapes = shapes,
        modifier = modifier,
        overlineContent = { WorkoutTime(workout) },
        trailingContent = { WorkoutTotals(workout, weightUnit) },
    ) {
        WorkoutName(workout)
    }
}

/** The workouts of a [day] that has more than one; a tap opens one. */
@Composable
private fun DayWorkoutsSheet(
    day: LocalDate,
    workouts: List<WorkoutSummary>,
    weightUnit: WeightUnit,
    onWorkoutClick: (sessionId: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AppBottomSheet(onDismissRequest = onDismiss) { hideThen ->
        Text(
            text = formatDate(day),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            contentPadding = PaddingValues(start = 24.dp, top = 16.dp, end = 24.dp, bottom = 40.dp),
            modifier = Modifier.weight(1f, fill = false),
        ) {
            segmentedItems(items = workouts, key = { it.id }) { workout, shapes ->
                SegmentedListItem(
                    onClick = { hideThen { onWorkoutClick(workout.id) } },
                    shapes = shapes,
                    overlineContent = { WorkoutTime(workout) },
                    trailingContent = { WorkoutTotals(workout, weightUnit) },
                ) {
                    WorkoutName(workout)
                }
            }
        }
    }
}

@Composable
private fun WorkoutTime(workout: WorkoutSummary) {
    val durationSeconds = Duration.between(workout.startedAt, workout.finishedAt).seconds
    Text(
        text = stringResource(
            R.string.history_workout_time,
            formatWeekdayTime(workout.startedAt),
            formatDuration(durationSeconds),
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun WorkoutTotals(workout: WorkoutSummary, weightUnit: WeightUnit) {
    Column(horizontalAlignment = Alignment.End) {
        Text(
            text = pluralStringResource(R.plurals.history_set_count, workout.setCount, workout.setCount),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (workout.volumeKg > 0.0) Text(weightUnit.formatVolume(workout.volumeKg))
    }
}

@Composable
private fun WorkoutName(workout: WorkoutSummary) {
    Text(
        text = workout.routineName,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

private fun previewWorkout(id: Int, routineName: String, day: LocalDate, minutes: Long): WorkoutSummary {
    val startedAt = day.atTime(18, 30).atZone(ZoneId.systemDefault()).toInstant()
    return WorkoutSummary(id, routineName, startedAt, startedAt.plusSeconds(minutes * 60), 18, 4_320.0)
}

@Preview(showBackground = true)
@Composable
private fun HistoryScreenPreview() {
    val today = LocalDate.of(2025, 10, 15)
    val thisWeek = today.minusDays(2)
    val workouts = listOf(
        previewWorkout(3, "Push Day", today, 62),
        previewWorkout(2, "Leg Day", thisWeek, 55),
        previewWorkout(1, "Pull Day", thisWeek.minusDays(4), 48),
    )
    AppTheme {
        HistoryScreen(
            uiState = HistoryUiState(
                weeks = groupByWeek(workouts, ZoneId.systemDefault(), DayOfWeek.MONDAY),
                streakWeeks = 2,
                today = today,
                weekDays = (0L..6L).map(thisWeek::plusDays),
                workoutsByDay = groupByDay(workouts, ZoneId.systemDefault()),
                latestBodyWeight = BodyWeight(date = today, weightKg = 78.4),
                isLoading = false,
            ),
            onWorkoutClick = {},
            onBodyWeightClick = {},
            onToggleSelection = {},
            onClearSelection = {},
            onDeleteSelected = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun MonthCalendarPreview() {
    val today = LocalDate.of(2025, 10, 15)
    val workouts = listOf(15, 13, 10, 8, 8, 6, 3, 1).mapIndexed { id, dayOfMonth ->
        previewWorkout(id, "Push Day", today.withDayOfMonth(dayOfMonth), 60)
    }
    AppTheme {
        MonthCalendar(
            month = YearMonth.from(today),
            today = today,
            firstDayOfWeek = DayOfWeek.MONDAY,
            firstWorkoutMonth = YearMonth.from(today),
            workoutsByDay = groupByDay(workouts, ZoneId.systemDefault()),
            onMonthChange = {},
            onDayClick = {},
        )
    }
}
