package com.amir.musicplayer.data.local.mediastore

import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.os.Build
import android.provider.MediaStore
import com.amir.musicplayer.R
import com.amir.musicplayer.data.local.db.entity.TrackEntity
import com.amir.musicplayer.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Queries Android's MediaStore audio collection on [ioDispatcher] and maps rows into [TrackEntity].
 */
@Singleton
class MediaStoreAudioSource
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : AudioTrackSource {
        override suspend fun queryTracks(minDurationMs: Long): List<TrackEntity> =
            withContext(ioDispatcher) {
                val collection =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
                    } else {
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                    }
                val projection = buildProjection()
                val selection =
                    "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= ?"
                val selectionArgs = arrayOf(minDurationMs.toString())
                val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

                val unknownArtistLabel = context.getString(R.string.unknown_artist)
                val unknownAlbumLabel = context.getString(R.string.unknown_album)
                val defaultFolderLabel = context.getString(R.string.folder_internal_storage)

                val results = ArrayList<TrackEntity>()
                context.contentResolver
                    .query(
                        collection,
                        projection,
                        selection,
                        selectionArgs,
                        sortOrder,
                    )?.use { cursor ->
                        val idx = ColumnIndices.from(cursor)
                        while (cursor.moveToNext()) {
                            val id = cursor.getLong(idx.id)
                            val row =
                                RawMediaStoreRow(
                                    id = id,
                                    contentUri = ContentUris.withAppendedId(collection, id).toString(),
                                    title = cursor.readStringOrNull(idx.title),
                                    artistId = cursor.getLong(idx.artistId),
                                    artist = cursor.readStringOrNull(idx.artist),
                                    albumId = cursor.getLong(idx.albumId),
                                    album = cursor.readStringOrNull(idx.album),
                                    durationMs = cursor.readLongOrNull(idx.duration),
                                    rawTrack = cursor.getInt(idx.track),
                                    rawDisc = idx.discNumber?.let { cursor.readStringOrNull(it) },
                                    year = cursor.getInt(idx.year),
                                    mimeType = cursor.readStringOrNull(idx.mimeType),
                                    sizeBytes = cursor.getLong(idx.size),
                                    dateAddedSec = cursor.getLong(idx.dateAdded),
                                    dateModifiedSec = cursor.getLong(idx.dateModified),
                                    displayName = cursor.readStringOrNull(idx.displayName),
                                    rawRelativePath = idx.relativePath?.let { cursor.readStringOrNull(it) },
                                    rawDataPath = idx.dataPath?.let { cursor.readStringOrNull(it) },
                                )
                            AudioCursorMapper
                                .mapRow(
                                    row = row,
                                    minDurationMs = minDurationMs,
                                    unknownArtistLabel = unknownArtistLabel,
                                    unknownAlbumLabel = unknownAlbumLabel,
                                    defaultFolderLabel = defaultFolderLabel,
                                )?.let(results::add)
                        }
                    }
                results
            }

        private fun buildProjection(): Array<String> {
            val base =
                mutableListOf(
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.ARTIST_ID,
                    MediaStore.Audio.Media.ARTIST,
                    MediaStore.Audio.Media.ALBUM_ID,
                    MediaStore.Audio.Media.ALBUM,
                    MediaStore.Audio.Media.DURATION,
                    MediaStore.Audio.Media.TRACK,
                    MediaStore.Audio.Media.YEAR,
                    MediaStore.Audio.Media.MIME_TYPE,
                    MediaStore.Audio.Media.SIZE,
                    MediaStore.Audio.Media.DATE_ADDED,
                    MediaStore.Audio.Media.DATE_MODIFIED,
                    MediaStore.Audio.Media.DISPLAY_NAME,
                )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                base += MediaStore.Audio.Media.DISC_NUMBER
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                base += MediaStore.Audio.Media.RELATIVE_PATH
            } else {
                @Suppress("DEPRECATION")
                base += MediaStore.Audio.Media.DATA
            }
            return base.toTypedArray()
        }

        private class ColumnIndices(
            val id: Int,
            val title: Int,
            val artistId: Int,
            val artist: Int,
            val albumId: Int,
            val album: Int,
            val duration: Int,
            val track: Int,
            val year: Int,
            val mimeType: Int,
            val size: Int,
            val dateAdded: Int,
            val dateModified: Int,
            val displayName: Int,
            val discNumber: Int?,
            val relativePath: Int?,
            val dataPath: Int?,
        ) {
            companion object {
                fun from(cursor: Cursor): ColumnIndices {
                    val discIdx =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            cursor.getColumnIndex(MediaStore.Audio.Media.DISC_NUMBER).takeIf { it >= 0 }
                        } else {
                            null
                        }
                    val relIdx =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH).takeIf { it >= 0 }
                        } else {
                            null
                        }

                    @Suppress("DEPRECATION")
                    val dataIdx =
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                            cursor.getColumnIndex(MediaStore.Audio.Media.DATA).takeIf { it >= 0 }
                        } else {
                            null
                        }
                    return ColumnIndices(
                        id = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID),
                        title = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE),
                        artistId = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST_ID),
                        artist = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST),
                        albumId = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID),
                        album = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM),
                        duration = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION),
                        track = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK),
                        year = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR),
                        mimeType = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE),
                        size = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE),
                        dateAdded = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED),
                        dateModified = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED),
                        displayName = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME),
                        discNumber = discIdx,
                        relativePath = relIdx,
                        dataPath = dataIdx,
                    )
                }
            }
        }

        private fun Cursor.readStringOrNull(index: Int): String? = if (isNull(index)) null else getString(index)

        private fun Cursor.readLongOrNull(index: Int): Long? = if (isNull(index)) null else getLong(index)
    }
