package com.jacopo.mygymtracker.domain.model

/**
 * A reusable exercise from the global catalog.
 *
 * @property id catalog id, or `null` if the exercise has not been persisted yet.
 * @property isBarbell loaded with plates, so the set editor shows the plates per side.
 */
data class Exercise(
    val id: Int? = null,
    val name: String,
    val category: Category,
    val trackingType: TrackingType = TrackingType.WEIGHT_REPS,
    val note: String? = null,
    val isBarbell: Boolean = false,
)

/**
 * [name] as the catalog stores it: trimmed, each run of whitespace collapsed to one space. The catalog holds
 * one exercise per name in this form, ignoring case ([isSameExerciseName]).
 */
fun normalizeExerciseName(name: String): String = name.trim().replace(Whitespace, " ")

/** Whether [a] and [b] name the same catalog exercise. */
fun isSameExerciseName(a: String, b: String): Boolean =
    normalizeExerciseName(a).equals(normalizeExerciseName(b), ignoreCase = true)

private val Whitespace = Regex("\\s+")