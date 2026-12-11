package com.example.kidshieldapp.utils

import kotlin.math.sqrt

object FaceEmbeddingComparator {

    /**
     * Calculates cosine similarity between two face embeddings.
     * 
     * Formula: (A · B) / (||A|| * ||B||)
     */
    fun calculateCosineSimilarity(vectorA: FloatArray, vectorB: FloatArray): Float {
        if (vectorA.size != vectorB.size) return 0f

        var dotProduct = 0.0
        var normA = 0.0
        var normB = 0.0

        for (i in vectorA.indices) {
            dotProduct += vectorA[i] * vectorB[i]
            normA += vectorA[i] * vectorA[i]
            normB += vectorB[i] * vectorB[i]
        }

        val denominator = sqrt(normA) * sqrt(normB)
        
        return if (denominator > 0) {
            (dotProduct / denominator).toFloat()
        } else {
            0f
        }
    }
}
