package app.cliptiffin

import android.app.Application
import androidx.work.Configuration
import androidx.work.WorkManager
import android.os.Build
import android.os.StrictMode

class ClipTiffinApp : Application(), Configuration.Provider {

    lateinit var container: AppContainer
        internal set                                                    // an emulator test puts in one with a fake engine

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // As its own initializer would do it, so that planned work is there again after a force stop.
        WorkManager.getInstance(this)
        if (BuildConfig.DEBUG) watchForMistakes()
    }

    /**
     * At every start WorkManager writes to a database of its own, on a thread of its own. When that fails three times, as it
     * does on a full phone, it ends the app a second after it opened, unless somebody listens. Nothing has to be done here:
     * the app says itself that the phone is full, and the next start tries again.
     */
    override val workManagerConfiguration: Configuration = Configuration.Builder().setInitializationExceptionHandler { }.build()

    /** Debug only: Android writes a log entry when the main thread is blocked or something leaks. */
    private fun watchForMistakes() {
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .detectNetwork()
                .detectCustomSlowCalls()
                .penaltyLog()
                .build(),
        )
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectActivityLeaks()
                .detectLeakedClosableObjects()
                .detectLeakedRegistrationObjects()
                .detectFileUriExposure()
                .detectContentUriWithoutPermission()
                .detectCleartextNetwork()
                .apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) detectUnsafeIntentLaunch() }
                .penaltyLog()
                .build(),
        )
    }
}
