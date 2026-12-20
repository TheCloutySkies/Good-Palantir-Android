package org.cloutyskies.goodpalantir.native

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val NEWS_TABS = listOf(
    "gpn" to "GPN",
    "videos" to "Videos",
    "x" to "X / OSINT",
    "broadcasts" to "Broadcasts",
)

private fun newsAgo(ms: Long): String {
    if (ms <= 0L) return ""
    val minutes = ((System.currentTimeMillis() - ms) / 60000L).coerceAtLeast(0L)
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "${minutes}m ago"
        minutes < 1440 -> "${minutes / 60}h ago"
        else -> "${minutes / 1440}d ago"
    }
}

private fun newsDate(ms: Long): String {
    if (ms <= 0L) return ""
    return SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(ms))
}

private fun directVideo(url: String): Boolean {
    val lower = url.lowercase()
    return lower.contains(".mp4") || lower.contains(".m3u8") || lower.contains(".webm")
}

@Composable
private fun NewsVideoOverlay(url: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val player = remember(url) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color.Black,
    ) {
        Box(Modifier.fillMaxSize()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = player
                        useController = true
                    }
                },
                update = { view -> view.player = player },
            )
            if (!GoodPip.inPip) {
                Row(
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    GoodBarButton(
                        symbol = "✕",
                        label = "Close video",
                        onClick = {
                            player.pause()
                            onDismiss()
                        },
                    )
                    GoodBarButton(
                        symbol = "⧉",
                        label = "Watch in picture-in-picture",
                        onClick = { GoodPip.enter(activity, 16, 9) },
                    )
                }
            }
        }
    }
}

@Composable
fun NewsScreen(onAction: (JSONObject) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val raw = NewsStore.raw
    val stories = jsonArray(raw, "stories")?.objects() ?: emptyList()
    val videos = jsonArray(raw, "videos")?.objects() ?: emptyList()
    val xPosts = jsonArray(raw, "xPosts")?.objects() ?: emptyList()
    val broadcasts = jsonArray(raw, "broadcasts")?.objects() ?: emptyList()
    val note = jsonText(raw, "note")
    val state = jsonText(raw, "state", "loading")
    val updatedMs = jsonLong(raw, "updatedMs")
    var tab by remember { mutableStateOf("gpn") }
    var playing by remember { mutableStateOf<String?>(null) }

    Box(Modifier.fillMaxSize()) {
    GoodScreen(
        topBar = {
            GoodTopBar(
                title = "News",
                subtitle = when {
                    state == "loading" -> note.ifBlank { "Loading the wire…" }
                    updatedMs > 0 -> "Updated ${newsAgo(updatedMs)}"
                    else -> "GPN, videos, X and broadcasts"
                },
                leading = {
                    GoodBarButton("‹", "Close") { onClose() }
                },
                trailing = {
                    GoodBarButton("↻", "Refresh") {
                        onAction(JSONObject().put("type", "refresh"))
                    }
                },
            )
        },
        bottomBar = {
            GoodTabBar(selectedId = "") { selected ->
                onAction(JSONObject().put("type", "go").put("path", selected.path))
            }
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NEWS_TABS.forEach { (id, label) ->
                FilterChip(
                    selected = tab == id,
                    onClick = { tab = id },
                    label = { Text(label, fontSize = goodSp(13f), fontWeight = FontWeight.Medium) },
                )
            }
        }
        if (state == "loading" && stories.isEmpty() && videos.isEmpty() && xPosts.isEmpty()) {
            GoodLoadingBar("Loading the news wire", Modifier.padding(horizontal = 12.dp))
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (note.isNotBlank()) {
                item(key = "news-note") {
                    Text(
                        note,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = goodSp(13f),
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
            }
            when (tab) {
                "gpn" -> {
                    if (stories.isEmpty()) {
                        item(key = "gpn-empty") { GoodEmptyLine("No stories on the wire yet. Tap Refresh.") }
                    }
                    items(stories.size, key = { "story-${jsonText(stories[it], "id").ifBlank { it.toString() }}" }) { index ->
                        val row = stories[index]
                        val url = jsonText(row, "url")
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            onClick = { openExternal(context, url) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(
                                    jsonText(row, "title"),
                                    fontSize = goodSp(16f),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val summary = jsonText(row, "summary")
                                if (summary.isNotBlank()) {
                                    Text(
                                        summary,
                                        fontSize = goodSp(13f),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        jsonText(row, "source", "GPN"),
                                        fontSize = goodSp(12f),
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    val time = jsonLong(row, "timeMs")
                                    if (time > 0) {
                                        Text(
                                            newsAgo(time),
                                            fontSize = goodSp(12f),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                "videos" -> {
                    if (videos.isEmpty()) {
                        item(key = "videos-empty") { GoodEmptyLine("No recent videos came back.") }
                    }
                    items(videos.size, key = { "video-${jsonText(videos[it], "id").ifBlank { it.toString() }}" }) { index ->
                        val row = videos[index]
                        val url = jsonText(row, "url")
                        val videoUrl = jsonText(row, "videoUrl").ifBlank { url }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            onClick = {
                                if (directVideo(videoUrl)) playing = videoUrl else openExternal(context, url)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(46.dp)
                                        .height(46.dp)
                                        .padding(0.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("▶", color = MaterialTheme.colorScheme.primary, fontSize = goodSp(24f))
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        jsonText(row, "title"),
                                        fontSize = goodSp(15f),
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val time = jsonLong(row, "timeMs")
                                    val meta = listOf(
                                        jsonText(row, "source", "Video"),
                                        if (time > 0) newsDate(time) else "",
                                    ).filter { it.isNotBlank() }.joinToString(" · ")
                                    Text(meta, fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                "x" -> {
                    if (xPosts.isEmpty()) {
                        item(key = "x-empty") { GoodEmptyLine("No X posts came back.") }
                    }
                    items(xPosts.size, key = { "x-${jsonText(xPosts[it], "id").ifBlank { it.toString() }}" }) { index ->
                        val row = xPosts[index]
                        val url = jsonText(row, "url")
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            onClick = { openExternal(context, url) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        jsonText(row, "author", "X"),
                                        fontSize = goodSp(14f),
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    val handle = jsonText(row, "handle")
                                    if (handle.isNotBlank()) {
                                        Text(handle, fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    val time = jsonLong(row, "timeMs")
                                    if (time > 0) {
                                        Text("· ${newsAgo(time)}", fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Text(
                                    jsonText(row, "text"),
                                    fontSize = goodSp(15f),
                                    maxLines = 8,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                "broadcasts" -> {
                    if (broadcasts.isEmpty()) {
                        item(key = "broadcasts-empty") { GoodEmptyLine("No live broadcasts listed.") }
                    }
                    items(broadcasts.size, key = { "broadcast-${jsonText(broadcasts[it], "id").ifBlank { it.toString() }}" }) { index ->
                        val row = broadcasts[index]
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            onClick = { openExternal(context, jsonText(row, "url")) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text("▶", color = MaterialTheme.colorScheme.primary, fontSize = goodSp(20f))
                                Text(
                                    jsonText(row, "name", "Live broadcast"),
                                    fontSize = goodSp(15f),
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                                Text("↗", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = goodSp(16f))
                            }
                        }
                    }
                }
            }
            item(key = "news-end") { Spacer(Modifier.height(20.dp)) }
        }
    }

        playing?.let { url ->
            NewsVideoOverlay(url = url, onDismiss = { playing = null })
        }
    }
}
