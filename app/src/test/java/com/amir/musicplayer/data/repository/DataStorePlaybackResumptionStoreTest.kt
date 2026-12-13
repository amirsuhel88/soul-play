package com.amir.musicplayer.data.repository

import androidx.datastore.core.DataStoreFactory
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.amir.musicplayer.data.local.prefs.PlaybackResumptionSerializer
import com.amir.musicplayer.data.local.prefs.SettingsDataStore
import com.amir.musicplayer.playback.RepeatMode
import com.amir.musicplayer.playback.SavedPlaybackQueue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class DataStorePlaybackResumptionStoreTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `persists and restores full queue metadata via Proto DataStore`() =
        runTest {
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            val protoDataStore =
                DataStoreFactory.create(
                    serializer = PlaybackResumptionSerializer,
                    scope = backgroundScope,
                    produceFile = { tempFolder.newFile("playback_resumption.pb") },
                )
            val prefsDataStore =
                PreferenceDataStoreFactory.create(
                    scope = backgroundScope,
                    produceFile = { tempFolder.newFile("settings.preferences_pb") },
                )
            val store =
                DataStorePlaybackResumptionStore(
                    protoDataStore = protoDataStore,
                    settingsDataStore = SettingsDataStore(prefsDataStore),
                    ioDispatcher = dispatcher,
                )

            val saved =
                SavedPlaybackQueue(
                    trackIds = listOf(30L, 10L, 20L),
                    startIndex = 1,
                    startPositionMs = 92_345L,
                    currentTrackId = 10L,
                    originalTrackIds = listOf(10L, 20L, 30L),
                    repeatMode = RepeatMode.All,
                    shuffleEnabled = true,
                )
            store.save(saved)

            val restored = store.read()
            assertEquals(saved, restored)

            store.clear()
            assertNull(store.read())
        }

    @Test
    fun `migrates legacy Preferences resumption snapshot into Proto DataStore once`() =
        runTest {
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            val protoDataStore =
                DataStoreFactory.create(
                    serializer = PlaybackResumptionSerializer,
                    scope = backgroundScope,
                    produceFile = { tempFolder.newFile("playback_resumption_mig.pb") },
                )
            val prefsDataStore =
                PreferenceDataStoreFactory.create(
                    scope = backgroundScope,
                    produceFile = { tempFolder.newFile("settings_mig.preferences_pb") },
                )
            val settingsDataStore = SettingsDataStore(prefsDataStore)
            val legacy =
                SavedPlaybackQueue(
                    trackIds = listOf(11L, 22L, 33L),
                    startIndex = 2,
                    startPositionMs = 15_000L,
                )
            settingsDataStore.savePlaybackQueue(legacy)

            val store =
                DataStorePlaybackResumptionStore(
                    protoDataStore = protoDataStore,
                    settingsDataStore = settingsDataStore,
                    ioDispatcher = dispatcher,
                )

            val migrated = store.read()
            assertEquals(listOf(11L, 22L, 33L), migrated?.trackIds)
            assertEquals(2, migrated?.startIndex)
            assertEquals(15_000L, migrated?.startPositionMs)
            assertNull(settingsDataStore.readPlaybackQueue())
        }
}
