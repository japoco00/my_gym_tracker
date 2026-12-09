package com.jacopo.mygymtracker.ui.routines

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jacopo.mygymtracker.data.createTestDatabase
import com.jacopo.mygymtracker.data.local.AppDatabase
import com.jacopo.mygymtracker.data.newExercise
import com.jacopo.mygymtracker.data.repository.RoutineRepository
import com.jacopo.mygymtracker.data.repository.WorkoutRepository
import com.jacopo.mygymtracker.data.routineOf
import com.jacopo.mygymtracker.domain.model.PlannedSet
import com.jacopo.mygymtracker.domain.model.Routine
import com.jacopo.mygymtracker.ui.MainDispatcherRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoutinesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var database: AppDatabase
    private lateinit var routines: RoutineRepository
    private val viewModels = ViewModelStore()

    @Before
    fun setUp() {
        database = createTestDatabase()
        routines = RoutineRepository(database)
    }

    @After
    fun tearDown() {
        viewModels.clear()
        database.close()
    }

    @Test
    fun deleteRoutine_hidesItUntilUndone() = runTest {
        val push = savedRoutine("Push")
        val viewModel = loadedViewModel()

        viewModel.deleteRoutine(push.id!!)
        val hidden = viewModel.uiState.first { it.pendingDelete != null }
        assertEquals(emptyList<Routine>(), hidden.routines)

        viewModel.undoDelete(push.id!!)
        val restored = viewModel.uiState.first { it.pendingDelete == null }
        assertEquals(listOf(push.id), restored.routines.map { it.id })
        assertEquals(listOf(push.id), routines.observeRoutines().first().map { it.id })
    }

    @Test
    fun confirmDelete_deletesForReal() = runTest {
        val push = savedRoutine("Push")
        val viewModel = loadedViewModel()

        viewModel.deleteRoutine(push.id!!)
        viewModel.confirmDelete(push.id!!)

        routines.observeRoutines().first { it.isEmpty() }
        assertNull(viewModel.uiState.first { it.routines.isEmpty() }.pendingDelete)
    }

    @Test
    fun deletingAnother_commitsThePendingOne() = runTest {
        val push = savedRoutine("Push")
        val pull = savedRoutine("Pull")
        val viewModel = loadedViewModel()

        viewModel.deleteRoutine(push.id!!)
        viewModel.deleteRoutine(pull.id!!)
        // An undo for the first one comes too late: it's already gone.
        viewModel.undoDelete(push.id!!)

        assertEquals(listOf(pull.id), routines.observeRoutines().first { it.size == 1 }.map { it.id })
        viewModel.uiState.first { it.pendingDelete == pull && it.routines.isEmpty() }
    }

    @Test
    fun closingScreen_commitsThePendingDelete() = runTest {
        val push = savedRoutine("Push")
        loadedViewModel().deleteRoutine(push.id!!)

        viewModels.clear()

        routines.observeRoutines().first { it.isEmpty() }
    }

    @Test
    fun pendingDelete_survivesProcessDeath() = runTest {
        val push = savedRoutine("Push")
        val savedState = SavedStateHandle()
        // A store that's never cleared: process death skips onCleared, so the delete isn't committed.
        loadedViewModel(savedState, ViewModelStore()).deleteRoutine(push.id!!)

        val restoredState = SavedStateHandle(savedState.keys().associateWith { savedState.get<Any>(it) })
        val restored = loadedViewModel(restoredState).uiState.first { it.pendingDelete != null }

        assertEquals(push, restored.pendingDelete)
        assertEquals(emptyList<Routine>(), restored.routines)
    }

    @Test
    fun duplicateRoutine_savesACopyAndOpensItOnce() = runTest {
        val push = savedRoutine("Push")
        val viewModel = loadedViewModel()

        viewModel.duplicateRoutine(push, "Push (copy)")

        val copyId = checkNotNull(viewModel.duplicatedRoutineId.first { it != null })
        assertEquals(push.copy(id = copyId, name = "Push (copy)"), routines.getRoutine(copyId))
        viewModel.onDuplicateOpened()
        assertNull(viewModel.duplicatedRoutineId.value)
    }

    private suspend fun savedRoutine(name: String): Routine =
        routines.getRoutine(routines.saveRoutine(routineOf(name, newExercise("Squat") to listOf(PlannedSet(5, 100.0)))))!!

    private suspend fun TestScope.loadedViewModel(
        savedState: SavedStateHandle = SavedStateHandle(),
        store: ViewModelStore = viewModels,
    ): RoutinesViewModel {
        val factory = viewModelFactory {
            initializer {
                RoutinesViewModel(
                    routineRepository = routines,
                    workoutRepository = WorkoutRepository(database),
                    applicationScope = backgroundScope,
                    savedStateHandle = savedState,
                )
            }
        }
        val viewModel = ViewModelProvider.create(store, factory)[RoutinesViewModel::class]
        viewModel.uiState.first { !it.isLoading }
        return viewModel
    }
}
