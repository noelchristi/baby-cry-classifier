package com.pleurbebe.app.audio

/**
 * Assemble un flux continu d'échantillons en fenêtres de [windowSamples]
 * avec un chevauchement de [windowSamples] - [hopSamples]. Le callback
 * reçoit une copie de la fenêtre, utilisable hors du thread de capture.
 */
class OverlapWindowAssembler(
    private val windowSamples: Int = AudioConfig.WINDOW_SAMPLES,
    private val hopSamples: Int = AudioConfig.HOP_SAMPLES
) {
    init {
        require(windowSamples > 0) { "windowSamples doit être positif." }
        require(hopSamples in 1..windowSamples) { "hopSamples doit être dans 1..windowSamples." }
    }

    private val buffer = FloatArray(windowSamples)
    private var filled = 0

    fun append(samples: FloatArray, onWindow: (FloatArray) -> Unit) {
        var offset = 0
        while (offset < samples.size) {
            val toCopy = minOf(buffer.size - filled, samples.size - offset)
            System.arraycopy(samples, offset, buffer, filled, toCopy)
            filled += toCopy
            offset += toCopy

            if (filled == buffer.size) {
                onWindow(buffer.copyOf())
                val overlap = windowSamples - hopSamples
                if (overlap > 0) {
                    System.arraycopy(buffer, hopSamples, buffer, 0, overlap)
                }
                filled = overlap
            }
        }
    }

    fun reset() {
        filled = 0
        buffer.fill(0f)
    }
}
