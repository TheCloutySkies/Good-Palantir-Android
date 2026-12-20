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
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

private const val BATMAN_NODES = "batman-nodes"
private const val BATMAN_EDGES = "batman-edges"

private fun batmanNodeId(node: JSONObject): String = node.str("id")

private fun batmanLatLon(node: JSONObject): Pair<Double, Double>? {
    val lat = node.numOrNull("lat") ?: return null
    val lon = node.numOrNull("lon") ?: return null
    if (lat < -90 || lat > 90 || lon < -180 || lon > 180) return null
    return lat to lon
}

private fun installBatmanLayers(style: Style) {
    val empty = FeatureCollection.fromFeatures(emptyList())
    style.addSource(GeoJsonSource(BATMAN_EDGES, empty))
    style.addLayer(
        LineLayer("$BATMAN_EDGES-layer", BATMAN_EDGES).withProperties(
            PropertyFactory.lineColor(android.graphics.Color.rgb(147, 197, 253)),
            PropertyFactory.lineWidth(2f),
        )
    )
    style.addSource(GeoJsonSource(BATMAN_NODES, empty))
    style.addLayer(
        CircleLayer("$BATMAN_NODES-layer", BATMAN_NODES).withProperties(
            PropertyFactory.circleColor(android.graphics.Color.rgb(96, 165, 250)),
            PropertyFactory.circleRadius(8f),
            PropertyFactory.circleStrokeWidth(2f),
            PropertyFactory.circleStrokeColor(android.graphics.Color.WHITE),
        )
    )
}

private fun pushBatmanData(style: Style, nodes: List<JSONObject>, edges: List<JSONObject>) {
    val located = nodes.mapNotNull { node ->
        val (lat, lon) = batmanLatLon(node) ?: return@mapNotNull null
        Triple(node, lat, lon)
    }
    val byId = located.associateBy { batmanNodeId(it.first) }
    val nodeFeatures = located.map { (node, lat, lon) ->
        Feature.fromGeometry(Point.fromLngLat(lon, lat)).apply {
            addStringProperty("kind", "node")
            addStringProperty("id", batmanNodeId(node))
            addStringProperty("title", node.str("title"))
        }
    }
    val edgeFeatures = edges.mapNotNull { edge ->
        val from = byId[edge.str("from")] ?: return@mapNotNull null
        val to = byId[edge.str("to")] ?: return@mapNotNull null
        val line = LineString.fromLngLats(listOf(Point.fromLngLat(from.third, from.second), Point.fromLngLat(to.third, to.second)))
        Feature.fromGeometry(line).apply {
            addStringProperty("kind", "edge")
            addStringProperty("id", edge.str("id"))
        }
    }
    style.getSourceAs<GeoJsonSource>(BATMAN_NODES)?.setGeoJson(FeatureCollection.fromFeatures(nodeFeatures))
    style.getSourceAs<GeoJsonSource>(BATMAN_EDGES)?.setGeoJson(FeatureCollection.fromFeatures(edgeFeatures))
}

/** MapLibre case map: located nodes and the links between them, read-only. */
@Composable
fun BatmanCaseMap(
    nodes: List<JSONObject>,
    edges: List<JSONObject>,
    onNode: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val nodesRef = rememberUpdatedState(nodes)
    val edgesRef = rememberUpdatedState(edges)
    val onNodeRef = rememberUpdatedState(onNode)
    val controller = remember {
        MapLibre.getInstance(context)
        MapView(context).apply { onCreate(null) }
    }
    val styleState = remember { mutableStateOf<Style?>(null) }
    val mapState = remember { mutableStateOf<MapLibreMap?>(null) }
    val fitted = remember { booleanArrayOf(false) }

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
            map.cameraPosition = CameraPosition.Builder().target(LatLng(20.0, 0.0)).zoom(1.4).build()
            map.uiSettings.isAttributionEnabled = true
            map.addOnMapClickListener { latLng ->
                val point = map.projection.toScreenLocation(latLng)
                val hit = map.queryRenderedFeatures(point, "$BATMAN_NODES-layer").firstOrNull()
                val id = hit?.getStringProperty("id")
                if (!id.isNullOrBlank()) {
                    onNodeRef.value(id)
                    true
                } else {
                    false
                }
            }
            map.setStyle(MapsBasemap.DarkGray.style()) { style ->
                installBatmanLayers(style)
                styleState.value = style
                pushBatmanData(style, nodesRef.value, edgesRef.value)
            }
        }
    }

    LaunchedEffect(nodes, edges) {
        val style = styleState.value ?: return@LaunchedEffect
        pushBatmanData(style, nodes, edges)
        val map = mapState.value
        if (!fitted[0]) {
            val points = nodes.mapNotNull { batmanLatLon(it) }
            if (points.isNotEmpty()) {
                fitted[0] = true
                val north = points.maxOf { it.first }
                val south = points.minOf { it.first }
                val east = points.maxOf { it.second }
                val west = points.minOf { it.second }
                val target = if (north - south < 0.001 && east - west < 0.001) 11.0 else 1.0
                map?.let { readyMap ->
                    if (north - south < 0.001 && east - west < 0.001) {
                        readyMap.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(south, west), target))
                    } else {
                        readyMap.animateCamera(
                            CameraUpdateFactory.newLatLngBounds(
                                LatLngBounds.from(north, east, south, west),
                                80,
                            )
                        )
                    }
                }
            }
        }
    }

    AndroidView(factory = { controller }, modifier = modifier.fillMaxSize(), update = { })
}
