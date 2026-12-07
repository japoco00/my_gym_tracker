package com.jacopo.mygymtracker.ui.workout

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jacopo.mygymtracker.data.createTestDatabase
import com.jacopo.mygymtracker.data.local.AppDatabase
import com.jacopo.mygymtracker.data.repository.WorkoutRepository
import com.jacopo.mygymtracker.domain.model.Routine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkoutStarterTest {

    private lateinit var database: AppDatabase
    private lateinit var workouts: WorkoutRepository

    @Before
    fun setUp() {
        database = createTestDatabase()
        workouts = WorkoutRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun start_opensTheNewWorkout() = runTest {
        val starter = starter()

        starter.startEmpty("Quick one")

        val sessionId = starter.awaitStarted()
        assertEquals(sessionId, workouts.observeActiveWorkout().first()?.id)
        starter.onWorkoutOpened()
        assertEquals(WorkoutStartState.Idle, starter.state.value)
    }

    @Test
    fun start_whileStarting_isIgnored() = runTest {
        val jobs = Job()
        val starter = WorkoutStarter(workouts, CoroutineScope(coroutineContext + jobs)) { null }

        starter.startEmpty("First")
        starter.startEmpty("Second")

        assertEquals(1, jobs.children.count())
        assertEquals("First", workouts.getWorkout(starter.awaitStarted())?.routineName)
        jobs.complete()
    }

    @Test
    fun start_whileAnotherRuns_asksThenDiscardsAndStarts() = runTest {
        val active = workouts.observeActiveWorkout().stateIn(backgroundScope, SharingStarted.Eagerly, null)
        val starter = WorkoutStarter(workouts, this) { active.value }
        starter.startEmpty("First")
        val firstId = starter.awaitStarted()
        active.first { it?.id == firstId }
        starter.onWorkoutOpened()

        val second = Routine(name = "Second")
        starter.start(second)
        assertEquals(WorkoutStartState.Conflict(second), starter.state.value)

        starter.discardActiveAndStart()

        val secondId = starter.awaitStarted()
        assertEquals("Second", workouts.getWorkout(secondId)?.routineName)
        assertNull(workouts.getWorkout(firstId))
    }

    @Test
    fun dismissConflict_keepsTheRunningWorkout() = runTest {
        val starter = starter()
        workouts.startWorkout(Routine(name = "Running"))

        // The repository refuses a second workout even when the screen has not seen the first yet.
        starter.startEmpty("Another")
        starter.state.first { it is WorkoutStartState.Conflict }
        starter.dismissConflict()

        assertEquals(WorkoutStartState.Idle, starter.state.value)
        assertEquals("Running", workouts.observeActiveWorkout().first()?.routineName)
    }

    /** A screen that has not seen any running workout yet. */
    private fun TestScope.starter() = WorkoutStarter(workouts, this) { null }

    private suspend fun WorkoutStarter.awaitStarted(): Int =
        (state.first { it is WorkoutStartState.Started } as WorkoutStartState.Started).sessionId
}
