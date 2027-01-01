package com.tomicam.tv

import com.tomicam.tv.camera.AudioOut
import com.tomicam.tv.camera.CameraPcm
import com.tomicam.tv.camera.CryConfidence
import com.tomicam.tv.camera.SoundSensitivity
import com.tomicam.tv.camera.SustainedNoise
import com.tomicam.tv.camera.audioDb
import com.tomicam.tv.camera.cryInputGain
import org.junit.Assert.*
import org.junit.Test

class SoundDetectionTest {
    @Test fun signedPcmAndG711DecodeWithoutTheSpeaker() {
        assertArrayEquals(shortArrayOf(1, -32768), CameraPcm.decode(AudioOut.CODEC_PCM,
            byteArrayOf(1, 0, 0, -128)))
        assertArrayEquals(shortArrayOf(8, -8), CameraPcm.decode(AudioOut.CODEC_PCMA,
            byteArrayOf(0xd5.toByte(), 0x55)))
        assertNull(CameraPcm.decode(AudioOut.CODEC_OPUS, byteArrayOf(1)))
    }

    @Test fun noiseMustPersistAndRearmAfterQuiet() {
        val detector = SustainedNoise()
        repeat(5) { assertFalse(detector.observe(-27.0, SoundSensitivity.NORMAL)) }
        assertTrue(detector.observe(-27.0, SoundSensitivity.NORMAL))
        repeat(10) { assertFalse(detector.observe(-27.0, SoundSensitivity.NORMAL)) }
        repeat(5) { assertFalse(detector.observe(-65.0, SoundSensitivity.NORMAL)) }
        repeat(5) { assertFalse(detector.observe(-27.0, SoundSensitivity.NORMAL)) }
        assertTrue(detector.observe(-27.0, SoundSensitivity.NORMAL))
    }

    @Test fun quietRoomAndConstantSignalDoNotTrigger() {
        val detector = SustainedNoise()
        repeat(100) { assertFalse(detector.observe(-57.0, SoundSensitivity.HIGH)) }
        assertEquals(-80.0, audioDb(50.0, 25.0, 100), 0.001)
        assertEquals(-20.0, audioDb(0.0, 1.0, 100), 0.001)
    }

    @Test fun lowerCryScoresNeedConsecutiveWindows() {
        val confidence = CryConfidence()
        assertFalse(confidence.observe(1, .42f))
        assertFalse(confidence.observe(3, .45f))
        assertTrue(confidence.observe(4, .44f))
        assertFalse(confidence.observe(5, .1f))
        assertTrue(confidence.observe(6, .70f))
    }

    @Test fun cryClassifierBoostsQuietAudioWithoutBoostingSilenceOrDc() {
        assertEquals(0f, cryInputGain(0.0, 0.0), 0f)
        assertEquals(0f, cryInputGain(.01, .0001), 0f)
        assertEquals(0f, cryInputGain(0.0, .00000025), 0f)
        assertEquals(20f, cryInputGain(0.0, .000001), .001f)
        assertEquals(7f, cryInputGain(0.0, .000025), .001f)
        assertEquals(1f, cryInputGain(0.0, .01), .001f)
    }
}
