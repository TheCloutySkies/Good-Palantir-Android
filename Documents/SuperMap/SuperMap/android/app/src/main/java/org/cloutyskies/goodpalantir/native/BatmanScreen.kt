package org.cloutyskies.goodpalantir.native

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.io.File
import java.util.Locale

private val BATMAN_EDGE_TYPES = listOf(
    "supports" to "Supports",
    "contradicts" to "Contradicts",
    "mentions" to "Mentions",
    "located-at" to "Located at",
    "part-of" to "Part of",
    "leads-to" to "Leads to",
    "same-as" to "Same as",
    "related" to "Related",
)

private val BATMAN_KIND_LABELS = mapOf(
    "person" to "Person",
    "org" to "Organisation",
    "account" to "Account",
    "article" to "Article",
    "document" to "Document",
    "event" to "Event",
    "xpost" to "X post",
    "text" to "Note",
    "link" to "Link",
    "location" to "Location",
    "infrastructure" to "Infrastructure",
    "image" to "Image",
    "aircraft" to "Aircraft",
    "vessel" to "Vessel",
    "signal" to "Signal",
)

private val BATMAN_WORKSPACE_TABS = listOf(
    "items" to "Items",
    "timeline" to "Timeline",
    "links" to "Links",
    "ask" to "Ask",
    "report" to "Report",
    "map" to "Map",
)

/** Shared with the hardware back button so it steps through Batman Mode's routes. */
object BatmanUi {
    var onBack: (() -> Boolean)? = null
}

private sealed interface BatmanRoute {
    data object Home : BatmanRoute
    data object Search : BatmanRoute
    data class RecordDetail(val record: JSONObject) : BatmanRoute
    data class ChooseCase(val record: JSONObject) : BatmanRoute
    data class Workspace(val caseId: String) : BatmanRoute
    data class AddEvidence(val caseId: String) : BatmanRoute
    data object WebSearch : BatmanRoute
    data object Reports : BatmanRoute
}

private fun batmanAction(type: String, onAction: (JSONObject) -> Unit, build: (JSONObject) -> Unit = {}) {
    val action = JSONObject().put("type", type)
    build(action)
    onAction(action)
}

private fun kindLabel(kind: String): String = BATMAN_KIND_LABELS[kind] ?: kind.ifBlank { "Item" }

private fun edgeLabel(type: String): String = BATMAN_EDGE_TYPES.firstOrNull { it.first == type }?.second ?: "Related"

private fun recordKey(record: JSONObject): String {
    val canonical = record.str("canonicalKey").trim()
    if (canonical.isNotBlank()) return "k:$canonical"
    return "t:${record.str("kind")}:${record.str("title").trim().lowercase(Locale.US)}"
}

private fun nodeKey(node: JSONObject): String {
    val canonical = node.str("canonicalKey").trim()
    if (canonical.isNotBlank()) return "k:$canonical"
    return "t:${node.str("kind")}:${node.str("title").trim().lowercase(Locale.US)}"
}

private fun recordFromWebHit(hit: JSONObject): JSONObject = JSONObject()
    .put("id", hit.str("url"))
    .put("kind", "article")
    .put("title", hit.str("title").ifBlank { hit.str("url") })
    .put("summary", hit.str("content"))
    .put("source", "Web search")
    .put("url", hit.str("url"))
    .put("canonicalKey", hit.str("url"))
    .put("sourceId", hit.str("url"))
    .put("tags", org.json.JSONArray().put("web"))

@Composable
fun BatmanScreen(onAction: (JSONObject) -> Unit, onClose: () -> Unit) {
    // The iPhone forces the dark palette on Batman Mode, so dynamic colour is
    // left out here and the fixed iOS colours are used instead.
    GoodIosPalette(dark = true) {
        BatmanScreenBody(onAction, onClose)
    }
}

@Composable
private fun BatmanBackButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(goodIcon("chevronLeft"), contentDescription = label, tint = GoodStyle.blue, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun BatmanScreenBody(onAction: (JSONObject) -> Unit, onClose: () -> Unit) {
    val raw = BatmanStore.raw
    val context = LocalContext.current
    val cases = raw.rows("cases")
    val records = raw.rows("records")
    val reports = raw.rows("reports")
    val saved = raw.rows("saved")
    val web = raw.obj("web")
    val analysis = raw.obj("analysis")
    val sharedCase = raw.obj("sharedCase")

    var route by remember { mutableStateOf<BatmanRoute>(BatmanRoute.Home) }
    val stack = remember { mutableStateListOf<BatmanRoute>() }
    var dismissedNotice by remember { mutableStateOf(0) }
    var dialog by remember { mutableStateOf<String?>(null) }

    fun go(next: BatmanRoute) {
        if (next == route) return
        stack.add(route)
        route = next
    }

    fun back(): Boolean {
        if (stack.isNotEmpty()) {
            route = stack.removeAt(stack.lastIndex)
            return true
        }
        if (route != BatmanRoute.Home) {
            route = BatmanRoute.Home
            return true
        }
        return false
    }

    SideEffect {
        BatmanUi.onBack = {
            if (stack.isNotEmpty()) {
                route = stack.removeAt(stack.lastIndex)
                true
            } else if (route != BatmanRoute.Home) {
                route = BatmanRoute.Home
                true
            } else {
                false
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose { BatmanUi.onBack = null }
    }

    val openCaseId = raw.str("openCaseId")
    var handledOpenCase by remember { mutableStateOf("") }
    LaunchedEffect(openCaseId) {
        if (openCaseId.isNotBlank() && openCaseId != handledOpenCase) {
            handledOpenCase = openCaseId
            stack.clear()
            route = BatmanRoute.Workspace(openCaseId)
        }
    }
    LaunchedEffect(cases) {
        val current = route
        if (current is BatmanRoute.Workspace && cases.none { it.str("id") == current.caseId }) {
            stack.clear()
            route = BatmanRoute.Home
        }
    }

    val title = when (route) {
        BatmanRoute.Home -> "Batman Mode"
        BatmanRoute.Search -> "Search records"
        is BatmanRoute.RecordDetail -> "Record"
        is BatmanRoute.ChooseCase -> "Add to case"
        is BatmanRoute.Workspace -> cases.firstOrNull { it.str("id") == (route as BatmanRoute.Workspace).caseId }?.str("title")?.ifBlank { "Case" } ?: "Case"
        is BatmanRoute.AddEvidence -> "Add evidence"
        BatmanRoute.WebSearch -> "Web search"
        BatmanRoute.Reports -> "Reports"
    }

    GoodScreen(
        topBar = {
            GoodTopBar(
                title = title,
                subtitle = when (route) {
                    BatmanRoute.Home -> "${cases.size} cases · ${records.size} records"
                    BatmanRoute.Search -> "${records.size} indexed records"
                    else -> ""
                },
                leading = {
                    BatmanBackButton(if (route == BatmanRoute.Home) "Close Batman Mode" else "Back") {
                        if (route == BatmanRoute.Home) onClose() else back()
                    }
                },
                trailing = { GoodDoneButton("Done") { onClose() } },
            )
        },
        bottomBar = {
            GoodTabBar(selectedId = "batman") { tab ->
                GoodRoutes.route(JSONObject().put("path", tab.path))
            }
        },
    ) {
        val notice = raw.obj("notice")
        val noticeSeq = notice?.num("seq")?.toInt() ?: 0
        if (notice != null && notice.str("text").isNotBlank() && noticeSeq > dismissedNotice) {
            val error = notice.str("tone") == "error"
            val tint = if (error) GoodStyle.red else GoodStyle.amber
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tint.copy(alpha = 0.16f))
                    .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    if (error) goodIcon("warning") else goodIcon("info"),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    notice.str("text"),
                    fontSize = goodSp(13f),
                    fontWeight = FontWeight.Medium,
                    color = if (error) GoodStyle.red else GoodStyle.ink,
                    maxLines = 3,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { dismissedNotice = noticeSeq }, modifier = Modifier.size(34.dp)) {
                    Icon(goodIcon("close"), contentDescription = "Dismiss message", tint = if (error) GoodStyle.red else GoodStyle.ink, modifier = Modifier.size(14.dp))
                }
            }
        }

        AnimatedContent(
            targetState = route,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                (fadeIn(tween(200)) + scaleIn(initialScale = 0.985f, animationSpec = tween(200))) togetherWith fadeOut(tween(200))
            },
            label = "batman-route",
        ) { current ->
            when (current) {
            BatmanRoute.Home -> BatmanHomeContent(
                cases = cases,
                records = records,
                reports = reports,
                saved = saved,
                onAction = onAction,
                onNewCase = { dialog = "newCase" },
                onSearch = { go(BatmanRoute.Search) },
                onWebSearch = { go(BatmanRoute.WebSearch) },
                onReports = { go(BatmanRoute.Reports) },
                onOpenCase = { go(BatmanRoute.Workspace(it)) },
                onOpenRecord = { go(BatmanRoute.RecordDetail(it)) },
            )
            BatmanRoute.Search -> BatmanSearchContent(records, onPick = { go(BatmanRoute.RecordDetail(it)) })
            is BatmanRoute.RecordDetail -> BatmanRecordContent(
                record = current.record,
                cases = cases,
                onAddToCase = { go(BatmanRoute.ChooseCase(current.record)) },
                onOpenCase = { go(BatmanRoute.Workspace(it)) },
            )
            is BatmanRoute.ChooseCase -> BatmanChooseCaseContent(
                record = current.record,
                cases = cases,
                onAction = onAction,
                onAdded = { caseId ->
                    stack.clear()
                    route = BatmanRoute.Workspace(caseId)
                },
                onCreate = { titleText -> dialog = "createWithTitle" },
            )
            is BatmanRoute.Workspace -> {
                val caseDoc = cases.firstOrNull { it.str("id") == current.caseId }
                if (caseDoc == null) {
                    Text("This case is no longer open.", modifier = Modifier.padding(16.dp))
                } else {
                    BatmanWorkspaceContent(
                        caseDoc = caseDoc,
                        analysis = analysis,
                        sharedCase = sharedCase,
                        context = context,
                        onAction = onAction,
                        onAddEvidence = { go(BatmanRoute.AddEvidence(current.caseId)) },
                        onBackHome = {
                            stack.clear()
                            route = BatmanRoute.Home
                        },
                    )
                }
            }
            is BatmanRoute.AddEvidence -> {
                val caseDoc = cases.firstOrNull { it.str("id") == current.caseId }
                if (caseDoc == null) {
                    Text("This case is no longer open.", modifier = Modifier.padding(16.dp))
                } else {
                    BatmanAddEvidenceContent(
                        caseDoc = caseDoc,
                        records = records,
                        saved = saved,
                        onAction = onAction,
                        onDone = { if (!back()) route = BatmanRoute.Workspace(current.caseId) },
                    )
                }
            }
            BatmanRoute.WebSearch -> BatmanWebSearchContent(
                web = web,
                onAction = onAction,
                onAddHit = { hit -> go(BatmanRoute.ChooseCase(recordFromWebHit(hit))) },
            )
            BatmanRoute.Reports -> BatmanReportsContent(reports, onAction)
            }
        }
    }

    when (dialog) {
        "newCase" -> BatmanNewCaseSheet(
            initialTitle = "",
            initialDescription = "",
            titleText = "New case",
            onDismiss = { dialog = null },
            onSave = { caseTitle, description ->
                batmanAction("createCase", onAction) { it.put("title", caseTitle).put("description", description) }
                dialog = null
            },
        )
        "createWithTitle" -> {
            val record = (route as? BatmanRoute.ChooseCase)?.record
            if (record != null) {
                BatmanNewCaseSheet(
                    initialTitle = record.str("title"),
                    initialDescription = "",
                    titleText = "New case with this item",
                    onDismiss = { dialog = null },
                    onSave = { caseTitle, _ ->
                        batmanAction("createCase", onAction) { it.put("title", caseTitle).put("record", record) }
                        dialog = null
                    },
                )
            }
        }
    }
}

/** iOS BatmanNewCaseView: a half sheet with the title field and Create. */
@Composable
private fun BatmanNewCaseSheet(
    initialTitle: String,
    initialDescription: String,
    titleText: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var title by remember { mutableStateOf(initialTitle) }
    var description by remember { mutableStateOf(initialDescription) }
    GoodBottomSheet(title = titleText, heightFraction = 0.56f, onDismiss = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
            GoodPrimaryButton("Create case", Modifier.fillMaxWidth(), enabled = title.trim().isNotEmpty()) {
                onSave(title.trim().ifBlank { "Untitled case" }, description.trim())
            }
        }
    }
}

@Composable
private fun BatmanHomeContent(
    cases: List<JSONObject>,
    records: List<JSONObject>,
    reports: List<JSONObject>,
    saved: List<JSONObject>,
    onAction: (JSONObject) -> Unit,
    onNewCase: () -> Unit,
    onSearch: () -> Unit,
    onWebSearch: () -> Unit,
    onReports: () -> Unit,
    onOpenCase: (String) -> Unit,
    onOpenRecord: (JSONObject) -> Unit,
) {
    // iOS BatmanHomeView: the start card or your cases, then five actions.
    val pendingReports = reports.count { !it.flag("reviewed") }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (cases.isEmpty()) {
            item(key = "batman-start") {
                GoodGroupCard {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Start with a case", fontSize = goodSp(18f), fontWeight = FontWeight.Bold, color = GoodStyle.ink)
                        Text(
                            "Name what you are investigating, then add records, saved items, web results and notes. Link what relates, ask ThielBot to read it, and write a report you can share.",
                            fontSize = goodSp(13f),
                            color = GoodStyle.dim,
                        )
                    }
                }
            }
        } else {
            item(key = "batman-cases-head") {
                Text("Your cases", fontSize = goodSp(13f), fontWeight = FontWeight.SemiBold, color = GoodStyle.dim)
            }
            items(cases.size, key = { index -> "case-${cases[index].str("id").ifBlank { index.toString() }}" }) { index ->
                val caseDoc = cases[index]
                val nodeCount = caseDoc.rows("nodes").size
                val edgeCount = caseDoc.rows("edges").size
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 62.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(GoodStyle.card)
                        .border(1.dp, GoodStyle.line, RoundedCornerShape(14.dp))
                        .clickable { onOpenCase(caseDoc.str("id")) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(goodIcon("folder"), contentDescription = null, tint = GoodStyle.blue, modifier = Modifier.size(18.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            caseDoc.str("title").ifBlank { "Untitled case" },
                            fontSize = goodSp(16f),
                            fontWeight = FontWeight.SemiBold,
                            color = GoodStyle.ink,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "$nodeCount item${if (nodeCount == 1) "" else "s"} · $edgeCount link${if (edgeCount == 1) "" else "s"} · ${goodWhen(caseDoc.num("updatedAtMs").toLong())}",
                            fontSize = goodSp(12f),
                            color = GoodStyle.dim,
                        )
                    }
                    if (caseDoc.str("visibility") == "public") GoodPill("Shared")
                    Icon(goodIcon("chevronRight"), contentDescription = null, tint = GoodStyle.dim, modifier = Modifier.size(12.dp))
                }
            }
        }
        item(key = "batman-actions") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GoodPrimaryButton("New case", Modifier.fillMaxWidth(), icon = goodIcon("plusCircle")) { onNewCase() }
                GoodSecondaryButton("Search records", Modifier.fillMaxWidth(), icon = goodIcon("search")) { onSearch() }
                GoodSecondaryButton("Web search", Modifier.fillMaxWidth(), icon = goodIcon("globe")) { onWebSearch() }
                GoodSecondaryButton("Ask ThielBot", Modifier.fillMaxWidth(), icon = goodIcon("sparkles")) { batmanAction("thielbot", onAction) }
                GoodSecondaryButton(
                    if (pendingReports > 0) "Reports · $pendingReports need a look" else "Reports",
                    Modifier.fillMaxWidth(),
                    icon = goodIcon("doc"),
                ) { onReports() }
            }
        }
        if (saved.isNotEmpty()) {
            item(key = "batman-saved-head") { GoodSectionTitle("Saved items", trailing = saved.size.toString()) }
            items(saved.take(12).size, key = { index -> "saved-${saved[index].str("id").ifBlank { index.toString() }}" }) { index ->
                val item = saved[index]
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(GoodStyle.card)
                        .border(1.dp, GoodStyle.line, RoundedCornerShape(4.dp))
                        .clickable { onOpenRecord(item) }
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(kindLabel(item.str("kind")), fontSize = goodSp(11f), color = GoodStyle.blue, fontWeight = FontWeight.Bold)
                    Text(item.str("title"), fontWeight = FontWeight.SemiBold, fontSize = goodSp(14f), color = GoodStyle.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (item.str("summary").isNotBlank()) {
                        Text(item.str("summary"), fontSize = goodSp(12f), color = GoodStyle.dim, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        item(key = "batman-counts") {
            Text(
                "${cases.size} cases · ${records.size} records · ${saved.size} saved",
                fontSize = goodSp(12f),
                color = GoodStyle.dim,
            )
        }
    }
}

@Composable
private fun BatmanStat(label: String, value: Int, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value.toString(), fontWeight = FontWeight.Bold, fontSize = goodSp(20f))
            Text(label, fontSize = goodSp(11.5f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun BatmanSearchContent(records: List<JSONObject>, onPick: (JSONObject) -> Unit) {
    var query by remember { mutableStateOf("") }
    var focus by remember { mutableStateOf("everything") }
    val focuses = listOf("everything" to "Everything", "people" to "People", "events" to "Events", "news" to "News")
    fun matches(record: JSONObject): Boolean {
        val kind = record.str("kind")
        val inFocus = when (focus) {
            "people" -> kind == "person" || kind == "org"
            "events" -> kind == "event" || kind == "signal"
            "news" -> kind == "article" || kind == "xpost"
            else -> true
        }
        if (!inFocus) return false
        val q = query.trim().lowercase(Locale.US)
        if (q.isEmpty()) return true
        return listOf(record.str("title"), record.str("summary"), record.str("source"), record.strs("tags").joinToString(" "), kind)
            .any { it.lowercase(Locale.US).contains(q) }
    }
    val found = records.filter { matches(it) }.take(80)
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            GoodSearchField(value = query, placeholder = "Search titles, sources and tags", onValueChange = { query = it }, onClear = { query = "" })
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                focuses.forEach { (id, label) -> FilterChip(selected = focus == id, onClick = { focus = id }, label = { Text(label, fontSize = goodSp(12.5f)) }) }
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (found.isEmpty()) {
                item(key = "search-empty") {
                    Text("No records match.", fontSize = goodSp(13f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(found.size, key = { index -> "record-${found[index].str("id").ifBlank { index.toString() }}" }) { index ->
                val record = found[index]
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().clickable { onPick(record) },
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(kindLabel(record.str("kind")), fontSize = goodSp(10.5f), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(record.str("source"), fontSize = goodSp(11f), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(record.str("title"), fontWeight = FontWeight.SemiBold, fontSize = goodSp(14f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (record.str("summary").isNotBlank()) {
                            Text(record.str("summary"), fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BatmanRecordContent(
    record: JSONObject,
    cases: List<JSONObject>,
    onAddToCase: () -> Unit,
    onOpenCase: (String) -> Unit,
) {
    val context = LocalContext.current
    val key = recordKey(record)
    val inCases = cases.filter { caseDoc -> caseDoc.rows("nodes").any { nodeKey(it) == key } }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(kindLabel(record.str("kind")), fontSize = goodSp(11f), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text(record.str("title"), fontWeight = FontWeight.Bold, fontSize = goodSp(17f))
                if (record.str("summary").isNotBlank()) {
                    Text(record.str("summary"), fontSize = goodSp(13.5f))
                }
                if (record.str("source").isNotBlank()) DetailRow("Source", record.str("source"))
                val time = record.num("t").toLong()
                if (time > 0) DetailRow("Time", goodShortTime(time))
                val lat = record.numOrNull("lat")
                val lon = record.numOrNull("lon")
                if (lat != null && lon != null) DetailRow("Place", "%.4f, %.4f".format(Locale.US, lat, lon))
                val tags = record.strs("tags")
                if (tags.isNotEmpty()) DetailRow("Tags", tags.joinToString(", "))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GoodPrimaryButton("Add to case", Modifier.weight(1f)) { onAddToCase() }
            if (record.str("url").isNotBlank()) {
                GoodSecondaryButton("Open link", Modifier.weight(1f)) { openExternal(context, record.str("url")) }
            }
        }
        if (inCases.isNotEmpty()) {
            GoodSectionTitle("In these cases")
            inCases.forEach { caseDoc ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().clickable { onOpenCase(caseDoc.str("id")) },
                ) {
                    Text(caseDoc.str("title").ifBlank { "Untitled case" }, fontWeight = FontWeight.SemiBold, fontSize = goodSp(14f), modifier = Modifier.padding(12.dp))
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column {
        Text(label, fontSize = goodSp(11f), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = goodSp(13.5f))
    }
}

@Composable
private fun BatmanChooseCaseContent(
    record: JSONObject,
    cases: List<JSONObject>,
    onAction: (JSONObject) -> Unit,
    onAdded: (String) -> Unit,
    onCreate: (String) -> Unit,
) {
    val key = recordKey(record)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "choose-head") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(record.str("title"), fontWeight = FontWeight.SemiBold, fontSize = goodSp(15f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (record.str("summary").isNotBlank()) {
                    Text(record.str("summary"), fontSize = goodSp(12.5f), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        item(key = "choose-new") {
            GoodPrimaryButton("New case with this item", Modifier.fillMaxWidth()) { onCreate(record.str("title")) }
        }
        if (cases.isEmpty()) {
            item(key = "choose-empty") {
                Text("No cases yet. Create one above.", fontSize = goodSp(13f), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(cases.size, key = { index -> "choose-${cases[index].str("id").ifBlank { index.toString() }}" }) { index ->
            val caseDoc = cases[index]
            val added = caseDoc.rows("nodes").any { nodeKey(it) == key }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().clickable(enabled = !added) {
                    batmanAction("addRecord", onAction) {
                        it.put("caseId", caseDoc.str("id"))
                        it.put("record", record)
                    }
                    onAdded(caseDoc.str("id"))
                },
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(caseDoc.str("title").ifBlank { "Untitled case" }, fontWeight = FontWeight.SemiBold, fontSize = goodSp(14f))
                        Text("${caseDoc.rows("nodes").size} items", fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(if (added) "Added" else "Add", fontWeight = FontWeight.SemiBold, fontSize = goodSp(13f), color = if (added) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun batmanEdgeColor(type: String): Color = when (type) {
    "supports" -> GoodStyle.green
    "contradicts" -> GoodStyle.red
    "mentions" -> GoodStyle.blue
    "located-at" -> GoodStyle.amber
    "part-of" -> GoodStyle.violet
    "leads-to" -> GoodStyle.blueDeep
    "same-as" -> GoodStyle.violet
    else -> GoodStyle.dim
}

@Composable
private fun BatmanWorkspaceContent(
    caseDoc: JSONObject,
    analysis: JSONObject?,
    sharedCase: JSONObject?,
    context: Context,
    onAction: (JSONObject) -> Unit,
    onAddEvidence: () -> Unit,
    onBackHome: () -> Unit,
) {
    val caseId = caseDoc.str("id")
    val nodes = caseDoc.rows("nodes")
    val edges = caseDoc.rows("edges")
    val byId = nodes.associateBy { it.str("id") }
    var tab by remember(caseId) { mutableIntStateOf(0) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var selectedNode by remember { mutableStateOf<String?>(null) }
    var linkEdgeId by remember { mutableStateOf<String?>(null) }
    var linkFrom by remember { mutableStateOf<String?>(null) }
    var question by remember(caseId) { mutableStateOf("") }
    var reportText by remember(caseId) { mutableStateOf(caseDoc.obj("report")?.str("body") ?: "") }
    var reportSynced by remember(caseId) { mutableStateOf(caseDoc.obj("report")?.str("body") ?: "") }
    var showMap by remember { mutableStateOf(false) }
    var evidenceQuery by remember { mutableStateOf("") }
    val isShared = caseDoc.str("visibility") == "public"
    val shareLink = sharedCase?.takeIf { it.str("id") == caseId }?.str("url").orEmpty()

    // A report body saved elsewhere (another device, another screen) resets the draft.
    val incomingReport = caseDoc.obj("report")?.str("body") ?: ""
    if (incomingReport != reportSynced) {
        reportSynced = incomingReport
        reportText = incomingReport
    }

    val located = nodes.any { it.numOrNull("lat") != null && it.numOrNull("lon") != null }

    if (showMap) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GoodSecondaryButton("‹ Evidence", Modifier) { showMap = false }
                Text(
                    "Case map",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = goodSp(15f),
                    modifier = Modifier.weight(1f),
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                BatmanCaseMap(
                    nodes = nodes,
                    edges = edges,
                    onNode = { nodeId ->
                        showMap = false
                        selectedNode = nodeId
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                if (!located) {
                    Text(
                        "No items in this case carry a place yet.",
                        fontSize = goodSp(13f),
                        modifier = Modifier.align(Alignment.Center).padding(16.dp),
                    )
                }
            }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GoodGroupCard {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    caseDoc.str("title").ifBlank { "Case" },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = goodSp(22f),
                                    color = GoodStyle.ink,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (caseDoc.str("description").isNotBlank()) {
                                    Text(
                                        caseDoc.str("description"),
                                        fontSize = goodSp(13f),
                                        color = GoodStyle.dim,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    "${nodes.size} item${if (nodes.size == 1) "" else "s"} · ${edges.size} link${if (edges.size == 1) "" else "s"}" +
                                        if (isShared) " · shared" else "",
                                    fontSize = goodSp(12f),
                                    color = GoodStyle.dim,
                                )
                            }
                            Box {
                                GoodBarButton("", "Case actions", icon = goodIcon("ellipsis")) { menuOpen = true }
                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                    DropdownMenuItem(
                                        text = { Text("Edit case", fontSize = goodSp(14f)) },
                                        leadingIcon = { Icon(goodIcon("pencil"), contentDescription = null, modifier = Modifier.size(18.dp)) },
                                        onClick = { menuOpen = false; dialog = "editCase" },
                                    )
                                    if (isShared) {
                                        DropdownMenuItem(
                                            text = { Text("Share link", fontSize = goodSp(14f)) },
                                            leadingIcon = { Icon(goodIcon("link"), contentDescription = null, modifier = Modifier.size(18.dp)) },
                                            onClick = {
                                                menuOpen = false
                                                if (shareLink.isNotBlank()) openExternal(context, shareLink, "Shared case")
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Stop sharing", fontSize = goodSp(14f)) },
                                            leadingIcon = { Icon(goodIcon("lock"), contentDescription = null, modifier = Modifier.size(18.dp)) },
                                            onClick = {
                                                menuOpen = false
                                                batmanAction("setCaseShare", onAction) { it.put("caseId", caseId).put("visible", false) }
                                            },
                                        )
                                    } else {
                                        DropdownMenuItem(
                                            text = { Text("Share read-only link", fontSize = goodSp(14f)) },
                                            leadingIcon = { Icon(goodIcon("link"), contentDescription = null, modifier = Modifier.size(18.dp)) },
                                            onClick = {
                                                menuOpen = false
                                                batmanAction("setCaseShare", onAction) { it.put("caseId", caseId).put("visible", true) }
                                            },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Delete case", fontSize = goodSp(14f), color = GoodStyle.red) },
                                        leadingIcon = { Icon(goodIcon("trash"), contentDescription = null, tint = GoodStyle.red, modifier = Modifier.size(18.dp)) },
                                        onClick = { menuOpen = false; dialog = "deleteCase" },
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GoodPrimaryButton("Add evidence", Modifier.weight(1f), icon = goodIcon("plusCircle")) { onAddEvidence() }
                            GoodSecondaryButton("Ask ThielBot", Modifier.weight(1f), icon = goodIcon("sparkles")) { tab = 3 }
                        }
                    }
                }
                GoodSegmentedBar(
                    items = listOf("Evidence", "Links", "Timeline", "Analysis", "Report"),
                    selection = tab,
                ) { tab = it }
            }

            when (tab) {
                0 -> {
                    val needle = evidenceQuery.trim().lowercase()
                    val shown = nodes.reversed().filter { node ->
                        needle.isEmpty() ||
                            "${node.str("title")} ${node.str("summary")} ${node.str("note")} ${node.str("source")}"
                                .lowercase()
                                .contains(needle)
                    }
                    if (nodes.count { it.str("summary").isNotBlank() || it.str("title").isNotBlank() } > 6) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 4.dp)) {
                            GoodSearchField(
                                value = evidenceQuery,
                                placeholder = "Search this case",
                                onValueChange = { evidenceQuery = it },
                                onClear = { evidenceQuery = "" },
                            )
                        }
                    }
                    if (located) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 6.dp)) {
                            GoodSecondaryButton("Map", Modifier.fillMaxWidth()) { showMap = true }
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (nodes.isEmpty()) {
                            item(key = "ws-empty") {
                                Text(
                                    "No evidence yet. Add a record from the index, something you saved, a web result or a note.",
                                    fontSize = goodSp(13f),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else if (shown.isEmpty()) {
                            item(key = "ws-no-match") {
                                Text("No items match that search.", fontSize = goodSp(13f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        items(shown.size, key = { index -> "node-${shown[index].str("id").ifBlank { index.toString() }}" }) { index ->
                            val node = shown[index]
                            val nodeId = node.str("id")
                            val links = edges.count { it.str("from") == nodeId || it.str("to") == nodeId }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth().clickable { selectedNode = nodeId },
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            kindLabel(node.str("kind")).uppercase(Locale.US),
                                            fontSize = goodSp(10f),
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Spacer(Modifier.weight(1f))
                                        if (links > 0) {
                                            Text(
                                                "$links link${if (links == 1) "" else "s"}",
                                                fontSize = goodSp(11f),
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    Text(
                                        node.str("title").ifBlank { "Item" },
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = goodSp(15f),
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val summary = node.str("summary").ifBlank { node.str("note") }
                                    if (summary.isNotBlank()) {
                                        Text(
                                            summary,
                                            fontSize = goodSp(12f),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    val t = node.num("t").toLong()
                                    val meta = listOf(node.str("source"), if (t > 0) goodShortTime(t) else "").filter { it.isNotBlank() }.joinToString(" · ")
                                    if (meta.isNotBlank()) {
                                        Text(meta, fontSize = goodSp(11f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        item(key = "ws-add-end") {
                            GoodPrimaryButton("Add evidence", Modifier.fillMaxWidth()) { onAddEvidence() }
                        }
                    }
                }
                1 -> LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (nodes.size < 2) {
                        item(key = "links-need") {
                            Text("Add at least two items before linking them.", fontSize = goodSp(13f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (edges.isEmpty()) {
                        item(key = "links-empty") {
                            Text(
                                "No links yet. Link two items to show what supports or contradicts what.",
                                fontSize = goodSp(13f),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(edges.size, key = { index -> "edge-${edges[index].str("id").ifBlank { index.toString() }}" }) { index ->
                        val edge = edges[index]
                        val from = byId[edge.str("from")]?.str("title") ?: "Item"
                        val to = byId[edge.str("to")]?.str("title") ?: "Item"
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth().clickable {
                                linkEdgeId = edge.str("id")
                                linkFrom = null
                                dialog = "link"
                            },
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(from, fontWeight = FontWeight.SemiBold, fontSize = goodSp(13.5f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text(if (edge.str("direction") == "undirected") "↔" else "→", fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(to, fontWeight = FontWeight.SemiBold, fontSize = goodSp(13.5f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        edgeLabel(edge.str("type")),
                                        fontSize = goodSp(11f),
                                        fontWeight = FontWeight.Bold,
                                        color = batmanEdgeColor(edge.str("type")),
                                    )
                                    Text(
                                        "${(edge.num("confidence") * 100).toInt()}%",
                                        fontSize = goodSp(11f),
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (edge.str("direction") == "undirected") {
                                        Text("Both ways", fontSize = goodSp(11f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                if (edge.str("note").isNotBlank()) {
                                    Text(edge.str("note"), fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    item(key = "links-add-end") {
                        GoodPrimaryButton("Add link", Modifier.fillMaxWidth(), enabled = nodes.size >= 2) {
                            linkEdgeId = null
                            linkFrom = null
                            dialog = "link"
                        }
                    }
                }
                2 -> {
                    val dated = nodes.filter { it.num("t") > 0 }.sortedBy { it.num("t") }
                    val undated = nodes.filter { it.num("t") <= 0 }
                    val yearFormat = remember { java.text.SimpleDateFormat("yyyy", Locale.US) }
                    val grouped = dated.groupBy { yearFormat.format(java.util.Date(it.num("t").toLong())) }
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (dated.isEmpty()) {
                            item(key = "timeline-empty") {
                                Text("None of these items carry a date.", fontSize = goodSp(13f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        grouped.keys.sorted().forEach { year ->
                            item(key = "year-$year") {
                                Text(year, fontWeight = FontWeight.Bold, fontSize = goodSp(22f), color = GoodStyle.ink, modifier = Modifier.padding(top = 4.dp))
                            }
                            val rows = grouped[year].orEmpty()
                            items(rows.size, key = { index -> "timeline-${rows[index].str("id").ifBlank { index.toString() }}" }) { index ->
                                val node = rows[index]
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth().clickable { selectedNode = node.str("id") },
                                ) {
                                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Column(Modifier.weight(1f)) {
                                            Text(goodShortTime(node.num("t").toLong()), fontSize = goodSp(11f), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                                            Text(node.str("title"), fontWeight = FontWeight.SemiBold, fontSize = goodSp(14f), maxLines = 3, overflow = TextOverflow.Ellipsis)
                                            Text(kindLabel(node.str("kind")), fontSize = goodSp(11f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Text("›", fontSize = goodSp(14f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        if (undated.isNotEmpty()) {
                            item(key = "timeline-undated") {
                                Text("No date", fontWeight = FontWeight.Bold, fontSize = goodSp(18f), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                            }
                            items(undated.size, key = { index -> "timeline-undated-${undated[index].str("id").ifBlank { index.toString() }}" }) { index ->
                                val node = undated[index]
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth().clickable { selectedNode = node.str("id") },
                                ) {
                                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Column(Modifier.weight(1f)) {
                                            Text(node.str("title"), fontWeight = FontWeight.SemiBold, fontSize = goodSp(14f), maxLines = 3, overflow = TextOverflow.Ellipsis)
                                            Text(kindLabel(node.str("kind")), fontSize = goodSp(11f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Text("›", fontSize = goodSp(14f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
                3 -> BatmanAskTab(
                    caseDoc = caseDoc,
                    analysis = analysis,
                    question = question,
                    onQuestion = { question = it },
                    onAction = onAction,
                )
                else -> Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        caseDoc.obj("report")?.str("title")?.ifBlank { caseDoc.str("title") } ?: caseDoc.str("title"),
                        fontWeight = FontWeight.Bold,
                        fontSize = goodSp(17f),
                    )
                    Text(
                        "${nodes.size} items · ${edges.size} links · ${goodWhen(caseDoc.num("updatedAtMs").toLong())}",
                        fontSize = goodSp(12f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = reportText,
                        onValueChange = { reportText = it },
                        label = { Text("Report body") },
                        modifier = Modifier.fillMaxWidth().height(220.dp),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoodPrimaryButton("Save report", Modifier.weight(1f), enabled = !caseDoc.flag("busy") && reportText != incomingReport) {
                            batmanAction("updateCase", onAction) { it.put("caseId", caseId).put("reportBody", reportText) }
                        }
                        GoodSecondaryButton("Share report", Modifier.weight(1f)) {
                            shareBatmanReport(context, caseDoc, nodes, edges, reportText)
                        }
                    }
                    Text("Share writes a Markdown file to the share sheet.", fontSize = goodSp(11.5f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    val node = selectedNode?.let { byId[it] }
    if (node != null) {
        AlertDialog(
            onDismissRequest = { selectedNode = null },
            title = { Text(kindLabel(node.str("kind"))) },
            text = {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(node.str("title"), fontWeight = FontWeight.Bold, fontSize = goodSp(15f))
                    if (node.str("summary").isNotBlank()) Text(node.str("summary"), fontSize = goodSp(13f))
                    if (node.str("note").isNotBlank() && node.str("note") != node.str("summary")) {
                        DetailRow("Note", node.str("note"))
                    }
                    if (node.str("source").isNotBlank()) DetailRow("Source", node.str("source"))
                    val t = node.num("t").toLong()
                    if (t > 0) DetailRow("Time", goodShortTime(t))
                    val lat = node.numOrNull("lat")
                    val lon = node.numOrNull("lon")
                    if (lat != null && lon != null) DetailRow("Place", "%.4f, %.4f".format(Locale.US, lat, lon))
                    val confidence = node.numOrNull("confidence")
                    if (confidence != null) DetailRow("Confidence", "${(confidence * 100).toInt()}%")
                    val tags = node.strs("tags")
                    if (tags.isNotEmpty()) DetailRow("Tags", tags.joinToString(", "))
                    if (node.str("url").isNotBlank()) {
                        GoodSecondaryButton("Open link", Modifier.fillMaxWidth()) { openExternal(context, node.str("url"), node.str("title")) }
                    }
                    if (nodes.size >= 2) {
                        GoodSecondaryButton("Link from this item", Modifier.fillMaxWidth()) {
                            linkEdgeId = null
                            linkFrom = node.str("id")
                            selectedNode = null
                            dialog = "link"
                        }
                    }
                    GoodSecondaryButton("Delete item", Modifier.fillMaxWidth()) {
                        batmanAction("removeNode", onAction) { it.put("caseId", caseId).put("nodeId", node.str("id")) }
                        selectedNode = null
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selectedNode = null }) { Text("Close") } },
        )
    }

    when (dialog) {
        "editCase" -> BatmanCaseDialog(
            initialTitle = caseDoc.str("title"),
            initialDescription = caseDoc.str("description"),
            titleText = "Edit case",
            onDismiss = { dialog = null },
            onSave = { nextTitle, nextDescription ->
                batmanAction("updateCase", onAction) {
                    it.put("caseId", caseId).put("title", nextTitle).put("description", nextDescription)
                }
                dialog = null
            },
        )
        "deleteCase" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Delete this case?") },
            text = { Text("The case, its items and its links are removed from this account. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    batmanAction("deleteCase", onAction) { it.put("caseId", caseId) }
                    dialog = null
                    onBackHome()
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Keep") } },
        )
        "link" -> BatmanLinkDialog(
            nodes = nodes,
            edge = linkEdgeId?.let { id -> edges.firstOrNull { it.str("id") == id } },
            presetFrom = linkFrom,
            onDismiss = { dialog = null },
            onSave = { fromId, toId, edgeType, directed, confidence, note ->
                if (linkEdgeId != null) {
                    val patch = JSONObject()
                        .put("type", edgeType)
                        .put("direction", if (directed) "directed" else "undirected")
                        .put("confidence", confidence)
                        .put("note", note)
                    batmanAction("updateEdge", onAction) {
                        it.put("caseId", caseId).put("edgeId", linkEdgeId).put("patch", patch.put("type", edgeType))
                        it.put("patchType", edgeType)
                    }
                } else {
                    batmanAction("addEdge", onAction) {
                        it.put("caseId", caseId)
                        it.put("from", fromId)
                        it.put("to", toId)
                        it.put("edgeType", edgeType)
                        it.put("direction", if (directed) "directed" else "undirected")
                        it.put("confidence", confidence)
                        it.put("note", note)
                    }
                }
                dialog = null
            },
            onDelete = linkEdgeId?.let { id ->
                {
                    batmanAction("removeEdge", onAction) { it.put("caseId", caseId).put("edgeId", id) }
                    dialog = null
                }
            },
        )
    }
}

@Composable
private fun BatmanAskTab(
    caseDoc: JSONObject,
    analysis: JSONObject?,
    question: String,
    onQuestion: (String) -> Unit,
    onAction: (JSONObject) -> Unit,
) {
    val caseId = caseDoc.str("id")
    val current = analysis?.takeIf { it.str("caseId") == caseId }
    val notes = caseDoc.rows("aiNotes").takeLast(5).reversed()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            "ThielBot reads the items and links in this case and answers with what connects, what contradicts and what is missing.",
            fontSize = goodSp(13f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = question,
            onValueChange = onQuestion,
            label = { Text("Question (optional)") },
            placeholder = { Text("What connects these items, and what contradicts?") },
            modifier = Modifier.fillMaxWidth(),
        )
        GoodPrimaryButton(
            if (current?.flag("busy") == true) "Reading the case…" else "Ask ThielBot",
            Modifier.fillMaxWidth(),
            enabled = current?.flag("busy") != true && caseDoc.rows("nodes").size >= 2,
        ) {
            batmanAction("analyzeCase", onAction) { it.put("caseId", caseId).put("question", question.trim()) }
        }
        if (caseDoc.rows("nodes").size < 2) {
            Text("Add at least two items before ThielBot can read the case.", fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (current?.str("error")?.isNotBlank() == true) {
            Text(current.str("error"), fontSize = goodSp(13f), color = MaterialTheme.colorScheme.error)
        }
        val answer = current?.obj("answer")
        if (answer != null) {
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (answer.str("narrative").isNotBlank()) {
                        Text("Narrative", fontSize = goodSp(11f), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(answer.str("narrative"), fontSize = goodSp(14f))
                    }
                    val connections = answer.rows("connections")
                    if (connections.isNotEmpty()) {
                        Text("Connections", fontSize = goodSp(11f), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary)
                        connections.forEach { claim -> ClaimLine(claim, caseDoc) }
                    }
                    val contradictions = answer.rows("contradictions")
                    if (contradictions.isNotEmpty()) {
                        Text("Contradictions", fontSize = goodSp(11f), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                        contradictions.forEach { claim -> ClaimLine(claim, caseDoc) }
                    }
                    val gaps = answer.strs("gaps")
                    if (gaps.isNotEmpty()) {
                        Text("What is missing", fontSize = goodSp(11f), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                        gaps.forEach { gap -> Text("· $gap", fontSize = goodSp(13f)) }
                    }
                    Text(
                        "Confidence ${(answer.num("confidence") * 100).toInt()}% · ${if (answer.str("source") == "arithmetic") "Counted from the case" else "Read by ThielBot"}",
                        fontSize = goodSp(11f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (notes.isNotEmpty()) {
            Text("Saved notes", fontSize = goodSp(13f), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            notes.forEach { note ->
                val result = note.obj("result")
                val narrative = result?.str("narrative")?.ifBlank { note.str("narrative") } ?: note.str("narrative")
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (note.str("prompt").isNotBlank()) {
                            Text(note.str("prompt"), fontSize = goodSp(12f), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (narrative.isNotBlank()) Text(narrative, fontSize = goodSp(13f))
                        Text(goodWhen(note.num("createdAtMs").toLong()), fontSize = goodSp(11f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun ClaimLine(claim: JSONObject, caseDoc: JSONObject) {
    val text = claim.str("text").ifBlank { claim.str("claim").ifBlank { claim.str("summary") } }
    if (text.isBlank()) return
    val nodes = claim.strs("nodeIds").ifEmpty { claim.strs("nodes") }
    val titles = nodes.mapNotNull { id -> caseDoc.rows("nodes").firstOrNull { it.str("id") == id }?.str("title") }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("· $text", fontSize = goodSp(13f))
        if (titles.isNotEmpty()) {
            Text(titles.joinToString(" · "), fontSize = goodSp(11f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val confidence = claim.numOrNull("confidence")
        if (confidence != null) {
            Text("${(confidence * 100).toInt()}%", fontSize = goodSp(11f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun BatmanAddEvidenceContent(
    caseDoc: JSONObject,
    records: List<JSONObject>,
    saved: List<JSONObject>,
    onAction: (JSONObject) -> Unit,
    onDone: () -> Unit,
) {
    val caseId = caseDoc.str("id")
    val existing = caseDoc.rows("nodes").map { nodeKey(it) }.toSet()
    var query by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val q = query.trim().lowercase(Locale.US)
    val found = records.filter { record ->
        recordKey(record) !in existing && (q.isEmpty() || listOf(record.str("title"), record.str("summary"), record.str("source")).any { it.lowercase(Locale.US).contains(q) })
    }.take(60)
    val savedLeft = saved.filter { recordKey(it) !in existing }.take(20)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "evidence-note") {
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Add a note", fontWeight = FontWeight.SemiBold, fontSize = goodSp(14f))
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note") }, modifier = Modifier.fillMaxWidth())
                    GoodPrimaryButton("Save note", Modifier.fillMaxWidth(), enabled = note.trim().isNotEmpty()) {
                        batmanAction("addNote", onAction) { it.put("caseId", caseId).put("text", note.trim()) }
                        note = ""
                    }
                }
            }
        }
        if (savedLeft.isNotEmpty()) {
            item(key = "evidence-saved-head") { GoodSectionTitle("Saved items", trailing = savedLeft.size.toString()) }
            items(savedLeft.size, key = { index -> "ev-saved-${savedLeft[index].str("id").ifBlank { index.toString() }}" }) { index ->
                EvidenceRow(savedLeft[index], onAdd = {
                    batmanAction("addRecord", onAction) { it.put("caseId", caseId).put("record", savedLeft[index]) }
                })
            }
        }
        item(key = "evidence-search-head") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GoodSectionTitle("Discovery index", trailing = found.size.toString())
                GoodSearchField(value = query, placeholder = "Search records", onValueChange = { query = it }, onClear = { query = "" })
            }
        }
        if (found.isEmpty()) {
            item(key = "evidence-empty") {
                Text("No records left to add.", fontSize = goodSp(13f), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(found.size, key = { index -> "ev-record-${found[index].str("id").ifBlank { index.toString() }}" }) { index ->
            EvidenceRow(found[index], onAdd = {
                batmanAction("addRecord", onAction) { it.put("caseId", caseId).put("record", found[index]) }
            })
        }
        item(key = "evidence-done") {
            GoodSecondaryButton("Done adding", Modifier.fillMaxWidth()) { onDone() }
        }
    }
}

@Composable
private fun EvidenceRow(record: JSONObject, onAdd: () -> Unit) {
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(kindLabel(record.str("kind")), fontSize = goodSp(10.5f), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text(record.str("title"), fontWeight = FontWeight.SemiBold, fontSize = goodSp(14f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (record.str("summary").isNotBlank()) {
                    Text(record.str("summary"), fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            GoodSecondaryButton("Add", Modifier) { onAdd() }
        }
    }
}

@Composable
private fun BatmanWebSearchContent(
    web: JSONObject?,
    onAction: (JSONObject) -> Unit,
    onAddHit: (JSONObject) -> Unit,
) {
    var query by remember { mutableStateOf(web?.str("query") ?: "") }
    val busy = web?.flag("busy") == true
    val results = web?.rows("results") ?: emptyList()
    val error = web?.str("error").orEmpty()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "web-search-box") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search the open web") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                GoodPrimaryButton(if (busy) "Searching…" else "Search", Modifier.fillMaxWidth(), enabled = !busy && query.trim().isNotEmpty()) {
                    batmanAction("webSearch", onAction) { it.put("query", query.trim()) }
                }
                if (error.isNotBlank()) Text(error, fontSize = goodSp(12.5f), color = MaterialTheme.colorScheme.error)
            }
        }
        if (!busy && results.isEmpty() && web != null && web.str("query").isNotBlank() && error.isBlank()) {
            item(key = "web-empty") {
                Text("No web results for that search.", fontSize = goodSp(13f), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(results.size, key = { index -> "web-${results[index].str("url").ifBlank { index.toString() }}" }) { index ->
            val hit = results[index]
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(hit.str("title").ifBlank { hit.str("url") }, fontWeight = FontWeight.SemiBold, fontSize = goodSp(14f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(hit.str("url"), fontSize = goodSp(11.5f), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (hit.str("content").isNotBlank()) {
                        Text(hit.str("content"), fontSize = goodSp(12.5f), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoodSecondaryButton("Add to case", Modifier) { onAddHit(hit) }
                    }
                }
            }
        }
    }
}

@Composable
private fun BatmanReportsContent(reports: List<JSONObject>, onAction: (JSONObject) -> Unit) {
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (reports.isEmpty()) {
            item(key = "reports-empty") {
                Text("No reports right now.", fontSize = goodSp(13.5f), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(reports.size, key = { index -> "report-${reports[index].str("id").ifBlank { index.toString() }}" }) { index ->
            val report = reports[index]
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(report.str("title").ifBlank { "Report" }, fontWeight = FontWeight.SemiBold, fontSize = goodSp(14.5f), modifier = Modifier.weight(1f))
                        if (report.flag("reviewed")) GoodPill("Reviewed")
                    }
                    if (report.str("reason").isNotBlank()) Text(report.str("reason"), fontSize = goodSp(12.5f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (report.str("note").isNotBlank()) Text(report.str("note"), fontSize = goodSp(13f))
                    Text(
                        listOf(report.str("reporterName"), goodWhen(report.num("createdAtMs").toLong())).filter { it.isNotBlank() }.joinToString(" · "),
                        fontSize = goodSp(11.5f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val targetUrl = report.obj("target")?.str("url").orEmpty()
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (targetUrl.isNotBlank()) {
                            GoodSecondaryButton("Open target", Modifier) { openExternal(context, targetUrl) }
                        }
                        if (!report.flag("reviewed")) {
                            GoodPrimaryButton("Mark reviewed", Modifier) {
                                batmanAction("markReportReviewed", onAction) { it.put("reportId", report.str("id")) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BatmanCaseDialog(
    initialTitle: String,
    initialDescription: String,
    titleText: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var title by remember { mutableStateOf(initialTitle) }
    var description by remember { mutableStateOf(initialDescription) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(titleText) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(title.trim().ifBlank { "Untitled case" }, description.trim()) }, enabled = title.trim().isNotEmpty()) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun BatmanNoteDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a note") },
        text = {
            OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text("Note") }, modifier = Modifier.fillMaxWidth())
        },
        confirmButton = { TextButton(onClick = { onSave(text.trim()) }, enabled = text.trim().isNotEmpty()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun BatmanLinkDialog(
    nodes: List<JSONObject>,
    edge: JSONObject?,
    presetFrom: String?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Boolean, Double, String) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var fromId by remember { mutableStateOf(edge?.str("from") ?: presetFrom ?: nodes.firstOrNull()?.str("id").orEmpty()) }
    var toId by remember {
        mutableStateOf(edge?.str("to") ?: nodes.firstOrNull { it.str("id") != fromId }?.str("id").orEmpty())
    }
    var edgeType by remember { mutableStateOf(edge?.str("type") ?: "related") }
    var directed by remember { mutableStateOf(edge?.str("direction") != "undirected") }
    var confidence by remember { mutableStateOf((edge?.num("confidence") ?: 0.6).toFloat().coerceIn(0.1f, 1f)) }
    var note by remember { mutableStateOf(edge?.str("note") ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (edge != null) "Edit link" else "Add link") },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("From", fontWeight = FontWeight.SemiBold, fontSize = goodSp(12.5f))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    nodes.forEach { node ->
                        FilterChip(selected = fromId == node.str("id"), onClick = { fromId = node.str("id") }, label = { Text(node.str("title").take(22), fontSize = goodSp(11.5f)) })
                    }
                }
                Text("To", fontWeight = FontWeight.SemiBold, fontSize = goodSp(12.5f))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    nodes.forEach { node ->
                        FilterChip(selected = toId == node.str("id"), onClick = { toId = node.str("id") }, label = { Text(node.str("title").take(22), fontSize = goodSp(11.5f)) })
                    }
                }
                Text("Relation", fontWeight = FontWeight.SemiBold, fontSize = goodSp(12.5f))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BATMAN_EDGE_TYPES.forEach { (id, label) ->
                        FilterChip(selected = edgeType == id, onClick = { edgeType = id }, label = { Text(label, fontSize = goodSp(11.5f)) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = directed, onClick = { directed = true }, label = { Text("One way") })
                    FilterChip(selected = !directed, onClick = { directed = false }, label = { Text("Mutual") })
                }
                Text("Confidence ${(confidence * 100).toInt()}%", fontWeight = FontWeight.SemiBold, fontSize = goodSp(12.5f))
                Slider(value = confidence, onValueChange = { confidence = it }, valueRange = 0.1f..1f)
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(fromId, toId, edgeType, directed, confidence.toDouble(), note.trim()) },
                enabled = fromId.isNotBlank() && toId.isNotBlank() && fromId != toId,
            ) { Text("Save link") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

private fun shareBatmanReport(context: Context, caseDoc: JSONObject, nodes: List<JSONObject>, edges: List<JSONObject>, reportText: String) {
    try {
        val lines = StringBuilder()
        lines.appendLine(caseDoc.str("title").ifBlank { "Untitled case" })
        if (caseDoc.str("description").isNotBlank()) lines.appendLine(caseDoc.str("description")).appendLine()
        lines.appendLine(reportText).appendLine()
        lines.appendLine("Items (${nodes.size})")
        nodes.forEach { node -> lines.appendLine("- ${node.str("title")} (${kindLabel(node.str("kind"))})") }
        lines.appendLine()
        lines.appendLine("Links (${edges.size})")
        edges.forEach { edge ->
            lines.appendLine("- ${edge.str("from")} ${edgeLabel(edge.str("type"))} ${edge.str("to")}")
        }
        val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(java.util.Date())
        val file = File(exportsDir(context), "good-palantir-case-$stamp.txt")
        file.writeText(lines.toString())
        shareFile(context, file, "text/plain", "Case report")
    } catch (_: Exception) {
        // Nothing was shared: the case itself is untouched.
    }
}
