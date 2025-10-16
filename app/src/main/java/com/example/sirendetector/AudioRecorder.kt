package com.example.sirendetector

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlin.concurrent.thread

/**
 * Captures short audio frames from the mic and passes them to a callback.
 */
class AudioRecorder(
    private val sampleRate: Int = 16000,            // 16 kHz mono
    private val frameDurationMs: Int = 2000,        // 2-second chunks
    private val onAudioFrame: (ShortArray) -> Unit  // called for each frame
) {
    private var isRecording = false
    private var recordThread: Thread? = null

    private val bufferSize = AudioRecord.getMinBufferSize(
        sampleRate,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT
    )

    private val recorder = AudioRecord(
        MediaRecorder.AudioSource.MIC,
        sampleRate,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
        bufferSize
    )

    fun start() {
        if (isRecording) return
        isRecording = true
        recorder.startRecording()

        recordThread = thread(start = true) {
            val buffer = ShortArray(sampleRate * frameDurationMs / 1000)
            while (isRecording) {
                val read = recorder.read(buffer, 0, buffer.size)
                if (read > 0) onAudioFrame(buffer.copyOf(read))
            }
        }
    }

    fun stop() {
        if (!isRecording) return
        isRecording = false
        try {
            recorder.stop()
        } finally {
            recordThread?.join()
        }
    }
}
