package com.jacopo.mygymtracker.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jacopo.mygymtracker.data.repository.SettingsRepository
import com.jacopo.mygymtracker.data.repository.WorkoutRepository
import com.jacopo.mygymtracker.di.appContainer
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.WorkoutSession
import com.jacopo.mygymtracker.domain.progress.prSetIndex
import com.jacopo.mygymtracker.ui.components.SetEdit
import com.jacopo.mygymtracker.ui.components.apply
import com.jacopo.mygymtracker.ui.components.exerciseIds
import com.jacopo.mygymtracker.ui.components.plusExercises
import com.jacopo.mygymtracker.ui.components.toSavedNote
import com.jacopo.mygymtracker.ui.components.toUiState
import com.jacopo.mygymtracker.ui.components.toWorkoutExercise
import com.jacopo.mygymtracker.ui.components.updateExercise
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class WorkoutDetailViewModel(
    private val sessionId: Int,
    private val workoutRepository: WorkoutRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(WorkoutDetailUiState())
    val uiState: StateFlow<WorkoutDetailUiState> = _uiState.asStateFlow()

    private var deleteJob: Job? = null
    private var saveJob: Job? = null

    init {
        viewModelScope.launch {
            val workout = workoutRepository.getWorkout(sessionId)?.takeIf { it.finishedAt != null }
            val prSetIndexes = workout?.let { prSetIndexes(it) }.orEmpty()
            _uiState.update { it.copy(workout = workout, prSetIndexes = prSetIndexes, isClosed = workout == null) }
        }
        viewModelScope.launch {
            settingsRepository.observeSettings().collect { settings ->
                _uiState.update { it.copy(weightUnit = settings.weightUnit, barbell = settings.currentBarbell) }
            }
        }
    }

    fun requestDelete() {
        showOverlay(WorkoutDetailOverlay.ConfirmDelete)
    }

    fun closeOverlay() {
        _uiState.update { it.copy(overlay = null) }
    }

    private fun showOverlay(overlay: WorkoutDetailOverlay) {
        _uiState.update { it.copy(overlay = overlay) }
    }

    fun confirmDelete() {
        if (deleteJob != null) return
        closeOverlay()
        deleteJob = viewModelScope.launch {
            withContext(NonCancellable) { workoutRepository.deleteWorkout(sessionId) }
            _uiState.update { it.copy(isClosed = true) }
        }
    }

    fun startEditing() {
        val workout = _uiState.value.workout ?: return
        val edits = WorkoutEdits(note = workout.note.orEmpty(), exercises = workout.exercises.map { it.toUiState() })
        _uiState.update { it.copy(edits = edits) }
    }

    /** Leaves edit mode, asking first if that would drop changes. */
    fun requestCancelEditing() {
        if (_uiState.value.differsFromStored) {
            showOverlay(WorkoutDetailOverlay.ConfirmDiscard)
        } else {
            cancelEditing()
        }
    }

    /** Leaves edit mode, dropping the unsaved changes. */
    fun cancelEditing() {
        _uiState.update { it.copy(edits = null, overlay = null) }
    }

    fun openAddExercisesSheet() {
        showOverlay(WorkoutDetailOverlay.AddExercises)
    }

    /** Adds the catalog exercises not in the workout yet, pre-filled with last time's sets. */
    fun addExercises(selected: List<Exercise>) {
        closeOverlay()
        val ids = selected.mapNotNull { it.id }.toSet() - _uiState.value.edits?.exercises.orEmpty().exerciseIds()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val lastTime = workoutRepository.getLastPerformance(ids)
            updateEdits { it.copy(exercises = it.exercises.plusExercises(selected, lastTime)) }
        }
    }

    fun editSet(edit: SetEdit) {
        updateEdits { it.copy(exercises = it.exercises.apply(edit)) }
    }

    fun setNote(note: String) {
        updateEdits { it.copy(note = note) }
    }

    fun setExerciseNote(exerciseKey: String, note: String) {
        updateEdits { edits -> edits.copy(exercises = edits.exercises.updateExercise(exerciseKey) { it.copy(note = note) }) }
    }

    /** Stores the edits; exercises left without sets are dropped, notes left blank too. */
    fun saveEdits() {
        val state = _uiState.value
        val edits = state.edits ?: return
        if (!state.canSave || saveJob?.isActive == true) return
        saveJob = viewModelScope.launch {
            val saved = withContext(NonCancellable) {
                workoutRepository.updateFinishedWorkout(
                    sessionId = sessionId,
                    note = edits.note.toSavedNote(),
                    exercises = edits.exercises.map { it.toWorkoutExercise() },
                )
            }
            val prSetIndexes = saved?.let { prSetIndexes(it) }.orEmpty()
            _uiState.update {
                it.copy(
                    workout = saved,
                    prSetIndexes = prSetIndexes,
                    edits = null,
                    overlay = null,
                    isClosed = saved == null,
                )
            }
        }
    }

    /** Applies [transform] to the unsaved changes; ignored when not editing. */
    private fun updateEdits(transform: (WorkoutEdits) -> WorkoutEdits) {
        _uiState.update { it.copy(edits = it.edits?.let(transform)) }
    }

    /** Per exercise of [workout], the set that beat everything done before this workout, if any. */
    private suspend fun prSetIndexes(workout: WorkoutSession): List<Int?> {
        val earlierSets = workoutRepository.getEarlierSets(
            workout.exercises.mapNotNull { it.exercise.id },
            before = workout.startedAt,
        )
        return workout.exercises.map { exercise ->
            prSetIndex(exercise.sets, earlierSets[exercise.exercise.id].orEmpty(), exercise.exercise.trackingType)
        }
    }

    companion object {
        fun factory(sessionId: Int): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                WorkoutDetailViewModel(
                    sessionId = sessionId,
                    workoutRepository = container.workoutRepository,
                    settingsRepository = container.settingsRepository,
                )
            }
        }
    }
}
