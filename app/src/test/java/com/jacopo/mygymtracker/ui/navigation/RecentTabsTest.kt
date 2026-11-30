package com.jacopo.mygymtracker.ui.navigation

import com.jacopo.mygymtracker.ui.components.TabDirection.BACKWARD
import com.jacopo.mygymtracker.ui.components.TabDirection.FORWARD
import com.jacopo.mygymtracker.ui.navigation.TopLevelDestination.EXERCISES
import com.jacopo.mygymtracker.ui.navigation.TopLevelDestination.HISTORY
import com.jacopo.mygymtracker.ui.navigation.TopLevelDestination.HOME
import com.jacopo.mygymtracker.ui.navigation.TopLevelDestination.ROUTINES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecentTabsTest {

    private val recentTabs = RecentTabs()

    @Test
    fun directionInto_afterTabSwitch_followsTheDock() {
        recentTabs.record(EXERCISES)
        recentTabs.record(ROUTINES)

        assertEquals(BACKWARD, recentTabs.directionInto(ROUTINES))
    }

    @Test
    fun directionInto_tabUnderPredictiveBack_comesFromTheShownTab() {
        recentTabs.record(HOME)
        recentTabs.record(HISTORY)

        // Back from History draws Home before the pop lands.
        assertEquals(BACKWARD, recentTabs.directionInto(HOME))
    }

    @Test
    fun directionInto_onColdStart_isNull() {
        assertNull(recentTabs.directionInto(HOME))
        recentTabs.record(HOME)
        assertNull(recentTabs.directionInto(HOME))
    }

    @Test
    fun directionInto_backFromFullScreen_isNull() {
        recentTabs.record(ROUTINES)
        recentTabs.record(null)
        recentTabs.record(ROUTINES)

        assertNull(recentTabs.directionInto(ROUTINES))
    }

    @Test
    fun directionInto_whenTabIsDispatchedTwice_keepsTheTabLeft() {
        recentTabs.record(HOME)
        recentTabs.record(EXERCISES)
        recentTabs.record(EXERCISES)

        assertEquals(FORWARD, recentTabs.directionInto(EXERCISES))
    }
}
