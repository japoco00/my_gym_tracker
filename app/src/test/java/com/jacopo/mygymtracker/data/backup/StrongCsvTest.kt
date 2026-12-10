package com.jacopo.mygymtracker.data.backup

import com.jacopo.mygymtracker.domain.model.Category
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.LoggedSet
import com.jacopo.mygymtracker.domain.model.SetType
import com.jacopo.mygymtracker.domain.model.TrackingType
import com.jacopo.mygymtracker.domain.model.WeightUnit
import com.jacopo.mygymtracker.domain.model.WorkoutExercise
import com.jacopo.mygymtracker.domain.model.WorkoutSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class StrongCsvTest {

    @Test
    fun readsAnIosExport_inTheChosenUnit() {
        val csv = listOf(
            "Date,Workout Name,Duration,Exercise Name,Set Order,Weight,Reps,Distance,Seconds,Notes,Workout Notes,RPE",
            "2024-05-01 18:30:00,\"Push, heavy\",1h 5m,\"Bench Press (Barbell)\",W,45,10,0,0,\"Wide grip,\n\"\"slow\"\"\",,",
            "2024-05-01 18:30:00,\"Push, heavy\",1h 5m,\"Bench Press (Barbell)\",1,135,5,0,0,,,8.5",
            "2024-05-01 18:30:00,\"Push, heavy\",1h 5m,\"Bench Press (Barbell)\",Rest Timer,0,0,0,90,,,",
            "2024-05-01 18:30:00,\"Push, heavy\",1h 5m,Plank,1,0,0,0,60,,Deload week,",
            "2024-05-03 09:00:00,Legs,45m,Running,1,0,0,5,0,,,",
            "2024-05-03 09:00:00,Legs,45m,Pull Up,1,0,8,0,0,,,",
        ).joinToString("\n")

        val workouts = strongCsvToWorkouts(csv, WeightUnit.LB, ZoneOffset.UTC)

        val start = Instant.parse("2024-05-01T18:30:00Z")
        val legsStart = Instant.parse("2024-05-03T09:00:00Z")
        val bench = Exercise(name = "Bench Press (Barbell)", category = Category.OTHER, isBarbell = true)
        val plank = Exercise(name = "Plank", category = Category.OTHER, trackingType = TrackingType.DURATION)
        val pullUp = Exercise(name = "Pull Up", category = Category.OTHER, trackingType = TrackingType.REPS)
        assertEquals(
            listOf(
                WorkoutSession(
                    routineId = null,
                    routineName = "Push, heavy",
                    startedAt = start,
                    finishedAt = start.plusSeconds(3900),
                    exercises = listOf(
                        WorkoutExercise(
                            bench,
                            listOf(
                                LoggedSet(reps = 10, weightKg = WeightUnit.LB.toKg(45.0), isCompleted = true, type = SetType.WARM_UP),
                                LoggedSet(reps = 5, weightKg = WeightUnit.LB.toKg(135.0), isCompleted = true, rpe = 8.5),
                            ),
                            note = "Wide grip,\n\"slow\"",
                        ),
                        WorkoutExercise(plank, listOf(LoggedSet(durationSeconds = 60, isCompleted = true))),
                    ),
                    note = "Deload week",
                ),
                WorkoutSession(
                    routineId = null,
                    routineName = "Legs",
                    startedAt = legsStart,
                    finishedAt = legsStart.plusSeconds(2700),
                    exercises = listOf(WorkoutExercise(pullUp, listOf(LoggedSet(reps = 8, isCompleted = true)))),
                ),
            ),
            workouts,
        )
    }

    @Test
    fun readsAnAndroidExport_withUnitsInTheHeader() {
        val csv = "Workout #;Date;Workout Name;Duration (sec);Exercise Name;Set Order;Weight (kg);Reps;RPE;Seconds;Notes\r\n" +
            "1;2024-05-01 18:30:00;Push;3900;Squat;1;102,5;5;;0;\r\n"

        val workout = strongCsvToWorkouts(csv, WeightUnit.LB, ZoneOffset.UTC)!!.single()

        assertEquals(Instant.parse("2024-05-01T19:35:00Z"), workout.finishedAt)
        assertEquals(LoggedSet(reps = 5, weightKg = 102.5, isCompleted = true), workout.exercises.single().sets.single())
    }

    @Test
    fun readsANewerExport_inItsOwnTimezone() {
        val csv = "Date,Timezone,Workout,Workout Duration (s),Group,Exercise,Set,Weight (kg),Reps,RPE,Distance (m)," +
            "Duration (s),Rest Timer (s),Workout Notes,Exercise Notes\n" +
            "2021-11-17 14:02:14,Europe/Rome (+01:00) [device],Full 1,3900,,Side Plank,1,,,,,45,90,,No feet\n"

        val workout = strongCsvToWorkouts(csv, WeightUnit.LB, ZoneOffset.UTC)!!.single()

        assertEquals(Instant.parse("2021-11-17T13:02:14Z"), workout.startedAt)
        assertEquals(Instant.parse("2021-11-17T14:07:14Z"), workout.finishedAt)
        assertEquals(
            WorkoutExercise(
                Exercise(name = "Side Plank", category = Category.OTHER, trackingType = TrackingType.DURATION),
                listOf(LoggedSet(durationSeconds = 45, isCompleted = true)),
                note = "No feet",
            ),
            workout.exercises.single(),
        )
    }

    @Test
    fun exerciseNotes_stayInTheirWorkout_oneNotePerLine() {
        val csv = listOf(
            "Date,Workout Name,Duration,Exercise Name,Set Order,Weight,Reps,Distance,Seconds,Notes,Workout Notes,RPE",
            "2024-05-01 18:30:00,Legs,1h,Squat,1,100,5,0,0,Belt on,,",
            "2024-05-01 18:30:00,Legs,1h,Squat,2,100,5,0,0,Knees out,,",
            "2024-05-01 18:30:00,Legs,1h,Squat,3,100,5,0,0,Belt on,,",
            "2024-05-08 18:30:00,Legs,1h,Squat,1,105,5,0,0,,,",
        ).joinToString("\n")

        val workouts = strongCsvToWorkouts(csv, WeightUnit.KG, ZoneOffset.UTC)!!

        assertEquals(listOf("Belt on\nKnees out", null), workouts.map { it.exercises.single().note })
        assertEquals(listOf(null, null), workouts.map { it.exercises.single().exercise.note })
    }

    @Test
    fun otherFiles_areNotStrongExports() {
        assertNull(strongCsvToWorkouts("date,workout,exercise,set,type,weight_kg,reps,duration_s,rpe\r\n", WeightUnit.KG, ZoneOffset.UTC))
        assertNull(strongCsvToWorkouts("", WeightUnit.KG, ZoneOffset.UTC))
    }
}
