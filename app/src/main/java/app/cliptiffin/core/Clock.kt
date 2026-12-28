package app.cliptiffin.core

interface Clock {
    /** Epoch milliseconds. */
    fun now(): Long
}

/** The only place that reads the time of the phone. Tests use FakeClock. */
object SystemClock : Clock {
    override fun now(): Long = System.currentTimeMillis()
}
