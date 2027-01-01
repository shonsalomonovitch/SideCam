package com.tomicam.tv.camera

import android.content.Context
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import com.tomicam.tv.BuildConfig
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class Phase { IDLE, CONNECTING, BUFFERING, PLAYING, RECONNECTING, OFFLINE, ERROR }

data class PlaybackStatus(
    val phase: Phase = Phase.IDLE,
    val problem: Problem? = null,
    val protocol: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    val codec: VideoCodec? = null,
    val audioCodec: Int? = null,
    val audioRate: Int = 0,
    val decoder: String? = null,
    val quality: Quality? = null,
    val lastFrame: Long = 0,
    val firstFrameMs: Long? = null,
    val hardware: Boolean = false,
    val movementFailed: Boolean = false,
)

object PlaybackRules {
    const val startupTimeoutMs = 14_000L
    const val staleTimeoutMs = 4_000L
    const val maxRetries = 5

    fun expired(now: Long, openedAt: Long, lastRendered: Long): Boolean =
        if (lastRendered == 0L) now - openedAt >= startupTimeoutMs else now - lastRendered >= staleTimeoutMs

    fun retryDelay(attempt: Int): Long = 1_000L shl (attempt - 1).coerceIn(0, 4)
}

class Playback(private val provider: CameraProvider, context: Context) : AutoCloseable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val mutableStatus = MutableStateFlow(PlaybackStatus())
    val status = mutableStatus.asStateFlow()
    private val mutableSound = MutableSharedFlow<SoundEvent>(extraBufferCapacity = 2)
    val sound = mutableSound.asSharedFlow()
    private val soundMonitor = CameraSoundMonitor(context.applicationContext) { mutableSound.tryEmit(it) }

    @Volatile private var audible = false
    @Volatile private var active: Run? = null
    private var job: Job? = null

    fun mute(value: Boolean) { audible = !value }
    fun setSoundSettings(options: SoundSettings) { soundMonitor.configure(options) }

    suspend fun testSyntheticSound() {
        if (!BuildConfig.DEBUG) return
        val analyzer = soundMonitor.begin()
        try {
            val burst = ShortArray(1600) { index -> if (index % 16 < 8) 2400 else -2400 }
            repeat(25) {
                analyzer.accept(burst, 16_000)
                delay(100)
            }
        } finally {
            soundMonitor.end(analyzer)
        }
    }

    fun start(account: Account, camera: Camera, quality: Quality, surface: Surface) {
        stop()
        val run = Run()
        active = run
        mutableStatus.value = PlaybackStatus(phase = Phase.CONNECTING)
        job = scope.launch {
            lock.withLock {
                ensureActive()
                var attempts = 0
                var profile = quality
                while (isActive) {
                    publish(run) { it.copy(phase = Phase.CONNECTING, problem = null, quality = profile) }
                    val failures = attempt(run, account, camera, profile, surface)
                    ensureActive()
                    if (BuildConfig.DEBUG) Log.i("TomiCam", "stream_end=${failures.problem} rendered=${failures.played}")
                    if (failures.played) attempts = 0
                    if (failures.problem == Problem.CODEC && profile.afterDecoderFailure() != null) {
                        profile = checkNotNull(profile.afterDecoderFailure())
                    } else if (!failures.retryable || attempts >= PlaybackRules.maxRetries) {
                        val offline = failures.problem in setOf(Problem.NO_NETWORK, Problem.OFFLINE, Problem.TIMEOUT)
                        publish(run) { it.copy(phase = if (offline) Phase.OFFLINE else Phase.ERROR,
                            problem = failures.problem) }
                        return@withLock
                    }
                    attempts++
                    publish(run) { it.copy(phase = Phase.RECONNECTING, problem = failures.problem) }
                    delay(PlaybackRules.retryDelay(attempts))
                }
            }
        }
    }

    fun stop() {
        val previous = active
        active = null
        job?.cancel()
        job = null
        // Closing the decoder owner cancels the playback scope. The native session
        // still needs to be closed to unblock any read in progress.
        previous?.session?.let { session -> scope.launch(NonCancellable) { runCatching { session.close() } } }
        mutableStatus.value = PlaybackStatus()
    }

    fun move(direction: Direction) {
        val run = active ?: return
        val session = run.session ?: return
        val now = SystemClock.elapsedRealtime()
        val previous = run.lastCommand.get()
        if (now - previous < 320 || !run.lastCommand.compareAndSet(previous, now)) return
        scope.launch {
            if (active !== run || run.session !== session) return@launch
            val sent = runCatching { session.move(direction) }.getOrDefault(false)
            publish(run) { it.copy(movementFailed = !sent) }
            if (BuildConfig.DEBUG) Log.i("TomiCam", "ptz_direction=${direction.code} transport_write=$sent")
        }
    }

    private suspend fun attempt(
        run: Run, account: Account, camera: Camera, quality: Quality, surface: Surface,
    ): Failure {
        val started = SystemClock.elapsedRealtime()
        var session: CameraSession? = null
        val lastRendered = AtomicLong(0)
        var decoder: HardwareDecoder? = null
        var audio: AudioOut? = null
        val decodeFailed = AtomicBoolean(false)
        val timedOut = AtomicBoolean(false)
        val decoderStarted = AtomicBoolean(false)
        val frameCount = AtomicLong(0)
        var soundStream: CameraSoundMonitor.Stream? = null
        return try {
            val stream = provider.open(account, camera, quality)
            session = stream
            run.session = stream
            coroutineScope {
                ensureActive()
                val analyzer = soundMonitor.begin()
                soundStream = analyzer
                publish(run) { it.copy(phase = Phase.BUFFERING, protocol = stream.protocol,
                    audioCodec = null, audioRate = 0, firstFrameMs = null, movementFailed = false) }
                val openedAt = SystemClock.elapsedRealtime()
                val watch = launch {
                    while (isActive) {
                        delay(400)
                        if (decodeFailed.get()) {
                            stream.close()
                            break
                        }
                        val rendered = lastRendered.get()
                        if (PlaybackRules.expired(SystemClock.elapsedRealtime(), openedAt, rendered)) {
                            timedOut.set(true)
                            val reason = if (rendered == 0L) Problem.TIMEOUT else Problem.INTERRUPTED
                            publish(run) { it.copy(phase = Phase.RECONNECTING, problem = reason) }
                            stream.close()
                            break
                        }
                    }
                }
                try {
                    var videoCodec: VideoCodec? = null
                    var audioFormat: Pair<Int, Int>? = null
                    var needsKeyframe = true
                    while (isActive && !timedOut.get() && !decodeFailed.get()) {
                        if (!audible && audio != null) {
                            audio?.close()
                            audio = null
                        }
                        when (val packet = stream.read()) {
                            is Packet.Video -> {
                                if (decoder == null || videoCodec != packet.codec) {
                                    if (!packet.key) continue
                                    decoder?.close()
                                    videoCodec = packet.codec
                                    decoder = HardwareDecoder(surface, packet.codec, quality == Quality.STANDARD,
                                        onSize = { width, height, name ->
                                            publish(run) { it.copy(width = width, height = height, codec = packet.codec,
                                                decoder = name, hardware = !name.startsWith("c2.android") &&
                                                    !name.startsWith("OMX.google")) }
                                            if (BuildConfig.DEBUG) Log.i("TomiCam", "decoder=$name codec=${packet.codec} size=${width}x$height")
                                        },
                                        onRendered = {
                                            if (!timedOut.get() && !decodeFailed.get()) {
                                                val now = SystemClock.elapsedRealtime()
                                                val first = lastRendered.getAndSet(now) == 0L
                                                val rendered = frameCount.incrementAndGet()
                                                if (BuildConfig.DEBUG && rendered % 1200L == 0L)
                                                    Log.i("TomiCam", "rendered_frames=$rendered uptime_ms=${now - started}")
                                                if (first) {
                                                    publish(run) { it.copy(phase = Phase.PLAYING, lastFrame = System.currentTimeMillis(),
                                                        problem = null, firstFrameMs = now - started) }
                                                    if (BuildConfig.DEBUG) Log.i("TomiCam", "first_frame_ms=${now - started}")
                                                } else if (now - run.lastUiPulse.get() > 1500) {
                                                    run.lastUiPulse.set(now)
                                                    publish(run) { it.copy(lastFrame = System.currentTimeMillis()) }
                                                }
                                            }
                                        },
                                        onFailure = { decodeFailed.set(true) },
                                    )
                                    decoderStarted.set(true)
                                    needsKeyframe = true
                                }
                                if (!needsKeyframe || packet.key) {
                                    needsKeyframe = try {
                                        !checkNotNull(decoder).offer(packet)
                                    } catch (_: RuntimeException) {
                                        throw CameraFailure(Problem.CODEC)
                                    }
                                }
                            }
                            is Packet.Audio -> {
                                if (audioFormat?.first != packet.codec || audioFormat?.second != packet.sampleRate) {
                                    audio?.close()
                                    audio = null
                                    audioFormat = packet.codec to packet.sampleRate
                                    if (packet.codec in 3..6) {
                                        publish(run) { it.copy(audioCodec = packet.codec, audioRate = packet.sampleRate) }
                                        if (BuildConfig.DEBUG) Log.i("TomiCam", "audio_codec=${packet.codec} audio_rate=${packet.sampleRate}")
                                    }
                                }
                                val analyze = soundMonitor.enabled && !timedOut.get() && lastRendered.get() != 0L
                                val decoded = if (audible || analyze) CameraPcm.decode(packet.codec, packet.bytes) else null
                                if (analyze && decoded != null) analyzer.accept(decoded, packet.sampleRate)
                                if (audible) {
                                    if (audio == null) audio = AudioOut.create(packet.codec, packet.sampleRate)
                                    audio?.push(packet.bytes, decoded)
                                } else decoded?.fill(0)

                            }
                            null -> Unit
                        }
                    }
                    Failure(Problem.INTERRUPTED, true, lastRendered.get() != 0L)
                } finally {
                    watch.cancel()
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: CameraFailure) {
            Failure(failure.problem, failure.retryable, lastRendered.get() != 0L)
        } catch (_: RuntimeException) {
            Failure(if (decodeFailed.get()) Problem.CODEC else Problem.INTERRUPTED, !decodeFailed.get(), lastRendered.get() != 0L)
        } catch (_: Exception) {
            val reason = when {
                decodeFailed.get() -> Problem.CODEC
                timedOut.get() && lastRendered.get() == 0L -> if (decoderStarted.get()) Problem.CODEC else Problem.TIMEOUT
                else -> Problem.INTERRUPTED
            }
            Failure(reason, reason != Problem.CODEC, lastRendered.get() != 0L)
        } finally {
            run.session = null
            soundStream?.let(soundMonitor::end)
            runCatching { session?.close() }
            runCatching { decoder?.close() }
            runCatching { audio?.close() }
        }
    }

    private fun publish(run: Run, update: (PlaybackStatus) -> PlaybackStatus) {
        mutableStatus.update { if (active === run) update(it) else it }
    }

    override fun close() { stop(); soundMonitor.close(); scope.cancel() }

    private class Run {
        @Volatile var session: CameraSession? = null
        val lastCommand = AtomicLong()
        val lastUiPulse = AtomicLong()
    }

    private data class Failure(val problem: Problem, val retryable: Boolean, val played: Boolean)
}
