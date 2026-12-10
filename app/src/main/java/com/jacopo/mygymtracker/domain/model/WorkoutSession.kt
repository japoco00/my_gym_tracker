package com.jacopo.mygymtracker.domain.model

import java.time.Instant

/**
 * A workout, started from a routine or empty ([routineId] `null`). It is in progress while [finishedAt] is `null`.
 * [routineName] is a snapshot taken at start, so history keeps it after the routine changes.
 * [note] is about this workout only, `null` when there's none; the routine's note isn't copied.
 */
data class WorkoutSession(
    val id: Int? = null,
    val routineId: Int?,
    val routineName: String,
    val startedAt: Instant,
    val finishedAt: Instant? = null,
    val exercises: List<WorkoutExercise> = emptyList(),
    val note: String? = null,
)

/**
 * [restSeconds] is copied from the routine and can change mid-workout; `null` means the default.
 * [supersetId] is copied from the routine too, as in [RoutineExercise].
 * [note] is about the exercise in this workout only, unlike the catalog [Exercise.note]; `null` when there's none.
 */
data class WorkoutExercise(
    val exercise: Exercise,
    val sets: List<LoggedSet>,
    val restSeconds: Int? = null,
    val supersetId: Int? = null,
    val note: String? = null,
)

/**
 * A performed set; like [PlannedSet], the fields that matter depend on the exercise's [TrackingType].
 *
 * @property rpe rate of perceived exertion, 6 to 10 in steps of 0.5, or `null` when not logged.
 */
data class LoggedSet(
    val reps: Int = 0,
    val weightKg: Double = 0.0,
    val durationSeconds: Int = 0,
    val isCompleted: Boolean = false,
    val type: SetType = SetType.NORMAL,
    val rpe: Double? = null,
)

/** A planned set to perform: not ticked yet, and without RPE. */
fun PlannedSet.toLoggedSet(): LoggedSet =
    LoggedSet(reps = reps, weightKg = weightKg, durationSeconds = durationSeconds, type = type)

/** The plan matching a performed set; whether it was ticked and its RPE are dropped. */
fun LoggedSet.toPlannedSet(): PlannedSet =
    PlannedSet(reps = reps, weightKg = weightKg, durationSeconds = durationSeconds, type = type)

/** Starts a workout pre-filled with the routine's plan. */
fun Routine.toWorkoutSession(startedAt: Instant): WorkoutSession = WorkoutSession(
    routineId = id,
    routineName = name,
    startedAt = startedAt,
    exercises = exercises.map { routineExercise ->
        WorkoutExercise(
            exercise = routineExercise.exercise,
            sets = routineExercise.sets.map { it.toLoggedSet() },
            restSeconds = routineExercise.restSeconds,
            supersetId = routineExercise.supersetId,
        )
    },
)

/** Keeps only completed sets, and only the exercises that still have some. */
fun WorkoutSession.withCompletedSetsOnly(): WorkoutSession = copy(
    exercises = exercises.mapNotNull { exercise ->
        exercise.copy(sets = exercise.sets.filter { it.isCompleted }).takeIf { it.sets.isNotEmpty() }
    },
)

/** The routine plan matching what was performed, used to offer "update routine" after a workout. */
fun WorkoutSession.toRoutineExercises(): List<RoutineExercise> = exercises.map { exercise ->
    RoutineExercise(
        exercise = exercise.exercise,
        sets = exercise.sets.map { it.toPlannedSet() },
        restSeconds = exercise.restSeconds,
        supersetId = exercise.supersetId,
    )
}