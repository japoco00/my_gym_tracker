package com.jacopo.mygymtracker.ui.routines

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.domain.model.Category
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.WeightUnit
import com.jacopo.mygymtracker.domain.plates.BarbellSetup
import com.jacopo.mygymtracker.ui.components.AddSetButton
import com.jacopo.mygymtracker.ui.components.DestructiveOverflowMenu
import com.jacopo.mygymtracker.ui.components.ExerciseTitle
import com.jacopo.mygymtracker.ui.components.ExerciseUiState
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
import com.jacopo.mygymtracker.ui.format.label
import com.jacopo.mygymtracker.ui.theme.AppTheme

/**
 * One exercise of the routine, laid out like the workout: a [SetTable] row per planned set.
 * Type a set's values in place, swipe it to delete it.
 *
 * @param barbell the bar and plates in [weightUnit], for the plates hint.
 * @param supersetLetter the superset the exercise is done in, if any.
 * @param onSupersetWith opens the superset picker; null hides the menu item, as there's no other exercise.
 */
@Composable
fun RoutineExerciseSection(
    exercise: ExerciseUiState,
    supersetLetter: Char?,
    weightUnit: WeightUnit,
    barbell: BarbellSetup,
    defaultRestSeconds: Int,
    onRemove: () -> Unit,
    onSupersetWith: (() -> Unit)?,
    onRemoveFromSuperset: () -> Unit,
    onEditRest: () -> Unit,
    onEditSet: (SetEdit) -> Unit,
    modifier: Modifier = Modifier,
) {
    var howToId by rememberSaveable { mutableStateOf<String?>(null) }
    howToId?.let { ExerciseHowToSheet(libraryId = it, onDismiss = { howToId = null }) }
    Column(
        modifier = modifier
            .padding(top = 20.dp, bottom = 4.dp)
            .supersetBar(supersetLetter?.let { supersetColor(it) })
            .animateContentSize(),
    ) {
        ExerciseTitle(
            name = exercise.exercise.name,
            subtitle = stringResource(
                R.string.routine_exercise_subtitle,
                exercise.exercise.category.label(),
                exercise.exercise.trackingType.label(),
            ),
            supersetLetter = supersetLetter,
        ) {
            DestructiveOverflowMenu(
                action = stringResource(R.string.action_remove_exercise),
                onAction = onRemove,
            ) { close ->
                exercise.exercise.libraryId?.let { id -> HowToMenuItem(close = close, onClick = { howToId = id }) }
                if (onSupersetWith != null) SupersetWithMenuItem(close = close, onClick = onSupersetWith)
                if (exercise.supersetId != null) RemoveFromSupersetMenuItem(close = close, onClick = onRemoveFromSuperset)
            }
        }
        SetTable(exercise = exercise, weightUnit = weightUnit, barbell = barbell, mode = SetTableMode.Plan, onEditSet = onEditSet)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 52.dp, end = 20.dp),
        ) {
            AddSetButton(onClick = { onEditSet(SetEdit.Add(exercise.key)) })
            Spacer(modifier = Modifier.weight(1f))
            RestChip(restSeconds = exercise.restSeconds, defaultSeconds = defaultRestSeconds, onClick = onEditRest)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun RoutineExerciseSectionPreview() {
    AppTheme {
        RoutineExerciseSection(
            exercise = ExerciseUiState(
                exercise = Exercise(id = 1, name = "Bench Press", category = Category.CHEST),
                sets = List(3) { SetUiState(reps = 8, weightKg = 80.0) },
                supersetId = 1,
            ),
            supersetLetter = 'A',
            weightUnit = WeightUnit.KG,
            barbell = BarbellSetup.defaultFor(WeightUnit.KG),
            defaultRestSeconds = 90,
            onRemove = {},
            onSupersetWith = {},
            onRemoveFromSuperset = {},
            onEditRest = {},
            onEditSet = {},
        )
    }
}
