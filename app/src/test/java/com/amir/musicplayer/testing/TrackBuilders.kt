package com.amir.musicplayer.testing

import com.amir.musicplayer.domain.model.Album
import com.amir.musicplayer.domain.model.Artist
import com.amir.musicplayer.domain.model.Track

fun aTrack(
    id: Long = 1L,
    title: String = "Track $id",
    artistId: Long = 10L,
    artistName: String = "Artist",
    albumId: Long = 100L,
    albumTitle: String = "Album",
    durationMs: Long = 180_000L,
    trackNumber: Int = 1,
    discNumber: Int = 1,
    year: Int = 2024,
    isFavorite: Boolean = false,
): Track =
    Track(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = title,
        artistId = artistId,
        artistName = artistName,
        albumId = albumId,
        albumTitle = albumTitle,
        durationMs = durationMs,
        trackNumber = trackNumber,
        discNumber = discNumber,
        year = year,
        mimeType = "audio/mpeg",
        sizeBytes = 4_096_000L,
        dateAddedSec = 1_700_000_000L,
        dateModifiedSec = 1_700_000_000L,
        albumArtUri = "content://media/external/audio/albumart/$albumId",
        isFavorite = isFavorite,
    )

fun anAlbum(
    id: Long = 100L,
    title: String = "Album $id",
    artistName: String = "Artist",
    trackCount: Int = 1,
    firstYear: Int = 2024,
    sampleTrackUri: String = "content://media/external/audio/media/1",
): Album =
    Album(
        id = id,
        title = title,
        artistName = artistName,
        trackCount = trackCount,
        firstYear = firstYear,
        sampleTrackUri = sampleTrackUri,
    )

fun anArtist(
    id: Long = 10L,
    name: String = "Artist $id",
    trackCount: Int = 1,
    albumCount: Int = 1,
): Artist =
    Artist(
        id = id,
        name = name,
        trackCount = trackCount,
        albumCount = albumCount,
    )
