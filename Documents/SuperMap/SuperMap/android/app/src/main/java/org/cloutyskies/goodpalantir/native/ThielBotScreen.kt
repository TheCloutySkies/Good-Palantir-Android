package org.cloutyskies.goodpalantir.native

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL

data class ThielBotCitation(val title: String, val url: String, val source: String)

data class ThielBotTurn(
    val mine: Boolean,
    val text: String,
    val citations: List<ThielBotCitation> = emptyList(),
    val failed: Boolean = false,
)

object ThielBotUi {
    var apiBase by mutableStateOf("https://supermap-api.onrender.com")
    var client by mutableStateOf<JSONObject?>(null)
    var returnPath by mutableStateOf("")
    var initialQuestion by mutableStateOf("")
    val turns = mutableStateListOf<ThielBotTurn>()
    var pending by mutableStateOf(false)
    var phase by mutableStateOf("")
    var error by mutableStateOf("")
}

private fun parseCitations(raw: JSONArray?): List<ThielBotCitation> {
    val rows = raw?.objects() ?: return emptyList()
    return rows.mapNotNull { row ->
        val title = jsonText(row, "title").trim()
        if (title.isBlank()) null else ThielBotCitation(
            title = title,
            url = jsonText(row, "url"),
            source = jsonText(row, "source"),
        )
    }.take(10)
}

private fun askThielBotSync(question: String): Pair<String, List<ThielBotCitation>> {
    val base = ThielBotUi.apiBase.trim().trimEnd('/').ifBlank { "https://supermap-api.onrender.com" }
    val url = URL("$base/api/thielbot/ask")
    val body = JSONObject().put("question", question).put("includeWeb", true)
    ThielBotUi.client?.let { body.put("client", it) }
    val connection = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 20000
        readTimeout = 75000
        doOutput = true
        setRequestProperty("Content-Type", "application/json")
        setRequestProperty("Accept", "application/json")
    }
    try {
        connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val status = connection.responseCode
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        val text = stream?.bufferedReader()?.use(BufferedReader::readText).orEmpty()
        val json = if (text.isNotBlank()) JSONObject(text) else JSONObject()
        if (status !in 200..299) {
            throw IllegalStateException(jsonText(json, "error").ifBlank { "ThielBot answered $status." })
        }
        val answer = jsonText(json, "answer").trim()
        if (answer.isBlank()) throw IllegalStateException("ThielBot did not return an answer.")
        val cites = parseCitations(jsonArray(json, "sources")) + parseCitations(jsonArray(json, "webSources"))
        return answer to cites
    } finally {
        connection.disconnect()
    }
}

@Composable
private fun ThielBotBubble(turn: ThielBotTurn) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (turn.mine) Arrangement.End else Arrangement.Start,
    ) {
        Column(Modifier.fillMaxWidth(0.9f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 18.dp,
                    topEnd = 18.dp,
                    bottomStart = if (turn.mine) 18.dp else 4.dp,
                    bottomEnd = if (turn.mine) 4.dp else 18.dp,
                ),
                color = when {
                    turn.mine -> MaterialTheme.colorScheme.primaryContainer
                    turn.failed -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = turn.text,
                    fontSize = goodSp(15f),
                    color = when {
                        turn.mine -> MaterialTheme.colorScheme.onPrimaryContainer
                        turn.failed -> MaterialTheme.colorScheme.onErrorContainer
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
            if (turn.citations.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Sources", fontSize = goodSp(11f), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    turn.citations.take(5).forEach { cite ->
                        Text(
                            "${if (cite.source.isNotBlank()) "${cite.source}: " else ""}${cite.title}",
                            fontSize = goodSp(12f),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ThielBotScreen(onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val starter = listOf(
        "What is in ThielBot's Threat Summary right now?",
        "What changed in the news and on X in the last day?",
        "What do the latest earthquakes and hazards show?",
        "Look online for more on the top risk today.",
    )

    fun send(raw: String) {
        val question = raw.trim()
        if (question.isEmpty() || ThielBotUi.pending) return
        ThielBotUi.error = ""
        ThielBotUi.turns.add(ThielBotTurn(mine = true, text = question))
        ThielBotUi.pending = true
        ThielBotUi.phase = "Reading the records…"
        // A Live Updates progress card follows the question while the desk thinks.
        GoodLiveUpdates.start(context, GoodNotifications.ID_THIELBOT, "ThielBot is reading the records", question.take(90))
        scope.launch {
            try {
                val (answer, cites) = withContext(Dispatchers.IO) { askThielBotSync(question) }
                ThielBotUi.turns.add(ThielBotTurn(mine = false, text = answer, citations = cites))
                GoodLiveUpdates.finish(context, GoodNotifications.ID_THIELBOT, "ThielBot answered", answer.take(160), "/thielbot")
            } catch (_: Exception) {
                ThielBotUi.turns.add(
                    ThielBotTurn(
                        mine = false,
                        text = "The desk did not answer. Try again in a moment.",
                        failed = true,
                    ),
                )
                GoodLiveUpdates.finish(context, GoodNotifications.ID_THIELBOT, "ThielBot", "The desk did not answer. Tap to try again.", "/thielbot")
            } finally {
                ThielBotUi.pending = false
                ThielBotUi.phase = ""
            }
        }
    }

    LaunchedEffect(Unit) {
        val initial = ThielBotUi.initialQuestion.trim()
        if (initial.isNotEmpty() && ThielBotUi.turns.isEmpty()) {
            ThielBotUi.initialQuestion = ""
            send(initial)
        }
    }
    LaunchedEffect(ThielBotUi.turns.size, ThielBotUi.pending) {
        if (ThielBotUi.turns.isNotEmpty()) {
            listState.animateScrollToItem((ThielBotUi.turns.size - 1).coerceAtLeast(0))
        }
    }

    GoodScreen(
        topBar = {
            GoodTopBar(
                title = "ThielBot",
                subtitle = if (ThielBotUi.pending) ThielBotUi.phase.ifBlank { "Thinking…" } else "Good Palantir's assistant",
                leading = { GoodBarButton("‹", "Close ThielBot") { onClose() } },
                trailing = {
                    if (ThielBotUi.turns.isNotEmpty()) {
                        TextButton(onClick = { ThielBotUi.turns.clear() }) { Text("Clear", fontSize = goodSp(13f)) }
                    }
                },
            )
        },
        bottomBar = {
            GoodTabBar(selectedId = "thielbot") { tab ->
                GoodRoutes.route(JSONObject().put("path", tab.path))
            }
        },
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (ThielBotUi.turns.isEmpty()) {
                item(key = "thielbot-welcome") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        GoodMark(64.dp)
                        Text("Ask ThielBot", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Here at Good Palantir Technologies we were able to trap Peter Thiel\u2019s \u201csoul\u201d into our chat bot server so that he could eternally serve the public by analyzing public information to keep YOU informed, not the military industrial complex or it\u2019s many share holders.",
                            fontSize = goodSp(15f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        starter.forEach { prompt ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                onClick = { send(prompt) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(prompt, fontSize = goodSp(14f), modifier = Modifier.padding(14.dp))
                            }
                        }
                    }
                }
            }
            items(ThielBotUi.turns.size, key = { "turn-$it" }) { index ->
                ThielBotBubble(ThielBotUi.turns[index])
            }
            if (ThielBotUi.pending) {
                item(key = "thielbot-pending") { GoodLoadingBar(ThielBotUi.phase.ifBlank { "Writing the answer…" }) }
            }
            item(key = "thielbot-end") { Spacer(Modifier.height(12.dp)) }
        }
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("Ask about the records…") },
                    maxLines = 4,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        val text = draft
                        draft = ""
                        send(text)
                    },
                    enabled = draft.trim().isNotEmpty() && !ThielBotUi.pending,
                    shape = RoundedCornerShape(24.dp),
                ) { Text("Send", fontSize = goodSp(14f)) }
            }
        }
    }
}
