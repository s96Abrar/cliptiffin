package app.cliptiffin.data

/** Asks the details worker to run. Implemented by WorkManager in the app, by a recorder in tests. */
interface DetailsScheduler {
    fun schedule()
}
