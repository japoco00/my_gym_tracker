package com.jacopo.mygymtracker.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class SetTypeTest {

    @Test
    fun normalSetNumbers_countsOnlyNormalSets() {
        val types = listOf(SetType.WARM_UP, SetType.NORMAL, SetType.NORMAL, SetType.DROP, SetType.FAILURE, SetType.NORMAL)

        assertEquals(listOf(null, 1, 2, null, null, 3), types.normalSetNumbers())
    }

    @Test
    fun normalSetNumbers_ofNoSets_isEmpty() {
        assertEquals(emptyList<Int?>(), emptyList<SetType>().normalSetNumbers())
    }

    @Test
    fun matchLastTime_pairsWarmUpsAndWorkingSetsSeparately() {
        val warmUp = LoggedSet(reps = 10, weightKg = 20.0, type = SetType.WARM_UP)
        val first = LoggedSet(reps = 8, weightKg = 80.0)
        val drop = LoggedSet(reps = 6, weightKg = 60.0, type = SetType.DROP)
        val lastTime = listOf(warmUp, first, drop)

        // No warm-up this time, one more working set than last time.
        assertEquals(
            listOf(first, drop, null),
            listOf(SetType.NORMAL, SetType.DROP, SetType.NORMAL).matchLastTime(lastTime),
        )
        // Two warm-ups this time against one.
        assertEquals(
            listOf(warmUp, null, first),
            listOf(SetType.WARM_UP, SetType.WARM_UP, SetType.NORMAL).matchLastTime(lastTime),
        )
    }

    @Test
    fun matchLastTime_withoutLastTime_isAllNull() {
        assertEquals(listOf(null, null), listOf(SetType.WARM_UP, SetType.NORMAL).matchLastTime(emptyList()))
    }
}
