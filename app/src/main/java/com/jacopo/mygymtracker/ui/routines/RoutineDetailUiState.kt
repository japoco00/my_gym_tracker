package com.jacopo.mygymtracker.ui.routines

import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.PlannedSet
import com.jacopo.mygymtracker.domain.model.Routine
import com.jacopo.mygymtracker.domain.model.RoutineExercise
import com.jacopo.mygymtracker.domain.model.UserSettings
import com.jacopo.mygymtracker.domain.model.WeightUnit
import com.jacopo.mygymtracker.ui.components.EditingSet
import com.jacopo.mygymtracker.ui.components.ExerciseUiState
import com.jacopo.mygymtracker.ui.components.SetUiState

/**
 * @property id null until a new routine is first saved.
 * @property editingSet the set open in the editor sheet, or null.
 * @property editingRestKey the key of the exercise whose rest is being edited, or null.
 * @property plates the plates owned in [weightUnit], for the set editor of barbell exercises.
 */
data class RoutineDetailUiState(
    val id: Int? = null,
    val name: String = "",
    val note: String? = null,
    val exercises: List<ExerciseUiState> = emptyList(),
    val catalogExercises: List<Exercise> = emptyList(),
    val isAddExercisesSheetOpen: Boolean = false,
    val isNewExerciseSheetOpen: Boolean = false,
    val editingSet: EditingSet? = null,
    val editingRestKey: String? = null,
    val weightUnit: WeightUnit = WeightUnit.KG,
    val defaultRestSeconds: Int = UserSettings.DEFAULT_REST_SECONDS,
    val plates: List<Double> = WeightUnit.KG.defaultPlates,
    val isLoading: Boolean = true,
) {
    val setCount: Int get() = exercises.sumOf { it.sets.size }

    /** No name and no exercises: a new routine like this is not worth keeping. */
    val isBlank: Boolean get() = name.isBlank() && exercises.isEmpty()

    /**
     * A new exercise can't reuse a catalog name, or one already typed here:
     * saving would silently link it to that exercise instead.
     */
    fun isNameTaken(name: String): Boolean {
        val trimmed = name.trim()
        return catalogExercises.any { it.name.equals(trimmed, ignoreCase = true) } ||
            exercises.any { it.exercise.id == null && it.exercise.name.equals(trimmed, ignoreCase = true) }
    }
}

// region Mappers

/** Fills the editor with [routine], keeping screen-level state such as the catalog and unit. */
fun RoutineDetailUiState.withRoutine(routine: Routine): RoutineDetailUiState = copy(
    id = routine.id,
    name = routine.name,
    note = routine.note,
    exercises = routine.exercises.map { it.toUiState() },
    isLoading = false,
)

fun RoutineExercise.toUiState(): ExerciseUiState = ExerciseUiState(
    exercise = exercise,
    sets = sets.map {
        SetUiState(reps = it.reps, weightKg = it.weightKg, durationSeconds = it.durationSeconds, type = it.type)
    },
    restSeconds = restSeconds,
)

/** A catalog exercise freshly added to the routine starts with three empty sets. */
fun Exercise.toUiState(): ExerciseUiState = ExerciseUiState(
    exercise = this,
    sets = List(3) { SetUiState() },
)

/** The routine to save; one left without a name is saved as [untitledName]. */
fun RoutineDetailUiState.toDomain(untitledName: String): Routine = Routine(
    id = id,
    name = name.trim().ifEmpty { untitledName },
    note = note?.trim()?.takeIf { it.isNotEmpty() },
    exercises = exercises.map { it.toDomain() },
)

private fun ExerciseUiState.toDomain(): RoutineExercise = RoutineExercise(
    exercise = exercise.copy(name = exercise.name.trim()),
    sets = sets.map {
        PlannedSet(reps = it.reps, weightKg = it.weightKg, durationSeconds = it.durationSeconds, type = it.type)
    },
    restSeconds = restSeconds,
)

// endregion