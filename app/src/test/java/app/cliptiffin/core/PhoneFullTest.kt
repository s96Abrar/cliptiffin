package app.cliptiffin.core

import android.database.sqlite.SQLiteDiskIOException
import android.database.sqlite.SQLiteFullException
import com.google.common.truth.Truth.assertThat
import java.io.IOException
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PhoneFullTest {
    private var told = 0
    @Volatile private var crashed: Throwable? = null

    private suspend fun run(vararg errors: Exception) = Executors.newSingleThreadExecutor { work ->
        Thread(work).apply { setUncaughtExceptionHandler { _, error -> crashed = error } }
    }.asCoroutineDispatcher().use { thread ->
        val scope = CoroutineScope(SupervisorJob() + thread + whenNotStored { told++ })
        errors.map { scope.launch { throw it } }.joinAll()
    }

    @Test
    fun `a full phone is told and the app goes on`() = runTest {
        run(SQLiteFullException(), SQLiteDiskIOException(), IOException())
        assertThat(told).isEqualTo(3)
        assertThat(crashed).isNull()
    }

    @Test
    fun `a mistake in the app is not hidden`() = runTest {
        run(IllegalStateException("wrong"))
        assertThat(told).isEqualTo(0)
        assertThat(crashed).isInstanceOf(IllegalStateException::class.java)
    }
}
