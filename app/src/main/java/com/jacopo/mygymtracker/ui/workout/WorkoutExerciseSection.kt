package com.jacopo.mygymtracker.ui.workout

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.domain.model.Category
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.LoggedSet
import com.jacopo.mygymtracker.domain.model.SetType
import com.jacopo.mygymtracker.domain.model.WeightUnit
import com.jacopo.mygymtracker.domain.plates.BarbellSetup
import com.jacopo.mygymtracker.ui.components.AddNoteMenuItem
import com.jacopo.mygymtracker.ui.components.AddSetButton
import com.jacopo.mygymtracker.ui.components.DestructiveOverflowMenu
import com.jacopo.mygymtracker.ui.components.ExerciseTitle
import com.jacopo.mygymtracker.ui.components.ExerciseUiState
import com.jacopo.mygymtracker.ui.components.NoteField
import com.jacopo.mygymtracker.ui.components.RemoveFromSupersetMenuItem
import com.jacopo.mygymtracker.ui.components.RestChip
import com.jacopo.mygymtracker.ui.components.SetEdit
import com.jacopo.mygymtracker.ui.components.SetTable
import com.jacopo.mygymtracker.ui.components.SetTableMode
import com.jacopo.mygymtracker.ui.components.SetUiState
import com.jacopo.mygymtracker.ui.components.SupersetWithMenuItem
import com.jacopo.mygymtracker.ui.components.supersetBar
import com.jacopo.mygymtracker.ui.components.supersetColor
import com.jacopo.mygymtracker.ui.exercises.ExerciseHowToSheet
import com.jacopo.mygymtracker.ui.exercises.HowToMenuItem
import com.jacopo.mygymtracker.ui.format.formatWithUnit
import com.jacopo.mygymtracker.ui.theme.AppTheme

/**
 * One exercise of the workout as a checklist: a [SetTable] row per set, next to last time's values.
 * Type a set's values in place, tick it when it's done, swipe it to delete it.
 * The set to do next is highlighted, when it's one of this exercise's.
 * When last time beat every set, a hint offers to add weight to the sets still to do.
 *
 * @param nextSetKey the key of the workout's next set to do, or null when every set is ticked.
 * @param supersetLetter the superset the exercise is done in, if any.
 * @param overloadKg the weight to add to the sets still to do, as last time beat them all; null hides the hint.
 * @param barbell the bar and plates in [weightUnit], for the plates hint.
 * @param onStartRest starts this exercise's rest by hand; null hides the button, as the rest starts on its own.
 * @param onWarmUp opens the warm-up sets for this exercise; null hides the menu item, as there's no weight to warm up for.
 * @param onSupersetWith opens the superset picker; null hides the menu item, as there's no other exercise.
 * @param onNoteChange sets the exercise's note: "Add note" sets it to "" to show an empty one, and leaving it blank
 * sets it to null to remove it.
 */
@Composable
fun WorkoutExerciseSection(
    exercise: ExerciseUiState,
    previousSets: List<LoggedSet>,
    prSetKeys: Set<String>,
    nextSetKey: String?,
    supersetLetter: Char?,
    overloadKg: Double?,
    weightUnit: WeightUnit,
    barbell: BarbellSetup,
    defaultRestSeconds: Int,
    onRemove: () -> Unit,
    onWarmUp: (() -> Unit)?,
    onSupersetWith: (() -> Unit)?,
    onRemoveFromSuperset: () -> Unit,
    onEditRest: () -> Unit,
    onStartRest: (() -> Unit)?,
    onEditSet: (SetEdit) -> Unit,
    onNoteChange: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sets = exercise.sets
    val doneCount = sets.count { it.isCompleted }
    var howToId by rememberSaveable { mutableStateOf<String?>(null) }
    howToId?.let { ExerciseHowToSheet(libraryId = it, onDismiss = { howToId = null }) }
    var isNoteFocusPending by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .padding(top = 20.dp, bottom = 4.dp)
            .supersetBar(supersetLetter?.let { supersetColor(it) })
            .animateContentSize(),
    ) {
        ExerciseTitle(
            name = exercise.exercise.name,
            subtitle = pluralStringResource(R.plurals.workout_sets_progress, sets.size, doneCount, sets.size),
            supersetLetter = supersetLetter,
        ) {
            DestructiveOverflowMenu(action = stringResource(R.string.action_remove_exercise), onAction = onRemove) { close ->
                exercise.exercise.libraryId?.let { id -> HowToMenuItem(close = close, onClick = { howToId = id }) }
                if (exercise.note == null) {
                    AddNoteMenuItem(close = close) {
                        isNoteFocusPending = true
                        onNoteChange("")
                    }
                }
                if (onWarmUp != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.warm_up_add)) },
                        leadingIcon = { Icon(imageVector = Icons.Default.Add, contentDescription = null) },
                        onClick = {
                            close()
                            onWarmUp()
                        },
                    )
                }
                if (onSupersetWith != null) SupersetWithMenuItem(close = close, onClick = onSupersetWith)
                if (exercise.supersetId != null) RemoveFromSupersetMenuItem(close = close, onClick = onRemoveFromSuperset)
            }
        }
        exercise.note?.let { note ->
            val focusRequester = remember { FocusRequester() }
            var wasNoteFocused by remember { mutableStateOf(false) }
            NoteField(
                value = note,
                onValueChange = onNoteChange,
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .focusRequester(focusRequester)
                    .onFocusChanged { focus ->
                        // Only leaving the field counts: it also starts out unfocused, like after a rotation.
                        if (wasNoteFocused && !focus.isFocused && note.isBlank()) onNoteChange(null)
                        wasNoteFocused = focus.isFocused
                    },
            )
            if (isNoteFocusPending) {
                LaunchedEffect(Unit) {
                    focusRequester.requestFocus()
                    isNoteFocusPending = false
                }
            }
        }
        if (overloadKg != null) {
            OverloadHint(
                deltaKg = overloadKg,
                weightUnit = weightUnit,
                onApply = { onEditSet(SetEdit.RaiseWeight(exercise.key, overloadKg)) },
            )
        }
        SetTable(
            exercise = exercise,
            weightUnit = weightUnit,
            barbell = barbell,
            mode = SetTableMode.Live(previousSets = previousSets, nextSetKey = nextSetKey, prSetKeys = prSetKeys),
            onEditSet = onEditSet,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 52.dp, end = 20.dp),
        ) {
            AddSetButton(onClick = { onEditSet(SetEdit.Add(exercise.key)) })
            Spacer(modifier = Modifier.weight(1f))
            RestChip(restSeconds = exercise.restSeconds, defaultSeconds = defaultRestSeconds, onClick = onEditRest)
            if (onStartRest != null) {
                IconButton(onClick = onStartRest) {
                    Icon(imageVector = Icons.Default.PlayArrow, contentDescription = stringResource(R.string.rest_start_description))
                }
            }
        }
    }
}

/** Offers to add [deltaKg] to the sets still to do, as last time beat them all. */
@Composable
private fun OverloadHint(deltaKg: Double, weightUnit: WeightUnit, onApply: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 8.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_trending_up),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = stringResource(R.string.overload_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp),
        )
        TextButton(onClick = onApply) {
            Text(text = stringResource(R.string.overload_apply, weightUnit.formatWithUnit(deltaKg)))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun WorkoutExerciseSectionPreview() {
    val record = SetUiState(reps = 8, weightKg = 80.0, isCompleted = true)
    val next = SetUiState(reps = 8, weightKg = 80.0)
    AppTheme {
        WorkoutExerciseSection(
            exercise = ExerciseUiState(
                exercise = Exercise(id = 1, name = "Bench Press", category = Category.CHEST),
                sets = listOf(
                    SetUiState(reps = 10, weightKg = 40.0, isCompleted = true, type = SetType.WARM_UP),
                    record,
                    next,
                    SetUiState(reps = 8, weightKg = 80.0),
                ),
                note = "Seat on 4, elbows tucked",
            ),
            previousSets = listOf(LoggedSet(reps = 8, weightKg = 77.5, isCompleted = true)),
            prSetKeys = setOf(record.key),
            nextSetKey = next.key,
            supersetLetter = null,
            overloadKg = null,
            weightUnit = WeightUnit.KG,
            barbell = BarbellSetup.defaultFor(WeightUnit.KG),
            defaultRestSeconds = 90,
            onRemove = {},
            onWarmUp = {},
            onSupersetWith = {},
            onRemoveFromSuperset = {},
            onEditRest = {},
            onStartRest = null,
            onEditSet = {},
            onNoteChange = {},
        )
    }
}
