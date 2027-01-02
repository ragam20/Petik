package com.ra.petik.core.tuning.engine

import com.ra.petik.core.dsp.detector.Pitch
import com.ra.petik.core.dsp.detector.Signal
import com.ra.petik.core.tuning.model.StringTarget
import com.ra.petik.core.tuning.model.cents
import kotlin.math.abs
import kotlin.math.exp

private const val NEEDLE_SETTLED_NANOS = 70_000_000.0
private const val NEEDLE_MOVING_NANOS = 25_000_000.0
private const val NEEDLE_MOVING_CENTS = 4.0
private const val NEEDLE_INITIAL_SPREAD_CENTS = 5.0
private const val NEEDLE_GRACE_NANOS = 120_000_000L
private const val AUTO_RANGE_CENTS = 100.0 + 1e-9

enum class Selection { Auto, Manual }
enum class Indication { Waiting, Select, Noisy, Clipped, Unstable, Raise, Lower, Hold, InTune }

data class SessionState(
    val mode: Selection = Selection.Auto,
    val target: StringTarget? = null,
    val guided: Boolean = false,
    val indication: Indication = Indication.Waiting,
    val deviation: Double? = null,
    val hold: Float = 0f,
    val first: Set<Int> = emptySet(),
    val second: Set<Int> = emptySet(),
    val needleCents: Double? = null,
    val measuredMidi: Int? = null,
) {
    val needleHeld get() = needleCents != null && deviation == null
    val rechecking get() = first.size == 6
    val complete get() = second.size == 6
    val passed get() = if (rechecking) second else first
}

class TuningSession(
    val targets: List<StringTarget>,
    private val a4Hz: Int = 440,
    private val toleranceCents: Int = 3,
    holdMs: Int = 500,
) {
    private val durationNanos = holdMs * 1_000_000L
    private var guideOrder = targets
    private var restoreMode = Selection.Auto
    private var restoreString: Int? = null
    private val frequencies = targets.associate { it.number to it.frequency(a4Hz) }
    private var candidate: StringTarget? = null
    private val deviations = DoubleArray(5)
    private val ordered = DoubleArray(deviations.size)
    private var sampleCount = 0
    private var needleTarget: StringTarget? = null
    private var lastNeedleTime = 0L
    private var holdStart: Long? = null
    private var lastFrame: Long? = null
    private var waitForPluck = false
    var state = SessionState()
        private set

    fun guide(changed: Set<Int>, previous: Selection, previousString: Int?) {
        if (!state.guided) {
            restoreMode = previous
            restoreString = previousString
        }
        guideOrder = targets.sortedByDescending { it.number in changed }
        state = state.copy(guided = true)
        nextStep()
    }

    private fun nextStep() {
        val order = if (state.rechecking) targets else guideOrder
        state = state.copy(mode = Selection.Manual, target = order.firstOrNull { it.number !in state.passed })
        interrupt(requirePluck = true)
    }

    fun exitGuide() {
        state = state.copy(guided = false)
        select(restoreMode, targets.find { it.number == restoreString && restoreMode == Selection.Manual })
    }

    fun select(mode: Selection, target: StringTarget? = null) {
        state = state.copy(mode = mode, target = target)
        interrupt()
    }

    fun interrupt(requirePluck: Boolean = false) {
        candidate = null
        sampleCount = 0
        needleTarget = null
        holdStart = null
        lastFrame = null
        waitForPluck = waitForPluck || requirePluck
        state = state.copy(
            target = state.target.takeIf { state.mode == Selection.Manual },
            indication = Indication.Waiting,
            deviation = null,
            needleCents = null,
            measuredMidi = null,
            hold = 0f,
        )
    }

    fun recheck() {
        state = state.copy(second = emptySet())
        if (state.guided) nextStep() else interrupt(requirePluck = true)
    }

    fun accept(pitch: Pitch, endNanos: Long) {
        if (state.complete) return
        val interval = lastFrame?.let { endNanos - it } ?: 0L
        val gap = lastFrame != null && interval !in 1L..20_000_000L
        if (gap || pitch.attack) interrupt()
        lastFrame = endNanos
        // Invalid frames never extend the display grace period or count toward tuning.
        if (state.needleCents != null && endNanos - lastNeedleTime > NEEDLE_GRACE_NANOS) {
            sampleCount = 0
            state = state.copy(needleCents = null)
        }
        if (pitch.attack || pitch.signal == Signal.Quiet) waitForPluck = false
        val hz = pitch.hz
        if (pitch.signal != Signal.Periodic || hz == null || !hz.isFinite() || hz <= 0.0) {
            uncertain(pitch.signal)
            return
        }
        if (waitForPluck) return

        val measuredMidi = nearestMidi(hz, a4Hz, state.measuredMidi)
        val target = state.target ?: if (state.mode == Selection.Auto) identify(hz) else null
        if (target == null) {
            // Auto needs two readings to lock again after a quiet block.
            val retained = state.needleCents.takeIf { candidate != null && candidate == needleTarget }
            if (retained == null) sampleCount = 0
            holdStart = null
            state = state.copy(
                indication = if (candidate == null) Indication.Select else Indication.Waiting,
                measuredMidi = measuredMidi, deviation = null, needleCents = retained, hold = 0f,
            )
            return
        }
        val error = cents(hz, frequencies.getValue(target.number))
        val needle = smoothNeedle(error, interval)
        needleTarget = target
        lastNeedleTime = endNanos
        // The epsilon covers double precision noise at the exact ±3 cent boundary.
        if (abs(error) > toleranceCents + 1e-9) {
            holdStart = null
            state = state.copy(
                target = target, measuredMidi = measuredMidi, deviation = error, needleCents = needle, hold = 0f,
                indication = when {
                    // Keep tracking this pluck, but require confirmation before giving directions.
                    state.mode == Selection.Auto && abs(error) > AUTO_RANGE_CENTS -> Indication.Select
                    error < 0 -> Indication.Raise
                    else -> Indication.Lower
                },
            )
            return
        }

        val start = holdStart ?: endNanos.also { holdStart = it }
        val elapsed = endNanos - start
        val stable = elapsed >= durationNanos
        state = state.copy(
            target = target, measuredMidi = measuredMidi, deviation = error, needleCents = needle,
            hold = (elapsed / durationNanos.toFloat()).coerceAtMost(1f),
            indication = if (stable) Indication.InTune else Indication.Hold,
        )
        if (stable && target.number !in state.passed) {
            state = if (state.rechecking) state.copy(second = state.second + target.number)
            else state.copy(first = state.first + target.number)
            if (state.guided && !state.complete) nextStep()
            else if (state.rechecking && state.second.isEmpty()) interrupt(requirePluck = true)
        }
    }

    // Only the display uses this history. Scoring always sees the current, unfiltered error.
    private fun smoothNeedle(error: Double, intervalNanos: Long): Double? {
        if (sampleCount == deviations.size) {
            deviations.copyInto(deviations, startIndex = 1)
        } else sampleCount++
        deviations[sampleCount - 1] = error
        if (sampleCount < 3) return null

        // Start after 20 ms, or wait one more block if the attack is still settling.
        val size = if (sampleCount < deviations.size) 3 else deviations.size
        deviations.copyInto(ordered, startIndex = sampleCount - size, endIndex = sampleCount)
        ordered.sort(0, size)
        if (sampleCount == 3 && ordered[2] - ordered[0] > NEEDLE_INITIAL_SPREAD_CENTS + 1e-9) return null

        val median = ordered[size / 2]
        val previous = state.needleCents ?: return median
        val delta = median - previous
        val ratio = delta / NEEDLE_MOVING_CENTS
        val tau = NEEDLE_MOVING_NANOS + (NEEDLE_SETTLED_NANOS - NEEDLE_MOVING_NANOS) / (1 + ratio * ratio)
        return previous + (1.0 - exp(-intervalNanos / tau)) * delta
    }

    private fun uncertain(signal: Signal) {
        candidate = null
        if (state.needleCents == null) sampleCount = 0
        holdStart = null
        val reason = when (signal) {
            Signal.Quiet, Signal.Settling -> Indication.Waiting
            Signal.Noisy -> Indication.Noisy
            Signal.Clipped -> Indication.Clipped
            else -> Indication.Unstable
        }
        state = state.copy(
            target = state.target.takeUnless { signal == Signal.Quiet && state.mode == Selection.Auto },
            indication = reason, measuredMidi = null, deviation = null, hold = 0f,
        )
    }

    private fun identify(hz: Double): StringTarget? {
        var best: StringTarget? = null
        var nearest = Double.POSITIVE_INFINITY
        var next = Double.POSITIVE_INFINITY
        for (target in targets) {
            val distance = abs(cents(hz, frequencies.getValue(target.number)))
            if (distance < nearest) {
                next = nearest
                nearest = distance
                best = target
            } else if (distance < next) next = distance
        }
        if (nearest > AUTO_RANGE_CENTS || next - nearest < 50.0) best = null
        val locked = best.takeIf { it == candidate }
        candidate = best
        return locked
    }
}
