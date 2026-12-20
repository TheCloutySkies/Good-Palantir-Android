package org.cloutyskies.goodpalantir.native

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.json.JSONObject

/** What another app shared into Good Palantir. */
data class SharedPayload(
    val text: String,
    val images: List<Uri>,
    val mime: String,
)

/**
 * Android share target: links, text and photos arrive here and the Compose
 * sheet sends them on to Vault, a Batman case or Forensics.
 */
object GoodShareTarget {
    private var pending: SharedPayload? = null
    private var plugin: GoodPhonePlugin? = null

    fun bind(next: GoodPhonePlugin) {
        plugin = next
    }

    fun handleIntent(context: Context, intent: Intent?): Boolean {
        val action = intent?.action ?: return false
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return false
        val text = (intent.getStringExtra(Intent.EXTRA_TEXT) ?: intent.getStringExtra(Intent.EXTRA_SUBJECT) ?: "").trim()
        val images = ArrayList<Uri>()
        if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)?.let { images.add(it) }
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)?.let { images.addAll(it) }
        } else {
            @Suppress("DEPRECATION")
            (intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))?.let { images.add(it) }
            @Suppress("DEPRECATION")
            intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.let { images.addAll(it) }
        }
        val unique = images.distinctBy { it.toString() }
        if (text.isEmpty() && unique.isEmpty()) return false
        val payload = SharedPayload(text = text, images = unique, mime = intent.type.orEmpty())
        pending = payload
        NativeScreenHost.runOnUi {
            NativeScreenHost.present(
                key = "share",
                overlay = true,
                onBack = { NativeScreenHost.dismiss("share") },
            ) {
                GoodShareSheet(
                    payload = payload,
                    onSend = { destination ->
                        deliver(context, payload, destination)
                    },
                    onDismiss = { NativeScreenHost.dismiss("share") },
                )
            }
        }
        return true
    }

    private fun deliver(context: Context, payload: SharedPayload, destination: String) {
        // The shared content lands on the clipboard so it can be pasted straight away.
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clip = if (payload.text.isNotBlank()) {
                ClipData.newPlainText("Good Palantir share", payload.text)
            } else {
                ClipData.newUri(context.contentResolver, "Good Palantir image", payload.images.first())
            }
            clipboard?.setPrimaryClip(clip)
        } catch (_: Exception) {
            // No clipboard in this profile.
        }
        val path = when (destination) {
            "vault" -> "/settings"
            "batman" -> "/batman/investigate"
            else -> "/forensics"
        }
        NativeScreenHost.dismiss("share")
        val route = JSONObject().put("path", path)
        GoodRoutes.route(route)
        val pluginRef = plugin
        if (pluginRef != null) {
            try {
                val detail = JSONObject()
                    .put("destination", destination)
                    .put("text", payload.text)
                    .put("images", org.json.JSONArray(payload.images.map { it.toString() }))
                pluginRef.sendToWeb("shareAction", com.getcapacitor.JSObject.fromJSONObject(detail))
            } catch (_: Exception) {
                // The route alone still opens the right screen.
            }
        }
    }
}

@Composable
private fun GoodShareSheet(payload: SharedPayload, onSend: (String) -> Unit, onDismiss: () -> Unit) {
    var destination by remember { mutableStateOf("batman") }
    androidx.compose.foundation.layout.Box(
        modifier = Modifier.fillMaxWidth().fillMaxHeight().padding(12.dp),
        contentAlignment = androidx.compose.ui.Alignment.BottomCenter,
    ) {
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 4.dp) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row {
                Text("Send to Good Palantir", fontWeight = FontWeight.Bold, fontSize = goodSp(17f), modifier = Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (payload.text.isNotBlank()) {
                        Text(payload.text, fontSize = goodSp(13f), maxLines = 4, overflow = TextOverflow.Ellipsis)
                    }
                    if (payload.images.isNotEmpty()) {
                        Text(
                            if (payload.images.size == 1) "1 image" else "${payload.images.size} images",
                            fontSize = goodSp(12.5f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            listOf("batman" to "Batman case", "vault" to "Vault", "forensics" to "Forensics").forEach { (id, label) ->
                val selected = destination == id
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(onClick = { destination = id }, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            listOf(label, if (selected) "· selected" else "").filter { it.isNotBlank() }.joinToString(" "),
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
            Text(
                "The shared content is copied to the clipboard and the matching screen opens.",
                fontSize = goodSp(12f),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            GoodPrimaryButton("Send to $destination", Modifier.fillMaxWidth()) { onSend(destination) }
        }
    }
    }
}
