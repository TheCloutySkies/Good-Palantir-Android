package org.cloutyskies.goodpalantir.native

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Locale

private val FORENSICS_TOOLS = listOf("Magnifier", "Clone map", "Error level", "Noise", "Histogram", "Metadata")

private val TOOL_HINTS = mapOf(
    "Magnifier" to "Zoom into the photo without changing the file.",
    "Clone map" to "Matching colour blocks are marked red: repeated texture or copies stand out.",
    "Error level" to "The image is recompressed at 72% and the difference is shown, so edited areas glow.",
    "Noise" to "The local average is subtracted, so patches that do not share the camera noise stand out.",
    "Histogram" to "Brightness and colour spread across the image.",
    "Metadata" to "EXIF tags, dimensions, size and the JPEG scan markers.",
)

@Composable
fun ForensicsScreen(onAction: (JSONObject) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf("image") }
    var message by remember { mutableStateOf("") }

    // Image bench state.
    var imageUri by remember { mutableStateOf<Uri?>(null) }
    var input by remember { mutableStateOf<ImageInput?>(null) }
    var tool by remember { mutableStateOf("Magnifier") }
    var output by remember { mutableStateOf<Bitmap?>(null) }
    var rows by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var zoom by remember { mutableStateOf(2f) }
    var busy by remember { mutableStateOf(false) }

    // Audio bench state.
    var audioUri by remember { mutableStateOf<Uri?>(null) }
    var report by remember { mutableStateOf<AudioReport?>(null) }
    var audioBusy by remember { mutableStateOf(false) }
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableStateOf(0L) }

    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { imageUri = it }
    val imageFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { imageUri = it }
    val audioLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { audioUri = it }

    LaunchedEffect(imageUri) {
        val uri = imageUri ?: return@LaunchedEffect
        busy = true
        message = ""
        val loaded = withContext(Dispatchers.IO) { ImageLab.load(context, uri) }
        if (loaded == null) {
            busy = false
            message = "That file is not an image this phone can read."
            return@LaunchedEffect
        }
        input = loaded
        output = null
        rows = withContext(Dispatchers.IO) { ImageLab.metadataRows(loaded.raw, loaded.bitmap, loaded.bytes, loaded.mime) }
        busy = false
    }

    LaunchedEffect(input, tool) {
        val current = input ?: return@LaunchedEffect
        if (tool == "Magnifier" || tool == "Metadata") {
            output = null
            return@LaunchedEffect
        }
        busy = true
        val computed = withContext(Dispatchers.IO) {
            when (tool) {
                "Clone map" -> ImageLab.cloneMap(current.bitmap)
                "Error level" -> ImageLab.ela(current.bitmap)
                "Noise" -> ImageLab.noise(current.bitmap)
                "Histogram" -> ImageLab.histogram(current.bitmap)
                else -> null
            }
        }
        output = computed
        busy = false
        if (computed == null && tool != "Magnifier" && tool != "Metadata") {
            message = "That tool could not read this image."
        }
    }

    LaunchedEffect(audioUri) {
        val uri = audioUri ?: return@LaunchedEffect
        audioBusy = true
        message = ""
        val name = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')?.ifBlank { "Audio" } ?: "Audio"
        val analyzed = withContext(Dispatchers.IO) { AudioBench.decode(context, uri, name) }
        audioBusy = false
        if (analyzed == null) {
            message = "That audio file could not be decoded on this phone."
            return@LaunchedEffect
        }
        report = analyzed
    }

    LaunchedEffect(report?.file) {
        val previous = player
        if (previous != null) {
            previous.release()
            player = null
            playing = false
        }
        val current = report ?: return@LaunchedEffect
        val exo = ExoPlayer.Builder(context).build()
        exo.setMediaItem(MediaItem.fromUri(Uri.fromFile(current.file)))
        exo.prepare()
        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    exo.seekTo(0)
                    exo.playWhenReady = false
                    position = 0L
                }
            }
        })
        player = exo
    }

    LaunchedEffect(playing) {
        while (playing) {
            position = player?.currentPosition ?: 0L
            delay(250)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            player?.release()
            player = null
        }
    }

    GoodScreen(
        topBar = {
            GoodTopBar(
                title = "Media Forensics",
                subtitle = "Image, metadata and audio tools",
                leading = { GoodBarButton("‹", "Close Forensics") { onClose() } },
            )
        },
        bottomBar = {
            GoodTabBar(selectedId = "tools") { tab ->
                GoodRoutes.route(JSONObject().put("path", tab.path))
            }
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(selected = tab == "image", onClick = { tab = "image" }, label = { Text("Image") })
            FilterChip(selected = tab == "audio", onClick = { tab = "audio" }, label = { Text("Audio") })
        }
        if (message.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Text(message, fontSize = goodSp(12.5f), modifier = Modifier.padding(10.dp))
            }
        }

        if (tab == "image") {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoodPrimaryButton("Choose photo", Modifier.weight(1f)) {
                        photoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                    GoodSecondaryButton("Choose file", Modifier.weight(1f)) {
                        imageFileLauncher.launch(arrayOf("image/*"))
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FORENSICS_TOOLS.forEach { name ->
                        FilterChip(selected = tool == name, onClick = { tool = name; message = "" }, label = { Text(name, fontSize = goodSp(12.5f)) })
                    }
                }
                TOOL_HINTS[tool]?.let { hint ->
                    Text(hint, fontSize = goodSp(12.5f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val current = input
                if (current == null) {
                    Text(
                        "Pick a photo or an image file. Files stay on this phone. Audio files open the waveform and spectrogram bench.",
                        fontSize = goodSp(13.5f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                } else {
                    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "${current.name} · ${current.bitmap.width}×${current.bitmap.height} · ${ByteCount.format(current.bytes.toLong())}",
                                fontSize = goodSp(12.5f),
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (busy) {
                                Text("Working…", fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            val shown = output
                            when {
                                tool == "Magnifier" -> {
                                    ZoomPreview(current.bitmap, zoom)
                                    Slider(value = zoom, onValueChange = { zoom = it }, valueRange = 1f..6f)
                                    Text("Zoom ${String.format(Locale.US, "%.1f", zoom)}×", fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                shown != null -> Image(
                                    bitmap = shown.asImageBitmap(),
                                    contentDescription = "$tool output",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxWidth().height(260.dp).background(Color.Black, RoundedCornerShape(12.dp)),
                                )
                                tool == "Metadata" -> Text(
                                    "Metadata and JPEG markers are listed below.",
                                    fontSize = goodSp(12.5f),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoodPrimaryButton("Share report", Modifier.weight(1f), enabled = !busy) {
                            val shared = ImageLab.shareReport(
                                context = context,
                                name = current.name,
                                toolName = tool,
                                input = current.bitmap,
                                output = output,
                                rows = rows,
                            )
                            message = if (shared) "The forensics report is ready to share or save." else "The report could not be built."
                        }
                        val picture = output
                        if (picture != null) {
                            GoodSecondaryButton("Share PNG", Modifier.weight(1f), enabled = !busy) {
                                val file = AudioBench.exportPng(context, picture, tool.lowercase(Locale.US).replace(" ", "-"))
                                if (file != null) shareFile(context, file, "image/png", "$tool output") else message = "The PNG could not be written."
                            }
                        }
                    }
                    if (rows.isNotEmpty()) {
                        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Metadata", fontWeight = FontWeight.SemiBold, fontSize = goodSp(14f))
                                rows.forEach { (label, value) ->
                                    Column {
                                        Text(label, fontSize = goodSp(11f), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(value, fontSize = goodSp(12.5f))
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GoodPrimaryButton("Choose audio", Modifier.fillMaxWidth()) {
                    audioLauncher.launch(arrayOf("audio/*"))
                }
                if (audioBusy) {
                    Text("Decoding the file and reading its waveform…", fontSize = goodSp(13f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val current = report
                if (current == null) {
                    if (!audioBusy) {
                        Text(
                            "Pick a voice note or recording. The waveform, spectrogram, levels and exports stay on this phone.",
                            fontSize = goodSp(13.5f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(current.name, fontWeight = FontWeight.SemiBold, fontSize = goodSp(14.5f))
                            Text(
                                "${durationLabel(current.durationMs)} · ${current.sourceRate} Hz · ${if (current.channels == 1) "mono" else "${current.channels} channels"}",
                                fontSize = goodSp(12f),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (current.analyzedSeconds < current.durationMs / 1000.0 - 0.5) {
                                Text(
                                    "Waveform and spectrogram read the first ${durationLabel((current.analyzedSeconds * 1000).toLong())}.",
                                    fontSize = goodSp(11.5f),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text("Waveform", fontSize = goodSp(12f), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Image(
                                bitmap = current.waveform.asImageBitmap(),
                                contentDescription = "Audio waveform",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxWidth().height(150.dp).background(Color(0xFF0C0E12), RoundedCornerShape(12.dp)),
                            )
                            Text("Spectrogram", fontSize = goodSp(12f), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Image(
                                bitmap = current.spectrogram.asImageBitmap(),
                                contentDescription = "Audio spectrogram",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxWidth().height(200.dp).background(Color(0xFF0C0E12), RoundedCornerShape(12.dp)),
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GoodPrimaryButton(if (playing) "Pause" else "Play", Modifier) {
                                    val exo = player ?: return@GoodPrimaryButton
                                    if (exo.isPlaying) exo.pause() else exo.play()
                                }
                                Text(
                                    "${durationLabel(position)} / ${durationLabel(current.durationMs)}",
                                    fontSize = goodSp(12.5f),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Levels", fontWeight = FontWeight.SemiBold, fontSize = goodSp(14f))
                            AudioStat("Peak", "${"%.3f".format(Locale.US, current.stats.peak)} (${"%.1f".format(Locale.US, current.stats.peakDb)} dBFS)")
                            AudioStat("RMS", "${"%.3f".format(Locale.US, current.stats.rms)} (${"%.1f".format(Locale.US, current.stats.rmsDb)} dBFS)")
                            AudioStat("Clipped samples", current.stats.clippedSamples.toString())
                            AudioStat("Analysed", "${"%.1f".format(Locale.US, current.analyzedSeconds)} s at ${current.pcmRate} Hz")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoodSecondaryButton("Waveform PNG", Modifier.weight(1f)) {
                            val file = AudioBench.exportPng(context, current.waveform, "waveform")
                            if (file != null) shareFile(context, file, "image/png", "Audio waveform") else message = "The PNG could not be written."
                        }
                        GoodSecondaryButton("Spectrogram PNG", Modifier.weight(1f)) {
                            val file = AudioBench.exportPng(context, current.spectrogram, "spectrogram")
                            if (file != null) shareFile(context, file, "image/png", "Audio spectrogram") else message = "The PNG could not be written."
                        }
                    }
                    GoodSecondaryButton("Share stats CSV", Modifier.fillMaxWidth()) {
                        val file = AudioBench.exportCsv(context, current.csv, "audio-stats")
                        if (file != null) shareFile(context, file, "text/csv", "Audio stats") else message = "The CSV could not be written."
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun ZoomPreview(bitmap: Bitmap, zoom: Float) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    Canvas(Modifier.fillMaxWidth().height(260.dp).background(Color.Black, RoundedCornerShape(12.dp))) {
        val scale = maxOf(size.width / image.width, size.height / image.height) * zoom
        val drawWidth = (image.width * scale).toInt().coerceAtLeast(1)
        val drawHeight = (image.height * scale).toInt().coerceAtLeast(1)
        val offsetX = ((size.width - drawWidth) / 2f).toInt()
        val offsetY = ((size.height - drawHeight) / 2f).toInt()
        drawImage(
            image = image,
            dstOffset = IntOffset(offsetX, offsetY),
            dstSize = IntSize(drawWidth, drawHeight),
        )
    }
}

@Composable
private fun AudioStat(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = goodSp(12.5f), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, fontSize = goodSp(12.5f), fontWeight = FontWeight.SemiBold)
    }
}

private fun durationLabel(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val minutes = total / 60
    val seconds = total % 60
    return "%d:%02d".format(Locale.US, minutes, seconds)
}
