package com.jacopo.mygymtracker.domain.progress

import com.jacopo.mygymtracker.domain.model.LoggedSet
import com.jacopo.mygymtracker.domain.model.SetType
import com.jacopo.mygymtracker.domain.model.WeightUnit
import com.jacopo.mygymtracker.domain.model.matchLastTime

/**
 * Whether [lastTime] already beat every working set of [planned]: each one done, with at least the reps at at least
 * the weight, so it's time to add weight. Warm-ups don't count, and sets without weight have nothing to add to.
 */
fun earnedOverload(planned: List<LoggedSet>, lastTime: List<LoggedSet>): Boolean {
    val working = planned.filter { it.type != SetType.WARM_UP }
    if (working.isEmpty() || working.any { it.weightKg <= 0 }) return false
    return working.map { it.type }.matchLastTime(lastTime).zip(working).all { (last, set) ->
        last != null && last.isCompleted && last.reps >= set.reps && last.weightKg >= set.weightKg
    }
}

/** The least weight to add, in kilograms: a pair of the lightest of [plates] on a barbell, else a [unit] step. */
fun overloadStepKg(isBarbell: Boolean, plates: List<Double>, unit: WeightUnit): Double {
    val lightestPlate = plates.minOrNull()
    return unit.toKg(if (isBarbell && lightestPlate != null) 2 * lightestPlate else unit.step)
}
