package com.example.kidshieldapp

import com.example.kidshieldapp.ml.AgeGroup
import com.example.kidshieldapp.ml.classifyAge
import com.example.kidshieldapp.ml.fromCategoryString
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit tests for [classifyAge] covering all five age bands
 * with boundary values at each transition point.
 *
 * Runs without the real TFLite model — pure Kotlin logic only.
 */
class AgeGroupTest {

    // ── Infant 0–4 (age < 5.0) ──────────────────────────────────────

    @Test
    fun `classify 0 as Infant`() {
        assertEquals(AgeGroup.Infant0To4, classifyAge(0.0f))
    }

    @Test
    fun `classify 2_5 as Infant`() {
        assertEquals(AgeGroup.Infant0To4, classifyAge(2.5f))
    }

    @Test
    fun `classify 4_9 as Infant — just below Child boundary`() {
        assertEquals(AgeGroup.Infant0To4, classifyAge(4.9f))
    }

    @Test
    fun `classify 4_99 as Infant — epsilon below boundary`() {
        assertEquals(AgeGroup.Infant0To4, classifyAge(4.99f))
    }

    // ── Child 5–8 (5.0 ≤ age < 9.0) ────────────────────────────────

    @Test
    fun `classify 5_0 as Child — exact boundary`() {
        assertEquals(AgeGroup.Child5To8, classifyAge(5.0f))
    }

    @Test
    fun `classify 6_5 as Child`() {
        assertEquals(AgeGroup.Child5To8, classifyAge(6.5f))
    }

    @Test
    fun `classify 8_9 as Child — just below Preteen boundary`() {
        assertEquals(AgeGroup.Child5To8, classifyAge(8.9f))
    }

    @Test
    fun `classify 8_99 as Child — epsilon below boundary`() {
        assertEquals(AgeGroup.Child5To8, classifyAge(8.99f))
    }

    // ── Preteen 9–12 (9.0 ≤ age < 13.0) ────────────────────────────

    @Test
    fun `classify 9_0 as Preteen — exact boundary`() {
        assertEquals(AgeGroup.Preteen9To12, classifyAge(9.0f))
    }

    @Test
    fun `classify 10_5 as Preteen`() {
        assertEquals(AgeGroup.Preteen9To12, classifyAge(10.5f))
    }

    @Test
    fun `classify 12_9 as Preteen — just below Teen boundary`() {
        assertEquals(AgeGroup.Preteen9To12, classifyAge(12.9f))
    }

    @Test
    fun `classify 12_99 as Preteen — epsilon below boundary`() {
        assertEquals(AgeGroup.Preteen9To12, classifyAge(12.99f))
    }

    // ── Teen 12–18 (13.0 ≤ age < 18.0) ─────────────────────────────

    @Test
    fun `classify 13_0 as Teen — exact boundary`() {
        assertEquals(AgeGroup.Teen12To18, classifyAge(13.0f))
    }

    @Test
    fun `classify 15_0 as Teen`() {
        assertEquals(AgeGroup.Teen12To18, classifyAge(15.0f))
    }

    @Test
    fun `classify 17_9 as Teen — just below Adult boundary`() {
        assertEquals(AgeGroup.Teen12To18, classifyAge(17.9f))
    }

    @Test
    fun `classify 17_99 as Teen — epsilon below boundary`() {
        assertEquals(AgeGroup.Teen12To18, classifyAge(17.99f))
    }

    // ── Adult 18+ (age ≥ 18.0) ──────────────────────────────────────

    @Test
    fun `classify 18_0 as Adult — exact boundary`() {
        assertEquals(AgeGroup.Adult18To100, classifyAge(18.0f))
    }

    @Test
    fun `classify 25_0 as Adult`() {
        assertEquals(AgeGroup.Adult18To100, classifyAge(25.0f))
    }

    @Test
    fun `classify 50_0 as Adult`() {
        assertEquals(AgeGroup.Adult18To100, classifyAge(50.0f))
    }

    @Test
    fun `classify 100_0 as Adult`() {
        assertEquals(AgeGroup.Adult18To100, classifyAge(100.0f))
    }

    // ── Edge cases (fail-restrictive) ───────────────────────────────

    @Test
    fun `classify negative age as Infant — fail-restrictive`() {
        assertEquals(AgeGroup.Infant0To4, classifyAge(-5.0f))
        assertEquals(AgeGroup.Infant0To4, classifyAge(-0.01f))
    }

    @Test
    fun `classify NaN as Infant — fail-restrictive`() {
        assertEquals(AgeGroup.Infant0To4, classifyAge(Float.NaN))
    }

    // ── Boundary pair tests (transition points) ─────────────────────

    @Test
    fun `boundary pair 4_9 vs 5_0 — Infant to Child transition`() {
        assertEquals(AgeGroup.Infant0To4, classifyAge(4.9f))
        assertEquals(AgeGroup.Child5To8, classifyAge(5.0f))
    }

    @Test
    fun `boundary pair 8_9 vs 9_0 — Child to Preteen transition`() {
        assertEquals(AgeGroup.Child5To8, classifyAge(8.9f))
        assertEquals(AgeGroup.Preteen9To12, classifyAge(9.0f))
    }

    @Test
    fun `boundary pair 12_9 vs 13_0 — Preteen to Teen transition`() {
        assertEquals(AgeGroup.Preteen9To12, classifyAge(12.9f))
        assertEquals(AgeGroup.Teen12To18, classifyAge(13.0f))
    }

    @Test
    fun `boundary pair 17_9 vs 18_0 — Teen to Adult transition`() {
        assertEquals(AgeGroup.Teen12To18, classifyAge(17.9f))
        assertEquals(AgeGroup.Adult18To100, classifyAge(18.0f))
    }

    // ── Label verification ──────────────────────────────────────────

    @Test
    fun `all age groups have correct labels`() {
        assertEquals("0–4 years", AgeGroup.Infant0To4.label)
        assertEquals("5–8 years", AgeGroup.Child5To8.label)
        assertEquals("9–12 years", AgeGroup.Preteen9To12.label)
        assertEquals("12–18 years", AgeGroup.Teen12To18.label)
        assertEquals("18+ years", AgeGroup.Adult18To100.label)
    }

    @Test
    fun `companion all list contains exactly five groups`() {
        assertEquals(5, AgeGroup.all.size)
        assertEquals(AgeGroup.Infant0To4, AgeGroup.all[0])
        assertEquals(AgeGroup.Child5To8, AgeGroup.all[1])
        assertEquals(AgeGroup.Preteen9To12, AgeGroup.all[2])
        assertEquals(AgeGroup.Teen12To18, AgeGroup.all[3])
        assertEquals(AgeGroup.Adult18To100, AgeGroup.all[4])
    }

    // ── fromCategoryString verification ─────────────────────────────

    @Test
    fun `fromCategoryString maps 0-4 formats to Infant0To4`() {
        assertEquals(AgeGroup.Infant0To4, fromCategoryString("0 - 4"))
        assertEquals(AgeGroup.Infant0To4, fromCategoryString("0-4"))
        assertEquals(AgeGroup.Infant0To4, fromCategoryString("0 - 4 yrs"))
        assertEquals(AgeGroup.Infant0To4, fromCategoryString("0–4"))
    }

    @Test
    fun `fromCategoryString maps 5-8 formats to Child5To8`() {
        assertEquals(AgeGroup.Child5To8, fromCategoryString("5 - 8"))
        assertEquals(AgeGroup.Child5To8, fromCategoryString("5-8"))
        assertEquals(AgeGroup.Child5To8, fromCategoryString("5 - 8 yrs"))
    }

    @Test
    fun `fromCategoryString maps 9-12 formats to Preteen9To12`() {
        assertEquals(AgeGroup.Preteen9To12, fromCategoryString("9 - 12"))
        assertEquals(AgeGroup.Preteen9To12, fromCategoryString("9-12"))
        assertEquals(AgeGroup.Preteen9To12, fromCategoryString("9 - 12 yrs"))
    }

    @Test
    fun `fromCategoryString maps 18+ and unknown to Adult18To100`() {
        assertEquals(AgeGroup.Adult18To100, fromCategoryString("18+"))
        assertEquals(AgeGroup.Adult18To100, fromCategoryString("18"))
        assertEquals(AgeGroup.Adult18To100, fromCategoryString("Adult"))
        assertEquals(AgeGroup.Adult18To100, fromCategoryString(""))
        assertEquals(AgeGroup.Adult18To100, fromCategoryString(null))
    }
}
