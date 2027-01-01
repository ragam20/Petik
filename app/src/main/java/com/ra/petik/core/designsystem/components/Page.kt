package com.ra.petik.core.designsystem.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ra.petik.R
import com.ra.petik.core.designsystem.theme.Space
import com.ra.petik.core.tuning.model.TuningSetup

@Composable
fun Page(title: String, back: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().padding(horizontal = Space.edge), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
            Row(Modifier.heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(back) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) }
                Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            }
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = Space.section),
                verticalArrangement = Arrangement.spacedBy(Space.md),
                content = content,
            )
        }
    }
}

@Composable
fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(Space.edge), verticalArrangement = Arrangement.spacedBy(Space.sm),
            content = content)
    }
}

@Composable
fun ChangeWarning(origin: TuningSetup, destination: TuningSetup) {
    if (origin.sameSession(destination)) return
    val warnings = destination.changesFrom(origin).filter { it.warn }
    if (warnings.isNotEmpty() && (origin.key != destination.key || origin.open != destination.open || origin.a4Hz != destination.a4Hz)) {
        Text(stringResource(if (destination.newStandard) R.string.new_standard_warning else R.string.tension_warning),
            color = MaterialTheme.colorScheme.tertiary)
        Text(warnings.joinToString("   ·   ") { "${it.from.number}   ${it.oldOpen.note} → ${it.newOpen.note}" })
    }
    if (origin.capo != destination.capo) Text(stringResource(R.string.capo_reminder, destination.capo))
    Text(stringResource(R.string.reset_checks), style = MaterialTheme.typography.bodyMedium)
}

@Composable
fun ConfirmChange(origin: TuningSetup, destination: TuningSetup, cancel: () -> Unit, proceed: () -> Unit) {
    AlertDialog(
        onDismissRequest = cancel,
        title = { Text(destination.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Text(stringResource(R.string.preset_setup, destination.a4Hz, destination.capo))
                ChangeWarning(origin, destination)
            }
        },
        confirmButton = { TextButton(proceed) { Text(stringResource(R.string.reviewed)) } },
        dismissButton = { Button(cancel) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun NumberSetting(title: Int, value: Int, range: IntRange, update: (Int) -> Unit) {
    val label = stringResource(title)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically) {
        Text(label)
        Stepper(value, range, label, Modifier.width(180.dp), update) {
            Text(value.toString(), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
fun Stepper(
    value: Int, range: IntRange, label: String, modifier: Modifier,
    update: (Int) -> Unit, content: @Composable () -> Unit,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        IconButton({ update(value - 1) }, enabled = value > range.first) {
            Icon(painterResource(R.drawable.ic_minus), stringResource(R.string.decrease, label))
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { content() }
        IconButton({ update(value + 1) }, enabled = value < range.last) {
            Icon(painterResource(R.drawable.ic_add), stringResource(R.string.increase, label))
        }
    }
}
