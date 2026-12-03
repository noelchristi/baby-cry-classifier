package com.pleurbebe.app.audio

import com.pleurbebe.app.model.Cause
import com.pleurbebe.app.model.CategoryScore
import com.pleurbebe.app.model.RawCategory
import com.pleurbebe.app.model.WindowPrediction

/**
 * Transforme les 6 catégories MediaPipe en une prédiction métier :
 * - p(pleurs) = 1 - p(no_cry) ;
 * - probabilité de cause renormalisée sur les 5 causes ;
 * - cause retenue seulement si sa confiance dépasse le seuil.
 */
object PredictionMapper {
    fun map(categories: List<RawCategory>, config: ModelConfig): WindowPrediction {
        val scores = FloatArray(config.labels.size)
        categories.forEach { category ->
            val resolvedLabel = resolveLabel(category, config)
            val index = config.labels.indexOf(resolvedLabel)
            if (index in scores.indices) {
                scores[index] = category.score.coerceIn(0f, 1f)
            }
        }

        val noCryIndex = config.labels.indexOf("no_cry").takeIf { it >= 0 } ?: scores.lastIndex
        val noCry = scores.getOrElse(noCryIndex) { 0f }
        val cryConfidence = (1f - noCry).coerceIn(0f, 1f)

        val causeEntries = scores.indices
            .filter { it != noCryIndex }
            .mapNotNull { index ->
                Cause.fromApiLabel(config.labels.getOrNull(index))?.let { cause ->
                    cause to scores[index]
                }
            }
        val causeSum = causeEntries.sumOf { it.second.toDouble() }.toFloat()
        val (topCause, topScore) = causeEntries.maxByOrNull { it.second } ?: (null to 0f)
        val causeConfidence = if (causeSum > 1e-6f) {
            (topScore / causeSum).coerceIn(0f, 1f)
        } else {
            0f
        }
        val causeConfident = topCause != null && causeConfidence >= config.causeThreshold

        val topK = categories
            .map { category ->
                val label = resolveLabel(category, config)
                CategoryScore(
                    label = label,
                    cause = Cause.fromApiLabel(label),
                    score = category.score.coerceIn(0f, 1f)
                )
            }
            .sortedByDescending { it.score }
            .take(3)

        return WindowPrediction(
            isCry = cryConfidence >= config.cryThreshold,
            cause = if (causeConfident) topCause else null,
            causeConfidence = causeConfidence,
            cryConfidence = cryConfidence,
            topK = topK,
            causeConfident = causeConfident
        )
    }

    private fun resolveLabel(category: RawCategory, config: ModelConfig): String {
        if (category.label in config.labels) return category.label
        return config.labels.getOrNull(category.index).orEmpty().ifBlank { category.label }
    }
}
