package org.cloutyskies.goodpalantir.native

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Phone backups for the native side: the layout, look and offline areas in one
 * JSON file written through the Storage Access Framework, plus a copy shared
 * with the share sheet.
 */
object GoodBackup {
    fun buildJson(context: Context): String {
        GoodPrefs.init(context)
        OfflineStore.init(context)
        return JSONObject()
            .put("app", "good-palantir-android")
            .put("version", 1)
            .put("exportedAt", System.currentTimeMillis())
            .put("layout", GoodPrefs.exportLayout())
            .put("offline", OfflineStore.backupJson(context))
            .toString(2)
    }

    fun applyJson(context: Context, text: String): Boolean {
        val root = try {
            JSONObject(text)
        } catch (_: Exception) {
            return false
        }
        GoodPrefs.init(context)
        OfflineStore.init(context)
        root.optJSONObject("layout")?.let { GoodPrefs.applyLayout(it) }
        root.optJSONObject("offline")?.let { OfflineStore.applyBackup(context, it) }
        try {
            GoodPhoneEvents.send("layoutAction", JSONObject().put("layout", GoodPrefs.exportLayout()))
        } catch (_: Exception) {
            // The shell will pick the layout up with the next event.
        }
        return true
    }
}

/** Settings card: SAF export and import of the phone backup, with share. */
@Composable
fun GoodBackupCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf("") }

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val json = GoodBackup.buildJson(context)
                    context.contentResolver.openOutputStream(uri)?.use { out -> out.write(json.toByteArray(Charsets.UTF_8)) }
                    true
                } catch (_: Exception) {
                    false
                }
            }
            message = if (ok) "Backup saved." else "The backup could not be saved there."
        }
    }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }?.toString(Charsets.UTF_8) ?: return@withContext false
                    GoodBackup.applyJson(context, text)
                } catch (_: Exception) {
                    false
                }
            }
            message = if (ok) "Backup restored." else "That file is not a Good Palantir backup."
        }
    }

    Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Phone backup", fontWeight = FontWeight.SemiBold, fontSize = goodSp(15f))
            Text(
                "Saves the look, layout, bottom tabs, dashboard cards and offline areas to a JSON file. Your account, cases and vault stay in the cloud.",
                fontSize = goodSp(12.5f),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GoodPrimaryButton("Export backup", Modifier.weight(1f)) {
                    val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                    saveLauncher.launch("good-palantir-backup-$stamp.json")
                }
                GoodSecondaryButton("Import backup", Modifier.weight(1f)) {
                    openLauncher.launch(arrayOf("application/json", "text/plain"))
                }
            }
            GoodSecondaryButton("Share backup", Modifier.fillMaxWidth()) {
                try {
                    val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
                    val file = File(exportsDir(context), "good-palantir-backup-$stamp.json")
                    file.writeText(GoodBackup.buildJson(context))
                    shareFile(context, file, "application/json", "Good Palantir backup")
                } catch (_: Exception) {
                    message = "The backup could not be shared."
                }
            }
            if (message.isNotBlank()) {
                Text(message, fontSize = goodSp(12.5f), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Settings panel: saved offline areas, My area and the alerts switch. */
@Composable
fun GoodOfflinePanel() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refreshNote by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var lat by remember { mutableStateOf("") }
    var lon by remember { mutableStateOf("") }
    var radius by remember { mutableStateOf("25") }
    val myArea = OfflineStore.myArea
    val areas = OfflineStore.areas

    Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("My area", fontWeight = FontWeight.SemiBold, fontSize = goodSp(15f))
                if (myArea != null) {
                    Text(
                        "${myArea.name} · ${"%.3f".format(Locale.US, myArea.lat)}, ${"%.3f".format(Locale.US, myArea.lon)} · ${myArea.radiusMiles.toInt()} mi",
                        fontSize = goodSp(13f),
                    )
                    if (myArea.updatedAtMs > 0) {
                        Text("Updated ${goodWhen(myArea.updatedAtMs)}", fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    Text("Save a centre and radius to follow local alerts and news.", fontSize = goodSp(12.5f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val latest = OfflineStore.alerts.firstOrNull()
                if (latest != null) {
                    Text("Latest: ${latest.title}", fontSize = goodSp(12.5f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OfflineStore.news.firstOrNull()?.let { item ->
                    Text("Local news: ${item.title}", fontSize = goodSp(12.5f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Surface(
            shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Save an offline area", fontWeight = FontWeight.SemiBold, fontSize = goodSp(15f))
                androidx.compose.material3.OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.OutlinedTextField(
                        value = lat,
                        onValueChange = { lat = it },
                        label = { Text("Latitude") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = lon,
                        onValueChange = { lon = it },
                        label = { Text("Longitude") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                androidx.compose.material3.OutlinedTextField(
                    value = radius,
                    onValueChange = { radius = it },
                    label = { Text("Radius (miles)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                GoodPrimaryButton("Save area", Modifier.fillMaxWidth()) {
                    val latValue = lat.trim().toDoubleOrNull()
                    val lonValue = lon.trim().toDoubleOrNull()
                    val radiusValue = radius.trim().toDoubleOrNull() ?: 25.0
                    if (latValue == null || lonValue == null || latValue < -90 || latValue > 90 || lonValue < -180 || lonValue > 180) {
                        refreshNote = "Enter a latitude and a longitude."
                    } else {
                        OfflineStore.init(context)
                        val saved = OfflineStore.saveArea(context, name, latValue, lonValue, radiusValue, OfflineStore.kinds.map { it.first })
                        if (saved == null) {
                            refreshNote = "That place is not on the map."
                        } else {
                            name = ""
                            lat = ""
                            lon = ""
                            refreshNote = "Saved ${saved.name}. Refresh to download its tiles and feed."
                        }
                    }
                }
            }
        }
        if (areas.isNotEmpty()) {
            Text("Saved areas", fontWeight = FontWeight.SemiBold, fontSize = goodSp(15f))
            areas.forEach { area ->
                Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(area.name, fontWeight = FontWeight.SemiBold, fontSize = goodSp(14.5f))
                        Text(
                            "${"%.3f".format(Locale.US, area.lat)}, ${"%.3f".format(Locale.US, area.lon)} · ${area.radiusMiles.toInt()} mi · ${ByteCount.format(area.sizeBytes)}",
                            fontSize = goodSp(12.5f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val counts = area.counts.entries.joinToString(" · ") { "${it.key} ${it.value}" }
                        Text(
                            listOf(counts, if (area.updatedAtMs > 0) "updated ${goodWhen(area.updatedAtMs)}" else "not downloaded yet")
                                .filter { it.isNotBlank() }.joinToString(" · "),
                            fontSize = goodSp(12f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GoodSecondaryButton("Refresh", Modifier) {
                                if (!busy) {
                                    busy = true
                                    scope.launch {
                                        val updated = withContext(Dispatchers.IO) {
                                            OfflineStore.init(context)
                                            OfflineStore.refreshArea(context, area, notify = true)
                                        }
                                        busy = false
                                        refreshNote = "Refreshed ${updated.name} · ${ByteCount.format(updated.sizeBytes)} of tiles."
                                    }
                                }
                            }
                            GoodSecondaryButton("Refresh all", Modifier) {
                                if (!busy) {
                                    busy = true
                                    GoodLiveUpdates.start(context, GoodNotifications.ID_REFRESH, "Refreshing saved areas", "Offline tiles and local feeds…")
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            OfflineStore.init(context)
                                            val due = OfflineStore.areas.ifEmpty { listOf(area) }
                                            due.forEachIndexed { index, item ->
                                                OfflineStore.refreshArea(context, item, notify = true) { percent ->
                                                    val overall = ((index * 100 + percent) / due.size).coerceIn(0, 100)
                                                    GoodLiveUpdates.update(context, GoodNotifications.ID_REFRESH, "Refreshing saved areas", "${item.name} · $overall%", overall)
                                                }
                                            }
                                        }
                                        GoodLiveUpdates.finish(context, GoodNotifications.ID_REFRESH, "Offline areas refreshed", "Tiles and local feeds are saved on this phone.", "/settings")
                                        busy = false
                                        refreshNote = "Saved areas refreshed."
                                    }
                                }
                            }
                            GoodSecondaryButton("Remove", Modifier) {
                                OfflineStore.removeArea(context, area.id)
                                refreshNote = "Removed ${area.name}."
                            }
                        }
                    }
                }
            }
        }
        val alertOn = OfflineStore.alertsEnabled
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Threat and area alerts", fontWeight = FontWeight.SemiBold, fontSize = goodSp(14.5f))
                Text(
                    "Notifications when the threat level, the Doomsday Clock or a saved area's alerts change.",
                    fontSize = goodSp(12f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            androidx.compose.material3.Switch(
                checked = alertOn,
                onCheckedChange = { next ->
                    OfflineStore.init(context)
                    OfflineStore.setAlertsEnabled(context, next)
                    if (next) {
                        GoodNotifications.ensureChannels(context)
                        GoodWork.schedule(context)
                    }
                },
            )
        }
        if (refreshNote.isNotBlank()) {
            Text(refreshNote, fontSize = goodSp(12.5f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        GoodWorkRefreshButton { refreshNote = it }
    }
}

@Composable
private fun GoodWorkRefreshButton(onNote: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    GoodSecondaryButton(
        text = if (running) "Refreshing…" else "Check threat, My area and saved areas now",
        modifier = Modifier.fillMaxWidth(),
        enabled = !running,
    ) {
        running = true
        GoodLiveUpdates.start(context, GoodNotifications.ID_REFRESH, "Refreshing Good Palantir", "Threat summary, My area and saved areas…")
        scope.launch {
            withContext(Dispatchers.IO) {
                OfflineStore.init(context)
                OfflineStore.refreshAll(context, notify = true)
            }
            GoodLiveUpdates.finish(context, GoodNotifications.ID_REFRESH, "Good Palantir refreshed", "Threat summary and saved areas are up to date.", "/dashboard")
            running = false
            onNote("Checked the threat summary, My area and saved areas.")
        }
    }
}
