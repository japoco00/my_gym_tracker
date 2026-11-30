package com.jacopo.mygymtracker.ui.navigation

import android.os.Bundle
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import com.jacopo.mygymtracker.ui.components.LocalNavAnimatedVisibilityScope
import com.jacopo.mygymtracker.ui.components.LocalTabEntrance
import com.jacopo.mygymtracker.ui.components.TabEntrance
import kotlin.math.sign

/** The tabs shown before and after the last destination change; null for full-screen destinations. */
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

    /** 1 when [tab] is being entered from a tab left of it in the dock, -1 from the right, 0 from anywhere else. */
    fun directionInto(tab: TopLevelDestination): Int {
        // Predictive back draws the tab underneath before the pop lands, while [current] is still the one being left.
        val from = (if (tab == current) previous else current) ?: return 0
        return (tab.ordinal - from.ordinal).sign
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
    val entrance = remember {
        val direction = recentTabs?.directionInto(tab) ?: 0
        if (direction == 0) null else TabEntrance(direction, this)
    }
    CompositionLocalProvider(
        LocalNavAnimatedVisibilityScope provides this,
        LocalTabEntrance provides entrance,
        content = content,
    )
}
