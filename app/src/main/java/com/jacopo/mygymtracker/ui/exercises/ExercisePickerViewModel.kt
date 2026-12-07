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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A row of the exercise picker: an exercise of yours, or a library entry none of yours is linked to. */
sealed interface PickerItem {
    val key: String
    val name: String
    val category: Category

    /** For the thumbnail and the How-to sheet; `null` for an exercise of yours that isn't from the library. */
    val entry: LibraryExercise?

    data class Mine(val exercise: Exercise, override val entry: LibraryExercise?) : PickerItem {
        override val key: String get() = "mine-${exercise.id}"
        override val name: String get() = exercise.name
        override val category: Category get() = exercise.category
    }

    data class Library(override val entry: LibraryExercise) : PickerItem {
        override val key: String get() = "lib-${entry.id}"
        override val name: String get() = entry.name
        override val category: Category get() = entry.category
    }
}

/** @property selected the picked rows, in picking order. */
data class ExercisePickerUiState(
    val list: PickerList = PickerList(),
    val selected: List<PickerItem> = emptyList(),
    val isLoading: Boolean = true,
) {
    fun isSelected(item: PickerItem): Boolean = selected.any { it.key == item.key }
}

/** The rows [query] finds. Apart from [ExercisePickerUiState] so picking a row doesn't search again. */
data class PickerList(
    val catalog: List<Exercise> = emptyList(),
    val library: ExerciseLibrary? = null,
    val query: String = "",
) {
    private val search = ExerciseSearch(query, catalog, library)

    /** Your exercises matching the query; see [ExerciseSearch.mine]. */
    val mine: List<PickerItem.Mine> = search.mine.map { PickerItem.Mine(it, library?.entryOf(it)) }

    /** Library entries matching the query, minus those already in [mine]. Empty without a query. */
    val libraryHits: List<PickerItem.Library> = search.libraryOnly.map { PickerItem.Library(it) }

    /** Whether a row shows a library still, so the list owes Gym visual its credit. */
    val showsLibraryStills: Boolean = libraryHits.isNotEmpty() || mine.any { it.entry != null }
}

/** Picks exercises of yours and, by searching, from the library; a library pick joins yours on confirm. */
class ExercisePickerViewModel(private val exerciseRepository: ExerciseRepository) : ViewModel() {

    // Updated synchronously so the search field never lags behind typing.
    private val _uiState = MutableStateFlow(ExercisePickerUiState())
    val uiState: StateFlow<ExercisePickerUiState> = _uiState.asStateFlow()

    /** Set by [confirm] until [reset], so a second tap on Done while the sheet hides adds nothing twice. */
    private var isConfirming = false

    init {
        viewModelScope.launch {
            exerciseRepository.observeCatalogWithLibrary().collect { (catalog, library) ->
                _uiState.update { it.copy(list = it.list.copy(catalog = catalog, library = library), isLoading = false) }
            }
        }
    }

    fun onQueryChange(query: String) = _uiState.update { it.copy(list = it.list.copy(query = query)) }

    fun toggle(item: PickerItem) = _uiState.update { state ->
        val selected = state.selected.filterNot { it.key == item.key }
        state.copy(selected = if (state.isSelected(item)) selected else selected + item)
    }

    /** Hands the picks to [onPicked], in picking order, as exercises with ids: library picks are added to yours. */
    fun confirm(onPicked: (List<Exercise>) -> Unit) {
        if (isConfirming) return
        isConfirming = true
        val picks = _uiState.value.selected
        viewModelScope.launch {
            val exercises = picks.map { pick ->
                when (pick) {
                    is PickerItem.Mine -> pick.exercise
                    is PickerItem.Library -> exerciseRepository.materialise(pick.entry)
                }
            }
            onPicked(exercises)
        }
    }

    /** Forgets the query and the picks: the sheet starts afresh every time it opens. */
    fun reset() {
        isConfirming = false
        _uiState.update { it.copy(list = it.list.copy(query = ""), selected = emptyList()) }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { ExercisePickerViewModel(appContainer().exerciseRepository) }
        }
    }
}
