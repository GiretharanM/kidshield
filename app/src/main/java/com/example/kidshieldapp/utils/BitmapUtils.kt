package com.example.kidshieldapp.utils

import android.content.Context
import android.graphics.*
import androidx.camera.core.ImageProxy
import java.io.File
import java.io.FileOutputStream

object BitmapUtils {

    @androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
    fun imageProxyToBitmap(imageProxy: ImageProxy): Bitmap {
        val bitmap = imageProxy.toBitmap()
        val rotationDegrees = imageProxy.imageInfo.rotationDegrees
        if (rotationDegrees == 0) return bitmap

        val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    fun saveBitmap(context: Context, bitmap: Bitmap, fileName: String): String? {
        val file = File(context.filesDir, fileName)
        return try {
            file.parentFile?.let { if (!it.exists()) it.mkdirs() }
            val out = FileOutputStream(file)
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            out.flush()
            out.close()
            file.absolutePath
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun loadBitmap(path: String): Bitmap? {
        return BitmapFactory.decodeFile(path)
    }

    fun cropFace(bitmap: Bitmap, rect: RectF): Bitmap? {
        return try {
            val left = rect.left.toInt().coerceIn(0, bitmap.width - 1)
            val top = rect.top.toInt().coerceIn(0, bitmap.height - 1)
            val width = rect.width().toInt().coerceIn(1, bitmap.width - left)
            val height = rect.height().toInt().coerceIn(1, bitmap.height - top)
            Bitmap.createBitmap(bitmap, left, top, width, height)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
