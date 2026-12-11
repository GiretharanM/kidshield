package com.example.kidshieldapp.utils

import kotlin.math.sqrt

object EmbeddingComparator {
    
    fun calculateCosineSimilarity(embeddingA: FloatArray, embeddingB: FloatArray): Float {
        var dotProduct = 0.0f
        var normA = 0.0f
        var normB = 0.0f
        for (i in embeddingA.indices) {
            dotProduct += embeddingA[i] * embeddingB[i]
            normA += embeddingA[i] * embeddingA[i]
            normB += embeddingB[i] * embeddingB[i]
        }
        return dotProduct / (sqrt(normA) * sqrt(normB))
    }

    fun isMatch(similarity: Float): Boolean {
        return similarity >= 0.75f
    }
}
