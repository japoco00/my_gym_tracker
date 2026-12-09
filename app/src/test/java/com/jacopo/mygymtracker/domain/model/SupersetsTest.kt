package com.jacopo.mygymtracker.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class SupersetsTest {

    @Test
    fun supersetLetters_nameSupersetsInTheOrderTheyAppear() {
        assertEquals(listOf(null, 'A', 'A', 'B', null, 'B'), listOf(null, 7, 7, 3, null, 3).supersetLetters())
    }

    @Test
    fun supersetLetters_skipASupersetLeftWithOneExercise() {
        assertEquals(listOf(null, 'A', 'A'), listOf(1, 2, 2).supersetLetters())
    }
}
