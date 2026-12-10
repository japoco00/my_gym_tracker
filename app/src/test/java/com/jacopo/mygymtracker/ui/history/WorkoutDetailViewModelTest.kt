package com.jacopo.mygymtracker.ui.history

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
import com.jacopo.mygymtracker.data.withAllSetsCompleted
import com.jacopo.mygymtracker.domain.model.LoggedSet
import com.jacopo.mygymtracker.domain.model.PlannedSet
import com.jacopo.mygymtracker.domain.model.SetType
import com.jacopo.mygymtracker.ui.MainDispatcherRule
import com.jacopo.mygymtracker.ui.components.SetEdit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class WorkoutDetailViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var database: AppDatabase
    private lateinit var workouts: WorkoutRepository
    private val viewModels = ViewModelStore()

    @Before
    fun setUp() {
        database = createTestDatabase()
        workouts = WorkoutRepository(database)
    }

    @After
    fun tearDown() {
        viewModels.clear()
        database.close()
    }

    @Test
    fun saveEdits_storesChangesAndLeavesEditMode() = runTest {
        val sessionId = finishedWorkout()
        val viewModel = editingViewModel(sessionId)
        val squat = viewModel.uiState.value.edits!!.exercises.single()
        val firstSet = squat.sets.first().key
        viewModel.editSet(SetEdit.Reps(squat.key, firstSet, 7))
        viewModel.editSet(SetEdit.Type(squat.key, firstSet, SetType.FAILURE))
        viewModel.editSet(SetEdit.Rpe(squat.key, firstSet, 9.5))
        viewModel.editSet(SetEdit.Delete(squat.key, squat.sets.last().key))

        viewModel.saveEdits()

        val state = viewModel.uiState.first { !it.isEditing }
        val expected = listOf(LoggedSet(7, 100.0, isCompleted = true, type = SetType.FAILURE, rpe = 9.5))
        assertEquals(expected, state.workout!!.exercises.single().sets)
        assertEquals(expected, workouts.getWorkout(sessionId)!!.exercises.single().sets)
        assertEquals(90, workouts.getWorkout(sessionId)!!.exercises.single().restSeconds)
    }

    @Test
    fun cancelEditing_dropsChanges() = runTest {
        val sessionId = finishedWorkout()
        val viewModel = editingViewModel(sessionId)
        val before = viewModel.uiState.value.workout
        val squat = viewModel.uiState.value.edits!!.exercises.single()
        viewModel.editSet(SetEdit.Reps(squat.key, squat.sets.first().key, 7))

        viewModel.cancelEditing()

        assertFalse(viewModel.uiState.value.isEditing)
        assertEquals(before, viewModel.uiState.value.workout)
        assertEquals(before, workouts.getWorkout(sessionId))
    }

    @Test
    fun requestCancelEditing_asksOnlyWhenThereAreChanges() = runTest {
        val viewModel = editingViewModel(finishedWorkout())
        val squat = viewModel.uiState.value.edits!!.exercises.single()
        val firstSet = squat.sets.first().key

        viewModel.editSet(SetEdit.Reps(squat.key, firstSet, 7))
        viewModel.requestCancelEditing()
        assertEquals(WorkoutDetailOverlay.ConfirmDiscard, viewModel.uiState.value.overlay)
        assertTrue(viewModel.uiState.value.isEditing)

        viewModel.closeOverlay()
        viewModel.editSet(SetEdit.Reps(squat.key, firstSet, 5))
        viewModel.requestCancelEditing()
        assertNull(viewModel.uiState.value.overlay)
        assertFalse(viewModel.uiState.value.isEditing)
    }

    @Test
    fun saveEdits_storesNotesTrimmed_andBlankOnesAsNone() = runTest {
        val sessionId = finishedWorkout()
        val viewModel = editingViewModel(sessionId)
        val squat = viewModel.uiState.value.edits!!.exercises.single()

        viewModel.setNote("  Felt strong \n")
        viewModel.setExerciseNote(squat.key, "Belt on ")
        viewModel.saveEdits()
        viewModel.uiState.first { !it.isEditing }

        assertEquals("Felt strong", workouts.getWorkout(sessionId)!!.note)
        assertEquals("Belt on", workouts.getWorkout(sessionId)!!.exercises.single().note)

        viewModel.startEditing()
        viewModel.setNote(" ")
        viewModel.setExerciseNote(viewModel.uiState.value.edits!!.exercises.single().key, "")
        viewModel.saveEdits()
        viewModel.uiState.first { !it.isEditing }

        assertNull(workouts.getWorkout(sessionId)!!.note)
        assertNull(workouts.getWorkout(sessionId)!!.exercises.single().note)
    }

    @Test
    fun requestCancelEditing_asksWhenOnlyTheNoteChanged() = runTest {
        val viewModel = editingViewModel(finishedWorkout())

        viewModel.setNote("Felt strong")
        viewModel.requestCancelEditing()

        assertEquals(WorkoutDetailOverlay.ConfirmDiscard, viewModel.uiState.value.overlay)
    }

    @Test
    fun saveEdits_withoutSets_staysInEditMode() = runTest {
        val sessionId = finishedWorkout()
        val viewModel = editingViewModel(sessionId)
        val before = viewModel.uiState.value.workout
        val squat = viewModel.uiState.value.edits!!.exercises.single()
        squat.sets.forEach { viewModel.editSet(SetEdit.Delete(squat.key, it.key)) }

        viewModel.saveEdits()

        assertFalse(viewModel.uiState.value.canSave)
        assertTrue(viewModel.uiState.value.isEditing)
        assertEquals(before, workouts.getWorkout(sessionId))
    }

    @Test
    fun prSetIndexes_markTheSetThatBeatsEarlierWorkouts() = runTest {
        finishedWorkout(startedAt = Instant.EPOCH)
        val sessionId = finishedWorkout(startedAt = Instant.EPOCH.plusSeconds(86_400))
        val viewModel = editingViewModel(sessionId)
        assertEquals(listOf(null), viewModel.uiState.value.prSetIndexes)
        val squat = viewModel.uiState.value.edits!!.exercises.single()

        viewModel.editSet(SetEdit.Weight(squat.key, squat.sets.last().key, 105.0))
        viewModel.saveEdits()

        assertEquals(listOf(1), viewModel.uiState.first { !it.isEditing }.prSetIndexes)
    }

    @Test
    fun addExercises_appendsNewOnesAndSkipsDuplicates() = runTest {
        val sessionId = finishedWorkout()
        val viewModel = editingViewModel(sessionId)
        val squat = viewModel.uiState.value.edits!!.exercises.single().exercise
        val bench = database.exerciseRepository().let { repository ->
            repository.saveExercise(newExercise("Bench"))
            repository.observeCatalog().first().single { it.name == "Bench" }
        }

        viewModel.addExercises(listOf(squat, bench))

        val edited = viewModel.uiState.first { it.edits!!.exercises.size == 2 }.edits!!.exercises
        assertEquals(listOf("Squat", "Bench"), edited.map { it.exercise.name })
        assertEquals(1, edited.last().sets.size)
        assertNull(viewModel.uiState.value.overlay)
    }

    /** A finished workout with two completed squat sets of 5 x 100 kg and a 90 s rest. */
    private suspend fun finishedWorkout(startedAt: Instant = Instant.now()): Int {
        val routines = RoutineRepository(database)
        val routine = routineOf("Push", newExercise("Squat") to listOf(PlannedSet(5, 100.0), PlannedSet(5, 100.0)))
        val routineId = routines.saveRoutine(routine.copy(exercises = routine.exercises.map { it.copy(restSeconds = 90) }))
        val sessionId = workouts.startWorkout(routines.getRoutine(routineId)!!, startedAt)!!
        workouts.finishWorkout(workouts.getWorkout(sessionId)!!.withAllSetsCompleted(), startedAt.plusSeconds(3_600))
        return sessionId
    }

    /** A loaded detail screen, already in edit mode. */
    private suspend fun editingViewModel(sessionId: Int): WorkoutDetailViewModel {
        val factory = viewModelFactory {
            initializer {
                WorkoutDetailViewModel(
                    sessionId = sessionId,
                    workoutRepository = workouts,
                    settingsRepository = SettingsRepository(InMemoryPreferencesDataStore()),
                )
            }
        }
        val viewModel = ViewModelProvider.create(viewModels, factory)[WorkoutDetailViewModel::class]
        viewModel.uiState.first { it.workout != null }
        viewModel.startEditing()
        return viewModel
    }
}
