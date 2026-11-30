package com.jacopo.mygymtracker.ui.navigation

import com.jacopo.mygymtracker.ui.navigation.TopLevelDestination.EXERCISES
import com.jacopo.mygymtracker.ui.navigation.TopLevelDestination.HISTORY
import com.jacopo.mygymtracker.ui.navigation.TopLevelDestination.HOME
import com.jacopo.mygymtracker.ui.navigation.TopLevelDestination.ROUTINES
import org.junit.Assert.assertEquals
import org.junit.Test

class RecentTabsTest {

    private val recentTabs = RecentTabs()

    @Test
    fun directionInto_afterTabSwitch_followsTheDock() {
        recentTabs.record(EXERCISES)
        recentTabs.record(ROUTINES)

        assertEquals(-1, recentTabs.directionInto(ROUTINES))
    }

    @Test
    fun directionInto_tabUnderPredictiveBack_comesFromTheShownTab() {
        recentTabs.record(HOME)
        recentTabs.record(HISTORY)

        // Back from History draws Home before the pop lands.
        assertEquals(-1, recentTabs.directionInto(HOME))
    }

    @Test
    fun directionInto_onColdStart_isZero() {
        assertEquals(0, recentTabs.directionInto(HOME))
        recentTabs.record(HOME)
        assertEquals(0, recentTabs.directionInto(HOME))
    }

    @Test
    fun directionInto_backFromFullScreen_isZero() {
        recentTabs.record(ROUTINES)
        recentTabs.record(null)
        recentTabs.record(ROUTINES)

        assertEquals(0, recentTabs.directionInto(ROUTINES))
    }

    @Test
    fun directionInto_whenTabIsDispatchedTwice_keepsTheTabLeft() {
        recentTabs.record(HOME)
        recentTabs.record(EXERCISES)
        recentTabs.record(EXERCISES)

        assertEquals(1, recentTabs.directionInto(EXERCISES))
    }
}
