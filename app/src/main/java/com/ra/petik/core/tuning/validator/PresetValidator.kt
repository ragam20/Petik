package com.ra.petik.core.tuning.validator

import com.ra.petik.core.tuning.model.PresetDraft
import com.ra.petik.core.tuning.model.searchKey
import java.text.Normalizer
import java.util.Locale

enum class PresetIssue {
    Name, DuplicateName, Strings, Order, Capo, Calibration, Category, Description,
    Artist, Song, Tags, DuplicateTag, Notes, Icon, Color,
}

class InvalidPreset(val issue: PresetIssue, val stringNo: Int? = null) : IllegalArgumentException()

private val hexColor = Regex("#[0-9A-Fa-f]{6}")

private fun String.clean(field: PresetIssue, max: Int, required: Boolean = false): String {
    val text = Normalizer.normalize(trim(), Normalizer.Form.NFC)
    if ((required && text.isEmpty()) || text.codePointCount(0, text.length) > max ||
        text.any { it.isISOControl() && !(field == PresetIssue.Notes && it == '\n') }
    ) throw InvalidPreset(field)
    return text
}

fun PresetDraft.validated(): PresetDraft {
    val title = name.clean(PresetIssue.Name, 60, required = true)
    if (midi.size != 6 || midi.any { it !in 28..76 }) throw InvalidPreset(PresetIssue.Strings)
    for (index in 1..5) {
        if (midi[index] <= midi[index - 1]) throw InvalidPreset(PresetIssue.Order, 6 - index)
    }
    if (capo !in 0..12) throw InvalidPreset(PresetIssue.Capo)
    if (a4Hz != null && a4Hz !in 415..466) throw InvalidPreset(PresetIssue.Calibration)
    val group = category.clean(PresetIssue.Category, 32, required = true)
    val detail = description.clean(PresetIssue.Description, 300)
    val performer = artist.clean(PresetIssue.Artist, 100)
    val track = song.clean(PresetIssue.Song, 100)
    if (tags.size > 12) throw InvalidPreset(PresetIssue.Tags)
    val labels = tags.map { it.clean(PresetIssue.Tags, 24, required = true) }
    if (labels.distinctBy(::searchKey).size != labels.size) throw InvalidPreset(PresetIssue.DuplicateTag)
    val memo = notes.replace("\r\n", "\n").clean(PresetIssue.Notes, 1000)
    if (icon !in PresetDraft.icons) throw InvalidPreset(PresetIssue.Icon)
    if (!hexColor.matches(color.trim())) throw InvalidPreset(PresetIssue.Color)
    return copy(
        name = title, midi = midi.toList(), category = group, description = detail,
        artist = performer, song = track, tags = labels, notes = memo, color = color.trim().uppercase(Locale.ROOT),
    )
}
