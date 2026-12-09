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

/** @property undoableDelete opened from the routines list, which deletes the routine behind its undo snackbar. */
@Serializable
data class RoutineDetailRoute(val routineId: Int? = null, val undoableDelete: Boolean = false)

/**
 * Opened from the routines list, the editor grows out of the routine's row (or the new-routine card) and
 * shrinks back into it, so both screens only fade ([routineEditorFadeIn], [routineEditorFadeOut]). From Home
 * or the widget it keeps the nav host's slide.
 *
 * @param onUndoableDelete the user deleted a routine opened with [RoutineDetailRoute.undoableDelete]; it's
 * still saved, for the routines list to delete. Called right before [onNavigateBack].
 */
fun NavGraphBuilder.routineDetailDestination(
    onNavigateBack: () -> Unit,
    onUndoableDelete: (routineId: Int) -> Unit,
) {
    composable<RoutineDetailRoute>(
        enterTransition = { routineEditorFadeIn() },
        popExitTransition = { routineEditorFadeOut() },
    ) { backStackEntry ->
        val route = backStackEntry.toRoute<RoutineDetailRoute>()
        val viewModel: RoutineDetailViewModel = viewModel(
            factory = RoutineDetailViewModel.factory(
                routineId = route.routineId,
                undoableDelete = route.undoableDelete,
                untitledName = stringResource(R.string.routine_untitled),
            ),
        )
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()

        LaunchedEffect(uiState.isDeleted) {
            if (uiState.isDeleted) {
                uiState.id?.let(onUndoableDelete)
                onNavigateBack()
            }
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
                onOpenSupersetPicker = viewModel::openSupersetPicker,
                onLinkSuperset = viewModel::linkSuperset,
                onUnlinkSuperset = viewModel::unlinkSuperset,
                onOpenReorder = viewModel::openReorderSheet,
                onMoveExercise = viewModel::moveExercise,
                onOpenRestEditor = viewModel::openRestEditor,
                onRestChange = viewModel::setRest,
                onEditSet = viewModel::editSet,
                onDelete = viewModel::delete,
                onCloseOverlay = viewModel::closeOverlay,
                // A deleted routine fades out instead of shrinking back into its row, which the list hides.
                modifier = if (uiState.isDeleted) {
                    Modifier
                } else {
                    Modifier.sharedContainer(routineContainerKey(route.routineId))
                },
            )
        }
    }
}

fun NavController.navigateToRoutineDetail(routineId: Int? = null, undoableDelete: Boolean = false) {
    navigate(route = RoutineDetailRoute(routineId = routineId, undoableDelete = undoableDelete))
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
