package com.jacopo.mygymtracker.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jacopo.mygymtracker.R
import com.jacopo.mygymtracker.data.repository.BackupRepository
import com.jacopo.mygymtracker.data.repository.ExerciseRepository
import com.jacopo.mygymtracker.data.repository.ImportResult
import com.jacopo.mygymtracker.data.repository.SettingsRepository
import com.jacopo.mygymtracker.di.appContainer
import com.jacopo.mygymtracker.domain.model.ThemeMode
import com.jacopo.mygymtracker.domain.model.UserSettings
import com.jacopo.mygymtracker.domain.model.WeightUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val backupRepository: BackupRepository,
    private val exerciseRepository: ExerciseRepository,
    private val applicationScope: CoroutineScope,
) : ViewModel() {

    /** `null` until DataStore has been read, so defaults never flash on screen. */
    val settings: StateFlow<UserSettings?> = settingsRepository.observeSettings()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    private val _backupMessage = MutableStateFlow<Int?>(null)

    /** String resource saying how the last export or import went, until the screen calls [onBackupMessageShown]. */
    val backupMessage: StateFlow<Int?> = _backupMessage.asStateFlow()

    fun exportBackup(uri: Uri) = runBackup {
        if (backupRepository.exportTo(uri)) R.string.backup_exported else R.string.backup_export_failed
    }

    fun exportCsv(uri: Uri) = runBackup {
        if (backupRepository.exportCsvTo(uri)) R.string.csv_exported else R.string.csv_export_failed
    }

    /** Replaces everything with the backup at [uri]; the screen has already asked for confirmation. */
    fun importBackup(uri: Uri) = runBackup {
        val result = backupRepository.importFrom(uri)
        if (result == ImportResult.IMPORTED) exerciseRepository.linkLibrary()
        when (result) {
            ImportResult.IMPORTED -> R.string.backup_imported
            ImportResult.INVALID_FILE -> R.string.backup_invalid_file
            ImportResult.WORKOUT_IN_PROGRESS -> R.string.backup_workout_in_progress
        }
    }

    fun onBackupMessageShown() {
        _backupMessage.value = null
    }

    /**
     * Adds the workouts in the Strong export at [uri]; weights are in [unit] unless the file names its own.
     * Its exercises are linked to the library like the user's own.
     */
    fun importStrong(uri: Uri, unit: WeightUnit) = runBackup {
        val imported = backupRepository.importStrongCsvFrom(uri, unit) == ImportResult.IMPORTED
        if (imported) exerciseRepository.linkLibrary()
        if (imported) R.string.strong_imported else R.string.strong_invalid_file
    }

    /** Runs on the app scope: leaving Settings must not cancel a backup halfway through. */
    private fun runBackup(work: suspend () -> Int) {
        applicationScope.launch { _backupMessage.value = work() }
    }

    fun setName(name: String) {
        viewModelScope.launch { settingsRepository.setName(name) }
    }

    fun setWeightUnit(unit: WeightUnit) {
        viewModelScope.launch { settingsRepository.setWeightUnit(unit) }
    }

    fun changeRestSeconds(deltaSeconds: Int) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(restSeconds = it.restSeconds + deltaSeconds) }
        }
    }

    /** Adds or removes [plate] among the plates owned in the current unit. */
    fun togglePlate(plate: Double) {
        viewModelScope.launch {
            settingsRepository.update { settings ->
                val owned = settings.currentPlates
                val toggled = if (plate in owned) owned - plate else owned + plate
                settings.copy(plates = settings.plates + (settings.weightUnit to toggled))
            }
        }
    }

    fun setAutoStartRest(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoStartRest(enabled) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setKeepScreenOn(enabled) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDynamicColor(enabled) }
    }

    fun setSeedColor(argb: Int) {
        viewModelScope.launch { settingsRepository.setSeedColor(argb) }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                SettingsViewModel(
                    settingsRepository = container.settingsRepository,
                    backupRepository = container.backupRepository,
                    exerciseRepository = container.exerciseRepository,
                    applicationScope = container.applicationScope,
                )
            }
        }
    }
}
