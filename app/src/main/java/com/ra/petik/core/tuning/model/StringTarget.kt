package com.ra.petik.core.tuning.model

import kotlin.math.log2
import kotlin.math.pow

data class StringTarget(val number: Int, val note: String, val midi: Int) {
    fun frequency(a4Hz: Int = 440, capo: Int = 0): Double {
        require(a4Hz in 415..466 && capo in 0..12)
        return a4Hz * 2.0.pow((midi + capo - 69) / 12.0)
    }
}

fun cents(measuredHz: Double, targetHz: Double): Double = 1200.0 * log2(measuredHz / targetHz)

// Offline fallback if the bundled catalog can't be read.
val eStandard = listOf(
    StringTarget(6, "E2", 40),
    StringTarget(5, "A2", 45),
    StringTarget(4, "D3", 50),
    StringTarget(3, "G3", 55),
    StringTarget(2, "B3", 59),
    StringTarget(1, "E4", 64),
)
