package com.tomicam.tv.camera

import android.content.Context
import android.os.Process
import android.os.SystemClock
import android.util.Log
import com.tomicam.tv.BuildConfig
import java.io.FileInputStream
import java.nio.channels.FileChannel
import kotlinx.coroutines.CoroutineScope
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import org.tensorflow.lite.Interpreter

internal class CameraSoundMonitor(
    private val context: Context,
    private val onEvent: (SoundEvent) -> Unit,
) : AutoCloseable {
    @Volatile private var settings = SoundSettings()
    @Volatile private var active: Stream? = null

    private val worker = Executors.newSingleThreadExecutor { task ->
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            task.run()
        }, "tomi-sound-model").apply { isDaemon = true }
    }.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + worker)
    private val windows = Channel<CryWindow>(1, BufferOverflow.DROP_OLDEST) { it.samples.fill(0f) }
    private var lastNoise = -60_000L
    private var lastCry = -60_000L

    init {
        scope.launch {
            var classifier: Interpreter? = null
            var unavailable = false
            var completed = 0
            val scores = Array(1) { FloatArray(521) }
            try {
                for (window in windows) {
                    try {
                        if (active !== window.stream || !settings.cry || unavailable) continue
                        if (classifier == null) classifier = openClassifier()
                        val start = SystemClock.elapsedRealtime()
                        for (i in window.samples.indices) {
                            window.samples[i] = ((window.samples[i] - window.mean) * window.gain).coerceIn(-1f, 1f)
                        }
                        classifier.run(window.samples, scores)
                        val elapsed = SystemClock.elapsedRealtime() - start
                        completed++
                        if (completed <= 2 && BuildConfig.DEBUG) {
                            Log.i("TomiCam", "cry_inference_ready=true inference_ms=$elapsed")
                        }
                        if (window.stream.confidence.observe(window.index, scores[0][INFANT_CRY_LABEL])) {
                            publish(window.stream, SoundEvent.POSSIBLE_CRY)
                        }
                    } catch (_: RuntimeException) {
                        unavailable = true
                        if (BuildConfig.DEBUG) Log.i("TomiCam", "cry_inference_ready=false")
                    } catch (_: LinkageError) {
                        unavailable = true
                        if (BuildConfig.DEBUG) Log.i("TomiCam", "cry_inference_ready=false")
                    } catch (_: java.io.IOException) {
                        unavailable = true
                        if (BuildConfig.DEBUG) Log.i("TomiCam", "cry_inference_ready=false")
                    } finally {
                        window.samples.fill(0f)
                    }
                }
            } finally {
                classifier?.close()
            }
        }.invokeOnCompletion { worker.close() }
    }

    val enabled get() = settings.enabled

    fun configure(value: SoundSettings) { settings = value }

    fun begin(): Stream = Stream().also { active = it }

    fun end(stream: Stream) {
        if (active === stream) active = null
        stream.clear()
    }

    @Synchronized
    private fun publish(stream: Stream, event: SoundEvent) {
        if (active !== stream) return
        val now = SystemClock.elapsedRealtime()
        when (event) {
            SoundEvent.NOISE -> {
                if (!settings.noise || now - maxOf(lastNoise, lastCry) < 30_000) return
                lastNoise = now
            }
            SoundEvent.POSSIBLE_CRY -> {
                if (!settings.cry || now - lastCry < 30_000) return
                lastCry = now
            }
            SoundEvent.TEST -> return
        }
        if (BuildConfig.DEBUG) Log.i("TomiCam", "camera_sound_event=${event.name}")
        onEvent(event)
    }

    private fun openClassifier(): Interpreter {
        val asset = context.assets.openFd("yamnet.tflite").use { file ->
            FileInputStream(file.fileDescriptor).channel.use { channel ->
                channel.map(FileChannel.MapMode.READ_ONLY, file.startOffset, file.declaredLength)
            }
        }
        return Interpreter(asset, Interpreter.Options().setNumThreads(1).setUseXNNPACK(true))
    }

    override fun close() {
        active = null
        windows.cancel()
        scope.cancel()
    }

    inner class Stream {
        val confidence = CryConfidence()
        private var noise = SustainedNoise()
        private var sum = 0.0
        private var squares = 0.0
        private var count = 0
        private var soundRate = 0
        private var resample = 0
        private var window = FloatArray(WINDOW_SAMPLES)
        private var windowCount = 0
        private var windowSum = 0.0
        private var windowEnergy = 0.0
        private var index = 0L

        fun accept(samples: ShortArray, sampleRate: Int) {
            if (active !== this) return
            val options = settings
            if (!options.enabled) {
                if (soundRate != 0) clear()
                return
            }
            val rate = sampleRate.takeIf { it in 8_000..48_000 } ?: 8_000
            if (rate != soundRate) {
                clear()
                soundRate = rate
            }
            for (sample in samples) {
                val value = sample / 32768f
                if (options.noise) {
                    sum += value
                    squares += value * value
                    count++
                    if (count == rate / 10) {
                        if (noise.observe(audioDb(sum, squares, count), options.sensitivity))
                            publish(this, SoundEvent.NOISE)
                        sum = 0.0
                        squares = 0.0
                        count = 0
                    }
                }
                if (options.cry) {
                    resample += MODEL_RATE
                    while (resample >= rate) {
                        resample -= rate
                        window[windowCount++] = value
                        windowSum += value
                        windowEnergy += value * value
                        if (windowCount == WINDOW_SAMPLES) {
                            index++
                            // Normalize quiet candidates for the classifier without changing audible volume.
                            val mean = windowSum / WINDOW_SAMPLES
                            val gain = cryInputGain(mean, windowEnergy / WINDOW_SAMPLES)
                            if (gain > 0f) {
                                val candidate = window
                                window = FloatArray(WINDOW_SAMPLES)
                                if (windows.trySend(CryWindow(this, index, candidate, mean.toFloat(), gain)).isFailure)
                                    candidate.fill(0f)
                            } else {
                                window.fill(0f)
                            }
                            windowCount = 0
                            windowSum = 0.0
                            windowEnergy = 0.0
                        }
                    }
                }
            }
        }

        fun clear() {
            noise = SustainedNoise()
            sum = 0.0
            squares = 0.0
            count = 0
            soundRate = 0
            resample = 0
            window.fill(0f)
            windowCount = 0
            windowSum = 0.0
            windowEnergy = 0.0
            // Keep sequence numbers increasing across format changes.
            index += 2
        }
    }

    private data class CryWindow(
        val stream: Stream,
        val index: Long,
        val samples: FloatArray,
        val mean: Float,
        val gain: Float,
    )

    private companion object {
        const val MODEL_RATE = 16_000
        const val WINDOW_SAMPLES = 15_600
        const val INFANT_CRY_LABEL = 20
    }
}
