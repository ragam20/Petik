package com.ra.petik.features.tunings.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.ra.petik.R
import com.ra.petik.core.designsystem.components.*
import com.ra.petik.core.designsystem.theme.Space
import com.ra.petik.core.tuning.model.*

@Composable
fun PresetScreen(
    origin: TuningSetup,
    preset: TuningSetup,
    description: String,
    favorite: Boolean,
    canFavorite: Boolean,
    playing: Int?,
    failed: Boolean,
    toggle: () -> Unit,
    play: (StringTarget?) -> Unit,
    duplicate: () -> Unit,
    calibrate: () -> Unit,
    apply: (Boolean) -> Unit,
    back: () -> Unit,
) {
    var compare by rememberSaveable(preset.key.id) { mutableStateOf(false) }
    var guided by rememberSaveable { mutableStateOf<Boolean?>(null) }
    fun select(guide: Boolean) {
        if (origin.sameSession(preset)) apply(guide) else guided = guide
    }
    val close: () -> Unit = { if (compare) compare = false else back() }
    BackHandler(compare, close)
    key(compare) {
        Page(stringResource(if (compare) R.string.compare else R.string.preset_details), close) {
            if (compare) {
                Text(origin.name, style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.preset_setup, origin.a4Hz, origin.capo))
                HorizontalDivider()
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(preset.name, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                if (!compare) IconToggleButton(favorite, { toggle() }, enabled = canFavorite) {
                    Icon(painterResource(if (favorite) R.drawable.ic_star_filled else R.drawable.ic_star),
                        stringResource(if (favorite) R.string.remove_favorite else R.string.add_favorite, preset.name))
                }
            }
            Text(stringResource(R.string.preset_setup, preset.a4Hz, preset.capo), color = MaterialTheme.colorScheme.primary)
            if (!compare && description.isNotBlank()) Text(description)
            if (failed) Text(stringResource(R.string.playback_error), color = MaterialTheme.colorScheme.error)
            Panel {
                preset.changesFrom(origin).forEachIndexed { index, change ->
                    val target = change.to
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        Text(target.number.toString(), style = MaterialTheme.typography.titleMedium)
                        Column(Modifier.weight(1f)) {
                            if (compare) {
                                Text("${change.from.note}  →  ${target.note}", style = MaterialTheme.typography.titleMedium,
                                    color = if (change.changed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                Text(stringResource(R.string.compare_open, change.oldOpen.note, change.newOpen.note))
                                Text(stringResource(R.string.compare_delta, change.semitones, change.cents),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                Text(stringResource(R.string.target_detail, target.note, target.frequency(preset.a4Hz)),
                                    style = MaterialTheme.typography.titleMedium)
                                Text(stringResource(R.string.open_delta, change.newOpen.note, change.newOpen.midi - eStandard[index].midi),
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (!compare) {
                            val active = playing == target.number
                            IconButton({ play(if (active) null else target) }) {
                                Icon(painterResource(if (active) R.drawable.ic_stop else R.drawable.ic_speaker),
                                    if (active) stringResource(R.string.stop)
                                    else stringResource(R.string.listen_string, target.number, target.note))
                            }
                        }
                    }
                    if (index < 5) HorizontalDivider()
                }
            }
            ChangeWarning(origin, preset)
            if (compare) {
                Button({ select(false) }, Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.quick))
                }
                OutlinedButton({ select(true) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.guided)) }
                OutlinedButton(close, Modifier.fillMaxWidth()) { Text(stringResource(R.string.cancel)) }
            } else {
                Button({ play(null); compare = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.use)) }
                OutlinedButton({ play(null); calibrate() }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.preset_a4)) }
                OutlinedButton(duplicate, Modifier.fillMaxWidth()) { Text(stringResource(R.string.duplicate)) }
            }
        }
    }
    guided?.let { mode ->
        ConfirmChange(origin, preset, { guided = null }) {
            guided = null
            apply(mode)
        }
    }
}
