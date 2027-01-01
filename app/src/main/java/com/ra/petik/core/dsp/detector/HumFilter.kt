package com.ra.petik.core.dsp.detector

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

// Learn phase and amplitude in quiet 100 ms windows. During a pluck only subtract
// the learned waveform, so nearby guitar fundamentals are not cut by a fixed notch.
internal class HumFilter(private val rate: Int) {
    private val window = rate / 10
    private val correction = DoubleArray(rate / 100)
    private val mains = intArrayOf(50, 60, 100, 120)
    private val tones = Array(mains.size) { Tone(2 * PI * mains[it] / rate) }
    private var fan: Tone? = null
    private var fanHz = 0.0
    private var count = 0
    private var energy = 0.0
    private var idle = true
    private var lastHz = 0.0
    private var lastPower = 0.0
    var stationary = false
        private set

    fun process(samples: DoubleArray, offset: Int, previousIdle: Boolean, backgroundHz: Double) {
        // Wait for the onset decision for the last block before updating a profile.
        idle = idle && previousIdle
        if (count == window) {
            val power = energy / window
            for (tone in tones) tone.finish(window, power, idle && power < 0.0001)
            // A weak steady fan can run at a different speed from the mains.
            val quiet = idle && power < 0.00001
            // A 200 ms tuning hold can finish before phase lock. Withhold a stationary
            // background candidate only when both level and pitch match across windows.
            stationary = quiet && backgroundHz in 35.0..250.0 &&
                abs(backgroundHz - lastHz) < 0.15 && abs(power - lastPower) < power * 0.05
            lastPower = power
            lastHz = if (quiet) backgroundHz else 0.0
            fan?.finish(window, power, quiet)
            if (quiet && backgroundHz in 35.0..250.0 && abs(backgroundHz - fanHz) > 0.15 &&
                mains.none { abs(backgroundHz - it) < 1.0 }) {
                fanHz = backgroundHz
                fan = Tone(2 * PI * fanHz / rate)
            }
            count = 0
            energy = 0.0
            idle = true
        }
        var input = 0.0
        var residual = 0.0
        for (i in correction.indices) {
            val x = samples[offset + i]
            var hum = fan?.step(x) ?: 0.0
            for (tone in tones) hum += tone.step(x)
            correction[i] = hum
            input += x * x
            residual += (x - hum) * (x - hum)
        }
        // Allow destructive interference with a string, but never synthesize hum in silence.
        if (residual <= input * 4.0) {
            for (i in correction.indices) samples[offset + i] -= correction[i]
        }
        energy += input
        count += correction.size
    }

    private class Tone(angle: Double) {
        private val cosStep = cos(angle)
        private val sinStep = sin(angle)
        private var c = 1.0
        private var s = 0.0
        private var sumC = 0.0
        private var sumS = 0.0
        private var previousC = 0.0
        private var previousS = 0.0
        private var stable = 0
        private var gainC = 0.0
        private var gainS = 0.0
        private var drift = 0.0

        fun step(x: Double): Double {
            val prediction = gainC * c + gainS * s
            sumC += x * c
            sumS += x * s
            val next = c * cosStep - s * sinStep
            s = s * cosStep + c * sinStep
            c = next
            return prediction
        }

        fun finish(size: Int, power: Double, learn: Boolean) {
            val a = 2 * sumC / size
            val b = 2 * sumS / size
            sumC = 0.0
            sumS = 0.0
            val amplitudeSquared = a * a + b * b
            val change = (a - previousC) * (a - previousC) + (b - previousS) * (b - previousS)
            if (learn && amplitudeSquared > power * 0.1 && change < amplitudeSquared * 0.01) {
                // Phase change between windows tracks small deviations from the nominal frequency.
                val turn = atan2(previousC * b - previousS * a, previousC * a + previousS * b)
                stable = (stable + 1).coerceAtMost(8)
                drift += (turn - drift) / stable
                if (stable >= 2) {
                    gainC = a
                    gainS = b
                }
            } else {
                stable = 0
                if (learn) {
                    gainC = 0.0
                    gainS = 0.0
                }
            }
            previousC = if (learn) a else gainC
            previousS = if (learn) b else gainS
            val nextC = gainC * cos(drift) - gainS * sin(drift)
            gainS = gainS * cos(drift) + gainC * sin(drift)
            gainC = nextC
        }
    }
}
