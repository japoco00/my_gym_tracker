package com.jacopo.mygymtracker.ui.routines

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jacopo.mygymtracker.data.repository.RoutineRepository
import com.jacopo.mygymtracker.data.repository.WorkoutRepository
import com.jacopo.mygymtracker.di.appContainer
import com.jacopo.mygymtracker.domain.model.Routine
import com.jacopo.mygymtracker.domain.model.WorkoutSession
import com.jacopo.mygymtracker.domain.model.WorkoutSummary
import com.jacopo.mygymtracker.ui.workout.WorkoutStarter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * @property lastWorkout most recent finished workout, or `null` before the first one.
 * @property pendingDelete routine hidden from the list and waiting for the undo snackbar to close.
 */
data class RoutinesUiState(
    val routines: List<Routine> = emptyList(),
    val lastWorkout: WorkoutSummary? = null,
    val pendingDelete: Routine? = null,
    val activeWorkout: WorkoutSession? = null,
    val isLoading: Boolean = true,
)

class RoutinesViewModel(
    private val routineRepository: RoutineRepository,
    private val workoutRepository: WorkoutRepository,
    private val applicationScope: CoroutineScope,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    /** Saved so a process death mid-undo brings the snackbar back instead of dropping the delete. */
    private val pendingDeleteId = savedStateHandle.getMutableStateFlow<Int?>(PendingDeleteKey, null)
    private val _duplicatedRoutineId = MutableStateFlow<Int?>(null)

    /** The copy [duplicateRoutine] just saved, for the screen to open once and then report [onDuplicateOpened]. */
    val duplicatedRoutineId: StateFlow<Int?> = _duplicatedRoutineId.asStateFlow()
    val workoutStarter = WorkoutStarter(workoutRepository, viewModelScope) { uiState.value.activeWorkout }

    val uiState: StateFlow<RoutinesUiState> = combine(
        routineRepository.observeRoutines(),
        workoutRepository.observeActiveWorkout(),
        workoutRepository.observeLastWorkout(),
        pendingDeleteId,
    ) { routines, activeWorkout, lastWorkout, pendingId ->
        RoutinesUiState(
            routines = routines.filterNot { it.id == pendingId },
            lastWorkout = lastWorkout,
            pendingDelete = routines.find { it.id == pendingId },
            activeWorkout = activeWorkout,
            isLoading = false,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RoutinesUiState(),
    )

    /** Hides the routine at once; it is deleted for real when the undo window closes. */
    fun deleteRoutine(routineId: Int) {
        pendingDeleteId.getAndUpdate { routineId }?.let(::commitDelete)
    }

    /** Saves a copy of [routine], with its exercises, sets and rest, under [name]. */
    fun duplicateRoutine(routine: Routine, name: String) {
        viewModelScope.launch {
            _duplicatedRoutineId.value = routineRepository.saveRoutine(routine.copy(id = null, name = name))
        }
    }

    fun onDuplicateOpened() {
        _duplicatedRoutineId.value = null
    }

    fun undoDelete(routineId: Int) {
        pendingDeleteId.compareAndSet(routineId, null)
    }

    fun confirmDelete(routineId: Int) {
        if (pendingDeleteId.compareAndSet(routineId, null)) commitDelete(routineId)
    }

    override fun onCleared() {
        pendingDeleteId.value?.let(::commitDelete)
    }

    /** Runs in the application scope so the delete survives this ViewModel being cleared. */
    private fun commitDelete(routineId: Int) {
        applicationScope.launch { routineRepository.deleteRoutine(routineId) }
    }

    companion object {
        private const val PendingDeleteKey = "pendingDeleteId"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                RoutinesViewModel(
                    routineRepository = container.routineRepository,
                    workoutRepository = container.workoutRepository,
                    applicationScope = container.applicationScope,
                    savedStateHandle = createSavedStateHandle(),
                )
            }
        }
    }
}
