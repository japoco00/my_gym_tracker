package com.jacopo.mygymtracker.data.repository

import androidx.room.withTransaction
import com.jacopo.mygymtracker.data.local.AppDatabase
import com.jacopo.mygymtracker.data.local.dao.ExerciseDao
import com.jacopo.mygymtracker.data.local.dao.WorkoutDao
import com.jacopo.mygymtracker.data.local.entity.WorkoutExerciseEntity
import com.jacopo.mygymtracker.data.mapper.toDomain
import com.jacopo.mygymtracker.data.mapper.toEntity
import com.jacopo.mygymtracker.data.mapper.toExerciseHistory
import com.jacopo.mygymtracker.domain.model.ExerciseHistoryEntry
import com.jacopo.mygymtracker.domain.model.LoggedSet
import com.jacopo.mygymtracker.domain.model.Routine
import com.jacopo.mygymtracker.domain.model.WorkoutExercise
import com.jacopo.mygymtracker.domain.model.WorkoutSession
import com.jacopo.mygymtracker.domain.model.WorkoutSummary
import com.jacopo.mygymtracker.domain.model.toWorkoutSession
import com.jacopo.mygymtracker.domain.model.withCompletedSetsOnly
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant

/** Single source of truth for workouts: the one in progress and the finished history. */
class WorkoutRepository(private val database: AppDatabase) {
    private val workoutDao = database.workoutDao()
    private val exerciseDao = database.exerciseDao()

    /** Emits the workout in progress, or `null` when there is none. */
    fun observeActiveWorkout(): Flow<WorkoutSession?> =
        workoutDao.observeActive().map { it?.toDomain() }

    suspend fun getWorkout(sessionId: Int): WorkoutSession? =
        workoutDao.getWithExercises(sessionId)?.toDomain()

    /**
     * Starts a workout pre-filled with [routine]'s plan. A routine without exercises (never saved,
     * `id == null`) gives an empty workout the user fills as they go.
     *
     * @return the id of the new session, or `null` if another workout is already in progress.
     */
    suspend fun startWorkout(routine: Routine, now: Instant = Instant.now()): Int? =
        database.withTransaction {
            if (workoutDao.hasActive()) return@withTransaction null
            workoutDao.insertWithExercises(routine.toWorkoutSession(startedAt = now), exerciseDao)
        }

    /** Stores the in-progress state. Ignored if the workout was finished or discarded meanwhile. */
    suspend fun saveDraft(workout: WorkoutSession) {
        val sessionId = requireNotNull(workout.id) { "Only started workouts can be saved" }
        database.withTransaction {
            if (!workoutDao.isActive(sessionId)) return@withTransaction
            workoutDao.updateSession(workout.copy(finishedAt = null).toEntity())
            workoutDao.writeExercises(sessionId, workout.exercises, exerciseDao)
        }
    }

    /**
     * Finishes [workout], dropping unchecked sets and exercises left without completed sets.
     *
     * @return the finished workout as stored, with catalog ids resolved,
     * or `null` if it was finished or discarded meanwhile.
     */
    suspend fun finishWorkout(workout: WorkoutSession, now: Instant = Instant.now()): WorkoutSession? {
        val sessionId = requireNotNull(workout.id) { "Only started workouts can be finished" }
        val finished = workout.withCompletedSetsOnly().copy(finishedAt = now)
        require(finished.exercises.isNotEmpty()) { "A workout needs at least one completed set" }
        return database.withTransaction {
            if (!workoutDao.isActive(sessionId)) return@withTransaction null
            workoutDao.updateSession(finished.toEntity())
            workoutDao.writeExercises(sessionId, finished.exercises, exerciseDao)
            getWorkout(sessionId)
        }
    }

    /**
     * Replaces the note, exercises and sets of a finished workout; its times and routine stay as they were.
     * Every set counts as completed, and exercises left without sets are dropped.
     *
     * @return the workout as stored, or `null` if it was deleted or isn't finished.
     */
    suspend fun updateFinishedWorkout(sessionId: Int, note: String?, exercises: List<WorkoutExercise>): WorkoutSession? {
        val kept = exercises
            .filter { it.sets.isNotEmpty() }
            .map { exercise -> exercise.copy(sets = exercise.sets.map { it.copy(isCompleted = true) }) }
        require(kept.isNotEmpty()) { "A workout needs at least one set" }
        return database.withTransaction {
            if (!workoutDao.isFinished(sessionId)) return@withTransaction null
            workoutDao.setNote(sessionId, note)
            workoutDao.writeExercises(sessionId, kept, exerciseDao)
            getWorkout(sessionId)
        }
    }

    /** Deletes a workout, in progress (discard) or finished (history). */
    suspend fun deleteWorkout(sessionId: Int) = workoutDao.deleteSession(sessionId)

    /** Like [deleteWorkout], for several workouts at once. */
    suspend fun deleteWorkouts(sessionIds: Set<Int>) = workoutDao.deleteSessions(sessionIds)

    /** Emits finished workouts, newest first. */
    fun observeHistory(): Flow<List<WorkoutSummary>> =
        workoutDao.observeSummaries().map { rows -> rows.map { it.toDomain() } }

    /** Emits the most recent finished workout, or `null` before the first one. */
    fun observeLastWorkout(): Flow<WorkoutSummary?> =
        workoutDao.observeLastSummary().map { it?.toDomain() }

    /** Emits finished workouts with all their sets, oldest first. */
    fun observeFinishedWorkouts(): Flow<List<WorkoutSession>> =
        workoutDao.observeFinishedWithExercises().map { rows -> rows.map { it.toDomain() } }

    /** The sets performed last time for each exercise. Exercises never performed are absent. */
    suspend fun getLastPerformance(exerciseIds: Collection<Int>): Map<Int, List<LoggedSet>> {
        val ids = exerciseIds.toSet()
        if (ids.isEmpty()) return emptyMap()
        return workoutDao.getLastSets(ids).mapValues { (_, sets) -> sets.map { it.toDomain() } }
    }

    /** Emits the completed sets of an exercise, grouped per finished workout, oldest first. */
    fun observeExerciseHistory(exerciseId: Int): Flow<List<ExerciseHistoryEntry>> =
        workoutDao.observeExerciseHistory(exerciseId).map { it.toExerciseHistory() }

    /** The completed sets of each exercise from finished workouts performed before [before]: the records to beat. */
    suspend fun getEarlierSets(exerciseIds: Collection<Int>, before: Instant): Map<Int, List<LoggedSet>> {
        val ids = exerciseIds.toSet()
        if (ids.isEmpty()) return emptyMap()
        return workoutDao.getEarlierSets(ids, before.toEpochMilli())
            .mapValues { (_, sets) -> sets.map { it.toDomain() } }
    }
}

/** Inserts [workout] with its exercises and sets, returning the new session id. Call inside a transaction. */
internal suspend fun WorkoutDao.insertWithExercises(workout: WorkoutSession, exerciseDao: ExerciseDao): Int =
    insertSession(workout.toEntity()).toInt().also { writeExercises(it, workout.exercises, exerciseDao) }

/**
 * Rebuilds the exercises and logged sets of a session; list order becomes `position`.
 * Call inside a transaction.
 */
internal suspend fun WorkoutDao.writeExercises(
    sessionId: Int,
    exercises: List<WorkoutExercise>,
    exerciseDao: ExerciseDao,
) {
    deleteWorkoutExercises(sessionId)
    exercises.forEachIndexed { position, workoutExercise ->
        val workoutExerciseId = insertWorkoutExercise(
            WorkoutExerciseEntity(
                sessionId = sessionId,
                exerciseId = exerciseDao.resolveCatalogId(workoutExercise.exercise),
                position = position,
                restSeconds = workoutExercise.restSeconds,
                supersetId = workoutExercise.supersetId,
                note = workoutExercise.note,
            ),
        ).toInt()
        insertLoggedSets(
            workoutExercise.sets.mapIndexed { setPosition, set ->
                set.toEntity(workoutExerciseId = workoutExerciseId, position = setPosition)
            },
        )
    }
}