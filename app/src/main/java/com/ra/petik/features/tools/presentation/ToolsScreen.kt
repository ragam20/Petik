package com.ra.petik.features.tools.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.ra.petik.R
import com.ra.petik.common.views.NoteInputState
import com.ra.petik.core.designsystem.components.*
import com.ra.petik.core.designsystem.theme.Space
import com.ra.petik.core.tuning.model.TuningSetup
import com.ra.petik.core.tuning.model.displayNoteName

@Composable
fun ToolsScreen(chromatic: () -> Unit, capo: () -> Unit, reference: () -> Unit, back: () -> Unit) {
    Page(stringResource(R.string.tools), back) {
        for ((label, icon, action) in listOf(
            Triple(R.string.chromatic, R.drawable.ic_wave, chromatic),
            Triple(R.string.capo, R.drawable.ic_guitar, capo),
            Triple(R.string.reference, R.drawable.ic_speaker, reference),
        )) {
            Surface(action, shape = MaterialTheme.shapes.large) {
                ListItem(
                    headlineContent = { Text(stringResource(label)) },
                    leadingContent = { Icon(painterResource(icon), null, tint = MaterialTheme.colorScheme.primary) },
                    trailingContent = { Icon(painterResource(R.drawable.ic_chevron), null) },
                )
            }
        }
    }
}

@Composable
fun CapoScreen(
    active: TuningSetup,
    apply: (TuningSetup) -> Unit,
    save: (Int) -> Unit,
    back: () -> Unit,
) {
    var fret by rememberSaveable(active.capo) { mutableIntStateOf(active.capo) }
    val preview = remember(active, fret) { active.copy(capo = fret) }
    Page(stringResource(R.string.capo), back) {
        Text(active.name, style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.select_capo))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            for (position in 0..12) {
                FilterChip(fret == position, { fret = position },
                    label = { Text(stringResource(R.string.fret, position)) })
            }
        }
        Panel {
            preview.targets.forEachIndexed { i, target ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${target.number}   ${active.open[i].note}  →")
                    Text(stringResource(R.string.target_detail, target.note, target.frequency(active.a4Hz)),
                        color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        ChangeWarning(active, preview)
        Button({ apply(preview) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.apply)) }
        OutlinedButton({ save(fret) }, Modifier.fillMaxWidth()) {
            Text(stringResource(if (active.key.kind == "custom") R.string.save_to_preset else R.string.save_as_custom))
        }
        TextButton(back) { Text(stringResource(R.string.cancel)) }
    }
}

@Composable
fun ChromaticScreen(
    a4: Int,
    notation: String,
    change: (String) -> Unit,
    input: @Composable () -> NoteInputState,
    back: () -> Unit,
) {
    Page(stringResource(R.string.chromatic), back) {
        val note = input().reading
        Text(stringResource(R.string.a4_value, a4))
        Panel {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (note != null) {
                    val name = displayNoteName(note.midi, notation)
                    Text(name, style = MaterialTheme.typography.displayLarge, color = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.hz, note.hz), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.meter_reading, note.deviation))
                } else Text(stringResource(R.string.waiting))
            }
        }
        Text(stringResource(R.string.notation))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            FilterChip(notation == "sharp", { change("sharp") }, label = { Text(stringResource(R.string.sharp)) })
            FilterChip(notation == "flat", { change("flat") }, label = { Text(stringResource(R.string.flat)) })
        }
    }
}
