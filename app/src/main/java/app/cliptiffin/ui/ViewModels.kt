package app.cliptiffin.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import app.cliptiffin.AppContainer
import app.cliptiffin.ClipTiffinApp

/** Builds a screen's ViewModel from the app's container. [create] also gets the state that survives process death. */
inline fun <reified T : ViewModel> viewModelFactory(noinline create: (AppContainer, SavedStateHandle) -> T): ViewModelProvider.Factory =
    androidx.lifecycle.viewmodel.viewModelFactory {
        initializer {
            val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]) as ClipTiffinApp
            create(app.container, createSavedStateHandle())
        }
    }
