package com.ra.petik.core.dsp.detector

// McLeod & Wyvill, "A Smarter Way to Find Pitch" (2005), sections 4–5.
internal class Mpm(private val limit: Int) {
    private val nsdf = DoubleArray(limit + 2)
    private val periods = DoubleArray(limit / 2 + 1)
    private val clarity = DoubleArray(periods.size)

    // YIN already summed the first 'window' squared differences for each lag.
    // Adjust each sum to the actual overlap, without modifying YIN's work buffers.
    fun period(input: DoubleArray, window: Int, difference: DoubleArray, size: Int): Double {
        var energy = 0.0
        for (i in 0 until size) energy += input[i] * input[i]
        energy *= 2
        val last = minOf(limit, size / 2)
        for (lag in 1..last + 1) {
            val left = input[lag - 1]
            val overlap = size - lag
            val right = input[overlap]
            energy -= left * left + right * right
            var sum = difference[lag]
            for (i in window until overlap) {
                val delta = input[i] - input[i + lag]
                sum += delta * delta
            }
            for (i in overlap until window) {
                val delta = input[i] - input[i + lag]
                sum -= delta * delta
            }
            nsdf[lag] = if (energy > 1e-16) 1.0 - sum / energy else 0.0
        }

        // Ignore the zero-lag lobe. Keep one maximum per positive lobe.
        var lag = 1
        while (lag <= last && nsdf[lag] > 0.0) lag++
        var count = 0
        var strongest = 0.0
        while (lag <= last) {
            while (lag <= last && nsdf[lag] <= 0.0) lag++
            if (lag > last) break
            var peak = lag
            while (lag <= last && nsdf[lag] > 0.0) {
                if (nsdf[lag] > nsdf[peak]) peak = lag
                lag++
            }
            val a = nsdf[peak - 1]
            val b = nsdf[peak]
            val c = nsdf[peak + 1]
            val curvature = 2 * b - a - c
            if (c > b || curvature <= 1e-16) continue
            val shift = (c - a) / (2 * curvature)
            val score = b + (c - a) * shift * 0.25
            if (score < 0.90) continue
            periods[count] = peak + shift
            clarity[count] = score
            strongest = maxOf(strongest, score)
            count++
        }
        for (i in 0 until count) {
            if (clarity[i] >= 0.93 * strongest) return periods[i]
        }
        return 0.0
    }
}
