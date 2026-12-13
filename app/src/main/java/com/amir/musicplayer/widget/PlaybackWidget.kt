package com.amir.musicplayer.widget

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.Button
import androidx.glance.GlanceComposable
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.amir.musicplayer.R
import com.amir.musicplayer.playback.PlaybackService
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.guava.await
import java.io.ByteArrayOutputStream

private val TrackTitleKey = stringPreferencesKey("track_title")
private val ArtistKey = stringPreferencesKey("track_artist")
private val ArtworkBytesKey = byteArrayPreferencesKey("track_artwork_bytes")
private val IsPlayingKey = booleanPreferencesKey("is_playing")
private val TransportKey = ActionParameters.Key<String>("transport")
private const val WIDGET_ARTWORK_JPEG_QUALITY = 84

/** Compact playback controls backed by the app's MediaLibrarySession. */
class PlaybackWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val state =
            androidx.glance.appwidget.state.getAppWidgetState(
                context,
                PreferencesGlanceStateDefinition,
                id,
            )
        val artworkBytes = state[ArtworkBytesKey]
        val artwork = artworkBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
        provideContent {
            val current = currentState<Preferences>()
            val title = current[TrackTitleKey].orEmpty().ifBlank { context.getString(R.string.widget_no_track) }
            val artist = current[ArtistKey].orEmpty()
            val isPlaying = current[IsPlayingKey] ?: false

            GlanceTheme {
                Row(
                    modifier = GlanceModifier.fillMaxSize().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        provider = artwork?.let(::ImageProvider) ?: ImageProvider(R.mipmap.ic_launcher),
                        contentDescription = context.getString(R.string.widget_album_art),
                        modifier = GlanceModifier.size(56.dp),
                    )
                    Spacer(GlanceModifier.width(12.dp))
                    Column {
                        Text(title, maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurface))
                        Text(artist, maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TransportButton("previous", "‹", R.string.widget_previous)
                            TransportButton(
                                if (isPlaying) "pause" else "play",
                                if (isPlaying) "Ⅱ" else "▶",
                                R.string.widget_play_pause,
                            )
                            TransportButton("next", "›", R.string.widget_next)
                        }
                    }
                }
            }
        }
    }
}

@Composable
@GlanceComposable
private fun TransportButton(
    action: String,
    label: String,
    @Suppress("UNUSED_PARAMETER") description: Int,
) {
    Button(
        text = label,
        onClick = actionRunCallback<PlaybackTransportAction>(actionParametersOf(TransportKey to action)),
    )
}

class PlaybackTransportAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val appContext = context.applicationContext
        val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        val future: ListenableFuture<MediaController> = MediaController.Builder(appContext, token).buildAsync()
        try {
            val controller = future.await()
            when (parameters[TransportKey]) {
                "previous" -> controller.seekToPreviousMediaItem()
                "next" -> controller.seekToNextMediaItem()
                "pause" -> controller.pause()
                "play" -> controller.play()
            }
        } finally {
            MediaController.releaseFuture(future)
        }
    }
}

class PlaybackWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PlaybackWidget()
}

object PlaybackWidgetUpdater {
    suspend fun update(
        context: Context,
        title: String,
        artist: String,
        artwork: Bitmap?,
        isPlaying: Boolean,
    ) {
        val manager = GlanceAppWidgetManager(context)
        manager.getGlanceIds(PlaybackWidget::class.java).forEach { glanceId ->
            updateAppWidgetState(context, glanceId) { state ->
                state[TrackTitleKey] = title
                state[ArtistKey] = artist
                val artworkBytes = artwork?.toJpegBytes()
                if (artworkBytes == null) {
                    state.remove(ArtworkBytesKey)
                } else {
                    state[ArtworkBytesKey] = artworkBytes
                }
                state[IsPlayingKey] = isPlaying
            }
            PlaybackWidget().update(context, glanceId)
        }
    }
}

private fun Bitmap.toJpegBytes(): ByteArray? =
    runCatching {
        ByteArrayOutputStream().use { output ->
            compress(Bitmap.CompressFormat.JPEG, WIDGET_ARTWORK_JPEG_QUALITY, output)
            output.toByteArray()
        }
    }.getOrNull()
