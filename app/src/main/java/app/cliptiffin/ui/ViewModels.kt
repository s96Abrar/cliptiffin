package app.cliptiffin.ui

import android.os.Bundle
import androidx.lifecycle.DEFAULT_ARGS_KEY
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.MutableCreationExtras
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

/**
 * For an activity that other apps can start: without this, the extras of its intent are the first content of every
 * saved state. A sender could then choose what a ViewModel "remembers", or crash it with a value of another kind.
 */
fun CreationExtras.withoutIntentExtras(): CreationExtras = MutableCreationExtras(this).apply { set(DEFAULT_ARGS_KEY, Bundle()) }
