package com.amir.musicplayer.playback

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.amir.musicplayer.R
import com.amir.musicplayer.domain.model.Album
import com.amir.musicplayer.domain.model.Artist
import com.amir.musicplayer.domain.model.FolderSummary
import com.amir.musicplayer.domain.model.Playlist
import com.amir.musicplayer.domain.repository.LibraryRepository
import com.amir.musicplayer.domain.repository.PlaylistRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

private const val LEGACY_ALBUM_ART_URI_PREFIX = "content://media/external/audio/albumart/"
private const val MAX_VOICE_SEARCH_RESULTS = 50

/**
 * Room-backed browse hierarchy and search helper for Android Auto and Wear OS controllers.
 */
@Singleton
class MediaLibraryBrowser
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val libraryRepository: LibraryRepository,
        private val playlistRepository: PlaylistRepository,
    ) {
        /** Returns the root browsable node for [MediaLibraryService.MediaLibrarySession]. */
        fun getRootItem(): MediaItem =
            folderItem(
                id = ROOT_ID,
                title = context.getString(R.string.app_name),
                mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
            )

        /** Resolves a single browsable folder or playable track by [mediaId], or `null` if unknown. */
        suspend fun getItem(mediaId: String): MediaItem? =
            when {
                mediaId == ROOT_ID -> getRootItem()
                mediaId in topLevelFolderIds -> topLevelFolders().firstOrNull { it.mediaId == mediaId }
                mediaId.startsWith(ALBUM_PREFIX) -> {
                    val albumId = mediaId.removePrefix(ALBUM_PREFIX).toLongOrNull() ?: return null
                    libraryRepository
                        .observeAlbums()
                        .first()
                        .firstOrNull { it.id == albumId }
                        ?.toBrowsableMediaItem()
                }
                mediaId.startsWith(ARTIST_PREFIX) -> {
                    val artistId = mediaId.removePrefix(ARTIST_PREFIX).toLongOrNull() ?: return null
                    libraryRepository
                        .observeArtists()
                        .first()
                        .firstOrNull { it.id == artistId }
                        ?.toBrowsableMediaItem()
                }
                mediaId.startsWith(FOLDER_PREFIX) -> {
                    val folderPath = Uri.decode(mediaId.removePrefix(FOLDER_PREFIX))
                    libraryRepository
                        .observeFolders()
                        .first()
                        .firstOrNull { it.path == folderPath }
                        ?.toBrowsableMediaItem()
                }
                mediaId == ID_PLAYLIST_FAVORITES -> favoritesPlaylistItem()
                mediaId.startsWith(PLAYLIST_PREFIX) -> {
                    val playlistId = mediaId.removePrefix(PLAYLIST_PREFIX).toLongOrNull() ?: return null
                    playlistRepository
                        .observePlaylist(playlistId)
                        .first()
                        ?.toBrowsableMediaItem()
                }
                else -> mediaId.toLongOrNull()?.let { libraryRepository.getTrack(it)?.toMediaItem() }
            }

        /**
         * Returns paged children for [parentId], or `null` when [parentId] is not a known folder.
         */
        suspend fun getChildren(
            parentId: String,
            page: Int,
            pageSize: Int,
        ): List<MediaItem>? =
            when {
                parentId == ROOT_ID -> paginate(topLevelFolders(), page, pageSize)
                parentId == ID_PLAYLIST_FAVORITES -> childrenForCategory(parentId, page, pageSize)
                parentId.startsWith(ALBUM_PREFIX) -> childrenForAlbum(parentId, page, pageSize)
                parentId.startsWith(ARTIST_PREFIX) -> childrenForArtist(parentId, page, pageSize)
                parentId.startsWith(FOLDER_PREFIX) -> childrenForFolder(parentId, page, pageSize)
                parentId.startsWith(PLAYLIST_PREFIX) -> childrenForPlaylist(parentId, page, pageSize)
                else -> childrenForCategory(parentId, page, pageSize)
            }

        private suspend fun childrenForCategory(
            parentId: String,
            page: Int,
            pageSize: Int,
        ): List<MediaItem>? {
            val items: List<MediaItem> =
                when (parentId) {
                    ID_RECENT ->
                        libraryRepository
                            .observeTracks()
                            .first()
                            .sortedByDescending { it.dateAddedSec }
                            .map { it.toMediaItem() }
                    ID_ALBUMS -> libraryRepository.observeAlbums().first().map { it.toBrowsableMediaItem() }
                    ID_ARTISTS -> libraryRepository.observeArtists().first().map { it.toBrowsableMediaItem() }
                    ID_FOLDERS -> libraryRepository.observeFolders().first().map { it.toBrowsableMediaItem() }
                    ID_PLAYLISTS ->
                        buildList {
                            add(favoritesPlaylistItem())
                            playlistRepository.observePlaylists().first().forEach { playlist ->
                                add(playlist.toBrowsableMediaItem())
                            }
                        }
                    ID_PLAYLIST_FAVORITES ->
                        libraryRepository.observeFavoriteTracks().first().map { it.toMediaItem() }
                    ID_SONGS -> libraryRepository.observeTracks().first().map { it.toMediaItem() }
                    else -> return null
                }
            return paginate(items, page, pageSize)
        }

        /** Returns paged search results for Android Auto voice/browse search. */
        suspend fun search(
            query: String,
            page: Int,
            pageSize: Int,
        ): List<MediaItem> {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return emptyList()
            val results = libraryRepository.searchTracks(trimmed).first().map { it.toMediaItem() }
            return paginate(results, page, pageSize)
        }

        /** Resolves up to 50 tracks matching a voice playback [query]. */
        suspend fun searchForPlayback(query: String): List<MediaItem> {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return emptyList()
            return libraryRepository
                .searchTracks(trimmed)
                .first()
                .take(MAX_VOICE_SEARCH_RESULTS)
                .map { it.toMediaItem() }
        }

        private suspend fun childrenForAlbum(
            parentId: String,
            page: Int,
            pageSize: Int,
        ): List<MediaItem>? {
            val albumId = parentId.removePrefix(ALBUM_PREFIX).toLongOrNull()
            return if (albumId == null) {
                null
            } else {
                val tracks = libraryRepository.observeTracksByAlbum(albumId).first().map { it.toMediaItem() }
                paginate(tracks, page, pageSize)
            }
        }

        private suspend fun childrenForArtist(
            parentId: String,
            page: Int,
            pageSize: Int,
        ): List<MediaItem>? {
            val artistId = parentId.removePrefix(ARTIST_PREFIX).toLongOrNull()
            return if (artistId == null) {
                null
            } else {
                val tracks = libraryRepository.observeTracksByArtist(artistId).first().map { it.toMediaItem() }
                paginate(tracks, page, pageSize)
            }
        }

        private suspend fun childrenForFolder(
            parentId: String,
            page: Int,
            pageSize: Int,
        ): List<MediaItem> {
            val folderPath = Uri.decode(parentId.removePrefix(FOLDER_PREFIX))
            val tracks = libraryRepository.observeTracksByFolder(folderPath).first().map { it.toMediaItem() }
            return paginate(tracks, page, pageSize)
        }

        private suspend fun childrenForPlaylist(
            parentId: String,
            page: Int,
            pageSize: Int,
        ): List<MediaItem>? {
            val playlistId = parentId.removePrefix(PLAYLIST_PREFIX).toLongOrNull()
            return if (playlistId == null) {
                null
            } else {
                val tracks = playlistRepository.observePlaylistTracks(playlistId).first().map { it.toMediaItem() }
                paginate(tracks, page, pageSize)
            }
        }

        private fun topLevelFolders(): List<MediaItem> =
            listOf(
                folderItem(
                    id = ID_RECENT,
                    title = context.getString(R.string.auto_folder_recent),
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
                ),
                folderItem(
                    id = ID_ALBUMS,
                    title = context.getString(R.string.auto_folder_albums),
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS,
                ),
                folderItem(
                    id = ID_ARTISTS,
                    title = context.getString(R.string.auto_folder_artists),
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS,
                ),
                folderItem(
                    id = ID_FOLDERS,
                    title = context.getString(R.string.auto_folder_folders),
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
                ),
                folderItem(
                    id = ID_PLAYLISTS,
                    title = context.getString(R.string.auto_folder_playlists),
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS,
                ),
                folderItem(
                    id = ID_SONGS,
                    title = context.getString(R.string.auto_folder_songs),
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
                ),
            )

        private fun folderItem(
            id: String,
            title: String,
            mediaType: Int,
        ): MediaItem =
            MediaItem
                .Builder()
                .setMediaId(id)
                .setMediaMetadata(
                    MediaMetadata
                        .Builder()
                        .setTitle(title)
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .setMediaType(mediaType)
                        .build(),
                ).build()

        private fun Album.toBrowsableMediaItem(): MediaItem =
            MediaItem
                .Builder()
                .setMediaId("$ALBUM_PREFIX$id")
                .setMediaMetadata(
                    MediaMetadata
                        .Builder()
                        .setTitle(title)
                        .setArtist(artistName)
                        .setArtworkUri("$LEGACY_ALBUM_ART_URI_PREFIX$id".toUri())
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_ALBUM)
                        .build(),
                ).build()

        private fun Artist.toBrowsableMediaItem(): MediaItem =
            MediaItem
                .Builder()
                .setMediaId("$ARTIST_PREFIX$id")
                .setMediaMetadata(
                    MediaMetadata
                        .Builder()
                        .setTitle(name)
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_ARTIST)
                        .build(),
                ).build()

        private fun FolderSummary.toBrowsableMediaItem(): MediaItem =
            MediaItem
                .Builder()
                .setMediaId("$FOLDER_PREFIX${Uri.encode(path)}")
                .setMediaMetadata(
                    MediaMetadata
                        .Builder()
                        .setTitle(name)
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                        .build(),
                ).build()

        private fun favoritesPlaylistItem(): MediaItem =
            folderItem(
                id = ID_PLAYLIST_FAVORITES,
                title = context.getString(R.string.playlists_favorites_title),
                mediaType = MediaMetadata.MEDIA_TYPE_PLAYLIST,
            )

        private fun Playlist.toBrowsableMediaItem(): MediaItem {
            val artwork =
                firstTrackAlbumId?.let { "$LEGACY_ALBUM_ART_URI_PREFIX$it".toUri() }
                    ?: artworkUri.takeIf { it.isNotBlank() }?.toUri()
            return MediaItem
                .Builder()
                .setMediaId("$PLAYLIST_PREFIX$id")
                .setMediaMetadata(
                    MediaMetadata
                        .Builder()
                        .setTitle(title)
                        .setArtworkUri(artwork)
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_PLAYLIST)
                        .build(),
                ).build()
        }

        private fun <T> paginate(
            items: List<T>,
            page: Int,
            pageSize: Int,
        ): List<T> {
            val fromIndex = if (page < 0 || pageSize <= 0) Long.MAX_VALUE else page.toLong() * pageSize.toLong()
            return if (items.isEmpty() || fromIndex >= items.size) {
                emptyList()
            } else {
                val toIndex = minOf(items.size.toLong(), fromIndex + pageSize.toLong()).toInt()
                items.subList(fromIndex.toInt(), toIndex)
            }
        }

        companion object {
            const val ROOT_ID = "root"
            const val ID_RECENT = "recent"
            const val ID_ALBUMS = "albums"
            const val ID_ARTISTS = "artists"
            const val ID_FOLDERS = "folders"
            const val ID_PLAYLISTS = "playlists"
            const val ID_PLAYLIST_FAVORITES = "playlist:favorites"
            const val ID_SONGS = "songs"
            const val ALBUM_PREFIX = "album:"
            const val ARTIST_PREFIX = "artist:"
            const val FOLDER_PREFIX = "folder:"
            const val PLAYLIST_PREFIX = "playlist:"

            private val topLevelFolderIds =
                setOf(ID_RECENT, ID_ALBUMS, ID_ARTISTS, ID_FOLDERS, ID_PLAYLISTS, ID_SONGS)
        }
    }
