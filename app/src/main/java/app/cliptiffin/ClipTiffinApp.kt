package app.cliptiffin

import android.app.Application
import android.os.Build
import android.os.StrictMode

class ClipTiffinApp : Application() {

    lateinit var container: AppContainer
        internal set                                                    // an emulator test puts in one with a fake engine

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        if (BuildConfig.DEBUG) watchForMistakes()
    }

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
