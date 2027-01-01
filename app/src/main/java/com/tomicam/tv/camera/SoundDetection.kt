package com.tomicam.tv.camera

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

enum class SoundSensitivity(internal val minimumDb: Double, internal val marginDb: Double) {
    LOW(-31.0, 14.0), NORMAL(-39.0, 10.0), HIGH(-47.0, 7.0);

    fun next() = entries[(ordinal + 1) % entries.size]
}

data class SoundSettings(
    val noise: Boolean = true,
    val cry: Boolean = true,
    val playChime: Boolean = true,
    val sensitivity: SoundSensitivity = SoundSensitivity.NORMAL,
) {
    val enabled get() = noise || cry
}

enum class SoundEvent { NOISE, POSSIBLE_CRY, TEST }

internal class SustainedNoise {
    private var floorDb = -62.0
    private var loudWindows = 0
    private var quietWindows = 0
    private var latched = false

    // Measured in 100-ms audio windows. A transient click cannot trigger an alert.
    fun observe(db: Double, sensitivity: SoundSensitivity): Boolean {
        val loud = db >= max(sensitivity.minimumDb, floorDb + sensitivity.marginDb)
        if (loud) {
            quietWindows = 0
            loudWindows++
            if (loudWindows >= 6 && !latched) {
                latched = true
                return true
            }
        } else {
            loudWindows = 0
            quietWindows++
            if (quietWindows >= 5) latched = false
            floorDb += (db.coerceIn(-78.0, -30.0) - floorDb) * 0.055
        }
        return false
    }
}

internal class CryConfidence {
    private var lastIndex = -2L
    private var consecutive = 0

    fun observe(index: Long, score: Float): Boolean {
        if (score < 0.32f) {
            consecutive = 0
        } else {
            consecutive = if (index == lastIndex + 1) consecutive + 1 else 1
        }
        lastIndex = index
        return score >= 0.68f || consecutive >= 2
    }
}

internal fun cryInputGain(mean: Double, meanSquare: Double): Float {
    val rms = sqrt((meanSquare - mean * mean).coerceAtLeast(0.0))
    if (rms < 0.0008) return 0f
    return (0.035 / rms).coerceIn(1.0, 20.0).toFloat()
}

internal fun audioDb(sum: Double, squares: Double, count: Int): Double {
    val mean = sum / count
    return 10.0 * log10(max(1e-8, squares / count - mean * mean))
}
