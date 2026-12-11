package com.example.kidshieldapp.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.util.Log
import com.example.kidshieldapp.utils.Constants
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.support.common.ops.NormalizeOp
import org.tensorflow.lite.support.image.ImageProcessor
import org.tensorflow.lite.support.image.TensorImage
import org.tensorflow.lite.support.image.ops.ResizeOp
import kotlin.math.max
import kotlin.math.min

data class FaceDetectionResult(
    val boundingBox: RectF,
    val confidence: Float,
    val label: String = "Face",
    val frameWidth: Int = 0,
    val frameHeight: Int = 0
)

class YoloFaceDetector(context: Context) {
    private var interpreter: Interpreter? = null
    private val inputSize = Constants.YOLO_INPUT_SIZE

    init {
        try {
            val model = TensorFlowLiteHelper.loadModelFile(context, Constants.YOLO_MODEL_PATH)
            interpreter = TensorFlowLiteHelper.createInterpreter(model)
            Log.d("YoloFaceDetector", "Model loaded successfully")
        } catch (e: Exception) {
            Log.e("YoloFaceDetector", "Error loading model: ${e.message}")
        }
    }

    fun isReady(): Boolean = interpreter != null

    fun detect(bitmap: Bitmap): List<FaceDetectionResult> {
        val interp = interpreter ?: return emptyList()

        // 1. Preprocess
        val imageProcessor = ImageProcessor.Builder()
            .add(ResizeOp(inputSize, inputSize, ResizeOp.ResizeMethod.BILINEAR))
            .add(NormalizeOp(0f, 255f))
            .build()
        
        var tensorImage = TensorImage(interp.getInputTensor(0).dataType())
        tensorImage.load(bitmap)
        tensorImage = imageProcessor.process(tensorImage)

        // 2. Inference
        val outputTensor = interp.getOutputTensor(0)
        val outputShape = outputTensor.shape() // Usually [1, 5, 8400] or [1, 8400, 5]
        
        val detections = if (outputShape[1] < outputShape[2]) {
            // Case: [1, 5, 8400]
            val outputBuffer = Array(1) { Array(outputShape[1]) { FloatArray(outputShape[2]) } }
            interp.run(tensorImage.buffer, outputBuffer)
            parseYoloOutput(outputBuffer[0], bitmap.width, bitmap.height, isTransposed = true)
        } else {
            // Case: [1, 8400, 5]
            val outputBuffer = Array(1) { Array(outputShape[1]) { FloatArray(outputShape[2]) } }
            interp.run(tensorImage.buffer, outputBuffer)
            parseYoloOutput(outputBuffer[0], bitmap.width, bitmap.height, isTransposed = false)
        }

        return applyNMS(detections)
    }

    private fun parseYoloOutput(output: Array<FloatArray>, imgW: Int, imgH: Int, isTransposed: Boolean): List<FaceDetectionResult> {
        val results = mutableListOf<FaceDetectionResult>()
        val numElements = if (isTransposed) output[0].size else output.size
        
        var maxConfFound = 0f
        
        for (i in 0 until numElements) {
            val confidence = if (isTransposed) output[4][i] else output[i][4]
            if (confidence > maxConfFound) maxConfFound = confidence
            
            // Lowered threshold to 0.20f to catch more faces in difficult lighting
            if (confidence > 0.20f) {
                val xc = if (isTransposed) output[0][i] else output[i][0]
                val yc = if (isTransposed) output[1][i] else output[i][1]
                val w = if (isTransposed) output[2][i] else output[i][2]
                val h = if (isTransposed) output[3][i] else output[i][3]
                
                val xCenter = xc * imgW / inputSize
                val yCenter = yc * imgH / inputSize
                val width = w * imgW / inputSize
                val height = h * imgH / inputSize
                
                results.add(FaceDetectionResult(
                    RectF(xCenter - width/2, yCenter - height/2, xCenter + width/2, yCenter + height/2),
                    confidence,
                    "Face",
                    imgW,
                    imgH
                ))
            }
        }
        
        if (results.isEmpty()) {
            Log.d("YoloFaceDetector", "No face found. Highest confidence in frame: $maxConfFound")
        }

        return results
    }

    private fun applyNMS(detections: List<FaceDetectionResult>): List<FaceDetectionResult> {
        if (detections.isEmpty()) return emptyList()
        
        val sortedDetections = detections.sortedByDescending { it.confidence }.toMutableList()
        val selectedDetections = mutableListOf<FaceDetectionResult>()
        
        while (sortedDetections.isNotEmpty()) {
            val best = sortedDetections.removeAt(0)
            selectedDetections.add(best)
            
            val iterator = sortedDetections.iterator()
            while (iterator.hasNext()) {
                val current = iterator.next()
                if (calculateIoU(best.boundingBox, current.boundingBox) > 0.45f) {
                    iterator.remove()
                }
            }
        }
        return selectedDetections
    }

    private fun calculateIoU(rect1: RectF, rect2: RectF): Float {
        val left = max(rect1.left, rect2.left)
        val top = max(rect1.top, rect2.top)
        val right = min(rect1.right, rect2.right)
        val bottom = min(rect1.bottom, rect2.bottom)
        
        if (left >= right || top >= bottom) return 0f
        
        val intersectionArea = (right - left) * (bottom - top)
        val rect1Area = (rect1.right - rect1.left) * (rect1.bottom - rect1.top)
        val rect2Area = (rect2.right - rect2.left) * (rect2.bottom - rect2.top)
        
        return intersectionArea / (rect1Area + rect2Area - intersectionArea)
    }

    fun close() {
        interpreter?.close()
        interpreter = null
    }
}
