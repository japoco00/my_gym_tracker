package com.jacopo.mygymtracker.ui.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Info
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
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.domain.model.Category
import com.jacopo.mygymtracker.domain.model.LoggedSet
import com.jacopo.mygymtracker.domain.model.WeightUnit
import com.jacopo.mygymtracker.domain.progress.MAX_ESTIMATE_REPS
import com.jacopo.mygymtracker.domain.progress.MetricQuantity
import com.jacopo.mygymtracker.domain.progress.ProgressMetric
import com.jacopo.mygymtracker.domain.progress.RepMax
import com.jacopo.mygymtracker.domain.progress.SessionProgress
import com.jacopo.mygymtracker.ui.components.AppHeader
import com.jacopo.mygymtracker.ui.components.BackButton
import com.jacopo.mygymtracker.ui.components.ConnectedToggles
import com.jacopo.mygymtracker.ui.components.EmptyStateText
import com.jacopo.mygymtracker.ui.components.Pill
import com.jacopo.mygymtracker.ui.components.SectionLabel
import com.jacopo.mygymtracker.ui.components.ShapeBadge
import com.jacopo.mygymtracker.ui.components.segmentedItems
import com.jacopo.mygymtracker.ui.exercises.ExerciseHowToSheet
import com.jacopo.mygymtracker.ui.format.formatDate
import com.jacopo.mygymtracker.ui.format.formatDuration
import com.jacopo.mygymtracker.ui.format.formatSet
import com.jacopo.mygymtracker.ui.format.formatWhole
import com.jacopo.mygymtracker.ui.format.formatWithUnit
import com.jacopo.mygymtracker.ui.format.label
import com.jacopo.mygymtracker.ui.theme.AppTheme
import java.time.Duration
import java.time.Instant

@Composable
fun ExerciseProgressScreen(
    uiState: ExerciseProgressUiState,
    onBack: () -> Unit,
    onMetricSelect: (ProgressMetric) -> Unit,
    onWorkoutClick: (sessionId: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var isHowToShown by rememberSaveable { mutableStateOf(false) }
    uiState.libraryId?.takeIf { isHowToShown }?.let { id ->
        ExerciseHowToSheet(libraryId = id, onDismiss = { isHowToShown = false })
    }
    Scaffold(
        topBar = {
            ProgressHeader(
                uiState = uiState,
                scrollBehavior = scrollBehavior,
                onBack = onBack,
                onShowHowTo = { isHowToShown = true },
            )
        },
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
    ) { innerPadding ->
        when {
            uiState.isLoading -> Unit
            uiState.sessions.isEmpty() -> EmptyStateText(
                text = stringResource(R.string.progress_empty),
                modifier = Modifier
                    .padding(innerPadding)
                    .padding(horizontal = 28.dp, vertical = 16.dp),
            )
            else -> ProgressContent(
                uiState = uiState,
                onMetricSelect = onMetricSelect,
                onWorkoutClick = onWorkoutClick,
                modifier = Modifier.padding(innerPadding),
            )
        }
    }
}

/**
 * The exercise's name over its category and workout count, with the metric's record in a sunny badge, after a
 * "How to" button when the exercise is from the library.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ProgressHeader(
    uiState: ExerciseProgressUiState,
    scrollBehavior: TopAppBarScrollBehavior,
    onBack: () -> Unit,
    onShowHowTo: () -> Unit,
) {
    val workoutCount =
        pluralStringResource(R.plurals.history_workout_count, uiState.sessions.size, uiState.sessions.size)
    AppHeader(
        title = uiState.exerciseName,
        scrollBehavior = scrollBehavior,
        navigationIcon = {
            BackButton(onClick = onBack)
        },
        actions = {
            if (uiState.libraryId != null) {
                IconButton(onClick = onShowHowTo) {
                    Icon(imageVector = Icons.Outlined.Info, contentDescription = stringResource(R.string.how_to))
                }
            }
            uiState.record?.valueOf(uiState.metric)?.let { best ->
                val (value, unit) = uiState.metric.valueAndUnit(best, uiState.weightUnit)
                ShapeBadge(
                    shape = MaterialShapes.Sunny,
                    value = value,
                    label = unit,
                    size = 64.dp,
                    contentDescription = stringResource(
                        R.string.progress_best_description,
                        uiState.metric.label(),
                        uiState.metric.format(best, uiState.weightUnit),
                    ),
                    modifier = Modifier.padding(end = 4.dp),
                )
            }
        },
        pills = {
            if (!uiState.isLoading) {
                uiState.category?.let { category -> Pill { Text(text = category.label()) } }
                Pill(icon = painterResource(R.drawable.ic_history), text = workoutCount)
            }
        },
        collapsedSubtitle = { Text(text = workoutCount) },
    )
}

/** The metric toggles and chart, then the records, rep maxes and workouts, each row opening its workout. */
@Composable
private fun ProgressContent(
    uiState: ExerciseProgressUiState,
    onMetricSelect: (ProgressMetric) -> Unit,
    onWorkoutClick: (sessionId: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sessions = uiState.sessions.asReversed()
    val sectionLabelModifier = Modifier.padding(top = 22.dp)
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        contentPadding = PaddingValues(16.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        item(key = "metrics") {
            ConnectedToggles(
                options = uiState.metrics,
                selected = uiState.metric,
                onSelect = onMetricSelect,
                label = { it.label() },
                fillWidth = true,
            )
        }
        item(key = "chart") {
            ChartCard(uiState = uiState, modifier = Modifier.padding(top = 14.dp))
        }
        if (uiState.records.isNotEmpty()) {
            item(key = "records") {
                SectionLabel(text = stringResource(R.string.progress_records), modifier = sectionLabelModifier)
            }
            segmentedItems(
                items = uiState.records.toList(),
                key = { (metric, _) -> metric },
            ) { (metric, session), shapes ->
                RecordListItem(
                    title = metric.label(),
                    value = metric.format(session.valueOf(metric), uiState.weightUnit),
                    performedAt = session.performedAt,
                    shapes = shapes,
                    onClick = { onWorkoutClick(session.sessionId) },
                )
            }
        }
        if (uiState.repMaxes.isNotEmpty()) {
            item(key = "repMaxes") {
                SectionLabel(text = stringResource(R.string.progress_rep_maxes), modifier = sectionLabelModifier)
            }
            segmentedItems(items = uiState.repMaxes, key = { "repMax${it.reps}" }) { repMax, shapes ->
                RecordListItem(
                    title = pluralStringResource(R.plurals.reps_count, repMax.reps, repMax.reps),
                    value = uiState.weightUnit.formatWithUnit(repMax.weightKg),
                    performedAt = repMax.performedAt,
                    shapes = shapes,
                    onClick = { onWorkoutClick(repMax.sessionId) },
                )
            }
        }
        item(key = "sessions") {
            SectionLabel(text = stringResource(R.string.progress_sessions), modifier = sectionLabelModifier)
        }
        segmentedItems(items = sessions, key = { it.sessionId }) { session, shapes ->
            SessionListItem(
                session = session,
                uiState = uiState,
                shapes = shapes,
                onClick = { onWorkoutClick(session.sessionId) },
            )
        }
    }
}

/** The metric's description over its chart. */
@Composable
private fun ChartCard(uiState: ExerciseProgressUiState, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.extraLarge)
            .padding(16.dp),
    ) {
        Text(
            text = uiState.metric.description(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (uiState.chartSessions.isEmpty()) {
            Text(
                text = stringResource(R.string.progress_no_chart_data),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 16.dp),
            )
        } else {
            ProgressChart(
                sessions = uiState.chartSessions,
                metric = uiState.metric,
                record = uiState.record,
                weightUnit = uiState.weightUnit,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .height(200.dp),
            )
        }
    }
}

/** A workout's value for the metric over its best set; the record's is tinted and starred. */
@Composable
private fun SessionListItem(
    session: SessionProgress,
    uiState: ExerciseProgressUiState,
    shapes: ListItemShapes,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isRecord = session.sessionId == uiState.record?.sessionId
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        overlineContent = { Text(text = formatDate(session.performedAt)) },
        supportingContent = {
            session.bestSet?.let { set ->
                val best =
                    formatSet(uiState.trackingType, uiState.weightUnit, set.reps, set.weightKg, set.durationSeconds)
                Text(text = stringResource(R.string.progress_best_set, best))
            }
        },
        trailingContent = if (isRecord) {
            {
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = stringResource(R.string.progress_personal_record),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        } else {
            null
        },
        colors = if (isRecord) {
            ListItemDefaults.segmentedColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                overlineContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                supportingContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        } else {
            ListItemDefaults.segmentedColors()
        },
        modifier = modifier,
    ) {
        Text(
            text = uiState.metric.format(session.valueOf(uiState.metric), uiState.weightUnit),
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** What a record is of, e.g. a metric or a rep count, over the day it was set, with its [value] at the end. */
@Composable
private fun RecordListItem(
    title: String,
    value: String,
    performedAt: Instant,
    shapes: ListItemShapes,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        supportingContent = { Text(text = formatDate(performedAt)) },
        trailingContent = {
            Text(text = value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        },
        modifier = modifier,
    ) {
        Text(text = title)
    }
}

/** [value] with its unit, e.g. `82.5 kg`, `12 reps` or `1:30 min`; `–` without a positive value. */
@Composable
private fun ProgressMetric.format(value: Double?, weightUnit: WeightUnit): String =
    if (value == null || value <= 0) {
        stringResource(R.string.progress_no_value)
    } else {
        val (number, unit) = valueAndUnit(value, weightUnit)
        stringResource(R.string.weight_with_unit, number, unit)
    }

/** [value] and its unit apart: weights with decimals, volume in whole units, durations as `m:ss`. */
@Composable
private fun ProgressMetric.valueAndUnit(value: Double, weightUnit: WeightUnit): Pair<String, String> =
    when (quantity) {
        MetricQuantity.WEIGHT_KG -> weightUnit.format(value) to weightUnit.label()
        MetricQuantity.VOLUME_KG -> weightUnit.formatWhole(value) to weightUnit.label()
        MetricQuantity.REPS -> value.toInt().let { reps ->
            reps.toString() to pluralStringResource(R.plurals.progress_unit_reps, reps)
        }
        MetricQuantity.SECONDS -> formatDuration(value.toLong()) to stringResource(
            if (value >= 3_600) R.string.progress_unit_hours else R.string.progress_unit_minutes,
        )
    }

@Composable
private fun ProgressMetric.label(): String = stringResource(
    when (this) {
        ProgressMetric.ESTIMATED_ONE_REP_MAX -> R.string.progress_metric_e1rm
        ProgressMetric.HEAVIEST_WEIGHT -> R.string.progress_metric_heaviest
        ProgressMetric.SESSION_VOLUME -> R.string.progress_metric_volume
        ProgressMetric.MOST_REPS -> R.string.progress_metric_most_reps
        ProgressMetric.TOTAL_REPS -> R.string.progress_metric_total_reps
        ProgressMetric.LONGEST_SET -> R.string.progress_metric_longest
        ProgressMetric.TOTAL_DURATION -> R.string.progress_metric_total_duration
    },
)

@Composable
private fun ProgressMetric.description(): String = when (this) {
    ProgressMetric.ESTIMATED_ONE_REP_MAX ->
        pluralStringResource(R.plurals.progress_metric_e1rm_description, MAX_ESTIMATE_REPS, MAX_ESTIMATE_REPS)
    ProgressMetric.HEAVIEST_WEIGHT -> stringResource(R.string.progress_metric_heaviest_description)
    ProgressMetric.SESSION_VOLUME -> stringResource(R.string.progress_metric_volume_description)
    ProgressMetric.MOST_REPS -> stringResource(R.string.progress_metric_most_reps_description)
    ProgressMetric.TOTAL_REPS -> stringResource(R.string.progress_metric_total_reps_description)
    ProgressMetric.LONGEST_SET -> stringResource(R.string.progress_metric_longest_description)
    ProgressMetric.TOTAL_DURATION -> stringResource(R.string.progress_metric_total_duration_description)
}

@Preview(showBackground = true)
@Composable
private fun ExerciseProgressScreenPreview() {
    val now = Instant.now()
    val sessions = listOf(80.0, 85.0, 82.5).mapIndexed { index, heaviestKg ->
        SessionProgress(
            sessionId = index,
            performedAt = now.minus(Duration.ofDays(7L * (2 - index))),
            heaviestKg = heaviestKg,
            estimatedOneRepMaxKg = heaviestKg * (1 + 8 / 30.0),
            volumeKg = heaviestKg * 8 * 3,
            mostReps = 8,
            totalReps = 24,
            longestSeconds = 0,
            totalSeconds = 0,
            bestSet = LoggedSet(reps = 8, weightKg = heaviestKg),
        )
    }
    AppTheme {
        ExerciseProgressScreen(
            uiState = ExerciseProgressUiState(
                exerciseName = "Bench Press",
                category = Category.CHEST,
                sessions = sessions,
                repMaxes = listOf(100.0, 95.0, 90.0).mapIndexed { index, kg -> RepMax(index + 1, kg, 1, now) },
                isLoading = false,
            ),
            onBack = {},
            onMetricSelect = {},
            onWorkoutClick = {},
        )
    }
}
