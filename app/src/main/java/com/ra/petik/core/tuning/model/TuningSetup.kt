package com.ra.petik.core.tuning.model

import kotlin.math.abs

data class TuningSetup(
    val key: PresetKey = TuningCatalog.standardKey,
    val name: String = "E Standard",
    val open: List<StringTarget> = eStandard,
    val capo: Int = 0,
    val a4Hz: Int = 440,
) {
    val targets = if (capo == 0) open else open.map {
        val midi = it.midi + capo
        StringTarget(it.number, noteName(midi), midi)
    }

    fun sameSession(other: TuningSetup) =
        key == other.key && open == other.open && capo == other.capo && a4Hz == other.a4Hz

    fun changesFrom(origin: TuningSetup) = open.mapIndexed { index, string ->
        val old = origin.open[index]
        val from = origin.targets[index]
        val to = targets[index]
        val openDelta = cents(string.frequency(a4Hz), old.frequency(origin.a4Hz))
        val standardDelta = string.midi - eStandard[index].midi
        StringChange(
            old, string, from, to,
            cents(to.frequency(a4Hz), from.frequency(origin.a4Hz)),
            warn = openDelta > 0 || abs(openDelta) >= 400 - 1e-9 || standardDelta > 0 || standardDelta <= -4,
        )
    }

    val newStandard get() = open.map { it.midi } == listOf(36, 43, 50, 57, 64, 67)
}

data class StringChange(
    val oldOpen: StringTarget,
    val newOpen: StringTarget,
    val from: StringTarget,
    val to: StringTarget,
    val cents: Double,
    val warn: Boolean,
) {
    val semitones get() = to.midi - from.midi
    val changed get() = abs(cents) > 1e-9
}

fun TuningPreset.setup(a4Hz: Int) = TuningSetup(key, name, strings, a4Hz = a4Hz)

fun PresetDraft.openStrings() = midi.mapIndexed { index, value ->
    StringTarget(6 - index, noteName(value), value)
}

fun PresetDraft.setup(id: String, global: Int) = TuningSetup(
    PresetKey("custom", id), name,
    openStrings(),
    capo, a4Hz ?: global,
)
