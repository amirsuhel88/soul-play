package com.amir.musicplayer.data.repository

import androidx.datastore.core.DataStoreFactory
import com.amir.musicplayer.data.local.prefs.AudioEffectsSerializer
import com.amir.musicplayer.domain.model.CustomEqPreset
import com.amir.musicplayer.domain.model.PersistedAudioEffectsConfig
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class DataStoreAudioEffectsStoreTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `returns null before initialization and round-trips full config with custom presets`() =
        runTest {
            val file = tempFolder.newFile("audio_effects_test.pb")
            val dataStore =
                DataStoreFactory.create(
                    serializer = AudioEffectsSerializer,
                    scope = TestScope(UnconfinedTestDispatcher(testScheduler)),
                    produceFile = { file },
                )
            val store = DataStoreAudioEffectsStore(dataStore)

            assertNull(store.readConfig())

            val preset =
                CustomEqPreset(
                    id = "custom-1",
                    name = "Late Night",
                    bandLevelsMb = listOf(300, 100, -100, 200, 400),
                    bassBoostEnabled = true,
                    bassBoostStrength = 600,
                    virtualizerEnabled = true,
                    virtualizerStrength = 400,
                    loudnessEnabled = true,
                    loudnessGainMb = 900,
                )
            val expected =
                PersistedAudioEffectsConfig(
                    isEffectsEnabled = true,
                    isEqualizerEnabled = true,
                    bandLevelsMb = preset.bandLevelsMb,
                    bassBoostEnabled = true,
                    bassBoostStrength = 600,
                    virtualizerEnabled = true,
                    virtualizerStrength = 400,
                    loudnessEnhancerEnabled = true,
                    loudnessGainMb = 900,
                    activeSystemPresetIndex = null,
                    activeCustomPresetId = "custom-1",
                    customPresets = listOf(preset),
                )

            store.saveConfig(expected)
            val actual = store.readConfig()
            assertEquals(expected, actual)
        }
}
