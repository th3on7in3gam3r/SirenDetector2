package com.example.sirendetector

import android.content.Context
import android.util.Log
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

class YamnetSirenDetector(context: Context) {

    private val interpreter: Interpreter
    private val labels: List<String>

    companion object {
        private const val TAG = "YAMNET_DEBUG"
        private const val MODEL_PATH = "yamnet.tflite"
        private const val LABEL_PATH = "labels.txt"
        private const val REQUIRED_LENGTH = 15600
        private const val NUM_CLASSES = 521
        private const val SIREN_INDEX = 317  // ✅ LOCKED: Police car (siren)
    }

    init {
        val modelBuffer = loadModelFile(context, MODEL_PATH)
        interpreter = Interpreter(modelBuffer)

        labels = context.assets.open(LABEL_PATH).bufferedReader().readLines()
            .drop(1).take(NUM_CLASSES)
            .map { it.split(",").last().trim() }

        Log.d(TAG, "✅ LOCKED SIREN = $SIREN_INDEX = '${labels[SIREN_INDEX]}'")
        Log.d(TAG, "✅ Model ready! Play siren NOW!")
    }

    private fun loadModelFile(context: Context, modelName: String): MappedByteBuffer {
        val fd = context.assets.openFd(modelName)
        val input = FileInputStream(fd.fileDescriptor)
        val channel = input.channel
        return channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
    }

    fun predict(frame: ShortArray): Float {
        // x8 MIC GAIN BOOST!
        val boosted = ShortArray(frame.size) { i ->
            (frame[i] * 8).toInt().coerceIn(-32768, 32767).toShort()
        }

        val floats = FloatArray(boosted.size) { boosted[it] / 32768f }
        val waveform = FloatArray(REQUIRED_LENGTH)
        if (floats.size >= REQUIRED_LENGTH) {
            val start = (floats.size - REQUIRED_LENGTH) / 2
            System.arraycopy(floats, start, waveform, 0, REQUIRED_LENGTH)
        } else {
            val padLeft = (REQUIRED_LENGTH - floats.size) / 2
            for (i in floats.indices) {
                waveform[i + padLeft] = floats[i]
            }
        }

        val inputTensor = arrayOf(waveform)
        val outputTensor = Array(1) { FloatArray(NUM_CLASSES) }

        interpreter.run(inputTensor, outputTensor)

        // ✅ GET SIREN 317
        val sirenProb = outputTensor[0][SIREN_INDEX]

        val top3 = outputTensor[0]
            .mapIndexed { idx, valProb -> idx to valProb }
            .sortedByDescending { it.second }
            .take(3)
            .joinToString { "${labels[it.first]} ${(it.second * 100).toInt()}%" }

        Log.d(TAG, "🏆 TOP 3: $top3")
        Log.d(TAG, "🚨 SIREN 317: ${(sirenProb * 100).toInt()}%")

        return sirenProb.coerceIn(0f, 1f)
    }

    fun close() {
        interpreter.close()
    }
}