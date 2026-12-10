package com.jacopo.mygymtracker.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jacopo.mygymtracker.data.repository.BodyWeightRepository
import com.jacopo.mygymtracker.data.repository.SettingsRepository
import com.jacopo.mygymtracker.data.repository.WorkoutRepository
import com.jacopo.mygymtracker.di.appContainer
import com.jacopo.mygymtracker.domain.history.TrainingWeek
import com.jacopo.mygymtracker.domain.history.groupByDay
import com.jacopo.mygymtracker.domain.history.groupByWeek
import com.jacopo.mygymtracker.domain.history.weekStart
import com.jacopo.mygymtracker.domain.history.weekStreak
import com.jacopo.mygymtracker.domain.model.BodyWeight
import com.jacopo.mygymtracker.domain.model.WeightUnit
import com.jacopo.mygymtracker.domain.model.WorkoutSummary
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * @property weeks finished workouts grouped by week, newest first.
 * @property streakWeeks weeks in a row with a workout, up to this one.
 * @property weekDays the days of the current week, for the header strip.
 * @property workoutsByDay the same workouts by the day they started on, newest first within a day.
 * @property firstDayOfWeek the locale's, which [weekDays] and the calendar's weeks start on.
 * @property latestBodyWeight the last logged body weight, `null` when none.
 */
data class HistoryUiState(
    val weeks: List<TrainingWeek> = emptyList(),
    val streakWeeks: Int = 0,
    val today: LocalDate = LocalDate.ofEpochDay(0),
    val weekDays: List<LocalDate> = emptyList(),
    val workoutsByDay: Map<LocalDate, List<WorkoutSummary>> = emptyMap(),
    val firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY,
    val weightUnit: WeightUnit = WeightUnit.KG,
    val latestBodyWeight: BodyWeight? = null,
    val isLoading: Boolean = true,
    val selectedEntries: Set<Int> = emptySet(),
) {
    val workoutCount: Int = weeks.sumOf { it.workouts.size }
    val isSelecting: Boolean = selectedEntries.isNotEmpty()

    /** The month of the first workout, the calendar's earliest; `null` without workouts. */
    val firstWorkoutMonth: YearMonth? = workoutsByDay.keys.minOrNull()?.let(YearMonth::from)
}

class HistoryViewModel(
    private val workoutRepository: WorkoutRepository,
    settingsRepository: SettingsRepository,
    bodyWeightRepository: BodyWeightRepository,
    clock: Clock = Clock.systemDefaultZone(),
    firstDayOfWeek: DayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek,
) : ViewModel() {

    // Raw taps. uiState drops workouts deleted elsewhere; their IDs are never reused, so stale ones here are harmless.
    private val selectedEntries = MutableStateFlow<Set<Int>>(emptySet())
    val uiState: StateFlow<HistoryUiState> = combine(
        workoutRepository.observeHistory(),
        settingsRepository.observeSettings(),
        bodyWeightRepository.observeAll(),
        selectedEntries,
    ) { workouts, settings, bodyWeights, selectedEntries ->
        val today = LocalDate.now(clock)
        val weeks = groupByWeek(workouts, clock.zone, firstDayOfWeek)
        val thisWeek = today.weekStart(firstDayOfWeek)
        val validIds = workouts.mapTo(HashSet()) { it.id }
        HistoryUiState(
            weeks = weeks,
            streakWeeks = weekStreak(weeks, today, firstDayOfWeek),
            today = today,
            weekDays = (0L..6L).map(thisWeek::plusDays),
            workoutsByDay = groupByDay(workouts, clock.zone),
            firstDayOfWeek = firstDayOfWeek,
            weightUnit = settings.weightUnit,
            latestBodyWeight = bodyWeights.lastOrNull(),
            isLoading = false,
            selectedEntries = selectedEntries.intersect(validIds),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HistoryUiState(),
    )

    fun toggleSelection(sessionId: Int) {
        selectedEntries.update { current ->
            if (sessionId in current) current - sessionId else current + sessionId
        }
    }

    fun clearSelection() {
        selectedEntries.value = emptySet()
    }

    fun deleteWorkouts() {
        // The pruned set, the one the confirm dialog counted.
        val ids = uiState.value.selectedEntries
        clearSelection()
        viewModelScope.launch {
            withContext(NonCancellable) { workoutRepository.deleteWorkouts(ids) }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                HistoryViewModel(
                    workoutRepository = container.workoutRepository,
                    settingsRepository = container.settingsRepository,
                    bodyWeightRepository = container.bodyWeightRepository,
                )
            }
        }
    }
}
