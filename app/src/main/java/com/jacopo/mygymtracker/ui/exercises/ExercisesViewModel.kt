package com.jacopo.mygymtracker.ui.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jacopo.mygymtracker.data.library.ExerciseLibrary
import com.jacopo.mygymtracker.data.repository.ExerciseRepository
import com.jacopo.mygymtracker.di.appContainer
import com.jacopo.mygymtracker.domain.model.Category
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.LibraryExercise
import com.jacopo.mygymtracker.domain.model.TrackingType
import com.jacopo.mygymtracker.domain.model.isSameExerciseName
import com.jacopo.mygymtracker.domain.model.normalizeExerciseName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Dialog shown on top of the exercise list. */
sealed interface ExerciseDialog {
    /**
     * Editor for a new ([exercise] `null`) or existing exercise, its name field starting at [name].
     * [rejectedName] was refused as a duplicate.
     */
    data class Edit(
        val exercise: Exercise?,
        val name: String = exercise?.name.orEmpty(),
        val rejectedName: String? = null,
    ) : ExerciseDialog

    data class ConfirmDelete(val exercise: Exercise) : ExerciseDialog

    /** Explains why [exercise] cannot be deleted. */
    data class InUse(val exercise: Exercise) : ExerciseDialog
}

/** What tops your exercises, offering to create the query as an exercise. */
sealed interface ExercisesHeader {
    /** The search matches nothing, not even in the library: one card creates [name], as does Enter. */
    data class CreateCard(val name: String) : ExercisesHeader

    /**
     * Up to two connected rows: one opening the editor at [createName] (blank for a blank query, no row when null),
     * and one leading to the [libraryMatches] library entries that the search finds and that aren't yours.
     */
    data class Rows(val createName: String?, val libraryMatches: Int) : ExercisesHeader
}

data class ExercisesUiState(
    val list: ExerciseList = ExerciseList(),
    val dialog: ExerciseDialog? = null,
    val isLoading: Boolean = true,
) {
    /** Whether [name] belongs to another catalog exercise, or is the name the repository just refused. */
    fun isNameTaken(name: String): Boolean {
        val edit = dialog as? ExerciseDialog.Edit ?: return false
        return edit.rejectedName?.let { isSameExerciseName(it, name) } == true ||
            list.catalog.any { it.id != edit.exercise?.id && isSameExerciseName(it.name, name) }
    }
}

/**
 * What the list shows: [query] and [categoryFilter] over your exercises or, when [isLibraryShown], the library. Built
 * off the main thread, and only when one of these changes: opening a dialog reuses it.
 */
data class ExerciseList(
    val catalog: List<Exercise> = emptyList(),
    val library: ExerciseLibrary? = null,
    val query: String = "",
    val categoryFilter: Category? = null,
    val isLibraryShown: Boolean = false,
) {
    private val search = ExerciseSearch(query, catalog, library)

    /** Your exercises matching the query, see [ExerciseSearch.mine], in the filtered category. */
    val visibleExercises: List<Exercise> = search.mine.filter { isInFilter(it.category) }

    /** [visibleExercises] grouped by category, in [Category] order. */
    val visibleGroups: Map<Category, List<Exercise>> = visibleExercises.sortedBy { it.category }.groupBy { it.category }

    /** Whether one of [visibleExercises] shows its library entry's still, so the list owes Gym visual its credit. */
    val showsLibraryStills: Boolean = library != null && visibleExercises.any { library.entryOf(it) != null }

    /** How many library entries in the filtered category match the query and are not yours yet. */
    private val libraryOnlyMatchCount: Int = search.libraryOnly.count { isInFilter(it.category) }

    /**
     * The library list, in the filtered category: without a query all of it, by category then name; with one the
     * matches, the group of the best match first. Empty while your exercises are shown.
     */
    val libraryGroups: Map<Category, List<LibraryExercise>> = when {
        !isLibraryShown || library == null -> emptyList()
        search.isBlank -> library.entries.sortedWith(compareBy({ it.category }, { it.name }))
        else -> search.hits
    }.filter { isInFilter(it.category) }.groupBy { it.category }

    /** Categories that the shown list has, plus the filtered one so its chip can always be cleared. */
    val categories: List<Category> = run {
        val shown = if (isLibraryShown) library?.entries.orEmpty().map { it.category } else catalog.map { it.category }
        val present = shown.toHashSet()
        Category.entries.filter { it == categoryFilter || it in present }
    }

    /**
     * The query as a new exercise's name, each word capitalised (`rdl` → `Rdl`, `RDL` stays). Null when the query
     * is blank or the catalog already has that name, even in a category the filter hides.
     */
    val createName: String? = normalizeExerciseName(query)
        .split(' ')
        .joinToString(" ") { word -> word.replaceFirstChar { it.titlecase() } }
        .takeIf { name -> name.isNotEmpty() && catalog.none { isSameExerciseName(it.name, name) } }

    /** Over your exercises; the card when the search matches nothing at all, the rows otherwise. */
    val header: ExercisesHeader =
        if (createName != null && !isLibraryShown && visibleExercises.isEmpty() && libraryOnlyMatchCount == 0) {
            ExercisesHeader.CreateCard(createName)
        } else {
            ExercisesHeader.Rows(
                createName = createName ?: if (query.isBlank()) "" else null,
                libraryMatches = libraryOnlyMatchCount,
            )
        }

    private fun isInFilter(category: Category): Boolean = categoryFilter == null || category == categoryFilter
}

class ExercisesViewModel(private val exerciseRepository: ExerciseRepository) : ViewModel() {

    private val _query = MutableStateFlow("")

    /** The search field's text, apart from [uiState] so it never lags behind typing while the search runs. */
    val query: StateFlow<String> = _query.asStateFlow()

    private val categoryFilter = MutableStateFlow<Category?>(null)
    private val isLibraryShown = MutableStateFlow(false)
    private val dialog = MutableStateFlow<ExerciseDialog?>(null)

    private val list: Flow<ExerciseList> = combine(
        exerciseRepository.observeCatalogWithLibrary(),
        _query,
        categoryFilter,
        isLibraryShown,
    ) { (catalog, library), query, categoryFilter, isLibraryShown ->
        ExerciseList(catalog, library, query, categoryFilter, isLibraryShown)
    }.flowOn(Dispatchers.Default)

    val uiState: StateFlow<ExercisesUiState> = combine(list, dialog) { list, dialog ->
        ExercisesUiState(list = list, dialog = dialog, isLoading = false)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ExercisesUiState(),
    )

    fun onQueryChange(query: String) {
        _query.value = query
    }

    fun onCategoryFilterChange(category: Category?) {
        categoryFilter.value = category
    }

    /** Shows the library instead of your exercises, or back; the query and the filter stay. */
    fun onLibraryShownChange(isShown: Boolean) {
        isLibraryShown.value = isShown
    }

    /** Opens the editor for a new exercise, its name field prefilled with [name]. */
    fun openNewExercise(name: String = "") {
        dialog.value = ExerciseDialog.Edit(exercise = null, name = name)
    }

    fun openEditExercise(exercise: Exercise) {
        dialog.value = ExerciseDialog.Edit(exercise)
    }

    fun dismissDialog() {
        dialog.value = null
    }

    /**
     * Closes the editor at once, and re-opens it with [name] flagged if the repository refuses a duplicate. A new
     * exercise clears the search, so the list shows it.
     */
    fun saveExercise(name: String, category: Category, trackingType: TrackingType, isBarbell: Boolean) {
        val edit = dialog.value as? ExerciseDialog.Edit ?: return
        val exercise = edit.exercise?.copy(name = name, category = category, trackingType = trackingType, isBarbell = isBarbell)
            ?: Exercise(name = name, category = category, trackingType = trackingType, isBarbell = isBarbell)
        dialog.value = null
        viewModelScope.launch {
            if (exerciseRepository.saveExercise(exercise)) {
                if (edit.exercise == null) _query.value = ""
            } else {
                val refused = normalizeExerciseName(name)
                dialog.value = edit.copy(name = refused, rejectedName = refused)
            }
        }
    }

    /** Asks for confirmation, or explains why the exercise cannot be deleted. */
    fun requestDelete(exercise: Exercise) {
        val id = exercise.id ?: return
        viewModelScope.launch {
            val inUse = exerciseRepository.isInUse(id)
            dialog.value = if (inUse) ExerciseDialog.InUse(exercise) else ExerciseDialog.ConfirmDelete(exercise)
        }
    }

    fun confirmDelete(exercise: Exercise) {
        val id = exercise.id ?: return
        viewModelScope.launch {
            val deleted = exerciseRepository.deleteExercise(id)
            dialog.value = if (deleted) null else ExerciseDialog.InUse(exercise)
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { ExercisesViewModel(appContainer().exerciseRepository) }
        }
    }
}
