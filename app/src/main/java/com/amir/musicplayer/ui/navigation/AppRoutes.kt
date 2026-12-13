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

/** Playlist detail destination keyed by [playlistId]. */
@Serializable
data class PlaylistRoute(
    val playlistId: Long,
)

/** Smart Favorites playlist detail destination. */
@Serializable
data object FavoritesRoute

/** Equalizer destination (placeholder until Phase 6). */
@Serializable
data object EqualizerRoute

/** User settings destination. */
@Serializable
data object SettingsRoute
