package com.ra.petik.features.settings.presentation

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ra.petik.R
import com.ra.petik.core.datastore.PetikSettings
import com.ra.petik.core.designsystem.components.*
import com.ra.petik.core.designsystem.theme.*
import com.ra.petik.core.tuning.model.PresetKey
import com.ra.petik.core.tuning.model.TuningSetup
import kotlin.math.roundToInt

private val themes = listOf(R.string.professional, R.string.nebula, R.string.midnight, R.string.vintage, R.string.paper)
private val languages = listOf(R.string.system_language, R.string.indonesian, R.string.english)

@Composable
fun SettingsScreen(open: (String) -> Unit, back: () -> Unit) {
    val settings = LocalSettings.current
    Page(stringResource(R.string.settings), back) {
        val sections = listOf(
            Triple("display", R.string.appearance_settings, stringResource(themes[PetikSettings.themes.indexOf(settings.theme)])),
            Triple("audio", R.string.audio_settings, stringResource(R.string.summary_tuning, settings.toleranceCents, settings.holdMs, settings.a4Hz)),
            Triple("data", R.string.data_settings, null),
            Triple("about", R.string.language_info, stringResource(languages[PetikSettings.languages.indexOf(settings.language)])),
        )
        for ((route, label, summary) in sections) {
            Surface({ open(route) }, shape = MaterialTheme.shapes.large) {
                ListItem(
                    headlineContent = { Text(stringResource(label)) },
                    supportingContent = summary?.let { { Text(it) } },
                    trailingContent = { Icon(painterResource(R.drawable.ic_chevron), null) },
                )
            }
        }
    }
}

@Composable
private fun Choices(title: Int, selected: String, values: List<String>, labels: List<Int>, change: (String) -> Unit) {
    Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        values.forEachIndexed { i, value ->
            FilterChip(selected == value, { change(value) }, label = { Text(stringResource(labels[i])) })
        }
    }
}

@Composable
private fun Toggle(label: Int, enabled: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = Space.touch).toggleable(enabled, role = Role.Switch, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text(stringResource(label), Modifier.weight(1f))
        Switch(enabled, null)
    }
}

@Composable
fun DisplaySettings(model: SettingsViewModel, back: () -> Unit) {
    val prefs = LocalSettings.current
    var preview by rememberSaveable(prefs.theme) { mutableStateOf(prefs.theme) }
    Page(stringResource(R.string.appearance_settings), back) {
        Choices(R.string.theme, preview, PetikSettings.themes, themes) { preview = it }
        PetikTheme(prefs.copy(theme = preview)) {
            Panel {
                val colors = MaterialTheme.colorScheme
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.edge)) {
                    Box(Modifier.size(100.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize().padding(Space.xs)) {
                            drawArc(colors.primary, 180f, 180f, false, style = Stroke(4.dp.toPx()))
                        }
                        Text("E2", style = MaterialTheme.typography.headlineSmall)
                    }
                    Column {
                        Text(stringResource(R.string.in_tune), color = colors.secondary)
                        Button({ model.update { it.copy(theme = preview) } }) { Text(stringResource(R.string.apply)) }
                    }
                }
            }
        }
        Panel {
            Choices(R.string.meter, prefs.meter, PetikSettings.meters,
                listOf(R.string.arc, R.string.ring, R.string.needle, R.string.horizontal, R.string.strobe)) { value ->
                model.update { it.copy(meter = value) }
            }
            Choices(R.string.layout, prefs.layout, PetikSettings.layouts,
                listOf(R.string.headstock, R.string.horizontal, R.string.vertical, R.string.buttons)) { value ->
                model.update { it.copy(layout = value) }
            }
            Choices(R.string.detail, prefs.detail, PetikSettings.details, listOf(R.string.simple, R.string.advanced)) { value ->
                model.update { it.copy(detail = value) }
            }
            Choices(R.string.graph, prefs.visualizer, PetikSettings.graphs,
                listOf(R.string.waveform, R.string.spectrum, R.string.off)) { value -> model.update { it.copy(visualizer = value) } }
        }
        Panel {
            Choices(R.string.motion, prefs.motion, PetikSettings.motions,
                listOf(R.string.light, R.string.normal, R.string.full)) { value -> model.update { it.copy(motion = value) } }
            Toggle(R.string.reduce_motion, prefs.reduceMotion) { value -> model.update { it.copy(reduceMotion = value) } }
        }
    }
}

@Composable
fun AudioSettings(model: SettingsViewModel, active: TuningSetup, overrides: Map<PresetKey, Int>, back: () -> Unit) {
    val prefs = LocalSettings.current
    var global by rememberSaveable { mutableStateOf(false) }
    var tolerance by rememberSaveable(prefs.toleranceCents) { mutableIntStateOf(prefs.toleranceCents) }
    var hold by rememberSaveable(prefs.holdMs) { mutableIntStateOf(prefs.holdMs) }
    var sensitivity by rememberSaveable(prefs.sensitivity) { mutableIntStateOf(prefs.sensitivity) }
    var auto by rememberSaveable(prefs.sensitivityAuto) { mutableStateOf(prefs.sensitivityAuto) }
    Page(stringResource(R.string.audio_settings), back) {
        Panel {
            Text(stringResource(R.string.global_a4))
            OutlinedButton({ global = true }) { Text(stringResource(R.string.a4_value, prefs.a4Hz)) }
            Text(stringResource(R.string.tolerance))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                for (value in PetikSettings.tolerances) {
                    FilterChip(value == tolerance, { tolerance = value }, label = { Text(stringResource(R.string.cents, value)) })
                }
            }
            NumberSetting(R.string.hold_ms, hold, 200..1000) { hold = it }
            Slider(hold.toFloat(), { hold = it.roundToInt() }, valueRange = 200f..1000f, steps = 15)
            Toggle(R.string.auto_sense, auto) { auto = it }
            if (!auto) {
                NumberSetting(R.string.sensitivity, sensitivity, 0..100) { sensitivity = it }
                Slider(sensitivity.toFloat(), { sensitivity = it.roundToInt() }, valueRange = 0f..100f)
            }
            val reset = tolerance != prefs.toleranceCents || hold != prefs.holdMs
            if (reset) Text(stringResource(R.string.reset_checks), color = MaterialTheme.colorScheme.tertiary)
            Button({
                model.update { it.copy(holdMs = hold, toleranceCents = tolerance, sensitivityAuto = auto, sensitivity = sensitivity) }
            }, enabled = reset || sensitivity != prefs.sensitivity || auto != prefs.sensitivityAuto) {
                Text(stringResource(R.string.apply))
            }
        }
        Panel {
            Choices(R.string.notation, prefs.notation, PetikSettings.notations, listOf(R.string.sharp, R.string.flat)) { value ->
                model.update { it.copy(notation = value) }
            }
            Text(stringResource(R.string.feedback), style = MaterialTheme.typography.titleMedium)
            Toggle(R.string.color_feedback, prefs.colorFeedback) { value -> model.update { it.copy(colorFeedback = value) } }
            Toggle(R.string.vibration, prefs.vibration) { value -> model.update { it.copy(vibration = value) } }
            Toggle(R.string.sound, prefs.sound) { value -> model.update { it.copy(sound = value) } }
        }
        Panel {
            Choices(R.string.profile, prefs.performance, PetikSettings.profiles,
                listOf(R.string.performance, R.string.balanced, R.string.battery)) { value -> model.update { it.copy(performance = value) } }
            Text(stringResource(R.string.timeout))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                for (m in PetikSettings.timeouts) {
                    FilterChip(m == prefs.idleMinutes, { model.update { it.copy(idleMinutes = m) } },
                        label = { Text(if (m == 0) stringResource(R.string.off) else stringResource(R.string.minutes, m)) })
                }
            }
        }
    }
    if (global) CalibrationDialog(active, null, prefs.a4Hz, overrides, { global = false }) { value ->
        model.update { it.copy(a4Hz = checkNotNull(value)) }
        global = false
    }
}

@Composable
fun AboutSettings(model: SettingsViewModel, back: () -> Unit) {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    Page(stringResource(R.string.language_info), back) {
        Choices(R.string.language, LocalSettings.current.language, PetikSettings.languages, languages) { value ->
            model.update { it.copy(language = value) }
        }
        Panel {
            Text(stringResource(R.string.version, version), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.privacy))
            OutlinedButton({
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
            }) { Text(stringResource(R.string.mic_settings)) }
        }
    }
}
