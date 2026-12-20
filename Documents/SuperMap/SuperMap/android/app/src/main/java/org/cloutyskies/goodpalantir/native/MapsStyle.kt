package org.cloutyskies.goodpalantir.native

import android.content.Context
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.sources.RasterSource
import org.maplibre.android.style.sources.TileSet

/**
 * Keyless raster basemaps shared with the web and iPhone maps.
 *
 * The tile URLs come from `BASEMAPS` in `src/constants.js`: Esri Canvas Dark
 * Gray, OpenStreetMap, Esri World Imagery with boundaries and places, and the
 * Esri World Topo Map. No API key is needed for any of them.
 */
enum class MapsBasemap(val key: String, val title: String) {
    DarkGray("dark", "Dark Gray"),
    Osm("osm", "OpenStreetMap"),
    Hybrid("hybrid", "Hybrid"),
    Topo("topo", "Topo");

    private val baseTiles: String
        get() = when (this) {
            DarkGray -> "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/{z}/{y}/{x}"
            Osm -> "https://tile.openstreetmap.org/{z}/{x}/{y}.png"
            Hybrid -> "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"
            Topo -> "https://server.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map/MapServer/tile/{z}/{y}/{x}"
        }

    private val labelTiles: String?
        get() = when (this) {
            DarkGray -> "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Reference/MapServer/tile/{z}/{y}/{x}"
            Hybrid -> "https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/{z}/{y}/{x}"
            else -> null
        }

    val attribution: String
        get() = when (this) {
            DarkGray -> "Esri, OpenStreetMap contributors"
            Osm -> "© OpenStreetMap contributors"
            Hybrid -> "Esri, Maxar, Earthstar Geographics"
            Topo -> "Esri"
        }

    /** A style with the keyless raster basemap, plus labels where they apply. */
    fun style(): Style.Builder {
        val builder = Style.Builder()
        val baseSet = TileSet("basemap-base", baseTiles).apply { attribution = this@MapsBasemap.attribution }
        builder.withSource(RasterSource("basemap-base", baseSet, 256))
        builder.withLayer(RasterLayer("basemap-base-layer", "basemap-base"))
        val labels = labelTiles
        if (labels != null) {
            val labelSet = TileSet("basemap-labels", labels).apply { attribution = this@MapsBasemap.attribution }
            builder.withSource(RasterSource("basemap-labels", labelSet, 256))
            builder.withLayer(RasterLayer("basemap-labels-layer", "basemap-labels"))
        }
        return builder
    }

    companion object {
        fun fromKey(key: String?): MapsBasemap =
            values().firstOrNull { it.key == key } ?: DarkGray
    }
}

object MapsBasemapPrefs {
    private const val STORE = "goodpalantir.maps"
    private const val KEY = "basemap.v1"

    fun load(context: Context): MapsBasemap {
        val raw = context.applicationContext
            .getSharedPreferences(STORE, Context.MODE_PRIVATE)
            .getString(KEY, null)
        return MapsBasemap.fromKey(raw)
    }

    fun save(context: Context, basemap: MapsBasemap) {
        context.applicationContext
            .getSharedPreferences(STORE, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, basemap.key)
            .apply()
    }
}
