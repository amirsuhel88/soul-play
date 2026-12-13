package com.amir.musicplayer.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStoreFile
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.amir.musicplayer.data.local.prefs.PlaybackResumptionSerializer
import com.amir.musicplayer.data.local.proto.PlaybackResumptionProto
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

private const val SETTINGS_DATASTORE_NAME = "soul_play_settings"
private const val RESUMPTION_PROTO_FILE = "playback_resumption.pb"

@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule {
    @Provides
    @Singleton
    fun providePreferencesDataStore(
        @ApplicationContext context: Context,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + ioDispatcher),
            produceFile = { context.preferencesDataStoreFile(SETTINGS_DATASTORE_NAME) },
        )

    @Provides
    @Singleton
    fun providePlaybackResumptionDataStore(
        @ApplicationContext context: Context,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ): DataStore<PlaybackResumptionProto> =
        DataStoreFactory.create(
            serializer = PlaybackResumptionSerializer,
            corruptionHandler = ReplaceFileCorruptionHandler { PlaybackResumptionProto.getDefaultInstance() },
            scope = CoroutineScope(SupervisorJob() + ioDispatcher),
            produceFile = { context.dataStoreFile(RESUMPTION_PROTO_FILE) },
        )
}
