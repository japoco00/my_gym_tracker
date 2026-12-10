package com.jacopo.mygymtracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.MapColumn
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.jacopo.mygymtracker.data.local.entity.ExerciseHistoryRow
import com.jacopo.mygymtracker.data.local.entity.LoggedSetEntity
import com.jacopo.mygymtracker.data.local.entity.WorkoutExerciseEntity
import com.jacopo.mygymtracker.data.local.entity.WorkoutSessionEntity
import com.jacopo.mygymtracker.data.local.entity.WorkoutSessionWithExercises
import com.jacopo.mygymtracker.data.local.entity.WorkoutSummaryRow
import kotlinx.coroutines.flow.Flow

/** Finished workouts with their completed set count and volume, newest first. */
private const val SUMMARIES = """
    SELECT s.sessionId, s.routineId, s.routineName, s.startedAtEpochMs, s.finishedAtEpochMs,
           COUNT(ls.loggedSetId) AS setCount,
           COALESCE(SUM(CASE WHEN ls.type = 'WARM_UP' THEN 0 ELSE ls.reps * ls.weightKg END), 0) AS volumeKg
    FROM workout_sessions s
    LEFT JOIN workout_exercises we ON we.sessionId = s.sessionId
    LEFT JOIN logged_sets ls ON ls.workoutExerciseId = we.workoutExerciseId AND ls.isCompleted = 1
    WHERE s.finishedAtEpochMs IS NOT NULL
    GROUP BY s.sessionId
    ORDER BY s.startedAtEpochMs DESC
"""

@Dao
interface WorkoutDao {
    @Insert
    suspend fun insertSession(session: WorkoutSessionEntity): Long

    @Update
    suspend fun updateSession(session: WorkoutSessionEntity)

    @Query("UPDATE workout_sessions SET note = :note WHERE sessionId = :sessionId")
    suspend fun setNote(sessionId: Int, note: String?)

    @Query("DELETE FROM workout_sessions WHERE sessionId = :sessionId")
    suspend fun deleteSession(sessionId: Int)

    @Query("DELETE FROM workout_sessions WHERE sessionId IN (:sessionIds)")
    suspend fun deleteSessions(sessionIds: Set<Int>)

    @Query("SELECT EXISTS(SELECT 1 FROM workout_sessions WHERE sessionId = :sessionId AND finishedAtEpochMs IS NULL)")
    suspend fun isActive(sessionId: Int): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM workout_sessions WHERE sessionId = :sessionId AND finishedAtEpochMs IS NOT NULL)")
    suspend fun isFinished(sessionId: Int): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM workout_sessions WHERE finishedAtEpochMs IS NULL)")
    suspend fun hasActive(): Boolean

    @Query("SELECT startedAtEpochMs FROM workout_sessions")
    suspend fun getStartTimes(): List<Long>

    @Insert
    suspend fun insertWorkoutExercise(workoutExercise: WorkoutExerciseEntity): Long

    @Insert
    suspend fun insertLoggedSets(sets: List<LoggedSetEntity>)

    /** Removes every exercise of a session. Logged sets cascade. */
    @Query("DELETE FROM workout_exercises WHERE sessionId = :sessionId")
    suspend fun deleteWorkoutExercises(sessionId: Int)

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE finishedAtEpochMs IS NULL LIMIT 1")
    fun observeActive(): Flow<WorkoutSessionWithExercises?>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE sessionId = :sessionId")
    suspend fun getWithExercises(sessionId: Int): WorkoutSessionWithExercises?

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE finishedAtEpochMs IS NOT NULL ORDER BY startedAtEpochMs")
    suspend fun getFinishedWithExercises(): List<WorkoutSessionWithExercises>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE finishedAtEpochMs IS NOT NULL ORDER BY startedAtEpochMs")
    fun observeFinishedWithExercises(): Flow<List<WorkoutSessionWithExercises>>

    /** Removes every workout, in progress or finished. Exercises and sets cascade. */
    @Query("DELETE FROM workout_sessions")
    suspend fun deleteAll()

    @Query(SUMMARIES)
    fun observeSummaries(): Flow<List<WorkoutSummaryRow>>

    @Query("$SUMMARIES LIMIT 1")
    fun observeLastSummary(): Flow<WorkoutSummaryRow?>

    /** The sets of each of [exerciseIds] in its most recent finished session (first occurrence only). */
    @Query(
        """
        SELECT we.exerciseId, ls.*
        FROM workout_exercises we
        JOIN logged_sets ls ON ls.workoutExerciseId = we.workoutExerciseId
        WHERE we.exerciseId IN (:exerciseIds)
          AND we.workoutExerciseId = (
            SELECT latest.workoutExerciseId
            FROM workout_exercises latest
            JOIN workout_sessions s ON s.sessionId = latest.sessionId
            WHERE latest.exerciseId = we.exerciseId AND s.finishedAtEpochMs IS NOT NULL
            ORDER BY s.startedAtEpochMs DESC, latest.position
            LIMIT 1
          )
        ORDER BY ls.position
        """,
    )
    suspend fun getLastSets(
        exerciseIds: Collection<Int>,
    ): Map<@MapColumn(columnName = "exerciseId") Int, List<LoggedSetEntity>>

    /** Every completed set of [exerciseId] in finished sessions, oldest session first. */
    @Query(
        """
        SELECT s.sessionId, s.startedAtEpochMs, ls.reps, ls.weightKg, ls.durationSeconds, ls.type
        FROM logged_sets ls
        JOIN workout_exercises we ON we.workoutExerciseId = ls.workoutExerciseId
        JOIN workout_sessions s ON s.sessionId = we.sessionId
        WHERE we.exerciseId = :exerciseId AND s.finishedAtEpochMs IS NOT NULL AND ls.isCompleted = 1
        ORDER BY s.startedAtEpochMs, we.position, ls.position
        """,
    )
    fun observeExerciseHistory(exerciseId: Int): Flow<List<ExerciseHistoryRow>>

    /** Every completed set of [exerciseIds] in finished sessions started before [beforeEpochMs]. */
    @Query(
        """
        SELECT we.exerciseId, ls.*
        FROM logged_sets ls
        JOIN workout_exercises we ON we.workoutExerciseId = ls.workoutExerciseId
        JOIN workout_sessions s ON s.sessionId = we.sessionId
        WHERE we.exerciseId IN (:exerciseIds)
          AND s.finishedAtEpochMs IS NOT NULL
          AND s.startedAtEpochMs < :beforeEpochMs
          AND ls.isCompleted = 1
        ORDER BY s.startedAtEpochMs, we.position, ls.position
        """,
    )
    suspend fun getEarlierSets(
        exerciseIds: Collection<Int>,
        beforeEpochMs: Long,
    ): Map<@MapColumn(columnName = "exerciseId") Int, List<LoggedSetEntity>>
}