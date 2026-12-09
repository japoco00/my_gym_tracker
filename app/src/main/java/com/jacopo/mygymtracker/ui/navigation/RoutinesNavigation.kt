package com.jacopo.mygymtracker.ui.navigation

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.ui.routines.RoutinesScreen
import com.jacopo.mygymtracker.ui.routines.RoutinesViewModel
import com.jacopo.mygymtracker.ui.workout.WorkoutStartHost
import kotlinx.serialization.Serializable

/** The list's saved-state key for a routine another screen asks it to delete, see [deleteRoutineWithUndo]. */
private const val RoutineToDeleteKey = "routineToDelete"

@Serializable
data object RoutinesRoute

fun NavGraphBuilder.routinesDestination(
    onCreateRoutine: () -> Unit,
    onOpenRoutine: (Int) -> Unit,
    onOpenWorkout: (sessionId: Int) -> Unit,
) {
    composable<RoutinesRoute>(
        // The tapped row or new-routine card grows into the editor, so the rest of the list only fades.
        exitTransition = { routineEditorFadeOut() },
        popEnterTransition = { routineEditorFadeIn() },
    ) { backStackEntry ->
        val viewModel: RoutinesViewModel = viewModel(factory = RoutinesViewModel.Factory)
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        val starter = viewModel.workoutStarter
        WorkoutStartHost(starter, uiState.activeWorkout, onOpenWorkout)

        val duplicatedRoutineId by viewModel.duplicatedRoutineId.collectAsStateWithLifecycle()
        LaunchedEffect(duplicatedRoutineId) {
            duplicatedRoutineId?.let { routineId ->
                onOpenRoutine(routineId)
                viewModel.onDuplicateOpened()
            }
        }

        val savedState = backStackEntry.savedStateHandle
        val routineToDelete by savedState.getStateFlow<Int?>(RoutineToDeleteKey, null).collectAsStateWithLifecycle()
        LaunchedEffect(routineToDelete) {
            routineToDelete?.let { routineId ->
                viewModel.deleteRoutine(routineId)
                // Set to null, not removed: removing the key would detach the flow collected above.
                savedState[RoutineToDeleteKey] = null
            }
        }

        TabRoot(TopLevelDestination.ROUTINES) {
            val emptyWorkoutName = stringResource(R.string.workout_default_name)
            RoutinesScreen(
                uiState = uiState,
                onRoutineClick = onOpenRoutine,
                onCreateRoutine = onCreateRoutine,
                onDeleteRoutine = viewModel::deleteRoutine,
                onDuplicateRoutine = viewModel::duplicateRoutine,
                onUndoDelete = viewModel::undoDelete,
                onConfirmDelete = viewModel::confirmDelete,
                onStartWorkout = starter::start,
                onStartEmptyWorkout = { starter.startEmpty(emptyWorkoutName) },
                onResumeWorkout = onOpenWorkout,
            )
        }
    }
}

/**
 * Has the routines list delete [routineId] behind its undo snackbar, as if swiped away there.
 * The list must be on the back stack, e.g. below the editor it opened.
 */
fun NavController.deleteRoutineWithUndo(routineId: Int) {
    getBackStackEntry<RoutinesRoute>().savedStateHandle[RoutineToDeleteKey] = routineId
}
