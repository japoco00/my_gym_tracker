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
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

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
        routines = RoutineRepository(database)
        workouts = WorkoutRepository(database)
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

    @Test
    fun workoutsByDay_groupsByTheDayTheyStartedOn_newestFirst() = runTest {
        val morning = finishedWorkout(day = 0)
        val evening = finishedWorkout(day = 0, hour = 20)
        val nextDay = finishedWorkout(day = 1)

        val state = loadedViewModel().uiState.value

        assertEquals(
            mapOf(LocalDate.ofEpochDay(0) to listOf(evening, morning), LocalDate.ofEpochDay(1) to listOf(nextDay)),
            state.workoutsByDay.mapValues { (_, workouts) -> workouts.map { it.id } },
        )
        assertEquals(YearMonth.of(1970, 1), state.firstWorkoutMonth)
    }

    /** A finished workout with one completed squat set, started [day] days and [hour] hours after the epoch. */
    private suspend fun finishedWorkout(day: Long, hour: Long = 0): Int {
        val routineId = routines.saveRoutine(routineOf("Push", newExercise("Squat") to listOf(PlannedSet(5, 100.0))))
        val startedAt = Instant.EPOCH + Duration.ofDays(day) + Duration.ofHours(hour)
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
                    bodyWeightRepository = BodyWeightRepository(database),
                    clock = Clock.systemUTC(),
                )
            }
        }
        val viewModel = ViewModelProvider.create(viewModels, factory)[HistoryViewModel::class]
        viewModel.uiState.first { !it.isLoading }
        return viewModel
    }
}
