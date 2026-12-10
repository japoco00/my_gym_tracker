package com.jacopo.mygymtracker.domain.history

import com.jacopo.mygymtracker.domain.model.WorkoutSummary
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * The days of [month] in weeks starting on [firstDayOfWeek], for a calendar grid. Every week has seven days:
 * `null` fills the first week before the 1st and the last one after the month's end.
 */
fun monthWeeks(month: YearMonth, firstDayOfWeek: DayOfWeek): List<List<LocalDate?>> {
    val leading = (month.atDay(1).dayOfWeek.value - firstDayOfWeek.value).mod(7)
    val days = List(leading) { null } + (1..month.lengthOfMonth()).map(month::atDay)
    return days.chunked(7) { week -> week + List(7 - week.size) { null } }
}

/** Groups [workouts] by the day they started on in [zone], keeping their order within each day. */
fun groupByDay(workouts: List<WorkoutSummary>, zone: ZoneId): Map<LocalDate, List<WorkoutSummary>> =
    workouts.groupBy { it.startedAt.atZone(zone).toLocalDate() }
