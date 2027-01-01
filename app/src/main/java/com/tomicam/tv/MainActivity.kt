package com.tomicam.tv

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Bundle
import android.os.SystemClock
import android.net.Uri
import android.provider.Settings as AndroidSettings
import android.media.AudioManager
import android.media.ToneGenerator
import android.util.Log
import android.util.Rational
import android.view.View
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import com.tomicam.tv.camera.Phase
import com.tomicam.tv.ui.TomiApp

class MainActivity : AppCompatActivity() {
    private val model by viewModels<AppModel>()
    private val supportsPip by lazy { packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) }

    private var lastPipZoom: Boolean? = null
    private var lastChimeAt = -10_000L
    private var floating: FloatingCameraWindow? = null
    private var requestingOverlay = false
    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!isInPictureInPictureMode && floating == null) return
            when (intent.action) {
                EXIT_PIP -> closeViewer()
                ZOOM_PIP -> model.change { it.copy(pipZoom = !it.pipZoom) }
                OPEN_FLOATING_CONTROLS -> floating?.showControls()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyLaunch(intent)
        ContextCompat.registerReceiver(this, pipReceiver, IntentFilter().apply {
            addAction(EXIT_PIP)
            addAction(ZOOM_PIP)
            addAction(OPEN_FLOATING_CONTROLS)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
        window.decorView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        hideSystemBars()
        lifecycleScope.launch {
            model.state.collect { state ->
                protectWindow(!state.demonstration)
                if (state.screen == Screen.LIVE) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                if (!state.demonstration && state.screen != Screen.START) applyLocale(state.settings.language)
            }
        }
        lifecycleScope.launch {
            model.state.combine(model.playbackStatus) { state, playback -> state to playback }.collect { (state, playback) ->
                floating?.update(state, playback)
                if (isInPictureInPictureMode && lastPipZoom != state.settings.pipZoom) {
                    lastPipZoom = state.settings.pipZoom
                    runCatching { setPictureInPictureParams(pipParams()) }
                }
            }
        }
        lifecycleScope.launch {
            model.soundCues.collect { presentSound(it) }
        }
        setContent { TomiApp(model, supportsPip, ::requestPip, ::applyLocale, ::closeViewer, ::openShortcutSettings) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyLaunch(intent)
    }

    private fun applyLaunch(intent: Intent) {
        val demo = if (BuildConfig.DEBUG) intent.getStringExtra("tomicam.demo") else null
        if (demo != null) model.demo(demo)
        if (demo == null) model.exitDemo()
        protectWindow(!model.state.value.demonstration)
    }

    private fun protectWindow(secure: Boolean) {
        if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        window.insetsController?.apply {
            systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(android.view.WindowInsets.Type.systemBars())
        }
    }

    override fun onStart() { super.onStart(); model.setForeground(true) }
    override fun onStop() { model.setForeground(false); super.onStop() }

    override fun onResume() {
        super.onResume()
        if (floating != null) dismissFloating()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!requestingOverlay && model.state.value.settings.homePip) enterPip(reportFailure = false)
    }

    private val overlayPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        requestingOverlay = false
        window.decorView.post {
            if (AndroidSettings.canDrawOverlays(this)) requestPip() else enterPip(reportFailure = true)
        }
    }

    private fun requestPip() {
        val custom = model.state.value.settings.customFloating
        if (custom && !AndroidSettings.canDrawOverlays(this)) {
            requestingOverlay = true
            val intent = Intent(AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            if (runCatching { overlayPermission.launch(intent) }.isSuccess) return
            requestingOverlay = false
        }
        enterPip(reportFailure = true)
    }

    private fun openShortcutSettings() {
        runCatching { startActivity(Intent(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS)) }
    }

    private fun enterPip(reportFailure: Boolean) {
        val app = model.state.value
        val status = model.playbackStatus.value
        val activeVideo = app.screen == Screen.LIVE &&
            (if (app.demonstration) app.demoState == Phase.PLAYING else status.phase == Phase.PLAYING)
        if (floating != null || isInPictureInPictureMode || !activeVideo) return
        if (app.settings.customFloating && AndroidSettings.canDrawOverlays(this) && showFloating(app)) {
            if (reportFailure && !moveTaskToBack(true)) dismissFloating() else return
        }
        if (!supportsPip) return
        lastPipZoom = app.settings.pipZoom
        val succeeded = runCatching { enterPictureInPictureMode(pipParams()) }.getOrDefault(false)
        if (succeeded) model.setPip(true, confirmed = false) else if (reportFailure) model.pipRejected()
    }

    private fun pipParams(): PictureInPictureParams {
        val status = model.playbackStatus.value
        val aspect = if (status.width > 0 && status.height > 0)
            Rational(status.width, status.height) else Rational(16, 9)
        val zoom = if (model.state.value.settings.pipZoom) R.string.pip_show_full else R.string.pip_zoom
        val close = remoteAction(EXIT_PIP, R.drawable.ic_exit, R.string.exit_app)
        val actions = listOf(remoteAction(ZOOM_PIP, R.drawable.ic_zoom, zoom), close)
        return PictureInPictureParams.Builder().setAspectRatio(aspect).setActions(actions).apply {
            if (android.os.Build.VERSION.SDK_INT >= 33) setCloseAction(close)
        }.build()
    }

    private fun remoteAction(action: String, iconId: Int, labelId: Int): RemoteAction {
        val label = getString(labelId)
        return RemoteAction(Icon.createWithResource(this, iconId), label, label, command(action))
    }

    private fun command(action: String): PendingIntent = PendingIntent.getBroadcast(this, 0,
        Intent(action).setPackage(packageName), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun showFloating(state: AppState): Boolean {
        val overlayContext = createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        val window = FloatingCameraWindow(overlayContext, this, state.demonstration, { model.setSurface(it, floating = true) },
            ::openFullscreen, ::closeViewer)
        val shown = runCatching { window.show(state.settings.floatingSize) }.onFailure {
            if (BuildConfig.DEBUG) Log.w("TomiCam", "floating_window_rejected", it)
        }.isSuccess
        if (!shown) return false
        floating = window
        model.setCustomWindow(true)
        window.update(model.state.value, model.playbackStatus.value)
        return true
    }

    private fun dismissFloating() {
        val window = floating ?: return
        floating = null
        model.setCustomWindow(false)
        window.dismiss()
    }

    private fun closeViewer() {
        dismissFloating()
        model.closeViewer()
        finishAndRemoveTask()
    }

    private fun openFullscreen() {
        startActivity(Intent(this, MainActivity::class.java).setAction(Intent.ACTION_VIEW))
    }

    override fun onDestroy() {
        dismissFloating()
        unregisterReceiver(pipReceiver)
        super.onDestroy()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        model.setPip(isInPictureInPictureMode)
    }

    private suspend fun presentSound(cue: SoundCue) {
        if ((!isInPictureInPictureMode && floating == null) || !model.state.value.inPip) return
        if (BuildConfig.DEBUG) Log.i("TomiCam", "pip_sound_alert=${cue.event.name}")
        val now = SystemClock.elapsedRealtime()
        if (!cue.chime || now - lastChimeAt < 3_000) return
        lastChimeAt = now
        val player = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 50) }.getOrNull() ?: return
        try {
            val started = player.startTone(ToneGenerator.TONE_PROP_BEEP2, 220)
            if (BuildConfig.DEBUG) Log.i("TomiCam", "sound_chime_started=$started")
            delay(300)
        } finally {
            player.release()
        }
    }

    private fun applyLocale(language: String) {
        val requested = LocaleListCompat.forLanguageTags(language)
        if (androidx.appcompat.app.AppCompatDelegate.getApplicationLocales() != requested)
            androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(requested)
    }

    private companion object {
        const val EXIT_PIP = "com.tomicam.tv.action.EXIT_PIP"
        const val ZOOM_PIP = "com.tomicam.tv.action.ZOOM_PIP"
    }

}
