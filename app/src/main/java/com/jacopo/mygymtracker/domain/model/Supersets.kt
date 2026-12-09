package com.jacopo.mygymtracker.domain.model

/**
 * The letter naming each exercise's superset, given their superset ids in order: A for the first superset met,
 * B for the next. Null for an exercise in no superset, or left alone in one, as when its partners' sets all
 * went undone and were dropped.
 */
fun List<Int?>.supersetLetters(): List<Char?> {
    val sizes = filterNotNull().groupingBy { it }.eachCount()
    val letters = HashMap<Int, Char>()
    return map { id ->
        id?.takeIf { sizes.getValue(it) > 1 }?.let { letters.getOrPut(it) { 'A' + letters.size } }
    }
}
