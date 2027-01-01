package com.ra.petik.core.tuning.data

import com.ra.petik.core.tuning.model.*
import java.io.IOException
import kotlinx.serialization.json.*

private val slug = Regex("[a-z0-9]+(?:-[a-z0-9]+)*")
private val noteName = Regex("[A-G][#b]?[0-9]")
private val naturalPitch = mapOf('C' to 0, 'D' to 2, 'E' to 4, 'F' to 5, 'G' to 7, 'A' to 9, 'B' to 11)
private val order = eStandard.map { it.number }

fun readCatalog(readText: () -> String): TuningCatalog = try {
    val root = Json.parseToJsonElement(readText()).jsonObject
    require(root.field("schemaVersion").integer() == 1 && root.field("catalogVersion").integer() == 1)
    require(root.field("stringOrder").jsonArray.map { it.integer() } == order)
    val rows = root.field("presets").jsonArray
    require(rows.size == 50)
    val presets = rows.map { parsePreset(it.jsonObject) }
    require(presets.map { it.key }.distinct().size == presets.size)
    require(presets.map { preset -> preset.strings.map { it.midi } }.distinct().size == presets.size)
    require(presets.map { it.category }.toSet() == TuningCategory.entries.toSet())
    require(presets.find { it.key == TuningCatalog.standardKey }?.strings == eStandard)
    TuningCatalog(presets)
} catch (_: IOException) {
    TuningCatalog.fallback()
} catch (_: IllegalArgumentException) {
    TuningCatalog.fallback()
}

private fun parsePreset(row: JsonObject): TuningPreset {
    val id = row.field("id").text()
    require(slug.matches(id))
    val categoryId = row.field("category").text()
    val category = requireNotNull(TuningCategory.entries.find { it.id == categoryId })
    val description = row.field("description").jsonObject
    val strings = row.field("strings").jsonArray
    require(strings.size == order.size)
    val targets = strings.mapIndexed { index, value ->
        val entry = value.jsonObject
        val number = entry.field("string").integer()
        val midi = entry.field("midi").integer()
        val note = entry.field("note").text()
        require(number == order[index] && midi in 28..76 && midiFor(note) == midi)
        require(entry.field("deltaSemitones").integer() == midi - eStandard[index].midi)
        StringTarget(number, note, midi)
    }
    val intervals = targets.zipWithNext { lower, higher -> higher.midi - lower.midi }
    require(intervals.all { it > 0 })
    when (category) {
        TuningCategory.Drop -> require(intervals == listOf(7, 5, 5, 4, 5))
        TuningCategory.DoubleDrop -> require(intervals == listOf(7, 5, 5, 4, 3))
        else -> Unit
    }
    return TuningPreset(
        PresetKey("builtin", id), row.field("name").text(), category,
        row.field("aliases").jsonArray.map { it.text() }, targets,
        description.field("id").text(), description.field("en").text(),
    )
}

private fun midiFor(note: String): Int {
    require(noteName.matches(note))
    val pitch = naturalPitch.getValue(note.first())
    val offset = when (note[1]) {
        '#' -> 1
        'b' -> -1
        else -> 0
    }
    return 12 * (note.last().digitToInt() + 1) + pitch + offset
}

private fun JsonObject.field(key: String) = requireNotNull(this[key])

private fun JsonElement.integer(): Int {
    require(!jsonPrimitive.isString)
    return jsonPrimitive.int
}

private fun JsonElement.text(): String {
    require(jsonPrimitive.isString && jsonPrimitive.content.isNotBlank())
    return jsonPrimitive.content
}
