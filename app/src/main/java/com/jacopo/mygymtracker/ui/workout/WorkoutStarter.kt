package com.jacopo.mygymtracker.ui.workout

import com.jacopo.mygymtracker.data.repository.WorkoutRepository
import com.jacopo.mygymtracker.domain.model.Routine
import com.jacopo.mygymtracker.domain.model.WorkoutSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Where starting a workout stands. */
sealed interface WorkoutStartState {
    data object Idle : WorkoutStartState

    /** A start is in flight; more taps are ignored until it lands. */
    data object Starting : WorkoutStartState

    /** The user tried to start [routine] while another workout is still running. */
    data class Conflict(val routine: Routine) : WorkoutStartState

    /** The workout just started, waiting for the screen to open it. */
    data class Started(val sessionId: Int) : WorkoutStartState
}

/**
 * Starts workouts for a screen's ViewModel. Only one workout can run at a time, so starting while
 * [activeWorkout] returns one raises a [WorkoutStartState.Conflict] for the user to settle instead.
 *
 * @param scope usually the owner's `viewModelScope`.
 */
class WorkoutStarter(
    private val workoutRepository: WorkoutRepository,
    private val scope: CoroutineScope,
    private val activeWorkout: () -> WorkoutSession?,
) {
    private val _state = MutableStateFlow<WorkoutStartState>(WorkoutStartState.Idle)
    val state: StateFlow<WorkoutStartState> = _state.asStateFlow()

    /** Starts a workout from [routine], or raises a conflict if another one is still running. */
    fun start(routine: Routine) {
        val current = _state.value
        if (current is WorkoutStartState.Starting || current is WorkoutStartState.Started) return
        if (activeWorkout() != null) {
            _state.value = WorkoutStartState.Conflict(routine)
            return
        }
        _state.value = WorkoutStartState.Starting
        scope.launch { startNow(routine) }
    }

    /** Starts a workout with no exercises and no routine behind it, called [name]. */
    fun startEmpty(name: String) {
        start(Routine(name = name))
    }

    /** Throws away the running workout and starts the one that caused the conflict. */
    fun discardActiveAndStart() {
        val routine = (_state.value as? WorkoutStartState.Conflict)?.routine ?: return
        _state.value = WorkoutStartState.Starting
        scope.launch {
            activeWorkout()?.id?.let { workoutRepository.deleteWorkout(it) }
            startNow(routine)
        }
    }

    fun dismissConflict() {
        if (_state.value is WorkoutStartState.Conflict) _state.value = WorkoutStartState.Idle
    }

    /** Called once the screen has navigated to the started workout. */
    fun onWorkoutOpened() {
        if (_state.value is WorkoutStartState.Started) _state.value = WorkoutStartState.Idle
    }

    /** Raises a conflict instead of starting if another workout became active meanwhile. */
    private suspend fun startNow(routine: Routine) {
        _state.value = workoutRepository.startWorkout(routine)
            ?.let { WorkoutStartState.Started(it) }
            ?: WorkoutStartState.Conflict(routine)
    }
}
