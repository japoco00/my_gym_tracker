package com.jacopo.mygymtracker.ui.workout

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.jacopo.mygymtracker.ui.components.AddSetButton
import com.jacopo.mygymtracker.ui.components.DestructiveOverflowMenu
import com.jacopo.mygymtracker.ui.components.ExerciseTitle
import com.jacopo.mygymtracker.ui.components.ExerciseUiState
import com.jacopo.mygymtracker.ui.components.RestChip
import com.jacopo.mygymtracker.ui.components.SetEdit
import com.jacopo.mygymtracker.ui.components.SetTable
import com.jacopo.mygymtracker.ui.components.SetTableMode
import com.jacopo.mygymtracker.ui.components.SetUiState
import com.jacopo.mygymtracker.ui.exercises.ExerciseHowToSheet
import com.jacopo.mygymtracker.ui.exercises.HowToMenuItem
import com.jacopo.mygymtracker.ui.theme.AppTheme

/**
 * One exercise of the workout as a checklist: a [SetTable] row per set, next to last time's values.
 * Type a set's values in place, tick it when it's done, swipe it to delete it.
 * The set to do next is highlighted, when it's one of this exercise's.
 *
 * @param nextSetKey the key of the workout's next set to do, or null when every set is ticked.
 * @param plates the plates owned in [weightUnit], for the plates hint.
 * @param onStartRest starts this exercise's rest by hand; null hides the button, as the rest starts on its own.
 * @param onWarmUp opens the warm-up sets for this exercise; null hides the menu item, as there's no weight to warm up for.
 */
@Composable
fun WorkoutExerciseSection(
    exercise: ExerciseUiState,
    previousSets: List<LoggedSet>,
    prSetKeys: Set<String>,
    nextSetKey: String?,
    weightUnit: WeightUnit,
    plates: List<Double>,
    defaultRestSeconds: Int,
    onRemove: () -> Unit,
    onWarmUp: (() -> Unit)?,
    onEditRest: () -> Unit,
    onStartRest: (() -> Unit)?,
    onEditSet: (SetEdit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sets = exercise.sets
    val doneCount = sets.count { it.isCompleted }
    var howToId by rememberSaveable { mutableStateOf<String?>(null) }
    howToId?.let { ExerciseHowToSheet(libraryId = it, onDismiss = { howToId = null }) }
    Column(
        modifier = modifier
            .padding(top = 20.dp, bottom = 4.dp)
            .animateContentSize(),
    ) {
        ExerciseTitle(
            name = exercise.exercise.name,
            subtitle = pluralStringResource(R.plurals.workout_sets_progress, sets.size, doneCount, sets.size),
        ) {
            DestructiveOverflowMenu(action = stringResource(R.string.action_remove_exercise), onAction = onRemove) { close ->
                exercise.exercise.libraryId?.let { id -> HowToMenuItem(close = close, onClick = { howToId = id }) }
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
            }
        }
        SetTable(
            exercise = exercise,
            weightUnit = weightUnit,
            plates = plates,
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
            ),
            previousSets = listOf(LoggedSet(reps = 8, weightKg = 77.5, isCompleted = true)),
            prSetKeys = setOf(record.key),
            nextSetKey = next.key,
            weightUnit = WeightUnit.KG,
            plates = WeightUnit.KG.defaultPlates,
            defaultRestSeconds = 90,
            onRemove = {},
            onWarmUp = {},
            onEditRest = {},
            onStartRest = null,
            onEditSet = {},
        )
    }
}
