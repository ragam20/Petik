package com.ra.petik.features.tuner.presentation

import android.util.Log
import com.ra.petik.core.audio.manager.FrameTiming
import com.ra.petik.core.dsp.detector.Pitch
import com.ra.petik.core.dsp.detector.Signal
import com.ra.petik.core.tuning.engine.SessionState

// Debug only. All state, including the draw callback, belongs to the main thread.
internal class ReadingLatency {
    private val series = mutableMapOf<String, Window>()
    private var pending: Pluck? = null

    private inner class Pluck(timing: FrameTiming) {
        val received = timing.received
        val stamped = timing.capturedEnd > 0 && received - timing.capturedEnd in 0L..TIMEOUT
        val key = timing.backend + if (stamped) "/capture" else "/received"
        // Estimate the onset at the midpoint of the first 10 ms attack block.
        val start = if (stamped) timing.capturedEnd - 5_000_000L else received
        var detected = 0L
        var locked = 0L
        var drawn = 0L
        val onDraw: () -> Unit = {
            if (pending === this && drawn == 0L) {
                drawn = System.nanoTime()
                if (locked != 0L) finish()
            }
        }

        fun ms(time: Long) = if (time == 0L) "-" else ((time - start) / 1_000_000L).toString()
    }

    fun frame(pitch: Pitch?, timing: FrameTiming?, state: SessionState): (() -> Unit)? {
        if (pitch == null || timing == null) {
            finish()
            return null
        }
        val now = System.nanoTime()
        pending?.let {
            // A single rising attack can span consecutive blocks before YIN is ready.
            if (now - it.start >= TIMEOUT || (pitch.attack && timing.received - it.received >= 70_000_000L)) {
                finish()
            }
        }
        if (pitch.attack && pending == null) pending = Pluck(timing)
        val pluck = pending ?: return null
        if (pitch.signal != Signal.Periodic) return null
        if (pluck.detected == 0L) pluck.detected = timing.analyzed
        if (state.measuredMidi == null) return null
        if (state.deviation != null && pluck.locked == 0L) {
            pluck.locked = now
            if (pluck.drawn != 0L) finish()
        }
        return pluck.onDraw.takeIf { pluck.drawn == 0L }
    }

    fun reset() {
        // Don't count a deliberate pause or a preset change as a missed pluck.
        if (pending?.drawn == 0L) pending = null else finish()
    }

    fun finish() {
        val pluck = pending ?: return
        pending = null
        val duration = pluck.drawn - pluck.start
        val valid = duration in 1L..TIMEOUT
        val window = series.getOrPut(pluck.key) { Window() }
        val stats = window.add(if (valid) duration else Long.MAX_VALUE)
        val input = if (pluck.stamped) pluck.ms(pluck.received) else "-"
        val total = if (valid) pluck.ms(pluck.drawn) else "miss"
        Log.d("Petik.latency", "${pluck.key} inputMs=$input yinMs=${pluck.ms(pluck.detected)} " +
            "lockMs=${pluck.ms(pluck.locked)} drawMs=$total $stats")
    }

    private class Window {
        private val values = LongArray(120)
        private var count = 0

        fun add(duration: Long): String {
            values[count++ % values.size] = duration
            val sorted = values.copyOf(minOf(count, values.size)).apply { sort() }
            fun percentile(p: Int): String {
                val value = sorted[(sorted.size * p - 1) / 100]
                return if (value == Long.MAX_VALUE) "miss" else (value / 1_000_000L).toString()
            }
            return "n=${sorted.size} missed=${sorted.count { it == Long.MAX_VALUE }} " +
                "p50Ms=${percentile(50)} p95Ms=${percentile(95)}"
        }
    }

    private companion object {
        const val TIMEOUT = 1_000_000_000L
    }
}
