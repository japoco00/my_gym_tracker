package com.jacopo.mygymtracker.ui.history

import com.jacopo.mygymtracker.domain.model.WeightUnit
import com.jacopo.mygymtracker.domain.model.WorkoutExercise
import com.jacopo.mygymtracker.domain.model.WorkoutSession
import com.jacopo.mygymtracker.domain.progress.volumeKg
import com.jacopo.mygymtracker.ui.components.ExerciseUiState
import com.jacopo.mygymtracker.ui.components.toWorkoutExercise
import java.time.Duration

/**
 * @property workout the finished workout as stored, or `null` while loading.
 * @property prSetIndexes per exercise of [workout], the set that was a personal record, if any.
 * @property editedExercises the unsaved changes while editing, `null` otherwise.
 * @property overlay the sheet or dialog covering the screen, or null.
 * @property plates the plates owned in [weightUnit], for the set editor of barbell exercises.
 * @property isClosed the workout was deleted or doesn't exist: leave the screen.
 */
data class WorkoutDetailUiState(
    val workout: WorkoutSession? = null,
    val prSetIndexes: List<Int?> = emptyList(),
    val editedExercises: List<ExerciseUiState>? = null,
    val overlay: WorkoutDetailOverlay? = null,
    val weightUnit: WeightUnit = WeightUnit.KG,
    val plates: List<Double> = WeightUnit.KG.defaultPlates,
    val isClosed: Boolean = false,
) {
    val isEditing: Boolean = editedExercises != null

    /** A workout keeps at least one set: deleting all of them means deleting the workout. */
    val canSave: Boolean = editedExercises.orEmpty().any { it.sets.isNotEmpty() }

    /** The totals follow the edits, so the header shows what Save would store. */
    private val shownExercises: List<WorkoutExercise> =
        editedExercises?.map { it.toWorkoutExercise() } ?: workout?.exercises.orEmpty()

    /** Edits that differ from the stored workout; undoing a change by hand counts as no change. Read only on back. */
    val differsFromStored: Boolean
        get() = isEditing && shownExercises != workout?.exercises

    val durationSeconds: Long = workout?.finishedAt?.let { Duration.between(workout.startedAt, it).seconds } ?: 0
    val setCount: Int = shownExercises.sumOf { it.sets.size }
    val volumeKg: Double = shownExercises.sumOf { it.sets.volumeKg() }
}

/** A sheet or dialog over the workout. Each is modal, so one at a time is all the screen needs. */
sealed interface WorkoutDetailOverlay {
    data object AddExercises : WorkoutDetailOverlay

    data class EditSet(val exerciseKey: String, val setKey: String) : WorkoutDetailOverlay

    data object ConfirmDelete : WorkoutDetailOverlay

    data object ConfirmDiscard : WorkoutDetailOverlay
}
