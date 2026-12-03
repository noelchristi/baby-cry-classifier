package com.pleurbebe.app.audio

import android.content.Context
import org.json.JSONObject

/** Lit model_config.json depuis les assets, avec repli sur ModelConfig.DEFAULT. */
object ModelConfigLoader {
    fun load(context: Context): ModelConfig {
        return try {
            val raw = context.assets
                .open(AudioConfig.CONFIG_ASSET)
                .bufferedReader()
                .use { it.readText() }
            val json = JSONObject(raw)

            val labels = json.optJSONArray("labels")?.let { array ->
                buildList {
                    for (index in 0 until array.length()) {
                        add(array.optString(index))
                    }
                }
            }?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }
                ?: ModelConfig.DEFAULT_LABELS

            val smoothing = json.optJSONObject("smoothing")
            val window = (smoothing?.optInt("window", 3) ?: 3).coerceAtLeast(1)
            val hits = (smoothing?.optInt("min_hits", 2) ?: 2).coerceIn(1, window)

            ModelConfig(
                labels = labels,
                sampleRate = json.optInt("sample_rate", AudioConfig.SAMPLE_RATE),
                windowSamples = json.optInt("window_samples", AudioConfig.WINDOW_SAMPLES),
                cryThreshold = json.optDouble("cry_threshold", 0.65).toFloat(),
                causeThreshold = json.optDouble("cause_threshold", 0.65).toFloat(),
                smoothingWindow = window,
                minHits = hits
            )
        } catch (_: Exception) {
            ModelConfig.DEFAULT
        }
    }
}
