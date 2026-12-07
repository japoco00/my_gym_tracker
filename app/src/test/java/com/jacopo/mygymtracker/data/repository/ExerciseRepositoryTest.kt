package com.jacopo.mygymtracker.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jacopo.mygymtracker.data.createTestDatabase
import com.jacopo.mygymtracker.data.exerciseRepository
import com.jacopo.mygymtracker.data.library.ExerciseLibrary
import com.jacopo.mygymtracker.data.libraryExercise
import com.jacopo.mygymtracker.data.local.AppDatabase
import com.jacopo.mygymtracker.data.newExercise
import com.jacopo.mygymtracker.data.routineOf
import com.jacopo.mygymtracker.data.withAllSetsCompleted
import com.jacopo.mygymtracker.domain.model.Category
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.PlannedSet
import com.jacopo.mygymtracker.domain.model.TrackingType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExerciseRepositoryTest {

    private val pullUp = libraryExercise("0001", "Pull Up", "Pullups", category = Category.BACK)

    private lateinit var database: AppDatabase
    private lateinit var exercises: ExerciseRepository
    private lateinit var routines: RoutineRepository
    private lateinit var workouts: WorkoutRepository

    @Before
    fun setUp() {
        database = createTestDatabase()
        exercises = database.exerciseRepository(ExerciseLibrary(listOf(pullUp)))
        routines = RoutineRepository(database)
        workouts = WorkoutRepository(database)
    }

    @After
    fun tearDown() = database.close()

    @Test
    fun saveExercise_rejectsDuplicateNameIgnoringCase() = runTest {
        assertTrue(exercises.saveExercise(newExercise("Bench Press")))

        assertFalse(exercises.saveExercise(newExercise("  bench press ")))
        assertEquals(1, exercises.observeCatalog().first().size)
    }

    @Test
    fun saveExercise_collapsesSpacesSoTheyCantMakeADuplicate() = runTest {
        assertTrue(exercises.saveExercise(newExercise(" Bench   Press ")))

        assertFalse(exercises.saveExercise(newExercise("bench  press")))
        assertEquals(listOf("Bench Press"), exercises.observeCatalog().first().map { it.name })
    }

    @Test
    fun saveRoutine_linksANewExerciseWithExtraSpacesToTheCatalogEntry() = runTest {
        exercises.saveExercise(newExercise("Bench Press"))

        routines.saveRoutine(routineOf("Push", newExercise("bench  press") to emptyList()))

        assertEquals(listOf("Bench Press"), exercises.observeCatalog().first().map { it.name })
    }

    @Test
    fun saveExercise_renameAppliesToRoutines() = runTest {
        val routineId = routines.saveRoutine(routineOf("Push", newExercise("Bench") to emptyList()))
        val bench = catalogEntry("Bench")

        assertTrue(exercises.saveExercise(bench.copy(name = "Bench Press", category = Category.CHEST)))

        val linked = routines.getRoutine(routineId)!!.exercises.single().exercise
        assertEquals(Exercise(bench.id, "Bench Press", Category.CHEST), linked)
    }

    @Test
    fun saveExercise_keepingOwnNameIsNotADuplicate() = runTest {
        exercises.saveExercise(newExercise("Squat"))
        val squat = catalogEntry("Squat")

        assertTrue(exercises.saveExercise(squat.copy(name = "SQUAT", category = Category.LEGS)))
        assertEquals("SQUAT", catalogEntry("SQUAT").name)
    }

    @Test
    fun observeExercise_emitsCurrentEntryOrNull() = runTest {
        exercises.saveExercise(newExercise("Bench"))
        val bench = catalogEntry("Bench")
        exercises.saveExercise(bench.copy(name = "Bench Press"))

        assertEquals("Bench Press", exercises.observeExercise(bench.id!!).first()?.name)
        assertNull(exercises.observeExercise(bench.id + 1).first())
    }

    @Test
    fun deleteExercise_onlyWhenUnused() = runTest {
        exercises.saveExercise(newExercise("Unused"))
        routines.saveRoutine(routineOf("Push", newExercise("In routine") to emptyList()))
        val unused = catalogEntry("Unused")
        val inRoutine = catalogEntry("In routine")

        assertFalse(exercises.deleteExercise(inRoutine.id!!))
        assertTrue(exercises.deleteExercise(unused.id!!))
        assertEquals(listOf("In routine"), exercises.observeCatalog().first().map { it.name })
    }

    @Test
    fun deleteExercise_blockedByWorkoutHistoryAfterRoutineIsGone() = runTest {
        val routineId = routines.saveRoutine(routineOf("Push", newExercise("Squat") to emptyList()))
        val workoutId = workouts.startWorkout(routines.getRoutine(routineId)!!)!!
        routines.deleteRoutine(routineId)
        val squat = catalogEntry("Squat")

        assertTrue(exercises.isInUse(squat.id!!))
        assertFalse(exercises.deleteExercise(squat.id))

        workouts.deleteWorkout(workoutId)
        assertTrue(exercises.deleteExercise(squat.id))
    }

    @Test
    fun linkLibrary_renamesAndCategorisesAMatchingExerciseKeepingTheUsersSettings() = runTest {
        exercises.saveExercise(
            Exercise(name = "pull-up", category = Category.OTHER, trackingType = TrackingType.REPS, note = "Slow"),
        )

        exercises.linkLibrary()

        val linked = exercises.observeCatalog().first().single()
        assertEquals(
            Exercise(linked.id, "Pull Up", Category.BACK, TrackingType.REPS, note = "Slow", libraryId = "0001"),
            linked,
        )
    }

    @Test
    fun linkLibrary_mergesExercisesMatchingOneEntryIntoTheOneWithMostHistory() = runTest {
        val sets = listOf(PlannedSet(5, 50.0))
        val routineId = routines.saveRoutine(routineOf("Back", newExercise("Pullups") to sets))
        val sessionId = workouts.startWorkout(routines.getRoutine(routineId)!!)!!
        workouts.finishWorkout(workouts.getWorkout(sessionId)!!.withAllSetsCompleted())
        val withHistory = catalogEntry("Pullups")
        exercises.saveExercise(newExercise("Pull-up").copy(note = "Wide grip"))
        val otherRoutineId = routines.saveRoutine(routineOf("Pull", catalogEntry("Pull-up") to sets))

        exercises.linkLibrary()

        val merged = exercises.observeCatalog().first().single()
        assertEquals(withHistory.id, merged.id)
        assertEquals("Pull Up", merged.name)
        assertEquals("Wide grip", merged.note)
        assertEquals(merged, routines.getRoutine(otherRoutineId)!!.exercises.single().exercise)
        assertEquals(1, workouts.observeExerciseHistory(merged.id!!).first().size)
    }

    @Test
    fun linkLibrary_doesNotMergeAnExerciseOfAnotherTrackingType() = runTest {
        exercises.saveExercise(newExercise("Pull-up"))
        exercises.saveExercise(newExercise("Pullups").copy(trackingType = TrackingType.DURATION))

        exercises.linkLibrary()

        val catalog = exercises.observeCatalog().first()
        assertEquals(listOf("Pull Up", "Pullups"), catalog.map { it.name })
        assertEquals(listOf("0001", null), catalog.map { it.libraryId })
    }

    @Test
    fun linkLibrary_leavesExercisesNotInTheLibraryAlone() = runTest {
        exercises.saveExercise(newExercise("Pull down corda"))

        exercises.linkLibrary()

        val custom = exercises.observeCatalog().first().single()
        assertEquals("Pull down corda", custom.name)
        assertNull(custom.libraryId)
    }

    @Test
    fun linkLibrary_keepsTheNameTheUserGaveALinkedExercise() = runTest {
        val linked = exercises.materialise(pullUp)
        exercises.saveExercise(linked.copy(name = "Trazioni"))
        exercises.saveExercise(newExercise("Pull Up"))

        exercises.linkLibrary()

        assertEquals(listOf(linked.copy(name = "Trazioni")), exercises.observeCatalog().first())
    }

    @Test
    fun linkLibrary_waitsWhileAWorkoutIsInProgress() = runTest {
        val routineId = routines.saveRoutine(routineOf("Back", newExercise("pull-up") to listOf(PlannedSet(5, 50.0))))
        workouts.startWorkout(routines.getRoutine(routineId)!!)

        exercises.linkLibrary()

        assertNull(catalogEntry("pull-up").libraryId)
    }

    @Test
    fun materialise_reusesTheExerciseWithTheEntryNameOrAddsOne() = runTest {
        exercises.saveExercise(newExercise("pull up"))
        val existing = catalogEntry("pull up")

        assertEquals(existing.copy(libraryId = "0001"), exercises.materialise(pullUp))
        assertEquals(existing.copy(libraryId = "0001"), exercises.materialise(pullUp))
        database.exerciseDao().deleteAll()
        val added = exercises.materialise(pullUp)
        assertEquals(Exercise(added.id, "Pull Up", Category.BACK, libraryId = "0001"), added)
        assertEquals(listOf(added), exercises.observeCatalog().first())
    }

    @Test
    fun materialise_returnsTheSameNameExerciseLinkedToAnotherEntryAsIs() = runTest {
        val linked = exercises.materialise(pullUp)
        exercises.saveExercise(linked.copy(name = "Chin Up"))
        val chinUp = libraryExercise("0002", "Chin Up", category = Category.BACK)

        assertEquals(linked.copy(name = "Chin Up"), exercises.materialise(chinUp))
        assertEquals(listOf(linked.copy(name = "Chin Up")), exercises.observeCatalog().first())
    }

    private suspend fun catalogEntry(name: String): Exercise =
        exercises.observeCatalog().first().single { it.name == name }

}
