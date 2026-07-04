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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinemacamera.app.MainViewModel
import com.cinemacamera.domain.Preset

@Composable
fun PresetsPanel(viewModel: MainViewModel, onClose: () -> Unit) {
    val presets by viewModel.presets.collectAsState()
    var newName by remember { mutableStateOf("") }

    SidePanel(title = "KIT", onClose = onClose) {
        SectionLabel("SAVE CURRENT AS")
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .border(width = 1.dp, color = Color(0xFF757575), shape = RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                BasicTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = Color.White,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                    ),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(AmberAccent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.padding(start = 8.dp))
            Box(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .border(width = 1.dp, color = AmberAccent, shape = RoundedCornerShape(6.dp))
                    .clickable {
                        if (newName.isNotBlank()) {
                            viewModel.savePreset(newName)
                            newName = ""
                        }
                    }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                OverlayText("SAVE", color = AmberAccent)
            }
        }

        SectionLabel("SAVED PRESETS")
        if (presets.isEmpty()) {
            OverlayText("no presets saved", color = Color(0xFF757575))
        }
        presets.forEach { preset ->
            PresetRow(
                preset = preset,
                onApply = { viewModel.applyPreset(preset) },
                onDelete = { viewModel.deletePreset(preset.name) }
            )
        }
    }
}

@Composable
private fun PresetRow(preset: Preset, onApply: () -> Unit, onDelete: () -> Unit) {
    val s = preset.settings
    val summary = "${s.fps}fps · ISO ${s.exposure.iso} · ${s.logProfile.name}"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onApply)
            .padding(vertical = 8.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        androidx.compose.foundation.layout.Column(modifier = Modifier.weight(1f)) {
            OverlayText(preset.name, color = Color.White)
            Text(
                text = summary,
                color = Color(0xFF9E9E9E),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
            )
        }
        Box(
            modifier = Modifier
                .height(32.dp)
                .clip(RoundedCornerShape(6.dp))
                .border(width = 1.dp, color = Color(0xFFE53935), shape = RoundedCornerShape(6.dp))
                .clickable(onClick = onDelete)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            OverlayText("DEL", color = Color(0xFFE53935))
        }
    }
}
