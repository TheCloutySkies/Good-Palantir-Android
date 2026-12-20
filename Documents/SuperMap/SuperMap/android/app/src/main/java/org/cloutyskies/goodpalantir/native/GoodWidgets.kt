package org.cloutyskies.goodpalantir.native

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** The cached data the home screen widgets draw: written by the worker and by Batman Mode. */
object WidgetCache {
    private const val STORE = "goodpalantir.widgets"
    private const val KEY_HEADLINES = "headlines.v1"
    private const val KEY_QUAKES = "quakes.v1"
    private const val KEY_CASES = "cases.v1"

    data class Threat(val level: String, val seconds: Int?, val setDate: String, val checkedAt: Long)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(STORE, Context.MODE_PRIVATE)

    fun threat(context: Context): Threat {
        val offline = context.applicationContext.getSharedPreferences("goodpalantir.offline", Context.MODE_PRIVATE)
        val level = offline.getString("widget.level", "").orEmpty()
        val seconds = offline.getInt("widget.seconds", -1)
        return Threat(
            level = level,
            seconds = if (seconds >= 0) seconds else null,
            setDate = offline.getString("widget.setDate", "").orEmpty(),
            checkedAt = offline.getLong("widget.checkedAt", 0L),
        )
    }

    fun setLines(context: Context, key: String, lines: List<String>) {
        prefs(context).edit().putString(key, JSONArray(lines.take(6)).toString()).apply()
    }

    private fun lines(context: Context, key: String): List<String> {
        val raw = prefs(context).getString(key, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index -> array.optString(index).takeIf { it.isNotBlank() } }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun headlines(context: Context): List<String> = lines(context, KEY_HEADLINES)
    fun quakes(context: Context): List<String> = lines(context, KEY_QUAKES)
    fun cases(context: Context): List<String> = lines(context, KEY_CASES)

    fun saveHeadlines(context: Context, rows: List<String>) = setLines(context, KEY_HEADLINES, rows)
    fun saveQuakes(context: Context, rows: List<String>) = setLines(context, KEY_QUAKES, rows)
    fun saveCases(context: Context, rows: List<String>) = setLines(context, KEY_CASES, rows)

    /** Feeds for the headlines and earthquake widgets, read by the background worker. */
    fun refreshFeeds(context: Context): Boolean {
        val base = OfflineStore.apiBase(context)
        var changed = false
        val newsBody = OfflineStore.httpGetText("$base/api/news", 15_000)
        if (newsBody != null) {
            val parsed = try {
                JSONObject(newsBody)
            } catch (_: Exception) {
                null
            }
            val rows = parsed?.optJSONArray("items")
                ?: parsed?.optJSONArray("articles")
                ?: parsed?.optJSONArray("news")
                ?: parsed?.optJSONArray("stories")
                ?: (try {
                    org.json.JSONArray(newsBody)
                } catch (_: Exception) {
                    null
                })
            if (rows != null) {
                val headlines = (0 until rows.length()).mapNotNull { index ->
                    val row = rows.optJSONObject(index) ?: return@mapNotNull null
                    val title = row.str("title").trim()
                    if (title.isBlank()) null else title
                }.take(5)
                if (headlines.isNotEmpty()) {
                    saveHeadlines(context, headlines)
                    changed = true
                }
            }
        }
        val quakeBody = OfflineStore.httpGetText("$base/api/earthquakes?limit=200", 15_000)
        if (quakeBody != null) {
            val root = try {
                JSONObject(quakeBody)
            } catch (_: Exception) {
                null
            }
            val features = root?.optJSONArray("features") ?: root?.optJSONObject("data")?.optJSONArray("features")
            if (features != null) {
                val quakes = (0 until features.length()).mapNotNull { index ->
                    val props = features.optJSONObject(index)?.optJSONObject("properties") ?: return@mapNotNull null
                    val mag = props.num("mag").takeIf { it > 0.0 } ?: props.num("magnitude")
                    val place = props.str("place").ifBlank { props.str("title") }.trim()
                    if (place.isBlank()) null else "M${"%.1f".format(Locale.US, mag)} · $place"
                }.sortedByDescending { line -> line.substringAfter("M").substringBefore(" ").toDoubleOrNull() ?: 0.0 }.take(5)
                if (quakes.isNotEmpty()) {
                    saveQuakes(context, quakes)
                    changed = true
                }
            }
        }
        return changed
    }
}

private val WIDGET_BG = Color(0xFF14181C)
private val WIDGET_TITLE = Color(0xFF8AB4F8)
private val WIDGET_TEXT = Color(0xFFEDF1F5)
private val WIDGET_DIM = Color(0xFF9AA7B4)

private fun widgetIntent(context: Context, path: String, mode: String = ""): Intent {
    val uri = "goodpalantir://open?path=" + Uri.encode(path) + if (mode.isNotBlank()) "&mode=" + Uri.encode(mode) else ""
    return Intent(context, Class.forName("org.cloutyskies.goodpalantir.MainActivity")).apply {
        action = Intent.ACTION_VIEW
        data = Uri.parse(uri)
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
}

@Composable
private fun WidgetFrame(title: String, context: Context, path: String, mode: String = "", body: @Composable () -> Unit) {
    Column(
        modifier = GlanceModifier.fillMaxSize()
            .appWidgetBackground()
            .background(ColorProvider(WIDGET_BG))
            .cornerRadius(18.dp)
            .padding(14.dp)
            .clickable(actionStartActivity(widgetIntent(context, path, mode))),
        verticalAlignment = Alignment.Top,
    ) {
        Text(title, style = TextStyle(color = ColorProvider(WIDGET_TITLE), fontSize = 12.sp, fontWeight = FontWeight.Bold))
        Spacer(GlanceModifier.height(6.dp))
        body()
    }
}

@Composable
private fun WidgetLines(lines: List<String>, fallback: String) {
    if (lines.isEmpty()) {
        Text(fallback, style = TextStyle(color = ColorProvider(WIDGET_DIM), fontSize = 12.sp))
        return
    }
    lines.take(4).forEach { line ->
        Text(
            line,
            style = TextStyle(color = ColorProvider(WIDGET_TEXT), fontSize = 12.sp),
            modifier = GlanceModifier.fillMaxWidth().padding(bottom = 3.dp),
            maxLines = 1,
        )
    }
}

class GoodThreatWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val threat = WidgetCache.threat(context)
        provideContent {
            WidgetFrame("Threat Summary", context, "/dashboard") {
                if (threat.level.isBlank()) {
                    Text("No threat summary yet. Refresh from the app.", style = TextStyle(color = ColorProvider(WIDGET_DIM), fontSize = 12.sp))
                } else {
                    Text(threat.level.uppercase(Locale.US), style = TextStyle(color = ColorProvider(WIDGET_TEXT), fontSize = 22.sp, fontWeight = FontWeight.Bold))
                }
                if (threat.seconds != null) {
                    Spacer(GlanceModifier.height(4.dp))
                    Text(
                        "Doomsday Clock: ${threat.seconds} seconds to midnight" + if (threat.setDate.isBlank()) "" else " · ${threat.setDate}",
                        style = TextStyle(color = ColorProvider(WIDGET_DIM), fontSize = 11.sp),
                        maxLines = 2,
                    )
                }
                if (threat.checkedAt > 0) {
                    Spacer(GlanceModifier.height(4.dp))
                    Text("Checked ${goodWhen(threat.checkedAt)}", style = TextStyle(color = ColorProvider(WIDGET_DIM), fontSize = 10.sp))
                }
            }
        }
    }
}

class GoodHeadlinesWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val lines = WidgetCache.headlines(context)
        provideContent {
            WidgetFrame("Headlines", context, "/news") {
                WidgetLines(lines, "Open News for the latest headlines, or refresh in Settings.")
            }
        }
    }
}

class GoodQuakesWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val lines = WidgetCache.quakes(context)
        provideContent {
            WidgetFrame("Earthquakes", context, "/maps", mode = "community") {
                WidgetLines(lines, "No recent earthquakes cached. Refresh in Settings or open Maps.")
            }
        }
    }
}

class GoodCasesWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val lines = WidgetCache.cases(context)
        provideContent {
            WidgetFrame("Batman cases", context, "/batman/investigate") {
                WidgetLines(lines, "No cases yet. Start one in Batman Mode.")
            }
        }
    }
}

class GoodThreatWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GoodThreatWidget()
}

class GoodHeadlinesWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GoodHeadlinesWidget()
}

class GoodQuakesWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GoodQuakesWidget()
}

class GoodCasesWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GoodCasesWidget()
}

/** Pushes fresh data into every home screen widget. */
object GoodWidgets {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun refreshAll(context: Context) {
        val app = context.applicationContext
        scope.launch {
            try {
                GoodThreatWidget().updateAll(app)
            } catch (_: Exception) {
            }
            try {
                GoodHeadlinesWidget().updateAll(app)
            } catch (_: Exception) {
            }
            try {
                GoodQuakesWidget().updateAll(app)
            } catch (_: Exception) {
            }
            try {
                GoodCasesWidget().updateAll(app)
            } catch (_: Exception) {
            }
        }
    }
}
