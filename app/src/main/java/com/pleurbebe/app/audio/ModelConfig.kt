package com.pleurbebe.app.audio

/**
 * Configuration audio et seuils du classifieur.
 * Cette classe est volontairement pure (sans Android) pour être testable
 * sur la JVM. La lecture du JSON est assurée par ModelConfigLoader.
 */
data class ModelConfig(
    val labels: List<String> = DEFAULT_LABELS,
    val sampleRate: Int = AudioConfig.SAMPLE_RATE,
    val windowSamples: Int = AudioConfig.WINDOW_SAMPLES,
    val cryThreshold: Float = 0.65f,
    val causeThreshold: Float = 0.65f,
    val smoothingWindow: Int = 3,
    val minHits: Int = 2
) {
    companion object {
        val DEFAULT_LABELS = listOf(
            "hungry",
            "tired",
            "belly_pain",
            "burping",
            "discomfort",
            "no_cry"
        )
        val DEFAULT = ModelConfig()
    }
}
