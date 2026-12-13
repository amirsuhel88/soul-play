package com.amir.musicplayer.di

import com.amir.musicplayer.data.local.artwork.AlbumArtBitmapLoader
import com.amir.musicplayer.data.local.artwork.ArtworkLoader
import com.amir.musicplayer.data.local.mediastore.AudioTrackSource
import com.amir.musicplayer.data.local.mediastore.LibrarySyncManager
import com.amir.musicplayer.data.local.mediastore.MediaStoreAudioSource
import com.amir.musicplayer.data.repository.DataStorePlaybackTuningRepository
import com.amir.musicplayer.data.repository.DataStoreSettingsRepository
import com.amir.musicplayer.data.repository.LocalLyricsRepository
import com.amir.musicplayer.data.repository.RoomLibraryRepository
import com.amir.musicplayer.data.repository.RoomPlaylistRepository
import com.amir.musicplayer.domain.repository.LibraryRepository
import com.amir.musicplayer.domain.repository.LibrarySyncController
import com.amir.musicplayer.domain.repository.LyricsPreferencesRepository
import com.amir.musicplayer.domain.repository.LyricsRepository
import com.amir.musicplayer.domain.repository.PlaybackTuningRepository
import com.amir.musicplayer.domain.repository.PlaylistRepository
import com.amir.musicplayer.domain.repository.SettingsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    @Singleton
    abstract fun bindAudioTrackSource(impl: MediaStoreAudioSource): AudioTrackSource

    @Binds
    @Singleton
    abstract fun bindLibraryRepository(impl: RoomLibraryRepository): LibraryRepository

    @Binds
    @Singleton
    abstract fun bindPlaylistRepository(impl: RoomPlaylistRepository): PlaylistRepository

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: DataStoreSettingsRepository): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindAlbumArtBitmapLoader(impl: ArtworkLoader): AlbumArtBitmapLoader

    @Binds
    @Singleton
    abstract fun bindLibrarySyncController(impl: LibrarySyncManager): LibrarySyncController

    @Binds
    @Singleton
    abstract fun bindLyricsRepository(impl: LocalLyricsRepository): LyricsRepository

    @Binds
    @Singleton
    abstract fun bindLyricsPreferencesRepository(impl: DataStoreSettingsRepository): LyricsPreferencesRepository

    @Binds
    @Singleton
    abstract fun bindPlaybackTuningRepository(impl: DataStorePlaybackTuningRepository): PlaybackTuningRepository
}
