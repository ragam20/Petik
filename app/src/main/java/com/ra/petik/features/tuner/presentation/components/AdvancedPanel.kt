package com.ra.petik.features.tuner.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ra.petik.R
import com.ra.petik.core.designsystem.components.Panel
import com.ra.petik.core.designsystem.theme.Space
import com.ra.petik.features.tuner.presentation.TunerUiState

@Composable
fun AdvancedPanel(state: TunerUiState) {
    val target = state.session.target?.frequency(state.setup.a4Hz)
    val colors = MaterialTheme.colorScheme
    val graph = state.settings.visualizer
    val spectrum = graph == "spectrum"
    Panel {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for ((label, hz) in listOf(R.string.target to target, R.string.measured to state.measuredHz)) {
                Column {
                    Text(stringResource(label), color = colors.onSurfaceVariant)
                    Text(hz?.let { stringResource(R.string.hz, it) } ?: stringResource(R.string.no_target),
                        style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        Text(state.session.needleCents?.let { stringResource(R.string.meter_reading, it) }
            ?: stringResource(R.string.no_target))
        val values = state.graph
        if (values != null && graph != "off") {
            Text(stringResource(if (spectrum) R.string.spectrum else R.string.waveform),
                style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            Canvas(Modifier.fillMaxWidth().height(80.dp)) {
                val step = size.width / values.size
                if (spectrum) {
                    for (i in values.indices) {
                        val x = (i + 0.5f) * step
                        drawLine(colors.primary, Offset(x, size.height), Offset(x, size.height * (1 - values[i])), step * 0.72f)
                    }
                } else {
                    drawLine(colors.outline, Offset(0f, center.y), Offset(size.width, center.y))
                    val path = Path()
                    for (i in values.indices) {
                        val y = center.y * (1 - values[i])
                        if (i == 0) path.moveTo(0f, y) else path.lineTo(i * step, y)
                    }
                    drawPath(path, colors.primary, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
                }
            }
        }
    }
}
