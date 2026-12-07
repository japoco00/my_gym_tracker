package com.jacopo.mygymtracker.data.repository

import android.content.ContentResolver
import android.net.Uri
import androidx.room.withTransaction
import com.jacopo.mygymtracker.data.backup.BackupFile
import com.jacopo.mygymtracker.data.backup.strongCsvToWorkouts
import com.jacopo.mygymtracker.data.backup.workoutsToCsv
import com.jacopo.mygymtracker.data.local.AppDatabase
import com.jacopo.mygymtracker.data.mapper.toBackup
import com.jacopo.mygymtracker.data.mapper.toDomain
import com.jacopo.mygymtracker.data.mapper.toEntity
import com.jacopo.mygymtracker.domain.model.WeightUnit
import com.jacopo.mygymtracker.domain.model.isSameExerciseName
import com.jacopo.mygymtracker.domain.model.normalizeExerciseName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.IOException
import java.time.ZoneId

enum class ImportResult { IMPORTED, INVALID_FILE, WORKOUT_IN_PROGRESS }

/**
 * Saves settings, catalog, routines, finished workouts and body weights to a JSON [BackupFile], and restores one.
 * Restoring replaces everything; a workout in progress blocks it, since the backup can't hold one.
 * Workouts exported from the Strong app are added to the history instead, see [importStrongCsv].
 * Either import ends by linking the exercises to the library, see [ExerciseRepository.linkLibrary].
 */
class BackupRepository(
    private val database: AppDatabase,
    private val exerciseRepository: ExerciseRepository,
    private val settingsRepository: SettingsRepository,
    private val contentResolver: ContentResolver,
) {
    private val exerciseDao = database.exerciseDao()
    private val routineDao = database.routineDao()
    private val workoutDao = database.workoutDao()
    private val bodyWeightDao = database.bodyWeightDao()

    /** Writes the backup to [uri], a new document the user created. Returns `false` if it can't be written. */
    suspend fun exportTo(uri: Uri): Boolean = write(uri) { exportJson() }

    /** Writes the finished workouts to [uri] as CSV, see [workoutsToCsv]. Returns `false` if it can't be written. */
    suspend fun exportCsvTo(uri: Uri): Boolean = write(uri) {
        workoutsToCsv(workoutDao.getFinishedWithExercises().map { it.toDomain() }, ZoneId.systemDefault())
    }

    /** Builds the [text] off the main thread too: a long history makes a big file. */
    private suspend fun write(uri: Uri, text: suspend () -> String): Boolean = withContext(Dispatchers.IO) {
        val content = text()
        try {
            contentResolver.openOutputStream(uri)?.writer()?.use { it.write(content) } != null
        } catch (e: IOException) {
            false
        }
    }

    /** Restores the backup at [uri], a document the user picked; see [importJson]. */
    suspend fun importFrom(uri: Uri): ImportResult = withContext(Dispatchers.IO) {
        read(uri)?.let { importJson(it) } ?: ImportResult.INVALID_FILE
    }

    /** Adds the workouts in the Strong export at [uri], a document the user picked; see [importStrongCsv]. */
    suspend fun importStrongCsvFrom(uri: Uri, unit: WeightUnit): ImportResult = withContext(Dispatchers.IO) {
        read(uri)?.let { importStrongCsv(it, unit, ZoneId.systemDefault()) } ?: ImportResult.INVALID_FILE
    }

    private fun read(uri: Uri): String? = try {
        contentResolver.openInputStream(uri)?.reader()?.use { it.readText() }
    } catch (e: IOException) {
        null
    }

    suspend fun exportJson(): String {
        val settings = settingsRepository.observeSettings().first()
        val backup = database.withTransaction {
            BackupFile(
                formatVersion = BackupFile.CURRENT_FORMAT_VERSION,
                settings = settings.toBackup(),
                exercises = exerciseDao.getAll().map { it.toDomain().toBackup() },
                routines = routineDao.getAllWithExercises().map { it.toDomain().toBackup() },
                workouts = workoutDao.getFinishedWithExercises().map { it.toDomain().toBackup() },
                bodyWeights = bodyWeightDao.getAll().map { it.toDomain().toBackup() },
            )
        }
        return json.encodeToString(backup)
    }

    /**
     * Replaces everything with the backup in [text]. The whole file is checked first,
     * and the database is swapped in one transaction, so a failure changes nothing.
     */
    suspend fun importJson(text: String): ImportResult {
        val backup = try {
            json.decodeFromString<BackupFile>(text).also { it.validate() }
        } catch (e: IllegalArgumentException) { // Includes SerializationException.
            return ImportResult.INVALID_FILE
        }
        val imported = database.withTransaction {
            if (workoutDao.hasActive()) return@withTransaction false
            workoutDao.deleteAll()
            routineDao.deleteAll()
            exerciseDao.deleteAll()
            bodyWeightDao.deleteAll()
            val exercises = backup.exercises.associate { saved ->
                val exercise = saved.toDomain()
                saved.name to exercise.copy(id = exerciseDao.insert(exercise.toEntity()).toInt())
            }
            val routineIds = backup.routines.associate { saved ->
                val routine = saved.toDomain(exercises)
                val routineId = routineDao.insert(routine.toEntity()).toInt()
                routineDao.writeExercises(routineId, routine.exercises, exerciseDao)
                saved.id to routineId
            }
            backup.workouts.forEach { saved ->
                val workout = saved.toDomain(exercises, routineIds)
                val sessionId = workoutDao.insertSession(workout.toEntity()).toInt()
                workoutDao.writeExercises(sessionId, workout.exercises, exerciseDao)
            }
            backup.bodyWeights.forEach { bodyWeightDao.upsert(it.toDomain().toEntity()) }
            true
        }
        if (!imported) return ImportResult.WORKOUT_IN_PROGRESS
        settingsRepository.replaceAll(backup.settings.toDomain())
        exerciseRepository.linkLibrary()
        return ImportResult.IMPORTED
    }

    /**
     * Adds the workouts in [text], a Strong CSV export (see [strongCsvToWorkouts]), to the history; nothing else
     * changes. Workouts whose start time is already there are skipped, so importing the same file twice adds nothing.
     * Exercises are matched to the catalog by name, and missing ones are added to it. Refused while a workout is in
     * progress, like [importJson], because new exercises couldn't be linked to the library until the next start.
     */
    suspend fun importStrongCsv(text: String, unit: WeightUnit, zone: ZoneId): ImportResult {
        val workouts = strongCsvToWorkouts(text, unit, zone)?.takeIf { it.isNotEmpty() }
            ?: return ImportResult.INVALID_FILE
        val imported = database.withTransaction {
            if (workoutDao.hasActive()) return@withTransaction false
            val existing = workoutDao.getStartTimes().toSet()
            workouts.filter { it.startedAt.toEpochMilli() !in existing }.forEach { workout ->
                val sessionId = workoutDao.insertSession(workout.toEntity()).toInt()
                workoutDao.writeExercises(sessionId, workout.exercises, exerciseDao)
            }
            true
        }
        if (!imported) return ImportResult.WORKOUT_IN_PROGRESS
        exerciseRepository.linkLibrary()
        return ImportResult.IMPORTED
    }

    private companion object {
        // Defaults are written too, so the file states every value instead of relying on the app's defaults.
        val json = Json {
            prettyPrint = true
            encodeDefaults = true
        }
    }
}

/**
 * Throws [IllegalArgumentException] for a newer format, blank or duplicate exercise names (as the app compares
 * them, see [isSameExerciseName]), duplicate library links, or unknown exercises.
 */
private fun BackupFile.validate() {
    require(formatVersion in 1..BackupFile.CURRENT_FORMAT_VERSION) { "Unsupported format $formatVersion" }
    val names = exercises.map { it.name }
    require(names.none { it.isBlank() }) { "Blank exercise name" }
    require(names.distinctBy { normalizeExerciseName(it).lowercase() }.size == names.size) { "Duplicate exercise names" }
    val libraryIds = exercises.mapNotNull { it.libraryId }
    require(libraryIds.distinct().size == libraryIds.size) { "Duplicate library links" }
    val referenced = (routines.flatMap { it.exercises } + workouts.flatMap { it.exercises }).map { it.exercise }
    require(names.containsAll(referenced)) { "Unknown exercise" }
}
