package com.ra.petik.features.tuner.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ra.petik.R
import com.ra.petik.core.designsystem.theme.LocalSettings
import com.ra.petik.core.designsystem.theme.Space
import com.ra.petik.core.tuning.engine.Indication
import com.ra.petik.core.tuning.engine.Selection
import com.ra.petik.core.tuning.engine.SessionState
import com.ra.petik.core.tuning.model.displayNoteName
import com.ra.petik.features.tuner.presentation.PauseReason
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.delay

// Normalized distance from the target. Each half of the scale extends past a semitone.
private fun meterPosition(cents: Double) = (cents / (50.0 + abs(cents))).toFloat()

private class NeedleSpring {
    private var velocity = 0f
    private var previous = 0L
    private var paused = false

    fun pause(held: Boolean) {
        paused = true
        if (!held) velocity = 0f
    }

    fun frame(current: Float, target: Float, now: Long, savePower: Boolean): Float {
        val normalFrame = 1_000_000_000L / 60
        val elapsed = if (previous == 0L) normalFrame else now - previous
        if (savePower && previous != 0L && !paused && elapsed < 2 * normalFrame - 1_000_000L) return current
        previous = now
        // A hold freezes position. Decay momentum during the pause instead of
        // integrating the whole gap into the first frame after recovery.
        val dt = if (paused || elapsed > 2 * normalFrame + 1_000_000L) minOf(elapsed, normalFrame) else elapsed
        paused = false
        if (elapsed > dt) velocity *= exp(-42f * (elapsed - dt) / 1_000_000_000f)
        return step(current, target, dt)
    }

    // Critically damped motion, with a quicker response for large changes.
    private fun step(current: Float, target: Float, elapsedNanos: Long): Float {
        val delta = target - current
        if (velocity * delta < 0f) velocity = 0f
        val dt = elapsedNanos / 1_000_000_000f
        val speed = 42f + 12f * abs(delta).coerceAtMost(1f)
        val decay = exp(-speed * dt)
        val slope = speed * delta - velocity
        val remaining = (delta + slope * dt) * decay
        if (abs(remaining) < 0.001f || delta * remaining <= 0f) {
            velocity = 0f
            return target
        }
        velocity = (velocity + slope * speed * dt) * decay
        return target - remaining
    }
}

@Composable
private fun rememberNeedlePosition(target: Float, live: Boolean, held: Boolean, reset: Boolean): State<Float> {
    val settings = LocalSettings.current
    val latest = rememberUpdatedState(target)
    if (settings.reduceMotion || !android.animation.ValueAnimator.areAnimatorsEnabled()) return latest
    val position = remember { mutableFloatStateOf(target) }
    val spring = remember { NeedleSpring() }
    val savePower = settings.performance == "battery-saver"
    LaunchedEffect(live, held, reset, savePower) {
        if (reset) position.floatValue = 0f
        if (!live) {
            spring.pause(held)
            return@LaunchedEffect
        }
        // Retarget the same frame loop. Leave the displayed position in place on signal loss.
        snapshotFlow { latest.value }.collect {
            while (position.floatValue != latest.value) {
                withFrameNanos { now ->
                    position.floatValue = spring.frame(position.floatValue, latest.value, now, savePower)
                }
            }
        }
    }
    return position
}

private val ticks = intArrayOf(
    -1200, -600, -400, -300, -200, -150, -100, -75, -50, -40, -30, -25, -20, -15,
    -10, -9, -8, -7, -6, -5, -4, -3, -2, -1, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10,
    15, 20, 25, 30, 40, 50, 75, 100, 150, 200, 300, 400, 600, 1200,
)

@Composable
fun TuningMeter(session: SessionState, paused: PauseReason?, showHint: Boolean, lastNeedleCents: Double?) {
    val colors = MaterialTheme.colorScheme
    val settings = LocalSettings.current
    val color = if (!settings.colorFeedback) colors.onSurface else when (session.indication) {
        Indication.Raise, Indication.Select, Indication.Unstable, Indication.Noisy -> colors.tertiary
        Indication.Lower, Indication.Clipped -> colors.error
        Indication.InTune -> colors.secondary
        Indication.Hold -> colors.primary
        Indication.Waiting -> colors.onSurfaceVariant
    }
    val deviation = session.needleCents
    val target = meterPosition(deviation ?: lastNeedleCents ?: 0.0)
    val mark = rememberNeedlePosition(
        target, live = deviation != null && !session.needleHeld, held = session.needleHeld,
        reset = deviation == null && lastNeedleCents == null,
    )
    val needleColor = when {
        deviation == null -> colors.onSurfaceVariant.copy(alpha = 0.7f)
        session.needleHeld -> colors.onSurface
        session.indication == Indication.Select -> colors.onSurfaceVariant
        else -> color
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val reading = deviation?.let { stringResource(R.string.meter_reading, it) }
        val fontScale = LocalDensity.current.fontScale
        val largeText = fontScale > 1.15f
        val meter = settings.meter
        if (meter != "arc180") {
            AlternateMeter(meter, mark, session, needleColor)
            Note(session, true)
        } else BoxWithConstraints(
            Modifier.widthIn(max = 352.dp).fillMaxWidth().semantics(mergeDescendants = true) {
                if (reading != null) stateDescription = reading
            },
            contentAlignment = Alignment.BottomCenter,
        ) {
            val size = maxWidth
            val labelSpace = (20 * fontScale).dp
            Dial(mark, deviation != null, session.hold, needleColor,
                Modifier.fillMaxWidth().height(size * 0.5f + Space.md + labelSpace))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Space.sm),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(stringResource(R.string.meter_low), color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                Text(stringResource(R.string.meter_high), color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            }
            if (!largeText) {
                Box(Modifier.padding(bottom = labelSpace)) { Note(session, size < 300.dp || fontScale > 1.1f) }
            }
        }
        if (largeText && meter == "arc180") Note(session, true)
        if (showHint) Hint(session, paused, color)
    }
}

@Composable
private fun Note(session: SessionState, compact: Boolean) {
    val target = session.target
    val notation = LocalSettings.current.notation
    val measured = session.measuredMidi?.let { displayNoteName(it, notation) } ?: stringResource(R.string.no_target)
    val description = stringResource(R.string.measured_note, measured)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = if (target != null) {
                stringResource(R.string.meter_target, target.number, displayNoteName(target.midi, notation))
            } else stringResource(R.string.measured),
            style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Text(
            text = measured,
            modifier = Modifier.clearAndSetSemantics { contentDescription = description },
            style = if (compact) MaterialTheme.typography.displayMedium else MaterialTheme.typography.displayLarge,
            color = if (session.measuredMidi == null) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun Dial(positionState: State<Float>, live: Boolean, hold: Float, tint: Color, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val tolerance = LocalSettings.current.toleranceCents
    val good = if (LocalSettings.current.colorFeedback) colors.secondary else colors.onSurface
    Canvas(modifier) {
        val r = size.width * 0.475f
        val hub = Offset(center.x, r + 6.dp.toPx())
        fun point(position: Float, scale: Float): Offset {
            val angle = PI * (1.5 + position * 0.5)
            return hub + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * (r * scale)
        }
        fun arc(radius: Float, color: Color, from: Float, span: Float, width: Float) {
            val length = radius * r
            drawArc(color, from, span, false, hub - Offset(length, length),
                Size(length * 2, length * 2), style = Stroke(width, cap = StrokeCap.Round))
        }
        val illumination = if (live) tint else colors.outline
        drawArc(
            Brush.radialGradient(listOf(Color.Transparent, illumination.copy(alpha = 0.065f)), hub, r),
            180f, 180f, true, hub - Offset(r, r), Size(r * 2, r * 2),
        )
        arc(1f, colors.surfaceContainer, 180f, 180f, 4.dp.toPx())
        val limit = 90f * meterPosition(tolerance.toDouble())
        arc(1f, good.copy(alpha = 0.8f), 270f - limit, limit * 2, 4.dp.toPx())
        for (tick in ticks) {
            val position = meterPosition(tick.toDouble())
            val major = tick % 10 == 0
            val medium = tick % 5 == 0
            val inner = if (major) 0.79f else if (medium) 0.85f else 0.89f
            val stroke = if (major) 2.dp else 1.dp
            val color = when {
                abs(tick) <= tolerance -> good
                major -> colors.onSurfaceVariant
                else -> colors.outline.copy(alpha = if (medium) 0.9f else 0.55f)
            }
            drawLine(color, point(position, inner), point(position, 0.94f), stroke.toPx())
        }
        if (hold > 0f) arc(0.74f, tint, 234f, 72 * hold, 3.dp.toPx())
        val mark = positionState.value
        val tip = point(mark, 1f)
        if (live) drawCircle(tint.copy(alpha = 0.2f), 10.dp.toPx(), tip)
        drawLine(tint, point(mark, 0.73f), tip, 3.dp.toPx(), StrokeCap.Round)
        drawNeedleTip(tip, live, tint, colors.surface)
    }
}

private fun DrawScope.drawNeedleTip(tip: Offset, live: Boolean, tint: Color, surface: Color) {
    val radius = 5.dp.toPx()
    if (!live) {
        drawCircle(surface, radius, tip)
        drawCircle(tint, radius, tip, style = Stroke(2.dp.toPx()))
    } else {
        drawCircle(tint, radius, tip)
    }
}

@Composable
private fun Hint(session: SessionState, paused: PauseReason?, tint: Color) {
    val text = when (paused) {
        PauseReason.User -> R.string.paused
        PauseReason.Idle -> R.string.idle
        PauseReason.Finished -> R.string.ready
        null -> when (session.indication) {
            Indication.Waiting -> if (session.mode == Selection.Manual && session.target == null)
                R.string.select_manual else R.string.waiting
            Indication.Select -> R.string.select_string
            Indication.Noisy -> R.string.noisy
            Indication.Clipped -> R.string.clipped
            Indication.Unstable -> R.string.unstable
            Indication.Raise -> R.string.raise
            Indication.Lower -> R.string.lower
            Indication.Hold -> R.string.hold
            Indication.InTune -> R.string.in_tune
        }
    }
    val icon = when (session.indication) {
        Indication.Raise -> R.drawable.ic_arrow_up
        Indication.Lower -> R.drawable.ic_arrow_down
        Indication.InTune -> R.drawable.ic_check
        Indication.Select -> R.drawable.ic_hand
        Indication.Waiting -> if (paused == null) R.drawable.ic_wave else null
        else -> null
    }
    Row(
        modifier = Modifier.heightIn(min = Space.touch).semantics(mergeDescendants = true) {
            liveRegion = LiveRegionMode.Polite
        },
        horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(painterResource(icon), null, tint = tint)
        val target = session.target
        val different = target != null && session.measuredMidi != null && session.measuredMidi != target.midi
        val label = when {
            paused != null -> stringResource(text)
            session.indication == Indication.InTune && target != null -> stringResource(R.string.passed_label, target.number)
            different && (session.indication == Indication.Raise || session.indication == Indication.Lower) -> {
                val instruction = if (session.indication == Indication.Raise) R.string.raise_to else R.string.lower_to
                stringResource(instruction, displayNoteName(target.midi, LocalSettings.current.notation))
            }
            else -> stringResource(text)
        }
        Text(label, color = tint, textAlign = TextAlign.Center,
            style = if (different) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun AlternateMeter(meter: String, positionState: State<Float>, session: SessionState, tint: Color) {
    val colors = MaterialTheme.colorScheme
    val settings = LocalSettings.current
    val tolerance = settings.toleranceCents
    val deviation = session.needleCents
    val ring = meter == "ring360"
    val needle = meter == "needle"
    val strobe = meter == "strobe"
    val motion = strobe && session.indication != Indication.Select && !settings.reduceMotion &&
        android.animation.ValueAnimator.areAnimatorsEnabled()
    var phase by remember { mutableFloatStateOf(0f) }
    val running = motion && !session.needleHeld && deviation != null && deviation != 0.0
    LaunchedEffect(running, settings.performance) {
        if (!running) return@LaunchedEffect
        var previous = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            phase = (phase + positionState.value * (now - previous) / 160_000_000f) % 1f
            previous = now
            if (settings.performance == "battery-saver") delay(18)
        }
    }
    val height = if (ring) 192.dp else if (needle) 148.dp else 74.dp
    Canvas(Modifier.widthIn(max = 352.dp).fillMaxWidth().height(height).padding(Space.md)) {
        val hub = if (needle) Offset(center.x, size.height) else center
        val radius = if (needle) minOf(size.height, center.x) else minOf(center.y, center.x)
        fun point(position: Float, scale: Float): Offset {
            if (!needle && !ring) return Offset(center.x + position * center.x, center.y)
            val angle = PI * (-0.5 + position * (if (ring) 0.9 else 0.45))
            return hub + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * (radius * scale)
        }
        if (strobe && deviation != null && motion) {
            val period = size.width / 14f
            for (i in -1..15) {
                val x = (i + phase) * period
                if (x in 0f..size.width) drawLine(tint.copy(alpha = 0.36f), Offset(x, 0f), Offset(x, size.height),
                    period * 0.45f)
            }
        }
        for (i in ticks) {
            val position = meterPosition(i.toDouble())
            val major = i % 10 == 0
            val a = point(position, 1f)
            val b = if (ring || needle) point(position, if (major) 0.78f else 0.9f)
                else Offset(a.x, if (major || abs(i) == tolerance) 0f else center.y * 0.65f)
            val edge = abs(i) == tolerance || i == 0
            val color = when {
                abs(i) <= tolerance && settings.colorFeedback -> colors.secondary
                edge -> colors.onSurface
                else -> colors.outline
            }
            drawLine(color, a, b, (if (edge) 2.dp else 1.dp).toPx())
        }
        val mark = positionState.value
        val tip = point(mark, 1f)
        when {
            ring -> drawLine(tint, point(mark, 0.56f), tip, 4.dp.toPx())
            needle -> drawLine(tint, hub, tip, 3.dp.toPx())
            else -> drawLine(tint, Offset(tip.x, 0f), Offset(tip.x, size.height), 3.dp.toPx())
        }
        drawNeedleTip(tip, deviation != null, tint, colors.surface)
    }
    Row(Modifier.widthIn(max = 352.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(R.string.meter_low), style = MaterialTheme.typography.labelMedium)
        Text(deviation?.let { stringResource(R.string.meter_reading, it) } ?: stringResource(R.string.no_target),
            modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
        Text(stringResource(R.string.meter_high), style = MaterialTheme.typography.labelMedium)
    }
    if (session.hold > 0f) LinearProgressIndicator(progress = { session.hold }, modifier = Modifier.widthIn(max = 352.dp), color = tint)
}
