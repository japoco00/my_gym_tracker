package com.jacopo.mygymtracker.ui.history

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.domain.model.Category
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.LoggedSet
import com.jacopo.mygymtracker.domain.model.WeightUnit
import com.jacopo.mygymtracker.domain.model.WorkoutExercise
import com.jacopo.mygymtracker.domain.model.normalSetNumbers
import com.jacopo.mygymtracker.ui.components.AddSetButton
import com.jacopo.mygymtracker.ui.components.ExerciseTitle
import com.jacopo.mygymtracker.ui.components.ExerciseUiState
import com.jacopo.mygymtracker.ui.components.PrTag
import com.jacopo.mygymtracker.ui.components.SetEdit
import com.jacopo.mygymtracker.ui.components.SetMarker
import com.jacopo.mygymtracker.ui.components.SetRow
import com.jacopo.mygymtracker.ui.components.SwipeToDeleteContainer
import com.jacopo.mygymtracker.ui.format.formatSet
import com.jacopo.mygymtracker.ui.format.setMarker
import com.jacopo.mygymtracker.ui.theme.AppTheme

/**
 * One exercise of a finished workout, read-only: its numbered sets, the personal-record one
 * starred. [onClick] on the name opens the exercise's progress.
 */
@Composable
fun LoggedExerciseSection(
    exercise: WorkoutExercise,
    prSetIndex: Int?,
    weightUnit: WeightUnit,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(top = 20.dp, bottom = 4.dp)) {
        LoggedExerciseTitle(name = exercise.exercise.name, setCount = exercise.sets.size, onClick = onClick)
        val numbers = exercise.sets.map { it.type }.normalSetNumbers()
        exercise.sets.forEachIndexed { index, set ->
            SetRow(
                value = formatSet(exercise.exercise.trackingType, weightUnit, set.reps, set.weightKg, set.durationSeconds, set.rpe),
                leading = { SetMarker(label = setMarker(numbers[index], set.type)) },
            ) {
                if (index == prSetIndex) PrTag()
            }
        }
    }
}

/** One exercise of a finished workout being edited: tap a set to edit it, swipe it to delete it. */
@Composable
fun EditableExerciseSection(
    exercise: ExerciseUiState,
    weightUnit: WeightUnit,
    onOpenSet: (setKey: String) -> Unit,
    onEditSet: (SetEdit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val exerciseKey = exercise.key
    Column(
        modifier = modifier
            .padding(top = 20.dp, bottom = 4.dp)
            .animateContentSize(),
    ) {
        LoggedExerciseTitle(name = exercise.exercise.name, setCount = exercise.sets.size, onClick = null)
        val numbers = exercise.sets.map { it.type }.normalSetNumbers()
        exercise.sets.forEachIndexed { index, set ->
            key(set.key) {
                SwipeToDeleteContainer(onDelete = { onEditSet(SetEdit.Delete(exerciseKey, set.key)) }) {
                    SetRow(
                        value = formatSet(exercise.exercise.trackingType, weightUnit, set.reps, set.weightKg, set.durationSeconds, set.rpe),
                        leading = { SetMarker(label = setMarker(numbers[index], set.type)) },
                        onClick = { onOpenSet(set.key) },
                    )
                }
            }
        }
        AddSetButton(onClick = { onEditSet(SetEdit.Add(exerciseKey)) }, modifier = Modifier.padding(start = 52.dp))
    }
}

@Composable
private fun LoggedExerciseTitle(name: String, setCount: Int, onClick: (() -> Unit)?) {
    ExerciseTitle(
        name = name,
        subtitle = pluralStringResource(R.plurals.history_set_count, setCount, setCount),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 48.dp),
    ) {
        if (onClick != null) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun LoggedExerciseSectionPreview() {
    AppTheme {
        LoggedExerciseSection(
            exercise = WorkoutExercise(
                exercise = Exercise(id = 1, name = "Bench Press", category = Category.CHEST),
                sets = listOf(
                    LoggedSet(reps = 8, weightKg = 80.0, isCompleted = true),
                    LoggedSet(reps = 6, weightKg = 85.0, isCompleted = true),
                ),
            ),
            prSetIndex = 1,
            weightUnit = WeightUnit.KG,
            onClick = {},
        )
    }
}
