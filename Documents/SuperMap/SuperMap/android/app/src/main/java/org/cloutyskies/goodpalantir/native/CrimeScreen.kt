package org.cloutyskies.goodpalantir.native

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.util.Locale

private val CRIME_TABS = listOf("National", "States", "Cities", "Map", "Offenders")

private fun crimeNum(value: Any?): String {
    val number = when (value) {
        is Number -> value.toDouble()
        is String -> value.toDoubleOrNull()
        else -> null
    } ?: return "—"
    return if (kotlin.math.abs(number) >= 1000) "%,.0f".format(Locale.US, number) else "%.1f".format(Locale.US, number)
}

private fun crimeAction(type: String, build: (JSONObject) -> Unit = {}, onAction: (JSONObject) -> Unit) {
    val action = JSONObject().put("type", type)
    build(action)
    onAction(action)
}

@SuppressLint("MissingPermission")
private fun crimeLastKnownLocation(context: Context): Location? {
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if (!fine && !coarse) return null
    val providers = try { manager.getProviders(true) } catch (_: Exception) { emptyList() }
    return providers.mapNotNull { provider ->
        try { manager.getLastKnownLocation(provider) } catch (_: Exception) { null }
    }.maxByOrNull { it.time }
}

@Composable
private fun ColumnScope.CrimeNational(raw: JSONObject, onAction: (JSONObject) -> Unit) {
    val metrics = jsonArray(raw, "metrics")?.objects() ?: emptyList()
    val trends = jsonArray(raw, "trends")?.objects() ?: emptyList()
    val types = jsonArray(raw, "types")?.objects() ?: emptyList()
    val homicide = jsonArray(raw, "homicide")?.objects() ?: emptyList()
    val arrests = jsonArray(raw, "arrests")?.objects() ?: emptyList()
    val hate = jsonArray(raw, "hate")?.objects() ?: emptyList()
    var question by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (jsonText(raw, "state") == "loading" && metrics.isEmpty()) {
            item(key = "crime-loading") { GoodLoadingBar("Reading the crime data") }
        }
        val error = jsonText(raw, "error")
        if (error.isNotBlank()) {
            item(key = "crime-error") {
                Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(error, color = MaterialTheme.colorScheme.onErrorContainer, fontSize = goodSp(13f), modifier = Modifier.weight(1f))
                        TextButton(onClick = { crimeAction("refresh", onAction = onAction) }) { Text("Retry") }
                    }
                }
            }
        }
        if (metrics.isNotEmpty()) {
            item(key = "crime-metrics") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoodSectionTitle("National snapshot", trailing = jsonText(raw, "dataYear").takeIf { it.isNotBlank() }?.let { "Year $it" })
                    metrics.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { row ->
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(jsonText(row, "label"), fontSize = goodSp(11f), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                        Text(jsonText(row, "value"), fontSize = goodSp(17f), fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        if (trends.isNotEmpty()) {
            item(key = "crime-trends") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoodSectionTitle("Crime trends")
                    GoodCard {
                        val max = trends.maxOfOrNull { jsonDouble(it, "violentRate") ?: 0.0 }?.coerceAtLeast(1.0) ?: 1.0
                        trends.takeLast(8).forEach { row ->
                            val rate = jsonDouble(row, "violentRate") ?: 0.0
                            Column(Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row {
                                    Text(jsonText(row, "year"), fontSize = goodSp(13f), fontWeight = FontWeight.Medium, modifier = Modifier.width(54.dp))
                                    Text("Violent $rate · Homicide ${jsonDouble(row, "homicideRate") ?: 0.0} · Property ${jsonDouble(row, "propertyRate") ?: 0.0}", fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Box(Modifier.fillMaxWidth().height(5.dp).padding(end = 2.dp)) {
                                    androidx.compose.material3.LinearProgressIndicator(
                                        progress = { (rate / max).toFloat().coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (types.isNotEmpty()) {
            item(key = "crime-types") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoodSectionTitle("Offense types")
                    GoodCard {
                        types.filter { !jsonBool(it, "isTotal") }.take(10).forEachIndexed { index, row ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(jsonText(row, "name", "Crime"), fontSize = goodSp(14f), fontWeight = FontWeight.Medium)
                                    Text("${jsonText(row, "year")} · ${crimeNum(row.opt("count"))} reports", fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("${crimeNum(row.opt("rate"))} / 100k", fontSize = goodSp(13f), fontWeight = FontWeight.SemiBold)
                            }
                            if (index < types.filter { !jsonBool(it, "isTotal") }.take(10).lastIndex) GoodDivider()
                        }
                    }
                }
            }
        }
        if (homicide.isNotEmpty() || arrests.isNotEmpty() || hate.isNotEmpty()) {
            item(key = "crime-more") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (homicide.isNotEmpty()) {
                        GoodSectionTitle("Homicide weapons", trailing = "Year ${jsonText(raw, "weaponYear")}")
                        GoodCard {
                            homicide.filter { !jsonBool(it, "subtotal") }.take(8).forEach { row ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                                    Text(jsonText(row, "name", "Weapon"), fontSize = goodSp(14f), modifier = Modifier.weight(1f))
                                    Text("${crimeNum(row.opt("count"))} · ${crimeNum(row.opt("pct"))}%", fontSize = goodSp(13f), fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                    if (arrests.isNotEmpty()) {
                        GoodSectionTitle("Estimated arrests")
                        GoodCard {
                            arrests.take(8).forEach { row ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                                    Text(jsonText(row, "offense", "Offense"), fontSize = goodSp(14f), modifier = Modifier.weight(1f))
                                    Text(crimeNum(row.opt("total")), fontSize = goodSp(13f), fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                    if (hate.isNotEmpty()) {
                        GoodSectionTitle("Hate crime by state")
                        GoodCard {
                            hate.take(8).forEach { row ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                                    Text(jsonText(row, "state", "State"), fontSize = goodSp(14f), modifier = Modifier.weight(1f))
                                    Text(crimeNum(row.opt("total")), fontSize = goodSp(13f), fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "crime-ask") {
            GoodCard {
                Text("Ask ThielBot about Crime Data", fontSize = goodSp(15f), fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    placeholder = { Text("Ask about the national numbers…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                GoodPrimaryButton(
                    "Ask ThielBot",
                    Modifier.fillMaxWidth(),
                    enabled = question.trim().isNotEmpty(),
                ) {
                    crimeAction("askThielBot", { it.put("question", question.trim()) }, onAction)
                    question = ""
                }
            }
        }
        item(key = "crime-end") { Spacer(Modifier.height(20.dp)) }
    }
}


@Composable
private fun ColumnScope.CrimeStates(raw: JSONObject, onAction: (JSONObject) -> Unit, onOpenState: (JSONObject) -> Unit) {
    val states = jsonArray(raw, "states")?.objects() ?: emptyList()
    var query by remember { mutableStateOf("") }
    val needle = query.trim().lowercase()
    val rows = states.filter { needle.isEmpty() || "${jsonText(it, "name")} ${jsonText(it, "abbr")}".lowercase().contains(needle) }
        .sortedByDescending { jsonDouble(it, "violentRate") ?: 0.0 }

    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "states-search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search states") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (rows.isEmpty()) item(key = "states-empty") { GoodEmptyLine("No states match.") }
        items(rows.size, key = { "state-${jsonText(rows[it], "abbr").ifBlank { it.toString() }}" }) { index ->
            val row = rows[index]
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                onClick = {
                    crimeAction("stateCities", { it.put("abbr", jsonText(row, "abbr")) }, onAction)
                    onOpenState(row)
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(jsonText(row, "name", "State"), fontSize = goodSp(15f), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text("${crimeNum(row.opt("violentRate"))} violent", fontSize = goodSp(13f), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    }
                    Text(
                        "Homicide ${crimeNum(row.opt("homicideRate"))} · Property ${crimeNum(row.opt("propertyRate"))} · Pop ${crimeNum(row.opt("population"))}",
                        fontSize = goodSp(12f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item(key = "states-end") { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun ColumnScope.CrimeCities(raw: JSONObject, onAction: (JSONObject) -> Unit, onOpenCity: (JSONObject) -> Unit) {
    val cities = jsonArray(raw, "cities")?.objects() ?: emptyList()
    var query by remember { mutableStateOf("") }

    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) return@LaunchedEffect
        delay(350)
        crimeAction("searchCities", { it.put("q", q) }, onAction)
    }

    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "cities-search") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search cities") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                GoodPrimaryButton("Search", enabled = query.trim().length >= 2) {
                    crimeAction("searchCities", { it.put("q", query.trim()) }, onAction)
                }
            }
        }
        if (cities.isEmpty()) {
            item(key = "cities-empty") {
                GoodEmptyLine(if (query.trim().length < 2) "Type a city name to search the city figures." else "No cities match that search.")
            }
        }
        items(cities.size, key = { "city-${jsonText(cities[it], "slug").ifBlank { it.toString() }}" }) { index ->
            val row = cities[index]
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                onClick = { onOpenCity(row) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${jsonText(row, "city", "City")}, ${jsonText(row, "state")}", fontSize = goodSp(15f), fontWeight = FontWeight.SemiBold)
                            Text("Population ${crimeNum(row.opt("population"))} · Year ${jsonText(row, "year")}", fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${crimeNum(row.opt("violentRate"))} violent", fontSize = goodSp(13f), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Murder ${crimeNum(row.opt("murderRate"))} · Property ${crimeNum(row.opt("propertyRate"))}",
                        fontSize = goodSp(12f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item(key = "cities-end") { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun ColumnScope.CrimeMap(raw: JSONObject, onOpenState: (JSONObject) -> Unit) {
    val states = jsonArray(raw, "states")?.objects() ?: emptyList()
    val polygons = jsonArray(raw, "polygons")?.objects() ?: emptyList()
    var metric by remember { mutableIntStateOf(0) }
    val metricLabel = listOf("violent crime rate", "homicide rate", "property crime rate")[metric]

    Column(Modifier.weight(1f).fillMaxWidth()) {
        GoodSegmentedBar(
            items = listOf("Violent", "Homicide", "Property"),
            selection = metric,
            modifier = Modifier.padding(horizontal = 16.dp),
        ) { metric = it }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            CrimeRateMap(
                polygons = polygons,
                states = states,
                metric = metric,
                onState = { onOpenState(it) },
                modifier = Modifier.fillMaxSize(),
            )
        }
        Text(
            "Circles colour states by $metricLabel per 100k. Tap a state for its figures.",
            fontSize = goodSp(11.5f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ColumnScope.CrimeOffenders(raw: JSONObject, onAction: (JSONObject) -> Unit) {
    val context = LocalContext.current
    val persons = jsonArray(raw, "persons")?.objects() ?: emptyList()
    val metros = jsonArray(raw, "metroMarkers")?.objects() ?: emptyList()
    var query by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var metroDialog by remember { mutableStateOf<JSONObject?>(null) }
    var personDialog by remember { mutableStateOf<JSONObject?>(null) }

    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true || result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (!granted) {
            note = "Location is not available. Turn it on in Settings and try again."
            return@rememberLauncherForActivityResult
        }
        val location = crimeLastKnownLocation(context)
        if (location == null) {
            note = "The phone has no recent location yet."
            return@rememberLauncherForActivityResult
        }
        note = "Looking within 25 miles of you."
        crimeAction(
            "nearbyOffenders",
            {
                it.put("lat", location.latitude)
                it.put("lon", location.longitude)
                it.put("radiusMiles", 25)
            },
            onAction,
        )
    }

    LaunchedEffect(query) {
        delay(350)
        crimeAction("searchOffenders", { it.put("q", query.trim()) }, onAction)
    }

    Column(Modifier.weight(1f).fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search by name") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .width(46.dp)
                    .height(46.dp)
                    .clickable {
                        note = "Finding your location…"
                        locationPermission.launch(
                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                        )
                    },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("⌖", color = GoodStyle.blue, fontSize = goodSp(20f), fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (note.isNotBlank()) {
            Text(
                note,
                fontSize = goodSp(12f),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .height(240.dp),
        ) {
            CrimeOffendersMap(
                metros = metros,
                persons = persons,
                onMetro = { metroDialog = it },
                modifier = Modifier.fillMaxSize(),
            )
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (persons.isNotEmpty()) {
                item(key = "persons-count") {
                    Text(
                        "${persons.size} result${if (persons.size == 1) "" else "s"}",
                        fontSize = goodSp(12f),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
                items(persons.size, key = { "person-${jsonText(persons[it], "id").ifBlank { it.toString() }}" }) { index ->
                    val row = persons[index]
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        onClick = { personDialog = row },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text("●", color = GoodStyle.amber, fontSize = goodSp(12f))
                            Column(Modifier.weight(1f)) {
                                Text(jsonText(row, "name", "Registered offender"), fontSize = goodSp(15f), fontWeight = FontWeight.SemiBold)
                                val place = listOf(jsonText(row, "city"), jsonText(row, "state")).filter { it.isNotBlank() }.joinToString(", ")
                                Text(place.ifBlank { "Location not listed" }, fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            val risk = jsonText(row, "risk")
                            if (risk.isNotBlank()) GoodPill(risk, MaterialTheme.colorScheme.error)
                        }
                    }
                }
            } else {
                item(key = "offenders-empty") {
                    GoodEmptyLine("Search by name or use the location button to see nearby records.")
                }
            }
            item(key = "offenders-note") {
                Text(
                    "Metro markers show where the pack holds records; tap one for its count. Street addresses are never shown.",
                    fontSize = goodSp(11.5f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
            }
            item(key = "offenders-end") { Spacer(Modifier.height(20.dp)) }
        }
    }

    metroDialog?.let { metro ->
        AlertDialog(
            onDismissRequest = { metroDialog = null },
            title = { Text(jsonText(metro, "metro", "Metro")) },
            text = {
                Text(
                    "${crimeNum(metro.opt("count"))} record${if ((jsonDouble(metro, "count") ?: 0.0) == 1.0) "" else "s"} in this metro. Search by name or use the location button to open person cards.",
                    fontSize = goodSp(13.5f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = { TextButton(onClick = { metroDialog = null }) { Text("Close") } },
        )
    }
    personDialog?.let { person ->
        AlertDialog(
            onDismissRequest = { personDialog = null },
            title = { Text(jsonText(person, "name", "Registered offender")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CrimeDetailLine("City", jsonText(person, "city").ifBlank { "—" })
                    CrimeDetailLine("State", jsonText(person, "state").ifBlank { "—" })
                    CrimeDetailLine("Risk", jsonText(person, "risk").ifBlank { "—" })
                    Text("No street address is shown.", fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton(onClick = { personDialog = null }) { Text("Close") } },
        )
    }
}

@Composable
private fun CrimeDetailLine(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = goodSp(13f), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, fontSize = goodSp(13f), fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun CrimeStateDialog(raw: JSONObject, state: JSONObject, onDismiss: () -> Unit) {
    val cities = jsonArray(raw, "stateCities")?.objects() ?: emptyList()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(jsonText(state, "name", "State")) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CrimeDetailLine("Violent rate", crimeNum(state.opt("violentRate")))
                CrimeDetailLine("Homicide rate", crimeNum(state.opt("homicideRate")))
                CrimeDetailLine("Property rate", crimeNum(state.opt("propertyRate")))
                CrimeDetailLine("Population", crimeNum(state.opt("population")))
                CrimeDetailLine("Year", jsonText(state, "year").ifBlank { "—" })
                if (cities.isEmpty()) {
                    Text("Loading cities…", fontSize = goodSp(13f), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                } else {
                    Text("Cities in this state", fontSize = goodSp(13.5f), fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                    cities.take(10).forEach { city ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(jsonText(city, "city", "City"), fontSize = goodSp(13.5f), modifier = Modifier.weight(1f))
                            Text("${crimeNum(city.opt("violentRate"))} violent", fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun CrimeCityDialog(city: JSONObject, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${jsonText(city, "city", "City")}, ${jsonText(city, "state")}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CrimeDetailLine("Violent rate", crimeNum(city.opt("violentRate")))
                CrimeDetailLine("Murder rate", crimeNum(city.opt("murderRate")))
                CrimeDetailLine("Property rate", crimeNum(city.opt("propertyRate")))
                CrimeDetailLine("Population", crimeNum(city.opt("population")))
                CrimeDetailLine("Year", jsonText(city, "year").ifBlank { "—" })
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
fun CrimeScreen(onAction: (JSONObject) -> Unit, onClose: () -> Unit) {
    val raw = CrimeStore.raw
    var tab by remember { mutableIntStateOf(0) }
    var stateDialog by remember { mutableStateOf<JSONObject?>(null) }
    var cityDialog by remember { mutableStateOf<JSONObject?>(null) }

    GoodScreen(
        topBar = {
            GoodTopBar(
                title = "Crime Data",
                subtitle = jsonText(raw, "updated").ifBlank { "FBI UCR and PlainCrime" },
                leading = { GoodBarButton("‹", "Close") { onClose() } },
                trailing = { GoodBarButton("↻", "Refresh Crime Data") { crimeAction("refresh", onAction = onAction) } },
            )
        },
        bottomBar = {
            GoodTabBar(selectedId = "crime") { selected ->
                onAction(JSONObject().put("type", "go").put("path", selected.path))
            }
        },
    ) {
        GoodSegmentedBar(
            items = CRIME_TABS,
            selection = tab,
            modifier = Modifier.padding(horizontal = 16.dp),
        ) { tab = it }
        when (tab) {
            0 -> CrimeNational(raw, onAction)
            1 -> CrimeStates(raw, onAction) { state ->
                crimeAction("stateCities", { it.put("abbr", jsonText(state, "abbr")) }, onAction)
                stateDialog = state
            }
            2 -> CrimeCities(raw, onAction) { city -> cityDialog = city }
            3 -> CrimeMap(raw) { state ->
                crimeAction("stateCities", { it.put("abbr", jsonText(state, "abbr")) }, onAction)
                stateDialog = state
            }
            else -> CrimeOffenders(raw, onAction)
        }
    }

    stateDialog?.let { state -> CrimeStateDialog(raw, state) { stateDialog = null } }
    cityDialog?.let { city -> CrimeCityDialog(city) { cityDialog = null } }
}
