package com.jacopo.mygymtracker.domain.plates

import com.jacopo.mygymtracker.domain.model.WeightUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlateCalculatorTest {

    private val kgBarbell = BarbellSetup.defaultFor(WeightUnit.KG)

    @Test
    fun splitsWhatTheBarLeavesHeaviestFirst() {
        assertEquals(
            PlateBreakdown(listOf(25.0, 10.0, 2.5, 1.25), remainder = 0.0),
            platesPerSide(97.5, kgBarbell),
        )
    }

    @Test
    fun repeatsAPlateAsOftenAsNeeded() {
        assertEquals(listOf(25.0, 25.0, 25.0, 25.0), platesPerSide(220.0, kgBarbell)?.plates)
    }

    @Test
    fun reportsWhatThePlatesCannotMakeUpPerSide() {
        val breakdown = platesPerSide(61.0, BarbellSetup(bar = 20.0, plates = listOf(20.0, 10.0, 2.5)))!!

        assertEquals(listOf(20.0), breakdown.plates)
        assertEquals(0.5, breakdown.remainder, 1e-9)
    }

    @Test
    fun poundsStoredAsKilogramsStillComeOutExact() {
        val barbell = BarbellSetup.defaultFor(WeightUnit.LB)
        val roundTrip = { lb: Double -> WeightUnit.LB.fromKg(WeightUnit.LB.toKg(lb)) }

        assertEquals(PlateBreakdown(listOf(45.0, 25.0), remainder = 0.0), platesPerSide(roundTrip(185.0), barbell))
        assertEquals(PlateBreakdown(emptyList(), remainder = 0.0), platesPerSide(roundTrip(45.0), barbell))
    }

    @Test
    fun justTheBar_needsNoPlates() {
        assertEquals(PlateBreakdown(emptyList(), remainder = 0.0), platesPerSide(20.0, kgBarbell))
    }

    @Test
    fun lighterThanTheBar_hasNoBreakdown() {
        assertNull(platesPerSide(15.0, kgBarbell))
    }

    @Test
    fun noPlates_leavesEverythingAsRemainder() {
        assertEquals(
            PlateBreakdown(emptyList(), remainder = 20.0),
            platesPerSide(60.0, BarbellSetup(bar = 20.0, plates = emptyList())),
        )
    }

    @Test
    fun anAbsurdWeight_stopsAtTheMostPlatesASideHolds() {
        val breakdown = platesPerSide(1e9, kgBarbell)!!

        assertEquals(List(MAX_PLATES_PER_SIDE) { 25.0 }, breakdown.plates)
        assertEquals((1e9 - 20.0) / 2 - 25.0 * MAX_PLATES_PER_SIDE, breakdown.remainder, 1e-6)
    }
}