package com.jacopo.mygymtracker.ui.exercises

import androidx.annotation.PluralsRes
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.jacopo.mygymtracker.domain.model.LibraryExercise
import com.jacopo.mygymtracker.domain.model.TrackingType
import com.jacopo.mygymtracker.ui.components.AppHeader
import com.jacopo.mygymtracker.ui.components.ConnectedToggles
import com.jacopo.mygymtracker.ui.components.DestructiveOverflowMenu
import com.jacopo.mygymtracker.ui.components.EmptyStateText
import com.jacopo.mygymtracker.ui.components.ExerciseEditorSheet
import com.jacopo.mygymtracker.ui.components.ExerciseThumbnail
import com.jacopo.mygymtracker.ui.components.FloatingDockClearance
import com.jacopo.mygymtracker.ui.components.GymVisualCredit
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
    query: String,
    onQueryChange: (String) -> Unit,
    onCategoryFilterChange: (Category?) -> Unit,
    onLibraryShownChange: (Boolean) -> Unit,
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
    var howToId by rememberSaveable { mutableStateOf<String?>(null) }
    howToId?.let { ExerciseHowToSheet(libraryId = it, onDismiss = { howToId = null }) }

    val list = uiState.list
    // One per list, so each keeps its place while the other is shown.
    val mineListState = rememberLazyListState()
    val libraryListState = rememberLazyListState()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        topBar = {
            AppHeader(
                title = stringResource(R.string.exercises_title),
                scrollBehavior = scrollBehavior,
                actions = {
                    ConnectedToggles(
                        options = listOf(false, true),
                        selected = list.isLibraryShown,
                        onSelect = onLibraryShownChange,
                        label = { isLibrary ->
                            stringResource(
                                if (isLibrary) R.string.exercises_source_library else R.string.exercises_source_mine,
                            )
                        },
                        modifier = Modifier.padding(end = 12.dp),
                    )
                },
                pills = {
                    val library = list.library
                    when {
                        uiState.isLoading -> Unit
                        !list.isLibraryShown -> CountPill(R.plurals.exercises_catalog_count, list.catalog.size)
                        library != null -> CountPill(R.plurals.exercises_library_count, library.entries.size)
                    }
                },
                modifier = Modifier.tabCascade(),
            ) {
                SearchField(
                    query = query,
                    onQueryChange = onQueryChange,
                    // Skipped while the results still lag behind the query: the card holds the old name.
                    onSearch = {
                        val card = list.header as? ExercisesHeader.CreateCard
                        if (card != null && list.query == query) onCreateExercise(card.name)
                    },
                )
                CategoryFilterRow(
                    categories = list.categories,
                    selected = list.categoryFilter,
                    onSelect = onCategoryFilterChange,
                )
            }
        },
        containerColor = TabScreenContainerColor,
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
    ) { innerPadding ->
        if (uiState.isLoading) return@Scaffold
        LazyColumn(
            state = if (list.isLibraryShown) libraryListState else mineListState,
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = FloatingDockClearance),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .nestedScroll(rememberClearFocusOnDrag()),
        ) {
            if (list.isLibraryShown) {
                libraryItems(
                    groups = list.libraryGroups,
                    isLoaded = list.library != null,
                    onEntryClick = { howToId = it.id },
                )
            } else {
                mineItems(
                    list = list,
                    onCreateExercise = onCreateExercise,
                    onShowLibrary = { onLibraryShownChange(true) },
                    onExerciseClick = onExerciseClick,
                    onEditExercise = onEditExercise,
                    onDeleteExercise = onDeleteExercise,
                    onShowHowTo = { howToId = it.id },
                )
            }
        }
    }
}

/**
 * Your exercises, under a group that creates one and, when the search also matches library entries that aren't
 * yours, leads to them; over the credit when one of them shows a library still.
 */
private fun LazyListScope.mineItems(
    list: ExerciseList,
    onCreateExercise: (name: String) -> Unit,
    onShowLibrary: () -> Unit,
    onExerciseClick: (Exercise) -> Unit,
    onEditExercise: (Exercise) -> Unit,
    onDeleteExercise: (Exercise) -> Unit,
    onShowHowTo: (LibraryExercise) -> Unit,
) {
    when (val header = list.header) {
        is ExercisesHeader.CreateCard -> item(key = "create-card") {
            CreateExerciseCard(
                name = header.name,
                onClick = { onCreateExercise(header.name) },
                modifier = Modifier
                    .animateItem()
                    .tabCascade(),
            )
        }
        // At the top, not the end, so creating never needs a search or a scroll.
        is ExercisesHeader.Rows -> {
            val createName = header.createName
            val libraryMatches = header.libraryMatches
            val count = listOf(createName != null, libraryMatches > 0).count { it }
            if (createName != null) {
                item(key = "create") {
                    CreateExerciseItem(
                        name = createName,
                        shapes = ListItemDefaults.segmentedShapes(index = 0, count = count),
                        onClick = { onCreateExercise(createName) },
                        modifier = Modifier
                            .animateItem()
                            .tabCascade()
                            .padding(bottom = if (count == 1) 16.dp else 0.dp),
                    )
                }
            }
            if (libraryMatches > 0) {
                item(key = "library-matches") {
                    LibraryMatchesItem(
                        count = libraryMatches,
                        shapes = ListItemDefaults.segmentedShapes(index = count - 1, count = count),
                        onClick = onShowLibrary,
                        modifier = Modifier
                            .animateItem()
                            .tabCascade()
                            .padding(bottom = 16.dp),
                    )
                }
            }
        }
    }
    if (list.visibleGroups.isEmpty() && list.createName == null) {
        item(key = "empty") {
            EmptyStateText(
                text = stringResource(R.string.exercises_empty),
                modifier = Modifier
                    .tabCascade()
                    .padding(horizontal = 12.dp),
            )
        }
    }
    list.visibleGroups.entries.forEachIndexed { groupIndex, (category, exercises) ->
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
            val entry = list.library?.entryOf(exercise)
            ExerciseListItem(
                exercise = exercise,
                entry = entry,
                shapes = ListItemDefaults.segmentedShapes(index = index, count = exercises.size),
                onClick = { onExerciseClick(exercise) },
                onEdit = { onEditExercise(exercise) },
                onDelete = { onDeleteExercise(exercise) },
                onShowHowTo = entry?.let { { onShowHowTo(it) } },
                modifier = Modifier
                    .animateItem()
                    .tabCascade(),
            )
        }
    }
    if (list.showsLibraryStills) {
        item(key = "credit") {
            GymVisualCredit(
                modifier = Modifier
                    .animateItem()
                    .tabCascade()
                    .padding(start = 12.dp, top = 16.dp),
            )
        }
    }
}

/** The library by category, under the credit its pictures require. Nothing until it has loaded. */
private fun LazyListScope.libraryItems(
    groups: Map<Category, List<LibraryExercise>>,
    isLoaded: Boolean,
    onEntryClick: (LibraryExercise) -> Unit,
) {
    if (!isLoaded) return
    if (groups.isEmpty()) {
        item(key = "empty") {
            EmptyStateText(
                text = stringResource(R.string.exercises_empty),
                modifier = Modifier
                    .tabCascade()
                    .padding(horizontal = 12.dp),
            )
        }
        return
    }
    item(key = "credit") {
        GymVisualCredit(
            modifier = Modifier
                .animateItem()
                .tabCascade()
                .padding(start = 12.dp, bottom = 12.dp),
        )
    }
    groups.entries.forEachIndexed { groupIndex, (category, entries) ->
        item(key = "category-${category.name}") {
            SectionLabel(
                text = category.label(),
                modifier = Modifier
                    .animateItem()
                    .tabCascade()
                    .padding(top = if (groupIndex == 0) 0.dp else 16.dp),
            )
        }
        itemsIndexed(items = entries, key = { _, entry -> entry.id }) { index, entry ->
            LibraryListItem(
                entry = entry,
                shapes = ListItemDefaults.segmentedShapes(index = index, count = entries.size),
                onClick = { onEntryClick(entry) },
                modifier = Modifier
                    .animateItem()
                    .tabCascade(),
            )
        }
    }
}

@Composable
private fun CountPill(@PluralsRes text: Int, count: Int) {
    Pill(icon = painterResource(R.drawable.ic_list), text = pluralStringResource(text, count, count))
}

/** The tonal colours of the actions above your exercises. */
@Composable
private fun actionItemColors() = ListItemDefaults.segmentedColors(
    containerColor = MaterialTheme.colorScheme.secondaryContainer,
    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    leadingContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    trailingContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
)

/** A tonal row that creates [name], or a blank exercise when it's empty. */
@Composable
private fun CreateExerciseItem(
    name: String,
    shapes: ListItemShapes,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        colors = actionItemColors(),
        modifier = modifier,
        leadingContent = { Icon(imageVector = Icons.Default.Add, contentDescription = null) },
    ) {
        Text(
            text = if (name.isEmpty()) {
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

/** A tonal row that shows the library, where the search also finds [count] entries that aren't yours. */
@Composable
private fun LibraryMatchesItem(count: Int, shapes: ListItemShapes, onClick: () -> Unit, modifier: Modifier = Modifier) {
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        colors = actionItemColors(),
        modifier = modifier,
        leadingContent = { Icon(imageVector = Icons.Default.Search, contentDescription = null) },
        trailingContent = {
            Icon(imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        },
    ) {
        Text(
            text = pluralStringResource(R.plurals.exercises_library_matches, count, count),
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
    entry: LibraryExercise?,
    shapes: ListItemShapes,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onShowHowTo: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        modifier = modifier,
        leadingContent = { ExerciseThumbnail(entry) },
        supportingContent = { Text(exercise.trackingType.label()) },
        trailingContent = { ExerciseMenu(onEdit = onEdit, onDelete = onDelete, onShowHowTo = onShowHowTo) },
    ) {
        Text(
            text = exercise.name,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A library entry; tapping it shows how it's done. */
@Composable
private fun LibraryListItem(
    entry: LibraryExercise,
    shapes: ListItemShapes,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        modifier = modifier,
        leadingContent = { ExerciseThumbnail(entry) },
        supportingContent = { Text(entry.target) },
    ) {
        Text(
            text = entry.name,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Edit and delete, after "How to" when [onShowHowTo] isn't `null`. */
@Composable
private fun ExerciseMenu(onEdit: () -> Unit, onDelete: () -> Unit, onShowHowTo: (() -> Unit)?) {
    DestructiveOverflowMenu(action = stringResource(R.string.action_delete), onAction = onDelete) { close ->
        if (onShowHowTo != null) HowToMenuItem(close = close, onClick = onShowHowTo)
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
                defaultCategory = uiState.list.categoryFilter ?: Category.OTHER,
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
                list = ExerciseList(
                    catalog = listOf(
                        Exercise(id = 1, name = "Bench Press", category = Category.CHEST),
                        Exercise(id = 2, name = "Incline Dumbbell Press", category = Category.CHEST),
                        Exercise(id = 3, name = "Squat", category = Category.LEGS),
                        Exercise(id = 4, name = "Plank", category = Category.CORE, trackingType = TrackingType.DURATION),
                    ),
                ),
                isLoading = false,
            ),
            query = "",
            onQueryChange = {},
            onCategoryFilterChange = {},
            onLibraryShownChange = {},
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
