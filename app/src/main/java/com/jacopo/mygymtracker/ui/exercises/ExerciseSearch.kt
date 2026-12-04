package com.jacopo.mygymtracker.ui.exercises

import com.jacopo.mygymtracker.data.library.ExerciseLibrary
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.LibraryExercise

/**
 * One search of your exercises and the library, ignoring case and punctuation: "pullup" finds "Pull-Up",
 * "curl dumbbell" finds "Incline Curl (Dumbbell)". The picker and the Exercises tab share it, so both find the same.
 */
class ExerciseSearch(query: String, catalog: List<Exercise>, library: ExerciseLibrary?) {
    private val words = ExerciseLibrary.queryKeys(query)

    /** Whether the query has no words, so it matches all of yours and no library entry. */
    val isBlank: Boolean = words.isEmpty()

    /** The library entries matching the query, best first. */
    val hits: List<LibraryExercise> = library?.search(query).orEmpty()

    /** Your exercises whose name contains every word of the query, or whose library entry is a hit: aliases count. */
    val mine: List<Exercise> = run {
        val hitIds = hits.mapTo(HashSet()) { it.id }
        catalog.filter { exercise -> words.all { it in ExerciseLibrary.key(exercise.name) } || exercise.libraryId in hitIds }
    }

    /** The [hits] none of your exercises comes from. */
    val libraryOnly: List<LibraryExercise> = run {
        val linked = catalog.mapNotNullTo(HashSet()) { it.libraryId }
        hits.filter { it.id !in linked }
    }
}
