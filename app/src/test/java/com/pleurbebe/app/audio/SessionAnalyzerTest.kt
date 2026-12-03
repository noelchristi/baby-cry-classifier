package com.pleurbebe.app.audio

import com.pleurbebe.app.model.CategoryScore
import com.pleurbebe.app.model.Cause
import com.pleurbebe.app.model.WindowPrediction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionAnalyzerTest {

    private val config = ModelConfig(cryThreshold = 0.65f, causeThreshold = 0.65f)

    private fun prediction(
        isCry: Boolean,
        cause: Cause?,
        causeConfidence: Float = 0.8f,
        cryConfidence: Float = 0.9f
    ) = WindowPrediction(
        isCry = isCry,
        cause = cause,
        causeConfidence = causeConfidence,
        cryConfidence = cryConfidence,
        topK = emptyList(),
        causeConfident = cause != null
    )

    @Test
    fun `majorite de pleurs valide la session`() {
        val result = SessionAnalyzer.analyze(
            listOf(
                prediction(true, Cause.HUNGRY),
                prediction(true, Cause.HUNGRY),
                prediction(false, null, cryConfidence = 0.2f)
            ),
            config
        )
        assertTrue(result.isCry)
        assertEquals(Cause.HUNGRY, result.cause)
        assertEquals(3, result.windowCount)
    }

    @Test
    fun `majorite de calme ne declenche pas de pleur`() {
        val result = SessionAnalyzer.analyze(
            listOf(
                prediction(true, Cause.HUNGRY),
                prediction(false, null, cryConfidence = 0.1f),
                prediction(false, null, cryConfidence = 0.1f)
            ),
            config
        )
        assertFalse(result.isCry)
        assertNull(result.cause)
    }

    @Test
    fun `sans majorite de cause la cause reste incertaine`() {
        val result = SessionAnalyzer.analyze(
            listOf(
                prediction(true, Cause.HUNGRY),
                prediction(true, Cause.TIRED),
                prediction(true, Cause.DISCOMFORT)
            ),
            config
        )
        assertTrue(result.isCry)
        assertNull(result.cause)
    }
}
