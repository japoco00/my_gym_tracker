package com.jacopo.mygymtracker.ui.navigation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.jacopo.mygymtracker.domain.model.WeightUnit
import com.jacopo.mygymtracker.resttimer.RestTimerNotifications
import com.jacopo.mygymtracker.ui.settings.SettingsScreen
import com.jacopo.mygymtracker.ui.settings.SettingsViewModel
import kotlinx.serialization.Serializable
import java.time.LocalDate

@Serializable
data object SettingsRoute

private const val BACKUP_MIME_TYPE = "application/json"
private const val CSV_MIME_TYPE = "text/csv"

fun NavGraphBuilder.settingsDestination(
    onNavigateBack: () -> Unit,
) {
    composable<SettingsRoute> {
        val viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory)
        val settings by viewModel.settings.collectAsStateWithLifecycle()
        val backupMessage by viewModel.backupMessage.collectAsStateWithLifecycle()
        // The system file pickers: the app needs no storage permission, only the one file the user picks.
        val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BACKUP_MIME_TYPE)) {
            it?.let(viewModel::exportBackup)
        }
        val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(CSV_MIME_TYPE)) {
            it?.let(viewModel::exportCsv)
        }
        val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
            it?.let(viewModel::importBackup)
        }
        // Saved, since the activity can be recreated while the picker is open.
        var strongUnit by rememberSaveable { mutableStateOf(WeightUnit.KG) }
        val strongLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let { viewModel.importStrong(it, strongUnit) }
        }
        val context = LocalContext.current

        SettingsScreen(
            settings = settings,
            backupMessage = backupMessage,
            onBack = onNavigateBack,
            onWeightUnitChange = viewModel::setWeightUnit,
            onRestSecondsChange = viewModel::changeRestSeconds,
            onPlateToggle = viewModel::togglePlate,
            onAutoStartRestChange = viewModel::setAutoStartRest,
            onKeepScreenOnChange = viewModel::setKeepScreenOn,
            onOpenRestAlertSettings = { context.startActivity(RestTimerNotifications.restOverSettingsIntent(context)) },
            onThemeModeChange = viewModel::setThemeMode,
            onDynamicColorChange = viewModel::setDynamicColor,
            onSeedColorChange = viewModel::setSeedColor,
            onExportBackup = { exportLauncher.launch("gym-${LocalDate.now()}.json") },
            onExportCsv = { csvLauncher.launch("gym-${LocalDate.now()}.csv") },
            // Some providers report .json files as a generic binary.
            onImportBackup = { importLauncher.launch(arrayOf(BACKUP_MIME_TYPE, "application/octet-stream")) },
            // Providers disagree on the CSV type: text/csv, text/comma-separated-values, application/csv, or binary.
            onImportStrong = { unit ->
                strongUnit = unit
                strongLauncher.launch(arrayOf("text/*", "application/csv", "application/octet-stream"))
            },
            onBackupMessageShown = viewModel::onBackupMessageShown,
            onNameChange = viewModel::setName,
        )
    }
}

fun NavController.navigateToSettings() {
    navigate(route = SettingsRoute)
}

/** Pops the settings screen only, so a double tap on Back can't also pop the screen below. */
fun NavController.closeSettings() {
    popBackStack<SettingsRoute>(inclusive = true)
}
