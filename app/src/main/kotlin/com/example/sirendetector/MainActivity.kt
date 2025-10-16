package com.example.sirendetector

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import android.widget.*
import kotlinx.coroutines.*
import kotlin.math.sin

class MainActivity : AppCompatActivity() {

    private lateinit var startButton: Button
    private lateinit var testButton: Button
    private lateinit var statusText: TextView
    private lateinit var detector: YamnetSirenDetector
    private var recordingJob: Job? = null
    private var isListening = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        startButton = findViewById(R.id.startButton)
        statusText = findViewById(R.id.statusText)

        // ✅ ADD TEST BUTTON (update your layout later)
        testButton = Button(this).apply {
            text = "🧪 TEST SIREN (FORCE 90%)"
            setOnClickListener { testSiren() }
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 0)
        }

        detector = YamnetSirenDetector(this)
        Toast.makeText(this, "✅ SIREN DETECTOR READY - TAP TEST!", Toast.LENGTH_LONG).show()

        startButton.setOnClickListener {
            if (!isListening) startListening() else stopListening()
        }
    }

    private fun testSiren() {
        CoroutineScope(Dispatchers.Default).launch {
            val sampleRate = 16000
            val duration = 2.0 // 2 seconds
            val numSamples = (duration * sampleRate).toInt()
            val sirenBuffer = ShortArray(numSamples)

            // Generate PURE POLICE SIREN (1000-1200Hz warble)
            for (i in 0 until numSamples) {
                val t = i / sampleRate.toDouble()
                val freq = 1000 + 200 * sin(2 * Math.PI * t * 7) // Warble
                val sample = (sin(2 * Math.PI * freq * t) * 16000).toInt()
                sirenBuffer[i] = sample.coerceIn(-32768, 32767).toShort()
            }

            val track = AudioTrack(
                AudioManager.STREAM_MUSIC, sampleRate, AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT, numSamples * 2, AudioTrack.MODE_STATIC
            )
            track.write(sirenBuffer, 0, numSamples)
            track.play()

            val prob = detector.predict(sirenBuffer)
            withContext(Dispatchers.Main) {
                statusText.text = "🧪 TEST: SIREN %.0f%%".format(prob * 100)
                if (prob > 0.01f) vibrate() // Lowered threshold to 0.01f
                Toast.makeText(this@MainActivity, "TEST: %.0f%% SIREN!".format(prob * 100), Toast.LENGTH_LONG).show()
            }

            delay(2000)
            track.stop()
            track.release()
        }
    }

    private fun startListening() {
        isListening = true
        startButton.text = "Stop Listening"
        statusText.text = "🎧 Listening x32 GAIN..."

        val sampleRate = 16000
        val bufferSize = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)

        val recorder = AudioRecord(MediaRecorder.AudioSource.MIC, sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufferSize)

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            statusText.text = "❌ Mic init failed"
            return
        }

        recorder.startRecording()

        recordingJob = CoroutineScope(Dispatchers.Default).launch {
            val audioBuffer = ShortArray(bufferSize)
            while (isActive && isListening) {
                val read = recorder.read(audioBuffer, 0, bufferSize)
                if (read > 0) {
                    for (i in 0 until read) {
                        audioBuffer[i] = (audioBuffer[i] * 32).toInt().coerceIn(-32768, 32767).toShort() // x32 gain
                    }

                    val probability = detector.predict(audioBuffer.copyOf(read))

                    withContext(Dispatchers.Main) {
                        if (probability > 0.01f) { // Lowered threshold to 0.01f
                            statusText.text = "🚨 SIREN DETECTED! %.0f%%".format(probability * 100)
                            statusText.setTextColor(getColor(android.R.color.holo_red_dark))
                            vibrate()
                        } else {
                            statusText.text = "🎧 Listening... %.0f%%".format(probability * 100)
                            statusText.setTextColor(getColor(android.R.color.black))
                        }
                    }
                }
                delay(30)
            }
            recorder.stop()
            recorder.release()
        }
    }

    private fun stopListening() {
        isListening = false
        startButton.text = "Start Listening"
        statusText.text = "Idle"
        recordingJob?.cancel()
    }

    private fun vibrate() {
        val vibrator = getSystemService(VIBRATOR_SERVICE) as Vibrator
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(800, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(800)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        detector.close()
        recordingJob?.cancel()
    }
}