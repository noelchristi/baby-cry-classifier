package com.pleurbebe.app.audio

import com.pleurbebe.app.model.Cause
import com.pleurbebe.app.model.RawCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PredictionMapperTest {

    private val config = ModelConfig(
        cryThreshold = 0.65f,
        causeThreshold = 0.65f
    )

    private fun categories(vararg values: Pair<String, Float>): List<RawCategory> {
        return values.mapIndexed { index, pair ->
            RawCategory(label = pair.first, score = pair.second, index = index)
        }
    }

    @Test
    fun `p cry vaut un moins p no cry et la cause est renormalisee`() {
        val result = PredictionMapper.map(
            categories(
                "hungry" to 0.50f,
                "tired" to 0.10f,
                "belly_pain" to 0.10f,
                "burping" to 0.10f,
                "discomfort" to 0.00f,
                "no_cry" to 0.20f
            ),
            config
        )

        assertTrue(result.isCry)
        assertEquals(0.80f, result.cryConfidence, 0.001f)
        assertEquals(0.625f, result.causeConfidence, 0.001f)
        assertNull(result.cause)
        assertFalse(result.causeConfident)
    }

    @Test
    fun `une cause au dessus du seuil est retenue`() {
        val result = PredictionMapper.map(
            categories(
                "hungry" to 0.70f,
                "tired" to 0.05f,
                "belly_pain" to 0.05f,
                "burping" to 0.05f,
                "discomfort" to 0.05f,
                "no_cry" to 0.10f
            ),
            config
        )

        assertTrue(result.isCry)
        assertEquals(Cause.HUNGRY, result.cause)
        assertTrue(result.causeConfident)
        assertEquals(0.70f / 0.90f, result.causeConfidence, 0.001f)
    }

    @Test
    fun `un no cry eleve ne declenche pas de pleur`() {
        val result = PredictionMapper.map(
            categories(
                "hungry" to 0.05f,
                "tired" to 0.05f,
                "belly_pain" to 0.03f,
                "burping" to 0.03f,
                "discomfort" to 0.04f,
                "no_cry" to 0.80f
            ),
            config
        )

        assertFalse(result.isCry)
        assertEquals(0.20f, result.cryConfidence, 0.001f)
    }

    @Test
    fun `top k est trie et limite a trois elements`() {
        val result = PredictionMapper.map(
            categories(
                "hungry" to 0.10f,
                "tired" to 0.60f,
                "belly_pain" to 0.05f,
                "burping" to 0.03f,
                "discomfort" to 0.02f,
                "no_cry" to 0.20f
            ),
            config
        )

        assertEquals(3, result.topK.size)
        assertEquals("tired", result.topK[0].label)
        assertEquals("no_cry", result.topK[1].label)
        assertEquals("hungry", result.topK[2].label)
    }
}
