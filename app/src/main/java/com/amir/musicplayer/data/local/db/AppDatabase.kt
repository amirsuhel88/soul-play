package com.amir.musicplayer.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.amir.musicplayer.data.local.db.dao.FavoriteDao
import com.amir.musicplayer.data.local.db.dao.LibraryDao
import com.amir.musicplayer.data.local.db.dao.LyricsDao
import com.amir.musicplayer.data.local.db.dao.PlaylistDao
import com.amir.musicplayer.data.local.db.dao.TrackDao
import com.amir.musicplayer.data.local.db.entity.AlbumEntity
import com.amir.musicplayer.data.local.db.entity.ArtistEntity
import com.amir.musicplayer.data.local.db.entity.FavoriteEntity
import com.amir.musicplayer.data.local.db.entity.PlaylistEntity
import com.amir.musicplayer.data.local.db.entity.PlaylistTrackCrossRef
import com.amir.musicplayer.data.local.db.entity.TrackEntity
import com.amir.musicplayer.data.local.db.entity.TrackLyricsEntity

/**
 * Primary Room database holding indexed audio metadata, user favorites, playlists, and cached lyrics.
 */
@Database(
    entities = [
        TrackEntity::class,
        AlbumEntity::class,
        ArtistEntity::class,
        FavoriteEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        TrackLyricsEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao

    abstract fun libraryDao(): LibraryDao

    abstract fun favoriteDao(): FavoriteDao

    abstract fun playlistDao(): PlaylistDao

    abstract fun lyricsDao(): LyricsDao
}
