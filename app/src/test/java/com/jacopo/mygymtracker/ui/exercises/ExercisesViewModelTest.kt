package com.jacopo.mygymtracker.ui.exercises

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jacopo.mygymtracker.data.createTestDatabase
import com.jacopo.mygymtracker.data.exerciseRepository
import com.jacopo.mygymtracker.data.library.ExerciseLibrary
import com.jacopo.mygymtracker.data.libraryExercise
import com.jacopo.mygymtracker.data.local.AppDatabase
import com.jacopo.mygymtracker.data.newExercise
import com.jacopo.mygymtracker.data.repository.ExerciseRepository
import com.jacopo.mygymtracker.domain.model.Category
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.LibraryExercise
import com.jacopo.mygymtracker.domain.model.TrackingType
import com.jacopo.mygymtracker.ui.MainDispatcherRule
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

@RunWith(AndroidJUnit4::class)
class ExercisesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var database: AppDatabase
    private lateinit var exercises: ExerciseRepository
    private val viewModels = ViewModelStore()

    @Before
    fun setUp() {
        database = createTestDatabase()
        exercises = database.exerciseRepository()
    }

    @After
    fun tearDown() {
        viewModels.clear()
        database.close()
    }

    @Test
    fun saveExercise_reopensTheEditorWithARefusedName() = runTest {
        exercises.saveExercise(newExercise("Bench Press"))
        val viewModel = loadedViewModel()
        viewModel.openNewExercise()

        viewModel.saveExercise(" bench  press", Category.CHEST, TrackingType.WEIGHT_REPS, isBarbell = true)

        val dialog = viewModel.uiState.first { it.dialog != null }.dialog
        assertEquals(ExerciseDialog.Edit(exercise = null, name = "bench press", rejectedName = "bench press"), dialog)
    }

    @Test
    fun saveExercise_clearsTheSearchAfterCreatingAnExercise() = runTest {
        val viewModel = loadedViewModel()
        viewModel.onQueryChange("rdl")
        viewModel.openNewExercise(name = "Rdl")

        viewModel.saveExercise("Rdl", Category.LEGS, TrackingType.WEIGHT_REPS, isBarbell = true)

        val state = viewModel.uiState.first { it.query.isEmpty() }
        assertEquals(listOf("Rdl"), exercises.observeCatalog().first().map { it.name })
        assertNull(state.dialog)
    }

    @Test
    fun isNameTaken_ignoresCaseSpacesAndTheEditedExercise() {
        val bench = Exercise(id = 1, name = "Bench Press", category = Category.CHEST)
        val squat = Exercise(id = 2, name = "Front Squat", category = Category.LEGS)
        val state = ExercisesUiState(catalog = listOf(bench, squat), dialog = ExerciseDialog.Edit(bench))

        assertFalse(state.isNameTaken("bench press"))
        assertTrue(state.isNameTaken(" front  squat "))
        assertFalse(state.copy(dialog = null).isNameTaken("Front Squat"))
    }

    @Test
    fun visibleExercises_matchesAQueryWithExtraSpaces() {
        val bench = Exercise(id = 1, name = "Bench Press", category = Category.CHEST)

        assertEquals(listOf(bench), ExercisesUiState(catalog = listOf(bench), query = " bench   press").visibleExercises)
    }

    @Test
    fun createName_capitalisesEachWordAndKeepsTheRest() {
        fun createName(query: String) = ExercisesUiState(query = query).createName

        assertEquals("Rdl", createName("rdl"))
        assertEquals("RDL", createName("RDL"))
        assertEquals("Bulgarian Split Squat", createName("  bulgarian  split squat "))
    }

    @Test
    fun createName_isNullWhenBlankOrAlreadyInTheCatalog() {
        val bench = Exercise(id = 1, name = "Bench Press", category = Category.CHEST)

        assertNull(ExercisesUiState(catalog = listOf(bench), query = "  ").createName)
        // The filter hides Bench Press, but creating it again would still be a duplicate.
        assertNull(ExercisesUiState(catalog = listOf(bench), query = "BENCH press", categoryFilter = Category.LEGS).createName)
    }

    @Test
    fun createNameWithoutMatches_isSetOnlyWhenTheSearchMatchesNothing() {
        val bench = Exercise(id = 1, name = "Bench Press", category = Category.CHEST)
        fun createNameWithoutMatches(query: String) = ExercisesUiState(catalog = listOf(bench), query = query).createNameWithoutMatches

        assertEquals("Rdl", createNameWithoutMatches("rdl"))
        // "Bench" is not in the catalog, but it matches Bench Press, so the list is not empty.
        assertNull(createNameWithoutMatches("bench"))
        assertNull(createNameWithoutMatches(""))
    }

    private suspend fun loadedViewModel(): ExercisesViewModel {
        val factory = viewModelFactory { initializer { ExercisesViewModel(exercises) } }
        val viewModel = ViewModelProvider.create(viewModels, factory)[ExercisesViewModel::class]
        viewModel.uiState.first { !it.isLoading }
        return viewModel
    }
}
