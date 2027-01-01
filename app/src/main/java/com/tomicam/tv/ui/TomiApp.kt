package com.tomicam.tv.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tomicam.tv.*
import com.tomicam.tv.R
import com.tomicam.tv.camera.*
import com.tomicam.tv.core.Settings
import java.util.Date
import kotlinx.coroutines.delay

@Suppress("LongMethod")
@Composable
fun TomiApp(model: AppModel, pipAvailable: Boolean, enterPip: () -> Unit, locale: (String) -> Unit,
    exit: () -> Unit, shortcutSettings: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val playback by model.playbackStatus.collectAsStateWithLifecycle()
    BackHandler(state.screen !in setOf(Screen.START, Screen.WELCOME, Screen.LIBRARY, Screen.LIVE)) { model.back() }
    TomiTheme(state.settings.motion, state.settings.night) {
        key(state.screen) {
            when (state.screen) {
                Screen.START -> PageSurface { Brand(Modifier.align(Alignment.Center), large = true) }
                Screen.WELCOME -> Welcome(model, state)
                Screen.LOGIN -> Login(model, state)
                Screen.LIBRARY -> Library(model, state, exit)
                Screen.LIVE -> LiveView(model, state, playback, pipAvailable, enterPip, exit)
                Screen.SETTINGS -> SettingsPage(model, state, pipAvailable, locale, exit, shortcutSettings)
                Screen.DIAGNOSTICS -> Diagnostics(model, state, state.lastStream)
                Screen.LEGAL -> Legal(model)
            }
        }
    }
}

@Composable
fun Brand(modifier: Modifier = Modifier, large: Boolean = false) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Image(painterResource(R.drawable.tomi_mark), null, Modifier.size(if (large) 66.dp else 45.dp))
        Copy(stringResource(R.string.app_name), if (large) 33 else 22, White, FontWeight.Bold)
    }
}

@Composable
fun FocusOnAppear(requester: FocusRequester, key: Any? = Unit) {
    LaunchedEffect(requester, key) {
        withFrameNanos { }
        runCatching { requester.requestFocus() }
    }
}

@Composable
private fun Welcome(model: AppModel, state: AppState) {
    val focus = remember { FocusRequester() }
    PageSurface {
        Row(Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 23.dp),
            horizontalArrangement = Arrangement.spacedBy(27.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(13.dp)) {
                Brand(large = true)
                Copy(stringResource(R.string.welcome), 39, White, FontWeight.SemiBold)
                Copy(stringResource(R.string.welcome_body), 17, Muted)
                Spacer(Modifier.height(4.dp))
                Action(stringResource(R.string.connect_account), Modifier.focusRequester(focus), prominent = true,
                    onClick = model::loginScreen)
                if (state.demonstration) Action(stringResource(R.string.exit_demo)) { model.exitDemo() }
                else if (BuildConfig.DEBUG) Action(stringResource(R.string.open_demo)) { model.demo("library") }
                if (state.problem != null) ErrorCopy(state.problem)
            }
            Box(Modifier.weight(1f).aspectRatio(1.24f).border(1.dp, Line, RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center) { MoonIllustration() }
        }
    }
    FocusOnAppear(focus)
}

private val zones = listOf(
    "cn" to R.string.default_region, "de" to R.string.europe, "sg" to R.string.singapore,
    "i2" to R.string.india, "ru" to R.string.russia, "us" to R.string.usa,
)

@Composable
private fun Login(model: AppModel, state: AppState) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var answer by remember(state.challenge) { mutableStateOf("") }
    var region by remember { mutableIntStateOf(1) }
    val focus = remember { FocusRequester() }
    val working = state.accountPhase == AccountPhase.AUTHENTICATING
    val acceptsInput = !working && !state.demonstration
    PageSurface {
        Row(Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Brand()
                Copy(stringResource(R.string.login), 34, White, FontWeight.SemiBold)
                Copy(stringResource(R.string.login_body), 16, Muted)
                Copy(stringResource(R.string.login_privacy), 13, Muted)
                Action(stringResource(R.string.back), enabled = !working, icon = Glyph.BACK) { model.back() }
            }
            Column(Modifier.weight(1.13f).heightIn(max = 365.dp).verticalScroll(rememberScrollState())
                .background(Elevated, RoundedCornerShape(17.dp)).border(1.dp, Line, RoundedCornerShape(17.dp))
                .padding(17.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (val challenge = state.challenge) {
                    is LoginResult.Captcha -> {
                        Copy(stringResource(R.string.captcha), 15)
                        val bitmap = remember(challenge) {
                            android.graphics.BitmapFactory.decodeByteArray(challenge.image, 0, challenge.image.size)
                        }
                        if (bitmap != null) Image(bitmap.asImageBitmap(), stringResource(R.string.captcha), Modifier.height(65.dp))
                        Entry(answer, { answer = it }, stringResource(R.string.verify_code), focus, enabled = acceptsInput)
                    }
                    LoginResult.Verify -> {
                        Copy(stringResource(R.string.verify), 15)
                        Entry(answer, { answer = it }, stringResource(R.string.verify_code), focus, enabled = acceptsInput)
                    }
                    else -> {
                        Entry(username, { username = it }, stringResource(R.string.username), focus, enabled = acceptsInput)
                        Entry(password, { password = it }, stringResource(R.string.password), secret = true, enabled = acceptsInput)
                        Action("${stringResource(R.string.region)} · ${stringResource(zones[region].second)}", enabled = !working) {
                            region = (region + 1) % zones.size
                        }
                    }
                }
                if (state.problem != null) ErrorCopy(state.problem)
                val button = when {
                    working -> R.string.authenticating
                    state.challenge != null -> R.string.continue_button
                    else -> R.string.sign_in
                }
                Action(stringResource(button), prominent = true, enabled = acceptsInput &&
                    (if (state.challenge != null) answer.isNotBlank() else username.isNotBlank() && password.isNotEmpty())) {
                    if (state.challenge != null) {
                        model.answerChallenge(answer)
                        answer = ""
                    } else {
                        model.authenticate(username, password, zones[region].first)
                        password = ""
                    }
                }
            }
        }
    }
    FocusOnAppear(focus, state.challenge)
}

@Composable
private fun Entry(value: String, onValue: (String) -> Unit, label: String,
    focus: FocusRequester? = null, secret: Boolean = false, enabled: Boolean = true) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val focused by interaction.collectFocused()
    val shape = RoundedCornerShape(10.dp)
    BasicTextField(value, onValue, modifier = Modifier.fillMaxWidth().then(
        if (focus != null) Modifier.focusRequester(focus) else Modifier),
        singleLine = true, enabled = enabled, textStyle = TextStyle(White, fontSize = 15.sp),
        keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else KeyboardType.Ascii,
            autoCorrectEnabled = false),
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        cursorBrush = SolidColor(Accent), interactionSource = interaction,
        decorationBox = { inner ->
            Column(Modifier.fillMaxWidth().background(Background, shape)
                .border(if (focused) 2.dp else 1.dp, if (focused) Accent else Line, shape)
                .padding(horizontal = 13.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Copy(label, 11, if (focused) Accent else Muted, FontWeight.Medium)
                Box(Modifier.fillMaxWidth().heightIn(min = 17.dp)) { inner() }
            }
        })
}

@Composable
private fun androidx.compose.foundation.interaction.MutableInteractionSource.collectFocused(): State<Boolean> {
    val state = remember(this) { mutableStateOf(false) }
    LaunchedEffect(this) {
        interactions.collect { interaction ->
            when (interaction) {
                is androidx.compose.foundation.interaction.FocusInteraction.Focus -> state.value = true
                is androidx.compose.foundation.interaction.FocusInteraction.Unfocus -> state.value = false
            }
        }
    }
    return state
}

@Composable
private fun Library(model: AppModel, state: AppState, exit: () -> Unit) {
    val focus = remember { FocusRequester() }
    PageSurface {
        Column(Modifier.fillMaxSize().padding(horizontal = 38.dp, vertical = 23.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Brand()
                Spacer(Modifier.weight(1f))
                if (state.settings.clock) Clock()
                if (state.demonstration) Action(stringResource(R.string.exit_demo), onClick = model::exitDemo)
                Action(stringResource(R.string.settings), icon = Glyph.SETTINGS) { model.settings() }
                Action(stringResource(R.string.exit_short), icon = Glyph.EXIT, onClick = exit)
            }
            Copy(stringResource(R.string.cameras), 30, White, FontWeight.SemiBold)
            if (state.accountPhase == AccountPhase.DISCOVERING) Copy(stringResource(R.string.discovering), 16, Accent)
            if (state.problem != null) ErrorCopy(state.problem)
            if (state.cameras.isEmpty()) {
                if (state.accountPhase == AccountPhase.IDLE) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Action(stringResource(R.string.refresh), Modifier.focusRequester(focus), prominent = true) { model.retry() }
                        if (state.problem == Problem.REGION) ChangeRegion(model, state)
                        if (state.problem == Problem.SESSION_EXPIRED)
                            Action(stringResource(R.string.sign_out)) { model.signOut() }
                    }
                }
            } else if (state.cameras.size == 1) {
                val camera = state.cameras.single()
                FeaturedCamera(model, camera, state, focus)
            } else {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    state.cameras.forEachIndexed { index, camera ->
                        val frame = state.testedFrames[camera.id]
                        Row(Modifier.fillMaxWidth().heightIn(min = 124.dp)
                            .background(Elevated, RoundedCornerShape(15.dp)).border(1.dp, Line, RoundedCornerShape(15.dp))
                            .padding(14.dp), horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(126.dp).height(93.dp).background(Background, RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center) { IconGlyph(Glyph.CAMERA, size = 35) }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Copy(if (camera.synthetic) stringResource(R.string.demo_camera) else camera.name, 23,
                                    White, FontWeight.SemiBold)
                                Copy(if (frame != null) stringResource(R.string.last_confirmed, formatTime(frame))
                                    else stringResource(if (camera.synthetic) R.string.demo else R.string.not_checked), 13, Muted)
                                if (state.settings.favorite == camera.id)
                                    Copy(stringResource(R.string.favorite), 12, Accent, FontWeight.Medium)
                            }
                            Action(stringResource(R.string.play), if (index == 0) Modifier.focusRequester(focus) else Modifier,
                                prominent = true, icon = Glyph.PLAY) { model.open(camera) }
                            Action(stringResource(if (state.settings.favorite == camera.id) R.string.remove_favorite else R.string.make_favorite),
                                icon = Glyph.STAR) { model.favorite(camera) }
                        }
                    }
                }
            }
        }
    }
    FocusOnAppear(focus, state.cameras)
}


@Composable
private fun FeaturedCamera(model: AppModel, camera: Camera, state: AppState, focus: FocusRequester) {
    val shape = RoundedCornerShape(17.dp)
    Row(Modifier.fillMaxWidth().heightIn(min = 185.dp).background(Elevated, shape).border(1.dp, Line, shape)
        .padding(15.dp), horizontalArrangement = Arrangement.spacedBy(21.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(.78f).aspectRatio(1.86f), contentAlignment = Alignment.Center) {
            if (camera.synthetic) MiniDemo(Modifier.fillMaxSize()) else MoonIllustration()
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            if (camera.synthetic) Copy(stringResource(R.string.demo), 12, Accent, FontWeight.Bold)
            Copy(if (camera.synthetic) stringResource(R.string.demo_camera) else camera.name, 27, White, FontWeight.SemiBold)
            val frame = state.testedFrames[camera.id]
            if (!camera.synthetic || frame != null) {
                val availability = when {
                    frame != null -> stringResource(R.string.last_confirmed, formatTime(frame))
                    camera.cloudOnline == true -> stringResource(R.string.camera_available)
                    camera.cloudOnline == false -> stringResource(R.string.camera_not_reporting)
                    else -> stringResource(R.string.not_checked)
                }
                Copy(availability, 14, Muted)
            }
            if (state.settings.favorite == camera.id) Copy(stringResource(R.string.favorite), 13, Accent)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Action(stringResource(R.string.play), Modifier.focusRequester(focus), prominent = true, icon = Glyph.PLAY) {
                    model.open(camera)
                }
                Action(stringResource(if (state.settings.favorite == camera.id) R.string.remove_favorite else R.string.make_favorite),
                    icon = Glyph.STAR) { model.favorite(camera) }
            }
        }
    }
}

@Composable
fun Clock() {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(60_000 - now % 60_000)
        }
    }
    Copy(formatTime(now), 16, Muted, FontWeight.Medium)
}

@Composable
fun formatTime(time: Long): String =
    android.text.format.DateFormat.getTimeFormat(LocalContext.current).format(Date(time))

@Composable
fun ErrorCopy(problem: Problem) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Copy(stringResource(problemTitle(problem)), 16, Amber, FontWeight.SemiBold)
        Copy(stringResource(problemHelp(problem)), 13, Muted)
    }
}

@StringRes
fun problemTitle(problem: Problem) = when (problem) {
    Problem.NO_NETWORK -> R.string.network_error
    Problem.OFFLINE -> R.string.offline
    Problem.SESSION_EXPIRED -> R.string.session_error
    Problem.UNAVAILABLE -> R.string.unavailable
    Problem.UNSUPPORTED -> R.string.unsupported
    Problem.CODEC -> R.string.codec_error
    Problem.TIMEOUT -> R.string.timeout
    Problem.INTERRUPTED -> R.string.interrupted
    Problem.REGION -> R.string.region_error
    Problem.LOGIN -> R.string.login_error
    Problem.STORAGE -> R.string.storage_error
}

@StringRes
fun problemHelp(problem: Problem) = when (problem) {
    Problem.NO_NETWORK -> R.string.network_help
    Problem.OFFLINE -> R.string.offline_help
    Problem.SESSION_EXPIRED -> R.string.session_help
    Problem.UNAVAILABLE -> R.string.unavailable_help
    Problem.UNSUPPORTED -> R.string.unsupported_help
    Problem.CODEC -> R.string.codec_help
    Problem.TIMEOUT -> R.string.timeout_help
    Problem.INTERRUPTED -> R.string.reconnecting_body
    Problem.REGION -> R.string.region_help
    Problem.LOGIN -> R.string.login_help
    Problem.STORAGE -> R.string.storage_help
}

@Composable
fun qualityLabel(quality: Quality) = stringResource(when (quality) {
    Quality.AUTO -> R.string.auto
    Quality.STANDARD -> R.string.standard
    Quality.HIGH -> R.string.high
})

@Composable
private fun SettingsPage(model: AppModel, state: AppState, pipAvailable: Boolean,
    locale: (String) -> Unit, exit: () -> Unit, shortcutSettings: () -> Unit) {
    val settings = state.settings
    val focus = remember { FocusRequester() }
    StandardPage(stringResource(R.string.settings), model::back, focus) {
        Section(R.string.cameras) {
            Setting(R.string.auto_open, boolean(settings.autoOpen)) { model.change { it.copy(autoOpen = !it.autoOpen) } }
            Setting(R.string.quality, qualityLabel(settings.quality)) { model.change { it.copy(quality = it.quality.next()) } }
            Setting(R.string.aspect, stringResource(if (settings.fill) R.string.fill else R.string.fit)) {
                model.change { it.copy(fill = !it.fill) }
            }
            Setting(R.string.cameras, stringResource(R.string.cameras)) { model.library() }
        }
        Section(R.string.audio) {
            Setting(R.string.start_muted, boolean(settings.startMuted)) { model.change { it.copy(startMuted = !it.startMuted) } }
            Setting(R.string.remember_mute, boolean(settings.rememberMute)) { model.change { it.copy(rememberMute = !it.rememberMute) } }
            if (pipAvailable) Setting(R.string.pip_audio, boolean(settings.pipAudio)) { model.change { it.copy(pipAudio = !it.pipAudio) } }
        }
        Section(R.string.camera_alerts) {
            Copy(stringResource(R.string.alerts_help), 13, Muted)
            Setting(R.string.detect_noise, boolean(settings.soundAlerts.noise)) {
                model.change { it.copy(soundAlerts = it.soundAlerts.copy(noise = !it.soundAlerts.noise)) }
            }
            if (settings.soundAlerts.noise) Setting(R.string.noise_sensitivity, stringResource(when (settings.soundAlerts.sensitivity) {
                SoundSensitivity.LOW -> R.string.sensitivity_low
                SoundSensitivity.NORMAL -> R.string.standard
                SoundSensitivity.HIGH -> R.string.high
            })) {
                model.change { it.copy(soundAlerts = it.soundAlerts.copy(sensitivity = it.soundAlerts.sensitivity.next())) }
            }
            Setting(R.string.detect_cry, boolean(settings.soundAlerts.cry)) {
                model.change { it.copy(soundAlerts = it.soundAlerts.copy(cry = !it.soundAlerts.cry)) }
            }
            Setting(R.string.listen_on_alert, boolean(settings.listenOnAlert)) {
                model.change { it.copy(listenOnAlert = !it.listenOnAlert) }
            }
            Setting(R.string.alert_chime, boolean(settings.soundAlerts.playChime)) {
                model.change { it.copy(soundAlerts = it.soundAlerts.copy(playChime = !it.soundAlerts.playChime)) }
            }
            if (pipAvailable) {
                Action(stringResource(if (state.soundTestArmed) R.string.cancel_alert_test else R.string.test_alert),
                    onClick = model::testSoundAlert)
                if (state.soundTestArmed) Copy(stringResource(R.string.open_pip_to_test), 13, Muted)
            }
        }
        Section(R.string.appearance) {
            Setting(R.string.night, boolean(settings.night)) { model.change { it.copy(night = !it.night) } }
            Setting(R.string.clock, boolean(settings.clock)) { model.change { it.copy(clock = !it.clock) } }
            Setting(R.string.motion, boolean(settings.motion)) { model.change { it.copy(motion = !it.motion) } }
            Setting(R.string.overlay, stringResource(R.string.seconds, settings.overlaySeconds)) {
                model.change { it.copy(overlaySeconds = when (it.overlaySeconds) { 5 -> 8; 8 -> 12; 12 -> 3; else -> 5 }) }
            }
            Setting(R.string.language, stringResource(when (settings.language) {
                "he" -> R.string.hebrew; "en" -> R.string.english; else -> R.string.system_language
            })) {
                val code = when (settings.language) { "" -> "en"; "en" -> "he"; else -> "" }
                model.change { it.copy(language = code) }
                locale(code)
            }
        }
        Section(R.string.connectivity) {
            if (pipAvailable) {
                Setting(R.string.home_pip, boolean(settings.homePip)) { model.change { it.copy(homePip = !it.homePip) } }
                Setting(R.string.pip_zoom, boolean(settings.pipZoom)) { model.change { it.copy(pipZoom = !it.pipZoom) } }
            }
            Setting(R.string.custom_floating, boolean(settings.customFloating)) {
                model.change { it.copy(customFloating = !it.customFloating) }
            }
            if (settings.customFloating) {
                Setting(R.string.floating_size, stringResource(R.string.floating_percent, settings.floatingSize.widthPercent)) {
                    model.change { it.copy(floatingSize = it.floatingSize.next()) }
                }
                Copy(stringResource(R.string.floating_setup_help), 13, Muted)
                Action(stringResource(R.string.configure_floating_shortcut), onClick = shortcutSettings)
                Copy(stringResource(R.string.floating_shortcut_help), 13, Muted)
            }
            Setting(R.string.diagnostics, stringResource(R.string.diagnostics)) { model.diagnostics() }
        }
        Section(R.string.account) {
            Copy(state.accountLabel ?: stringResource(R.string.signed_out), 15, Muted)
            if (state.accountLabel != null) {
                ChangeRegion(model, state)
                Action(stringResource(R.string.sign_out), enabled = state.accountPhase == AccountPhase.IDLE) { model.signOut() }
            }
            if (state.problem != null) ErrorCopy(state.problem)
        }
        Section(R.string.about) {
            Copy(stringResource(R.string.version, BuildConfig.VERSION_NAME), 15, Muted)
            Action(stringResource(R.string.legal)) { model.legal() }
            Action(stringResource(R.string.exit_app), icon = Glyph.EXIT, onClick = exit)
        }
    }
}

@Composable
private fun ChangeRegion(model: AppModel, state: AppState) {
    var expanded by remember { mutableStateOf(false) }
    val zone = zones.firstOrNull { it.first == state.region }?.second ?: R.string.default_region
    if (!expanded) {
        Action("${stringResource(R.string.region)} · ${stringResource(zone)}", enabled = state.accountPhase == AccountPhase.IDLE) {
            expanded = true
        }
    } else {
        val focus = remember { FocusRequester() }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            zones.chunked(3).forEachIndexed { rowIndex, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEachIndexed { index, (code, label) ->
                        Action(stringResource(label),
                            if (rowIndex == 0 && index == 0) Modifier.focusRequester(focus) else Modifier,
                            prominent = state.region == code) {
                            expanded = false
                            model.chooseRegion(code)
                        }
                    }
                }
            }
        }
        FocusOnAppear(focus)
    }
}

@Composable
private fun Diagnostics(model: AppModel, state: AppState, status: PlaybackStatus) {
    val focus = remember { FocusRequester() }
    StandardPage(stringResource(R.string.diagnostics), model::back, focus) {
        Section(R.string.connectivity) {
            Data(R.string.camera_model, state.selected?.model)
            Data(R.string.protocol, status.protocol)
            Data(R.string.video, status.codec?.let { "${it.name} · ${status.width} × ${status.height}" })
            Data(R.string.decoder, status.decoder)
            Data(R.string.audio, status.audioCodec?.let {
                val name = when (it) { 3 -> "G.711 A-law"; 4 -> "Opus"; 5 -> "PCM"; 6 -> "G.711 μ-law"; else -> "—" }
                "$name · ${status.audioRate} Hz"
            })
            Data(R.string.first_frame, status.firstFrameMs?.let { stringResource(R.string.milliseconds, it) })
        }
    }
}

@Composable
private fun Legal(model: AppModel) {
    val focus = remember { FocusRequester() }
    StandardPage(stringResource(R.string.legal), model::back, focus) {
        Section(R.string.privacy_title) { Copy(stringResource(R.string.privacy_body), 16, Muted) }
        Section(R.string.about) {
            Copy(stringResource(R.string.notice), 16, Muted)
            Copy(stringResource(R.string.audio_model_notice), 14, Muted)
        }
    }
}

@Composable
private fun StandardPage(title: String, back: () -> Boolean, focus: FocusRequester, content: @Composable ColumnScope.() -> Unit) {
    PageSurface {
        Column(Modifier.fillMaxSize().padding(horizontal = 39.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(15.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Copy(title, 30, White, FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Action(stringResource(R.string.back), Modifier.focusRequester(focus), icon = Glyph.BACK) { back() }
            }
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(3.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }
    FocusOnAppear(focus)
}

@Composable
private fun ColumnScope.Section(@StringRes title: Int, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(Elevated, RoundedCornerShape(12.dp))
        .border(1.dp, Line, RoundedCornerShape(12.dp)).padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Copy(stringResource(title), 18, Accent, FontWeight.SemiBold)
        content()
    }
}

@Composable
private fun Setting(@StringRes label: Int, value: String, action: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Row(Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
        .clip(shape).background(if (focused) ColorForSettingsFocus() else Elevated)
        .border(1.dp, if (focused) Accent else Line.copy(alpha = .65f), shape)
        .clickable(onClick = action).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Copy(stringResource(label), 15, if (focused) White else Muted, modifier = Modifier.weight(1f))
        Copy(value, 14, if (focused) Accent else White, FontWeight.SemiBold)
    }
}

@Composable
private fun ColorForSettingsFocus() = if (Night.current)
    androidx.compose.ui.graphics.Color(0xFF142B31) else androidx.compose.ui.graphics.Color(0xFF173942)

@Composable
private fun Data(@StringRes key: Int, value: String?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Copy(stringResource(key), 15, modifier = Modifier.weight(1f))
        Copy(value ?: stringResource(R.string.pending), 15, Muted)
    }
}

@Composable
private fun boolean(value: Boolean) = stringResource(if (value) R.string.on else R.string.off)
