package com.tomicam.tv.camera

// Convert the signed linear formats used by this camera without using the TV microphone.
internal object CameraPcm {
    fun decode(codec: Int, data: ByteArray): ShortArray? = when (codec) {
        AudioOut.CODEC_PCMA -> ShortArray(data.size) { ALAW[data[it].toInt() and 0xFF] }
        AudioOut.CODEC_PCMU -> ShortArray(data.size) { ULAW[data[it].toInt() and 0xFF] }
        AudioOut.CODEC_PCM -> ShortArray(data.size / 2) {
            ((data[it * 2].toInt() and 0xFF) or (data[it * 2 + 1].toInt() shl 8)).toShort()
        }
        else -> null
    }

    // G.711 to 16-bit linear, from the ITU tables.
    private val ALAW = ShortArray(256) { value ->
        val a = value xor 0x55
        var t = (a and 0x0F) shl 4
        val segment = (a and 0x70) shr 4
        when (segment) {
            0 -> t += 8
            1 -> t += 0x108
            else -> {
                t += 0x108
                t = t shl (segment - 1)
            }
        }
        (if (a and 0x80 != 0) t else -t).toShort()
    }

    private val ULAW = ShortArray(256) { value ->
        val u = value.inv() and 0xFF
        var t = ((u and 0x0F) shl 3) + 0x84
        t = t shl ((u and 0x70) shr 4)
        (if (u and 0x80 != 0) 0x84 - t else t - 0x84).toShort()
    }
}
