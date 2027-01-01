package com.ra.petik.core.tuning.model

import java.text.Normalizer
import java.util.Locale
import kotlinx.serialization.Serializable

val pitchNames = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
private val flatNames = listOf("C", "D♭", "D", "E♭", "E", "F", "G♭", "G", "A♭", "A", "B♭", "B")

fun noteName(midi: Int): String = pitchNames[midi % 12] + (midi / 12 - 1)

fun displayNoteName(midi: Int, notation: String): String =
    if (notation == "flat") flatNames[midi % 12] + (midi / 12 - 1) else noteName(midi).replace("#", "♯")

@Serializable
data class PresetDraft(
    val name: String = "",
    val midi: List<Int> = eStandard.map { it.midi },
    val category: String = "Personal",
    val description: String = "",
    val song: String = "",
    val artist: String = "",
    val notes: String = "",
    val tags: List<String> = emptyList(),
    val icon: String = "guitar",
    val color: String = "#FF974F",
    val capo: Int = 0,
    val a4Hz: Int? = null,
) {
    fun pattern(fret: Int = 0) = midi.joinToString("  ") { noteName(it + fret) }

    fun frequency(index: Int, globalA4: Int): Double {
        val target = StringTarget(6 - index, noteName(midi[index]), midi[index])
        return target.frequency(a4Hz ?: globalA4, capo)
    }

    companion object {
        val icons = listOf("guitar", "pick", "star", "music", "bookmark")
    }
}

data class CustomTuning(val id: String, val data: PresetDraft, val favorite: Boolean) {
    val key = PresetKey("custom", id)
    private val searchTerms = with(data) {
        (listOf(name, category, artist, song, description, notes, pattern()) + tags).map(::searchKey)
    }

    fun matches(query: String): Boolean {
        val term = searchKey(query)
        return searchTerms.any { term in it } || term.isNotEmpty() && matchesNotes(data.openStrings(), query)
    }
}

fun searchKey(text: String): String = Normalizer.normalize(text.trim(), Normalizer.Form.NFC).lowercase(Locale.ROOT)
