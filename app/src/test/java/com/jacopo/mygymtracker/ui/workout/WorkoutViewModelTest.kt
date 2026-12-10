package com.jacopo.mygymtracker.ui.workout

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jacopo.mygymtracker.data.InMemoryPreferencesDataStore
import com.jacopo.mygymtracker.data.createTestDatabase
import com.jacopo.mygymtracker.data.local.AppDatabase
import com.jacopo.mygymtracker.data.newExercise
import com.jacopo.mygymtracker.data.repository.RoutineRepository
import com.jacopo.mygymtracker.data.repository.SettingsRepository
import com.jacopo.mygymtracker.data.repository.WorkoutRepository
import com.jacopo.mygymtracker.data.routineOf
import com.jacopo.mygymtracker.data.withAllSetsCompleted
import com.jacopo.mygymtracker.domain.model.LoggedSet
import com.jacopo.mygymtracker.domain.model.PlannedSet
import com.jacopo.mygymtracker.domain.model.Routine
import com.jacopo.mygymtracker.domain.model.RoutineExercise
import com.jacopo.mygymtracker.domain.model.SetType
import com.jacopo.mygymtracker.domain.model.UserSettings
import com.jacopo.mygymtracker.domain.model.WorkoutExercise
import com.jacopo.mygymtracker.resttimer.RestTimerController
import com.jacopo.mygymtracker.ui.MainDispatcherRule
import com.jacopo.mygymtracker.ui.components.ExerciseUiState
import com.jacopo.mygymtracker.ui.components.SetEdit
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class WorkoutViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var database: AppDatabase
    private lateinit var routines: RoutineRepository
    private lateinit var workouts: WorkoutRepository
    private val settings = SettingsRepository(InMemoryPreferencesDataStore())

    /** Clearing it plays the screen going away: cancels `viewModelScope`, then calls `onCleared`. */
    private val viewModels = ViewModelStore()

    /** Each ViewModel's `viewModelScope` job, so [tearDown] can wait for saves that outlive cancelling it. */
    private val viewModelJobs = mutableListOf<Job>()

    @Before
    fun setUp() {
        database = createTestDatabase()
        routines = RoutineRepository(database)
        workouts = WorkoutRepository(database)
    }

    @After
    fun tearDown() {
        viewModels.clear()
        // A draft save already running is NonCancellable on purpose. Closing the database under its
        // transaction breaks it, and the error fails whichever test runs next.
        runBlocking { viewModelJobs.joinAll() }
        database.close()
    }

    @Test
    fun finishedWorkout_closesScreen() = runTest {
        val sessionId = startWorkout()
        workouts.finishWorkout(workouts.getWorkout(sessionId)!!.withAllSetsCompleted())

        val state = workoutViewModel(sessionId).uiState.first { !it.isLoading }

        assertEquals(WorkoutExit.CLOSED, state.exit)
    }

    @Test
    fun requestFinish_picksDialogFromCompletedSets() = runTest {
        val viewModel = loadedViewModel(startWorkout())

        viewModel.requestFinish()
        assertEquals(WorkoutOverlay.NothingCompleted, viewModel.uiState.value.overlay)

        viewModel.completeFirstSet()
        viewModel.requestFinish()
        assertEquals(WorkoutOverlay.ConfirmFinish(uncheckedSets = 1), viewModel.uiState.value.overlay)
    }

    @Test
    fun confirmFinish_withUnchangedPlan_finishesWithoutAskingAboutRoutine() = runTest {
        val sessionId = startWorkout()
        val viewModel = loadedViewModel(sessionId)
        viewModel.completeFirstSet()

        viewModel.confirmFinish()

        val state = viewModel.uiState.first { it.exit != null }
        assertEquals(WorkoutExit.FINISHED, state.exit)
        assertNull(state.overlay)
        assertNotNull(workouts.getWorkout(sessionId)!!.finishedAt)
    }

    @Test
    fun confirmFinish_withChangedPlan_updatesRoutineOnRequest() = runTest {
        val viewModel = loadedViewModel(startWorkout())
        viewModel.updateFirstSetReps(6)
        viewModel.completeFirstSet()

        viewModel.confirmFinish()
        viewModel.uiState.first { it.overlay is WorkoutOverlay.UpdateRoutine }
        viewModel.resolvePendingRoutine(save = true)

        assertEquals(WorkoutExit.FINISHED, viewModel.uiState.value.exit)
        val plan = routines.observeRoutines()
            .map { it.single().exercises.single().sets }
            .first { it.first().reps == 6 }
        assertEquals(listOf(PlannedSet(6, 100.0), PlannedSet(5, 100.0)), plan)
    }

    @Test
    fun moveExercise_isSavedAsDraftAndOfferedToTheRoutine() = runTest {
        val routineId = routines.saveRoutine(
            routineOf(
                "Push",
                newExercise("Squat") to listOf(PlannedSet(5, 100.0)),
                newExercise("Bench Press") to listOf(PlannedSet(5, 60.0)),
            ),
        )
        val viewModel = loadedViewModel(workouts.startWorkout(routines.getRoutine(routineId)!!)!!)
        val (squat, bench) = viewModel.uiState.value.exercises
        val order = listOf("Bench Press", "Squat")

        viewModel.moveExercise(bench.key, squat.key)

        assertEquals(order, viewModel.uiState.value.exercises.map { it.exercise.name })
        workouts.observeActiveWorkout().first { workout -> workout?.exercises?.map { it.exercise.name } == order }

        viewModel.editSet(SetEdit.Completed(bench.key, bench.sets.first().key, completed = true))
        viewModel.confirmFinish()
        viewModel.uiState.first { it.overlay is WorkoutOverlay.UpdateRoutine }
        viewModel.resolvePendingRoutine(save = true)

        routines.observeRoutines().first { saved -> saved.single().exercises.map { it.exercise.name } == order }
    }

    @Test
    fun confirmFinish_onEmptyWorkout_savesItAsRoutineOnRequest() = runTest {
        val sessionId = workouts.startWorkout(Routine(name = "Workout"))!!
        val squat = WorkoutExercise(newExercise("Squat"), listOf(LoggedSet(reps = 5, weightKg = 100.0)))
        workouts.saveDraft(workouts.getWorkout(sessionId)!!.copy(exercises = listOf(squat)))
        val viewModel = loadedViewModel(sessionId)
        viewModel.completeFirstSet()

        viewModel.confirmFinish()
        viewModel.uiState.first { it.overlay is WorkoutOverlay.SaveAsRoutine }
        viewModel.resolvePendingRoutine(save = true)

        assertEquals(WorkoutExit.FINISHED, viewModel.uiState.value.exit)
        val saved = routines.observeRoutines().first { it.isNotEmpty() }.single()
        assertEquals("Workout", saved.name)
        assertEquals(listOf(PlannedSet(5, 100.0)), saved.exercises.single().sets)
    }

    @Test
    fun confirmDiscard_deletesWorkoutAndCloses() = runTest {
        val sessionId = startWorkout()
        val viewModel = loadedViewModel(sessionId)

        viewModel.requestDiscard()
        viewModel.confirmDiscard()

        assertEquals(WorkoutExit.CLOSED, viewModel.uiState.first { it.exit != null }.exit)
        assertNull(workouts.getWorkout(sessionId))
    }

    @Test
    fun edits_areSavedAsDraft() = runTest {
        val viewModel = loadedViewModel(startWorkout())

        viewModel.updateFirstSetReps(8)

        assertEquals(listOf(LoggedSet(8, 100.0), LoggedSet(5, 100.0)), awaitActiveSets { it.first().reps == 8 })
    }

    @Test
    fun typeAndRpe_areSavedAsDraft() = runTest {
        val viewModel = loadedViewModel(startWorkout())
        val squat = viewModel.uiState.value.exercises.single()
        val firstSet = squat.sets.first().key

        viewModel.editSet(SetEdit.Type(squat.key, firstSet, SetType.WARM_UP))
        viewModel.editSet(SetEdit.Rpe(squat.key, firstSet, 8.5))

        val saved = awaitActiveSets { it.first().rpe == 8.5 }.first()
        assertEquals(SetType.WARM_UP, saved.type)
    }

    @Test
    fun warmUpSets_goBeforeTheWorkingSets() = runTest {
        val viewModel = loadedViewModel(startWorkout())
        val squat = viewModel.uiState.value.exercises.single()

        viewModel.openWarmUpPreview(squat.key)
        assertEquals(WorkoutOverlay.WarmUp(squat.key), viewModel.uiState.value.overlay)
        viewModel.addWarmUpSets(squat.key)

        assertNull(viewModel.uiState.value.overlay)
        val warmUp = { reps: Int, kg: Double -> LoggedSet(reps, kg, type = SetType.WARM_UP) }
        assertEquals(
            listOf(warmUp(5, 40.0), warmUp(3, 60.0), warmUp(2, 80.0), LoggedSet(5, 100.0), LoggedSet(5, 100.0)),
            awaitActiveSets { it.size == 5 },
        )
    }

    @Test
    fun closingScreen_savesPendingEdits() = runTest {
        val viewModel = loadedViewModel(startWorkout())
        viewModel.updateFirstSetReps(8)

        // Before the draft delay is over, so only onCleared can save the edit.
        viewModels.clear()

        assertEquals(listOf(LoggedSet(8, 100.0), LoggedSet(5, 100.0)), awaitActiveSets { it.first().reps == 8 })
    }

    @Test
    fun closingScreen_afterADraftSave_keepsTheNewerEdit() = runTest {
        val viewModel = loadedViewModel(startWorkout())
        viewModel.updateFirstSetReps(8)
        awaitActiveSets { it.first().reps == 8 }

        viewModel.updateFirstSetReps(9)
        viewModels.clear()

        assertEquals(listOf(LoggedSet(9, 100.0), LoggedSet(5, 100.0)), awaitActiveSets { it.first().reps == 9 })
    }

    @Test
    fun useLastTime_copiesLastTimesValues() = runTest {
        val viewModel = loadedViewModel(startWorkout())
        val squat = viewModel.uiState.value.exercises.single()
        val lastTime = LoggedSet(reps = 3, weightKg = 120.0, isCompleted = true, rpe = 8.5)

        viewModel.editSet(SetEdit.UseLastTime(squat.key, squat.sets.first().key, lastTime))

        assertEquals(listOf(LoggedSet(3, 120.0, rpe = 8.5), LoggedSet(5, 100.0)), awaitActiveSets { it.first().reps == 3 })
    }

    @Test
    fun removingExercise_closesConfirmation() = runTest {
        val viewModel = loadedViewModel(startWorkout())
        val squat = viewModel.uiState.value.exercises.single()

        viewModel.requestRemoveExercise(squat.key)
        assertEquals(
            WorkoutOverlay.ConfirmRemoveExercise(squat.key, squat.exercise.name),
            viewModel.uiState.value.overlay,
        )
        viewModel.confirmRemoveExercise(squat.key)

        val state = viewModel.uiState.value
        assertNull(state.overlay)
        assertEquals(emptyList<ExerciseUiState>(), state.exercises)
    }

    @Test
    fun addExercises_prefillsLastTimeAndSkipsPresentOnes() = runTest {
        val pull = routines.getRoutine(
            routines.saveRoutine(
                routineOf("Pull", newExercise("Row") to listOf(PlannedSet(8, 60.0)), newExercise("Curl") to emptyList()),
            ),
        )!!
        val earlierId = workouts.startWorkout(pull, now = Instant.EPOCH)!!
        val earlier = workouts.getWorkout(earlierId)!!.withAllSetsCompleted()
        workouts.finishWorkout(earlier.copy(exercises = earlier.exercises.take(1)), now = Instant.EPOCH.plusSeconds(3600))
        val viewModel = loadedViewModel(startWorkout())
        val squat = viewModel.uiState.value.exercises.single().exercise
        val (row, curl) = pull.exercises.map { it.exercise }

        viewModel.addExercises(listOf(squat, row, curl))

        val added = viewModel.uiState.first { it.exercises.size == 3 }.exercises.drop(1)
        assertEquals(listOf("Row", "Curl"), added.map { it.exercise.name })
        assertEquals(listOf(8 to 60.0), added[0].sets.map { it.reps to it.weightKg })
        assertEquals(listOf(false), added[0].sets.map { it.isCompleted })
        assertEquals(listOf(0 to 0.0), added[1].sets.map { it.reps to it.weightKg })
    }

    @Test
    fun totals_countOnlyCompletedSets() = runTest {
        val viewModel = loadedViewModel(startWorkout())

        viewModel.completeFirstSet()

        val state = viewModel.uiState.value
        assertEquals(2, state.totalSets)
        assertEquals(1, state.completedSets)
        assertEquals(500.0, state.completedVolumeKg, 0.0)
    }

    @Test
    fun completingSet_aboveEarlierBest_marksItAsPr() = runTest {
        val push = pushRoutine()
        val earlierId = workouts.startWorkout(push, now = Instant.EPOCH)!!
        workouts.finishWorkout(
            workouts.getWorkout(earlierId)!!.withAllSetsCompleted(),
            now = Instant.EPOCH.plusSeconds(3600),
        )
        val viewModel = loadedViewModel(workouts.startWorkout(push)!!)
        val squat = viewModel.uiState.value.exercises.single()
        val firstSet = squat.sets.first()

        viewModel.completeFirstSet() // 5 x 100 kg only ties the earlier best
        assertEquals(emptySet<String>(), viewModel.uiState.value.prSetKeys)

        viewModel.editSet(SetEdit.Weight(squat.key, firstSet.key, 105.0))
        assertEquals(setOf(firstSet.key), viewModel.uiState.value.prSetKeys)

        viewModel.editSet(SetEdit.Completed(squat.key, firstSet.key, completed = false))
        assertEquals(emptySet<String>(), viewModel.uiState.value.prSetKeys)
    }

    @Test
    fun overload_afterBeatingEverySet_raisesTheSetsStillToDo() = runTest {
        val push = pushRoutine()
        val earlierId = workouts.startWorkout(push, now = Instant.EPOCH)!!
        workouts.finishWorkout(
            workouts.getWorkout(earlierId)!!.withAllSetsCompleted(),
            now = Instant.EPOCH.plusSeconds(3600),
        )
        val viewModel = loadedViewModel(workouts.startWorkout(push)!!)
        val squatKey = viewModel.uiState.value.exercises.single().key
        viewModel.completeFirstSet()
        val deltaKg = viewModel.uiState.value.overloadKg.getValue(squatKey)

        viewModel.editSet(SetEdit.RaiseWeight(squatKey, deltaKg))

        val state = viewModel.uiState.value
        assertEquals(listOf(100.0, 102.5), state.exercises.single().sets.map { it.weightKg })
        assertEquals(emptyMap<String, Double>(), state.overloadKg)
    }

    @Test
    fun nextSet_followsLastToggledSet_thenWrapsToSkippedOnes() = runTest {
        val viewModel = loadedViewModel(startWorkout())
        val squatKey = viewModel.uiState.value.exercises.single().key
        viewModel.editSet(SetEdit.Add(squatKey))
        val (first, second, third) = viewModel.uiState.value.exercises.single().sets.map { it.key }
        assertEquals(first, viewModel.uiState.value.nextSetKey)

        viewModel.editSet(SetEdit.Completed(squatKey, second, completed = true)) // skips the first
        assertEquals(third, viewModel.uiState.value.nextSetKey)

        viewModel.editSet(SetEdit.Completed(squatKey, third, completed = true))
        assertEquals(first, viewModel.uiState.value.nextSetKey)

        viewModel.editSet(SetEdit.Completed(squatKey, second, completed = false))
        assertEquals(second, viewModel.uiState.value.nextSetKey)
    }

    @Test
    fun superset_alternatesSets_andRestsOnlyAfterEachRound() = runTest {
        val viewModel = loadedViewModel(startSupersetWorkout())
        val (squat, bench, curl) = viewModel.uiState.value.exercises
        val (squat1, squat2) = squat.sets.map { it.key }
        val (bench1, bench2) = bench.sets.map { it.key }
        assertEquals(squat1, viewModel.uiState.value.nextSetKey)

        viewModel.editSet(SetEdit.Completed(squat.key, squat1, completed = true))
        assertEquals(bench1, viewModel.uiState.value.nextSetKey)
        assertNull(viewModel.uiState.value.restTimer)

        viewModel.editSet(SetEdit.Completed(bench.key, bench1, completed = true))
        assertEquals(squat2, viewModel.uiState.value.nextSetKey)
        assertEquals(90, viewModel.uiState.value.restTimer?.totalSeconds)
        assertEquals("Squat", viewModel.uiState.value.restTimer?.nextSet?.exercise?.name)

        viewModel.editSet(SetEdit.Completed(squat.key, squat2, completed = true)) // cuts the rest short
        assertEquals(bench2, viewModel.uiState.value.nextSetKey)
        assertNull(viewModel.uiState.value.restTimer)

        viewModel.editSet(SetEdit.Completed(bench.key, bench2, completed = true))
        assertEquals(curl.sets.single().key, viewModel.uiState.value.nextSetKey)
    }

    @Test
    fun superset_roundStartedOnItsSecondExercise_finishesOnTheFirst() = runTest {
        val viewModel = loadedViewModel(startSupersetWorkout())
        val (squat, bench) = viewModel.uiState.value.exercises

        viewModel.editSet(SetEdit.Completed(bench.key, bench.sets.first().key, completed = true))
        assertEquals(squat.sets.first().key, viewModel.uiState.value.nextSetKey)
        assertNull(viewModel.uiState.value.restTimer)

        viewModel.editSet(SetEdit.Completed(squat.key, squat.sets.first().key, completed = true))
        assertEquals(squat.sets[1].key, viewModel.uiState.value.nextSetKey)
        assertEquals(UserSettings.DEFAULT_REST_SECONDS, viewModel.uiState.value.restTimer?.totalSeconds)
    }

    @Test
    fun completingSet_startsExerciseRestOrDefault() = runTest {
        val viewModel = loadedViewModel(startWorkout())
        val squat = viewModel.uiState.value.exercises.single()
        val (firstSet, secondSet) = squat.sets

        viewModel.editSet(SetEdit.Completed(squat.key, firstSet.key, completed = true))
        assertEquals(UserSettings.DEFAULT_REST_SECONDS, viewModel.uiState.value.restTimer?.totalSeconds)

        viewModel.setRest(squat.key, 180)
        viewModel.editSet(SetEdit.Completed(squat.key, secondSet.key, completed = true))
        assertEquals(180, viewModel.uiState.value.restTimer?.totalSeconds)
    }

    @Test
    fun completingSet_restLeadsToTheNextSet() = runTest {
        val viewModel = loadedViewModel(startWorkout())

        viewModel.completeFirstSet()

        val next = checkNotNull(viewModel.uiState.value.restTimer?.nextSet)
        assertEquals("Push", next.routineName)
        assertEquals("Squat", next.exercise.name)
        assertEquals(LoggedSet(reps = 5, weightKg = 100.0), next.set)
        assertEquals(2, next.number)
        assertEquals(2, next.normalSets)
        assertEquals(true, next.isLast)
    }

    @Test
    fun autoStartOff_restStartsOnlyByHand() = runTest {
        settings.update { it.copy(autoStartRest = false) }
        val viewModel = loadedViewModel(startWorkout())
        viewModel.uiState.first { !it.autoStartRest }
        val squat = viewModel.uiState.value.exercises.single()

        viewModel.editSet(SetEdit.Completed(squat.key, squat.sets.first().key, completed = true))
        assertNull(viewModel.uiState.value.restTimer)

        viewModel.startRest(squat.key)
        assertEquals(UserSettings.DEFAULT_REST_SECONDS, viewModel.uiState.value.restTimer?.totalSeconds)

        viewModel.setRest(squat.key, 180)
        viewModel.startRest(squat.key)
        assertEquals(180, viewModel.uiState.value.restTimer?.totalSeconds)
    }

    @Test
    fun setRest_isSavedAsDraft() = runTest {
        val viewModel = loadedViewModel(startWorkout())
        val squat = viewModel.uiState.value.exercises.single()

        viewModel.setRest(squat.key, 150)

        val saved = workouts.observeActiveWorkout()
            .map { it?.exercises?.single()?.restSeconds }
            .first { it != null }
        assertEquals(150, saved)
    }

    @Test
    fun notes_areSavedTrimmed_andDroppedWhenBlank() = runTest {
        val viewModel = loadedViewModel(startWorkout())
        val squat = viewModel.uiState.value.exercises.single()

        viewModel.setNote("  ")
        viewModel.setExerciseNote(squat.key, " Belt on ")

        val saved = workouts.observeActiveWorkout().first { it?.exercises?.single()?.note != null }!!
        assertEquals("Belt on", saved.exercises.single().note)
        assertNull(saved.note)
    }

    /** Starts a workout from a "Push" routine planning two squat sets of 5 x 100 kg. */
    private suspend fun startWorkout(): Int = workouts.startWorkout(pushRoutine())!!

    /** Saves a "Push" routine planning two squat sets of 5 x 100 kg. */
    private suspend fun pushRoutine(): Routine {
        val routineId = routines.saveRoutine(
            routineOf("Push", newExercise("Squat") to listOf(PlannedSet(5, 100.0), PlannedSet(5, 100.0))),
        )
        return routines.getRoutine(routineId)!!
    }

    /** Starts a workout of two squat sets in a superset with two bench sets (90 s rest), then a curl set. */
    private suspend fun startSupersetWorkout(): Int {
        val twoSets = listOf(PlannedSet(5, 100.0), PlannedSet(5, 100.0))
        val routine = Routine(
            name = "Push",
            exercises = listOf(
                RoutineExercise(newExercise("Squat"), twoSets, supersetId = 1),
                RoutineExercise(newExercise("Bench Press"), twoSets, restSeconds = 90, supersetId = 1),
                RoutineExercise(newExercise("Curl"), listOf(PlannedSet(10, 20.0))),
            ),
        )
        return workouts.startWorkout(routines.getRoutine(routines.saveRoutine(routine))!!)!!
    }

    private fun TestScope.workoutViewModel(sessionId: Int): WorkoutViewModel {
        val factory = viewModelFactory {
            initializer {
                WorkoutViewModel(
                    sessionId = sessionId,
                    workoutRepository = workouts,
                    routineRepository = routines,
                    settingsRepository = settings,
                    restTimer = RestTimerController(backgroundScope, clock = { testScheduler.currentTime }),
                    applicationScope = backgroundScope,
                ).also { viewModel -> viewModelJobs += viewModel.viewModelScope.coroutineContext.job }
            }
        }
        return ViewModelProvider.create(viewModels, factory)[WorkoutViewModel::class]
    }

    private suspend fun TestScope.loadedViewModel(sessionId: Int): WorkoutViewModel =
        workoutViewModel(sessionId).also { viewModel -> viewModel.uiState.first { !it.isLoading } }

    /** Room writes on its own threads, so wait for the database to show the expected sets. */
    private suspend fun awaitActiveSets(predicate: (List<LoggedSet>) -> Boolean): List<LoggedSet> =
        workouts.observeActiveWorkout()
            .map { it?.exercises?.single()?.sets.orEmpty() }
            .first { it.isNotEmpty() && predicate(it) }

    private fun WorkoutViewModel.updateFirstSetReps(reps: Int) {
        val squat = uiState.value.exercises.single()
        editSet(SetEdit.Reps(squat.key, squat.sets.first().key, reps))
    }

    private fun WorkoutViewModel.completeFirstSet() {
        val squat = uiState.value.exercises.single()
        editSet(SetEdit.Completed(squat.key, squat.sets.first().key, completed = true))
    }
}
