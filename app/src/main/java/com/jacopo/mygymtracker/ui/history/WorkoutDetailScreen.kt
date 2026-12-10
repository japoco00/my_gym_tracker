package com.jacopo.mygymtracker.ui.history

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.domain.model.Category
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.LoggedSet
import com.jacopo.mygymtracker.domain.model.WorkoutExercise
import com.jacopo.mygymtracker.domain.model.WorkoutSession
import com.jacopo.mygymtracker.domain.model.supersetLetters
import com.jacopo.mygymtracker.ui.components.AddExercisesButton
import com.jacopo.mygymtracker.ui.components.AppHeader
import com.jacopo.mygymtracker.ui.components.BackButton
import com.jacopo.mygymtracker.ui.components.DestructiveOverflowMenu
import com.jacopo.mygymtracker.ui.components.NoteField
import com.jacopo.mygymtracker.ui.components.NoteText
import com.jacopo.mygymtracker.ui.components.Pill
import com.jacopo.mygymtracker.ui.components.SetEdit
import com.jacopo.mygymtracker.ui.components.ShapeBadge
import com.jacopo.mygymtracker.ui.components.rememberClearFocusOnDrag
import com.jacopo.mygymtracker.ui.exercises.AddExercisesSheet
import com.jacopo.mygymtracker.ui.format.formatDate
import com.jacopo.mygymtracker.ui.format.formatDuration
import com.jacopo.mygymtracker.ui.format.formatVolume
import com.jacopo.mygymtracker.ui.theme.AppTheme
import java.time.Instant
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Lets the screen slide mostly in before the celebration starts. */
private const val CELEBRATION_DELAY_MS = 300L
private const val COUNT_UP_MS = 900
private const val PILL_DELAY_MS = 150L
private const val PILL_STAGGER_MS = 70L
private const val PILL_RISE_MS = 300

/** Material's emphasized decelerate curve: fast out of the gate, long settle. */
private val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

@Composable
fun WorkoutDetailScreen(
    uiState: WorkoutDetailUiState,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onCancelEdit: () -> Unit,
    onConfirmDiscardEdits: () -> Unit,
    onSaveEdits: () -> Unit,
    onDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onExerciseClick: (exerciseId: Int) -> Unit,
    onOpenAddExercises: () -> Unit,
    onConfirmAddExercises: (List<Exercise>) -> Unit,
    onEditSet: (SetEdit) -> Unit,
    onNoteChange: (String) -> Unit,
    onExerciseNoteChange: (exerciseKey: String, note: String) -> Unit,
    onCloseOverlay: () -> Unit,
    modifier: Modifier = Modifier,
    celebrate: Boolean = false,
) {
    BackHandler(enabled = uiState.isEditing, onBack = onCancelEdit)

    when (uiState.overlay) {
        null -> Unit
        WorkoutDetailOverlay.AddExercises -> AddExercisesSheet(
            onDismiss = onCloseOverlay,
            onConfirm = onConfirmAddExercises,
        )
        WorkoutDetailOverlay.ConfirmDiscard -> AlertDialog(
            onDismissRequest = onCloseOverlay,
            title = { Text(stringResource(R.string.history_discard_edits_title)) },
            confirmButton = {
                TextButton(onClick = onConfirmDiscardEdits) { Text(stringResource(R.string.action_discard)) }
            },
            dismissButton = {
                TextButton(onClick = onCloseOverlay) { Text(stringResource(R.string.history_keep_editing)) }
            },
        )
        WorkoutDetailOverlay.ConfirmDelete -> AlertDialog(
            onDismissRequest = onCloseOverlay,
            title = { Text(stringResource(R.string.history_delete_title)) },
            text = { Text(stringResource(R.string.history_delete_message)) },
            confirmButton = {
                TextButton(onClick = onConfirmDelete) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = onCloseOverlay) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        topBar = {
            uiState.workout?.let { workout ->
                WorkoutDetailHeader(
                    workout = workout,
                    uiState = uiState,
                    celebrate = celebrate,
                    scrollBehavior = scrollBehavior,
                    onBack = onBack,
                    onEdit = onEdit,
                    onCancelEdit = onCancelEdit,
                    onSaveEdits = onSaveEdits,
                    onDelete = onDelete,
                )
            }
        },
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
    ) { innerPadding ->
        val workout = uiState.workout ?: return@Scaffold
        val edits = uiState.edits
        LazyColumn(
            contentPadding = PaddingValues(bottom = 16.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                // Scrolling away from a set being typed in closes the keyboard.
                .nestedScroll(rememberClearFocusOnDrag()),
        ) {
            val noteModifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)
            if (edits == null) {
                workout.note?.let { note ->
                    item(key = "note") { NoteText(note = note, modifier = noteModifier) }
                }
                val supersetLetters = workout.exercises.map { it.supersetId }.supersetLetters()
                itemsIndexed(workout.exercises) { index, exercise ->
                    LoggedExerciseSection(
                        exercise = exercise,
                        supersetLetter = supersetLetters[index],
                        prSetIndex = uiState.prSetIndexes.getOrNull(index),
                        weightUnit = uiState.weightUnit,
                        onClick = exercise.exercise.id?.let { exerciseId -> { onExerciseClick(exerciseId) } },
                    )
                }
            } else {
                item(key = "note") { NoteField(value = edits.note, onValueChange = onNoteChange, modifier = noteModifier) }
                if (!uiState.canSave) {
                    item(key = "needs-set") {
                        Text(
                            text = stringResource(R.string.history_edit_needs_set),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(start = 20.dp, top = 16.dp, end = 20.dp),
                        )
                    }
                }
                val supersetLetters = edits.exercises.map { it.supersetId }.supersetLetters()
                itemsIndexed(items = edits.exercises, key = { _, exercise -> exercise.key }) { index, exercise ->
                    val exerciseKey = exercise.key
                    EditableExerciseSection(
                        exercise = exercise,
                        supersetLetter = supersetLetters[index],
                        weightUnit = uiState.weightUnit,
                        barbell = uiState.barbell,
                        onNoteChange = { onExerciseNoteChange(exerciseKey, it) },
                        onEditSet = onEditSet,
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
}

/**
 * The routine's name over date, duration and volume pills, with a sets badge. Viewing offers
 * Edit and Delete; editing swaps them for Close and Save. With [celebrate], plays [Celebration].
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WorkoutDetailHeader(
    workout: WorkoutSession,
    uiState: WorkoutDetailUiState,
    celebrate: Boolean,
    scrollBehavior: TopAppBarScrollBehavior,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onCancelEdit: () -> Unit,
    onSaveEdits: () -> Unit,
    onDelete: () -> Unit,
) {
    val date = formatDate(workout.startedAt)
    val celebration = rememberCelebration(celebrate)
    val countUp = celebration.countUp.value
    AppHeader(
        title = workout.routineName,
        scrollBehavior = scrollBehavior,
        navigationIcon = {
            if (uiState.isEditing) {
                IconButton(onClick = onCancelEdit) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = stringResource(R.string.action_cancel))
                }
            } else {
                BackButton(onClick = onBack)
            }
        },
        actions = {
            ShapeBadge(
                shape = MaterialShapes.SoftBurst,
                value = (uiState.setCount * countUp).roundToInt().toString(),
                label = stringResource(R.string.workout_sets_badge),
                contentDescription = pluralStringResource(R.plurals.history_set_count, uiState.setCount, uiState.setCount),
                modifier = Modifier.graphicsLayer {
                    scaleX = celebration.badgeScale.value
                    scaleY = celebration.badgeScale.value
                },
                shapeModifier = Modifier.graphicsLayer { rotationZ = celebration.shapeRotation.value },
            )
            if (uiState.isEditing) {
                Button(
                    onClick = onSaveEdits,
                    enabled = uiState.canSave,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.padding(start = 8.dp, end = 8.dp),
                ) {
                    Icon(imageVector = Icons.Default.Check, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                    Spacer(modifier = Modifier.size(ButtonDefaults.IconSpacing))
                    Text(text = stringResource(R.string.action_save))
                }
            } else {
                IconButton(onClick = onEdit) {
                    Icon(imageVector = Icons.Default.Edit, contentDescription = stringResource(R.string.action_edit))
                }
                DestructiveOverflowMenu(action = stringResource(R.string.history_delete), onAction = onDelete)
            }
        },
        pills = {
            Pill(icon = painterResource(R.drawable.ic_history), text = date, modifier = Modifier.risingIn(celebration.pills[0]))
            Pill(
                icon = painterResource(R.drawable.ic_timer),
                text = formatDuration((uiState.durationSeconds * countUp).toLong()),
                modifier = Modifier.risingIn(celebration.pills[1]),
            )
            if (uiState.volumeKg > 0) {
                Pill(modifier = Modifier.risingIn(celebration.pills[2])) {
                    Text(text = uiState.weightUnit.formatVolume(uiState.volumeKg * countUp))
                }
            }
        },
        collapsedSubtitle = {
            Text(text = if (uiState.isEditing) stringResource(R.string.history_edit_title) else date)
        },
    )
}

/**
 * The finish celebration: the sets badge pops in spinning, the pills rise in one by one and the
 * numbers count up from zero. Everything starts at its end when there's nothing to play.
 */
@Stable
private class Celebration(played: Boolean) {
    val badgeScale = Animatable(if (played) 1f else 0f)
    val shapeRotation = Animatable(if (played) 0f else -120f)
    val countUp = Animatable(if (played) 1f else 0f)
    val pills = List(3) { Animatable(if (played) 1f else 0f) }

    suspend fun play() = coroutineScope {
        launch { badgeScale.animateTo(1f, spring(Spring.DampingRatioMediumBouncy)) }
        launch { shapeRotation.animateTo(0f, spring(stiffness = Spring.StiffnessLow)) }
        launch { countUp.animateTo(1f, tween(COUNT_UP_MS, easing = EmphasizedDecelerate)) }
        pills.forEachIndexed { index, pill ->
            launch {
                delay(PILL_DELAY_MS + PILL_STAGGER_MS * index)
                pill.animateTo(1f, tween(PILL_RISE_MS, easing = LinearOutSlowInEasing))
            }
        }
    }
}

/**
 * Plays the [Celebration] once, when [celebrate] and the screen is mostly in. Saved, so rotating
 * or coming back from another screen doesn't replay it.
 */
@Composable
private fun rememberCelebration(celebrate: Boolean): Celebration {
    var played by rememberSaveable { mutableStateOf(!celebrate) }
    val celebration = remember { Celebration(played) }
    LaunchedEffect(Unit) {
        if (played) return@LaunchedEffect
        played = true
        delay(CELEBRATION_DELAY_MS)
        celebration.play()
    }
    return celebration
}

/** Fades in while rising its last 8 dp, as [progress] goes from 0 to 1. */
private fun Modifier.risingIn(progress: Animatable<Float, *>): Modifier = graphicsLayer {
    alpha = progress.value
    translationY = (1f - progress.value) * 8.dp.toPx()
}

@Preview(showBackground = true)
@Composable
private fun WorkoutDetailScreenPreview() {
    val now = Instant.now()
    AppTheme {
        WorkoutDetailScreen(
            uiState = WorkoutDetailUiState(
                workout = WorkoutSession(
                    id = 1,
                    routineId = 1,
                    routineName = "Push Day",
                    startedAt = now.minusSeconds(3_134),
                    finishedAt = now,
                    exercises = listOf(
                        WorkoutExercise(
                            exercise = Exercise(id = 1, name = "Bench Press", category = Category.CHEST),
                            sets = listOf(
                                LoggedSet(reps = 8, weightKg = 80.0, isCompleted = true),
                                LoggedSet(reps = 7, weightKg = 82.5, isCompleted = true),
                            ),
                        ),
                    ),
                    note = "Shoulder felt fine today",
                ),
                prSetIndexes = listOf(1),
            ),
            onBack = {},
            onEdit = {},
            onCancelEdit = {},
            onConfirmDiscardEdits = {},
            onSaveEdits = {},
            onDelete = {},
            onConfirmDelete = {},
            onExerciseClick = {},
            onOpenAddExercises = {},
            onConfirmAddExercises = {},
            onEditSet = {},
            onNoteChange = {},
            onExerciseNoteChange = { _, _ -> },
            onCloseOverlay = {},
        )
    }
}
