package com.amir.musicplayer.domain.model

/**
 * Typed domain errors surfaced from data boundaries to presentation without raw exception messages.
 */
sealed interface AppError {
    /** Audio storage permission is missing or was revoked. */
    data object PermissionDenied : AppError

    /** MediaStore query or sync failed due to an unexpected I/O or system issue. */
    data object ScanFailed : AppError

    /** Local database or preferences persistence failed. */
    data object StorageFailed : AppError

    /** Supplied input failed validation (for example, an empty playlist name). */
    data object InvalidInput : AppError

    /** Optional remote lyrics or network request failed or timed out. */
    data object NetworkFailed : AppError
}

/**
 * Domain result wrapper for one-shot operations that can fail predictably at data boundaries.
 */
sealed interface Outcome<out T> {
    /** Operation succeeded with [value]. */
    data class Success<T>(
        val value: T,
    ) : Outcome<T>

    /** Operation failed with a domain [error]. */
    data class Failure(
        val error: AppError,
    ) : Outcome<Nothing>
}
