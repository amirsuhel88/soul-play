package com.amir.musicplayer.testing

import androidx.media3.common.C
import androidx.media3.common.FlagSet
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy

/**
 * Lightweight JVM [Player] fake backed by a dynamic proxy so unit tests can emit batched
 * [Player.Events] and advance virtual coroutine time without an Android Looper.
 */
class FakeJvmPlayer {
    private val listeners = linkedSetOf<Player.Listener>()
    private val items = mutableListOf<MediaItem>()

    var playbackStateValue: Int = Player.STATE_IDLE
    var isPlayingValue: Boolean = false
    var playWhenReadyValue: Boolean = false
    var currentIndexValue: Int = C.INDEX_UNSET
    var repeatModeValue: Int = Player.REPEAT_MODE_OFF
    var shuffleModeEnabledValue: Boolean = false
    var currentPositionValue: Long = 0L
    var bufferedPositionValue: Long = 0L
    var durationValue: Long = C.TIME_UNSET
    var seekToPreviousCommandAvailable: Boolean = true

    var prepareCalls: Int = 0
        private set
    var playCalls: Int = 0
        private set
    var pauseCalls: Int = 0
        private set
    var seekCalls: MutableList<Pair<Int, Long>> = mutableListOf()
        private set
    var seekNextCalls: Int = 0
        private set
    var seekPreviousCalls: Int = 0
        private set

    val player: Player =
        Proxy.newProxyInstance(
            Player::class.java.classLoader,
            arrayOf(Player::class.java),
            Handler(),
        ) as Player

    fun setQueue(
        mediaItems: List<MediaItem>,
        startIndex: Int = 0,
        startPositionMs: Long = 0L,
    ) {
        items.clear()
        items.addAll(mediaItems)
        currentIndexValue =
            if (mediaItems.isEmpty()) {
                C.INDEX_UNSET
            } else {
                startIndex.coerceIn(0, mediaItems.lastIndex)
            }
        currentPositionValue = startPositionMs.coerceAtLeast(0L)
        dispatchEvents(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION)
    }

    fun emitState(
        playbackState: Int = playbackStateValue,
        isPlaying: Boolean = isPlayingValue,
        playWhenReady: Boolean = playWhenReadyValue,
        durationMs: Long = durationValue,
    ) {
        val changedEvents = mutableListOf<Int>()
        if (playbackState != playbackStateValue) {
            playbackStateValue = playbackState
            changedEvents += Player.EVENT_PLAYBACK_STATE_CHANGED
        }
        if (isPlaying != isPlayingValue) {
            isPlayingValue = isPlaying
            changedEvents += Player.EVENT_IS_PLAYING_CHANGED
        }
        if (playWhenReady != playWhenReadyValue) {
            playWhenReadyValue = playWhenReady
            changedEvents += Player.EVENT_PLAY_WHEN_READY_CHANGED
        }
        durationValue = durationMs
        if (changedEvents.isNotEmpty()) {
            dispatchEvents(*changedEvents.toIntArray())
        }
    }

    fun dispatchEvents(vararg eventFlags: Int) {
        val flagBuilder = FlagSet.Builder()
        eventFlags.forEach { flagBuilder.add(it) }
        val events = Player.Events(flagBuilder.build())
        listeners.toList().forEach { it.onEvents(player, events) }
    }

    private fun hasNext(): Boolean {
        if (items.isEmpty() || currentIndexValue == C.INDEX_UNSET) return false
        return when (repeatModeValue) {
            Player.REPEAT_MODE_ALL, Player.REPEAT_MODE_ONE -> true
            else -> currentIndexValue < items.lastIndex
        }
    }

    private fun hasPrevious(): Boolean {
        if (items.isEmpty() || currentIndexValue == C.INDEX_UNSET) return false
        return when (repeatModeValue) {
            Player.REPEAT_MODE_ALL, Player.REPEAT_MODE_ONE -> true
            else -> currentIndexValue > 0
        }
    }

    private inner class Handler : InvocationHandler {
        private val getters: Map<String, (Array<out Any?>) -> Any?> =
            mapOf(
                "getPlaybackState" to { playbackStateValue },
                "isPlaying" to { isPlayingValue },
                "getPlayWhenReady" to { playWhenReadyValue },
                "getCurrentMediaItemIndex" to { currentIndexValue },
                "getMediaItemCount" to { items.size },
                "getMediaItemAt" to { args -> items[args[0] as Int] },
                "getCurrentMediaItem" to { items.getOrNull(currentIndexValue) },
                "getRepeatMode" to { repeatModeValue },
                "getShuffleModeEnabled" to { shuffleModeEnabledValue },
                "hasNextMediaItem" to { hasNext() },
                "hasPreviousMediaItem" to { hasPrevious() },
                "isCommandAvailable" to { args ->
                    if (args[0] as Int == Player.COMMAND_SEEK_TO_PREVIOUS) {
                        seekToPreviousCommandAvailable
                    } else {
                        true
                    }
                },
                "getCurrentPosition" to { currentPositionValue },
                "getBufferedPosition" to { bufferedPositionValue },
                "getDuration" to { durationValue },
            )

        private val commands: Map<String, (Array<out Any?>) -> Any?> =
            mapOf(
                "addListener" to { args -> (args[0] as? Player.Listener)?.let(listeners::add) },
                "removeListener" to { args -> (args[0] as? Player.Listener)?.let(listeners::remove) },
                "setPlayWhenReady" to { args ->
                    val value = args[0] as Boolean
                    emitState(playWhenReady = value, isPlaying = value)
                },
                "setRepeatMode" to { args ->
                    repeatModeValue = args[0] as Int
                    dispatchEvents(Player.EVENT_REPEAT_MODE_CHANGED)
                },
                "setShuffleModeEnabled" to { args ->
                    shuffleModeEnabledValue = args[0] as Boolean
                    dispatchEvents(Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED)
                },
                "setMediaItems" to ::handleSetMediaItems,
                "prepare" to {
                    prepareCalls += 1
                    emitState(playbackState = Player.STATE_READY)
                },
                "play" to {
                    playCalls += 1
                    emitState(playWhenReady = true, isPlaying = playbackStateValue == Player.STATE_READY)
                },
                "pause" to {
                    pauseCalls += 1
                    emitState(playWhenReady = false, isPlaying = false)
                },
                "seekTo" to ::handleSeekTo,
                "seekToNextMediaItem" to ::handleSeekToNext,
                "seekToPrevious" to { seekPreviousCalls += 1 },
            )

        override fun invoke(
            proxy: Any,
            method: Method,
            args: Array<out Any?>?,
        ): Any? {
            val safeArgs = args ?: emptyArray()
            val getter = getters[method.name]
            val command = commands[method.name]
            return when {
                getter != null -> getter(safeArgs)
                command != null -> {
                    command(safeArgs)
                    Unit
                }
                method.name == "equals" -> proxy === safeArgs.firstOrNull()
                method.name == "hashCode" -> System.identityHashCode(proxy)
                method.name == "toString" -> "FakeJvmPlayer"
                else -> defaultReturnValue(method.returnType)
            }
        }

        private fun handleSetMediaItems(args: Array<out Any?>) {
            @Suppress("UNCHECKED_CAST")
            val newItems = args[0] as List<MediaItem>
            val startIndex = if (args.size >= 2) args[1] as Int else 0
            val startPos = if (args.size >= 3) args[2] as Long else 0L
            setQueue(newItems, startIndex, startPos)
        }

        private fun handleSeekTo(args: Array<out Any?>) {
            when (args.size) {
                1 -> {
                    val pos = args[0] as Long
                    currentPositionValue = pos
                    seekCalls += currentIndexValue to pos
                    dispatchEvents(Player.EVENT_POSITION_DISCONTINUITY)
                }
                2 -> {
                    val idx = args[0] as Int
                    val pos = args[1] as Long
                    currentIndexValue = idx
                    currentPositionValue = pos
                    seekCalls += idx to pos
                    dispatchEvents(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_POSITION_DISCONTINUITY)
                }
            }
        }

        private fun handleSeekToNext(
            @Suppress("UNUSED_PARAMETER") args: Array<out Any?>,
        ) {
            seekNextCalls += 1
            if (hasNext() && items.isNotEmpty()) {
                currentIndexValue = (currentIndexValue + 1) % items.size
                currentPositionValue = 0L
                dispatchEvents(Player.EVENT_MEDIA_ITEM_TRANSITION)
            }
        }

        private fun defaultReturnValue(returnType: Class<*>): Any? =
            when (returnType) {
                Boolean::class.javaPrimitiveType -> false
                Int::class.javaPrimitiveType -> 0
                Long::class.javaPrimitiveType -> 0L
                Float::class.javaPrimitiveType -> 0f
                Double::class.javaPrimitiveType -> 0.0
                else -> null
            }
    }
}
