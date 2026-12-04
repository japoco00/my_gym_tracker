package com.jacopo.mygymtracker.data.library

import com.jacopo.mygymtracker.domain.model.Category
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.LibraryExercise
import com.jacopo.mygymtracker.domain.model.TrackingType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.InputStream

/** The bundled exercise library (`assets/exdb/library.json`, written by `tools/exdb/build_library.py`). */
class ExerciseLibrary(val entries: List<LibraryExercise>) {

    private val byId = entries.associateBy { it.id }

    /** Match keys of every entry's name and aliases, in [entries] order. */
    private val keys = entries.map { entry -> (listOf(entry.name) + entry.aliases).map(::key) }

    private val byKey = entries.indices.flatMap { i -> keys[i].map { it to entries[i] } }.toMap()

    fun byId(id: String): LibraryExercise? = byId[id]

    /** The entry [exercise] comes from, if any. */
    fun entryOf(exercise: Exercise): LibraryExercise? = exercise.libraryId?.let(::byId)

    /** The entry [name] is the name or an alias of, ignoring case and punctuation: "push-up" matches "Push Up". */
    fun match(name: String): LibraryExercise? = byKey[key(name)]

    /**
     * Entries with a name or alias containing every word of [query], ignoring case and punctuation:
     * "pullup" finds "Pull Up", "dumbbell curl" finds "Incline Curl (Dumbbell)".
     * Exact names or aliases come first ("bench press" → "Bench Press (Barbell)"), then names starting with the
     * query, then shorter names.
     */
    fun search(query: String): List<LibraryExercise> {
        val words = queryKeys(query)
        if (words.isEmpty()) return emptyList()
        val whole = words.joinToString("")
        return entries.indices
            .filter { i -> keys[i].any { k -> words.all { it in k } } }
            .sortedWith(
                compareBy(
                    { i -> whole !in keys[i] },
                    { i -> keys[i].none { it.startsWith(whole) } },
                    { i -> entries[i].name.length },
                    { i -> entries[i].name },
                ),
            )
            .map { entries[it] }
    }

    companion object {
        /** Match key: lowercase letters, digits and °. Twin of `key` in `tools/exdb/build_library.py`. */
        fun key(name: String): String = name.lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it == '°' }

        /** The match keys of the words of a search [query]; a name matches when its [key] contains them all. */
        fun queryKeys(query: String): List<String> = query.split(' ').map(::key).filter { it.isNotEmpty() }

        fun parse(input: InputStream): ExerciseLibrary {
            val file = input.bufferedReader().use { Json.decodeFromString<LibraryFile>(it.readText()) }
            val media = "https://raw.githubusercontent.com/hasaneyldrm/exercises-dataset/${file.source}"
            return ExerciseLibrary(
                entries = file.entries.map {
                    LibraryExercise(
                        id = it.id,
                        name = it.name,
                        aliases = it.aliases,
                        category = it.category,
                        trackingType = it.tracking,
                        isBarbell = it.barbell,
                        target = it.target,
                        secondary = it.secondary,
                        steps = it.steps,
                        imageUrl = "$media/images/${it.media}.jpg",
                        gifUrl = "$media/videos/${it.media}.gif",
                    )
                },
            )
        }
    }
}

/**
 * [version] changes with the content, for telling builds apart; [source] is the pinned upstream commit the media is
 * fetched from.
 */
@Serializable
private class LibraryFile(val version: String, val source: String, val entries: List<LibraryEntry>)

@Serializable
private class LibraryEntry(
    val id: String,
    val name: String,
    val aliases: List<String>,
    val category: Category,
    val tracking: TrackingType,
    val barbell: Boolean,
    val target: String,
    val secondary: List<String>,
    val steps: List<String>,
    val media: String,
)
