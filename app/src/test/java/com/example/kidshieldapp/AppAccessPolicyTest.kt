package com.example.kidshieldapp

import com.example.kidshieldapp.ml.AgeGroup
import com.example.kidshieldapp.ml.AppAccessPolicy
import com.example.kidshieldapp.ml.AppCategory
import com.example.kidshieldapp.ml.PolicyResult
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit tests for [AppAccessPolicy.isAppAllowed] covering every
 * AgeGroup × AppCategory combination (5 × 4 = 20 assertions).
 *
 * New policy:
 *   Infant0To4    → Block everything
 *   Child5To8     → Block SOCIAL_MEDIA & E_COMMERCE,
 *                    AllowWithTimer VIDEO_STREAMING,
 *                    Allow OTHER
 *   Preteen9To12  → identical to Child5To8
 *   Teen12To18    → Allow everything
 *   Adult18To100  → Allow everything
 *
 * Runs without the real TFLite model — pure Kotlin logic only.
 */
class AppAccessPolicyTest {

    private val timerMinutes = 30 // default

    // ── Infant 0–4: block everything ────────────────────────────────

    @Test
    fun `Infant blocks SOCIAL_MEDIA`() {
        assertEquals(PolicyResult.Block, AppAccessPolicy.isAppAllowed(AgeGroup.Infant0To4, AppCategory.SOCIAL_MEDIA))
    }

    @Test
    fun `Infant blocks E_COMMERCE`() {
        assertEquals(PolicyResult.Block, AppAccessPolicy.isAppAllowed(AgeGroup.Infant0To4, AppCategory.E_COMMERCE))
    }

    @Test
    fun `Infant blocks VIDEO_STREAMING`() {
        assertEquals(PolicyResult.Block, AppAccessPolicy.isAppAllowed(AgeGroup.Infant0To4, AppCategory.VIDEO_STREAMING))
    }

    @Test
    fun `Infant blocks OTHER`() {
        assertEquals(PolicyResult.Block, AppAccessPolicy.isAppAllowed(AgeGroup.Infant0To4, AppCategory.OTHER))
    }

    // ── Child 5–8: block social + ecommerce, timer for video, allow other ──

    @Test
    fun `Child blocks SOCIAL_MEDIA`() {
        assertEquals(PolicyResult.Block, AppAccessPolicy.isAppAllowed(AgeGroup.Child5To8, AppCategory.SOCIAL_MEDIA))
    }

    @Test
    fun `Child blocks E_COMMERCE`() {
        assertEquals(PolicyResult.Block, AppAccessPolicy.isAppAllowed(AgeGroup.Child5To8, AppCategory.E_COMMERCE))
    }

    @Test
    fun `Child allows VIDEO_STREAMING with timer`() {
        assertEquals(
            PolicyResult.AllowWithTimer(timerMinutes),
            AppAccessPolicy.isAppAllowed(AgeGroup.Child5To8, AppCategory.VIDEO_STREAMING)
        )
    }

    @Test
    fun `Child allows OTHER`() {
        assertEquals(PolicyResult.Allow, AppAccessPolicy.isAppAllowed(AgeGroup.Child5To8, AppCategory.OTHER))
    }

    // ── Preteen 9–12: identical to Child 5–8 ────────────────────────

    @Test
    fun `Preteen blocks SOCIAL_MEDIA`() {
        assertEquals(PolicyResult.Block, AppAccessPolicy.isAppAllowed(AgeGroup.Preteen9To12, AppCategory.SOCIAL_MEDIA))
    }

    @Test
    fun `Preteen blocks E_COMMERCE`() {
        assertEquals(PolicyResult.Block, AppAccessPolicy.isAppAllowed(AgeGroup.Preteen9To12, AppCategory.E_COMMERCE))
    }

    @Test
    fun `Preteen allows VIDEO_STREAMING with timer`() {
        assertEquals(
            PolicyResult.AllowWithTimer(timerMinutes),
            AppAccessPolicy.isAppAllowed(AgeGroup.Preteen9To12, AppCategory.VIDEO_STREAMING)
        )
    }

    @Test
    fun `Preteen allows OTHER`() {
        assertEquals(PolicyResult.Allow, AppAccessPolicy.isAppAllowed(AgeGroup.Preteen9To12, AppCategory.OTHER))
    }

    // ── Teen 12–18: allow everything ────────────────────────────────

    @Test
    fun `Teen allows SOCIAL_MEDIA`() {
        assertEquals(PolicyResult.Allow, AppAccessPolicy.isAppAllowed(AgeGroup.Teen12To18, AppCategory.SOCIAL_MEDIA))
    }

    @Test
    fun `Teen allows E_COMMERCE`() {
        assertEquals(PolicyResult.Allow, AppAccessPolicy.isAppAllowed(AgeGroup.Teen12To18, AppCategory.E_COMMERCE))
    }

    @Test
    fun `Teen allows VIDEO_STREAMING`() {
        assertEquals(PolicyResult.Allow, AppAccessPolicy.isAppAllowed(AgeGroup.Teen12To18, AppCategory.VIDEO_STREAMING))
    }

    @Test
    fun `Teen allows OTHER`() {
        assertEquals(PolicyResult.Allow, AppAccessPolicy.isAppAllowed(AgeGroup.Teen12To18, AppCategory.OTHER))
    }

    // ── Adult 18+: allow everything ─────────────────────────────────

    @Test
    fun `Adult allows SOCIAL_MEDIA`() {
        assertEquals(PolicyResult.Allow, AppAccessPolicy.isAppAllowed(AgeGroup.Adult18To100, AppCategory.SOCIAL_MEDIA))
    }

    @Test
    fun `Adult allows E_COMMERCE`() {
        assertEquals(PolicyResult.Allow, AppAccessPolicy.isAppAllowed(AgeGroup.Adult18To100, AppCategory.E_COMMERCE))
    }

    @Test
    fun `Adult allows VIDEO_STREAMING`() {
        assertEquals(PolicyResult.Allow, AppAccessPolicy.isAppAllowed(AgeGroup.Adult18To100, AppCategory.VIDEO_STREAMING))
    }

    @Test
    fun `Adult allows OTHER`() {
        assertEquals(PolicyResult.Allow, AppAccessPolicy.isAppAllowed(AgeGroup.Adult18To100, AppCategory.OTHER))
    }

    // ── Custom timer duration test ──────────────────────────────────

    @Test
    fun `Child VIDEO_STREAMING uses custom timer duration`() {
        assertEquals(
            PolicyResult.AllowWithTimer(45),
            AppAccessPolicy.isAppAllowed(AgeGroup.Child5To8, AppCategory.VIDEO_STREAMING, timerMinutes = 45)
        )
    }

    @Test
    fun `Preteen VIDEO_STREAMING uses custom timer duration`() {
        assertEquals(
            PolicyResult.AllowWithTimer(15),
            AppAccessPolicy.isAppAllowed(AgeGroup.Preteen9To12, AppCategory.VIDEO_STREAMING, timerMinutes = 15)
        )
    }

    // ── Exhaustive matrix test ──────────────────────────────────────

    @Test
    fun `exhaustive matrix - all AgeGroup x AppCategory combinations`() {
        // Infant blocks everything
        for (cat in AppCategory.entries) {
            assertEquals(
                "Infant should block $cat",
                PolicyResult.Block,
                AppAccessPolicy.isAppAllowed(AgeGroup.Infant0To4, cat)
            )
        }

        // Child 5-8 and Preteen 9-12: identical behavior
        for (ageGroup in listOf(AgeGroup.Child5To8, AgeGroup.Preteen9To12)) {
            for (cat in AppCategory.entries) {
                val expected = when (cat) {
                    AppCategory.SOCIAL_MEDIA    -> PolicyResult.Block
                    AppCategory.E_COMMERCE      -> PolicyResult.Block
                    AppCategory.VIDEO_STREAMING -> PolicyResult.AllowWithTimer(timerMinutes)
                    AppCategory.OTHER           -> PolicyResult.Allow
                }
                assertEquals(
                    "$ageGroup + $cat should be $expected",
                    expected,
                    AppAccessPolicy.isAppAllowed(ageGroup, cat)
                )
            }
        }

        // Teen and Adult: allow everything
        for (ageGroup in listOf(AgeGroup.Teen12To18, AgeGroup.Adult18To100)) {
            for (cat in AppCategory.entries) {
                assertEquals(
                    "$ageGroup should allow $cat",
                    PolicyResult.Allow,
                    AppAccessPolicy.isAppAllowed(ageGroup, cat)
                )
            }
        }
    }
}
