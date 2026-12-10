package com.jacopo.mygymtracker.domain.plates

import com.jacopo.mygymtracker.domain.model.WeightUnit

/** A barbell as loaded by hand: the [bar]'s own weight and the [plates] owned, both in one unit. */
data class BarbellSetup(val bar: Double, val plates: List<Double>) {
    companion object {
        /** A standard bar and a typical gym's plates, in [unit]. */
        fun defaultFor(unit: WeightUnit) = BarbellSetup(unit.defaultBar, unit.defaultPlates)
    }
}

/**
 * The plates to load on each side of the bar, heaviest first.
 *
 * @property remainder the weight per side the plates can't make up; 0 when exact.
 */
data class PlateBreakdown(val plates: List<Double>, val remainder: Double)

/**
 * Splits what [total] puts on top of the bar into the [barbell]'s plates, each usable any number of times.
 * Both share one unit. Null when [total] is lighter than the bar alone; no plates when it is just the bar.
 *
 * Greedy, heaviest first, like loading by hand: exact for the usual plate sets.
 * At most [MAX_PLATES_PER_SIDE] plates fit on a side; anything beyond goes to the remainder.
 */
fun platesPerSide(total: Double, barbell: BarbellSetup): PlateBreakdown? {
    // The tolerance absorbs the drift of pounds stored as kilograms.
    if (total < barbell.bar - TOLERANCE) return null
    var left = (total - barbell.bar) / 2
    val plates = buildList {
        for (plate in barbell.plates.filter { it > 0 }.sortedDescending()) {
            val count = ((left + TOLERANCE) / plate).toInt().coerceIn(0, MAX_PLATES_PER_SIDE - size)
            repeat(count) { add(plate) }
            left -= plate * count
        }
    }
    return PlateBreakdown(plates, remainder = if (left > TOLERANCE) left else 0.0)
}

const val MAX_PLATES_PER_SIDE = 30

private const val TOLERANCE = 1e-6
