package com.jacopo.mygymtracker.ui.exercises

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFloatingActionButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.domain.model.Category
import com.jacopo.mygymtracker.domain.model.Exercise
import com.jacopo.mygymtracker.domain.model.LibraryExercise
import com.jacopo.mygymtracker.ui.components.AppBottomSheet
import com.jacopo.mygymtracker.ui.components.EmptyStateText
import com.jacopo.mygymtracker.ui.components.ExerciseThumbnail
import com.jacopo.mygymtracker.ui.components.GymVisualCredit
import com.jacopo.mygymtracker.ui.components.SectionLabel
import com.jacopo.mygymtracker.ui.components.rememberClearFocusOnDrag
import com.jacopo.mygymtracker.ui.components.withToggleHaptics
import com.jacopo.mygymtracker.ui.format.label
import com.jacopo.mygymtracker.ui.theme.AppTheme

/**
 * Picks exercises of yours and, by searching, from the library. [onConfirm] gets them with ids, in picking order:
 * library picks are added to yours first.
 */
@Composable
fun AddExercisesSheet(
    onDismiss: () -> Unit,
    onConfirm: (List<Exercise>) -> Unit,
) {
    val viewModel: ExercisePickerViewModel = viewModel(factory = ExercisePickerViewModel.Factory)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    var isSearching by remember { mutableStateOf(false) }
    var howToId by remember { mutableStateOf<String?>(null) }
    // The view model outlives the sheet, which starts afresh every time it opens.
    DisposableEffect(viewModel) { onDispose(viewModel::reset) }

    AppBottomSheet(onDismissRequest = onDismiss) { hideThen ->
        AddExercisesSheetContent(
            uiState = uiState,
            query = query,
            isSearching = isSearching,
            onStartSearch = { isSearching = true },
            onClearSearch = {
                viewModel.onQueryChange("")
                isSearching = false
            },
            onQueryChange = viewModel::onQueryChange,
            onToggle = viewModel::toggle,
            onShowHowTo = { howToId = it.id },
            onConfirm = { viewModel.confirm { picked -> hideThen { onConfirm(picked) } } },
        )
    }
    howToId?.let { ExerciseHowToSheet(libraryId = it, onDismiss = { howToId = null }) }
}

@Composable
private fun AddExercisesSheetContent(
    uiState: ExercisePickerUiState,
    query: String,
    isSearching: Boolean,
    onStartSearch: () -> Unit,
    onClearSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onToggle: (PickerItem) -> Unit,
    onShowHowTo: (LibraryExercise) -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                if (!isSearching) {
                    Text(
                        text = stringResource(R.string.add_exercises_title),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onStartSearch) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = stringResource(R.string.action_search),
                        )
                    }
                } else {
                    val focusRequester = remember { FocusRequester() }
                    val focusManager = LocalFocusManager.current
                    TextField(
                        value = query,
                        onValueChange = onQueryChange,
                        placeholder = { Text(text = stringResource(R.string.exercises_search_hint)) },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(onClick = onClearSearch) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = stringResource(R.string.action_clear),
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester),
                    )
                    // Tapping search means typing next.
                    LaunchedEffect(Unit) { focusRequester.requestFocus() }
                }
            }

            val list = uiState.list
            when {
                uiState.isLoading -> Unit
                list.mine.isEmpty() && list.libraryHits.isEmpty() -> Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                ) {
                    EmptyStateText(
                        text = stringResource(
                            if (list.query.isBlank()) R.string.add_exercises_empty else R.string.exercises_empty,
                        ),
                        textAlign = TextAlign.Center,
                    )
                }
                else -> LazyColumn(
                    // Keeps the last row's info button clear of the Done button.
                    contentPadding = PaddingValues(bottom = 128.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(rememberClearFocusOnDrag()),
                ) {
                    if (list.showsLibraryStills) {
                        item(key = "credit") {
                            GymVisualCredit(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                        }
                    }
                    items(items = list.mine, key = { it.key }) { item ->
                        PickerRow(item, uiState.isSelected(item), onToggle, onShowHowTo)
                    }
                    if (list.libraryHits.isNotEmpty()) {
                        item(key = "library") {
                            SectionLabel(
                                text = stringResource(R.string.add_exercises_from_library),
                                modifier = Modifier.padding(start = 4.dp, top = 16.dp),
                            )
                        }
                        items(items = list.libraryHits, key = { it.key }) { item ->
                            PickerRow(item, uiState.isSelected(item), onToggle, onShowHowTo)
                        }
                    }
                }
            }
        }

        LargeFloatingActionButton(
            onClick = onConfirm,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
        ) {
            Icon(imageVector = Icons.Default.Done, contentDescription = stringResource(R.string.action_done))
        }
    }
}

/** Tapping the row picks it; its picture turns into a check mark while picked. */
@Composable
private fun PickerRow(
    item: PickerItem,
    isSelected: Boolean,
    onToggle: (PickerItem) -> Unit,
    onShowHowTo: (LibraryExercise) -> Unit,
) {
    val entry = item.entry
    ListItem(
        headlineContent = { Text(text = item.name) },
        supportingContent = { Text(text = item.category.label()) },
        leadingContent = {
            if (isSelected) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.primary),
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            } else {
                ExerciseThumbnail(entry)
            }
        },
        trailingContent = entry?.let {
            {
                IconButton(onClick = { onShowHowTo(it) }) {
                    Icon(imageVector = Icons.Outlined.Info, contentDescription = stringResource(R.string.how_to))
                }
            }
        },
        colors = ListItemDefaults.colors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        ),
        modifier = Modifier.toggleable(
            value = isSelected,
            role = Role.Checkbox,
            onValueChange = withToggleHaptics { onToggle(item) },
        ),
    )
}

@Preview(showBackground = true)
@Composable
private fun AddExercisesSheetContentPreview() {
    val bench = Exercise(id = 1, name = "Bench Press", category = Category.CHEST)
    val squat = Exercise(id = 2, name = "Squat", category = Category.LEGS)
    AppTheme {
        AddExercisesSheetContent(
            uiState = ExercisePickerUiState(
                list = PickerList(catalog = listOf(bench, squat)),
                selected = listOf(PickerItem.Mine(bench, entry = null)),
                isLoading = false,
            ),
            query = "",
            isSearching = false,
            onStartSearch = {},
            onClearSearch = {},
            onQueryChange = {},
            onToggle = {},
            onShowHowTo = {},
            onConfirm = {},
        )
    }
}
