package com.cinemacamera.app

import android.content.Context
import android.net.Uri
import android.view.Surface
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cinemacamera.camera.NativePipeline
import com.cinemacamera.domain.CameraEngine
import com.cinemacamera.domain.CaptureSettings
import com.cinemacamera.domain.EnginePhase
import com.cinemacamera.domain.GimbalLink
import com.cinemacamera.domain.MotionCapture
import com.cinemacamera.domain.Preset
import com.cinemacamera.domain.ProbeReport
import com.cinemacamera.domain.RecordingTarget
import com.cinemacamera.domain.ScopeConfig
import com.cinemacamera.domain.WaveformData
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class MainViewModel @Inject constructor(
    val engine: CameraEngine,
    val motion: MotionCapture,
    val gimbal: GimbalLink,
    private val presetsRepo: PresetsRepository,
    private val lutRepo: LutRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    val probeReport = MutableStateFlow<ProbeReport?>(null)
    val uiMessage = MutableStateFlow<String?>(null)

    val isRecording: StateFlow<Boolean> = engine.state
        .map { it.phase == EnginePhase.RECORDING }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // --- Pro state -------------------------------------------------------
    val scopeConfig = MutableStateFlow(ScopeConfig())
    val waveform = MutableStateFlow<WaveformData?>(null)
    val presets = MutableStateFlow<List<Preset>>(emptyList())
    val lutNames = MutableStateFlow<List<String>>(emptyList())

    /** A/B focus marks for programmable pulls (diopters). */
    val focusA = MutableStateFlow<Float?>(null)
    val focusB = MutableStateFlow<Float?>(null)

    private var permissionsGranted = false
    private var streamStarted = false
    private var waveformJob: Job? = null

    init {
        viewModelScope.launch {
            gimbal.recordTrigger.collect { toggleRecording() }
        }
        presets.value = presetsRepo.list()
        lutNames.value = lutRepo.list()
        viewModelScope.launch {
            engine.settings.map { it.previewLutName }.distinctUntilChanged().collect { applyLut(it) }
        }
    }

    /** Once-only: kicks off HW probing, gimbal link, and the RAW stream. */
    fun onPermissionsGranted() {
        if (permissionsGranted) return
        permissionsGranted = true
        viewModelScope.launch {
            probeReport.value = engine.initialize()
            gimbal.start()
            if (!streamStarted) {
                streamStarted = true
                // The stream no longer needs a HAL preview surface; the GL
                // viewfinder attaches/detaches independently.
                engine.startStream(null)
            }
        }
    }

    fun onPreviewSurfaceAvailable(surface: Surface) = engine.setPreviewSurface(surface)

    fun onPreviewSurfaceDestroyed() = engine.setPreviewSurface(null)

    // --- Settings --------------------------------------------------------

    fun updateSettings(transform: (CaptureSettings) -> CaptureSettings) {
        viewModelScope.launch { engine.applySettings(transform(engine.settings.value)) }
    }

    fun updateScopes(transform: (ScopeConfig) -> ScopeConfig) {
        val next = transform(scopeConfig.value)
        scopeConfig.value = next
        engine.setScopeConfig(next)
        if (next.waveform) startWaveformPolling() else stopWaveformPolling()
    }

    private fun startWaveformPolling() {
        if (waveformJob?.isActive == true) return
        waveformJob = viewModelScope.launch {
            while (true) {
                engine.getWaveform()?.let { waveform.value = it }
                delay(100)
            }
        }
    }

    private fun stopWaveformPolling() {
        waveformJob?.cancel()
        waveformJob = null
        waveform.value = null
    }

    // --- Presets ---------------------------------------------------------

    fun savePreset(name: String) {
        if (name.isBlank()) return
        presetsRepo.save(Preset(name.trim(), engine.settings.value))
        presets.value = presetsRepo.list()
        uiMessage.value = "Preset \"${name.trim()}\" saved"
    }

    fun applyPreset(preset: Preset) {
        viewModelScope.launch {
            engine.applySettings(preset.settings)
            uiMessage.value = "Preset \"${preset.name}\" applied"
        }
    }

    fun deletePreset(name: String) {
        presetsRepo.delete(name)
        presets.value = presetsRepo.list()
    }

    // --- V4: LUT preview ---------------------------------------------------

    fun selectLut(name: String?) {
        updateSettings { it.copy(previewLutName = name) }
    }

    fun importLut(uri: Uri, displayName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching { lutRepo.importFrom(uri, displayName) }
            withContext(Dispatchers.Main) {
                result.onSuccess { name ->
                    lutNames.value = lutRepo.list()
                    uiMessage.value = "Imported LUT \"$name\""
                }.onFailure { e ->
                    uiMessage.value = "LUT import failed: ${e.message}"
                }
            }
        }
    }

    private fun applyLut(name: String?) {
        viewModelScope.launch(Dispatchers.Default) {
            if (name == null) {
                NativePipeline.clearLut()
                return@launch
            }
            val lut = runCatching { lutRepo.load(name) }.getOrNull()
            if (lut == null) {
                withContext(Dispatchers.Main) { uiMessage.value = "Failed to load LUT \"$name\"" }
                NativePipeline.clearLut()
                return@launch
            }
            NativePipeline.setLut(lut.data, lut.size)
        }
    }

    // --- V3: focus pulls & ramps ------------------------------------------

    fun markFocusA() { focusA.value = currentFocusOrZero() }
    fun markFocusB() { focusB.value = currentFocusOrZero() }

    private fun currentFocusOrZero(): Float {
        val f = engine.settings.value.focusDiopters
        return if (f >= 0f) f else 0f
    }

    fun runFocusPull(durationMs: Long) {
        val a = focusA.value ?: return
        val b = focusB.value ?: return
        engine.startFocusPull(a, b, durationMs)
        uiMessage.value = "Focus pull ${"%.2f".format(a)} → ${"%.2f".format(b)} over ${durationMs / 1000f}s"
    }

    fun runExposureRamp(toIso: Int, toShutterNs: Long, durationMs: Long) =
        engine.startExposureRamp(toIso, toShutterNs, durationMs)

    fun runZoomRamp(from: Float, to: Float, durationMs: Long) =
        engine.startZoomRamp(from, to, durationMs)

    fun cancelRamps() = engine.cancelRamps()

    // --- Recording ---------------------------------------------------------

    fun toggleRecording() {
        if (isRecording.value) {
            viewModelScope.launch {
                val res = engine.stopRecording()
                val imu = motion.stopSession()
                uiMessage.value = "Saved ${res?.videoFile?.name} (${res?.frameCount} frames, $imu IMU rows)"
            }
        } else {
            viewModelScope.launch {
                val clipsDir = File(context.getExternalFilesDir(null), "clips")
                clipsDir.mkdirs()
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val videoFile = File(clipsDir, "TAKE_$timestamp.mp4")
                val gcsvFile = File(clipsDir, "TAKE_$timestamp.gcsv")

                motion.startSession(gcsvFile)
                engine.startRecording(RecordingTarget(videoFile, gcsvFile))

                launch {
                    var waitedMs = 0L
                    while (waitedMs < 3_000L) {
                        val ts = engine.firstRecordedFrameTimestampNs()
                        if (ts != 0L) {
                            motion.setFrameAnchor(ts)
                            break
                        }
                        delay(50)
                        waitedMs += 50
                    }
                }
            }
        }
    }

    /** Delegates hardware key events to the gimbal link's HID record trigger. */
    fun onKeyEvent(keyCode: Int, isDown: Boolean): Boolean = gimbal.onKeyEvent(keyCode, isDown)

    override fun onCleared() {
        engine.close()
        gimbal.stop()
    }
}
