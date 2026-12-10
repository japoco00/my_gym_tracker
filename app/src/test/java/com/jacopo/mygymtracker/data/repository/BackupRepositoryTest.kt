package com.jacopo.mygymtracker.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jacopo.mygymtracker.data.InMemoryPreferencesDataStore
import com.jacopo.mygymtracker.data.backup.BackupFile
import com.jacopo.mygymtracker.data.createTestDatabase
import com.jacopo.mygymtracker.data.exerciseRepository
import com.jacopo.mygymtracker.data.library.ExerciseLibrary
import com.jacopo.mygymtracker.data.libraryExercise
import com.jacopo.mygymtracker.data.local.AppDatabase
import com.jacopo.mygymtracker.data.local.entity.BodyWeightEntity
import com.jacopo.mygymtracker.data.mapper.toDomain
import com.jacopo.mygymtracker.data.newExercise
import com.jacopo.mygymtracker.data.routineOf
import com.jacopo.mygymtracker.data.withAllSetsCompleted
import com.jacopo.mygymtracker.domain.model.Category
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.PlannedSet
import com.jacopo.mygymtracker.domain.model.SetType
import com.jacopo.mygymtracker.domain.model.ThemeMode
import com.jacopo.mygymtracker.domain.model.TrackingType
import com.jacopo.mygymtracker.domain.model.UserSettings
import com.jacopo.mygymtracker.domain.model.WeightUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
class BackupRepositoryTest {

    private val databases = mutableListOf<AppDatabase>()

    private lateinit var app: TestApp

    @Before
    fun setUp() {
        app = TestApp()
    }

    @After
    fun tearDown() = databases.forEach { it.close() }

    @Test
    fun importingAnExport_rebuildsTheSameData() = runTest {
        app.fill()
        val exported = app.backup.exportJson()

        val restored = TestApp()
        assertEquals(ImportResult.IMPORTED, restored.backup.importJson(exported))

        assertEquals(exported, restored.backup.exportJson())
        // A setting the export forgets would match in both files, so compare the settings themselves too.
        assertEquals(app.settings.observeSettings().first(), restored.settings.observeSettings().first())
    }

    @Test
    fun aVersion1File_importsWithDefaultsForLaterSettings() = runTest {
        app.fill()
        val exported = Json.parseToJsonElement(app.backup.exportJson()).jsonObject
        val v1Keys = setOf("weightUnit", "restSeconds", "plates")
        val v1Settings = JsonObject(exported.getValue("settings").jsonObject.filterKeys { it in v1Keys })
        val v1 = JsonObject(exported + mapOf("formatVersion" to JsonPrimitive(1), "settings" to v1Settings))

        val restored = TestApp()
        assertEquals(ImportResult.IMPORTED, restored.backup.importJson(v1.toString()))

        val defaults = UserSettings()
        val expected = app.settings.observeSettings().first().copy(
            barWeights = defaults.barWeights,
            themeMode = defaults.themeMode,
            dynamicColor = defaults.dynamicColor,
            seedColor = defaults.seedColor,
            autoStartRest = defaults.autoStartRest,
            keepScreenOn = defaults.keepScreenOn,
            name = defaults.name,
        )
        assertEquals(expected, restored.settings.observeSettings().first())
    }

    @Test
    fun import_replacesWhatWasThere() = runTest {
        app.fill()
        val exported = app.backup.exportJson()
        app.routines.saveRoutine(routineOf("Arms", newExercise("Curl") to listOf(PlannedSet(reps = 10))))

        assertEquals(ImportResult.IMPORTED, app.backup.importJson(exported))

        assertEquals(listOf("Push"), app.routines.observeRoutines().first().map { it.name })
        assertEquals(listOf("Plank", "Squat"), app.database.exerciseDao().getAll().map { it.name })
    }

    @Test
    fun invalidFiles_areRefusedAndChangeNothing() = runTest {
        app.fill()
        val exported = app.backup.exportJson()
        val backup = Json.decodeFromString<BackupFile>(exported)
        val invalid = listOf("not a backup") + listOf(
            backup.copy(formatVersion = BackupFile.CURRENT_FORMAT_VERSION + 1),
            backup.copy(exercises = backup.exercises.filter { it.name != "Squat" }),
            backup.copy(exercises = backup.exercises + backup.exercises.first().copy(name = "SQUAT")),
            backup.copy(exercises = backup.exercises + backup.exercises.first().copy(name = " squat ")),
            backup.copy(exercises = backup.exercises + backup.exercises.first().copy(name = "  ")),
            backup.copy(exercises = backup.exercises.map { it.copy(libraryId = "0043") }),
        ).map { Json.encodeToString(it) }

        invalid.forEach { assertEquals(ImportResult.INVALID_FILE, app.backup.importJson(it)) }

        assertEquals(exported, app.backup.exportJson())
    }

    @Test
    fun import_normalizesExerciseNames() = runTest {
        app.fill()
        val exported = app.backup.exportJson().replace("\"Squat\"", "\"  Squat \"")

        val restored = TestApp()
        assertEquals(ImportResult.IMPORTED, restored.backup.importJson(exported))

        assertEquals(listOf("Plank", "Squat"), restored.database.exerciseDao().getAll().map { it.name })
        assertEquals(app.backup.exportJson(), restored.backup.exportJson())
    }

    @Test
    fun import_isRefusedWhileAWorkoutIsInProgress() = runTest {
        app.fill()
        val exported = app.backup.exportJson()
        app.workouts.startWorkout(app.routines.observeRoutines().first().single())

        assertEquals(ImportResult.WORKOUT_IN_PROGRESS, app.backup.importJson(exported))

        assertEquals("Push", app.workouts.observeActiveWorkout().first()?.routineName)
    }

    @Test
    fun strongImport_addsNewWorkoutsOnce_andMatchesTheCatalogByName() = runTest {
        app.fill()
        val csv = "Date,Workout Name,Duration,Exercise Name,Set Order,Weight,Reps,Seconds\n" +
            "2024-05-01 18:30:00,Legs,1h,SQUAT,1,100,5,0\n" +
            "2024-05-01 18:30:00,Legs,1h,Lunge,1,20,10,0\n"

        repeat(2) { assertEquals(ImportResult.IMPORTED, app.backup.importStrongCsv(csv, WeightUnit.KG, ZoneOffset.UTC)) }

        val workouts = app.database.workoutDao().getFinishedWithExercises().map { it.toDomain() }
        assertEquals(listOf("Push", "Legs"), workouts.map { it.routineName })
        assertEquals(listOf("Squat", "Lunge"), workouts.last().exercises.map { it.exercise.name })
        assertEquals(listOf("Lunge", "Plank", "Squat"), app.database.exerciseDao().getAll().map { it.name })
    }

    @Test
    fun strongImport_isRefusedWhileAWorkoutIsInProgress() = runTest {
        app.fill()
        app.workouts.startWorkout(app.routines.observeRoutines().first().single())
        val csv = "Date,Workout Name,Duration,Exercise Name,Set Order,Weight,Reps,Seconds\n" +
            "2024-05-01 18:30:00,Legs,1h,Lunge,1,20,10,0\n"

        assertEquals(ImportResult.WORKOUT_IN_PROGRESS, app.backup.importStrongCsv(csv, WeightUnit.KG, ZoneOffset.UTC))

        assertEquals(listOf("Push"), app.database.workoutDao().getFinishedWithExercises().map { it.toDomain().routineName })
        assertEquals(listOf("Plank", "Squat"), app.database.exerciseDao().getAll().map { it.name })
    }

    @Test
    fun imports_linkTheirExercisesToTheLibrary() = runTest {
        val library = ExerciseLibrary(listOf(libraryExercise("0100", "Lunge", "Lunges")))
        val source = TestApp()
        source.routines.saveRoutine(routineOf("Legs", newExercise("Lunges") to emptyList()))
        val restored = TestApp(library)
        val csv = "Date,Workout Name,Duration,Exercise Name,Set Order,Weight,Reps,Seconds\n" +
            "2024-05-01 18:30:00,Legs,1h,Lunges,1,20,10,0\n"
        val strongImported = TestApp(library)

        assertEquals(ImportResult.IMPORTED, restored.backup.importJson(source.backup.exportJson()))
        assertEquals(ImportResult.IMPORTED, strongImported.backup.importStrongCsv(csv, WeightUnit.KG, ZoneOffset.UTC))

        for (imported in listOf(restored, strongImported)) {
            val lunge = imported.database.exerciseDao().getAll().single()
            assertEquals("Lunge" to "0100", lunge.name to lunge.libraryId)
        }
    }

    /** One app's worth of storage: a fresh database and settings, and [library] for linking exercises. */
    private inner class TestApp(library: ExerciseLibrary = ExerciseLibrary(emptyList())) {
        val database = createTestDatabase().also { databases += it }
        val settings = SettingsRepository(InMemoryPreferencesDataStore())
        val routines = RoutineRepository(database)
        val workouts = WorkoutRepository(database)
        val backup = BackupRepository(
            database = database,
            exerciseRepository = database.exerciseRepository(library),
            settingsRepository = settings,
            contentResolver = ApplicationProvider.getApplicationContext<Context>().contentResolver,
        )

        /** Every field away from its default, so a field lost on the way shows up in the export. */
        suspend fun fill() {
            settings.update { current ->
                UserSettings(
                    weightUnit = WeightUnit.LB,
                    restSeconds = 120,
                    plates = current.plates + (WeightUnit.KG to WeightUnit.KG.defaultPlates - 25.0),
                    barWeights = current.barWeights + (WeightUnit.KG to 15.0),
                    themeMode = ThemeMode.DARK,
                    dynamicColor = false,
                    seedColor = 0xFF2E7D32.toInt(),
                    autoStartRest = false,
                    keepScreenOn = false,
                    name = "Jacopo",
                )
            }
            val squat = Exercise(name = "Squat", category = Category.LEGS, note = "High bar", isBarbell = true, libraryId = "0043")
            val plank = newExercise("Plank", Category.CORE).copy(trackingType = TrackingType.DURATION)
            val routine = routineOf(
                "Push",
                squat to listOf(
                    PlannedSet(reps = 5, weightKg = 60.0, type = SetType.WARM_UP),
                    PlannedSet(reps = 5, weightKg = 100.0),
                ),
                plank to listOf(PlannedSet(durationSeconds = 60)),
            ).let { routine ->
                routine.copy(
                    note = "Heavy day",
                    exercises = routine.exercises.map { it.copy(restSeconds = 180, supersetId = 1) },
                )
            }
            routines.saveRoutine(routine)
            val sessionId = workouts.startWorkout(routines.observeRoutines().first().single(), Instant.ofEpochMilli(1_000))!!
            val workout = workouts.getWorkout(sessionId)!!.withAllSetsCompleted()
            val rated = workout.copy(
                note = "Felt strong",
                exercises = workout.exercises.map { e -> e.copy(sets = e.sets.map { it.copy(rpe = 8.5) }, note = "Belt on") },
            )
            workouts.finishWorkout(rated, Instant.ofEpochMilli(2_000))
            database.bodyWeightDao().upsert(BodyWeightEntity(dateEpochDay = 20_000, weightKg = 80.5))
        }
    }
}
