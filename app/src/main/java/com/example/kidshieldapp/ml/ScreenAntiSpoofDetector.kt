package com.example.kidshieldapp.ml

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import android.util.Log
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Result data class for passive screen anti-spoofing analysis.
 */
data class PassiveScreenAnalysisResult(
    val isSpoof: Boolean,
    val isMoireDetected: Boolean,
    val isBezelDetected: Boolean,
    val isGlareDetected: Boolean,
    val moireScore: Float,
    val bezelScore: Float,
    val glareScore: Float,
    val reason: String
)

/**
 * High-performance on-device detector for digital screens, video replay attacks, and display artifacts.
 *
 * Implements:
 * 1. Screen Moiré & Subpixel Grid Texture Analysis on facial skin patches.
 * 2. Device Bezel & Rectangular Display Border Detection on the camera frame.
 * 3. Screen Glass Specular Highlight & Backlight Bleed Detection.
 * 4. Planar Parallax Limitation Documentation:
 *    NOTE: A flat 2D screen possesses zero 3D depth. Monocular mobile sensors without ToF/dual-lenses
 *    cannot measure true metric depth, but flat screens lack 3D parallax during hand tremors.
 */
class ScreenAntiSpoofDetector {

    companion object {
        private const val TAG = "ScreenAntiSpoof"

        // Thresholds calibrated for mobile display detection
        private const val MOIRE_TEXTURE_THRESHOLD = 52.0f // High-frequency periodic gradient energy (raised to prevent skin texture false positives)
        private const val BEZEL_EDGE_DENSITY_THRESHOLD = 0.55f // Collinear straight edge density (tightened to reject false positives from room clutter)
        private const val GLARE_SPECULAR_RATIO_THRESHOLD = 0.08f // Fraction of harsh clipped specular pixels (raised to avoid natural skin highlight false alarms)
    }

    /**
     * Evaluates face crop and full frame for digital screen and video replay signatures.
     */
    fun evaluate(
        fullFrame: Bitmap,
        faceCrop: Bitmap,
        faceBoundingBox: RectF
    ): PassiveScreenAnalysisResult {
        // 1. Moiré / Pixel-Grid Frequency Analysis on skin regions
        val (isMoire, moireScore) = analyzeMoireTexture(faceCrop)

        // 2. Bezel / Display Border Detection on surrounding frame
        val (isBezel, bezelScore) = analyzeScreenBezel(fullFrame, faceBoundingBox)

        // 3. Specular Glare / Glass Reflection Analysis
        val (isGlare, glareScore) = analyzeSpecularGlare(faceCrop)

        val reasons = mutableListOf<String>()
        if (isMoire) reasons.add("Screen Moiré (score=%.1f > %.1f)".format(moireScore, MOIRE_TEXTURE_THRESHOLD))
        if (isBezel) reasons.add("Display Bezel (score=%.2f > %.2f)".format(bezelScore, BEZEL_EDGE_DENSITY_THRESHOLD))
        if (isGlare) reasons.add("Screen Glare (score=%.3f > %.3f)".format(glareScore, GLARE_SPECULAR_RATIO_THRESHOLD))

        val isSpoof = isMoire || isBezel || isGlare
        val finalReason = if (isSpoof) reasons.joinToString(", ") else "Natural Skin Texture"

        Log.d(TAG, "Passive Screen Analysis: isSpoof=$isSpoof [Moiré=$isMoire (%.1f), Bezel=$isBezel (%.2f), Glare=$isGlare (%.3f)] -> $finalReason".format(
            moireScore, bezelScore, glareScore
        ))

        return PassiveScreenAnalysisResult(
            isSpoof = isSpoof,
            isMoireDetected = isMoire,
            isBezelDetected = isBezel,
            isGlareDetected = isGlare,
            moireScore = moireScore,
            bezelScore = bezelScore,
            glareScore = glareScore,
            reason = finalReason
        )
    }

    /**
     * Analyzes high-frequency discrete Laplacian gradient variations in skin patches.
     * Digital displays (LCD/OLED) generate distinct high-frequency moiré patterns and
     * unnatural periodic pixelation when captured by a camera sensor.
     *
     * Samples strictly forehead and upper cheek patches to avoid eyes, eyebrows, and nostrils
     * which have natural high-contrast edges.
     */
    private fun analyzeMoireTexture(faceBitmap: Bitmap): Pair<Boolean, Float> {
        val width = faceBitmap.width
        val height = faceBitmap.height
        if (width < 32 || height < 32) return Pair(false, 0f)

        // Define skin-only patches: Forehead and Left/Right cheeks
        val patches = listOf(
            // Forehead: center X [30%..70%], Y [12%..28%]
            Pair((width * 0.30f).toInt()..(width * 0.70f).toInt(), (height * 0.12f).toInt()..(height * 0.28f).toInt()),
            // Left cheek: X [18%..36%], Y [52%..72%]
            Pair((width * 0.18f).toInt()..(width * 0.36f).toInt(), (height * 0.52f).toInt()..(height * 0.72f).toInt()),
            // Right cheek: X [64%..82%], Y [52%..72%]
            Pair((width * 0.64f).toInt()..(width * 0.82f).toInt(), (height * 0.52f).toInt()..(height * 0.72f).toInt())
        )

        var laplacianEnergySum = 0.0
        var pixelCount = 0
        var horizontalGradientDiff = 0.0
        var verticalGradientDiff = 0.0

        val step = 2 // Sample every 2nd pixel for performance
        for ((xRange, yRange) in patches) {
            val startX = max(1, xRange.first)
            val endX = min(width - 2, xRange.last)
            val startY = max(1, yRange.first)
            val endY = min(height - 2, yRange.last)

            for (y in startY until endY step step) {
                for (x in startX until endX step step) {
                    val center = getLuminance(faceBitmap.getPixel(x, y))
                    val left = getLuminance(faceBitmap.getPixel(x - 1, y))
                    val right = getLuminance(faceBitmap.getPixel(x + 1, y))
                    val top = getLuminance(faceBitmap.getPixel(x, y - 1))
                    val bottom = getLuminance(faceBitmap.getPixel(x, y + 1))

                    // 2D discrete Laplacian operator: 4 * center - (left + right + top + bottom)
                    val laplacian = abs(4 * center - (left + right + top + bottom))
                    laplacianEnergySum += laplacian
                    pixelCount++

                    if (x + 1 < width && y + 1 < height) {
                        val p0 = center
                        val pX = getLuminance(faceBitmap.getPixel(x + 1, y))
                        val pY = getLuminance(faceBitmap.getPixel(x, y + 1))
                        horizontalGradientDiff += abs(pX - p0)
                        verticalGradientDiff += abs(pY - p0)
                    }
                }
            }
        }

        if (pixelCount == 0) return Pair(false, 0f)
        val meanLaplacianEnergy = (laplacianEnergySum / pixelCount).toFloat()

        val totalGradients = horizontalGradientDiff + verticalGradientDiff
        val directionalRatio = if (totalGradients > 0) {
            abs(horizontalGradientDiff - verticalGradientDiff) / totalGradients
        } else 0.0

        // Combined Moiré Index: display screens produce high laplacian energy + strong raster alignment
        val moireIndex = meanLaplacianEnergy * (1.0f + directionalRatio.toFloat() * 1.5f)
        val isMoire = moireIndex > MOIRE_TEXTURE_THRESHOLD

        return Pair(isMoire, moireIndex)
    }

    /**
     * Inspects the full camera frame surrounding the face for high-contrast straight edges
     * consistent with a physical smartphone, tablet, or monitor bezel.
     */
    private fun analyzeScreenBezel(fullFrame: Bitmap, faceBox: RectF): Pair<Boolean, Float> {
        val frameW = fullFrame.width
        val frameH = fullFrame.height
        if (frameW < 100 || frameH < 100) return Pair(false, 0f)

        // Expand region around face (1.15x to 1.7x) to look for the outer screen border
        val marginX = faceBox.width() * 0.35f
        val marginY = faceBox.height() * 0.35f

        val searchLeft = max(0, (faceBox.left - marginX).toInt())
        val searchTop = max(0, (faceBox.top - marginY).toInt())
        val searchRight = min(frameW - 1, (faceBox.right + marginX).toInt())
        val searchBottom = min(frameH - 1, (faceBox.bottom + marginY).toInt())

        val innerLeft = faceBox.left.toInt().coerceIn(searchLeft, searchRight)
        val innerRight = faceBox.right.toInt().coerceIn(searchLeft, searchRight)
        val innerTop = faceBox.top.toInt().coerceIn(searchTop, searchBottom)
        val innerBottom = faceBox.bottom.toInt().coerceIn(searchTop, searchBottom)

        var horizontalEdgePixels = 0
        var totalHorizontalPixels = 0
        val step = 4

        // Scan the band outside the face box for sharp collinear edges (bezel)
        // 1. Top and Bottom bands (detecting horizontal bezel borders)
        for (y in listOf(searchTop until innerTop, (innerBottom + 1)..searchBottom)) {
            for (py in y step step) {
                for (px in searchLeft until searchRight step step) {
                    if (px + 1 < frameW && py + 1 < frameH) {
                        val lum = getLuminance(fullFrame.getPixel(px, py))
                        val lumY = getLuminance(fullFrame.getPixel(px, py + 1))
                        val gradY = abs(lumY - lum)
                        if (gradY > 60) horizontalEdgePixels++
                        totalHorizontalPixels++
                    }
                }
            }
        }

        var verticalEdgePixels = 0
        var totalVerticalPixels = 0
        // 2. Left and Right bands (detecting vertical bezel borders)
        for (x in listOf(searchLeft until innerLeft, (innerRight + 1)..searchRight)) {
            for (px in x step step) {
                for (py in innerTop until innerBottom step step) {
                    if (px + 1 < frameW && py + 1 < frameH) {
                        val lum = getLuminance(fullFrame.getPixel(px, py))
                        val lumX = getLuminance(fullFrame.getPixel(px + 1, py))
                        val gradX = abs(lumX - lum)
                        if (gradX > 60) verticalEdgePixels++
                        totalVerticalPixels++
                    }
                }
            }
        }

        val totalBorderPixels = totalHorizontalPixels + totalVerticalPixels
        if (totalBorderPixels == 0) return Pair(false, 0f)

        val horizDensity = if (totalHorizontalPixels > 0) horizontalEdgePixels.toFloat() / totalHorizontalPixels else 0f
        val vertDensity = if (totalVerticalPixels > 0) verticalEdgePixels.toFloat() / totalVerticalPixels else 0f
        val edgeDensity = (horizontalEdgePixels + verticalEdgePixels).toFloat() / totalBorderPixels.toFloat()

        // A physical screen has strong edges on both horizontal and vertical boundaries around the face
        val isBezel = (edgeDensity > BEZEL_EDGE_DENSITY_THRESHOLD) && (horizDensity > 0.35f && vertDensity > 0.35f)

        return Pair(isBezel, edgeDensity)
    }

    /**
     * Detects harsh, specular glass reflections and rectangular glare patches
     * characteristic of glossy mobile and computer display screens.
     */
    private fun analyzeSpecularGlare(faceBitmap: Bitmap): Pair<Boolean, Float> {
        val width = faceBitmap.width
        val height = faceBitmap.height
        if (width < 16 || height < 16) return Pair(false, 0f)

        var harshGlarePixels = 0
        var totalSampled = 0
        val step = 2

        for (y in 0 until height step step) {
            for (x in 0 until width step step) {
                val pixel = faceBitmap.getPixel(x, y)
                val r = Color.red(pixel)
                val g = Color.green(pixel)
                val b = Color.blue(pixel)

                // Pure white clipped specular reflection on glass (> 248 on all 3 RGB channels simultaneously)
                if (r >= 248 && g >= 248 && b >= 248) {
                    harshGlarePixels++
                }
                totalSampled++
            }
        }

        if (totalSampled == 0) return Pair(false, 0f)
        val glareRatio = harshGlarePixels.toFloat() / totalSampled.toFloat()
        val isGlare = glareRatio > GLARE_SPECULAR_RATIO_THRESHOLD

        return Pair(isGlare, glareRatio)
    }

    private fun getLuminance(pixel: Int): Int {
        val r = Color.red(pixel)
        val g = Color.green(pixel)
        val b = Color.blue(pixel)
        // Standard Rec. 601 luma
        return (0.299 * r + 0.587 * g + 0.114 * b).toInt()
    }
}
