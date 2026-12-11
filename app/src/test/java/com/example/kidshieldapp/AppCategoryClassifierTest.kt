package com.example.kidshieldapp

import com.example.kidshieldapp.ml.AppCategory
import com.example.kidshieldapp.ml.AppCategoryClassifier
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit tests for [AppCategoryClassifier.classifyApp] verifying every
 * explicitly-listed package name and the fallback to [AppCategory.OTHER].
 */
class AppCategoryClassifierTest {

    // ── SOCIAL_MEDIA ────────────────────────────────────────────────

    @Test
    fun `Instagram is SOCIAL_MEDIA`() {
        assertEquals(AppCategory.SOCIAL_MEDIA, AppCategoryClassifier.classifyApp("com.instagram.android"))
    }

    @Test
    fun `Facebook is SOCIAL_MEDIA`() {
        assertEquals(AppCategory.SOCIAL_MEDIA, AppCategoryClassifier.classifyApp("com.facebook.katana"))
    }

    @Test
    fun `Twitter X is SOCIAL_MEDIA`() {
        assertEquals(AppCategory.SOCIAL_MEDIA, AppCategoryClassifier.classifyApp("com.twitter.android"))
    }

    // ── E_COMMERCE ──────────────────────────────────────────────────

    @Test
    fun `Flipkart is E_COMMERCE`() {
        assertEquals(AppCategory.E_COMMERCE, AppCategoryClassifier.classifyApp("com.flipkart.android"))
    }

    @Test
    fun `Amazon is E_COMMERCE`() {
        assertEquals(AppCategory.E_COMMERCE, AppCategoryClassifier.classifyApp("in.amazon.mShop.android.shopping"))
    }

    // ── VIDEO_STREAMING ─────────────────────────────────────────────

    @Test
    fun `YouTube is VIDEO_STREAMING`() {
        assertEquals(AppCategory.VIDEO_STREAMING, AppCategoryClassifier.classifyApp("com.google.android.youtube"))
    }

    // ── OTHER (fallback) ────────────────────────────────────────────

    @Test
    fun `Chrome is OTHER`() {
        assertEquals(AppCategory.OTHER, AppCategoryClassifier.classifyApp("com.android.chrome"))
    }

    @Test
    fun `Calculator is OTHER`() {
        assertEquals(AppCategory.OTHER, AppCategoryClassifier.classifyApp("com.google.android.calculator"))
    }

    @Test
    fun `WhatsApp is OTHER`() {
        assertEquals(AppCategory.OTHER, AppCategoryClassifier.classifyApp("com.whatsapp"))
    }

    @Test
    fun `Empty package name is OTHER`() {
        assertEquals(AppCategory.OTHER, AppCategoryClassifier.classifyApp(""))
    }

    @Test
    fun `Random string is OTHER`() {
        assertEquals(AppCategory.OTHER, AppCategoryClassifier.classifyApp("com.unknown.random.app"))
    }

    // ── Case sensitivity ────────────────────────────────────────────

    @Test
    fun `package names are case-sensitive - uppercase does not match`() {
        // Package names on Android are always lowercase, but verify
        // the classifier doesn't accidentally match a wrong case
        assertEquals(AppCategory.OTHER, AppCategoryClassifier.classifyApp("com.Instagram.Android"))
    }
}
