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
import com.jacopo.mygymtracker.domain.model.Category
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.ui.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExercisePickerViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val pullUp = libraryExercise("0652", "Pull-up", "Chin Bar Pull", category = Category.BACK)
    private val barbellBench = libraryExercise("0025", "Barbell Bench Press", category = Category.CHEST)
    private val library = ExerciseLibrary(listOf(pullUp, barbellBench))

    private lateinit var database: AppDatabase
    private val viewModels = ViewModelStore()

    @Before
    fun setUp() {
        database = createTestDatabase()
    }

    @After
    fun tearDown() {
        viewModels.clear()
        database.close()
    }

    @Test
    fun search_matchesYoursLikeTheLibraryAndHidesEntriesYouAlreadyHave() {
        val myPullUp = Exercise(id = 1, name = "Pull Up", category = Category.BACK, libraryId = pullUp.id)
        val bench = Exercise(id = 2, name = "Bench Press", category = Category.CHEST)
        fun search(query: String) = PickerList(catalog = listOf(myPullUp, bench), library = library, query = query)

        // Punctuation and spaces don't matter, and your pull-up hides the library's.
        assertEquals(listOf(myPullUp), search("pull-up").mine.map { it.exercise })
        assertEquals(emptyList<PickerItem>(), search("pull-up").libraryHits)
        // A linked exercise is found by its entry's alias too.
        assertEquals(listOf(myPullUp), search("chin bar").mine.map { it.exercise })
        assertEquals(pullUp, search("chin bar").mine.single().entry)
        assertEquals(listOf(bench), search("bench").mine.map { it.exercise })
        assertEquals(listOf(barbellBench), search("bench").libraryHits.map { it.entry })
        assertEquals(emptyList<PickerItem>(), search("").libraryHits)
    }

    @Test
    fun showsLibraryStills_whenALibraryHitOrALinkedExerciseOfYoursIsListed() {
        val myPullUp = Exercise(id = 1, name = "Pull Up", category = Category.BACK, libraryId = pullUp.id)
        val bench = Exercise(id = 2, name = "Bench Press", category = Category.CHEST)

        assertTrue(PickerList(catalog = listOf(myPullUp, bench), library = library).showsLibraryStills)
        assertFalse(PickerList(catalog = listOf(bench), library = library).showsLibraryStills)
        assertTrue(PickerList(catalog = listOf(bench), library = library, query = "bench").showsLibraryStills)
    }

    @Test
    fun confirm_addsLibraryPicksToYoursAndKeepsThePickingOrder() = runTest {
        val exercises = database.exerciseRepository(library)
        exercises.saveExercise(newExercise("Bench Press", Category.CHEST))
        val viewModel = loadedViewModel()
        viewModel.onQueryChange("pull up")
        viewModel.toggle(viewModel.uiState.first { it.list.query == "pull up" }.list.libraryHits.single())
        viewModel.onQueryChange("")
        viewModel.toggle(viewModel.uiState.first { it.list.query.isEmpty() }.list.mine.single())

        val picked = CompletableDeferred<List<Exercise>>()
        var calls = 0
        viewModel.confirm { calls++; picked.complete(it) }
        viewModel.confirm { calls++ } // A second tap on Done while the sheet hides.

        assertEquals(listOf("Pull-up", "Bench Press"), picked.await().map { it.name })
        assertTrue(picked.await().all { it.id != null })
        assertEquals(1, calls)
        val catalog = exercises.observeCatalog().first()
        assertEquals(pullUp.id, catalog.single { it.name == "Pull-up" }.libraryId)
        assertEquals(2, catalog.size)
    }

    @Test
    fun toggle_keepsTheSearchResults() = runTest {
        val viewModel = loadedViewModel()
        viewModel.onQueryChange("pull up")
        val list = viewModel.uiState.first { it.list.query == "pull up" }.list

        viewModel.toggle(list.libraryHits.single())

        assertSame(list, viewModel.uiState.first { it.selected.isNotEmpty() }.list)
    }

    private suspend fun loadedViewModel(): ExercisePickerViewModel {
        val factory = viewModelFactory {
            initializer { ExercisePickerViewModel(database.exerciseRepository(library)) }
        }
        val viewModel = ViewModelProvider.create(viewModels, factory)[ExercisePickerViewModel::class]
        viewModel.uiState.first { !it.isLoading && it.list.library != null }
        return viewModel
    }
}
