package com.example.kidshieldapp.ml

/**
 * Sealed class representing five age bands for KidShield AI policy decisions.
 * The app only ever speaks in ranges — a raw numeric age is never exposed
 * to the user or used directly in policy decisions.
 */
sealed class AgeGroup(val label: String) {
    object Infant0To4   : AgeGroup("0–4 years")
    object Child5To8    : AgeGroup("5–8 years")
    object Preteen9To12 : AgeGroup("9–12 years")
    object Teen12To18   : AgeGroup("12–18 years")
    object Adult18To100 : AgeGroup("18+ years")

    companion object {
        /** All age groups in ascending order, useful for iteration in tests. */
        val all: List<AgeGroup> by lazy {
            listOf(Infant0To4, Child5To8, Preteen9To12, Teen12To18, Adult18To100)
        }
    }
}

/**
 * Classifies a raw estimated age (Float) into an [AgeGroup].
 *
 * Boundary thresholds — these directly affect what a real child experiences:
 *
 *   age <  5.0  → Infant  (0–4)    — most restrictive
 *   age <  9.0  → Child   (5–8)
 *   age < 13.0  → Preteen (9–12)
 *   age < 18.0  → Teen    (12–18)  — unrestricted
 *   age >= 18.0 → Adult   (18+)    — unrestricted
 *
 * Edge cases:
 *   - Negative values → Infant0To4  (fail-restrictive: can't rule out youngest)
 *   - NaN             → Infant0To4  (fail-restrictive: no valid estimate)
 *
 * This is a pure function with no Android/TFLite dependency.
 */
fun classifyAge(age: Float): AgeGroup {
    return when {
        age.isNaN() || age < 0f -> AgeGroup.Infant0To4  // fail-restrictive
        age < 5.0f  -> AgeGroup.Infant0To4
        age < 9.0f  -> AgeGroup.Child5To8
        age < 13.0f -> AgeGroup.Preteen9To12
        age < 18.0f -> AgeGroup.Teen12To18
        else        -> AgeGroup.Adult18To100
    }
}

/**
 * Maps database age category strings (e.g. "0 - 4", "5 - 8", "9 - 12", "18+")
 * directly to their corresponding [AgeGroup] instances.
 */
fun fromCategoryString(category: String?): AgeGroup {
    if (category.isNullOrBlank()) return AgeGroup.Adult18To100
    val clean = category.trim().replace(" ", "").replace("–", "-")
    return when {
        clean.contains("0-4") -> AgeGroup.Infant0To4
        clean.contains("5-8") -> AgeGroup.Child5To8
        clean.contains("9-12") -> AgeGroup.Preteen9To12
        clean.contains("12-18") -> AgeGroup.Teen12To18
        clean.contains("18") -> AgeGroup.Adult18To100
        else -> AgeGroup.Adult18To100
    }
}

