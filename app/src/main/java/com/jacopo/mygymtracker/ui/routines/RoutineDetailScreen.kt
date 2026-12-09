package com.jacopo.mygymtracker.ui.routines

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.domain.model.Category
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.TrackingType
import com.jacopo.mygymtracker.ui.components.AddExercisesButton
import com.jacopo.mygymtracker.ui.components.AppHeader
import com.jacopo.mygymtracker.ui.components.BackButton
import com.jacopo.mygymtracker.ui.components.DestructiveOverflowMenu
import com.jacopo.mygymtracker.ui.components.EmptyStateText
import com.jacopo.mygymtracker.ui.components.ExerciseEditorSheet
import com.jacopo.mygymtracker.ui.components.ExerciseUiState
import com.jacopo.mygymtracker.ui.components.Pill
import com.jacopo.mygymtracker.ui.components.ReorderExercisesMenuItem
import com.jacopo.mygymtracker.ui.components.RestEditorSheet
import com.jacopo.mygymtracker.ui.components.SetEdit
import com.jacopo.mygymtracker.ui.components.ReorderExercisesSheet
import com.jacopo.mygymtracker.ui.components.SetEditorSheet
import com.jacopo.mygymtracker.ui.components.SetUiState
import com.jacopo.mygymtracker.ui.components.headerTitle
import com.jacopo.mygymtracker.ui.components.rememberClearFocusOnDrag
import com.jacopo.mygymtracker.ui.exercises.AddExercisesSheet
import com.jacopo.mygymtracker.ui.theme.AppTheme

/** Creates or edits a routine. Edits save as you go, so there is no Save button. */
@Composable
fun RoutineDetailScreen(
    uiState: RoutineDetailUiState,
    onBack: () -> Unit,
    onNameChange: (String) -> Unit,
    onNoteChange: (String) -> Unit,
    onOpenAddExercises: () -> Unit,
    onConfirmAddExercises: (List<Exercise>) -> Unit,
    onOpenNewExercise: () -> Unit,
    onConfirmNewExercise: (name: String, Category, TrackingType, isBarbell: Boolean) -> Unit,
    onRemoveExercise: (exerciseKey: String) -> Unit,
    onOpenReorder: () -> Unit,
    onMoveExercise: (fromKey: String, toKey: String) -> Unit,
    onOpenRestEditor: (exerciseKey: String) -> Unit,
    onRestChange: (exerciseKey: String, seconds: Int?) -> Unit,
    onOpenSet: (exerciseKey: String, setKey: String) -> Unit,
    onEditSet: (SetEdit) -> Unit,
    onRequestDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onCloseOverlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        topBar = {
            if (!uiState.isLoading) {
                RoutineHeader(
                    name = uiState.name,
                    isNew = uiState.id == null,
                    note = uiState.note.orEmpty(),
                    exerciseCount = uiState.exercises.size,
                    setCount = uiState.setCount,
                    scrollBehavior = scrollBehavior,
                    onBack = onBack,
                    onNameChange = onNameChange,
                    onNoteChange = onNoteChange,
                    onReorder = onOpenReorder.takeIf { uiState.exercises.size > 1 },
                    onDelete = onRequestDelete,
                )
            }
        },
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
    ) { innerPadding ->
        if (uiState.isLoading) return@Scaffold
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                // Scrolling collapses the header, hiding the name field without unfocusing it.
                .nestedScroll(rememberClearFocusOnDrag()),
        ) {
            items(items = uiState.exercises, key = { it.key }) { exercise ->
                val exerciseKey = exercise.key
                RoutineExerciseSection(
                    exercise = exercise,
                    weightUnit = uiState.weightUnit,
                    defaultRestSeconds = uiState.defaultRestSeconds,
                    onRemove = { onRemoveExercise(exerciseKey) },
                    onEditRest = { onOpenRestEditor(exerciseKey) },
                    onOpenSet = { setKey -> onOpenSet(exerciseKey, setKey) },
                    onEditSet = onEditSet,
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem(),
                )
            }
            if (uiState.exercises.isEmpty()) {
                item(key = "empty") {
                    EmptyStateText(
                        text = stringResource(R.string.routine_editor_empty),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 32.dp, vertical = 48.dp),
                    )
                }
            }
            item(key = "add-exercises") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                ) {
                    AddExercisesButton(onClick = onOpenAddExercises, text = stringResource(R.string.routine_add_from_catalog))
                    TextButton(onClick = onOpenNewExercise) {
                        Text(text = stringResource(R.string.routine_add_new_exercise))
                    }
                }
            }
        }
    }

    when (val overlay = uiState.overlay) {
        null -> Unit
        RoutineDetailOverlay.AddExercises -> AddExercisesSheet(
            onDismiss = onCloseOverlay,
            onConfirm = onConfirmAddExercises,
        )
        RoutineDetailOverlay.NewExercise -> ExerciseEditorSheet(
            exercise = null,
            onSave = onConfirmNewExercise,
            onDismiss = onCloseOverlay,
            isNameTaken = uiState::isNameTaken,
        )
        // No canComplete or hasRpe: a planned set has nothing to tick or rate, so the main button just closes.
        is RoutineDetailOverlay.EditSet -> SetEditorSheet(
            exercises = uiState.exercises,
            exerciseKey = overlay.exerciseKey,
            setKey = overlay.setKey,
            weightUnit = uiState.weightUnit,
            plates = uiState.plates,
            onEdit = onEditSet,
            onDismiss = onCloseOverlay,
        )
        is RoutineDetailOverlay.EditRest -> {
            val exercise = uiState.exercises.find { it.key == overlay.exerciseKey } ?: return
            RestEditorSheet(
                exerciseName = exercise.exercise.name,
                restSeconds = exercise.restSeconds,
                defaultSeconds = uiState.defaultRestSeconds,
                onRestChange = { onRestChange(overlay.exerciseKey, it) },
                onDismiss = onCloseOverlay,
            )
        }
        RoutineDetailOverlay.ReorderExercises -> ReorderExercisesSheet(
            exercises = uiState.exercises,
            onMove = onMoveExercise,
            onDismiss = onCloseOverlay,
        )
        RoutineDetailOverlay.ConfirmDelete -> AlertDialog(
            onDismissRequest = onCloseOverlay,
            title = {
                val name = uiState.name.ifBlank { stringResource(R.string.routine_untitled) }
                Text(stringResource(R.string.routine_delete_title, name))
            },
            text = { Text(stringResource(R.string.routine_delete_message)) },
            confirmButton = {
                TextButton(onClick = onConfirmDelete) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = onCloseOverlay) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

/**
 * The routine's name is the header's title, and editable in place, with its note underneath.
 *
 * @param isNew a new routine opens with the keyboard up on its name, once only.
 * @param onReorder opens the reorder sheet; null hides the menu item, as there's nothing to reorder.
 */
@Composable
private fun RoutineHeader(
    name: String,
    isNew: Boolean,
    note: String,
    exerciseCount: Int,
    setCount: Int,
    scrollBehavior: TopAppBarScrollBehavior,
    onBack: () -> Unit,
    onNameChange: (String) -> Unit,
    onNoteChange: (String) -> Unit,
    onReorder: (() -> Unit)?,
    onDelete: () -> Unit,
) {
    val untitled = stringResource(R.string.routine_untitled)
    val exercises = pluralStringResource(R.plurals.routine_exercise_count, exerciseCount, exerciseCount)
    val focusManager = LocalFocusManager.current
    val nameFocusRequester = remember { FocusRequester() }
    // Saved, so a rotation doesn't bring the keyboard back.
    var isNameFocusPending by rememberSaveable { mutableStateOf(isNew) }
    AppHeader(
        title = { expanded ->
            if (expanded) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HeaderTextField(
                        value = name,
                        onValueChange = onNameChange,
                        placeholder = untitled,
                        textStyle = MaterialTheme.typography.headerTitle.copy(color = LocalContentColor.current),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next,
                        ),
                        modifier = Modifier.focusRequester(nameFocusRequester),
                    )
                    if (isNameFocusPending) {
                        // Next to the field, so the requester is attached by the time this runs.
                        LaunchedEffect(Unit) {
                            nameFocusRequester.requestFocus()
                            isNameFocusPending = false
                        }
                    }
                    HeaderTextField(
                        value = note,
                        onValueChange = onNoteChange,
                        placeholder = stringResource(R.string.routine_note_hint),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            } else {
                Text(text = name.ifBlank { untitled }, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        scrollBehavior = scrollBehavior,
        navigationIcon = {
            BackButton(onClick = onBack)
        },
        actions = {
            DestructiveOverflowMenu(action = stringResource(R.string.routine_delete), onAction = onDelete) { close ->
                if (onReorder != null) ReorderExercisesMenuItem(close = close, onClick = onReorder)
            }
        },
        pills = {
            Pill { Text(text = exercises) }
            Pill { Text(text = pluralStringResource(R.plurals.history_set_count, setCount, setCount)) }
        },
        collapsedSubtitle = { Text(text = exercises) },
        // Default height plus the note line.
        expandedHeight = 196.dp,
    )
}

/** A borderless single-line field that looks like the text it edits, with a [placeholder] when empty. */
@Composable
private fun HeaderTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    textStyle: TextStyle,
    keyboardOptions: KeyboardOptions,
    modifier: Modifier = Modifier,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    // shortcut: the value-based overload is deprecated since Foundation 1.13; moving to
    // TextFieldState means the view model owns the name and note state.
    @Suppress("DEPRECATION")
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = textStyle,
        singleLine = true,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        decorationBox = { innerTextField ->
            Box {
                if (value.isEmpty()) {
                    Text(text = placeholder, style = textStyle, color = MaterialTheme.colorScheme.outline)
                }
                innerTextField()
            }
        },
        modifier = modifier.fillMaxWidth(),
    )
}

@Preview(showBackground = true)
@Composable
private fun RoutineDetailScreenPreview() {
    AppTheme {
        RoutineDetailScreen(
            uiState = RoutineDetailUiState(
                id = 1,
                name = "Push day",
                isLoading = false,
                exercises = listOf(
                    ExerciseUiState(
                        exercise = Exercise(id = 1, name = "Bench Press", category = Category.CHEST),
                        sets = List(3) { SetUiState(reps = 8, weightKg = 80.0) },
                    ),
                    ExerciseUiState(
                        exercise = Exercise(
                            id = 2,
                            name = "Plank",
                            category = Category.CORE,
                            trackingType = TrackingType.DURATION,
                        ),
                        sets = List(2) { SetUiState(durationSeconds = 60) },
                    ),
                ),
            ),
            onBack = {},
            onNameChange = {},
            onNoteChange = {},
            onOpenAddExercises = {},
            onConfirmAddExercises = {},
            onOpenNewExercise = {},
            onConfirmNewExercise = { _, _, _, _ -> },
            onRemoveExercise = {},
            onOpenReorder = {},
            onMoveExercise = { _, _ -> },
            onOpenRestEditor = {},
            onRestChange = { _, _ -> },
            onOpenSet = { _, _ -> },
            onEditSet = {},
            onRequestDelete = {},
            onConfirmDelete = {},
            onCloseOverlay = {},
        )
    }
}
