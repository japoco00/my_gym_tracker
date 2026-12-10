package com.jacopo.mygymtracker.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.graphics.shapes.Morph
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.domain.model.Category
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.LoggedSet
import com.jacopo.mygymtracker.domain.model.SetType
import com.jacopo.mygymtracker.domain.model.TrackingType
import com.jacopo.mygymtracker.domain.model.WeightUnit
import com.jacopo.mygymtracker.domain.model.formatWeight
import com.jacopo.mygymtracker.domain.model.matchLastTime
import com.jacopo.mygymtracker.domain.model.normalSetNumbers
import com.jacopo.mygymtracker.domain.plates.BarbellSetup
import com.jacopo.mygymtracker.domain.plates.platesPerSide
import com.jacopo.mygymtracker.ui.format.formatSet
import com.jacopo.mygymtracker.ui.format.label
import com.jacopo.mygymtracker.ui.format.setMarker
import com.jacopo.mygymtracker.ui.format.setName
import com.jacopo.mygymtracker.ui.theme.AppTheme
import kotlinx.coroutines.delay

/** The set marker and tick columns, a 48dp touch target each. */
private val SideColumnWidth = 48.dp
private val ColumnGap = 4.dp
private val EdgePadding = 8.dp

/** How much wider the previous column is than a value one: it holds a whole set, e.g. "80 kg × 8". */
private const val PREVIOUS_COLUMN_WEIGHT = 1.6f
private const val NO_PREVIOUS = "–"

/** Gap between the tick's haptic and the record's, so they read as two beats. */
private const val PR_HAPTIC_DELAY_MS = 150L

/** Where a [SetTable] is shown, which decides its columns. */
sealed interface SetTableMode {
    /** A routine: the values to aim for. */
    data object Plan : SetTableMode

    /** A finished workout: the values as done, with their RPE. */
    data object Log : SetTableMode

    /**
     * A workout in progress: as [Log], plus last time's set to copy and a tick per set.
     *
     * @param previousSets the sets performed last time; each row shows the one it repeats.
     * @param nextSetKey the key of the workout's next set to do, highlighted; null when every set is ticked.
     * @param prSetKeys the keys of the sets that are records, tagged as such.
     */
    data class Live(val previousSets: List<LoggedSet>, val nextSetKey: String?, val prSetKeys: Set<String>) : SetTableMode
}

/**
 * The sets of [exercise] as a table: a header, then a row per set with its values as text cells, edited in place.
 * Tap a set's marker to change its type or delete it, or swipe the row away. While a barbell's weight has focus,
 * the plates to load per side show under it.
 *
 * @param barbell the bar and plates in [weightUnit], for the plates hint.
 */
@Composable
fun SetTable(
    exercise: ExerciseUiState,
    weightUnit: WeightUnit,
    barbell: BarbellSetup,
    mode: SetTableMode,
    onEditSet: (SetEdit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val columns = valueColumns(exercise.exercise.trackingType, mode)
    val types = exercise.sets.map { it.type }
    val numbers = types.normalSetNumbers()
    val lastTime = if (mode is SetTableMode.Live) types.matchLastTime(mode.previousSets) else null
    Column(modifier = modifier) {
        HeaderRow(columns = columns, weightUnit = weightUnit, isLive = mode is SetTableMode.Live)
        exercise.sets.forEachIndexed { index, set ->
            key(set.key) {
                SwipeToDeleteContainer(onDelete = { onEditSet(SetEdit.Delete(exercise.key, set.key)) }) {
                    SetLine(
                        exercise = exercise,
                        set = set,
                        number = numbers[index],
                        previous = lastTime?.get(index),
                        columns = columns,
                        weightUnit = weightUnit,
                        barbell = barbell,
                        mode = mode,
                        onEditSet = onEditSet,
                    )
                }
            }
        }
    }
}

private enum class ValueColumn { WEIGHT, ADDED_WEIGHT, REPS, TIME, RPE }

private fun valueColumns(trackingType: TrackingType, mode: SetTableMode): List<ValueColumn> {
    val values = when (trackingType) {
        TrackingType.WEIGHT_REPS -> listOf(ValueColumn.WEIGHT, ValueColumn.REPS)
        TrackingType.REPS -> listOf(ValueColumn.ADDED_WEIGHT, ValueColumn.REPS)
        TrackingType.DURATION -> listOf(ValueColumn.TIME)
    }
    // How hard a set felt is only known once it's done.
    return if (mode == SetTableMode.Plan) values else values + ValueColumn.RPE
}

/** The column's name in the header, short to fit, e.g. "kg". */
@Composable
private fun ValueColumn.header(unit: WeightUnit): String = when (this) {
    ValueColumn.WEIGHT -> unit.label()
    ValueColumn.ADDED_WEIGHT -> stringResource(R.string.set_column_added_weight, unit.label())
    ValueColumn.REPS -> stringResource(R.string.set_reps)
    ValueColumn.TIME -> stringResource(R.string.set_time)
    ValueColumn.RPE -> stringResource(R.string.set_rpe)
}

/** What a cell of the column holds, for accessibility, e.g. "Weight (kg)". */
@Composable
private fun ValueColumn.cellLabel(unit: WeightUnit): String = when (this) {
    ValueColumn.WEIGHT -> stringResource(R.string.set_weight, unit.label())
    ValueColumn.ADDED_WEIGHT -> stringResource(R.string.set_added_weight, unit.label())
    ValueColumn.REPS, ValueColumn.TIME, ValueColumn.RPE -> header(unit)
}

/** A line of the table; the header and the sets share it, so their columns line up. */
@Composable
private fun TableRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(ColumnGap),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth(),
        content = content,
    )
}

@Composable
private fun HeaderRow(columns: List<ValueColumn>, weightUnit: WeightUnit, isLive: Boolean) {
    TableRow(modifier = Modifier.padding(horizontal = EdgePadding)) {
        HeaderText(text = stringResource(R.string.set_column_set), modifier = Modifier.width(SideColumnWidth))
        if (isLive) {
            HeaderText(
                text = stringResource(R.string.set_column_previous),
                modifier = Modifier.weight(PREVIOUS_COLUMN_WEIGHT),
            )
        }
        columns.forEach { column -> HeaderText(text = column.header(weightUnit), modifier = Modifier.weight(1f)) }
        if (isLive) Spacer(modifier = Modifier.width(SideColumnWidth))
    }
}

@Composable
private fun HeaderText(text: String, modifier: Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/**
 * A set's row, with a line under it for its PR tag and the plates hint.
 *
 * @param previous last time's matching set, shown in [SetTableMode.Live] only.
 */
@Composable
private fun SetLine(
    exercise: ExerciseUiState,
    set: SetUiState,
    number: Int?,
    previous: LoggedSet?,
    columns: List<ValueColumn>,
    weightUnit: WeightUnit,
    barbell: BarbellSetup,
    mode: SetTableMode,
    onEditSet: (SetEdit) -> Unit,
) {
    val exerciseKey = exercise.key
    val trackingType = exercise.exercise.trackingType
    val live = mode as? SetTableMode.Live
    val name = setName(number, set.type)
    var isWeightFocused by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    // A ticked set steps back, so the eye goes to the sets still to do.
    val contentColor = if (live != null && set.isCompleted) colors.onSurfaceVariant else LocalContentColor.current
    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // Opaque, so the swipe-to-delete colour only shows where the swipe has uncovered it.
                .background(colors.background)
                .padding(horizontal = EdgePadding, vertical = 2.dp),
        ) {
            TableRow(
                modifier = if (live?.nextSetKey == set.key) Modifier.background(colors.secondaryContainer, CircleShape) else Modifier,
            ) {
                SetTypeCell(
                    name = name,
                    marker = setMarker(number, set.type),
                    type = set.type,
                    onTypeChange = { onEditSet(SetEdit.Type(exerciseKey, set.key, it)) },
                    onDelete = { onEditSet(SetEdit.Delete(exerciseKey, set.key)) },
                )
                if (live != null) {
                    PreviousCell(
                        previous = previous,
                        trackingType = trackingType,
                        weightUnit = weightUnit,
                        onUse = { onEditSet(SetEdit.UseLastTime(exerciseKey, set.key, it)) },
                        modifier = Modifier.weight(PREVIOUS_COLUMN_WEIGHT),
                    )
                }
                columns.forEach { column ->
                    val label = column.cellLabel(weightUnit)
                    val cellModifier = Modifier.weight(1f)
                    when (column) {
                        ValueColumn.WEIGHT, ValueColumn.ADDED_WEIGHT -> WeightField(
                            weightKg = set.weightKg,
                            unit = weightUnit,
                            onWeightKgChange = { onEditSet(SetEdit.Weight(exerciseKey, set.key, it)) },
                            label = label,
                            style = NumberFieldStyle.Cell,
                            modifier = cellModifier.onFocusChanged { isWeightFocused = it.hasFocus },
                        )
                        ValueColumn.REPS -> RepsField(
                            reps = set.reps,
                            onRepsChange = { onEditSet(SetEdit.Reps(exerciseKey, set.key, it)) },
                            label = label,
                            style = NumberFieldStyle.Cell,
                            modifier = cellModifier,
                        )
                        ValueColumn.TIME -> DurationField(
                            seconds = set.durationSeconds,
                            onSecondsChange = { onEditSet(SetEdit.Duration(exerciseKey, set.key, it)) },
                            label = label,
                            style = NumberFieldStyle.Cell,
                            modifier = cellModifier,
                        )
                        ValueColumn.RPE -> RpeField(
                            rpe = set.rpe,
                            onRpeChange = { onEditSet(SetEdit.Rpe(exerciseKey, set.key, it)) },
                            label = label,
                            modifier = cellModifier,
                        )
                    }
                }
                if (live != null) {
                    SetCheck(
                        name = name,
                        checked = set.isCompleted,
                        onCheckedChange = { onEditSet(SetEdit.Completed(exerciseKey, set.key, it)) },
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = SideColumnWidth + ColumnGap),
            ) {
                if (live != null) LivePrTag(visible = set.key in live.prSetKeys)
                val showsPlates = isWeightFocused && exercise.exercise.isBarbell &&
                    trackingType == TrackingType.WEIGHT_REPS && set.weightKg > 0
                if (showsPlates) PlatesPerSide(weightKg = set.weightKg, unit = weightUnit, barbell = barbell)
            }
        }
    }
}

/** The set's number or type letter; tapping it opens a menu to change the set's type or delete the set. */
@Composable
private fun SetTypeCell(name: String, marker: String, type: SetType, onTypeChange: (SetType) -> Unit, onDelete: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        SetMarker(
            label = marker,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClickLabel = stringResource(R.string.set_change_type)) { expanded = true }
                .semantics { contentDescription = name },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            val close = { expanded = false }
            SetType.entries.forEach { entry ->
                val isCurrent = entry == type
                DropdownMenuItem(
                    text = { Text(entry.label()) },
                    trailingIcon = { if (isCurrent) Icon(imageVector = Icons.Default.Check, contentDescription = null) },
                    onClick = {
                        close()
                        onTypeChange(entry)
                    },
                    modifier = Modifier.semantics { selected = isCurrent },
                )
            }
            DeleteMenuItem(text = stringResource(R.string.set_delete), close = close, onClick = onDelete)
        }
    }
}

/** Last time's matching set, which a tap copies into this one; "–" when there's none. */
@Composable
private fun PreviousCell(
    previous: LoggedSet?,
    trackingType: TrackingType,
    weightUnit: WeightUnit,
    onUse: (LoggedSet) -> Unit,
    modifier: Modifier,
) {
    val cellModifier = if (previous == null) {
        modifier.clearAndSetSemantics {}
    } else {
        modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(onClickLabel = stringResource(R.string.set_use_last_time)) { onUse(previous) }
    }
    Text(
        text = previous?.let { formatSet(trackingType, weightUnit, it.reps, it.weightKg, it.durationSeconds) } ?: NO_PREVIOUS,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = cellModifier.padding(vertical = 12.dp),
    )
}

/**
 * "Per side: 25 · 10 · 2.5", plus what the owned plates can't make up, if anything; "Just the bar" when no plates
 * are needed, or a warning when the weight is lighter than the bar.
 */
@Composable
private fun PlatesPerSide(weightKg: Double, unit: WeightUnit, barbell: BarbellSetup) {
    val breakdown = platesPerSide(unit.fromKg(weightKg), barbell)
    val text = when {
        breakdown == null -> stringResource(R.string.plates_under_bar, formatWeight(barbell.bar), unit.label())
        breakdown.plates.isEmpty() && breakdown.remainder == 0.0 -> stringResource(R.string.plates_just_bar)
        else -> {
            val loaded = breakdown.plates.joinToString(stringResource(R.string.list_separator)) { formatWeight(it) }
                .ifEmpty { stringResource(R.string.plates_none) }
            if (breakdown.remainder == 0.0) {
                stringResource(R.string.plates_per_side, loaded)
            } else {
                stringResource(R.string.plates_per_side_short, loaded, formatWeight(breakdown.remainder), unit.label())
            }
        }
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * The PR tag of a set, popping in with a spinning star and a confirm haptic when ticking the set
 * makes it a record. Already shown when the screen opens, it stays still and silent.
 */
@Composable
private fun LivePrTag(visible: Boolean) {
    val haptics = LocalHapticFeedback.current
    var wasVisible by remember { mutableStateOf(visible) }
    LaunchedEffect(visible) {
        if (visible && !wasVisible) {
            delay(PR_HAPTIC_DELAY_MS) // lets the tick's own haptic finish first
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        }
        wasVisible = visible
    }
    val spinSpec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    AnimatedVisibility(visible = visible, enter = popIn(), exit = popOut()) {
        val spin by transition.animateFloat(transitionSpec = { spinSpec }) { state ->
            if (state == EnterExitState.Visible) 0f else -360f
        }
        PrTag(
            modifier = Modifier.padding(end = 8.dp),
            starModifier = Modifier.graphicsLayer { rotationZ = spin },
        )
    }
}

/**
 * A ring that morphs into a filled, turning cookie with a tick once the set is done,
 * with a haptic tick each way.
 *
 * @param name the set's name, e.g. "Set 2", for accessibility.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SetCheck(name: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "setCheck",
    )
    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }
    val fillColor = MaterialTheme.colorScheme.primary
    val ringColor = MaterialTheme.colorScheme.outline
    val description = stringResource(R.string.workout_set_done, name)
    IconToggleButton(
        checked = checked,
        onCheckedChange = withToggleHaptics(onCheckedChange),
        modifier = Modifier.semantics { contentDescription = description },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .drawWithCache {
                    // The spring overshoots: the shape uses the clamped value, size and turn the raw one.
                    val t = progress.coerceIn(0f, 1f)
                    val side = size.minDimension * lerp(0.8f, 1f, progress)
                    val path = morph.toPath(t) // normalized to a 1 x 1 square
                    val ring = Stroke(width = 2.dp.toPx() / side)
                    onDrawBehind {
                        rotate(40f * progress) {
                            translate(center.x - side / 2, center.y - side / 2) {
                                scale(side, pivot = Offset.Zero) {
                                    drawPath(path, fillColor, alpha = t)
                                    drawPath(path, ringColor, alpha = 1f - t, style = ring)
                                }
                            }
                        }
                    }
                },
        ) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.graphicsLayer {
                    alpha = progress.coerceIn(0f, 1f)
                    scaleX = progress
                    scaleY = progress
                },
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SetTablePreview() {
    AppTheme {
        SetTable(
            exercise = ExerciseUiState(
                exercise = Exercise(id = 1, name = "Bench Press", category = Category.CHEST),
                sets = listOf(
                    SetUiState(reps = 10, weightKg = 40.0, isCompleted = true, type = SetType.WARM_UP),
                    SetUiState(reps = 8, weightKg = 80.0, isCompleted = true, rpe = 8.5),
                    SetUiState(reps = 6, weightKg = 80.0, isCompleted = true, type = SetType.FAILURE, rpe = 10.0),
                ),
            ),
            weightUnit = WeightUnit.KG,
            barbell = BarbellSetup.defaultFor(WeightUnit.KG),
            mode = SetTableMode.Log,
            onEditSet = {},
        )
    }
}
