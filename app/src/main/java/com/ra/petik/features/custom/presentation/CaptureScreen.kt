package com.ra.petik.features.custom.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ra.petik.R
import com.ra.petik.common.views.*
import com.ra.petik.core.designsystem.components.Page
import com.ra.petik.core.designsystem.components.Panel
import com.ra.petik.core.designsystem.theme.Space
import com.ra.petik.core.tuning.model.eStandard
import com.ra.petik.core.tuning.model.noteName

@Composable
fun CaptureScreen(
    a4: Int,
    input: @Composable (Int) -> NoteInputState,
    edit: (List<Int>) -> Unit,
    back: () -> Unit,
) {
    var confirmed by rememberSaveable { mutableStateOf(false) }
    var accepted by rememberSaveable { mutableStateOf(intArrayOf()) }
    var attempt by rememberSaveable { mutableIntStateOf(0) }
    Page(stringResource(R.string.capture), back) {
        Text(stringResource(R.string.remove_capo))
        Text(stringResource(R.string.preset_setup, a4, 0), color = MaterialTheme.colorScheme.primary)
        if (!confirmed) {
            Button({ confirmed = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.capo_zero)) }
        } else {
            val number = 6 - accepted.size
            Text(stringResource(R.string.number_label, number), style = MaterialTheme.typography.titleLarge)
            if (accepted.isNotEmpty()) Text(accepted.joinToString("   ·   ") { noteName(it) })
            val state = input(attempt)
            val note = state.reading
            val issue = when {
                note == null || !state.stable -> null
                note.midi !in 28..(76 - number + 1) -> stringResource(R.string.invalid_strings)
                note.midi <= (accepted.lastOrNull() ?: 27) -> stringResource(R.string.invalid_order, number, number + 1)
                else -> null
            }
            Panel {
                Text(note?.let { noteName(it.midi) } ?: stringResource(R.string.no_target),
                    style = MaterialTheme.typography.displayMedium)
                if (note != null) Text(stringResource(R.string.meter_reading, note.deviation))
                Text(issue ?: stringResource(if (state.stable) R.string.capture_hint else R.string.waiting),
                    color = if (issue == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Button({
                        val notes = accepted + checkNotNull(note).midi
                        if (notes.size == 6) edit(notes.toList()) else {
                            accepted = notes
                            attempt++
                        }
                    }, enabled = state.stable && issue == null) { Text(stringResource(R.string.accept)) }
                    OutlinedButton({ attempt++ }) { Text(stringResource(R.string.retry)) }
                }
            }
        }
        TextButton({ edit(accepted.toList() + eStandard.drop(accepted.size).map { it.midi }) }) {
            Text(stringResource(R.string.manual_entry))
        }
    }
}
