package com.ra.petik.features.settings.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ra.petik.R
import com.ra.petik.core.designsystem.components.ChangeWarning
import com.ra.petik.core.designsystem.components.NumberSetting
import com.ra.petik.core.designsystem.theme.Space
import com.ra.petik.core.tuning.model.PresetKey
import com.ra.petik.core.tuning.model.TuningSetup

@Composable
fun CalibrationDialog(
    active: TuningSetup,
    preset: TuningSetup?,
    global: Int,
    overrides: Map<PresetKey, Int>,
    cancel: () -> Unit,
    save: (Int?) -> Unit,
) {
    val override = overrides[preset?.key]
    var inherit by rememberSaveable { mutableStateOf(preset != null && override == null) }
    var value by rememberSaveable { mutableIntStateOf(override ?: global) }
    val affectsActive = if (preset != null) active.key == preset.key else active.key !in overrides
    val effective = if (inherit) global else value
    AlertDialog(
        onDismissRequest = cancel,
        title = { Text(preset?.name ?: stringResource(R.string.global_a4)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                if (preset != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(inherit, { inherit = it })
                        Text(stringResource(R.string.inherit_a4, global))
                    }
                }
                if (!inherit) NumberSetting(R.string.calibration, value, 415..466) { value = it }
                if (affectsActive && effective != active.a4Hz) ChangeWarning(active, active.copy(a4Hz = effective))
            }
        },
        dismissButton = { Button(cancel) { Text(stringResource(R.string.cancel)) } },
        confirmButton = {
            TextButton({ save(if (inherit) null else value) }) { Text(stringResource(R.string.save)) }
        },
    )
}
