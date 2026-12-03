package com.pleurbebe.app.model

/**
 * Causes possibles d'un pleur, dans l'ordre exact des 5 premières sorties
 * du modèle entraîné. Le label `apiLabel` est celui embarqué dans les
 * métadonnées TFLite et dans model_config.json.
 */
enum class Cause(val apiLabel: String) {
    HUNGRY("hungry"),
    TIRED("tired"),
    BELLY_PAIN("belly_pain"),
    BURPING("burping"),
    DISCOMFORT("discomfort");

    companion object {
        private val byLabel = entries.associateBy { it.apiLabel }

        fun fromApiLabel(label: String?): Cause? = label?.let { byLabel[it] }
    }
}
