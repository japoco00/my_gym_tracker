package com.jacopo.mygymtracker.ui.exercises

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.domain.model.Category
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.TrackingType
import com.jacopo.mygymtracker.ui.components.AppHeader
import com.jacopo.mygymtracker.ui.components.DestructiveOverflowMenu
import com.jacopo.mygymtracker.ui.components.EmptyStateText
import com.jacopo.mygymtracker.ui.components.ExerciseEditorSheet
import com.jacopo.mygymtracker.ui.components.FloatingDockClearance
import com.jacopo.mygymtracker.ui.components.Pill
import com.jacopo.mygymtracker.ui.components.SectionLabel
import com.jacopo.mygymtracker.ui.components.TabScreenContainerColor
import com.jacopo.mygymtracker.ui.components.rememberClearFocusOnDrag
import com.jacopo.mygymtracker.ui.components.tabCascade
import com.jacopo.mygymtracker.ui.format.label
import com.jacopo.mygymtracker.ui.theme.AppTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisesScreen(
    uiState: ExercisesUiState,
    onQueryChange: (String) -> Unit,
    onCategoryFilterChange: (Category?) -> Unit,
    onCreateExercise: (name: String) -> Unit,
    onExerciseClick: (Exercise) -> Unit,
    onEditExercise: (Exercise) -> Unit,
    onDeleteExercise: (Exercise) -> Unit,
    onSaveExercise: (name: String, category: Category, trackingType: TrackingType, isBarbell: Boolean) -> Unit,
    onConfirmDelete: (Exercise) -> Unit,
    onDismissDialog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ExerciseDialogHost(
        uiState = uiState,
        onSaveExercise = onSaveExercise,
        onConfirmDelete = onConfirmDelete,
        onDismiss = onDismissDialog,
    )

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        topBar = {
            AppHeader(
                title = stringResource(R.string.exercises_title),
                scrollBehavior = scrollBehavior,
                pills = { if (!uiState.isLoading) CatalogPill(uiState.catalog.size) },
                modifier = Modifier.tabCascade(),
            ) {
                SearchField(
                    query = uiState.query,
                    onQueryChange = onQueryChange,
                    onSearch = { uiState.createNameWithoutMatches?.let(onCreateExercise) },
                )
                CategoryFilterRow(
                    categories = uiState.categories,
                    selected = uiState.categoryFilter,
                    onSelect = onCategoryFilterChange,
                )
            }
        },
        containerColor = TabScreenContainerColor,
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
    ) { innerPadding ->
        if (uiState.isLoading) return@Scaffold
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = FloatingDockClearance),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .nestedScroll(rememberClearFocusOnDrag()),
        ) {
            val createName = uiState.createName
            val createNameWithoutMatches = uiState.createNameWithoutMatches
            if (createNameWithoutMatches != null) {
                item(key = "create-card") {
                    CreateExerciseCard(
                        name = createNameWithoutMatches,
                        onClick = { onCreateExercise(createNameWithoutMatches) },
                        modifier = Modifier
                            .animateItem()
                            .tabCascade(),
                    )
                }
            } else if (uiState.query.isBlank() || createName != null) {
                // At the top, not the end, so creating never needs a search or a scroll. Hidden by an exact match.
                item(key = "create") {
                    CreateExerciseItem(
                        name = createName,
                        onClick = { onCreateExercise(createName.orEmpty()) },
                        modifier = Modifier
                            .animateItem()
                            .tabCascade()
                            .padding(bottom = 16.dp),
                    )
                }
            }
            if (uiState.visibleGroups.isEmpty() && createName == null) {
                item(key = "empty") {
                    EmptyStateText(
                        text = stringResource(R.string.exercises_empty),
                        modifier = Modifier
                            .tabCascade()
                            .padding(horizontal = 12.dp),
                    )
                }
            }
            uiState.visibleGroups.entries.forEachIndexed { groupIndex, (category, exercises) ->
                item(key = "category-${category.name}") {
                    SectionLabel(
                        text = category.label(),
                        modifier = Modifier
                            .animateItem()
                            .tabCascade()
                            .padding(top = if (groupIndex == 0) 0.dp else 16.dp),
                    )
                }
                itemsIndexed(items = exercises, key = { _, exercise -> checkNotNull(exercise.id) }) { index, exercise ->
                    ExerciseListItem(
                        exercise = exercise,
                        shapes = ListItemDefaults.segmentedShapes(index = index, count = exercises.size),
                        onClick = { onExerciseClick(exercise) },
                        onEdit = { onEditExercise(exercise) },
                        onDelete = { onDeleteExercise(exercise) },
                        modifier = Modifier
                            .animateItem()
                            .tabCascade(),
                    )
                }
            }
        }
    }
}

@Composable
private fun CatalogPill(count: Int) {
    Pill(icon = painterResource(R.drawable.ic_list), text = pluralStringResource(R.plurals.exercises_catalog_count, count, count))
}

/** A tonal one-row group that creates [name], or a blank exercise without one. */
@Composable
private fun CreateExerciseItem(name: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
        colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            leadingContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
        modifier = modifier,
        leadingContent = { Icon(imageVector = Icons.Default.Add, contentDescription = null) },
    ) {
        Text(
            text = if (name == null) {
                stringResource(R.string.exercises_create)
            } else {
                stringResource(R.string.exercises_create_named, name)
            },
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The whole list when the search matches nothing: a big primary card that creates [name]. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CreateExerciseCard(name: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(start = 20.dp, top = 28.dp, end = 20.dp, bottom = 24.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .padding(bottom = 6.dp)
                    .size(64.dp)
                    .background(MaterialTheme.colorScheme.primary, MaterialShapes.Cookie9Sided.toShape()),
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(32.dp),
                )
            }
            Text(
                text = stringResource(R.string.exercises_create_named, name),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.exercises_create_hint),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** A pill search field; Enter drops focus, which hides the keyboard, then runs [onSearch]. */
@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit, onSearch: () -> Unit) {
    val focusManager = LocalFocusManager.current
    val containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
    TextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(stringResource(R.string.exercises_search_hint)) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.action_clear))
                }
            }
        },
        singleLine = true,
        shape = CircleShape,
        // A pill without the filled field's underline, like a search bar.
        colors = TextFieldDefaults.colors(
            focusedContainerColor = containerColor,
            unfocusedContainerColor = containerColor,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(
            onSearch = {
                focusManager.clearFocus()
                onSearch()
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    )
}

/** One chip per category; tapping the selected chip clears the filter. */
@Composable
private fun CategoryFilterRow(
    categories: List<Category>,
    selected: Category?,
    onSelect: (Category?) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 16.dp),
    ) {
        items(items = categories, key = { it.name }) { category ->
            val isSelected = category == selected
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(category.takeUnless { isSelected }) },
                label = { Text(category.label()) },
                leadingIcon = if (isSelected) {
                    { Icon(Icons.Default.Check, contentDescription = null, Modifier.size(FilterChipDefaults.IconSize)) }
                } else {
                    null
                },
                modifier = Modifier.animateItem(),
            )
        }
    }
}

@Composable
private fun ExerciseListItem(
    exercise: Exercise,
    shapes: ListItemShapes,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        modifier = modifier,
        supportingContent = { Text(exercise.trackingType.label()) },
        trailingContent = { ExerciseMenu(onEdit = onEdit, onDelete = onDelete) },
    ) {
        Text(
            text = exercise.name,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ExerciseMenu(onEdit: () -> Unit, onDelete: () -> Unit) {
    DestructiveOverflowMenu(action = stringResource(R.string.action_delete), onAction = onDelete) { close ->
        DropdownMenuItem(
            text = { Text(stringResource(R.string.action_edit)) },
            leadingIcon = { Icon(imageVector = Icons.Default.Edit, contentDescription = null) },
            onClick = {
                close()
                onEdit()
            },
        )
    }
}

@Composable
private fun ExerciseDialogHost(
    uiState: ExercisesUiState,
    onSaveExercise: (name: String, category: Category, trackingType: TrackingType, isBarbell: Boolean) -> Unit,
    onConfirmDelete: (Exercise) -> Unit,
    onDismiss: () -> Unit,
) {
    when (val dialog = uiState.dialog) {
        null -> Unit
        // Keyed so an editor re-opened with a refused name is a new, visible sheet.
        is ExerciseDialog.Edit -> key(dialog) {
            ExerciseEditorSheet(
                exercise = dialog.exercise,
                onSave = onSaveExercise,
                onDismiss = onDismiss,
                initialName = dialog.name,
                defaultCategory = uiState.categoryFilter ?: Category.OTHER,
                isNameTaken = uiState::isNameTaken,
            )
        }
        is ExerciseDialog.ConfirmDelete -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.exercise_delete_title, dialog.exercise.name)) },
            text = { Text(stringResource(R.string.exercise_delete_message)) },
            confirmButton = {
                TextButton(onClick = { onConfirmDelete(dialog.exercise) }) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            },
        )
        is ExerciseDialog.InUse -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.exercise_in_use_title, dialog.exercise.name)) },
            text = { Text(stringResource(R.string.exercise_in_use_message)) },
            confirmButton = {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) }
            },
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ExercisesScreenPreview() {
    AppTheme {
        ExercisesScreen(
            uiState = ExercisesUiState(
                catalog = listOf(
                    Exercise(id = 1, name = "Bench Press", category = Category.CHEST),
                    Exercise(id = 2, name = "Incline Dumbbell Press", category = Category.CHEST),
                    Exercise(id = 3, name = "Squat", category = Category.LEGS),
                    Exercise(id = 4, name = "Plank", category = Category.CORE, trackingType = TrackingType.DURATION),
                ),
                categoryFilter = null,
                isLoading = false,
            ),
            onQueryChange = {},
            onCategoryFilterChange = {},
            onCreateExercise = {},
            onExerciseClick = {},
            onEditExercise = {},
            onDeleteExercise = {},
            onSaveExercise = { _, _, _, _ -> },
            onConfirmDelete = {},
            onDismissDialog = {},
        )
    }
}
