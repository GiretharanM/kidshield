package com.example.kidshieldapp.ml

/**
 * App categories monitored by KidShield AI.
 *
 * **Migration note**: `GAMING` was removed in the policy rewrite.
 * Apps previously classified as GAMING will now fall into [OTHER]
 * and be allowed by default.
 *
 * Categories:
 * - [SOCIAL_MEDIA] — Instagram, Facebook, Twitter/X
 * - [E_COMMERCE]   — Flipkart, Amazon
 * - [VIDEO_STREAMING] — YouTube
 * - [OTHER] — everything not explicitly classified above
 */
enum class AppCategory {
    SOCIAL_MEDIA,
    E_COMMERCE,
    VIDEO_STREAMING,
    OTHER
}

/**
 * The result of a policy check — one of three outcomes.
 *
 * - [Allow]  — the app may be used without restriction.
 * - [Block]  — the app must not be opened.
 * - [AllowWithTimer] — the app may be used, but only for the
 *   specified [durationMinutes]; after that, the child is
 *   returned to the home screen automatically.
 */
sealed class PolicyResult {
    /** App is unconditionally allowed. */
    data object Allow : PolicyResult()

    /** App is unconditionally blocked. */
    data object Block : PolicyResult()

    /**
     * App is allowed for a limited time only.
     * @param durationMinutes Parent-configured time limit in minutes.
     */
    data class AllowWithTimer(val durationMinutes: Int) : PolicyResult()
}

/**
 * Pure-Kotlin access policy based on age group and app category.
 *
 * ## Policy matrix (new — replaces the old GAMING-based logic)
 *
 * | Age Group     | SOCIAL_MEDIA | E_COMMERCE | VIDEO_STREAMING          | OTHER |
 * |---------------|-------------|------------|--------------------------|-------|
 * | Infant 0–4    | Block       | Block      | Block                    | Block |
 * | Child 5–8     | Block       | Block      | AllowWithTimer(duration) | Allow |
 * | Preteen 9–12  | Block       | Block      | AllowWithTimer(duration) | Allow |
 * | Teen 12–18    | Allow       | Allow      | Allow                    | Allow |
 * | Adult 18+     | Allow       | Allow      | Allow                    | Allow |
 *
 * **Key behavioral change**: 5–8 and 9–12 are now treated identically.
 * GAMING category was removed; previously-GAMING apps map to OTHER (allowed).
 *
 * **Uncategorized apps** (OTHER): allowed for all age groups except 0–4,
 * since the diagram only names Social Media, E-Commerce, and Video
 * Streaming as monitored categories.
 */
object AppAccessPolicy {

    /**
     * Default timer duration used when no parent-configured value is available.
     * In production, pass the value from [ParentControlTimer.getSavedDuration].
     */
    private const val DEFAULT_TIMER_MINUTES = 30

    /**
     * Evaluates whether an app in [appCategory] should be allowed for a
     * child in [ageGroup].
     *
     * @param ageGroup      the child's estimated age band
     * @param appCategory   the category of the requested app
     * @param timerMinutes  parent-configured streaming duration (only used
     *                      when the result would be [PolicyResult.AllowWithTimer])
     * @return one of [PolicyResult.Allow], [PolicyResult.Block], or
     *         [PolicyResult.AllowWithTimer]
     */
    fun isAppAllowed(
        ageGroup: AgeGroup,
        appCategory: AppCategory,
        timerMinutes: Int = DEFAULT_TIMER_MINUTES
    ): PolicyResult {
        return when (ageGroup) {
            // 0–4: block everything — most restrictive, no exceptions
            AgeGroup.Infant0To4 -> PolicyResult.Block

            // 5–8 and 9–12: identical policy
            AgeGroup.Child5To8,
            AgeGroup.Preteen9To12 -> when (appCategory) {
                AppCategory.SOCIAL_MEDIA    -> PolicyResult.Block
                AppCategory.E_COMMERCE      -> PolicyResult.Block
                AppCategory.VIDEO_STREAMING -> PolicyResult.AllowWithTimer(timerMinutes)
                AppCategory.OTHER           -> PolicyResult.Allow
            }

            // 12–18 and 18+: unrestricted
            AgeGroup.Teen12To18,
            AgeGroup.Adult18To100 -> PolicyResult.Allow
        }
    }
}
