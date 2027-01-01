package com.tomicam.tv.camera

import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Handler
import android.os.Looper
import android.view.Surface
import kotlin.concurrent.thread

internal class HardwareDecoder(
    surface: Surface,
    videoCodec: VideoCodec,
    standard: Boolean,
    private val onSize: (Int, Int, String) -> Unit,
    onRendered: () -> Unit,
    onFailure: () -> Unit,
) : AutoCloseable {
    private val decoder: MediaCodec
    private val output: Thread

    @Volatile private var running = true

    init {
        // In-band parameter sets provide the actual size. This initial hint keeps the
        // SEI500Y in its hardware HEVC path while leaving headroom for 1296p.
        val width = if (standard) 640 else if (videoCodec == VideoCodec.HEVC) 2304 else 1920
        val height = if (standard) 360 else if (videoCodec == VideoCodec.HEVC) 1296 else 1080
        val mime = videoCodec.mime
        val candidates = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter {
            !it.isEncoder && it.supportedTypes.any { type -> type.equals(mime, ignoreCase = true) } &&
                (it.isHardwareAccelerated || com.tomicam.tv.BuildConfig.DEBUG && android.os.Build.FINGERPRINT.contains("generic"))
        }
        var selected: MediaCodec? = null
        for (candidate in candidates) {
            val codec = runCatching { MediaCodec.createByCodecName(candidate.name) }.getOrNull() ?: continue
            val format = MediaFormat.createVideoFormat(mime, width, height).apply {
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 2 * 1024 * 1024)
                setInteger(MediaFormat.KEY_PRIORITY, 0)
                if (candidate.getCapabilitiesForType(mime)
                        .isFeatureSupported(android.media.MediaCodecInfo.CodecCapabilities.FEATURE_LowLatency)) {
                    setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
                }
            }
            try {
                codec.configure(format, surface, null, 0)
                codec.setOnFrameRenderedListener({ _, _, _ -> if (running) onRendered() }, Handler(Looper.getMainLooper()))
                codec.start()
                selected = codec
                break
            } catch (_: RuntimeException) {
                runCatching { codec.release() }
            }
        }
        decoder = selected ?: throw CameraFailure(Problem.CODEC)
        output = thread(name = "tomi-video-output", isDaemon = true) {
            val info = MediaCodec.BufferInfo()
            try {
                while (running) {
                    val index = decoder.dequeueOutputBuffer(info, 12_000)
                    if (index >= 0) {
                        decoder.releaseOutputBuffer(index, info.size > 0 &&
                            info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0)
                    } else if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val format = decoder.outputFormat
                        val displayWidth = if (format.containsKey("crop-right") && format.containsKey("crop-left"))
                            format.getInteger("crop-right") - format.getInteger("crop-left") + 1
                        else format.getInteger(MediaFormat.KEY_WIDTH)
                        val displayHeight = if (format.containsKey("crop-bottom") && format.containsKey("crop-top"))
                            format.getInteger("crop-bottom") - format.getInteger("crop-top") + 1
                        else format.getInteger(MediaFormat.KEY_HEIGHT)
                        onSize(displayWidth, displayHeight, decoder.name)
                    }
                }
            } catch (_: RuntimeException) {
                if (running) onFailure()
            }
        }
    }

    fun offer(packet: Packet.Video): Boolean {
        val index = decoder.dequeueInputBuffer(15_000)
        if (index < 0) return false
        val buffer = decoder.getInputBuffer(index) ?: throw CameraFailure(Problem.CODEC)
        if (packet.bytes.size > buffer.capacity()) {
            decoder.queueInputBuffer(index, 0, 0, packet.ptsUs, 0)
            return false
        }
        buffer.clear()
        buffer.put(packet.bytes)
        decoder.queueInputBuffer(index, 0, packet.bytes.size, packet.ptsUs,
            if (packet.key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
        return true
    }

    override fun close() {
        running = false
        output.join(200)
        runCatching { decoder.stop() }
        runCatching { decoder.release() }
    }
}
