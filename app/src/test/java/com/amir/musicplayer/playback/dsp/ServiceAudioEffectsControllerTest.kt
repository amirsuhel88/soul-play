package com.amir.musicplayer.playback.dsp

import com.amir.musicplayer.domain.model.CustomEqPreset
import com.amir.musicplayer.domain.model.PersistedAudioEffectsConfig
import com.amir.musicplayer.testing.FakeAudioEffectsBackendFactory
import com.amir.musicplayer.testing.FakeAudioEffectsStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ServiceAudioEffectsControllerTest {
    private fun createController(
        factory: FakeAudioEffectsBackendFactory = FakeAudioEffectsBackendFactory(),
        store: FakeAudioEffectsStore = FakeAudioEffectsStore(),
        testScope: TestScope = TestScope(UnconfinedTestDispatcher()),
    ): ServiceAudioEffectsController =
        ServiceAudioEffectsController(
            backendFactory = factory,
            audioEffectsStore = store,
            scope = testScope,
        )

    @Test
    fun `ignores non-positive audioSessionId when unattached`() {
        val factory = FakeAudioEffectsBackendFactory()
        val controller = createController(factory = factory)

        controller.attachAudioSession(0)
        controller.attachAudioSession(-1)

        assertTrue(factory.createdSessions.isEmpty())
        assertFalse(controller.state.value.isAttached)
        assertEquals(0, controller.state.value.audioSessionId)
    }

    @Test
    fun `attaches valid session and avoids duplicate rebind for same id`() {
        val factory = FakeAudioEffectsBackendFactory()
        val controller = createController(factory = factory)

        controller.attachAudioSession(42)
        controller.attachAudioSession(42)

        assertEquals(1, factory.createdSessions.size)
        assertTrue(controller.state.value.isAttached)
        assertEquals(42, controller.state.value.audioSessionId)
        assertEquals(5, controller.state.value.bandLevelsMb.size)
    }

    @Test
    fun `rebinds and preserves settings when audioSessionId changes on route switch`() {
        val factory = FakeAudioEffectsBackendFactory()
        val controller = createController(factory = factory)
        controller.attachAudioSession(10)
        controller.setEffectsEnabled(true)
        controller.setBandLevel(0, 600)
        controller.setBassBoostEnabled(true)
        controller.setBassBoostStrength(750)
        controller.setVirtualizerEnabled(true)
        controller.setVirtualizerStrength(500)

        controller.attachAudioSession(20)

        assertEquals(2, factory.createdSessions.size)
        val first = factory.createdSessions[0]
        val second = factory.createdSessions[1]
        assertTrue(first.released)
        assertFalse(second.released)
        assertEquals(20, second.audioSessionId)
        assertTrue(second.equalizerEnabled)
        assertEquals(600, second.bandLevelsMb[0])
        assertTrue(second.bassBoostEnabled)
        assertEquals(750, second.bassBoostStrength)
        assertTrue(second.virtualizerEnabled)
        assertEquals(500, second.virtualizerStrength)
    }

    @Test
    fun `clamps band levels and strengths to hardware bounds`() {
        val factory = FakeAudioEffectsBackendFactory()
        val controller = createController(factory = factory)
        controller.attachAudioSession(5)
        controller.setEffectsEnabled(true)

        controller.setBandLevel(0, 9_999)
        controller.setBandLevel(1, -9_999)
        controller.setBassBoostStrength(2_500)
        controller.setVirtualizerStrength(-100)

        val state = controller.state.value
        assertEquals(1_500, state.bandLevelsMb[0])
        assertEquals(-1_500, state.bandLevelsMb[1])
        assertEquals(1_000, state.bassBoostStrength)
        assertEquals(0, state.virtualizerStrength)
        val backend = factory.createdSessions.single()
        assertEquals(1_500, backend.bandLevelsMb[0])
        assertEquals(-1_500, backend.bandLevelsMb[1])
    }

    @Test
    fun `reapplyOnRouteChange re-pushes active configuration to current backend`() {
        val factory = FakeAudioEffectsBackendFactory()
        val controller = createController(factory = factory)
        controller.attachAudioSession(7)
        controller.setEffectsEnabled(true)
        val backend = factory.createdSessions.single()
        val countBefore = backend.applyCount

        controller.reapplyOnRouteChange()

        assertTrue(backend.applyCount > countBefore)
    }

    @Test
    fun `release detaches backend while preserving user configuration for next session`() {
        val factory = FakeAudioEffectsBackendFactory()
        val controller = createController(factory = factory)
        controller.attachAudioSession(8)
        controller.setEffectsEnabled(true)
        controller.setBandLevel(2, 400)

        controller.release()

        assertTrue(factory.createdSessions.single().released)
        assertFalse(controller.state.value.isAttached)
        assertEquals(0, controller.state.value.audioSessionId)
        assertTrue(controller.state.value.isEffectsEnabled)
        assertEquals(400, controller.state.value.bandLevelsMb[2])
    }

    @Test
    fun `selectSystemPreset updates bands and manual edit clears active preset`() {
        val factory = FakeAudioEffectsBackendFactory()
        val controller = createController(factory = factory)
        controller.attachAudioSession(15)

        controller.selectSystemPreset(1)
        assertEquals(1, controller.state.value.activeSystemPresetIndex)
        assertEquals(listOf(500, 200, -100, 300, 500), controller.state.value.bandLevelsMb)

        controller.setBandLevel(0, 100)
        assertNull(controller.state.value.activeSystemPresetIndex)
        assertEquals(100, controller.state.value.bandLevelsMb[0])
    }

    @Test
    fun `loudness enhancer and independent bypass switches toggle DSP nodes accurately`() {
        val factory = FakeAudioEffectsBackendFactory()
        val controller = createController(factory = factory)
        controller.attachAudioSession(25)
        controller.setEffectsEnabled(true)
        controller.setEqualizerEnabled(false)
        controller.setBassBoostEnabled(true)
        controller.setBassBoostStrength(800)
        controller.setVirtualizerEnabled(true)
        controller.setVirtualizerStrength(600)
        controller.setLoudnessEnhancerEnabled(true)
        controller.setLoudnessGainMb(5_000)

        val backend = factory.createdSessions.single()
        assertFalse(backend.equalizerEnabled)
        assertTrue(backend.bassBoostEnabled)
        assertEquals(800, backend.bassBoostStrength)
        assertTrue(backend.virtualizerEnabled)
        assertEquals(600, backend.virtualizerStrength)
        assertTrue(backend.loudnessEnabled)
        assertEquals(3_000, backend.loudnessGainMb)

        controller.setEffectsEnabled(false)
        assertFalse(backend.equalizerEnabled)
        assertFalse(backend.bassBoostEnabled)
        assertFalse(backend.virtualizerEnabled)
        assertFalse(backend.loudnessEnabled)
        assertEquals(3_000, controller.state.value.loudnessGainMb)
    }

    @Test
    fun `restores persisted config on init and saves selects deletes custom presets`() =
        runTest {
            val savedPreset =
                CustomEqPreset(
                    id = "preset-warm",
                    name = "Warm",
                    bandLevelsMb = listOf(400, 200, 0, -100, -200),
                    bassBoostEnabled = true,
                    bassBoostStrength = 450,
                )
            val store =
                FakeAudioEffectsStore(
                    PersistedAudioEffectsConfig(
                        isEffectsEnabled = true,
                        bandLevelsMb = savedPreset.bandLevelsMb,
                        bassBoostEnabled = true,
                        bassBoostStrength = 450,
                        activeCustomPresetId = "preset-warm",
                        customPresets = listOf(savedPreset),
                    ),
                )
            val factory = FakeAudioEffectsBackendFactory()
            val controllerScope = TestScope(StandardTestDispatcher(testScheduler))
            try {
                val controller =
                    ServiceAudioEffectsController(
                        backendFactory = factory,
                        audioEffectsStore = store,
                        scope = controllerScope,
                    )
                runCurrent()

                assertTrue(controller.state.value.isEffectsEnabled)
                assertEquals("preset-warm", controller.state.value.activeCustomPresetId)
                assertEquals(listOf(400, 200, 0, -100, -200), controller.state.value.bandLevelsMb)

                controller.attachAudioSession(30)
                controller.setBandLevel(0, 700)
                controller.saveCustomPreset("Bass Heavy")
                advanceUntilIdle()

                val customList = controller.state.value.customPresets
                assertEquals(2, customList.size)
                val created = customList.last()
                assertEquals("Bass Heavy", created.name)
                assertEquals(700, created.bandLevelsMb[0])
                assertEquals(created.id, controller.state.value.activeCustomPresetId)
                assertEquals(2, store.storedConfig?.customPresets?.size)

                controller.selectCustomPreset("preset-warm")
                assertEquals(listOf(400, 200, 0, -100, -200), controller.state.value.bandLevelsMb)
                assertEquals("preset-warm", controller.state.value.activeCustomPresetId)

                controller.deleteCustomPreset("preset-warm")
                advanceUntilIdle()
                assertEquals(1, controller.state.value.customPresets.size)
                assertNull(controller.state.value.activeCustomPresetId)
            } finally {
                controllerScope.cancel()
            }
        }
}
