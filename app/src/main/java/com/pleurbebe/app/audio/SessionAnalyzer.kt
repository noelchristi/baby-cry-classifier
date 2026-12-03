package com.pleurbebe.app.audio

import com.pleurbebe.app.model.CategoryScore
import com.pleurbebe.app.model.Cause
import com.pleurbebe.app.model.SessionResult
import com.pleurbebe.app.model.WindowPrediction

/**
 * Agrège les prédictions d'une session de quelques secondes.
 * Une détection n'est validée que si la majorité des fenêtres confirme
 * les pleurs, puis la cause majoritaire est retenue.
 */
object SessionAnalyzer {
    fun analyze(
        predictions: List<WindowPrediction>,
        config: ModelConfig
    ): SessionResult {
        if (predictions.isEmpty()) {
            return SessionResult(
                isCry = false,
                cause = null,
                causeConfidence = 0f,
                cryConfidence = 0f,
                topK = emptyList(),
                windowCount = 0
            )
        }

        val cryConfidence = predictions.map { it.cryConfidence }.average().toFloat()
        val cryVotes = predictions.count { it.isCry }
        val isCry = cryVotes * 2 >= predictions.size &&
            cryConfidence >= config.cryThreshold

        val causeVotes = predictions
            .filter { it.isCry && it.cause != null }
            .groupingBy { it.cause!! }
            .eachCount()
        val majority = causeVotes.maxByOrNull { it.value }
        val stableCause = if (
            isCry &&
            majority != null &&
            majority.value * 2 >= predictions.size
        ) {
            majority.key
        } else {
            null
        }

        val matching = predictions.filter { it.isCry && it.cause == stableCause }
        val causeConfidence = if (stableCause == null || matching.isEmpty()) {
            0f
        } else {
            matching.map { it.causeConfidence }.average().toFloat()
        }
        val cause = if (stableCause != null && causeConfidence >= config.causeThreshold) {
            stableCause
        } else {
            null
        }

        val scoreMap = mutableMapOf<String, MutableList<Float>>()
        predictions.forEach { prediction ->
            prediction.topK.forEach { item ->
                scoreMap.getOrPut(item.label) { mutableListOf() }.add(item.score)
            }
        }
        val topK = scoreMap
            .map { (label, values) ->
                CategoryScore(
                    label = label,
                    cause = Cause.fromApiLabel(label),
                    score = values.average().toFloat().coerceIn(0f, 1f)
                )
            }
            .sortedByDescending { it.score }
            .take(3)

        return SessionResult(
            isCry = isCry,
            cause = cause,
            causeConfidence = causeConfidence,
            cryConfidence = cryConfidence,
            topK = topK,
            windowCount = predictions.size
        )
    }
}
