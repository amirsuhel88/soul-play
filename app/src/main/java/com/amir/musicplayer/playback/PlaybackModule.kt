package com.amir.musicplayer.playback

import com.amir.musicplayer.data.repository.DataStoreAudioEffectsStore
import com.amir.musicplayer.data.repository.DataStorePlaybackResumptionStore
import com.amir.musicplayer.data.repository.DataStorePlaybackServiceNoticeStore
import com.amir.musicplayer.playback.dsp.AndroidAudioEffectsBackendFactory
import com.amir.musicplayer.playback.dsp.AudioEffectsBackendFactory
import com.amir.musicplayer.playback.dsp.AudioEffectsController
import com.amir.musicplayer.playback.dsp.AudioEffectsSessionBinder
import com.amir.musicplayer.playback.dsp.AudioEffectsStore
import com.amir.musicplayer.playback.dsp.ServiceAudioEffectsController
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

    @Binds
    @Singleton
    abstract fun bindPlaybackServiceNoticeStore(impl: DataStorePlaybackServiceNoticeStore): PlaybackServiceNoticeStore

    @Binds
    @Singleton
    abstract fun bindPlaybackResumptionStore(impl: DataStorePlaybackResumptionStore): PlaybackResumptionStore

    @Binds
    @Singleton
    abstract fun bindAudioEffectsBackendFactory(impl: AndroidAudioEffectsBackendFactory): AudioEffectsBackendFactory

    @Binds
    @Singleton
    abstract fun bindAudioEffectsStore(impl: DataStoreAudioEffectsStore): AudioEffectsStore

    @Binds
    @Singleton
    abstract fun bindAudioEffectsController(impl: ServiceAudioEffectsController): AudioEffectsController

    @Binds
    @Singleton
    abstract fun bindAudioEffectsSessionBinder(impl: ServiceAudioEffectsController): AudioEffectsSessionBinder
}
