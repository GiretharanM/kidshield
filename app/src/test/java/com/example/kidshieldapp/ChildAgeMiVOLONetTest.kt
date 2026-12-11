package com.example.kidshieldapp

import com.example.kidshieldapp.ml.AgeGroup
import com.example.kidshieldapp.ml.ChildAgeMiVOLONet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileInputStream

class ChildAgeMiVOLONetTest {

    private fun loadModel(): ChildAgeMiVOLONet {
        val candidates = listOf(
            File("app/src/main/assets/mivolo_child_age_weights.bin"),
            File("src/main/assets/mivolo_child_age_weights.bin"),
            File("build/intermediates/assets/debug/mivolo_child_age_weights.bin")
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: throw IllegalStateException("Model weights file not found in test search paths")

        return FileInputStream(file).use { stream ->
            ChildAgeMiVOLONet.loadFromStream(stream)
        }
    }

    @Test
    fun testModelLoadsSuccessfully() {
        val model = loadModel()
        assertNotNull(model)
    }

    @Test
    fun testInferenceWithZeroVector() {
        val model = loadModel()
        val dummyEmbedding = FloatArray(512) { 0f }
        val prediction = model.predict(dummyEmbedding)
        assertNotNull(prediction)
        assertEquals(4, prediction!!.probabilities.size)
        assertTrue(prediction.continuousAge >= 0f)
        assertTrue(prediction.confidence in 0f..1f)
    }

    @Test
    fun testInvalidEmbeddingSize() {
        val model = loadModel()
        val invalidEmbedding = FloatArray(256) { 0f }
        val prediction = model.predict(invalidEmbedding)
        assertEquals(null, prediction)
    }
}
