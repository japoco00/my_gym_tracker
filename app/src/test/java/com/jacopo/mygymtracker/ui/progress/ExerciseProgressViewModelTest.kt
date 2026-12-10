package com.jacopo.mygymtracker.ui.progress

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jacopo.mygymtracker.data.InMemoryPreferencesDataStore
import com.jacopo.mygymtracker.data.createTestDatabase
import com.jacopo.mygymtracker.data.exerciseRepository
import com.jacopo.mygymtracker.data.local.AppDatabase
import com.jacopo.mygymtracker.data.newExercise
import com.jacopo.mygymtracker.data.repository.RoutineRepository
import com.jacopo.mygymtracker.data.repository.SettingsRepository
import com.jacopo.mygymtracker.data.repository.WorkoutRepository
import com.jacopo.mygymtracker.data.routineOf
import com.jacopo.mygymtracker.domain.model.PlannedSet
import com.jacopo.mygymtracker.domain.model.Routine
import com.jacopo.mygymtracker.domain.progress.ProgressMetric
import com.jacopo.mygymtracker.domain.progress.RepMax
import com.jacopo.mygymtracker.ui.MainDispatcherRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Duration
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class ExerciseProgressViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var database: AppDatabase
    private lateinit var routines: RoutineRepository
    private lateinit var workouts: WorkoutRepository
    private val viewModels = ViewModelStore()
    private val start = Instant.parse("2025-10-01T18:00:00Z")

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
    fun sessions_areOldestFirstWithTheRecordOnTheBest() = runTest {
        val legs = savedRoutine()
        finishWorkout(legs, at = start, weightKg = 100.0)
        finishWorkout(legs, at = start + Duration.ofDays(2), weightKg = 110.0)

        val state = loadedViewModel(legs.squatId()).uiState.first { it.sessions.size == 2 }

        assertEquals("Squat", state.exerciseName)
        assertEquals(ProgressMetric.ESTIMATED_ONE_REP_MAX, state.metric)
        assertEquals(listOf(100.0, 110.0), state.sessions.map { it.heaviestKg })
        assertEquals(state.sessions.last(), state.record)
    }

    @Test
    fun recordsAndRepMaxes_pointAtTheWorkoutThatSetThem() = runTest {
        val legs = savedRoutine()
        finishWorkout(legs, at = start, weightKg = 100.0)
        finishWorkout(legs, at = start + Duration.ofDays(2), weightKg = 90.0)

        val state = loadedViewModel(legs.squatId()).uiState.first { it.sessions.size == 2 }

        val first = state.sessions.first().sessionId
        assertEquals(state.metrics.associateWith { first }, state.records.mapValues { it.value.sessionId })
        assertEquals((1..5).map { RepMax(it, 100.0, first, start) }, state.repMaxes)
    }

    @Test
    fun selectMetric_onlyTakesTheExercisesOwnMetrics() = runTest {
        val legs = savedRoutine()
        val viewModel = loadedViewModel(legs.squatId())

        viewModel.selectMetric(ProgressMetric.HEAVIEST_WEIGHT)
        viewModel.uiState.first { it.metric == ProgressMetric.HEAVIEST_WEIGHT }

        // Duration metrics don't apply to weight × reps: back to its default.
        viewModel.selectMetric(ProgressMetric.LONGEST_SET)
        viewModel.uiState.first { it.metric == ProgressMetric.ESTIMATED_ONE_REP_MAX }
    }

    private fun Routine.squatId(): Int = exercises.single().exercise.id!!

    private suspend fun loadedViewModel(exerciseId: Int): ExerciseProgressViewModel {
        val factory = viewModelFactory {
            initializer {
                ExerciseProgressViewModel(
                    exerciseId = exerciseId,
                    exerciseRepository = database.exerciseRepository(),
                    workoutRepository = workouts,
                    settingsRepository = SettingsRepository(InMemoryPreferencesDataStore()),
                )
            }
        }
        val viewModel = ViewModelProvider.create(viewModels, factory)[ExerciseProgressViewModel::class]
        viewModel.uiState.first { !it.isLoading }
        return viewModel
    }

    private suspend fun savedRoutine(): Routine =
        routines.getRoutine(routines.saveRoutine(routineOf("Legs", newExercise("Squat") to listOf(PlannedSet(5, 100.0)))))!!

    private suspend fun finishWorkout(routine: Routine, at: Instant, weightKg: Double) {
        val draft = workouts.getWorkout(workouts.startWorkout(routine, now = at)!!)!!
        val exercise = draft.exercises.single()
        val done = exercise.copy(sets = exercise.sets.map { it.copy(weightKg = weightKg, isCompleted = true) })
        workouts.finishWorkout(draft.copy(exercises = listOf(done)), now = at + Duration.ofHours(1))
    }
}
