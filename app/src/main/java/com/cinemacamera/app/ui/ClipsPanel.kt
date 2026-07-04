package com.cinemacamera.app.ui

import android.content.Intent
import android.media.MediaMetadataRetriever
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.cinemacamera.app.MainViewModel
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ClipItem(
    val videoFile: File,
    val gcsvFile: File,
    val sizeMb: Double,
    val durationMs: Long,
    /** IMU sample count from the .gcsv (lines minus header), or null if no .gcsv exists. */
    val gcsvSamples: Int?,
)

@Composable
fun ClipsPanel(viewModel: MainViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    var clips by remember { mutableStateOf<List<ClipItem>>(emptyList()) }
    var refreshToken by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshToken) {
        clips = withContext(Dispatchers.IO) { loadClips(viewModel.clipsDirectory()) }
    }

    SidePanel(title = "CLIPS", onClose = onClose) {
        SectionLabel("RECORDED TAKES")
        if (clips.isEmpty()) {
            OverlayText("no clips yet", color = Color(0xFF757575))
        }
        clips.forEach { clip ->
            ClipRow(
                clip = clip,
                onExport = { viewModel.exportClipToGallery(clip.videoFile) },
                onOpen = {
                    runCatching {
                        val authority = "${context.packageName}.fileprovider"
                        val uri = FileProvider.getUriForFile(context, authority, clip.videoFile)
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, "video/mp4")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(intent)
                    }
                },
                onDelete = {
                    viewModel.deleteClip(clip.videoFile)
                    refreshToken++
                },
            )
        }
    }
}

private fun loadClips(dir: File): List<ClipItem> {
    if (!dir.exists()) return emptyList()
    return dir.listFiles { f -> f.isFile && f.extension.equals("mp4", ignoreCase = true) }
        ?.sortedByDescending { it.lastModified() }
        ?.map { video ->
            val gcsv = File(dir, video.nameWithoutExtension + ".gcsv")
            val sizeMb = video.length() / (1024.0 * 1024.0)
            val durationMs = runCatching {
                MediaMetadataRetriever().use { retriever ->
                    retriever.setDataSource(video.absolutePath)
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                }
            }.getOrNull() ?: 0L
            val gcsvSamples = if (gcsv.exists()) {
                runCatching { (gcsv.readLines().size - 1).coerceAtLeast(0) }.getOrNull()
            } else null
            ClipItem(video, gcsv, sizeMb, durationMs, gcsvSamples)
        }
        ?: emptyList()
}

/** Per-row EXPORT button lifecycle: idle → copying → done (or back to idle on failure). */
private enum class ExportState { IDLE, EXPORTING, DONE }

@Composable
private fun ClipRow(
    clip: ClipItem,
    onOpen: () -> Unit,
    onExport: suspend () -> Boolean,
    onDelete: () -> Unit,
) {
    var confirming by remember(clip.videoFile.path) { mutableStateOf(false) }
    var exportState by remember(clip.videoFile.path) { mutableStateOf(ExportState.IDLE) }
    val scope = rememberCoroutineScope()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onOpen)
            .padding(vertical = 8.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            OverlayText(clip.videoFile.name, color = Color.White)
            val gcsvText = clip.gcsvSamples?.let { "$it imu" } ?: "no gcsv"
            Text(
                text = "%.1f MB · %.1fs · %s".format(clip.sizeMb, clip.durationMs / 1000f, gcsvText),
                color = Color(0xFF9E9E9E),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
            )
        }
        val exportColor = when (exportState) {
            ExportState.EXPORTING -> Color(0xFF9E9E9E)
            else -> AmberAccent
        }
        Box(
            modifier = Modifier
                .height(32.dp)
                .clip(RoundedCornerShape(6.dp))
                .border(width = 1.dp, color = exportColor, shape = RoundedCornerShape(6.dp))
                .clickable(enabled = exportState == ExportState.IDLE) {
                    exportState = ExportState.EXPORTING
                    scope.launch {
                        exportState = if (onExport()) ExportState.DONE else ExportState.IDLE
                    }
                }
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            OverlayText(
                text = when (exportState) {
                    ExportState.IDLE -> "EXPORT"
                    ExportState.EXPORTING -> "EXPORTING"
                    ExportState.DONE -> "DONE"
                },
                color = exportColor,
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .height(32.dp)
                .clip(RoundedCornerShape(6.dp))
                .border(width = 1.dp, color = Color(0xFFE53935), shape = RoundedCornerShape(6.dp))
                .clickable {
                    if (confirming) onDelete() else confirming = true
                }
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            OverlayText(if (confirming) "CONFIRM?" else "DELETE", color = Color(0xFFE53935))
        }
    }
}
