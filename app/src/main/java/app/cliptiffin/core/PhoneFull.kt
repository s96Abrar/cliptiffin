package app.cliptiffin.core

import android.database.sqlite.SQLiteDiskIOException
import android.database.sqlite.SQLiteFullException
import java.io.IOException
import kotlinx.coroutines.CoroutineExceptionHandler

/**
 * For work in the app's own scope: when something can't be stored, almost always because the phone is full, the owner is
 * told. Everything else is a mistake in the app and ends it, as without this.
 */
fun whenNotStored(tell: () -> Unit) = CoroutineExceptionHandler { _, error ->
    if (error is SQLiteFullException || error is SQLiteDiskIOException || error is IOException) {
        tell()
    } else {
        val thread = Thread.currentThread()
        thread.uncaughtExceptionHandler?.uncaughtException(thread, error)
    }
}
