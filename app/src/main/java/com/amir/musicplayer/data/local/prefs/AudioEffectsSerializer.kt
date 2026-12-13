package com.amir.musicplayer.data.local.prefs

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import com.amir.musicplayer.data.local.proto.AudioEffectsConfigProto
import com.google.protobuf.InvalidProtocolBufferException
import java.io.InputStream
import java.io.OutputStream

/**
 * Jetpack Proto DataStore [Serializer] for [AudioEffectsConfigProto].
 */
object AudioEffectsSerializer : Serializer<AudioEffectsConfigProto> {
    override val defaultValue: AudioEffectsConfigProto = AudioEffectsConfigProto.getDefaultInstance()

    override suspend fun readFrom(input: InputStream): AudioEffectsConfigProto =
        try {
            AudioEffectsConfigProto.parseFrom(input)
        } catch (exception: InvalidProtocolBufferException) {
            throw CorruptionException("Cannot read audio effects config proto.", exception)
        }

    override suspend fun writeTo(
        t: AudioEffectsConfigProto,
        output: OutputStream,
    ) {
        t.writeTo(output)
    }
}
