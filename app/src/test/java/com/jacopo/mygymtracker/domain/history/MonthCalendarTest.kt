package com.jacopo.mygymtracker.domain.history

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.YearMonth

class MonthCalendarTest {

    // October 2025 starts on a Wednesday and ends on a Friday.
    private val october = YearMonth.of(2025, 10)

    @Test
    fun monthWeeks_startEachWeekOnTheFirstDayOfWeek() {
        assertEquals(days(october, null, null, 1, 2, 3, 4, 5), monthWeeks(october, DayOfWeek.MONDAY).first())
        assertEquals(days(october, null, null, null, 1, 2, 3, 4), monthWeeks(october, DayOfWeek.SUNDAY).first())
    }

    @Test
    fun monthWeeks_fillTheLastWeekAfterTheMonthsEnd() {
        val weeks = monthWeeks(october, DayOfWeek.MONDAY)

        assertEquals(5, weeks.size)
        assertEquals(days(october, 27, 28, 29, 30, 31, null, null), weeks.last())
    }

    @Test
    fun monthWeeks_needNoFillWhenTheMonthIsWholeWeeks() {
        // February 2021 starts on a Monday and has 28 days.
        val february = YearMonth.of(2021, 2)

        val weeks = monthWeeks(february, DayOfWeek.MONDAY)

        assertEquals((1..28).chunked(7).map { week -> days(february, *week.toTypedArray()) }, weeks)
    }

    private fun days(month: YearMonth, vararg daysOfMonth: Int?) = daysOfMonth.map { it?.let(month::atDay) }
}
