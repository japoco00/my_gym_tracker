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
import org.junit.Assert.assertSame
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

        // Only a cleared query lists Rdl without it.
        val state = viewModel.uiState.first { it.list.catalog.isNotEmpty() && it.list.query.isEmpty() }
        assertEquals(listOf("Rdl"), state.list.catalog.map { it.name })
        assertEquals("", viewModel.query.value)
        assertNull(state.dialog)
    }

    @Test
    fun isNameTaken_ignoresCaseSpacesAndTheEditedExercise() {
        val bench = Exercise(id = 1, name = "Bench Press", category = Category.CHEST)
        val squat = Exercise(id = 2, name = "Front Squat", category = Category.LEGS)
        val state = ExercisesUiState(list = ExerciseList(catalog = listOf(bench, squat)), dialog = ExerciseDialog.Edit(bench))

        assertFalse(state.isNameTaken("bench press"))
        assertTrue(state.isNameTaken(" front  squat "))
        assertFalse(state.copy(dialog = null).isNameTaken("Front Squat"))
    }

    @Test
    fun visibleExercises_matchesAQueryWithExtraSpaces() {
        val bench = Exercise(id = 1, name = "Bench Press", category = Category.CHEST)

        assertEquals(listOf(bench), ExerciseList(catalog = listOf(bench), query = " bench   press").visibleExercises)
    }

    @Test
    fun createName_capitalisesEachWordAndKeepsTheRest() {
        fun createName(query: String) = ExerciseList(query = query).createName

        assertEquals("Rdl", createName("rdl"))
        assertEquals("RDL", createName("RDL"))
        assertEquals("Bulgarian Split Squat", createName("  bulgarian  split squat "))
    }

    @Test
    fun createName_isNullWhenBlankOrAlreadyInTheCatalog() {
        val bench = Exercise(id = 1, name = "Bench Press", category = Category.CHEST)

        assertNull(ExerciseList(catalog = listOf(bench), query = "  ").createName)
        // The filter hides Bench Press, but creating it again would still be a duplicate.
        assertNull(ExerciseList(catalog = listOf(bench), query = "BENCH press", categoryFilter = Category.LEGS).createName)
    }

    @Test
    fun header_isTheCreateCardOnlyWhenTheSearchMatchesNothing() {
        val bench = Exercise(id = 1, name = "Bench Press", category = Category.CHEST)
        fun header(query: String) = ExerciseList(catalog = listOf(bench), query = query).header

        assertEquals(ExercisesHeader.CreateCard("Rdl"), header("rdl"))
        // "Bench" is not in the catalog, but it matches Bench Press, so the list is not empty.
        assertEquals(ExercisesHeader.Rows(createName = "Bench", libraryMatches = 0), header("bench"))
        // A blank search offers a blank editor, an exact match nothing.
        assertEquals(ExercisesHeader.Rows(createName = "", libraryMatches = 0), header(""))
        assertEquals(ExercisesHeader.Rows(createName = null, libraryMatches = 0), header("bench press"))
    }

    @Test
    fun visibleExercises_ignorePunctuationAndMatchTheAliasesOfTheirLibraryEntry() {
        val pullUp = Exercise(id = 1, name = "Pull-Up", category = Category.BACK)
        val panca = Exercise(id = 2, name = "Panca Piana", category = Category.CHEST, libraryId = "bench")
        val library = ExerciseLibrary(listOf(libraryExercise("bench", "Barbell Bench Press", "Bench Press")))
        fun visible(query: String) =
            ExerciseList(catalog = listOf(pullUp, panca), library = library, query = query).visibleExercises

        assertEquals(listOf(pullUp), visible("pullup"))
        assertEquals(listOf(panca), visible("bench press"))
    }

    @Test
    fun header_leadsToTheLibraryEntriesThatAreNotYours() {
        val library = ExerciseLibrary(listOf(libraryExercise("rdl", "Romanian Deadlift", "RDL")))

        val state = ExerciseList(library = library, query = "rdl")

        assertEquals(ExercisesHeader.Rows(createName = "Rdl", libraryMatches = 1), state.header)
        // Once yours, the entry is no longer a library-only match.
        val mine = Exercise(id = 1, name = "Stacco Rumeno", category = Category.LEGS, libraryId = "rdl")
        assertEquals(ExercisesHeader.Rows(createName = "Rdl", libraryMatches = 0), state.copy(catalog = listOf(mine)).header)
    }

    @Test
    fun openingADialog_keepsTheSearchResults() = runTest {
        val viewModel = loadedViewModel()
        viewModel.onQueryChange("bench")
        val list = viewModel.uiState.first { it.list.query == "bench" }.list

        viewModel.openNewExercise()

        assertSame(list, viewModel.uiState.first { it.dialog != null }.list)
    }

    @Test
    fun libraryGroups_listTheWholeLibraryOrTheMatchesInTheFilteredCategory() {
        val squat = libraryExercise("squat", "Squat", category = Category.LEGS)
        val lunge = libraryExercise("lunge", "Lunge", category = Category.LEGS)
        val bench = libraryExercise("bench", "Bench Press", category = Category.CHEST)
        val legPress = libraryExercise("leg-press", "Leg Press", category = Category.LEGS)
        val library = ExerciseLibrary(listOf(squat, lunge, bench, legPress))
        val state = ExerciseList(library = library, isLibraryShown = true)

        // By category then name; with a query, the group of the best (shortest) match first.
        assertEquals(
            listOf(Category.CHEST to listOf(bench), Category.LEGS to listOf(legPress, lunge, squat)),
            state.libraryGroups.toList(),
        )
        assertEquals(
            listOf(Category.LEGS to listOf(legPress), Category.CHEST to listOf(bench)),
            state.copy(query = "press").libraryGroups.toList(),
        )
        assertEquals(
            mapOf(Category.LEGS to listOf(legPress)),
            state.copy(query = "press", categoryFilter = Category.LEGS).libraryGroups,
        )
        assertEquals(emptyMap<Category, List<LibraryExercise>>(), state.copy(isLibraryShown = false).libraryGroups)
    }

    @Test
    fun categories_areThoseOfTheShownList() {
        val bench = Exercise(id = 1, name = "Bench Press", category = Category.CHEST)
        val library = ExerciseLibrary(listOf(libraryExercise("wrist-curl", "Wrist Curl", category = Category.FOREARMS)))
        val state = ExerciseList(catalog = listOf(bench), library = library)

        assertEquals(listOf(Category.CHEST), state.categories)
        assertEquals(listOf(Category.FOREARMS), state.copy(isLibraryShown = true).categories)
    }

    @Test
    fun showsLibraryStills_onlyWhenAVisibleExerciseHasALibraryEntry() {
        val library = ExerciseLibrary(listOf(libraryExercise("bench", "Barbell Bench Press")))
        val panca = Exercise(id = 1, name = "Panca Piana", category = Category.CHEST, libraryId = "bench")
        val squat = Exercise(id = 2, name = "Squat", category = Category.LEGS)
        val state = ExerciseList(catalog = listOf(panca, squat), library = library)

        assertTrue(state.showsLibraryStills)
        assertFalse(state.copy(categoryFilter = Category.LEGS).showsLibraryStills)
        assertFalse(state.copy(library = null).showsLibraryStills)
    }

    private suspend fun loadedViewModel(): ExercisesViewModel {
        val factory = viewModelFactory {
            initializer { ExercisesViewModel(exercises) }
        }
        val viewModel = ViewModelProvider.create(viewModels, factory)[ExercisesViewModel::class]
        viewModel.uiState.first { !it.isLoading && it.list.library != null }
        return viewModel
    }
}
