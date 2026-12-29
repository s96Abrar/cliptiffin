package app.cliptiffin.fakes

import app.cliptiffin.files.DailyCleanup

class FakeDailyCleanup : DailyCleanup {
    @Volatile var isOn = false
        private set

    override fun start() {
        isOn = true
    }

    override fun stop() {
        isOn = false
    }
}
