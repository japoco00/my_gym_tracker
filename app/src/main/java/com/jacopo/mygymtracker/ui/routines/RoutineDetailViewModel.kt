package com.jacopo.mygymtracker.ui.routines

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jacopo.mygymtracker.data.repository.ExerciseRepository
import com.jacopo.mygymtracker.data.repository.RoutineRepository
import com.jacopo.mygymtracker.data.repository.SettingsRepository
import com.jacopo.mygymtracker.di.appContainer
import com.jacopo.mygymtracker.domain.model.Category
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.TrackingType
import com.jacopo.mygymtracker.domain.model.isSameExerciseName
import com.jacopo.mygymtracker.domain.model.normalizeExerciseName
import com.jacopo.mygymtracker.ui.components.ExerciseUiState
import com.jacopo.mygymtracker.ui.components.SetEdit
import com.jacopo.mygymtracker.ui.components.apply
import com.jacopo.mygymtracker.ui.components.linkSuperset
import com.jacopo.mygymtracker.ui.components.move
import com.jacopo.mygymtracker.ui.components.removeExercise
import com.jacopo.mygymtracker.ui.components.unlinkSuperset
import com.jacopo.mygymtracker.ui.components.updateExercise
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val SAVE_DELAY_MS = 500L

/**
 * Edits are saved shortly after they happen, so leaving the screen needs no Save button
 * and keeps predictive back working.
 *
 * @param untitledName the localized name for a routine left without one.
 * @param undoableDelete opened from the routines list, which can delete the routine behind an undo
 * snackbar, so [delete] keeps it for the list instead of deleting it.
 */
class RoutineDetailViewModel(
    private val routineId: Int?,
    private val undoableDelete: Boolean,
    private val untitledName: String,
    private val routineRepository: RoutineRepository,
    private val exerciseRepository: ExerciseRepository,
    private val settingsRepository: SettingsRepository,
    private val applicationScope: CoroutineScope,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RoutineDetailUiState())
    val uiState: StateFlow<RoutineDetailUiState> = _uiState.asStateFlow()

    private val saveLock = Mutex()
    private var saveJob: Job? = null
    private var hasUnsavedEdits = false

    init {
        loadInitialRoutine()
        observeExerciseCatalog()
        observeSettings()
    }

    private fun loadInitialRoutine() {
        viewModelScope.launch {
            val routine = routineId?.let { routineRepository.getRoutine(it) }
            _uiState.update { state ->
                routine?.let(state::withRoutine) ?: state.copy(isLoading = false)
            }
        }
    }

    private fun observeSettings() {
        viewModelScope.launch {
            settingsRepository.observeSettings().collect { settings ->
                _uiState.update {
                    it.copy(
                        weightUnit = settings.weightUnit,
                        defaultRestSeconds = settings.restSeconds,
                        barbell = settings.currentBarbell,
                    )
                }
            }
        }
    }

    private fun observeExerciseCatalog() {
        viewModelScope.launch {
            exerciseRepository.observeCatalog().collect { catalog ->
                _uiState.update { it.copy(catalogExercises = catalog) }
            }
        }
    }

    fun updateRoutineName(name: String) {
        editRoutine { it.copy(name = name) }
    }

    fun updateRoutineNote(note: String) {
        editRoutine { it.copy(note = note.ifBlank { null }) }
    }

    fun openAddExercisesSheet() {
        showOverlay(RoutineDetailOverlay.AddExercises)
    }

    fun openNewExerciseSheet() {
        showOverlay(RoutineDetailOverlay.NewExercise)
    }

    fun closeOverlay() {
        _uiState.update { it.copy(overlay = null) }
    }

    private fun showOverlay(overlay: RoutineDetailOverlay) {
        _uiState.update { it.copy(overlay = overlay) }
    }

    /** Adds an exercise that isn't in the catalog yet; saving the routine adds it there. */
    fun addNewExercise(name: String, category: Category, trackingType: TrackingType, isBarbell: Boolean) {
        val exercise = Exercise(
            name = normalizeExerciseName(name),
            category = category,
            trackingType = trackingType,
            isBarbell = isBarbell,
        )
        editRoutine { state ->
            state.copy(exercises = state.exercises + exercise.toUiState(), overlay = null)
        }
    }

    fun addCatalogExercises(selected: List<Exercise>) {
        editRoutine { state ->
            // By name: an exercise typed here has no id, but autosave already put it in the catalog.
            val toAdd = selected
                .filter { picked -> state.exercises.none { isSameExerciseName(it.exercise.name, picked.name) } }
                .map { it.toUiState() }
            state.copy(exercises = state.exercises + toAdd, overlay = null)
        }
    }

    fun removeExercise(exerciseKey: String) {
        editRoutine { state -> state.copy(exercises = state.exercises.removeExercise(exerciseKey)) }
    }

    fun openSupersetPicker(exerciseKey: String) {
        showOverlay(RoutineDetailOverlay.PickSuperset(exerciseKey))
    }

    /** Pairs an exercise with another in a superset, done by alternating their sets. */
    fun linkSuperset(exerciseKey: String, withKey: String) {
        editRoutine { state -> state.copy(exercises = state.exercises.linkSuperset(exerciseKey, withKey), overlay = null) }
    }

    fun unlinkSuperset(exerciseKey: String) {
        editRoutine { state -> state.copy(exercises = state.exercises.unlinkSuperset(exerciseKey)) }
    }

    fun openReorderSheet() {
        showOverlay(RoutineDetailOverlay.ReorderExercises)
    }

    /** Moves an exercise to where another one is; the routine keeps its exercises in this order. */
    fun moveExercise(fromKey: String, toKey: String) {
        editRoutine { state -> state.copy(exercises = state.exercises.move(fromKey, toKey)) }
    }

    fun openRestEditor(exerciseKey: String) {
        showOverlay(RoutineDetailOverlay.EditRest(exerciseKey))
    }

    /** Sets the rest after each set of an exercise in this routine; null goes back to the default. */
    fun setRest(exerciseKey: String, seconds: Int?) {
        updateExercise(exerciseKey) { it.copy(restSeconds = seconds) }
    }

    fun editSet(edit: SetEdit) {
        editRoutine { state -> state.copy(exercises = state.exercises.apply(edit)) }
    }

    /**
     * Deletes the routine, and the screen closes. With [undoableDelete] it's saved as edited instead, for the
     * routines list to delete behind its undo snackbar: an undo brings it back as the user left it.
     */
    fun delete() {
        viewModelScope.launch {
            withContext(NonCancellable) { save(isDelete = true) }
        }
    }

    /** viewModelScope is already cancelled here, so pending edits are saved in the app scope. */
    override fun onCleared() {
        if (hasUnsavedEdits) applicationScope.launch { save() }
    }

    /** Applies a change to the routine and schedules saving it. */
    private inline fun editRoutine(crossinline transform: (RoutineDetailUiState) -> RoutineDetailUiState) {
        _uiState.update { transform(it) }
        scheduleSave()
    }

    private fun scheduleSave() {
        hasUnsavedEdits = true
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(SAVE_DELAY_MS)
            withContext(NonCancellable) { save() }
            // Not reached if a newer edit cancelled this job meanwhile: that edit is still unsaved.
            hasUnsavedEdits = false
        }
    }

    /**
     * Writes the current state. A new routine left blank is not kept: it's never inserted, or deleted
     * if an earlier save already did. The lock keeps saves in order, so the id of a freshly inserted
     * routine is known before the next save, which then updates it.
     *
     * @param isDelete the user deleted the routine: the last write, see [delete].
     */
    private suspend fun save(isDelete: Boolean = false) = saveLock.withLock {
        val state = _uiState.value
        // The routine isn't this screen's anymore: the routines list may have deleted it already.
        if (state.isDeleted) return@withLock
        val savedId = if (isDelete && !undoableDelete || routineId == null && state.isBlank) {
            state.id?.let { routineRepository.deleteRoutine(it) }
            null
        } else {
            routineRepository.saveRoutine(state.toDomain(untitledName))
        }
        _uiState.update { it.copy(id = savedId, isDeleted = isDelete) }
    }

    private inline fun updateExercise(
        exerciseKey: String,
        crossinline transform: (ExerciseUiState) -> ExerciseUiState,
    ) {
        editRoutine { state ->
            state.copy(exercises = state.exercises.updateExercise(exerciseKey, transform))
        }
    }

    companion object {
        fun factory(routineId: Int?, undoableDelete: Boolean, untitledName: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val container = appContainer()
                    RoutineDetailViewModel(
                        routineId = routineId,
                        undoableDelete = undoableDelete,
                        untitledName = untitledName,
                        routineRepository = container.routineRepository,
                        exerciseRepository = container.exerciseRepository,
                        settingsRepository = container.settingsRepository,
                        applicationScope = container.applicationScope,
                    )
                }
            }
    }
}
