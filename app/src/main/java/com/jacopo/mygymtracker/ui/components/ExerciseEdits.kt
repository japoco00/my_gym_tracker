package com.jacopo.mygymtracker.ui.components

import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.LoggedSet
import com.jacopo.mygymtracker.domain.model.SetType
import com.jacopo.mygymtracker.domain.model.TrackingType
import com.jacopo.mygymtracker.domain.model.WorkoutExercise
import kotlin.uuid.Uuid

/**
 * An exercise being planned or logged. [key] is a stable UI identity for list keys and callbacks,
 * unique even when the same catalog exercise appears twice.
 * [restSeconds] is the rest after each of its sets; null uses the default from the settings.
 * Exercises sharing a [supersetId] are done as a superset; null when not in one.
 * [note] is the exercise's note in a workout, as typed: "" shows an empty one. Routines don't have one, so it stays
 * null there.
 */
data class ExerciseUiState(
    val key: String = Uuid.random().toString(),
    val exercise: Exercise,
    val sets: List<SetUiState> = emptyList(),
    val restSeconds: Int? = null,
    val supersetId: Int? = null,
    val note: String? = null,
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

    /** Copies the values of the matching set from last time, all at once. */
    data class UseLastTime(override val exerciseKey: String, val setKey: String, val lastTime: LoggedSet) : SetEdit

    /** Adds [deltaKg] to each working set still to do. */
    data class RaiseWeight(override val exerciseKey: String, val deltaKg: Double) : SetEdit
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
    is SetEdit.UseLastTime -> updateSet(edit.exerciseKey, edit.setKey) {
        val lastTime = edit.lastTime
        it.copy(
            reps = lastTime.reps,
            weightKg = lastTime.weightKg,
            durationSeconds = lastTime.durationSeconds,
            rpe = lastTime.rpe,
        )
    }
    is SetEdit.RaiseWeight -> updateExercise(edit.exerciseKey) { exercise ->
        exercise.copy(
            sets = exercise.sets.map { set ->
                if (set.isCompleted || set.type == SetType.WARM_UP) set else set.copy(weightKg = set.weightKg + edit.deltaKg)
            },
        )
    }
}

inline fun List<ExerciseUiState>.updateExercise(
    exerciseKey: String,
    transform: (ExerciseUiState) -> ExerciseUiState,
): List<ExerciseUiState> = map { exercise ->
    if (exercise.key == exerciseKey) transform(exercise) else exercise
}

/** Moves the exercise [fromKey] to where [toKey] is now; unchanged if either key is missing. */
fun List<ExerciseUiState>.move(fromKey: String, toKey: String): List<ExerciseUiState> {
    val from = indexOfFirst { it.key == fromKey }
    val to = indexOfFirst { it.key == toKey }
    if (from == -1 || to == -1 || from == to) return this
    return toMutableList().apply { add(to, removeAt(from)) }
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
    supersetId = supersetId,
    note = note,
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
    supersetId = supersetId,
    note = note.toSavedNote(),
)

fun SetUiState.toLoggedSet(): LoggedSet = LoggedSet(
    reps = reps,
    weightKg = weightKg,
    durationSeconds = durationSeconds,
    isCompleted = isCompleted,
    type = type,
    rpe = rpe,
)
