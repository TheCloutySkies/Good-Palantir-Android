package org.cloutyskies.goodpalantir.native

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Locale

private val CUSTOMIZE_TITLES = listOf("Welcome", "Your look", "Your tabs", "Your dashboard", "Your area", "Ready")

private val ACCENT_PRESETS = listOf(
    "Blue" to "#0A84FF",
    "Violet" to "#A78BFA",
    "Green" to "#32D74B",
    "Orange" to "#FF9F0A",
    "Pink" to "#FF375F",
    "Graphite" to "#8E8E93",
)

private val CARD_LABELS = mapOf(
    "threatSummary" to "Threat Summary",
    "quickActions" to "Quick actions",
    "messages" to "Messages",
    "counts" to "Counts",
    "headlines" to "Headlines",
    "earthquakes" to "Earthquakes",
    "marketsEconomy" to "Markets & Economy",
)


/** First-run presentation: the flow overlays the web view and closes once setup ends. */
object GoodFirstRun {
    fun maybeShow() {
        if (GoodPrefs.customizeSeen) return
        show()
    }

    fun show() {
        NativeScreenHost.runOnUi {
            NativeScreenHost.present(
                key = "customize",
                overlay = true,
                onBack = { /* Stay in setup until Skip, X or Open dashboard. */ },
            ) {
                GoodCustomizeFlow(onFinish = { complete() })
            }
        }
    }

    fun complete() {
        GoodPrefs.markCustomizeSeen(true)
        NativeScreenHost.dismiss("customize")
        try {
            GoodPhoneEvents.send("layoutAction", JSONObject().put("layout", GoodPrefs.exportLayout()))
        } catch (_: Exception) {
            // The web shell will read the prefs on its next layout event.
        }
    }
}

@SuppressLint("MissingPermission")
private fun lastKnownLocation(context: Context): Location? {
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED
    ) {
        return null
    }
    val providers = try {
        manager.getProviders(true)
    } catch (_: Exception) {
        emptyList()
    }
    return providers.mapNotNull { provider ->
        try {
            manager.getLastKnownLocation(provider)
        } catch (_: Exception) {
            null
        }
    }.maxByOrNull { it.time }
}

@Composable
fun GoodCustomizeFlow(onFinish: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(0) }
    val prefs = GoodPrefs

    // Area step state, seeded from the stored My area.
    var areaName by remember { mutableStateOf(prefs.let { _ -> OfflineStore.myArea?.name ?: "My area" }) }
    var areaLat by remember { mutableStateOf(OfflineStore.myArea?.lat?.let { "%.4f".format(Locale.US, it) } ?: "") }
    var areaLon by remember { mutableStateOf(OfflineStore.myArea?.lon?.let { "%.4f".format(Locale.US, it) } ?: "") }
    var areaRadius by remember { mutableStateOf((OfflineStore.myArea?.radiusMiles ?: 25.0).toInt().toString()) }
    var areaSaved by remember { mutableStateOf(OfflineStore.myArea != null) }
    var areaMessage by remember { mutableStateOf("") }
    var alertsOn by remember { mutableStateOf(OfflineStore.alertsEnabled) }
    var permissionDenied by remember { mutableStateOf(false) }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            GoodNotifications.ensureChannels(context)
            OfflineStore.setAlertsEnabled(context, true)
            alertsOn = true
            permissionDenied = false
            GoodWork.schedule(context)
        } else {
            alertsOn = false
            permissionDenied = true
        }
    }

    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true || result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            val location = lastKnownLocation(context)
            if (location != null) {
                areaLat = "%.4f".format(Locale.US, location.latitude)
                areaLon = "%.4f".format(Locale.US, location.longitude)
                areaMessage = "Using your current place."
            } else {
                areaMessage = "The phone has no recent location yet. Enter the place by hand."
            }
        } else {
            areaMessage = "Location is off for Good Palantir. Enter the place by hand."
        }
    }

    fun finish(skip: Boolean) {
        // Skip keeps what has been chosen so far: closing setup must never
        // undo the tabs, cards or look that were just picked.
        onFinish()
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        // Keep the setup inside this phone's status bar, notch/cutout, gesture
        // bar and keyboard, whatever the screen shape.
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GoodMark(32.dp)
                Column(Modifier.weight(1f)) {
                    Text("Good Palantir", fontWeight = FontWeight.Bold, fontSize = goodSp(18f))
                    Text("Set up your phone", fontSize = goodSp(11f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (step < 5) {
                    TextButton(onClick = { finish(true) }) { Text("Skip", fontSize = goodSp(14f)) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                for (index in 0 until 6) {
                    Box(
                        Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(4.dp)).background(
                            if (index <= step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        )
                    )
                }
            }
            Text(
                "Step ${step + 1} of 6 · ${CUSTOMIZE_TITLES[step]}",
                fontSize = goodSp(11.5f),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when (step) {
                    0 -> WelcomePage()
                    1 -> LookPage()
                    2 -> TabsPage()
                    3 -> CardsPage()
                    4 -> {
                        AreaPage(
                            name = areaName,
                            onName = { areaName = it },
                            lat = areaLat,
                            onLat = { areaLat = it },
                            lon = areaLon,
                            onLon = { areaLon = it },
                            radius = areaRadius,
                            onRadius = { areaRadius = it },
                            saved = areaSaved,
                            message = areaMessage,
                            onMessage = { areaMessage = it },
                            onUseLocation = {
                                locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                            },
                            onSave = {
                                val lat = areaLat.trim().toDoubleOrNull()
                                val lon = areaLon.trim().toDoubleOrNull()
                                val radius = areaRadius.trim().toDoubleOrNull() ?: 25.0
                                if (lat == null || lon == null || lat < -90 || lat > 90 || lon < -180 || lon > 180) {
                                    areaMessage = "Enter a latitude between -90 and 90 and a longitude between -180 and 180."
                                } else {
                                    OfflineStore.init(context)
                                    OfflineStore.setMyArea(context, areaName, lat, lon, radius)
                                    areaSaved = true
                                    areaMessage = "Saved. Local alerts and news will follow this place."
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            OfflineStore.refreshLocalAlerts(context, notify = false)
                                        }
                                    }
                                }
                            },
                            alertsOn = alertsOn,
                            permissionDenied = permissionDenied,
                            onToggleAlerts = { next ->
                                if (!next) {
                                    OfflineStore.setAlertsEnabled(context, false)
                                    alertsOn = false
                                } else if (GoodNotifications.hasPermission(context)) {
                                    GoodNotifications.ensureChannels(context)
                                    OfflineStore.setAlertsEnabled(context, true)
                                    alertsOn = true
                                    GoodWork.schedule(context)
                                } else {
                                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onOpenSettings = {
                                try {
                                    val intent = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    context.startActivity(intent)
                                } catch (_: Exception) {
                                    // No settings screen in this profile.
                                }
                            },
                        )
                    }
                    else -> ReadyPage(areaSaved)
                }
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (step > 0) {
                    GoodSecondaryButton("Back", Modifier) { step = (step - 1).coerceAtLeast(0) }
                }
                GoodPrimaryButton(
                    if (step == 5) "Open dashboard" else "Continue",
                    Modifier.weight(1f),
                ) {
                    if (step == 5) finish(false) else step = (step + 1).coerceAtMost(5)
                }
            }
        }
    }
}

@Composable
private fun FeatureLine(title: String, text: String) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = goodSp(14.5f))
            Text(text, fontSize = goodSp(13f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun WelcomePage() {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Welcome to\nGood Palantir", fontWeight = FontWeight.Bold, fontSize = goodSp(31f), lineHeight = goodSp(36f))
        Text(
            "News, maps, hazards, Crime Data, cases and ThielBot in one app. Let's make the bottom bar and the dashboard yours before you start.",
            fontSize = goodSp(15f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FeatureLine("ThielBot's Threat Summary", "The shared summary, the Doomsday Clock and web sources.")
        FeatureLine("Maps and Crime Data", "MapLibre maps and a crime deep dive built for the phone.")
        FeatureLine("ThielBot", "One assistant across every screen, with answers that cite sources.")
    }
}

@Composable
private fun LookPage() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Choose your look", fontWeight = FontWeight.Bold, fontSize = goodSp(28f))
        Text(
            "Dark is the default. Light is there when you want it, and you can switch any time from the Home top bar.",
            fontSize = goodSp(14.5f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            listOf("dark" to "Dark", "light" to "Light").forEach { (value, label) ->
                val selected = GoodPrefs.theme == value
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.weight(1f).border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(16.dp),
                    ).clickable { GoodPrefs.setTheme(value) },
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(label, fontWeight = FontWeight.SemiBold, fontSize = goodSp(15f))
                        Text(
                            if (value == "dark") "Charcoal and blue" else "Soft grey and blue",
                            fontSize = goodSp(11.5f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Text("Text size", fontWeight = FontWeight.SemiBold, fontSize = goodSp(13f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            listOf("small" to "Small", "normal" to "Normal", "large" to "Large").forEach { (value, label) ->
                val selected = GoodPrefs.textSize == value
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.weight(1f).clickable { GoodPrefs.setTextSize(value) },
                ) {
                    Text(
                        label,
                        modifier = Modifier.padding(vertical = 12.dp),
                        textAlign = TextAlign.Center,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        fontSize = goodSp(14f),
                    )
                }
            }
        }
        Text("Accent colour", fontWeight = FontWeight.SemiBold, fontSize = goodSp(13f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ACCENT_PRESETS.forEach { (name, hex) ->
                val selected = GoodPrefs.accent.equals(hex, ignoreCase = true)
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { GoodPrefs.setAccent(hex) }) {
                    Box(
                        Modifier.size(38.dp).clip(CircleShape).background(goodHex(hex))
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outlineVariant,
                                shape = CircleShape,
                            )
                    )
                    Text(name, fontSize = goodSp(10.5f), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        }
        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Text(
                "This is how a card title reads in your choice.",
                fontWeight = FontWeight.SemiBold,
                fontSize = goodSp(15f),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(14.dp),
            )
        }
    }
}

@Composable
private fun TabsPage() {
    val picked = GoodPrefs.sideTabs
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Choose your tabs", fontWeight = FontWeight.Bold, fontSize = goodSp(28f))
        Text(
            "Pick up to four for the bottom bar, two either side of the All button in the middle. The All button always opens every screen. You can change this later from the Edit button in the All screens grid.",
            fontSize = goodSp(14f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        GoodTabs.forEach { tab ->
            val on = picked.contains(tab.id)
            val full = !on && picked.size >= GoodPrefs.MAX_SIDE_TABS
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth().clickable(enabled = !full) { GoodPrefs.toggleSideTab(tab.id) },
            ) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(
                        imageVector = goodTabIcon(tab.id),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(tab.title, fontWeight = FontWeight.SemiBold, fontSize = goodSp(14.5f), modifier = Modifier.weight(1f))
                    Text(
                        when {
                            on -> "On bar"
                            full -> "Full"
                            else -> "Off"
                        },
                        fontSize = goodSp(12f),
                        color = if (full) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        Text(
            "${picked.size} of ${GoodPrefs.MAX_SIDE_TABS} side tabs on the bar. The All button stays in the middle.",
            fontSize = goodSp(12f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CardsPage() {
    val visible = GoodPrefs.visibleCards()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Choose your dashboard", fontWeight = FontWeight.Bold, fontSize = goodSp(28f))
        Text(
            "Keep the cards you use and hide the rest. You can change this later with the pencil on the dashboard.",
            fontSize = goodSp(14f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        GoodPrefs.cards.forEach { id ->
            val shown = visible.contains(id)
            val lastVisible = shown && visible.size <= 1
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(CARD_LABELS[id] ?: id, fontWeight = FontWeight.SemiBold, fontSize = goodSp(14f), modifier = Modifier.weight(1f))
                    Switch(
                        checked = shown,
                        enabled = !lastVisible,
                        onCheckedChange = { next -> GoodPrefs.setCardHidden(id, !next) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AreaPage(
    name: String,
    onName: (String) -> Unit,
    lat: String,
    onLat: (String) -> Unit,
    lon: String,
    onLon: (String) -> Unit,
    radius: String,
    onRadius: (String) -> Unit,
    saved: Boolean,
    message: String,
    onMessage: (String) -> Unit,
    onUseLocation: () -> Unit,
    onSave: () -> Unit,
    alertsOn: Boolean,
    permissionDenied: Boolean,
    onToggleAlerts: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Your area", fontWeight = FontWeight.Bold, fontSize = goodSp(28f))
        Text(
            "Local alerts and free local news follow one centre and radius. You can also save offline areas later from Settings or the Maps layer sheet.",
            fontSize = goodSp(14.5f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        GoodSecondaryButton("Use my location", Modifier.fillMaxWidth()) { onUseLocation() }
        OutlinedTextField(value = name, onValueChange = onName, label = { Text("Area name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(value = lat, onValueChange = onLat, label = { Text("Latitude") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = lon, onValueChange = onLon, label = { Text("Longitude") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(value = radius, onValueChange = onRadius, label = { Text("Radius (miles, 1–100)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        GoodPrimaryButton(if (saved) "Update my area" else "Save my area", Modifier.fillMaxWidth()) { onSave() }
        if (message.isNotBlank()) {
            Text(message, fontSize = goodSp(12.5f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Alerts for my area", fontWeight = FontWeight.SemiBold, fontSize = goodSp(14.5f))
                        Text(
                            "Notifications when the threat level, the Doomsday Clock or a local alert in My area changes.",
                            fontSize = goodSp(12f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = alertsOn, onCheckedChange = onToggleAlerts)
                }
                if (permissionDenied) {
                    Text(
                        "Notifications are off for Good Palantir. Turn them on in system Settings.",
                        fontSize = goodSp(12f),
                        color = MaterialTheme.colorScheme.error,
                    )
                    GoodSecondaryButton("Open system Settings", Modifier.fillMaxWidth()) { onOpenSettings() }
                }
                Text(
                    "The phone refreshes in the background about every 30 minutes and alerts after the next check.",
                    fontSize = goodSp(11.5f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ReadyPage(areaSaved: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(MaterialTheme.colorScheme.tertiaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text("✓", fontSize = goodSp(26f), color = MaterialTheme.colorScheme.onTertiaryContainer, fontWeight = FontWeight.Bold)
        }
        Text("You're ready", fontWeight = FontWeight.Bold, fontSize = goodSp(30f))
        Text(
            "Your phone is set up. The pencil at the bottom of the dashboard changes the cards, the All button in the middle of the bottom bar opens every screen and its Edit button changes the bottom bar, and Settings keeps the rest of your account.",
            fontSize = goodSp(14.5f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = 4.dp)) {
                GoodPrefs.sideTabDefinitions().forEach { tab ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = goodTabIcon(tab.id),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(tab.title, fontWeight = FontWeight.Medium, fontSize = goodSp(14.5f), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = GoodIcons.AllScreens,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text("All screens", fontWeight = FontWeight.Medium, fontSize = goodSp(14.5f), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    GoodPill(text = "Center button")
                }
            }
        }
        Text(
            listOf(
                "${GoodPrefs.visibleCards().size} dashboard cards on",
                if (GoodPrefs.theme == "dark") "dark look" else "light look",
                "${GoodPrefs.textSize} text",
                if (areaSaved) "my area saved" else "no area saved yet",
            ).joinToString(", ") + ".",
            fontSize = goodSp(13f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
