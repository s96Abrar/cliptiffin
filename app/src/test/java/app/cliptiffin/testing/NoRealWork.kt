package app.cliptiffin.testing

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import app.cliptiffin.ClipTiffinApp
import kotlinx.coroutines.cancel
import org.junit.rules.ExternalResource

/**
 * For tests that start an activity of the app: background work is queued and never runs, so no test asks a real site.
 * Use it before the compose rule: `@get:Rule(order = 0)`.
 */
class NoRealWork : ExternalResource() {
    override fun before() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().setExecutor(SynchronousExecutor()).build())
    }

    /** What the app started on its own scope must not go on into the next test. */
    override fun after() {
        ApplicationProvider.getApplicationContext<ClipTiffinApp>().container.appScope.cancel()
    }
}
