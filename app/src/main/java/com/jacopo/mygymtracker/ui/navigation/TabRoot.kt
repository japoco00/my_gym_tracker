package com.jacopo.mygymtracker.ui.navigation

import android.os.Bundle
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import com.jacopo.mygymtracker.ui.components.LocalNavAnimatedVisibilityScope
import com.jacopo.mygymtracker.ui.components.LocalTabEntrance
import com.jacopo.mygymtracker.ui.components.TabDirection
import com.jacopo.mygymtracker.ui.components.TabEntrance

/**
 * The tabs shown before and after the last destination change; null for full-screen destinations.
 * Plain fields, not snapshot state: the NavController reports a change before the new destination composes,
 * and [TabRoot] reads them once per visit.
 */
class RecentTabs : NavController.OnDestinationChangedListener {
    private var previous: TopLevelDestination? = null
    private var current: TopLevelDestination? = null

    override fun onDestinationChanged(controller: NavController, destination: NavDestination, arguments: Bundle?) =
        record(destination.toTopLevelDestination())

    /** [tab] is now shown; null for a full-screen destination. */
    fun record(tab: TopLevelDestination?) {
        // A re-selected tab can be dispatched twice (pop to start, then single top); keep where we came from.
        if (tab == current) return
        previous = current
        current = tab
    }

    /** The way the dock moved to enter [tab]; null when [tab] isn't being entered from another tab. */
    fun directionInto(tab: TopLevelDestination): TabDirection? {
        // Predictive back draws the tab underneath before the pop lands, while [current] is still the one being left.
        val from = (if (tab == current) previous else current) ?: return null
        return from.directionTo(tab)
    }
}

/** Null in previews, where tab screens just appear. */
val LocalRecentTabs = staticCompositionLocalOf<RecentTabs?> { null }

@Composable
fun rememberRecentTabs(navController: NavController): RecentTabs {
    val recentTabs = remember(navController) { RecentTabs() }
    DisposableEffect(navController, recentTabs) {
        navController.addOnDestinationChangedListener(recentTabs)
        onDispose { navController.removeOnDestinationChangedListener(recentTabs) }
    }
    return recentTabs
}

/**
 * Root of [tab]'s destination. Entered from another tab, its elements cascade in from the side the user
 * moved toward ([com.jacopo.mygymtracker.ui.components.tabCascade]); they can also grow into the screens
 * they open ([com.jacopo.mygymtracker.ui.components.sharedContainer]).
 */
@Composable
fun AnimatedContentScope.TabRoot(tab: TopLevelDestination, content: @Composable () -> Unit) {
    val recentTabs = LocalRecentTabs.current
    // Once per visit: each visit composes the screen afresh.
    val entrance = remember { recentTabs?.directionInto(tab)?.let { TabEntrance(it, this) } }
    CompositionLocalProvider(
        LocalNavAnimatedVisibilityScope provides this,
        LocalTabEntrance provides entrance,
    ) {
        Box(
            modifier = if (entrance != null) Modifier.nestedScroll(entrance.scrollListener) else Modifier,
            propagateMinConstraints = true,
        ) {
            content()
        }
    }
}
