package com.amir.musicplayer.ui.navigation

import kotlinx.serialization.Serializable

/** Root library screen with Songs, Albums, Artists, and Playlists tabs. */
@Serializable
data object LibraryRoute

/** Album detail destination keyed by [albumId]. */
@Serializable
data class AlbumRoute(
    val albumId: Long,
)

/** Artist detail destination keyed by [artistId]. */
@Serializable
data class ArtistRoute(
    val artistId: Long,
)

/** Folder detail destination keyed by relative [folderPath]. */
@Serializable
data class FolderRoute(
    val folderPath: String,
)

/** Playlist detail destination keyed by [playlistId]. */
@Serializable
data class PlaylistRoute(
    val playlistId: Long,
)

/** Smart Favorites playlist detail destination. */
@Serializable
data object FavoritesRoute

/** Multi-band equalizer and audio effects destination. */
@Serializable
data object EqualizerRoute

/** User settings destination. */
@Serializable
data object SettingsRoute
