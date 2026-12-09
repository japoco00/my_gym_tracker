package com.jacopo.mygymtracker.ui.components

/**
 * Pairs the exercise [key] with [withKey] in a superset. If only [withKey] is in one, [key] joins it;
 * otherwise [withKey] joins [key]'s superset, or a new one. The exercise joining moves right after the
 * superset's last member, so the superset reads as one block. Unchanged if either key is missing, or if
 * they're already together.
 */
fun List<ExerciseUiState>.linkSuperset(key: String, withKey: String): List<ExerciseUiState> {
    val exercise = find { it.key == key } ?: return this
    val other = find { it.key == withKey } ?: return this
    if (key == withKey || (exercise.supersetId != null && exercise.supersetId == other.supersetId)) return this
    val supersetId = exercise.supersetId ?: other.supersetId ?: newSupersetId()
    val joiningKey = if (exercise.supersetId == null && other.supersetId != null) key else withKey
    return map { if (it.key == key || it.key == withKey) it.copy(supersetId = supersetId) else it }
        .moveAfterSuperset(joiningKey, supersetId)
        .withoutLoneSupersets()
}

/**
 * Takes the exercise [key] out of its superset. If the superset goes on without it, the exercise moves
 * right after it, so the superset stays one block; a pair is simply undone.
 */
fun List<ExerciseUiState>.unlinkSuperset(key: String): List<ExerciseUiState> {
    val supersetId = find { it.key == key }?.supersetId ?: return this
    val unlinked = updateExercise(key) { it.copy(supersetId = null) }.withoutLoneSupersets()
    return if (unlinked.any { it.supersetId == supersetId }) unlinked.moveAfterSuperset(key, supersetId) else unlinked
}

/** Removes the exercise [key]; a superset it leaves with a single exercise is undone. */
fun List<ExerciseUiState>.removeExercise(key: String): List<ExerciseUiState> =
    filterNot { it.key == key }.withoutLoneSupersets()

/** The exercises [key] can be paired with in a superset: all the others but those already in its superset. */
fun List<ExerciseUiState>.supersetCandidates(key: String): List<ExerciseUiState> {
    val exercise = find { it.key == key } ?: return emptyList()
    return filter { it.key != key && (exercise.supersetId == null || it.supersetId != exercise.supersetId) }
}

private fun List<ExerciseUiState>.newSupersetId(): Int = (mapNotNull { it.supersetId }.maxOrNull() ?: 0) + 1

private fun List<ExerciseUiState>.moveAfterSuperset(key: String, supersetId: Int): List<ExerciseUiState> {
    val moving = first { it.key == key }
    val others = filterNot { it.key == key }
    val at = others.indexOfLast { it.supersetId == supersetId } + 1
    return others.toMutableList().apply { add(at, moving) }
}

/** A superset of one isn't one: its exercise goes back to being done on its own. */
private fun List<ExerciseUiState>.withoutLoneSupersets(): List<ExerciseUiState> {
    val sizes = groupingBy { it.supersetId }.eachCount()
    return map { if (it.supersetId != null && sizes[it.supersetId] == 1) it.copy(supersetId = null) else it }
}
