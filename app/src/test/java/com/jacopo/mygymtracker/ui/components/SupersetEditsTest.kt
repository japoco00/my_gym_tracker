package com.jacopo.mygymtracker.ui.components

import com.jacopo.mygymtracker.domain.model.Category
import com.jacopo.mygymtracker.domain.model.Exercise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class SupersetEditsTest {

    /** Exercises keyed a, b, c… in the given supersets. */
    private fun exercises(vararg supersetIds: Int?): List<ExerciseUiState> = supersetIds.mapIndexed { index, id ->
        ExerciseUiState(key = "${'a' + index}", exercise = Exercise(name = "Exercise $index", category = Category.CHEST), supersetId = id)
    }

    /** Each exercise as its key and superset id, e.g. "a1", or "b-" when in none. */
    private fun List<ExerciseUiState>.layout(): String = joinToString(" ") { "${it.key}${it.supersetId ?: "-"}" }

    @Test
    fun linkSuperset_pairsTwoLoneExercises_movingThePickedOneUnderTheOther() {
        val linked = exercises(null, 1, 1, null).linkSuperset(key = "a", withKey = "d")

        assertEquals("a2 d2 b1 c1", linked.layout())
    }

    @Test
    fun linkSuperset_withAMember_joinsItsSupersetAtTheEnd() {
        val linked = exercises(null, 1, 1, null).linkSuperset(key = "d", withKey = "b")

        assertEquals("a- b1 c1 d1", linked.layout())
    }

    @Test
    fun linkSuperset_fromAMember_bringsThePickedOneIn_undoingThePairItLeft() {
        val linked = exercises(1, null, 2, 2).linkSuperset(key = "a", withKey = "c")

        assertEquals("a1 c1 b- d-", linked.layout())
    }

    @Test
    fun linkSuperset_ofExercisesAlreadyTogether_orMissing_changesNothing() {
        val list = exercises(1, null, 1)

        assertSame(list, list.linkSuperset(key = "a", withKey = "c"))
        assertSame(list, list.linkSuperset(key = "a", withKey = "z"))
        assertSame(list, list.linkSuperset(key = "b", withKey = "b"))
    }

    @Test
    fun unlinkSuperset_movesTheExerciseAfterTheSupersetItLeaves() {
        val unlinked = exercises(1, 1, 1, null).unlinkSuperset("a")

        assertEquals("b1 c1 a- d-", unlinked.layout())
    }

    @Test
    fun unlinkSuperset_ofAPair_undoesItInPlace() {
        val unlinked = exercises(1, 1, null).unlinkSuperset("a")

        assertEquals("a- b- c-", unlinked.layout())
    }

    @Test
    fun removeExercise_ofAPair_undoesTheOtherOne() {
        val removed = exercises(1, 1, 2, 2, 2).removeExercise("a")

        assertEquals("b- c2 d2 e2", removed.layout())
    }
}
