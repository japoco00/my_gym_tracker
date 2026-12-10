package com.jacopo.mygymtracker.data.backup

import com.jacopo.mygymtracker.domain.model.Category
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.LoggedSet
import com.jacopo.mygymtracker.domain.model.SetType
import com.jacopo.mygymtracker.domain.model.TrackingType
import com.jacopo.mygymtracker.domain.model.WeightUnit
import com.jacopo.mygymtracker.domain.model.WorkoutExercise
import com.jacopo.mygymtracker.domain.model.WorkoutSession
import java.time.DateTimeException
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException

/**
 * Reads a CSV exported by the Strong app: one row per set, with the workout's date, name and duration repeated on each.
 * Columns are found by header name, since Strong's layout varies between versions:
 * - older: `Workout Name`, `Duration` (`1h 5m`), `Exercise Name`, `Set Order`, `Seconds`, `Notes`;
 * - Android writes `;` and decimal commas, and units in headers, e.g. `Weight (kg)` and `Duration (sec)`;
 * - newer: `Workout`, `Workout Duration (s)`, `Exercise`, `Set`, `Duration (s)`, `Exercise Notes`, and a `Timezone`.
 *
 * Weights are in [unit] unless the header names one; dates are in the file's timezone, else [zone]. Rest timer and
 * note rows are skipped, as are sets with neither reps nor seconds; distances are dropped, since the app doesn't track
 * them. Workout and exercise notes stay with the workout they were written in; an exercise with several notes there
 * gets them one per line. Each exercise carries a guess of its category and tracking type, used only if the catalog
 * doesn't have it yet. Returns `null` when [text] isn't a Strong export.
 */
fun strongCsvToWorkouts(text: String, unit: WeightUnit, zone: ZoneId): List<WorkoutSession>? {
    val content = text.removePrefix("\uFEFF")
    val rows = readCsv(content, delimiter = if (';' in content.substringBefore('\n')) ';' else ',')
    val header = rows.firstOrNull()?.map { it.trim().lowercase() } ?: return null
    fun column(vararg names: String) = header.indexOfFirst { it in names }.takeIf { it >= 0 }
    val date = column("date") ?: return null
    val workoutName = column("workout name", "workout") ?: return null
    val exerciseName = column("exercise name", "exercise") ?: return null
    val setOrder = column("set order", "set") ?: return null
    val weight = header.indexOfFirst { it == "weight" || it.startsWith("weight (") }.takeIf { it >= 0 } ?: return null
    val reps = column("reps") ?: return null
    val duration = column("duration", "duration (sec)", "workout duration (s)")
    val seconds = column("seconds", "duration (s)")
    val rpe = column("rpe")
    val exerciseNotes = column("notes", "exercise notes")
    val workoutNotes = column("workout notes")
    val timezone = column("timezone")
    val weightUnit = when {
        "kg" in header[weight] -> WeightUnit.KG
        "lb" in header[weight] -> WeightUnit.LB
        else -> unit
    }

    fun List<String>.field(index: Int?) = index?.let(::getOrNull)?.trim().orEmpty()
    val records = rows.drop(1).filter { it.size > 1 }

    /** Note rows count too, so this reads every record rather than only the sets. */
    fun <K> notesBy(index: Int?, key: List<String>.() -> K): Map<K, String> = records
        .filter { it.field(index).isNotEmpty() }
        .groupBy(key) { it.field(index) }
        .mapValues { (_, texts) -> texts.distinct().joinToString("\n") }
    val workoutNoteByKey = notesBy(workoutNotes) { field(date) to field(workoutName) }
    val exerciseNoteByKey = notesBy(exerciseNotes) { Triple(field(date), field(workoutName), field(exerciseName)) }
    val sets = records.mapNotNull { row ->
        val type = when (row.field(setOrder)) {
            "W" -> SetType.WARM_UP
            "D" -> SetType.DROP
            "F" -> SetType.FAILURE
            else -> SetType.NORMAL.takeIf { row.field(setOrder).toIntOrNull() != null }
        } ?: return@mapNotNull null
        val set = LoggedSet(
            reps = row.field(reps).toNumber().toInt(),
            weightKg = weightUnit.toKg(row.field(weight).toNumber()),
            durationSeconds = row.field(seconds).toNumber().toInt(),
            isCompleted = true,
            type = type,
            rpe = row.field(rpe).toNumber().takeIf { it in 6.0..10.0 },
        )
        if (set.reps == 0 && set.durationSeconds == 0) return@mapNotNull null
        StrongSet(
            date = row.field(date),
            timezone = row.field(timezone),
            workoutName = row.field(workoutName),
            durationSeconds = parseDurationSeconds(row.field(duration)),
            exerciseName = row.field(exerciseName),
            set = set,
        )
    }
    val exercises = sets.groupBy { it.exerciseName }.mapValues { (name, rows) -> exercise(name, rows.map { it.set }) }
    return sets.groupBy { it.date to it.workoutName }.mapNotNull { (key, rows) ->
        val workoutZone = parseZone(rows.first().timezone) ?: zone
        val startedAt = parseDate(key.first)?.atZone(workoutZone)?.toInstant() ?: return@mapNotNull null
        WorkoutSession(
            routineId = null,
            routineName = key.second,
            startedAt = startedAt,
            finishedAt = startedAt.plusSeconds(rows.first().durationSeconds),
            exercises = rows.groupBy { it.exerciseName }.map { (name, exerciseRows) ->
                WorkoutExercise(
                    exercise = exercises.getValue(name),
                    sets = exerciseRows.map { it.set },
                    note = exerciseNoteByKey[Triple(key.first, key.second, name)],
                )
            },
            note = workoutNoteByKey[key],
        )
    }
}

private class StrongSet(
    val date: String,
    val timezone: String,
    val workoutName: String,
    val durationSeconds: Long,
    val exerciseName: String,
    val set: LoggedSet,
)

/** Used only when the catalog has no exercise with this name: the tracking type follows what the sets logged. */
private fun exercise(name: String, sets: List<LoggedSet>) = Exercise(
    name = name,
    category = Category.OTHER,
    trackingType = when {
        sets.all { it.reps == 0 } -> TrackingType.DURATION
        sets.all { it.weightKg == 0.0 } -> TrackingType.REPS
        else -> TrackingType.WEIGHT_REPS
    },
    isBarbell = "(barbell)" in name.lowercase(),
)

/** `yyyy-MM-dd HH:mm[:ss]`, local time. */
private fun parseDate(text: String): LocalDateTime? = try {
    LocalDateTime.parse(text.replace(' ', 'T'))
} catch (e: DateTimeParseException) {
    null
}

/** Strong writes e.g. `Europe/Rome (+01:00) [device]`; only the region ID matters. */
private fun parseZone(text: String): ZoneId? = try {
    ZoneId.of(text.substringBefore(' '))
} catch (e: DateTimeException) {
    null
}

/** Plain seconds (`Duration (sec)`), or Strong's `1h 5m` style. */
private fun parseDurationSeconds(text: String): Long =
    text.replace(',', '.').toDoubleOrNull()?.toLong()
        ?: Regex("""(\d+)\s*([hms])""").findAll(text).sumOf { match ->
            val amount = match.groupValues[1].toLong()
            when (match.groupValues[2]) {
                "h" -> amount * 3600
                "m" -> amount * 60
                else -> amount
            }
        }

/** Blank or unreadable counts as 0; accepts a decimal comma. */
private fun String.toNumber(): Double = replace(',', '.').toDoubleOrNull() ?: 0.0

/** RFC 4180: quoted fields may hold the [delimiter], line breaks and doubled quotes. */
private fun readCsv(text: String, delimiter: Char): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val field = StringBuilder()
    var quoted = false
    var i = 0
    while (i < text.length) {
        val c = text[i]
        when {
            quoted && c == '"' && text.getOrNull(i + 1) == '"' -> field.append(c).also { i++ }
            c == '"' -> quoted = !quoted
            quoted -> field.append(c)
            c == delimiter -> row += field.toString().also { field.clear() }
            c == '\n' -> {
                row += field.toString().also { field.clear() }
                rows += row
                row = mutableListOf()
            }
            c != '\r' -> field.append(c)
        }
        i++
    }
    if (field.isNotEmpty() || row.isNotEmpty()) rows += row + field.toString()
    return rows
}
