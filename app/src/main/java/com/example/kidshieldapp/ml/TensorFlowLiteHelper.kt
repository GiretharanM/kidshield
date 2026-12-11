package com.example.kidshieldapp.ml

import android.content.Context
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

object TensorFlowLiteHelper {
    fun loadModelFile(context: Context, modelPath: String): MappedByteBuffer {
        val fileDescriptor = context.assets.openFd(modelPath)
        val inputStream = FileInputStream(fileDescriptor.fileDescriptor)
        val fileChannel = inputStream.channel
        val startOffset = fileDescriptor.startOffset
        val declaredLength = fileDescriptor.length
        return fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength)
    }

    fun createInterpreter(modelBuffer: MappedByteBuffer, numThreads: Int = 4): Interpreter {
        val options = Interpreter.Options().apply {
            setNumThreads(numThreads)
        }
        return Interpreter(modelBuffer, options)
    }
}
