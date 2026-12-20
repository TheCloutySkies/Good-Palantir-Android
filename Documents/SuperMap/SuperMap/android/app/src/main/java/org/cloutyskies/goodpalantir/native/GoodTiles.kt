package org.cloutyskies.goodpalantir.native

import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Opens MainActivity from a Quick Settings tile on a route. */
private fun openFromTile(service: TileService, path: String, mode: String = "") {
    val uri = "goodpalantir://open?path=" + Uri.encode(path) + if (mode.isNotBlank()) "&mode=" + Uri.encode(mode) else ""
    val intent = Intent(service, Class.forName("org.cloutyskies.goodpalantir.MainActivity")).apply {
        action = Intent.ACTION_VIEW
        data = Uri.parse(uri)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    try {
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            android.app.PendingIntent.getActivity(
                service,
                path.hashCode(),
                intent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
            ).let { pending -> service.startActivityAndCollapse(pending) }
        } else {
            @Suppress("DEPRECATION")
            service.startActivityAndCollapse(intent)
        }
    } catch (_: Exception) {
        // The tile was tapped while the app was not allowed to launch.
    }
}

private fun styleTile(context: android.content.Context, tile: Tile?, label: String, subtitle: String, active: Boolean) {
    if (tile == null) return
    tile.label = label
    tile.subtitle = subtitle
    tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
    try {
        tile.icon = Icon.createWithResource(context, org.cloutyskies.goodpalantir.R.drawable.ic_good_notification)
    } catch (_: Exception) {
        // Keep the system's tile icon when ours cannot be loaded.
    }
    tile.updateTile()
}

/** Quick Settings tile: the current threat level, tapping opens the Threat Summary. */
class ThreatTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        val threat = WidgetCache.threat(applicationContext)
        val level = threat.level.ifBlank { "Threat" }
        val subtitle = if (threat.seconds != null) "Clock ${threat.seconds}s" else "Threat Summary"
        styleTile(applicationContext, qsTile, "Threat Summary", subtitle, threat.level.isNotBlank())
    }

    override fun onClick() {
        super.onClick()
        openFromTile(this, "/dashboard")
    }
}

/** Quick Settings tile: opens ThielBot straight from the shade. */
class ThielBotTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        styleTile(applicationContext, qsTile, "ThielBot", "Ask ThielBot", true)
    }

    override fun onClick() {
        super.onClick()
        openFromTile(this, "/thielbot")
    }
}

/** Quick Settings tile: opens Maps on the Flock camera layer. */
class FlockTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        styleTile(applicationContext, qsTile, "Flock Cameras", "ALPR map", true)
    }

    override fun onClick() {
        super.onClick()
        openFromTile(this, "/maps", mode = "flock")
    }
}
