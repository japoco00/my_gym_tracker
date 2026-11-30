package com.jacopo.mygymtracker.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.jacopo.mygymtracker.ui.components.DockItem
import com.jacopo.mygymtracker.ui.components.FloatingDock
import com.jacopo.mygymtracker.ui.navigation.AppNavHost
import com.jacopo.mygymtracker.ui.navigation.TopLevelDestination
import com.jacopo.mygymtracker.ui.navigation.navigateFromWidget
import com.jacopo.mygymtracker.ui.navigation.navigateToTopLevelDestination
import com.jacopo.mygymtracker.ui.navigation.toTopLevelDestination
import com.jacopo.mygymtracker.widget.WidgetDestination

/**
 * App shell: floats the tab dock over tab roots only, sliding it away when a full-screen
 * destination opens. Each screen owns its own Scaffold, insets and top bar; tab screens leave
 * [com.jacopo.mygymtracker.ui.components.FloatingDockClearance] under their content.
 *
 * Opens [widgetDestination] when a widget asks for it, then reports it with [onWidgetDestinationOpened].
 */
@Composable
fun MyGymTrackerApp(
    widgetDestination: WidgetDestination?,
    onWidgetDestinationOpened: () -> Unit,
    navController: NavHostController = rememberNavController(),
) {
    LaunchedEffect(widgetDestination) {
        widgetDestination ?: return@LaunchedEffect
        navController.navigateFromWidget(widgetDestination)
        onWidgetDestinationOpened()
    }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentTab = backStackEntry?.destination.toTopLevelDestination()
    // Keeps the tab highlighted while the dock slides away.
    var shownTab by remember { mutableStateOf(TopLevelDestination.HOME) }
    if (currentTab != null) shownTab = currentTab
    val dockSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()

    // A Surface, not just a background: the tab screens' Scaffolds are transparent, so their content color
    // (onBackground) comes from here too.
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(contentAlignment = Alignment.BottomCenter) {
            AppNavHost(navController = navController)
            AnimatedVisibility(
                visible = currentTab != null,
                enter = slideInVertically(dockSpec) { it },
                exit = slideOutVertically(dockSpec) { it },
            ) {
                FloatingDock(
                    items = DockItems,
                    selectedIndex = shownTab.ordinal,
                    onSelect = { navController.navigateToTopLevelDestination(TopLevelDestination.entries[it]) },
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(bottom = 16.dp),
                )
            }
        }
    }
}

private val DockItems = TopLevelDestination.entries.map { DockItem(it.iconRes, it.labelRes) }
