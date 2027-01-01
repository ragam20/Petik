package com.ra.petik.core.dsp.fft

import kotlin.math.*

class SignalGraph(private val spectrum: Boolean, private val fps: Int) {
    private val size = 2048
    private val samples = DoubleArray(size)
    private val real = DoubleArray(size)
    private val imaginary = DoubleArray(size)
    private val window = DoubleArray(size) { 0.5 - 0.5 * cos(2 * PI * it / (size - 1)) }
    private var filled = 0
    private var next = 0L

    // Run after detection. Only the reduced, immutable display points leave this worker.
    fun process(block: ShortArray, time: Long): FloatArray? {
        if (time == 0L) {
            filled = 0
            next = 0L
            return null
        }
        samples.copyInto(samples, 0, block.size)
        for (i in block.indices) samples[size - block.size + i] = block[i] / 32768.0
        filled = min(size, filled + block.size)
        if (filled < size || time < next) return null
        next = time + 1_000_000_000 / fps
        if (!spectrum) {
            val peak = max(samples.maxOf { abs(it) }, 0.003)
            return FloatArray(160) { (samples[it * size / 160] / peak).toFloat() }
        }
        for (i in samples.indices) {
            val j = Integer.reverse(i) ushr (32 - Integer.numberOfTrailingZeros(size))
            real[j] = samples[i] * window[i]
            imaginary[j] = 0.0
        }
        var half = 1
        while (half < size) {
            val angle = -PI / half
            val wr = cos(angle)
            val wi = sin(angle)
            var x = 1.0
            var y = 0.0
            for (offset in 0 until half) {
                for (a in offset until size step 2 * half) {
                    val b = a + half
                    val r = real[b] * x - imaginary[b] * y
                    val c = real[b] * y + imaginary[b] * x
                    real[b] = real[a] - r
                    imaginary[b] = imaginary[a] - c
                    real[a] += r
                    imaginary[a] += c
                }
                val nextX = x * wr - y * wi
                y = x * wi + y * wr
                x = nextX
            }
            half *= 2
        }
        // First 96 non-DC bins, spaced at sampleRate / 2048 Hz.
        return FloatArray(96) { i ->
            val magnitude = hypot(real[i + 1], imaginary[i + 1]) * 4 / size
            (1.0 + log10(max(1e-4, magnitude)) / 4.0).coerceIn(0.0, 1.0).toFloat()
        }
    }
}
