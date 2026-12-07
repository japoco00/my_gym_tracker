package com.jacopo.mygymtracker.data.repository

import androidx.room.withTransaction
import com.jacopo.mygymtracker.data.library.ExerciseLibrary
import com.jacopo.mygymtracker.data.local.AppDatabase
import com.jacopo.mygymtracker.data.local.dao.ExerciseDao
import com.jacopo.mygymtracker.data.local.entity.ExerciseEntity
import com.jacopo.mygymtracker.data.mapper.toDomain
import com.jacopo.mygymtracker.data.mapper.toEntity
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.LibraryExercise
import com.jacopo.mygymtracker.domain.model.normalizeExerciseName
import com.jacopo.mygymtracker.domain.model.toExercise
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/** Access to the reusable exercise catalog and its links to the exercise [library]. */
class ExerciseRepository(
    private val database: AppDatabase,
    private val library: suspend () -> ExerciseLibrary,
) {
    private val exerciseDao = database.exerciseDao()

    /** Emits the whole catalog, sorted by name. */
    fun observeCatalog(): Flow<List<Exercise>> =
        exerciseDao.observeAll().map { exercises -> exercises.map { it.toDomain() } }

    /** Emits the catalog as it changes, with the [library] once it has loaded (`null` until then). */
    fun observeCatalogWithLibrary(): Flow<Pair<List<Exercise>, ExerciseLibrary?>> =
        combine(observeCatalog(), flow { emit(null); emit(library()) }) { catalog, library -> catalog to library }

    /** Emits one catalog entry, or `null` if it doesn't exist. */
    fun observeExercise(exerciseId: Int): Flow<Exercise?> =
        exerciseDao.observeById(exerciseId).map { it?.toDomain() }

    /**
     * Adds [exercise] if it has no id, otherwise renames/recategorises it everywhere it is used. The name is
     * stored normalised ([normalizeExerciseName]). Returns `false`, changing nothing, if another exercise
     * already has the same name (ignoring case).
     */
    suspend fun saveExercise(exercise: Exercise): Boolean = database.withTransaction {
        val normalized = exercise.copy(name = normalizeExerciseName(exercise.name))
        val sameName = exerciseDao.findByName(normalized.name)
        if (sameName != null && sameName.exerciseId != normalized.id) return@withTransaction false
        if (normalized.id == null) exerciseDao.insert(normalized.toEntity()) else exerciseDao.update(normalized.toEntity())
        true
    }

    /** `true` if a routine or a logged workout uses the exercise, so it cannot be deleted. */
    suspend fun isInUse(exerciseId: Int): Boolean = exerciseDao.isInUse(exerciseId)

    /** Deletes an unused exercise. Returns `false`, keeping it, if a routine or workout uses it. */
    suspend fun deleteExercise(exerciseId: Int): Boolean = database.withTransaction {
        if (exerciseDao.isInUse(exerciseId)) return@withTransaction false
        exerciseDao.delete(exerciseId)
        true
    }

    /**
     * The catalog exercise for a library [entry], with an id: the one linked to it, else the one with its name,
     * else a new one. A same-name exercise is linked now if it isn't linked yet; one linked to another entry is
     * returned as it is, since names are unique and the user's exercise wins.
     */
    suspend fun materialise(entry: LibraryExercise): Exercise = database.withTransaction {
        val row = exerciseDao.findByLibraryId(entry.id)
            ?: exerciseDao.findByName(entry.name)?.let { sameName ->
                if (sameName.libraryId != null) sameName else sameName.copy(libraryId = entry.id).also { exerciseDao.update(it) }
            }
            ?: entry.toExercise().toEntity().let { it.copy(exerciseId = exerciseDao.insert(it).toInt()) }
        row.toDomain()
    }

    /**
     * Links every exercise whose name is a library entry's name or alias ([ExerciseLibrary.match]). A newly linked
     * exercise takes the entry's name and category; its tracking type, barbell flag and note stay the user's.
     * Several exercises matching one entry become one: the linked one, else the one with the most history, takes
     * over the others' routines and workouts, and they are deleted. Only exercises of its tracking type merge.
     *
     * Writes only what changed, so it runs on every start and after imports. Skipped while a workout is in progress:
     * its screen holds exercise ids a merge could delete. Screens opened in the moment it runs could hold them too.
     */
    suspend fun linkLibrary() {
        val library = library()
        database.withTransaction {
            if (database.workoutDao().hasActive()) return@withTransaction
            exerciseDao.getAll()
                .groupBy { row -> row.libraryId?.let(library::byId) ?: library.match(row.name) }
                .forEach { (entry, rows) -> if (entry != null) link(entry, rows) }
        }
    }

    private suspend fun link(entry: LibraryExercise, rows: List<ExerciseEntity>) {
        val keeper = rows.find { it.libraryId == entry.id } ?: rows.maxBy { exerciseDao.historySize(it.exerciseId) }
        val merged = rows.filter { it != keeper && it.trackingType == keeper.trackingType }
        for (row in merged) {
            exerciseDao.moveRoutineReferences(from = row.exerciseId, to = keeper.exerciseId)
            exerciseDao.moveWorkoutReferences(from = row.exerciseId, to = keeper.exerciseId)
            exerciseDao.delete(row.exerciseId)
        }
        var linked = keeper.copy(note = keeper.note ?: merged.firstNotNullOfOrNull { it.note })
        if (keeper.libraryId != entry.id) {
            // Another entry's exercise renamed by the user may hold the name already.
            val nameTaken = exerciseDao.findByName(entry.name).let { it != null && it.exerciseId != keeper.exerciseId }
            linked = linked.copy(
                name = if (nameTaken) keeper.name else entry.name,
                category = entry.category,
                libraryId = entry.id,
            )
        }
        if (linked != keeper) exerciseDao.update(linked)
    }
}

/**
 * Returns the catalog id of [exercise]. An unsaved exercise reuses the catalog entry with the
 * same normalised name (ignoring case), or is added to the catalog. Saved exercises are never modified here.
 * Call inside a transaction.
 */
internal suspend fun ExerciseDao.resolveCatalogId(exercise: Exercise): Int {
    exercise.id?.let { return it }
    val name = normalizeExerciseName(exercise.name)
    return findByName(name)?.exerciseId ?: insert(exercise.copy(name = name).toEntity()).toInt()
}