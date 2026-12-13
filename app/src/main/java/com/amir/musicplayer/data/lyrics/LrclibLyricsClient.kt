package com.amir.musicplayer.data.lyrics

import com.amir.musicplayer.BuildConfig
import com.amir.musicplayer.di.IoDispatcher
import com.amir.musicplayer.domain.model.AppError
import com.amir.musicplayer.domain.model.Outcome
import com.amir.musicplayer.domain.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONException
import org.json.JSONObject
import timber.log.Timber
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

private const val LRCLIB_ENDPOINT = "https://lrclib.net/api/get"
private const val CONNECT_TIMEOUT_MS = 5_000
private const val READ_TIMEOUT_MS = 6_000
private const val TOTAL_TIMEOUT_MS = 8_000L
private const val HTTP_OK = 200
private const val HTTP_NOT_FOUND = 404
private const val MILLIS_PER_SECOND = 1_000L

/**
 * Raw payload returned by LRCLIB for caching and parsing.
 */
data class RemoteLyricsPayload(
    val rawText: String,
    val isSynced: Boolean,
)

/**
 * Optional HTTPS client for fetching synced/plain lyrics from LRCLIB when explicitly requested
 * or enabled by user preference.
 */
@Singleton
class LrclibLyricsClient
    @Inject
    constructor(
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) {
        suspend fun fetchLyrics(track: Track): Outcome<RemoteLyricsPayload?> =
            try {
                withTimeout(TOTAL_TIMEOUT_MS) {
                    withContext(ioDispatcher) {
                        executeRequest(track)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: IOException) {
                Timber.w(error, "LRCLIB lyrics lookup failed")
                Outcome.Failure(AppError.NetworkFailed)
            } catch (error: JSONException) {
                Timber.w(error, "LRCLIB returned invalid JSON")
                Outcome.Failure(AppError.NetworkFailed)
            } catch (error: SecurityException) {
                Timber.w(error, "Network permission denied for LRCLIB lookup")
                Outcome.Failure(AppError.NetworkFailed)
            }

        private fun executeRequest(track: Track): Outcome<RemoteLyricsPayload?> {
            val title = track.title.trim()
            val artist = track.artistName.trim()
            if (title.isEmpty() || artist.isEmpty()) return Outcome.Success(null)

            val durationSec = (track.durationMs / MILLIS_PER_SECOND).coerceAtLeast(1L)
            val query =
                buildQueryUrl(
                    title = title,
                    artist = artist,
                    album = track.albumTitle.trim(),
                    durationSec = durationSec,
                )

            val connection = URL(query).openConnection() as HttpURLConnection
            return try {
                connection.requestMethod = "GET"
                connection.connectTimeout = CONNECT_TIMEOUT_MS
                connection.readTimeout = READ_TIMEOUT_MS
                connection.setRequestProperty(
                    "User-Agent",
                    "SoulPlay/${BuildConfig.VERSION_NAME} (Android)",
                )
                connection.setRequestProperty("Accept", "application/json")
                parseResponse(connection)
            } finally {
                connection.disconnect()
            }
        }

        private fun buildQueryUrl(
            title: String,
            artist: String,
            album: String,
            durationSec: Long,
        ): String =
            buildString {
                append(LRCLIB_ENDPOINT)
                append("?track_name=").append(encode(title))
                append("&artist_name=").append(encode(artist))
                if (album.isNotBlank()) {
                    append("&album_name=").append(encode(album))
                }
                append("&duration=").append(durationSec)
            }

        private fun parseResponse(connection: HttpURLConnection): Outcome<RemoteLyricsPayload?> =
            when (connection.responseCode) {
                HTTP_NOT_FOUND -> Outcome.Success(null)
                HTTP_OK -> {
                    val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val json = JSONObject(body)
                    val synced = json.optString("syncedLyrics", "").trim()
                    val plain = json.optString("plainLyrics", "").trim()
                    when {
                        synced.isNotEmpty() -> Outcome.Success(RemoteLyricsPayload(synced, isSynced = true))
                        plain.isNotEmpty() -> Outcome.Success(RemoteLyricsPayload(plain, isSynced = false))
                        else -> Outcome.Success(null)
                    }
                }
                else -> Outcome.Failure(AppError.NetworkFailed)
            }

        private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())
    }
