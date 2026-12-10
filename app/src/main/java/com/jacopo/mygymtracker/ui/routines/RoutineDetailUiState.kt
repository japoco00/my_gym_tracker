package com.jacopo.mygymtracker.ui.routines

import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.Routine
import com.jacopo.mygymtracker.domain.model.RoutineExercise
import com.jacopo.mygymtracker.domain.model.UserSettings
import com.jacopo.mygymtracker.domain.model.WeightUnit
import com.jacopo.mygymtracker.domain.model.isSameExerciseName
import com.jacopo.mygymtracker.domain.model.toLoggedSet
import com.jacopo.mygymtracker.domain.model.toPlannedSet
import com.jacopo.mygymtracker.domain.plates.BarbellSetup
import com.jacopo.mygymtracker.ui.components.ExerciseUiState
import com.jacopo.mygymtracker.ui.components.SetUiState
import com.jacopo.mygymtracker.ui.components.toLoggedSet
import com.jacopo.mygymtracker.ui.components.toSavedNote
import com.jacopo.mygymtracker.ui.components.toUiState

/**
 * @property id the routine's id in the database: null until a new routine is first saved, and once it's deleted.
 * @property overlay the sheet covering the screen, or null.
 * @property barbell the bar and plates in [weightUnit], for the plates hint of barbell exercises.
 * @property isDeleted the user deleted the routine: the screen closes and stops saving it. If [id] is still
 * set, the routine was kept for the routines list to delete behind its undo snackbar.
 */
data class RoutineDetailUiState(
    val id: Int? = null,
    val name: String = "",
    val note: String? = null,
    val exercises: List<ExerciseUiState> = emptyList(),
    val catalogExercises: List<Exercise> = emptyList(),
    val overlay: RoutineDetailOverlay? = null,
    val weightUnit: WeightUnit = WeightUnit.KG,
    val defaultRestSeconds: Int = UserSettings.DEFAULT_REST_SECONDS,
    val barbell: BarbellSetup = BarbellSetup.defaultFor(WeightUnit.KG),
    val isLoading: Boolean = true,
    val isDeleted: Boolean = false,
) {
    val setCount: Int get() = exercises.sumOf { it.sets.size }

    /** No name and no exercises: a new routine like this is not worth keeping. */
    val isBlank: Boolean get() = name.isBlank() && exercises.isEmpty()

    /**
     * A new exercise can't reuse a catalog name, or one already typed here:
     * saving would silently link it to that exercise instead.
     */
    fun isNameTaken(name: String): Boolean =
        catalogExercises.any { isSameExerciseName(it.name, name) } ||
            exercises.any { it.exercise.id == null && isSameExerciseName(it.exercise.name, name) }
}

/** A sheet over the routine. Each is modal, so one at a time is all the screen needs. */
sealed interface RoutineDetailOverlay {
    data object AddExercises : RoutineDetailOverlay

    data object NewExercise : RoutineDetailOverlay

    data class EditRest(val exerciseKey: String) : RoutineDetailOverlay

    data object ReorderExercises : RoutineDetailOverlay

    /** Picks the exercise to pair [exerciseKey] with in a superset. */
    data class PickSuperset(val exerciseKey: String) : RoutineDetailOverlay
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
    sets = sets.map { it.toLoggedSet().toUiState() },
    restSeconds = restSeconds,
    supersetId = supersetId,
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
    note = note.toSavedNote(),
    exercises = exercises.map { it.toDomain() },
)

private fun ExerciseUiState.toDomain(): RoutineExercise = RoutineExercise(
    exercise = exercise.copy(name = exercise.name.trim()),
    sets = sets.map { it.toLoggedSet().toPlannedSet() },
    restSeconds = restSeconds,
    supersetId = supersetId,
)

// endregion
