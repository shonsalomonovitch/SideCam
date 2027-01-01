package com.tomicam.tv

import android.app.Application
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tomicam.tv.camera.Account
import com.tomicam.tv.camera.Camera
import com.tomicam.tv.camera.CameraFailure
import com.tomicam.tv.camera.Direction
import com.tomicam.tv.camera.LoginResult
import com.tomicam.tv.camera.Phase
import com.tomicam.tv.camera.Playback
import com.tomicam.tv.camera.PlaybackStatus
import com.tomicam.tv.camera.Problem
import com.tomicam.tv.camera.SoundEvent
import com.tomicam.tv.camera.XiaomiProvider
import com.tomicam.tv.core.SessionStore
import com.tomicam.tv.core.Settings
import com.tomicam.tv.core.ViewerPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { START, WELCOME, LOGIN, LIBRARY, LIVE, SETTINGS, DIAGNOSTICS, LEGAL }
enum class AccountPhase { IDLE, AUTHENTICATING, DISCOVERING }

data class SoundCue(val event: SoundEvent, val chime: Boolean)

data class AppState(
    val screen: Screen = Screen.START,
    val accountLabel: String? = null,
    val region: String = "",
    val cameras: List<Camera> = emptyList(),
    val selected: Camera? = null,
    val problem: Problem? = null,
    val challenge: LoginResult? = null,
    val accountPhase: AccountPhase = AccountPhase.IDLE,
    val settings: Settings = Settings(),
    val muted: Boolean = true,
    val soundAlert: SoundEvent? = null,
    val soundTestArmed: Boolean = false,
    val inPip: Boolean = false,
    val inCustomWindow: Boolean = false,
    val listenSeconds: Int = 0,
    val listenUnavailable: Boolean = false,
    val pipRejected: Boolean = false,
    val demonstration: Boolean = false,
    val demoState: Phase = Phase.PLAYING,
    val demoMovement: Boolean = false,
    val lastStream: PlaybackStatus = PlaybackStatus(),
    val testedFrames: Map<String, Long> = emptyMap(),
)

class AppModel(app: Application) : AndroidViewModel(app) {
    private val provider = XiaomiProvider(app)
    private val sessions = SessionStore(app)
    private val preferences = ViewerPreferences(app)
    private val playback = Playback(provider, app)
    val playbackStatus = playback.status
    private val mutableSoundCues = MutableSharedFlow<SoundCue>(extraBufferCapacity = 2)
    val soundCues = mutableSoundCues.asSharedFlow()
    private var alertTimer: Job? = null
    private var listening: Job? = null
    private val mutableState = MutableStateFlow(AppState())
    val state = mutableState.asStateFlow()
    private val current get() = mutableState.value
    private var account: Account? = null
    private var foreground = false
    private var pipConfirmed = false
    private var surface: Surface? = null
    private var floatingSurface: Surface? = null
    private val audioManager = app.getSystemService(AudioManager::class.java)
    private var focusRequested = false
    private var hasAudioFocus = false
    private val audioFocus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        .setWillPauseWhenDucked(true)
        .setOnAudioFocusChangeListener { change ->
            hasAudioFocus = change == AudioManager.AUDIOFOCUS_GAIN
            applyAudioGate()
        }.build()
    private var settingsFrom = Screen.LIBRARY

    init {
        viewModelScope.launch {
            val settings = preferences.settings.first()
            update { if (it.demonstration) it else it.copy(settings = settings, muted = settings.initialMute) }
            if (current.demonstration) return@launch
            playback.setSoundSettings(settings.soundAlerts)
            try {
                val saved = withContext(Dispatchers.IO) { sessions.load() }
                if (current.demonstration) return@launch
                if (saved == null) page(Screen.WELCOME) else {
                    account = saved
                    update { it.copy(accountLabel = saved.maskedId, region = saved.region, screen = Screen.LIBRARY) }
                    discover(restore = true, autoOpen = true)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                page(Screen.WELCOME, Problem.STORAGE)
            }
        }
        viewModelScope.launch {
            playback.sound.collect { event ->
                showSound(if (current.demonstration) SoundEvent.TEST else event)
            }
        }
        viewModelScope.launch {
            playbackStatus.collect { status ->
                if (status.phase != Phase.PLAYING && current.listenSeconds > 0 && !current.demonstration) stopListening()
                runSoundTestIfReady(status)
                val camera = current.selected
                if (camera != null && status.phase == Phase.PLAYING && status.lastFrame > 0) {
                    update { it.copy(lastStream = status, testedFrames = it.testedFrames + (camera.id to status.lastFrame)) }
                }
            }
        }
    }

    fun loginScreen() { page(Screen.LOGIN) }

    fun authenticate(user: String, password: String, region: String) {
        if (current.demonstration || current.accountPhase != AccountPhase.IDLE || user.isBlank() || password.isEmpty()) return
        authenticating { provider.login(user.trim(), password, region) }
    }

    fun answerChallenge(text: String) {
        if (current.demonstration || current.accountPhase != AccountPhase.IDLE || text.isBlank()) return
        val captcha = current.challenge is LoginResult.Captcha
        authenticating { provider.answer(captcha, text.trim()) }
    }

    private fun authenticating(action: () -> LoginResult) {
        update { it.copy(accountPhase = AccountPhase.AUTHENTICATING, problem = null) }
        viewModelScope.launch {
            try {
                when (val result = withContext(Dispatchers.IO) { action() }) {
                    is LoginResult.Connected -> {
                        val connected = result.account
                        try {
                            withContext(Dispatchers.IO) { sessions.save(connected) }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            withContext(Dispatchers.IO) { provider.forget(connected) }
                            throw CameraFailure(Problem.STORAGE)
                        }
                        account = connected
                        update { it.copy(accountLabel = connected.maskedId, region = connected.region,
                            challenge = null, accountPhase = AccountPhase.IDLE, screen = Screen.LIBRARY) }
                        discover()
                    }
                    else -> update { it.copy(challenge = result, accountPhase = AccountPhase.IDLE) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                val problem = (error as? CameraFailure)?.problem ?: Problem.LOGIN
                update { it.copy(problem = problem, accountPhase = AccountPhase.IDLE) }
                if (current.challenge == null) withContext(Dispatchers.IO) { runCatching { provider.cancelLogin() } }
            }
        }
    }

    fun discover(restore: Boolean = false, autoOpen: Boolean = false) {
        val saved = account ?: return
        if (current.accountPhase != AccountPhase.IDLE) return
        update { it.copy(accountPhase = AccountPhase.DISCOVERING, problem = null) }
        viewModelScope.launch {
            try {
                val (connected, cameras) = withContext(Dispatchers.IO) {
                    val refreshed = if (restore) provider.restore(saved) else saved
                    if (refreshed.id != saved.id || refreshed.token != saved.token) sessions.save(refreshed)
                    refreshed to provider.cameras(refreshed)
                }
                account = connected
                if (BuildConfig.DEBUG) {
                    val models = cameras.map { it.model }.filter { it.matches(Regex("[a-z0-9.]{1,60}")) }.distinct()
                    Log.i("TomiCam", "discovered=${cameras.size} models=${models.joinToString(",")}")
                }
                update { it.copy(cameras = cameras, accountPhase = AccountPhase.IDLE,
                    accountLabel = connected.maskedId, region = connected.region,
                    problem = if (cameras.isEmpty()) Problem.REGION else null) }
                if (autoOpen && current.settings.autoOpen) {
                    cameras.firstOrNull { it.id == current.settings.favorite }?.let(::open)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                update { it.copy(accountPhase = AccountPhase.IDLE,
                    problem = (error as? CameraFailure)?.problem ?: Problem.UNAVAILABLE) }
            }
        }
    }

    fun chooseRegion(region: String) {
        val previous = account ?: return
        if (current.accountPhase != AccountPhase.IDLE || previous.region == region) return
        val next = Account(previous.id, previous.token, region)
        update { it.copy(accountPhase = AccountPhase.DISCOVERING, problem = null) }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    provider.setRegion(previous, region)
                    try {
                        sessions.save(next)
                    } catch (error: Exception) {
                        runCatching { provider.setRegion(previous, previous.region) }
                        throw error
                    }
                }
                account = next
                update { it.copy(region = region, cameras = emptyList(), accountPhase = AccountPhase.IDLE) }
                discover()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                update { it.copy(accountPhase = AccountPhase.IDLE,
                    problem = (error as? CameraFailure)?.problem ?: Problem.STORAGE) }
            }
        }
    }

    fun signOut() {
        if (current.accountPhase != AccountPhase.IDLE) return
        update { it.copy(accountPhase = AccountPhase.AUTHENTICATING) }
        playback.stop()
        viewModelScope.launch {
            try {
                val previous = account
                withContext(Dispatchers.IO) {
                    sessions.clear()
                    if (previous != null) provider.forget(previous)
                    provider.cancelLogin()
                    preferences.change { it.copy(favorite = "") }
                }
                account = null
                update { AppState(screen = Screen.WELCOME, settings = it.settings.copy(favorite = "")) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                update { it.copy(accountPhase = AccountPhase.IDLE, problem = Problem.STORAGE) }
            }
        }
    }

    fun open(camera: Camera) {
        playback.stop()
        update { it.copy(screen = Screen.LIVE, selected = camera, problem = null, pipRejected = false,
            muted = it.settings.initialMute) }
        refreshAudio()
        connect()
    }

    fun setSurface(value: Surface?, floating: Boolean = false) {
        val previous = if (floating) floatingSurface else surface
        if (previous === value) return
        if (floating) floatingSurface = value else surface = value
        if (floating != current.inCustomWindow) return
        playback.stop()
        connect()
    }

    fun setCustomWindow(value: Boolean) {
        if (current.inCustomWindow == value) return
        playback.stop()
        update { it.copy(inCustomWindow = value) }
        setPip(value)
        connect()
    }

    fun setForeground(value: Boolean) {
        if (foreground == value) return
        foreground = value
        if (foreground || current.inPip) connect() else playback.stop()
        refreshAudio()
    }

    fun setPip(value: Boolean, confirmed: Boolean = true) {
        if (confirmed) pipConfirmed = value
        if (!value) {
            alertTimer?.cancel()
            stopListening()
        }
        if (current.inPip != value) {
            update { it.copy(inPip = value, pipRejected = false, soundAlert = null) }
            refreshAudio()
            if (!foreground && !value) playback.stop()
        }
        runSoundTestIfReady(playbackStatus.value)
    }

    fun pipRejected() { update { it.copy(pipRejected = true) } }

    private fun connect() {
        val target = (if (current.inCustomWindow) floatingSurface else surface) ?: return
        val saved = account ?: return
        val camera = current.selected ?: return
        if (current.screen == Screen.LIVE && !camera.synthetic && (foreground || current.inPip) && target.isValid &&
            playbackStatus.value.phase == Phase.IDLE) {
            playback.start(saved, camera, current.settings.quality, target)
        }
    }

    fun retry() {
        if (current.demonstration) {
            update { it.copy(demoState = Phase.PLAYING) }
        } else if (current.screen == Screen.LIVE) {
            playback.stop()
            connect()
        } else discover(restore = true)
    }

    fun move(direction: Direction) {
        val camera = current.selected ?: return
        val status = playbackStatus.value
        if (provider.capabilities(camera, status.audioCodec != null, status.phase == Phase.PLAYING).movement)
            playback.move(direction)
    }

    fun mute() {
        val next = !current.muted
        update { it.copy(muted = next) }
        refreshAudio()
        if (current.settings.rememberMute) change { it.copy(lastMuted = next) }
    }

    private fun refreshAudio() {
        if (wantsAudio() && !focusRequested) {
            hasAudioFocus = audioManager.requestAudioFocus(audioFocus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            focusRequested = hasAudioFocus
        } else if (!wantsAudio() && focusRequested) {
            audioManager.abandonAudioFocusRequest(audioFocus)
            focusRequested = false
            hasAudioFocus = false
        }
        applyAudioGate()
    }

    private fun wantsAudio(): Boolean = current.screen == Screen.LIVE && !current.demonstration &&
        ((current.inPip && current.listenSeconds > 0) ||
            (!current.muted && (foreground || current.inPip) && (!current.inPip || current.settings.pipAudio)))

    private fun startListening() {
        if (current.listenSeconds > 0) return
        listening?.cancel()
        val status = playbackStatus.value
        if (!current.demonstration && (status.phase != Phase.PLAYING || status.audioCodec == null)) {
            showListenUnavailable()
            return
        }
        val deadline = SystemClock.elapsedRealtime() + 15_000
        update { it.copy(listenSeconds = 15, listenUnavailable = false) }
        refreshAudio()
        if (!current.demonstration && !hasAudioFocus) {
            stopListening()
            showListenUnavailable()
            return
        }
        if (BuildConfig.DEBUG) Log.i("TomiCam", "listen_started=true duration_s=15")
        listening = viewModelScope.launch {
            for (second in 14 downTo 1) {
                delay((deadline - second * 1_000 - SystemClock.elapsedRealtime()).coerceAtLeast(0))
                update { it.copy(listenSeconds = second) }
            }
            delay((deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0))
            stopListening()
        }
    }

    private fun showListenUnavailable() {
        update { it.copy(listenUnavailable = true) }
        listening = viewModelScope.launch {
            delay(3_000)
            update { it.copy(listenUnavailable = false) }
        }
    }

    private fun stopListening() {
        listening?.cancel()
        listening = null
        if (current.listenSeconds > 0 && BuildConfig.DEBUG) Log.i("TomiCam", "listen_stopped=true")
        update { it.copy(listenSeconds = 0, listenUnavailable = false) }
        refreshAudio()
    }

    private fun applyAudioGate() { playback.mute(!wantsAudio() || !hasAudioFocus) }

    fun change(change: (Settings) -> Settings) {
        val previous = current.settings
        val next = change(previous)
        update { it.copy(settings = next) }
        playback.setSoundSettings(next.soundAlerts)
        refreshAudio()
        if (next.quality != previous.quality && current.screen == Screen.LIVE) retry()
        if (!current.demonstration) viewModelScope.launch {
            try {
                preferences.change(change)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                update { it.copy(problem = Problem.STORAGE) }
            }
        }
    }

    fun favorite(camera: Camera) = change { it.copy(favorite = if (it.favorite == camera.id) "" else camera.id) }

    fun testSoundAlert() = update { it.copy(soundTestArmed = !it.soundTestArmed) }

    private fun runSoundTestIfReady(status: PlaybackStatus) {
        if (!pipConfirmed || !current.inPip || current.screen != Screen.LIVE || !current.soundTestArmed) return
        val playing = if (current.demonstration) current.demoState == Phase.PLAYING else status.phase == Phase.PLAYING
        if (!playing) return
        update { it.copy(soundTestArmed = false) }
        showSound(SoundEvent.TEST)
    }

    private fun showSound(event: SoundEvent) {
        if (!pipConfirmed || !current.inPip || current.screen != Screen.LIVE) return
        alertTimer?.cancel()
        update { it.copy(soundAlert = event) }
        if (current.settings.listenOnAlert) startListening()
        mutableSoundCues.tryEmit(SoundCue(event, current.settings.soundAlerts.playChime))
        alertTimer = viewModelScope.launch {
            delay(8_000)
            update { it.copy(soundAlert = null) }
        }
    }

    fun closeViewer() {
        foreground = false
        pipConfirmed = false
        stopListening()
        alertTimer?.cancel()
        surface = null
        floatingSurface = null
        playback.stop()
        update { it.copy(screen = Screen.LIBRARY, inPip = false, inCustomWindow = false, muted = true,
            soundAlert = null, soundTestArmed = false) }
        refreshAudio()
    }

    fun settings() {
        settingsFrom = current.screen
        page(Screen.SETTINGS)
    }

    fun diagnostics() = page(Screen.DIAGNOSTICS)
    fun legal() = page(Screen.LEGAL)

    fun library() = page(Screen.LIBRARY)

    fun back(): Boolean {
        if (current.accountPhase == AccountPhase.AUTHENTICATING) return true
        when (current.screen) {
            Screen.LOGIN -> {
                update { it.copy(challenge = null) }
                page(Screen.WELCOME)
                viewModelScope.launch(Dispatchers.IO) { runCatching { provider.cancelLogin() } }
            }
            Screen.LIVE -> page(Screen.LIBRARY)
            Screen.SETTINGS -> if (settingsFrom == Screen.LIVE && current.selected != null) {
                page(Screen.LIVE)
                connect()
            } else page(settingsFrom)
            Screen.DIAGNOSTICS, Screen.LEGAL -> page(Screen.SETTINGS)
            else -> return false
        }
        return true
    }

    fun demo(target: String) {
        if (!BuildConfig.DEBUG || account != null) return
        val defaults = Settings()
        val demo = Camera("sample", "Moonlight Studio", "Synthetic", "", synthetic = true)
        val screen = when (target) {
            "login" -> Screen.LOGIN
            "library" -> Screen.LIBRARY
            "settings" -> Screen.SETTINGS
            "welcome" -> Screen.WELCOME
            else -> Screen.LIVE
        }
        update {
            AppState(screen = screen, demonstration = true, selected = demo, cameras = listOf(demo),
                settings = defaults.copy(favorite = demo.id, night = target == "night"),
                demoMovement = target == "movement",
                demoState = when (target) {
                    "offline" -> Phase.OFFLINE
                    "reconnect" -> Phase.RECONNECTING
                    else -> Phase.PLAYING
                })
        }
        if (target == "sound-alert") viewModelScope.launch {
            delay(5_000)
            if (current.demonstration && current.screen == Screen.LIVE) playback.testSyntheticSound()
        }
    }

    fun exitDemo() {
        if (current.demonstration) update { AppState(screen = Screen.WELCOME, settings = it.settings) }
    }

    private fun page(screen: Screen, problem: Problem? = null) {
        if (screen != Screen.LIVE) playback.stop()
        update { it.copy(screen = screen, problem = problem, pipRejected = false,
            soundAlert = if (screen == Screen.LIVE) it.soundAlert else null) }
        refreshAudio()
    }

    private fun update(change: (AppState) -> AppState) = mutableState.update(change)

    override fun onCleared() {
        if (focusRequested) audioManager.abandonAudioFocusRequest(audioFocus)
        playback.close()
        super.onCleared()
    }
}
