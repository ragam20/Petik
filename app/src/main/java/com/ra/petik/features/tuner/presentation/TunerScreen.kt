package com.ra.petik.features.tuner.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import androidx.tracing.trace
import com.ra.petik.R
import com.ra.petik.common.views.MicrophoneAccess
import com.ra.petik.common.views.MicrophonePrompt
import com.ra.petik.core.designsystem.theme.LocalSettings
import com.ra.petik.core.designsystem.theme.PetikTheme
import com.ra.petik.core.designsystem.theme.Space
import com.ra.petik.core.tuning.engine.Indication
import com.ra.petik.core.tuning.engine.Selection
import com.ra.petik.core.tuning.engine.SessionState
import com.ra.petik.core.tuning.model.eStandard
import com.ra.petik.features.tuner.presentation.components.AdvancedPanel
import com.ra.petik.features.tuner.presentation.components.Headstock
import com.ra.petik.features.tuner.presentation.components.TuningMeter

@Composable
fun TunerScreen(
    state: TunerUiState,
    onEvent: (TunerUiEvent) -> Unit,
    onPermission: () -> Unit,
    onProgress: () -> Unit,
    onCatalog: () -> Unit,
    onReference: () -> Unit,
    onCapo: () -> Unit = {},
    onA4: () -> Unit = {},
    setDetail: (String) -> Unit = {},
) {
    val hasInput = state.microphone == MicrophoneAccess.Granted
    Column(Modifier.fillMaxSize().padding(horizontal = Space.edge)
        .drawWithContent {
            trace("Petik.tunerDraw") { drawContent() }
            state.onReadingDrawn?.invoke()
        }, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.widthIn(max = 880.dp).fillMaxWidth().heightIn(min = 60.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            val compact = LocalDensity.current.fontScale > 1.35f
            val name = stringResource(R.string.app_name)
            Image(painterResource(R.drawable.ic_launcher_foreground), name.takeIf { compact },
                Modifier.size(32.dp).scale(1.85f))
            if (!compact) Text(name, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.weight(1f))
            if (hasInput) {
                val paused = state.paused != null
                FilledTonalButton(
                    { onEvent(TunerUiEvent.TogglePause) },
                    contentPadding = PaddingValues(horizontal = Space.md, vertical = Space.sm),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    Icon(painterResource(if (paused) R.drawable.ic_play else R.drawable.ic_pause), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(Space.xs))
                    Text(stringResource(if (paused) R.string.resume else R.string.pause))
                }
            } else {
                TextButton(onClick = onReference, contentPadding = PaddingValues(Space.sm)) {
                    ReferenceLabel()
                }
            }
        }
        HorizontalDivider(Modifier.widthIn(max = 880.dp), color = MaterialTheme.colorScheme.surfaceContainer)
        BoxWithConstraints(Modifier.widthIn(max = 880.dp).fillMaxSize()) {
            val height = maxHeight
            val wide = maxWidth >= 568.dp
            val controls: @Composable () -> Unit = {
                Setup(state, onEvent, onCatalog, onCapo, onA4)
                TuningMeter(state.session, state.paused, hasInput, state.lastNeedleCents)
                val advanced = state.settings.detail == "advanced"
                if (advanced) AdvancedPanel(state)
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    FilterChip(!advanced, { setDetail("simple") }, label = { Text(stringResource(R.string.simple)) })
                    FilterChip(advanced, { setDetail("advanced") }, label = { Text(stringResource(R.string.advanced)) })
                }
                if (!hasInput) MicrophonePrompt(state.microphone, onPermission)
                if (state.fallback) {
                    Text(stringResource(R.string.limited), style = MaterialTheme.typography.bodyMedium)
                    TextButton({ onEvent(TunerUiEvent.RetryCatalog) }) { Text(stringResource(R.string.retry)) }
                }
            }
            val strings: @Composable () -> Unit = {
                Headstock(state.targets, state.session.target?.number, state.session.passed) {
                    onEvent(TunerUiEvent.Select(it))
                }
                ProgressButton(state.session, onProgress)
                if (hasInput) {
                    OutlinedButton(
                        onClick = onReference,
                        modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth().heightIn(min = Space.touch),
                        shape = MaterialTheme.shapes.large,
                    ) { ReferenceLabel() }
                }
            }
            if (wide) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(Space.section)) {
                    for (content in listOf(controls, strings)) {
                        Column(
                            Modifier.weight(1f).verticalScroll(rememberScrollState()).heightIn(min = height)
                                .padding(vertical = Space.md),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(Space.md, Alignment.CenterVertically),
                        ) { content() }
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = height)
                        .padding(vertical = Space.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    controls()
                    Spacer(Modifier.height(Space.sm))
                    strings()
                }
            }
        }
    }
}

@Composable
private fun ReferenceLabel() {
    Icon(painterResource(R.drawable.ic_speaker), null, Modifier.size(20.dp))
    Spacer(Modifier.width(Space.sm))
    Text(stringResource(R.string.reference), textAlign = TextAlign.Center)
}

@Composable
private fun Setup(state: TunerUiState, onEvent: (TunerUiEvent) -> Unit, onCatalog: () -> Unit, onCapo: () -> Unit, onA4: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val fontScale = LocalDensity.current.fontScale
    FlowRow(
        Modifier.widthIn(max = 400.dp).fillMaxWidth().padding(bottom = Space.md),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Column {
            Row(Modifier.heightIn(min = Space.touch).clip(MaterialTheme.shapes.medium)
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.open_tunings), onClick = onCatalog)
                .padding(end = Space.sm), verticalAlignment = Alignment.CenterVertically) {
                Text(state.setup.name, style = MaterialTheme.typography.titleMedium)
                Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(18.dp), colors.primary)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                TextButton(onA4) { Text(stringResource(R.string.a4_value, state.setup.a4Hz)) }
                TextButton(onCapo) { Text(stringResource(R.string.capo) + " " + state.setup.capo) }
            }
        }
        if (state.session.guided) {
            Column {
                Text(stringResource(R.string.guided), color = colors.primary)
                OutlinedButton({ onEvent(TunerUiEvent.ExitGuide) }) { Text(stringResource(R.string.exit_guide)) }
            }
        } else Row(
            Modifier.selectableGroup().background(colors.surface, MaterialTheme.shapes.large),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Selection.entries.forEach { selection ->
                val auto = selection == Selection.Auto
                val selected = selection == state.session.mode
                Box(
                    Modifier.heightIn(min = Space.touch).clip(MaterialTheme.shapes.large)
                        .selectable(selected, role = Role.RadioButton) {
                            onEvent(if (auto) TunerUiEvent.Auto else TunerUiEvent.Manual)
                        }
                        .padding(Space.xs)
                        .background(if (selected) colors.primary else colors.surface, MaterialTheme.shapes.medium)
                        .heightIn(min = 40.dp).padding(horizontal = if (fontScale > 1.3f) Space.sm else Space.md),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(if (auto) R.string.auto_mode else R.string.manual_mode),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProgressButton(session: SessionState, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth().padding(vertical = Space.sm),
        color = colors.surface,
        shape = MaterialTheme.shapes.large,
    ) {
        Row(
            Modifier.padding(Space.md),
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(if (session.rechecking) R.string.second_round else R.string.first_round),
                        style = MaterialTheme.typography.labelMedium)
                    Text(stringResource(R.string.count_in_tune, session.passed.size),
                        style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    for (number in 6 downTo 1) {
                        val color = if (number !in session.passed) colors.outline.copy(alpha = 0.4f)
                            else if (LocalSettings.current.colorFeedback) colors.secondary else colors.onSurface
                        Spacer(Modifier.weight(1f).height(4.dp).background(color, MaterialTheme.shapes.small))
                    }
                }
            }
            Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(18.dp), colors.onSurfaceVariant)
        }
    }
}

@Preview(widthDp = 320, heightDp = 680, locale = "id")
@Preview(widthDp = 740, heightDp = 450)
@Preview(widthDp = 380, heightDp = 800)
@Composable
private fun TunerPreview(@PreviewParameter(MeterStates::class) session: SessionState) {
    PetikTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            TunerScreen(
                TunerUiState(microphone = MicrophoneAccess.Granted, session = session), {}, {}, {}, {}, {},
            )
        }
    }
}

internal class MeterStates : PreviewParameterProvider<SessionState> {
    private val measured = SessionState(target = eStandard.first(), measuredMidi = 40)
    override val values = sequenceOf(
        SessionState(),
        measured.copy(indication = Indication.Raise, deviation = -13.0),
        measured.copy(indication = Indication.Lower, deviation = 100.0, measuredMidi = 41),
        measured.copy(indication = Indication.Lower, deviation = 21.0),
        measured.copy(indication = Indication.InTune, deviation = 0.0, hold = 1f, first = setOf(6)),
    ).map { it.copy(needleCents = it.deviation) }
}
