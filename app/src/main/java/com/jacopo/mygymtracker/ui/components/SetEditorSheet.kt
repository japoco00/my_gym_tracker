package com.jacopo.mygymtracker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.LoggedSet
import com.jacopo.mygymtracker.domain.model.SetType
import com.jacopo.mygymtracker.domain.model.TrackingType
import com.jacopo.mygymtracker.domain.model.WeightUnit
import com.jacopo.mygymtracker.domain.model.WorkoutExercise
import com.jacopo.mygymtracker.domain.model.formatWeight
import com.jacopo.mygymtracker.domain.model.matchLastTime
import com.jacopo.mygymtracker.domain.model.normalSetNumbers
import com.jacopo.mygymtracker.domain.plates.platesPerSide
import com.jacopo.mygymtracker.ui.format.formatSet
import com.jacopo.mygymtracker.ui.format.label
import com.jacopo.mygymtracker.ui.format.setName
import com.jacopo.mygymtracker.ui.theme.AppTheme
import kotlin.uuid.Uuid

/**
 * An exercise being planned or logged. [key] is a stable UI identity for list keys and callbacks,
 * unique even when the same catalog exercise appears twice.
 * [restSeconds] is the rest after each of its sets; null uses the default from the settings.
 */
data class ExerciseUiState(
    val key: String = Uuid.random().toString(),
    val exercise: Exercise,
    val sets: List<SetUiState> = emptyList(),
    val restSeconds: Int? = null,
) {
    /** The weight warm-up sets ramp up to: the first normal set's, or null when there's no weight to warm up for. */
    val warmUpTargetKg: Double? = sets.firstOrNull { it.type == SetType.NORMAL }?.weightKg
        ?.takeIf { exercise.trackingType == TrackingType.WEIGHT_REPS && it > 0 }
}

data class SetUiState(
    val key: String = Uuid.random().toString(),
    val reps: Int = 0,
    val weightKg: Double = 0.0,
    val durationSeconds: Int = 0,
    val isCompleted: Boolean = false,
    val type: SetType = SetType.NORMAL,
    val rpe: Double? = null,
)

/** An edit to an exercise's set list. */
sealed interface SetEdit {
    val exerciseKey: String

    /** Adds a set that copies the last one, so the next set is usually one tap away. */
    data class Add(override val exerciseKey: String) : SetEdit
    data class Delete(override val exerciseKey: String, val setKey: String) : SetEdit
    data class Reps(override val exerciseKey: String, val setKey: String, val reps: Int) : SetEdit
    data class Weight(override val exerciseKey: String, val setKey: String, val weightKg: Double) : SetEdit
    data class Duration(override val exerciseKey: String, val setKey: String, val seconds: Int) : SetEdit
    data class Type(override val exerciseKey: String, val setKey: String, val type: SetType) : SetEdit
    data class Rpe(override val exerciseKey: String, val setKey: String, val rpe: Double?) : SetEdit
    data class Completed(override val exerciseKey: String, val setKey: String, val completed: Boolean) : SetEdit
}

fun List<ExerciseUiState>.apply(edit: SetEdit): List<ExerciseUiState> = when (edit) {
    is SetEdit.Add -> updateExercise(edit.exerciseKey) { exercise ->
        val lastSet = exercise.sets.lastOrNull()
        val nextSet = SetUiState(
            reps = lastSet?.reps ?: 0,
            weightKg = lastSet?.weightKg ?: 0.0,
            durationSeconds = lastSet?.durationSeconds ?: 0,
        )
        exercise.copy(sets = exercise.sets + nextSet)
    }
    is SetEdit.Delete -> updateExercise(edit.exerciseKey) { exercise ->
        exercise.copy(sets = exercise.sets.filterNot { it.key == edit.setKey })
    }
    is SetEdit.Reps -> updateSet(edit.exerciseKey, edit.setKey) { it.copy(reps = edit.reps.coerceAtLeast(0)) }
    is SetEdit.Weight -> updateSet(edit.exerciseKey, edit.setKey) { it.copy(weightKg = edit.weightKg.coerceAtLeast(0.0)) }
    is SetEdit.Duration -> updateSet(edit.exerciseKey, edit.setKey) { it.copy(durationSeconds = edit.seconds.coerceAtLeast(0)) }
    is SetEdit.Type -> updateSet(edit.exerciseKey, edit.setKey) { it.copy(type = edit.type) }
    is SetEdit.Rpe -> updateSet(edit.exerciseKey, edit.setKey) { it.copy(rpe = edit.rpe) }
    is SetEdit.Completed -> updateSet(edit.exerciseKey, edit.setKey) { it.copy(isCompleted = edit.completed) }
}

inline fun List<ExerciseUiState>.updateExercise(
    exerciseKey: String,
    transform: (ExerciseUiState) -> ExerciseUiState,
): List<ExerciseUiState> = map { exercise ->
    if (exercise.key == exerciseKey) transform(exercise) else exercise
}

/** Catalog ids of the exercises in the list. */
fun List<ExerciseUiState>.exerciseIds(): Set<Int> = mapNotNull { it.exercise.id }.toSet()

/**
 * Appends the [picked] catalog exercises not in the list yet. Each starts with the sets performed last time
 * ([lastTime], by catalog id) left unticked, or with one empty set.
 */
fun List<ExerciseUiState>.plusExercises(
    picked: List<Exercise>,
    lastTime: Map<Int, List<LoggedSet>>,
): List<ExerciseUiState> {
    val present = exerciseIds()
    return this + picked.filter { it.id != null && it.id !in present }.map { exercise ->
        ExerciseUiState(
            exercise = exercise,
            sets = lastTime[exercise.id].orEmpty()
                .map { it.copy(isCompleted = false).toUiState() }
                .ifEmpty { listOf(SetUiState()) },
        )
    }
}

private inline fun List<ExerciseUiState>.updateSet(
    exerciseKey: String,
    setKey: String,
    transform: (SetUiState) -> SetUiState,
): List<ExerciseUiState> = updateExercise(exerciseKey) { exercise ->
    exercise.copy(sets = exercise.sets.map { set -> if (set.key == setKey) transform(set) else set })
}

fun WorkoutExercise.toUiState(): ExerciseUiState = ExerciseUiState(
    exercise = exercise,
    sets = sets.map { it.toUiState() },
    restSeconds = restSeconds,
)

fun LoggedSet.toUiState(): SetUiState = SetUiState(
    reps = reps,
    weightKg = weightKg,
    durationSeconds = durationSeconds,
    isCompleted = isCompleted,
    type = type,
    rpe = rpe,
)

fun ExerciseUiState.toWorkoutExercise(): WorkoutExercise = WorkoutExercise(
    exercise = exercise,
    sets = sets.map { it.toLoggedSet() },
    restSeconds = restSeconds,
)

fun SetUiState.toLoggedSet(): LoggedSet = LoggedSet(
    reps = reps,
    weightKg = weightKg,
    durationSeconds = durationSeconds,
    isCompleted = isCompleted,
    type = type,
    rpe = rpe,
)

/**
 * Edits the set [setKey] of the exercise [exerciseKey] with big stepper cards. Values are saved as they change;
 * the buttons slide the sheet away first and then act, so it never vanishes mid-animation.
 *
 * @param previousSets sets performed last time, by catalog exercise id; a chip copies the matching set in.
 * @param canComplete whether a live workout's set can be ticked; false for a plan or a finished workout.
 * @param hasRpe whether the set tracks RPE; false hides the field, for sets that aren't logged (a plan).
 */
@Composable
fun SetEditorSheet(
    exercises: List<ExerciseUiState>,
    exerciseKey: String,
    setKey: String,
    weightUnit: WeightUnit,
    plates: List<Double>,
    onEdit: (SetEdit) -> Unit,
    onDismiss: () -> Unit,
    previousSets: Map<Int, List<LoggedSet>> = emptyMap(),
    canComplete: Boolean = false,
    hasRpe: Boolean = false,
) {
    // Gone right after a Delete, while the sheet waits for onDismiss.
    val exercise = exercises.find { it.key == exerciseKey } ?: return
    val index = exercise.sets.indexOfFirst { it.key == setKey }.takeIf { it >= 0 } ?: return
    val set = exercise.sets[index]
    val types = exercise.sets.map { it.type }
    AppBottomSheet(onDismissRequest = onDismiss) { hideThen ->
        SetEditorContent(
            exerciseName = exercise.exercise.name,
            number = types.normalSetNumbers()[index],
            trackingType = exercise.exercise.trackingType,
            weightUnit = weightUnit,
            reps = set.reps,
            weightKg = set.weightKg,
            durationSeconds = set.durationSeconds,
            type = set.type,
            previous = types.matchLastTime(exercise.exercise.id?.let(previousSets::get).orEmpty())[index],
            isCompleted = set.isCompleted.takeIf { canComplete },
            plates = plates.takeIf { exercise.exercise.isBarbell },
            rpe = set.rpe,
            onRepsChange = { onEdit(SetEdit.Reps(exerciseKey, setKey, it)) },
            onWeightChange = { onEdit(SetEdit.Weight(exerciseKey, setKey, it)) },
            onDurationChange = { onEdit(SetEdit.Duration(exerciseKey, setKey, it)) },
            onTypeChange = { onEdit(SetEdit.Type(exerciseKey, setKey, it)) },
            onRpeChange = if (hasRpe) { { onEdit(SetEdit.Rpe(exerciseKey, setKey, it)) } } else null,
            onPrimary = {
                hideThen {
                    if (canComplete) onEdit(SetEdit.Completed(exerciseKey, setKey, !set.isCompleted))
                    onDismiss()
                }
            },
            onDelete = {
                hideThen {
                    onEdit(SetEdit.Delete(exerciseKey, setKey))
                    onDismiss()
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SetEditorContent(
    exerciseName: String,
    number: Int?,
    trackingType: TrackingType,
    weightUnit: WeightUnit,
    reps: Int,
    weightKg: Double,
    durationSeconds: Int,
    type: SetType,
    previous: LoggedSet?,
    isCompleted: Boolean?,
    plates: List<Double>?,
    rpe: Double?,
    onRepsChange: (Int) -> Unit,
    onWeightChange: (Double) -> Unit,
    onDurationChange: (seconds: Int) -> Unit,
    onTypeChange: (SetType) -> Unit,
    onRpeChange: ((Double?) -> Unit)?,
    onPrimary: () -> Unit,
    onDelete: () -> Unit,
) {
    // Up to three stepper cards plus the type buttons: scroll rather than clip on short screens.
    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
    ) {
        Text(
            text = exerciseName,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = setName(number, type),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.SemiBold,
        )
        if (previous != null) {
            UseLastTimeChip(
                last = formatSet(trackingType, weightUnit, previous.reps, previous.weightKg, previous.durationSeconds),
                current = formatSet(trackingType, weightUnit, reps, weightKg, durationSeconds),
                onClick = {
                    if (trackingType == TrackingType.DURATION) {
                        onDurationChange(previous.durationSeconds)
                    } else {
                        onWeightChange(previous.weightKg)
                        onRepsChange(previous.reps)
                    }
                },
            )
        }
        val fieldCount = (if (trackingType == TrackingType.DURATION) 1 else 2) + (if (onRpeChange != null) 1 else 0)
        Column(
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            modifier = Modifier.padding(top = 16.dp),
        ) {
            when (trackingType) {
                TrackingType.DURATION -> DurationField(
                    seconds = durationSeconds,
                    onSecondsChange = onDurationChange,
                    label = stringResource(R.string.set_time),
                    shape = ListItemDefaults.segmentedShapes(index = 0, count = fieldCount).shape,
                )
                TrackingType.WEIGHT_REPS, TrackingType.REPS -> {
                    val weightLabel = if (trackingType == TrackingType.REPS) R.string.set_added_weight else R.string.set_weight
                    WeightField(
                        weightKg = weightKg,
                        unit = weightUnit,
                        onWeightKgChange = onWeightChange,
                        label = stringResource(weightLabel, weightUnit.label()),
                        shape = ListItemDefaults.segmentedShapes(index = 0, count = fieldCount).shape,
                    )
                    RepsField(
                        reps = reps,
                        onRepsChange = onRepsChange,
                        label = stringResource(R.string.set_reps),
                        shape = ListItemDefaults.segmentedShapes(index = 1, count = fieldCount).shape,
                    )
                }
            }
            if (onRpeChange != null) {
                RpeField(
                    rpe = rpe,
                    onRpeChange = onRpeChange,
                    label = stringResource(R.string.set_rpe),
                    shape = ListItemDefaults.segmentedShapes(index = fieldCount - 1, count = fieldCount).shape,
                )
            }
        }
        if (plates != null && trackingType == TrackingType.WEIGHT_REPS && weightKg > 0) {
            PlatesPerSide(weightKg = weightKg, unit = weightUnit, plates = plates)
        }
        SetTypeToggles(selected = type, onSelect = onTypeChange, modifier = Modifier.padding(top = 16.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
        ) {
            FilledTonalIconButton(
                onClick = onDelete,
                shapes = IconButtonDefaults.shapes(IconButtonDefaults.mediumRoundShape, IconButtonDefaults.mediumPressedShape),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
                modifier = Modifier.size(IconButtonDefaults.mediumContainerSize()),
            ) {
                Icon(imageVector = Icons.Default.Delete, contentDescription = stringResource(R.string.set_delete))
            }
            PrimaryButton(isCompleted = isCompleted, onClick = onPrimary, modifier = Modifier.weight(1f))
        }
    }
}

/** The set types as a connected button group, with exactly one selected. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SetTypeToggles(selected: SetType, onSelect: (SetType) -> Unit, modifier: Modifier = Modifier) {
    val types = SetType.entries
    Row(
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        modifier = modifier.fillMaxWidth(),
    ) {
        types.forEachIndexed { index, type ->
            ToggleButton(
                checked = type == selected,
                onCheckedChange = { onSelect(type) },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    types.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                // Four labels share the width: the default padding would cut "Warm-up" short.
                contentPadding = PaddingValues(horizontal = 4.dp),
                modifier = Modifier
                    .weight(1f)
                    .semantics { role = Role.RadioButton },
            ) {
                Text(text = type.label(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** "Per side: 25 · 10 · 2.5", plus what the owned [plates] can't make up, if anything. */
@Composable
private fun PlatesPerSide(weightKg: Double, unit: WeightUnit, plates: List<Double>) {
    val breakdown = platesPerSide(unit.fromKg(weightKg), plates)
    val loaded = breakdown.plates.joinToString(" · ") { formatWeight(it) }
        .ifEmpty { stringResource(R.string.plates_none) }
    Text(
        text = if (breakdown.remainder == 0.0) {
            stringResource(R.string.plates_per_side, loaded)
        } else {
            stringResource(R.string.plates_per_side_short, loaded, formatWeight(breakdown.remainder), unit.label())
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, top = 8.dp),
    )
}

/** Copies last time's values in; disabled, with a tick, once they already match. */
@Composable
private fun UseLastTimeChip(last: String, current: String, onClick: () -> Unit) {
    val isSame = last == current
    AssistChip(
        onClick = onClick,
        enabled = !isSame,
        label = {
            Text(text = stringResource(if (isSame) R.string.set_editor_same_as_last else R.string.set_editor_use_last, last))
        },
        leadingIcon = {
            val iconModifier = Modifier.size(AssistChipDefaults.IconSize)
            if (isSame) {
                Icon(imageVector = Icons.Default.Check, contentDescription = null, modifier = iconModifier)
            } else {
                Icon(painter = painterResource(R.drawable.ic_history), contentDescription = null, modifier = iconModifier)
            }
        },
        // Disabled means "already applied", not "unavailable": keep it readable.
        colors = AssistChipDefaults.assistChipColors(
            disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            disabledLeadingIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        modifier = Modifier.padding(top = 8.dp),
    )
}

/** "Complete set" / "Mark as not done" in a live workout, "Done" where sets can't be ticked. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PrimaryButton(isCompleted: Boolean?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val height = ButtonDefaults.MediumContainerHeight
    val buttonModifier = modifier.height(height)
    if (isCompleted == true) {
        FilledTonalButton(
            onClick = onClick,
            shapes = ButtonDefaults.shapesFor(height),
            contentPadding = ButtonDefaults.contentPaddingFor(height),
            modifier = buttonModifier,
        ) {
            Text(text = stringResource(R.string.workout_uncomplete_set), style = ButtonDefaults.textStyleFor(height))
        }
    } else {
        Button(
            onClick = onClick,
            shapes = ButtonDefaults.shapesFor(height),
            contentPadding = ButtonDefaults.contentPaddingFor(height),
            modifier = buttonModifier,
        ) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                modifier = Modifier.size(ButtonDefaults.iconSizeFor(height)),
            )
            Spacer(modifier = Modifier.size(ButtonDefaults.iconSpacingFor(height)))
            Text(
                text = stringResource(if (isCompleted == null) R.string.action_done else R.string.workout_complete_set),
                style = ButtonDefaults.textStyleFor(height),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SetEditorContentPreview() {
    AppTheme {
        Surface {
            SetEditorContent(
                exerciseName = "Bench Press",
                number = 2,
                trackingType = TrackingType.WEIGHT_REPS,
                weightUnit = WeightUnit.KG,
                reps = 8,
                weightKg = 80.0,
                durationSeconds = 0,
                type = SetType.NORMAL,
                previous = LoggedSet(reps = 8, weightKg = 77.5, isCompleted = true),
                isCompleted = false,
                plates = WeightUnit.KG.defaultPlates,
                rpe = 8.5,
                onRepsChange = {},
                onWeightChange = {},
                onDurationChange = {},
                onTypeChange = {},
                onRpeChange = {},
                onPrimary = {},
                onDelete = {},
            )
        }
    }
}
