package com.jacopo.mygymtracker.ui.workout

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.domain.model.Category
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.LoggedSet
import com.jacopo.mygymtracker.domain.model.TrackingType
import com.jacopo.mygymtracker.domain.model.UserSettings
import com.jacopo.mygymtracker.domain.model.supersetLetters
import com.jacopo.mygymtracker.resttimer.RestTimer
import com.jacopo.mygymtracker.ui.components.AddExercisesButton
import com.jacopo.mygymtracker.ui.components.ExerciseUiState
import com.jacopo.mygymtracker.ui.components.NoteField
import com.jacopo.mygymtracker.ui.components.ReorderExercisesSheet
import com.jacopo.mygymtracker.ui.components.RestEditorSheet
import com.jacopo.mygymtracker.ui.components.SetEdit
import com.jacopo.mygymtracker.ui.components.SetUiState
import com.jacopo.mygymtracker.ui.components.SupersetPickerSheet
import com.jacopo.mygymtracker.ui.components.rememberClearFocusOnDrag
import com.jacopo.mygymtracker.ui.exercises.AddExercisesSheet
import com.jacopo.mygymtracker.ui.format.formatDuration
import com.jacopo.mygymtracker.ui.theme.AppTheme
import java.time.Instant
import kotlinx.coroutines.delay

/** Keeps the last row scrollable above the floating Finish button / rest toolbar. */
private val FloatingControlsClearance = 96.dp

/** The rest number pulses on each of these final seconds. */
private const val FINAL_COUNTDOWN_SECONDS = 3L

@Composable
fun WorkoutScreen(
    uiState: WorkoutUiState,
    onBack: () -> Unit,
    onFinish: () -> Unit,
    onDiscard: () -> Unit,
    onOpenAddExercises: () -> Unit,
    onConfirmAddExercises: (List<Exercise>) -> Unit,
    onRemoveExercise: (exerciseKey: String) -> Unit,
    onOpenSupersetPicker: (exerciseKey: String) -> Unit,
    onLinkSuperset: (exerciseKey: String, withKey: String) -> Unit,
    onUnlinkSuperset: (exerciseKey: String) -> Unit,
    onOpenReorder: () -> Unit,
    onMoveExercise: (fromKey: String, toKey: String) -> Unit,
    onOpenWarmUp: (exerciseKey: String) -> Unit,
    onAddWarmUpSets: (exerciseKey: String) -> Unit,
    onOpenRestEditor: (exerciseKey: String) -> Unit,
    onStartRest: (exerciseKey: String) -> Unit,
    onRestChange: (exerciseKey: String, seconds: Int?) -> Unit,
    onEditSet: (SetEdit) -> Unit,
    onNoteChange: (String) -> Unit,
    onExerciseNoteChange: (exerciseKey: String, note: String?) -> Unit,
    onAdjustRest: (deltaSeconds: Int) -> Unit,
    onSkipRest: () -> Unit,
    onConfirmFinish: () -> Unit,
    onConfirmDiscard: () -> Unit,
    onConfirmRemoveExercise: (exerciseKey: String) -> Unit,
    onResolvePendingRoutine: (save: Boolean) -> Unit,
    onCloseOverlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    WorkoutOverlayHost(
        uiState = uiState,
        onConfirmAddExercises = onConfirmAddExercises,
        onLinkSuperset = onLinkSuperset,
        onMoveExercise = onMoveExercise,
        onAddWarmUpSets = onAddWarmUpSets,
        onRestChange = onRestChange,
        onConfirmFinish = onConfirmFinish,
        onConfirmDiscard = onConfirmDiscard,
        onConfirmRemoveExercise = onConfirmRemoveExercise,
        onResolvePendingRoutine = onResolvePendingRoutine,
        onDismiss = onCloseOverlay,
    )

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        topBar = {
            if (!uiState.isLoading) {
                WorkoutHeader(
                    routineName = uiState.routineName,
                    startedAt = uiState.startedAt,
                    completedSets = uiState.completedSets,
                    totalSets = uiState.totalSets,
                    completedVolumeKg = uiState.completedVolumeKg,
                    prCount = uiState.prSetKeys.size,
                    weightUnit = uiState.weightUnit,
                    scrollBehavior = scrollBehavior,
                    onBack = onBack,
                    onReorder = onOpenReorder.takeIf { uiState.exercises.size > 1 },
                    onDiscard = onDiscard,
                )
            }
        },
        floatingActionButtonPosition = FabPosition.Center,
        floatingActionButton = {
            if (!uiState.isLoading) {
                FloatingControls(
                    restTimer = uiState.restTimer,
                    onAdjustRest = onAdjustRest,
                    onSkipRest = onSkipRest,
                    onFinish = onFinish,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        },
        modifier = modifier
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .then(if (uiState.keepScreenOn) Modifier.keepScreenOn() else Modifier),
    ) { innerPadding ->
        if (uiState.isLoading) return@Scaffold
        val supersetLetters = uiState.exercises.map { it.supersetId }.supersetLetters()
        LazyColumn(
            contentPadding = PaddingValues(bottom = FloatingControlsClearance),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                // Scrolling away from a set being typed in closes the keyboard.
                .nestedScroll(rememberClearFocusOnDrag()),
        ) {
            item(key = "note") {
                NoteField(
                    value = uiState.note.orEmpty(),
                    onValueChange = onNoteChange,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
                )
            }
            itemsIndexed(items = uiState.exercises, key = { _, exercise -> exercise.key }) { index, exercise ->
                val exerciseKey = exercise.key
                WorkoutExerciseSection(
                    exercise = exercise,
                    previousSets = exercise.exercise.id?.let { uiState.previousSets[it] }.orEmpty(),
                    prSetKeys = uiState.prSetKeys,
                    nextSetKey = uiState.nextSetKey,
                    supersetLetter = supersetLetters[index],
                    overloadKg = uiState.overloadKg[exerciseKey],
                    weightUnit = uiState.weightUnit,
                    barbell = uiState.barbell,
                    defaultRestSeconds = uiState.defaultRestSeconds,
                    onRemove = { onRemoveExercise(exerciseKey) },
                    onWarmUp = if (exercise.warmUpTargetKg == null) null else { { onOpenWarmUp(exerciseKey) } },
                    onSupersetWith = { onOpenSupersetPicker(exerciseKey) }.takeIf { uiState.exercises.size > 1 },
                    onRemoveFromSuperset = { onUnlinkSuperset(exerciseKey) },
                    onEditRest = { onOpenRestEditor(exerciseKey) },
                    onStartRest = if (uiState.autoStartRest) null else { { onStartRest(exerciseKey) } },
                    onEditSet = onEditSet,
                    onNoteChange = { onExerciseNoteChange(exerciseKey, it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem(),
                )
            }
            item(key = "add-exercises") {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                ) {
                    AddExercisesButton(onClick = onOpenAddExercises)
                }
            }
        }
    }
}

/** The Finish FAB. While resting it shrinks to its icon and the rest toolbar unfolds out of its left side. */
@Composable
private fun FloatingControls(
    restTimer: RestTimer?,
    onAdjustRest: (deltaSeconds: Int) -> Unit,
    onSkipRest: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val motionScheme = MaterialTheme.motionScheme
    // Keeps the last timer on screen while the toolbar folds away.
    var lastTimer by remember { mutableStateOf(restTimer) }
    if (restTimer != null) lastTimer = restTimer
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp),
    ) {
        AnimatedVisibility(
            visible = restTimer != null,
            enter = expandHorizontally(motionScheme.defaultSpatialSpec(), expandFrom = Alignment.End) +
                fadeIn(motionScheme.defaultEffectsSpec()),
            exit = shrinkHorizontally(motionScheme.fastSpatialSpec(), shrinkTowards = Alignment.End) +
                fadeOut(motionScheme.fastEffectsSpec()),
            modifier = Modifier.align(Alignment.Center),
        ) {
            lastTimer?.let {
                RestToolbar(
                    timer = it,
                    onAdjust = onAdjustRest,
                    onSkip = onSkipRest,
                )
            }
        }
        val finish = stringResource(R.string.workout_finish)
        ExtendedFloatingActionButton(
            text = { Text(text = finish) },
            // The label folds away while resting, so the icon has to speak for itself.
            icon = { Icon(imageVector = Icons.Default.Check, contentDescription = finish.takeIf { restTimer != null }) },
            onClick = onFinish,
            expanded = restTimer == null,
            modifier = Modifier.align(Alignment.CenterEnd),
        )
    }
}

/**
 * Remaining rest in a wavy ring, with +15 s and skip. Ticks on whole seconds; the ring glides between
 * ticks and the number pulses through the last three.
 */
@Composable
private fun RestToolbar(
    timer: RestTimer,
    onAdjust: (deltaSeconds: Int) -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val remainingMs by produceState(initialValue = timer.remainingMillis(System.currentTimeMillis()), timer) {
        while (value > 0) {
            delay((value % 1_000).takeIf { it > 0 } ?: 1_000)
            value = timer.remainingMillis(System.currentTimeMillis())
        }
    }
    val progress by animateFloatAsState(
        targetValue = remainingMs / (timer.totalSeconds * 1_000f),
        animationSpec = tween(durationMillis = 1_000, easing = LinearEasing),
    )
    // Rounded up, so it reads 0:01 during the last second, not 0:00.
    val remainingSeconds = (remainingMs + 999) / 1_000
    val pulse = remember { Animatable(1f) }
    val pulseSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    LaunchedEffect(remainingSeconds) {
        if (remainingSeconds in 1..FINAL_COUNTDOWN_SECONDS) {
            pulse.snapTo(1.15f)
            pulse.animateTo(1f, pulseSpec)
        }
    }
    val step = UserSettings.REST_STEP_SECONDS
    HorizontalFloatingToolbar(
        expanded = true,
        colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
        modifier = modifier,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(48.dp).align(Alignment.CenterVertically)) {
            CircularWavyProgressIndicator(
                progress = { progress },
                trackColor = LocalContentColor.current.copy(alpha = 0.2f),
                modifier = Modifier.size(44.dp),
            )
            Icon(
                painter = painterResource(R.drawable.ic_timer),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = formatDuration(remainingSeconds),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .padding(horizontal = 8.dp)
                .align(Alignment.CenterVertically)
                .graphicsLayer {
                    scaleX = pulse.value
                    scaleY = pulse.value
                },
        )
        TextButton(
            onClick = { onAdjust(step) },
            colors = ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current),
            modifier = Modifier.align(Alignment.CenterVertically),
        ) {
            Text(text = stringResource(R.string.rest_increase, step))
        }
        IconButton(
            onClick = onSkip,
            modifier = Modifier.align(Alignment.CenterVertically),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_skip_next),
                contentDescription = stringResource(R.string.rest_skip_description),
            )
        }
    }
}

@Composable
private fun WorkoutOverlayHost(
    uiState: WorkoutUiState,
    onConfirmAddExercises: (List<Exercise>) -> Unit,
    onLinkSuperset: (exerciseKey: String, withKey: String) -> Unit,
    onMoveExercise: (fromKey: String, toKey: String) -> Unit,
    onAddWarmUpSets: (exerciseKey: String) -> Unit,
    onRestChange: (exerciseKey: String, seconds: Int?) -> Unit,
    onConfirmFinish: () -> Unit,
    onConfirmDiscard: () -> Unit,
    onConfirmRemoveExercise: (exerciseKey: String) -> Unit,
    onResolvePendingRoutine: (save: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    when (val overlay = uiState.overlay) {
        null -> Unit
        WorkoutOverlay.AddExercises -> AddExercisesSheet(
            onDismiss = onDismiss,
            onConfirm = onConfirmAddExercises,
        )
        WorkoutOverlay.ReorderExercises -> ReorderExercisesSheet(
            exercises = uiState.exercises,
            onMove = onMoveExercise,
            onDismiss = onDismiss,
        )
        is WorkoutOverlay.PickSuperset -> SupersetPickerSheet(
            exercises = uiState.exercises,
            exerciseKey = overlay.exerciseKey,
            onPick = { withKey -> onLinkSuperset(overlay.exerciseKey, withKey) },
            onDismiss = onDismiss,
        )
        is WorkoutOverlay.EditRest -> {
            val exercise = uiState.exercises.find { it.key == overlay.exerciseKey } ?: return
            RestEditorSheet(
                exerciseName = exercise.exercise.name,
                restSeconds = exercise.restSeconds,
                defaultSeconds = uiState.defaultRestSeconds,
                onRestChange = { onRestChange(overlay.exerciseKey, it) },
                onDismiss = onDismiss,
            )
        }
        is WorkoutOverlay.WarmUp -> {
            val exercise = uiState.exercises.find { it.key == overlay.exerciseKey } ?: return
            WarmUpSheet(
                exerciseName = exercise.exercise.name,
                targetKg = exercise.warmUpTargetKg ?: return,
                isBarbell = exercise.exercise.isBarbell,
                weightUnit = uiState.weightUnit,
                onAdd = { onAddWarmUpSets(overlay.exerciseKey) },
                onDismiss = onDismiss,
            )
        }
        is WorkoutOverlay.ConfirmFinish -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.workout_finish_title)) },
            text = if (overlay.uncheckedSets > 0) {
                {
                    Text(
                        pluralStringResource(
                            R.plurals.workout_unchecked_sets_dropped,
                            overlay.uncheckedSets,
                            overlay.uncheckedSets,
                        ),
                    )
                }
            } else {
                null
            },
            confirmButton = {
                TextButton(onClick = onConfirmFinish) { Text(stringResource(R.string.workout_finish)) }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            },
        )
        WorkoutOverlay.NothingCompleted -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.workout_nothing_completed_title)) },
            text = { Text(stringResource(R.string.workout_nothing_completed_message)) },
            confirmButton = {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.workout_keep_going)) }
            },
            dismissButton = {
                TextButton(onClick = onConfirmDiscard) { Text(stringResource(R.string.workout_discard)) }
            },
        )
        WorkoutOverlay.ConfirmDiscard -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.workout_discard_title)) },
            text = { Text(stringResource(R.string.workout_discard_message)) },
            confirmButton = {
                TextButton(onClick = onConfirmDiscard) { Text(stringResource(R.string.action_discard)) }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            },
        )
        is WorkoutOverlay.ConfirmRemoveExercise -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.workout_remove_exercise_title, overlay.name)) },
            text = { Text(stringResource(R.string.workout_remove_exercise_message)) },
            confirmButton = {
                TextButton(onClick = { onConfirmRemoveExercise(overlay.exerciseKey) }) {
                    Text(stringResource(R.string.action_remove))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            },
        )
        is WorkoutOverlay.UpdateRoutine -> AlertDialog(
            onDismissRequest = { onResolvePendingRoutine(false) },
            title = { Text(stringResource(R.string.workout_update_routine_title, uiState.routineName)) },
            text = { Text(stringResource(R.string.workout_update_routine_message)) },
            confirmButton = {
                TextButton(onClick = { onResolvePendingRoutine(true) }) {
                    Text(stringResource(R.string.workout_update_routine))
                }
            },
            dismissButton = {
                TextButton(onClick = { onResolvePendingRoutine(false) }) {
                    Text(stringResource(R.string.workout_keep_routine))
                }
            },
        )
        is WorkoutOverlay.SaveAsRoutine -> AlertDialog(
            onDismissRequest = { onResolvePendingRoutine(false) },
            title = { Text(stringResource(R.string.workout_save_as_routine_title)) },
            text = { Text(stringResource(R.string.workout_save_as_routine_message)) },
            confirmButton = {
                TextButton(onClick = { onResolvePendingRoutine(true) }) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { onResolvePendingRoutine(false) }) {
                    Text(stringResource(R.string.workout_not_now))
                }
            },
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun WorkoutScreenPreview() {
    WorkoutScreenSample(restTimer = null)
}

@Preview(showBackground = true)
@Composable
private fun WorkoutScreenRestingPreview() {
    WorkoutScreenSample(
        restTimer = RestTimer(endsAtMillis = System.currentTimeMillis() + 62_000, totalSeconds = 90),
    )
}

@Composable
private fun WorkoutScreenSample(restTimer: RestTimer?) {
    AppTheme {
        WorkoutScreen(
            uiState = WorkoutUiState(
                routineName = "Push Day",
                startedAt = Instant.now().minusSeconds(754),
                exercises = listOf(
                    ExerciseUiState(
                        exercise = Exercise(id = 1, name = "Bench Press", category = Category.CHEST),
                        sets = listOf(
                            SetUiState(reps = 8, weightKg = 80.0, isCompleted = true),
                            SetUiState(reps = 8, weightKg = 80.0),
                        ),
                    ),
                    ExerciseUiState(
                        exercise = Exercise(
                            id = 2,
                            name = "Plank",
                            category = Category.CORE,
                            trackingType = TrackingType.DURATION,
                        ),
                        sets = listOf(SetUiState(durationSeconds = 60)),
                    ),
                ),
                previousSets = mapOf(1 to listOf(LoggedSet(reps = 8, weightKg = 77.5, isCompleted = true))),
                restTimer = restTimer,
                isLoading = false,
            ),
            onBack = {},
            onFinish = {},
            onDiscard = {},
            onOpenAddExercises = {},
            onConfirmAddExercises = {},
            onRemoveExercise = {},
            onOpenSupersetPicker = {},
            onLinkSuperset = { _, _ -> },
            onUnlinkSuperset = {},
            onOpenReorder = {},
            onMoveExercise = { _, _ -> },
            onOpenWarmUp = {},
            onAddWarmUpSets = {},
            onOpenRestEditor = {},
            onStartRest = {},
            onRestChange = { _, _ -> },
            onEditSet = {},
            onNoteChange = {},
            onExerciseNoteChange = { _, _ -> },
            onAdjustRest = {},
            onSkipRest = {},
            onConfirmFinish = {},
            onConfirmDiscard = {},
            onConfirmRemoveExercise = {},
            onResolvePendingRoutine = {},
            onCloseOverlay = {},
        )
    }
}
