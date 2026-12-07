package com.jacopo.mygymtracker.domain.plates

/**
 * The plates to load on each side of the bar, heaviest first.
 *
 * @property remainder the weight per side the plates can't make up; 0 when exact.
 */
data class PlateBreakdown(val plates: List<Double>, val remainder: Double)

/**
 * Splits half of [total] into the [available] plates, each usable any number of times.
 * The bar weighs nothing here: the whole total is plates. Both share one unit.
 *
 * Greedy, heaviest first, like loading by hand: exact for the usual plate sets.
 * At most [MAX_PLATES_PER_SIDE] plates fit on a side; anything beyond goes to the remainder.
 */
fun platesPerSide(total: Double, available: List<Double>): PlateBreakdown {
    var left = total / 2
    val plates = buildList {
        for (plate in available.filter { it > 0 }.sortedDescending()) {
            // The tolerance absorbs the drift of pounds stored as kilograms.
            val count = ((left + TOLERANCE) / plate).toInt().coerceIn(0, MAX_PLATES_PER_SIDE - size)
            repeat(count) { add(plate) }
            left -= plate * count
        }
    }
    return PlateBreakdown(plates, remainder = if (left > TOLERANCE) left else 0.0)
}

const val MAX_PLATES_PER_SIDE = 30

private const val TOLERANCE = 1e-6
