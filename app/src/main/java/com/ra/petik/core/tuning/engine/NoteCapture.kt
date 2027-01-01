package com.ra.petik.core.tuning.engine

import com.ra.petik.core.dsp.detector.Pitch
import com.ra.petik.core.dsp.detector.Signal
import com.ra.petik.core.tuning.model.StringTarget
import com.ra.petik.core.tuning.model.cents
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.roundToInt

data class Reading(val midi: Int, val hz: Double, val deviation: Double)

internal fun nearestMidi(hz: Double, a4: Int, previous: Int? = null): Int {
    val midi = 69 + 12 * log2(hz / a4)
    // Keep the displayed note until the pitch crosses the semitone midpoint by 3 cents.
    if (previous != null && abs(midi - previous) < 0.53) return previous
    return midi.roundToInt()
}

fun Pitch.nearest(a4: Int): Reading? {
    val value = hz ?: return null
    if (signal != Signal.Periodic || !value.isFinite() || value <= 0) return null
    val midi = nearestMidi(value, a4)
    return Reading(midi, value, cents(value, StringTarget(0, "", midi).frequency(a4)))
}

// Capture checks the spread around a single rounded note, independent of tuner tolerance.
class NoteCapture(private val holdMs: Int) {
    private val window = ArrayDeque<Pair<Long, Double>>()
    private var midi: Int? = null

    fun stable(reading: Reading?, time: Long, attack: Boolean): Boolean {
        val last = window.lastOrNull()?.first
        if (reading == null || attack || midi != reading.midi || last != null && time - last !in 1..20_000_000L) {
            window.clear()
        }
        if (reading == null) return false
        midi = reading.midi
        window.add(time to reading.deviation)
        val start = time - holdMs * 1_000_000L
        while (window.size > 1 && window[1].first <= start) window.removeFirst()
        if (window.first().first > start) return false
        val sorted = window.map { it.second }.sorted()
        val median = (sorted[sorted.size / 2] + sorted[sorted.lastIndex / 2]) / 2
        return sorted.last() - sorted.first() <= 10 && abs(median) <= 35
    }
}
