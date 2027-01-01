package com.ra.petik.core.dsp.detector

enum class Signal { Quiet, Settling, Noisy, Clipped, Unstable, Ambiguous, Periodic }

data class Pitch(
    val signal: Signal,
    val levelDb: Double,
    val hz: Double? = null,
    val periodicity: Double = 0.0,
    val attack: Boolean = false,
)

interface PitchDetector {
    fun reset(sampleRate: Int, sensitivity: Int? = null)

    // Consume one consecutive 10 ms PCM16 block. Null means the window isn't full yet.
    fun process(block: ShortArray): Pitch?
}
