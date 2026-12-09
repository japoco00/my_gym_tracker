package com.jacopo.mygymtracker.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.ui.components.LocalNavAnimatedVisibilityScope
import com.jacopo.mygymtracker.ui.components.sharedContainer
import com.jacopo.mygymtracker.ui.routines.RoutineDetailScreen
import com.jacopo.mygymtracker.ui.routines.RoutineDetailViewModel
import com.jacopo.mygymtracker.ui.routines.routineContainerKey
import kotlinx.serialization.Serializable

@Serializable
data class RoutineDetailRoute(val routineId: Int? = null)

/**
 * Opened from the routines list, the editor grows out of the routine's row (or the new-routine card) and
 * shrinks back into it, so both screens only fade ([routineEditorFadeIn], [routineEditorFadeOut]). From Home
 * or the widget it keeps the nav host's slide.
 */
fun NavGraphBuilder.routineDetailDestination(
    onNavigateBack: () -> Unit,
) {
    composable<RoutineDetailRoute>(
        enterTransition = { routineEditorFadeIn() },
        popExitTransition = { routineEditorFadeOut() },
    ) { backStackEntry ->
        val route = backStackEntry.toRoute<RoutineDetailRoute>()
        val viewModel: RoutineDetailViewModel = viewModel(
            factory = RoutineDetailViewModel.factory(route.routineId, stringResource(R.string.routine_untitled)),
        )
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()

        LaunchedEffect(uiState.isDeleted) {
            if (uiState.isDeleted) onNavigateBack()
        }

        CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
            RoutineDetailScreen(
                uiState = uiState,
                onBack = onNavigateBack,
                onNameChange = viewModel::updateRoutineName,
                onNoteChange = viewModel::updateRoutineNote,
                onOpenAddExercises = viewModel::openAddExercisesSheet,
                onConfirmAddExercises = viewModel::addCatalogExercises,
                onOpenNewExercise = viewModel::openNewExerciseSheet,
                onConfirmNewExercise = viewModel::addNewExercise,
                onRemoveExercise = viewModel::removeExercise,
                onOpenReorder = viewModel::openReorderSheet,
                onMoveExercise = viewModel::moveExercise,
                onOpenRestEditor = viewModel::openRestEditor,
                onRestChange = viewModel::setRest,
                onOpenSet = viewModel::openSetEditor,
                onEditSet = viewModel::editSet,
                onRequestDelete = viewModel::requestDelete,
                onConfirmDelete = viewModel::confirmDelete,
                onCloseOverlay = viewModel::closeOverlay,
                modifier = Modifier.sharedContainer(routineContainerKey(route.routineId)),
            )
        }
    }
}

fun NavController.navigateToRoutineDetail(routineId: Int? = null) {
    navigate(route = RoutineDetailRoute(routineId = routineId))
}

/** Fades a screen in when the editor opens from, or closes back into, the routines list; else the default. */
internal fun AnimatedContentTransitionScope<NavBackStackEntry>.routineEditorFadeIn(): EnterTransition? =
    if (isBetweenRoutinesAndEditor()) fadeIn() else null

/** Fades a screen out when the editor opens from, or closes back into, the routines list; else the default. */
internal fun AnimatedContentTransitionScope<NavBackStackEntry>.routineEditorFadeOut(): ExitTransition? =
    if (isBetweenRoutinesAndEditor()) fadeOut() else null

private fun AnimatedContentTransitionScope<NavBackStackEntry>.isBetweenRoutinesAndEditor(): Boolean {
    val from = initialState.destination
    val to = targetState.destination
    return (from.hasRoute<RoutinesRoute>() && to.hasRoute<RoutineDetailRoute>()) ||
        (from.hasRoute<RoutineDetailRoute>() && to.hasRoute<RoutinesRoute>())
}
