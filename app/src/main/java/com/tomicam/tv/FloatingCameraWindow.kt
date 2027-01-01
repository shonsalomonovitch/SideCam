package com.tomicam.tv

import android.content.Context
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.PixelFormat
import android.graphics.SurfaceTexture
import android.graphics.drawable.GradientDrawable
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.tomicam.tv.camera.Phase
import com.tomicam.tv.camera.PlaybackStatus
import com.tomicam.tv.core.FloatingSize
import com.tomicam.tv.ui.soundLabel
import kotlin.math.roundToInt

internal class FloatingCameraWindow(
    private val context: Context,
    private val strings: Context,
    private val demonstration: Boolean,
    private val onSurface: (Surface?) -> Unit,
    private val fullscreen: () -> Unit,
    private val close: () -> Unit,
) {
    private val manager = context.getSystemService(WindowManager::class.java)
    private var surface: Surface? = null
    private val video = TextureView(context)
    private val status = label(12f)
    private val alert = label(11f)
    private val outline = View(context)
    private val fullscreenButton = control { hideControls(); fullscreen() }.apply {
        text = strings.getString(R.string.open_fullscreen)
    }
    private val closeButton = control(close).apply { text = strings.getString(R.string.exit_app) }
    private val panel = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setBackgroundColor(0xEE111722.toInt())
        addView(fullscreenButton, LinearLayout.LayoutParams(-1, 0, 1f))
        addView(closeButton, LinearLayout.LayoutParams(-1, 0, 1f))
        visibility = View.GONE
    }
    private val root = object : FrameLayout(context) {
        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode == KeyEvent.KEYCODE_BACK && panel.visibility == View.VISIBLE) {
                if (event.action == KeyEvent.ACTION_UP) hideControls()
                return true
            }
            return super.dispatchKeyEvent(event)
        }
    }
    private val params = WindowManager.LayoutParams(
        0, 0, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.RIGHT
        setFitInsetsTypes(0)
        title = "SideCam floating camera"
        if (!demonstration) flags = flags or WindowManager.LayoutParams.FLAG_SECURE
    }
    private var zoom = false
    private val dismissControls = Runnable { hideControls() }

    init {
        root.setBackgroundColor(0xFF101927.toInt())
        root.setOnClickListener { showControls() }
        root.addView(video, FrameLayout.LayoutParams(-1, -1))
        root.addView(status, badgePosition(Gravity.TOP or Gravity.LEFT))
        root.addView(outline, FrameLayout.LayoutParams(-1, -1))
        root.addView(alert, badgePosition(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        root.addView(panel, FrameLayout.LayoutParams(-1, -1))
        outline.background = GradientDrawable().apply { setStroke(dp(4), 0xFFFF3B4F.toInt()) }
        alert.background = rounded(0xFF9B1629.toInt())
        video.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                surface = Surface(texture).also(onSurface)
                applyZoom()
            }
            override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = applyZoom()
            override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
            override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                releaseSurface()
                return true
            }
        }
    }

    fun show(size: FloatingSize) {
        measure(size, 16, 9)
        manager.addView(root, params)
    }

    fun update(state: AppState, playback: PlaybackStatus) {
        if (measure(state.settings.floatingSize, playback.width, playback.height) && root.isAttachedToWindow)
            manager.updateViewLayout(root, params)
        zoom = state.settings.pipZoom
        applyZoom()
        val live = demonstration || playback.phase == Phase.PLAYING
        val label = when {
            state.listenSeconds > 0 -> strings.getString(R.string.listening_seconds, state.listenSeconds)
            state.listenUnavailable -> strings.getString(R.string.listen_unavailable)
            !live -> strings.getString(R.string.floating_waiting)
            demonstration -> strings.getString(R.string.demo)
            else -> ""
        }
        status.text = label
        status.visibility = if (label.isEmpty()) View.GONE else View.VISIBLE
        val event = state.soundAlert
        val showAlert = live && event != null
        if (event != null) alert.text = strings.getString(soundLabel(event))
        alert.visibility = if (showAlert) View.VISIBLE else View.GONE
        outline.visibility = alert.visibility
    }

    fun showControls() {
        if (!root.isAttachedToWindow) return
        panel.visibility = View.VISIBLE
        if (BuildConfig.DEBUG) Log.i("TomiCam", "floating_controls_opened=true")
        params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        manager.updateViewLayout(root, params)
        fullscreenButton.requestFocus()
        root.removeCallbacks(dismissControls)
        root.postDelayed(dismissControls, 12_000)
    }

    fun dismiss() {
        root.removeCallbacks(dismissControls)
        if (root.isAttachedToWindow) manager.removeViewImmediate(root)
        releaseSurface()
    }

    private fun hideControls() {
        root.removeCallbacks(dismissControls)
        panel.visibility = View.GONE
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        if (root.isAttachedToWindow) manager.updateViewLayout(root, params)
    }

    private fun measure(size: FloatingSize, videoWidth: Int, videoHeight: Int): Boolean {
        val bounds = manager.maximumWindowMetrics.bounds
        val aspect = if (videoWidth > 0 && videoHeight > 0) videoWidth.toFloat() / videoHeight else 16f / 9f
        val width = bounds.width() * size.widthPercent / 100
        val height = (width / aspect).roundToInt().coerceAtMost(bounds.height() / 2)
        val changed = params.width != width || params.height != height
        params.width = width
        params.height = height
        return changed
    }

    private fun applyZoom() {
        val scale = if (zoom) 1.15f else 1f
        video.setTransform(Matrix().apply {
            setScale(scale, scale, video.width / 2f, video.height / 2f)
        })
    }

    private fun releaseSurface() {
        val previous = surface ?: return
        surface = null
        onSurface(null)
        previous.release()
    }

    private fun badgePosition(gravity: Int) = FrameLayout.LayoutParams(-2, -2, gravity).apply {
        setMargins(dp(7), dp(7), dp(7), dp(7))
    }

    private fun label(size: Float) = TextView(context).apply {
        textSize = size
        setTextColor(Color.WHITE)
        setPadding(dp(6), dp(3), dp(6), dp(3))
        background = rounded(0xDC111722.toInt())
    }

    private fun control(onClick: () -> Unit) = label(14f).apply {
        gravity = Gravity.CENTER
        isFocusableInTouchMode = true
        setOnClickListener { onClick() }
        setOnFocusChangeListener { view, focused ->
            view.background = rounded(if (focused) 0xFF2D6179.toInt() else 0xFF111722.toInt())
        }
    }

    private fun rounded(color: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(5).toFloat()
    }

    private fun dp(value: Int) = (value * context.resources.displayMetrics.density).roundToInt()
}
