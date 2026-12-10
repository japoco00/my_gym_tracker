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
import com.jacopo.mygymtracker.domain.plates.BarbellSetup
import com.jacopo.mygymtracker.ui.components.AddSetButton
import com.jacopo.mygymtracker.ui.components.ExerciseTitle
import com.jacopo.mygymtracker.ui.components.ExerciseUiState
import com.jacopo.mygymtracker.ui.components.NoteField
import com.jacopo.mygymtracker.ui.components.NoteText
import com.jacopo.mygymtracker.ui.components.PrTag
import com.jacopo.mygymtracker.ui.components.SetEdit
import com.jacopo.mygymtracker.ui.components.SetMarker
import com.jacopo.mygymtracker.ui.components.SetRow
import com.jacopo.mygymtracker.ui.components.SetTable
import com.jacopo.mygymtracker.ui.components.SetTableMode
import com.jacopo.mygymtracker.ui.components.supersetBar
import com.jacopo.mygymtracker.ui.components.supersetColor
import com.jacopo.mygymtracker.ui.format.formatSet
import com.jacopo.mygymtracker.ui.format.setMarker
import com.jacopo.mygymtracker.ui.theme.AppTheme

/**
 * One exercise of a finished workout, read-only: its note and numbered sets, the personal-record one
 * starred. [onClick] on the name opens the exercise's progress.
 *
 * @param supersetLetter the superset the exercise was done in, if any.
 */
@Composable
fun LoggedExerciseSection(
    exercise: WorkoutExercise,
    supersetLetter: Char?,
    prSetIndex: Int?,
    weightUnit: WeightUnit,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .padding(top = 20.dp, bottom = 4.dp)
            .supersetBar(supersetLetter?.let { supersetColor(it) }),
    ) {
        LoggedExerciseTitle(
            name = exercise.exercise.name,
            setCount = exercise.sets.size,
            supersetLetter = supersetLetter,
            onClick = onClick,
        )
        exercise.note?.let { NoteText(note = it, modifier = Modifier.padding(horizontal = 20.dp)) }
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

/**
 * One exercise of a finished workout being edited: its note, then a [SetTable] row per set.
 * Type a set's values in place, swipe it to delete it.
 *
 * @param supersetLetter the superset the exercise was done in, if any.
 * @param barbell the bar and plates in [weightUnit], for the plates hint.
 */
@Composable
fun EditableExerciseSection(
    exercise: ExerciseUiState,
    supersetLetter: Char?,
    weightUnit: WeightUnit,
    barbell: BarbellSetup,
    onNoteChange: (String) -> Unit,
    onEditSet: (SetEdit) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .padding(top = 20.dp, bottom = 4.dp)
            .supersetBar(supersetLetter?.let { supersetColor(it) })
            .animateContentSize(),
    ) {
        LoggedExerciseTitle(
            name = exercise.exercise.name,
            setCount = exercise.sets.size,
            supersetLetter = supersetLetter,
            onClick = null,
        )
        NoteField(
            value = exercise.note.orEmpty(),
            onValueChange = onNoteChange,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        SetTable(exercise = exercise, weightUnit = weightUnit, barbell = barbell, mode = SetTableMode.Log, onEditSet = onEditSet)
        AddSetButton(onClick = { onEditSet(SetEdit.Add(exercise.key)) }, modifier = Modifier.padding(start = 52.dp))
    }
}

@Composable
private fun LoggedExerciseTitle(name: String, setCount: Int, supersetLetter: Char?, onClick: (() -> Unit)?) {
    ExerciseTitle(
        name = name,
        subtitle = pluralStringResource(R.plurals.history_set_count, setCount, setCount),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 48.dp),
        supersetLetter = supersetLetter,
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
                note = "Pause on the chest",
            ),
            supersetLetter = 'A',
            prSetIndex = 1,
            weightUnit = WeightUnit.KG,
            onClick = {},
        )
    }
}
