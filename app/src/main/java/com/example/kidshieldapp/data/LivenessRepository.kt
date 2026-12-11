package com.example.kidshieldapp.data

import android.graphics.Bitmap
import androidx.camera.core.ImageProxy
import com.example.kidshieldapp.ml.FaceDetectionResult
import com.example.kidshieldapp.ml.YoloFaceDetector
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions

import com.example.kidshieldapp.utils.BitmapUtils

class LivenessRepository(private val yoloDetector: YoloFaceDetector) {
    
    private val mlKitOptions = FaceDetectorOptions.Builder()
        .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
        .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
        .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
        .build()

    private val mlKitDetector = FaceDetection.getClient(mlKitOptions)

    fun isYoloReady(): Boolean = yoloDetector.isReady()

    fun detectFaceYolo(bitmap: Bitmap): FaceDetectionResult? {
        return yoloDetector.detect(bitmap).maxByOrNull { it.confidence }
    }

    @androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
    fun processFrame(imageProxy: ImageProxy, onResult: (Bitmap?, FaceDetectionResult?, com.google.mlkit.vision.face.Face?, Int) -> Unit) {
        val mediaImage = imageProxy.image ?: run {
            imageProxy.close()
            return
        }
        val rotationDegrees = imageProxy.imageInfo.rotationDegrees
        val image = InputImage.fromMediaImage(mediaImage, rotationDegrees)
        
        mlKitDetector.process(image)
            .addOnSuccessListener { faces ->
                val faceCount = faces.size
                val face = faces.firstOrNull()
                
                var finalBitmap: Bitmap? = null
                var croppedBitmap: Bitmap? = null
                var finalYoloResult: FaceDetectionResult? = null

                if (face != null || yoloDetector.isReady()) {
                    val fullBitmap = BitmapUtils.imageProxyToBitmap(imageProxy)
                    finalBitmap = fullBitmap
                    
                    val frameWidth = fullBitmap.width
                    val frameHeight = fullBitmap.height

                    if (yoloDetector.isReady()) {
                        val detections = yoloDetector.detect(fullBitmap)
                        finalYoloResult = detections.maxByOrNull { it.confidence }
                        // YOLO results are now in the correct coordinate system of the rotated bitmap
                        if (finalYoloResult != null) {
                            finalYoloResult = finalYoloResult.copy(frameWidth = frameWidth, frameHeight = frameHeight)
                        }
                    }
                    
                    if (finalYoloResult == null && face != null) {
                        val box = face.boundingBox
                        val bufferW = imageProxy.width.toFloat()
                        val bufferH = imageProxy.height.toFloat()
                        
                        // Transform ML Kit box from landscape buffer to portrait coordinates
                        val rotatedBox = when (rotationDegrees) {
                            270 -> {
                                android.graphics.RectF(
                                    box.top.toFloat(), 
                                    bufferW - box.right, 
                                    box.bottom.toFloat(), 
                                    bufferW - box.left
                                )
                            }
                            90 -> {
                                android.graphics.RectF(
                                    bufferH - box.bottom, 
                                    box.left.toFloat(), 
                                    bufferH - box.top, 
                                    box.right.toFloat()
                                )
                            }
                            else -> android.graphics.RectF(box)
                        }

                        finalYoloResult = FaceDetectionResult(
                            rotatedBox, 
                            1.0f, 
                            "Face",
                            frameWidth,
                            frameHeight
                        )
                    }

                    // Crop face for recognition, but keep full bitmap for other purposes if needed
                    if (finalYoloResult != null) {
                        // Add a small padding (10%) to the crop to ensure the model sees the whole face
                        val padding = finalYoloResult.boundingBox.width() * 0.1f
                        val paddedBox = android.graphics.RectF(
                            finalYoloResult.boundingBox.left - padding,
                            finalYoloResult.boundingBox.top - padding,
                            finalYoloResult.boundingBox.right + padding,
                            finalYoloResult.boundingBox.bottom + padding
                        )
                        croppedBitmap = BitmapUtils.cropFace(fullBitmap, paddedBox)
                    }
                }
                
                // Pass the cropped bitmap for recognition, but we still have the ML Kit face object
                // which was detected on the full (un-cropped) image buffer.
                onResult(croppedBitmap ?: finalBitmap, finalYoloResult, face, faceCount)
            }
            .addOnFailureListener {
                onResult(null, null, null, 0)
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    }

    fun close() {
        mlKitDetector.close()
    }
}
