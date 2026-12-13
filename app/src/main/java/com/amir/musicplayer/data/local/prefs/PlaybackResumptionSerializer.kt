package com.amir.musicplayer.data.local.prefs

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import com.amir.musicplayer.data.local.proto.PlaybackResumptionProto
import com.google.protobuf.InvalidProtocolBufferException
import java.io.InputStream
import java.io.OutputStream

/**
 * Jetpack Proto DataStore [Serializer] for [PlaybackResumptionProto].
 */
object PlaybackResumptionSerializer : Serializer<PlaybackResumptionProto> {
    override val defaultValue: PlaybackResumptionProto = PlaybackResumptionProto.getDefaultInstance()

    override suspend fun readFrom(input: InputStream): PlaybackResumptionProto =
        try {
            PlaybackResumptionProto.parseFrom(input)
        } catch (exception: InvalidProtocolBufferException) {
            throw CorruptionException("Cannot read playback resumption proto.", exception)
        }

    override suspend fun writeTo(
        t: PlaybackResumptionProto,
        output: OutputStream,
    ) {
        t.writeTo(output)
    }
}
