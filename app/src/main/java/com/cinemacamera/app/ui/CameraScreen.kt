package com.cinemacamera.app.ui

import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.cinemacamera.app.MainViewModel
import com.cinemacamera.domain.Timecode
import kotlinx.coroutines.delay

@Composable
fun CameraScreen(viewModel: MainViewModel) {
    MaterialTheme(colorScheme = darkColorScheme()) {
        val engineState by viewModel.engine.state.collectAsState()
        val stats by viewModel.engine.stats.collectAsState()
        val gimbalState by viewModel.gimbal.state.collectAsState()
        val sampleCount by viewModel.motion.sampleCount.collectAsState()
        val probeReport by viewModel.probeReport.collectAsState()
        val uiMessage by viewModel.uiMessage.collectAsState()
        val isRecording by viewModel.isRecording.collectAsState()
        val scopeConfig by viewModel.scopeConfig.collectAsState()
        val waveform by viewModel.waveform.collectAsState()
        val settings by viewModel.engine.settings.collectAsState()
        val deviceHealth by viewModel.deviceHealth.collectAsState()
        val audioLevels by viewModel.engine.audioLevels.collectAsState()

        var chromeVisible by remember { mutableStateOf(true) }
        var activePanel by remember { mutableStateOf(ActivePanel.NONE) }

        var runningTimecode by remember { mutableStateOf<Timecode?>(null) }
        LaunchedEffect(isRecording) {
            while (isRecording) {
                runningTimecode = viewModel.currentTimecode()
                delay(1000)
            }
            runningTimecode = null
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            // --- VIEWFINDER ------------------------------------------------
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        indication = null,
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    ) { chromeVisible = !chromeVisible },
                contentAlignment = Alignment.Center
            ) {
                val aspectModifier = if (engineState.rawWidth > 0 && engineState.rawHeight > 0) {
                    Modifier.aspectRatio(engineState.rawWidth.toFloat() / engineState.rawHeight.toFloat())
                } else {
                    Modifier.fillMaxSize()
                }
                Box(
                    modifier = aspectModifier
                        .background(Color.Black)
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { context ->
                            SurfaceView(context).apply {
                                holder.addCallback(object : SurfaceHolder.Callback {
                                    override fun surfaceCreated(holder: SurfaceHolder) {
                                        viewModel.onPreviewSurfaceAvailable(holder.surface)
                                    }

                                    override fun surfaceChanged(
                                        holder: SurfaceHolder,
                                        format: Int,
                                        width: Int,
                                        height: Int
                                    ) {
                                        // no-op
                                    }

                                    override fun surfaceDestroyed(holder: SurfaceHolder) {
                                        viewModel.onPreviewSurfaceDestroyed()
                                    }
                                })
                            }
                        }
                    )

                    FramingGuideOverlay(
                        guideAspect = settings.guideAspect,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // --- WAVEFORM SCOPE ------------------------------------------------
            val wf = waveform
            if (scopeConfig.waveform && wf != null) {
                WaveformOverlay(
                    data = wf,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp)
                )
            }

            // --- STATUS STRIP (top) ------------------------------------------------
            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopStart)
            ) {
                Column {
                    StatusStrip(
                        viewModel = viewModel,
                        probeReport = probeReport,
                        engineState = engineState,
                        stats = stats,
                        settings = settings,
                        gimbalState = gimbalState,
                        sampleCount = sampleCount,
                        isRecording = isRecording,
                        uiMessage = uiMessage,
                        deviceHealth = deviceHealth,
                        runningTimecode = runningTimecode,
                    )
                    if (isRecording || activePanel == ActivePanel.LENS) {
                        VuMeter(
                            levels = audioLevels,
                            modifier = Modifier
                                .background(StripBg)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .width(160.dp)
                        )
                    }
                }
            }

            // --- RIGHT RAIL (record button, scope chips, panel launchers) ------------------------------------------------
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 12.dp)
            ) {
                RecordButton(
                    isRecording = isRecording,
                    chromeVisible = chromeVisible,
                    onClick = { viewModel.toggleRecording() },
                )

                AnimatedVisibility(visible = chromeVisible, enter = fadeIn(), exit = fadeOut()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(modifier = Modifier.height(16.dp))
                        RightRailChips(
                            viewModel = viewModel,
                            scopeConfig = scopeConfig,
                            activePanel = activePanel,
                            onPanelSelected = { activePanel = if (activePanel == it) ActivePanel.NONE else it }
                        )
                    }
                }
            }

            // --- SIDE PANELS ------------------------------------------------
            when (activePanel) {
                ActivePanel.LENS -> Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                    SettingsPanel(viewModel = viewModel, onClose = { activePanel = ActivePanel.NONE })
                }
                ActivePanel.MOVE -> Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                    ProMovesPanel(viewModel = viewModel, onClose = { activePanel = ActivePanel.NONE })
                }
                ActivePanel.KIT -> Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                    PresetsPanel(viewModel = viewModel, onClose = { activePanel = ActivePanel.NONE })
                }
                ActivePanel.CLIPS -> Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                    ClipsPanel(viewModel = viewModel, onClose = { activePanel = ActivePanel.NONE })
                }
                ActivePanel.NONE -> {}
            }
        }
    }
}

@Composable
private fun StatusStrip(
    viewModel: MainViewModel,
    probeReport: com.cinemacamera.domain.ProbeReport?,
    engineState: com.cinemacamera.domain.EngineState,
    stats: com.cinemacamera.domain.StreamStats,
    settings: com.cinemacamera.domain.CaptureSettings,
    gimbalState: com.cinemacamera.domain.GimbalState,
    sampleCount: Long,
    isRecording: Boolean,
    uiMessage: String?,
    deviceHealth: com.cinemacamera.app.DeviceHealth,
    runningTimecode: Timecode?,
) {
    Column(
        modifier = Modifier
            .background(StripBg)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OverlayText("PHASE ${engineState.phase.name}")
            Spacer(modifier = Modifier.width(12.dp))
            val hidden = probeReport?.hiddenIds?.contains(engineState.cameraId) == true
            OverlayText("CAM ${engineState.cameraId ?: "-"}${if (hidden) " (hidden)" else ""}")
            Spacer(modifier = Modifier.width(12.dp))
            OverlayText("${engineState.rawWidth}x${engineState.rawHeight} · ${settings.fps}fps")
            Spacer(modifier = Modifier.width(12.dp))
            OverlayText(
                "cap ${stats.framesCaptured} drop ${stats.framesDropped} enc ${stats.framesEncoded} · ${"%.1f".format(stats.fps)}fps"
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
            if (isRecording) {
                OverlayText("IMU $sampleCount")
                Spacer(modifier = Modifier.width(12.dp))
                if (runningTimecode != null) {
                    OverlayText("TC $runningTimecode", color = AmberAccent)
                    Spacer(modifier = Modifier.width(12.dp))
                }
            }
            val dotColor = when {
                gimbalState.connected -> Color(0xFF2ECC71)
                gimbalState.deviceName != null -> Color(0xFF9E9E9E)
                else -> Color(0xFFE74C3C)
            }
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(4.dp))
            OverlayText(gimbalState.deviceName ?: "no gimbal")
            if (uiMessage != null) {
                Spacer(modifier = Modifier.width(12.dp))
                OverlayText(uiMessage, color = Color(0xFFFFEE58))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
            val battColor = when {
                deviceHealth.batteryPct in 0..9 -> Color(0xFFE53935)
                deviceHealth.batteryPct in 0..19 -> AmberAccent
                else -> Color.White
            }
            OverlayText(
                if (deviceHealth.batteryPct >= 0) "BATT ${deviceHealth.batteryPct}%" else "BATT --",
                color = battColor,
            )
            Spacer(modifier = Modifier.width(12.dp))
            val thermColor = when (deviceHealth.thermalStatus) {
                "CRIT" -> Color(0xFFE53935)
                "HOT" -> AmberAccent
                else -> Color.White
            }
            OverlayText("THERM ${deviceHealth.thermalStatus}", color = thermColor)
            Spacer(modifier = Modifier.width(12.dp))
            val storageColor = when {
                deviceHealth.freeStorageGb in 0f..0.999f -> Color(0xFFE53935)
                deviceHealth.freeStorageGb in 0f..4.999f -> AmberAccent
                else -> Color.White
            }
            OverlayText(
                if (deviceHealth.freeStorageGb >= 0f) "STOR %.1fGB".format(deviceHealth.freeStorageGb) else "STOR --",
                color = storageColor,
            )
        }
    }
}

@Composable
private fun RightRailChips(
    viewModel: MainViewModel,
    scopeConfig: com.cinemacamera.domain.ScopeConfig,
    activePanel: ActivePanel,
    onPanelSelected: (ActivePanel) -> Unit,
) {
    Column(horizontalAlignment = Alignment.End) {
        RailChip("FC", scopeConfig.falseColor) { viewModel.updateScopes { it.copy(falseColor = !it.falseColor) } }
        Spacer(modifier = Modifier.height(6.dp))
        RailChip("ZBR", scopeConfig.zebras) { viewModel.updateScopes { it.copy(zebras = !it.zebras) } }
        Spacer(modifier = Modifier.height(6.dp))
        RailChip("PK", scopeConfig.focusPeaking) { viewModel.updateScopes { it.copy(focusPeaking = !it.focusPeaking) } }
        Spacer(modifier = Modifier.height(6.dp))
        RailChip("WFM", scopeConfig.waveform) { viewModel.updateScopes { it.copy(waveform = !it.waveform) } }

        Spacer(modifier = Modifier.height(16.dp))
        RailChip("LENS", activePanel == ActivePanel.LENS) { onPanelSelected(ActivePanel.LENS) }
        Spacer(modifier = Modifier.height(6.dp))
        RailChip("MOVE", activePanel == ActivePanel.MOVE) { onPanelSelected(ActivePanel.MOVE) }
        Spacer(modifier = Modifier.height(6.dp))
        RailChip("KIT", activePanel == ActivePanel.KIT) { onPanelSelected(ActivePanel.KIT) }
        Spacer(modifier = Modifier.height(6.dp))
        RailChip("CLIPS", activePanel == ActivePanel.CLIPS) { onPanelSelected(ActivePanel.CLIPS) }
    }
}

@Composable
private fun RailChip(text: String, active: Boolean, onClick: () -> Unit) {
    val color = if (active) AmberAccent else Color(0xFFBDBDBD)
    Box(
        modifier = Modifier
            .height(40.dp)
            .width(56.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color.Black.copy(alpha = 0.5f))
            .border(width = 1.dp, color = color, shape = RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        OverlayText(text, color = color)
    }
}

@Composable
private fun RecordButton(
    isRecording: Boolean,
    chromeVisible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!chromeVisible && !isRecording) return

    val outerSize = if (chromeVisible) 72.dp else 20.dp
    val innerSize = when {
        !chromeVisible -> 14.dp
        isRecording -> 60.dp
        else -> 28.dp
    }
    Box(
        modifier = modifier
            .size(outerSize)
            .clip(CircleShape)
            .then(
                if (chromeVisible) Modifier.border(width = 4.dp, color = RecordRed, shape = CircleShape)
                else Modifier
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(innerSize)
                .clip(if (isRecording && chromeVisible) RoundedCornerShape(4.dp) else CircleShape)
                .background(RecordRed)
        )
    }
}
