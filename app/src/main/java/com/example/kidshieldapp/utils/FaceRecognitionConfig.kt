package com.example.kidshieldapp.utils

object FaceRecognitionConfig {
    /**
     * Threshold for LVFace match similarity.
     * Values typically range from 0.0 to 1.0.
     * Adjust this value based on empirical testing.
     */
    const val LVFACE_MATCH_THRESHOLD = 0.25f
    
    /**
     * Expected model name in assets
     */
    const val LVFACE_MODEL_PATH = "lvface_2025.tflite"
}
