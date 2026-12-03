package com.pleurbebe.app.audio

object AudioConfig {
    const val SAMPLE_RATE = 16_000
    const val WINDOW_SAMPLES = 15_600
    const val HOP_SAMPLES = 8_000
    const val CHUNK_SAMPLES = 1_600
    const val MODEL_ASSET = "baby_cry_classifier.tflite"
    const val CONFIG_ASSET = "model_config.json"
    const val PEAK_TARGET = 0.95f
}
