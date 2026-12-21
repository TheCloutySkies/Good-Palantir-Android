package org.cloutyskies.goodpalantir.native

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun messengerAgo(ms: Long): String {
    if (ms <= 0L) return ""
    val minutes = ((System.currentTimeMillis() - ms) / 60000L).coerceAtLeast(0L)
    return when {
        minutes < 1 -> "now"
        minutes < 60 -> "${minutes}m"
        minutes < 1440 -> "${minutes / 60}h"
        else -> "${minutes / 1440}d"
    }
}

private fun messengerTime(ms: Long): String {
    if (ms <= 0L) return ""
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))
}

@Composable
private fun ColumnScope.MessengerChat(raw: JSONObject, onAction: (JSONObject) -> Unit) {
    val messages = jsonArray(raw, "messages")?.objects() ?: emptyList()
    val conversations = jsonArray(raw, "conversations")?.objects() ?: emptyList()
    val rooms = jsonArray(raw, "rooms")?.objects() ?: emptyList()
    val activeId = jsonText(raw, "activeId")
    val active = (conversations + rooms).firstOrNull { jsonText(it, "id") == activeId }
    var draft by remember(activeId) { mutableStateOf("") }
    val typing = jsonArray(raw, "typing")?.texts() ?: emptyList()
    val error = jsonText(raw, "error")

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    androidx.compose.runtime.LaunchedEffect(messages.size, activeId) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size)
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (error.isNotBlank()) {
            item(key = "chat-error") {
                Text(error, color = MaterialTheme.colorScheme.error, fontSize = goodSp(13f))
            }
        }
        if (messages.isEmpty()) {
            item(key = "chat-empty") { GoodEmptyLine("No messages yet. Say hello.") }
        }
        items(messages.size, key = { "msg-${jsonText(messages[it], "id").ifBlank { it.toString() }}" }) { index ->
            val row = messages[index]
            val mine = jsonBool(row, "mine")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
            ) {
                Surface(
                    shape = RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (mine) 18.dp else 4.dp,
                        bottomEnd = if (mine) 4.dp else 18.dp,
                    ),
                    color = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(0.86f),
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        if (!mine) {
                            Text(
                                "${jsonText(row, "senderEmoji", "◈")} ${jsonText(row, "senderName", "Member")}",
                                fontSize = goodSp(12f),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        val body = jsonText(row, "body")
                        if (body.isNotBlank()) {
                            Text(body, fontSize = goodSp(15f), color = MaterialTheme.colorScheme.onSurface)
                        }
                        val media = jsonObject(row, "media")
                        if (media != null) {
                            val name = jsonText(media, "name")
                            val kind = jsonText(media, "kind", "file")
                            Text(
                                "[$kind] ${name.ifBlank { "Attachment" }}",
                                fontSize = goodSp(13f),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        val reactions = jsonObject(row, "reactions")
                        if (reactions != null && reactions.length() > 0) {
                            val keys = reactions.keys().asSequence().toList()
                            Text(keys.joinToString("  "), fontSize = goodSp(13f))
                        }
                        Text(
                            messengerTime(jsonLong(row, "createdMs")),
                            fontSize = goodSp(10f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.End),
                        )
                    }
                }
            }
        }
        if (typing.isNotEmpty()) {
            item(key = "chat-typing") {
                Text(
                    "${typing.joinToString(", ")} typing…",
                    fontSize = goodSp(12f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { value ->
                    draft = value
                    if (value.isNotBlank() && activeId.isNotBlank()) {
                        onAction(JSONObject().put("type", "typing"))
                    }
                },
                placeholder = { Text(if (active != null) "Message ${jsonText(active, "name", "chat")}" else "Message") },
                maxLines = 4,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = {
                    val text = draft.trim()
                    if (text.isEmpty()) return@Button
                    draft = ""
                    onAction(JSONObject().put("type", "send").put("text", text))
                },
                enabled = draft.trim().isNotEmpty(),
                shape = RoundedCornerShape(24.dp),
            ) {
                Text("Send", fontSize = goodSp(14f))
            }
        }
    }
}

@Composable
private fun ColumnScope.MessengerList(raw: JSONObject, onAction: (JSONObject) -> Unit) {
    val conversations = jsonArray(raw, "conversations")?.objects() ?: emptyList()
    val rooms = jsonArray(raw, "rooms")?.objects() ?: emptyList()
    val people = jsonArray(raw, "people")?.objects() ?: emptyList()
    val error = jsonText(raw, "error")
    val budget = jsonObject(raw, "budget")
    var search by remember { mutableStateOf("") }

    // The people search runs in the web store; ask it as the query changes.
    LaunchedEffect(search) {
        delay(250)
        onAction(JSONObject().put("type", "searchPeople").put("query", search.trim()))
    }

    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (error.isNotBlank()) {
            item(key = "list-error") {
                Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(error, color = MaterialTheme.colorScheme.onErrorContainer, fontSize = goodSp(13f), modifier = Modifier.padding(12.dp))
                }
            }
        }
        if (budget != null && jsonBool(budget, "paused")) {
            item(key = "list-budget") {
                GoodPill("Uploads paused", MaterialTheme.colorScheme.error)
            }
        }
        item(key = "list-search") {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search people") },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        val needle = search.trim().lowercase()
        if (needle.length >= 2 && people.isEmpty()) {
            item(key = "list-search-hint") { GoodEmptyLine("People search runs in the background. Results appear here.") }
        }
        val all = conversations + rooms
        if (all.isEmpty()) {
            item(key = "list-empty") { GoodEmptyLine("No conversations yet. Search for someone to message.") }
        }
        items(all.size, key = { "conv-${jsonText(all[it], "id").ifBlank { it.toString() }}" }) { index ->
            val row = all[index]
            val id = jsonText(row, "id")
            val unread = jsonInt(row, "unread")
            val request = jsonBool(row, "request")
            val kind = jsonText(row, "kind", "dm")
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                onClick = { onAction(JSONObject().put("type", "select").put("conversationId", id)) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(Modifier.width(44.dp), contentAlignment = Alignment.Center) {
                            Text(jsonText(row, "emoji", "💬"), fontSize = goodSp(26f))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    jsonText(row, "name", "Chat"),
                                    fontSize = goodSp(15f),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (kind != "dm") GoodPill(if (kind == "room") "Room" else "Group")
                                if (unread > 0) GoodPill(unread.toString(), MaterialTheme.colorScheme.primary)
                            }
                            val last = jsonText(row, "lastBody")
                            Text(
                                last.ifBlank { if (request) "New message request" else "No messages yet" },
                                fontSize = goodSp(13f),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(messengerAgo(jsonLong(row, "updatedMs")), fontSize = goodSp(11f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (request) {
                        Row(Modifier.fillMaxWidth().padding(start = 70.dp, end = 14.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { onAction(JSONObject().put("type", "acceptRequest").put("conversationId", id)) }) { Text("Accept") }
                            TextButton(onClick = { onAction(JSONObject().put("type", "declineRequest").put("conversationId", id)) }) { Text("Decline") }
                        }
                    }
                }
            }
        }
        if (people.isNotEmpty()) {
            item(key = "people-head") { GoodSectionTitle("People") }
            items(people.size, key = { "person-${jsonText(people[it], "uid").ifBlank { it.toString() }}" }) { index ->
                val row = people[index]
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    onClick = {
                        onAction(JSONObject().put("type", "openPerson").put("person", row))
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(jsonText(row, "emoji", "◈"), fontSize = goodSp(22f))
                        Column(Modifier.weight(1f)) {
                            Text(jsonText(row, "displayName", "Member"), fontSize = goodSp(15f), fontWeight = FontWeight.SemiBold)
                            val handle = jsonText(row, "handle")
                            if (handle.isNotBlank()) Text(handle, fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item(key = "list-end") { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
fun MessengerScreen(onAction: (JSONObject) -> Unit, onClose: () -> Unit) {
    val raw = MessengerStore.raw
    val activeId = jsonText(raw, "activeId")
    val conversations = jsonArray(raw, "conversations")?.objects() ?: emptyList()
    val rooms = jsonArray(raw, "rooms")?.objects() ?: emptyList()
    val active = (conversations + rooms).firstOrNull { jsonText(it, "id") == activeId }
    val me = jsonObject(raw, "me")

    GoodScreen(
        topBar = {
            GoodTopBar(
                title = if (activeId.isNotBlank()) jsonText(active, "name", "Chat") else "Messenger",
                subtitle = if (me != null) "Signed in as ${jsonText(me, "displayName", "you")}" else "Messages",
                leading = {
                    if (activeId.isNotBlank()) {
                        GoodBarButton("‹", "Back to conversations") {
                            onAction(JSONObject().put("type", "back"))
                        }
                    } else {
                        GoodMark(30.dp)
                    }
                },
                trailing = {
                    GoodBarButton("✕", "Close Messenger") { onClose() }
                },
            )
        },
    ) {
        // Wide screens (tablets, foldables, Chromebooks) keep the conversation list beside the chat.
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            if (maxWidth >= 840.dp) {
                Row(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(0.42f).fillMaxHeight()) { MessengerList(raw, onAction) }
                    if (activeId.isNotBlank()) {
                        Column(Modifier.weight(0.58f).fillMaxHeight()) { MessengerChat(raw, onAction) }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    if (activeId.isNotBlank()) {
                        MessengerChat(raw, onAction)
                    } else {
                        MessengerList(raw, onAction)
                    }
                }
            }
        }
    }
}
