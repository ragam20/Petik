package com.ra.petik.features.tuner.presentation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ra.petik.R
import com.ra.petik.core.designsystem.theme.LocalSettings
import com.ra.petik.core.designsystem.theme.Space

@Composable
private fun SessionPage(title: String, back: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = Space.edge),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.widthIn(max = 480.dp).fillMaxWidth().heightIn(min = 60.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(back) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) }
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        }
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(vertical = Space.edge),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Space.md),
            content = content,
        )
    }
}

@Composable
fun ProgressScreen(state: TunerUiState, onEvent: (TunerUiEvent) -> Unit, back: () -> Unit) {
    val session = state.session
    val colors = MaterialTheme.colorScheme
    val settings = LocalSettings.current
    val good = if (settings.colorFeedback) colors.secondary else colors.onSurface
    val finished = session.complete
    val checks = remember { Animatable(if (finished && state.showProgress && !settings.reduceMotion && android.animation.ValueAnimator.areAnimatorsEnabled()) 0f else 1f) }
    LaunchedEffect(Unit) {
        onEvent(TunerUiEvent.ProgressShown)
        if (checks.value < 1f) checks.animateTo(1f, tween(when (settings.motion) { "light" -> 180; "full" -> 600; else -> 450 }))
    }
    SessionPage(stringResource(R.string.progress), back) {
        val title = when {
            finished -> stringResource(R.string.ready)
            session.rechecking && session.second.isEmpty() -> stringResource(R.string.check_again)
            else -> stringResource(R.string.count_in_tune, session.passed.size)
        }
        Text(title, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = if (finished) good else colors.onSurface,
            textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineSmall)
        val initial = stringResource(R.string.first_round)
        val recheck = stringResource(R.string.second_round)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            listOf(stringResource(R.string.string_column), initial, recheck).forEach {
                Text(it, Modifier.weight(1f), textAlign = TextAlign.Center,
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            }
        }
        Column(Modifier.background(colors.surface, MaterialTheme.shapes.large)) {
            state.targets.forEach { target ->
                Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
                    val label = stringResource(R.string.string_note, target.number, target.note)
                    Text("${target.number}  ${target.note}", Modifier.weight(1f).clearAndSetSemantics {
                        contentDescription = label
                    }, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                    for (round in 1..2) {
                        val passed = target.number in if (round == 1) session.first else session.second
                        val status = stringResource(if (passed) R.string.in_tune else R.string.not_yet)
                        val summary = stringResource(R.string.progress_label, if (round == 1) initial else recheck, status)
                        Box(Modifier.weight(1f).semantics { contentDescription = summary }, contentAlignment = Alignment.Center) {
                            if (passed) {
                                Icon(painterResource(R.drawable.ic_check), null, Modifier.graphicsLayer {
                                    if (round == 2) scaleX = checks.value
                                    scaleY = scaleX
                                }, good)
                            } else {
                                Spacer(Modifier.size(7.dp).background(colors.outline, CircleShape))
                            }
                        }
                    }
                }
                if (target.number != 1) HorizontalDivider(color = colors.surfaceContainer)
            }
        }
        Button(
            onClick = {
                if (finished) onEvent(TunerUiEvent.Finish)
                back()
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = Space.touch),
            shape = MaterialTheme.shapes.large,
        ) {
            Text(stringResource(when {
                finished -> R.string.done
                session.rechecking && session.second.isEmpty() -> R.string.start_check
                else -> R.string.back_tuner
            }))
        }
        if (finished) {
            TextButton({
                onEvent(TunerUiEvent.Recheck)
                back()
            }) { Text(stringResource(R.string.again)) }
        }
    }
}

@Composable
fun ReferenceScreen(state: TunerUiState, onEvent: (TunerUiEvent) -> Unit, back: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val playing = state.targets.find { it.number == state.playing }
    SessionPage(stringResource(R.string.reference), back) {
        Text(state.setup.name, style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.preset_setup, state.setup.a4Hz, state.setup.capo), color = colors.onSurfaceVariant)
        Box(Modifier.heightIn(min = 84.dp).semantics { liveRegion = LiveRegionMode.Polite },
            contentAlignment = Alignment.Center) {
            when {
                state.playbackFailed -> Text(stringResource(R.string.playback_error), color = colors.error)
                playing == null -> Text(stringResource(R.string.reference_help),
                    textAlign = TextAlign.Center, color = colors.onSurfaceVariant)
                else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.playing, playing.note), color = colors.primary,
                        style = MaterialTheme.typography.headlineSmall)
                    Text(stringResource(R.string.scoring_paused), color = colors.onSurfaceVariant)
                }
            }
        }
        state.targets.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                pair.forEach { target ->
                    val active = target == playing
                    Surface(
                        selected = active,
                        onClick = { onEvent(TunerUiEvent.Play(target, state.setup.a4Hz)) },
                        modifier = Modifier.weight(1f),
                        color = if (active) colors.primary else colors.surface,
                        contentColor = if (active) colors.onPrimary else colors.onSurface,
                        shape = MaterialTheme.shapes.large,
                    ) {
                        Column(
                            Modifier.padding(Space.md),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(Space.xs),
                        ) {
                            Text(stringResource(R.string.number_label, target.number), style = MaterialTheme.typography.labelMedium)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                                Icon(painterResource(if (active) R.drawable.ic_wave else R.drawable.ic_play), null,
                                    Modifier.size(20.dp))
                                Text(target.note, style = MaterialTheme.typography.headlineSmall)
                            }
                        }
                    }
                }
            }
        }
        Button(
            onClick = { onEvent(TunerUiEvent.Stop) },
            enabled = playing != null,
            modifier = Modifier.fillMaxWidth().heightIn(min = Space.touch),
            shape = MaterialTheme.shapes.large,
        ) {
            Icon(painterResource(R.drawable.ic_stop), null, Modifier.size(18.dp))
            Spacer(Modifier.width(Space.sm))
            Text(stringResource(R.string.stop))
        }
    }
}
