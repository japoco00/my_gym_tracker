package com.jacopo.mygymtracker.ui.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jacopo.mygymtracker.data.repository.ExerciseRepository
import com.jacopo.mygymtracker.di.appContainer
import com.jacopo.mygymtracker.domain.model.Category
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.TrackingType
import com.jacopo.mygymtracker.domain.model.isSameExerciseName
import com.jacopo.mygymtracker.domain.model.normalizeExerciseName
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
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

data class ExercisesUiState(
    val catalog: List<Exercise> = emptyList(),
    val query: String = "",
    val categoryFilter: Category? = null,
    val dialog: ExerciseDialog? = null,
    val isLoading: Boolean = true,
) {
    val visibleExercises: List<Exercise> = catalog.filter {
        (categoryFilter == null || it.category == categoryFilter) &&
            it.name.contains(normalizeExerciseName(query), ignoreCase = true)
    }

    /** [visibleExercises] grouped by category, in [Category] order. */
    val visibleGroups: Map<Category, List<Exercise>> = visibleExercises.sortedBy { it.category }.groupBy { it.category }

    /** Categories that have exercises, plus the filtered one so its chip can always be cleared. */
    val categories: List<Category> = Category.entries.filter { category ->
        category == categoryFilter || catalog.any { it.category == category }
    }

    /**
     * The query as a new exercise's name, each word capitalised (`rdl` → `Rdl`, `RDL` stays). Null when the query
     * is blank or the catalog already has that name, even in a category the filter hides.
     */
    val createName: String? = normalizeExerciseName(query)
        .split(' ')
        .joinToString(" ") { word -> word.replaceFirstChar { it.titlecase() } }
        .takeIf { name -> name.isNotEmpty() && catalog.none { isSameExerciseName(it.name, name) } }

    /** [createName] when the search matches nothing: the list becomes one big card that creates it, as does Enter. */
    val createNameWithoutMatches: String? = createName?.takeIf { visibleExercises.isEmpty() }

    /** Whether [name] belongs to another catalog exercise, or is the name the repository just refused. */
    fun isNameTaken(name: String): Boolean {
        val edit = dialog as? ExerciseDialog.Edit ?: return false
        return edit.rejectedName?.let { isSameExerciseName(it, name) } == true ||
            catalog.any { it.id != edit.exercise?.id && isSameExerciseName(it.name, name) }
    }
}

class ExercisesViewModel(
    private val exerciseRepository: ExerciseRepository,
) : ViewModel() {

    // Updated synchronously so the search field never lags behind typing.
    private val _uiState = MutableStateFlow(ExercisesUiState())
    val uiState: StateFlow<ExercisesUiState> = _uiState.asStateFlow()


    init {
        viewModelScope.launch {
            exerciseRepository.observeCatalog().collect { catalog ->
                _uiState.update { it.copy(catalog = catalog, isLoading = false) }
            }
        }
    }

    fun onQueryChange(query: String) = _uiState.update { it.copy(query = query) }

    fun onCategoryFilterChange(category: Category?) = _uiState.update { it.copy(categoryFilter = category) }

    /** Opens the editor for a new exercise, its name field prefilled with [name]. */
    fun openNewExercise(name: String = "") = showDialog(ExerciseDialog.Edit(exercise = null, name = name))

    fun openEditExercise(exercise: Exercise) = showDialog(ExerciseDialog.Edit(exercise))

    fun dismissDialog() = showDialog(null)

    /**
     * Closes the editor at once, and re-opens it with [name] flagged if the repository refuses a duplicate. A new
     * exercise clears the search, so the list shows it.
     */
    fun saveExercise(name: String, category: Category, trackingType: TrackingType, isBarbell: Boolean) {
        val edit = _uiState.value.dialog as? ExerciseDialog.Edit ?: return
        val exercise = edit.exercise?.copy(name = name, category = category, trackingType = trackingType, isBarbell = isBarbell)
            ?: Exercise(name = name, category = category, trackingType = trackingType, isBarbell = isBarbell)
        showDialog(null)
        viewModelScope.launch {
            if (exerciseRepository.saveExercise(exercise)) {
                if (edit.exercise == null) onQueryChange("")
            } else {
                val refused = normalizeExerciseName(name)
                showDialog(edit.copy(name = refused, rejectedName = refused))
            }
        }
    }

    /** Asks for confirmation, or explains why the exercise cannot be deleted. */
    fun requestDelete(exercise: Exercise) {
        val id = exercise.id ?: return
        viewModelScope.launch {
            val inUse = exerciseRepository.isInUse(id)
            showDialog(if (inUse) ExerciseDialog.InUse(exercise) else ExerciseDialog.ConfirmDelete(exercise))
        }
    }

    fun confirmDelete(exercise: Exercise) {
        val id = exercise.id ?: return
        viewModelScope.launch {
            val deleted = exerciseRepository.deleteExercise(id)
            showDialog(if (deleted) null else ExerciseDialog.InUse(exercise))
        }
    }

    private fun showDialog(dialog: ExerciseDialog?) = _uiState.update { it.copy(dialog = dialog) }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                ExercisesViewModel(exerciseRepository = appContainer().exerciseRepository)
            }
        }
    }
}
