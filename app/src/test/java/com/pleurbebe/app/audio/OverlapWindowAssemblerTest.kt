package com.pleurbebe.app.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class OverlapWindowAssemblerTest {

    @Test
    fun `emet une fenetre puis la suivante avec le chevauchement`() {
        val windows = mutableListOf<FloatArray>()
        val assembler = OverlapWindowAssembler(windowSamples = 6, hopSamples = 3)

        assembler.append(floatArrayOf(1f, 2f, 3f, 4f, 5f, 6f)) { windows.add(it) }
        assertEquals(1, windows.size)
        assertArrayEquals(floatArrayOf(1f, 2f, 3f, 4f, 5f, 6f), windows[0], 0.001f)

        assembler.append(floatArrayOf(7f, 8f, 9f)) { windows.add(it) }
        assertEquals(2, windows.size)
        assertArrayEquals(floatArrayOf(4f, 5f, 6f, 7f, 8f, 9f), windows[1], 0.001f)
    }

    @Test
    fun `conserve les echantillons partiels entre deux appels`() {
        val windows = mutableListOf<FloatArray>()
        val assembler = OverlapWindowAssembler(windowSamples = 6, hopSamples = 3)

        assembler.append(floatArrayOf(1f, 2f, 3f, 4f, 5f, 6f)) { windows.add(it) }
        assembler.append(floatArrayOf(7f, 8f, 9f)) { windows.add(it) }
        assembler.append(floatArrayOf(10f, 11f)) { windows.add(it) }
        assertEquals(2, windows.size)

        assembler.append(floatArrayOf(12f)) { windows.add(it) }
        assertEquals(3, windows.size)
        assertArrayEquals(floatArrayOf(7f, 8f, 9f, 10f, 11f, 12f), windows[2], 0.001f)
    }
}
