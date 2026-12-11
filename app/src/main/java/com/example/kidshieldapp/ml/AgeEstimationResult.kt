package com.example.kidshieldapp.ml

/**
 * Result of the MiVOLO age estimation pipeline.
 *
 * @property rawAge The estimated numeric age (e.g., 21.0, 7.5).
 * @property ageGroup The classified age band (e.g., 18+ years, 5–8 years).
 * @property confidence 0.0–1.0 confidence score for the estimation.
 */
data class AgeEstimationResult(
    val ageGroup: AgeGroup,
    val confidence: Float = 1.0f
)
