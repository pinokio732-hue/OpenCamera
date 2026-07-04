package com.cinemacamera.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.cinemacamera.app.MainViewModel

@Composable
fun ProMovesPanel(viewModel: MainViewModel, onClose: () -> Unit) {
    val sensors by viewModel.engine.sensors.collectAsState()
    val settings by viewModel.engine.settings.collectAsState()
    val focusA by viewModel.focusA.collectAsState()
    val focusB by viewModel.focusB.collectAsState()
    val selectedSensor = sensors.find { it.id == settings.sensorId } ?: sensors.firstOrNull()

    SidePanel(title = "MOVE", onClose = onClose) {
        // --- FOCUS PULL --------------------------------------------------
        SectionLabel("FOCUS PULL")
        var pullDuration by remember { mutableFloatStateOf(3.5f) }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ActionButton(text = "SET A", onClick = { viewModel.markFocusA() })
            OverlayText(focusA?.let { "%.2f".format(it) } ?: "—", modifier = Modifier.padding(start = 8.dp))
            ActionButton(text = "SET B", onClick = { viewModel.markFocusB() }, modifier = Modifier.padding(start = 16.dp))
            OverlayText(focusB?.let { "%.2f".format(it) } ?: "—", modifier = Modifier.padding(start = 8.dp))
        }
        LabeledSlider(
            label = "DURATION ${"%.1f".format(pullDuration)}s",
            value = pullDuration,
            valueRange = 0.5f..10.0f,
            onValueChange = { pullDuration = it }
        )
        ActionButton(
            text = "RUN PULL",
            enabled = focusA != null && focusB != null,
            onClick = { viewModel.runFocusPull((pullDuration * 1000).toLong()) },
            modifier = Modifier.fillMaxWidth()
        )

        // --- DOLLY ZOOM --------------------------------------------------------
        SectionLabel("DOLLY ZOOM")
        var zoomFrom by remember { mutableFloatStateOf(1.0f) }
        var zoomTo by remember { mutableFloatStateOf(2.0f) }
        var zoomDuration by remember { mutableFloatStateOf(3.5f) }
        LabeledSlider(
            label = "FROM ${"%.2f".format(zoomFrom)}x",
            value = zoomFrom,
            valueRange = 1.0f..4.0f,
            onValueChange = { zoomFrom = it }
        )
        LabeledSlider(
            label = "TO ${"%.2f".format(zoomTo)}x",
            value = zoomTo,
            valueRange = 1.0f..4.0f,
            onValueChange = { zoomTo = it }
        )
        LabeledSlider(
            label = "DURATION ${"%.1f".format(zoomDuration)}s",
            value = zoomDuration,
            valueRange = 0.5f..10.0f,
            onValueChange = { zoomDuration = it }
        )
        ActionButton(
            text = "RUN",
            onClick = { viewModel.runZoomRamp(zoomFrom, zoomTo, (zoomDuration * 1000).toLong()) },
            modifier = Modifier.fillMaxWidth()
        )

        // --- EXPOSURE RAMP --------------------------------------------------------
        SectionLabel("EXPOSURE RAMP")
        val isoRange = (selectedSensor?.isoMin?.toFloat() ?: 100f)..(selectedSensor?.isoMax?.toFloat() ?: 3200f)
        var targetIso by remember { mutableFloatStateOf(isoRange.start) }
        var targetAngle by remember { mutableFloatStateOf(180f) }
        var rampDuration by remember { mutableFloatStateOf(3.5f) }
        LabeledSlider(
            label = "ISO ${targetIso.toInt()}",
            value = targetIso,
            valueRange = isoRange,
            onValueChange = { targetIso = it }
        )
        SectionLabel("SHUTTER ANGLE")
        val angles = listOf(90f, 144f, 172.8f, 180f, 270f, 360f)
        ChipRow(
            items = angles.map { "${if (it == it.toInt().toFloat()) it.toInt().toString() else it}°" },
            selectedIndex = angles.indexOfFirst { it == targetAngle },
            onSelect = { i -> targetAngle = angles[i] }
        )
        LabeledSlider(
            label = "DURATION ${"%.1f".format(rampDuration)}s",
            value = rampDuration,
            valueRange = 0.5f..10.0f,
            onValueChange = { rampDuration = it }
        )
        ActionButton(
            text = "RUN",
            onClick = {
                val angleToNs = (1_000_000_000.0 * targetAngle / 360.0 / settings.fps).toLong()
                viewModel.runExposureRamp(targetIso.toInt(), angleToNs, (rampDuration * 1000).toLong())
            },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(16.dp))
        ActionButton(
            text = "CANCEL MOVES",
            onClick = { viewModel.cancelRamps() },
            modifier = Modifier.fillMaxWidth(),
            accent = Color(0xFFE53935)
        )
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun ActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: Color = AmberAccent,
) {
    val color = if (enabled) accent else Color(0xFF555555)
    Box(
        modifier = modifier
            .padding(vertical = 4.dp)
            .height(40.dp)
            .clip(RoundedCornerShape(6.dp))
            .border(width = 1.dp, color = color, shape = RoundedCornerShape(6.dp))
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        OverlayText(text, color = color)
    }
}
