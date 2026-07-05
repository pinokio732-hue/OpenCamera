package com.cinemacamera.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

// --- Shared palette -----------------------------------------------------

val AmberAccent = Color(0xFFFFB300)
val RecordRed = Color(0xFFE53935)
val PanelBg = Color(0xFF0A0A0A).copy(alpha = 0.92f)
val StripBg = Color.Black.copy(alpha = 0.55f)

enum class ActivePanel { NONE, LENS, MOVE, KIT, CLIPS }

@Composable
fun OverlayText(text: String, modifier: Modifier = Modifier, color: Color = Color.White) {
    Text(
        text = text,
        color = color,
        fontSize = 11.sp,
        fontFamily = FontFamily.Monospace,
        modifier = modifier
    )
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = Color(0xFF9E9E9E),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
        modifier = modifier.padding(top = 10.dp, bottom = 4.dp)
    )
}

/** Small bordered rounded chip; amber border/text when [selected]. */
@Composable
fun Chip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = if (selected) AmberAccent else Color(0xFFBDBDBD)
    Box(
        modifier = modifier
            .height(28.dp)
            .clip(RoundedCornerShape(6.dp))
            .border(width = 1.dp, color = color, shape = RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
fun ChipRow(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        items.forEachIndexed { i, label ->
            if (i > 0) Spacer(modifier = Modifier.width(6.dp))
            Chip(text = label, selected = i == selectedIndex, onClick = { onSelect(i) })
        }
    }
}

@Composable
fun SwitchRow(
    label: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        OverlayText(label)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = AmberAccent,
                checkedTrackColor = AmberAccent.copy(alpha = 0.4f),
            )
        )
    }
}

@Composable
fun LabeledSlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        OverlayText(label)
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            onValueChangeFinished = onValueChangeFinished,
            colors = SliderDefaults.colors(
                thumbColor = AmberAccent,
                activeTrackColor = AmberAccent,
                inactiveTrackColor = Color(0xFF444444),
            )
        )
    }
}

/** Labeled single-line text input in a bordered box, e.g. for the SLATE roll/scene/take fields. */
@Composable
fun LabeledTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    numeric: Boolean = false,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        OverlayText(label)
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .clip(RoundedCornerShape(6.dp))
                .border(width = 1.dp, color = Color(0xFF757575), shape = RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = Color.White,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                ),
                keyboardOptions = if (numeric) {
                    KeyboardOptions(keyboardType = KeyboardType.Number)
                } else {
                    KeyboardOptions.Default
                },
                cursorBrush = SolidColor(AmberAccent),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** Right-side slide-in translucent panel; only one shown at a time by caller. */
@Composable
fun SidePanel(
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(340.dp)
            .background(PanelBg)
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = AmberAccent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )
            Box(
                modifier = Modifier
                    .height(32.dp)
                    .width(40.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .border(width = 1.dp, color = Color(0xFF757575), shape = RoundedCornerShape(6.dp))
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                OverlayText("X")
            }
        }
        HorizontalDivider(color = Color(0xFF333333), modifier = Modifier.padding(vertical = 8.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            content()
        }
    }
}

/** Two thin stacked VU bars for [levels] = [left, right] peak, each in [0, 1]. */
@Composable
fun VuMeter(levels: FloatArray, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        VuBar(peakSample = levels.getOrElse(0) { 0f }, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(2.dp))
        VuBar(peakSample = levels.getOrElse(1) { 0f }, modifier = Modifier.fillMaxWidth())
    }
}

/** One VU bar: an instant level fill plus a peak-hold marker that decays over ~1s. */
@Composable
private fun VuBar(peakSample: Float, modifier: Modifier = Modifier) {
    var barLevel by remember { mutableFloatStateOf(0f) }
    var peakHold by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(peakSample) {
        if (peakSample > barLevel) barLevel = peakSample.coerceIn(0f, 1f)
        if (peakSample > peakHold) peakHold = peakSample.coerceIn(0f, 1f)
    }
    // Continuous decay: the bar itself falls fast (~0.3s), the peak marker
    // holds and falls slowly (~1s), like a hardware VU meter.
    LaunchedEffect(Unit) {
        while (true) {
            delay(16)
            barLevel = (barLevel - 0.05f).coerceAtLeast(0f)
            peakHold = (peakHold - 0.016f).coerceAtLeast(0f)
        }
    }

    Canvas(modifier = modifier.height(5.dp)) {
        drawRect(color = Color(0xFF222222), size = size)
        val levelWidth = size.width * barLevel
        if (levelWidth > 0f) {
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF2ECC71), Color(0xFFFFEB3B), Color(0xFFE53935))
                ),
                size = Size(levelWidth, size.height),
            )
        }
        val peakX = size.width * peakHold
        drawLine(
            color = Color.White,
            start = Offset(peakX, 0f),
            end = Offset(peakX, size.height),
            strokeWidth = 2f,
        )
    }
}
