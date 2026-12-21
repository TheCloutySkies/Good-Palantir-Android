package org.cloutyskies.goodpalantir.native

import android.content.Context
import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.core.content.ContextCompat
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon
import java.util.Locale

private val MAP_MODES = listOf("community" to "Community", "flock" to "Flock", "webcams" to "Webcams")
private val MAP_LAYERS = listOf(
    "aoi" to "Saved areas",
    "hazards" to "Earthquakes",
    "conflicts" to "Conflicts",
    "frontline" to "Frontlines",
    "aircraft" to "Aircraft",
    "x" to "X posts",
    "news" to "News",
)

private const val SRC_PINS = "good-pins"
private const val SRC_CAMERAS = "good-cameras"
private const val SRC_CLUSTERS = "good-clusters"
private const val SRC_WEBCAMS = "good-webcams"
private const val SRC_HAZARDS = "good-hazards"
private const val SRC_FEATURE_POINT = "good-feature-point"
private const val SRC_FEATURE_LINE = "good-feature-line"
private const val SRC_FEATURE_AREA = "good-feature-area"
private const val SRC_AIRCRAFT = "good-aircraft"
private const val SRC_AIRCRAFT_LINES = "good-aircraft-lines"
private const val SRC_PLACES = "good-places"
private const val SRC_CONES = "good-cones"

private val MAP_TAP_LAYERS = arrayOf(
    "good-places-layer", "good-aircraft-layer", "good-pins-layer", "good-clusters-layer",
    "good-cameras-layer", "good-webcams-layer", "good-hazards-layer", "good-feature-point-layer",
    "good-feature-line-layer", "good-feature-area-layer",
)

private data class MapPick(val kind: String, val id: String)

private data class PinDraft(
    val editingId: String? = null,
    val title: String = "",
    val summary: String = "",
    val category: String = "",
    val lat: Double = 0.0,
    val lon: Double = 0.0,
)

private fun Feature.tag(kind: String, id: String, title: String, layer: String = ""): Feature {
    addStringProperty("kind", kind)
    addStringProperty("id", id)
    addStringProperty("title", title)
    if (layer.isNotBlank()) addStringProperty("layer", layer)
    return this
}

private fun pointFeature(lon: Double, lat: Double, kind: String, id: String, title: String, layer: String = ""): Feature =
    Feature.fromGeometry(Point.fromLngLat(lon, lat)).tag(kind, id, title, layer)

private val CONE_COLORS = listOf(
    "blue" to 0xFF0A84FF.toInt(),
    "green" to 0xFF32D74B.toInt(),
    "purple" to 0xFFA78BFA.toInt(),
    "orange" to 0xFFFF9F0A.toInt(),
    "red" to 0xFFFF453A.toInt(),
    "teal" to 0xFF64D2FF.toInt(),
)

private fun coneKey(brand: String): String {
    val lower = brand.lowercase()
    return when {
        "motorola" in lower -> "green"
        "genetec" in lower -> "purple"
        "leonardo" in lower -> "orange"
        "rekor" in lower -> "red"
        "neology" in lower || "ekin" in lower -> "teal"
        else -> "blue"
    }
}

/** A translucent 60-degree wedge pointing north, rotated to the camera direction. */
private fun coneBitmap(color: Int): Bitmap {
    val size = 96
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = size / 2f
    val apexY = size - 4f
    val reach = size * 0.78f
    val rect = RectF(cx - reach, apexY - reach, cx + reach, apexY + reach)
    val path = Path().apply {
        moveTo(cx, apexY)
        arcTo(rect, -120f, 60f, false)
        close()
    }
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        alpha = 150
        style = Paint.Style.FILL
    }
    canvas.drawPath(path, fill)
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = android.graphics.Color.WHITE
        alpha = 225
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }
    canvas.drawPath(path, stroke)
    return bitmap
}

/** Source signatures so a data update only redraws the layers that changed. */
private val mapSourceKeys = HashMap<String, String>()

private fun installMapsLayers(style: Style) {
    mapSourceKeys.clear()
    val empty = FeatureCollection.fromFeatures(emptyList())
    fun circle(id: String, color: Int, radius: Float) {
        style.addSource(GeoJsonSource(id, empty))
        style.addLayer(
            CircleLayer("$id-layer", id).withProperties(
                PropertyFactory.circleColor(color),
                PropertyFactory.circleRadius(radius),
                PropertyFactory.circleStrokeWidth(1.5f),
                PropertyFactory.circleStrokeColor(android.graphics.Color.WHITE),
            )
        )
    }
    // Fill and line layers sit under the point layers.
    style.addSource(GeoJsonSource(SRC_FEATURE_AREA, empty))
    style.addLayer(
        FillLayer("$SRC_FEATURE_AREA-layer", SRC_FEATURE_AREA).withProperties(
            PropertyFactory.fillColor(android.graphics.Color.rgb(250, 204, 21)),
            PropertyFactory.fillOpacity(0.18f),
        )
    )
    style.addSource(GeoJsonSource(SRC_FEATURE_LINE, empty))
    style.addLayer(
        LineLayer("$SRC_FEATURE_LINE-layer", SRC_FEATURE_LINE).withProperties(
            PropertyFactory.lineColor(android.graphics.Color.rgb(245, 158, 11)),
            PropertyFactory.lineWidth(2f),
        )
    )
    style.addSource(GeoJsonSource(SRC_AIRCRAFT_LINES, empty))
    style.addLayer(
        LineLayer("$SRC_AIRCRAFT_LINES-layer", SRC_AIRCRAFT_LINES).withProperties(
            PropertyFactory.lineColor(android.graphics.Color.rgb(167, 139, 250)),
            PropertyFactory.lineWidth(2.4f),
        )
    )
    // Flock cones sit below the camera dots and rotate with the camera.
    CONE_COLORS.forEach { (key, color) -> style.addImage("good-cone-$key", coneBitmap(color)) }
    style.addSource(GeoJsonSource(SRC_CONES, empty))
    style.addLayer(
        SymbolLayer("$SRC_CONES-symbol", SRC_CONES).withProperties(
            PropertyFactory.symbolPlacement(Property.SYMBOL_PLACEMENT_POINT),
            PropertyFactory.iconImage(Expression.get("cone")),
            PropertyFactory.iconRotate(Expression.get("direction")),
            PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
            PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
            PropertyFactory.iconSize(0.55f),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
            PropertyFactory.iconOpacity(0.9f),
        )
    )
    circle(SRC_FEATURE_POINT, android.graphics.Color.rgb(87, 227, 137), 6f)
    circle(SRC_HAZARDS, android.graphics.Color.rgb(255, 69, 58), 7f)
    circle(SRC_WEBCAMS, android.graphics.Color.rgb(191, 90, 242), 7f)
    circle(SRC_CAMERAS, android.graphics.Color.rgb(255, 159, 10), 6f)
    circle(SRC_CLUSTERS, android.graphics.Color.rgb(255, 214, 10), 13f)
    style.addLayer(
        SymbolLayer("$SRC_CLUSTERS-symbol", SRC_CLUSTERS).withProperties(
            PropertyFactory.textField(Expression.toString(Expression.get("count"))),
            PropertyFactory.textSize(12f),
            PropertyFactory.textColor(android.graphics.Color.BLACK),
            PropertyFactory.textFont(arrayOf("Open Sans Bold")),
            PropertyFactory.textAllowOverlap(true),
            PropertyFactory.textIgnorePlacement(true),
        )
    )
    circle(SRC_PINS, android.graphics.Color.rgb(10, 132, 255), 7f)
    circle(SRC_AIRCRAFT, android.graphics.Color.rgb(167, 139, 250), 8f)
    circle(SRC_PLACES, android.graphics.Color.rgb(50, 215, 75), 7f)
}

private fun applyLayerVisibility(style: Style, mode: String, layers: List<String>) {
    fun show(id: String, visible: Boolean) {
        style.getLayer(id)?.setProperties(PropertyFactory.visibility(if (visible) Property.VISIBLE else Property.NONE))
    }
    val community = mode == "community"
    show("$SRC_PINS-layer", community)
    show("$SRC_HAZARDS-layer", community && layers.contains("hazards"))
    show("$SRC_AIRCRAFT-layer", community && layers.contains("aircraft"))
    show("$SRC_AIRCRAFT_LINES-layer", community && layers.contains("aircraft"))
    show("$SRC_PLACES-layer", community)
    show("$SRC_FEATURE_POINT-layer", community)
    show("$SRC_FEATURE_LINE-layer", community)
    show("$SRC_FEATURE_AREA-layer", community)
    val flock = mode == "flock"
    show("$SRC_CAMERAS-layer", flock)
    show("$SRC_CONES-symbol", flock)
    show("$SRC_CLUSTERS-layer", flock)
    show("$SRC_CLUSTERS-symbol", flock)
    show("$SRC_WEBCAMS-layer", mode == "webcams")
}

private fun setSource(style: Style, id: String, features: List<Feature>) {
    val source = style.getSourceAs<GeoJsonSource>(id) ?: return
    source.setGeoJson(FeatureCollection.fromFeatures(features))
}

private fun pushMapsData(style: Style, data: MapsData) {
    fun pushIfChanged(id: String, key: Any?, build: () -> List<Feature>) {
        val signature = key.hashCode().toString()
        if (mapSourceKeys[id] == signature) return
        mapSourceKeys[id] = signature
        setSource(style, id, build())
    }
    val featuresSignature = data.features.hashCode()
    if (mapSourceKeys["features"] != featuresSignature.toString()) {
        mapSourceKeys["features"] = featuresSignature.toString()
        val featurePoints = mutableListOf<Feature>()
        val featureLines = mutableListOf<Feature>()
        val featureAreas = mutableListOf<Feature>()
        for (feature in data.features) {
            when (feature.kind) {
                "area" -> {
                    val ring = feature.rings.firstOrNull() ?: continue
                    if (ring.size < 3) continue
                    val points = ring.map { (lon, lat) -> Point.fromLngLat(lon, lat) }
                    featureAreas.add(
                        Feature.fromGeometry(Polygon.fromLngLats(listOf(points)))
                            .tag("feature", feature.id, feature.title, feature.layer)
                    )
                }
                "line" -> {
                    val ring = feature.rings.firstOrNull() ?: continue
                    if (ring.size < 2) continue
                    val points = ring.map { (lon, lat) -> Point.fromLngLat(lon, lat) }
                    featureLines.add(
                        Feature.fromGeometry(LineString.fromLngLats(points))
                            .tag("feature", feature.id, feature.title, feature.layer)
                    )
                }
                else -> featurePoints.add(
                    pointFeature(feature.lon, feature.lat, "feature", feature.id, feature.title, feature.layer)
                )
            }
        }
        setSource(style, SRC_FEATURE_POINT, featurePoints)
        setSource(style, SRC_FEATURE_LINE, featureLines)
        setSource(style, SRC_FEATURE_AREA, featureAreas)
    }
    pushIfChanged(SRC_AIRCRAFT_LINES, data.aircraftLines) {
        data.aircraftLines.mapNotNull { line ->
            if (line.points.size < 2) return@mapNotNull null
            val points = line.points.map { (lat, lon) -> Point.fromLngLat(lon, lat) }
            Feature.fromGeometry(LineString.fromLngLats(points)).tag("aircraftline", line.id, line.kind)
        }
    }
    pushIfChanged(SRC_PINS, data.pins) { data.pins.map { pointFeature(it.lon, it.lat, "pin", it.id, it.title) } }
    pushIfChanged(SRC_CAMERAS, data.cameras) { data.cameras.map { pointFeature(it.lon, it.lat, "camera", it.id, it.name) } }
    pushIfChanged(SRC_CONES, data.cameras) {
        data.cameras.map { camera ->
            Feature.fromGeometry(Point.fromLngLat(camera.lon, camera.lat)).apply {
                addStringProperty("cone", "good-cone-${coneKey(camera.brand)}")
                addNumberProperty("direction", if (camera.direction.isFinite()) camera.direction else 0.0)
                addStringProperty("id", camera.id)
            }
        }
    }
    pushIfChanged(SRC_CLUSTERS, data.clusters) {
        data.clusters.map { cluster ->
            pointFeature(cluster.lon, cluster.lat, "cluster", cluster.id, "${cluster.count} cameras").apply {
                addNumberProperty("count", cluster.count)
            }
        }
    }
    pushIfChanged(SRC_WEBCAMS, data.webcams) { data.webcams.map { pointFeature(it.lon, it.lat, "webcam", it.id, it.name) } }
    pushIfChanged(SRC_HAZARDS, data.hazards) { data.hazards.map { pointFeature(it.lon, it.lat, "hazard", it.id, it.title) } }
    pushIfChanged(SRC_AIRCRAFT, data.aircraft) { data.aircraft.map { pointFeature(it.lon, it.lat, "aircraft", it.id, it.title) } }
    pushIfChanged(SRC_PLACES, data.places) { data.places.map { pointFeature(it.lon, it.lat, "place", it.id, it.name) } }
}

private fun pickAt(map: MapLibreMap, latLng: LatLng): MapPick? {
    val screenPoint = map.projection.toScreenLocation(latLng)
    val hit = map.queryRenderedFeatures(screenPoint, *MAP_TAP_LAYERS).firstOrNull() ?: return null
    val kind = hit.getStringProperty("kind") ?: return null
    val id = hit.getStringProperty("id") ?: return null
    return MapPick(kind, id)
}

private fun boxText(bounds: org.maplibre.android.geometry.LatLngBounds): String =
    "%.2f..%.2f, %.2f..%.2f".format(Locale.US, bounds.latitudeSouth, bounds.latitudeNorth, bounds.longitudeWest, bounds.longitudeEast)

@SuppressLint("MissingPermission")
private fun mapsLastKnownLocation(context: Context): Location? {
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if (!fine && !coarse) return null
    val providers = try { manager.getProviders(true) } catch (_: Exception) { emptyList() }
    return providers.mapNotNull { provider ->
        try { manager.getLastKnownLocation(provider) } catch (_: Exception) { null }
    }.maxByOrNull { it.time }
}

private fun mapsRequestLocation(context: Context, onResult: (Location?) -> Unit) {
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    if (manager == null) {
        onResult(null)
        return
    }
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if (!fine && !coarse) {
        onResult(null)
        return
    }
    val last = mapsLastKnownLocation(context)
    if (last != null) {
        onResult(last)
        return
    }
    val providers = try { manager.getProviders(true) } catch (_: Exception) { emptyList() }
    val provider = when {
        providers.contains(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
        providers.contains(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
        else -> providers.firstOrNull()
    }
    if (provider == null) {
        onResult(null)
        return
    }
    var delivered = false
    val handler = Handler(Looper.getMainLooper())
    val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            if (delivered) return
            delivered = true
            handler.removeCallbacksAndMessages(null)
            try { manager.removeUpdates(this) } catch (_: Exception) {}
            onResult(location)
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

        override fun onProviderEnabled(provider: String) {}

        override fun onProviderDisabled(provider: String) {}
    }
    handler.postDelayed({
        if (!delivered) {
            delivered = true
            try { manager.removeUpdates(listener) } catch (_: Exception) {}
            onResult(null)
        }
    }, 8000)
    try {
        manager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
    } catch (_: Exception) {
        if (!delivered) {
            delivered = true
            handler.removeCallbacksAndMessages(null)
            onResult(null)
        }
    }
}

@Composable
fun MapsScreen(onAction: (JSONObject) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val data = MapsStore.data
    val scope = rememberCoroutineScope()
    val dataRef = rememberUpdatedState(data)
    val actionRef = rememberUpdatedState(onAction)

    val controller = remember {
        MapLibre.getInstance(context)
        MapView(context).apply { onCreate(null) }
    }
    val mapState = remember { mutableStateOf<MapLibreMap?>(null) }
    val styleState = remember { mutableStateOf<Style?>(null) }
    val basemapState = remember { mutableStateOf(MapsBasemapPrefs.load(context)) }
    val modeState = remember { mutableStateOf(data.mode.takeIf { it in listOf("community", "flock", "webcams") } ?: "community") }
    val movement = remember { booleanArrayOf(false) }

    var query by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var selection by remember { mutableStateOf<MapPick?>(null) }
    var showLayers by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var pinDraft by remember { mutableStateOf<PinDraft?>(null) }
    var layers by remember { mutableStateOf(data.layersOn) }
    var showPrint by remember { mutableStateOf(false) }
    var printLayout by remember { mutableStateOf(1) }
    var printTitle by remember { mutableStateOf("Map Print") }
    var printScale by remember { mutableStateOf("Auto fit") }
    var snapshotBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var printBusy by remember { mutableStateOf(false) }
    var printMessage by remember { mutableStateOf("") }
    var pendingPdf by remember { mutableStateOf<android.graphics.pdf.PdfDocument?>(null) }
    var lastFocusKey by remember { mutableStateOf("") }
    var lastPrintRequest by remember { mutableStateOf(0L) }
    var lastViewportKey by remember { mutableStateOf("") }

    fun centerOnLocation() {
        mapsRequestLocation(context) { location ->
            val map = mapState.value
            if (location == null || map == null) {
                Toast.makeText(context, "Location is not available yet.", Toast.LENGTH_SHORT).show()
                return@mapsRequestLocation
            }
            movement[0] = true
            map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(location.latitude, location.longitude), 12.5))
        }
    }

    val locationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            centerOnLocation()
        } else {
            Toast.makeText(context, "Location permission is needed to center the map.", Toast.LENGTH_SHORT).show()
        }
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val document = pendingPdf
        pendingPdf = null
        if (uri != null && document != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openOutputStream(uri)?.use { out -> document.writeTo(out) }
                        document.close()
                        true
                    } catch (_: Exception) {
                        false
                    }
                }
                printMessage = if (ok) "Saved the PDF." else "The PDF could not be saved there."
            }
        } else {
            document?.close()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> controller.onStart()
                Lifecycle.Event.ON_RESUME -> controller.onResume()
                Lifecycle.Event.ON_PAUSE -> controller.onPause()
                Lifecycle.Event.ON_STOP -> controller.onStop()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            controller.onStop()
            controller.onDestroy()
        }
    }

    fun send(action: JSONObject) = actionRef.value(action)

    fun emitViewport(map: MapLibreMap) {
        val bounds = map.projection.visibleRegion.latLngBounds
        val zoom = map.cameraPosition.zoom
        val key = "%.3f,%.3f,%.3f,%.3f,%.1f".format(
            Locale.US, bounds.latitudeSouth, bounds.latitudeNorth, bounds.longitudeWest, bounds.longitudeEast, zoom,
        )
        if (key == lastViewportKey) return
        lastViewportKey = key
        val box = JSONObject()
            .put("minLat", bounds.latitudeSouth)
            .put("maxLat", bounds.latitudeNorth)
            .put("minLon", bounds.longitudeWest)
            .put("maxLon", bounds.longitudeEast)
        val action = if (modeState.value == "flock") {
            JSONObject().put("type", "flockViewport").put("zoom", zoom).put("box", box)
        } else {
            JSONObject().put("type", "viewport").put("zoom", zoom)
                .put("minLat", bounds.latitudeSouth).put("maxLat", bounds.latitudeNorth)
                .put("minLon", bounds.longitudeWest).put("maxLon", bounds.longitudeEast)
        }
        send(action)
    }

    fun selectAircraft(pick: MapPick) {
        val aircraft = dataRef.value.aircraft.firstOrNull { it.id == pick.id } ?: return
        send(
            JSONObject()
                .put("type", "aircraftSelect")
                .put("hex", aircraft.hex)
                .put("flight", aircraft.flight)
                .put("lat", aircraft.lat)
                .put("lon", aircraft.lon)
        )
    }

    LaunchedEffect(Unit) {
        controller.getMapAsync { map ->
            mapState.value = map
            map.uiSettings.isAttributionEnabled = true
            map.uiSettings.isCompassEnabled = true
            val focus = dataRef.value.focus
            map.cameraPosition = CameraPosition.Builder()
                .target(if (focus != null) LatLng(focus.lat, focus.lon) else LatLng(20.0, 0.0))
                .zoom(if (focus != null) 12.0 else 1.6)
                .build()
            map.addOnMapClickListener { latLng ->
                val pick = pickAt(map, latLng)
                if (pick == null) {
                    false
                } else {
                    selection = pick
                    if (pick.kind == "aircraft") selectAircraft(pick)
                    if (pick.kind == "cluster") {
                        map.animateCamera(
                            CameraUpdateFactory.newLatLngZoom(
                                LatLng(latLng.latitude, latLng.longitude),
                                minOf(20.0, map.cameraPosition.zoom + 3.0),
                            )
                        )
                    }
                    true
                }
            }
            map.addOnMapLongClickListener { latLng ->
                pinDraft = PinDraft(lat = latLng.latitude, lon = latLng.longitude)
                showPinDialog = true
                true
            }
            map.addOnCameraMoveStartedListener { reason ->
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                    movement[0] = true
                }
            }
            map.addOnCameraIdleListener {
                if (movement[0]) {
                    movement[0] = false
                    emitViewport(map)
                }
            }
            map.setStyle(basemapState.value.style()) { style ->
                installMapsLayers(style)
                styleState.value = style
                applyLayerVisibility(style, modeState.value, layers)
                pushMapsData(style, dataRef.value)
                emitViewport(map)
            }
        }
    }

    LaunchedEffect(data) {
        val style = styleState.value ?: return@LaunchedEffect
        pushMapsData(style, data)
    }

    // Vault's Add place opens Maps with one job to do: ask for the pin title
    // at the middle of the map, the same place the Add pin chip uses.
    LaunchedEffect(data.openPin, mapState.value) {
        if (!data.openPin) return@LaunchedEffect
        val map = mapState.value ?: return@LaunchedEffect
        val center = map.cameraPosition?.target
        pinDraft = PinDraft(lat = center?.latitude ?: 0.0, lon = center?.longitude ?: 0.0)
        showPinDialog = true
    }

    LaunchedEffect(data.layersOn) {
        layers = data.layersOn
    }

    LaunchedEffect(data.mode) {
        if (data.mode in listOf("community", "flock", "webcams") && data.mode != modeState.value) {
            modeState.value = data.mode
        }
        styleState.value?.let { applyLayerVisibility(it, modeState.value, layers) }
    }

    LaunchedEffect(layers) {
        styleState.value?.let { applyLayerVisibility(it, modeState.value, layers) }
    }

    LaunchedEffect(data.focus) {
        val focus = data.focus ?: return@LaunchedEffect
        val map = mapState.value ?: return@LaunchedEffect
        val key = "${focus.lat},${focus.lon},${focus.name}"
        if (key == lastFocusKey) return@LaunchedEffect
        lastFocusKey = key
        movement[0] = true
        map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(focus.lat, focus.lon), 12.0))
    }

    LaunchedEffect(query) {
        val q = query.trim()
        if (!showSearch) return@LaunchedEffect
        delay(350)
        send(JSONObject().put("type", "search").put("q", if (q.length >= 2) q else ""))
    }

    LaunchedEffect(data.printRequest) {
        if (data.printRequest > 0 && data.printRequest != lastPrintRequest) {
            lastPrintRequest = data.printRequest
            printMessage = ""
            showPrint = true
            mapState.value?.snapshot { bitmap -> snapshotBitmap = bitmap }
        }
    }

    fun closeMaps() {
        send(JSONObject().put("type", "close"))
        onClose()
    }

    fun pickMode(next: String) {
        modeState.value = next
        styleState.value?.let { applyLayerVisibility(it, next, layers) }
        send(JSONObject().put("type", "segment").put("mode", next))
        // The web store needs a viewport before it can fetch a layer.
        if (next != "community") mapState.value?.let { emitViewport(it) }
    }

    fun openPrintSheet(
        context: Context,
        map: MapLibreMap?,
        onSnapshot: (Bitmap?) -> Unit,
        onOpen: () -> Unit,
    ) {
        printMessage = ""
        onOpen()
        if (map != null) {
            map.snapshot { bitmap -> onSnapshot(bitmap) }
        }
    }

    fun currentBox(): String {
        val map = mapState.value ?: return ""
        return boxText(map.projection.visibleRegion.latLngBounds)
    }

    fun buildDocument(): android.graphics.pdf.PdfDocument {
        val bounds = mapState.value?.projection?.visibleRegion?.latLngBounds
        val options = MapsPrint.PrintOptions(
            title = printTitle.ifBlank { "Map Print" },
            layout = printLayout,
            scaleLabel = printScale,
            basemap = basemapState.value.title,
            boxText = bounds?.let { boxText(it) } ?: "",
            attribution = basemapState.value.attribution,
        )
        return MapsPrint.build(context, snapshotBitmap, dataRef.value, options)
    }

    fun sharePdf() {
        printBusy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val document = buildDocument()
                    val file = MapsPrint.exportFile(context, document)
                    shareFile(context, file, "application/pdf", "Map Print")
                    true
                } catch (_: Exception) {
                    false
                }
            }
            printBusy = false
            if (!ok) printMessage = "The PDF could not be built."
        }
    }

    fun savePdf() {
        printBusy = true
        scope.launch {
            pendingPdf = withContext(Dispatchers.IO) {
                try {
                    buildDocument()
                } catch (_: Exception) {
                    null
                }
            }
            printBusy = false
            if (pendingPdf == null) {
                printMessage = "The PDF could not be built."
            } else {
                savePdfLauncher.launch("good-palantir-map.pdf")
            }
        }
    }

    fun closeAircraft() {
        selection = null
        send(JSONObject().put("type", "aircraftClear"))
    }

    GoodScreen(
        topBar = {
            GoodTopBar(
                title = "Maps",
                subtitle = when (modeState.value) {
                    "flock" -> "Flock cameras${if (data.cameraTotal > 0) " · ${data.cameraTotal}" else ""}"
                    "webcams" -> "Live webcams"
                    else -> "Community pins · MapLibre"
                },
                trailing = {
                    GoodBarButton("⌖", "Center on me") {
                        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        if (fine || coarse) {
                            centerOnLocation()
                        } else {
                            locationPermission.launch(
                                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                            )
                        }
                    }
                    GoodBarButton("⎙", "Print the map") {
                        openPrintSheet(context, mapState.value, { snapshotBitmap = it }) { showPrint = true }
                    }
                    GoodBarButton("▤", "Map type and layers") { showLayers = true }
                },
            )
        },
        bottomBar = {
            GoodTabBar(selectedId = "maps") { selected ->
                send(JSONObject().put("type", "go").put("path", selected.path))
            }
        },
    ) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(factory = { controller }, modifier = Modifier.fillMaxSize(), update = { })
            Column(
                modifier = Modifier.align(Alignment.TopStart).padding(12.dp).fillMaxWidth(),
            ) {
                if (showSearch) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.97f),
                        tonalElevation = 4.dp,
                        shadowElevation = 6.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            GoodSearchField(
                                value = query,
                                placeholder = "Search places",
                                onValueChange = { query = it },
                                onClear = { query = "" },
                            )
                            if (data.places.isNotEmpty()) {
                                data.places.take(6).forEach { place ->
                                    TextButton(
                                        onClick = {
                                            movement[0] = true
                                            mapState.value?.animateCamera(
                                                CameraUpdateFactory.newLatLngZoom(LatLng(place.lat, place.lon), 11.0)
                                            )
                                            selection = MapPick("place", place.id)
                                            showSearch = false
                                            query = ""
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(place.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            } else if (query.trim().length >= 2 && !data.aircraftBusy) {
                                Text(
                                    "No places match yet.",
                                    color = GoodStyle.dim,
                                    fontSize = goodSp(12.5f),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                )
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                Text(
                                    "Close",
                                    color = GoodStyle.blue,
                                    fontSize = goodSp(13f),
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clickable { showSearch = false; query = "" }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
                        tonalElevation = 3.dp,
                        shadowElevation = 5.dp,
                        onClick = { showSearch = true },
                        modifier = Modifier.widthIn(max = 230.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("⌕", color = GoodStyle.dim, fontSize = goodSp(15f), fontWeight = FontWeight.SemiBold)
                            Text("Search places", color = GoodStyle.dim, fontSize = goodSp(14f), fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
            if (data.message.isNotBlank() || data.aircraftBusy) {
                Surface(
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 74.dp).padding(horizontal = 12.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                ) {
                    Text(
                        if (data.message.isNotBlank()) data.message else "Looking up that aircraft…",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        fontSize = goodSp(12.5f),
                    )
                }
            }
            if (data.attribution.isNotBlank()) {
                Surface(
                    modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xCC101216),
                ) {
                    Text(
                        data.attribution,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        color = Color.White,
                        fontSize = goodSp(10f),
                    )
                }
            }
            if (modeState.value == "community") {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                        .size(54.dp)
                        .clickable {
                            val center = mapState.value?.cameraPosition?.target
                            pinDraft = PinDraft(lat = center?.latitude ?: 0.0, lon = center?.longitude ?: 0.0)
                            showPinDialog = true
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("+", color = MaterialTheme.colorScheme.onPrimary, fontSize = goodSp(26f), fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (modeState.value == "community" && data.aircraft.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 40.dp),
                ) {
                    Text(
                        "✈ ${data.aircraft.size} military aircraft",
                        color = GoodStyle.ink,
                        fontSize = goodSp(11.5f),
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
            val pick = selection
            if (pick != null) {
                MapSelectionSheet(
                    pick = pick,
                    data = data,
                    context = context,
                    onDismiss = {
                        if (pick.kind == "aircraft") closeAircraft() else selection = null
                    },
                    onEditPin = { pin ->
                        pinDraft = PinDraft(pin.id, pin.title, pin.summary, pin.category, pin.lat, pin.lon)
                        showPinDialog = true
                        selection = null
                    },
                    onDeletePin = { pin ->
                        send(JSONObject().put("type", "deletePin").put("id", pin.id))
                        selection = null
                    },
                    onZoom = { lat, lon, zoom ->
                        mapState.value?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lon), zoom))
                    },
                )
            }
            if (showPrint) {
                PrintPanel(
                    title = printTitle,
                    onTitle = { printTitle = it },
                    layout = printLayout,
                    onLayout = { printLayout = it },
                    scale = printScale,
                    onScale = { printScale = it },
                    boxText = currentBox(),
                    data = data,
                    bitmap = snapshotBitmap,
                    busy = printBusy,
                    message = printMessage,
                    onShare = { sharePdf() },
                    onSave = { savePdf() },
                    onRefresh = { mapState.value?.snapshot { snapshotBitmap = it } },
                    onClose = { showPrint = false; printMessage = "" },
                )
            }
        }
    }

    if (showLayers) {
        MapSheet(
            basemap = basemapState.value,
            mode = modeState.value,
            layers = layers,
            onMode = { pickMode(it); showLayers = false },
            onBasemap = { next ->
                if (next != basemapState.value) {
                    basemapState.value = next
                    MapsBasemapPrefs.save(context, next)
                    val map = mapState.value
                    if (map != null) {
                        map.setStyle(next.style()) { style ->
                            installMapsLayers(style)
                            styleState.value = style
                            applyLayerVisibility(style, modeState.value, layers)
                            pushMapsData(style, dataRef.value)
                        }
                    }
                }
            },
            onToggle = { key, on ->
                val next = MAP_LAYERS.map { it.first }.filter { candidate ->
                    if (candidate == key) on else layers.contains(candidate)
                }
                layers = next
                send(JSONObject().put("type", "layers").put("on", JSONArray(next)))
            },
            onSaveArea = {
                val map = mapState.value
                if (map != null) {
                    val bounds = map.projection.visibleRegion.latLngBounds
                    val ring = JSONArray()
                        .put(JSONArray().put(bounds.longitudeWest).put(bounds.latitudeSouth))
                        .put(JSONArray().put(bounds.longitudeEast).put(bounds.latitudeSouth))
                        .put(JSONArray().put(bounds.longitudeEast).put(bounds.latitudeNorth))
                        .put(JSONArray().put(bounds.longitudeWest).put(bounds.latitudeNorth))
                    send(JSONObject().put("type", "saveAoi").put("ring", ring))
                }
                showLayers = false
            },
            onClearAreas = {
                send(JSONObject().put("type", "clearAoi"))
                showLayers = false
            },
            onDismiss = { showLayers = false },
        )
    }

    val draft = pinDraft
    if (showPinDialog && draft != null) {
        PinDialog(
            draft = draft,
            signedIn = data.signedIn,
            onDraft = { pinDraft = it },
            onDismiss = { showPinDialog = false; pinDraft = null },
            onSave = { final ->
                if (final.editingId != null) {
                    send(
                        JSONObject().put("type", "updatePin")
                            .put("id", final.editingId)
                            .put("title", final.title.trim())
                            .put("summary", final.summary.trim())
                            .put("category", final.category.trim())
                            .put("lat", final.lat)
                            .put("lon", final.lon)
                    )
                } else {
                    send(
                        JSONObject().put("type", "addPin")
                            .put("title", final.title.trim())
                            .put("summary", final.summary.trim())
                            .put("category", final.category.trim())
                            .put("lat", final.lat)
                            .put("lon", final.lon)
                    )
                }
                showPinDialog = false
                pinDraft = null
            },
        )
    }
}

@Composable
private fun BoxScope.MapSelectionSheet(
    pick: MapPick,
    data: MapsData,
    context: Context,
    onDismiss: () -> Unit,
    onEditPin: (MapPin) -> Unit,
    onDeletePin: (MapPin) -> Unit,
    onZoom: (Double, Double, Double) -> Unit,
) {
    Surface(
        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(10.dp),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 4.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when (pick.kind) {
                        "pin" -> "Community pin"
                        "camera" -> "ALPR camera"
                        "cluster" -> "ALPR cluster"
                        "webcam" -> "Live webcam"
                        "hazard" -> "Earthquake"
                        "feature" -> "Map record"
                        "aircraft" -> "Military aircraft"
                        "place" -> "Place"
                        else -> "Map"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = goodSp(16f),
                    modifier = Modifier.weight(1f),
                )
                GoodBarButton("×", "Close") { onDismiss() }
            }
            when (pick.kind) {
                "pin" -> data.pins.firstOrNull { it.id == pick.id }?.let { pin ->
                    Text(pin.title, fontWeight = FontWeight.SemiBold, fontSize = goodSp(15f))
                    if (pin.summary.isNotBlank()) Text(pin.summary, fontSize = goodSp(13f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    DetailLine("Category", pin.category.ifBlank { "—" })
                    if (pin.ownerName.isNotBlank()) DetailLine("Added by", pin.ownerName)
                    DetailLine("Place", "%.4f, %.4f".format(Locale.US, pin.lat, pin.lon))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoodSecondaryButton("Zoom here", Modifier.weight(1f)) { onZoom(pin.lat, pin.lon, 13.0) }
                        if (pin.url.isNotBlank()) {
                            GoodSecondaryButton("Open link", Modifier.weight(1f)) { openExternal(context, pin.url) }
                        }
                    }
                    if (pin.mine) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GoodPrimaryButton("Edit pin", Modifier.weight(1f)) { onEditPin(pin) }
                            GoodSecondaryButton("Delete", Modifier.weight(1f)) { onDeletePin(pin) }
                        }
                    }
                }
                "camera" -> data.cameras.firstOrNull { it.id == pick.id }?.let { camera ->
                    Text(camera.name, fontWeight = FontWeight.SemiBold, fontSize = goodSp(15f))
                    DetailLine("Brand", camera.brand.ifBlank { "—" })
                    DetailLine("Operator", camera.operator.ifBlank { "—" })
                    DetailLine("Direction", camera.directionCardinal.ifBlank { if (camera.direction.isFinite()) "%.0f°".format(Locale.US, camera.direction) else "—" })
                    DetailLine("Mount", camera.mountType.ifBlank { "—" })
                    DetailLine("Zone", camera.surveillanceZone.ifBlank { "—" })
                    DetailLine("Place", "%.4f, %.4f".format(Locale.US, camera.lat, camera.lon))
                    if (camera.image.isNotBlank()) {
                        RemoteBitmap(
                            url = camera.image,
                            contentDescription = camera.name,
                            modifier = Modifier.fillMaxWidth().height(180.dp).background(Color.Black, RoundedCornerShape(12.dp)),
                            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoodSecondaryButton("Zoom here", Modifier.weight(1f)) { onZoom(camera.lat, camera.lon, 14.0) }
                        if (camera.url.isNotBlank() || camera.stream.isNotBlank()) {
                            GoodSecondaryButton("Open camera", Modifier.weight(1f)) { openExternal(context, camera.url.ifBlank { camera.stream }) }
                        }
                    }
                }
                "cluster" -> data.clusters.firstOrNull { it.id == pick.id }?.let { cluster ->
                    Text("${cluster.count} ALPR cameras", fontWeight = FontWeight.SemiBold, fontSize = goodSp(15f))
                    DetailLine("Brands", cluster.brands.joinToString(", ").ifBlank { "—" })
                    DetailLine("Operators", cluster.operators.joinToString(", ").ifBlank { "—" })
                    DetailLine("Place", "%.4f, %.4f".format(Locale.US, cluster.lat, cluster.lon))
                    GoodPrimaryButton("Zoom in", Modifier.fillMaxWidth()) { onZoom(cluster.lat, cluster.lon, 14.0) }
                }
                "webcam" -> data.webcams.firstOrNull { it.id == pick.id }?.let { webcam ->
                    Text(webcam.name, fontWeight = FontWeight.SemiBold, fontSize = goodSp(15f))
                    DetailLine("Place", listOf(webcam.city, webcam.region).filter { it.isNotBlank() }.joinToString(", ").ifBlank { "—" })
                    DetailLine("Source", webcam.source.ifBlank { "—" })
                    if (webcam.image.isNotBlank()) {
                        RemoteBitmap(
                            url = webcam.image,
                            contentDescription = webcam.name,
                            modifier = Modifier.fillMaxWidth().height(200.dp).background(Color.Black, RoundedCornerShape(12.dp)),
                            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                            placeholder = "Loading the webcam frame…",
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoodSecondaryButton("Zoom here", Modifier.weight(1f)) { onZoom(webcam.lat, webcam.lon, 14.0) }
                        if (webcam.url.isNotBlank()) {
                            GoodPrimaryButton("Open stream", Modifier.weight(1f)) { openExternal(context, webcam.url) }
                        }
                    }
                    GoodSecondaryButton("Watch in picture-in-picture", Modifier.fillMaxWidth()) {
                        GoodPip.enter(context.findActivity(), 16, 9)
                    }
                }
                "hazard" -> data.hazards.firstOrNull { it.id == pick.id }?.let { hazard ->
                    Text(hazard.title, fontWeight = FontWeight.SemiBold, fontSize = goodSp(15f))
                    DetailLine("Magnitude", "M%.1f".format(Locale.US, hazard.magnitude))
                    DetailLine("Source", hazard.source)
                    if (hazard.detail.isNotBlank()) Text(hazard.detail, fontSize = goodSp(13f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    DetailLine("Place", "%.4f, %.4f".format(Locale.US, hazard.lat, hazard.lon))
                    hazard.meta.forEach { DetailLine(it.label, it.value) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoodSecondaryButton("Zoom here", Modifier.weight(1f)) { onZoom(hazard.lat, hazard.lon, 10.0) }
                        if (hazard.link.isNotBlank()) {
                            GoodSecondaryButton("USGS event", Modifier.weight(1f)) { openExternal(context, hazard.link) }
                        }
                    }
                }
                "feature" -> data.features.firstOrNull { it.id == pick.id }?.let { feature ->
                    Text(feature.title, fontWeight = FontWeight.SemiBold, fontSize = goodSp(15f))
                    if (feature.detail.isNotBlank()) Text(feature.detail, fontSize = goodSp(13f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    DetailLine("Layer", feature.layer.ifBlank { "—" })
                    if (feature.source.isNotBlank()) DetailLine("Source", feature.source)
                    if (feature.place.isNotBlank()) DetailLine("Place", feature.place)
                    if (feature.timeMs > 0) DetailLine("Time", javaDate(feature.timeMs))
                    feature.meta.forEach { DetailLine(it.label, it.value) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoodSecondaryButton("Zoom here", Modifier.weight(1f)) { onZoom(feature.lat, feature.lon, 12.0) }
                        if (feature.url.isNotBlank()) {
                            GoodSecondaryButton("Open link", Modifier.weight(1f)) { openExternal(context, feature.url) }
                        }
                    }
                }
                "aircraft" -> data.aircraft.firstOrNull { it.id == pick.id }?.let { aircraft ->
                    Text(aircraft.title, fontWeight = FontWeight.SemiBold, fontSize = goodSp(15f))
                    if (aircraft.flight.isNotBlank()) DetailLine("Flight", aircraft.flight)
                    if (aircraft.hex.isNotBlank()) DetailLine("Hex", aircraft.hex)
                    if (aircraft.emergency) DetailLine("Emergency", "Squawking emergency")
                    DetailLine("Position", "%.4f, %.4f".format(Locale.US, aircraft.lat, aircraft.lon))
                    aircraft.fields.forEach { DetailLine(it.label, it.value) }
                    if (data.aircraftPhotoBusy || data.aircraftTrackBusy) {
                        Text("Loading photo and track…", fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    data.aircraftPhoto?.let { photo ->
                        RemoteBitmap(
                            url = photo.src,
                            contentDescription = aircraft.title,
                            modifier = Modifier.fillMaxWidth().height(170.dp).background(Color.Black, RoundedCornerShape(12.dp)),
                            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                        )
                        if (photo.credit.isNotBlank()) Text("Photo: ${photo.credit}", fontSize = goodSp(11f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (photo.link.isNotBlank()) GoodSecondaryButton("Photo page", Modifier.fillMaxWidth()) { openExternal(context, photo.link) }
                    }
                    if (data.aircraftMessage.isNotBlank()) {
                        Text(data.aircraftMessage, fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoodSecondaryButton("Zoom here", Modifier.weight(1f)) { onZoom(aircraft.lat, aircraft.lon, 10.0) }
                        if (aircraft.link.isNotBlank()) {
                            GoodSecondaryButton("Open link", Modifier.weight(1f)) { openExternal(context, aircraft.link) }
                        }
                    }
                }
                "place" -> data.places.firstOrNull { it.id == pick.id }?.let { place ->
                    Text(place.name, fontWeight = FontWeight.SemiBold, fontSize = goodSp(15f))
                    DetailLine("Place", "%.4f, %.4f".format(Locale.US, place.lat, place.lon))
                    GoodPrimaryButton("Zoom here", Modifier.fillMaxWidth()) { onZoom(place.lat, place.lon, 12.0) }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Column {
        Text(label, fontSize = goodSp(11f), color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
        Text(value, fontSize = goodSp(13.5f))
    }
}

@Composable
private fun MapSheet(
    basemap: MapsBasemap,
    mode: String,
    layers: List<String>,
    onMode: (String) -> Unit,
    onBasemap: (MapsBasemap) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onSaveArea: () -> Unit,
    onClearAreas: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0x99000000))
                    .clickable(onClick = onDismiss),
            )
            Surface(
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 5.dp,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 640.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Map",
                            fontWeight = FontWeight.Bold,
                            fontSize = goodSp(19f),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "Done",
                            color = GoodStyle.blue,
                            fontSize = goodSp(15f),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clickable(onClick = onDismiss)
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                        )
                    }
                    Text("Map mode", fontSize = goodSp(12f), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    MAP_MODES.forEach { (id, label) ->
                        val on = mode == id
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth().clickable { onMode(id) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    when (id) {
                                        "flock" -> "▣"
                                        "webcams" -> "◉"
                                        else -> "◎"
                                    },
                                    color = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                                    fontSize = goodSp(18f),
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        label,
                                        fontSize = goodSp(15f),
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        when (id) {
                                            "flock" -> "ALPR camera locations and their cones"
                                            "webcams" -> "Live webcam pictures from the view"
                                            else -> "Community pins, hazards and OSINT layers"
                                        },
                                        fontSize = goodSp(12f),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (on) Text("✓", color = MaterialTheme.colorScheme.primary, fontSize = goodSp(16f), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Text("Base map", fontSize = goodSp(12f), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        MapsBasemap.values().toList().chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                pair.forEach { option ->
                                    val on = basemap == option
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                        border = androidx.compose.foundation.BorderStroke(
                                            1.dp,
                                            if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        ),
                                        modifier = Modifier.weight(1f).clickable { onBasemap(option) },
                                    ) {
                                        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                            Text(
                                                option.title,
                                                fontSize = goodSp(14f),
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                option.attribution,
                                                fontSize = goodSp(11f),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    Text("Layers", fontSize = goodSp(12f), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        MAP_LAYERS.forEach { (key, label) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggle(key, !layers.contains(key)) }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(label, fontSize = goodSp(15f), fontWeight = FontWeight.Medium)
                                    Text(
                                        when (key) {
                                            "aoi" -> "Areas you saved on this phone"
                                            "hazards" -> "Recent earthquakes from USGS"
                                            "conflicts" -> "ACLED events and GDELT reports"
                                            "frontline" -> "The Ukraine frontline"
                                            "aircraft" -> "Live military aircraft"
                                            "x" -> "X posts that carry a place"
                                            "news" -> "News reports that carry a place"
                                            else -> ""
                                        },
                                        fontSize = goodSp(12f),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(checked = layers.contains(key), onCheckedChange = { onToggle(key, it) })
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        GoodSecondaryButton("Save this view as an area", Modifier.weight(1f)) { onSaveArea() }
                        GoodSecondaryButton("Clear areas", Modifier) { onClearAreas() }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun PinDialog(
    draft: PinDraft,
    signedIn: Boolean,
    onDraft: (PinDraft) -> Unit,
    onDismiss: () -> Unit,
    onSave: (PinDraft) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (draft.editingId != null) "Edit pin" else "Add a pin") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!signedIn) {
                    Text("Sign in from Settings to add a pin.", fontSize = goodSp(12.5f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedTextField(
                    value = draft.title,
                    onValueChange = { onDraft(draft.copy(title = it)) },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = draft.summary,
                    onValueChange = { onDraft(draft.copy(summary = it)) },
                    label = { Text("Notes") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = draft.category,
                    onValueChange = { onDraft(draft.copy(category = it)) },
                    label = { Text("Category") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Place: %.4f, %.4f".format(Locale.US, draft.lat, draft.lon),
                    fontSize = goodSp(12f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(draft) },
                enabled = signedIn && draft.title.trim().isNotEmpty(),
            ) { Text("Save pin") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun BoxScope.PrintPanel(
    title: String,
    onTitle: (String) -> Unit,
    layout: Int,
    onLayout: (Int) -> Unit,
    scale: String,
    onScale: (String) -> Unit,
    boxText: String,
    data: MapsData,
    bitmap: Bitmap?,
    busy: Boolean,
    message: String,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onRefresh: () -> Unit,
    onClose: () -> Unit,
) {
    Surface(
        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = 560.dp),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 5.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Print", fontWeight = FontWeight.Bold, fontSize = goodSp(18f), modifier = Modifier.weight(1f))
                GoodBarButton("×", "Close Print") { onClose() }
            }
            OutlinedTextField(
                value = title,
                onValueChange = onTitle,
                label = { Text("Sheet title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text("Pages", fontWeight = FontWeight.SemiBold, fontSize = goodSp(13f))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = layout == 0, onClick = { onLayout(0) }, label = { Text("One page") })
                FilterChip(selected = layout == 1, onClick = { onLayout(1) }, label = { Text("Map + records") })
            }
            Text("Scale", fontWeight = FontWeight.SemiBold, fontSize = goodSp(13f))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("Auto fit", "1:24k", "1:50k", "1:100k", "1:250k").forEach { option ->
                    FilterChip(selected = scale == option, onClick = { onScale(option) }, label = { Text(option, fontSize = goodSp(12.5f)) })
                }
            }
            if (boxText.isNotBlank()) {
                Text("Area: $boxText", fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (bitmap != null) {
                RemotePrintPreview(bitmap)
            } else {
                Text(
                    "The map snapshot is taken when the sheet opens. Refresh after moving the map.",
                    fontSize = goodSp(12f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                "The PDF holds ${MapsPrint.visibleLines(data).size} visible records, the map snapshot and its attribution.",
                fontSize = goodSp(12.5f),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (message.isNotBlank()) Text(message, fontSize = goodSp(12.5f), color = MaterialTheme.colorScheme.error)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GoodSecondaryButton("Refresh view", Modifier.weight(1f), enabled = !busy) { onRefresh() }
                GoodSecondaryButton("Save PDF", Modifier.weight(1f), enabled = !busy) { onSave() }
            }
            GoodPrimaryButton("Share or print the PDF", Modifier.fillMaxWidth(), enabled = !busy) { onShare() }
        }
    }
}

@Composable
private fun RemotePrintPreview(bitmap: Bitmap) {
    androidx.compose.foundation.Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = "Map snapshot for print",
        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
        modifier = Modifier.fillMaxWidth().height(150.dp).background(Color.Black, RoundedCornerShape(12.dp)),
    )
}

private fun javaDate(ms: Long): String =
    java.text.SimpleDateFormat("MMM d, HH:mm", Locale.US).format(java.util.Date(ms))
