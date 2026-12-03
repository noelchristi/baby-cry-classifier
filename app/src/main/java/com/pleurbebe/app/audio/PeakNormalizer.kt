package com.pleurbebe.app.audio

import kotlin.math.abs

/** Normalise une fenêtre à un pic proche de [AudioConfig.PEAK_TARGET]. */
object PeakNormalizer {
    fun normalizeInPlace(
        samples: FloatArray,
        targetPeak: Float = AudioConfig.PEAK_TARGET
    ) {
        var peak = 0f
        for (sample in samples) {
            val value = abs(sample)
            if (value > peak) peak = value
        }
        if (peak <= 1e-6f) return

        val gain = targetPeak / peak
        for (index in samples.indices) {
            samples[index] = (samples[index] * gain).coerceIn(-1f, 1f)
        }
    }
}
