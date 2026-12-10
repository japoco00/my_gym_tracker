package com.jacopo.mygymtracker.ui.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jacopo.mygymtracker.data.repository.RoutineRepository
import com.jacopo.mygymtracker.data.repository.SettingsRepository
import com.jacopo.mygymtracker.data.repository.WorkoutRepository
import com.jacopo.mygymtracker.di.appContainer
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.Routine
import com.jacopo.mygymtracker.domain.model.toRoutineExercises
import com.jacopo.mygymtracker.domain.warmup.warmUpSets
import com.jacopo.mygymtracker.resttimer.RestTimerController
import com.jacopo.mygymtracker.ui.components.ExerciseUiState
import com.jacopo.mygymtracker.ui.components.SetEdit
import com.jacopo.mygymtracker.ui.components.apply
import com.jacopo.mygymtracker.ui.components.exerciseIds
import com.jacopo.mygymtracker.ui.components.linkSuperset
import com.jacopo.mygymtracker.ui.components.move
import com.jacopo.mygymtracker.ui.components.plusExercises
import com.jacopo.mygymtracker.ui.components.removeExercise
import com.jacopo.mygymtracker.ui.components.toUiState
import com.jacopo.mygymtracker.ui.components.unlinkSuperset
import com.jacopo.mygymtracker.ui.components.updateExercise
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Edits are written to the database this long after the last change, so a crash loses little. */
private const val DRAFT_SAVE_DELAY_MS = 500L

class WorkoutViewModel(
    private val sessionId: Int,
    private val workoutRepository: WorkoutRepository,
    private val routineRepository: RoutineRepository,
    private val settingsRepository: SettingsRepository,
    private val restTimer: RestTimerController,
    private val applicationScope: CoroutineScope,
) : ViewModel() {

    private val _uiState = MutableStateFlow(WorkoutUiState())
    val uiState: StateFlow<WorkoutUiState> = _uiState.asStateFlow()

    private val saveLock = Mutex()
    private var draftJob: Job? = null
    private var hasUnsavedEdits = false

    /** Finish or discard in progress; both end the workout, so only the first one runs. */
    private var closeJob: Job? = null

    init {
        loadWorkout()
        observeSettings()
        observeRestTimer()
    }

    private fun loadWorkout() {
        viewModelScope.launch {
            val workout = workoutRepository.getWorkout(sessionId)?.takeIf { it.finishedAt == null }
            if (workout == null) {
                _uiState.update { it.copy(isLoading = false, exit = WorkoutExit.CLOSED) }
                return@launch
            }
            val exerciseIds = workout.exercises.mapNotNull { it.exercise.id }
            val previousSets = workoutRepository.getLastPerformance(exerciseIds)
            val earlierSets = workoutRepository.getEarlierSets(exerciseIds, before = workout.startedAt)
            _uiState.update { it.withWorkout(workout, previousSets, earlierSets) }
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
                        autoStartRest = settings.autoStartRest,
                        keepScreenOn = settings.keepScreenOn,
                    )
                }
            }
        }
    }

    private fun observeRestTimer() {
        viewModelScope.launch {
            restTimer.state.collect { timer -> _uiState.update { it.copy(restTimer = timer) } }
        }
    }

    fun openAddExercisesSheet() {
        showOverlay(WorkoutOverlay.AddExercises)
    }

    fun closeOverlay() {
        _uiState.update { it.copy(overlay = null) }
    }

    private fun showOverlay(overlay: WorkoutOverlay) {
        _uiState.update { it.copy(overlay = overlay) }
    }

    /** Adds the catalog exercises not in the workout yet, pre-filled with last time's sets. */
    fun addExercises(selected: List<Exercise>) {
        closeOverlay()
        val ids = selected.mapNotNull { it.id }.toSet() - _uiState.value.exercises.exerciseIds()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val previousSets = workoutRepository.getLastPerformance(ids)
            val earlierSets = workoutRepository.getEarlierSets(ids, before = _uiState.value.startedAt)
            editWorkout { state ->
                state.copy(
                    exercises = state.exercises.plusExercises(selected, previousSets),
                    previousSets = state.previousSets + previousSets,
                    earlierSets = state.earlierSets + earlierSets,
                )
            }
        }
    }

    fun requestRemoveExercise(exerciseKey: String) {
        val exercise = _uiState.value.exercises.find { it.key == exerciseKey } ?: return
        showOverlay(WorkoutOverlay.ConfirmRemoveExercise(exerciseKey, exercise.exercise.name))
    }

    fun confirmRemoveExercise(exerciseKey: String) {
        editWorkout { state ->
            state.copy(
                exercises = state.exercises.removeExercise(exerciseKey),
                overlay = null,
            )
        }
    }

    fun openSupersetPicker(exerciseKey: String) {
        showOverlay(WorkoutOverlay.PickSuperset(exerciseKey))
    }

    /** Pairs an exercise with another in a superset, done by alternating their sets. */
    fun linkSuperset(exerciseKey: String, withKey: String) {
        editWorkout { state -> state.copy(exercises = state.exercises.linkSuperset(exerciseKey, withKey), overlay = null) }
    }

    fun unlinkSuperset(exerciseKey: String) {
        editWorkout { state -> state.copy(exercises = state.exercises.unlinkSuperset(exerciseKey)) }
    }

    fun openReorderSheet() {
        showOverlay(WorkoutOverlay.ReorderExercises)
    }

    /**
     * Moves an exercise to where another one is. The next set to do follows the new order,
     * and finishing offers to keep the order in the routine, as with any other change to the plan.
     */
    fun moveExercise(fromKey: String, toKey: String) {
        editWorkout { state -> state.copy(exercises = state.exercises.move(fromKey, toKey)) }
    }

    fun openWarmUpPreview(exerciseKey: String) {
        showOverlay(WorkoutOverlay.WarmUp(exerciseKey))
    }

    /** Puts warm-up sets before the others, ramping up to the first working set. */
    fun addWarmUpSets(exerciseKey: String) {
        val unit = _uiState.value.weightUnit
        updateExercise(exerciseKey) { exercise ->
            val targetKg = exercise.warmUpTargetKg ?: return@updateExercise exercise
            val warmUps = warmUpSets(targetKg, exercise.exercise.isBarbell, unit).map { it.toUiState() }
            exercise.copy(sets = warmUps + exercise.sets)
        }
        closeOverlay()
    }

    fun openRestEditor(exerciseKey: String) {
        showOverlay(WorkoutOverlay.EditRest(exerciseKey))
    }

    /** Sets the rest after each set of an exercise; null goes back to the default. */
    fun setRest(exerciseKey: String, seconds: Int?) {
        updateExercise(exerciseKey) { it.copy(restSeconds = seconds) }
    }

    /** Sets the workout's note. It's saved trimmed, and dropped when blank. */
    fun setNote(note: String) {
        editWorkout { it.copy(note = note) }
    }

    /**
     * Sets an exercise's note: "" shows an empty one to type in, null removes it.
     * It's saved trimmed, and dropped when blank.
     */
    fun setExerciseNote(exerciseKey: String, note: String?) {
        updateExercise(exerciseKey) { it.copy(note = note) }
    }

    /**
     * Applies [edit] to the workout's sets. Ticking a set-off starts the rest before the next one,
     * unless auto-start is off in the settings. Mid superset round, the next exercise follows instead:
     * no rest, and any left over from the last round ends.
     */
    fun editSet(edit: SetEdit) {
        editWorkout { state ->
            state.copy(
                exercises = state.exercises.apply(edit),
                lastToggledSetKey = if (edit is SetEdit.Completed) edit.setKey else state.lastToggledSetKey,
            )
        }
        val state = _uiState.value
        if (edit is SetEdit.Completed && edit.completed && state.autoStartRest) {
            if (state.isMidRound(edit.setKey)) restTimer.skip() else startRest(edit.exerciseKey)
        }
    }

    /** Starts the rest of an exercise: its own, or the default. */
    fun startRest(exerciseKey: String) {
        val state = _uiState.value
        val exercise = state.exercises.find { it.key == exerciseKey } ?: return
        restTimer.start(exercise.restSeconds ?: state.defaultRestSeconds, state.nextSet())
    }

    fun adjustRest(deltaSeconds: Int) {
        restTimer.adjust(deltaSeconds)
    }

    fun skipRest() {
        restTimer.skip()
    }

    fun requestFinish() {
        val sets = _uiState.value.exercises.flatMap { it.sets }
        showOverlay(
            if (sets.none { it.isCompleted }) {
                WorkoutOverlay.NothingCompleted
            } else {
                WorkoutOverlay.ConfirmFinish(uncheckedSets = sets.count { !it.isCompleted })
            },
        )
    }

    fun requestDiscard() {
        showOverlay(WorkoutOverlay.ConfirmDiscard)
    }

    /**
     * Stores the workout as finished, then offers to update the routine if the plan changed,
     * or to save it as a new routine if it was started empty.
     */
    fun confirmFinish() {
        if (closeJob != null) return
        closeOverlay()
        restTimer.skip()
        closeJob = viewModelScope.launch {
            draftJob?.cancelAndJoin()
            val workout = _uiState.value.toDomain(sessionId)
            val finished = withContext(NonCancellable) { workoutRepository.finishWorkout(workout) }
            hasUnsavedEdits = false
            if (finished == null) {
                _uiState.update { it.copy(exit = WorkoutExit.CLOSED) }
                return@launch
            }

            // Compared with every set, checked or not: unchecked sets still describe the plan.
            val performedPlan = workout.toRoutineExercises()
            val question = when (val routineId = workout.routineId) {
                null -> WorkoutOverlay.SaveAsRoutine(Routine(name = workout.routineName, exercises = performedPlan))
                else -> routineRepository.getRoutine(routineId)
                    ?.takeIf { it.exercises != performedPlan }
                    ?.let { WorkoutOverlay.UpdateRoutine(it.copy(exercises = performedPlan)) }
            }
            _uiState.update {
                if (question != null) it.copy(overlay = question) else it.copy(exit = WorkoutExit.FINISHED)
            }
        }
    }

    fun confirmDiscard() {
        if (closeJob != null) return
        closeOverlay()
        restTimer.skip()
        closeJob = viewModelScope.launch {
            draftJob?.cancelAndJoin()
            hasUnsavedEdits = false
            withContext(NonCancellable) { workoutRepository.deleteWorkout(sessionId) }
            _uiState.update { it.copy(exit = WorkoutExit.CLOSED) }
        }
    }

    /** Answers the [WorkoutOverlay.RoutineQuestion] on screen. The save outlives this screen. */
    fun resolvePendingRoutine(save: Boolean) {
        val question = _uiState.value.overlay as? WorkoutOverlay.RoutineQuestion ?: return
        if (save) applicationScope.launch { routineRepository.saveRoutine(question.routine) }
        _uiState.update { it.copy(overlay = null, exit = WorkoutExit.FINISHED) }
    }

    /** viewModelScope is already canceled here, so a pending draft is saved in the app scope. */
    override fun onCleared() {
        if (hasUnsavedEdits) applicationScope.launch { saveDraft() }
    }

    private fun scheduleDraftSave() {
        hasUnsavedEdits = true
        draftJob?.cancel()
        draftJob = viewModelScope.launch {
            delay(DRAFT_SAVE_DELAY_MS)
            withContext(NonCancellable) { saveDraft() }
            // Not reached if a newer edit canceled this job meanwhile: that edit is still unsaved.
            hasUnsavedEdits = false
        }
    }

    /**
     * Writes the current state. The lock keeps saves in order and each reads the state on its turn,
     * so a save still running when the screen closes can't overwrite the newer edits saved after it.
     */
    private suspend fun saveDraft() = saveLock.withLock {
        workoutRepository.saveDraft(_uiState.value.toDomain(sessionId))
    }

    /** Applies a change to the logged workout and schedules saving it. */
    private inline fun editWorkout(crossinline transform: (WorkoutUiState) -> WorkoutUiState) {
        _uiState.update { transform(it) }
        scheduleDraftSave()
    }

    private inline fun updateExercise(
        exerciseKey: String,
        crossinline transform: (ExerciseUiState) -> ExerciseUiState,
    ) {
        editWorkout { state ->
            state.copy(exercises = state.exercises.updateExercise(exerciseKey, transform))
        }
    }

    companion object {
        fun factory(sessionId: Int): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                WorkoutViewModel(
                    sessionId = sessionId,
                    workoutRepository = container.workoutRepository,
                    routineRepository = container.routineRepository,
                    settingsRepository = container.settingsRepository,
                    restTimer = container.restTimer,
                    applicationScope = container.applicationScope,
                )
            }
        }
    }
}
