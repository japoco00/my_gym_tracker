package com.jacopo.mygymtracker.ui.navigation

import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.ui.home.HomeScreen
import com.jacopo.mygymtracker.ui.home.HomeViewModel
import com.jacopo.mygymtracker.ui.workout.WorkoutStartHost
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

fun NavGraphBuilder.homeDestination(
    onOpenSettings: () -> Unit,
    onCreateRoutine: () -> Unit,
    onOpenRoutines: () -> Unit,
    onOpenWorkout: (sessionId: Int) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenWorkoutDetail: (sessionId: Int) -> Unit,
    onOpenBodyWeight: () -> Unit,
    onOpenExerciseProgress: (exerciseId: Int) -> Unit,
) {
    composable<HomeRoute> {
        val viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory)
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        LifecycleResumeEffect(viewModel) {
            viewModel.refreshNow()
            onPauseOrDispose {}
        }
        val starter = viewModel.workoutStarter
        WorkoutStartHost(starter, uiState.activeWorkout, onOpenWorkout)

        val emptyWorkoutName = stringResource(R.string.workout_default_name)
        TabRoot(TopLevelDestination.HOME) {
            HomeScreen(
                uiState = uiState,
                onOpenSettings = onOpenSettings,
                onStartWorkout = starter::start,
                onStartEmptyWorkout = { starter.startEmpty(emptyWorkoutName) },
                onCreateRoutine = onCreateRoutine,
                onOpenRoutines = onOpenRoutines,
                onResumeWorkout = onOpenWorkout,
                onOpenHistory = onOpenHistory,
                onOpenWorkoutDetail = onOpenWorkoutDetail,
                onOpenBodyWeight = onOpenBodyWeight,
                onOpenExerciseProgress = onOpenExerciseProgress,
            )
        }
    }
}
