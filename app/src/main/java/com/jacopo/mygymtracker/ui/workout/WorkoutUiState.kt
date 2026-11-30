package com.jacopo.mygymtracker.ui.workout

import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.LoggedSet
import com.jacopo.mygymtracker.domain.model.UserSettings
import com.jacopo.mygymtracker.domain.model.WeightUnit
import com.jacopo.mygymtracker.domain.model.WorkoutSession
import com.jacopo.mygymtracker.domain.model.normalSetNumbers
import com.jacopo.mygymtracker.domain.progress.prSetIndex
import com.jacopo.mygymtracker.domain.progress.volumeKg
import com.jacopo.mygymtracker.resttimer.NextSet
import com.jacopo.mygymtracker.resttimer.RestTimer
import com.jacopo.mygymtracker.ui.components.EditingSet
import com.jacopo.mygymtracker.ui.components.ExerciseUiState
import com.jacopo.mygymtracker.ui.components.toLoggedSet
import com.jacopo.mygymtracker.ui.components.toUiState
import com.jacopo.mygymtracker.ui.components.toWorkoutExercise
import java.time.Instant

/**
 * @property previousSets sets performed last time, by catalog exercise id, shown as a reference.
 * @property earlierSets sets of every finished workout before this one, by catalog exercise id: the records to beat.
 * @property restTimer the running rest between sets, or null.
 * @property editingSet the set open in the editor sheet, or null.
 * @property editingRestKey the key of the exercise whose rest is being edited, or null.
 * @property warmUpPreviewKey the key of the exercise whose warm-up sets are being previewed, or null.
 * @property plates the plates owned in [weightUnit], for the set editor of barbell exercises.
 * @property autoStartRest whether ticking a set starts the rest; if not, each exercise offers a start button.
 * @property keepScreenOn whether the screen stays awake while the workout is open.
 * @property lastToggledSetKey the key of the set last ticked or unticked, where the search for [nextSetKey] starts.
 * @property exit set once the screen should close, saying why.
 */
data class WorkoutUiState(
    val routineId: Int? = null,
    val routineName: String = "",
    val startedAt: Instant = Instant.EPOCH,
    val exercises: List<ExerciseUiState> = emptyList(),
    val previousSets: Map<Int, List<LoggedSet>> = emptyMap(),
    val earlierSets: Map<Int, List<LoggedSet>> = emptyMap(),
    val catalogExercises: List<Exercise> = emptyList(),
    val weightUnit: WeightUnit = WeightUnit.KG,
    val defaultRestSeconds: Int = UserSettings.DEFAULT_REST_SECONDS,
    val plates: List<Double> = WeightUnit.KG.defaultPlates,
    val autoStartRest: Boolean = true,
    val keepScreenOn: Boolean = true,
    val restTimer: RestTimer? = null,
    val dialog: WorkoutDialog? = null,
    val isAddExercisesSheetOpen: Boolean = false,
    val editingSet: EditingSet? = null,
    val editingRestKey: String? = null,
    val warmUpPreviewKey: String? = null,
    val lastToggledSetKey: String? = null,
    val isLoading: Boolean = true,
    val exit: WorkoutExit? = null,
) {
    val totalSets: Int = exercises.sumOf { it.sets.size }
    val completedSets: Int = exercises.sumOf { exercise -> exercise.sets.count { it.isCompleted } }

    /** Ticked sets only, so it matches the volume History shows once the workout is saved. */
    val completedVolumeKg: Double = exercises.sumOf { exercise ->
        exercise.sets.filter { it.isCompleted }.map { it.toLoggedSet() }.volumeKg()
    }

    /** Keys of the ticked sets that are personal records, at most one per exercise, as History will star them. */
    val prSetKeys: Set<String> = exercises.mapNotNullTo(HashSet()) { exercise ->
        val ticked = exercise.sets.filter { it.isCompleted }
        val earlier = earlierSets[exercise.exercise.id].orEmpty()
        prSetIndex(ticked.map { it.toLoggedSet() }, earlier, exercise.exercise.trackingType)?.let { ticked[it].key }
    }

    /**
     * Key of the one set to do next across the whole workout: the first unticked set from the last one toggled,
     * wrapping round to the skipped ones. Without that set (a resumed workout), from the last ticked one in order.
     */
    val nextSetKey: String? = exercises.flatMap { it.sets }.let { sets ->
        val start = sets.indexOfFirst { it.key == lastToggledSetKey }.takeIf { it >= 0 }
            ?: sets.indexOfLast { it.isCompleted }.coerceAtLeast(0)
        (sets.drop(start) + sets.take(start)).firstOrNull { !it.isCompleted }?.key
    }
}

enum class WorkoutExit {
    /** Saved to history: show its summary. */
    FINISHED,

    /** Discarded, or no longer in progress: just go back. */
    CLOSED,
}

sealed interface WorkoutDialog {
    /** Finishing drops the [uncheckedSets] that were never completed. */
    data class ConfirmFinish(val uncheckedSets: Int) : WorkoutDialog

    /** Finish was requested without any completed set: nothing would be saved. */
    data object NothingCompleted : WorkoutDialog

    data object ConfirmDiscard : WorkoutDialog

    data class ConfirmRemoveExercise(val exerciseKey: String, val name: String) : WorkoutDialog

    /** The workout is finished and differs from its routine's plan. */
    data object UpdateRoutine : WorkoutDialog

    /** The workout is finished and was started empty, so no routine holds its plan yet. */
    data object SaveAsRoutine : WorkoutDialog
}

// region Mappers

fun WorkoutUiState.withWorkout(
    workout: WorkoutSession,
    previousSets: Map<Int, List<LoggedSet>>,
    earlierSets: Map<Int, List<LoggedSet>>,
): WorkoutUiState = copy(
    routineId = workout.routineId,
    routineName = workout.routineName,
    startedAt = workout.startedAt,
    exercises = workout.exercises.map { it.toUiState() },
    previousSets = previousSets,
    earlierSets = earlierSets,
    isLoading = false,
)

fun WorkoutUiState.toDomain(sessionId: Int): WorkoutSession = WorkoutSession(
    id = sessionId,
    routineId = routineId,
    routineName = routineName,
    startedAt = startedAt,
    exercises = exercises.map { it.toWorkoutExercise() },
)

/** The set at [WorkoutUiState.nextSetKey], for the rest timer's notification. */
fun WorkoutUiState.nextSet(): NextSet? {
    val exercise = exercises.find { exercise -> exercise.sets.any { it.key == nextSetKey } } ?: return null
    val index = exercise.sets.indexOfFirst { it.key == nextSetKey }
    val numbers = exercise.sets.map { it.type }.normalSetNumbers()
    return NextSet(
        routineName = routineName,
        exercise = exercise.exercise,
        set = exercise.sets[index].toLoggedSet(),
        number = numbers[index],
        normalSets = numbers.count { it != null },
        isLast = completedSets == totalSets - 1,
        weightUnit = weightUnit,
    )
}

// endregion
