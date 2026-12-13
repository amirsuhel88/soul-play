package com.amir.musicplayer.playback

import android.content.Context
import androidx.media3.common.MediaMetadata
import androidx.test.core.app.ApplicationProvider
import com.amir.musicplayer.domain.model.Album
import com.amir.musicplayer.domain.model.Artist
import com.amir.musicplayer.testing.FakeLibraryRepository
import com.amir.musicplayer.testing.FakePlaylistRepository
import com.amir.musicplayer.testing.aTrack
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MediaLibraryBrowserTest {
    private lateinit var appContext: Context
    private lateinit var repo: FakeLibraryRepository
    private lateinit var playlistRepo: FakePlaylistRepository
    private lateinit var browser: MediaLibraryBrowser

    @Before
    fun setUp() {
        appContext = ApplicationProvider.getApplicationContext()
        repo =
            FakeLibraryRepository().apply {
                tracksFlow.value =
                    (1..55).map { idx ->
                        aTrack(
                            id = idx.toLong(),
                            title = if (idx % 2 == 0) "Solar Song $idx" else "Lunar Track $idx",
                            artistId = if (idx <= 30) 10L else 20L,
                            artistName = if (idx <= 30) "Artist A" else "Artist B",
                            albumId = if (idx <= 30) 100L else 200L,
                            albumTitle = if (idx <= 30) "Solaris Album" else "Midnight Album",
                            durationMs = 180_000L,
                            isFavorite = idx == 1,
                        ).copy(
                            folderPath = if (idx <= 30) "Music/Solaris" else "Music/Midnight",
                            folderName = if (idx <= 30) "Solaris" else "Midnight",
                        )
                    }
                albumsFlow.value =
                    listOf(
                        Album(100L, "Solaris Album", "Artist A", 30, 2024, "content://media/external/audio/media/1"),
                        Album(200L, "Midnight Album", "Artist B", 25, 2025, "content://media/external/audio/media/31"),
                    )
                artistsFlow.value =
                    listOf(
                        Artist(10L, "Artist A", 30, 1),
                        Artist(20L, "Artist B", 25, 1),
                    )
            }
        playlistRepo =
            FakePlaylistRepository().apply {
                availableTracks = repo.tracksFlow.value
            }
        browser = MediaLibraryBrowser(appContext, repo, playlistRepo)
    }

    @Test
    fun `root returns five browsable non-playable folders`() =
        runTest {
            val root = browser.getRootItem()
            assertEquals(MediaLibraryBrowser.ROOT_ID, root.mediaId)
            assertEquals(true, root.mediaMetadata.isBrowsable)
            assertEquals(false, root.mediaMetadata.isPlayable)

            val folders = browser.getChildren(MediaLibraryBrowser.ROOT_ID, page = 0, pageSize = 10)!!
            assertEquals(
                listOf(
                    MediaLibraryBrowser.ID_RECENT,
                    MediaLibraryBrowser.ID_ALBUMS,
                    MediaLibraryBrowser.ID_ARTISTS,
                    MediaLibraryBrowser.ID_FOLDERS,
                    MediaLibraryBrowser.ID_PLAYLISTS,
                    MediaLibraryBrowser.ID_SONGS,
                ),
                folders.map { it.mediaId },
            )
            folders.forEach { folder ->
                assertEquals(true, folder.mediaMetadata.isBrowsable)
                assertEquals(false, folder.mediaMetadata.isPlayable)
            }
        }

    @Test
    fun `songs and albums honor paging and leaf items are playable music`() =
        runTest {
            val page0 = browser.getChildren(MediaLibraryBrowser.ID_SONGS, page = 0, pageSize = 20)!!
            val page2 = browser.getChildren(MediaLibraryBrowser.ID_SONGS, page = 2, pageSize = 20)!!
            val outOfBounds = browser.getChildren(MediaLibraryBrowser.ID_SONGS, page = 5, pageSize = 20)!!

            assertEquals(20, page0.size)
            assertEquals(15, page2.size)
            assertTrue(outOfBounds.isEmpty())

            page0.forEach { item ->
                assertEquals(false, item.mediaMetadata.isBrowsable)
                assertEquals(true, item.mediaMetadata.isPlayable)
                assertEquals(MediaMetadata.MEDIA_TYPE_MUSIC, item.mediaMetadata.mediaType)
            }

            val albums = browser.getChildren(MediaLibraryBrowser.ID_ALBUMS, page = 0, pageSize = 10)!!
            assertEquals(listOf("album:100", "album:200"), albums.map { it.mediaId })
            albums.forEach { album ->
                assertEquals(true, album.mediaMetadata.isBrowsable)
                assertEquals(false, album.mediaMetadata.isPlayable)
                assertEquals(MediaMetadata.MEDIA_TYPE_ALBUM, album.mediaMetadata.mediaType)
            }

            val albumTracks = browser.getChildren("album:200", page = 0, pageSize = 10)!!
            assertEquals(10, albumTracks.size)
            assertEquals("31", albumTracks.first().mediaId)
        }

    @Test
    fun `unknown parentId returns null and voice search caps at 50 matches`() =
        runTest {
            assertNull(browser.getChildren("unknown-folder", page = 0, pageSize = 10))
            val playlists = browser.getChildren(MediaLibraryBrowser.ID_PLAYLISTS, page = 0, pageSize = 10)!!
            assertEquals(listOf(MediaLibraryBrowser.ID_PLAYLIST_FAVORITES), playlists.map { it.mediaId })

            val favorites =
                browser.getChildren(MediaLibraryBrowser.ID_PLAYLIST_FAVORITES, page = 0, pageSize = 10)!!
            assertEquals(listOf("1"), favorites.map { it.mediaId })

            playlistRepo.createPlaylist(title = "Chill", initialTrackIds = listOf(2L, 3L))
            val updatedPlaylists = browser.getChildren(MediaLibraryBrowser.ID_PLAYLISTS, page = 0, pageSize = 10)!!
            assertEquals(
                listOf(MediaLibraryBrowser.ID_PLAYLIST_FAVORITES, "playlist:1"),
                updatedPlaylists.map { it.mediaId },
            )
            val chillTracks = browser.getChildren("playlist:1", page = 0, pageSize = 10)!!
            assertEquals(listOf("2", "3"), chillTracks.map { it.mediaId })

            val voiceMatches = browser.searchForPlayback("Album")
            assertEquals(50, voiceMatches.size)
            assertFalse(voiceMatches.first().mediaMetadata.isBrowsable ?: true)
            assertTrue(voiceMatches.first().mediaMetadata.isPlayable ?: false)

            val browseFolders = browser.getChildren(MediaLibraryBrowser.ID_FOLDERS, page = 0, pageSize = 10)!!
            assertEquals(2, browseFolders.size)
            val solarisFolderTracks =
                browser.getChildren(browseFolders.first { it.mediaMetadata.title == "Solaris" }.mediaId, 0, 50)!!
            assertEquals(30, solarisFolderTracks.size)
        }
}
