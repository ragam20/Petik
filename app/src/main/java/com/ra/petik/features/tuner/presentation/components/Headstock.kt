package com.ra.petik.features.tuner.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.ra.petik.R
import com.ra.petik.core.designsystem.theme.LocalSettings
import com.ra.petik.core.designsystem.theme.Space
import com.ra.petik.core.tuning.model.StringTarget
import com.ra.petik.core.tuning.model.displayNoteName

@Composable
fun Headstock(
    targets: List<StringTarget>,
    active: Int?,
    passed: Set<Int>,
    onPick: (StringTarget) -> Unit,
) {
    BoxWithConstraints(
        Modifier.widthIn(max = 400.dp).fillMaxWidth().selectableGroup().semantics { isTraversalGroup = true },
        contentAlignment = Alignment.Center,
    ) {
        val scale = LocalDensity.current.fontScale
        val layout = LocalSettings.current.layout
        if (layout == "horizontal") {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                for (target in targets) {
                    Peg(target, target.number == active, target.number in passed, Modifier.fillMaxWidth(), onPick)
                }
            }
        } else if (layout == "vertical" && maxWidth >= 308.dp && scale <= 1.15f) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                for (target in targets) {
                    Peg(target, target.number == active, target.number in passed, Modifier.weight(1f), onPick, true)
                }
            }
        } else if (layout != "headstock" || maxWidth < 292.dp || scale > 1.15f) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                targets.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        pair.forEach { target ->
                            Peg(target, target.number == active, target.number in passed, Modifier.weight(1f), onPick)
                        }
                    }
                }
            }
        } else {
            val width = (maxWidth * 0.28f).coerceAtMost(100.dp)
            GuitarHead(active, Modifier.width(maxWidth - width * 2).height(212.dp))
            targets.forEachIndexed { index, target ->
                val left = index < 3
                val side = if (left) Alignment.CenterStart else Alignment.CenterEnd
                val y = if (left) 1 - index else index - 4
                Peg(target, target.number == active, target.number in passed,
                    Modifier.align(side).offset(y = (y * 64).dp).width(width), onPick)
            }
        }
    }
}

@Composable
private fun Peg(
    target: StringTarget,
    active: Boolean,
    passed: Boolean,
    modifier: Modifier,
    onPick: (StringTarget) -> Unit,
    vertical: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val check = if (LocalSettings.current.colorFeedback) colors.secondary else colors.onSurface
    val edge = when {
        active -> colors.primary
        passed -> check
        else -> colors.outline.copy(alpha = 0.55f)
    }
    val note = displayNoteName(target.midi, LocalSettings.current.notation)
    val label = stringResource(R.string.string_note, target.number, note)
    val status = stringResource(if (passed) R.string.in_tune else R.string.not_yet)
    Surface(
        selected = active,
        onClick = { onPick(target) },
        modifier = modifier.heightIn(min = 52.dp).semantics {
            traversalIndex = (6 - target.number).toFloat()
            role = Role.RadioButton
            contentDescription = label
            stateDescription = status
        },
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(if (active) 2.dp else 1.dp, edge),
        color = if (active) colors.primary.copy(alpha = 0.13f) else colors.surface,
    ) {
        val wire = if (active) colors.primary else colors.outline
        val thickness = (0.5f + target.number * 0.45f).dp
        if (vertical) {
            Column(Modifier.padding(vertical = Space.sm).clearAndSetSemantics { },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(target.number.toString(), color = wire)
                Spacer(Modifier.width(thickness).height(88.dp).background(wire))
                Text(note, style = MaterialTheme.typography.labelMedium)
                Box(Modifier.size(18.dp)) {
                    if (passed) Icon(painterResource(R.drawable.ic_check), null, tint = check)
                }
            }
        } else Row(
            Modifier.padding(Space.xs).clearAndSetSemantics { },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.xs, Alignment.CenterHorizontally),
        ) {
            Box(
                Modifier.background(if (active) colors.primary else colors.surfaceContainer, CircleShape)
                    .defaultMinSize(24.dp, 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(target.number.toString(), style = MaterialTheme.typography.labelMedium,
                    color = if (active) colors.onPrimary else colors.onSurfaceVariant)
            }
            if (LocalSettings.current.layout == "horizontal") {
                Spacer(Modifier.weight(1f).padding(horizontal = Space.md).height(thickness).background(wire))
            }
            Text(note, style = MaterialTheme.typography.titleMedium,
                color = if (active) colors.primary else colors.onSurface)
            if (passed) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(14.dp), check)
        }
    }
}

@Composable
private fun GuitarHead(active: Int?, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Canvas(modifier) {
        // Draw in instrument coordinates. The six posts line up with the adjacent controls.
        scale(size.width / 156f, size.height / 212f, Offset.Zero) {
            val metal = Brush.verticalGradient(listOf(colors.onSurfaceVariant, colors.outline, colors.surface))
            val body = Path().apply {
                moveTo(38f, 212f)
                cubicTo(38f, 195f, 22f, 182f, 22f, 167f)
                lineTo(14f, 27f)
                quadraticTo(13f, 12f, 29f, 11f)
                cubicTo(53f, 11f, 62f, 3f, 78f, 3f)
                cubicTo(94f, 3f, 103f, 11f, 127f, 11f)
                quadraticTo(143f, 12f, 142f, 27f)
                lineTo(134f, 167f)
                cubicTo(134f, 182f, 118f, 195f, 118f, 212f)
                close()
            }
            for (row in 0..2) {
                val y = 42f + row * 64f
                drawRect(metal, Offset(0f, y - 3f), Size(156f, 6f))
            }
            drawPath(body, Brush.horizontalGradient(listOf(
                colors.surfaceContainer, colors.surface, colors.background, colors.surface, colors.surfaceContainer,
            ), 16f, 140f))
            drawPath(body, colors.outline.copy(alpha = 0.75f), style = Stroke(1.5f))
            drawRect(colors.onSurfaceVariant, Offset(38f, 203f), Size(80f, 6f))
            for (index in 0..5) {
                val left = index < 3
                val row = if (left) 2 - index else index - 3
                val x = if (left) 36f + row * 3 else 120f - row * 3
                val y = 42f + row * 64
                val post = Offset(x, y)
                val selected = 6 - index == active
                val edge = if (selected) colors.primary else colors.outline
                val wire = if (selected) colors.primary else colors.onSurfaceVariant
                drawCircle(colors.background, 14f, post)
                drawCircle(edge, 12f, post, style = Stroke(if (selected) 3f else 1.4f))
                drawCircle(Brush.linearGradient(listOf(colors.onSurfaceVariant, colors.surfaceContainer),
                    post - Offset(6f, 6f), post + Offset(6f, 6f)), 9.5f, post)
                drawCircle(colors.background, 5.5f, post)
                drawCircle(edge, 3.5f, post)
                drawLine(wire, Offset(x + if (left) 5f else -5f, y), Offset(45.5f + index * 13, 212f),
                    if (selected) 2.6f else 2.2f - index * 0.25f)
            }
            val inlay = Path().apply {
                moveTo(78f, 19f)
                lineTo(84f, 28f)
                lineTo(78f, 37f)
                lineTo(72f, 28f)
                close()
            }
            drawPath(inlay, colors.primary)
        }
    }
}
