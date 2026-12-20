package org.cloutyskies.goodpalantir.native

import android.os.Handler
import android.os.Looper
import com.getcapacitor.JSObject
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.CapacitorPlugin
import org.json.JSONObject

/** Sends Batman Mode actions back to `MobileBatmanNative.jsx` (`BatmanNative.addListener('action')`). */
object BatmanEvents {
    private val main = Handler(Looper.getMainLooper())
    private var plugin: BatmanNativePlugin? = null

    fun bind(next: BatmanNativePlugin) {
        plugin = next
    }

    fun send(action: JSONObject) {
        val current = plugin ?: return
        main.post { current.sendAction(action) }
    }
}

/**
 * Batman Mode on Android, matching `BatmanNativePlugin.swift`: the web app owns
 * accounts, cases, the discovery index and reports, and this plugin takes a
 * snapshot of them, shows the Compose screens and sends each change back as
 * one action.
 */
@CapacitorPlugin(name = "BatmanNative")
class BatmanNativePlugin : Plugin() {
    override fun load() {
        GoodPrefs.init(context)
        BatmanEvents.bind(this)
    }

    fun sendAction(action: JSONObject) {
        try {
            notifyListeners("action", JSObject.fromJSONObject(action))
        } catch (_: Exception) {
            // A malformed action is not worth crashing the screen for.
        }
    }

    private fun merge(target: JSONObject, patch: JSONObject) {
        val keys = patch.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            target.put(key, patch.opt(key))
        }
    }

    @PluginMethod
    fun present(call: PluginCall) {
        val patch = call.data
        NativeScreenHost.runOnUi {
            val raw = JSONObject()
            merge(raw, patch)
            BatmanStore.raw = raw
            BatmanUi.onBack = null
            NativeScreenHost.present(
                key = "batman",
                overlay = false,
                onBack = {
                    if (BatmanUi.onBack?.invoke() != true) closeBatman()
                },
            ) {
                BatmanScreen(
                    onAction = { action -> BatmanEvents.send(action) },
                    onClose = { closeBatman() },
                )
            }
            call.resolve()
        }
    }

    @PluginMethod
    fun update(call: PluginCall) {
        val patch = call.data
        NativeScreenHost.runOnUi {
            val next = JSONObject()
            merge(next, BatmanStore.raw)
            merge(next, patch)
            // A recent-case shortcut asked for a case; open it once the cases arrive.
            val wantedCase = GoodRoutes.takePendingCase()
            if (wantedCase != null) {
                val cases = next.rows("cases")
                if (cases.any { it.str("id") == wantedCase }) {
                    next.put("openCaseId", wantedCase)
                } else {
                    GoodRoutes.restorePendingCase(wantedCase)
                }
            }
            BatmanStore.raw = next
        }
        call.resolve()
    }

    @PluginMethod
    fun dismiss(call: PluginCall) {
        NativeScreenHost.dismiss("batman")
        call.resolve()
    }

    private fun closeBatman() {
        BatmanEvents.send(JSONObject().put("type", "close"))
        NativeScreenHost.dismiss("batman")
    }
}
