package com.jacopo.mygymtracker.domain.progress

import com.jacopo.mygymtracker.domain.model.LoggedSet
import com.jacopo.mygymtracker.domain.model.SetType
import com.jacopo.mygymtracker.domain.model.WeightUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverloadTest {

    private val plan = listOf(LoggedSet(reps = 8, weightKg = 80.0), LoggedSet(reps = 8, weightKg = 80.0))

    @Test
    fun everySetBeaten_earnsIt() {
        assertTrue(earnedOverload(plan, listOf(done(8, 80.0), done(9, 80.0))))
    }

    @Test
    fun missedReps_doNot() {
        assertFalse(earnedOverload(plan, listOf(done(8, 80.0), done(6, 80.0))))
    }

    @Test
    fun lighterLastTime_doesNot() {
        assertFalse(earnedOverload(plan, listOf(done(8, 80.0), done(8, 77.5))))
    }

    @Test
    fun setsLeftUndoneLastTime_doNot() {
        assertFalse(earnedOverload(plan, listOf(done(8, 80.0), LoggedSet(reps = 8, weightKg = 80.0))))
    }

    @Test
    fun fewerSetsLastTime_doNot() {
        assertFalse(earnedOverload(plan, listOf(done(8, 80.0))))
    }

    @Test
    fun noHistory_doesNot() {
        assertFalse(earnedOverload(plan, emptyList()))
    }

    @Test
    fun setsWithoutWeight_doNot() {
        val bodyweight = listOf(LoggedSet(reps = 10))

        assertFalse(earnedOverload(bodyweight, listOf(done(12, 0.0))))
    }

    @Test
    fun warmUps_areIgnoredOnBothSides() {
        val warmUp = LoggedSet(reps = 5, weightKg = 40.0, type = SetType.WARM_UP)

        assertTrue(earnedOverload(listOf(warmUp) + plan, listOf(done(8, 80.0), done(8, 80.0))))
        assertTrue(earnedOverload(plan, listOf(warmUp, done(8, 80.0), done(8, 80.0))))
        assertFalse(earnedOverload(listOf(warmUp), listOf(warmUp)))
    }

    @Test
    fun barbellStep_isAPairOfTheLightestPlates() {
        assertEquals(2.5, overloadStepKg(isBarbell = true, plates = listOf(20.0, 1.25), WeightUnit.KG), 0.0)
        assertEquals(1.0, overloadStepKg(isBarbell = true, plates = listOf(20.0, 0.5), WeightUnit.KG), 0.0)
    }

    @Test
    fun otherStep_isTheUnitStep() {
        assertEquals(2.5, overloadStepKg(isBarbell = false, plates = listOf(20.0, 0.5), WeightUnit.KG), 0.0)
        assertEquals(WeightUnit.LB.toKg(5.0), overloadStepKg(isBarbell = true, plates = emptyList(), WeightUnit.LB), 0.0)
    }

    private fun done(reps: Int, weightKg: Double) = LoggedSet(reps = reps, weightKg = weightKg, isCompleted = true)
}
