package com.jacopo.mygymtracker.ui.workout

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.domain.model.Routine
import com.jacopo.mygymtracker.domain.model.WorkoutSession

/** The screen side of [starter]: opens each workout it starts and lets the user settle its conflicts. */
@Composable
fun WorkoutStartHost(
    starter: WorkoutStarter,
    activeWorkout: WorkoutSession?,
    onOpenWorkout: (sessionId: Int) -> Unit,
) {
    val state by starter.state.collectAsStateWithLifecycle()
    when (val current = state) {
        is WorkoutStartState.Started -> LaunchedEffect(current.sessionId) {
            onOpenWorkout(current.sessionId)
            starter.onWorkoutOpened()
        }
        is WorkoutStartState.Conflict -> if (activeWorkout != null) {
            StartConflictDialog(
                activeWorkout = activeWorkout,
                routine = current.routine,
                onResume = {
                    starter.dismissConflict()
                    activeWorkout.id?.let(onOpenWorkout)
                },
                onDiscardAndStart = starter::discardActiveAndStart,
                onDismiss = starter::dismissConflict,
            )
        }
        WorkoutStartState.Idle, WorkoutStartState.Starting -> Unit
    }
}

/** Only one workout can run at a time: resume it, or throw it away and start [routine]. */
@Composable
private fun StartConflictDialog(
    activeWorkout: WorkoutSession,
    routine: Routine,
    onResume: () -> Unit,
    onDiscardAndStart: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.workout_in_progress)) },
        text = {
            Text(stringResource(R.string.workout_conflict_message, activeWorkout.routineName, routine.name))
        },
        confirmButton = {
            TextButton(onClick = onResume) { Text(stringResource(R.string.workout_resume)) }
        },
        dismissButton = {
            TextButton(onClick = onDiscardAndStart) {
                Text(stringResource(R.string.workout_discard_and_start))
            }
        },
    )
}
