package org.cloutyskies.goodpalantir.native

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private val BULLETIN_TABS = listOf(
    "feed" to "Feed",
    "posts" to "Posts",
    "groups" to "Groups",
    "albums" to "Albums",
    "pals" to "Pals",
    "profile" to "Profile",
)

private val PPN_THEMES = listOf(
    "midnight" to "Midnight",
    "matrix" to "Matrix",
    "sunset" to "Sunset",
    "ocean" to "Ocean",
    "vapor" to "Vapor",
    "forest" to "Forest",
    "classic" to "Classic",
    "mono" to "Mono",
    "custom" to "Custom",
)

/** iOS GoodSocialPalette: the profile's own colours (theme id or custom CSS). */
private data class PpnPalette(val accent: Color, val bg: Color, val card: Color, val ink: Color)

private fun ppnPalette(profile: JSONObject?): PpnPalette {
    var accent = Color(0xFF60A5FA)
    var bg = Color(0xFF0B1020)
    var card = Color(0xFF131B31)
    var ink = Color(0xFFE6EDF7)
    when (profile?.str("profileTheme")?.ifBlank { "midnight" } ?: "midnight") {
        "matrix" -> { accent = Color(0xFF4ADE80); bg = Color(0xFF06130D); card = Color(0xFF0D2118); ink = Color(0xFFD7F5E2) }
        "sunset" -> { accent = Color(0xFFFB923C); bg = Color(0xFF1B0F12); card = Color(0xFF2A171C); ink = Color(0xFFFFE9DC) }
        "ocean" -> { accent = Color(0xFF22D3EE); bg = Color(0xFF071824); card = Color(0xFF0D2838); ink = Color(0xFFDCF3FA) }
        "vapor" -> { accent = Color(0xFFF472B6); bg = Color(0xFF160C24); card = Color(0xFF241338); ink = Color(0xFFF6E6FF) }
        "forest" -> { accent = Color(0xFFA3E635); bg = Color(0xFF101509); card = Color(0xFF1B2410); ink = Color(0xFFEEF7DD) }
        "classic" -> { accent = Color(0xFF0EA5E9); bg = Color(0xFFF4F7FB); card = Color(0xFFFFFFFF); ink = Color(0xFF0F172A) }
        "mono" -> { accent = Color(0xFFE5E7EB); bg = Color(0xFF0A0A0A); card = Color(0xFF171717); ink = Color(0xFFF5F5F5) }
        "custom" -> {
            accent = Color(0xFFA78BFA); bg = Color(0xFF0C0B14); card = Color(0xFF17152A); ink = Color(0xFFECE9FF)
            val css = profile?.str("customCss").orEmpty()
            for (part in css.split(";")) {
                val pieces = part.split(":", limit = 2).map { it.trim() }
                if (pieces.size != 2) continue
                when (pieces[0]) {
                    "--sp-accent" -> accent = goodHex(pieces[1], accent)
                    "--sp-bg" -> bg = goodHex(pieces[1], bg)
                    "--sp-card" -> card = goodHex(pieces[1], card)
                    "--sp-ink" -> ink = goodHex(pieces[1], ink)
                }
            }
        }
    }
    return PpnPalette(accent, bg, card, ink)
}

/** iOS flatCard / paletteCard: 4dp corners, the card colour and a hairline border. */
@Composable
private fun PpnCard(
    modifier: Modifier = Modifier,
    palette: PpnPalette? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(4.dp)
    val base = modifier.fillMaxWidth().clip(shape).background(palette?.card ?: GoodStyle.card)
        .border(1.dp, palette?.ink?.copy(alpha = 0.2f) ?: GoodStyle.line, shape)
    Column(
        modifier = (if (onClick != null) base.clickable { onClick() } else base).padding(14.dp),
        content = content,
    )
}

@Composable
private fun ppnSectionHeader(title: String, trailing: String = "") {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            title,
            fontSize = goodSp(11f),
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.8.sp,
            color = GoodStyle.dim,
            modifier = Modifier.weight(1f),
        )
        if (trailing.isNotBlank()) Text(trailing, fontSize = goodSp(11f), fontWeight = FontWeight.Medium, color = GoodStyle.dim)
    }
}

@Composable
private fun ppnPresenceColor(value: String): Color = when (value.lowercase()) {
    "online" -> GoodStyle.green
    "away" -> GoodStyle.amber
    "busy" -> GoodStyle.red
    else -> GoodStyle.dim
}

private fun bulletinAction(type: String, onAction: (JSONObject) -> Unit, build: (JSONObject) -> Unit = {}) {
    val action = JSONObject().put("type", type)
    build(action)
    onAction(action)
}

private fun personName(person: JSONObject): String = person.str("displayName").ifBlank { person.str("name").ifBlank { person.str("authorName").ifBlank { "Member" } } }

private fun personEmoji(person: JSONObject): String = person.str("emoji").ifBlank { "◈" }

private fun personUid(person: JSONObject): String = person.str("uid").ifBlank { person.str("authorUid") }

private fun personFromAuthor(row: JSONObject): JSONObject = JSONObject()
    .put("uid", row.str("authorUid"))
    .put("displayName", row.str("authorName").ifBlank { "Member" })
    .put("emoji", row.str("authorEmoji").ifBlank { "◈" })
    .put("handle", row.str("authorHandle"))
    .put("photoURL", row.str("authorPhotoURL"))

private class PickedImage(val base64: String, val mime: String, val name: String)

private suspend fun readPickedImage(context: Context, uri: Uri): PickedImage? = withContext(Dispatchers.IO) {
    try {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext null
        if (bytes.isEmpty()) return@withContext null
        val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
        val name = when (mime) {
            "image/png" -> "Photo.png"
            "image/webp" -> "Photo.webp"
            else -> "Photo.jpg"
        }
        PickedImage(Base64.encodeToString(bytes, Base64.NO_WRAP), mime, name)
    } catch (_: Exception) {
        null
    }
}

@Composable
private fun PersonAvatar(person: JSONObject, size: Dp = 40.dp) {
    val photo = person.str("photoURL")
    val presence = person.str("presence")
    Box(Modifier.size(size)) {
        Surface(
            modifier = Modifier.size(size),
            shape = CircleShape,
            color = GoodStyle.card2,
        ) {
            if (photo.isNotBlank()) {
                RemoteBitmap(
                    url = photo,
                    contentDescription = personName(person),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    placeholder = personEmoji(person),
                )
            } else {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Text(personEmoji(person), fontSize = goodSp(if (size >= 48.dp) 22f else 16f))
                }
            }
        }
        if (presence.isNotBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(size * 0.3f)
                    .clip(CircleShape)
                    .background(ppnPresenceColor(presence))
                    .border(1.5.dp, GoodStyle.bg, CircleShape),
            )
        }
    }
}

@Composable
private fun PersonLine(person: JSONObject, subtitle: String = "") {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        PersonAvatar(person, 36.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(personName(person), fontWeight = FontWeight.SemiBold, fontSize = goodSp(14f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            val line = subtitle.ifBlank { listOf(person.str("handle").let { if (it.isBlank()) "" else "@$it" }, person.str("headline")).filter { it.isNotBlank() }.joinToString(" · ") }
            if (line.isNotBlank()) {
                Text(line, fontSize = goodSp(12f), color = GoodStyle.dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ErrorLine(error: String, busy: Boolean) {
    if (busy) {
        Text("Saving…", fontSize = goodSp(12f), color = GoodStyle.dim, modifier = Modifier.padding(horizontal = 4.dp))
    }
    if (error.isNotBlank()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(GoodStyle.amber.copy(alpha = 0.12f))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(goodIcon("warning"), contentDescription = null, tint = GoodStyle.amber, modifier = Modifier.size(13.dp))
            Text(error, fontSize = goodSp(13f), fontWeight = FontWeight.Medium, color = GoodStyle.ink, maxLines = 3, modifier = Modifier.weight(1f))
        }
    }
}

private data class TextPrompt(val title: String, val firstLabel: String, val secondLabel: String = "", val thirdLabel: String = "")

@Composable
private fun TextPromptDialog(
    prompt: TextPrompt,
    onDismiss: () -> Unit,
    onSubmit: (first: String, second: String, third: String) -> Unit,
) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var third by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(prompt.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = first, onValueChange = { first = it }, label = { Text(prompt.firstLabel) }, modifier = Modifier.fillMaxWidth())
                if (prompt.secondLabel.isNotBlank()) {
                    OutlinedTextField(value = second, onValueChange = { second = it }, label = { Text(prompt.secondLabel) }, modifier = Modifier.fillMaxWidth())
                }
                if (prompt.thirdLabel.isNotBlank()) {
                    OutlinedTextField(value = third, onValueChange = { third = it }, label = { Text(prompt.thirdLabel) }, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSubmit(first.trim(), second.trim(), third.trim()) }, enabled = first.trim().isNotEmpty()) { Text("Post") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun BulletinScreen(onAction: (JSONObject) -> Unit, onClose: () -> Unit) {
    // PPN paints with the fixed iOS palette and follows the app theme.
    GoodIosPalette {
        BulletinScreenBody(onAction, onClose)
    }
}

@Composable
private fun BulletinScreenBody(onAction: (JSONObject) -> Unit, onClose: () -> Unit) {
    val raw = BulletinStore.raw
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf("feed") }
    var dialog by remember { mutableStateOf<String?>(null) }
    var commentDraft by remember { mutableStateOf("") }
    var replyDraft by remember { mutableStateOf("") }
    var profileCommentDraft by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }

    val signedIn = raw.flag("signedIn")
    val uid = raw.str("uid")
    val profile = raw.obj("profile")
    val boardId = raw.str("boardId")
    val threadId = raw.str("threadId")
    val bulletinId = raw.str("bulletinId")
    val albumId = raw.str("albumId")

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val picked = readPickedImage(context, uri) ?: return@launch
            when (dialog) {
                "profilePhoto" -> bulletinAction("uploadProfilePhoto", onAction) {
                    it.put("dataBase64", picked.base64).put("mime", picked.mime).put("name", picked.name)
                }
                else -> bulletinAction("addAlbumPhoto", onAction) {
                    it.put("dataBase64", picked.base64).put("mime", picked.mime).put("name", picked.name)
                }
            }
            dialog = null
        }
    }

    val title = when {
        threadId.isNotBlank() -> "Thread"
        boardId.isNotBlank() -> raw.rows("boards").firstOrNull { it.str("id") == boardId }?.str("name")?.ifBlank { "Group" } ?: "Group"
        else -> "PPN"
    }
    val subtitle = if (signedIn) "${profile?.str("emoji").orEmpty()} ${if (profile != null) personName(profile) else raw.str("name")}".trim() else "Readable with an account"
    val canGoBack = threadId.isNotBlank() || boardId.isNotBlank()
    fun goBack() {
        if (threadId.isNotBlank()) {
            bulletinAction("selectBoard", onAction) { it.put("boardId", boardId) }
        } else if (boardId.isNotBlank()) {
            bulletinAction("selectBoard", onAction) { it.put("boardId", "") }
        }
    }

    GoodScreen(
        topBar = {
            GoodTopBar(
                title = title,
                subtitle = subtitle,
                leading = {
                    if (canGoBack) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .clickable { goBack() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(goodIcon("chevronLeft"), contentDescription = "Back", tint = GoodStyle.blue, modifier = Modifier.size(18.dp))
                        }
                    }
                },
                trailing = { GoodDoneButton("Done") { onClose() } },
            )
        },
        bottomBar = {
            GoodTabBar(selectedId = "ppn") { selected ->
                onAction(JSONObject().put("type", "go").put("path", selected.path))
            }
        },
    ) {
        Column(Modifier.weight(1f).fillMaxWidth()) {
        if (!signedIn) {
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = GoodStyle.card,
                modifier = Modifier.fillMaxWidth().padding(12.dp),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Join PPN", fontWeight = FontWeight.SemiBold, fontSize = goodSp(15f))
                    Text(
                        "Sign in to post bulletins, join groups, share albums and add pals.",
                        fontSize = goodSp(13f),
                        color = GoodStyle.dim,
                    )
                    GoodPrimaryButton("Sign in", Modifier.fillMaxWidth()) { bulletinAction("signIn", onAction) }
                }
            }
        }

        ErrorLine(raw.str("error"), raw.flag("busy"))

        if (profile == null && bulletinId.isBlank() && threadId.isBlank() && albumId.isBlank() && boardId.isBlank()) {
            // iOS GoodSegmentedBar: Feed, Posts, Groups, Albums, Pals, Profile.
            val tabIndex = BULLETIN_TABS.indexOfFirst { it.first == tab }.coerceAtLeast(0)
            GoodSegmentedBar(
                items = BULLETIN_TABS.map { it.second },
                selection = tabIndex,
                modifier = Modifier.padding(horizontal = 16.dp).padding(top = 8.dp),
            ) { index ->
                val next = BULLETIN_TABS.getOrNull(index)?.first ?: "feed"
                tab = next
                if (next == "profile") bulletinAction("openSelfProfile", onAction)
            }
        }

        when {
            profile != null -> ProfileView(
                profile = profile,
                viewerUid = uid,
                onAction = onAction,
                commentDraft = profileCommentDraft,
                onCommentDraft = { profileCommentDraft = it },
                onEdit = { dialog = "editProfile" },
                onPhoto = { dialog = "profilePhoto"; photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onStatus = { dialog = "status" },
                onSearch = { query -> bulletinAction("searchPeople", onAction) { it.put("query", query) } },
            )
            bulletinId.isNotBlank() -> BulletinDetail(
                raw = raw,
                onAction = onAction,
                commentDraft = commentDraft,
                onCommentDraft = { commentDraft = it },
            )
            threadId.isNotBlank() -> ThreadView(
                raw = raw,
                onAction = onAction,
                replyDraft = replyDraft,
                onReplyDraft = { replyDraft = it },
            )
            albumId.isNotBlank() -> AlbumView(
                raw = raw,
                onAction = onAction,
                onAddPhoto = {
                    dialog = "albumPhoto"
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            )
            boardId.isNotBlank() -> BoardView(raw = raw, onAction = onAction, onNewThread = { dialog = "thread" })
            else -> when (tab) {
                "feed" -> FeedTab(raw, onAction, onCompose = { dialog = "bulletin" }, onOpenPosts = { tab = "posts" })
                "posts" -> PostsTab(raw, onAction, onCompose = { dialog = "bulletin" })
                "groups" -> GroupsTab(raw, onAction, onCreate = { dialog = "board" })
                "albums" -> AlbumsTab(raw, onAction, onCreate = { dialog = "album" })
                "pals" -> PalsTab(
                    raw = raw,
                    onAction = onAction,
                    query = searchQuery,
                    onQuery = { searchQuery = it },
                    onSearch = { q -> bulletinAction("searchPeople", onAction) { it.put("query", q) } },
                )
                else -> OwnProfileTab(
                    raw = raw,
                    onAction = onAction,
                    onEdit = { dialog = "editProfile" },
                    onPhoto = { dialog = "profilePhoto"; photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                )
            }
        }
        }
    }

    when (dialog) {
        "bulletin" -> TextPromptDialog(
            prompt = TextPrompt("New bulletin", "Title", "Body", "Mood"),
            onDismiss = { dialog = null },
            onSubmit = { title, body, mood ->
                bulletinAction("createBulletin", onAction) { it.put("title", title).put("body", body).put("mood", mood) }
                dialog = null
            },
        )
        "board" -> TextPromptDialog(
            prompt = TextPrompt("New group", "Name", "Description", "Emoji"),
            onDismiss = { dialog = null },
            onSubmit = { name, description, emoji ->
                bulletinAction("createBoard", onAction) { it.put("name", name).put("description", description).put("emoji", emoji) }
                dialog = null
            },
        )
        "thread" -> TextPromptDialog(
            prompt = TextPrompt("New thread", "Title", "First post"),
            onDismiss = { dialog = null },
            onSubmit = { title, body, _ ->
                bulletinAction("createThread", onAction) { it.put("title", title).put("body", body) }
                dialog = null
            },
        )
        "album" -> TextPromptDialog(
            prompt = TextPrompt("New album", "Title", "Description"),
            onDismiss = { dialog = null },
            onSubmit = { title, description, _ ->
                bulletinAction("createAlbum", onAction) { it.put("title", title).put("description", description) }
                dialog = null
            },
        )
        "status" -> TextPromptDialog(
            prompt = TextPrompt("New status", "Status"),
            onDismiss = { dialog = null },
            onSubmit = { body, _, _ ->
                bulletinAction("createStatus", onAction) { it.put("body", body) }
                dialog = null
            },
        )
        "editProfile" -> ProfileEditDialog(
            profile = profile ?: JSONObject(),
            onDismiss = { dialog = null },
            onSave = { fields ->
                bulletinAction("saveProfile", onAction) { action ->
                    val keys = fields.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        action.put(key, fields.opt(key))
                    }
                }
                dialog = null
            },
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.bulletinItems(
    items: List<JSONObject>,
    keyPrefix: String,
    row: @Composable (JSONObject) -> Unit,
) {
    items(items.size, key = { index -> "$keyPrefix-${items[index].str("id").ifBlank { index.toString() }}" }) { index ->
        row(items[index])
    }
}

@Composable
private fun FeedTab(raw: JSONObject, onAction: (JSONObject) -> Unit, onCompose: () -> Unit, onOpenPosts: () -> Unit) {
    // iOS feedSections: latest bulletins, then the activity feed.
    val bulletins = raw.rows("bulletins")
    val activity = raw.rows("activity")
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "feed-latest-head") { ppnSectionHeader("LATEST BULLETINS") }
        if (bulletins.isEmpty()) {
            item(key = "feed-empty") { GoodEmptyLine("No bulletins yet. Be the first to post one.") }
        } else {
            items(bulletins.take(5).size, key = { index -> "feed-b-${bulletins[index].str("id").ifBlank { index.toString() }}" }) { index ->
                FeedBulletinCard(bulletins[index], onAction)
            }
            item(key = "feed-open-bulletins") {
                GoodFlatButton("Open bulletins", icon = goodIcon("email"), tint = GoodStyle.blue) { onOpenPosts() }
            }
        }
        item(key = "feed-activity-head") { ppnSectionHeader("ACTIVITY", activity.size.toString()) }
        if (activity.isEmpty()) {
            item(key = "feed-quiet") { GoodEmptyLine("The activity feed is quiet right now.") }
        } else {
            items(activity.size, key = { index -> "feed-a-$index" }) { index ->
                val row = activity[index]
                val person = JSONObject()
                    .put("displayName", row.str("actorName"))
                    .put("emoji", row.str("actorEmoji"))
                    .put("photoURL", row.str("actorPhotoURL"))
                    .put("uid", row.str("actorUid"))
                PpnCard(onClick = {
                    if (row.str("targetType") == "profile" && row.str("targetId").isNotBlank()) {
                        bulletinAction("openProfile", onAction) { it.put("uid", row.str("targetId")) }
                    }
                }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            PersonAvatar(person, 24.dp)
                            Text(personName(person), fontSize = goodSp(13f), fontWeight = FontWeight.SemiBold, color = GoodStyle.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(goodWhen(row.num("createdAtMs").toLong()), fontSize = goodSp(11f), color = GoodStyle.dim)
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(row.str("text"), fontSize = goodSp(13f), color = GoodStyle.ink.copy(alpha = 0.9f), lineHeight = goodSp(17f))
                }
            }
        }
    }
}

@Composable
private fun FeedBulletinCard(row: JSONObject, onAction: (JSONObject) -> Unit) {
    val person = personFromAuthor(row)
    PpnCard(onClick = { bulletinAction("openBulletin", onAction) { it.put("bulletinId", row.str("id")) } }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                PersonAvatar(person, 26.dp)
                Text(personName(person), fontSize = goodSp(13f), fontWeight = FontWeight.SemiBold, color = GoodStyle.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(goodWhen(row.num("createdAtMs").toLong()), fontSize = goodSp(11f), color = GoodStyle.dim)
        }
        if (row.str("mood").isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text("Mood · ${row.str("mood")}", fontSize = goodSp(11f), fontWeight = FontWeight.Medium, color = GoodStyle.dim)
        }
        if (row.str("title").isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(row.str("title"), fontSize = goodSp(15f), fontWeight = FontWeight.SemiBold, color = GoodStyle.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (row.str("body").isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(row.str("body"), fontSize = goodSp(14f), color = GoodStyle.ink.copy(alpha = 0.9f), lineHeight = goodSp(18f), maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PostsTab(raw: JSONObject, onAction: (JSONObject) -> Unit, onCompose: () -> Unit) {
    // iOS bulletinsSections: the composer and every bulletin.
    val signedIn = raw.flag("signedIn")
    val bulletins = raw.rows("bulletins")
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (signedIn) {
            item(key = "posts-compose") {
                PpnCard {
                    Text("Post a bulletin", fontSize = goodSp(15f), fontWeight = FontWeight.SemiBold, color = GoodStyle.ink)
                    Spacer(Modifier.height(8.dp))
                    GoodPrimaryButton("New bulletin", Modifier.fillMaxWidth(), icon = goodIcon("plus")) { onCompose() }
                }
            }
        } else {
            item(key = "posts-signed-out") {
                PpnCard {
                    Text("Sign in to post, comment, pick a Top 8 and keep photo albums.", fontSize = goodSp(13f), color = GoodStyle.dim)
                    Spacer(Modifier.height(10.dp))
                    GoodPrimaryButton("Sign in", Modifier.fillMaxWidth(), icon = goodIcon("person")) { bulletinAction("signIn", onAction) }
                }
            }
        }
        item(key = "posts-head") { ppnSectionHeader("BULLETINS", bulletins.size.toString()) }
        if (bulletins.isEmpty()) {
            item(key = "posts-empty") { GoodEmptyLine("No bulletins yet. Post the first one.") }
        }
        bulletinItems(bulletins, "bulletin") { row -> BulletinCard(row, onAction) }
    }
}

@Composable
private fun BulletinCard(row: JSONObject, onAction: (JSONObject) -> Unit) {
    val person = personFromAuthor(row)
    PpnCard(onClick = { bulletinAction("openBulletin", onAction) { it.put("bulletinId", row.str("id")) } }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                PersonAvatar(person, 26.dp)
                Text(personName(person), fontSize = goodSp(13f), fontWeight = FontWeight.SemiBold, color = GoodStyle.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(goodWhen(row.num("createdAtMs").toLong()), fontSize = goodSp(11f), color = GoodStyle.dim)
        }
        if (row.str("mood").isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text("Mood · ${row.str("mood")}", fontSize = goodSp(11f), fontWeight = FontWeight.Medium, color = GoodStyle.dim)
        }
        if (row.str("title").isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(row.str("title"), fontWeight = FontWeight.SemiBold, fontSize = goodSp(15f), color = GoodStyle.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (row.str("body").isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(row.str("body"), fontSize = goodSp(14f), color = GoodStyle.ink.copy(alpha = 0.9f), lineHeight = goodSp(18f), maxLines = 5, overflow = TextOverflow.Ellipsis)
        }
        if (row.flag("mine")) {
            Spacer(Modifier.height(8.dp))
            GoodFlatButton("Delete", tint = GoodStyle.red, icon = goodIcon("trash")) {
                bulletinAction("deleteBulletin", onAction) { it.put("bulletinId", row.str("id")) }
            }
        }
    }
}

@Composable
private fun BulletinDetail(raw: JSONObject, onAction: (JSONObject) -> Unit, commentDraft: String, onCommentDraft: (String) -> Unit) {
    val bulletins = raw.rows("bulletins")
    val bulletin = bulletins.firstOrNull { it.str("id") == raw.str("bulletinId") }
    val comments = raw.rows("bulletinComments")
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "bulletin-back") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GoodSecondaryButton("‹ Back to feed", Modifier) { bulletinAction("openBulletin", onAction) { it.put("bulletinId", "") } }
            }
        }
        if (bulletin != null) {
            item(key = "bulletin-card") {
                Surface(shape = RoundedCornerShape(4.dp), color = GoodStyle.card, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PersonLine(personFromAuthor(bulletin), goodWhen(bulletin.num("createdAtMs").toLong()))
                        if (bulletin.str("title").isNotBlank()) Text(bulletin.str("title"), fontWeight = FontWeight.Bold, fontSize = goodSp(17f))
                        Text(bulletin.str("body"), fontSize = goodSp(14f))
                        if (bulletin.str("mood").isNotBlank()) GoodPill(bulletin.str("mood"))
                    }
                }
            }
        }
        bulletinItems(comments, "comment") { comment ->
            val person = JSONObject()
                .put("displayName", comment.str("authorName"))
                .put("emoji", comment.str("authorEmoji"))
                .put("handle", comment.str("authorHandle"))
            Surface(shape = RoundedCornerShape(4.dp), color = GoodStyle.card, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PersonLine(person, goodWhen(comment.num("createdAtMs").toLong()))
                    Text(comment.str("body"), fontSize = goodSp(13.5f))
                    if (comment.flag("canDelete")) {
                        TextButton(onClick = { bulletinAction("deleteBulletinComment", onAction) { it.put("commentId", comment.str("id")) } }) {
                            Text("Delete", fontSize = goodSp(12f), color = GoodStyle.red)
                        }
                    }
                }
            }
        }
        item(key = "bulletin-comment-box") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = commentDraft,
                    onValueChange = onCommentDraft,
                    label = { Text("Add a comment") },
                    modifier = Modifier.fillMaxWidth(),
                )
                GoodPrimaryButton(
                    "Post comment",
                    Modifier.fillMaxWidth(),
                    enabled = raw.flag("signedIn") && commentDraft.trim().isNotEmpty() && !raw.flag("busy"),
                ) {
                    bulletinAction("addBulletinComment", onAction) { it.put("body", commentDraft.trim()) }
                    onCommentDraft("")
                }
            }
        }
    }
}

@Composable
private fun GroupsTab(raw: JSONObject, onAction: (JSONObject) -> Unit, onCreate: () -> Unit) {
    val boards = raw.rows("boards")
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "groups-create") {
            GoodPrimaryButton("New group", Modifier.fillMaxWidth(), enabled = raw.flag("signedIn")) { onCreate() }
        }
        if (boards.isEmpty()) {
            item(key = "groups-empty") {
                Text("No groups yet. Start one.", fontSize = goodSp(13.5f), color = GoodStyle.dim)
            }
        }
        bulletinItems(boards, "board") { board ->
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = GoodStyle.card,
                modifier = Modifier.fillMaxWidth().clickable {
                    bulletinAction("selectBoard", onAction) { it.put("boardId", board.str("id")) }
                },
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(board.str("emoji").ifBlank { "💬" }, fontSize = goodSp(20f))
                        Spacer(Modifier.width(8.dp))
                        Text(board.str("name").ifBlank { "Group" }, fontWeight = FontWeight.SemiBold, fontSize = goodSp(15f), modifier = Modifier.weight(1f))
                        if (board.flag("mine")) GoodPill("Mine")
                    }
                    if (board.str("description").isNotBlank()) {
                        Text(board.str("description"), fontSize = goodSp(13f), color = GoodStyle.dim)
                    }
                    Text(
                        "${board.num("threadCount").toInt()} threads · ${board.num("memberCount").toInt()} members${if (board.flag("joined")) " · joined" else ""}",
                        fontSize = goodSp(12f),
                        color = GoodStyle.dim,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (board.flag("joined")) {
                            GoodSecondaryButton("Leave", Modifier, enabled = raw.flag("signedIn")) {
                                bulletinAction("leaveBoard", onAction) { it.put("boardId", board.str("id")) }
                            }
                        } else {
                            GoodPrimaryButton("Join", Modifier, enabled = raw.flag("signedIn")) {
                                bulletinAction("joinBoard", onAction) { it.put("boardId", board.str("id")) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BoardView(raw: JSONObject, onAction: (JSONObject) -> Unit, onNewThread: () -> Unit) {
    val board = raw.rows("boards").firstOrNull { it.str("id") == raw.str("boardId") }
    val threads = raw.rows("threads")
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "board-back") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GoodSecondaryButton("‹ Groups", Modifier) { bulletinAction("selectBoard", onAction) { it.put("boardId", "") } }
                Spacer(Modifier.weight(1f))
                GoodPrimaryButton("New thread", Modifier, enabled = raw.flag("signedIn")) { onNewThread() }
            }
        }
        item(key = "board-head") {
            Column {
                Text(
                    "${board?.str("emoji")?.ifBlank { "💬" } ?: "💬"} ${board?.str("name") ?: "Group"}",
                    fontWeight = FontWeight.Bold,
                    fontSize = goodSp(18f),
                )
                if (!board?.str("description").isNullOrBlank()) {
                    Text(board?.str("description") ?: "", fontSize = goodSp(13f), color = GoodStyle.dim)
                }
            }
        }
        if (threads.isEmpty()) {
            item(key = "board-empty") {
                Text("No threads yet.", fontSize = goodSp(13.5f), color = GoodStyle.dim)
            }
        }
        bulletinItems(threads, "thread") { thread ->
            val person = JSONObject()
                .put("displayName", thread.str("authorName"))
                .put("emoji", thread.str("authorEmoji"))
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = GoodStyle.card,
                modifier = Modifier.fillMaxWidth().clickable {
                    bulletinAction("selectThread", onAction) { it.put("threadId", thread.str("id")) }
                },
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (thread.flag("sticky")) {
                            GoodPill("Pinned")
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(thread.str("title"), fontWeight = FontWeight.SemiBold, fontSize = goodSp(14.5f), modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    PersonLine(person, "${thread.num("replyCount").toInt()} replies · ${goodWhen(thread.num("updatedMs").toLong())}")
                }
            }
        }
    }
}

@Composable
private fun ThreadView(raw: JSONObject, onAction: (JSONObject) -> Unit, replyDraft: String, onReplyDraft: (String) -> Unit) {
    val thread = raw.rows("threads").firstOrNull { it.str("id") == raw.str("threadId") }
    val posts = raw.rows("posts")
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "thread-back") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GoodSecondaryButton("‹ Board", Modifier) { bulletinAction("selectThread", onAction) { it.put("threadId", "") } }
                Spacer(Modifier.weight(1f))
                if (thread != null && raw.flag("signedIn")) {
                    GoodSecondaryButton(if (thread.flag("sticky")) "Unpin" else "Pin", Modifier) {
                        bulletinAction("pinThread", onAction)
                    }
                }
            }
        }
        item(key = "thread-title") {
            Text(thread?.str("title") ?: "Thread", fontWeight = FontWeight.Bold, fontSize = goodSp(18f))
        }
        bulletinItems(posts, "post") { post ->
            val person = JSONObject()
                .put("displayName", post.str("authorName"))
                .put("emoji", post.str("authorEmoji"))
            Surface(shape = RoundedCornerShape(4.dp), color = GoodStyle.card, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PersonLine(person, goodWhen(post.num("createdAtMs").toLong()))
                        if (post.flag("original")) {
                            Spacer(Modifier.width(6.dp))
                            GoodPill("Original")
                        }
                    }
                    Text(post.str("body"), fontSize = goodSp(13.5f))
                }
            }
        }
        item(key = "thread-reply") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = replyDraft,
                    onValueChange = onReplyDraft,
                    label = { Text("Write a reply") },
                    modifier = Modifier.fillMaxWidth(),
                )
                GoodPrimaryButton(
                    "Post reply",
                    Modifier.fillMaxWidth(),
                    enabled = raw.flag("signedIn") && replyDraft.trim().isNotEmpty() && !raw.flag("busy"),
                ) {
                    bulletinAction("reply", onAction) { it.put("body", replyDraft.trim()) }
                    onReplyDraft("")
                }
            }
        }
    }
}

@Composable
private fun AlbumsTab(raw: JSONObject, onAction: (JSONObject) -> Unit, onCreate: () -> Unit) {
    val albums = raw.rows("albums")
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "albums-create") {
            GoodPrimaryButton("New album", Modifier.fillMaxWidth(), enabled = raw.flag("signedIn")) { onCreate() }
        }
        if (albums.isEmpty()) {
            item(key = "albums-empty") {
                Text("No albums yet.", fontSize = goodSp(13.5f), color = GoodStyle.dim)
            }
        }
        bulletinItems(albums, "album") { album ->
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = GoodStyle.card,
                modifier = Modifier.fillMaxWidth().clickable {
                    bulletinAction("openAlbum", onAction) { it.put("albumId", album.str("id")) }
                },
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(album.str("title").ifBlank { "Album" }, fontWeight = FontWeight.SemiBold, fontSize = goodSp(15f))
                    if (album.str("description").isNotBlank()) {
                        Text(album.str("description"), fontSize = goodSp(13f), color = GoodStyle.dim)
                    }
                    Text("By ${album.str("ownerName").ifBlank { "Member" }}", fontSize = goodSp(12f), color = GoodStyle.dim)
                }
            }
        }
    }
}

@Composable
private fun AlbumView(raw: JSONObject, onAction: (JSONObject) -> Unit, onAddPhoto: () -> Unit) {
    val album = raw.rows("albums").firstOrNull { it.str("id") == raw.str("albumId") }
    val photos = raw.rows("photos")
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "album-back") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GoodSecondaryButton("‹ Albums", Modifier) { bulletinAction("openAlbum", onAction) { it.put("albumId", "") } }
                Spacer(Modifier.weight(1f))
                GoodPrimaryButton("Add photo", Modifier, enabled = raw.flag("signedIn")) { onAddPhoto() }
            }
        }
        item(key = "album-head") {
            Column {
                Text(album?.str("title")?.ifBlank { "Album" } ?: "Album", fontWeight = FontWeight.Bold, fontSize = goodSp(18f))
                if (!album?.str("description").isNullOrBlank()) {
                    Text(album?.str("description") ?: "", fontSize = goodSp(13f), color = GoodStyle.dim)
                }
            }
        }
        if (photos.isEmpty()) {
            item(key = "album-empty") {
                Text("No photos in this album yet.", fontSize = goodSp(13.5f), color = GoodStyle.dim)
            }
        }
        bulletinItems(photos, "photo") { photo ->
            Surface(shape = RoundedCornerShape(4.dp), color = GoodStyle.card, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(10.dp)) {
                    RemoteBitmap(
                        url = photo.str("url"),
                        contentDescription = photo.str("caption").ifBlank { "Album photo" },
                        modifier = Modifier.fillMaxWidth().height(200.dp).background(Color.Black, RoundedCornerShape(4.dp)),
                        contentScale = ContentScale.Fit,
                        placeholder = "Loading photo…",
                    )
                    if (photo.str("caption").isNotBlank()) Text(photo.str("caption"), fontSize = goodSp(13f))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("By ${photo.str("ownerName").ifBlank { "Member" }}", fontSize = goodSp(12f), color = GoodStyle.dim, modifier = Modifier.weight(1f))
                        if (photo.flag("mine") || album?.flag("mine") == true) {
                            TextButton(onClick = { bulletinAction("deleteAlbumPhoto", onAction) { it.put("photoId", photo.str("id")) } }) {
                                Text("Delete", fontSize = goodSp(12f), color = GoodStyle.red)
                            }
                        }
                    }
                }
            }
        }
        if (album?.flag("mine") == true) {
            item(key = "album-delete") {
                GoodSecondaryButton("Delete album", Modifier.fillMaxWidth(), enabled = !raw.flag("busy")) {
                    bulletinAction("deleteAlbum", onAction) { it.put("albumId", album.str("id")) }
                }
            }
        }
    }
}

@Composable
private fun PalsTab(raw: JSONObject, onAction: (JSONObject) -> Unit, query: String, onQuery: (String) -> Unit, onSearch: (String) -> Unit) {
    val requests = raw.rows("requests")
    val sent = raw.rows("sentRequests")
    val pals = raw.rows("pals")
    val people = raw.rows("people")
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "pals-search") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GoodSearchField(
                    value = query,
                    placeholder = "Find people by name or handle",
                    onValueChange = { onQuery(it); onSearch(it) },
                    onClear = { onQuery(""); onSearch("") },
                )
                if (raw.flag("searching")) {
                    Text("Searching…", fontSize = goodSp(12f), color = GoodStyle.dim)
                }
            }
        }
        if (people.isNotEmpty()) {
            item(key = "pals-people-head") { GoodSectionTitle("People") }
            bulletinItems(people, "person") { person ->
                Surface(shape = RoundedCornerShape(4.dp), color = GoodStyle.card, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f).clickable {
                            bulletinAction("openProfile", onAction) { it.put("uid", personUid(person)).put("person", person) }
                        }) { PersonLine(person) }
                        GoodSecondaryButton("View", Modifier) {
                            bulletinAction("openProfile", onAction) { it.put("uid", personUid(person)).put("person", person) }
                        }
                        GoodPrimaryButton("Add pal", Modifier, enabled = raw.flag("signedIn")) {
                            bulletinAction("addPal", onAction) { it.put("uid", personUid(person)) }
                        }
                    }
                }
            }
        }
        if (requests.isNotEmpty()) {
            item(key = "pals-requests-head") { GoodSectionTitle("Pal requests") }
            bulletinItems(requests, "request") { request ->
                val person = request.obj("person") ?: JSONObject()
                Surface(shape = RoundedCornerShape(4.dp), color = GoodStyle.card, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) { PersonLine(person) }
                        GoodPrimaryButton("Accept", Modifier, enabled = raw.flag("signedIn")) {
                            bulletinAction("answerRequest", onAction) { it.put("requestId", request.str("id")).put("accept", true) }
                        }
                        GoodSecondaryButton("Decline", Modifier, enabled = raw.flag("signedIn")) {
                            bulletinAction("answerRequest", onAction) { it.put("requestId", request.str("id")).put("accept", false) }
                        }
                    }
                }
            }
        }
        if (sent.isNotEmpty()) {
            item(key = "pals-sent-head") { GoodSectionTitle("Sent requests") }
            bulletinItems(sent, "sent") { request ->
                val person = request.obj("person") ?: JSONObject()
                Surface(shape = RoundedCornerShape(4.dp), color = GoodStyle.card, modifier = Modifier.fillMaxWidth()) {
                    Box(Modifier.padding(12.dp)) { PersonLine(person, "Waiting for an answer") }
                }
            }
        }
        item(key = "pals-head") { GoodSectionTitle("Pals") }
        if (pals.isEmpty()) {
            item(key = "pals-empty") {
                Text("No pals yet. Search for people to add.", fontSize = goodSp(13.5f), color = GoodStyle.dim)
            }
        }
        bulletinItems(pals, "pal") { person ->
            Surface(shape = RoundedCornerShape(4.dp), color = GoodStyle.card, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f).clickable {
                        bulletinAction("openProfile", onAction) { it.put("uid", personUid(person)).put("person", person) }
                    }) { PersonLine(person) }
                    GoodSecondaryButton("Remove", Modifier, enabled = raw.flag("signedIn")) {
                        bulletinAction("removePal", onAction) { it.put("uid", personUid(person)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun OwnProfileTab(raw: JSONObject, onAction: (JSONObject) -> Unit, onEdit: () -> Unit, onPhoto: () -> Unit) {
    val signedIn = raw.flag("signedIn")
    val profile = JSONObject()
        .put("uid", raw.str("uid"))
        .put("displayName", raw.str("name").ifBlank { "Member" })
        .put("emoji", raw.str("emoji"))
        .put("handle", raw.str("handle"))
        .put("photoURL", raw.str("photoURL"))
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (!signedIn) {
            Text(
                "Sign in to open your profile, share statuses and manage pals.",
                fontSize = goodSp(13.5f),
                color = GoodStyle.dim,
            )
            GoodPrimaryButton("Sign in", Modifier.fillMaxWidth()) { bulletinAction("signIn", onAction) }
        } else {
            Surface(shape = RoundedCornerShape(4.dp), color = GoodStyle.card, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PersonLine(profile, "@${raw.str("handle").ifBlank { "member" }}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoodPrimaryButton("Open profile", Modifier.weight(1f)) { bulletinAction("openSelfProfile", onAction) }
                        GoodSecondaryButton("Edit", Modifier.weight(1f)) { onEdit() }
                    }
                    GoodSecondaryButton("Change photo", Modifier.fillMaxWidth()) { onPhoto() }
                }
            }
            val myPals = raw.rows("pals")
            if (myPals.isNotEmpty()) {
                GoodSectionTitle("Pals", trailing = myPals.size.toString())
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(myPals.size, key = { index -> personUid(myPals[index]).ifBlank { "pal-$index" } }) { index ->
                        val person = myPals[index]
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(72.dp).clickable {
                                bulletinAction("openProfile", onAction) { it.put("uid", personUid(person)).put("person", person) }
                            },
                        ) {
                            PersonAvatar(person, 48.dp)
                            Text(personName(person), fontSize = goodSp(11.5f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileView(
    profile: JSONObject,
    viewerUid: String,
    onAction: (JSONObject) -> Unit,
    commentDraft: String,
    onCommentDraft: (String) -> Unit,
    onEdit: () -> Unit,
    onPhoto: () -> Unit,
    onStatus: () -> Unit,
    onSearch: (String) -> Unit,
) {
    val isSelf = viewerUid.isNotBlank() && personUid(profile) == viewerUid
    // iOS GoodSocialPalette: the profile's own colours from profileTheme or customCss.
    val palette = ppnPalette(profile)
    val statuses = profile.rows("statuses")
    val comments = profile.rows("comments")
    val albums = profile.rows("albums")
    val topPeople = profile.rows("topPeople")
    val palsPeople = profile.rows("palsPeople")
    var statusDraft by remember { mutableStateOf("") }
    var showStatusDialog by remember { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "profile-back") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GoodSecondaryButton("‹ Back", Modifier) { bulletinAction("closeProfile", onAction) }
                Spacer(Modifier.weight(1f))
                if (isSelf) {
                    GoodSecondaryButton("Edit", Modifier) { onEdit() }
                    GoodSecondaryButton("Photo", Modifier) { onPhoto() }
                } else {
                    GoodSecondaryButton("Message", Modifier) {
                        bulletinAction("message", onAction) { it.put("uid", personUid(profile)).put("person", profile) }
                    }
                    if (profile.flag("pending")) {
                        GoodSecondaryButton("Request sent", Modifier, enabled = false) {}
                    } else if (palsPeople.any { personUid(it) == viewerUid }) {
                        GoodSecondaryButton("Remove pal", Modifier) { bulletinAction("removePal", onAction) { it.put("uid", personUid(profile)) } }
                    } else {
                        GoodPrimaryButton("Add pal", Modifier) { bulletinAction("addPal", onAction) { it.put("uid", personUid(profile)) } }
                    }
                }
            }
        }
        item(key = "profile-head") {
            Surface(shape = RoundedCornerShape(4.dp), color = palette.card, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PersonAvatar(profile, 60.dp)
                        Column(Modifier.weight(1f)) {
                            Text(personName(profile), fontWeight = FontWeight.Bold, fontSize = goodSp(18f), color = palette.ink)
                            val handle = profile.str("handle")
                            if (handle.isNotBlank()) {
                                Text("@$handle", fontSize = goodSp(13f), color = GoodStyle.dim)
                            }
                            val number = profile.str("accountNumber")
                            if (number.isNotBlank()) {
                                Text("Account $number", fontSize = goodSp(12f), color = GoodStyle.dim)
                            }
                        }
                    }
                    if (profile.str("headline").isNotBlank()) Text(profile.str("headline"), fontWeight = FontWeight.SemiBold, fontSize = goodSp(14f))
                    if (profile.str("bio").isNotBlank()) Text(profile.str("bio"), fontSize = goodSp(13.5f))
                    if (profile.str("aboutMe").isNotBlank()) Text(profile.str("aboutMe"), fontSize = goodSp(13f), color = GoodStyle.dim)
                    if (profile.str("mood").isNotBlank()) GoodPill(profile.str("mood"))
                    val interests = profile.str("interests")
                    if (interests.isNotBlank()) Text("Interests: $interests", fontSize = goodSp(12.5f), color = GoodStyle.dim)
                    val music = profile.str("music")
                    if (music.isNotBlank()) Text("Music: $music", fontSize = goodSp(12.5f), color = GoodStyle.dim)
                }
            }
        }
        if (statuses.isNotEmpty() || isSelf) {
            item(key = "profile-status-head") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) { GoodSectionTitle("Statuses", trailing = statuses.size.toString()) }
                    if (isSelf) GoodSecondaryButton("New status", Modifier) { showStatusDialog = true }
                }
            }
            bulletinItems(statuses, "status") { status ->
                Surface(shape = RoundedCornerShape(4.dp), color = GoodStyle.card, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(status.str("text").ifBlank { status.str("summary") }, fontWeight = FontWeight.SemiBold, fontSize = goodSp(13.5f))
                        if (status.str("summary").isNotBlank() && status.str("summary") != status.str("text")) {
                            Text(status.str("summary"), fontSize = goodSp(13f), color = GoodStyle.dim)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(goodWhen(status.num("createdAtMs").toLong()), fontSize = goodSp(11.5f), color = GoodStyle.dim, modifier = Modifier.weight(1f))
                            if (isSelf) {
                                TextButton(onClick = { bulletinAction("deleteStatus", onAction) { it.put("statusId", status.str("id")) } }) {
                                    Text("Delete", fontSize = goodSp(12f), color = GoodStyle.red)
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "profile-top-head") {
            ppnSectionHeader("TOP 8 (${minOf(topPeople.size, 8)}/8)")
        }
        if (topPeople.isEmpty()) {
            item(key = "profile-top-empty") {
                GoodEmptyLine(if (isSelf) "Pick up to 8 pals in Edit profile." else "No Top 8 picked yet.")
            }
        } else {
            item(key = "profile-top") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(topPeople.size, key = { index -> "top-${personUid(topPeople[index]).ifBlank { index.toString() }}" }) { index ->
                        val person = topPeople[index]
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(72.dp)) {
                            PersonAvatar(person, 46.dp)
                            Text(personName(person), fontSize = goodSp(11.5f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        if (albums.isNotEmpty()) {
            item(key = "profile-albums-head") { GoodSectionTitle("Albums", trailing = albums.size.toString()) }
            bulletinItems(albums, "profile-album") { album ->
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = GoodStyle.card,
                    modifier = Modifier.fillMaxWidth().clickable {
                        bulletinAction("openAlbum", onAction) { it.put("albumId", album.str("id")) }
                    },
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(album.str("title").ifBlank { "Album" }, fontWeight = FontWeight.SemiBold, fontSize = goodSp(14f))
                        if (album.str("description").isNotBlank()) {
                            Text(album.str("description"), fontSize = goodSp(12.5f), color = GoodStyle.dim)
                        }
                    }
                }
            }
        }
        item(key = "profile-comments-head") { GoodSectionTitle("Comments", trailing = comments.size.toString()) }
        bulletinItems(comments, "profile-comment") { comment ->
            Surface(shape = RoundedCornerShape(4.dp), color = GoodStyle.card, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PersonLine(JSONObject().put("displayName", comment.str("authorName")).put("emoji", comment.str("authorEmoji")), goodWhen(comment.num("createdAtMs").toLong()))
                    Text(comment.str("body"), fontSize = goodSp(13.5f))
                    if (comment.flag("canDelete")) {
                        TextButton(onClick = { bulletinAction("deleteProfileComment", onAction) { it.put("commentId", comment.str("id")) } }) {
                            Text("Delete", fontSize = goodSp(12f), color = GoodStyle.red)
                        }
                    }
                }
            }
        }
        if (viewerUid.isNotBlank()) {
            item(key = "profile-comment-box") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = commentDraft,
                        onValueChange = onCommentDraft,
                        label = { Text("Write a comment") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    GoodPrimaryButton("Post comment", Modifier.fillMaxWidth(), enabled = commentDraft.trim().isNotEmpty()) {
                        bulletinAction("addProfileComment", onAction) { it.put("body", commentDraft.trim()) }
                        onCommentDraft("")
                    }
                }
            }
        }
    }
    if (showStatusDialog) {
        AlertDialog(
            onDismissRequest = { showStatusDialog = false },
            title = { Text("New status") },
            text = {
                OutlinedTextField(
                    value = statusDraft,
                    onValueChange = { statusDraft = it },
                    label = { Text("Status") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        bulletinAction("createStatus", onAction) { it.put("body", statusDraft.trim()) }
                        statusDraft = ""
                        showStatusDialog = false
                    },
                    enabled = statusDraft.trim().isNotEmpty(),
                ) { Text("Post") }
            },
            dismissButton = { TextButton(onClick = { showStatusDialog = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ProfileEditDialog(profile: JSONObject, onDismiss: () -> Unit, onSave: (JSONObject) -> Unit) {
    var displayName by remember { mutableStateOf(profile.str("displayName").ifBlank { profile.str("name") }) }
    var emoji by remember { mutableStateOf(profile.str("emoji").ifBlank { "◈" }) }
    var mood by remember { mutableStateOf(profile.str("mood")) }
    var headline by remember { mutableStateOf(profile.str("headline")) }
    var aboutMe by remember { mutableStateOf(profile.str("aboutMe").ifBlank { profile.str("bio") }) }
    var interests by remember { mutableStateOf(profile.str("interests")) }
    var music by remember { mutableStateOf(profile.str("music")) }
    var profileTheme by remember { mutableStateOf(profile.str("profileTheme").ifBlank { "midnight" }) }
    var customCss by remember { mutableStateOf(profile.str("customCss")) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit profile") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(value = displayName, onValueChange = { displayName = it }, label = { Text("Display name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = emoji, onValueChange = { emoji = it }, label = { Text("Emoji") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = mood, onValueChange = { mood = it }, label = { Text("Mood") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = headline, onValueChange = { headline = it }, label = { Text("Headline") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = aboutMe, onValueChange = { aboutMe = it }, label = { Text("About me") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = interests, onValueChange = { interests = it }, label = { Text("Interests") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = music, onValueChange = { music = it }, label = { Text("Music") }, modifier = Modifier.fillMaxWidth())
                Text("Profile theme", fontWeight = FontWeight.SemiBold, fontSize = goodSp(12.5f), color = GoodStyle.dim)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PPN_THEMES.forEach { (id, label) ->
                        FilterChip(selected = profileTheme == id, onClick = { profileTheme = id }, label = { Text(label, fontSize = goodSp(12f)) })
                    }
                }
                if (profileTheme == "custom") {
                    OutlinedTextField(
                        value = customCss,
                        onValueChange = { customCss = it },
                        label = { Text("Custom colors (--sp-accent: #a78bfa; --sp-bg: ...)") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        JSONObject()
                            .put("displayName", displayName.trim())
                            .put("emoji", emoji.trim())
                            .put("mood", mood.trim())
                            .put("headline", headline.trim())
                            .put("aboutMe", aboutMe.trim())
                            .put("interests", interests.trim())
                            .put("music", music.trim())
                            .put("profileTheme", profileTheme.trim())
                            .put("customCss", if (profileTheme == "custom") customCss.trim() else "")
                    )
                },
                enabled = displayName.trim().isNotEmpty(),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
