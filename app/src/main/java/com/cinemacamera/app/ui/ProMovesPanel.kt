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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinemacamera.app.MainViewModel
import com.cinemacamera.domain.AutoTrack
import com.cinemacamera.domain.AutoTrackKind
import com.cinemacamera.domain.Keyframe
import com.cinemacamera.domain.Sequence
import com.cinemacamera.domain.SequenceTransport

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

        // --- SEQUENCE ------------------------------------------------------
        SectionLabel("SEQUENCE")
        val sequences by viewModel.sequences.collectAsState()
        val activeSequence by viewModel.activeSequence.collectAsState()
        val transport by viewModel.sequenceTransport.collectAsState()
        val positionMs by viewModel.sequencePositionMs.collectAsState()
        val armed by viewModel.sequenceArmed.collectAsState()

        ChipRow(
            items = sequences.map { it.name },
            selectedIndex = sequences.indexOfFirst { it.name == activeSequence?.name },
            onSelect = { i -> viewModel.loadSequence(sequences[i]) },
        )
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ActionButton(
                text = if (transport == SequenceTransport.RUNNING) "STOP" else "PLAY",
                enabled = activeSequence != null,
                onClick = {
                    if (transport == SequenceTransport.RUNNING) viewModel.stopSequence()
                    else viewModel.playSequence()
                },
            )
            OverlayText(
                text = "%.1fs / %.1fs".format(
                    positionMs / 1000f, (activeSequence?.durationMs ?: 0L) / 1000f,
                ),
                modifier = Modifier.padding(start = 12.dp),
            )
        }
        SwitchRow(label = "ARM ON REC", checked = armed, onCheckedChange = { viewModel.armSequence(it) })

        SectionLabel("BUILD SEQUENCE")
        var seqName by remember { mutableStateOf("") }
        var seqDuration by remember { mutableFloatStateOf(5f) }
        val trackNames = listOf("FOCUS", "EXPOSURE", "ZOOM")
        var selectedBuildTrack by remember { mutableIntStateOf(0) }
        var seqFocusA by remember { mutableStateOf<Float?>(null) }
        var seqFocusB by remember { mutableStateOf<Float?>(null) }
        var isoA by remember { mutableStateOf<Int?>(null) }
        var isoB by remember { mutableStateOf<Int?>(null) }
        var shutterA by remember { mutableStateOf<Long?>(null) }
        var shutterB by remember { mutableStateOf<Long?>(null) }
        var zoomA by remember { mutableStateOf<Float?>(null) }
        var zoomB by remember { mutableStateOf<Float?>(null) }

        ChipRow(
            items = trackNames,
            selectedIndex = selectedBuildTrack,
            onSelect = { selectedBuildTrack = it },
        )
        LabeledSlider(
            label = "DURATION ${"%.1f".format(seqDuration)}s",
            value = seqDuration,
            valueRange = 0.5f..30.0f,
            onValueChange = { seqDuration = it },
        )
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ActionButton(text = "SET A @0s", onClick = {
                val snap = viewModel.captureKeyframeSnapshot()
                when (selectedBuildTrack) {
                    0 -> seqFocusA = snap.focusDiopters
                    1 -> { isoA = snap.iso; shutterA = snap.shutterNs }
                    2 -> zoomA = snap.zoomRatio
                }
            })
            ActionButton(
                text = "SET B @END", modifier = Modifier.padding(start = 12.dp),
                onClick = {
                    val snap = viewModel.captureKeyframeSnapshot()
                    when (selectedBuildTrack) {
                        0 -> seqFocusB = snap.focusDiopters
                        1 -> { isoB = snap.iso; shutterB = snap.shutterNs }
                        2 -> zoomB = snap.zoomRatio
                    }
                },
            )
        }
        OverlayText(
            text = when (selectedBuildTrack) {
                0 -> "A=${seqFocusA?.let { "%.2f".format(it) } ?: "—"}  B=${seqFocusB?.let { "%.2f".format(it) } ?: "—"}"
                1 -> "A=${isoA ?: "—"}/${shutterA ?: "—"}ns  B=${isoB ?: "—"}/${shutterB ?: "—"}ns"
                else -> "A=${zoomA?.let { "%.2f".format(it) } ?: "—"}x  B=${zoomB?.let { "%.2f".format(it) } ?: "—"}x"
            },
            modifier = Modifier.padding(top = 4.dp),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
                .height(36.dp)
                .clip(RoundedCornerShape(6.dp))
                .border(width = 1.dp, color = Color(0xFF757575), shape = RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            BasicTextField(
                value = seqName,
                onValueChange = { seqName = it },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    color = Color.White,
                    fontSize = 12.sp,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                ),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(AmberAccent),
                modifier = Modifier.fillMaxWidth()
            )
        }
        ActionButton(
            text = "SAVE",
            enabled = seqName.isNotBlank(),
            onClick = {
                val durationMs = (seqDuration * 1000).toLong()
                val tracks = buildList {
                    if (seqFocusA != null && seqFocusB != null) add(
                        AutoTrack(AutoTrackKind.FOCUS, listOf(
                            Keyframe(0L, seqFocusA!!.toDouble()), Keyframe(durationMs, seqFocusB!!.toDouble()),
                        )))
                    if (isoA != null && isoB != null) add(
                        AutoTrack(AutoTrackKind.ISO, listOf(
                            Keyframe(0L, isoA!!.toDouble()), Keyframe(durationMs, isoB!!.toDouble()),
                        )))
                    if (shutterA != null && shutterB != null) add(
                        AutoTrack(AutoTrackKind.SHUTTER_NS, listOf(
                            Keyframe(0L, shutterA!!.toDouble()), Keyframe(durationMs, shutterB!!.toDouble()),
                        )))
                    if (zoomA != null && zoomB != null) add(
                        AutoTrack(AutoTrackKind.ZOOM, listOf(
                            Keyframe(0L, zoomA!!.toDouble()), Keyframe(durationMs, zoomB!!.toDouble()),
                        )))
                }
                if (tracks.isNotEmpty()) {
                    viewModel.saveSequence(Sequence(seqName.trim(), durationMs, tracks))
                }
            },
            modifier = Modifier.fillMaxWidth(),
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
