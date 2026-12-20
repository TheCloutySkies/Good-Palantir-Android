package org.cloutyskies.goodpalantir.native

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapsDataTest {

    private fun samplePayload(): JSONObject = JSONObject()
        .put(
            "pins",
            JSONArray().put(
                JSONObject().put("id", "pin-1").put("title", "Lookout").put("lat", 51.5).put("lon", -0.12).put("mine", true)
            )
        )
        .put(
            "cameras",
            JSONArray().put(JSONObject().put("id", "cam-1").put("brand", "Flock").put("lat", 40.7).put("lon", -74.0))
        )
        .put(
            "clusters",
            JSONArray().put(
                JSONObject().put("id", "cluster-1").put("lat", 40.71).put("lon", -74.01).put("count", 7)
                    .put("brands", JSONArray().put("Flock"))
            )
        )
        .put("cameraTotal", 32)
        .put(
            "webcams",
            JSONArray().put(
                JSONObject().put("id", "web-1").put("name", "Crossroads").put("lat", 48.85).put("lon", 2.35)
            )
        )
        .put(
            "hazards",
            JSONArray().put(
                JSONObject().put("id", "quake-1").put("title", "M5.1 - South of Fiji").put("magnitude", 5.1)
                    .put("lat", -18.2).put("lon", 178.5)
            )
        )
        .put(
            "features",
            JSONArray()
                .put(
                    JSONObject().put("id", "area-1").put("kind", "area").put("title", "Saved area").put("layer", "aoi")
                        .put(
                            "rings",
                            JSONArray().put(
                                JSONArray()
                                    .put(JSONArray().put(-1.0).put(51.0))
                                    .put(JSONArray().put(1.0).put(51.0))
                                    .put(JSONArray().put(1.0).put(52.0))
                                    .put(JSONArray().put(-1.0).put(51.0))
                            )
                        )
                )
                .put(
                    JSONObject().put("id", "line-1").put("kind", "line").put("title", "Front line").put("layer", "frontline")
                        .put("rings", JSONArray().put(JSONArray().put(JSONArray().put(36.0).put(47.0)).put(JSONArray().put(38.0).put(48.0))))
                )
                .put(JSONObject().put("id", "bad").put("kind", "unknown"))
        )
        .put(
            "aircraft",
            JSONArray().put(
                JSONObject().put("id", "ac-1").put("hex", "ae1234").put("title", "KC-135").put("lat", 35.0).put("lon", 33.0)
                    .put("heading", 120.0).put("emergency", true)
                    .put("fields", JSONArray().put(JSONArray().put("Callsign").put("RCH123")))
            )
        )
        .put("layersOn", JSONArray().put("aoi").put("conflicts"))
        .put("mode", "flock")
        .put("signedIn", true)
        .put("message", "Loading map layers…")
        .put("printRequest", 1700000000000L)
        .put("focus", JSONObject().put("lat", 51.5).put("lon", -0.12).put("title", "London"))

    @Test
    fun parsesTheMapsPayloadLikeTheIphoneStore() {
        val data = parseMapsData(samplePayload())
        assertEquals(1, data.pins.size)
        assertTrue(data.pins[0].mine)
        assertEquals("pin-1", data.pins[0].id)

        assertEquals(1, data.cameras.size)
        assertEquals("Flock", data.cameras[0].name)
        assertEquals(7, data.clusters[0].count)
        assertEquals(listOf("Flock"), data.clusters[0].brands)
        assertEquals(32, data.cameraTotal)

        assertEquals(1, data.webcams.size)
        assertEquals("Crossroads", data.webcams[0].name)
        assertEquals(5.1, data.hazards[0].magnitude, 0.0001)
        assertEquals("USGS", data.hazards[0].source)

        assertEquals(2, data.features.size)
        assertEquals("area", data.features[0].kind)
        assertEquals(4, data.features[0].rings[0].size)
        assertEquals("line", data.features[1].kind)
        assertEquals(2, data.features[1].rings[0].size)

        assertEquals(1, data.aircraft.size)
        assertEquals("ae1234", data.aircraft[0].hex)
        assertTrue(data.aircraft[0].emergency)
        assertEquals("RCH123", data.aircraft[0].fields[0].value)
        assertEquals(120.0, data.aircraft[0].heading ?: 0.0, 0.0001)

        assertEquals(listOf("aoi", "conflicts"), data.layersOn)
        assertEquals("flock", data.mode)
        assertTrue(data.signedIn)
        assertEquals(1700000000000L, data.printRequest)
        assertEquals("London", data.focus?.name)
    }

    @Test
    fun skipsRecordsThatCannotBeDrawn() {
        val raw = JSONObject()
            .put("pins", JSONArray().put(JSONObject().put("id", "no-place").put("title", "Broken")))
            .put("features", JSONArray().put(JSONObject().put("id", "x").put("kind", "unknown")))
            .put("aircraftPhoto", JSONObject().put("src", ""))
        val data = parseMapsData(raw)
        assertTrue(data.pins.isEmpty())
        assertTrue(data.features.isEmpty())
        assertNull(data.aircraftPhoto)
    }

    @Test
    fun emptyPayloadIsTheEmptyMap() {
        val data = parseMapsData(null)
        assertTrue(data.pins.isEmpty())
        assertEquals("community", data.mode)
        assertFalse(data.signedIn)
    }

    @Test
    fun webcamAndAircraftPatchesOnlyTouchTheirOwnFields() {
        val base = parseMapsData(samplePayload())
        val withWebcams = applyMapsWebcams(
            base,
            JSONObject()
                .put("webcams", JSONArray().put(JSONObject().put("id", "web-2").put("name", "Bridge").put("lat", 1.0).put("lon", 2.0)))
                .put("message", "No live webcams in this view.")
        )
        assertEquals("Bridge", withWebcams.webcams.single().name)
        assertEquals("No live webcams in this view.", withWebcams.message)
        assertEquals(1, withWebcams.pins.size)

        val withAircraft = applyMapsAircraft(
            base,
            JSONObject()
                .put("aircraftBusy", false)
                .put("aircraftPhotoBusy", false)
                .put("aircraftPhoto", JSONObject().put("src", "https://example.test/photo.jpg").put("credit", "Planespotters"))
                .put(
                    "aircraftLines",
                    JSONArray().put(
                        JSONObject().put("id", "traveled-1").put("kind", "traveled")
                            .put("points", JSONArray().put(JSONArray().put(35.0).put(33.0)).put(JSONArray().put(35.5).put(33.5)))
                    )
                )
                .put("aircraftMessage", "")
        )
        assertNotNull(withAircraft.aircraftPhoto)
        assertEquals("Planespotters", withAircraft.aircraftPhoto?.credit)
        assertEquals(1, withAircraft.aircraftLines.size)
        assertEquals(2, withAircraft.aircraftLines[0].points.size)
        assertEquals("KC-135", withAircraft.aircraft[0].title)
    }
}
