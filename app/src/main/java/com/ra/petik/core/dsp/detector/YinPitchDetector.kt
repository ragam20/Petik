package com.ra.petik.core.dsp.detector

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.math.sin

private const val RECOVERY_MS = 120
private const val MPM_CHECK_CENTS = 5.0
private const val LAG_MARGIN_SAMPLES = 0.01
private const val PCM_DIFFERENCE_POWER = 2.0 / (12.0 * 32768.0 * 32768.0)

class YinPitchDetector : PitchDetector {
    private var rate = 0
    private lateinit var low: YinBand
    private lateinit var high: YinBand
    private lateinit var samples: DoubleArray
    private lateinit var hum: HumFilter
    private var pluckUntil = 0L
    private var position = 0L
    private var freshFrom = 0L
    private var gateOffset = 0.0
    private var noiseDb = -75.0
    private var previousDb = Double.NaN
    private var attack = false
    private var trackUntil = 0L
    private var trackedHz = 0.0

    // Symmetric low-pass FIR. Both paths end at the same input sample after its group delay.
    private val radius = 24
    private val filter = DoubleArray(2 * radius + 1) {
        val x = it - radius
        val sinc = if (x == 0) 0.2 else sin(0.2 * PI * x) / (PI * x)
        sinc * (0.54 + 0.46 * cos(PI * x / radius))
    }

    override fun reset(sampleRate: Int, sensitivity: Int?) {
        gateOffset = if (sensitivity == null) 0.0 else (50 - sensitivity) * 0.24
        rate = sampleRate
        low = YinBand(rate / 4.0, 30, 360, ceil(rate / 120.0).toInt())
        high = YinBand(rate.toDouble(), 280, 1800, rate / 50)
        samples = DoubleArray(low.input.size * 4 + radius * 2)
        hum = HumFilter(rate)
        pluckUntil = 0
        position = 0
        freshFrom = rate / 100L
        noiseDb = -75.0
        previousDb = Double.NaN
        attack = false
        trackUntil = 0
        trackedHz = 0.0
    }

    override fun process(block: ShortArray): Pitch? {
        require(block.size == rate / 100)
        samples.copyInto(samples, 0, block.size)
        val offset = samples.size - block.size
        var clipped = 0
        for (i in block.indices) {
            val x = block[i] / 32768.0
            samples[offset + i] = x
            if (abs(x) > 0.99) clipped++
        }
        val backgroundHz = if (position < trackUntil) trackedHz else 0.0
        hum.process(samples, offset, position >= pluckUntil, backgroundHz)
        val blockDb = levelDb(offset)
        val openDb = maxOf(-65.0, noiseDb + 10) + gateOffset
        position += block.size
        if (blockDb >= openDb && blockDb - previousDb > 10.0) {
            attack = true
            trackUntil = 0
            pluckUntil = position + rate * RECOVERY_MS / 1000
            freshFrom = position
        }
        // Near 30 Hz a single 10 ms trough can mimic a >10 dB attack on the next block.
        previousDb = levelDb(offset - block.size)
        if (position < samples.size) return null
        val onset = attack
        attack = false
        // A 10 ms block can contain less than one bass cycle. Gate on 40 ms, but
        // still catch attacks and abrupt muting in the newest block.
        val db = levelDb(samples.size - 4 * block.size)
        val releaseDb = maxOf(-75.0, noiseDb + 6) + gateOffset
        val continuing = position <= trackUntil
        val gate = if (continuing) releaseDb else openDb
        if (db < releaseDb || blockDb < -90.0) {
            // Keep the first non-silent block boundary after a gap even while the
            // 40 ms average still contains silence. YIN still needs a full fresh window.
            if (continuing && position == freshFrom && blockDb >= -90.0) {
                return Pitch(Signal.Settling, db)
            }
            if (!onset && !continuing && db < releaseDb) updateFloor(db)
            return quiet(db)
        }
        if (clipped > block.size / 20) {
            freshFrom = position
            return Pitch(Signal.Clipped, db, attack = onset)
        }
        // A pluck can start anywhere in a block. Both bands need a full window after that block.
        if (db >= gate && position - freshFrom < samples.size) {
            return Pitch(Signal.Settling, db, attack = onset)
        }

        // Keep the decimation phase even for 441-sample hops.
        val end = samples.lastIndex - radius - ((position - 1 - radius) % 4).toInt()
        for (i in low.input.indices) {
            val start = end - 4 * (low.input.lastIndex - i) - radius
            var value = 0.0
            for (j in filter.indices) value += samples[start + j] * filter[j]
            low.input[i] = value
        }
        // Suppress high-frequency noise that makes the two bands disagree around E4.
        // Center the average on the same sample; residuals still use the original signal.
        for (i in high.input.indices) {
            val k = end - high.input.lastIndex + i
            high.input[i] = (samples[k - 2] + samples[k - 1] + samples[k] + samples[k + 1] + samples[k + 2]) * 0.2
        }
        val bass = low.estimate()
        val treble = high.estimate()
        // Near the opening threshold only learn noise from non-periodic input.
        val unvoiced = bass == null && treble == null
        if (unvoiced && !onset && !continuing) updateFloor(db)
        if (db < gate) return quiet(db)
        if (unvoiced) {
            return Pitch(if (db > -35) Signal.Noisy else Signal.Unstable, db, attack = onset)
        }
        val chosen = combine(bass, treble, end)
            ?: return Pitch(Signal.Ambiguous, db, attack = onset)
        // Below the opening threshold only follow the same note, never replay a missing frame.
        if (db < openDb && (chosen.quality < 0.9 || abs(log2(chosen.hz / trackedHz)) > 1.0 / 24)) {
            return Pitch(Signal.Ambiguous, db)
        }
        if (low.hasCompetingTones(chosen.hz)) return Pitch(Signal.Ambiguous, db, attack = onset)
        // On a sharp drop, require the period to still explain the latest 10 ms.
        if (blockDb < db - 6 && residual(chosen.hz, end, block.size) > 0.15) {
            return quiet(db)
        }
        if (position > pluckUntil && db <= -50.0 && hum.stationary) return Pitch(Signal.Settling, db)
        // pluckUntil rolls forward during sustain. Anchor the initial check to the fresh window.
        val initial = !continuing || position - freshFrom <= rate * RECOVERY_MS / 1000
        if (initial || chosen.quality < 0.95 || db <= openDb + 3.0 ||
            abs(1200 * log2(chosen.hz / trackedHz)) >= MPM_CHECK_CENTS - 1e-9
        ) {
            val band = if (chosen === treble || chosen.hz > low.maxHz) high else low
            val other = band.mpmHz(chosen.hz, initial)
            if (conflictsWithMpm(chosen.hz, other, end)) return Pitch(Signal.Ambiguous, db, attack = onset)
        }
        trackedHz = chosen.hz
        trackUntil = position + rate * RECOVERY_MS / 1000
        if (position <= pluckUntil || db > -50.0) pluckUntil = trackUntil
        return Pitch(Signal.Periodic, db, chosen.hz, chosen.quality, onset)
    }

    private fun quiet(db: Double): Pitch {
        freshFrom = position + rate / 100
        return Pitch(Signal.Quiet, db)
    }

    private fun levelDb(start: Int): Double {
        var sum = 0.0
        var energy = 0.0
        for (i in start until samples.size) {
            val x = samples[i]
            sum += x
            energy += x * x
        }
        val count = samples.size - start
        val mean = sum / count
        return 10.0 * log10((energy / count - mean * mean).coerceAtLeast(1e-12))
    }

    private fun updateFloor(level: Double) {
        noiseDb += 0.025 * (level.coerceIn(-90.0, -42.0) - noiseDb)
    }

    private fun conflictsWithMpm(hz: Double, other: Double, end: Int): Boolean {
        if (other == 0.0 || abs(1200 * log2(hz / other)) <= MPM_CHECK_CENTS + 1e-9) return false
        return harmonicChoice(minOf(hz, other), maxOf(hz, other), end) != hz
    }

    private fun combine(bass: Estimate?, treble: Estimate?, end: Int): Estimate? {
        val best = when {
            bass == null -> treble ?: return null
            treble == null -> bass
            abs(bass.hz / treble.hz - 1) < 0.00289 ->
                if (bass.quality >= treble.quality) bass else treble
            else -> when (harmonicChoice(bass.hz, treble.hz, end)) {
                treble.hz -> treble
                bass.hz -> bass
                else -> return null
            }
        }
        // A dominant harmonic can fool both bands. Require evidence in the original
        // waveform before accepting a longer period, independently of the selected string.
        val error = residual(best.hz, end)
        if (error > 0.15) return null
        if (error > 0.0001) {
            for (factor in 2..5) {
                val hz = best.hz / factor
                if (hz < 30.0) break
                if (residual(hz, end) < error * 0.25) {
                    val refined = low.refine(hz) ?: high.refine(hz) ?: return null
                    return refined.takeIf { abs(it.hz / hz - 1.0) < 0.02 }
                }
            }
        }
        return best
    }

    // Only the original waveform can resolve a disagreement by an integer multiple.
    private fun harmonicChoice(lower: Double, higher: Double, end: Int): Double {
        val ratio = higher / lower
        val multiple = ratio.roundToInt()
        if (multiple < 2 || abs(ratio / multiple - 1) > 0.02) return 0.0
        val shortError = residual(higher, end)
        val longError = residual(lower, end)
        return when {
            shortError < 0.0001 || shortError <= longError * 1.25 -> higher
            longError < shortError * 0.45 -> lower
            else -> 0.0
        }
    }

    // Relative energy left after subtracting one interpolated period.
    private fun residual(hz: Double, end: Int, length: Int = rate * 32 / 1000): Double {
        val lag = rate / hz
        val whole = lag.toInt()
        val fraction = lag - whole
        var error = 0.0
        var power = 0.0
        var sum = 0.0
        for (i in end - length + 1..end) {
            val j = i - whole
            val x = samples[i]
            val delta = x - (samples[j] + fraction * (samples[j - 1] - samples[j]))
            error += delta * delta
            power += x * x
            sum += x
        }
        // Discount PCM16 rounding noise continuously. A hard cutoff can make the longer
        // period win by an octave when two quiet residuals straddle the noise floor.
        val excess = (error - length * PCM_DIFFERENCE_POWER).coerceAtLeast(0.0)
        return excess / (2.0 * (power - sum * sum / length)).coerceAtLeast(1e-12)
    }
}

private data class Estimate(val hz: Double, val quality: Double)

private class YinBand(
    private val rate: Double,
    private val minHz: Int,
    val maxHz: Int,
    private val window: Int,
) {
    private val start = floor(rate / maxHz).toInt().coerceAtLeast(2)
    private val limit = ceil(rate / minHz).toInt()
    val input = DoubleArray(window + limit + 1)
    private val difference = DoubleArray(limit + 2)
    private val normalized = DoubleArray(limit + 2)
    private val mpm = Mpm(limit)

    fun mpmHz(hz: Double, initial: Boolean): Double {
        // Use the full attack to detect transients. Once tracking, align MPM with
        // YIN so a tuning sweep or fading tail is measured at the same instant.
        val size = if (initial) input.size else window + (rate / hz).roundToInt()
        val period = mpm.period(input, window, difference, size)
        if (period == 0.0) return 0.0
        return frequency(period)
    }

    private fun frequency(period: Double): Double {
        // Allow sub-sample interpolation error at the band edges, including 30 Hz.
        if (period < rate / maxHz - LAG_MARGIN_SAMPLES || period > rate / minHz + LAG_MARGIN_SAMPLES) return 0.0
        return (rate / period).coerceIn(minHz.toDouble(), maxHz.toDouble())
    }

    fun estimate(): Estimate? {
        var cumulative = 0.0
        for (lag in 1..limit + 1) {
            var sum = 0.0
            for (i in 0 until window) {
                val delta = input[i] - input[i + lag]
                sum += delta * delta
            }
            difference[lag] = sum
            cumulative += sum
            normalized[lag] = if (cumulative > 1e-16) lag * sum / cumulative else 1.0
        }
        for (lag in start..limit) {
            val q = normalized[lag]
            if (q < 0.1 && q <= normalized[lag - 1] && q <= normalized[lag + 1]) {
                return interpolate(lag)
            }
        }
        return null
    }

    fun refine(hz: Double): Estimate? {
        if (hz < minHz || hz > maxHz) return null
        return interpolate((rate / hz).roundToInt())
    }

    // Two strings can share a very convincing YIN period (e.g. B3 + E4 suggests E2).
    // Measure the first four harmonics over whole cycles of that period, using Goertzel.
    fun hasCompetingTones(hz: Double): Boolean {
        if (hz > maxHz) return false
        val period = rate / hz
        val count = (floor(input.size / period) * period).roundToInt()
        val from = input.size - count
        var sum = 0.0
        var energy = 0.0
        for (i in from until input.size) {
            sum += input[i]
            energy += input[i] * input[i]
        }
        val power = count * energy - sum * sum
        if (power <= 1e-12) return false

        val mean = sum / count
        var strongest = 0.0
        for (harmonic in 1..4) {
            val coefficient = 2 * cos(2 * PI * harmonic / period)
            var previous = 0.0
            var older = 0.0
            for (i in from until input.size) {
                val current = input[i] - mean + coefficient * previous - older
                older = previous
                previous = current
            }
            val share = 2 * (previous * previous + older * older - coefficient * previous * older) / power
            if (share > 0.80) return false
            // A strong second harmonic alone is normal. Withhold only for two comparably
            // strong peaks that account for nearly the entire signal.
            if (harmonic > 2 && minOf(strongest, share) >= 0.20 && strongest + share >= 0.90) return true
            strongest = maxOf(strongest, share)
        }
        return false
    }

    private fun interpolate(lag: Int): Estimate? {
        var k = lag
        if (difference[k - 1] < difference[k]) k--
        else if (difference[k + 1] < difference[k]) k++
        if (k !in start..limit) return null
        val a = difference[k - 1]
        val b = difference[k]
        val c = difference[k + 1]
        val curvature = a - 2 * b + c
        if (curvature <= 1e-16 || b > a || b > c) return null
        val shift = (a - c) / (2 * curvature)
        if (!shift.isFinite() || abs(shift) > 0.5) return null
        val hz = frequency(k + shift)
        if (hz == 0.0) return null
        return Estimate(hz, (1.0 - normalized[k]).coerceIn(0.0, 1.0))
    }
}
