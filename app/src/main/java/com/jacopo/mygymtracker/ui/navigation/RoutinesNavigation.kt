package com.jacopo.mygymtracker.ui.navigation

import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.ui.routines.RoutinesScreen
import com.jacopo.mygymtracker.ui.routines.RoutinesViewModel
import com.jacopo.mygymtracker.ui.workout.WorkoutStartHost
import kotlinx.serialization.Serializable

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
    ) {
        val viewModel: RoutinesViewModel = viewModel(factory = RoutinesViewModel.Factory)
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        val starter = viewModel.workoutStarter
        WorkoutStartHost(starter, uiState.activeWorkout, onOpenWorkout)

        TabRoot(TopLevelDestination.ROUTINES) {
            val emptyWorkoutName = stringResource(R.string.workout_default_name)
            RoutinesScreen(
                uiState = uiState,
                onRoutineClick = onOpenRoutine,
                onCreateRoutine = onCreateRoutine,
                onDeleteRoutine = viewModel::deleteRoutine,
                onUndoDelete = viewModel::undoDelete,
                onConfirmDelete = viewModel::confirmDelete,
                onStartWorkout = starter::start,
                onStartEmptyWorkout = { starter.startEmpty(emptyWorkoutName) },
                onResumeWorkout = onOpenWorkout,
            )
        }
    }
}
