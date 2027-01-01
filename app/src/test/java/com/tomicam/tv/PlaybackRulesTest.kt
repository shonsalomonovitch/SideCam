package com.tomicam.tv

import com.tomicam.tv.camera.Camera
import com.tomicam.tv.camera.CameraSupport
import com.tomicam.tv.camera.Direction
import android.view.KeyEvent
import com.tomicam.tv.camera.Phase
import com.tomicam.tv.camera.PlaybackRules
import com.tomicam.tv.camera.PlaybackStatus
import com.tomicam.tv.camera.Quality
import com.tomicam.tv.core.Settings
import org.junit.Assert.*
import org.junit.Test

class PlaybackRulesTest {
    @Test fun firstFrameDeadlineDiffersFromStallDeadline() {
        assertFalse(PlaybackRules.expired(14_999, 1_000, 0))
        assertTrue(PlaybackRules.expired(15_000, 1_000, 0))
        assertFalse(PlaybackRules.expired(18_999, 1_000, 15_000))
        assertTrue(PlaybackRules.expired(19_000, 1_000, 15_000))
    }

    @Test fun retryBackoffIsBounded() {
        assertEquals(listOf(1_000L, 2_000L, 4_000L, 8_000L, 16_000L, 16_000L),
            (1..6).map(PlaybackRules::retryDelay))
        assertEquals(5, PlaybackRules.maxRetries)
    }

    @Test fun primaryProfileFallsBackOnlyOnce() {
        assertEquals(Quality.STANDARD, Quality.AUTO.afterDecoderFailure())
        assertEquals(Quality.STANDARD, Quality.HIGH.afterDecoderFailure())
        assertNull(Quality.STANDARD.afterDecoderFailure())
        assertEquals(Quality.AUTO, Quality.HIGH.next())
    }

    @Test fun ptzIsGatedByModelAndConnection() {
        val camera = Camera("camera", "Test", "mxiang.camera.moc001", "")
        assertTrue(CameraSupport.capabilities(camera, audioDetected = true, connected = true).movement)
        assertFalse(CameraSupport.capabilities(camera, audioDetected = true, connected = false).movement)
        assertTrue(CameraSupport.capabilities(camera.copy(model = "chuangmi.camera.029a02"),
            audioDetected = true, connected = true).movement)
        assertFalse(CameraSupport.capabilities(camera.copy(model = "chuangmi.camera.ip029a"),
            audioDetected = true, connected = true).movement)
    }

    @Test fun physicalArrowKeysMapToTheFourCameraDirections() {
        assertEquals(Direction.LEFT, Direction.fromDpadKey(KeyEvent.KEYCODE_DPAD_LEFT))
        assertEquals(Direction.RIGHT, Direction.fromDpadKey(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(Direction.UP, Direction.fromDpadKey(KeyEvent.KEYCODE_DPAD_UP))
        assertEquals(Direction.DOWN, Direction.fromDpadKey(KeyEvent.KEYCODE_DPAD_DOWN))
        assertNull(Direction.fromDpadKey(KeyEvent.KEYCODE_DPAD_CENTER))
    }

    @Test fun audioRequiresDetectionAndSyntheticScenesCannotMove() {
        val demo = Camera("sample", "Demo", "mxiang.camera.moc001", "", synthetic = true)
        val demoCaps = CameraSupport.capabilities(demo, audioDetected = true, connected = true)
        assertFalse(demoCaps.audio)
        assertFalse(demoCaps.movement)
        assertFalse(CameraSupport.capabilities(demo.copy(synthetic = false),
            audioDetected = false, connected = true).audio)
    }

    @Test fun safeDefaultStates() {
        assertEquals(Phase.IDLE, PlaybackStatus().phase)
        assertEquals(0L, PlaybackStatus().lastFrame)
        assertNull(AppState().accountLabel)
        assertEquals(AccountPhase.IDLE, AppState().accountPhase)
        assertTrue(Settings().initialMute)
        assertFalse(Settings(rememberMute = true, lastMuted = false).initialMute)
    }
}
