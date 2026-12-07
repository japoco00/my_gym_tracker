package com.jacopo.mygymtracker.di

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import com.jacopo.mygymtracker.MyApplication
import com.jacopo.mygymtracker.data.library.ExerciseLibrary
import com.jacopo.mygymtracker.data.local.AppDatabase
import com.jacopo.mygymtracker.data.repository.BackupRepository
import com.jacopo.mygymtracker.data.repository.BodyWeightRepository
import com.jacopo.mygymtracker.data.repository.ExerciseRepository
import com.jacopo.mygymtracker.data.repository.RoutineRepository
import com.jacopo.mygymtracker.data.repository.SettingsRepository
import com.jacopo.mygymtracker.data.repository.WorkoutRepository
import com.jacopo.mygymtracker.resttimer.RestTimerController
import com.jacopo.mygymtracker.resttimer.RestTimerNotifications
import com.jacopo.mygymtracker.resttimer.RestTimerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext

/**
 * Manual dependency container. Owns every app-scoped singleton.
 * Dependencies are created lazily on first access.
 */
class AppContainer(context: Context) {

    /** For work that must finish even if the screen that started it goes away. */
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val database: AppDatabase by lazy { AppDatabase.create(context) }

    private val library: ExerciseLibrary by lazy {
        ExerciseLibrary.parse(context.assets.open("exdb/library.json"))
    }

    /** The bundled exercise library, parsed off the main thread on first use. */
    suspend fun exerciseLibrary(): ExerciseLibrary = withContext(Dispatchers.IO) { library }

    val routineRepository: RoutineRepository by lazy {
        RoutineRepository(
            database = database,
            routineDao = database.routineDao(),
            exerciseDao = database.exerciseDao(),
        )
    }

    val exerciseRepository: ExerciseRepository by lazy {
        ExerciseRepository(database = database, exerciseDao = database.exerciseDao(), library = ::exerciseLibrary)
    }

    val workoutRepository: WorkoutRepository by lazy {
        WorkoutRepository(
            database = database,
            workoutDao = database.workoutDao(),
            exerciseDao = database.exerciseDao(),
        )
    }

    val bodyWeightRepository: BodyWeightRepository by lazy {
        BodyWeightRepository(database = database, bodyWeightDao = database.bodyWeightDao())
    }

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(
            PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") },
        )
    }

    val backupRepository: BackupRepository by lazy {
        BackupRepository(
            database = database,
            exerciseDao = database.exerciseDao(),
            routineDao = database.routineDao(),
            workoutDao = database.workoutDao(),
            bodyWeightDao = database.bodyWeightDao(),
            exerciseRepository = exerciseRepository,
            settingsRepository = settingsRepository,
            contentResolver = context.contentResolver,
        )
    }

    val restTimer: RestTimerController by lazy {
        RestTimerController(
            scope = applicationScope,
            onRestStarted = { RestTimerService.start(context) },
            onRestFinished = { RestTimerNotifications.notifyRestOver(context, it.nextSet) },
        )
    }
}

/**
 * Resolves the [AppContainer] from ViewModel [CreationExtras].
 * Use inside `viewModelFactory { initializer { ... } }`.
 */
fun CreationExtras.appContainer(): AppContainer =
    (checkNotNull(this[APPLICATION_KEY]) as MyApplication).container
