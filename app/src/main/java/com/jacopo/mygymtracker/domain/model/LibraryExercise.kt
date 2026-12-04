package com.jacopo.mygymtracker.domain.model

/**
 * A read-only entry of the bundled exercise library: the curated hasaneyldrm/exercises-dataset (see `tools/exdb`).
 * Picking one creates ("materialises") a catalog [Exercise] with [Exercise.libraryId] = [id].
 *
 * @property aliases other names that link a user's exercise to this entry, e.g. "Bench Press".
 * @property target the main muscle worked; [secondary] the others.
 * @property gifUrl the animated demo, online; the media is © Gym visual. The still is bundled, see `LibraryThumbnail`.
 */
data class LibraryExercise(
    val id: String,
    val name: String,
    val aliases: List<String>,
    val category: Category,
    val trackingType: TrackingType,
    val isBarbell: Boolean,
    val target: String,
    val secondary: List<String>,
    val steps: List<String>,
    val gifUrl: String,
)

/** The catalog exercise this entry becomes when picked; `id` is `null` until it is persisted. */
fun LibraryExercise.toExercise(): Exercise = Exercise(
    name = name,
    category = category,
    trackingType = trackingType,
    isBarbell = isBarbell,
    libraryId = id,
)
