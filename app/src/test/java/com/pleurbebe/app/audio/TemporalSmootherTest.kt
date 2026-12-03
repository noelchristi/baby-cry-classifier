package com.pleurbebe.app.audio

import com.pleurbebe.app.model.Cause
import com.pleurbebe.app.model.WindowPrediction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TemporalSmootherTest {

    private fun prediction(
        isCry: Boolean,
        cause: Cause?,
        causeConfidence: Float = 0.8f,
        cryConfidence: Float = 0.9f
    ): WindowPrediction = WindowPrediction(
        isCry = isCry,
        cause = cause,
        causeConfidence = causeConfidence,
        cryConfidence = cryConfidence,
        topK = emptyList(),
        causeConfident = cause != null
    )

    @Test
    fun `deux fenetres sur trois suffisent pour valider un pleur`() {
        val smoother = TemporalSmoother(windowSize = 3, minHits = 2)

        assertFalse(smoother.add(prediction(true, Cause.HUNGRY)).stable)
        assertFalse(smoother.add(prediction(true, Cause.HUNGRY)).stable)

        val result = smoother.add(prediction(false, null, cryConfidence = 0.2f))
        assertTrue(result.stable)
        assertTrue(result.isCry)
        assertEquals(Cause.HUNGRY, result.cause)
    }

    @Test
    fun `une fenetre sur trois ne suffit pas`() {
        val smoother = TemporalSmoother(windowSize = 3, minHits = 2)

        assertFalse(smoother.add(prediction(true, Cause.HUNGRY)).stable)
        assertFalse(smoother.add(prediction(false, null, cryConfidence = 0.1f)).stable)

        val result = smoother.add(prediction(false, null, cryConfidence = 0.1f))
        assertTrue(result.stable)
        assertFalse(result.isCry)
        assertNull(result.cause)
    }

    @Test
    fun `la cause majoritaire est retenue avec sa confiance moyenne`() {
        val smoother = TemporalSmoother(windowSize = 3, minHits = 2)

        smoother.add(prediction(true, Cause.HUNGRY, causeConfidence = 0.8f))
        smoother.add(prediction(true, Cause.HUNGRY, causeConfidence = 0.7f))
        val result = smoother.add(prediction(true, Cause.TIRED, causeConfidence = 0.95f))

        assertTrue(result.stable)
        assertTrue(result.isCry)
        assertEquals(Cause.HUNGRY, result.cause)
        assertEquals(0.75f, result.causeConfidence, 0.001f)
    }

    @Test
    fun `sans majorite de cause la cause reste incertaine`() {
        val smoother = TemporalSmoother(windowSize = 3, minHits = 2)

        smoother.add(prediction(true, Cause.HUNGRY))
        smoother.add(prediction(true, Cause.TIRED))
        val result = smoother.add(prediction(true, Cause.DISCOMFORT))

        assertTrue(result.stable)
        assertTrue(result.isCry)
        assertNull(result.cause)
        assertEquals(0f, result.causeConfidence, 0.001f)
    }

    @Test
    fun `une seule cause connue sur trois ne suffit pas`() {
        val smoother = TemporalSmoother(windowSize = 3, minHits = 2)

        smoother.add(prediction(true, Cause.HUNGRY))
        smoother.add(prediction(true, null))
        val result = smoother.add(prediction(true, null))

        assertTrue(result.stable)
        assertTrue(result.isCry)
        assertNull(result.cause)
    }

    @Test
    fun `reset vide l historique`() {
        val smoother = TemporalSmoother(windowSize = 3, minHits = 2)

        smoother.add(prediction(true, Cause.HUNGRY))
        smoother.add(prediction(true, Cause.HUNGRY))
        smoother.reset()

        val result = smoother.add(prediction(true, Cause.HUNGRY))
        assertFalse(result.stable)
    }
}
