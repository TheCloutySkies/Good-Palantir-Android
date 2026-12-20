package org.cloutyskies.goodpalantir.native

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.util.Locale

private val CRIME_TABS = listOf("national" to "National", "states" to "States", "cities" to "Cities", "map" to "Map", "offenders" to "Offenders")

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
private fun ColumnScope.CrimeStates(raw: JSONObject, onAction: (JSONObject) -> Unit) {
    val states = jsonArray(raw, "states")?.objects() ?: emptyList()
    val detail = jsonArray(raw, "stateCities")?.objects() ?: emptyList()
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<JSONObject?>(null) }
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
                placeholder = { Text("Filter states") },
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
                    selected = row
                    crimeAction("stateCities", { it.put("abbr", jsonText(row, "abbr")) }, onAction)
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

    selected?.let { state ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(jsonText(state, "name", "State") + " cities") },
            text = {
                Column {
                    if (detail.isEmpty()) {
                        Text("Loading cities…", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = goodSp(13f))
                    } else {
                        detail.take(8).forEach { city ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Text(jsonText(city, "city", "City"), fontSize = goodSp(14f), modifier = Modifier.weight(1f))
                                Text("${crimeNum(city.opt("violentRate"))} violent", fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selected = null }) { Text("Close") } },
        )
    }
}

@Composable
private fun ColumnScope.CrimeCities(raw: JSONObject, onAction: (JSONObject) -> Unit) {
    val cities = jsonArray(raw, "cities")?.objects() ?: emptyList()
    var query by remember { mutableStateOf("") }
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
                GoodPrimaryButton("Search", enabled = query.trim().isNotEmpty()) {
                    crimeAction("searchCities", { it.put("q", query.trim()) }, onAction)
                }
            }
        }
        if (cities.isEmpty()) {
            item(key = "cities-empty") { GoodEmptyLine("Search a city to see its crime rates.") }
        }
        items(cities.size, key = { "city-${jsonText(cities[it], "slug").ifBlank { it.toString() }}" }) { index ->
            val row = cities[index]
            GoodCard {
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
        item(key = "cities-end") { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun ColumnScope.CrimeMap(raw: JSONObject) {
    val states = jsonArray(raw, "states")?.objects() ?: emptyList()
    val polygons = jsonArray(raw, "polygons")?.objects() ?: emptyList()
    val metros = jsonArray(raw, "metroMarkers")?.objects() ?: emptyList()
    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "map-summary") {
            GoodCard {
                Text("Crime map", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth().height(320.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    CrimeMapView(polygons = polygons, metros = metros, modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "${polygons.size} state shapes · ${metros.size} metro markers on the MapLibre layer.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = goodSp(13f),
                )
            }
        }
        item(key = "map-rate-head") { GoodSectionTitle("States by violent crime rate") }
        val top = states.sortedByDescending { jsonDouble(it, "violentRate") ?: 0.0 }.take(15)
        items(top.size, key = { "map-state-${jsonText(top[it], "abbr").ifBlank { it.toString() }}" }) { index ->
            val row = top[index]
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(jsonText(row, "abbr"), fontSize = goodSp(13f), fontWeight = FontWeight.Bold, modifier = Modifier.width(42.dp))
                Text(jsonText(row, "name", "State"), fontSize = goodSp(14f), modifier = Modifier.weight(1f))
                Text("${crimeNum(row.opt("violentRate"))} / 100k", fontSize = goodSp(13f), color = MaterialTheme.colorScheme.primary)
            }
        }
        items(metros.size, key = { "metro-${jsonText(metros[it], "id").ifBlank { it.toString() }}" }) { index ->
            val row = metros[index]
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text(jsonText(row, "metro", "Metro"), fontSize = goodSp(13f), modifier = Modifier.weight(1f))
                Text("${crimeNum(row.opt("count"))} offenders", fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item(key = "crime-map-end") { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun ColumnScope.CrimeOffenders(raw: JSONObject, onAction: (JSONObject) -> Unit) {
    val persons = jsonArray(raw, "persons")?.objects() ?: emptyList()
    var query by remember { mutableStateOf("") }
    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "offenders-search") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search registered offenders") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                GoodPrimaryButton("Search", enabled = query.trim().length >= 2) {
                    crimeAction("searchOffenders", { it.put("q", query.trim()) }, onAction)
                }
            }
        }
        if (persons.isEmpty()) {
            item(key = "offenders-empty") { GoodEmptyLine("Search a name or place to see registered offenders.") }
        }
        items(persons.size, key = { "person-${jsonText(persons[it], "id").ifBlank { it.toString() }}" }) { index ->
            val row = persons[index]
            GoodCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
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
        item(key = "offenders-end") { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
fun CrimeScreen(onAction: (JSONObject) -> Unit, onClose: () -> Unit) {
    val raw = CrimeStore.raw
    var tab by remember { mutableStateOf("national") }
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
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CRIME_TABS.forEach { (id, label) ->
                FilterChip(selected = tab == id, onClick = { tab = id }, label = { Text(label) })
            }
        }
        when (tab) {
            "national" -> CrimeNational(raw, onAction)
            "states" -> CrimeStates(raw, onAction)
            "cities" -> CrimeCities(raw, onAction)
            "map" -> CrimeMap(raw)
            "offenders" -> CrimeOffenders(raw, onAction)
        }
    }
}
