package com.tomicam.tv.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.tomicam.tv.camera.Quality
import com.tomicam.tv.camera.SoundSensitivity
import com.tomicam.tv.camera.SoundSettings
import java.io.IOException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore("viewer_settings")

enum class FloatingSize(val widthPercent: Int) {
    SMALL(20), MEDIUM(25), LARGE(30);

    fun next() = entries[(ordinal + 1) % entries.size]
}

data class Settings(
    val favorite: String = "",
    val autoOpen: Boolean = true,
    val quality: Quality = Quality.AUTO,
    val fill: Boolean = false,
    val startMuted: Boolean = true,
    val rememberMute: Boolean = false,
    val lastMuted: Boolean = true,
    val pipAudio: Boolean = false,
    val pipZoom: Boolean = false,
    val customFloating: Boolean = true,
    val floatingSize: FloatingSize = FloatingSize.MEDIUM,
    val soundAlerts: SoundSettings = SoundSettings(),
    val listenOnAlert: Boolean = true,
    val homePip: Boolean = true,
    val night: Boolean = false,
    val clock: Boolean = true,
    val motion: Boolean = true,
    val overlaySeconds: Int = 5,
    val language: String = "",
) {
    val initialMute get() = if (rememberMute) lastMuted else startMuted
}

class ViewerPreferences internal constructor(private val store: DataStore<Preferences>) {
    constructor(context: Context) : this(context.applicationContext.settingsStore)
    val settings = store.data.catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map(::read)

    suspend fun change(change: (Settings) -> Settings) {
        store.edit { data ->
            val settings = change(read(data))
            data[FAVORITE] = settings.favorite
            data[AUTO_OPEN] = settings.autoOpen
            data[QUALITY] = settings.quality.name
            data[FILL] = settings.fill
            data[START_MUTED] = settings.startMuted
            data[REMEMBER_MUTE] = settings.rememberMute
            data[LAST_MUTED] = settings.lastMuted
            data[PIP_AUDIO] = settings.pipAudio
            data[PIP_ZOOM] = settings.pipZoom
            data[CUSTOM_FLOATING] = settings.customFloating
            data[FLOATING_SIZE] = settings.floatingSize.name
            data[SOUND_NOISE] = settings.soundAlerts.noise
            data[SOUND_CRY] = settings.soundAlerts.cry
            data[SOUND_CHIME] = settings.soundAlerts.playChime
            data[LISTEN_ON_ALERT] = settings.listenOnAlert
            data[SOUND_SENSITIVITY] = settings.soundAlerts.sensitivity.name
            data[HOME_PIP] = settings.homePip
            data[NIGHT] = settings.night
            data[CLOCK] = settings.clock
            data[MOTION] = settings.motion
            data[OVERLAY] = settings.overlaySeconds
            data[LANGUAGE] = settings.language
        }
    }

    private fun read(p: Preferences) = Settings(
        favorite = p[FAVORITE].orEmpty(), autoOpen = p[AUTO_OPEN] ?: true,
        quality = Quality.entries.firstOrNull { it.name == p[QUALITY] } ?: Quality.AUTO,
        fill = p[FILL] ?: false, startMuted = p[START_MUTED] ?: true, rememberMute = p[REMEMBER_MUTE] ?: false,
        lastMuted = p[LAST_MUTED] ?: true, pipAudio = p[PIP_AUDIO] ?: false, pipZoom = p[PIP_ZOOM] ?: false, homePip = p[HOME_PIP] ?: true,
        customFloating = p[CUSTOM_FLOATING] ?: true,
        floatingSize = FloatingSize.entries.firstOrNull { it.name == p[FLOATING_SIZE] } ?: FloatingSize.MEDIUM,
        soundAlerts = SoundSettings(
            noise = p[SOUND_NOISE] ?: true,
            cry = p[SOUND_CRY] ?: true,
            playChime = p[SOUND_CHIME] ?: true,
            sensitivity = SoundSensitivity.entries.firstOrNull { it.name == p[SOUND_SENSITIVITY] }
                ?: SoundSensitivity.NORMAL,
        ),
        listenOnAlert = p[LISTEN_ON_ALERT] ?: true,
        night = p[NIGHT] ?: false, clock = p[CLOCK] ?: true, motion = p[MOTION] ?: true,
        overlaySeconds = (p[OVERLAY] ?: 5).coerceIn(3, 15), language = p[LANGUAGE].orEmpty(),
    )

    private companion object {
        val FAVORITE = stringPreferencesKey("favorite")
        val AUTO_OPEN = booleanPreferencesKey("auto_open")
        val QUALITY = stringPreferencesKey("quality")
        val FILL = booleanPreferencesKey("fill")
        val START_MUTED = booleanPreferencesKey("start_muted")
        val REMEMBER_MUTE = booleanPreferencesKey("remember_mute")
        val LAST_MUTED = booleanPreferencesKey("last_muted")
        val PIP_AUDIO = booleanPreferencesKey("pip_audio")
        val PIP_ZOOM = booleanPreferencesKey("pip_zoom")
        val CUSTOM_FLOATING = booleanPreferencesKey("custom_floating")
        val FLOATING_SIZE = stringPreferencesKey("floating_size")
        val SOUND_NOISE = booleanPreferencesKey("sound_noise")
        val SOUND_CRY = booleanPreferencesKey("sound_cry")
        val SOUND_CHIME = booleanPreferencesKey("sound_chime")
        val LISTEN_ON_ALERT = booleanPreferencesKey("listen_on_alert")
        val SOUND_SENSITIVITY = stringPreferencesKey("sound_sensitivity")
        val HOME_PIP = booleanPreferencesKey("home_pip")
        val NIGHT = booleanPreferencesKey("night")
        val CLOCK = booleanPreferencesKey("clock")
        val MOTION = booleanPreferencesKey("motion")
        val OVERLAY = intPreferencesKey("overlay_seconds")
        val LANGUAGE = stringPreferencesKey("language")
    }
}
