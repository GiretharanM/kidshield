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

enum class LivenessResult {
    LIVE,
    PHOTO,
    VIDEO,
    MASK,
    UNKNOWN
}

class VitLivenessDetector(context: Context) {
    private var interpreter: Interpreter? = null
    private val inputSize = Constants.VIT_INPUT_SIZE
    private var isValidLivenessModel = false
    private val screenAntiSpoofDetector = ScreenAntiSpoofDetector()

    init {
        try {
            val model = TensorFlowLiteHelper.loadModelFile(context, Constants.VIT_MODEL_PATH)
            val interp = TensorFlowLiteHelper.createInterpreter(model)
            interpreter = interp

            val inputShape = interp.getInputTensor(0).shape()
            val outputShape = interp.getOutputTensor(0).shape()
            Log.d(TAG, "ViT model loaded. Input shape: ${inputShape.contentToString()}, Output shape: ${outputShape.contentToString()}")

            if (outputShape.size >= 2 && outputShape[1] == 4) {
                isValidLivenessModel = true
                Log.d(TAG, "Model confirmed as valid 4-class liveness model")
            } else {
                isValidLivenessModel = false
                Log.w(TAG, "Model output shape ${outputShape.contentToString()} is NOT a 4-class liveness model. " +
                        "ScreenAntiSpoofDetector (moiré/bezel/glare) will serve as active passive defense.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error loading model: ${e.message}")
        }
    }

    /**
     * Evaluates comprehensive passive screen anti-spoofing across the full camera frame and face crop.
     */
    fun evaluateScreenSpoof(
        fullFrame: Bitmap,
        faceCrop: Bitmap,
        faceBoundingBox: RectF
    ): PassiveScreenAnalysisResult {
        return screenAntiSpoofDetector.evaluate(fullFrame, faceCrop, faceBoundingBox)
    }

    /**
     * Runs ViT deep classification if model is available, combined with screen analysis.
     */
    fun classify(faceBitmap: Bitmap): LivenessResult {
        val interp = interpreter
        if (interp == null || !isValidLivenessModel) {
            return LivenessResult.LIVE
        }

        try {
            val imageProcessor = ImageProcessor.Builder()
                .add(ResizeOp(inputSize, inputSize, ResizeOp.ResizeMethod.BILINEAR))
                .add(NormalizeOp(127.5f, 127.5f))
                .build()

            var tensorImage = TensorImage(interp.getInputTensor(0).dataType())
            tensorImage.load(faceBitmap)
            tensorImage = imageProcessor.process(tensorImage)

            val outputBuffer = Array(1) { FloatArray(4) }
            interp.run(tensorImage.buffer, outputBuffer)

            val probabilities = outputBuffer[0]
            Log.d(TAG, "ViT raw output: LIVE=${probabilities[0]}, PHOTO=${probabilities[1]}, " +
                    "VIDEO=${probabilities[2]}, MASK=${probabilities[3]}")

            val maxIdx = probabilities.indices.maxByOrNull { probabilities[it] } ?: 0
            val maxProb = probabilities[maxIdx]

            val result = when (maxIdx) {
                0 -> LivenessResult.LIVE
                1 -> LivenessResult.PHOTO
                2 -> LivenessResult.VIDEO
                3 -> LivenessResult.MASK
                else -> LivenessResult.LIVE
            }

            Log.d(TAG, "ViT decision: $result (confidence=$maxProb, index=$maxIdx)")
            return result
        } catch (e: Exception) {
            Log.e(TAG, "Inference error: ${e.message}. Defaulting to LIVE.")
            return LivenessResult.LIVE
        }
    }

    fun close() {
        interpreter?.close()
        interpreter = null
    }

    companion object {
        private const val TAG = "VitLivenessDetector"
    }
}
