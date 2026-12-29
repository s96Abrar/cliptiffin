package app.cliptiffin.fakes

import app.cliptiffin.core.Clock

/** Starts at 2026-01-01 00:00 UTC and moves only when a test says so. */
class FakeClock(var time: Long = 1_767_225_600_000) : Clock {

    override fun now(): Long = time

    fun advanceBy(milliseconds: Long) {
        time += milliseconds
    }
}
