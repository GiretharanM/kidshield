package com.example.kidshieldapp.ml

import android.content.Context
import android.util.Log
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.max

/**
 * Result produced by [ChildAgeMiVOLONet].
 */
data class ChildAgePrediction(
    val ageGroup: AgeGroup,
    val continuousAge: Float,
    val probabilities: FloatArray,
    val confidence: Float
)

/**
 * Lightweight, on-device neural network for child age estimation.
 * Trained specifically on the UTKFace dataset for child age bands:
 * - 0–4 years (Infant / Toddler)
 * - 5–8 years (Young Child)
 * - 9–12 years (Preteen)
 * - 18+ years (Adult)
 *
 * Uses fused BatchNorm weights for ultra-low latency (< 0.2 ms on Android CPUs).
 */
class ChildAgeMiVOLONet(
    private val w1: FloatArray,  // 256 * 512
    private val b1: FloatArray,  // 256
    private val w2: FloatArray,  // 128 * 256
    private val b2: FloatArray,  // 128
    private val w3: FloatArray,  // 64 * 128
    private val b3: FloatArray,  // 64
    private val w4: FloatArray,  // 4 * 64 (classification head)
    private val b4: FloatArray,  // 4
    private val wReg: FloatArray,// 1 * 64 (continuous age regression head)
    private val bReg: FloatArray // 1
) {

    /**
     * Executes forward inference on a 512-dimensional face embedding.
     */
    fun predict(embedding: FloatArray): ChildAgePrediction? {
        if (embedding.size != 512) {
            logW("Embedding size mismatch: expected 512, got ${embedding.size}")
            return null
        }

        // Layer 1: Linear(512 -> 256) + ReLU
        val h1 = FloatArray(256)
        for (i in 0 until 256) {
            var sum = b1[i]
            val rowOffset = i * 512
            for (j in 0 until 512) {
                sum += w1[rowOffset + j] * embedding[j]
            }
            h1[i] = max(0f, sum)
        }

        // Layer 2: Linear(256 -> 128) + ReLU
        val h2 = FloatArray(128)
        for (i in 0 until 128) {
            var sum = b2[i]
            val rowOffset = i * 256
            for (j in 0 until 256) {
                sum += w2[rowOffset + j] * h1[j]
            }
            h2[i] = max(0f, sum)
        }

        // Layer 3: Linear(128 -> 64) + ReLU
        val h3 = FloatArray(64)
        for (i in 0 until 64) {
            var sum = b3[i]
            val rowOffset = i * 128
            for (j in 0 until 128) {
                sum += w3[rowOffset + j] * h2[j]
            }
            h3[i] = max(0f, sum)
        }

        // Classification Head: Linear(64 -> 4)
        val logits = FloatArray(4)
        for (i in 0 until 4) {
            var sum = b4[i]
            val rowOffset = i * 64
            for (j in 0 until 64) {
                sum += w4[rowOffset + j] * h3[j]
            }
            logits[i] = sum
        }

        // Continuous Age Regression Head: Linear(64 -> 1)
        var regSum = bReg[0]
        for (j in 0 until 64) {
            regSum += wReg[j] * h3[j]
        }
        val continuousAge = max(0f, regSum)

        // Softmax over 4 classes
        val maxLogit = logits.maxOrNull() ?: 0f
        var expSum = 0f
        val probs = FloatArray(4)
        for (i in 0 until 4) {
            probs[i] = exp((logits[i] - maxLogit).toDouble()).toFloat()
            expSum += probs[i]
        }
        if (expSum > 0f) {
            for (i in 0 until 4) {
                probs[i] /= expSum
            }
        }

        val bestClassIndex = probs.indices.maxByOrNull { probs[it] } ?: 3
        val ageGroup = when (bestClassIndex) {
            0 -> AgeGroup.Infant0To4
            1 -> AgeGroup.Child5To8
            2 -> AgeGroup.Preteen9To12
            else -> AgeGroup.Adult18To100
        }

        val confidence = probs[bestClassIndex]

        return ChildAgePrediction(
            ageGroup = ageGroup,
            continuousAge = continuousAge,
            probabilities = probs,
            confidence = confidence
        )
    }

    companion object {
        private const val TAG = "ChildAgeMiVOLONet"
        private const val MAGIC = "MIV2"

        private fun logD(msg: String) {
            try { Log.d(TAG, msg) } catch (_: Throwable) { println("[$TAG] $msg") }
        }

        private fun logW(msg: String) {
            try { Log.w(TAG, msg) } catch (_: Throwable) { System.err.println("[$TAG] WARN: $msg") }
        }

        private fun logE(msg: String, e: Throwable? = null) {
            try { Log.e(TAG, msg, e) } catch (_: Throwable) { System.err.println("[$TAG] ERROR: $msg ${e?.message ?: ""}") }
        }

        /**
         * Loads trained weights from an asset binary file.
         */
        fun loadFromAsset(context: Context, assetPath: String): ChildAgeMiVOLONet? {
            return try {
                context.assets.open(assetPath).use { stream ->
                    loadFromStream(stream)
                }
            } catch (e: Exception) {
                logE("Failed to load child age weights from '$assetPath': ${e.message}", e)
                null
            }
        }

        /**
         * Loads trained weights from an [InputStream].
         */
        fun loadFromStream(inputStream: InputStream): ChildAgeMiVOLONet {
            val bytes = inputStream.readBytes()
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

            val magicBytes = ByteArray(4)
            buffer.get(magicBytes)
            val magic = String(magicBytes)
            require(magic == MAGIC) { "Invalid model header: expected $MAGIC, found $magic" }

            fun readLayer(expectedIn: Int, expectedOut: Int): Pair<FloatArray, FloatArray> {
                val inDim = buffer.int
                val outDim = buffer.int
                require(inDim == expectedIn && outDim == expectedOut) {
                    "Layer dimension mismatch: expected ($expectedIn -> $expectedOut), got ($inDim -> $outDim)"
                }
                val weights = FloatArray(outDim * inDim)
                buffer.asFloatBuffer().get(weights)
                buffer.position(buffer.position() + outDim * inDim * 4)

                val bias = FloatArray(outDim)
                buffer.asFloatBuffer().get(bias)
                buffer.position(buffer.position() + outDim * 4)

                return Pair(weights, bias)
            }

            val (w1, b1) = readLayer(512, 256)
            val (w2, b2) = readLayer(256, 128)
            val (w3, b3) = readLayer(128, 64)
            val (w4, b4) = readLayer(64, 4)
            val (wReg, bReg) = readLayer(64, 1)

            logD("ChildAgeMiVOLONet weights successfully loaded (${bytes.size} bytes)")
            return ChildAgeMiVOLONet(w1, b1, w2, b2, w3, b3, w4, b4, wReg, bReg)
        }
    }
}
