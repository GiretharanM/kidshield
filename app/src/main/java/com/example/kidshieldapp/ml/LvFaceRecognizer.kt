package com.example.kidshieldapp.ml

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.kidshieldapp.utils.Constants
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.support.common.ops.NormalizeOp
import org.tensorflow.lite.support.image.ImageProcessor
import org.tensorflow.lite.support.image.TensorImage
import org.tensorflow.lite.support.image.ops.ResizeOp

class LvFaceRecognizer(context: Context) {
    private var interpreter: Interpreter? = null
    private val inputSize = Constants.LVFACE_INPUT_SIZE

    init {
        try {
            val model = TensorFlowLiteHelper.loadModelFile(context, Constants.LVFACE_MODEL_PATH)
            interpreter = TensorFlowLiteHelper.createInterpreter(model)
        } catch (e: Exception) {
            Log.e("LvFaceRecognizer", "Error loading model: ${e.message}")
        }
    }

    fun extractEmbedding(faceBitmap: Bitmap): FloatArray? {
        val interp = interpreter ?: return null

        try {
            val imageProcessor = ImageProcessor.Builder()
                .add(ResizeOp(inputSize, inputSize, ResizeOp.ResizeMethod.BILINEAR))
                .add(NormalizeOp(127.5f, 127.5f))
                .build()

            var tensorImage = TensorImage(interp.getInputTensor(0).dataType())
            tensorImage.load(faceBitmap)
            tensorImage = imageProcessor.process(tensorImage)

            val outputShape = interp.getOutputTensor(0).shape() // {1, 512}
            val outputBuffer = Array(1) { FloatArray(outputShape[1]) }
            interp.run(tensorImage.buffer, outputBuffer)

            return l2Normalize(outputBuffer[0])
        } catch (e: Exception) {
            Log.e("LvFaceRecognizer", "Inference error: ${e.message}")
            return null
        }
    }

    private fun l2Normalize(vector: FloatArray): FloatArray {
        var sum = 0f
        for (v in vector) sum += v * v
        val norm = kotlin.math.sqrt(sum)
        if (norm > 0) {
            for (i in vector.indices) vector[i] /= norm
        }
        return vector
    }

    fun close() {
        interpreter?.close()
        interpreter = null
    }
}
