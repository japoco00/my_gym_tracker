package com.jacopo.mygymtracker.ui.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jacopo.mygymtracker.data.library.ExerciseLibrary
import com.jacopo.mygymtracker.di.appContainer
import com.jacopo.mygymtracker.domain.model.LibraryExercise
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

/** [entry] is `null` once loaded when the library no longer has the exercise. */
data class ExerciseHowToUiState(val entry: LibraryExercise? = null, val isLoading: Boolean = true)

class ExerciseHowToViewModel(libraryId: String, library: suspend () -> ExerciseLibrary) : ViewModel() {

    val uiState: StateFlow<ExerciseHowToUiState> = flow {
        emit(ExerciseHowToUiState(entry = library().byId(libraryId), isLoading = false))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ExerciseHowToUiState())

    companion object {
        fun factory(libraryId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer { ExerciseHowToViewModel(libraryId = libraryId, library = appContainer()::exerciseLibrary) }
        }
    }
}
