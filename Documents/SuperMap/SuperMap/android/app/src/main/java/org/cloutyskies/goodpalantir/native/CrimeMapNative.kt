package org.cloutyskies.goodpalantir.native

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon
import java.util.Locale

private const val CRIME_POLYGONS = "crime-polygons"
private const val CRIME_STATES = "crime-states"
private const val CRIME_METROS = "crime-metros"
private const val CRIME_PERSONS = "crime-persons"

private val STATE_CENTROIDS: Map<String, Pair<Double, Double>> = mapOf(
    "AL" to (32.8 to -86.8), "AK" to (64.0 to -152.0), "AZ" to (34.3 to -111.7), "AR" to (34.9 to -92.4),
    "CA" to (37.2 to -119.5), "CO" to (39.0 to -105.5), "CT" to (41.6 to -72.7), "DE" to (39.0 to -75.5),
    "DC" to (38.9 to -77.0), "FL" to (28.6 to -82.4), "GA" to (32.7 to -83.4), "HI" to (20.8 to -156.3),
    "ID" to (44.4 to -114.6), "IL" to (40.0 to -89.2), "IN" to (39.9 to -86.3), "IA" to (42.1 to -93.5),
    "KS" to (38.5 to -98.4), "KY" to (37.5 to -85.3), "LA" to (31.1 to -92.0), "ME" to (45.4 to -69.0),
    "MD" to (39.0 to -76.8), "MA" to (42.3 to -71.8), "MI" to (44.3 to -85.4), "MN" to (46.3 to -94.3),
    "MS" to (32.7 to -89.7), "MO" to (38.4 to -92.5), "MT" to (47.0 to -109.6), "NE" to (41.5 to -99.8),
    "NV" to (39.3 to -116.6), "NH" to (43.7 to -71.6), "NJ" to (40.2 to -74.7), "NM" to (34.4 to -106.1),
    "NY" to (42.9 to -75.5), "NC" to (35.6 to -79.4), "ND" to (47.5 to -100.5), "OH" to (40.3 to -82.8),
    "OK" to (35.6 to -97.5), "OR" to (43.9 to -120.6), "PA" to (40.9 to -77.8), "RI" to (41.7 to -71.6),
    "SC" to (33.9 to -80.9), "SD" to (44.4 to -100.2), "TN" to (35.9 to -86.4), "TX" to (31.5 to -99.3),
    "UT" to (39.3 to -111.7), "VT" to (44.1 to -72.7), "VA" to (37.5 to -78.9), "WA" to (47.4 to -120.5),
    "WV" to (38.6 to -80.6), "WI" to (44.6 to -90.0), "WY" to (43.0 to -107.6),
)

private fun metricValue(row: JSONObject, key: String, metric: Int): Double = when (metric) {
    1 -> jsonDouble(row, key) ?: jsonDouble(row, "homicideRate") ?: 0.0
    2 -> jsonDouble(row, key) ?: jsonDouble(row, "propertyRate") ?: 0.0
    else -> jsonDouble(row, key) ?: jsonDouble(row, "violentRate") ?: 0.0
}

private fun crimeRate(row: JSONObject, metric: Int): Double = when (metric) {
    1 -> jsonDouble(row, "homicideRate") ?: 0.0
    2 -> jsonDouble(row, "propertyRate") ?: 0.0
    else -> jsonDouble(row, "violentRate") ?: 0.0
}

private fun crimeFillColor(): Expression = Expression.interpolate(
    Expression.linear(),
    Expression.get("t"),
    Expression.stop(0f, Expression.color(android.graphics.Color.rgb(38, 115, 217))),
    Expression.stop(0.5f, Expression.color(android.graphics.Color.rgb(242, 162, 42))),
    Expression.stop(1f, Expression.color(android.graphics.Color.rgb(242, 26, 26))),
)

private fun installCrimeRateLayers(style: Style) {
    val empty = FeatureCollection.fromFeatures(emptyList())
    style.addSource(GeoJsonSource(CRIME_POLYGONS, empty))
    style.addLayer(
        FillLayer("$CRIME_POLYGONS-fill", CRIME_POLYGONS).withProperties(
            PropertyFactory.fillColor(crimeFillColor()),
            PropertyFactory.fillOpacity(0.72f),
        )
    )
    style.addLayer(
        LineLayer("$CRIME_POLYGONS-line", CRIME_POLYGONS).withProperties(
            PropertyFactory.lineColor(android.graphics.Color.WHITE),
            PropertyFactory.lineOpacity(0.45f),
            PropertyFactory.lineWidth(0.8f),
        )
    )
    style.addSource(GeoJsonSource(CRIME_STATES, empty))
    style.addLayer(
        CircleLayer("$CRIME_STATES-layer", CRIME_STATES).withProperties(
            PropertyFactory.circleColor(crimeFillColor()),
            PropertyFactory.circleRadius(13f),
            PropertyFactory.circleStrokeWidth(1.4f),
            PropertyFactory.circleStrokeColor(android.graphics.Color.WHITE),
        )
    )
    style.addLayer(
        SymbolLayer("$CRIME_STATES-text", CRIME_STATES).withProperties(
            PropertyFactory.symbolPlacement(Property.SYMBOL_PLACEMENT_POINT),
            PropertyFactory.textField(Expression.get("abbr")),
            PropertyFactory.textSize(9f),
            PropertyFactory.textColor(android.graphics.Color.WHITE),
            PropertyFactory.textFont(arrayOf("Open Sans Bold")),
            PropertyFactory.textAllowOverlap(true),
            PropertyFactory.textIgnorePlacement(true),
        )
    )
}

private fun pushCrimeRateData(style: Style, polygons: List<JSONObject>, states: List<JSONObject>, metric: Int) {
    val maxValue = maxOf(
        1.0,
        polygons.maxOfOrNull { metricValue(it, "", metric) } ?: 0.0,
        states.maxOfOrNull { crimeRate(it, metric) } ?: 0.0,
    )
    val polyFeatures = mutableListOf<Feature>()
    for (row in polygons) {
        val rings = jsonArray(row, "rings") ?: continue
        val ringList = (0 until rings.length()).mapNotNull { ringIndex ->
            val ring = rings.optJSONArray(ringIndex) ?: return@mapNotNull null
            val points = (0 until ring.length()).mapNotNull { index ->
                val pair = ring.optJSONArray(index) ?: return@mapNotNull null
                val lon = pair.optDouble(0, Double.NaN)
                val lat = pair.optDouble(1, Double.NaN)
                if (lon.isNaN() || lat.isNaN()) null else Point.fromLngLat(lon, lat)
            }
            if (points.size >= 3) points else null
        }
        if (ringList.isEmpty()) continue
        val value = metricValue(row, "", metric)
        val feature = Feature.fromGeometry(Polygon.fromLngLats(ringList))
        feature.addStringProperty("abbr", jsonText(row, "abbr"))
        feature.addNumberProperty("value", value)
        feature.addNumberProperty("t", (value / maxValue).coerceIn(0.0, 1.0))
        polyFeatures.add(feature)
    }
    val stateFeatures = states.mapNotNull { row ->
        val abbr = jsonText(row, "abbr")
        val point = STATE_CENTROIDS[abbr] ?: return@mapNotNull null
        val value = crimeRate(row, metric)
        Feature.fromGeometry(Point.fromLngLat(point.second, point.first)).apply {
            addStringProperty("abbr", abbr)
            addNumberProperty("value", value)
            addNumberProperty("t", (value / maxValue).coerceIn(0.0, 1.0))
        }
    }
    style.getSourceAs<GeoJsonSource>(CRIME_POLYGONS)?.setGeoJson(FeatureCollection.fromFeatures(polyFeatures))
    style.getSourceAs<GeoJsonSource>(CRIME_STATES)?.setGeoJson(FeatureCollection.fromFeatures(stateFeatures))
}

/**
 * Crime rate map: state shapes coloured by the chosen rate, with a tappable
 * abbreviation bubble over each state. Tapping a shape or bubble selects it.
 */
@Composable
fun CrimeRateMap(
    polygons: List<JSONObject>,
    states: List<JSONObject>,
    metric: Int,
    onState: (JSONObject) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val polygonsRef = rememberUpdatedState(polygons)
    val statesRef = rememberUpdatedState(states)
    val onStateRef = rememberUpdatedState(onState)
    val controller = remember {
        MapLibre.getInstance(context)
        MapView(context).apply { onCreate(null) }
    }
    val styleState = remember { mutableStateOf<Style?>(null) }
    val mapState = remember { mutableStateOf<MapLibreMap?>(null) }
    var lastKey by remember { mutableStateOf("") }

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

    LaunchedEffect(Unit) {
        controller.getMapAsync { map ->
            mapState.value = map
            map.cameraPosition = CameraPosition.Builder()
                .target(LatLng(39.5, -98.35))
                .zoom(3.1)
                .build()
            map.uiSettings.isAttributionEnabled = true
            map.addOnMapClickListener { latLng ->
                val point = map.projection.toScreenLocation(latLng)
                val hit = map.queryRenderedFeatures(
                    point,
                    "$CRIME_STATES-text", "$CRIME_STATES-layer", "$CRIME_POLYGONS-fill",
                ).firstOrNull() ?: return@addOnMapClickListener false
                val abbr = hit.getStringProperty("abbr").orEmpty()
                val state = statesRef.value.firstOrNull { jsonText(it, "abbr") == abbr }
                if (state != null) {
                    onStateRef.value(state)
                    true
                } else {
                    false
                }
            }
            map.setStyle(MapsBasemap.DarkGray.style()) { style ->
                installCrimeRateLayers(style)
                styleState.value = style
                val key = "${polygonsRef.value.hashCode()}|${statesRef.value.hashCode()}|$metric"
                lastKey = key
                pushCrimeRateData(style, polygonsRef.value, statesRef.value, metric)
            }
        }
    }

    LaunchedEffect(polygons, states, metric) {
        val style = styleState.value ?: return@LaunchedEffect
        val key = "${polygons.hashCode()}|${states.hashCode()}|$metric"
        if (key == lastKey) return@LaunchedEffect
        lastKey = key
        pushCrimeRateData(style, polygons, states, metric)
    }

    AndroidView(factory = { controller }, modifier = modifier.fillMaxSize(), update = { })
}

private fun installOffenderLayers(style: Style) {
    val empty = FeatureCollection.fromFeatures(emptyList())
    style.addSource(GeoJsonSource(CRIME_PERSONS, empty))
    style.addLayer(
        CircleLayer("$CRIME_PERSONS-layer", CRIME_PERSONS).withProperties(
            PropertyFactory.circleColor(android.graphics.Color.rgb(10, 132, 255)),
            PropertyFactory.circleRadius(5.5f),
            PropertyFactory.circleStrokeWidth(1.4f),
            PropertyFactory.circleStrokeColor(android.graphics.Color.WHITE),
        )
    )
    style.addSource(GeoJsonSource(CRIME_METROS, empty))
    style.addLayer(
        CircleLayer("$CRIME_METROS-layer", CRIME_METROS).withProperties(
            PropertyFactory.circleColor(android.graphics.Color.rgb(255, 159, 10)),
            PropertyFactory.circleRadius(12f),
            PropertyFactory.circleOpacity(0.88f),
            PropertyFactory.circleStrokeWidth(1.4f),
            PropertyFactory.circleStrokeColor(android.graphics.Color.WHITE),
        )
    )
    style.addLayer(
        SymbolLayer("$CRIME_METROS-text", CRIME_METROS).withProperties(
            PropertyFactory.symbolPlacement(Property.SYMBOL_PLACEMENT_POINT),
            PropertyFactory.textField(Expression.toString(Expression.get("count"))),
            PropertyFactory.textSize(9f),
            PropertyFactory.textColor(android.graphics.Color.WHITE),
            PropertyFactory.textFont(arrayOf("Open Sans Bold")),
            PropertyFactory.textAllowOverlap(true),
            PropertyFactory.textIgnorePlacement(true),
        )
    )
}

private fun pushOffenderData(style: Style, metros: List<JSONObject>, persons: List<JSONObject>) {
    val metrosFeatures = metros.mapNotNull { row ->
        val lat = jsonDouble(row, "lat") ?: return@mapNotNull null
        val lon = jsonDouble(row, "lon") ?: return@mapNotNull null
        if (lat == 0.0 && lon == 0.0) return@mapNotNull null
        Feature.fromGeometry(Point.fromLngLat(lon, lat)).apply {
            addStringProperty("metro", jsonText(row, "metro"))
            addNumberProperty("count", jsonDouble(row, "count") ?: 0.0)
        }
    }
    val personFeatures = persons.mapNotNull { row ->
        val lat = jsonDouble(row, "lat") ?: return@mapNotNull null
        val lon = jsonDouble(row, "lon") ?: return@mapNotNull null
        if (!lat.isFinite() || !lon.isFinite() || (lat == 0.0 && lon == 0.0)) return@mapNotNull null
        Feature.fromGeometry(Point.fromLngLat(lon, lat)).apply {
            addStringProperty("name", jsonText(row, "name"))
            addStringProperty("city", jsonText(row, "city"))
            addStringProperty("state", jsonText(row, "state"))
        }
    }
    style.getSourceAs<GeoJsonSource>(CRIME_METROS)?.setGeoJson(FeatureCollection.fromFeatures(metrosFeatures))
    style.getSourceAs<GeoJsonSource>(CRIME_PERSONS)?.setGeoJson(FeatureCollection.fromFeatures(personFeatures))
}

/** Offenders map: metro record counts and the located people from the search. */
@Composable
fun CrimeOffendersMap(
    metros: List<JSONObject>,
    persons: List<JSONObject>,
    onMetro: (JSONObject) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val metrosRef = rememberUpdatedState(metros)
    val personsRef = rememberUpdatedState(persons)
    val onMetroRef = rememberUpdatedState(onMetro)
    val controller = remember {
        MapLibre.getInstance(context)
        MapView(context).apply { onCreate(null) }
    }
    val styleState = remember { mutableStateOf<Style?>(null) }
    var lastKey by remember { mutableStateOf("") }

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

    LaunchedEffect(Unit) {
        controller.getMapAsync { map ->
            map.cameraPosition = CameraPosition.Builder()
                .target(LatLng(39.5, -98.35))
                .zoom(3.1)
                .build()
            map.uiSettings.isAttributionEnabled = true
            map.addOnMapClickListener { latLng ->
                val point = map.projection.toScreenLocation(latLng)
                val hit = map.queryRenderedFeatures(point, "$CRIME_METROS-text", "$CRIME_METROS-layer").firstOrNull()
                    ?: return@addOnMapClickListener false
                val metroName = hit.getStringProperty("metro").orEmpty()
                val metro = metrosRef.value.firstOrNull { jsonText(it, "metro") == metroName }
                if (metro != null) {
                    onMetroRef.value(metro)
                    true
                } else {
                    false
                }
            }
            map.setStyle(MapsBasemap.DarkGray.style()) { style ->
                installOffenderLayers(style)
                styleState.value = style
                lastKey = "${metrosRef.value.hashCode()}|${personsRef.value.hashCode()}"
                pushOffenderData(style, metrosRef.value, personsRef.value)
            }
        }
    }

    LaunchedEffect(metros, persons) {
        val style = styleState.value ?: return@LaunchedEffect
        val key = "${metros.hashCode()}|${persons.hashCode()}"
        if (key == lastKey) return@LaunchedEffect
        lastKey = key
        pushOffenderData(style, metros, persons)
    }

    AndroidView(factory = { controller }, modifier = modifier.fillMaxSize(), update = { })
}

/** Kept for older callers: the small state map used by the Crimes list. */
@Composable
fun CrimeMapView(polygons: List<JSONObject>, metros: List<JSONObject>, modifier: Modifier = Modifier) {
    CrimeRateMap(polygons = polygons, states = emptyList(), metric = 0, onState = {}, modifier = modifier)
}

/** The text form of a state rate used by the map legend. */
fun crimeRateLabel(value: Double): String = "%.1f".format(Locale.US, value)
