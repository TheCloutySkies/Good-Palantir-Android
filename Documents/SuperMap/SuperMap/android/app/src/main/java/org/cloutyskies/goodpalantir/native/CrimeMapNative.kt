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
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon
import java.util.Locale

private const val CRIME_POLYGONS = "crime-polygons"
private const val CRIME_METROS = "crime-metros"

private fun installCrimeLayers(style: Style) {
    val empty = FeatureCollection.fromFeatures(emptyList())
    style.addSource(GeoJsonSource(CRIME_POLYGONS, empty))
    style.addLayer(
        FillLayer("$CRIME_POLYGONS-fill", CRIME_POLYGONS).withProperties(
            PropertyFactory.fillColor(android.graphics.Color.rgb(255, 159, 10)),
            PropertyFactory.fillOpacity(0.24f),
        )
    )
    style.addLayer(
        LineLayer("$CRIME_POLYGONS-line", CRIME_POLYGONS).withProperties(
            PropertyFactory.lineColor(android.graphics.Color.rgb(255, 214, 10)),
            PropertyFactory.lineWidth(1.2f),
        )
    )
    style.addSource(GeoJsonSource(CRIME_METROS, empty))
    style.addLayer(
        CircleLayer("$CRIME_METROS-layer", CRIME_METROS).withProperties(
            PropertyFactory.circleColor(android.graphics.Color.rgb(255, 69, 58)),
            PropertyFactory.circleRadius(5f),
            PropertyFactory.circleStrokeWidth(1.5f),
            PropertyFactory.circleStrokeColor(android.graphics.Color.WHITE),
        )
    )
}

private fun pushCrimeData(style: Style, polygons: List<JSONObject>, metros: List<JSONObject>) {
    val polyFeatures = mutableListOf<Feature>()
    for (row in polygons) {
        val rings = jsonArray(row, "rings")
        val ringList = if (rings == null) emptyList() else (0 until rings.length()).mapNotNull { ringIndex ->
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
        val feature = Feature.fromGeometry(Polygon.fromLngLats(ringList))
        feature.addStringProperty("abbr", jsonText(row, "abbr"))
        feature.addNumberProperty("violentRate", jsonDouble(row, "violentRate") ?: 0.0)
        polyFeatures.add(feature)
    }
    val metroFeatures = metros.mapNotNull { row ->
        val lat = jsonDouble(row, "lat") ?: return@mapNotNull null
        val lon = jsonDouble(row, "lon") ?: return@mapNotNull null
        if (lat == 0.0 && lon == 0.0) return@mapNotNull null
        Feature.fromGeometry(Point.fromLngLat(lon, lat)).apply {
            addStringProperty("metro", jsonText(row, "metro"))
            addNumberProperty("count", jsonNumber(row, "count"))
        }
    }
    style.getSourceAs<GeoJsonSource>(CRIME_POLYGONS)?.setGeoJson(FeatureCollection.fromFeatures(polyFeatures))
    style.getSourceAs<GeoJsonSource>(CRIME_METROS)?.setGeoJson(FeatureCollection.fromFeatures(metroFeatures))
}

private fun jsonNumber(row: JSONObject, key: String): Number = jsonDouble(row, key) ?: 0

/** MapLibre crime map: state shapes and metro markers from the Crime bootstrap payload. */
@Composable
fun CrimeMapView(polygons: List<JSONObject>, metros: List<JSONObject>, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val polygonsRef = rememberUpdatedState(polygons)
    val metrosRef = rememberUpdatedState(metros)
    val controller = remember {
        MapLibre.getInstance(context)
        MapView(context).apply { onCreate(null) }
    }
    val styleState = remember { mutableStateOf<Style?>(null) }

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
                .target(LatLng(39.5, -98.0))
                .zoom(3.1)
                .build()
            map.uiSettings.isAttributionEnabled = true
            map.setStyle(MapsBasemap.DarkGray.style()) { style ->
                installCrimeLayers(style)
                styleState.value = style
                pushCrimeData(style, polygonsRef.value, metrosRef.value)
            }
        }
    }

    LaunchedEffect(polygons, metros) {
        val style = styleState.value ?: return@LaunchedEffect
        pushCrimeData(style, polygons, metros)
    }

    AndroidView(factory = { controller }, modifier = modifier.fillMaxSize(), update = { })
}

/** The text form of a state rate used by the map legend. */
fun crimeRateLabel(value: Double): String = "%.1f".format(Locale.US, value)
