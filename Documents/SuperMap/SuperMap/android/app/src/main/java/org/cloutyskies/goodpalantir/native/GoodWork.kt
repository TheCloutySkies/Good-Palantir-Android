package org.cloutyskies.goodpalantir.native

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Tracks whether the app is on screen, so completion alerts only show while it is not. */
object GoodAppState {
    @Volatile
    var inForeground: Boolean = false
}

/** Notification channels, permission check and the shared builders. */
object GoodNotifications {
    const val CHANNEL_THREAT = "goodpalantir.threat"
    const val CHANNEL_ALERTS = "goodpalantir.alerts"
    const val CHANNEL_AREAS = "goodpalantir.areas"
    const val CHANNEL_DOWNLOADS = "goodpalantir.downloads"

    const val ID_REFRESH = 4101
    const val ID_THREAT = 4102
    const val ID_DOWNLOAD = 4103
    const val ID_THIELBOT = 4104
    private const val AREA_ALERT_BASE = 5200

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channels = listOf(
            NotificationChannel(CHANNEL_THREAT, "Threat level and Doomsday Clock", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Alerts when the threat level or the Doomsday Clock changes."
            },
            NotificationChannel(CHANNEL_ALERTS, "Saved area alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "New local alerts and news for My area."
            },
            NotificationChannel(CHANNEL_AREAS, "Offline areas", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Offline area refreshes and new records inside them."
            },
            NotificationChannel(CHANNEL_DOWNLOADS, "Downloads and live updates", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Progress for offline downloads, refreshes and ThielBot answers."
            },
        )
        channels.forEach { manager.createNotificationChannel(it) }
    }

    fun hasPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 33) return true
        return ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    /** Opens MainActivity on a route (`goodpalantir://open?path=...`) when the notification is tapped. */
    fun tapIntent(context: Context, route: String?): PendingIntent? {
        val intent = Intent(context, Class.forName("org.cloutyskies.goodpalantir.MainActivity")).apply {
            action = Intent.ACTION_VIEW
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!route.isNullOrBlank()) {
                data = Uri.parse("goodpalantir://open?path=" + Uri.encode(route))
            }
        }
        val flags = if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE else PendingIntent.FLAG_UPDATE_CURRENT
        return try {
            PendingIntent.getActivity(context, route.hashCode(), intent, flags)
        } catch (_: Exception) {
            null
        }
    }

    fun notify(context: Context, channel: String, id: Int, title: String, body: String, route: String? = null) {
        if (!hasPermission(context)) return
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(org.cloutyskies.goodpalantir.R.drawable.ic_good_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        tapIntent(context, route)?.let { builder.setContentIntent(it) }
        try {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        } catch (_: SecurityException) {
            // Permission was revoked between the check and the post.
        }
    }

    fun progress(context: Context, id: Int, title: String, text: String, percent: Int? = null) {
        if (!hasPermission(context)) return
        val builder = NotificationCompat.Builder(context, CHANNEL_DOWNLOADS)
            .setSmallIcon(org.cloutyskies.goodpalantir.R.drawable.ic_good_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
        if (percent != null) {
            builder.setProgress(100, percent.coerceIn(0, 100), false)
        } else {
            builder.setProgress(0, 0, true)
        }
        try {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        } catch (_: SecurityException) {
            // Ignore a revoked permission.
        }
    }

    fun cancel(context: Context, id: Int) {
        try {
            NotificationManagerCompat.from(context).cancel(id)
        } catch (_: Exception) {
            // Nothing to cancel.
        }
    }

    fun nextAreaAlertId(seed: String): Int = AREA_ALERT_BASE + abs(seed.hashCode() % 700)
}

/** Small helper for the Live Updates progress notifications. */
object GoodLiveUpdates {
    fun start(context: Context, id: Int, title: String, text: String) {
        GoodNotifications.progress(context, id, title, text, null)
    }

    fun update(context: Context, id: Int, title: String, text: String, percent: Int) {
        GoodNotifications.progress(context, id, title, text, percent)
    }

    fun finish(context: Context, id: Int, title: String, text: String, route: String? = null) {
        GoodNotifications.cancel(context, id)
        if (!GoodAppState.inForeground) {
            GoodNotifications.notify(context, GoodNotifications.CHANNEL_DOWNLOADS, id, title, text, route)
        }
    }
}

/** One saved offline area, plus the local feed that belongs to the current My area. */
data class OfflineArea(
    val id: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    val radiusMiles: Double,
    val kinds: List<String>,
    val updatedAtMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val counts: Map<String, Int> = emptyMap(),
)

data class OfflineLocalAlert(
    val id: String,
    val kind: String,
    val source: String,
    val title: String,
    val detail: String,
    val link: String,
    val timeMs: Long,
    val lat: Double?,
    val lon: Double?,
    val distanceMiles: Double?,
)

data class OfflineLocalNews(
    val id: String,
    val source: String,
    val title: String,
    val url: String,
    val snippet: String,
    val publishedAt: String,
)

/**
 * The native offline area store. The web app keeps the same keys and shape in
 * IndexedDB; here SharedPreferences holds the areas and the tile cache lives
 * in filesDir/offline-tiles so the Worker can refresh while the app is closed.
 */
object OfflineStore {
    private const val STORE = "goodpalantir.offline"
    private const val KEY_AREAS = "areas.v1"
    private const val KEY_MY_AREA = "myArea.v1"
    private const val KEY_ALERTS_ENABLED = "alertsEnabled.v1"
    private const val KEY_SEEN_ALERTS = "seenAlerts.v1"
    private const val KEY_THREAT = "lastThreat.v1"
    private const val KEY_API_BASE = "apiBase.v1"

    val kinds = listOf(
        "conflicts" to "Conflicts",
        "earthquakes" to "Earthquakes",
        "frontlines" to "Frontlines",
        "aircraft" to "Military aircraft",
        "news" to "News",
        "x" to "X posts",
        "webcams" to "Live webcams",
        "flock" to "Flock cameras",
        "alerts" to "Local alerts and news",
    )

    var areas by mutableStateOf<List<OfflineArea>>(emptyList())
        private set
    var myArea by mutableStateOf<OfflineArea?>(null)
        private set
    var alertsEnabled by mutableStateOf(false)
        private set
    var alerts by mutableStateOf<List<OfflineLocalAlert>>(emptyList())
    var news by mutableStateOf<List<OfflineLocalNews>>(emptyList())
    var place by mutableStateOf("")
    var updatedAtMs by mutableStateOf(0L)
    var message by mutableStateOf("")
    var error by mutableStateOf("")
    var busy by mutableStateOf(false)

    private var appContext: Context? = null

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        val prefs = app.getSharedPreferences(STORE, Context.MODE_PRIVATE)
        if (areas.isEmpty()) {
            areas = parseAreas(prefs.getString(KEY_AREAS, null))
            myArea = parseArea(prefs.getString(KEY_MY_AREA, null))
        }
        alertsEnabled = prefs.getBoolean(KEY_ALERTS_ENABLED, false)
    }

    fun setApiBase(context: Context, base: String) {
        if (base.isBlank()) return
        context.applicationContext.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit().putString(KEY_API_BASE, base).apply()
    }

    fun apiBase(context: Context): String {
        val stored = context.applicationContext.getSharedPreferences(STORE, Context.MODE_PRIVATE).getString(KEY_API_BASE, null)
        return stored?.takeIf { it.isNotBlank() } ?: "https://supermap-api.onrender.com"
    }

    fun setAlertsEnabled(context: Context, enabled: Boolean) {
        alertsEnabled = enabled
        context.applicationContext.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit().putBoolean(KEY_ALERTS_ENABLED, enabled).apply()
    }

    private fun save(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(STORE, Context.MODE_PRIVATE)
        val areasArray = JSONArray()
        areas.forEach { areasArray.put(areaJson(it)) }
        val editor = prefs.edit()
            .putString(KEY_AREAS, areasArray.toString())
            .putBoolean(KEY_ALERTS_ENABLED, alertsEnabled)
        val mine = myArea
        if (mine != null) editor.putString(KEY_MY_AREA, areaJson(mine).toString()) else editor.remove(KEY_MY_AREA)
        editor.apply()
    }

    private fun areaJson(area: OfflineArea): JSONObject {
        val counts = JSONObject()
        area.counts.forEach { (key, value) -> counts.put(key, value) }
        return JSONObject()
            .put("id", area.id)
            .put("name", area.name)
            .put("lat", area.lat)
            .put("lon", area.lon)
            .put("radiusMiles", area.radiusMiles)
            .put("kinds", JSONArray(area.kinds))
            .put("updatedAt", area.updatedAtMs)
            .put("sizeBytes", area.sizeBytes)
            .put("counts", counts)
    }

    private fun parseArea(raw: String?): OfflineArea? {
        if (raw.isNullOrBlank()) return null
        return try {
            areaFromJson(JSONObject(raw))
        } catch (_: Exception) {
            null
        }
    }

    private fun parseAreas(raw: String?): List<OfflineArea> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index -> array.optJSONObject(index)?.let { areaFromJson(it) } }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun areaFromJson(obj: JSONObject): OfflineArea? {
        val lat = obj.numOrNull("lat") ?: return null
        val lon = obj.numOrNull("lon") ?: return null
        if (abs(lat) > 90 || abs(lon) > 180) return null
        val counts = HashMap<String, Int>()
        obj.obj("counts")?.let { raw ->
            val keys = raw.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                counts[key] = raw.optInt(key)
            }
        }
        return OfflineArea(
            id = obj.str("id").ifBlank { "area-${lat}-${lon}" },
            name = obj.str("name").ifBlank { "My area" }.take(60),
            lat = lat,
            lon = lon,
            radiusMiles = obj.num("radiusMiles").takeIf { it in 1.0..100.0 } ?: 25.0,
            kinds = obj.strs("kinds").ifEmpty { listOf("earthquakes", "news", "alerts") },
            updatedAtMs = obj.num("updatedAt").toLong(),
            sizeBytes = obj.num("sizeBytes").toLong(),
            counts = counts,
        )
    }

    fun setMyArea(context: Context, name: String, lat: Double, lon: Double, radiusMiles: Double) {
        if (abs(lat) > 90 || abs(lon) > 180) {
            error = "That place is not on the map."
            return
        }
        val radius = radiusMiles.coerceIn(1.0, 100.0)
        val next = OfflineArea(
            id = "my-area",
            name = name.ifBlank { "My area" }.take(60),
            lat = lat,
            lon = lon,
            radiusMiles = radius,
            kinds = listOf("alerts", "news", "earthquakes"),
        )
        myArea = next
        error = ""
        save(context)
    }

    fun saveArea(context: Context, name: String, lat: Double, lon: Double, radiusMiles: Double, kinds: List<String>): OfflineArea? {
        if (abs(lat) > 90 || abs(lon) > 180) return null
        val wanted = kinds.filter { key -> this.kinds.any { it.first == key } }.ifEmpty { listOf("earthquakes", "news", "alerts") }
        val area = OfflineArea(
            id = "area-${System.currentTimeMillis()}",
            name = name.ifBlank { "Area" }.take(60),
            lat = lat,
            lon = lon,
            radiusMiles = radiusMiles.coerceIn(1.0, 100.0),
            kinds = wanted,
        )
        areas = areas + area
        save(context)
        return area
    }

    fun removeArea(context: Context, id: String) {
        areas = areas.filter { it.id != id }
        File(context.filesDir, "offline-tiles/$id").deleteRecursively()
        save(context)
    }

    fun offlinePayload(context: Context): JSONObject {
        init(context)
        val areasArray = JSONArray()
        areas.forEach { areasArray.put(areaJson(it)) }
        val alertsArray = JSONArray()
        alerts.take(60).forEach { item ->
            alertsArray.put(
                JSONObject()
                    .put("id", item.id)
                    .put("kind", item.kind)
                    .put("source", item.source)
                    .put("title", item.title)
                    .put("detail", item.detail)
                    .put("link", item.link)
                    .put("timeMs", item.timeMs)
                    .put("lat", item.lat ?: 0.0)
                    .put("lon", item.lon ?: 0.0)
                    .put("distanceMiles", item.distanceMiles ?: 0.0)
            )
        }
        val newsArray = JSONArray()
        news.take(60).forEach { item ->
            newsArray.put(
                JSONObject()
                    .put("id", item.id)
                    .put("source", item.source)
                    .put("title", item.title)
                    .put("url", item.url)
                    .put("snippet", item.snippet)
                    .put("publishedAt", item.publishedAt)
            )
        }
        val payload = JSONObject()
            .put("areas", areasArray)
            .put("alertsEnabled", alertsEnabled)
            .put("alerts", alertsArray)
            .put("news", newsArray)
            .put("place", place)
            .put("updatedAt", updatedAtMs)
            .put("message", message)
            .put("error", error)
        myArea?.let { area ->
            payload.put(
                "myArea",
                JSONObject()
                    .put("name", area.name)
                    .put("lat", area.lat)
                    .put("lon", area.lon)
                    .put("radiusMiles", area.radiusMiles)
                    .put("updatedAt", area.updatedAtMs),
            )
        }
        return payload
    }

    /** Refreshes the threat summary and notifies on a real change of level or clock. */
    fun refreshThreat(context: Context, notify: Boolean = true): Boolean {
        val body = httpGetText("${apiBase(context)}/api/home", timeoutMs = 20_000) ?: return false
        val root = try {
            JSONObject(body)
        } catch (_: Exception) {
            return false
        }
        val threat = root.obj("threatSummary") ?: root.obj("threat") ?: JSONObject()
        val level = threat.str("threat_level").ifBlank { threat.str("level") }.ifBlank { root.str("threatLevel") }
        val clock = threat.obj("doomsdayClock") ?: root.obj("doomsdayClock") ?: JSONObject()
        val seconds = clock.numOrNull("secondsToMidnight")?.toInt()
        val setDate = clock.str("setDate").ifBlank { clock.str("setDateText") }
        if (level.isBlank() && seconds == null) return false

        val prefs = context.applicationContext.getSharedPreferences(STORE, Context.MODE_PRIVATE)
        val previous = prefs.getString(KEY_THREAT, null)?.let {
            try {
                JSONObject(it)
            } catch (_: Exception) {
                null
            }
        }
        val snapshot = JSONObject().put("level", level).put("setDate", setDate).put("checkedAt", System.currentTimeMillis())
        if (seconds != null) snapshot.put("seconds", seconds)
        prefs.edit().putString(KEY_THREAT, snapshot.toString()).apply()
        if (previous == null) return true

        val lastLevel = previous.str("level")
        val lastSeconds = previous.numOrNull("seconds")?.toInt()
        val changedLevel = level.isNotBlank() && lastLevel.isNotBlank() && level != lastLevel
        val changedClock = seconds != null && lastSeconds != null && (seconds != lastSeconds || (setDate.isNotBlank() && setDate != previous.str("setDate")))
        if (changedLevel || changedClock) {
            val parts = ArrayList<String>()
            if (changedLevel) parts.add("Threat level is now $level.")
            if (changedClock && seconds != null) {
                parts.add("The Doomsday Clock is now $seconds seconds to midnight" + if (setDate.isBlank()) "." else ", set $setDate.")
            }
            rememberThreatWidget(context, level, seconds, setDate)
            if (notify) {
                GoodNotifications.notify(context, GoodNotifications.CHANNEL_THREAT, GoodNotifications.ID_THREAT, "Threat Summary", parts.joinToString(" "), "/dashboard")
            }
        } else if (level.isNotBlank()) {
            rememberThreatWidget(context, level, seconds, setDate)
        }
        return true
    }

    private fun rememberThreatWidget(context: Context, level: String, seconds: Int?, setDate: String) {
        val prefs = context.applicationContext.getSharedPreferences(STORE, Context.MODE_PRIVATE)
        prefs.edit()
            .putString("widget.level", level)
            .putInt("widget.seconds", seconds ?: -1)
            .putString("widget.setDate", setDate)
            .putLong("widget.checkedAt", System.currentTimeMillis())
            .apply()
        GoodWidgets.refreshAll(context)
    }

    /** Reads local alerts and news for My area; fresh alerts notify when alerts are on. */
    fun refreshLocalAlerts(context: Context, notify: Boolean = true): Boolean {
        val area = myArea ?: run {
            error = "Save “My area” first."
            return false
        }
        val query = "lat=${"%.4f".format(Locale.US, area.lat)}&lon=${"%.4f".format(Locale.US, area.lon)}&radius=${area.radiusMiles.toInt()}"
        val alertsBody = httpGetText("${apiBase(context)}/api/local/alerts?$query")
        val newsBody = httpGetText("${apiBase(context)}/api/local/news?$query")
        if (alertsBody == null && newsBody == null) {
            error = "The local feed is not answering right now."
            return false
        }
        val parsedAlerts = parseLocalItems(alertsBody?.let { jsonObjectOrNull(it)?.opt("alerts") }, "alert")
        val newsObject = newsBody?.let { jsonObjectOrNull(it) }
        val parsedNews = parseLocalNews(newsObject?.opt("items"))
        val placeObject = newsObject?.obj("place")
        val placeName = listOf(placeObject?.str("city").orEmpty(), placeObject?.str("region").orEmpty(), placeObject?.str("country").orEmpty())
            .filter { it.isNotBlank() }.joinToString(", ")
        if (parsedAlerts.isNotEmpty() || parsedNews.isNotEmpty()) {
            alerts = parsedAlerts
            news = parsedNews
            place = placeName
            updatedAtMs = System.currentTimeMillis()
        }
        error = ""

        val prefs = context.applicationContext.getSharedPreferences(STORE, Context.MODE_PRIVATE)
        val seen = prefs.getStringSet(KEY_SEEN_ALERTS, emptySet())?.toMutableSet() ?: mutableSetOf()
        val firstTime = seen.isEmpty()
        val fresh = parsedAlerts.filter { it.id !in seen }
        fresh.forEach { seen.add(it.id) }
        if (seen.size > 500) {
            val trimmed = seen.toList().takeLast(500).toSet()
            seen.clear()
            seen.addAll(trimmed)
        }
        prefs.edit().putStringSet(KEY_SEEN_ALERTS, seen).apply()
        if (notify && alertsEnabled && !firstTime && fresh.isNotEmpty()) {
            val first = fresh.first()
            GoodNotifications.notify(
                context,
                GoodNotifications.CHANNEL_ALERTS,
                GoodNotifications.ID_THREAT + 1,
                if (fresh.size == 1) "Local alert" else "${fresh.size} local alerts",
                listOf(first.title, first.source).filter { it.isNotBlank() }.joinToString(" · "),
                "/dashboard",
            )
        }
        return true
    }

    private fun parseLocalItems(raw: Any?, fallbackKind: String): List<OfflineLocalAlert> {
        val array = raw as? JSONArray ?: return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            val row = array.optJSONObject(index) ?: return@mapNotNull null
            val title = row.str("title").trim()
            if (title.isEmpty()) return@mapNotNull null
            OfflineLocalAlert(
                id = row.str("id").ifBlank { "local-$index-$title" },
                kind = row.str("kind").ifBlank { fallbackKind },
                source = row.str("source"),
                title = title,
                detail = row.str("detail").ifBlank { row.str("snippet") },
                link = row.str("link").ifBlank { row.str("url") },
                timeMs = row.numOrNull("timeMs")?.toLong() ?: row.numOrNull("publishedMs")?.toLong() ?: 0L,
                lat = row.numOrNull("lat"),
                lon = row.numOrNull("lon"),
                distanceMiles = row.numOrNull("distanceMiles"),
            )
        }
    }

    private fun parseLocalNews(raw: Any?): List<OfflineLocalNews> {
        val array = raw as? JSONArray ?: return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            val row = array.optJSONObject(index) ?: return@mapNotNull null
            val title = row.str("title").trim()
            if (title.isEmpty()) return@mapNotNull null
            OfflineLocalNews(
                id = row.str("id").ifBlank { "news-$index-$title" },
                source = row.str("source"),
                title = title,
                url = row.str("url").ifBlank { row.str("link") },
                snippet = row.str("snippet").ifBlank { row.str("detail") },
                publishedAt = row.str("publishedAt"),
            )
        }
    }

    /**
     * Refreshes every saved area: checks its local feed and downloads the
     * keyless Dark Gray raster tiles inside its radius into filesDir.
     */
    fun refreshArea(context: Context, area: OfflineArea, notify: Boolean = true, onProgress: ((Int) -> Unit)? = null): OfflineArea {
        val query = "lat=${"%.4f".format(Locale.US, area.lat)}&lon=${"%.4f".format(Locale.US, area.lon)}&radius=${area.radiusMiles.toInt()}"
        val counts = HashMap<String, Int>()
        if (area.kinds.contains("alerts") || area.kinds.contains("news")) {
            val alertsBody = httpGetText("${apiBase(context)}/api/local/alerts?$query")
            val newsBody = httpGetText("${apiBase(context)}/api/local/news?$query")
            val localAlerts = parseLocalItems(alertsBody?.let { jsonObjectOrNull(it)?.opt("alerts") }, "alert")
            val localNews = parseLocalNews(newsBody?.let { jsonObjectOrNull(it)?.opt("items") })
            counts["alerts"] = localAlerts.size
            counts["news"] = localNews.size
            val prefs = context.applicationContext.getSharedPreferences(STORE, Context.MODE_PRIVATE)
            val seenKey = "seen.${area.id}"
            val seen = prefs.getStringSet(seenKey, emptySet())?.toMutableSet() ?: mutableSetOf()
            val firstTime = seen.isEmpty()
            val fresh = localAlerts.filter { it.id !in seen }
            fresh.forEach { seen.add(it.id) }
            prefs.edit().putStringSet(seenKey, if (seen.size > 300) seen.toList().takeLast(300).toSet() else seen).apply()
            if (notify && alertsEnabled && !firstTime && fresh.isNotEmpty()) {
                val first = fresh.first()
                GoodNotifications.notify(
                    context,
                    GoodNotifications.CHANNEL_AREAS,
                    GoodNotifications.nextAreaAlertId(area.id),
                    "${area.name}: ${if (fresh.size == 1) "new alert" else "${fresh.size} new alerts"}",
                    first.title,
                    "/dashboard",
                )
            }
        }
        if (area.kinds.contains("earthquakes")) {
            val body = httpGetText("${apiBase(context)}/api/earthquakes?limit=200")
            val count = body?.let { jsonObjectOrNull(it)?.opt("features") as? JSONArray }?.length() ?: 0
            counts["earthquakes"] = min(count, 200)
        }
        val tileResult = downloadAreaTiles(context, area, onProgress)
        counts["tiles"] = tileResult.first
        val updated = area.copy(
            updatedAtMs = System.currentTimeMillis(),
            sizeBytes = tileResult.second,
            counts = counts,
        )
        areas = areas.map { if (it.id == updated.id) updated else it }
        save(context)
        return updated
    }

    /** Downloads the keyless Esri dark raster tiles that cover the area's circle. */
    private fun downloadAreaTiles(context: Context, area: OfflineArea, onProgress: ((Int) -> Unit)?): Pair<Int, Long> {
        val maxZoom = when {
            area.radiusMiles <= 5 -> 11
            area.radiusMiles <= 25 -> 9
            else -> 8
        }
        val minZoom = 5
        val directory = File(context.filesDir, "offline-tiles/${area.id}")
        val north = latToTileY(area.lat + milesToLat(area.radiusMiles), maxZoom)
        val south = latToTileY(area.lat - milesToLat(area.radiusMiles), maxZoom)
        val west = lonToTileX(area.lon - milesToLon(area.lat, area.radiusMiles), maxZoom)
        val east = lonToTileX(area.lon + milesToLon(area.lat, area.radiusMiles), maxZoom)
        val tileUrls = listOf(
            "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/{z}/{y}/{x}",
            "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Reference/MapServer/tile/{z}/{y}/{x}",
        )
        var downloaded = 0
        var bytes = 0L
        var budget = 240
        for (zoom in maxZoom downTo minZoom) {
            if (budget <= 0) break
            val factor = 1 shl (maxZoom - zoom)
            val x0 = (west / factor).toInt()
            val x1 = (east / factor).toInt()
            val y0 = (south / factor).toInt()
            val y1 = (north / factor).toInt()
            if ((x1 - x0 + 1).toLong() * (y1 - y0 + 1).toLong() * tileUrls.size > budget) {
                // At this zoom the circle is wider than what is left of the budget.
                continue
            }
            for (x in x0..x1) {
                for (y in y0..y1) {
                    for (urlTemplate in tileUrls) {
                        if (budget-- <= 0) break
                        val target = File(directory, "$zoom/$x/$y-${tileUrls.indexOf(urlTemplate)}.png")
                        if (target.exists() && target.length() > 0) {
                            bytes += target.length()
                            downloaded += 1
                            onProgress?.invoke(((tileUrls.size * (x1 - x0 + 1) * (y1 - y0 + 1) - budget) * 100 / max(1, tileUrls.size * (x1 - x0 + 1) * (y1 - y0 + 1))).coerceIn(0, 100))
                            continue
                        }
                        val url = urlTemplate.replace("{z}", zoom.toString()).replace("{x}", x.toString()).replace("{y}", y.toString())
                        val data = httpGetBytes(url, timeoutMs = 15_000) ?: continue
                        try {
                            target.parentFile?.mkdirs()
                            target.writeBytes(data)
                            bytes += data.size
                            downloaded += 1
                        } catch (_: Exception) {
                            // Skip a tile that could not be written.
                        }
                        onProgress?.invoke(((tileUrls.size * (x1 - x0 + 1) * (y1 - y0 + 1) - budget) * 100 / max(1, tileUrls.size * (x1 - x0 + 1) * (y1 - y0 + 1))).coerceIn(0, 100))
                    }
                }
            }
        }
        // Add what is already on disk so a repeat refresh reports the real size.
        return downloaded to max(bytes, directorySize(directory))
    }

    private fun directorySize(file: File): Long {
        if (!file.exists()) return 0L
        var total = 0L
        file.walkTopDown().forEach { if (it.isFile) total += it.length() }
        return total
    }

    private fun milesToLat(miles: Double): Double = miles / 69.0
    private fun milesToLon(lat: Double, miles: Double): Double = miles / (69.0 * max(0.05, cos(Math.toRadians(lat))))
    private fun lonToTileX(lon: Double, zoom: Int): Double = (lon + 180.0) / 360.0 * (1 shl zoom)
    private fun latToTileY(lat: Double, zoom: Int): Double {
        val clamped = lat.coerceIn(-85.05112878, 85.05112878)
        val rad = Math.toRadians(clamped)
        return (1.0 - ln(tan(rad) + 1.0 / cos(rad)) / Math.PI) / 2.0 * (1 shl zoom)
    }

    /** Runs every due refresh: threat summary, My area and each saved area. */
    fun refreshAll(context: Context, notify: Boolean = true): Boolean {
        init(context)
        if (busy) return false
        busy = true
        var ok = false
        try {
            ok = refreshThreat(context, notify) || ok
            if (myArea != null) {
                ok = refreshLocalAlerts(context, notify) || ok
            }
            val due = areas.filter { it.updatedAtMs == 0L || System.currentTimeMillis() - it.updatedAtMs > 30 * 60_000L }
            val total = due.size
            due.forEachIndexed { index, area ->
                refreshArea(context, area, notify) { percent ->
                    val overall = if (total == 0) percent else ((index * 100 + percent) / total).coerceIn(0, 100)
                    appContext?.let { ctx ->
                        if (notify) GoodNotifications.progress(ctx, GoodNotifications.ID_REFRESH, "Refreshing saved areas", "${area.name} · ${overall}%", overall)
                    }
                }
                ok = true
            }
        } finally {
            busy = false
            appContext?.let { GoodNotifications.cancel(it, GoodNotifications.ID_REFRESH) }
        }
        return ok
    }

    fun httpGetText(url: String, timeoutMs: Int = 12_000): String? = httpGetBytes(url, timeoutMs)?.let { bytes ->
        try {
            String(bytes, Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun httpGetBytes(url: String, timeoutMs: Int = 12_000): ByteArray? {
        try {
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("Accept", "application/json, image/*;q=0.9")
                setRequestProperty("User-Agent", "GoodPalantir/1.0 Android")
            }
            if (connection.responseCode >= 400) return null
            return connection.inputStream.use { it.readBytes() }
        } catch (_: Exception) {
            return null
        }
    }

    private fun jsonObjectOrNull(raw: String): JSONObject? = try {
        JSONObject(raw)
    } catch (_: Exception) {
        null
    }

    /** Builds the backup snapshot the SAF export writes and the import reads back. */
    fun backupJson(context: Context): JSONObject = JSONObject()
        .put("areas", offlinePayload(context).opt("areas"))
        .put("myArea", offlinePayload(context).opt("myArea"))
        .put("alertsEnabled", alertsEnabled)

    fun applyBackup(context: Context, raw: JSONObject) {
        raw.optJSONArray("areas")?.let { array ->
            areas = (0 until array.length()).mapNotNull { index -> array.optJSONObject(index)?.let { areaFromJson(it) } }
        }
        raw.optJSONObject("myArea")?.let { obj -> myArea = areaFromJson(obj) }
        if (raw.has("alertsEnabled")) alertsEnabled = raw.optBoolean("alertsEnabled", alertsEnabled)
        save(context)
    }
}

/** WorkManager worker that refreshes the threat summary and saved areas every 30 minutes. */
class OfflineRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        OfflineStore.init(context)
        return try {
            if (NetworkInfo.connected(context)) {
                OfflineStore.refreshAll(context, notify = true)
            }
            WidgetCache.refreshFeeds(context)
            GoodWidgets.refreshAll(context)
            Result.success()
        } catch (_: Exception) {
            Result.success()
        }
    }
}

object NetworkInfo {
    @Suppress("DEPRECATION")
    fun connected(context: Context): Boolean {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager ?: return true
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}

/** Schedules the 30-minute background refresh, matching the iPhone's refresh cadence. */
object GoodWork {
    private const val WORK_NAME = "goodpalantir.offline.refresh"

    fun schedule(context: Context) {
        try {
            val request = PeriodicWorkRequestBuilder<OfflineRefreshWorker>(30, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        } catch (_: Exception) {
            // WorkManager is not available in this process: foreground refreshes still work.
        }
    }
}
