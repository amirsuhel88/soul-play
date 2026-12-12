package com.amir.musicplayer.data.local.mediastore

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import javax.inject.Inject
import javax.inject.Singleton

private const val OBSERVER_DEBOUNCE_MS = 2_000L

/**
 * Emits debounced notifications whenever MediaStore external audio entries change.
 */
@Singleton
class MediaStoreObserver
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) {
        /**
         * Cold flow emitting an initial trigger on collection followed by debounced MediaStore change
         * signals. FlowPreview is isolated here for `debounce`.
         */
        @OptIn(FlowPreview::class)
        fun observeChanges(): Flow<Unit> =
            callbackFlow {
                val observer =
                    object : ContentObserver(Handler(Looper.getMainLooper())) {
                        override fun onChange(selfChange: Boolean) {
                            trySend(Unit)
                        }
                    }
                context.contentResolver.registerContentObserver(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    true,
                    observer,
                )
                trySend(Unit)
                awaitClose {
                    context.contentResolver.unregisterContentObserver(observer)
                }
            }.debounce(OBSERVER_DEBOUNCE_MS)
                .conflate()
    }
