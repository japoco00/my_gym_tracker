package com.jacopo.mygymtracker.ui.routines

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jacopo.mygymtracker.data.InMemoryPreferencesDataStore
import com.jacopo.mygymtracker.data.createTestDatabase
import com.jacopo.mygymtracker.data.exerciseRepository
import com.jacopo.mygymtracker.data.local.AppDatabase
import com.jacopo.mygymtracker.data.repository.ExerciseRepository
import com.jacopo.mygymtracker.data.repository.RoutineRepository
import com.jacopo.mygymtracker.data.repository.SettingsRepository
import com.jacopo.mygymtracker.domain.model.Category
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.Routine
import com.jacopo.mygymtracker.domain.model.SetType
import com.jacopo.mygymtracker.domain.model.TrackingType
import com.jacopo.mygymtracker.ui.MainDispatcherRule
import com.jacopo.mygymtracker.ui.components.ExerciseUiState
import com.jacopo.mygymtracker.ui.components.SetEdit
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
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

@RunWith(AndroidJUnit4::class)
class RoutineDetailViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var database: AppDatabase
    private lateinit var routines: RoutineRepository
    private lateinit var exercises: ExerciseRepository
    private val viewModels = ViewModelStore()

    /** Each ViewModel's `viewModelScope` job, so [tearDown] can wait for saves that outlive cancelling it. */
    private val viewModelJobs = mutableListOf<Job>()

    @Before
    fun setUp() {
        database = createTestDatabase()
        routines = RoutineRepository(database)
        exercises = database.exerciseRepository()
    }

    @After
    fun tearDown() {
        viewModels.clear()
        // A save already running is NonCancellable on purpose. Closing the database under its
        // transaction breaks it, and the error fails whichever test runs next.
        runBlocking { viewModelJobs.joinAll() }
        database.close()
    }

    @Test
    fun edits_areSavedAutomatically() = runTest {
        val viewModel = loadedViewModel()
        viewModel.updateRoutineName("Legs")
        awaitRoutines { it.isNotEmpty() }
        viewModel.openNewExerciseSheet()

        viewModel.addNewExercise(" Pistol Squat ", Category.LEGS, TrackingType.REPS, isBarbell = false)

        // single(): the second save updates the routine inserted by the first.
        val saved = awaitRoutines { routines -> routines.any { it.exercises.isNotEmpty() } }.single()
        assertNull(viewModel.uiState.value.overlay)
        val exercise = saved.exercises.single()
        assertEquals("Legs", saved.name)
        assertEquals("Pistol Squat", exercise.exercise.name)
        assertEquals(TrackingType.REPS, exercise.exercise.trackingType)
        assertEquals(3, exercise.sets.size)
        val catalog = exercises.observeCatalog().first()
        assertEquals(listOf("Pistol Squat"), catalog.map { it.name })

        // Picking it again from the catalog doesn't add it twice, however it's spelled.
        viewModel.addCatalogExercises(catalog)
        viewModel.addCatalogExercises(listOf(Exercise(id = 99, name = "PISTOL  squat", category = Category.LEGS)))
        assertEquals(1, viewModel.uiState.value.exercises.size)
    }

    @Test
    fun closingScreen_savesPendingEdits() = runTest {
        val viewModel = loadedViewModel()
        viewModel.updateRoutineName("Legs")

        // Before the save delay is over, so only onCleared can save the edit.
        viewModels.clear()

        assertEquals("Legs", awaitRoutines { it.isNotEmpty() }.single().name)
    }

    @Test
    fun newRoutine_clearedBackToBlank_isDeleted() = runTest {
        val viewModel = loadedViewModel()
        viewModel.updateRoutineName("Legs")
        awaitRoutines { it.isNotEmpty() }

        viewModel.updateRoutineName(" ")

        awaitRoutines { it.isEmpty() }
    }

    @Test
    fun delete_deletesTheSavedRoutine() = runTest {
        val viewModel = loadedViewModel()
        viewModel.updateRoutineName("Legs")
        awaitRoutines { it.isNotEmpty() }

        viewModel.delete()

        assertNull(viewModel.uiState.first { it.isDeleted }.id)
        awaitRoutines { it.isEmpty() }
    }

    @Test
    fun undoableDelete_keepsTheRoutineAsEditedForTheList() = runTest {
        val viewModel = loadedViewModel(undoableDelete = true)
        viewModel.updateRoutineName("Legs")
        viewModel.addNewExercise("Squat", Category.LEGS, TrackingType.WEIGHT_REPS, isBarbell = true)

        // Before the save delay is over, so only the delete can save the edits.
        viewModel.delete()

        val id = viewModel.uiState.first { it.isDeleted }.id!!
        val saved = awaitRoutines { it.isNotEmpty() }.single { it.id == id }
        assertEquals("Legs", saved.name)
        assertEquals(listOf("Squat"), saved.exercises.map { it.exercise.name })

        // Once the list deletes it, the editor doesn't write to it anymore.
        routines.deleteRoutine(id)
        viewModel.updateRoutineName("Pull")
        viewModels.clear()
        backgroundScope.coroutineContext.job.children.toList().joinAll()
        assertEquals(emptyList<Routine>(), routines.observeRoutines().first())
    }

    @Test
    fun setRest_isSavedPerExerciseAndClearsBackToDefault() = runTest {
        val viewModel = loadedViewModel()
        viewModel.addNewExercise("Squat", Category.LEGS, TrackingType.WEIGHT_REPS, isBarbell = true)
        val squat = viewModel.uiState.value.exercises.single()

        viewModel.setRest(squat.key, 180)
        val saved = awaitRoutines { routines -> routines.any { routine -> routine.exercises.any { it.restSeconds != null } } }
        assertEquals(180, saved.single().exercises.single().restSeconds)
        assertTrue(saved.single().exercises.single().exercise.isBarbell)

        viewModel.setRest(squat.key, null)
        awaitRoutines { it.single().exercises.single().restSeconds == null }
    }

    @Test
    fun setType_isSaved() = runTest {
        val viewModel = loadedViewModel()
        viewModel.addNewExercise("Squat", Category.LEGS, TrackingType.WEIGHT_REPS, isBarbell = true)
        val squat = viewModel.uiState.value.exercises.single()

        viewModel.editSet(SetEdit.Type(squat.key, squat.sets.first().key, SetType.WARM_UP))

        val saved = awaitRoutines { routines -> routines.any { routine -> routine.exercises.any { it.sets.first().type == SetType.WARM_UP } } }
        assertEquals(listOf(SetType.WARM_UP, SetType.NORMAL, SetType.NORMAL), saved.single().exercises.single().sets.map { it.type })
    }

    @Test
    fun moveExercise_savesTheNewOrder() = runTest {
        val viewModel = loadedViewModel()
        viewModel.addNewExercise("Squat", Category.LEGS, TrackingType.WEIGHT_REPS, isBarbell = true)
        viewModel.addNewExercise("Bench Press", Category.CHEST, TrackingType.WEIGHT_REPS, isBarbell = true)
        val (squat, bench) = viewModel.uiState.value.exercises

        viewModel.moveExercise(bench.key, squat.key)

        val order = listOf("Bench Press", "Squat")
        assertEquals(order, viewModel.uiState.value.exercises.map { it.exercise.name })
        awaitRoutines { routines -> routines.singleOrNull()?.exercises?.map { it.exercise.name } == order }
    }

    @Test
    fun isNameTaken_ignoresCaseAndSpacesAcrossTheCatalogAndNewExercises() {
        val state = RoutineDetailUiState(
            catalogExercises = listOf(Exercise(id = 1, name = "Bench Press", category = Category.CHEST)),
            exercises = listOf(ExerciseUiState(exercise = Exercise(name = "Pistol Squat", category = Category.LEGS))),
        )

        assertTrue(state.isNameTaken(" bench  press"))
        assertTrue(state.isNameTaken("PISTOL SQUAT"))
        assertFalse(state.isNameTaken("Squat"))
    }

    private suspend fun TestScope.loadedViewModel(undoableDelete: Boolean = false): RoutineDetailViewModel {
        val factory = viewModelFactory {
            initializer {
                RoutineDetailViewModel(
                    routineId = null,
                    undoableDelete = undoableDelete,
                    untitledName = "Untitled",
                    routineRepository = routines,
                    exerciseRepository = exercises,
                    settingsRepository = SettingsRepository(InMemoryPreferencesDataStore()),
                    applicationScope = backgroundScope,
                ).also { viewModel -> viewModelJobs += viewModel.viewModelScope.coroutineContext.job }
            }
        }
        val viewModel = ViewModelProvider.create(viewModels, factory)[RoutineDetailViewModel::class]
        viewModel.uiState.first { !it.isLoading }
        return viewModel
    }

    /** Room writes on its own threads, so wait for the database to show the expected routines. */
    private suspend fun awaitRoutines(predicate: (List<Routine>) -> Boolean): List<Routine> =
        routines.observeRoutines().first(predicate)
}
