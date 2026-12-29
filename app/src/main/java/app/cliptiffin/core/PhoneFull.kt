package app.cliptiffin.core

import android.database.sqlite.SQLiteDiskIOException
import android.database.sqlite.SQLiteFullException
import java.io.IOException
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope

/** The database or the settings file couldn't be written, almost always because the phone is full. */
val Throwable.isNotStored: Boolean get() = this is SQLiteFullException || this is SQLiteDiskIOException || this is IOException

/**
 * The answer of the app's own scope for something that is started in a screen's scope, which has none: there a full phone
 * would end the app. `viewModelScope.launch(appScope.failures) { … }`
 */
val CoroutineScope.failures: CoroutineContext get() = coroutineContext[CoroutineExceptionHandler] ?: EmptyCoroutineContext

/**
 * For work in the app's own scope: when something can't be stored, almost always because the phone is full, the owner is
 * told. Everything else is a mistake in the app and ends it, as without this.
 */
fun whenNotStored(tell: () -> Unit) = CoroutineExceptionHandler { _, error ->
    if (error.isNotStored) {
        tell()
    } else {
        val thread = Thread.currentThread()
        thread.uncaughtExceptionHandler?.uncaughtException(thread, error)
    }
}
