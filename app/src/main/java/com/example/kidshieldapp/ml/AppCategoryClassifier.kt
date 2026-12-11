package com.example.kidshieldapp.ml

/**
 * Classifies an Android app by its package name into an [AppCategory].
 *
 * This is a pure Kotlin lookup function with no Android dependencies,
 * making it trivially unit-testable.
 *
 * To add a new monitored app, simply add its package name to the
 * appropriate list below.
 */
object AppCategoryClassifier {

    private val socialMediaPackages = setOf(
        "com.instagram.android",
        "com.facebook.katana",
        "com.twitter.android"
    )

    private val eCommercePackages = setOf(
        "com.flipkart.android",
        "in.amazon.mShop.android.shopping"
    )

    private val videoStreamingPackages = setOf(
        "com.google.android.youtube"
    )

    /**
     * Returns the [AppCategory] for the given [packageName].
     *
     * Lookup priority: SOCIAL_MEDIA > E_COMMERCE > VIDEO_STREAMING > OTHER.
     * Unknown packages are classified as [AppCategory.OTHER].
     */
    fun classifyApp(packageName: String): AppCategory {
        return when (packageName) {
            in socialMediaPackages    -> AppCategory.SOCIAL_MEDIA
            in eCommercePackages      -> AppCategory.E_COMMERCE
            in videoStreamingPackages -> AppCategory.VIDEO_STREAMING
            else                      -> AppCategory.OTHER
        }
    }
}
