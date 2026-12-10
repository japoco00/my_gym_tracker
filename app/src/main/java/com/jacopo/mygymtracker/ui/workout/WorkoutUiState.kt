package com.jacopo.mygymtracker.ui.workout

import com.jacopo.mygymtracker.domain.model.LoggedSet
import com.jacopo.mygymtracker.domain.model.Routine
import com.jacopo.mygymtracker.domain.model.SetType
import com.jacopo.mygymtracker.domain.model.TrackingType
import com.jacopo.mygymtracker.domain.model.UserSettings
import com.jacopo.mygymtracker.domain.model.WeightUnit
import com.jacopo.mygymtracker.domain.model.WorkoutSession
import com.jacopo.mygymtracker.domain.model.normalSetNumbers
import com.jacopo.mygymtracker.domain.plates.BarbellSetup
import com.jacopo.mygymtracker.domain.progress.earnedOverload
import com.jacopo.mygymtracker.domain.progress.overloadStepKg
import com.jacopo.mygymtracker.domain.progress.prSetIndex
import com.jacopo.mygymtracker.domain.progress.volumeKg
import com.jacopo.mygymtracker.resttimer.NextSet
import com.jacopo.mygymtracker.resttimer.RestTimer
import com.jacopo.mygymtracker.ui.components.ExerciseUiState
import com.jacopo.mygymtracker.ui.components.SetUiState
import com.jacopo.mygymtracker.ui.components.toLoggedSet
import com.jacopo.mygymtracker.ui.components.toSavedNote
import com.jacopo.mygymtracker.ui.components.toUiState
import com.jacopo.mygymtracker.ui.components.toWorkoutExercise
import java.time.Instant

/**
 * @property previousSets sets performed last time, by catalog exercise id, shown as a reference.
 * @property earlierSets sets of every finished workout before this one, by catalog exercise id: the records to beat.
 * @property note the workout's note, as typed.
 * @property restTimer the running rest between sets, or null.
 * @property overlay the sheet or dialog covering the screen, or null.
 * @property barbell the bar and plates in [weightUnit], for the plates hint and the overload step of barbell exercises.
 * @property autoStartRest whether ticking a set starts the rest; if not, each exercise offers a start button.
 * @property keepScreenOn whether the screen stays awake while the workout is open.
 * @property lastToggledSetKey the key of the set last ticked or unticked, where the search for [nextSetKey] starts.
 * @property exit set once the screen should close, saying why.
 */
data class WorkoutUiState(
    val routineId: Int? = null,
    val routineName: String = "",
    val startedAt: Instant = Instant.EPOCH,
    val note: String? = null,
    val exercises: List<ExerciseUiState> = emptyList(),
    val previousSets: Map<Int, List<LoggedSet>> = emptyMap(),
    val earlierSets: Map<Int, List<LoggedSet>> = emptyMap(),
    val weightUnit: WeightUnit = WeightUnit.KG,
    val defaultRestSeconds: Int = UserSettings.DEFAULT_REST_SECONDS,
    val barbell: BarbellSetup = BarbellSetup.defaultFor(WeightUnit.KG),
    val autoStartRest: Boolean = true,
    val keepScreenOn: Boolean = true,
    val restTimer: RestTimer? = null,
    val overlay: WorkoutOverlay? = null,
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
     * The weight to add to each exercise whose working sets were all beaten last time, by exercise key.
     * Only weighted exercises with a working set still to do: the weight goes on those.
     */
    val overloadKg: Map<String, Double> = exercises
        .filter { exercise ->
            exercise.exercise.trackingType == TrackingType.WEIGHT_REPS &&
                exercise.sets.any { !it.isCompleted && it.type != SetType.WARM_UP } &&
                earnedOverload(exercise.sets.map { it.toLoggedSet() }, previousSets[exercise.exercise.id].orEmpty())
        }
        .associate { it.key to overloadStepKg(it.exercise.isBarbell, barbell.plates, weightUnit) }

    /**
     * Key of the one set to do next across the whole workout: the first unticked set from the last one toggled,
     * wrapping round to the skipped ones. Without that set (a resumed workout), from the last ticked one in order.
     * A superset's sets alternate, and a round started is finished first.
     */
    val nextSetKey: String? = exercises.rounds().let { rounds ->
        val start = rounds.indexOfFirst { round -> round.any { it.key == lastToggledSetKey } }.takeIf { it >= 0 }
            ?: rounds.indexOfLast { round -> round.any { it.isCompleted } }.coerceAtLeast(0)
        (rounds.drop(start) + rounds.take(start)).flatten().firstOrNull { !it.isCompleted }?.key
    }
}

/** Whether the round of the set [setKey] still has a set to do: a superset goes on to its next exercise, no rest. */
fun WorkoutUiState.isMidRound(setKey: String): Boolean =
    exercises.rounds().find { round -> round.any { it.key == setKey } }.orEmpty().any { !it.isCompleted }

/**
 * The sets in the order to do them, grouped by what's done between two rests: a set of a lone exercise, or one of
 * each exercise of a superset, alternating them. A superset comes where its first exercise is.
 */
private fun List<ExerciseUiState>.rounds(): List<List<SetUiState>> {
    val supersets = filter { it.supersetId != null }.groupBy { it.supersetId }
    val placed = mutableSetOf<Int>()
    return flatMap { exercise ->
        val supersetId = exercise.supersetId ?: return@flatMap exercise.sets.map { listOf(it) }
        if (!placed.add(supersetId)) return@flatMap emptyList()
        val members = supersets.getValue(supersetId)
        List(members.maxOf { it.sets.size }) { round -> members.mapNotNull { it.sets.getOrNull(round) } }
    }
}

enum class WorkoutExit {
    /** Saved to history: show its summary. */
    FINISHED,

    /** Discarded, or no longer in progress: just go back. */
    CLOSED,
}

/** A sheet or dialog over the workout. Each is modal, so one at a time is all the screen needs. */
sealed interface WorkoutOverlay {
    data object AddExercises : WorkoutOverlay

    data class EditRest(val exerciseKey: String) : WorkoutOverlay

    data class WarmUp(val exerciseKey: String) : WorkoutOverlay

    data object ReorderExercises : WorkoutOverlay

    /** Picks the exercise to pair [exerciseKey] with in a superset. */
    data class PickSuperset(val exerciseKey: String) : WorkoutOverlay

    /** Finishing drops the [uncheckedSets] that were never completed. */
    data class ConfirmFinish(val uncheckedSets: Int) : WorkoutOverlay

    /** Finish was requested without any completed set: nothing would be saved. */
    data object NothingCompleted : WorkoutOverlay

    data object ConfirmDiscard : WorkoutOverlay

    data class ConfirmRemoveExercise(val exerciseKey: String, val name: String) : WorkoutOverlay

    /** Asked once the workout is finished: whether to save [routine], built from what was done. */
    sealed interface RoutineQuestion : WorkoutOverlay {
        val routine: Routine
    }

    /** The workout differs from its routine's plan; [routine] is that routine with the new plan. */
    data class UpdateRoutine(override val routine: Routine) : RoutineQuestion

    /** The workout was started empty, so no routine holds its plan yet; [routine] would be a new one. */
    data class SaveAsRoutine(override val routine: Routine) : RoutineQuestion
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
    note = workout.note,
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
    note = note.toSavedNote(),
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
