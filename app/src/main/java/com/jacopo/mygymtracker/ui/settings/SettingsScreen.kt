package com.jacopo.mygymtracker.ui.settings

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.domain.model.ThemeMode
import com.jacopo.mygymtracker.domain.model.UserSettings
import com.jacopo.mygymtracker.domain.model.UserSettings.Companion.REST_STEP_SECONDS
import com.jacopo.mygymtracker.domain.model.WeightUnit
import com.jacopo.mygymtracker.domain.model.formatWeight
import com.jacopo.mygymtracker.ui.components.AppHeader
import com.jacopo.mygymtracker.ui.components.BackButton
import com.jacopo.mygymtracker.ui.components.ConnectedToggles
import com.jacopo.mygymtracker.ui.components.SectionLabel
import com.jacopo.mygymtracker.ui.components.SegmentedColumn
import com.jacopo.mygymtracker.ui.format.formatDuration
import com.jacopo.mygymtracker.ui.format.label
import com.jacopo.mygymtracker.ui.theme.AppTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: UserSettings?,
    @StringRes backupMessage: Int?,
    onBack: () -> Unit,
    onNameChange: (String) -> Unit,
    onWeightUnitChange: (WeightUnit) -> Unit,
    onRestSecondsChange: (deltaSeconds: Int) -> Unit,
    onAutoStartRestChange: (Boolean) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onOpenRestAlertSettings: () -> Unit,
    onPlateToggle: (Double) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onSeedColorChange: (Int) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onExportCsv: () -> Unit,
    onImportStrong: (WeightUnit) -> Unit,
    onBackupMessageShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val snackbarHostState = remember { SnackbarHostState() }
    val uriHandler = LocalUriHandler.current
    var confirmImport by rememberSaveable { mutableStateOf(false) }
    var strongUnit by rememberSaveable { mutableStateOf<WeightUnit?>(null) }
    var editName by rememberSaveable { mutableStateOf(false) }
    var pickSeedColor by rememberSaveable { mutableStateOf(false) }
    BackupMessageSnackbar(message = backupMessage, snackbarHostState = snackbarHostState, onShown = onBackupMessageShown)
    if (confirmImport) {
        ConfirmImportDialog(
            onConfirm = {
                confirmImport = false
                onImportBackup()
            },
            onDismiss = { confirmImport = false },
        )
    }
    strongUnit?.let { unit ->
        StrongImportDialog(
            unit = unit,
            onUnitChange = { strongUnit = it },
            onConfirm = {
                strongUnit = null
                onImportStrong(unit)
            },
            onDismiss = { strongUnit = null },
        )
    }
    if (editName && settings != null) {
        NameDialog(
            initialName = settings.name,
            onSave = {
                editName = false
                onNameChange(it)
            },
            onDismiss = { editName = false },
        )
    }
    if (pickSeedColor && settings != null) {
        SeedColorDialog(
            initialSeed = settings.seedColor,
            onSave = {
                pickSeedColor = false
                onSeedColorChange(it)
            },
            onDismiss = { pickSeedColor = false },
        )
    }

    Scaffold(
        topBar = {
            // No pills, so the expanded header only needs room for the title.
            AppHeader(
                title = stringResource(R.string.settings_title),
                scrollBehavior = scrollBehavior,
                expandedHeight = 136.dp,
                navigationIcon = {
                    BackButton(onClick = onBack)
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
    ) { innerPadding ->
        if (settings == null) return@Scaffold
        Column(
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            SectionLabel(text = stringResource(R.string.settings_profile))
            SegmentedColumn {
                row { shapes ->
                    SegmentedListItem(
                        onClick = { editName = true },
                        shapes = shapes,
                        supportingContent = { Text(text = settings.name.ifBlank { stringResource(R.string.settings_name_unset) }) },
                        trailingContent = { Icon(imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                    ) {
                        Text(text = stringResource(R.string.settings_name))
                    }
                }
            }

            SectionLabel(text = stringResource(R.string.settings_units), modifier = Modifier.padding(top = 16.dp))
            SegmentedColumn {
                row { shapes ->
                    SegmentedListItem(
                        shapes = shapes,
                        supportingContent = { Text(text = stringResource(R.string.settings_weight_unit_description)) },
                        trailingContent = {
                            ConnectedToggles(
                                options = WeightUnit.entries,
                                selected = settings.weightUnit,
                                onSelect = onWeightUnitChange,
                                label = { it.label() },
                            )
                        },
                    ) {
                        Text(text = stringResource(R.string.settings_weight_unit))
                    }
                }
            }

            SectionLabel(text = stringResource(R.string.settings_workout), modifier = Modifier.padding(top = 16.dp))
            SegmentedColumn {
                row { shapes ->
                    SegmentedListItem(
                        shapes = shapes,
                        supportingContent = { Text(text = stringResource(R.string.settings_rest_time_description)) },
                    ) {
                        Text(text = stringResource(R.string.settings_rest_time))
                    }
                }
                row { shapes ->
                    SegmentedListItem(shapes = shapes) {
                        RestStepper(restSeconds = settings.restSeconds, onChange = onRestSecondsChange)
                    }
                }
                row { shapes ->
                    SwitchItem(
                        checked = settings.autoStartRest,
                        onCheckedChange = onAutoStartRestChange,
                        title = stringResource(R.string.settings_auto_start_rest),
                        description = stringResource(R.string.settings_auto_start_rest_description),
                        shapes = shapes,
                    )
                }
                row { shapes ->
                    SwitchItem(
                        checked = settings.keepScreenOn,
                        onCheckedChange = onKeepScreenOnChange,
                        title = stringResource(R.string.settings_keep_screen_on),
                        description = stringResource(R.string.settings_keep_screen_on_description),
                        shapes = shapes,
                    )
                }
                row { shapes ->
                    SegmentedListItem(
                        onClick = onOpenRestAlertSettings,
                        shapes = shapes,
                        supportingContent = { Text(text = stringResource(R.string.settings_rest_alert_description)) },
                        trailingContent = { Icon(imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                    ) {
                        Text(text = stringResource(R.string.settings_rest_alert))
                    }
                }
            }

            SectionLabel(text = stringResource(R.string.settings_plates), modifier = Modifier.padding(top = 16.dp))
            SegmentedColumn {
                row { shapes ->
                    SegmentedListItem(
                        shapes = shapes,
                        supportingContent = { Text(text = stringResource(R.string.settings_plates_description)) },
                    ) {
                        Text(text = stringResource(R.string.settings_plates_owned, settings.weightUnit.label()))
                    }
                }
                row { shapes ->
                    SegmentedListItem(shapes = shapes) {
                        PlateChips(
                            options = settings.weightUnit.plateOptions,
                            owned = settings.currentPlates,
                            onToggle = onPlateToggle,
                        )
                    }
                }
            }

            SectionLabel(text = stringResource(R.string.settings_appearance), modifier = Modifier.padding(top = 16.dp))
            SegmentedColumn {
                row { shapes ->
                    SegmentedListItem(
                        shapes = shapes,
                        supportingContent = {
                            ConnectedToggles(
                                options = ThemeMode.entries,
                                selected = settings.themeMode,
                                onSelect = onThemeModeChange,
                                label = { it.label() },
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        },
                    ) {
                        Text(text = stringResource(R.string.settings_theme))
                    }
                }
                // Wallpaper colours arrived in Android 12; older devices get the seed colour row instead of the switch.
                val supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                if (supportsDynamicColor) {
                    row { shapes ->
                        SwitchItem(
                            checked = settings.dynamicColor,
                            onCheckedChange = onDynamicColorChange,
                            title = stringResource(R.string.settings_dynamic_color),
                            description = stringResource(R.string.settings_dynamic_color_description),
                            shapes = shapes,
                        )
                    }
                }
                if (!supportsDynamicColor || !settings.dynamicColor) {
                    row { shapes ->
                        SegmentedListItem(
                            onClick = { pickSeedColor = true },
                            shapes = shapes,
                            supportingContent = { Text(text = stringResource(R.string.settings_seed_color_description)) },
                            // The palette in use is the seed's whenever this row shows.
                            trailingContent = { ColorSwatch(scheme = MaterialTheme.colorScheme, modifier = Modifier.size(32.dp)) },
                        ) {
                            Text(text = stringResource(R.string.settings_seed_color))
                        }
                    }
                }
            }

            SectionLabel(text = stringResource(R.string.settings_backup), modifier = Modifier.padding(top = 16.dp))
            SegmentedColumn {
                row { shapes ->
                    SegmentedListItem(
                        onClick = onExportBackup,
                        shapes = shapes,
                        supportingContent = { Text(text = stringResource(R.string.settings_backup_export_description)) },
                    ) {
                        Text(text = stringResource(R.string.settings_backup_export))
                    }
                }
                row { shapes ->
                    SegmentedListItem(
                        onClick = { confirmImport = true },
                        shapes = shapes,
                        supportingContent = { Text(text = stringResource(R.string.settings_backup_import_description)) },
                    ) {
                        Text(text = stringResource(R.string.settings_backup_import))
                    }
                }
                row { shapes ->
                    SegmentedListItem(
                        onClick = onExportCsv,
                        shapes = shapes,
                        supportingContent = { Text(text = stringResource(R.string.settings_csv_export_description)) },
                    ) {
                        Text(text = stringResource(R.string.settings_csv_export))
                    }
                }
                row { shapes ->
                    SegmentedListItem(
                        onClick = { strongUnit = settings.weightUnit },
                        shapes = shapes,
                        supportingContent = { Text(text = stringResource(R.string.settings_strong_import_description)) },
                    ) {
                        Text(text = stringResource(R.string.settings_strong_import))
                    }
                }
            }

            SectionLabel(text = stringResource(R.string.settings_about), modifier = Modifier.padding(top = 16.dp))
            SegmentedColumn {
                row { shapes ->
                    SegmentedListItem(
                        onClick = { uriHandler.openUri(LIBRARY_DATA_URL) },
                        shapes = shapes,
                        supportingContent = { Text(text = stringResource(R.string.settings_library_data_description)) },
                    ) {
                        Text(text = stringResource(R.string.settings_library_data))
                    }
                }
                row { shapes ->
                    SegmentedListItem(
                        onClick = { uriHandler.openUri(LIBRARY_MEDIA_URL) },
                        shapes = shapes,
                        supportingContent = { Text(text = stringResource(R.string.library_media_credit)) },
                    ) {
                        Text(text = stringResource(R.string.settings_library_media))
                    }
                }
            }
        }
    }
}

private const val LIBRARY_DATA_URL = "https://github.com/hasaneyldrm/exercises-dataset"
private const val LIBRARY_MEDIA_URL = "https://gymvisual.com/"

/** Edits the name from [initialName]; a blank name clears it. Opens ready to type, cursor at the end. */
@Composable
private fun NameDialog(initialName: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initialName, TextRange(initialName.length)))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.settings_name)) },
        text = {
            val focusRequester = remember { FocusRequester() }
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { onSave(name.text) }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
            LaunchedEffect(Unit) { focusRequester.requestFocus() }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name.text) }) { Text(text = stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.action_cancel)) }
        },
    )
}

/** Import wipes everything, so it asks before the file picker opens. */
@Composable
private fun ConfirmImportDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.backup_import_confirm_title)) },
        text = { Text(text = stringResource(R.string.backup_import_confirm_message)) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(text = stringResource(R.string.backup_import_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.action_cancel)) }
        },
    )
}

/**
 * Older Strong exports don't say which unit their weights are in, so it's asked before the file picker opens;
 * files that name it in their header use that instead.
 */
@Composable
private fun StrongImportDialog(
    unit: WeightUnit,
    onUnitChange: (WeightUnit) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.settings_strong_import)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(text = stringResource(R.string.strong_import_message))
                ConnectedToggles(options = WeightUnit.entries, selected = unit, onSelect = onUnitChange, label = { it.label() })
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(text = stringResource(R.string.strong_import_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.action_cancel)) }
        },
    )
}

/**
 * Shows [message], then calls [onShown] so the same message can show again next time.
 * A different message arriving meanwhile replaces the current snackbar.
 */
@Composable
private fun BackupMessageSnackbar(
    @StringRes message: Int?,
    snackbarHostState: SnackbarHostState,
    onShown: () -> Unit,
) {
    val text = message?.let { stringResource(it) }
    val currentOnShown by rememberUpdatedState(onShown)
    LaunchedEffect(message) {
        text ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(text)
        currentOnShown()
    }
}

/** One chip per plate size, selected when owned. */
@Composable
private fun PlateChips(options: List<Double>, owned: List<Double>, onToggle: (Double) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { plate ->
            FilterChip(
                selected = plate in owned,
                onClick = { onToggle(plate) },
                label = { Text(text = formatWeight(plate)) },
            )
        }
    }
}

/** A row that toggles as a whole; the switch only shows the state. */
@Composable
private fun SwitchItem(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    title: String,
    description: String,
    shapes: ListItemShapes,
) {
    SegmentedListItem(
        checked = checked,
        onCheckedChange = onCheckedChange,
        shapes = shapes,
        supportingContent = { Text(text = description) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
    ) {
        Text(text = title)
    }
}

/** The rest duration between −/+ [REST_STEP_SECONDS] buttons; never below one step, as the repository enforces. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RestStepper(restSeconds: Int, onChange: (deltaSeconds: Int) -> Unit, modifier: Modifier = Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.fillMaxWidth()) {
        StepButton(
            text = stringResource(R.string.rest_decrease, REST_STEP_SECONDS),
            onClick = { onChange(-REST_STEP_SECONDS) },
            enabled = restSeconds > REST_STEP_SECONDS,
        )
        Text(
            text = formatDuration(restSeconds.toLong()),
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        StepButton(
            text = stringResource(R.string.rest_increase, REST_STEP_SECONDS),
            onClick = { onChange(REST_STEP_SECONDS) },
        )
    }
}

/** A medium tonal button that squares its corners while pressed. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StepButton(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    val height = ButtonDefaults.MediumContainerHeight
    FilledTonalButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapesFor(height),
        enabled = enabled,
        contentPadding = ButtonDefaults.contentPaddingFor(height),
        modifier = Modifier.height(height),
    ) {
        Text(text = text, style = ButtonDefaults.textStyleFor(height))
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    AppTheme {
        SettingsScreen(
            settings = UserSettings(),
            backupMessage = null,
            onBack = {},
            onNameChange = {},
            onWeightUnitChange = {},
            onRestSecondsChange = {},
            onPlateToggle = {},
            onAutoStartRestChange = {},
            onKeepScreenOnChange = {},
            onOpenRestAlertSettings = {},
            onThemeModeChange = {},
            onDynamicColorChange = {},
            onSeedColorChange = {},
            onExportBackup = {},
            onImportBackup = {},
            onExportCsv = {},
            onImportStrong = {},
            onBackupMessageShown = {},
        )
    }
}