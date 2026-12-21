package org.cloutyskies.goodpalantir.native

import org.json.JSONObject

/**
 * Snapshot of the native Maps screen, parsed from the same payload the
 * iPhone wrapper receives from `MobileMapsNative.jsx`.
 */
data class MapMetaRow(val label: String, val value: String)

data class MapPin(
    val id: String,
    val title: String,
    val summary: String,
    val category: String,
    val icon: String,
    val ownerName: String,
    val url: String,
    val lat: Double,
    val lon: Double,
    val mine: Boolean,
)

data class MapCamera(
    val id: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    val direction: Double,
    val image: String,
    val stream: String,
    val url: String,
    val source: String,
    val brand: String,
    val operator: String,
    val directionCardinal: String,
    val mountType: String,
    val surveillanceZone: String,
    val osmId: String,
    val osmType: String,
)

data class MapCluster(
    val id: String,
    val lat: Double,
    val lon: Double,
    val count: Int,
    val brands: List<String>,
    val operators: List<String>,
)

data class MapWebcam(
    val id: String,
    val name: String,
    val city: String,
    val region: String,
    val image: String,
    val url: String,
    val stream: String,
    val source: String,
    val lat: Double,
    val lon: Double,
)

data class MapHazard(
    val id: String,
    val title: String,
    val magnitude: Double,
    val timeMs: Long,
    val lat: Double,
    val lon: Double,
    val detail: String,
    val source: String,
    val link: String,
    val meta: List<MapMetaRow>,
)

data class MapPlace(
    val id: String,
    val name: String,
    val lat: Double,
    val lon: Double,
)

data class MapFeature(
    val id: String,
    val layer: String,
    val title: String,
    val url: String,
    val kind: String,
    val lat: Double,
    val lon: Double,
    val rings: List<List<Pair<Double, Double>>>,
    val detail: String,
    val source: String,
    val place: String,
    val timeMs: Long,
    val meta: List<MapMetaRow>,
)

data class MapAircraftField(val label: String, val value: String)

data class MapAircraft(
    val id: String,
    val hex: String,
    val flight: String,
    val title: String,
    val family: String,
    val emergency: Boolean,
    val heading: Double?,
    val lat: Double,
    val lon: Double,
    val fields: List<MapAircraftField>,
    val link: String,
)

data class MapAircraftPhoto(val src: String, val link: String, val credit: String)

data class MapAircraftLine(val id: String, val kind: String, val points: List<Pair<Double, Double>>)

data class MapsData(
    val pins: List<MapPin> = emptyList(),
    val cameras: List<MapCamera> = emptyList(),
    val clusters: List<MapCluster> = emptyList(),
    val clustered: Boolean = false,
    val cameraTotal: Int = 0,
    val attribution: String = "",
    val printRequest: Long = 0L,
    val openPin: Boolean = false,
    val webcams: List<MapWebcam> = emptyList(),
    val hazards: List<MapHazard> = emptyList(),
    val places: List<MapPlace> = emptyList(),
    val features: List<MapFeature> = emptyList(),
    val aircraft: List<MapAircraft> = emptyList(),
    val aircraftPhoto: MapAircraftPhoto? = null,
    val aircraftLines: List<MapAircraftLine> = emptyList(),
    val aircraftBusy: Boolean = false,
    val aircraftPhotoBusy: Boolean = false,
    val aircraftTrackBusy: Boolean = false,
    val aircraftMessage: String = "",
    val layersOn: List<String> = emptyList(),
    val mode: String = "community",
    val hazardsOn: Boolean = false,
    val signedIn: Boolean = false,
    val message: String = "",
    val focus: MapPlace? = null,
)

fun parseMetaRows(raw: Any?): List<MapMetaRow> {
    val array = raw as? org.json.JSONArray ?: return emptyList()
    return array.objects().mapNotNull { row ->
        val label = jsonText(row, "label")
        val value = jsonText(row, "value")
        if (label.isBlank() || value.isBlank()) null else MapMetaRow(label, value)
    }
}

private fun numberOrNull(value: Any?): Double? = when (value) {
    is Number -> value.toDouble()
    is String -> value.toDoubleOrNull()
    else -> null
}

private fun parseWebcamRows(raw: Any?): List<MapWebcam> {
    val array = raw as? org.json.JSONArray ?: return emptyList()
    return array.objects().mapNotNull { row ->
        val lat = jsonDouble(row, "lat") ?: return@mapNotNull null
        val lon = jsonDouble(row, "lon") ?: return@mapNotNull null
        MapWebcam(
            id = jsonText(row, "id"),
            name = jsonText(row, "name").ifBlank { "Webcam" },
            city = jsonText(row, "city"),
            region = jsonText(row, "region"),
            image = jsonText(row, "image"),
            url = jsonText(row, "url"),
            stream = jsonText(row, "stream"),
            source = jsonText(row, "source"),
            lat = lat,
            lon = lon,
        )
    }
}

private fun parseAircraftLines(raw: Any?): List<MapAircraftLine> {
    val array = raw as? org.json.JSONArray ?: return emptyList()
    return array.objects().mapNotNull { row ->
        val pointsArray = jsonArray(row, "points") ?: return@mapNotNull null
        val points = (0 until pointsArray.length()).mapNotNull { index ->
            val pair = pointsArray.optJSONArray(index) ?: return@mapNotNull null
            val lat = numberOrNull(pair.opt(0)) ?: return@mapNotNull null
            val lon = numberOrNull(pair.opt(1)) ?: return@mapNotNull null
            lat to lon
        }
        if (points.size < 2) null else MapAircraftLine(jsonText(row, "id"), jsonText(row, "kind"), points)
    }
}

private fun stringList(raw: Any?): List<String> {
    val array = raw as? org.json.JSONArray ?: return emptyList()
    return (0 until array.length()).map { array.opt(it)?.toString().orEmpty() }.filter { it.isNotBlank() }
}

fun parseMapsData(raw: JSONObject?): MapsData {
    if (raw == null) return MapsData()
    val features = jsonArray(raw, "features")?.objects()?.mapNotNull { row ->
        val id = jsonText(row, "id")
        val kind = jsonText(row, "kind")
        if (id.isBlank() || kind !in listOf("point", "line", "area")) return@mapNotNull null
        val ringsArray = jsonArray(row, "rings")
        val rings: List<List<Pair<Double, Double>>> = if (ringsArray == null) emptyList() else (0 until ringsArray.length()).mapNotNull { ringIndex ->
            val ring = ringsArray.optJSONArray(ringIndex) ?: return@mapNotNull null
            val points = (0 until ring.length()).mapNotNull { index ->
                val pair = ring.optJSONArray(index) ?: return@mapNotNull null
                val lon = numberOrNull(pair.opt(0)) ?: return@mapNotNull null
                val lat = numberOrNull(pair.opt(1)) ?: return@mapNotNull null
                lon to lat
            }
            if (points.size >= 2) points else null
        }
        MapFeature(
            id = id,
            layer = jsonText(row, "layer"),
            title = jsonText(row, "title").ifBlank { "Record" },
            url = jsonText(row, "url"),
            kind = kind,
            lat = jsonDouble(row, "lat") ?: 0.0,
            lon = jsonDouble(row, "lon") ?: 0.0,
            rings = rings,
            detail = jsonText(row, "detail"),
            source = jsonText(row, "source"),
            place = jsonText(row, "place"),
            timeMs = jsonLong(row, "timeMs"),
            meta = parseMetaRows(row.opt("meta")),
        )
    } ?: emptyList()
    val pins = jsonArray(raw, "pins")?.objects()?.mapNotNull { row ->
        val lat = jsonDouble(row, "lat") ?: return@mapNotNull null
        val lon = jsonDouble(row, "lon") ?: return@mapNotNull null
        MapPin(
            id = jsonText(row, "id"),
            title = jsonText(row, "title").ifBlank { "Community pin" },
            summary = jsonText(row, "summary"),
            category = jsonText(row, "category"),
            icon = jsonText(row, "icon").ifBlank { "📍" },
            ownerName = jsonText(row, "ownerName"),
            url = jsonText(row, "url"),
            lat = lat,
            lon = lon,
            mine = jsonBool(row, "mine"),
        )
    } ?: emptyList()
    val clusters = jsonArray(raw, "clusters")?.objects()?.mapNotNull { row ->
        val lat = jsonDouble(row, "lat") ?: return@mapNotNull null
        val lon = jsonDouble(row, "lon") ?: return@mapNotNull null
        MapCluster(
            id = jsonText(row, "id").ifBlank { "cluster-$lat-$lon" },
            lat = lat,
            lon = lon,
            count = jsonInt(row, "count"),
            brands = stringList(row.opt("brands")),
            operators = stringList(row.opt("operators")),
        )
    } ?: emptyList()
    val cameras = jsonArray(raw, "cameras")?.objects()?.mapNotNull { row ->
        val lat = jsonDouble(row, "lat") ?: return@mapNotNull null
        val lon = jsonDouble(row, "lon") ?: return@mapNotNull null
        val brand = jsonText(row, "brand")
        val operator = jsonText(row, "operator")
        MapCamera(
            id = jsonText(row, "id"),
            name = jsonText(row, "name").ifBlank {
                brand.ifBlank { operator.ifBlank { "ALPR camera" } }
            },
            lat = lat,
            lon = lon,
            direction = jsonDouble(row, "direction") ?: Double.NaN,
            image = jsonText(row, "image"),
            stream = jsonText(row, "stream"),
            url = jsonText(row, "url"),
            source = jsonText(row, "source"),
            brand = brand,
            operator = operator,
            directionCardinal = jsonText(row, "directionCardinal"),
            mountType = jsonText(row, "mountType"),
            surveillanceZone = jsonText(row, "surveillanceZone"),
            osmId = jsonText(row, "osmId"),
            osmType = jsonText(row, "osmType"),
        )
    } ?: emptyList()
    val hazards = jsonArray(raw, "hazards")?.objects()?.mapNotNull { row ->
        val lat = jsonDouble(row, "lat") ?: return@mapNotNull null
        val lon = jsonDouble(row, "lon") ?: return@mapNotNull null
        MapHazard(
            id = jsonText(row, "id"),
            title = jsonText(row, "title").ifBlank { "Earthquake" },
            magnitude = jsonDouble(row, "magnitude") ?: 0.0,
            timeMs = jsonLong(row, "timeMs"),
            lat = lat,
            lon = lon,
            detail = jsonText(row, "detail"),
            source = jsonText(row, "source").ifBlank { "USGS" },
            link = jsonText(row, "link"),
            meta = parseMetaRows(row.opt("meta")),
        )
    } ?: emptyList()
    val places = jsonArray(raw, "places")?.objects()?.mapNotNull { row ->
        val lat = jsonDouble(row, "lat") ?: return@mapNotNull null
        val lon = jsonDouble(row, "lon") ?: return@mapNotNull null
        val name = jsonText(row, "name")
        MapPlace(jsonText(row, "id").ifBlank { name }, name, lat, lon)
    } ?: emptyList()
    val aircraft = jsonArray(raw, "aircraft")?.objects()?.mapNotNull { row ->
        val lat = jsonDouble(row, "lat") ?: return@mapNotNull null
        val lon = jsonDouble(row, "lon") ?: return@mapNotNull null
        val hex = jsonText(row, "hex")
        val fields = jsonArray(row, "fields")?.let { array ->
            (0 until array.length()).mapNotNull { index ->
                val pair = array.optJSONArray(index) ?: return@mapNotNull null
                val label = pair.opt(0)?.toString().orEmpty()
                val value = pair.opt(1)?.toString().orEmpty()
                if (label.isBlank() || value.isBlank()) null else MapAircraftField(label, value)
            }
        } ?: emptyList()
        val heading = jsonDouble(row, "heading")
        MapAircraft(
            id = jsonText(row, "id").ifBlank { hex.ifBlank { "mil-$lat-$lon" } },
            hex = hex,
            flight = jsonText(row, "flight"),
            title = jsonText(row, "title").ifBlank { hex.ifBlank { "Military aircraft" } },
            family = jsonText(row, "family"),
            emergency = jsonBool(row, "emergency"),
            heading = heading?.takeIf { it.isFinite() },
            lat = lat,
            lon = lon,
            fields = fields,
            link = jsonText(row, "link"),
        )
    } ?: emptyList()
    val photo = jsonObject(raw, "aircraftPhoto")?.let { row ->
        val src = jsonText(row, "src")
        if (src.isBlank()) null else MapAircraftPhoto(src, jsonText(row, "link"), jsonText(row, "credit"))
    }
    val focus = jsonObject(raw, "focus")?.let { row ->
        val lat = jsonDouble(row, "lat") ?: return@let null
        val lon = jsonDouble(row, "lon") ?: return@let null
        MapPlace("focus", jsonText(row, "title"), lat, lon)
    }
    return MapsData(
        pins = pins,
        cameras = cameras,
        clusters = clusters,
        clustered = jsonBool(raw, "clustered"),
        cameraTotal = jsonInt(raw, "cameraTotal"),
        attribution = jsonText(raw, "attribution"),
        printRequest = jsonLong(raw, "printRequest"),
        openPin = jsonBool(raw, "openPin"),
        webcams = parseWebcamRows(raw.opt("webcams")),
        hazards = hazards,
        places = places,
        features = features,
        aircraft = aircraft,
        aircraftPhoto = photo,
        aircraftLines = parseAircraftLines(raw.opt("aircraftLines")),
        aircraftBusy = jsonBool(raw, "aircraftBusy"),
        aircraftPhotoBusy = jsonBool(raw, "aircraftPhotoBusy"),
        aircraftTrackBusy = jsonBool(raw, "aircraftTrackBusy"),
        aircraftMessage = jsonText(raw, "aircraftMessage"),
        layersOn = stringList(raw.opt("layersOn")),
        mode = jsonText(raw, "mode").ifBlank { "community" },
        hazardsOn = jsonBool(raw, "hazardsOn"),
        signedIn = jsonBool(raw, "signedIn"),
        message = jsonText(raw, "message"),
        focus = focus,
    )
}

/** Lightweight webcam viewport update, matching the iPhone store's applyWebcams. */
fun applyMapsWebcams(data: MapsData, raw: JSONObject): MapsData {
    var next = data
    if (raw.has("webcams")) next = next.copy(webcams = parseWebcamRows(raw.opt("webcams")))
    if (raw.has("message")) next = next.copy(message = jsonText(raw, "message"))
    return next
}

/** Lightweight aircraft detail update, matching the iPhone store's applyAircraft. */
fun applyMapsAircraft(data: MapsData, raw: JSONObject): MapsData {
    var next = data
    if (raw.has("aircraftBusy")) next = next.copy(aircraftBusy = jsonBool(raw, "aircraftBusy"))
    if (raw.has("aircraftPhotoBusy")) next = next.copy(aircraftPhotoBusy = jsonBool(raw, "aircraftPhotoBusy"))
    if (raw.has("aircraftTrackBusy")) next = next.copy(aircraftTrackBusy = jsonBool(raw, "aircraftTrackBusy"))
    if (raw.has("aircraftPhoto")) {
        val photo = jsonObject(raw, "aircraftPhoto")?.let { row ->
            val src = jsonText(row, "src")
            if (src.isBlank()) null else MapAircraftPhoto(src, jsonText(row, "link"), jsonText(row, "credit"))
        }
        next = next.copy(aircraftPhoto = photo)
    }
    if (raw.has("aircraftLines")) next = next.copy(aircraftLines = parseAircraftLines(raw.opt("aircraftLines")))
    if (raw.has("aircraftMessage")) next = next.copy(aircraftMessage = jsonText(raw, "aircraftMessage"))
    return next
}
