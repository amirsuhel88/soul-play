package com.amir.musicplayer.playback

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class PlaybackModule {
    @Binds
    @Singleton
    abstract fun bindMediaPlayerConnector(impl: AndroidMediaControllerConnector): MediaPlayerConnector

    @Binds
    @Singleton
    abstract fun bindPlayerController(impl: MediaControllerPlayerController): PlayerController
}
