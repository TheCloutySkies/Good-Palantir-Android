package org.cloutyskies.goodpalantir.native

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.runtime.mutableIntStateOf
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

private val NEWS_TABS = listOf("Good Palantir News", "Videos", "X Posts", "Broadcasts")

private val NEWS_CATEGORIES = listOf(
    "all" to "All topics",
    "general" to "World",
    "politics" to "Politics",
    "business" to "Markets",
    "technology" to "Technology",
    "weather" to "Weather",
    "science" to "Science",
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

private fun storyCategory(key: String): String {
    val lower = key.lowercase()
    return if (NEWS_CATEGORIES.any { it.first == lower && it.first != "all" }) lower else "general"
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
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        // The video covers the whole screen, so the close and
                        // PiP controls stay below the status bar and cutout.
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                        )
                        .padding(6.dp),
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
private fun NewsThumb(url: String, modifier: Modifier = Modifier) {
    if (url.isBlank()) return
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = modifier,
    ) {
        RemoteBitmap(
            url = url,
            contentDescription = "",
            modifier = Modifier.fillMaxSize(),
        )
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
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("all") }
    var playing by remember { mutableStateOf<String?>(null) }

    fun send(action: JSONObject) = onAction(action)

    Box(Modifier.fillMaxSize()) {
        GoodScreen(
            topBar = {
                GoodTopBar(
                    title = "News",
                    subtitle = when {
                        state == "loading" -> note.ifBlank { "Loading the wire…" }
                        updatedMs > 0 -> "Updated ${newsAgo(updatedMs)}"
                        else -> "Good Palantir News, videos, X and broadcasts"
                    },
                    leading = { GoodBarButton("‹", "Close") { onClose() } },
                    trailing = {
                        GoodBarButton("↻", "Refresh") {
                            send(JSONObject().put("type", "refresh"))
                        }
                    },
                )
            },
            bottomBar = {
                GoodTabBar(selectedId = "news") { selected ->
                    send(JSONObject().put("type", "go").put("path", selected.path))
                }
            },
        ) {
            GoodSegmentedBar(
                items = NEWS_TABS,
                selection = tab,
                modifier = Modifier.padding(horizontal = 16.dp),
            ) { tab = it }

            if (note.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            note,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontSize = goodSp(13f),
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "Retry",
                            color = GoodStyle.blue,
                            fontSize = goodSp(13f),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { send(JSONObject().put("type", "refresh")) }.padding(6.dp),
                        )
                    }
                }
            }

            when (tab) {
                0 -> {
                    val needle = query.trim().lowercase()
                    val filtered = stories.filter { row ->
                        val cat = storyCategory(jsonText(row, "category", "general"))
                        if (category != "all" && cat != category) return@filter false
                        if (needle.isEmpty()) return@filter true
                        "${jsonText(row, "title")} ${jsonText(row, "source")} ${jsonText(row, "summary")}"
                            .lowercase()
                            .contains(needle)
                    }
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp)) {
                        GoodSearchField(
                            value = query,
                            placeholder = "Search Good Palantir News",
                            onValueChange = { query = it },
                            onClear = { query = "" },
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        NEWS_CATEGORIES.forEach { (key, label) ->
                            FilterChip(
                                selected = category == key,
                                onClick = { category = key },
                                label = { Text(label, fontSize = goodSp(12.5f), fontWeight = FontWeight.Medium) },
                            )
                        }
                    }
                    if (state == "loading" && stories.isEmpty()) {
                        GoodLoadingBar("Loading Good Palantir News", Modifier.padding(horizontal = 16.dp))
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item(key = "gpn-count") {
                            Text(
                                if (filtered.isEmpty()) {
                                    if (state == "loading") "Reading the wire…" else "No stories match this view."
                                } else {
                                    "${filtered.size} stor${if (filtered.size == 1) "y" else "ies"} · ${if (category == "all") "all topics" else NEWS_CATEGORIES.first { it.first == category }.second}"
                                },
                                color = GoodStyle.dim,
                                fontSize = goodSp(12f),
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                        items(filtered.size, key = { "story-${jsonText(filtered[it], "id").ifBlank { it.toString() }}" }) { index ->
                            val row = filtered[index]
                            val url = jsonText(row, "url")
                            val image = jsonText(row, "image")
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                onClick = { openExternal(context, url) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (image.isNotBlank()) {
                                        NewsThumb(image, Modifier.fillMaxWidth().height(170.dp))
                                    }
                                    Text(
                                        jsonText(row, "title"),
                                        fontSize = goodSp(16.5f),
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
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        GoodPill(
                                            NEWS_CATEGORIES.firstOrNull { it.first == storyCategory(jsonText(row, "category", "general")) }?.second ?: "World",
                                            GoodStyle.blue,
                                        )
                                        Text(
                                            jsonText(row, "source", "Good Palantir News"),
                                            fontSize = goodSp(12f),
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        val time = jsonLong(row, "timeMs")
                                        if (time > 0) {
                                            Text(newsAgo(time), fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                        item(key = "news-end") { Spacer(Modifier.height(20.dp)) }
                    }
                }
                1 -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (videos.isEmpty()) {
                            item(key = "videos-empty") {
                                GoodEmptyLine(if (state == "loading") "Loading videos…" else "No recent videos came back.")
                            }
                        }
                        items(videos.size, key = { "video-${jsonText(videos[it], "id").ifBlank { it.toString() }}" }) { index ->
                            val row = videos[index]
                            val url = jsonText(row, "url")
                            val videoUrl = jsonText(row, "videoUrl").ifBlank { url }
                            val image = jsonText(row, "image")
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                onClick = {
                                    if (directVideo(videoUrl)) playing = videoUrl else openExternal(context, url, jsonText(row, "title"))
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    if (image.isNotBlank()) {
                                        Box {
                                            NewsThumb(image, Modifier.width(116.dp).height(74.dp))
                                            Box(
                                                Modifier.matchParentSize().background(Color(0x66000000), RoundedCornerShape(12.dp)),
                                                contentAlignment = Alignment.Center,
                                            ) { Text("▶", color = Color.White, fontSize = goodSp(22f)) }
                                        }
                                    } else {
                                        Box(
                                            Modifier.width(52.dp).height(52.dp).background(GoodStyle.blue.copy(alpha = 0.14f), RoundedCornerShape(14.dp)),
                                            contentAlignment = Alignment.Center,
                                        ) { Text("▶", color = MaterialTheme.colorScheme.primary, fontSize = goodSp(22f)) }
                                    }
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            jsonText(row, "title"),
                                            fontSize = goodSp(15f),
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val time = jsonLong(row, "timeMs")
                                        Text(
                                            listOf(
                                                jsonText(row, "source", "Video"),
                                                if (time > 0) newsDate(time) else "",
                                                if (directVideo(videoUrl)) "In-app player" else "In-app browser",
                                            ).filter { it.isNotBlank() }.joinToString(" · "),
                                            fontSize = goodSp(12f),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                        item(key = "videos-end") { Spacer(Modifier.height(20.dp)) }
                    }
                }
                2 -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (xPosts.isEmpty()) {
                            item(key = "x-empty") { GoodEmptyLine("No X posts came back.") }
                        }
                        items(xPosts.size, key = { "x-${jsonText(xPosts[it], "id").ifBlank { it.toString() }}" }) { index ->
                            val row = xPosts[index]
                            val url = jsonText(row, "url")
                            val image = jsonText(row, "image")
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                onClick = { openExternal(context, url) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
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
                                    if (image.isNotBlank()) {
                                        NewsThumb(image, Modifier.fillMaxWidth().height(180.dp))
                                    }
                                }
                            }
                        }
                        item(key = "x-end") { Spacer(Modifier.height(20.dp)) }
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (broadcasts.isEmpty()) {
                            item(key = "broadcasts-empty") { GoodEmptyLine("No live broadcasts listed.") }
                        }
                        items(broadcasts.size, key = { "broadcast-${jsonText(broadcasts[it], "id").ifBlank { it.toString() }}" }) { index ->
                            val row = broadcasts[index]
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                onClick = { openExternal(context, jsonText(row, "url"), jsonText(row, "name")) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        Modifier.width(42.dp).height(42.dp).background(GoodStyle.blue.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) { Text("▣", color = MaterialTheme.colorScheme.primary, fontSize = goodSp(17f), fontWeight = FontWeight.SemiBold) }
                                    Text(
                                        jsonText(row, "name", "Live broadcast"),
                                        fontSize = goodSp(15f),
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text("Watch live", color = MaterialTheme.colorScheme.primary, fontSize = goodSp(12f), fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        item(key = "broadcasts-end") { Spacer(Modifier.height(20.dp)) }
                    }
                }
            }
        }

        playing?.let { url ->
            NewsVideoOverlay(url = url, onDismiss = { playing = null })
        }
    }
}
