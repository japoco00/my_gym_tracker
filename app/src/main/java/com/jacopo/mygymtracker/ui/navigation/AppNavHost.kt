package com.jacopo.mygymtracker.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import com.jacopo.mygymtracker.ui.components.LocalSharedTransitionScope

// Hand-timed on purpose (AGENT.md §5.2 Motion): the old tab accelerates away and is gone before the new tab's
// cascade lands, and the motion scheme's springs only decelerate.
private const val TabExitMillis = 150
private val TabExitDistance = 48.dp

/**
 * Pushing a screen slides it in from the right while the old one drifts left; popping reverses it,
 * and predictive back scrubs the same motion. Switching tab moves like pages along the dock: the old tab
 * drifts away from the new one's side and fades fast, while the new one's elements cascade in from that side (see [TabRoot]).
 * Destinations can override this, e.g. a saved routine grows out of its row instead.
 */
@Composable
fun AppNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
) {
    val slide = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val tabExitDistance = with(LocalDensity.current) { TabExitDistance.roundToPx() }
    val recentTabs = rememberRecentTabs(navController)

    SharedTransitionLayout(modifier) {
        CompositionLocalProvider(
            LocalSharedTransitionScope provides this,
            LocalRecentTabs provides recentTabs,
        ) {
            NavHost(
                navController = navController,
                startDestination = HomeRoute,
                enterTransition = {
                    if (isTabSwitch()) EnterTransition.None else slideInHorizontally(slide) { it / 4 } + fadeIn(fade)
                },
                exitTransition = {
                    tabSwitchExit(tabExitDistance) ?: (slideOutHorizontally(slide) { -it / 4 } + fadeOut(fade))
                },
                popEnterTransition = {
                    if (isTabSwitch()) EnterTransition.None else slideInHorizontally(slide) { -it / 4 } + fadeIn(fade)
                },
                popExitTransition = {
                    tabSwitchExit(tabExitDistance) ?: (slideOutHorizontally(slide) { it / 4 } + fadeOut(fade))
                },
            ) {
                homeDestination(
                    onOpenSettings = { navController.navigateToSettings() },
                    onCreateRoutine = { navController.navigateToRoutineDetail() },
                    onOpenRoutines = { navController.navigateToTopLevelDestination(TopLevelDestination.ROUTINES) },
                    onOpenWorkout = { sessionId -> navController.navigateToWorkout(sessionId) },
                    onOpenHistory = { navController.navigateToTopLevelDestination(TopLevelDestination.HISTORY) },
                    onOpenWorkoutDetail = { sessionId -> navController.navigateToWorkoutDetail(sessionId) },
                    onOpenBodyWeight = { navController.navigateToBodyWeight() },
                    onOpenExerciseProgress = { exerciseId -> navController.navigateToExerciseProgress(exerciseId) },
                )

                routinesDestination(
                    onCreateRoutine = { navController.navigateToRoutineDetail(undoableDelete = true) },
                    onOpenRoutine = { routineId -> navController.navigateToRoutineDetail(routineId, undoableDelete = true) },
                    onOpenWorkout = { sessionId -> navController.navigateToWorkout(sessionId) },
                )

                routineDetailDestination(
                    onNavigateBack = { navController.close<RoutineDetailRoute>() },
                    onUndoableDelete = { routineId -> navController.deleteRoutineWithUndo(routineId) },
                )

                workoutDestination(
                    onNavigateBack = { navController.close<WorkoutRoute>() },
                    onFinished = { sessionId -> navController.openFinishedWorkout(sessionId) },
                )

                historyDestination(
                    onOpenWorkoutDetail = { sessionId -> navController.navigateToWorkoutDetail(sessionId) },
                    onOpenBodyWeight = { navController.navigateToBodyWeight() },
                )

                bodyWeightDestination(
                    onNavigateBack = { navController.close<BodyWeightRoute>() },
                )

                workoutDetailDestination(
                    onNavigateBack = { navController.close<WorkoutDetailRoute>() },
                    onOpenExerciseProgress = { exerciseId -> navController.navigateToExerciseProgress(exerciseId) },
                )

                exercisesDestination(
                    onOpenExerciseProgress = { exerciseId -> navController.navigateToExerciseProgress(exerciseId) },
                )

                exerciseProgressDestination(
                    onNavigateBack = { navController.close<ExerciseProgressRoute>() },
                    onOpenWorkoutDetail = { sessionId -> navController.navigateToWorkoutDetail(sessionId) },
                )

                settingsDestination(
                    onNavigateBack = { navController.close<SettingsRoute>() },
                )
            }
        }
    }
}

/**
 * Pops the current screen if it is a [T], so a double Back or a close racing with Back finds another
 * screen on top and pops nothing, instead of the screen below.
 */
private inline fun <reified T : Any> NavController.close() {
    if (currentDestination?.hasRoute<T>() == true) popBackStack()
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.isTabSwitch(): Boolean =
    initialState.destination.toTopLevelDestination() != null &&
        targetState.destination.toTopLevelDestination() != null

/** The old tab's exit on a tab switch, or null for any other change. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.tabSwitchExit(distance: Int): ExitTransition? {
    val from = initialState.destination.toTopLevelDestination() ?: return null
    val to = targetState.destination.toTopLevelDestination() ?: return null
    val sign = from.directionTo(to)?.sign ?: 0
    return slideOutHorizontally(tween(TabExitMillis, easing = FastOutLinearInEasing)) { -sign * distance } +
        fadeOut(tween(TabExitMillis, easing = FastOutLinearInEasing))
}
