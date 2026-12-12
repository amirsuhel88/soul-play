package com.amir.musicplayer.domain.model

/**
 * Controls how the app derives its Material 3 color palette.
 */
enum class ThemeMode {
    /** Derive colors dynamically from the currently playing track's album artwork. */
    ALBUM_ART,

    /** Use Android 12+ system wallpaper dynamic colors when available, else static fallback. */
    SYSTEM_DYNAMIC,

    /** Use the app's static Material 3 seed palette regardless of artwork or wallpaper. */
    STATIC,
}
