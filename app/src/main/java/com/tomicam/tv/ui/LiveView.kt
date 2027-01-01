package com.tomicam.tv.ui

import android.view.KeyEvent as NativeKey
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.viewinterop.AndroidView
import com.tomicam.tv.AppModel
import com.tomicam.tv.AppState
import com.tomicam.tv.R
import com.tomicam.tv.camera.*
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.delay

@Composable
fun LiveView(model: AppModel, state: AppState, status: PlaybackStatus, pipAvailable: Boolean, pip: () -> Unit, exit: () -> Unit) {
    val camera = state.selected ?: return
    val nightMode = Night.current
    val phase = if (state.demonstration) state.demoState else status.phase
    val live = phase == Phase.PLAYING
    val caps = CameraSupport.capabilities(camera, status.audioCodec != null, live)
    val baseFocus = remember { FocusRequester() }
    val dockFocus = remember { FocusRequester() }
    val moveDockFocus = remember { FocusRequester() }
    val movePanelFocus = remember { FocusRequester() }
    val errorFocus = remember { FocusRequester() }
    var show by remember(camera.id) { mutableStateOf(true) }
    val canMove = caps.movement || camera.synthetic && state.demoMovement
    var movement by remember(camera.id) { mutableStateOf(state.demoMovement) }
    var restoreMovementFocus by remember(camera.id) { mutableStateOf(false) }
    var pressedDirection by remember(camera.id) { mutableStateOf<Direction?>(null) }
    var movementPulse by remember(camera.id) { mutableIntStateOf(0) }


    var lastActivity by remember(camera.id) { mutableIntStateOf(0) }
    var zoom by remember(camera.id) { mutableIntStateOf(1) }
    var swallowOk by remember { mutableStateOf(false) }
    var skipFirstOk by remember { mutableStateOf(false) }
    var focusedLabel by remember { mutableStateOf("") }
    fun endMovement() {
        movement = false
        show = true
        restoreMovementFocus = true
        lastActivity++
    }
    val problem = status.problem ?: when (phase) {
        Phase.OFFLINE -> Problem.OFFLINE
        Phase.ERROR -> Problem.UNAVAILABLE
        else -> null
    }
    val hasErrorAction = phase in setOf(Phase.OFFLINE, Phase.ERROR, Phase.RECONNECTING)

    BackHandler {
        when {
            movement -> endMovement()
            show && live -> { show = false; lastActivity++ }
            else -> model.back()
        }
    }
    LaunchedEffect(show, lastActivity, live, movement, state.settings.overlaySeconds) {
        if (show && !movement && live) {
            delay(state.settings.overlaySeconds * 1000L)
            show = false
        }
    }
    LaunchedEffect(canMove, state.inPip) {
        if (!canMove || state.inPip) movement = false
    }
    LaunchedEffect(movementPulse) {
        if (pressedDirection != null) {
            delay(210)
            pressedDirection = null
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).onPreviewKeyEvent { event ->
        val key = event.nativeKeyEvent
        val ok = key.keyCode in listOf(NativeKey.KEYCODE_DPAD_CENTER, NativeKey.KEYCODE_ENTER, NativeKey.KEYCODE_NUMPAD_ENTER)
        if (ok && swallowOk && key.action == NativeKey.ACTION_UP) {
            swallowOk = false
            skipFirstOk = false
            return@onPreviewKeyEvent true
        }
        if (state.inPip) return@onPreviewKeyEvent false
        val direction = Direction.fromDpadKey(key.keyCode)
        if (movement && direction != null) {
            if (key.action == NativeKey.ACTION_DOWN && key.repeatCount == 0) {
                pressedDirection = direction
                movementPulse++
                model.move(direction)
            }
            return@onPreviewKeyEvent true
        }
        if (key.action != NativeKey.ACTION_DOWN) return@onPreviewKeyEvent false
        if (live && show && !movement && ok && key.isLongPress && !skipFirstOk) {
            swallowOk = true
            model.settings()
            return@onPreviewKeyEvent true
        }
        if (!hasErrorAction && (direction != null || ok)) {
            lastActivity++
            if (!show) {
                show = true
                if (ok) { swallowOk = true; skipFirstOk = true }
                return@onPreviewKeyEvent true
            }
        }
        false
    }) {
        val aspect = if (status.width > 0 && status.height > 0) status.width.toFloat() / status.height else 16f / 9f
        val fit = min(maxWidth.value / aspect, maxHeight.value)
        val cover = max(maxWidth.value / aspect, maxHeight.value)
        val videoScale = when {
            state.inPip && state.settings.pipZoom -> 1.15f
            state.inPip -> 1f
            else -> 1f + (zoom - 1) * .35f
        }
        val height = (if (state.settings.fill && !state.inPip) cover else fit) * videoScale
        val videoModifier = Modifier.align(Alignment.Center).requiredSize((height * aspect).dp, height.dp)
        if (camera.synthetic) {
            DemoScene(videoModifier)
        } else {
            CameraSurface(videoModifier, model)
        }

        if (camera.synthetic && state.inPip) {
            Copy(stringResource(R.string.demo), 9, Accent, FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 4.dp)
                    .background(Background, RoundedCornerShape(6.dp)).padding(horizontal = 5.dp, vertical = 2.dp))
        }
        val soundAlert = state.soundAlert
        if (state.inPip && live && soundAlert != null) {
            Box(Modifier.fillMaxSize().padding(1.dp)
                .border(4.dp, Color(0xFFFF3B4F), RoundedCornerShape(9.dp)))
            Copy(stringResource(soundLabel(soundAlert)), 10, White, FontWeight.Bold,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp, start = 6.dp, end = 6.dp)
                    .background(Color(0xFF9B1629), RoundedCornerShape(7.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp))
        }
        if (state.inPip && (state.listenSeconds > 0 || state.listenUnavailable)) {
            val label = if (state.listenSeconds > 0) stringResource(R.string.listening_seconds, state.listenSeconds)
                else stringResource(R.string.listen_unavailable)
            Copy(label, 10, White, FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopStart).padding(7.dp)
                    .background(Background, RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp))
        }
        if (!state.inPip) {
            Box(Modifier.align(Alignment.Center).size(1.dp).focusRequester(baseFocus)
                .clickable { show = true; lastActivity++ })
            if (state.demonstration) {
                Copy(stringResource(R.string.demo), 11, Accent, FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 20.dp)
                        .background(Background, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 4.dp))
            }
            AnimatedVisibility(show || !live, modifier = Modifier.align(Alignment.TopCenter),
                enter = fadeIn(), exit = fadeOut()) {
                Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Background.copy(alpha = if (nightMode) .98f else .90f), Color.Transparent)))
                    .padding(start = 37.dp, end = 37.dp, top = 25.dp, bottom = 21.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Copy(if (camera.synthetic) stringResource(R.string.demo_camera) else camera.name, 23,
                        if (nightMode) Color(0xFFC9D0DC) else White, FontWeight.SemiBold)
                    if (live && !camera.synthetic) {
                        Row(Modifier.background(Background.copy(alpha = .88f), RoundedCornerShape(9.dp))
                            .padding(horizontal = 7.dp, vertical = 5.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
                            Box(Modifier.size(6.dp).background(LiveGreen, CircleShape))
                            Copy(stringResource(R.string.live), 11, LiveGreen, FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if (status.audioCodec != null && state.muted) IconGlyph(Glyph.MUTE, size = 17)
                    if (state.settings.clock) Clock()
                }
            }
            if (!live) {
                Column(Modifier.align(Alignment.Center).widthIn(max = 398.dp)
                    .background(Elevated.copy(alpha = .97f), RoundedCornerShape(17.dp))
                    .border(1.dp, Line, RoundedCornerShape(17.dp)).padding(horizontal = 22.dp, vertical = 17.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    if (phase == Phase.RECONNECTING) {
                        Copy(stringResource(R.string.reconnecting), 24, White, FontWeight.SemiBold)
                        Copy(stringResource(R.string.reconnecting_body), 14, Muted)
                        if (status.lastFrame > 0) Copy(stringResource(R.string.last_confirmed, formatTime(status.lastFrame)), 12, Muted)
                    } else if (problem != null) ErrorCopy(problem)
                    else Copy(stringResource(if (phase == Phase.BUFFERING) R.string.buffering else R.string.connecting),
                        21, White, FontWeight.SemiBold)
                    if (hasErrorAction) {
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            Action(stringResource(R.string.retry), Modifier.focusRequester(errorFocus), prominent = true) {
                                if (problem == Problem.SESSION_EXPIRED) model.signOut() else model.retry()
                            }
                            Action(stringResource(R.string.settings)) { model.settings() }
                        }
                    }
                }
            }
            if (movement && live) {
                MovementPanel(Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp),
                    movePanelFocus, pressedDirection, status.movementFailed, ::endMovement)
            }

            AnimatedVisibility(show && live && !movement, modifier = Modifier.align(Alignment.BottomCenter),
                enter = fadeIn(), exit = fadeOut()) {
                val controls = buildList {
                    if (caps.audio) add(Dock(if (state.muted) R.string.unmute else R.string.mute,
                        if (state.muted) Glyph.MUTE else Glyph.AUDIO, model::mute))
                    if (canMove) add(Dock(R.string.move_camera, Glyph.MOVE) {
                        pressedDirection = null
                        movement = true
                    })
                    add(Dock(R.string.zoom, Glyph.ZOOM) { zoom = if (zoom >= 3) 1 else zoom + 1 })
                    add(Dock(if (state.settings.fill) R.string.fit else R.string.fill, Glyph.FRAME) {
                        model.change { it.copy(fill = !it.fill) }
                    })
                    if (caps.quality) add(Dock(R.string.quality, Glyph.QUALITY) { model.change { it.copy(quality = it.quality.next()) } })
                    if (pipAvailable) add(Dock(R.string.pip, Glyph.PIP, pip))
                    add(Dock(if (state.settings.favorite == camera.id) R.string.remove_favorite else R.string.make_favorite,
                        Glyph.STAR) { model.favorite(camera) })
                    add(Dock(R.string.settings, Glyph.SETTINGS, model::settings))
                    add(Dock(R.string.clean, Glyph.HIDE) { show = false })
                    add(Dock(R.string.exit_app, Glyph.EXIT, exit))
                }
                Column(Modifier.padding(bottom = 23.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    if (state.pipRejected) Copy(stringResource(R.string.pip_failed), 13, Amber)
                    if (focusedLabel.isNotBlank()) Copy(focusedLabel, 13, White, FontWeight.SemiBold,
                        Modifier.background(Background.copy(alpha = .92f), RoundedCornerShape(8.dp)).padding(horizontal = 9.dp, vertical = 4.dp))
                    Row(Modifier.background(Background.copy(alpha = .95f), RoundedCornerShape(15.dp))
                        .border(1.dp, Line, RoundedCornerShape(15.dp)).padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        controls.forEachIndexed { index, control ->
                            val label = if (control.glyph == Glyph.QUALITY)
                                "${stringResource(control.label)} · ${qualityLabel(status.quality ?: state.settings.quality)}"
                            else stringResource(control.label)
                            DockButton(control.glyph, label,
                                Modifier.then(if (index == 0) Modifier.focusRequester(dockFocus) else Modifier)
                                    .then(if (control.glyph == Glyph.MOVE) Modifier.focusRequester(moveDockFocus) else Modifier), {
                                    focusedLabel = label
                                }) { lastActivity++; control.action() }
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(show, live, hasErrorAction, state.inPip, movement) {
        if (!state.inPip) {
            withFrameNanos { }
            runCatching {
                when {
                    hasErrorAction -> errorFocus.requestFocus()
                    movement && live -> movePanelFocus.requestFocus()
                    show && live && restoreMovementFocus && canMove -> {
                        moveDockFocus.requestFocus()
                        restoreMovementFocus = false
                    }
                    show && live -> dockFocus.requestFocus()
                    else -> baseFocus.requestFocus()
                }
            }
        }
    }
}

@StringRes
internal fun soundLabel(event: SoundEvent) = when (event) {
    SoundEvent.NOISE -> R.string.alert_noise
    SoundEvent.POSSIBLE_CRY -> R.string.alert_cry
    SoundEvent.TEST -> R.string.alert_test
}

@Composable
private fun MovementPanel(
    modifier: Modifier, focus: FocusRequester, active: Direction?, failed: Boolean, done: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Row(modifier.background(Background.copy(alpha = .96f), shape).border(1.dp, Line, shape)
        .padding(horizontal = 15.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(17.dp), verticalAlignment = Alignment.CenterVertically) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                MovementArrow(Direction.UP, active, 90f)
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                    MovementArrow(Direction.LEFT, active, 0f)
                    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(5.dp).background(Accent, CircleShape))
                    }
                    MovementArrow(Direction.RIGHT, active, 180f)
                }
                MovementArrow(Direction.DOWN, active, 270f)
            }
        }
        Column(Modifier.widthIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Copy(stringResource(R.string.move_camera), 17, White, FontWeight.SemiBold)
            Copy(stringResource(if (failed) R.string.move_failed else R.string.move_hint), 13,
                if (failed) Amber else Muted)
        }
        Action(stringResource(R.string.move_done), Modifier.focusRequester(focus), onClick = done)
    }
}

@Composable
private fun MovementArrow(direction: Direction, active: Direction?, degrees: Float) {
    val shape = RoundedCornerShape(6.dp)
    Box(Modifier.size(24.dp).background(if (direction == active) Accent else Surface, shape),
        contentAlignment = Alignment.Center) {
        IconGlyph(Glyph.BACK, Modifier.rotate(degrees), if (direction == active) Background else White, 15)
    }
}

private data class Dock(val label: Int, val glyph: Glyph, val action: () -> Unit)

@Composable
private fun DockButton(glyph: Glyph, label: String, modifier: Modifier, focus: () -> Unit, action: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(9.dp)
    Box(modifier.size(width = 43.dp, height = 39.dp).onFocusChanged {
        focused = it.isFocused
        if (focused) focus()
    }.clip(shape).background(if (focused) (if (Night.current) Color(0xFF142D33) else Color(0xFF214A52)) else if (Night.current) Color(0xFF0E151C) else Surface)
        .border(if (focused) 2.dp else 1.dp, if (focused) Accent else Line, shape)
        .semantics { contentDescription = label }.clickable(onClick = action), contentAlignment = Alignment.Center) {
        IconGlyph(glyph, tint = if (focused) Accent else White, size = 19)
    }
}

@Composable
private fun CameraSurface(modifier: Modifier, model: AppModel) {
    AndroidView(
        factory = { context ->
            SurfaceView(context).apply {
                setSecure(true)
                isFocusable = false
                holder.addCallback(object : SurfaceHolder.Callback {
                    override fun surfaceCreated(holder: SurfaceHolder) { model.setSurface(holder.surface) }
                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit
                    override fun surfaceDestroyed(holder: SurfaceHolder) { model.setSurface(null) }
                })
            }
        }, modifier = modifier,
    )
}

@Composable
fun MoonIllustration() {
    Canvas(Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp))) {
        drawRect(Brush.radialGradient(listOf(Color(0xFF1A3442), Color(0xFF0A111C)), center, size.width * .65f))
        val radius = min(size.width, size.height) * .10f
        repeat(4) { i ->
            drawCircle(if (i == 0) Accent.copy(alpha = .48f) else Accent.copy(alpha = .12f),
                radius * (1.1f + i * .62f), center, style = Stroke(1f))
        }
        drawCircle(Accent, radius * .75f)
        drawCircle(Color(0xFF1A3240), radius * .65f, center + Offset(radius * .37f, -radius * .31f))
        drawCircle(Violet, 3f, center + Offset(radius * 1.35f, -radius * 1.2f))
        drawCircle(Accent.copy(alpha = .55f), 2f, center + Offset(-radius * 2.55f, radius * .62f))
    }
}

@Composable
fun MiniDemo(modifier: Modifier) = DemoScene(modifier.clip(RoundedCornerShape(12.dp)))

@Composable
private fun DemoScene(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(listOf(Color(0xFF142431), Color(0xFF233544), Color(0xFF121922))))
        drawRect(Color(0xFF1C242A), Offset(0f, .76f * h), Size(w, .24f * h))
        val window = Offset(.21f * w, .13f * h)
        val windowSize = Size(.26f * w, .45f * h)
        drawRoundRect(Color(0xFF435361), window, windowSize, CornerRadius(.015f * w))
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF0D182C), Color(0xFF3F5978)), .13f * h, .58f * h),
            window + Offset(.008f * w, .012f * h), Size(.244f * w, .425f * h), CornerRadius(.011f * w))
        drawCircle(Color(0xFFDBE4ED), .043f * h, Offset(.38f * w, .24f * h))
        drawCircle(Color(0xFF1C2B43), .036f * h, Offset(.39f * w, .223f * h))
        listOf(.249f to .22f, .288f to .28f, .329f to .21f, .402f to .33f, .427f to .21f).forEach {
            drawCircle(Color(0xFF9DAFC7), .0018f * w, Offset(it.first * w, it.second * h))
        }
        drawLine(Color(0xFF4A5E71), Offset(.34f * w, .13f * h), Offset(.34f * w, .58f * h), .005f * w)
        drawLine(Color(0xFF4A5E71), Offset(.21f * w, .35f * h), Offset(.47f * w, .35f * h), .005f * w)
        drawOval(Color(0xFF26313A), Offset(.20f * w, .80f * h), Size(.62f * w, .14f * h))
        drawRoundRect(Color(0xFF2D4651), Offset(.45f * w, .65f * h), Size(.34f * w, .145f * h), CornerRadius(.031f * w))
        drawRoundRect(Color(0xFF38525A), Offset(.472f * w, .67f * h), Size(.29f * w, .093f * h), CornerRadius(.02f * w))
        drawRoundRect(Color(0xFF1F343F), Offset(.46f * w, .61f * h), Size(.11f * w, .135f * h), CornerRadius(.02f * w))
        drawRoundRect(Color(0xFF546773), Offset(.58f * w, .608f * h), Size(.11f * w, .108f * h), CornerRadius(.014f * w))
        drawCircle(Color(0xFFCF9D70).copy(alpha = .13f), .18f * h, Offset(.835f * w, .575f * h))
        val shade = Path().apply {
            moveTo(.816f * w, .50f * h); lineTo(.856f * w, .50f * h)
            lineTo(.877f * w, .594f * h); lineTo(.796f * w, .594f * h); close()
        }
        drawPath(shade, Color(0xFFD5B494))
        drawLine(Color(0xFF86908F), Offset(.836f * w, .594f * h), Offset(.836f * w, .80f * h), .003f * w)
        drawRoundRect(Color(0xFF404D51), Offset(.81f * w, .795f * h), Size(.053f * w, .012f * h), CornerRadius(3f))
    }
}
