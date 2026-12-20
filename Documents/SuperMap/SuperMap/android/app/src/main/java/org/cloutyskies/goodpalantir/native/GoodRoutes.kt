package org.cloutyskies.goodpalantir.native

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.getcapacitor.JSObject
import org.json.JSONArray
import org.json.JSONObject

/**
 * Routes from shortcuts, Home screen quick actions, widgets and deep links all
 * arrive at the web shell as one `routeAction` event, matching the iPhone's
 * GoodIntentRouter. The listener registers with `routeReady()`, so a cold start
 * holds the route until the web view is listening.
 */
object GoodRoutes {
    private var plugin: GoodPhonePlugin? = null
    private var ready = false
    private var pending: JSONObject? = null
    private var pendingCaseId: String? = null

    fun bind(next: GoodPhonePlugin) {
        plugin = next
    }

    fun ready(next: GoodPhonePlugin) {
        plugin = next
        ready = true
        flush()
    }

    fun route(payload: JSONObject) {
        pending = payload
        flush()
    }

    private fun flush() {
        val payload = pending ?: return
        val target = plugin ?: return
        if (!ready) return
        pending = null
        NativeScreenHost.runOnUi {
            target.sendToWeb("routeAction", JSObject.fromJSONObject(payload))
        }
    }

    /** Reads `goodpalantir://open?path=/maps&mode=flock` style links. */
    fun handleIntent(intent: Intent?) {
        val data: Uri = intent?.data ?: return
        val scheme = data.scheme?.lowercase() ?: return
        if (scheme != "goodpalantir" && scheme != "org.cloutyskies.goodpalantir") return
        val payload = JSONObject()
        val path = data.getQueryParameter("path")?.let { Uri.decode(it) }?.takeIf { it.isNotBlank() } ?: return
        payload.put("path", path)
        data.getQueryParameter("mode")?.takeIf { it.isNotBlank() }?.let { payload.put("mode", it) }
        data.getQueryParameter("action")?.takeIf { it.isNotBlank() }?.let { payload.put("action", it) }
        data.getQueryParameter("case")?.takeIf { it.isNotBlank() }?.let { pendingCaseId = it }
        route(payload)
    }

    /** Batman Mode consumes the case a recent-case shortcut asked for. */
    fun takePendingCase(): String? {
        val value = pendingCaseId
        pendingCaseId = null
        return value
    }

    /** Puts the case back when Batman Mode has not received its cases yet. */
    fun restorePendingCase(id: String) {
        if (pendingCaseId == null) pendingCaseId = id
    }

    /** Recent cases become dynamic shortcuts beside the five static quick actions. */
    fun setRecentCases(context: Context, cases: JSONArray) {
        try {
            val shortcuts = ArrayList<ShortcutInfoCompat>()
            for (index in 0 until minOf(cases.length(), 4)) {
                val row = cases.optJSONObject(index) ?: continue
                val id = row.str("id")
                val title = row.str("title").ifBlank { "Case" }
                if (id.isBlank()) continue
                val intent = Intent(context, Class.forName("org.cloutyskies.goodpalantir.MainActivity")).apply {
                    action = Intent.ACTION_VIEW
                    data = Uri.parse("goodpalantir://open?path=" + Uri.encode("/batman/investigate") + "&case=" + Uri.encode(id))
                }
                shortcuts.add(
                    ShortcutInfoCompat.Builder(context, "case-$id")
                        .setShortLabel(title.take(25))
                        .setLongLabel(title.take(40))
                        .setIcon(IconCompat.createWithResource(context, org.cloutyskies.goodpalantir.R.mipmap.ic_launcher))
                        .setIntent(intent)
                        .build()
                )
            }
            ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts)
            WidgetCache.saveCases(context, shortcuts.map { it.longLabel?.toString() ?: it.shortLabel?.toString() ?: "Case" })
            GoodWidgets.refreshAll(context)
        } catch (_: Exception) {
            // Shortcut limits or a managed profile: the static shortcuts still work.
        }
    }
}
