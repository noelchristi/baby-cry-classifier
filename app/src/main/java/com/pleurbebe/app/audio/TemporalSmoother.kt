package com.pleurbebe.app.audio

import com.pleurbebe.app.model.SmoothedPrediction
import com.pleurbebe.app.model.WindowPrediction

/**
 * Lissage temporel : une détection n'est validée que si au moins
 * [minHits] fenêtres parmi les [windowSize] dernières sont d'accord.
 * Par défaut : 2 fenêtres sur 3, pour éviter le clignotement.
 */
class TemporalSmoother(
    windowSize: Int = 3,
    minHits: Int = 2
) {
    private val effectiveWindow = windowSize.coerceAtLeast(1)
    private val effectiveMinHits = minHits.coerceIn(1, effectiveWindow)
    private val history = ArrayDeque<WindowPrediction>()

    fun add(prediction: WindowPrediction): SmoothedPrediction {
        history.addLast(prediction)
        while (history.size > effectiveWindow) {
            history.removeFirst()
        }

        if (history.size < effectiveWindow) {
            return SmoothedPrediction(
                stable = false,
                isCry = false,
                cause = null,
                causeConfidence = 0f,
                cryConfidence = history.last().cryConfidence,
                topK = history.last().topK
            )
        }

        val cryVotes = history.count { it.isCry }
        if (cryVotes < effectiveMinHits) {
            return SmoothedPrediction(
                stable = true,
                isCry = false,
                cause = null,
                causeConfidence = 0f,
                cryConfidence = history.map { it.cryConfidence }.average().toFloat(),
                topK = history.last().topK
            )
        }

        val causeVotes = history
            .filter { it.isCry && it.cause != null }
            .groupingBy { it.cause!! }
            .eachCount()
        val majority = causeVotes.maxByOrNull { it.value }
        val stableCause = if (majority != null && majority.value >= effectiveMinHits) {
            majority.key
        } else {
            null
        }

        val matching = history.filter { it.isCry && it.cause == stableCause }
        val causeConfidence = if (stableCause == null || matching.isEmpty()) {
            0f
        } else {
            matching.map { it.causeConfidence }.average().toFloat()
        }

        return SmoothedPrediction(
            stable = true,
            isCry = true,
            cause = stableCause,
            causeConfidence = causeConfidence,
            cryConfidence = history.map { it.cryConfidence }.average().toFloat(),
            topK = history.last().topK
        )
    }

    fun reset() {
        history.clear()
    }
}
