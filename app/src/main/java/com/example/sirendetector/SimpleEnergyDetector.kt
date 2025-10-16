package com.example.sirendetector

import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Very simple "loudness" detector (no ML) so Phase 1 builds and runs.
 * Returns a number roughly 0..1 based on energy (dB).
 */
class SimpleEnergyDetector {
    fun predict(frame: ShortArray): Float {
        if (frame.isEmpty()) return 0f
        val rms = sqrt(frame.map { it * it }.average())
        // Convert to dB; guard divide-by-zero
        val db = 20 * log10((rms + 1e-6) / Short.MAX_VALUE)
        // Normalize roughly from [-100..0] dB to [0..1]
        return (((db + 100) / 100.0).coerceIn(0.0, 1.0)).toFloat()
    }
}
