package app.cliptiffin.core

/** The answer of anything that can fail in a way the owner should hear about. */
sealed interface Outcome<out T> {
    data class Ok<T>(val value: T) : Outcome<T>
    data class Err(val error: AppError) : Outcome<Nothing>
}
