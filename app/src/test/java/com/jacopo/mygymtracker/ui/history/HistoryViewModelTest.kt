package com.jacopo.mygymtracker.ui.history

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jacopo.mygymtracker.data.InMemoryPreferencesDataStore
import com.jacopo.mygymtracker.data.createTestDatabase
import com.jacopo.mygymtracker.data.local.AppDatabase
import com.jacopo.mygymtracker.data.newExercise
import com.jacopo.mygymtracker.data.repository.BodyWeightRepository
import com.jacopo.mygymtracker.data.repository.RoutineRepository
import com.jacopo.mygymtracker.data.repository.SettingsRepository
import com.jacopo.mygymtracker.data.repository.WorkoutRepository
import com.jacopo.mygymtracker.data.routineOf
import com.jacopo.mygymtracker.data.withAllSetsCompleted
import com.jacopo.mygymtracker.domain.model.PlannedSet
import com.jacopo.mygymtracker.ui.MainDispatcherRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Duration
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class HistoryViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var database: AppDatabase
    private lateinit var routines: RoutineRepository
    private lateinit var workouts: WorkoutRepository
    private val viewModels = ViewModelStore()

    @Before
    fun setUp() {
        database = createTestDatabase()
        routines = RoutineRepository(database, database.routineDao(), database.exerciseDao())
        workouts = WorkoutRepository(database, database.workoutDao(), database.exerciseDao())
    }

    @After
    fun tearDown() {
        viewModels.clear()
        database.close()
    }

    @Test
    fun deleteWorkouts_removesSelectedAndClearsSelection() = runTest {
        val first = finishedWorkout(day = 0)
        val second = finishedWorkout(day = 1)
        val kept = finishedWorkout(day = 2)
        val viewModel = loadedViewModel()
        viewModel.toggleSelection(first)
        viewModel.toggleSelection(second)
        viewModel.toggleSelection(second)
        viewModel.toggleSelection(second)
        viewModel.uiState.first { it.selectedEntries == setOf(first, second) }

        viewModel.deleteWorkouts()

        val state = viewModel.uiState.first { it.workoutCount == 1 }
        assertEquals(listOf(kept), state.weeks.flatMap { it.workouts }.map { it.id })
        assertFalse(state.isSelecting)
    }

    @Test
    fun selection_dropsWorkoutsDeletedElsewhere() = runTest {
        val deleted = finishedWorkout(day = 0)
        val kept = finishedWorkout(day = 1)
        val viewModel = loadedViewModel()
        viewModel.toggleSelection(deleted)
        viewModel.toggleSelection(kept)
        viewModel.uiState.first { it.selectedEntries.size == 2 }

        workouts.deleteWorkout(deleted)

        assertEquals(setOf(kept), viewModel.uiState.first { it.workoutCount == 1 }.selectedEntries)
    }

    /** A finished workout with one completed squat set, started [day] days after the epoch. */
    private suspend fun finishedWorkout(day: Long): Int {
        val routineId = routines.saveRoutine(routineOf("Push", newExercise("Squat") to listOf(PlannedSet(5, 100.0))))
        val startedAt = Instant.EPOCH + Duration.ofDays(day)
        val sessionId = workouts.startWorkout(routines.getRoutine(routineId)!!, startedAt)!!
        workouts.finishWorkout(workouts.getWorkout(sessionId)!!.withAllSetsCompleted(), startedAt.plusSeconds(3_600))
        return sessionId
    }

    private suspend fun loadedViewModel(): HistoryViewModel {
        val factory = viewModelFactory {
            initializer {
                HistoryViewModel(
                    workoutRepository = workouts,
                    settingsRepository = SettingsRepository(InMemoryPreferencesDataStore()),
                    bodyWeightRepository = BodyWeightRepository(database, database.bodyWeightDao()),
                )
            }
        }
        val viewModel = ViewModelProvider.create(viewModels, factory)[HistoryViewModel::class]
        viewModel.uiState.first { !it.isLoading }
        return viewModel
    }
}
