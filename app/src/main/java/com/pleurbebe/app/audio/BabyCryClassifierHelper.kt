package com.pleurbebe.app.audio

import android.content.Context
import com.google.mediapipe.tasks.audio.audioclassifier.AudioClassifier
import com.google.mediapipe.tasks.audio.audioclassifier.AudioClassifierResult
import com.google.mediapipe.tasks.audio.core.RunningMode
import com.google.mediapipe.tasks.components.containers.AudioData
import com.google.mediapipe.tasks.core.BaseOptions
import com.pleurbebe.app.model.Cause
import com.pleurbebe.app.model.RawCategory
import com.pleurbebe.app.model.WindowPrediction
import java.io.Closeable
import java.io.IOException

class ModelMissingException : IOException("Modèle TFLite absent des assets.")

class ModelLoadException(cause: Throwable) :
    IOException("Impossible de charger le modèle TFLite.", cause)

/**
 * Enveloppe MediaPipe AudioClassifier.
 *
 * Le modèle est un TFLite unique YAMNet + tête Dense, avec métadonnées
 * AudioProperties (16 kHz, mono). L'inférence est réalisée en mode
 * AUDIO_CLIPS sur des fenêtres de 15 600 échantillons.
 */
class BabyCryClassifierHelper(
    context: Context,
    private val config: ModelConfig = ModelConfigLoader.load(context)
) : Closeable {

    private val classifier: AudioClassifier

    init {
        try {
            context.assets.open(AudioConfig.MODEL_ASSET).close()
        } catch (exception: IOException) {
            throw ModelMissingException()
        }

        if (config.sampleRate != AudioConfig.SAMPLE_RATE ||
            config.windowSamples != AudioConfig.WINDOW_SAMPLES
        ) {
            throw ModelLoadException(
                IllegalArgumentException(
                    "Configuration audio incompatible : la capture est fixée à " +
                        "${AudioConfig.SAMPLE_RATE} Hz et ${AudioConfig.WINDOW_SAMPLES} échantillons."
                )
            )
        }

        val requiredLabels = Cause.entries.map { it.apiLabel } + "no_cry"
        if (config.labels.size != requiredLabels.size ||
            !config.labels.containsAll(requiredLabels)
        ) {
            throw ModelLoadException(
                IllegalArgumentException(
                    "Labels inattendus dans model_config.json : ${config.labels}. " +
                        "Attendu : $requiredLabels."
                )
            )
        }

        val created = try {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath(AudioConfig.MODEL_ASSET)
                .build()
            val options = AudioClassifier.AudioClassifierOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.AUDIO_CLIPS)
                .setMaxResults(config.labels.size)
                .setScoreThreshold(0f)
                .build()
            AudioClassifier.createFromOptions(context, options)
        } catch (exception: Exception) {
            throw ModelLoadException(exception)
        }

        classifier = created
    }

    fun classify(window: FloatArray): WindowPrediction {
        require(window.size == config.windowSamples) {
            "Fenêtre de ${window.size} échantillons au lieu de ${config.windowSamples}."
        }

        val format = AudioData.AudioDataFormat.builder()
            .setNumOfChannels(1)
            .setSampleRate(config.sampleRate.toFloat())
            .build()
        val audioData = AudioData.create(format, window.size)
        audioData.load(window)

        val result: AudioClassifierResult = classifier.classify(audioData)
        val categories = extractCategories(result)
        check(categories.isNotEmpty()) { "Le modèle n'a retourné aucune catégorie." }
        return PredictionMapper.map(categories, config)
    }

    private fun extractCategories(result: AudioClassifierResult): List<RawCategory> {
        return result.classificationResults()
            .firstOrNull()
            ?.classifications()
            ?.firstOrNull()
            ?.categories()
            ?.map { category ->
                RawCategory(
                    label = category.categoryName().orEmpty(),
                    score = category.score(),
                    index = category.index()
                )
            }
            .orEmpty()
    }

    override fun close() {
        classifier.close()
    }
}
