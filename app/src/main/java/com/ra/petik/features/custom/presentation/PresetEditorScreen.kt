package com.ra.petik.features.custom.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ra.petik.R
import com.ra.petik.core.designsystem.components.NumberSetting
import com.ra.petik.core.designsystem.components.Stepper
import com.ra.petik.core.designsystem.theme.Space
import com.ra.petik.core.tuning.model.PresetDraft
import com.ra.petik.core.tuning.model.noteName
import com.ra.petik.core.tuning.model.pitchNames
import com.ra.petik.core.tuning.validator.PresetIssue

@Composable
internal fun PresetEditorScreen(
    editor: PresetEditor,
    playing: Int?,
    globalA4: Int,
    change: (PresetDraft) -> Unit,
    preview: (Int) -> Unit,
) {
    val draft = editor.draft
    val issue = editor.issue
    var picking by rememberSaveable { mutableStateOf<Int?>(null) }
    val colors = MaterialTheme.colorScheme
    fun tune(index: Int, midi: Int) {
        change(draft.copy(midi = draft.midi.toMutableList().apply { set(index, midi) }))
    }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = Space.edge),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Entry(R.string.preset_name, draft.name, when (issue) {
            PresetIssue.Name -> R.string.invalid_name
            PresetIssue.DuplicateName -> R.string.duplicate_name
            else -> null
        }) { change(draft.copy(name = it)) }
        Text(stringResource(R.string.open_strings), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.edit_strings_hint), style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant)
        Surface(shape = MaterialTheme.shapes.large, color = colors.surface) {
            Column(Modifier.fillMaxWidth().padding(Space.sm)) {
                draft.midi.forEachIndexed { index, midi ->
                    val number = 6 - index
                    val error = editor.invalidString == number
                    val note = noteName(midi)
                    val label = stringResource(R.string.string_note, number, note)
                    val focus = remember { FocusRequester() }
                    val bring = remember { BringIntoViewRequester() }
                    LaunchedEffect(error) {
                        if (error) {
                            focus.requestFocus()
                            bring.bringIntoView()
                        }
                    }
                    Row(Modifier.fillMaxWidth().bringIntoViewRequester(bring), verticalAlignment = Alignment.CenterVertically) {
                        Text(number.toString(), Modifier.padding(horizontal = Space.sm),
                            color = if (error) colors.error else colors.onSurfaceVariant)
                        Stepper(midi, 28..76, label, Modifier.weight(1f), { tune(index, it) }) {
                            TextButton(
                                onClick = { picking = index },
                                modifier = Modifier.focusRequester(focus).semantics { contentDescription = label },
                                contentPadding = PaddingValues(Space.xs),
                            ) {
                                Text(note, style = MaterialTheme.typography.titleMedium)
                                Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(16.dp).rotate(90f))
                            }
                        }
                        val active = playing == index
                        IconButton({ preview(index) }) {
                            Icon(
                                painterResource(if (active) R.drawable.ic_stop else R.drawable.ic_speaker),
                                if (active) stringResource(R.string.stop) else stringResource(R.string.listen_string, number, noteName(midi + draft.capo)),
                                tint = if (active) colors.primary else colors.onSurface,
                            )
                        }
                    }
                    if (error) Text(stringResource(R.string.invalid_order, number, number + 1),
                        color = colors.error, style = MaterialTheme.typography.bodyMedium)
                    if (index < 5) HorizontalDivider(color = colors.surfaceContainer)
                }
            }
        }
        if (issue == PresetIssue.Strings) Text(stringResource(R.string.invalid_strings), color = colors.error)
        NumberSetting(R.string.capo, draft.capo, 0..12) { change(draft.copy(capo = it)) }
        if (draft.capo > 0) {
            Text(stringResource(R.string.capo_target, draft.pattern(draft.capo)), color = colors.primary)
        }
        val inherited = draft.a4Hz == null
        Row(
            Modifier.fillMaxWidth().heightIn(min = Space.touch).toggleable(inherited, role = Role.Checkbox) {
                change(draft.copy(a4Hz = if (it) null else globalA4))
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Checkbox(checked = inherited, onCheckedChange = null)
            Text(stringResource(R.string.inherit_a4, globalA4))
        }
        draft.a4Hz?.let { hz ->
            NumberSetting(R.string.calibration, hz, 415..466) { change(draft.copy(a4Hz = it)) }
        }
        HorizontalDivider()
        Text(stringResource(R.string.preset_info), style = MaterialTheme.typography.titleMedium)
        Entry(R.string.category, draft.category, R.string.invalid_category.takeIf { issue == PresetIssue.Category }) {
            change(draft.copy(category = it))
        }
        Entry(R.string.description, draft.description, R.string.invalid_description.takeIf { issue == PresetIssue.Description }, 2) {
            change(draft.copy(description = it))
        }
        Entry(R.string.artist, draft.artist, R.string.invalid_credit.takeIf { issue == PresetIssue.Artist }) {
            change(draft.copy(artist = it))
        }
        Entry(R.string.song, draft.song, R.string.invalid_credit.takeIf { issue == PresetIssue.Song }) {
            change(draft.copy(song = it))
        }
        Entry(R.string.tag_lines, draft.tags.joinToString("\n"), when (issue) {
            PresetIssue.Tags -> R.string.invalid_tags
            PresetIssue.DuplicateTag -> R.string.duplicate_tag
            else -> null
        }, 2) { change(draft.copy(tags = if (it.isEmpty()) emptyList() else it.lines())) }
        Entry(R.string.notes, draft.notes, R.string.invalid_notes.takeIf { issue == PresetIssue.Notes }, 3) {
            change(draft.copy(notes = it))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            PresetMark(draft)
            Text(stringResource(R.string.appearance), style = MaterialTheme.typography.titleMedium)
        }
        FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            for (icon in PresetDraft.icons) {
                val label = when (icon) {
                    "guitar" -> R.string.icon_guitar
                    "pick" -> R.string.icon_pick
                    "star" -> R.string.icon_star
                    "music" -> R.string.icon_music
                    else -> R.string.icon_bookmark
                }
                FilledTonalIconToggleButton(
                    icon == draft.icon, { change(draft.copy(icon = icon)) },
                    colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                        containerColor = colors.surfaceContainer, contentColor = colors.onSurface,
                        checkedContainerColor = colors.primary, checkedContentColor = colors.onPrimary,
                    ),
                ) {
                    Icon(painterResource(presetIcon(icon)), stringResource(label))
                }
            }
        }
        FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            for (swatch in listOf(colors.primary, colors.secondary, colors.tertiary, colors.error, colors.onSurface)) {
                val hex = "#%06X".format(swatch.toArgb() and 0xffffff)
                val selected = draft.color.equals(hex, ignoreCase = true)
                Box(
                    Modifier.size(Space.touch).selectable(selected, role = Role.RadioButton) {
                        change(draft.copy(color = hex))
                    }.semantics { contentDescription = hex }.padding(Space.sm).background(swatch, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) Icon(painterResource(R.drawable.ic_check), null, tint = colors.onPrimary)
                }
            }
        }
        Entry(R.string.preset_color, draft.color, R.string.invalid_color.takeIf { issue == PresetIssue.Color }) {
            change(draft.copy(color = it))
        }
    }
    picking?.let { index ->
        NotePicker(draft.midi[index], 6 - index, onDismiss = { picking = null }) {
            tune(index, it)
            picking = null
        }
    }
}

@Composable
private fun Entry(label: Int, value: String, error: Int?, lines: Int = 1, onChange: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(error) { if (error != null) focus.requestFocus() }
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth().focusRequester(focus),
        label = { Text(stringResource(label)) },
        isError = error != null,
        supportingText = if (error == null) null else { { Text(stringResource(error)) } },
        singleLine = lines == 1, minLines = lines,
    )
}

@Composable
private fun NotePicker(initial: Int, number: Int, onDismiss: () -> Unit, onSelect: (Int) -> Unit) {
    var pitch by rememberSaveable { mutableIntStateOf(initial % 12) }
    var octave by rememberSaveable { mutableIntStateOf(initial / 12 - 1) }
    val midi = (octave + 1) * 12 + pitch
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.string_note, number, noteName(midi))) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    pitchNames.forEachIndexed { index, name ->
                        FilterChip(index == pitch, { pitch = index }, label = { Text(name) })
                    }
                }
                NumberSetting(R.string.octave, octave, 1..5) { octave = it }
                if (midi !in 28..76) Text(stringResource(R.string.invalid_strings), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton({ onSelect(midi) }, enabled = midi in 28..76) { Text(stringResource(R.string.select_note)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
