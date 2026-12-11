package com.example.kidshieldapp.camera

import android.graphics.*
import androidx.camera.core.ImageProxy
import java.io.ByteArrayOutputStream

object ImageUtils {
    @androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
    fun imageProxyToBitmap(imageProxy: ImageProxy): Bitmap? {
        val bitmap = imageProxy.toBitmap()
        val rotationDegrees = imageProxy.imageInfo.rotationDegrees
        if (rotationDegrees == 0) return bitmap

        val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    fun cropFace(bitmap: Bitmap, rect: RectF): Bitmap? {
        return try {
            val width = rect.width()
            val height = rect.height()
            val centerX = rect.centerX()
            val centerY = rect.centerY()
            
            // Make it square
            val size = if (width > height) width else height
            val halfSize = (size * 1.1f) / 2f // Add a little extra margin
            
            val left = (centerX - halfSize).toInt().coerceIn(0, bitmap.width - 1)
            val top = (centerY - halfSize).toInt().coerceIn(0, bitmap.height - 1)
            val right = (centerX + halfSize).toInt().coerceIn(left + 1, bitmap.width)
            val bottom = (centerY + halfSize).toInt().coerceIn(top + 1, bitmap.height)
            
            val cropW = right - left
            val cropH = bottom - top
            
            Bitmap.createBitmap(bitmap, left, top, cropW, cropH)
        } catch (e: Exception) {
            null
        }
    }
}
