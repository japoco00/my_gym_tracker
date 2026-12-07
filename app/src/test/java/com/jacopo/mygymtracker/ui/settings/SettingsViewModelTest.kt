package com.jacopo.mygymtracker.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.data.InMemoryPreferencesDataStore
import com.jacopo.mygymtracker.data.createTestDatabase
import com.jacopo.mygymtracker.data.exerciseRepository
import com.jacopo.mygymtracker.data.local.AppDatabase
import com.jacopo.mygymtracker.data.newExercise
import com.jacopo.mygymtracker.data.repository.BackupRepository
import com.jacopo.mygymtracker.data.repository.RoutineRepository
import com.jacopo.mygymtracker.data.repository.SettingsRepository
import com.jacopo.mygymtracker.data.routineOf
import com.jacopo.mygymtracker.domain.model.PlannedSet
import com.jacopo.mygymtracker.domain.model.UserSettings
import com.jacopo.mygymtracker.domain.model.WeightUnit
import com.jacopo.mygymtracker.ui.MainDispatcherRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class SettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var database: AppDatabase
    private lateinit var settings: SettingsRepository
    private lateinit var backups: BackupRepository
    private val viewModels = ViewModelStore()

    @Before
    fun setUp() {
        database = createTestDatabase()
        settings = SettingsRepository(InMemoryPreferencesDataStore())
        backups = BackupRepository(
            database = database,
            exerciseDao = database.exerciseDao(),
            routineDao = database.routineDao(),
            workoutDao = database.workoutDao(),
            bodyWeightDao = database.bodyWeightDao(),
            settingsRepository = settings,
            contentResolver = ApplicationProvider.getApplicationContext<Context>().contentResolver,
        )
    }

    @After
    fun tearDown() {
        viewModels.clear()
        database.close()
    }

    @Test
    fun import_finishesAfterLeavingSettings() = runTest {
        val file = File.createTempFile("backup", ".json").apply { deleteOnExit() }
        file.writeText(backups.exportJson())
        val routines = RoutineRepository(database, database.routineDao(), database.exerciseDao())
        routines.saveRoutine(routineOf("Push", newExercise("Squat") to listOf(PlannedSet(reps = 5))))
        val viewModel = createViewModel(applicationScope = backgroundScope)

        viewModel.importBackup(Uri.fromFile(file))
        viewModels.clear()

        assertEquals(R.string.backup_imported, viewModel.backupMessage.first { it != null })
        assertEquals(emptyList<String>(), routines.observeRoutines().first().map { it.name })
    }

    @Test
    fun quickRestChanges_addUp_evenBeforeTheScreenReadsSettings() = runTest {
        val viewModel = createViewModel(applicationScope = backgroundScope)

        viewModel.changeRestSeconds(15)
        viewModel.changeRestSeconds(15)

        assertEquals(UserSettings.DEFAULT_REST_SECONDS + 30, settings.observeSettings().first().restSeconds)
    }

    @Test
    fun togglePlate_usesTheStoredUnit() = runTest {
        settings.update { it.copy(weightUnit = WeightUnit.LB) }
        val viewModel = createViewModel(applicationScope = backgroundScope)

        viewModel.togglePlate(45.0)

        val plates = settings.observeSettings().first().plates
        assertEquals(WeightUnit.LB.defaultPlates - 45.0, plates[WeightUnit.LB])
        assertEquals(WeightUnit.KG.defaultPlates, plates[WeightUnit.KG])
    }

    private fun createViewModel(applicationScope: CoroutineScope): SettingsViewModel {
        val factory = viewModelFactory {
            initializer {
                SettingsViewModel(
                    settingsRepository = settings,
                    backupRepository = backups,
                    exerciseRepository = database.exerciseRepository(),
                    applicationScope = applicationScope,
                )
            }
        }
        return ViewModelProvider.create(viewModels, factory)[SettingsViewModel::class]
    }
}
