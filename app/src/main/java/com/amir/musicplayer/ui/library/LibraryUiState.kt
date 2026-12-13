package com.amir.musicplayer.ui.library

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.amir.musicplayer.data.local.artwork.AlbumArt
import com.amir.musicplayer.domain.model.Album
import com.amir.musicplayer.domain.model.Artist
import com.amir.musicplayer.domain.model.FolderSummary
import com.amir.musicplayer.domain.model.Playlist
import com.amir.musicplayer.domain.model.Track

/**
 * Selectable library sections in the main app shell.
 */
enum class LibraryTab {
    SONGS,
    ALBUMS,
    ARTISTS,
    FOLDERS,
    PLAYLISTS,
}

/**
 * Banner state displayed above the library list for active scan progress or recoverable errors.
 */
sealed interface ScanBannerState {
    /** No active scan or error banner is shown. */
    data object Hidden : ScanBannerState

    /** MediaStore sync is currently running with [discoveredCount] tracks queued. */
    data class Scanning(
        val discoveredCount: Int,
    ) : ScanBannerState

    /** Most recent scan or persistence call failed with localized [messageRes]. */
    data class Error(
        @param:StringRes val messageRes: Int,
    ) : ScanBannerState
}

/**
 * Immutable UI representation of a track row.
 */
@Immutable
data class TrackUiModel(
    val id: Long,
    val title: String,
    val artistName: String,
    val albumTitle: String,
    val formattedDuration: String,
    val albumArt: AlbumArt,
    val isFavorite: Boolean,
)

/**
 * Immutable UI representation of an album card.
 */
@Immutable
data class AlbumUiModel(
    val id: Long,
    val title: String,
    val artistName: String,
    val trackCount: Int,
    val albumArt: AlbumArt,
)

/**
 * Immutable UI representation of an artist row.
 */
@Immutable
data class ArtistUiModel(
    val id: Long,
    val name: String,
    val trackCount: Int,
    val albumCount: Int,
)

/**
 * Immutable UI representation of a user playlist card/row.
 */
@Immutable
data class PlaylistUiModel(
    val id: Long,
    val title: String,
    val trackCount: Int,
    val albumArt: AlbumArt?,
)

/**
 * Immutable UI representation of a device music folder row.
 */
@Immutable
data class FolderUiModel(
    val path: String,
    val name: String,
    val trackCount: Int,
    val albumArt: AlbumArt,
)

/**
 * Sealed UI state for the library screen.
 */
sealed interface LibraryUiState {
    /** Initial database stream loading state before Room emits its first snapshot. */
    data object Loading : LibraryUiState

    /** Library data emitted from Room alongside current scan banner and search state. */
    @Immutable
    data class Ready(
        val tracks: List<TrackUiModel>,
        val albums: List<AlbumUiModel>,
        val artists: List<ArtistUiModel>,
        val selectedTab: LibraryTab,
        val minDurationSeconds: Int,
        val scanBanner: ScanBannerState,
        val searchQuery: String = "",
        val isSearchExpanded: Boolean = false,
        val activeTrackId: Long? = null,
        val playlists: List<PlaylistUiModel> = emptyList(),
        val folders: List<FolderUiModel> = emptyList(),
        val favoritesCount: Int = 0,
    ) : LibraryUiState
}

private const val MILLIS_PER_SECOND = 1_000L
private const val SECONDS_PER_MINUTE = 60L

internal fun Track.toUiModel(): TrackUiModel =
    TrackUiModel(
        id = id,
        title = title,
        artistName = artistName,
        albumTitle = albumTitle,
        formattedDuration = formatDurationMs(durationMs),
        albumArt =
            AlbumArt(
                albumId = albumId,
                trackUri = uri,
                albumTitle = albumTitle,
            ),
        isFavorite = isFavorite,
    )

internal fun Album.toUiModel(): AlbumUiModel =
    AlbumUiModel(
        id = id,
        title = title,
        artistName = artistName,
        trackCount = trackCount,
        albumArt =
            AlbumArt(
                albumId = id,
                trackUri = sampleTrackUri,
                albumTitle = title,
            ),
    )

internal fun Artist.toUiModel(): ArtistUiModel =
    ArtistUiModel(
        id = id,
        name = name,
        trackCount = trackCount,
        albumCount = albumCount,
    )

internal fun FolderSummary.toUiModel(): FolderUiModel =
    FolderUiModel(
        path = path,
        name = name,
        trackCount = trackCount,
        albumArt =
            AlbumArt(
                albumId = sampleAlbumId,
                trackUri = sampleTrackUri,
                albumTitle = name,
            ),
    )

internal fun Playlist.toUiModel(): PlaylistUiModel =
    PlaylistUiModel(
        id = id,
        title = title,
        trackCount = trackCount,
        albumArt =
            firstTrackAlbumId?.let { albumId ->
                AlbumArt(
                    albumId = albumId,
                    trackUri = firstTrackUri ?: artworkUri,
                    albumTitle = title,
                )
            },
    )

internal fun formatDurationMs(durationMs: Long): String {
    val totalSeconds = (durationMs / MILLIS_PER_SECOND).coerceAtLeast(0L)
    val minutes = totalSeconds / SECONDS_PER_MINUTE
    val seconds = totalSeconds % SECONDS_PER_MINUTE
    return "%d:%02d".format(minutes, seconds)
}
