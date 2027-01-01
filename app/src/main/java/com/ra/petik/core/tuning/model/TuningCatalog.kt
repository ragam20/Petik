package com.ra.petik.core.tuning.model

enum class TuningCategory(val id: String) {
    Standard("standard"), Down("down"), Drop("drop"), DoubleDrop("double-drop"),
    OpenMajor("open-major"), OpenMinor("open-minor"), Modal("modal"), Regular("regular"),
    Alternative("alternative"), Experimental("experimental"),
}

data class PresetKey(val kind: String, val id: String)

data class TuningPreset(
    val key: PresetKey,
    val name: String,
    val category: TuningCategory?,
    val aliases: List<String>,
    val strings: List<StringTarget>,
    val descriptionId: String = "",
    val descriptionEn: String = "",
    val customCategory: String? = null,
)

class TuningCatalog(val presets: List<TuningPreset>, val limited: Boolean = false) {
    val standard = presets.single { it.key == standardKey }
    private val index = presets.map { SearchEntry(it) }

    fun search(query: String): List<TuningPreset> {
        val term = normalize(query)
        if (term.isEmpty()) return presets
        return index.mapNotNull { entry -> entry.rank(term)?.let { it to entry.preset } }
            .sortedBy { it.first }.map { it.second }
    }

    companion object {
        val standardKey = PresetKey("builtin", "e-standard")

        fun fallback() = TuningCatalog(
            listOf(TuningPreset(standardKey, "E Standard", TuningCategory.Standard, listOf("EADGBE"), eStandard)),
            limited = true,
        )
    }
}

private val spaces = Regex("\\s+")
private val flatToSharp = mapOf("db" to "c#", "eb" to "d#", "gb" to "f#", "ab" to "g#", "bb" to "a#")
private val sharpToFlat = flatToSharp.entries.associate { it.value to it.key }
private val flatNote = Regex("(?<![a-z])[degab]b(?![a-z])")

private fun normalize(value: String): String {
    val text = value.lowercase().replace('♯', '#').replace('♭', 'b')
    return flatNote.replace(text) { flatToSharp.getValue(it.value) }.replace(spaces, "")
}

private class SearchEntry(val preset: TuningPreset) {
    private val name = normalize(preset.name)
    private val aliases = preset.aliases.map(::normalize)
    private val patterns = patterns(preset.strings)

    fun rank(term: String): Int? = when {
        term == name -> 0
        term in aliases -> 1
        term in patterns -> 2
        term in name -> 3
        aliases.any { term in it } || patterns.any { term in it } -> 4
        else -> null
    }
}

internal fun matchesNotes(strings: List<StringTarget>, query: String): Boolean {
    val term = normalize(query)
    return patterns(strings).any { term in it }
}

private fun patterns(strings: List<StringTarget>): Set<String> {
    // In compact patterns a lowercase b can mean either a flat or the next note B.
    val notes = strings.map { it.note.dropLast(1).lowercase() }
    return setOf(
        notes.joinToString(""),
        notes.joinToString("") { flatToSharp[it] ?: it },
        notes.joinToString("") { sharpToFlat[it] ?: it },
    )
}
