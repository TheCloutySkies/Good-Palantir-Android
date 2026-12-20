package org.cloutyskies.goodpalantir.wear

import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.ResourceBuilders as TileResources
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * The Wear OS companion tile: the threat level, the Doomsday Clock and the
 * top headline, fetched from the same public API the phone uses. The watch
 * has no shared store with the phone, so the tile reads the feed directly.
 */
class WearThreatTileService : TileService() {
    private data class Snapshot(val level: String, val seconds: Int?, val headline: String)

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        val future = SettableFuture.create<TileBuilders.Tile>()
        Thread {
            val snapshot = try {
                fetchSnapshot()
            } catch (_: Exception) {
                Snapshot("", null, "")
            }
            try {
                future.set(buildTile(snapshot))
            } catch (error: Exception) {
                future.setException(error)
            }
        }.start()
        return future
    }

    override fun onResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<TileResources.Resources> {
        val future = SettableFuture.create<TileResources.Resources>()
        future.set(TileResources.Resources.Builder().setVersion("1").build())
        return future
    }

    private fun buildTile(snapshot: Snapshot): TileBuilders.Tile {
        val level = snapshot.level.ifBlank { "Threat summary offline" }
        val clock = if (snapshot.seconds != null) "Doomsday Clock ${snapshot.seconds}s to midnight" else "Open Good Palantir on the phone"
        val headline = snapshot.headline.ifBlank { "No headline cached" }

        val title = LayoutElementBuilders.Text.Builder()
            .setText("GOOD PALANTIR")
            .setFontStyle(
                LayoutElementBuilders.FontStyle.Builder()
                    .setSize(sp(11f))
                    .setColor(argb(0xFF8AB4F8.toInt()))
                    .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                    .build()
            )
            .build()
        val main = LayoutElementBuilders.Text.Builder()
            .setText(level.uppercase(Locale.US))
            .setFontStyle(
                LayoutElementBuilders.FontStyle.Builder()
                    .setSize(sp(20f))
                    .setColor(argb(0xFFFFFFFF.toInt()))
                    .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                    .build()
            )
            .build()
        val clockText = LayoutElementBuilders.Text.Builder()
            .setText(clock)
            .setFontStyle(
                LayoutElementBuilders.FontStyle.Builder()
                    .setSize(sp(13f))
                    .setColor(argb(0xFFFFD166.toInt()))
                    .build()
            )
            .build()
        val headlineText = LayoutElementBuilders.Text.Builder()
            .setText(headline)
            .setMaxLines(2)
            .setFontStyle(
                LayoutElementBuilders.FontStyle.Builder()
                    .setSize(sp(12f))
                    .setColor(argb(0xFFD0D7E2.toInt()))
                    .build()
            )
            .build()

        val column = LayoutElementBuilders.Column.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_START)
            .addContent(title)
            .addContent(spacer(4f))
            .addContent(main)
            .addContent(spacer(4f))
            .addContent(clockText)
            .addContent(spacer(6f))
            .addContent(headlineText)
            .build()

        val root = LayoutElementBuilders.Box.Builder()
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setBackground(
                        ModifiersBuilders.Background.Builder()
                            .setColor(argb(0xFF0F1418.toInt()))
                            .build()
                    )
                    .setPadding(ModifiersBuilders.Padding.Builder().setStart(dp(15f)).setEnd(dp(15f)).setTop(dp(12f)).setBottom(dp(12f)).build())
                    .build()
            )
            .addContent(column)
            .build()

        val timeline = TimelineBuilders.Timeline.Builder()
            .addTimelineEntry(
                TimelineBuilders.TimelineEntry.Builder()
                    .setLayout(
                        LayoutElementBuilders.Layout.Builder()
                            .setRoot(root)
                            .build()
                    )
                    .build()
            )
            .build()

        return TileBuilders.Tile.Builder()
            .setTileTimeline(timeline)
            .setResourcesVersion("1")
            .setFreshnessIntervalMillis(30 * 60 * 1000L)
            .build()
    }

    private fun spacer(heightDp: Float): LayoutElementBuilders.Spacer =
        LayoutElementBuilders.Spacer.Builder().setHeight(dp(heightDp)).build()

    private fun dp(value: Float): androidx.wear.protolayout.DimensionBuilders.DpProp =
        androidx.wear.protolayout.DimensionBuilders.dp(value)

    private fun fetchSnapshot(): Snapshot {
        val home = httpGetText("$API_BASE/api/home")?.let { text ->
            try {
                JSONObject(text)
            } catch (_: Exception) {
                null
            }
        }
        val threat = home?.optJSONObject("threatSummary") ?: home?.optJSONObject("threat")
        val level = threat?.optString("threat_level").orEmpty().ifBlank { threat?.optString("level").orEmpty() }
            .ifBlank { home?.optString("threatLevel").orEmpty() }
        val clock = threat?.optJSONObject("doomsdayClock") ?: home?.optJSONObject("doomsdayClock")
        val seconds = when {
            clock == null || clock.isNull("secondsToMidnight") -> null
            else -> clock.optInt("secondsToMidnight", -1).takeIf { it >= 0 }
        }
        val headline = fetchHeadline()
        return Snapshot(level, seconds, headline)
    }

    private fun fetchHeadline(): String {
        val body = httpGetText("$API_BASE/api/news") ?: return ""
        val rows: JSONArray? = try {
            JSONArray(body)
        } catch (_: Exception) {
            try {
                val root = JSONObject(body)
                root.optJSONArray("items")
                    ?: root.optJSONArray("articles")
                    ?: root.optJSONArray("news")
                    ?: root.optJSONArray("stories")
            } catch (_: Exception) {
                null
            }
        }
        val first = rows?.optJSONObject(0) ?: return ""
        return first.optString("title").trim()
    }

    private fun httpGetText(url: String): String? {
        return try {
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 10000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "GoodPalantir/1.0 Wear")
            }
            if (connection.responseCode >= 400) return null
            connection.inputStream.use { it.readBytes() }.toString(Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val API_BASE = "https://supermap-api.onrender.com"
    }
}
