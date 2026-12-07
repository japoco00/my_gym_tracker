package com.jacopo.mygymtracker.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.domain.model.Category
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.ui.theme.AppTheme
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** Lifts the row being dragged above the others. */
private val DraggedElevation = 6.dp

/**
 * Lets the user drag [exercises] into a new order. Each move is passed to [onMove] right away,
 * so the caller saves it as it would any other edit; closing the sheet keeps the order.
 */
@Composable
fun ReorderExercisesSheet(
    exercises: List<ExerciseUiState>,
    onMove: (fromKey: String, toKey: String) -> Unit,
    onDismiss: () -> Unit,
) {
    AppBottomSheet(onDismissRequest = onDismiss) { hideThen ->
        ReorderExercisesContent(
            exercises = exercises,
            onMove = onMove,
            onDone = { hideThen(onDismiss) },
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

/** The ⋮ menu item that opens the [ReorderExercisesSheet]; [close] closes the menu first. */
@Composable
fun ReorderExercisesMenuItem(close: () -> Unit, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(R.string.action_reorder_exercises)) },
        leadingIcon = { Icon(painter = painterResource(R.drawable.ic_drag_handle), contentDescription = null) },
        onClick = {
            close()
            onClick()
        },
    )
}

@Composable
private fun ReorderExercisesContent(
    exercises: List<ExerciseUiState>,
    onMove: (fromKey: String, toKey: String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // The sheet's own copy, moved in the same frame as the drag so the dragged row doesn't flicker.
    var rows by remember { mutableStateOf(exercises) }
    val haptics = LocalHapticFeedback.current
    val move = { fromKey: String, toKey: String ->
        rows = rows.move(fromKey, toKey)
        onMove(fromKey, toKey)
    }
    val lazyListState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(lazyListState) { from, to ->
        move(from.key as String, to.key as String)
        haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
    }
    Column(modifier = modifier.padding(bottom = 24.dp)) {
        Text(
            text = stringResource(R.string.reorder_exercises_title),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Text(
            text = stringResource(R.string.reorder_exercises_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        LazyColumn(
            state = lazyListState,
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            // Inside the list's bounds, so the lifted row's shadow isn't cut off at the sides.
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
            modifier = Modifier.weight(1f, fill = false),
        ) {
            segmentedItems(items = rows, key = { it.key }) { exercise, shapes ->
                ReorderableItem(state = reorderState, key = exercise.key) { isDragging ->
                    val index = rows.indexOfFirst { it.key == exercise.key }
                    val moveUp = stringResource(R.string.reorder_move_up)
                    val moveDown = stringResource(R.string.reorder_move_down)
                    val elevation by animateDpAsState(if (isDragging) DraggedElevation else 0.dp)
                    // Lifted out of the group while dragged, so it shows as a card of its own.
                    val rowShapes = if (isDragging) ListItemDefaults.segmentedShapes(index = 0, count = 1) else shapes
                    SegmentedListItem(
                        shapes = rowShapes,
                        colors = if (isDragging) {
                            ListItemDefaults.segmentedColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        } else {
                            ListItemDefaults.segmentedColors()
                        },
                        trailingContent = {
                            IconButton(
                                onClick = {},
                                modifier = Modifier
                                    .draggableHandle(
                                        onDragStarted = {
                                            haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                                        },
                                        onDragStopped = {
                                            haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
                                        },
                                    )
                                    // TalkBack moves rows with the actions below instead.
                                    .clearAndSetSemantics {},
                            ) {
                                Icon(painter = painterResource(R.drawable.ic_drag_handle), contentDescription = null)
                            }
                        },
                        modifier = Modifier
                            .shadow(elevation = elevation, shape = rowShapes.shape)
                            .semantics {
                                customActions = listOfNotNull(
                                    rows.getOrNull(index - 1)?.let { above ->
                                        CustomAccessibilityAction(moveUp) {
                                            move(exercise.key, above.key)
                                            true
                                        }
                                    },
                                    rows.getOrNull(index + 1)?.let { below ->
                                        CustomAccessibilityAction(moveDown) {
                                            move(exercise.key, below.key)
                                            true
                                        }
                                    },
                                )
                            },
                    ) {
                        Text(text = exercise.exercise.name)
                    }
                }
            }
        }
        val height = ButtonDefaults.MediumContainerHeight
        Button(
            onClick = onDone,
            shapes = ButtonDefaults.shapesFor(height),
            contentPadding = ButtonDefaults.contentPaddingFor(height),
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .height(height),
        ) {
            Text(text = stringResource(R.string.action_done), style = ButtonDefaults.textStyleFor(height))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ReorderExercisesContentPreview() {
    AppTheme {
        Surface {
            ReorderExercisesContent(
                exercises = listOf(
                    ExerciseUiState(exercise = Exercise(id = 1, name = "Bench Press", category = Category.CHEST)),
                    ExerciseUiState(exercise = Exercise(id = 2, name = "Overhead Press", category = Category.SHOULDERS)),
                    ExerciseUiState(exercise = Exercise(id = 3, name = "Triceps Pushdown", category = Category.TRICEPS)),
                ),
                onMove = { _, _ -> },
                onDone = {},
            )
        }
    }
}
